package com.example.ai

import android.content.Context
import android.net.Uri
import com.example.data.JarvisSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

sealed interface ModelFileState {
    data object Missing : ModelFileState
    data class Downloading(
        val bytesDownloaded: Long,
        val totalBytes: Long,
    ) : ModelFileState {
        val progress: Float
            get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else -1f
    }
    data class Importing(val bytesCopied: Long) : ModelFileState
    data class Ready(val file: File, val sizeBytes: Long) : ModelFileState
    data class Error(val message: String) : ModelFileState
}

/**
 * Manages downloading or importing the FunctionGemma .litertlm model file
 * safely into context.filesDir (never inside APK assets).
 */
class ModelManager(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val modelFile: File
        get() = File(appContext.filesDir, JarvisSettings.MODEL_FILENAME)

    private val tempFile: File
        get() = File(appContext.filesDir, "${JarvisSettings.MODEL_FILENAME}.part")

    private val _state = MutableStateFlow<ModelFileState>(initialFileState())
    val state: StateFlow<ModelFileState> = _state.asStateFlow()

    private var activeJob: Job? = null
    @Volatile
    private var activeCall: okhttp3.Call? = null

    private fun initialFileState(): ModelFileState {
        val file = modelFile
        return if (file.exists() && file.length() > MIN_VALID_MODEL_BYTES) {
            ModelFileState.Ready(file, file.length())
        } else {
            ModelFileState.Missing
        }
    }

    fun refresh() {
        if (activeJob?.isActive == true) return
        _state.value = initialFileState()
    }

    fun startDownload(url: String) {
        if (activeJob?.isActive == true) return
        val targetUrl = url.trim()
        if (!targetUrl.startsWith("https://") && !targetUrl.startsWith("http://")) {
            _state.value = ModelFileState.Error("Invalid model URL. Please use a direct https:// link to a .litertlm file.")
            return
        }

        activeJob = scope.launch {
            _state.value = ModelFileState.Downloading(0L, -1L)
            try {
                if (tempFile.exists()) tempFile.delete()
                val request = Request.Builder()
                    .url(targetUrl)
                    .header("Accept", "application/octet-stream")
                    .build()
                val call = httpClient.newCall(request)
                activeCall = call
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        val hint = when (response.code) {
                            401, 403 -> "Authentication required (gated repo). Pick a local .litertlm file or use a public mirror URL."
                            404 -> "Model file not found at that URL (HTTP 404)."
                            else -> "Download failed with HTTP ${response.code}."
                        }
                        _state.value = ModelFileState.Error(hint)
                        return@launch
                    }

                    val body = response.body
                        ?: run {
                            _state.value = ModelFileState.Error("Empty response from server.")
                            return@launch
                        }

                    val totalBytes = body.contentLength()
                    var downloaded = 0L
                    var lastEmit = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                            while (isActive) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmit > 120L) {
                                    _state.value = ModelFileState.Downloading(downloaded, totalBytes)
                                    lastEmit = now
                                }
                            }
                            output.flush()
                        }
                    }

                    if (!isActive) {
                        tempFile.delete()
                        _state.value = initialFileState()
                        return@launch
                    }

                    if (downloaded < MIN_VALID_MODEL_BYTES) {
                        tempFile.delete()
                        _state.value = ModelFileState.Error(
                            "Downloaded file is too small (${formatBytes(downloaded)}). Check that the URL points to a valid .litertlm model."
                        )
                        return@launch
                    }

                    if (modelFile.exists()) modelFile.delete()
                    if (!tempFile.renameTo(modelFile)) {
                        tempFile.copyTo(modelFile, overwrite = true)
                        tempFile.delete()
                    }
                    _state.value = ModelFileState.Ready(modelFile, modelFile.length())
                }
            } catch (e: CancellationException) {
                tempFile.delete()
                _state.value = initialFileState()
                throw e
            } catch (e: Exception) {
                tempFile.delete()
                _state.value = ModelFileState.Error(
                    e.message ?: "Network unavailable. You can import an already-downloaded .litertlm file offline."
                )
            } finally {
                activeCall = null
            }
        }
    }

    fun importFromUri(uri: Uri, onComplete: (Boolean) -> Unit = {}) {
        if (activeJob?.isActive == true) {
            onComplete(false)
            return
        }
        activeJob = scope.launch {
            _state.value = ModelFileState.Importing(0L)
            try {
                if (tempFile.exists()) tempFile.delete()
                var copied = 0L
                var lastEmit = 0L
                val stream = appContext.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Unable to read the selected file.")
                stream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            copied += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit > 120L) {
                                _state.value = ModelFileState.Importing(copied)
                                lastEmit = now
                            }
                        }
                        output.flush()
                    }
                }
                if (copied < MIN_VALID_MODEL_BYTES) {
                    tempFile.delete()
                    _state.value = ModelFileState.Error("Selected file looks too small to be a .litertlm model.")
                    onComplete(false)
                    return@launch
                }
                if (modelFile.exists()) modelFile.delete()
                if (!tempFile.renameTo(modelFile)) {
                    tempFile.copyTo(modelFile, overwrite = true)
                    tempFile.delete()
                }
                _state.value = ModelFileState.Ready(modelFile, modelFile.length())
                onComplete(true)
            } catch (e: CancellationException) {
                tempFile.delete()
                _state.value = initialFileState()
                onComplete(false)
                throw e
            } catch (e: Exception) {
                tempFile.delete()
                _state.value = ModelFileState.Error(e.message ?: "Failed to import .litertlm file.")
                onComplete(false)
            }
        }
    }

    fun cancelActiveTask() {
        activeCall?.cancel()
        activeJob?.cancel()
        activeJob = null
        tempFile.delete()
        _state.value = initialFileState()
    }

    fun deleteModel() {
        cancelActiveTask()
        if (modelFile.exists()) modelFile.delete()
        _state.value = ModelFileState.Missing
    }

    companion object {
        // 1 MB floor rejects HTML error pages while permitting any quantized .litertlm model
        private const val MIN_VALID_MODEL_BYTES = 1_000_000L

        fun formatBytes(bytes: Long): String {
            if (bytes < 0L) return "Unknown"
            val mb = bytes / (1024.0 * 1024.0)
            return if (mb >= 1024.0) {
                String.format("%.2f GB", mb / 1024.0)
            } else {
                String.format("%.1f MB", mb)
            }
        }
    }
}
