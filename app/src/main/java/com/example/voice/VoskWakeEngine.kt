package com.example.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.core.WakeDetectionResult
import com.example.core.WakeWordMatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

private const val TAG = "VoskWakeEngine"

/**
 * Continuous, 100% offline wake-word engine powered by the bundled Vosk Indian-English model
 * and a single AudioRecord session. Never loops Android SpeechRecognizer and never emits
 * system beeps while waiting for "Supramani" / "Hey Supramani".
 */
class VoskWakeEngine(
    private val context: Context,
    private val onStatus: (String) -> Unit,
    private val onHeardPartial: (String) -> Unit,
    private val onRmsChanged: (Float) -> Unit,
    private val onWakeDetected: (WakeDetectionResult) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val matcher = WakeWordMatcher(cooldownMs = 2200L)
    private val isPaused = AtomicBoolean(true)
    private val isReleased = AtomicBoolean(false)

    @Volatile
    private var model: Model? = null
    @Volatile
    private var activeRecorder: AudioRecord? = null
    @Volatile
    private var listenJob: Job? = null
    @Volatile
    private var sensitivity: Float = 0.6f
    @Volatile
    private var lastReportedPartial: String = ""

    fun setSensitivity(value: Float) {
        val clamped = value.coerceIn(0.2f, 1.0f)
        sensitivity = clamped
        matcher.sensitivity = clamped
    }

    fun start(initialSensitivity: Float) {
        if (isReleased.get()) return
        setSensitivity(initialSensitivity)
        isPaused.set(false)
        matcher.resetCooldown()
        if (listenJob?.isActive == true) return

        listenJob = scope.launch {
            if (!hasMicPermission()) {
                onError("Microphone permission is required for offline wake listening.")
                return@launch
            }

            // Load bundled Vosk model once and reuse across pause/resume cycles.
            val loadedModel = model ?: run {
                onStatus("Loading offline Vosk wake model...")
                LibVosk.setLogLevel(LogLevel.WARNINGS)
                val unpacked = VoskModelStore.ensureUnpacked(context)
                val dir = unpacked.getOrElse { err ->
                    val msg = "Offline wake model failed to unpack: ${err.localizedMessage ?: "storage error"}"
                    Log.e(TAG, msg, err)
                    onError(msg)
                    return@launch
                }
                try {
                    Model(dir.absolutePath).also { model = it }
                } catch (e: Exception) {
                    val msg = "Offline wake model failed to initialize: ${e.localizedMessage ?: "native error"}"
                    Log.e(TAG, msg, e)
                    onError(msg)
                    return@launch
                }
            }

            if (isPaused.get() || isReleased.get() || !isActive) return@launch

            var recognizer: Recognizer? = null
            var recorder: AudioRecord? = null
            try {
                recognizer = Recognizer(loadedModel, SAMPLE_RATE.toFloat(), WAKE_GRAMMAR_JSON).apply {
                    setMaxAlternatives(0)
                    setWords(false)
                }

                val minBuf = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                )
                if (minBuf <= 0) {
                    onError("AudioRecord buffer unavailable (code $minBuf).")
                    return@launch
                }
                val bufferSize = maxOf(minBuf * 2, READ_CHUNK_SAMPLES * 4)
                recorder = createAudioRecord(bufferSize)
                if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                    recorder?.release()
                    onError("Microphone could not be opened for offline wake detection.")
                    return@launch
                }

                activeRecorder = recorder
                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    onError("Microphone refused to start recording (check if another app is using it).")
                    return@launch
                }

                lastReportedPartial = ""
                onStatus("Offline Vosk listening for \"Hey Supramani\"")

                val pcmBuffer = ShortArray(READ_CHUNK_SAMPLES)
                while (isActive && !isPaused.get() && !isReleased.get()) {
                    val read = recorder.read(pcmBuffer, 0, pcmBuffer.size)
                    if (read < 0) {
                        onError("AudioRecord read error ($read). Check microphone availability.")
                        break
                    }
                    if (read == 0) continue

                    val rms = computeNormalizedRms(pcmBuffer, read)
                    onRmsChanged(rms)

                    // Gently gate pure electrical noise floor scaled slightly by sensitivity slider.
                    val noiseFloor = (0.018f - (sensitivity - 0.2f) * 0.012f).coerceIn(0.004f, 0.02f)
                    val chunkActive = rms >= noiseFloor

                    if (recognizer.acceptWaveForm(pcmBuffer, read)) {
                        val finalText = parseVoskText(recognizer.result, "text")
                        if (finalText.isNotBlank() && finalText != "[unk]") {
                            reportHeard(finalText)
                            if (checkAndEmitWake(finalText, chunkActive = true)) {
                                break
                            }
                        }
                        lastReportedPartial = ""
                    } else if (chunkActive) {
                        val partial = parseVoskText(recognizer.partialResult, "partial")
                        if (partial.isNotBlank() && partial != "[unk]" && partial != lastReportedPartial) {
                            lastReportedPartial = partial
                            reportHeard(partial)
                            if (checkAndEmitWake(partial, chunkActive = true)) {
                                break
                            }
                        }
                    }
                }
            } catch (e: SecurityException) {
                Log.e(TAG, "Mic permission revoked", e)
                onError("Microphone permission revoked.")
            } catch (e: Exception) {
                Log.e(TAG, "Vosk wake loop error", e)
                if (!isPaused.get() && !isReleased.get()) {
                    onError("Offline wake engine error: ${e.localizedMessage ?: "unknown"}")
                }
            } finally {
                onRmsChanged(0f)
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
                if (activeRecorder === recorder) activeRecorder = null
                runCatching { recognizer?.close() }
            }
        }
    }

    /**
     * Stops the AudioRecord loop immediately so Android SpeechRecognizer can claim the mic
     * cleanly without ERROR_RECOGNIZER_BUSY. Keeps the Vosk Model cached in memory.
     */
    fun pauseAndReleaseMic() {
        isPaused.set(true)
        runCatching { activeRecorder?.stop() }
        val job = listenJob
        listenJob = null
        job?.cancel()
        onRmsChanged(0f)
    }

    /**
     * Waits briefly for the AudioRecord release on a background thread before handing off.
     */
    suspend fun pauseAndAwaitMicRelease() {
        isPaused.set(true)
        runCatching { activeRecorder?.stop() }
        val job = listenJob
        listenJob = null
        job?.cancel()
        job?.join()
        onRmsChanged(0f)
    }

    fun release() {
        isReleased.set(true)
        isPaused.set(true)
        runCatching { activeRecorder?.stop() }
        listenJob?.cancel()
        listenJob = null
        val m = model
        model = null
        if (m != null) {
            runCatching { m.close() }
        }
        scope.cancel()
        onRmsChanged(0f)
    }

    private fun reportHeard(raw: String) {
        val cleaned = raw.replace("[unk]", "").replace(Regex("\\s+"), " ").trim()
        if (cleaned.isNotEmpty()) {
            onHeardPartial(cleaned)
        }
    }

    private fun checkAndEmitWake(raw: String, chunkActive: Boolean): Boolean {
        if (!chunkActive) return false
        val cleaned = raw.replace("[unk]", "").replace(Regex("\\s+"), " ").trim()
        if (cleaned.isEmpty()) return false
        val result = matcher.evaluate(cleaned)
        if (result.matched) {
            isPaused.set(true)
            onWakeDetected(result)
            return true
        }
        return false
    }

    private fun createAudioRecord(bufferSize: Int): AudioRecord? {
        val voiceRec = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
        }.getOrNull()
        if (voiceRec != null && voiceRec.state == AudioRecord.STATE_INITIALIZED) {
            return voiceRec
        }
        voiceRec?.release()
        return runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
        }.getOrNull()
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val READ_CHUNK_SAMPLES = 2_048 // ~128 ms responsive wake frames

        /**
         * Grammar restricted exclusively to tokens verified present in vosk-model-small-en-in-0.4
         * graph/Gr.fst plus [unk] so background conversation is safely absorbed without false wakes.
         */
        const val WAKE_GRAMMAR_JSON = """[
            "hey supra mani",
            "hey super mani",
            "hey supra money",
            "hey super money",
            "hey supra many",
            "hey super many",
            "hey super monies",
            "hey supra monies",
            "hey supreme mani",
            "hey subramanian",
            "hey sub bra mani",
            "hey sub ram mani",
            "hey so bra mani",
            "hey so bra money",
            "hey superman",
            "hi supra mani",
            "hi super mani",
            "hi supra money",
            "hi super money",
            "hi subramanian",
            "supra mani",
            "super mani",
            "supra money",
            "super money",
            "supra many",
            "super many",
            "super monies",
            "supra monies",
            "supreme mani",
            "subramanian",
            "sub bra mani",
            "sub ram mani",
            "so bra mani",
            "so bra money",
            "sub raman",
            "superman",
            "stop listening",
            "go to sleep",
            "hey",
            "hi",
            "hay",
            "ok",
            "okay",
            "supra",
            "super",
            "supreme",
            "superman",
            "subramanian",
            "sub",
            "sup",
            "so",
            "bra",
            "ram",
            "raman",
            "mani",
            "money",
            "many",
            "monies",
            "man",
            "knee",
            "stop",
            "listen",
            "listening",
            "sleep",
            "[unk]"
        ]"""

        fun parseVoskText(json: String?, field: String): String {
            if (json.isNullOrBlank()) return ""
            return try {
                JSONObject(json).optString(field, "").trim()
            } catch (_: Exception) {
                ""
            }
        }

        fun computeNormalizedRms(samples: ShortArray, count: Int): Float {
            if (count <= 0) return 0f
            var sumSq = 0.0
            for (i in 0 until count) {
                val s = samples[i] / 32768.0
                sumSq += s * s
            }
            val rms = sqrt(sumSq / count).toFloat()
            return (rms * 5.0f).coerceIn(0f, 1f)
        }
    }
}
