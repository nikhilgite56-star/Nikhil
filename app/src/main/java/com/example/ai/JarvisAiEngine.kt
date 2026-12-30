package com.example.ai

import android.content.Context
import com.example.tools.JarvisTools
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.tool
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

sealed interface EngineStatus {
    data object Unloaded : EngineStatus
    data object Loading : EngineStatus
    data class Ready(val modelPath: String) : EngineStatus
    data class Error(val message: String) : EngineStatus
}

data class EngineReply(
    val text: String,
    val toolUsed: String?,
)

/**
 * Memory-safe LiteRT-LM wrapper tuned for 4GB/6GB Dimensity 6300 phones:
 * - Single dedicated background thread for initialize / inference / cancel / close
 * - CPU backend (YNNPACK) with maxNumTokens = 512
 * - Automatic tool calling wired to JarvisTools
 */
class JarvisAiEngine(
    context: Context,
    private val jarvisTools: JarvisTools,
) {
    private val cacheDirPath = context.applicationContext.cacheDir.path
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "jarvis-litertlm-thread").apply { isDaemon = true }
    }
    private val dispatcher = executor.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var conversation: Conversation? = null
    @Volatile
    private var isGenerating: Boolean = false
    @Volatile
    private var lastToolTriggered: String? = null

    private val _status = MutableStateFlow<EngineStatus>(EngineStatus.Unloaded)
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    fun isReady(): Boolean = _status.value is EngineStatus.Ready

    fun notifyToolTriggered(name: String) {
        lastToolTriggered = name
    }

    fun loadModel(modelFile: File) {
        if (!modelFile.exists()) {
            _status.value = EngineStatus.Error("Model file not found on device.")
            return
        }
        val modelPath = modelFile.absolutePath
        scope.launch {
            mutex.withLock {
                val current = _status.value
                if (current is EngineStatus.Ready && current.modelPath == modelPath) {
                    return@withLock
                }
                releaseLocked()
                _status.value = EngineStatus.Loading
                var candidateEngine: Engine? = null
                try {
                    val config = EngineConfig(
                        modelPath = modelPath,
                        backend = Backend.CPU(),
                        maxNumTokens = MAX_NUM_TOKENS,
                        cacheDir = cacheDirPath,
                    )
                    val initialized = Engine(config)
                    initialized.initialize()
                    candidateEngine = initialized
                    engine = initialized
                    conversation = initialized.createConversation(buildConversationConfig())
                    _status.value = EngineStatus.Ready(modelPath)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Only close engine if initialize() succeeded
                    if (candidateEngine != null && engine === candidateEngine) {
                        releaseLocked()
                    } else {
                        engine = null
                        conversation = null
                    }
                    _status.value = EngineStatus.Error(
                        e.message ?: "Failed to initialize LiteRT-LM FunctionGemma engine."
                    )
                }
            }
        }
    }

    suspend fun generate(prompt: String): Result<EngineReply> = withContext(dispatcher) {
        mutex.withLock {
            val activeConversation = conversation
                ?: return@withContext Result.failure(IllegalStateException("Model is not loaded."))
            if (isGenerating) {
                return@withContext Result.failure(IllegalStateException("Jarvis is still processing the previous command."))
            }
            lastToolTriggered = null
            isGenerating = true
            try {
                val response = activeConversation.sendMessage(prompt)
                val replyText = response.toString().trim().ifEmpty {
                    if (lastToolTriggered != null) "Done." else "I handled that request."
                }
                Result.success(EngineReply(text = replyText, toolUsed = lastToolTriggered))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                isGenerating = false
            }
        }
    }

    fun resetConversation() {
        scope.launch {
            mutex.withLock {
                val activeEngine = engine ?: return@withLock
                while (isGenerating) {
                    conversation?.cancelProcess()
                    delay(80)
                }
                conversation?.close()
                conversation = activeEngine.createConversation(buildConversationConfig())
            }
        }
    }

    fun unload() {
        scope.launch {
            mutex.withLock {
                releaseLocked()
                _status.value = EngineStatus.Unloaded
            }
        }
    }

    private suspend fun releaseLocked() {
        while (isGenerating) {
            conversation?.cancelProcess()
            delay(80)
        }
        try {
            conversation?.close()
        } catch (_: Exception) {
        } finally {
            conversation = null
        }
        try {
            engine?.close()
        } catch (_: Exception) {
        } finally {
            engine = null
        }
    }

    fun shutdown() {
        scope.launch {
            mutex.withLock { releaseLocked() }
            executor.shutdown()
        }.invokeOnCompletion { scope.cancel() }
    }

    private fun buildConversationConfig(): ConversationConfig = ConversationConfig(
        systemInstruction = Contents.of(SYSTEM_INSTRUCTION),
        tools = listOf(tool(jarvisTools)),
        automaticToolCalling = true,
    )

    companion object {
        const val MAX_NUM_TOKENS = 512
        private const val SYSTEM_INSTRUCTION =
            "You are Jarvis Offline, a concise on-device Android assistant. " +
                "Always call the most relevant device tool for actions like flashlight, battery, alarms, timers, volume, apps, YouTube, calls, messages, and notes. " +
                "Reply in one or two short sentences suitable for spoken output."
    }
}
