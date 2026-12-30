package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.EngineStatus
import com.example.ai.ModelFileState
import com.example.ai.ModelManager
import com.example.data.CommandLogEntity
import com.example.ui.JarvisUiState
import com.example.ui.OrbState
import com.example.ui.components.VoiceOrb
import com.example.ui.theme.CyanCore
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.HudBorder
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CommandDeckScreen(
    uiState: JarvisUiState,
    amplitude: Float,
    engineStatus: EngineStatus,
    modelFileState: ModelFileState,
    commandLogs: List<CommandLogEntity>,
    notesCount: Int,
    voiceLockEnabled: Boolean,
    voiceProfileCount: Int,
    onMicClick: () -> Unit,
    onSubmitCommand: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNotes: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismissError: () -> Unit,
) {
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(commandLogs.size) {
        if (commandLogs.isNotEmpty()) {
            listState.animateScrollToItem(commandLogs.lastIndex)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .drawBehind {
                // Atmospheric radial glow behind central orb region
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ElectricBlue.copy(alpha = 0.14f),
                            CyanCore.copy(alpha = 0.05f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.25f),
                        radius = size.maxDimension * 0.58f,
                    )
                )
                // Subtle HUD telemetry grid lines
                val lineColor = HudBorder.copy(alpha = 0.22f)
                val step = 56.dp.toPx()
                var y = step
                while (y < size.height) {
                    drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += step
                }
            }
            .windowInsetsPadding(WindowInsets.statusBars)
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top HUD Header
            TopHudBar(
                engineStatus = engineStatus,
                modelFileState = modelFileState,
                notesCount = notesCount,
                hasHistory = commandLogs.isNotEmpty(),
                onClearHistory = onClearHistory,
                onOpenNotes = onOpenNotes,
                onOpenSettings = onOpenSettings,
            )

            // Active download progress strip when downloading in background
            AnimatedVisibility(
                visible = modelFileState is ModelFileState.Downloading || modelFileState is ModelFileState.Importing,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                ModelTransferBanner(
                    state = modelFileState,
                    onCancel = onCancelDownload,
                    onOpenSettings = onOpenSettings,
                )
            }

            // Dismissible error banner
            AnimatedVisibility(visible = uiState.errorBanner != null) {
                uiState.errorBanner?.let { msg ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, StatusCoral.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onDismissError) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Pulsing Voice Orb + State Readout
            Spacer(Modifier.height(4.dp))
            VoiceOrb(
                state = uiState.orbState,
                amplitude = amplitude,
                onClick = onMicClick,
                orbSize = 172.dp,
            )

            StateIndicatorPill(
                state = uiState.orbState,
                voiceLockEnabled = voiceLockEnabled,
                voiceProfileCount = voiceProfileCount,
                onClick = onOpenSettings,
            )
            Spacer(Modifier.height(10.dp))

            // Live Transcript / Assistant Reply Bubble
            LiveTranscriptBubble(
                orbState = uiState.orbState,
                liveTranscript = uiState.liveTranscript,
                lastReply = uiState.lastReply,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            Spacer(Modifier.height(12.dp))

            // Scrollable Command History
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (commandLogs.isEmpty()) {
                    EmptyHistoryCard(
                        onSuggestionClick = onSubmitCommand,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("command_history_list"),
                    ) {
                        items(commandLogs, key = { it.id }) { item ->
                            CommandLogCard(item = item)
                        }
                    }
                }
            }

            // Quick Action Chips
            QuickActionRow(
                onAction = onSubmitCommand,
                modifier = Modifier.padding(vertical = 8.dp),
            )

            // Bottom Command Dock (text input fallback + large Mic button)
            BottomCommandDock(
                inputText = inputText,
                onInputChange = { inputText = it },
                onSend = {
                    val trimmed = inputText.trim()
                    if (trimmed.isNotEmpty()) {
                        onSubmitCommand(trimmed)
                        inputText = ""
                    }
                },
                orbState = uiState.orbState,
                onMicClick = onMicClick,
            )
        }
    }
}

@Composable
private fun TopHudBar(
    engineStatus: EngineStatus,
    modelFileState: ModelFileState,
    notesCount: Int,
    hasHistory: Boolean,
    onClearHistory: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val (statusLabel, statusColor) = when {
        engineStatus is EngineStatus.Ready -> "GEMMA 270M" to StatusEmerald
        engineStatus is EngineStatus.Loading -> "LOADING…" to StatusAmber
        modelFileState is ModelFileState.Downloading -> "SYNCING" to StatusAmber
        else -> "LOCAL PARSER" to CyanCore
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 4.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "JARVIS",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.width(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = "OFFLINE",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanCore,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable(onClick = onOpenSettings)
                    .padding(vertical = 2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "$statusLabel • ON-DEVICE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (hasHistory) {
            IconButton(
                onClick = onClearHistory,
                modifier = Modifier.testTag("clear_history_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteSweep,
                    contentDescription = stringResource(R.string.action_clear_history),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp),
                )
            }
        }

        IconButton(
            onClick = onOpenNotes,
            modifier = Modifier.testTag("open_notes_button"),
        ) {
            BadgedBox(
                badge = {
                    if (notesCount > 0) {
                        Badge(
                            containerColor = CyanCore,
                            contentColor = ObsidianVoid,
                        ) {
                            Text(notesCount.coerceAtMost(99).toString())
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.StickyNote2,
                    contentDescription = stringResource(R.string.action_notes),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(21.dp),
                )
            }
        }

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("open_settings_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = stringResource(R.string.action_settings),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun ModelTransferBanner(
    state: ModelFileState,
    onCancel: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CyanCore.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable(onClick = onOpenSettings),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                val label = when (state) {
                    is ModelFileState.Downloading -> {
                        val got = ModelManager.formatBytes(state.bytesDownloaded)
                        val total = if (state.totalBytes > 0) " / ${ModelManager.formatBytes(state.totalBytes)}" else ""
                        "Downloading FunctionGemma: $got$total"
                    }
                    is ModelFileState.Importing -> "Importing model: ${ModelManager.formatBytes(state.bytesCopied)}"
                    else -> ""
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = CyanCore,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = onCancel) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            when {
                state is ModelFileState.Downloading && state.progress >= 0f -> {
                    LinearProgressIndicator(
                        progress = { state.progress },
                        color = CyanCore,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> {
                    LinearProgressIndicator(
                        color = CyanCore,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun StateIndicatorPill(
    state: OrbState,
    voiceLockEnabled: Boolean,
    voiceProfileCount: Int,
    onClick: () -> Unit,
) {
    val (label, color) = when (state) {
        OrbState.IDLE -> stringResource(R.string.state_idle) to MaterialTheme.colorScheme.onSurfaceVariant
        OrbState.VERIFYING -> stringResource(R.string.state_verifying) to StatusAmber
        OrbState.LISTENING -> stringResource(R.string.state_listening) to CyanCore
        OrbState.THINKING -> stringResource(R.string.state_thinking) to ElectricBlue
        OrbState.SPEAKING -> stringResource(R.string.state_speaking) to StatusEmerald
        OrbState.ERROR -> stringResource(R.string.state_error) to StatusCoral
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
            shape = RoundedCornerShape(99.dp),
            border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(color)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = color,
                )
            }
        }
        Surface(
            color = if (voiceLockEnabled) StatusEmerald.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            shape = RoundedCornerShape(99.dp),
            border = BorderStroke(
                1.dp,
                if (voiceLockEnabled) StatusEmerald.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier
                .testTag("hud_voice_lock_pill")
                .clickable(onClick = onClick),
        ) {
            Text(
                text = if (voiceLockEnabled) "VOICE LOCK $voiceProfileCount/3" else "LOCK OFF",
                style = MaterialTheme.typography.labelSmall,
                color = if (voiceLockEnabled) StatusEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun LiveTranscriptBubble(
    orbState: OrbState,
    liveTranscript: String,
    lastReply: String,
    modifier: Modifier = Modifier,
) {
    val displayText = when {
        orbState == OrbState.VERIFYING -> liveTranscript.ifBlank { "Verifying speaker voice… speak briefly" }
        orbState == OrbState.LISTENING && liveTranscript.isNotBlank() -> "“$liveTranscript”"
        orbState == OrbState.LISTENING -> "Listening offline… speak your command"
        orbState == OrbState.THINKING -> "Executing “$liveTranscript” locally…"
        else -> lastReply
    }
    val borderColor = when (orbState) {
        OrbState.VERIFYING -> StatusAmber.copy(alpha = 0.7f)
        OrbState.LISTENING -> CyanCore.copy(alpha = 0.65f)
        OrbState.THINKING -> ElectricBlue.copy(alpha = 0.6f)
        OrbState.SPEAKING -> StatusEmerald.copy(alpha = 0.6f)
        OrbState.ERROR -> StatusCoral.copy(alpha = 0.55f)
        OrbState.IDLE -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_transcript_bubble"),
    ) {
        Text(
            text = displayText,
            style = when (orbState) {
                OrbState.VERIFYING -> MaterialTheme.typography.bodyLarge.copy(color = StatusAmber)
                OrbState.LISTENING -> MaterialTheme.typography.bodyLarge.copy(color = CyanCore)
                else -> MaterialTheme.typography.bodyLarge
            },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptyHistoryCard(
    onSuggestionClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = null,
                    tint = CyanCore,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.empty_history_title),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.empty_history_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SuggestionRow("“Save note buy charger”", onClick = { onSuggestionClick("Save note buy charger") })
                SuggestionRow("“Set a 5 minute timer”", onClick = { onSuggestionClick("Set a 5 minute timer") })
                SuggestionRow("“Set volume to 50 percent”", onClick = { onSuggestionClick("Set volume to 50 percent") })
            }
        }
    }
}

@Composable
private fun SuggestionRow(label: String, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = CyanCore,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun CommandLogCard(item: CommandLogEntity) {
    val timeFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // User prompt bubble aligned right
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                modifier = Modifier.widthIn(max = 300.dp),
            ) {
                Text(
                    text = item.userPrompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
        }

        // Jarvis reply card aligned left
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(4.dp, 16.dp, 16.dp, 16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(max = 340.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = item.reply,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item.toolUsed?.let { tool ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = tool,
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanCore,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    item.speakerName?.let { speaker ->
                        Surface(
                            color = StatusEmerald.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = speaker,
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusEmerald,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = item.engineMode,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.engineMode == "GEMMA") StatusEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = timeFormatter.format(Date(item.createdAt)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private data class QuickChipItem(
    val label: String,
    val command: String,
    val icon: ImageVector,
    val tag: String,
)

@Composable
private fun QuickActionRow(
    onAction: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chips = listOf(
        QuickChipItem(stringResource(R.string.quick_flashlight), "Toggle flashlight", Icons.Rounded.FlashlightOn, "quick_flashlight"),
        QuickChipItem(stringResource(R.string.quick_battery), "Battery status", Icons.Rounded.BatteryChargingFull, "quick_battery"),
        QuickChipItem(stringResource(R.string.quick_alarm), "Set alarm for 7:00 AM", Icons.Rounded.Alarm, "quick_alarm"),
        QuickChipItem(stringResource(R.string.quick_youtube), "Open YouTube", Icons.Rounded.PlayArrow, "quick_youtube"),
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips.forEach { chip ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .height(48.dp)
                    .testTag(chip.tag)
                    .clickable { onAction(chip.command) },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp),
                ) {
                    Icon(
                        imageVector = chip.icon,
                        contentDescription = null,
                        tint = CyanCore,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = chip.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomCommandDock(
    inputText: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    orbState: OrbState,
    onMicClick: () -> Unit,
) {
    val isActiveCapture = orbState == OrbState.LISTENING || orbState == OrbState.VERIFYING
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = onInputChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.hint_command_input),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanCore,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                trailingIcon = {
                    if (inputText.isNotBlank()) {
                        IconButton(
                            onClick = onSend,
                            modifier = Modifier.testTag("send_command_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = stringResource(R.string.action_send),
                                tint = CyanCore,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("command_text_input"),
            )

            FilledIconButton(
                onClick = onMicClick,
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = when {
                        orbState == OrbState.VERIFYING -> StatusAmber
                        orbState == OrbState.LISTENING -> StatusCoral
                        else -> CyanCore
                    },
                    contentColor = ObsidianVoid,
                ),
                modifier = Modifier
                    .size(56.dp)
                    .testTag("primary_mic_button"),
            ) {
                Icon(
                    imageVector = if (isActiveCapture) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = if (isActiveCapture) {
                        stringResource(R.string.action_mic_stop)
                    } else {
                        stringResource(R.string.action_mic_start)
                    },
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }
}
