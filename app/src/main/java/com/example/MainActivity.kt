package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.ui.JarvisDestination
import com.example.ui.JarvisViewModel
import com.example.ui.components.FirstLaunchModelDialog
import com.example.ui.components.LaunchSplashOverlay
import com.example.ui.components.NotesSheet
import com.example.ui.components.VoiceEnrollDialog
import com.example.ui.screens.CommandDeckScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CyanCore
import com.example.ui.theme.JarvisOfflineTheme
import com.example.ui.theme.ObsidianVoid
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: JarvisViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
        )
        super.onCreate(savedInstanceState)

        val app = application as JarvisApp
        applyLockScreenFlags(app.preferences.settings.value.showOnLockScreen)

        lifecycleScope.launch {
            app.preferences.settings.collect { settings ->
                applyLockScreenFlags(settings.showOnLockScreen)
            }
        }

        handleAutoListenIntent(intent)

        setContent {
            JarvisOfflineTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val modelFileState by viewModel.modelFileState.collectAsStateWithLifecycle()
                val engineStatus by viewModel.engineStatus.collectAsStateWithLifecycle()
                val commandLogs by viewModel.commandLogs.collectAsStateWithLifecycle()
                val notes by viewModel.notes.collectAsStateWithLifecycle()
                val voiceProfiles by viewModel.voiceProfiles.collectAsStateWithLifecycle()
                val amplitude by viewModel.amplitude.collectAsStateWithLifecycle()

                // Permission launcher for mic when tapping Listen button
                val micPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    if (granted) {
                        viewModel.toggleListening()
                    }
                }

                // General permission launcher for Settings card & foreground service
                val singlePermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    if (granted && settings.backgroundServiceEnabled) {
                        viewModel.setBackgroundServiceEnabled(true)
                    }
                }

                // Request core runtime permissions gracefully for background service
                val servicePermissionsLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) { result ->
                    val micOk = result[Manifest.permission.RECORD_AUDIO] == true ||
                        hasPermission(Manifest.permission.RECORD_AUDIO)
                    if (micOk) {
                        viewModel.setBackgroundServiceEnabled(true)
                    } else {
                        viewModel.setBackgroundServiceEnabled(false)
                    }
                }

                // Android SAF file picker for local .litertlm model import
                val pickModelLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        viewModel.importModelFile(uri)
                    }
                }

                // Handle auto-listen intent when triggered from Widget / Tile / Notification
                val launchedForAutoListen = remember {
                    intent?.getBooleanExtra(JarvisApp.EXTRA_AUTO_LISTEN, false) == true
                }
                var showLaunchSplash by remember { mutableStateOf(!launchedForAutoListen) }
                LaunchedEffect(showLaunchSplash) {
                    if (showLaunchSplash) {
                        delay(2600L)
                        showLaunchSplash = false
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianVoid),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(1f)) {
                            Crossfade(
                                targetState = uiState.destination,
                                animationSpec = tween(220),
                                label = "screenCrossfade",
                            ) { dest ->
                                when (dest) {
                                    JarvisDestination.COMMAND_DECK -> {
                                        CommandDeckScreen(
                                            uiState = uiState,
                                            amplitude = amplitude,
                                            engineStatus = engineStatus,
                                            modelFileState = modelFileState,
                                            commandLogs = commandLogs,
                                            notesCount = notes.size,
                                            voiceLockEnabled = settings.voiceLockEnabled,
                                            voiceProfileCount = voiceProfiles.size,
                                            onMicClick = {
                                                if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
                                                    viewModel.toggleListening()
                                                } else {
                                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            },
                                            onSubmitCommand = { viewModel.submitCommand(it) },
                                            onClearHistory = { viewModel.clearHistory() },
                                            onOpenSettings = { viewModel.navigateTo(JarvisDestination.SETTINGS) },
                                            onOpenNotes = { viewModel.setNotesSheetVisible(true) },
                                            onCancelDownload = { viewModel.cancelModelTask() },
                                            onDismissError = { viewModel.clearError() },
                                        )
                                    }

                                    JarvisDestination.SETTINGS -> {
                                        SettingsScreen(
                                            settings = settings,
                                            modelFileState = modelFileState,
                                            engineStatus = engineStatus,
                                            notesCount = notes.size,
                                            voiceProfiles = voiceProfiles,
                                            voiceTestState = uiState.voiceTest,
                                            onBack = { viewModel.navigateTo(JarvisDestination.COMMAND_DECK) },
                                            onToggleVoiceLock = { viewModel.setVoiceLockEnabled(it) },
                                            onChangeVoiceLockSensitivity = { viewModel.setVoiceLockSensitivity(it) },
                                            onEnrollVoiceClick = {
                                                if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
                                                    viewModel.openEnrollDialog()
                                                } else {
                                                    singlePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            },
                                            onDeleteVoiceProfile = { viewModel.deleteVoiceProfile(it) },
                                            onTestVoiceClick = {
                                                if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
                                                    viewModel.testVoiceMatch()
                                                } else {
                                                    singlePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            },
                                            onToggleBackgroundService = { enable ->
                                                if (!enable) {
                                                    viewModel.setBackgroundServiceEnabled(false)
                                                } else {
                                                    val needed = mutableListOf<String>()
                                                    if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
                                                        needed.add(Manifest.permission.RECORD_AUDIO)
                                                    }
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                        !hasPermission(Manifest.permission.POST_NOTIFICATIONS)
                                                    ) {
                                                        needed.add(Manifest.permission.POST_NOTIFICATIONS)
                                                    }
                                                    if (needed.isEmpty()) {
                                                        viewModel.setBackgroundServiceEnabled(true)
                                                    } else {
                                                        servicePermissionsLauncher.launch(needed.toTypedArray())
                                                    }
                                                }
                                            },
                                            onToggleLockScreen = { viewModel.setShowOnLockScreen(it) },
                                            onToggleTts = { viewModel.setTtsEnabled(it) },
                                            onDownloadModel = { url -> viewModel.downloadModel(url) },
                                            onPickModelFile = {
                                                pickModelLauncher.launch(arrayOf("*/*"))
                                            },
                                            onCancelModelTask = { viewModel.cancelModelTask() },
                                            onLoadModel = { viewModel.loadModelIfReady() },
                                            onUnloadModel = { viewModel.unloadModel() },
                                            onDeleteModel = { viewModel.deleteModelFile() },
                                            onRequestPermission = { perm ->
                                                singlePermissionLauncher.launch(perm)
                                            },
                                            onOpenNotes = { viewModel.setNotesSheetVisible(true) },
                                        )
                                    }
                                }
                            }
                        }

                        // Persistent bottom-right attribution strip visible anytime app is open
                        Box(
                            contentAlignment = Alignment.CenterEnd,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ObsidianVoid)
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(start = 12.dp, end = 12.dp, top = 3.dp, bottom = 5.dp)
                                .testTag("creator_credit_watermark"),
                        ) {
                            Text(
                                text = stringResource(R.string.creator_credit),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    lineHeight = 12.sp,
                                    letterSpacing = 0.25.sp,
                                ),
                                color = CyanCore.copy(alpha = 0.78f),
                                textAlign = TextAlign.End,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    LaunchSplashOverlay(
                        visible = showLaunchSplash,
                        onDismiss = { showLaunchSplash = false },
                    )
                }

                if (uiState.enrollment.isOpen) {
                    VoiceEnrollDialog(
                        state = uiState.enrollment,
                        slotIndex = (voiceProfiles.size + 1).coerceAtMost(3),
                        onNameChange = { viewModel.updateEnrollName(it) },
                        onRecordSample = { viewModel.recordEnrollSample() },
                        onSave = { viewModel.saveEnrolledVoice() },
                        onDismiss = { viewModel.closeEnrollDialog() },
                    )
                }

                if (uiState.showNotesSheet) {
                    NotesSheet(
                        notes = notes,
                        onAddNote = { viewModel.addNote(it) },
                        onDeleteNote = { viewModel.deleteNote(it) },
                        onDismiss = { viewModel.setNotesSheetVisible(false) },
                    )
                }

                if (!showLaunchSplash && uiState.showFirstLaunchDialog) {
                    FirstLaunchModelDialog(
                        onDownloadClick = { viewModel.downloadModel() },
                        onPickFileClick = { pickModelLauncher.launch(arrayOf("*/*")) },
                        onDismiss = { viewModel.dismissFirstLaunchDialog() },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAutoListenIntent(intent)
    }

    private fun handleAutoListenIntent(intent: Intent?) {
        val shouldListen = intent?.getBooleanExtra(JarvisApp.EXTRA_AUTO_LISTEN, false) == true
        if (shouldListen && hasPermission(Manifest.permission.RECORD_AUDIO)) {
            intent?.removeExtra(JarvisApp.EXTRA_AUTO_LISTEN)
            viewModel.startListeningDirect()
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun applyLockScreenFlags(enabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(enabled)
            setTurnScreenOn(enabled)
        } else {
            @Suppress("DEPRECATION")
            if (enabled) {
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            } else {
                window.clearFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
        }
    }
}
