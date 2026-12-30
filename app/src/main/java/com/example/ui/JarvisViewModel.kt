package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.JarvisApp
import com.example.ai.EngineStatus
import com.example.ai.ModelFileState
import com.example.data.CommandLogEntity
import com.example.data.JarvisDatabase
import com.example.data.JarvisSettings
import com.example.data.QuickNoteEntity
import com.example.data.VoiceLockSensitivity
import com.example.data.VoiceProfileEntity
import com.example.service.JarvisService
import com.example.voice.JarvisVoiceLoop
import com.example.voice.VoicePhase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

enum class OrbState {
    IDLE,
    VERIFYING,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR,
}

enum class JarvisDestination {
    COMMAND_DECK,
    SETTINGS,
}

data class EnrollmentUiState(
    val isOpen: Boolean = false,
    val nameDraft: String = "",
    val isRecording: Boolean = false,
    val recordingProgress: Float = 0f,
    val liveAmplitude: Float = 0f,
    val recordedSamples: List<FloatArray> = emptyList(),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
) {
    val sampleCount: Int get() = recordedSamples.size
    val canSave: Boolean get() = nameDraft.trim().isNotEmpty() && recordedSamples.isNotEmpty() && !isRecording
}

data class VoiceTestUiState(
    val isTesting: Boolean = false,
    val progress: Float = 0f,
    val amplitude: Float = 0f,
    val resultMessage: String? = null,
    val matched: Boolean? = null,
)

data class JarvisUiState(
    val destination: JarvisDestination = JarvisDestination.COMMAND_DECK,
    val orbState: OrbState = OrbState.IDLE,
    val liveTranscript: String = "",
    val lastReply: String = "Standing by offline. Tap the mic or pick a quick action.",
    val showNotesSheet: Boolean = false,
    val showFirstLaunchDialog: Boolean = false,
    val errorBanner: String? = null,
    val isProcessing: Boolean = false,
    val isVerifyingSpeaker: Boolean = false,
    val verifiedSpeakerName: String? = null,
    val enrollment: EnrollmentUiState = EnrollmentUiState(),
    val voiceTest: VoiceTestUiState = VoiceTestUiState(),
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as JarvisApp
    private val repository = app.repository
    private val preferences = app.preferences
    private val modelManager = app.modelManager
    private val aiEngine = app.aiEngine
    private val parser = app.parser
    private val voiceProfileEngine = app.voiceProfileEngine

    private val _uiState = MutableStateFlow(JarvisUiState())
    val uiState: StateFlow<JarvisUiState> = _uiState.asStateFlow()

    val settings: StateFlow<JarvisSettings> = preferences.settings
    val modelFileState: StateFlow<ModelFileState> = modelManager.state
    val engineStatus: StateFlow<EngineStatus> = aiEngine.status

    val notes: StateFlow<List<QuickNoteEntity>> = repository.notes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val commandLogs: StateFlow<List<CommandLogEntity>> = repository.commandLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voiceProfiles: StateFlow<List<VoiceProfileEntity>> = repository.voiceProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _verifyAmplitude = MutableStateFlow(0f)

    private var verifyJob: Job? = null
    private var enrollJob: Job? = null
    private var testJob: Job? = null
    private var activeSpeakerName: String? = null

    private val voiceLoop = JarvisVoiceLoop(
        context = app,
        onTranscriptReady = { transcript ->
            _uiState.value = _uiState.value.copy(liveTranscript = transcript, errorBanner = null)
            submitCommand(transcript, speakerOverride = activeSpeakerName)
        },
        onError = { message ->
            _uiState.value = _uiState.value.copy(
                errorBanner = message,
                orbState = OrbState.ERROR,
            )
        },
    )

    val amplitude: StateFlow<Float> = combine(voiceLoop.amplitude, _verifyAmplitude) { sttAmp, verAmp ->
        maxOf(sttAmp, verAmp)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0f)

    init {
        viewModelScope.launch {
            voiceLoop.partialText.collect { partial ->
                if (partial.isNotBlank()) {
                    _uiState.value = _uiState.value.copy(liveTranscript = partial)
                }
            }
        }
        viewModelScope.launch {
            combine(voiceLoop.phase, _uiState) { phase, ui ->
                when {
                    ui.isVerifyingSpeaker -> OrbState.VERIFYING
                    ui.isProcessing -> OrbState.THINKING
                    phase == VoicePhase.LISTENING -> OrbState.LISTENING
                    phase == VoicePhase.SPEAKING -> OrbState.SPEAKING
                    ui.errorBanner != null -> OrbState.ERROR
                    else -> OrbState.IDLE
                }
            }.collect { computed ->
                if (_uiState.value.orbState != computed) {
                    _uiState.value = _uiState.value.copy(orbState = computed)
                }
            }
        }
        viewModelScope.launch {
            app.openNotesSignal.collect {
                _uiState.value = _uiState.value.copy(showNotesSheet = true)
            }
        }

        when (val fileState = modelManager.state.value) {
            is ModelFileState.Ready -> aiEngine.loadModel(fileState.file)
            is ModelFileState.Missing -> {
                if (!preferences.settings.value.firstLaunchPromptDismissed) {
                    _uiState.value = _uiState.value.copy(showFirstLaunchDialog = true)
                }
            }
            else -> Unit
        }
    }

    fun navigateTo(destination: JarvisDestination) {
        _uiState.value = _uiState.value.copy(destination = destination)
    }

    fun setNotesSheetVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(showNotesSheet = visible)
    }

    fun dismissFirstLaunchDialog() {
        preferences.setFirstLaunchPromptDismissed(true)
        _uiState.value = _uiState.value.copy(showFirstLaunchDialog = false)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorBanner = null, orbState = OrbState.IDLE)
    }

    fun toggleListening() {
        if (verifyJob?.isActive == true) {
            verifyJob?.cancel()
            verifyJob = null
            _verifyAmplitude.value = 0f
            _uiState.value = _uiState.value.copy(isVerifyingSpeaker = false)
            return
        }

        when (voiceLoop.phase.value) {
            VoicePhase.LISTENING -> voiceLoop.stopListening()
            VoicePhase.SPEAKING -> {
                voiceLoop.stopSpeaking()
                beginVoiceCapture()
            }
            VoicePhase.IDLE -> beginVoiceCapture()
        }
    }

    fun startListeningDirect() {
        _uiState.value = _uiState.value.copy(
            destination = JarvisDestination.COMMAND_DECK,
            errorBanner = null,
        )
        beginVoiceCapture()
    }

    private fun beginVoiceCapture() {
        val lockEnabled = preferences.settings.value.voiceLockEnabled
        if (!lockEnabled) {
            activeSpeakerName = null
            _uiState.value = _uiState.value.copy(errorBanner = null, verifiedSpeakerName = null)
            voiceLoop.startListening()
            return
        }

        verifyJob?.cancel()
        verifyJob = viewModelScope.launch {
            val profiles = repository.getVoiceProfiles()
            if (profiles.isEmpty()) {
                activeSpeakerName = null
                _uiState.value = _uiState.value.copy(
                    errorBanner = "Voice Lock is ON, but no voices are enrolled yet. Add a voice in Settings.",
                    verifiedSpeakerName = null,
                )
                return@launch
            }

            voiceLoop.stopSpeaking()
            _uiState.value = _uiState.value.copy(
                isVerifyingSpeaker = true,
                errorBanner = null,
                verifiedSpeakerName = null,
                liveTranscript = "Verifying speaker voice… speak briefly",
            )

            try {
                val sampleResult = voiceProfileEngine.recordEmbedding(
                    durationMs = 2400L,
                    onAmplitude = { amp -> _verifyAmplitude.value = amp },
                )
                _verifyAmplitude.value = 0f
                _uiState.value = _uiState.value.copy(isVerifyingSpeaker = false)

                val probe = sampleResult.getOrElse { err ->
                    _uiState.value = _uiState.value.copy(
                        errorBanner = err.message ?: "Voice check failed.",
                        liveTranscript = "",
                    )
                    return@launch
                }

                val threshold = preferences.settings.value.voiceLockSensitivity.threshold
                val match = voiceProfileEngine.match(probe, profiles, threshold)
                val pct = (match.similarity * 100f).roundToInt()

                if (match.accepted && match.profile != null) {
                    activeSpeakerName = match.profile.name
                    _uiState.value = _uiState.value.copy(
                        verifiedSpeakerName = match.profile.name,
                        liveTranscript = "Verified ${match.profile.name} ($pct%) — listening…",
                        errorBanner = null,
                    )
                    voiceLoop.startListening()
                } else {
                    activeSpeakerName = null
                    val deniedMsg = "Voice not recognized ($pct% match). Access denied."
                    _uiState.value = _uiState.value.copy(
                        verifiedSpeakerName = null,
                        errorBanner = deniedMsg,
                        liveTranscript = "",
                        lastReply = deniedMsg,
                    )
                    if (preferences.settings.value.ttsEnabled) {
                        voiceLoop.speakShort("Voice not recognized. Access denied.")
                    }
                }
            } catch (e: CancellationException) {
                _verifyAmplitude.value = 0f
                _uiState.value = _uiState.value.copy(isVerifyingSpeaker = false)
                throw e
            }
        }
    }

    fun submitCommand(rawText: String, speakerOverride: String? = null) {
        val command = rawText.trim()
        if (command.isEmpty() || _uiState.value.isProcessing) return

        voiceLoop.stopListening()
        val speakerTag = speakerOverride ?: if (preferences.settings.value.voiceLockEnabled) activeSpeakerName else null

        _uiState.value = _uiState.value.copy(
            isProcessing = true,
            liveTranscript = command,
            errorBanner = null,
        )

        viewModelScope.launch {
            val useModel = aiEngine.isReady()
            var replyText: String
            var toolUsed: String?
            var engineLabel: String

            if (useModel) {
                val aiResult = aiEngine.generate(command)
                if (aiResult.isSuccess) {
                    val reply = aiResult.getOrThrow()
                    replyText = reply.text
                    toolUsed = reply.toolUsed
                    engineLabel = "GEMMA"
                } else {
                    val fallback = withContext(Dispatchers.Default) { parser.execute(command) }
                    replyText = fallback.reply
                    toolUsed = fallback.toolUsed
                    engineLabel = "LOCAL"
                }
            } else {
                val parsed = withContext(Dispatchers.Default) { parser.execute(command) }
                replyText = parsed.reply
                toolUsed = parsed.toolUsed
                engineLabel = "LOCAL"
            }

            repository.logCommand(
                userPrompt = command,
                reply = replyText,
                toolUsed = toolUsed,
                engineMode = engineLabel,
                speakerName = speakerTag,
            )

            _uiState.value = _uiState.value.copy(
                isProcessing = false,
                lastReply = replyText,
                errorBanner = null,
            )

            if (preferences.settings.value.ttsEnabled) {
                voiceLoop.speakShort(replyText)
            }
            activeSpeakerName = null
        }
    }

    // --- Voice Lock management ---

    fun setVoiceLockEnabled(enabled: Boolean) {
        preferences.setVoiceLockEnabled(enabled)
        if (!enabled) {
            activeSpeakerName = null
            _uiState.value = _uiState.value.copy(verifiedSpeakerName = null)
        }
    }

    fun setVoiceLockSensitivity(sensitivity: VoiceLockSensitivity) {
        preferences.setVoiceLockSensitivity(sensitivity)
    }

    fun openEnrollDialog() {
        val currentCount = voiceProfiles.value.size
        if (currentCount >= JarvisDatabase.MAX_VOICE_PROFILES) {
            _uiState.value = _uiState.value.copy(
                enrollment = EnrollmentUiState(
                    isOpen = false,
                    errorMessage = "Device limit reached (3/3 voices).",
                )
            )
            return
        }
        _uiState.value = _uiState.value.copy(
            enrollment = EnrollmentUiState(isOpen = true),
            voiceTest = VoiceTestUiState(),
        )
    }

    fun updateEnrollName(name: String) {
        _uiState.value = _uiState.value.copy(
            enrollment = _uiState.value.enrollment.copy(nameDraft = name, errorMessage = null),
        )
    }

    fun recordEnrollSample() {
        val current = _uiState.value.enrollment
        if (current.isRecording || current.sampleCount >= 2) return

        enrollJob?.cancel()
        enrollJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                enrollment = _uiState.value.enrollment.copy(
                    isRecording = true,
                    recordingProgress = 0f,
                    liveAmplitude = 0f,
                    errorMessage = null,
                    statusMessage = "Speak clearly: “Hey Jarvis, this is my voice.”",
                )
            )

            try {
                val result = voiceProfileEngine.recordEmbedding(
                    durationMs = 2800L,
                    onProgress = { p ->
                        _uiState.value = _uiState.value.copy(
                            enrollment = _uiState.value.enrollment.copy(recordingProgress = p),
                        )
                    },
                    onAmplitude = { a ->
                        _uiState.value = _uiState.value.copy(
                            enrollment = _uiState.value.enrollment.copy(liveAmplitude = a),
                        )
                    },
                )

                val vec = result.getOrElse { err ->
                    _uiState.value = _uiState.value.copy(
                        enrollment = _uiState.value.enrollment.copy(
                            isRecording = false,
                            recordingProgress = 0f,
                            liveAmplitude = 0f,
                            statusMessage = null,
                            errorMessage = err.message ?: "Could not capture voice sample.",
                        )
                    )
                    return@launch
                }

                val updatedSamples = _uiState.value.enrollment.recordedSamples + vec
                val msg = if (updatedSamples.size == 1) {
                    "Sample 1 captured! Record a 2nd sample for stronger accuracy, or tap Save."
                } else {
                    "2 samples captured! Ready to save."
                }
                _uiState.value = _uiState.value.copy(
                    enrollment = _uiState.value.enrollment.copy(
                        isRecording = false,
                        recordingProgress = 1f,
                        liveAmplitude = 0f,
                        recordedSamples = updatedSamples,
                        statusMessage = msg,
                        errorMessage = null,
                    )
                )
            } catch (e: CancellationException) {
                _uiState.value = _uiState.value.copy(
                    enrollment = _uiState.value.enrollment.copy(
                        isRecording = false,
                        recordingProgress = 0f,
                        liveAmplitude = 0f,
                    )
                )
                throw e
            }
        }
    }

    fun saveEnrolledVoice() {
        val current = _uiState.value.enrollment
        if (!current.canSave) return

        viewModelScope.launch {
            val combined = voiceProfileEngine.averageEmbeddings(current.recordedSamples)
            val csv = voiceProfileEngine.encodeEmbedding(combined)
            val saveRes = repository.saveVoiceProfile(
                name = current.nameDraft,
                embeddingCsv = csv,
                sampleCount = current.recordedSamples.size,
            )
            if (saveRes.isSuccess) {
                _uiState.value = _uiState.value.copy(
                    enrollment = EnrollmentUiState(isOpen = false),
                )
            } else {
                _uiState.value = _uiState.value.copy(
                    enrollment = current.copy(
                        errorMessage = saveRes.exceptionOrNull()?.message ?: "Could not save voice profile.",
                    )
                )
            }
        }
    }

    fun closeEnrollDialog() {
        enrollJob?.cancel()
        enrollJob = null
        _uiState.value = _uiState.value.copy(
            enrollment = EnrollmentUiState(isOpen = false),
        )
    }

    fun deleteVoiceProfile(id: Long) {
        viewModelScope.launch {
            repository.deleteVoiceProfile(id)
            _uiState.value = _uiState.value.copy(voiceTest = VoiceTestUiState())
        }
    }

    fun testVoiceMatch() {
        if (testJob?.isActive == true) {
            testJob?.cancel()
            testJob = null
            _uiState.value = _uiState.value.copy(voiceTest = VoiceTestUiState())
            return
        }

        testJob = viewModelScope.launch {
            val profiles = repository.getVoiceProfiles()
            if (profiles.isEmpty()) {
                _uiState.value = _uiState.value.copy(
                    voiceTest = VoiceTestUiState(
                        resultMessage = "Enroll at least 1 voice first.",
                        matched = false,
                    )
                )
                return@launch
            }

            _uiState.value = _uiState.value.copy(
                voiceTest = VoiceTestUiState(
                    isTesting = true,
                    resultMessage = "Speak now to test match…",
                )
            )
            try {
                val sampleRes = voiceProfileEngine.recordEmbedding(
                    durationMs = 2400L,
                    onProgress = { p ->
                        _uiState.value = _uiState.value.copy(
                            voiceTest = _uiState.value.voiceTest.copy(progress = p),
                        )
                    },
                    onAmplitude = { a ->
                        _uiState.value = _uiState.value.copy(
                            voiceTest = _uiState.value.voiceTest.copy(amplitude = a),
                        )
                    },
                )
                val probe = sampleRes.getOrElse { err ->
                    _uiState.value = _uiState.value.copy(
                        voiceTest = VoiceTestUiState(
                            resultMessage = err.message ?: "Voice test failed.",
                            matched = false,
                        )
                    )
                    return@launch
                }

                val threshold = preferences.settings.value.voiceLockSensitivity.threshold
                val match = voiceProfileEngine.match(probe, profiles, threshold)
                val pct = (match.similarity * 100f).roundToInt()
                val message = if (match.accepted && match.profile != null) {
                    "Matched: ${match.profile.name} ($pct%)"
                } else {
                    "Not recognized (best: ${match.bestCandidateName ?: "—"} at $pct%)"
                }
                _uiState.value = _uiState.value.copy(
                    voiceTest = VoiceTestUiState(
                        isTesting = false,
                        progress = 1f,
                        amplitude = 0f,
                        resultMessage = message,
                        matched = match.accepted,
                    )
                )
            } catch (e: CancellationException) {
                _uiState.value = _uiState.value.copy(voiceTest = VoiceTestUiState())
                throw e
            }
        }
    }

    // --- Notes, History, Model, System Toggles ---

    fun addNote(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch { repository.addNote(cleaned) }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch { repository.deleteNote(id) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            aiEngine.resetConversation()
            _uiState.value = _uiState.value.copy(
                liveTranscript = "",
                lastReply = "History cleared. Standing by offline.",
            )
        }
    }

    fun downloadModel(url: String = preferences.settings.value.modelDownloadUrl) {
        preferences.setModelDownloadUrl(url)
        preferences.setFirstLaunchPromptDismissed(true)
        _uiState.value = _uiState.value.copy(showFirstLaunchDialog = false)
        modelManager.startDownload(url)
    }

    fun importModelFile(uri: Uri) {
        preferences.setFirstLaunchPromptDismissed(true)
        _uiState.value = _uiState.value.copy(showFirstLaunchDialog = false)
        modelManager.importFromUri(uri) { ok ->
            if (ok) {
                aiEngine.loadModel(modelManager.modelFile)
            }
        }
    }

    fun cancelModelTask() {
        modelManager.cancelActiveTask()
    }

    fun loadModelIfReady() {
        val fileState = modelManager.state.value
        if (fileState is ModelFileState.Ready) {
            aiEngine.loadModel(fileState.file)
        }
    }

    fun unloadModel() {
        aiEngine.unload()
    }

    fun deleteModelFile() {
        aiEngine.unload()
        modelManager.deleteModel()
    }

    fun setTtsEnabled(enabled: Boolean) {
        preferences.setTtsEnabled(enabled)
        if (!enabled) voiceLoop.stopSpeaking()
    }

    fun setShowOnLockScreen(enabled: Boolean) {
        preferences.setShowOnLockScreen(enabled)
    }

    fun setBackgroundServiceEnabled(enabled: Boolean) {
        preferences.setBackgroundServiceEnabled(enabled)
        if (enabled) {
            JarvisService.start(app)
        } else {
            JarvisService.stop(app)
        }
    }

    override fun onCleared() {
        verifyJob?.cancel()
        enrollJob?.cancel()
        testJob?.cancel()
        voiceLoop.release()
        super.onCleared()
    }
}
