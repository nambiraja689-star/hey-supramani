package com.example.security

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Base64
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt

data class SpeakerEnrollmentState(
    val isEnrolled: Boolean = false,
    val sampleCount: Int = 0,
    val hasPin: Boolean = false,
    val lastScore: Float? = null,
    val lastMatched: Boolean? = null,
)

/**
 * On-device voice enrollment, lightweight acoustic speaker check, and salted SHA-256 PIN fallback.
 *
 * HONEST LIMITATION:
 * Lightweight spectral/pitch matching runs 100% locally with zero audio uploaded,
 * and is intended for personal convenience — NOT bank-grade biometrics. It can be
 * affected by noise, illness, or voice recordings. Always keep your device lock screen
 * and fallback PIN active.
 */
class SpeakerProfileManager(private val context: Context) {

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getState(): SpeakerEnrollmentState {
        val vector = loadVector()
        val sampleCount = prefs.getInt(KEY_SAMPLE_COUNT, 0)
        val hasPin = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()
        return SpeakerEnrollmentState(
            isEnrolled = vector != null && sampleCount > 0,
            sampleCount = sampleCount,
            hasPin = hasPin,
            lastScore = if (prefs.contains(KEY_LAST_SCORE)) prefs.getFloat(KEY_LAST_SCORE, 0f) else null,
            lastMatched = if (prefs.contains(KEY_LAST_MATCHED)) prefs.getBoolean(KEY_LAST_MATCHED, false) else null,
        )
    }

    fun hasPin(): Boolean = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun isVoiceEnrolled(): Boolean = loadVector() != null

    fun setFallbackPin(pin: String): Boolean {
        val cleaned = pin.trim()
        if (!cleaned.matches(Regex("^[0-9]{4,6}$"))) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = hashPin(cleaned, salt)
        prefs.edit()
            .putString(KEY_PIN_SALT, saltB64)
            .putString(KEY_PIN_HASH, hashB64)
            .apply()
        return true
    }

    fun verifyFallbackPin(pin: String): Boolean {
        val saltB64 = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val expectedHashB64 = prefs.getString(KEY_PIN_HASH, null) ?: return false
        return try {
            val salt = Base64.decode(saltB64, Base64.NO_WRAP)
            verifyPinHash(pin.trim(), salt, expectedHashB64)
        } catch (_: Exception) {
            false
        }
    }

    fun clearProfile() {
        prefs.edit()
            .remove(KEY_VOICEPRINT)
            .remove(KEY_SAMPLE_COUNT)
            .remove(KEY_LAST_SCORE)
            .remove(KEY_LAST_MATCHED)
            .apply()
    }

    /**
     * Records a short spoken clip on-device (~2.2 seconds at 16 kHz mono) and extracts
     * a local acoustic feature vector without saving or uploading raw audio.
     */
    suspend fun recordVoiceSample(): Result<FloatArray> = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext Result.failure(SecurityException("Microphone permission required."))
        }

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            return@withContext Result.failure(IllegalStateException("Audio input unavailable on this device."))
        }

        val totalSamples = (SAMPLE_RATE * SAMPLE_DURATION_MS) / 1000
        val pcm = ShortArray(totalSamples)
        var recorder: AudioRecord? = null
        try {
            recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf * 2, 8192),
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuf * 2, 8192),
                )
            }
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                return@withContext Result.failure(IllegalStateException("Could not initialize microphone recorder."))
            }

            recorder.startRecording()
            var offset = 0
            val chunk = ShortArray(1024)
            while (offset < totalSamples) {
                val read = recorder.read(chunk, 0, minOf(chunk.size, totalSamples - offset))
                if (read > 0) {
                    System.arraycopy(chunk, 0, pcm, offset, read)
                    offset += read
                } else {
                    break
                }
            }
            val features = computeFeatures(pcm.copyOf(offset), SAMPLE_RATE)
                ?: return@withContext Result.failure(IllegalStateException("Voice sample was too quiet. Please speak clearly."))
            Result.success(features)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
        }
    }

    /**
     * Averages multiple enrollment vectors and persists the normalized local voiceprint.
     */
    fun saveEnrolledSamples(samples: List<FloatArray>): Boolean {
        if (samples.isEmpty()) return false
        val dim = samples.first().size
        if (dim == 0 || samples.any { it.size != dim }) return false
        val avg = FloatArray(dim)
        for (sample in samples) {
            for (i in 0 until dim) avg[i] += sample[i]
        }
        val normalized = l2Normalize(avg) ?: return false
        prefs.edit()
            .putString(KEY_VOICEPRINT, normalized.joinToString(","))
            .putInt(KEY_SAMPLE_COUNT, samples.size)
            .remove(KEY_LAST_SCORE)
            .remove(KEY_LAST_MATCHED)
            .apply()
        return true
    }

    /**
     * Compares a captured feature vector to the enrolled profile.
     * Returns pair(isMatch, similarityScore).
     */
    fun verifyVector(candidate: FloatArray): Pair<Boolean, Float> {
        val enrolled = loadVector() ?: return true to 1.0f
        val score = cosineSimilarity(enrolled, candidate).coerceIn(-1f, 1f)
        val matched = score >= MATCH_THRESHOLD
        prefs.edit()
            .putFloat(KEY_LAST_SCORE, score)
            .putBoolean(KEY_LAST_MATCHED, matched)
            .apply()
        return matched to score
    }

    private fun loadVector(): FloatArray? {
        val raw = prefs.getString(KEY_VOICEPRINT, null) ?: return null
        if (raw.isBlank()) return null
        val values = raw.split(",").mapNotNull { it.toFloatOrNull() }
        return if (values.size == FEATURE_DIM) values.toFloatArray() else null
    }

    companion object {
        private const val PREFS_NAME = "supramani_speaker_profile"
        private const val KEY_VOICEPRINT = "voiceprint_vector"
        private const val KEY_SAMPLE_COUNT = "sample_count"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_LAST_SCORE = "last_score"
        private const val KEY_LAST_MATCHED = "last_matched"

        const val SAMPLE_RATE = 16_000
        const val SAMPLE_DURATION_MS = 2_200
        const val MATCH_THRESHOLD = 0.86f
        const val REQUIRED_SAMPLES = 3

        private val BAND_FREQS_HZ = floatArrayOf(
            130f, 180f, 240f, 320f,
            420f, 550f, 700f, 880f,
            1100f, 1380f, 1700f, 2050f,
            2450f, 2900f, 3400f, 3900f,
        )
        // 16 band log-energies + zero-crossing rate + estimated pitch norm
        val FEATURE_DIM = BAND_FREQS_HZ.size + 2

        fun hashPin(pin: String, salt: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(salt)
            val hashed = digest.digest(pin.toByteArray(Charsets.UTF_8))
            return Base64.encodeToString(hashed, Base64.NO_WRAP)
        }

        fun verifyPinHash(pin: String, salt: ByteArray, expectedBase64: String): Boolean {
            val expected = Base64.decode(expectedBase64, Base64.NO_WRAP)
            val actual = MessageDigest.getInstance("SHA-256").apply {
                update(salt)
            }.digest(pin.toByteArray(Charsets.UTF_8))
            return MessageDigest.isEqual(expected, actual)
        }

        /**
         * Pure-Kotlin acoustic feature extractor over voiced speech frames.
         * Returns an L2-normalized vector or null if audio energy is too low.
         */
        fun computeFeatures(pcm: ShortArray, sampleRate: Int): FloatArray? {
            if (pcm.size < 512) return null
            val frameSize = 512
            val hop = 256
            val bandAccum = DoubleArray(BAND_FREQS_HZ.size)
            var zcrAccum = 0.0
            var pitchAccum = 0.0
            var voicedFrames = 0

            val window = DoubleArray(frameSize) { i ->
                0.5 * (1.0 - cos(2.0 * PI * i / (frameSize - 1)))
            }
            val frame = DoubleArray(frameSize)

            var pos = 0
            while (pos + frameSize <= pcm.size) {
                var energy = 0.0
                var crossings = 0
                var prev = pcm[pos] / 32768.0
                for (i in 0 until frameSize) {
                    val sample = pcm[pos + i] / 32768.0
                    energy += sample * sample
                    if (i > 0 && ((prev >= 0.0 && sample < 0.0) || (prev < 0.0 && sample >= 0.0))) {
                        crossings++
                    }
                    prev = sample
                    frame[i] = sample * window[i]
                }
                val rms = sqrt(energy / frameSize)
                if (rms > 0.015) {
                    voicedFrames++
                    for (b in BAND_FREQS_HZ.indices) {
                        val mag = goertzelPower(frame, BAND_FREQS_HZ[b].toDouble(), sampleRate.toDouble())
                        bandAccum[b] += ln(1.0 + mag * 100.0)
                    }
                    zcrAccum += crossings.toDouble() / frameSize
                    pitchAccum += estimatePitchNormalized(frame, sampleRate)
                }
                pos += hop
            }

            if (voicedFrames < 3) return null

            val features = FloatArray(FEATURE_DIM)
            for (b in BAND_FREQS_HZ.indices) {
                features[b] = (bandAccum[b] / voicedFrames).toFloat()
            }
            features[BAND_FREQS_HZ.size] = ((zcrAccum / voicedFrames) * 5.0).toFloat()
            features[BAND_FREQS_HZ.size + 1] = (pitchAccum / voicedFrames).toFloat()
            return l2Normalize(features)
        }

        private fun goertzelPower(frame: DoubleArray, targetHz: Double, sampleRate: Double): Double {
            val k = (0.5 + (frame.size * targetHz / sampleRate)).toInt()
            val omega = (2.0 * PI * k) / frame.size
            val coeff = 2.0 * cos(omega)
            var q1 = 0.0
            var q2 = 0.0
            for (sample in frame) {
                val q0 = coeff * q1 - q2 + sample
                q2 = q1
                q1 = q0
            }
            val power = q1 * q1 + q2 * q2 - q1 * q2 * coeff
            return abs(power) / (frame.size * frame.size)
        }

        private fun estimatePitchNormalized(frame: DoubleArray, sampleRate: Int): Double {
            val minLag = (sampleRate / 350).coerceAtLeast(16)
            val maxLag = (sampleRate / 85).coerceAtMost(frame.size / 2)
            var bestCorr = 0.0
            var bestLag = minLag
            for (lag in minLag..maxLag) {
                var corr = 0.0
                var i = 0
                while (i + lag < frame.size) {
                    corr += frame[i] * frame[i + lag]
                    i++
                }
                if (corr > bestCorr) {
                    bestCorr = corr
                    bestLag = lag
                }
            }
            val hz = sampleRate.toDouble() / bestLag
            return ((hz - 80.0) / 300.0).coerceIn(0.0, 1.0)
        }

        fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
            if (a.size != b.size || a.isEmpty()) return 0f
            var dot = 0.0
            var normA = 0.0
            var normB = 0.0
            for (i in a.indices) {
                dot += a[i] * b[i]
                normA += a[i] * a[i]
                normB += b[i] * b[i]
            }
            val denom = sqrt(normA) * sqrt(normB)
            return if (denom > 1e-8) (dot / denom).toFloat() else 0f
        }

        private fun l2Normalize(vec: FloatArray): FloatArray? {
            var sumSq = 0.0
            for (v in vec) sumSq += v * v
            val norm = sqrt(sumSq)
            if (norm < 1e-6) return null
            return FloatArray(vec.size) { (vec[it] / norm).toFloat() }
        }
    }
}
