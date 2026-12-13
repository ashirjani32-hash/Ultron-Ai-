package com.example.engine

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class VoiceCaptureMode {
    IDLE,
    WAKE_STANDBY,
    DIRECT_COMMAND
}

class UltronVoiceEngine(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsInitScheduled = false
    private var isDestroyed = false

    private val _captureMode = MutableStateFlow(VoiceCaptureMode.IDLE)
    val captureMode: StateFlow<VoiceCaptureMode> = _captureMode.asStateFlow()

    private val _isMicLockedOn = MutableStateFlow(false)
    val isMicLockedOn: StateFlow<Boolean> = _isMicLockedOn.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _livePartialTranscript = MutableStateFlow("")
    val livePartialTranscript: StateFlow<String> = _livePartialTranscript.asStateFlow()

    private val _voiceStatusMessage = MutableStateFlow("Mic Standby")
    val voiceStatusMessage: StateFlow<String> = _voiceStatusMessage.asStateFlow()

    var wakeWord: String = "ultron"
    var noiseGateLevel: Int = 45
    var silentMicFeedback: Boolean = true
    var ttsEnabled: Boolean = true
    var wakeWordStandbyEnabled: Boolean = true

    private var onCommandRecognized: ((String, Boolean) -> Unit)? = null
    private var peakRmsDuringUtterance = 0f
    private var rmsSampleCount = 0
    private var savedNotificationVolume: Int? = null
    private var savedSystemVolume: Int? = null
    private var isSpeakingPaused = false
    private var preferOfflineNext = false
    private var followUpDirectUntilMs = 0L
    private var pendingRestartRunnable: Runnable? = null

    init {
        scheduleTtsInit()
    }

    private fun scheduleTtsInit() {
        if (ttsInitScheduled || isDestroyed) return
        ttsInitScheduled = true
        mainHandler.postDelayed({
            if (isDestroyed || tts != null) return@postDelayed
            try {
                tts = TextToSpeech(appContext) { status ->
                    if (status == TextToSpeech.SUCCESS && !isDestroyed) {
                        tts?.language = Locale.US
                        tts?.setPitch(0.92f)
                        tts?.setSpeechRate(1.04f)
                        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                mainHandler.post {
                                    isSpeakingPaused = true
                                    pauseRecognizerOnly()
                                }
                            }

                            override fun onDone(utteranceId: String?) {
                                mainHandler.post {
                                    isSpeakingPaused = false
                                    resumeAfterSpeechIfNeeded()
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                mainHandler.post {
                                    isSpeakingPaused = false
                                    resumeAfterSpeechIfNeeded()
                                }
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                mainHandler.post {
                                    isSpeakingPaused = false
                                    resumeAfterSpeechIfNeeded()
                                }
                            }
                        })
                        ttsReady = true
                    }
                }
            } catch (e: Exception) {
                Log.w("UltronVoice", "TTS init skipped: ${e.message}")
            }
        }, 350L)
    }

    fun setCommandListener(listener: (command: String, wasWakeWordTriggered: Boolean) -> Unit) {
        onCommandRecognized = listener
    }

    fun speak(text: String) {
        if (!ttsEnabled || text.isBlank() || isDestroyed) return
        if (!ttsReady) {
            scheduleTtsInit()
            return
        }
        val clean = text.replace(Regex("[*#`•]"), " ").take(750)
        mainHandler.post {
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "ultron_utt_${System.currentTimeMillis()}")
        }
    }

    fun stopSpeaking() {
        isSpeakingPaused = false
        tts?.stop()
    }

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Toggles continuous user-locked microphone mode.
     * When locked ON, Ultron keeps listening indefinitely across pauses, errors, and replies
     * until the user explicitly taps the mic button again (or says "mic off").
     */
    fun toggleDirectMic() {
        if (_isMicLockedOn.value) {
            stopDirectMic()
        } else {
            startDirectListen()
        }
    }

    fun startDirectListen() {
        mainHandler.post {
            if (!hasMicPermission()) {
                _isMicLockedOn.value = false
                _captureMode.value = VoiceCaptureMode.IDLE
                _voiceStatusMessage.value = "Microphone permission required"
                return@post
            }
            stopSpeaking()
            _isMicLockedOn.value = true
            _captureMode.value = VoiceCaptureMode.DIRECT_COMMAND
            _voiceStatusMessage.value = "Mic Locked ON • Listening..."
            startRecognizerInternal()
        }
    }

    fun stopDirectMic() {
        mainHandler.post {
            _isMicLockedOn.value = false
            followUpDirectUntilMs = 0L
            if (wakeWordStandbyEnabled && hasMicPermission()) {
                _captureMode.value = VoiceCaptureMode.WAKE_STANDBY
                _voiceStatusMessage.value = "Wake Standby ('${wakeWord}')"
                startRecognizerInternal()
            } else {
                stopListeningInternal()
            }
        }
    }

    fun startWakeStandby() {
        mainHandler.post {
            if (!hasMicPermission()) {
                _voiceStatusMessage.value = "Microphone permission required"
                return@post
            }
            wakeWordStandbyEnabled = true
            if (_isMicLockedOn.value) return@post // Direct user lock takes priority
            _captureMode.value = VoiceCaptureMode.WAKE_STANDBY
            _voiceStatusMessage.value = "Wake Standby ('${wakeWord}')"
            startRecognizerInternal()
        }
    }

    fun stopListening() {
        mainHandler.post {
            _isMicLockedOn.value = false
            wakeWordStandbyEnabled = false
            followUpDirectUntilMs = 0L
            stopListeningInternal()
        }
    }

    private fun stopListeningInternal() {
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRestartRunnable = null
        _captureMode.value = VoiceCaptureMode.IDLE
        _rmsLevel.value = 0f
        _livePartialTranscript.value = ""
        _voiceStatusMessage.value = "Mic Off"
        pauseRecognizerOnly()
        restoreMutedStreams()
    }

    private fun pauseRecognizerOnly() {
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRestartRunnable = null
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    private fun resumeAfterSpeechIfNeeded() {
        if (isDestroyed || isSpeakingPaused) return
        val desiredMode = when {
            _isMicLockedOn.value -> VoiceCaptureMode.DIRECT_COMMAND
            wakeWordStandbyEnabled -> VoiceCaptureMode.WAKE_STANDBY
            else -> VoiceCaptureMode.IDLE
        }
        if (desiredMode != VoiceCaptureMode.IDLE && hasMicPermission()) {
            _captureMode.value = desiredMode
            scheduleRestart(220L)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            if (isDestroyed || isSpeakingPaused) return@Runnable
            val shouldRun = _isMicLockedOn.value ||
                (_captureMode.value == VoiceCaptureMode.WAKE_STANDBY && wakeWordStandbyEnabled)
            if (shouldRun) {
                startRecognizerInternal()
            }
        }
        pendingRestartRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    private fun suppressBeepIfConfigured() {
        if (!silentMicFeedback) return
        try {
            if (savedNotificationVolume == null) {
                savedNotificationVolume = audioManager.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
                savedSystemVolume = audioManager.getStreamVolume(AudioManager.STREAM_SYSTEM)
            }
            audioManager.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 0, 0)
            audioManager.setStreamVolume(AudioManager.STREAM_SYSTEM, 0, 0)
        } catch (e: SecurityException) {
            Log.d("UltronVoice", "DND policy prevents muting stream: ${e.message}")
        } catch (e: Exception) {
            Log.d("UltronVoice", "Silent stream adjustment skipped: ${e.message}")
        }
    }

    private fun restoreMutedStreams() {
        try {
            savedNotificationVolume?.let {
                audioManager.setStreamVolume(AudioManager.STREAM_NOTIFICATION, it, 0)
            }
            savedSystemVolume?.let {
                audioManager.setStreamVolume(AudioManager.STREAM_SYSTEM, it, 0)
            }
        } catch (_: Exception) {
        } finally {
            savedNotificationVolume = null
            savedSystemVolume = null
        }
    }

    private fun startRecognizerInternal() {
        if (isDestroyed || isSpeakingPaused) return
        if (!hasMicPermission()) {
            _isMicLockedOn.value = false
            _captureMode.value = VoiceCaptureMode.IDLE
            _voiceStatusMessage.value = "Grant Microphone permission"
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            Log.w("UltronVoice", "SpeechRecognizer unavailable on this device.")
            _voiceStatusMessage.value = "Install/enable Google Speech Recognition on device"
            if (!_isMicLockedOn.value) {
                _captureMode.value = VoiceCaptureMode.IDLE
            }
            return
        }

        pauseRecognizerOnly()
        peakRmsDuringUtterance = 0f
        rmsSampleCount = 0
        suppressBeepIfConfigured()

        val recognizer = try {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        } catch (e: Exception) {
            Log.e("UltronVoice", "createSpeechRecognizer failed", e)
            _voiceStatusMessage.value = "Speech engine busy, retrying..."
            scheduleRestart(900L)
            return
        }
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _voiceStatusMessage.value = if (_isMicLockedOn.value) {
                    "Mic Locked ON • Speak Now"
                } else {
                    "Listening for '${wakeWord}'..."
                }
                mainHandler.postDelayed({ restoreMutedStreams() }, 350L)
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                // rmsdB typically ranges -2..12; normalize 0..1
                val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _rmsLevel.value = norm
                rmsSampleCount++
                if (norm > peakRmsDuringUtterance) {
                    peakRmsDuringUtterance = norm
                }
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _rmsLevel.value = 0f
            }

            override fun onError(error: Int) {
                restoreMutedStreams()
                _rmsLevel.value = 0f
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    _isMicLockedOn.value = false
                    _captureMode.value = VoiceCaptureMode.IDLE
                    _voiceStatusMessage.value = "Microphone permission required"
                    return
                }
                if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
                    preferOfflineNext = true
                }

                val stillWanted = _isMicLockedOn.value ||
                    (_captureMode.value == VoiceCaptureMode.WAKE_STANDBY && wakeWordStandbyEnabled)
                if (stillWanted) {
                    val delay = when (error) {
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                        SpeechRecognizer.ERROR_CLIENT -> 650L
                        SpeechRecognizer.ERROR_AUDIO -> 800L
                        else -> 220L
                    }
                    _voiceStatusMessage.value = if (_isMicLockedOn.value) {
                        "Mic Locked ON • Listening..."
                    } else {
                        "Wake Standby ('${wakeWord}')"
                    }
                    scheduleRestart(delay)
                } else {
                    _captureMode.value = VoiceCaptureMode.IDLE
                }
            }

            override fun onResults(results: Bundle?) {
                restoreMutedStreams()
                _rmsLevel.value = 0f
                _livePartialTranscript.value = ""
                val texts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val spoken = texts.firstOrNull().orEmpty().trim()
                val mode = _captureMode.value

                // Only enforce RMS energy threshold when the device actually reported RMS telemetry
                val minEnergyRequired = (noiseGateLevel / 100f) * 0.28f
                val passedNoiseGate = mode == VoiceCaptureMode.DIRECT_COMMAND ||
                    rmsSampleCount == 0 ||
                    noiseGateLevel <= 15 ||
                    peakRmsDuringUtterance >= minEnergyRequired

                if (spoken.isNotBlank() && passedNoiseGate) {
                    val lower = spoken.lowercase()
                    if (lower == "mic off" || lower == "stop listening" || lower == "mic band karo" || lower == "band karo mic") {
                        stopDirectMic()
                        onCommandRecognized?.invoke("mic off", false)
                        return
                    }

                    if (mode == VoiceCaptureMode.DIRECT_COMMAND || _isMicLockedOn.value) {
                        onCommandRecognized?.invoke(spoken, false)
                    } else if (mode == VoiceCaptureMode.WAKE_STANDBY) {
                        val stripped = extractWakeCommand(spoken)
                        if (stripped != null) {
                            if (stripped.isBlank()) {
                                // User called "Ultron" alone: keep a direct follow-up window open!
                                followUpDirectUntilMs = System.currentTimeMillis() + 9000L
                                onCommandRecognized?.invoke("ultron wake", true)
                            } else {
                                followUpDirectUntilMs = 0L
                                onCommandRecognized?.invoke(stripped, true)
                            }
                        } else if (System.currentTimeMillis() <= followUpDirectUntilMs) {
                            followUpDirectUntilMs = 0L
                            onCommandRecognized?.invoke(spoken, true)
                        }
                    }
                }

                // Keep listening continuously until user explicitly disables mic or wake standby!
                val stillWanted = _isMicLockedOn.value ||
                    (_captureMode.value == VoiceCaptureMode.WAKE_STANDBY && wakeWordStandbyEnabled)
                if (stillWanted && !isSpeakingPaused) {
                    scheduleRestart(240L)
                } else if (!stillWanted) {
                    _captureMode.value = VoiceCaptureMode.IDLE
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) {
                    _livePartialTranscript.value = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            if (preferOfflineNext) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }
        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            restoreMutedStreams()
            Log.e("UltronVoice", "startListening failed", e)
            _voiceStatusMessage.value = "Mic restart pending..."
            scheduleRestart(750L)
        }
    }

    private fun extractWakeCommand(spoken: String): String? {
        val lower = spoken.lowercase()
        val aliases = listOf(
            wakeWord.lowercase(), "ultron", "altron", "ultran", "ultro",
            "electronic", "electron", "tron"
        )
            .filter { it.isNotBlank() }
            .distinct()
        val matchedAlias = aliases.firstOrNull { alias ->
            Regex("\\b${Regex.escape(alias)}\\b").containsMatchIn(lower)
        } ?: return null
        val idx = lower.indexOf(matchedAlias)
        return spoken.substring(idx + matchedAlias.length).trim(' ', ',', '.', ':', ';')
    }

    fun destroy() {
        isDestroyed = true
        stopListening()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
