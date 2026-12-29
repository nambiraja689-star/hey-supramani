package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.core.VoiceLanguage
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceController"

/**
 * Manages active SpeechRecognizer dictation, subtle wake chime, and natural TTS playback.
 * All SpeechRecognizer calls are marshaled onto the main Looper as required by Android.
 */
class VoiceController(
    context: Context,
    private val onRmsChanged: (Float) -> Unit,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onListeningError: (String) -> Unit,
    private val onSpeakingStateChanged: (Boolean) -> Unit,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var toneGenerator: ToneGenerator? = null
    private var isListeningActive = false

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(appContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) {
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            mainHandler.post { onSpeakingStateChanged(true) }
                        }

                        override fun onDone(utteranceId: String?) {
                            mainHandler.postDelayed({ onSpeakingStateChanged(false) }, 350L)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            mainHandler.postDelayed({ onSpeakingStateChanged(false) }, 250L)
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            mainHandler.postDelayed({ onSpeakingStateChanged(false) }, 250L)
                        }
                    })
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "TTS init failed", e)
        }
    }

    fun isRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(appContext)

    fun playActivationChime(enabled: Boolean) {
        if (!enabled) return
        try {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55)
            }
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 130)
        } catch (e: Exception) {
            Log.w(TAG, "Could not play activation chime", e)
        }
    }

    fun startListening(language: VoiceLanguage) {
        mainHandler.post {
            stopSpeakingInternal()
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                onListeningError("Speech recognition service is not available on this device.")
                return@post
            }

            try {
                destroyRecognizerInternal()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
                speechRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        isListeningActive = true
                    }

                    override fun onBeginningOfSpeech() = Unit

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        onRmsChanged(normalized)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        isListeningActive = false
                        onRmsChanged(0.15f)
                    }

                    override fun onError(error: Int) {
                        isListeningActive = false
                        onRmsChanged(0f)
                        val message = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check microphone access."
                            SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap mic and try again."
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard. Listening paused."
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Microphone is busy. Wait a moment and retry."
                            SpeechRecognizer.ERROR_CLIENT -> ""
                            else -> "Voice recognition error ($error)."
                        }
                        if (message.isNotEmpty()) {
                            onListeningError(message)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        isListeningActive = false
                        onRmsChanged(0f)
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull().orEmpty().trim()
                        if (text.isNotEmpty()) {
                            onFinalResult(text)
                        } else {
                            onListeningError("No speech detected. Try again.")
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull().orEmpty().trim()
                        if (text.isNotEmpty()) {
                            onPartialResult(text)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.recognitionLocale)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.recognitionLocale)
                    putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayListOf("ta-IN", "en-IN"))
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                }
                recognizer.startListening(intent)
                isListeningActive = true
            } catch (e: Exception) {
                isListeningActive = false
                Log.e(TAG, "Failed to start SpeechRecognizer", e)
                onListeningError("Unable to start microphone listening: ${e.localizedMessage}")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                if (isListeningActive) {
                    speechRecognizer?.stopListening()
                }
                speechRecognizer?.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping recognizer", e)
            } finally {
                isListeningActive = false
                onRmsChanged(0f)
            }
        }
    }

    fun speak(text: String, language: VoiceLanguage, speechRate: Float, enabled: Boolean) {
        if (!enabled || text.isBlank()) return
        mainHandler.post {
            // Always close active SpeechRecognizer BEFORE speaking so the assistant never hears itself.
            destroyRecognizerInternal()
            isListeningActive = false
            onRmsChanged(0f)
            if (!ttsReady) {
                onSpeakingStateChanged(false)
                return@post
            }
            try {
                onSpeakingStateChanged(true)
                val desiredLocale = Locale.forLanguageTag(language.ttsLanguageTag)
                val result = tts?.setLanguage(desiredLocale)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale.forLanguageTag("en-IN"))
                }
                tts?.setSpeechRate(speechRate.coerceIn(0.75f, 1.4f))
                tts?.setPitch(1.0f)
                val utteranceId = UUID.randomUUID().toString()
                val queued = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                if (queued != TextToSpeech.SUCCESS) {
                    onSpeakingStateChanged(false)
                }
            } catch (e: Exception) {
                Log.e(TAG, "TTS speak failed", e)
                onSpeakingStateChanged(false)
            }
        }
    }

    fun stopSpeaking() {
        mainHandler.post { stopSpeakingInternal() }
    }

    private fun stopSpeakingInternal() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        onSpeakingStateChanged(false)
    }

    private fun destroyRecognizerInternal() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    fun release() {
        mainHandler.post {
            destroyRecognizerInternal()
            stopSpeakingInternal()
            tts?.shutdown()
            tts = null
            toneGenerator?.release()
            toneGenerator = null
        }
    }
}
