package com.example.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.SupramaniAiBrain
import com.example.core.AssistantPreferences
import com.example.core.BackgroundDiagnostics
import com.example.core.CommandStatus
import com.example.core.DeviceAction
import com.example.core.OfflineCommandParser
import com.example.core.PreferencesRepository
import com.example.core.WakeDetectionResult
import com.example.core.WakeEngineMode
import com.example.data.AppDatabase
import com.example.data.HistoryEntity
import com.example.data.HistoryRepository
import com.example.device.DeviceActionExecutor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "WakeWordService"
private const val EXTRA_ADDITIONAL_LANGUAGES_KEY = "android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES"

data class WakeServiceEvent(
    val phrase: String,
    val trailingCommand: String,
    val isStopCommand: Boolean,
    val handledInBackground: Boolean = false,
)

/**
 * Foreground microphone assistant service powered by a bundled offline Vosk wake-word engine.
 *
 * Flow:
 * 1. Continuous offline AudioRecord -> Vosk (NO SpeechRecognizer loop, NO repeated beeps).
 * 2. On "Supramani" / "Hey Supramani": release mic, beep ONCE, say "சொல்லுங்க".
 * 3. Start Android SpeechRecognizer ONLY now in ta-IN & en-IN (with single locale fallback).
 * 4. Parse Tamil/English command locally first (e.g. "கேமரா" -> Camera) or Gemini online.
 * 5. Resume offline Vosk wake listening cleanly.
 */
class WakeWordService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val aiBrain = SupramaniAiBrain()

    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var historyRepo: HistoryRepository
    private lateinit var actionExecutor: DeviceActionExecutor
    private lateinit var voskEngine: VoskWakeEngine

    private var currentPrefs = AssistantPreferences()
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var toneGenerator: ToneGenerator? = null

    private var isStopping = false
    private var isUserPaused = false
    private var isPausedByUi = false
    private var isCapturingCommand = false
    private var isHandlingWake = false
    private var wakeFlowJob: Job? = null
    private var systemReceiversRegistered = false
    private var networkCallbackRegistered = false

    private val commandTimeoutRunnable = Runnable {
        if (isCapturingCommand) {
            isCapturingCommand = false
            destroyRecognizer()
            val msg = "No command heard within ${currentPrefs.listeningTimeoutSeconds}s."
            setLastError(msg)
            resumeVoskWake("Resuming offline wake listening")
        }
    }

    private val systemStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> {
                    _diagnostics.update { it.copy(isScreenOn = true) }
                    if (canRunWakeLoop()) {
                        resumeVoskWake("Screen on — offline Vosk wake active")
                    }
                }
                Intent.ACTION_SCREEN_OFF -> {
                    _diagnostics.update { it.copy(isScreenOn = false) }
                    val note = if (isBatterySaverActive()) {
                        "Screen off with Battery Saver — OEM may pause wake detection"
                    } else {
                        "Screen off — offline wake active while permitted by Android/Samsung"
                    }
                    updateNotification(note)
                    _diagnostics.update { it.copy(statusMessage = note) }
                }
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                    val saver = isBatterySaverActive()
                    _diagnostics.update { it.copy(isBatterySaverOn = saver) }
                    if (saver) {
                        serviceScope.launch {
                            prefsRepo.recordInterruption("Battery Saver enabled — OS may throttle background mic")
                        }
                        updateNotification("Battery Saver active — wake reliability may be reduced")
                    }
                }
            }
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _diagnostics.update { it.copy(isNetworkAvailable = true) }
            if (canRunWakeLoop()) {
                updateNotification("Offline Vosk wake • Online commands ready")
            }
        }

        override fun onLost(network: Network) {
            _diagnostics.update { it.copy(isNetworkAvailable = false) }
            if (canRunWakeLoop()) {
                updateNotification("Offline Vosk wake • Local commands active")
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel(this)
        prefsRepo = PreferencesRepository(this)
        historyRepo = HistoryRepository(AppDatabase.getInstance(this).historyDao())
        actionExecutor = DeviceActionExecutor(this)
        initTts()

        voskEngine = VoskWakeEngine(
            context = this,
            onStatus = { status ->
                mainHandler.post {
                    if (!isStopping && !isCapturingCommand && !isHandlingWake) {
                        updateStatus(WakeEngineMode.OFFLINE_KEYWORD_GATE, status)
                    }
                }
            },
            onHeardPartial = { text ->
                mainHandler.post {
                    _diagnostics.update { it.copy(lastHeardText = text) }
                }
            },
            onRmsChanged = { rms ->
                _wakeRms.value = rms
            },
            onWakeDetected = { result ->
                mainHandler.post { handleWakeDetected(result) }
            },
            onError = { message ->
                mainHandler.post {
                    setLastError(message)
                    serviceScope.launch { prefsRepo.recordInterruption(message) }
                    if (!isStopping && !isUserPaused && !isPausedByUi) {
                        updateStatus(WakeEngineMode.PAUSED, message)
                    }
                }
            },
        )

        registerSystemMonitors()

        serviceScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                currentPrefs = prefs
                // Live update without restarting AudioRecord or beeping
                voskEngine.setSensitivity(prefs.wakeSensitivity)
            }
        }
        serviceScope.launch {
            prefsRepo.healthTelemetryFlow.collect { (lastAct, lastInt, reasonAndCount) ->
                _diagnostics.update {
                    it.copy(
                        lastActivationTimeMs = lastAct,
                        lastInterruptionTimeMs = lastInt,
                        lastInterruptionReason = reasonAndCount.first,
                        serviceRestartCount = reasonAndCount.second,
                    )
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                isStopping = true
                wakeFlowJob?.cancel()
                cancelTimers()
                voskEngine.pauseAndReleaseMic()
                destroyRecognizer()
                serviceScope.launch {
                    prefsRepo.recordInterruption("Stopped by user")
                    prefsRepo.setWakeWordEnabled(false)
                    prefsRepo.setBackgroundAssistantEnabled(false)
                }
                updateStatus(WakeEngineMode.STOPPED, "Stopped by user", running = false)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                isUserPaused = !isUserPaused
                if (isUserPaused) {
                    wakeFlowJob?.cancel()
                    isHandlingWake = false
                    isCapturingCommand = false
                    cancelTimers()
                    voskEngine.pauseAndReleaseMic()
                    destroyRecognizer()
                    updateStatus(WakeEngineMode.PAUSED, "Paused by user — tap Resume to listen")
                } else {
                    resumeVoskWake("Offline Vosk listening for \"Hey Supramani\"")
                }
                return START_STICKY
            }
            ACTION_PAUSE -> {
                isPausedByUi = true
                wakeFlowJob?.cancel()
                isHandlingWake = false
                isCapturingCommand = false
                cancelTimers()
                voskEngine.pauseAndReleaseMic()
                destroyRecognizer()
                updateStatus(WakeEngineMode.PAUSED, "Handed off to active app screen")
                return START_STICKY
            }
            ACTION_RESUME -> {
                isPausedByUi = false
                isUserPaused = false
                if (!isStopping) {
                    resumeVoskWake("Offline Vosk listening for \"Hey Supramani\"")
                }
                return START_STICKY
            }
            ACTION_TRIGGER_COMMAND -> {
                if (hasMicPermission()) {
                    ensureForeground()
                    isPausedByUi = false
                    isUserPaused = false
                    triggerPromptAndListen(trailingCommand = "", matchedPhrase = "Manual trigger")
                }
                return START_STICKY
            }
            ACTION_CLEAR_ERROR -> {
                _diagnostics.update { it.copy(lastError = null) }
                return START_STICKY
            }
        }

        if (!hasMicPermission()) {
            val msg = "Microphone permission required"
            setLastError(msg)
            serviceScope.launch { prefsRepo.recordInterruption(msg) }
            updateStatus(WakeEngineMode.STOPPED, msg, running = false)
            stopSelf()
            return START_NOT_STICKY
        }

        isStopping = false
        isUserPaused = false
        isPausedByUi = false
        _diagnostics.update { it.copy(lastError = null) }

        if (intent == null) {
            serviceScope.launch {
                prefsRepo.incrementServiceRestartCount()
                prefsRepo.recordInterruption("Service restarted by Android after interruption")
            }
        }

        ensureForeground()
        refreshHardwareFlags()
        startVoskWakeLoop()
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        serviceScope.launch {
            prefsRepo.recordInterruption("App task swiped away; foreground service remains active if OS permits")
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun ensureForeground() {
        val notification = buildNotification(
            context = this,
            contentText = currentStatusText(),
            isPaused = isUserPaused,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        _isRunning.value = true
    }

    private fun canRunWakeLoop(): Boolean =
        !isStopping && !isUserPaused && !isPausedByUi && !isCapturingCommand && !isHandlingWake && hasMicPermission()

    private fun cancelTimers() {
        mainHandler.removeCallbacks(commandTimeoutRunnable)
    }

    private fun startVoskWakeLoop() {
        if (!canRunWakeLoop()) return
        updateStatus(WakeEngineMode.OFFLINE_KEYWORD_GATE, "Offline Vosk listening for \"Hey Supramani\"", running = true)
        voskEngine.start(currentPrefs.wakeSensitivity)
    }

    private fun resumeVoskWake(message: String) {
        isHandlingWake = false
        isCapturingCommand = false
        if (canRunWakeLoop()) {
            updateStatus(WakeEngineMode.OFFLINE_KEYWORD_GATE, message)
            voskEngine.start(currentPrefs.wakeSensitivity)
        }
    }

    private fun handleWakeDetected(result: WakeDetectionResult) {
        if (isStopping || isHandlingWake || isCapturingCommand) return
        val now = System.currentTimeMillis()
        serviceScope.launch { prefsRepo.recordActivation(now) }
        _diagnostics.update {
            it.copy(
                lastActivationTimeMs = now,
                activeWakePhrase = result.matchedPhrase,
                lastHeardText = result.matchedPhrase,
                lastError = null,
            )
        }

        if (result.isStopCommand) {
            isStopping = true
            voskEngine.pauseAndReleaseMic()
            _wakeEvents.tryEmit(WakeServiceEvent(result.matchedPhrase, "", isStopCommand = true, handledInBackground = true))
            serviceScope.launch {
                prefsRepo.setWakeWordEnabled(false)
                prefsRepo.setBackgroundAssistantEnabled(false)
            }
            speakPromptThen("Sari, listening stop panren.", useTamil = false) {
                updateStatus(WakeEngineMode.STOPPED, "Stopped by voice command", running = false)
                stopSelf()
            }
            return
        }

        _wakeEvents.tryEmit(
            WakeServiceEvent(
                phrase = result.matchedPhrase,
                trailingCommand = result.trailingCommand,
                isStopCommand = false,
                handledInBackground = true,
            ),
        )
        triggerPromptAndListen(result.trailingCommand, result.matchedPhrase)
    }

    private fun triggerPromptAndListen(trailingCommand: String, matchedPhrase: String) {
        isHandlingWake = true
        wakeFlowJob?.cancel()
        wakeFlowJob = serviceScope.launch {
            // 1. Release Vosk AudioRecord cleanly BEFORE opening SpeechRecognizer or TTS prompt.
            voskEngine.pauseAndAwaitMicRelease()
            _diagnostics.update {
                it.copy(
                    activeWakePhrase = matchedPhrase,
                    lastHeardCommand = "",
                    lastError = null,
                )
            }

            // 2. Beep ONCE.
            playSingleBeep()

            if (trailingCommand.isNotBlank()) {
                isHandlingWake = false
                processBackgroundCommand(trailingCommand)
                return@launch
            }

            // 3. Say "சொல்லுங்க" (with safety fallback so it never hangs if TTS fails).
            updateStatus(WakeEngineMode.SPEAKING_REPLY, "சொல்லுங்க...")
            delay(90L)
            speakSollungaAndThen {
                mainHandler.postDelayed({
                    if (!isStopping && !isUserPaused && !isPausedByUi) {
                        isHandlingWake = false
                        startCommandRecognition(
                            locale = primaryCommandLocale(),
                            allowFallbackLocale = true,
                        )
                    } else {
                        isHandlingWake = false
                    }
                }, 180L)
            }
        }
    }

    private fun primaryCommandLocale(): String =
        if (currentPrefs.voiceLanguage == com.example.core.VoiceLanguage.TAMIL) "ta-IN" else "en-IN"

    private fun companionLocale(locale: String): String =
        if (locale.equals("ta-IN", ignoreCase = true)) "en-IN" else "ta-IN"

    private fun startCommandRecognition(locale: String, allowFallbackLocale: Boolean) {
        if (isStopping || isUserPaused || isPausedByUi) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            val msg = "Android SpeechRecognizer is unavailable on this device."
            setLastError(msg)
            resumeVoskWake("Offline wake active — speech recognizer unavailable")
            return
        }

        isCapturingCommand = true
        updateStatus(WakeEngineMode.COMMAND_CAPTURE, "Listening command ($locale + ${companionLocale(locale)})...")
        mainHandler.removeCallbacks(commandTimeoutRunnable)
        mainHandler.postDelayed(commandTimeoutRunnable, currentPrefs.listeningTimeoutSeconds * 1000L)

        try {
            destroyRecognizer()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) {
                    _wakeRms.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                }
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    _wakeRms.value = 0f
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty().trim()
                    if (partial.isNotEmpty()) {
                        _diagnostics.update { it.copy(lastHeardCommand = partial, lastHeardText = partial) }
                    }
                }

                override fun onError(error: Int) {
                    mainHandler.removeCallbacks(commandTimeoutRunnable)
                    isCapturingCommand = false
                    _wakeRms.value = 0f
                    destroyRecognizer()

                    val shouldFallback = allowFallbackLocale && (
                        error == SpeechRecognizer.ERROR_NO_MATCH ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
                        )
                    if (shouldFallback && !isStopping && !isUserPaused && !isPausedByUi) {
                        val alt = companionLocale(locale)
                        updateStatus(WakeEngineMode.COMMAND_CAPTURE, "Retrying command in $alt...")
                        startCommandRecognition(locale = alt, allowFallbackLocale = false)
                        return
                    }

                    val errMsg = speechErrorMessage(error, locale)
                    if (errMsg.isNotEmpty()) setLastError(errMsg)
                    resumeAfterTurn(errMsg.ifEmpty { "Resuming offline wake listening" })
                }

                override fun onResults(results: Bundle?) {
                    mainHandler.removeCallbacks(commandTimeoutRunnable)
                    isCapturingCommand = false
                    _wakeRms.value = 0f
                    destroyRecognizer()

                    val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    val best = pickBestCommandCandidate(candidates)
                    if (best.isNotEmpty()) {
                        _diagnostics.update { it.copy(lastHeardCommand = best, lastHeardText = best, lastError = null) }
                        processBackgroundCommand(best)
                    } else if (allowFallbackLocale) {
                        val alt = companionLocale(locale)
                        startCommandRecognition(locale = alt, allowFallbackLocale = false)
                    } else {
                        val msg = "No command heard ($locale / ${companionLocale(locale)})."
                        setLastError(msg)
                        resumeAfterTurn(msg)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale)
                putExtra(EXTRA_ADDITIONAL_LANGUAGES_KEY, arrayListOf("ta-IN", "en-IN"))
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            }
            recognizer.startListening(intent)
        } catch (e: Exception) {
            isCapturingCommand = false
            destroyRecognizer()
            val msg = "Command mic error ($locale): ${e.localizedMessage ?: "unknown"}"
            setLastError(msg)
            resumeAfterTurn(msg)
        }
    }

    /**
     * Prefers the first candidate that matches a known offline Tamil/English command (e.g., "கேமரா"),
     * otherwise falls back to the top SpeechRecognizer hypothesis.
     */
    private fun pickBestCommandCandidate(candidates: List<String>): String {
        if (candidates.isEmpty()) return ""
        return candidates.firstOrNull { OfflineCommandParser.parse(it) != null } ?: candidates.first()
    }

    private fun processBackgroundCommand(utterance: String) {
        updateStatus(WakeEngineMode.PROCESSING, "Heard: \"$utterance\"")
        _diagnostics.update { it.copy(lastHeardCommand = utterance, lastHeardText = utterance) }

        serviceScope.launch {
            val offlineDecision = OfflineCommandParser.parse(utterance)
            if (offlineDecision != null) {
                executeDecisionInBackground(utterance, offlineDecision, sourceTag = "Offline")
                return@launch
            }

            if (!isNetworkConnected()) {
                val msg = "Internet illa. App open (கேமரா/Camera), Back, Home, Volume, Battery, Wi-Fi commands offline-la work aagum."
                setLastError("Offline: '$utterance' didn't match a local command.")
                recordHistory(utterance, msg, "Chat", "offline_fallback", CommandStatus.FAILED, "Offline")
                speakPromptThen(msg, useTamil = false) { resumeAfterTurn("Offline Vosk wake active") }
                return@launch
            }

            try {
                val decision = aiBrain.interpretAndRespond(
                    userText = utterance,
                    language = currentPrefs.voiceLanguage,
                    installedAppsHint = actionExecutor.listInstalledAppLabels(),
                )
                executeDecisionInBackground(utterance, decision, sourceTag = "Gemini")
            } catch (e: Exception) {
                Log.e(TAG, "Background AI failed", e)
                val msg = e.localizedMessage ?: "Command processing failed."
                setLastError("AI error: $msg")
                recordHistory(utterance, msg, "Chat", "bg_ai_error", CommandStatus.FAILED, msg)
                speakPromptThen("Sorry, adha process panna mudiyala.", useTamil = false) {
                    resumeAfterTurn("Offline Vosk wake active")
                }
            }
        }
    }

    private suspend fun executeDecisionInBackground(
        utterance: String,
        decision: com.example.core.AiDecision,
        sourceTag: String,
    ) {
        if (decision.action is DeviceAction.StopListening) {
            isStopping = true
            _diagnostics.update { it.copy(lastActionResult = "Stopped listening") }
            recordHistory(utterance, decision.reply, decision.category.label, "stop_listening", CommandStatus.SUCCESS)
            speakPromptThen(decision.reply, useTamil = false) {
                updateStatus(WakeEngineMode.STOPPED, "Stopped by voice command", running = false)
                stopSelf()
            }
            return
        }

        if (decision.requiresConfirmation) {
            _diagnostics.update { it.copy(lastActionResult = "Awaiting confirmation notification") }
            recordHistory(utterance, decision.reply, decision.category.label, "confirm_notification", CommandStatus.PENDING_CONFIRMATION)
            postConfirmationNotification(this, utterance, decision.confirmationPrompt ?: decision.reply)
            speakPromptThen("${decision.reply} Notification tap panni confirm pannunga.", useTamil = false) {
                resumeAfterTurn("Awaiting your tap on confirmation notification")
            }
            return
        }

        if (decision.action is DeviceAction.None) {
            _diagnostics.update { it.copy(lastActionResult = decision.reply) }
            recordHistory(utterance, decision.reply, decision.category.label, sourceTag, CommandStatus.SUCCESS)
            speakPromptThen(decision.reply, useTamil = false) { resumeAfterTurn("Offline Vosk wake active") }
            return
        }

        val outcome = actionExecutor.execute(decision.action)
        val spoken = if (outcome.success && decision.action !is DeviceAction.CheckBattery) {
            decision.reply
        } else {
            outcome.message
        }
        _diagnostics.update {
            it.copy(
                lastActionResult = outcome.message,
                lastError = if (outcome.success) null else outcome.message,
            )
        }
        recordHistory(
            utterance,
            spoken,
            decision.category.label,
            "${outcome.actionLabel} ($sourceTag)",
            if (outcome.success) CommandStatus.SUCCESS else CommandStatus.FAILED,
            if (outcome.success) null else outcome.message,
        )
        speakPromptThen(spoken, useTamil = false) { resumeAfterTurn("Offline Vosk wake active") }
    }

    private fun resumeAfterTurn(message: String) {
        if (currentPrefs.autoResumeListening && !isStopping && !isUserPaused && !isPausedByUi) {
            resumeVoskWake(message)
        } else {
            updateStatus(WakeEngineMode.PAUSED, "Auto-resume disabled — tap mic or notification")
        }
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(this) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
            }
        } catch (e: Exception) {
            Log.e(TAG, "Service TTS init failed", e)
        }
    }

    private fun speakSollungaAndThen(onDone: () -> Unit) {
        if (!currentPrefs.speakResponses || !ttsReady) {
            mainHandler.post(onDone)
            return
        }
        val completed = AtomicBoolean(false)
        val finishOnce = {
            if (completed.compareAndSet(false, true)) {
                mainHandler.post(onDone)
            }
        }
        // Hard safety timeout so TTS quirks can never leave the assistant stuck before listening.
        mainHandler.postDelayed(finishOnce, 2000L)

        val utteranceId = "sollunga_${UUID.randomUUID()}"
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) {
                if (id == utteranceId) finishOnce()
            }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                if (id == utteranceId) finishOnce()
            }
            override fun onError(id: String?, errorCode: Int) {
                if (id == utteranceId) finishOnce()
            }
        })

        val taResult = tts?.setLanguage(Locale.forLanguageTag("ta-IN"))
        val phrase = if (taResult == TextToSpeech.LANG_MISSING_DATA || taResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale.forLanguageTag("en-IN"))
            "Sollunga"
        } else {
            "சொல்லுங்க"
        }
        tts?.setSpeechRate(currentPrefs.speechRate)
        val queued = tts?.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (queued != TextToSpeech.SUCCESS) {
            finishOnce()
        }
    }

    private fun speakPromptThen(text: String, useTamil: Boolean, onDone: () -> Unit) {
        if (!currentPrefs.speakResponses || !ttsReady || text.isBlank()) {
            mainHandler.post(onDone)
            return
        }
        updateStatus(WakeEngineMode.SPEAKING_REPLY, text)
        val completed = AtomicBoolean(false)
        val finishOnce = {
            if (completed.compareAndSet(false, true)) {
                mainHandler.post(onDone)
            }
        }
        mainHandler.postDelayed(finishOnce, 8000L)
        val utteranceId = UUID.randomUUID().toString()
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) {
                if (id == utteranceId) finishOnce()
            }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                if (id == utteranceId) finishOnce()
            }
            override fun onError(id: String?, errorCode: Int) {
                if (id == utteranceId) finishOnce()
            }
        })
        val tag = if (useTamil) "ta-IN" else currentPrefs.voiceLanguage.ttsLanguageTag
        val res = tts?.setLanguage(Locale.forLanguageTag(tag))
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale.forLanguageTag("en-IN"))
        }
        tts?.setSpeechRate(currentPrefs.speechRate)
        val queued = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (queued != TextToSpeech.SUCCESS) finishOnce()
    }

    private fun playSingleBeep() {
        if (!currentPrefs.activationChime) return
        try {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60)
            }
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 110)
        } catch (_: Exception) {
        }
    }

    private fun speechErrorMessage(error: Int, locale: String): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio error while listening ($locale)."
        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't recognize command in $locale / ${companionLocale(locale)}."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard after \"சொல்லுங்க\"."
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during command recognition ($locale)."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission revoked."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "SpeechRecognizer busy — wait a moment and try again."
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "Speech pack unavailable for $locale. Download Tamil/English packs in Android Settings."
        SpeechRecognizer.ERROR_CLIENT -> ""
        else -> "SpeechRecognizer error $error ($locale)."
    }

    private fun setLastError(message: String) {
        _diagnostics.update { it.copy(lastError = message) }
    }

    private suspend fun recordHistory(
        userText: String,
        reply: String,
        category: String,
        actionName: String,
        status: CommandStatus,
        errorReason: String? = null,
    ) {
        if (!currentPrefs.saveHistoryLocally) return
        historyRepo.record(
            HistoryEntity(
                userText = userText,
                assistantReply = reply,
                language = currentPrefs.voiceLanguage.displayLabel,
                category = category,
                actionName = actionName,
                status = status.name,
                errorReason = errorReason,
            ),
        )
    }

    private fun registerSystemMonitors() {
        if (!systemReceiversRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            }
            ContextCompat.registerReceiver(this, systemStateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            systemReceiversRegistered = true
        }
        if (!networkCallbackRegistered) {
            runCatching {
                val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                cm.registerDefaultNetworkCallback(networkCallback)
                networkCallbackRegistered = true
            }
        }
        refreshHardwareFlags()
    }

    private fun refreshHardwareFlags() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        _diagnostics.update {
            it.copy(
                isScreenOn = pm?.isInteractive ?: true,
                isBatterySaverOn = pm?.isPowerSaveMode ?: false,
                isNetworkAvailable = isNetworkConnected(),
            )
        }
    }

    private fun isBatterySaverActive(): Boolean =
        (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true

    private fun isNetworkConnected(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun updateStatus(mode: WakeEngineMode, message: String, running: Boolean = _isRunning.value) {
        _isRunning.value = running
        _statusMessage.value = message
        _diagnostics.update {
            it.copy(serviceRunning = running, engineMode = mode, statusMessage = message)
        }
        if (running) {
            updateNotification(message)
        }
    }

    private fun currentStatusText(): String =
        if (isUserPaused) "Paused by user — tap Resume" else "Offline Vosk wake • \"Hey Supramani\""

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(this, text, isPaused = isUserPaused))
    }

    private fun destroyRecognizer() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    override fun onDestroy() {
        if (!isStopping) {
            serviceScope.launch {
                prefsRepo.recordInterruption("Service terminated by system or memory pressure")
            }
        }
        isStopping = true
        wakeFlowJob?.cancel()
        cancelTimers()
        voskEngine.release()
        destroyRecognizer()
        tts?.shutdown()
        tts = null
        toneGenerator?.release()
        toneGenerator = null
        if (systemReceiversRegistered) {
            runCatching { unregisterReceiver(systemStateReceiver) }
            systemReceiversRegistered = false
        }
        if (networkCallbackRegistered) {
            runCatching {
                val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                cm.unregisterNetworkCallback(networkCallback)
            }
            networkCallbackRegistered = false
        }
        serviceScope.cancel()
        _isRunning.value = false
        _wakeRms.value = 0f
        _diagnostics.update {
            it.copy(serviceRunning = false, engineMode = WakeEngineMode.STOPPED)
        }
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "supramani_wake_channel"
        const val CONFIRM_CHANNEL_ID = "supramani_confirm_channel"
        const val NOTIFICATION_ID = 4109
        const val CONFIRM_NOTIFICATION_ID = 4110
        const val REBOOT_NOTIFICATION_ID = 4111
        const val ACTION_START = "com.example.action.WAKE_START"
        const val ACTION_STOP = "com.example.action.WAKE_STOP"
        const val ACTION_PAUSE = "com.example.action.WAKE_PAUSE"
        const val ACTION_RESUME = "com.example.action.WAKE_RESUME"
        const val ACTION_TOGGLE_PAUSE = "com.example.action.WAKE_TOGGLE_PAUSE"
        const val ACTION_TRIGGER_COMMAND = "com.example.action.WAKE_TRIGGER_COMMAND"
        const val ACTION_CLEAR_ERROR = "com.example.action.WAKE_CLEAR_ERROR"
        const val EXTRA_LOCALE = "extra_locale"
        const val EXTRA_TRIGGER_LISTEN = "extra_trigger_listen"
        const val EXTRA_TRAILING_COMMAND = "extra_trailing_command"
        const val EXTRA_BACKGROUND_COMMAND = "extra_background_command"
        const val EXTRA_INTERNAL_TOKEN = "extra_internal_token"

        internal val internalLaunchToken: String = UUID.randomUUID().toString()

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _statusMessage = MutableStateFlow("Stopped")
        val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

        private val _wakeRms = MutableStateFlow(0f)
        val wakeRms: StateFlow<Float> = _wakeRms.asStateFlow()

        private val _diagnostics = MutableStateFlow(BackgroundDiagnostics())
        val diagnostics: StateFlow<BackgroundDiagnostics> = _diagnostics.asStateFlow()

        private val _wakeEvents = MutableSharedFlow<WakeServiceEvent>(extraBufferCapacity = 4)
        val wakeEvents: SharedFlow<WakeServiceEvent> = _wakeEvents.asSharedFlow()

        fun start(context: Context, locale: String) {
            val intent = Intent(context, WakeWordService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_LOCALE, locale)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) {
            if (!_isRunning.value) return
            context.startService(Intent(context, WakeWordService::class.java).apply { action = ACTION_PAUSE })
        }

        fun resume(context: Context, locale: String) {
            if (!_isRunning.value) return
            context.startService(
                Intent(context, WakeWordService::class.java).apply {
                    action = ACTION_RESUME
                    putExtra(EXTRA_LOCALE, locale)
                },
            )
        }

        fun togglePause(context: Context) {
            if (!_isRunning.value) return
            context.startService(Intent(context, WakeWordService::class.java).apply { action = ACTION_TOGGLE_PAUSE })
        }

        fun clearLastError(context: Context) {
            _diagnostics.update { it.copy(lastError = null) }
            if (_isRunning.value) {
                context.startService(Intent(context, WakeWordService::class.java).apply { action = ACTION_CLEAR_ERROR })
            }
        }

        fun stop(context: Context) {
            context.startService(Intent(context, WakeWordService::class.java).apply { action = ACTION_STOP })
        }

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notif_channel_wake_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = context.getString(R.string.notif_channel_wake_desc)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)

                val confirmChannel = NotificationChannel(
                    CONFIRM_CHANNEL_ID,
                    "Action Confirmations",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Prompts you to tap and confirm sensitive voice actions requested in the background."
                }
                nm.createNotificationChannel(confirmChannel)
            }
        }

        private fun postConfirmationNotification(context: Context, utterance: String, prompt: String) {
            ensureNotificationChannel(context)
            val reviewIntent = PendingIntent.getActivity(
                context,
                4,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(EXTRA_INTERNAL_TOKEN, internalLaunchToken)
                    putExtra(EXTRA_BACKGROUND_COMMAND, utterance)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, CONFIRM_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Confirm Hey Supramani Action")
                .setContentText(prompt)
                .setStyle(NotificationCompat.BigTextStyle().bigText(prompt))
                .setContentIntent(reviewIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .addAction(0, "Review & Confirm", reviewIntent)
                .build()
            runCatching {
                context.getSystemService(NotificationManager::class.java)
                    .notify(CONFIRM_NOTIFICATION_ID, notification)
            }
        }

        fun postRebootResumeNotification(context: Context) {
            ensureNotificationChannel(context)
            val openIntent = PendingIntent.getActivity(
                context,
                6,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, CONFIRM_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Phone restarted — Hey Supramani paused")
                .setContentText("Tap to resume background wake-word listening safely.")
                .setContentIntent(openIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .addAction(0, "Resume Listening", openIntent)
                .build()
            runCatching {
                context.getSystemService(NotificationManager::class.java)
                    .notify(REBOOT_NOTIFICATION_ID, notification)
            }
        }

        fun buildNotification(context: Context, contentText: String, isPaused: Boolean = false): Notification {
            val openAppIntent = PendingIntent.getActivity(
                context,
                1,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val activateInBackgroundIntent = PendingIntent.getService(
                context,
                5,
                Intent(context, WakeWordService::class.java).apply { action = ACTION_TRIGGER_COMMAND },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val pauseIntent = PendingIntent.getService(
                context,
                3,
                Intent(context, WakeWordService::class.java).apply { action = ACTION_TOGGLE_PAUSE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val stopIntent = PendingIntent.getService(
                context,
                2,
                Intent(context, WakeWordService::class.java).apply { action = ACTION_STOP },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(context.getString(R.string.notif_wake_title))
                .setContentText(contentText)
                .setContentIntent(openAppIntent)
                .setOngoing(true)
                .setSilent(true)
                .addAction(0, context.getString(R.string.notif_action_activate), activateInBackgroundIntent)
                .addAction(0, if (isPaused) "Resume" else "Pause", pauseIntent)
                .addAction(0, context.getString(R.string.notif_action_stop), stopIntent)
                .build()
        }
    }
}
