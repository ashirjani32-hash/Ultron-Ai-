package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.UltronLocalConfig
import com.example.data.local.UltronLocalStore
import com.example.data.model.BlueprintData
import com.example.data.model.CommandLog
import com.example.data.model.HologramProject
import com.example.data.model.UiState
import com.example.data.model.UltronSettings
import com.example.data.repository.UltronFirestoreRepository
import com.example.engine.OfflineCoreEngine
import com.example.engine.UltronAiEngine
import com.example.engine.UltronDeviceController
import com.example.engine.UltronFileVault
import com.example.engine.UltronMacro
import com.example.engine.UltronMemoryEngine
import com.example.engine.UltronSensorEngine
import com.example.engine.UltronVoiceEngine
import com.example.engine.VaultFile
import com.example.engine.VoiceCaptureMode
import com.example.engine.WebPageResult
import com.example.engine.WebReaderEngine
import com.example.service.ScreenControlAction
import com.example.service.UltronAccessibilityService
import com.example.ui.components.renderBlueprintToBitmap
import com.example.ui.theme.UltronPalettes
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "UltronViewModel"

class UltronViewModel(
    appContext: Context,
    private val repository: UltronFirestoreRepository,
    private val currentUserId: String
) : ViewModel() {

    private val localStore = UltronLocalStore(appContext)
    private val aiEngine = UltronAiEngine()
    private val webEngine = WebReaderEngine()
    val deviceController = UltronDeviceController(appContext)
    val fileVault = UltronFileVault(appContext)
    val memoryEngine = UltronMemoryEngine(fileVault)
    val sensorEngine = UltronSensorEngine(appContext)
    val voiceEngine = UltronVoiceEngine(appContext)

    val localConfig: StateFlow<UltronLocalConfig> = localStore.localConfigFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UltronLocalConfig())

    val settings: StateFlow<UltronSettings> = repository.observeSettings(currentUserId)
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing UltronSettings", fsErr ?: error)
            _bannerMessage.value = (fsErr ?: error).message ?: "Settings sync paused."
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UltronSettings(userId = currentUserId))

    val projectsState: StateFlow<UiState<List<HologramProject>>> = repository.observeProjects(currentUserId)
        .map<List<HologramProject>, UiState<List<HologramProject>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing HologramProjects", fsErr ?: error)
            emit(UiState.Error((fsErr ?: error).message ?: "Failed to load blueprints"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val commandLogs: StateFlow<List<CommandLog>> = repository.observeCommands(currentUserId)
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing CommandLogs", fsErr ?: error)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val voiceCaptureMode: StateFlow<VoiceCaptureMode> = voiceEngine.captureMode
    val isMicLockedOn: StateFlow<Boolean> = voiceEngine.isMicLockedOn
    val voiceRmsLevel: StateFlow<Float> = voiceEngine.rmsLevel
    val livePartialTranscript: StateFlow<String> = voiceEngine.livePartialTranscript
    val voiceStatusMessage: StateFlow<String> = voiceEngine.voiceStatusMessage

    private val _activeProject = MutableStateFlow<HologramProject?>(null)
    val activeProject: StateFlow<HologramProject?> = _activeProject.asStateFlow()

    private val _activeBlueprint = MutableStateFlow<BlueprintData?>(null)
    val activeBlueprint: StateFlow<BlueprintData?> = _activeBlueprint.asStateFlow()

    private val _activeGeometryType = MutableStateFlow("CUBE_CORE")
    val activeGeometryType: StateFlow<String> = _activeGeometryType.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isNetworkOnline = MutableStateFlow(deviceController.isNetworkOnline())
    val isNetworkOnline: StateFlow<Boolean> = _isNetworkOnline.asStateFlow()

    private val _webPageResult = MutableStateFlow<WebPageResult?>(null)
    val webPageResult: StateFlow<WebPageResult?> = _webPageResult.asStateFlow()

    private val _currentVaultPath = MutableStateFlow("")
    val currentVaultPath: StateFlow<String> = _currentVaultPath.asStateFlow()

    private val _vaultFiles = MutableStateFlow<List<VaultFile>>(emptyList())
    val vaultFiles: StateFlow<List<VaultFile>> = _vaultFiles.asStateFlow()

    private val _memoryFacts = MutableStateFlow<List<String>>(emptyList())
    val memoryFacts: StateFlow<List<String>> = _memoryFacts.asStateFlow()

    private val _savedMacros = MutableStateFlow<List<UltronMacro>>(emptyList())
    val savedMacros: StateFlow<List<UltronMacro>> = _savedMacros.asStateFlow()

    private val chatHistory = mutableListOf<Content>()

    init {
        viewModelScope.launch {
            repository.ensureSettingsInitialized(currentUserId)
        }
        viewModelScope.launch {
            settings.collect { s ->
                voiceEngine.wakeWord = s.wakeWord
                voiceEngine.noiseGateLevel = s.noiseGateLevel.toInt()
                voiceEngine.silentMicFeedback = s.silentMicFeedback
                voiceEngine.wakeWordStandbyEnabled = s.wakeWordEnabled
                localStore.mirrorRuntimeSettings(
                    overlayOpacityPercent = s.overlayOpacityPercent.toInt(),
                    silentMicFeedback = s.silentMicFeedback,
                    wakeWordEnabled = s.wakeWordEnabled,
                    wakeWord = s.wakeWord,
                    noiseGateLevel = s.noiseGateLevel.toInt(),
                    hologramTheme = s.hologramTheme,
                    rotationSpeed = s.rotationSpeed.toFloat(),
                    alwaysOnLockscreen = s.alwaysOnLockscreen
                )
            }
        }
        viewModelScope.launch {
            localConfig.collect { cfg ->
                voiceEngine.ttsEnabled = cfg.ttsVoiceEnabled
                sensorEngine.updateModes(cfg.airWaveWakeEnabled, cfg.motionSentryEnabled)
            }
        }
        sensorEngine.setCallbacks(
            onAirWave = {
                viewModelScope.launch {
                    if (localConfig.value.sleepModeActive) {
                        localStore.setSleepModeActive(false)
                    }
                    voiceEngine.startDirectListen()
                    _bannerMessage.value = "Air-Wave detected — Ultron Mic Locked ON!"
                }
            },
            onMotion = { delta ->
                val alert = "Motion Sentry Alert: Physical device movement detected (${"%.1f".format(delta)} m/s²)."
                _bannerMessage.value = alert
                voiceEngine.speak(alert)
            }
        )
        voiceEngine.setCommandListener { spokenCommand, wasWakeTriggered ->
            submitCommand(spokenCommand, wasWakeTriggered)
        }
        viewModelScope.launch(Dispatchers.IO) {
            fileVault.ensureInitialized()
            _vaultFiles.value = fileVault.listFiles(_currentVaultPath.value)
            _memoryFacts.value = memoryEngine.loadMemoryFacts()
            _savedMacros.value = memoryEngine.loadMacros()
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun refreshNetworkStatus() {
        _isNetworkOnline.value = deviceController.isNetworkOnline()
    }

    fun selectProjectInHologram(project: HologramProject) {
        _activeProject.value = project
        _activeGeometryType.value = project.geometryType
        _activeBlueprint.value = BlueprintData.fromJsonString(project.blueprintJson, project.geometryType)
    }

    fun clearActiveBlueprint() {
        _activeProject.value = null
        _activeBlueprint.value = null
        _activeGeometryType.value = "CUBE_CORE"
    }

    fun cycleGeometryArchetype(type: String) {
        _activeProject.value = null
        _activeBlueprint.value = null
        _activeGeometryType.value = type
    }

    fun toggleSleepMode(sleep: Boolean) {
        viewModelScope.launch {
            localStore.setSleepModeActive(sleep)
            if (sleep) {
                voiceEngine.stopSpeaking()
                _bannerMessage.value = "Ultron dimmed to stealth standby. Say '${settings.value.wakeWord}' to wake."
            } else {
                _bannerMessage.value = "Ultron Core reactivated."
            }
        }
    }

    fun submitCommand(rawInput: String, wasWakeWordTriggered: Boolean = false) {
        val input = rawInput.trim()
        if (input.isBlank()) return
        refreshNetworkStatus()

        viewModelScope.launch {
            val currentSettings = settings.value
            val currentLocal = localConfig.value
            val onlineAvailable = _isNetworkOnline.value &&
                !currentLocal.offlineModeForced &&
                currentSettings.activeProvider != "OFFLINE_CORE"

            if (input.equals("mic off", ignoreCase = true)) {
                _bannerMessage.value = "Microphone unlocked and switched off."
                return@launch
            }

            // If wake word triggered without extra command ("ultron" alone), wake from sleep or greet
            if (wasWakeWordTriggered && input.equals("ultron wake", ignoreCase = true)) {
                if (currentLocal.sleepModeActive) {
                    localStore.setSleepModeActive(false)
                }
                val wakeMsg = "Ultron online. Ready for your command."
                voiceEngine.speak(wakeMsg)
                repository.addCommand(currentUserId, "ULTRON", "DEVICE_ACTION", wakeMsg)
                return@launch
            }

            if (currentLocal.sleepModeActive && wasWakeWordTriggered && !input.lowercase().contains("off")) {
                localStore.setSleepModeActive(false)
            }

            val lower = input.lowercase()

            // 0.5 Hologram Core Archetype Switching
            val coreSwitch = when {
                lower.contains("gyro") || lower.contains("reactor core") -> "GYRO_REACTOR"
                lower.contains("ultron bust") || lower.contains("suit mode") || lower.contains("armor core") -> "ULTRON_BUST"
                lower.contains("cube core") || lower.contains("reset core") -> "CUBE_CORE"
                else -> null
            }
            if (coreSwitch != null && (lower.contains("switch") || lower.contains("mode") || lower.contains("show") || lower.contains("core"))) {
                cycleGeometryArchetype(coreSwitch)
                val msg = "Hologram Core shifted to $coreSwitch."
                repository.addCommand(currentUserId, "ULTRON", "DEVICE_ACTION", msg)
                voiceEngine.speak(msg)
                return@launch
            }

            // 0.75 Persistent Operator Memory & Self-Evolving Macro Skills
            if (lower.startsWith("remember that ") || lower.startsWith("remember ") || lower.startsWith("yaad rakhna ")) {
                val fact = input.replace(Regex("^(remember that|remember|yaad rakhna)\\s+", RegexOption.IGNORE_CASE), "").trim()
                if (fact.isNotBlank()) {
                    val updated = withContext(Dispatchers.IO) { memoryEngine.addMemoryFact(fact) }
                    _memoryFacts.value = updated
                    val msg = "Stored in Ultron Operator Memory: '$fact'."
                    repository.addCommand(currentUserId, "USER", "DEVICE_ACTION", input)
                    repository.addCommand(currentUserId, "ULTRON", "DEVICE_ACTION", msg)
                    voiceEngine.speak(msg)
                    _bannerMessage.value = msg
                    return@launch
                }
            }

            val teachMacroMatch = Regex("^(?:teach|save|create)\\s+macro\\s+([^:]+):\\s*(.+)$", RegexOption.IGNORE_CASE).find(input)
            if (teachMacroMatch != null) {
                val macroName = teachMacroMatch.groupValues[1].trim()
                val rawSteps = teachMacroMatch.groupValues[2].split(Regex("\\s*(?:and|aur|then|;|,)\\s*", RegexOption.IGNORE_CASE))
                    .map { it.trim() }.filter { it.isNotBlank() }
                if (rawSteps.isNotEmpty()) {
                    val macros = withContext(Dispatchers.IO) { memoryEngine.saveMacro(macroName, rawSteps) }
                    _savedMacros.value = macros
                    val msg = "Macro '$macroName' learned (${rawSteps.size} steps)."
                    repository.addCommand(currentUserId, "USER", "DEVICE_ACTION", input)
                    repository.addCommand(currentUserId, "ULTRON", "DEVICE_ACTION", msg)
                    voiceEngine.speak(msg)
                    _bannerMessage.value = msg
                    return@launch
                }
            }

            val runMacroMatch = Regex("^(?:run|execute|start)\\s+macro\\s+(.+)$", RegexOption.IGNORE_CASE).find(input)
            if (runMacroMatch != null) {
                val macroQuery = runMacroMatch.groupValues[1].trim()
                val found = withContext(Dispatchers.IO) { memoryEngine.findMacro(macroQuery) }
                if (found != null) {
                    repository.addCommand(currentUserId, "USER", "DEVICE_ACTION", input)
                    for (step in found.steps) {
                        submitCommand(step, wasWakeWordTriggered = false)
                        delay(450L)
                    }
                    return@launch
                }
            }

            // 1. Self-Modifying Settings Engine
            val selfMod = OfflineCoreEngine.parseSelfModifyCommand(input, currentSettings)
            if (selfMod != null && (currentSettings.autoSelfModify || selfMod.localSleepToggle != null)) {
                selfMod.localSleepToggle?.let { localStore.setSleepModeActive(it) }
                selfMod.localOfflineToggle?.let { localStore.setOfflineModeForced(it) }
                selfMod.localOverlayToggle?.let { localStore.setBackgroundOverlayEnabled(it) }
                if (selfMod.updates.isNotEmpty()) {
                    repository.updateSettings(currentUserId, selfMod.updates)
                }
                repository.addCommand(currentUserId, "USER", "DEVICE_ACTION", input)
                repository.addCommand(currentUserId, "ULTRON", "DEVICE_ACTION", selfMod.confirmationMessage)
                if (selfMod.localSleepToggle != true) {
                    voiceEngine.speak(selfMod.confirmationMessage)
                }
                _bannerMessage.value = selfMod.confirmationMessage
                return@launch
            }

            // 1.5 Autonomous Multi-Step Screen Agent ("auto ...", "automate ...", "open X and search/tap Y")
            val isExplicitAuto = lower.startsWith("auto ") || lower.startsWith("automate ") ||
                lower.startsWith("agent ") ||
                (lower.startsWith("open ") && (lower.contains(" and search ") || lower.contains(" and tap ") || lower.contains(" and type ") || lower.contains(" aur search ")))
            if (isExplicitAuto) {
                val goal = input.replace(Regex("^(auto|automate|agent)\\s+", RegexOption.IGNORE_CASE), "").trim()
                executeAutonomousScreenTask(goal, currentSettings, currentLocal, onlineAvailable)
                return@launch
            }

            // 1.8 Compound Parallel Device Directives (e.g. "turn on flashlight and tell battery")
            val compoundParts = splitCompoundDeviceDirectives(input)
            if (compoundParts.size > 1) {
                repository.addCommand(currentUserId, "USER", "DEVICE_ACTION", input)
                val outputs = mutableListOf<String>()
                for (part in compoundParts) {
                    val res = deviceController.tryHandleDeviceCommand(part)
                    if (res != null && res.handled) {
                        outputs.add(res.message)
                    } else {
                        val fileResPart = withContext(Dispatchers.IO) { fileVault.tryHandleFileCommand(part) }
                        if (fileResPart != null) outputs.add(fileResPart)
                        else outputs.add(OfflineCoreEngine.answerOffline(part))
                    }
                    delay(200L)
                }
                val combined = outputs.joinToString("\n• ", prefix = "Parallel Dispatch Completed:\n• ")
                repository.addCommand(currentUserId, "ULTRON", "DEVICE_ACTION", combined)
                voiceEngine.speak(combined)
                return@launch
            }

            // 2. Device Hardware & Accessibility Control
            val deviceRes = deviceController.tryHandleDeviceCommand(input)
            if (deviceRes != null && deviceRes.handled) {
                deviceRes.openSettingsAction?.let { action ->
                    if (action == android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION) {
                        deviceController.openOverlayPermissionSettings()
                    } else {
                        deviceController.openSystemSettings(action)
                    }
                }
                repository.addCommand(currentUserId, "USER", "DEVICE_ACTION", input)
                repository.addCommand(currentUserId, "ULTRON", "DEVICE_ACTION", deviceRes.message)
                voiceEngine.speak(deviceRes.message)
                _bannerMessage.value = deviceRes.message
                return@launch
            }

            // 3. Workspace File Vault Commands
            val fileRes = withContext(Dispatchers.IO) {
                fileVault.ensureInitialized()
                fileVault.tryHandleFileCommand(input)
            }
            if (fileRes != null) {
                refreshVaultFiles()
                repository.addCommand(currentUserId, "USER", "DEVICE_ACTION", input)
                repository.addCommand(currentUserId, "ULTRON", "DEVICE_ACTION", fileRes)
                voiceEngine.speak(fileRes)
                return@launch
            }

            // 4. Web Search / Website Reader Commands
            if (lower.startsWith("search ") || lower.startsWith("web ") ||
                lower.startsWith("read website ") || lower.startsWith("open website ") ||
                lower.contains("website khol") || lower.contains("read page ")
            ) {
                handleWebCommand(input, currentSettings, currentLocal, onlineAvailable)
                return@launch
            }

            // 5. 3D Hologram Project Blueprint Creation
            val isProjectRequest = lower.contains("project bana") ||
                lower.contains("create project") ||
                lower.contains("build a ") ||
                lower.contains("design a ") ||
                lower.contains("3d blueprint") ||
                lower.contains("hologram project") ||
                lower.contains("make a blueprint")
            if (isProjectRequest) {
                create3DProjectBlueprint(input, currentSettings, currentLocal, onlineAvailable)
                return@launch
            }

            // 6. Online Gemini / Custom API Key / Offline Core Neural Response
            repository.addCommand(
                currentUserId,
                role = "USER",
                mode = resolveLogMode(currentSettings, currentLocal, onlineAvailable),
                content = input
            )

            if (!onlineAvailable) {
                val offlineReply = OfflineCoreEngine.answerOffline(input)
                repository.addCommand(currentUserId, "ULTRON", "OFFLINE_CORE", offlineReply)
                voiceEngine.speak(offlineReply)
                return@launch
            }

            _isThinking.value = true
            _streamingReply.value = ""
            try {
                val modeLabel = if (currentSettings.activeProvider == "CUSTOM_API_KEY" && currentLocal.customApiKey.isNotBlank()) {
                    "CUSTOM_KEY"
                } else {
                    "ONLINE_GEMINI"
                }
                val memCtx = withContext(Dispatchers.IO) { memoryEngine.buildContextPrompt() }
                val reply = aiEngine.streamAssistantReply(
                    prompt = input,
                    history = chatHistory.toList(),
                    activeProvider = currentSettings.activeProvider,
                    localConfig = currentLocal,
                    memoryContext = memCtx,
                    onPartialText = { partial -> _streamingReply.value = partial }
                )
                chatHistory.add(content("user") { text(input) })
                chatHistory.add(content("model") { text(reply) })
                if (chatHistory.size > 16) {
                    chatHistory.removeAt(0)
                    chatHistory.removeAt(0)
                }
                repository.addCommand(currentUserId, "ULTRON", modeLabel, reply)
                voiceEngine.speak(reply)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI inference failed", e)
                val errText = e.localizedMessage ?: "Neural cloud request failed."
                _bannerMessage.value = errText
                repository.addCommand(
                    currentUserId,
                    "SYSTEM",
                    "ONLINE_GEMINI",
                    "Cloud Error: $errText\n\nOffline Fallback:\n${OfflineCoreEngine.answerOffline(input)}"
                )
            } finally {
                _isThinking.value = false
                _streamingReply.value = ""
            }
        }
    }

    fun create3DProjectBlueprint(
        prompt: String,
        currentSettings: UltronSettings = settings.value,
        currentLocal: UltronLocalConfig = localConfig.value,
        onlineAvailable: Boolean = _isNetworkOnline.value && !currentLocal.offlineModeForced && currentSettings.activeProvider != "OFFLINE_CORE"
    ) {
        viewModelScope.launch {
            _isThinking.value = true
            _streamingReply.value = "Synthesizing 3D Hologram Blueprint..."
            repository.addCommand(currentUserId, "USER", "ONLINE_GEMINI", "Build 3D Blueprint: $prompt")
            try {
                val bundle = if (onlineAvailable) {
                    aiEngine.generate3DBlueprint(prompt, currentSettings.activeProvider, currentLocal)
                } else {
                    val offlineBp = OfflineCoreEngine.synthesizeOfflineBlueprint(prompt)
                    com.example.engine.GeneratedBlueprintBundle(
                        title = offlineBp.title,
                        category = "HARDWARE",
                        summary = offlineBp.technicalSpec,
                        geometryType = offlineBp.geometryType,
                        blueprintData = offlineBp
                    )
                }

                val palette = UltronPalettes.fromId(currentSettings.hologramTheme)
                val jsonStr = bundle.blueprintData.toJsonString()
                val newProj = HologramProject(
                    userId = currentUserId,
                    title = bundle.title,
                    prompt = prompt,
                    category = bundle.category,
                    summary = bundle.summary,
                    geometryType = bundle.geometryType,
                    blueprintJson = jsonStr,
                    primaryColorHex = palette.primaryHex,
                    accentColorHex = palette.secondaryHex,
                    savedToGallery = false
                )
                val saveRes = repository.saveProject(currentUserId, newProj)
                val docId = saveRes.getOrElse { "" }
                val finalizedProject = newProj.copy(id = docId)

                _activeProject.value = finalizedProject
                _activeBlueprint.value = bundle.blueprintData
                _activeGeometryType.value = bundle.geometryType

                withContext(Dispatchers.IO) {
                    fileVault.ensureInitialized()
                    fileVault.saveBlueprintJsonFile(bundle.title, jsonStr)
                }
                refreshVaultFiles()

                val msg = "3D Blueprint '${bundle.title}' projected onto central hologram (${bundle.blueprintData.vertices.size} vertices, ${bundle.blueprintData.edges.size} vectors). ${bundle.summary}"
                repository.addCommand(
                    currentUserId,
                    "ULTRON",
                    if (onlineAvailable) "ONLINE_GEMINI" else "OFFLINE_CORE",
                    msg,
                    projectId = docId.ifBlank { null }
                )
                voiceEngine.speak(msg)
                _bannerMessage.value = "3D Blueprint '${bundle.title}' created & synced!"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "3D Blueprint creation failed", e)
                val errMsg = e.localizedMessage ?: "Blueprint synthesis failed."
                _bannerMessage.value = errMsg
                repository.addCommand(currentUserId, "SYSTEM", "ONLINE_GEMINI", "Blueprint Error: $errMsg")
            } finally {
                _isThinking.value = false
                _streamingReply.value = ""
            }
        }
    }

    fun exportProjectToGallery(project: HologramProject) {
        viewModelScope.launch {
            val bp = BlueprintData.fromJsonString(project.blueprintJson, project.geometryType)
            val palette = UltronPalettes.fromId(settings.value.hologramTheme)
            val bitmap = renderBlueprintToBitmap(
                title = project.title,
                category = project.category,
                summary = project.summary,
                blueprint = bp,
                palette = palette
            )
            val res = deviceController.saveBitmapToGallery(bitmap, project.title)
            res.onSuccess { msg ->
                if (project.id.isNotBlank()) {
                    repository.markProjectSavedToGallery(currentUserId, project.id, true)
                }
                _bannerMessage.value = msg
            }.onFailure { err ->
                _bannerMessage.value = "Gallery export failed: ${err.localizedMessage}"
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(currentUserId, projectId).onSuccess {
                if (_activeProject.value?.id == projectId) {
                    clearActiveBlueprint()
                }
                _bannerMessage.value = "Blueprint deleted from cloud gallery."
            }.onFailure { err ->
                _bannerMessage.value = "Delete failed: ${err.localizedMessage}"
            }
        }
    }

    fun searchOrReadWebsite(urlOrQuery: String) {
        viewModelScope.launch {
            handleWebCommand(
                "read website $urlOrQuery",
                settings.value,
                localConfig.value,
                _isNetworkOnline.value && !localConfig.value.offlineModeForced
            )
        }
    }

    private suspend fun handleWebCommand(
        rawInput: String,
        currentSettings: UltronSettings,
        currentLocal: UltronLocalConfig,
        onlineAvailable: Boolean
    ) {
        val query = rawInput
            .replace(Regex("^(search|web|read website|open website|read page|website kholo)\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
        if (query.isBlank()) return

        repository.addCommand(currentUserId, "USER", "WEB_READER", rawInput)
        if (!onlineAvailable) {
            val offlineMsg = "Internet offline: Unable to fetch live webpage '$query'."
            repository.addCommand(currentUserId, "SYSTEM", "OFFLINE_CORE", offlineMsg)
            _bannerMessage.value = offlineMsg
            return
        }

        _isThinking.value = true
        _streamingReply.value = "Scanning web node: $query..."
        try {
            val page = webEngine.fetchAndExtractPage(query)
            _webPageResult.value = page
            if (!page.success) {
                val err = "Web fetch failed (${page.url}): ${page.error}"
                repository.addCommand(currentUserId, "SYSTEM", "WEB_READER", err)
                _bannerMessage.value = err
                return
            }

            val summaryPrompt = """
                Summarize and read the key information from this webpage cleanly for the user:
                Title: ${page.title}
                URL: ${page.url}
                Content:
                ${page.cleanText.take(3500)}
            """.trimIndent()

            val summary = aiEngine.streamAssistantReply(
                prompt = summaryPrompt,
                history = emptyList(),
                activeProvider = currentSettings.activeProvider,
                localConfig = currentLocal,
                onPartialText = { _streamingReply.value = it }
            )
            repository.addCommand(currentUserId, "ULTRON", "WEB_READER", "[${page.title}]\n$summary")
            voiceEngine.speak(summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Web reader failed", e)
            _bannerMessage.value = e.localizedMessage ?: "Web analysis failed."
        } finally {
            _isThinking.value = false
            _streamingReply.value = ""
        }
    }

    fun updateRemoteSettings(updates: Map<String, Any>) {
        viewModelScope.launch {
            repository.updateSettings(currentUserId, updates).onFailure { err ->
                _bannerMessage.value = "Settings update error: ${err.localizedMessage}"
            }
        }
    }

    fun saveCustomApiConfig(
        apiKey: String,
        preset: String,
        modelName: String,
        endpointUrl: String
    ) {
        viewModelScope.launch {
            localStore.saveCustomApiConfig(apiKey, preset, modelName, endpointUrl)
            repository.updateSettings(
                currentUserId,
                mapOf("customEndpoint" to endpointUrl.trim().take(300))
            )
            _bannerMessage.value = "Custom Free API Key configuration saved securely on device."
        }
    }

    fun setOfflineModeForced(forced: Boolean) {
        viewModelScope.launch {
            localStore.setOfflineModeForced(forced)
            val provider = if (forced) "OFFLINE_CORE" else "GEMINI_FIREBASE"
            repository.updateSettings(currentUserId, mapOf("activeProvider" to provider))
        }
    }

    fun setBackgroundOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            localStore.setBackgroundOverlayEnabled(enabled)
        }
    }

    fun setTtsVoiceEnabled(enabled: Boolean) {
        viewModelScope.launch {
            localStore.setTtsVoiceEnabled(enabled)
            if (!enabled) voiceEngine.stopSpeaking()
        }
    }

    fun setAirWaveWakeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            localStore.setAirWaveWakeEnabled(enabled)
        }
    }

    fun setMotionSentryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            localStore.setMotionSentryEnabled(enabled)
        }
    }

    fun deleteMemoryFact(index: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            _memoryFacts.value = memoryEngine.deleteMemoryFact(index)
        }
    }

    private fun splitCompoundDeviceDirectives(input: String): List<String> {
        val parts = input.split(Regex("\\s+(?:and|aur|&|;)\\s+", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (parts.size < 2) return listOf(input)
        val allActionable = parts.all { p ->
            val l = p.lowercase()
            l.contains("flashlight") || l.contains("torch") || l.contains("volume") ||
                l.contains("battery") || l.contains("status") || l.contains("open ") ||
                l.contains("scroll") || l.contains("tap ") || l.contains("back") ||
                l.contains("home") || l.contains("wifi") || l.contains("bluetooth") ||
                l.contains("alarm") || l.contains("list files") || l.contains("read screen")
        }
        return if (allActionable) parts else listOf(input)
    }

    private suspend fun executeAutonomousScreenTask(
        goal: String,
        currentSettings: UltronSettings,
        currentLocal: UltronLocalConfig,
        onlineAvailable: Boolean
    ) {
        val svc = UltronAccessibilityService.instance
        repository.addCommand(currentUserId, "USER", "DEVICE_ACTION", "Autonomous Agent: $goal")
        if (svc == null) {
            val msg = "Enable 'Ultron AI Screen Control' in Accessibility Settings so Ultron can autonomously operate apps and your screen."
            deviceController.openAccessibilitySettings()
            repository.addCommand(currentUserId, "SYSTEM", "DEVICE_ACTION", msg)
            voiceEngine.speak(msg)
            return
        }

        if (!onlineAvailable) {
            // Deterministic offline multi-step fallback for "open <app> and search/type <text>"
            val openMatch = Regex("^open\\s+(.+?)\\s+(?:and|aur)\\s+(?:search|type)\\s+(.+)$", RegexOption.IGNORE_CASE).find(goal)
            if (openMatch != null) {
                val app = openMatch.groupValues[1].trim()
                val text = openMatch.groupValues[2].trim()
                val launchMsg = deviceController.launchAppByName(app)
                delay(1500L)
                val typed = svc.typeTextIntoFocusedOrBestField(text, "search")
                val msg = "$launchMsg ${if (typed) "Typed '$text'." else "Ready in $app."}"
                repository.addCommand(currentUserId, "ULTRON", "DEVICE_ACTION", msg)
                voiceEngine.speak(msg)
                return
            }
            val msg = "Autonomous multi-step AI planning requires online mode. Direct device actions (tap, type, swipe, scroll, open app) still work offline!"
            repository.addCommand(currentUserId, "SYSTEM", "OFFLINE_CORE", msg)
            voiceEngine.speak(msg)
            return
        }

        _isThinking.value = true
        val stepLog = mutableListOf<String>()
        try {
            for (step in 0 until 6) {
                _streamingReply.value = "Autonomous Agent Step ${step + 1}/6: Inspecting screen..."
                val pkg = svc.getActivePackageName()
                val nodes = svc.inspectScreenUiTree()
                val uiText = svc.formatUiTreeForAgent(nodes)
                val decision = aiEngine.planNextUiAction(
                    goal = goal,
                    packageName = pkg,
                    uiTreeSummary = uiText,
                    stepIndex = step,
                    activeProvider = currentSettings.activeProvider,
                    localConfig = currentLocal
                )
                stepLog.add("Step ${step + 1}: ${decision.action} (${decision.reason})")
                _streamingReply.value = stepLog.joinToString("\n")

                when (decision.action) {
                    "LAUNCH_APP" -> deviceController.launchAppByName(decision.targetText)
                    "TAP_INDEX" -> svc.tapNodeByIndex(decision.nodeIndex)
                    "TAP_TEXT" -> svc.tapNodeByText(decision.targetText)
                    "TYPE_TEXT" -> svc.typeTextIntoFocusedOrBestField(decision.inputText, decision.targetText.ifBlank { null })
                    "SWIPE" -> svc.swipeDirection(decision.direction)
                    "SCROLL_DOWN" -> svc.executeAction(ScreenControlAction.SCROLL_DOWN)
                    "SCROLL_UP" -> svc.executeAction(ScreenControlAction.SCROLL_UP)
                    "BACK" -> svc.executeAction(ScreenControlAction.BACK)
                    "HOME" -> svc.executeAction(ScreenControlAction.HOME)
                    "DONE", "FAIL" -> break
                }
                delay(1100L)
            }
            val finalMsg = "Autonomous task finished:\n${stepLog.joinToString("\n")}"
            repository.addCommand(currentUserId, "ULTRON", "DEVICE_ACTION", finalMsg)
            voiceEngine.speak(stepLog.lastOrNull() ?: "Autonomous task complete.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val err = "Autonomous agent error: ${e.localizedMessage}"
            repository.addCommand(currentUserId, "SYSTEM", "DEVICE_ACTION", err)
            _bannerMessage.value = err
        } finally {
            _isThinking.value = false
            _streamingReply.value = ""
        }
    }

    // File Vault UI Actions (offloaded to Dispatchers.IO)
    fun refreshVaultFiles(subPath: String = _currentVaultPath.value) {
        _currentVaultPath.value = subPath
        viewModelScope.launch(Dispatchers.IO) {
            fileVault.ensureInitialized()
            _vaultFiles.value = fileVault.listFiles(subPath)
        }
    }

    suspend fun readVaultFileAsync(relativePath: String): String = withContext(Dispatchers.IO) {
        fileVault.ensureInitialized()
        fileVault.readFile(relativePath)
    }

    fun createVaultFile(name: String, content: String) {
        val prefix = _currentVaultPath.value.trim('/')
        val fullPath = if (prefix.isBlank()) name else "$prefix/$name"
        viewModelScope.launch(Dispatchers.IO) {
            fileVault.ensureInitialized()
            fileVault.createFile(fullPath, content)
            _vaultFiles.value = fileVault.listFiles(_currentVaultPath.value)
        }
    }

    fun createVaultFolder(name: String) {
        val prefix = _currentVaultPath.value.trim('/')
        val fullPath = if (prefix.isBlank()) name else "$prefix/$name"
        viewModelScope.launch(Dispatchers.IO) {
            fileVault.ensureInitialized()
            fileVault.createFolder(fullPath)
            _vaultFiles.value = fileVault.listFiles(_currentVaultPath.value)
        }
    }

    fun moveOrRenameVaultFile(fromRelative: String, toRelative: String) {
        viewModelScope.launch(Dispatchers.IO) {
            fileVault.ensureInitialized()
            if (fileVault.moveOrRenameFile(fromRelative, toRelative)) {
                _vaultFiles.value = fileVault.listFiles(_currentVaultPath.value)
                _bannerMessage.value = "Moved $fromRelative → $toRelative"
            } else {
                _bannerMessage.value = "Move failed for $fromRelative"
            }
        }
    }

    fun deleteVaultFile(relativePath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            fileVault.ensureInitialized()
            if (fileVault.deleteFile(relativePath)) {
                _vaultFiles.value = fileVault.listFiles(_currentVaultPath.value)
                _bannerMessage.value = "Deleted $relativePath"
            }
        }
    }

    fun deleteCommandLog(commandId: String) {
        viewModelScope.launch {
            repository.deleteCommand(currentUserId, commandId)
        }
    }

    private fun resolveLogMode(
        s: UltronSettings,
        local: UltronLocalConfig,
        online: Boolean
    ): String = when {
        !online -> "OFFLINE_CORE"
        s.activeProvider == "CUSTOM_API_KEY" && local.customApiKey.isNotBlank() -> "CUSTOM_KEY"
        else -> "ONLINE_GEMINI"
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.destroy()
        sensorEngine.destroy()
    }
}
