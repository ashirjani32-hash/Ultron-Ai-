package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CommandLog
import com.example.engine.VoiceCaptureMode
import com.example.ui.components.Hologram3DCanvas
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.HoloBorder
import com.example.ui.theme.HoloPanelDark
import com.example.ui.theme.HoloPanelElevated
import com.example.ui.theme.LocalHologramPalette
import com.example.ui.theme.StatusOffline
import com.example.ui.theme.StatusOnline
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import com.example.ui.viewmodel.UltronViewModel

@Composable
fun HologramHubScreen(
    viewModel: UltronViewModel,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onOpenProjectsTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalHologramPalette.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val localConfig by viewModel.localConfig.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val activeBlueprint by viewModel.activeBlueprint.collectAsStateWithLifecycle()
    val activeGeometry by viewModel.activeGeometryType.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val commandLogs by viewModel.commandLogs.collectAsStateWithLifecycle()
    val isOnline by viewModel.isNetworkOnline.collectAsStateWithLifecycle()
    val captureMode by viewModel.voiceCaptureMode.collectAsStateWithLifecycle()
    val isMicLockedOn by viewModel.isMicLockedOn.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.voiceRmsLevel.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.livePartialTranscript.collectAsStateWithLifecycle()
    val voiceStatusMessage by viewModel.voiceStatusMessage.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(commandLogs.size, streamingReply) {
        if (commandLogs.isNotEmpty()) {
            listState.animateScrollToItem(commandLogs.lastIndex)
        }
    }

    val effectiveModeLabel = when {
        localConfig.sleepModeActive -> "STANDBY • STEALTH"
        !isOnline || localConfig.offlineModeForced || settings.activeProvider == "OFFLINE_CORE" -> "OFFLINE CORE"
        settings.activeProvider == "CUSTOM_API_KEY" && localConfig.customApiKey.isNotBlank() -> "CUSTOM API"
        else -> "GEMINI CLOUD"
    }

    val statusColor = when {
        localConfig.sleepModeActive -> TextMuted
        effectiveModeLabel == "OFFLINE CORE" -> StatusOffline
        else -> StatusOnline
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(VoidBlack, DeepObsidian, VoidBlack)
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Telemetry HUD Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "ULTRON AI",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.glow
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = effectiveModeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor
                        )
                        Text(
                            text = "• WAKE:${if (settings.wakeWordEnabled) settings.wakeWord.uppercase() else "MANUAL"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Quick wake-word toggle
                    IconButton(
                        onClick = {
                            if (!hasMicPermission) {
                                onRequestMicPermission()
                            } else {
                                val next = !settings.wakeWordEnabled
                                viewModel.updateRemoteSettings(mapOf("wakeWordEnabled" to next))
                                if (next) viewModel.voiceEngine.startWakeStandby() else viewModel.voiceEngine.stopListening()
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("wake_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (settings.wakeWordEnabled) Icons.Default.GraphicEq else Icons.Default.MicOff,
                            contentDescription = "Toggle wake-word standby",
                            tint = if (settings.wakeWordEnabled) palette.secondary else TextMuted
                        )
                    }

                    // Sleep / Stealth toggle
                    IconButton(
                        onClick = { viewModel.toggleSleepMode(!localConfig.sleepModeActive) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("sleep_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (localConfig.sleepModeActive) Icons.Default.PowerSettingsNew else Icons.Default.NightlightRound,
                            contentDescription = "Toggle stealth sleep mode",
                            tint = if (localConfig.sleepModeActive) palette.primary else TextSecondary
                        )
                    }
                }
            }

            // Center 3D LED Hologram Box Stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.50f)
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                palette.primary.copy(alpha = 0.08f),
                                DeepObsidian.copy(alpha = 0.65f),
                                VoidBlack
                            )
                        )
                    )
            ) {
                Hologram3DCanvas(
                    palette = palette,
                    geometryType = activeGeometry,
                    blueprintData = activeBlueprint,
                    rotationSpeed = settings.rotationSpeed.toFloat(),
                    audioAmplitude = rmsLevel,
                    isThinking = isThinking,
                    isSleeping = localConfig.sleepModeActive,
                    interactive = true,
                    modifier = Modifier.fillMaxSize()
                )

                // Top-left active mesh badge
                Surface(
                    color = HoloPanelDark.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = activeProject?.title ?: "CORE: $activeGeometry",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.glow,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (activeProject != null) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Reset hologram to core",
                                tint = TextSecondary,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { viewModel.clearActiveBlueprint() }
                            )
                        }
                    }
                }

                // Top-right Gallery Export button when viewing a generated project
                if (activeProject != null) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledIconButton(
                            onClick = { viewModel.exportProjectToGallery(activeProject!!) },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = HoloPanelElevated.copy(alpha = 0.85f),
                                contentColor = palette.primary
                            ),
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("export_hologram_gallery_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SaveAlt,
                                contentDescription = "Save 3D Blueprint to Gallery",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Core archetype quick switcher pills along bottom-top of stage when no blueprint active
                if (activeProject == null) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            "CUBE_CORE" to "CUBE",
                            "GYRO_REACTOR" to "GYRO",
                            "ULTRON_BUST" to "SUIT"
                        ).forEach { (geoId, shortLabel) ->
                            val selected = activeGeometry == geoId
                            Surface(
                                color = if (selected) palette.primary.copy(alpha = 0.25f) else HoloPanelDark.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) palette.primary else HoloBorder
                                ),
                                modifier = Modifier
                                    .clickable { viewModel.cycleGeometryArchetype(geoId) }
                                    .testTag("core_switch_$shortLabel")
                            ) {
                                Text(
                                    text = shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) palette.glow else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom overlay caption inside 3D stage
                val stageStatusText = when {
                    localConfig.sleepModeActive -> "STEALTH MODE • SAY '${settings.wakeWord.uppercase()}' OR TAP WAKE"
                    isMicLockedOn ->
                        if (partialTranscript.isNotBlank()) "\"$partialTranscript\"" else "$voiceStatusMessage • TAP MIC TO STOP"
                    captureMode == VoiceCaptureMode.WAKE_STANDBY ->
                        if (partialTranscript.isNotBlank()) "\"$partialTranscript\"" else "$voiceStatusMessage • DRAG TO ORBIT"
                    isThinking -> "NEURAL SYNTHESIS IN PROGRESS..."
                    activeBlueprint != null ->
                        "${activeBlueprint!!.dimensions} • ${activeBlueprint!!.vertices.size} PTS • DRAG TO ORBIT"
                    else -> "$voiceStatusMessage • TAP MIC TO LOCK ON"
                }

                Text(
                    text = stageStatusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isMicLockedOn || captureMode == VoiceCaptureMode.DIRECT_COMMAND) palette.secondary else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp, start = 14.dp, end = 14.dp)
                )
            }

            // Quick Action Chips Row
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    QuickActionChip("3D Drone", Icons.Default.AutoAwesome, palette.primary) {
                        viewModel.create3DProjectBlueprint("Futuristic quad-rotor stealth recon drone")
                    }
                }
                item {
                    QuickActionChip("Inspect UI", Icons.Default.Visibility, palette.secondary) {
                        viewModel.submitCommand("inspect screen")
                    }
                }
                item {
                    QuickActionChip("Telemetry", Icons.Default.Memory, palette.primary) {
                        viewModel.submitCommand("device status")
                    }
                }
                item {
                    QuickActionChip("Flashlight", Icons.Default.FlashlightOn, palette.primary) {
                        viewModel.submitCommand("turn on flashlight")
                    }
                }
                item {
                    QuickActionChip("Blueprints", Icons.Default.Bolt, palette.secondary) {
                        onOpenProjectsTab()
                    }
                }
                item {
                    QuickActionChip("Auto Test", Icons.Default.Psychology, palette.secondary) {
                        inputText = "auto open youtube and search ultron"
                    }
                }
                item {
                    QuickActionChip("Offline Calc", Icons.Default.Bolt, StatusOffline) {
                        viewModel.submitCommand("sqrt(625) + 18 * 4")
                    }
                }
            }

            // Neural Command & Chat Log Stream
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.38f)
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                if (commandLogs.isEmpty() && streamingReply.isBlank()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = HoloPanelDark.copy(alpha = 0.7f)),
                            border = BorderStroke(1.dp, HoloBorder)
                        ) {
                            Text(
                                text = "Ultron Core ready. Say '${settings.wakeWord}' or type any command: build 3D project blueprints, read/control screen, search & read websites, toggle hardware, or solve offline math/science.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = commandLogs,
                        key = { index, log -> if (log.id.isNotBlank()) log.id else "tmp_${index}_${log.role}" }
                    ) { _, log ->
                        CommandBubble(log = log)
                    }
                }

                if (streamingReply.isNotBlank()) {
                    item {
                        CommandBubble(
                            log = CommandLog(
                                role = "ULTRON",
                                mode = "ONLINE_GEMINI",
                                content = streamingReply
                            )
                        )
                    }
                }
            }

            // Bottom Command Input Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = "Command Ultron or build 3D project...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                val cmd = inputText
                                inputText = ""
                                viewModel.submitCommand(cmd)
                            }
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.secondary,
                        unfocusedBorderColor = HoloBorder,
                        focusedContainerColor = HoloPanelDark,
                        unfocusedContainerColor = HoloPanelDark
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("command_input_field")
                )

                // Continuous Mic Lock Toggle Button (stays ON until user taps again!)
                FilledIconButton(
                    onClick = {
                        if (!hasMicPermission) {
                            onRequestMicPermission()
                        } else {
                            viewModel.voiceEngine.toggleDirectMic()
                        }
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isMicLockedOn) palette.secondary else HoloPanelElevated,
                        contentColor = if (isMicLockedOn) VoidBlack else palette.primary
                    ),
                    modifier = Modifier
                        .size(50.dp)
                        .testTag("direct_mic_button")
                ) {
                    Icon(
                        imageVector = if (isMicLockedOn) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = if (isMicLockedOn) "Mic locked ON, tap to stop" else "Tap to turn Mic ON continuously"
                    )
                }

                // Send Command Button
                FilledIconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            val cmd = inputText
                            inputText = ""
                            viewModel.submitCommand(cmd)
                        }
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = palette.primary,
                        contentColor = VoidBlack
                    ),
                    modifier = Modifier
                        .size(50.dp)
                        .testTag("send_command_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send command"
                    )
                }
            }
        }

        // Stealth Blackout Overlay when Ultron is switched OFF via command (wake word ear stays alive!)
        AnimatedVisibility(
            visible = localConfig.sleepModeActive,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.88f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        viewModel.toggleSleepMode(false)
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.NightlightRound,
                        contentDescription = "Stealth Standby",
                        tint = palette.primary.copy(alpha = 0.55f),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "ULTRON STEALTH STANDBY",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.primary.copy(alpha = 0.7f)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Say '${settings.wakeWord.uppercase()}' or tap anywhere to reactivate",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    AssistChip(
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
        },
        colors = AssistChipDefaults.assistChipColors(containerColor = HoloPanelDark),
        border = BorderStroke(1.dp, HoloBorder)
    )
}

@Composable
private fun CommandBubble(log: CommandLog) {
    val palette = LocalHologramPalette.current
    val isUser = log.role == "USER"
    val isSystem = log.role == "SYSTEM"
    val containerColor = when {
        isUser -> HoloPanelElevated
        isSystem -> StatusOffline.copy(alpha = 0.12f)
        else -> HoloPanelDark
    }
    val borderColor = when {
        isUser -> palette.primary.copy(alpha = 0.45f)
        isSystem -> StatusOffline.copy(alpha = 0.5f)
        else -> palette.secondary.copy(alpha = 0.35f)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = log.role,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUser) palette.primary else palette.secondary
                )
                Text(
                    text = log.mode,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = log.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
