package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ai.EngineStatus
import com.example.ai.ModelFileState
import com.example.ai.ModelManager
import com.example.data.JarvisDatabase
import com.example.data.JarvisSettings
import com.example.data.VoiceLockSensitivity
import com.example.data.VoiceProfileEntity
import com.example.ui.VoiceTestUiState
import com.example.ui.theme.CyanCore
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

@Composable
fun SettingsScreen(
    settings: JarvisSettings,
    modelFileState: ModelFileState,
    engineStatus: EngineStatus,
    notesCount: Int,
    voiceProfiles: List<VoiceProfileEntity>,
    voiceTestState: VoiceTestUiState,
    onBack: () -> Unit,
    onToggleVoiceLock: (Boolean) -> Unit,
    onChangeVoiceLockSensitivity: (VoiceLockSensitivity) -> Unit,
    onEnrollVoiceClick: () -> Unit,
    onDeleteVoiceProfile: (Long) -> Unit,
    onTestVoiceClick: () -> Unit,
    onToggleBackgroundService: (Boolean) -> Unit,
    onToggleLockScreen: (Boolean) -> Unit,
    onToggleTts: (Boolean) -> Unit,
    onDownloadModel: (String) -> Unit,
    onPickModelFile: () -> Unit,
    onCancelModelTask: () -> Unit,
    onLoadModel: () -> Unit,
    onUnloadModel: () -> Unit,
    onDeleteModel: () -> Unit,
    onRequestPermission: (String) -> Unit,
    onOpenNotes: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var urlDraft by remember(settings.modelDownloadUrl) { mutableStateOf(settings.modelDownloadUrl) }
    var showUrlEditor by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .windowInsetsPadding(WindowInsets.statusBars),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
        ) {
            // Top bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Spacer(Modifier.width(4.dp))
                Column {
                    Text(
                        text = stringResource(R.string.nav_settings),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(R.string.badge_local_only),
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanCore,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. Offline AI Model Status Card
                ModelStatusCard(
                    modelFileState = modelFileState,
                    engineStatus = engineStatus,
                    urlDraft = urlDraft,
                    showUrlEditor = showUrlEditor,
                    onUrlChange = { urlDraft = it },
                    onToggleUrlEditor = { showUrlEditor = !showUrlEditor },
                    onDownloadModel = { onDownloadModel(urlDraft) },
                    onPickModelFile = onPickModelFile,
                    onCancel = onCancelModelTask,
                    onLoadModel = onLoadModel,
                    onUnloadModel = onUnloadModel,
                    onDeleteModel = onDeleteModel,
                )

                // 2. Voice Lock (Specific Persons — Max 3 per device)
                VoiceLockCard(
                    enabled = settings.voiceLockEnabled,
                    sensitivity = settings.voiceLockSensitivity,
                    profiles = voiceProfiles,
                    testState = voiceTestState,
                    onToggleEnabled = onToggleVoiceLock,
                    onChangeSensitivity = onChangeVoiceLockSensitivity,
                    onEnrollClick = onEnrollVoiceClick,
                    onDeleteProfile = onDeleteVoiceProfile,
                    onTestClick = onTestVoiceClick,
                )

                // 3. System Integration Toggles
                HudSectionCard(
                    icon = Icons.Rounded.NotificationsActive,
                    title = stringResource(R.string.settings_toggles_title),
                ) {
                    ToggleRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = stringResource(R.string.settings_toggle_service_title),
                        description = stringResource(R.string.settings_toggle_service_desc),
                        checked = settings.backgroundServiceEnabled,
                        onCheckedChange = onToggleBackgroundService,
                        testTag = "toggle_background_service",
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ToggleRow(
                        icon = Icons.Rounded.LockOpen,
                        title = stringResource(R.string.settings_toggle_lockscreen_title),
                        description = stringResource(R.string.settings_toggle_lockscreen_desc),
                        checked = settings.showOnLockScreen,
                        onCheckedChange = onToggleLockScreen,
                        testTag = "toggle_lock_screen",
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ToggleRow(
                        icon = Icons.Rounded.RecordVoiceOver,
                        title = stringResource(R.string.settings_toggle_tts_title),
                        description = stringResource(R.string.settings_toggle_tts_desc),
                        checked = settings.ttsEnabled,
                        onCheckedChange = onToggleTts,
                        testTag = "toggle_tts_responses",
                    )
                }

                // 3. Permissions Diagnostics
                HudSectionCard(
                    icon = Icons.Rounded.Security,
                    title = stringResource(R.string.settings_permissions_title),
                ) {
                    val perms = buildList {
                        add(PermissionItem(Manifest.permission.RECORD_AUDIO, "Microphone", "Offline voice input & foreground service"))
                        add(PermissionItem(Manifest.permission.CAMERA, "Camera (Flash)", "Toggle the rear flashlight torch"))
                        add(PermissionItem(Manifest.permission.READ_CONTACTS, "Contacts", "Find saved numbers by name"))
                        add(PermissionItem(Manifest.permission.CALL_PHONE, "Phone Call", "Direct call via ACTION_CALL"))
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(PermissionItem(Manifest.permission.POST_NOTIFICATIONS, "Notifications", "Persistent ready notification & Stop action"))
                        }
                    }
                    perms.forEachIndexed { idx, perm ->
                        val granted = ContextCompat.checkSelfPermission(context, perm.permission) ==
                            PackageManager.PERMISSION_GRANTED
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = perm.label,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = perm.rationale,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            if (granted) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Granted",
                                    tint = StatusEmerald,
                                    modifier = Modifier.size(22.dp),
                                )
                            } else {
                                OutlinedButton(
                                    onClick = { onRequestPermission(perm.permission) },
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text(stringResource(R.string.action_grant))
                                }
                            }
                        }
                        if (idx != perms.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }

                // 4. Local Notes Vault shortcut
                HudSectionCard(
                    icon = Icons.Rounded.StickyNote2,
                    title = stringResource(R.string.settings_notes_title),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$notesCount saved offline",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Stored locally in Room SQLite — never leaves this phone.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenNotes,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("settings_open_notes_btn"),
                        ) {
                            Text("Manage")
                        }
                    }
                }

                // 5. ColorOS / OPPO Optimization Guide
                HudSectionCard(
                    icon = Icons.Rounded.BatterySaver,
                    title = stringResource(R.string.settings_coloros_title),
                    subtitle = stringResource(R.string.settings_coloros_subtitle),
                ) {
                    GuideStep(
                        number = "1",
                        title = "Allow Background Activity",
                        detail = "Open App Info → Battery usage → enable “Allow background activity” and “Allow foreground activity”.",
                    )
                    Spacer(Modifier.height(10.dp))
                    GuideStep(
                        number = "2",
                        title = "Lock App in Recent Apps",
                        detail = "Open Recents, tap the three dots on Jarvis Offline, and select “Lock” so ColorOS doesn't clear it on 4GB/6GB RAM.",
                    )
                    Spacer(Modifier.height(10.dp))
                    GuideStep(
                        number = "3",
                        title = "Add Tile & Home Widget",
                        detail = "Pull down Quick Settings → Edit → drag “Ask Jarvis” into your tiles, or pin the 1-tap mic widget on your home screen.",
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = CyanCore,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_app_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_open_app_settings))
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelStatusCard(
    modelFileState: ModelFileState,
    engineStatus: EngineStatus,
    urlDraft: String,
    showUrlEditor: Boolean,
    onUrlChange: (String) -> Unit,
    onToggleUrlEditor: () -> Unit,
    onDownloadModel: () -> Unit,
    onPickModelFile: () -> Unit,
    onCancel: () -> Unit,
    onLoadModel: () -> Unit,
    onUnloadModel: () -> Unit,
    onDeleteModel: () -> Unit,
) {
    val (badgeLabel, badgeColor) = when {
        engineStatus is EngineStatus.Ready -> "LOADED" to StatusEmerald
        engineStatus is EngineStatus.Loading -> "INITIALIZING" to StatusAmber
        modelFileState is ModelFileState.Downloading -> "DOWNLOADING" to StatusAmber
        modelFileState is ModelFileState.Importing -> "IMPORTING" to StatusAmber
        modelFileState is ModelFileState.Ready -> "ON DISK" to CyanCore
        modelFileState is ModelFileState.Error -> "ERROR" to StatusCoral
        else -> "MISSING" to MaterialTheme.colorScheme.onSurfaceVariant
    }

    HudSectionCard(
        icon = Icons.Rounded.Memory,
        title = stringResource(R.string.settings_model_title),
        subtitle = stringResource(R.string.settings_model_subtitle),
        badgeText = badgeLabel,
        badgeColor = badgeColor,
    ) {
        when (modelFileState) {
            is ModelFileState.Missing -> {
                Text(
                    text = "functiongemma-270m-it.litertlm is not yet in private storage. Instant local command parsing is active right now.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is ModelFileState.Downloading -> {
                val got = ModelManager.formatBytes(modelFileState.bytesDownloaded)
                val total = if (modelFileState.totalBytes > 0) " / ${ModelManager.formatBytes(modelFileState.totalBytes)}" else ""
                Text(
                    text = "Downloaded $got$total into filesDir",
                    style = MaterialTheme.typography.bodySmall,
                    color = CyanCore,
                )
                Spacer(Modifier.height(8.dp))
                if (modelFileState.progress >= 0f) {
                    LinearProgressIndicator(
                        progress = { modelFileState.progress },
                        color = CyanCore,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(
                        color = CyanCore,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            is ModelFileState.Importing -> {
                Text(
                    text = "Copying file into app storage (${ModelManager.formatBytes(modelFileState.bytesCopied)})…",
                    style = MaterialTheme.typography.bodySmall,
                    color = CyanCore,
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    color = CyanCore,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            is ModelFileState.Ready -> {
                Text(
                    text = "Model file ready (${ModelManager.formatBytes(modelFileState.sizeBytes)})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (engineStatus is EngineStatus.Error) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = engineStatus.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusCoral,
                    )
                } else if (engineStatus is EngineStatus.Ready) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "LiteRT-LM automatic tool calling active (CPU, 512 tokens).",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusEmerald,
                    )
                }
            }
            is ModelFileState.Error -> {
                Text(
                    text = modelFileState.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = StatusCoral,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        when (modelFileState) {
            is ModelFileState.Downloading, is ModelFileState.Importing -> {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_cancel_model_btn"),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
            is ModelFileState.Ready -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (engineStatus is EngineStatus.Ready) {
                        OutlinedButton(
                            onClick = onUnloadModel,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_unload_model_btn"),
                        ) {
                            Icon(Icons.Rounded.StopCircle, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_unload_model))
                        }
                    } else {
                        Button(
                            onClick = onLoadModel,
                            enabled = engineStatus !is EngineStatus.Loading,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_load_model_btn"),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_load_model))
                        }
                    }
                    OutlinedButton(
                        onClick = onDeleteModel,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("settings_delete_model_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete model file",
                            tint = StatusCoral,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = onPickModelFile) {
                    Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Replace with another .litertlm file")
                }
            }
            else -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(
                        onClick = onDownloadModel,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_download_model_btn"),
                    ) {
                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (modelFileState is ModelFileState.Error) {
                                stringResource(R.string.action_retry)
                            } else {
                                "Download"
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = onPickModelFile,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_pick_model_btn"),
                    ) {
                        Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick File")
                    }
                }
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = onToggleUrlEditor) {
                    Text(if (showUrlEditor) "Hide Model URL" else "Edit Download URL")
                }
                if (showUrlEditor) {
                    OutlinedTextField(
                        value = urlDraft,
                        onValueChange = onUrlChange,
                        label = { Text("Direct .litertlm URL") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanCore,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun HudSectionCard(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    badgeColor: androidx.compose.ui.graphics.Color = CyanCore,
    content: @Composable () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = CyanCore,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (badgeText != null) {
                    Surface(
                        color = badgeColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianVoid,
                checkedTrackColor = CyanCore,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun GuideStep(
    number: String,
    title: String,
    detail: String,
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelMedium,
                color = CyanCore,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun VoiceLockCard(
    enabled: Boolean,
    sensitivity: VoiceLockSensitivity,
    profiles: List<VoiceProfileEntity>,
    testState: VoiceTestUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onChangeSensitivity: (VoiceLockSensitivity) -> Unit,
    onEnrollClick: () -> Unit,
    onDeleteProfile: (Long) -> Unit,
    onTestClick: () -> Unit,
) {
    val maxProfiles = JarvisDatabase.MAX_VOICE_PROFILES
    val isFull = profiles.size >= maxProfiles
    val badgeColor = when {
        enabled && profiles.isNotEmpty() -> StatusEmerald
        enabled && profiles.isEmpty() -> StatusAmber
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    HudSectionCard(
        icon = Icons.Rounded.Shield,
        title = stringResource(R.string.settings_voice_lock_title),
        subtitle = stringResource(R.string.settings_voice_lock_subtitle),
        badgeText = "${profiles.size}/$maxProfiles VOICES",
        badgeColor = badgeColor,
    ) {
        ToggleRow(
            icon = Icons.Rounded.Shield,
            title = stringResource(R.string.settings_toggle_voice_lock_title),
            description = stringResource(R.string.settings_toggle_voice_lock_desc),
            checked = enabled,
            onCheckedChange = onToggleEnabled,
            testTag = "toggle_voice_lock",
        )

        if (enabled && profiles.isEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Enroll at least 1 person's voice below so Voice Lock can verify speakers.",
                style = MaterialTheme.typography.bodySmall,
                color = StatusAmber,
            )
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(10.dp))

        Text(
            text = "MATCH SENSITIVITY",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            VoiceLockSensitivity.entries.forEach { option ->
                FilterChip(
                    selected = sensitivity == option,
                    onClick = { onChangeSensitivity(option) },
                    label = { Text(option.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = CyanCore,
                    ),
                    modifier = Modifier.testTag("sensitivity_${option.name.lowercase()}"),
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // 3 fixed voice profile slots
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (index in 0 until maxProfiles) {
                val profile = profiles.getOrNull(index)
                if (profile != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StatusEmerald.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(StatusEmerald.copy(alpha = 0.16f)),
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StatusEmerald,
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.name,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "${profile.sampleCount} sample${if (profile.sampleCount == 1) "" else "s"} • Local voiceprint",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { onDeleteProfile(profile.id) },
                                modifier = Modifier.testTag("delete_voice_profile_${profile.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete voice profile ${profile.name}",
                                    tint = StatusCoral,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Empty voice slot",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        if (testState.isTesting) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { testState.progress },
                color = StatusAmber,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        testState.resultMessage?.let { msg ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = when (testState.matched) {
                    true -> StatusEmerald
                    false -> StatusCoral
                    null -> StatusAmber
                },
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Button(
                onClick = onEnrollClick,
                enabled = !isFull && !testState.isTesting,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("enroll_voice_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonAdd,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (isFull) "Limit 3/3" else "Add Voice")
            }
            OutlinedButton(
                onClick = onTestClick,
                enabled = profiles.isNotEmpty(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("test_voice_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.RecordVoiceOver,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (testState.isTesting) "Stop" else "Test Match")
            }
        }
    }
}

private data class PermissionItem(
    val permission: String,
    val label: String,
    val rationale: String,
)
