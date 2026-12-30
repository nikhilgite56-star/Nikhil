package com.example.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.example.data.VoiceProfileEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class SpeakerMatchResult(
    val profile: VoiceProfileEntity?,
    val bestCandidateName: String?,
    val similarity: Float,
    val accepted: Boolean,
)

/**
 * 100% offline acoustic speaker verification engine.
 * Captures 16 kHz mono PCM via AudioRecord and builds a compact L2-normalized
 * MFCC voiceprint vector (mean + std across voiced frames, plus ZCR) in pure Kotlin.
 */
class VoiceProfileEngine(private val context: Context) {

    private val melFilters: Array<FloatArray> by lazy { buildMelFilterbank() }
    private val hammingWindow: FloatArray by lazy {
        FloatArray(FFT_SIZE) { i ->
            (0.54 - 0.46 * cos(2.0 * PI * i / (FFT_SIZE - 1))).toFloat()
        }
    }

    suspend fun recordEmbedding(
        durationMs: Long = 2800L,
        onProgress: (Float) -> Unit = {},
        onAmplitude: (Float) -> Unit = {},
    ): Result<FloatArray> = withContext(Dispatchers.IO) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            return@withContext Result.failure(SecurityException("Microphone permission is required."))
        }

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            return@withContext Result.failure(IllegalStateException("Audio recording is unavailable on this device."))
        }

        val targetSamples = ((SAMPLE_RATE * durationMs) / 1000L).toInt()
        val samples = ShortArray(targetSamples)
        val bufferSize = maxOf(minBuf * 2, FFT_SIZE * 2)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return@withContext Result.failure(IllegalStateException("Could not initialize microphone recorder."))
        }

        try {
            recorder.startRecording()
            var collected = 0
            val chunk = ShortArray(1024)
            while (collected < targetSamples && currentCoroutineContext().isActive) {
                val read = recorder.read(chunk, 0, minOf(chunk.size, targetSamples - collected))
                if (read > 0) {
                    System.arraycopy(chunk, 0, samples, collected, read)
                    collected += read

                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val v = chunk[i] / 32768.0
                        sumSq += v * v
                    }
                    val rms = sqrt(sumSq / read).toFloat()
                    onAmplitude((rms * 7.5f).coerceIn(0f, 1f))
                    onProgress((collected.toFloat() / targetSamples).coerceIn(0f, 1f))
                } else if (read < 0) {
                    break
                }
            }
            if (!currentCoroutineContext().isActive) {
                throw CancellationException("Recording cancelled")
            }
            onAmplitude(0f)
            onProgress(1f)

            val used = if (collected < targetSamples) samples.copyOf(collected) else samples
            extractVoiceprint(used)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try {
                recorder.stop()
            } catch (_: Exception) {
            }
            recorder.release()
            onAmplitude(0f)
        }
    }

    fun averageEmbeddings(samples: List<FloatArray>): FloatArray {
        require(samples.isNotEmpty())
        val dim = samples.first().size
        val sum = FloatArray(dim)
        for (vec in samples) {
            for (i in 0 until dim) {
                sum[i] += vec[i]
            }
        }
        return l2Normalize(sum)
    }

    fun match(
        probe: FloatArray,
        profiles: List<VoiceProfileEntity>,
        threshold: Float,
    ): SpeakerMatchResult {
        if (profiles.isEmpty()) {
            return SpeakerMatchResult(null, null, 0f, false)
        }
        var bestProfile: VoiceProfileEntity? = null
        var bestScore = -1f
        for (profile in profiles) {
            val ref = decodeEmbedding(profile.embeddingCsv) ?: continue
            val score = cosineSimilarity(probe, ref)
            if (score > bestScore) {
                bestScore = score
                bestProfile = profile
            }
        }
        val clamped = bestScore.coerceIn(0f, 1f)
        val accepted = bestProfile != null && clamped >= threshold
        return SpeakerMatchResult(
            profile = if (accepted) bestProfile else null,
            bestCandidateName = bestProfile?.name,
            similarity = clamped,
            accepted = accepted,
        )
    }

    fun encodeEmbedding(vector: FloatArray): String =
        vector.joinToString(",") { "%.6f".format(java.util.Locale.US, it) }

    fun decodeEmbedding(csv: String): FloatArray? {
        val parts = csv.split(",")
        if (parts.size != EMBEDDING_DIM) return null
        val out = FloatArray(EMBEDDING_DIM)
        for (i in parts.indices) {
            out[i] = parts[i].trim().toFloatOrNull() ?: return null
        }
        return out
    }

    private fun extractVoiceprint(pcm: ShortArray): Result<FloatArray> {
        if (pcm.size < FFT_SIZE * 4) {
            return Result.failure(IllegalStateException("Recording was too short. Please speak clearly."))
        }

        // Convert to float [-1, 1] and apply pre-emphasis filter
        val signal = FloatArray(pcm.size)
        var prev = 0f
        for (i in pcm.indices) {
            val x = pcm[i] / 32768f
            signal[i] = x - PRE_EMPHASIS * prev
            prev = x
        }

        val frameCount = ((signal.size - FFT_SIZE) / HOP_SIZE) + 1
        val energies = FloatArray(frameCount)
        val frames = ArrayList<FloatArray>(frameCount)
        val zcrs = ArrayList<Float>(frameCount)

        for (f in 0 until frameCount) {
            val start = f * HOP_SIZE
            var e = 0.0
            for (i in 0 until FFT_SIZE) {
                val s = signal[start + i]
                e += (s * s)
            }
            energies[f] = sqrt(e / FFT_SIZE).toFloat()
        }

        val maxEnergy = energies.maxOrNull() ?: 0f
        if (maxEnergy < 0.012f) {
            return Result.failure(IllegalStateException("Too quiet — please speak louder and closer to the mic."))
        }
        val vadThreshold = maxOf(0.012f, maxEnergy * 0.22f)

        val real = FloatArray(FFT_SIZE)
        val imag = FloatArray(FFT_SIZE)
        val power = FloatArray(FFT_SIZE / 2 + 1)
        val melLog = FloatArray(NUM_MEL_FILTERS)

        for (f in 0 until frameCount) {
            if (energies[f] < vadThreshold) continue
            val start = f * HOP_SIZE

            var zeroCrossings = 0
            for (i in 0 until FFT_SIZE) {
                val s = signal[start + i]
                real[i] = s * hammingWindow[i]
                imag[i] = 0f
                if (i > 0 && ((signal[start + i] >= 0f) != (signal[start + i - 1] >= 0f))) {
                    zeroCrossings++
                }
            }
            zcrs.add(zeroCrossings.toFloat() / FFT_SIZE)

            fftInPlace(real, imag)
            for (k in 0..FFT_SIZE / 2) {
                power[k] = real[k] * real[k] + imag[k] * imag[k]
            }

            for (m in 0 until NUM_MEL_FILTERS) {
                val filter = melFilters[m]
                var acc = 0f
                for (k in filter.indices) {
                    if (filter[k] > 0f) {
                        acc += power[k] * filter[k]
                    }
                }
                melLog[m] = ln(maxOf(acc, 1e-8f).toDouble()).toFloat()
            }

            frames.add(dct(melLog, NUM_MFCC))
        }

        if (frames.size < MIN_VOICED_FRAMES) {
            return Result.failure(
                IllegalStateException("Not enough clear speech detected. Speak a full phrase like “Hey Jarvis, unlock my voice”.")
            )
        }

        // Compute mean & std of MFCCs (skip c0 energy dominance by weighting lightly) + ZCR mean/std
        val mean = FloatArray(NUM_MFCC)
        for (vec in frames) {
            for (i in 0 until NUM_MFCC) mean[i] += vec[i]
        }
        for (i in 0 until NUM_MFCC) mean[i] /= frames.size

        val std = FloatArray(NUM_MFCC)
        for (vec in frames) {
            for (i in 0 until NUM_MFCC) {
                val d = vec[i] - mean[i]
                std[i] += d * d
            }
        }
        for (i in 0 until NUM_MFCC) std[i] = sqrt(std[i] / frames.size)

        val zcrMean = zcrs.average().toFloat()
        val zcrStd = sqrt(zcrs.map { (it - zcrMean) * (it - zcrMean) }.average()).toFloat()

        // Cepstral emphasis: lower/mid formants carry strongest speaker identity; damp c0 energy shift
        val embedding = FloatArray(EMBEDDING_DIM)
        for (i in 0 until NUM_MFCC) {
            val weight = if (i == 0) 0.15f else 1.0f + (0.04f * (NUM_MFCC - i))
            embedding[i] = mean[i] * weight
            embedding[NUM_MFCC + i] = std[i] * (if (i == 0) 0.1f else 0.55f)
        }
        embedding[NUM_MFCC * 2] = zcrMean * 6.0f
        embedding[NUM_MFCC * 2 + 1] = zcrStd * 4.0f

        return Result.success(l2Normalize(embedding))
    }

    private fun buildMelFilterbank(): Array<FloatArray> {
        val bins = FFT_SIZE / 2 + 1
        val lowMel = hzToMel(80.0)
        val highMel = hzToMel(7600.0)
        val melPoints = DoubleArray(NUM_MEL_FILTERS + 2) { i ->
            lowMel + (highMel - lowMel) * i / (NUM_MEL_FILTERS + 1)
        }
        val binPoints = IntArray(NUM_MEL_FILTERS + 2) { i ->
            val hz = melToHz(melPoints[i])
            ((FFT_SIZE + 1) * hz / SAMPLE_RATE).toInt().coerceIn(0, bins - 1)
        }

        return Array(NUM_MEL_FILTERS) { m ->
            val filter = FloatArray(bins)
            val left = binPoints[m]
            val center = maxOf(binPoints[m + 1], left + 1)
            val right = maxOf(binPoints[m + 2], center + 1)
            for (k in left until minOf(center, bins)) {
                filter[k] = (k - left).toFloat() / (center - left)
            }
            for (k in center until minOf(right, bins)) {
                filter[k] = (right - k).toFloat() / (right - center)
            }
            filter
        }
    }

    private fun dct(input: FloatArray, numCoeff: Int): FloatArray {
        val n = input.size
        val out = FloatArray(numCoeff)
        val factor = PI / n
        for (k in 0 until numCoeff) {
            var sum = 0.0
            for (i in 0 until n) {
                sum += input[i] * cos(factor * (i + 0.5) * k)
            }
            out[k] = sum.toFloat()
        }
        return out
    }

    private fun fftInPlace(real: FloatArray, imag: FloatArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wlenR = cos(ang).toFloat()
            val wlenI = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var wr = 1f
                var wi = 0f
                val half = len / 2
                for (k in 0 until half) {
                    val ur = real[i + k]
                    val ui = imag[i + k]
                    val vr = real[i + k + half] * wr - imag[i + k + half] * wi
                    val vi = real[i + k + half] * wi + imag[i + k + half] * wr
                    real[i + k] = ur + vr
                    imag[i + k] = ui + vi
                    real[i + k + half] = ur - vr
                    imag[i + k + half] = ui - vi
                    val nextWr = wr * wlenR - wi * wlenI
                    wi = wr * wlenI + wi * wlenR
                    wr = nextWr
                }
                i += len
            }
            len = len shl 1
        }
    }

    private fun l2Normalize(vec: FloatArray): FloatArray {
        var normSq = 0.0
        for (v in vec) normSq += (v * v)
        val norm = sqrt(normSq).toFloat()
        if (norm < 1e-8f) return vec
        return FloatArray(vec.size) { i -> vec[i] / norm }
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = sqrt(na * nb)
        return if (denom < 1e-8) 0f else (dot / denom).toFloat()
    }

    private fun hzToMel(hz: Double): Double = 2595.0 * log10(1.0 + hz / 700.0)
    private fun melToHz(mel: Double): Double = 700.0 * (10.0.pow(mel / 2595.0) - 1.0)

    companion object {
        private const val SAMPLE_RATE = 16000
        private const val FFT_SIZE = 512
        private const val HOP_SIZE = 160
        private const val NUM_MEL_FILTERS = 24
        private const val NUM_MFCC = 13
        private const val PRE_EMPHASIS = 0.97f
        private const val MIN_VOICED_FRAMES = 18
        const val EMBEDDING_DIM = NUM_MFCC * 2 + 2 // 28 compact floats
    }
}
