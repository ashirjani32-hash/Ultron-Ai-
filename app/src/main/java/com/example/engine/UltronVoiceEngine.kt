package com.example.engine

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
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

    private val _captureMode = MutableStateFlow(VoiceCaptureMode.IDLE)
    val captureMode: StateFlow<VoiceCaptureMode> = _captureMode.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _livePartialTranscript = MutableStateFlow("")
    val livePartialTranscript: StateFlow<String> = _livePartialTranscript.asStateFlow()

    var wakeWord: String = "ultron"
    var noiseGateLevel: Int = 45
    var silentMicFeedback: Boolean = true
    var ttsEnabled: Boolean = true

    private var onCommandRecognized: ((String, Boolean) -> Unit)? = null
    private var peakRmsDuringUtterance = 0f
    private var savedNotificationVolume: Int? = null
    private var savedSystemVolume: Int? = null

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                tts?.setPitch(0.92f)
                tts?.setSpeechRate(1.04f)
                ttsReady = true
            }
        }
    }

    fun setCommandListener(listener: (command: String, wasWakeWordTriggered: Boolean) -> Unit) {
        onCommandRecognized = listener
    }

    fun speak(text: String) {
        if (!ttsEnabled || !ttsReady || text.isBlank()) return
        val clean = text.replace(Regex("[*#`•]"), " ").take(750)
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "ultron_utt_${System.currentTimeMillis()}")
    }

    fun stopSpeaking() {
        tts?.stop()
    }

    fun startWakeStandby() {
        mainHandler.post {
            _captureMode.value = VoiceCaptureMode.WAKE_STANDBY
            startRecognizerInternal()
        }
    }

    fun startDirectListen() {
        mainHandler.post {
            stopSpeaking()
            _captureMode.value = VoiceCaptureMode.DIRECT_COMMAND
            startRecognizerInternal()
        }
    }

    fun stopListening() {
        mainHandler.post {
            _captureMode.value = VoiceCaptureMode.IDLE
            _rmsLevel.value = 0f
            _livePartialTranscript.value = ""
            try {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            } catch (_: Exception) {
            }
            speechRecognizer = null
            restoreMutedStreams()
        }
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
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            Log.w("UltronVoice", "SpeechRecognizer unavailable on this device.")
            _captureMode.value = VoiceCaptureMode.IDLE
            return
        }

        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        peakRmsDuringUtterance = 0f
        suppressBeepIfConfigured()

        val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                mainHandler.postDelayed({ restoreMutedStreams() }, 350L)
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                // rmsdB typically ranges -2..12; normalize 0..1
                val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _rmsLevel.value = norm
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
                if (_captureMode.value == VoiceCaptureMode.WAKE_STANDBY) {
                    val delay = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 900L else 450L
                    mainHandler.postDelayed({
                        if (_captureMode.value == VoiceCaptureMode.WAKE_STANDBY) {
                            startRecognizerInternal()
                        }
                    }, delay)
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

                val minEnergyRequired = (noiseGateLevel / 100f) * 0.42f
                val passedNoiseGate = peakRmsDuringUtterance >= minEnergyRequired || mode == VoiceCaptureMode.DIRECT_COMMAND

                if (spoken.isNotBlank() && passedNoiseGate) {
                    if (mode == VoiceCaptureMode.DIRECT_COMMAND) {
                        _captureMode.value = VoiceCaptureMode.IDLE
                        onCommandRecognized?.invoke(spoken, false)
                    } else if (mode == VoiceCaptureMode.WAKE_STANDBY) {
                        val stripped = extractWakeCommand(spoken)
                        if (stripped != null) {
                            onCommandRecognized?.invoke(stripped.ifBlank { "ultron wake" }, true)
                        }
                    }
                }

                if (_captureMode.value == VoiceCaptureMode.WAKE_STANDBY) {
                    mainHandler.postDelayed({
                        if (_captureMode.value == VoiceCaptureMode.WAKE_STANDBY) {
                            startRecognizerInternal()
                        }
                    }, 320L)
                } else {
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
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
        }
        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            restoreMutedStreams()
            Log.e("UltronVoice", "startListening failed", e)
            _captureMode.value = VoiceCaptureMode.IDLE
        }
    }

    private fun extractWakeCommand(spoken: String): String? {
        val lower = spoken.lowercase()
        val aliases = listOf(wakeWord.lowercase(), "ultron", "altron", "ultran", "electronic", "tron")
            .filter { it.isNotBlank() }
            .distinct()
        val matchedAlias = aliases.firstOrNull { alias ->
            Regex("\\b${Regex.escape(alias)}\\b").containsMatchIn(lower)
        } ?: return null
        val idx = lower.indexOf(matchedAlias)
        return spoken.substring(idx + matchedAlias.length).trim(' ', ',', '.', ':', ';')
    }

    fun destroy() {
        stopListening()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
