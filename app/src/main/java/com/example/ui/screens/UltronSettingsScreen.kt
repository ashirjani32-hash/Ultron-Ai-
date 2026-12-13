package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.UltronOverlayService
import com.example.ui.auth.signOutUser
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloPanelDark
import com.example.ui.theme.LocalHologramPalette
import com.example.ui.theme.StatusOffline
import com.example.ui.theme.StatusOnline
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UltronPalettes
import com.example.ui.theme.VoidBlack
import com.example.ui.viewmodel.UltronViewModel

@Composable
fun UltronSettingsScreen(
    viewModel: UltronViewModel,
    hasMicPermission: Boolean,
    hasNotifPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onRequestNotifPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val palette = LocalHologramPalette.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val localConfig by viewModel.localConfig.collectAsStateWithLifecycle()
    val memoryFacts by viewModel.memoryFacts.collectAsStateWithLifecycle()
    val savedMacros by viewModel.savedMacros.collectAsStateWithLifecycle()
    val isOverlayServiceRunning by UltronOverlayService.isOverlayActive.collectAsStateWithLifecycle()

    var hasOverlayPerm by remember { mutableStateOf(viewModel.deviceController.hasOverlayPermission()) }
    var hasA11yPerm by remember { mutableStateOf(viewModel.deviceController.isAccessibilityReady()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPerm = viewModel.deviceController.hasOverlayPermission()
                hasA11yPerm = viewModel.deviceController.isAccessibilityReady()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var customKeyDraft by remember(localConfig.customApiKey) { mutableStateOf(localConfig.customApiKey) }
    var customPresetDraft by remember(localConfig.customProviderPreset) { mutableStateOf(localConfig.customProviderPreset) }
    var customModelDraft by remember(localConfig.customModelName) { mutableStateOf(localConfig.customModelName) }
    var customUrlDraft by remember(localConfig.customEndpointUrl) { mutableStateOf(localConfig.customEndpointUrl) }
    var wakeWordDraft by remember(settings.wakeWord) { mutableStateOf(settings.wakeWord) }
    var opacitySlider by remember(settings.overlayOpacityPercent) { mutableFloatStateOf(settings.overlayOpacityPercent.toFloat()) }
    var noiseSlider by remember(settings.noiseGateLevel) { mutableFloatStateOf(settings.noiseGateLevel.toFloat()) }
    var speedSlider by remember(settings.rotationSpeed) { mutableFloatStateOf(settings.rotationSpeed.toFloat()) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(VoidBlack, DeepObsidian, VoidBlack)))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "ULTRON MATRIX CONTROL",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.glow
        )
        Text(
            text = "System Permissions, 50% Floating Hologram, Wake-Word Noise Gate, Free API Key, and Self-Modification.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )

        // 1. Permissions Matrix
        SectionCard(title = "SYSTEM ACCESS & PERMISSIONS") {
            PermissionRow(
                icon = Icons.Default.Mic,
                title = "Microphone (Wake-Word 'Ultron')",
                granted = hasMicPermission,
                onGrant = onRequestMicPermission
            )
            PermissionRow(
                icon = Icons.Default.Notifications,
                title = "Always-On Foreground Core",
                granted = hasNotifPermission,
                onGrant = onRequestNotifPermission
            )
            PermissionRow(
                icon = Icons.Default.Layers,
                title = "Floating 50% Hologram Overlay",
                granted = hasOverlayPerm,
                onGrant = { viewModel.deviceController.openOverlayPermissionSettings() }
            )
            PermissionRow(
                icon = Icons.Default.AccessibilityNew,
                title = "Screen Control & Reader (Accessibility)",
                granted = hasA11yPerm,
                onGrant = { viewModel.deviceController.openAccessibilitySettings() }
            )
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    hasOverlayPerm = viewModel.deviceController.hasOverlayPermission()
                    hasA11yPerm = viewModel.deviceController.isAccessibilityReady()
                },
                border = BorderStroke(1.dp, HoloBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Refresh Permission Status")
            }
        }

        // 2. 50% Floating Overlay & Lockscreen Controls
        SectionCard(title = "FLOATING 3D HOLOGRAM & LOCKSCREEN") {
            ToggleRow(
                title = "Show 50% Translucent Hologram on Back",
                subtitle = "Keeps spinning 3D hologram floating when you leave the app",
                checked = localConfig.backgroundOverlayEnabled,
                onCheckedChange = { viewModel.setBackgroundOverlayEnabled(it) }
            )
            ToggleRow(
                title = "Always-On Over Lockscreen",
                subtitle = "Keep Ultron HUD accessible on lock screen",
                checked = settings.alwaysOnLockscreen,
                onCheckedChange = { viewModel.updateRemoteSettings(mapOf("alwaysOnLockscreen" to it)) }
            )
            Text(
                text = "Overlay Visibility: ${opacitySlider.toInt()}% (50% = half-transparent)",
                style = MaterialTheme.typography.labelLarge,
                color = palette.secondary
            )
            Slider(
                value = opacitySlider,
                onValueChange = { opacitySlider = it },
                valueRange = 10f..100f,
                onValueChangeFinished = {
                    viewModel.updateRemoteSettings(mapOf("overlayOpacityPercent" to opacitySlider.toLong()))
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (!hasMicPermission) {
                            onRequestMicPermission()
                        } else if (!viewModel.deviceController.hasOverlayPermission()) {
                            viewModel.deviceController.openOverlayPermissionSettings()
                        } else {
                            UltronOverlayService.startOrUpdate(
                                context = context,
                                opacityPercent = opacitySlider.toInt(),
                                themeId = settings.hologramTheme,
                                showVisual = true
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = VoidBlack),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isOverlayServiceRunning) "Update Overlay" else "Launch 3D Overlay")
                }
                if (isOverlayServiceRunning) {
                    OutlinedButton(
                        onClick = { UltronOverlayService.stop(context) },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    ) {
                        Text("Stop Service", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        // 3. Voice, Wake Word & Noise Filter
        SectionCard(title = "VOICE WAKE-WORD & NOISE FILTER") {
            ToggleRow(
                title = "Always-On Wake Word ('${settings.wakeWord}')",
                subtitle = "Responds only when called by name; ignores ambient speech",
                checked = settings.wakeWordEnabled,
                onCheckedChange = { enabled ->
                    viewModel.updateRemoteSettings(mapOf("wakeWordEnabled" to enabled))
                    if (enabled && hasMicPermission) viewModel.voiceEngine.startWakeStandby()
                    else viewModel.voiceEngine.stopListening()
                }
            )
            ToggleRow(
                title = "Silent Mic Capture (No Beep Sound)",
                subtitle = "Suppresses system notification chime when mic activates",
                checked = settings.silentMicFeedback,
                onCheckedChange = { viewModel.updateRemoteSettings(mapOf("silentMicFeedback" to it)) }
            )
            ToggleRow(
                title = "Ultron Voice Replies (Text-to-Speech)",
                subtitle = "Speak AI replies and website summaries aloud",
                checked = localConfig.ttsVoiceEnabled,
                onCheckedChange = { viewModel.setTtsVoiceEnabled(it) }
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = wakeWordDraft,
                    onValueChange = { wakeWordDraft = it },
                    label = { Text("Wake Word") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val clean = wakeWordDraft.trim().lowercase().take(32).ifBlank { "ultron" }
                        viewModel.updateRemoteSettings(mapOf("wakeWord" to clean))
                    }
                ) { Text("Apply") }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = "Ambient Noise Suppression Gate: ${noiseSlider.toInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = palette.secondary
            )
            Slider(
                value = noiseSlider,
                onValueChange = { noiseSlider = it },
                valueRange = 0f..100f,
                onValueChangeFinished = {
                    viewModel.updateRemoteSettings(mapOf("noiseGateLevel" to noiseSlider.toLong()))
                }
            )
        }

        // 4. AI Engine & Free Custom API Key
        SectionCard(title = "AI CORE & FREE CUSTOM API KEY") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "GEMINI_FIREBASE" to "Firebase Gemini",
                    "CUSTOM_API_KEY" to "Free API Key",
                    "OFFLINE_CORE" to "Offline Core"
                ).forEach { (id, label) ->
                    FilterChip(
                        selected = settings.activeProvider == id,
                        onClick = {
                            viewModel.setOfflineModeForced(id == "OFFLINE_CORE")
                            viewModel.updateRemoteSettings(mapOf("activeProvider" to id))
                        },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = "Optional Free API Key (stays encrypted/local on device; works with Gemini AI Studio, Groq, OpenRouter, or custom OpenAI endpoints):",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("GEMINI_REST", "GROQ", "OPENROUTER", "OPENAI_COMPAT").forEach { preset ->
                    FilterChip(
                        selected = customPresetDraft == preset,
                        onClick = { customPresetDraft = preset },
                        label = { Text(preset.replace("_REST", ""), style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            OutlinedTextField(
                value = customKeyDraft,
                onValueChange = { customKeyDraft = it },
                label = { Text("Paste Free API Key") },
                visualTransformation = PasswordVisualTransformation(),
                leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_api_key_input")
            )
            OutlinedTextField(
                value = customModelDraft,
                onValueChange = { customModelDraft = it },
                label = { Text("Model ID (e.g. gemini-2.5-flash / llama-3.3-70b-versatile)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = customUrlDraft,
                onValueChange = { customUrlDraft = it },
                label = { Text("Custom Endpoint URL (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    viewModel.saveCustomApiConfig(
                        apiKey = customKeyDraft,
                        preset = customPresetDraft,
                        modelName = customModelDraft,
                        endpointUrl = customUrlDraft
                    )
                    if (customKeyDraft.isNotBlank()) {
                        viewModel.setOfflineModeForced(false)
                        viewModel.updateRemoteSettings(mapOf("activeProvider" to "CUSTOM_API_KEY"))
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.secondary, contentColor = VoidBlack),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_custom_api_button")
            ) {
                Text("Save Free API Key & Activate")
            }
        }

        // 5. Hologram Appearance & Self-Modification
        SectionCard(title = "3D HOLOGRAM & SELF-MODIFICATION") {
            ToggleRow(
                title = "Allow Ultron Self-Modification",
                subtitle = "Ultron can adjust its own theme, speed, noise gate, and overlay via voice commands",
                checked = settings.autoSelfModify,
                onCheckedChange = { viewModel.updateRemoteSettings(mapOf("autoSelfModify" to it)) }
            )

            Text("Hologram Color Matrix", style = MaterialTheme.typography.labelLarge, color = palette.secondary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UltronPalettes.all.forEach { pal ->
                    val selected = settings.hologramTheme == pal.id
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) pal.primary.copy(alpha = 0.2f) else VoidBlack)
                            .clickable { viewModel.updateRemoteSettings(mapOf("hologramTheme" to pal.id)) }
                            .padding(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(pal.primary)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = pal.id.substringBefore("_"),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) pal.glow else TextMuted
                        )
                    }
                }
            }

            Text(
                text = "3D Rotation Speed: ${"%.1f".format(speedSlider)}x",
                style = MaterialTheme.typography.labelLarge,
                color = palette.secondary
            )
            Slider(
                value = speedSlider,
                onValueChange = { speedSlider = it },
                valueRange = 0.2f..3.0f,
                onValueChangeFinished = {
                    viewModel.updateRemoteSettings(mapOf("rotationSpeed" to speedSlider.toDouble()))
                }
            )
        }

        // 5.5 Physical Environment Sensors & Watchdogs
        SectionCard(title = "ENVIRONMENT SENSORS & WATCHDOGS") {
            ToggleRow(
                title = "Proximity Air-Wave Wake",
                subtitle = "Wave your hand near the top sensor to wake Ultron & lock Mic ON",
                checked = localConfig.airWaveWakeEnabled,
                onCheckedChange = { viewModel.setAirWaveWakeEnabled(it) }
            )
            ToggleRow(
                title = "Accelerometer Motion Sentry",
                subtitle = "Alerts and speaks if someone picks up or moves your phone",
                checked = localConfig.motionSentryEnabled,
                onCheckedChange = { viewModel.setMotionSentryEnabled(it) }
            )
        }

        // 5.8 Operator Memory & Learned Macros
        SectionCard(title = "OPERATOR MEMORY & MACROS") {
            Text(
                text = "Say 'Remember that ...' or 'Teach macro morning: turn on flashlight and tell battery'.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            if (memoryFacts.isEmpty() && savedMacros.isEmpty()) {
                Text(
                    text = "No saved facts or macros yet.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            } else {
                memoryFacts.forEachIndexed { idx, fact ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "• $fact",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.deleteMemoryFact(idx) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete memory fact",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
                savedMacros.forEach { macro ->
                    Text(
                        text = "⚡ Macro '${macro.name}': ${macro.steps.joinToString(" → ")}",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.secondary
                    )
                }
            }
        }

        // 6. Account Sign Out
        OutlinedButton(
            onClick = {
                viewModel.voiceEngine.stopListening()
                UltronOverlayService.stop(context)
                signOutUser(credentialManager, scope)
            },
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("sign_out_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(8.dp))
            Text("Sign Out & Disconnect Cloud Core", color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    val palette = LocalHologramPalette.current
    Card(
        colors = CardDefaults.cardColors(containerColor = HoloPanelDark),
        border = BorderStroke(1.dp, HoloBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = palette.primary
            )
            content()
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    granted: Boolean,
    onGrant: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (granted) StatusOnline else StatusOffline,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = if (granted) "GRANTED" else "ACTION REQUIRED",
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) StatusOnline else StatusOffline
            )
        }
        if (!granted) {
            OutlinedButton(onClick = onGrant) {
                Text("Enable")
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
