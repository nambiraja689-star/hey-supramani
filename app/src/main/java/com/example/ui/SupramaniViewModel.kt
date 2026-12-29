package com.example.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.SupramaniAiBrain
import com.example.core.AssistantPhase
import com.example.core.AssistantPreferences
import com.example.core.BackgroundDiagnostics
import com.example.core.ChatComposeFlow
import com.example.core.ChatFlowResult
import com.example.core.ChatFlowState
import com.example.core.ChatMessage
import com.example.core.CommandCategory
import com.example.core.CommandStatus
import com.example.core.ContactMatch
import com.example.core.DEFAULT_BACKGROUND_TESTS
import com.example.core.DEFAULT_DEVICE_TESTS
import com.example.core.DeviceAction
import com.example.core.DeviceTestItem
import com.example.core.DeviceTestStatus
import com.example.core.MainTab
import com.example.core.MessageChannel
import com.example.core.OfflineCommandParser
import com.example.core.PendingConfirmation
import com.example.core.PermissionSnapshot
import com.example.core.PreferencesRepository
import com.example.core.VoiceLanguage
import com.example.core.WakeWordMatcher
import com.example.data.AppDatabase
import com.example.data.HistoryEntity
import com.example.data.HistoryRepository
import com.example.device.ContactResolver
import com.example.device.DeviceActionExecutor
import com.example.device.PermissionInspector
import com.example.security.SpeakerEnrollmentState
import com.example.security.SpeakerProfileManager
import com.example.ui.components.PinDialogMode
import com.example.voice.VoiceController
import com.example.voice.WakeWordService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "SupramaniViewModel"

class SupramaniViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val preferencesRepo = PreferencesRepository(appContext)
    private val historyRepo = HistoryRepository(AppDatabase.getInstance(appContext).historyDao())
    private val aiBrain by lazy { SupramaniAiBrain(appContext) }
    private val actionExecutor = DeviceActionExecutor(appContext)
    private val localWakeMatcher = WakeWordMatcher()
    private val speakerProfile = SpeakerProfileManager(appContext)
    private var chatFlowState: ChatFlowState = ChatFlowState.Idle
    private var voiceConversationActive: Boolean = false
    private var lastTurnWasVoice: Boolean = false

    private val _selectedTab = MutableStateFlow(MainTab.SETTINGS)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _speakerState = MutableStateFlow(speakerProfile.getState())
    val speakerState: StateFlow<SpeakerEnrollmentState> = _speakerState.asStateFlow()

    private val _enrollmentStatus = MutableStateFlow<String?>(null)
    val enrollmentStatus: StateFlow<String?> = _enrollmentStatus.asStateFlow()

    private val _pinDialogMode = MutableStateFlow<PinDialogMode?>(null)
    val pinDialogMode: StateFlow<PinDialogMode?> = _pinDialogMode.asStateFlow()

    private val _pinError = MutableStateFlow<String?>(null)
    val pinError: StateFlow<String?> = _pinError.asStateFlow()

    private var pinPendingAction: PendingConfirmation? = null

    private val _phase = MutableStateFlow(AssistantPhase.IDLE)
    val phase: StateFlow<AssistantPhase> = _phase.asStateFlow()

    private val _rmsAmplitude = MutableStateFlow(0f)
    val rmsAmplitude: StateFlow<Float> = _rmsAmplitude.asStateFlow()

    private val _liveTranscript = MutableStateFlow("")
    val liveTranscript: StateFlow<String> = _liveTranscript.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _isOnline = MutableStateFlow(checkOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionInspector.inspect(appContext))
    val permissions: StateFlow<PermissionSnapshot> = _permissions.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _sessionMessages = MutableStateFlow(
        listOf(
            ChatMessage(
                isUser = false,
                text = "Vanakkam! Naan Supramani. 'Hey Supramani' nu sollunga, illana mic-a tap panni pesunga.",
                category = CommandCategory.CHAT,
                status = CommandStatus.SUCCESS,
            ),
        ),
    )
    val sessionMessages: StateFlow<List<ChatMessage>> = _sessionMessages.asStateFlow()

    val preferences: StateFlow<AssistantPreferences> = preferencesRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AssistantPreferences(),
    )

    val historyEntries: StateFlow<List<HistoryEntity>> = historyRepo.allHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val wakeServiceRunning: StateFlow<Boolean> = WakeWordService.isRunning
    val wakeServiceStatus: StateFlow<String> = WakeWordService.statusMessage

    val diagnostics: StateFlow<BackgroundDiagnostics> = combine(
        WakeWordService.diagnostics,
        preferencesRepo.healthTelemetryFlow,
        _isOnline,
    ) { live, persisted, online ->
        live.copy(
            isNetworkAvailable = live.isNetworkAvailable && online || live.serviceRunning && live.isNetworkAvailable,
            lastActivationTimeMs = maxOf(live.lastActivationTimeMs, persisted.first),
            lastInterruptionTimeMs = maxOf(live.lastInterruptionTimeMs, persisted.second),
            lastInterruptionReason = if (live.lastInterruptionTimeMs >= persisted.second && live.lastInterruptionReason != "None recorded") {
                live.lastInterruptionReason
            } else {
                persisted.third.first
            },
            serviceRestartCount = maxOf(live.serviceRestartCount, persisted.third.second),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BackgroundDiagnostics(),
    )

    val deviceTests: StateFlow<List<DeviceTestItem>> = preferencesRepo.deviceTestStatusesFlow
        .combine(MutableStateFlow(DEFAULT_DEVICE_TESTS)) { statuses, defaults ->
            defaults.map { item ->
                item.copy(status = statuses[item.id] ?: DeviceTestStatus.PENDING_REAL_DEVICE)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DEFAULT_DEVICE_TESTS,
        )

    val backgroundTests: StateFlow<List<DeviceTestItem>> = preferencesRepo.deviceTestStatusesFlow
        .combine(MutableStateFlow(DEFAULT_BACKGROUND_TESTS)) { statuses, defaults ->
            defaults.map { item ->
                item.copy(status = statuses[item.id] ?: DeviceTestStatus.PENDING_REAL_DEVICE)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DEFAULT_BACKGROUND_TESTS,
        )

    private val voiceController: VoiceController = VoiceController(
        context = appContext,
        onRmsChanged = { rms -> _rmsAmplitude.value = rms },
        onPartialResult = { partial ->
            _liveTranscript.value = partial
        },
        onFinalResult = { transcript ->
            handleFinalTranscript(transcript)
        },
        onListeningError = { message ->
            _errorBanner.value = message
            _phase.value = if (wakeServiceRunning.value) AssistantPhase.WAKE_LISTENING else AssistantPhase.IDLE
            if (wakeServiceRunning.value) {
                WakeWordService.resume(appContext, preferences.value.voiceLanguage.recognitionLocale)
            }
        },
        onSpeakingStateChanged = { speaking ->
            if (speaking) {
                voiceController.stopListening()
                _phase.value = AssistantPhase.SPEAKING
            } else if (_phase.value == AssistantPhase.SPEAKING) {
                if (voiceConversationActive && _permissions.value.microphoneGranted) {
                    _liveTranscript.value = ""
                    _phase.value = AssistantPhase.LISTENING
                    voiceController.startListening(preferences.value.voiceLanguage)
                    return@VoiceController
                }
                _phase.value = when {
                    _pendingConfirmation.value != null -> AssistantPhase.AWAITING_CONFIRMATION
                    wakeServiceRunning.value -> AssistantPhase.WAKE_LISTENING
                    else -> AssistantPhase.IDLE
                }
                if (wakeServiceRunning.value && _pendingConfirmation.value == null) {
                    WakeWordService.resume(appContext, preferences.value.voiceLanguage.recognitionLocale)
                }
            }
        },
    )

    init {
        viewModelScope.launch {
            WakeWordService.wakeRms.collect { rms ->
                if (_phase.value == AssistantPhase.WAKE_LISTENING) {
                    _rmsAmplitude.value = rms
                }
            }
        }
        viewModelScope.launch {
            WakeWordService.wakeEvents.collect { event ->
                if (event.handledInBackground) {
                    if (event.isStopCommand) {
                        _phase.value = AssistantPhase.IDLE
                    }
                    return@collect
                }
                if (event.isStopCommand) {
                    setWakeWordEnabled(false)
                    appendAssistantMessage(
                        "Sari, wake listening stop panren. Thevai patta mic button tap pannunga.",
                        CommandCategory.STOP,
                        CommandStatus.SUCCESS,
                        "Stop Listening",
                    )
                } else {
                    onWakeTriggered(event.trailingCommand)
                }
            }
        }
        viewModelScope.launch {
            WakeWordService.isRunning.collect { running ->
                if (running && _phase.value == AssistantPhase.IDLE) {
                    _phase.value = AssistantPhase.WAKE_LISTENING
                } else if (!running && _phase.value == AssistantPhase.WAKE_LISTENING) {
                    _phase.value = AssistantPhase.IDLE
                }
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun refreshSystemState() {
        _permissions.value = PermissionInspector.inspect(appContext)
        _speakerState.value = speakerProfile.getState()
        _isOnline.value = checkOnline()
    }

    fun clearError() {
        _errorBanner.value = null
        if (_phase.value == AssistantPhase.ERROR) {
            _phase.value = if (wakeServiceRunning.value) AssistantPhase.WAKE_LISTENING else AssistantPhase.IDLE
        }
    }

    fun clearLastWakeError() {
        WakeWordService.clearLastError(appContext)
    }

    fun onWakeTriggered(trailingCommand: String = "") {
        voiceController.playActivationChime(preferences.value.activationChime)
        if (trailingCommand.isNotBlank()) {
            _liveTranscript.value = trailingCommand
            submitUserUtterance(trailingCommand)
        } else {
            startVoiceListening()
        }
    }

    fun startVoiceListening() {
        refreshSystemState()
        if (!_permissions.value.microphoneGranted) {
            _errorBanner.value = "Grant Microphone permission to speak to Hey Supramani."
            _phase.value = AssistantPhase.ERROR
            return
        }
        _errorBanner.value = null
        _liveTranscript.value = ""
        voiceConversationActive = true
        lastTurnWasVoice = true
        WakeWordService.pause(appContext)
        voiceController.stopSpeaking()
        voiceController.playActivationChime(preferences.value.activationChime)
        _phase.value = AssistantPhase.LISTENING
        voiceController.startListening(preferences.value.voiceLanguage)
    }

    fun stopActiveVoice() {
        voiceConversationActive = false
        lastTurnWasVoice = false
        voiceController.stopListening()
        voiceController.stopSpeaking()
        _rmsAmplitude.value = 0f
        _phase.value = when {
            _pendingConfirmation.value != null -> AssistantPhase.AWAITING_CONFIRMATION
            wakeServiceRunning.value -> AssistantPhase.WAKE_LISTENING
            else -> AssistantPhase.IDLE
        }
        if (wakeServiceRunning.value) {
            WakeWordService.resume(appContext, preferences.value.voiceLanguage.recognitionLocale)
        }
    }

    private fun handleFinalTranscript(transcript: String) {
        lastTurnWasVoice = true
        if (ChatComposeFlow.isConversationExit(transcript)) {
            voiceConversationActive = false
            chatFlowState = ChatFlowState.Idle
            _pendingConfirmation.value = null
            appendUserMessage(transcript, CommandCategory.STOP)
            val reply = if (preferences.value.voiceLanguage == VoiceLanguage.TAMIL || transcript.contains("நிறுத்து")) {
                "சரி, உரையாடல் முடிந்தது. தேவைப்பட்டால் ஹே சுப்ரமணி என்று சொல்லுங்கள்."
            } else {
                "Conversation off. Say Hey Supramani anytime."
            }
            appendAssistantMessage(reply, CommandCategory.STOP, CommandStatus.SUCCESS, "Off")
            speakReply(reply)
            return
        }
        val wakeCheck = localWakeMatcher.evaluate(transcript, enforceCooldown = false)
        if (wakeCheck.isStopCommand) {
            voiceConversationActive = false
            chatFlowState = ChatFlowState.Idle
            setWakeWordEnabled(false)
            appendUserMessage(transcript, CommandCategory.STOP)
            val reply = "Sari, listening stop panren. Thevai patta 'Hey Supramani' nu koopidunga."
            appendAssistantMessage(reply, CommandCategory.STOP, CommandStatus.SUCCESS, "Stop")
            speakReply(reply)
            return
        }
        val effectiveText = if (wakeCheck.matched && wakeCheck.trailingCommand.isNotBlank()) {
            wakeCheck.trailingCommand
        } else {
            transcript
        }
        _liveTranscript.value = effectiveText
        submitUserUtterance(effectiveText, fromVoice = true)
    }

    fun submitUserUtterance(rawText: String, fromVoice: Boolean = false) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        lastTurnWasVoice = fromVoice
        if (!fromVoice) {
            voiceConversationActive = false
        }
        _errorBanner.value = null
        voiceController.stopListening()
        appendUserMessage(text, CommandCategory.CHAT)

        if (ChatComposeFlow.isConversationExit(text)) {
            voiceConversationActive = false
            chatFlowState = ChatFlowState.Idle
            _pendingConfirmation.value = null
            val reply = if (preferences.value.voiceLanguage == VoiceLanguage.TAMIL || text.contains("நிறுத்து")) {
                "சரி, உரையாடல் முடிந்தது."
            } else {
                "Conversation off. Say Hey Supramani anytime."
            }
            appendAssistantMessage(reply, CommandCategory.STOP, CommandStatus.SUCCESS, "Off")
            speakReply(reply)
            viewModelScope.launch {
                recordHistory(text, reply, CommandCategory.STOP, "conversation_off", CommandStatus.SUCCESS)
            }
            return
        }

        // Interactive chat/messaging flow: ask who -> ask what -> read back -> send ONLY after explicit yes.
        val chatResult = ChatComposeFlow.handleUtterance(
            currentState = chatFlowState,
            rawUtterance = text,
            language = preferences.value.voiceLanguage,
            contactLookup = { query ->
                ContactResolver.findContacts(appContext, query)
                    .firstOrNull()
                    ?.let { it.displayName to it.phoneNumber }
            },
        )
        when (chatResult) {
            is ChatFlowResult.Prompt -> {
                chatFlowState = chatResult.newState
                val state = chatResult.newState
                if (state is ChatFlowState.AwaitingConfirmation) {
                    val displayName = state.resolvedName ?: state.recipient
                    val pendingAction = when (state.channel) {
                        MessageChannel.WHATSAPP -> DeviceAction.ComposeWhatsApp(
                            contactQuery = state.recipient,
                            resolvedName = displayName,
                            resolvedNumber = state.resolvedNumber,
                            messageBody = state.message,
                        )
                        MessageChannel.SMS -> DeviceAction.ComposeSms(
                            contactQuery = state.recipient,
                            resolvedName = displayName,
                            resolvedNumber = state.resolvedNumber,
                            messageBody = state.message,
                        )
                    }
                    _pendingConfirmation.value = PendingConfirmation(
                        title = "Review ${state.channel.label} Message",
                        readBackText = "To: $displayName\nMessage: \"${state.message}\"",
                        action = pendingAction,
                        category = CommandCategory.MESSAGING,
                        confirmButtonLabel = if (state.channel == MessageChannel.WHATSAPP) "Open WhatsApp" else "Confirm SMS",
                    )
                    _phase.value = AssistantPhase.AWAITING_CONFIRMATION
                } else {
                    _pendingConfirmation.value = null
                }
                appendAssistantMessage(
                    chatResult.spokenReply,
                    CommandCategory.MESSAGING,
                    if (state is ChatFlowState.AwaitingConfirmation) CommandStatus.PENDING_CONFIRMATION else CommandStatus.CLARIFICATION,
                    if (state is ChatFlowState.AwaitingConfirmation) "Confirm Send" else "Chat Flow",
                )
                speakReply(chatResult.spokenReply)
                viewModelScope.launch {
                    recordHistory(
                        text,
                        chatResult.spokenReply,
                        CommandCategory.MESSAGING,
                        if (state is ChatFlowState.AwaitingConfirmation) "chat_read_back" else "chat_prompt",
                        if (state is ChatFlowState.AwaitingConfirmation) CommandStatus.PENDING_CONFIRMATION else CommandStatus.CLARIFICATION,
                    )
                }
                return
            }
            is ChatFlowResult.ExecuteSend -> {
                chatFlowState = ChatFlowState.Idle
                _pendingConfirmation.value = null
                val outcome = actionExecutor.execute(chatResult.action)
                val status = if (outcome.success) CommandStatus.SUCCESS else CommandStatus.FAILED
                val finalReply = if (outcome.success) chatResult.spokenReply else outcome.message
                appendAssistantMessage(finalReply, CommandCategory.MESSAGING, status, outcome.actionLabel)
                speakReply(finalReply)
                viewModelScope.launch {
                    recordHistory(
                        text,
                        finalReply,
                        CommandCategory.MESSAGING,
                        outcome.actionLabel,
                        status,
                        if (outcome.success) null else outcome.message,
                    )
                }
                return
            }
            is ChatFlowResult.Cancelled -> {
                chatFlowState = ChatFlowState.Idle
                _pendingConfirmation.value = null
                appendAssistantMessage(chatResult.spokenReply, CommandCategory.MESSAGING, CommandStatus.CANCELLED, "Cancelled")
                speakReply(chatResult.spokenReply)
                viewModelScope.launch {
                    recordHistory(text, chatResult.spokenReply, CommandCategory.MESSAGING, "chat_cancelled", CommandStatus.CANCELLED)
                }
                return
            }
            ChatFlowResult.NotHandled -> Unit
        }

        _pendingConfirmation.value = null

        val stopCheck = localWakeMatcher.evaluate(text, enforceCooldown = false)
        if (stopCheck.isStopCommand) {
            voiceConversationActive = false
            setWakeWordEnabled(false)
            val reply = "Sari, wake listening stop panren."
            appendAssistantMessage(reply, CommandCategory.STOP, CommandStatus.SUCCESS, "Stop")
            speakReply(reply)
            viewModelScope.launch {
                recordHistory(text, reply, CommandCategory.STOP, "stop_listening", CommandStatus.SUCCESS)
            }
            return
        }

        // Check instant offline command parser first when offline (or for guaranteed local execution)
        _isOnline.value = checkOnline()
        val offlineDecision = OfflineCommandParser.parse(text)
        if (offlineDecision != null && (!_isOnline.value || offlineDecision.action !is DeviceAction.None)) {
            viewModelScope.launch {
                when {
                    offlineDecision.action is DeviceAction.StopListening -> {
                        setWakeWordEnabled(false)
                        appendAssistantMessage(offlineDecision.reply, CommandCategory.STOP, CommandStatus.SUCCESS, "Stop (Local)")
                        speakReply(offlineDecision.reply)
                        recordHistory(text, offlineDecision.reply, CommandCategory.STOP, "stop_listening", CommandStatus.SUCCESS)
                    }
                    offlineDecision.requiresConfirmation -> {
                        prepareConfirmation(
                            userText = text,
                            action = offlineDecision.action,
                            category = offlineDecision.category,
                            assistantReply = offlineDecision.reply,
                            confirmationPrompt = offlineDecision.confirmationPrompt,
                        )
                    }
                    offlineDecision.action !is DeviceAction.None -> {
                        val outcome = actionExecutor.execute(offlineDecision.action)
                        val reply = if (outcome.success && offlineDecision.action !is DeviceAction.CheckBattery) {
                            offlineDecision.reply
                        } else {
                            outcome.message
                        }
                        val status = if (outcome.success) CommandStatus.SUCCESS else CommandStatus.FAILED
                        appendAssistantMessage(reply, offlineDecision.category, status, "${outcome.actionLabel} (Local)")
                        speakReply(reply)
                        recordHistory(
                            userText = text,
                            assistantReply = reply,
                            category = offlineDecision.category,
                            actionName = outcome.actionLabel,
                            status = status,
                            errorReason = if (outcome.success) null else outcome.message,
                        )
                    }
                    else -> {
                        appendAssistantMessage(offlineDecision.reply, offlineDecision.category, CommandStatus.SUCCESS, "Local")
                        speakReply(offlineDecision.reply)
                        recordHistory(text, offlineDecision.reply, offlineDecision.category, "local_chat", CommandStatus.SUCCESS)
                    }
                }
            }
            return
        }

        if (!_isOnline.value) {
            val offlineMsg = "Internet connection illa. Offline mode-la app open, Back, Home, Volume, Battery, Wi-Fi & alarm commands work aagum."
            _errorBanner.value = offlineMsg
            _phase.value = AssistantPhase.ERROR
            appendAssistantMessage(offlineMsg, CommandCategory.CHAT, CommandStatus.FAILED, "Offline")
            viewModelScope.launch {
                recordHistory(text, offlineMsg, CommandCategory.CHAT, "none", CommandStatus.FAILED, "Offline")
            }
            return
        }

        _phase.value = AssistantPhase.THINKING
        viewModelScope.launch {
            try {
                val installedHints = actionExecutor.listInstalledAppLabels()
                val decision = aiBrain.interpretAndRespond(
                    userText = text,
                    language = preferences.value.voiceLanguage,
                    installedAppsHint = installedHints,
                )

                when {
                    decision.action is DeviceAction.StopListening -> {
                        setWakeWordEnabled(false)
                        appendAssistantMessage(decision.reply, CommandCategory.STOP, CommandStatus.SUCCESS, "Stop")
                        speakReply(decision.reply)
                        recordHistory(text, decision.reply, CommandCategory.STOP, "stop_listening", CommandStatus.SUCCESS)
                    }
                    decision.action is DeviceAction.None -> {
                        val status = if (decision.clarificationQuestion != null) {
                            CommandStatus.CLARIFICATION
                        } else {
                            CommandStatus.SUCCESS
                        }
                        appendAssistantMessage(decision.reply, decision.category, status)
                        speakReply(decision.reply)
                        recordHistory(text, decision.reply, decision.category, "none", status)
                    }
                    decision.requiresConfirmation -> {
                        prepareConfirmation(
                            userText = text,
                            action = decision.action,
                            category = decision.category,
                            assistantReply = decision.reply,
                            confirmationPrompt = decision.confirmationPrompt,
                        )
                    }
                    else -> {
                        val outcome = actionExecutor.execute(decision.action)
                        val finalReply = if (outcome.success) {
                            if (decision.action is DeviceAction.CheckBattery || decision.action is DeviceAction.AuthenticateUser) {
                                outcome.message
                            } else {
                                decision.reply
                            }
                        } else {
                            outcome.message
                        }
                        val status = if (outcome.success) CommandStatus.SUCCESS else CommandStatus.FAILED
                        appendAssistantMessage(finalReply, decision.category, status, outcome.actionLabel)
                        speakReply(finalReply)
                        recordHistory(
                            userText = text,
                            assistantReply = finalReply,
                            category = decision.category,
                            actionName = outcome.actionLabel,
                            status = status,
                            errorReason = if (outcome.success) null else outcome.message,
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini timed out", e)
                val msg = "Response timeout aachu. Konjam neram kazhichu thirumba try pannunga."
                _errorBanner.value = msg
                _phase.value = AssistantPhase.ERROR
                appendAssistantMessage(msg, CommandCategory.CHAT, CommandStatus.FAILED, "Timeout")
                recordHistory(text, msg, CommandCategory.CHAT, "timeout", CommandStatus.FAILED, e.message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini inference failed", e)
                val msg = e.localizedMessage ?: "AI request failed. Please try again."
                _errorBanner.value = msg
                _phase.value = AssistantPhase.ERROR
                appendAssistantMessage(msg, CommandCategory.CHAT, CommandStatus.FAILED, "AI Error")
                recordHistory(text, msg, CommandCategory.CHAT, "ai_error", CommandStatus.FAILED, msg)
            }
        }
    }

    private suspend fun prepareConfirmation(
        userText: String,
        action: DeviceAction,
        category: CommandCategory,
        assistantReply: String,
        confirmationPrompt: String?,
    ) {
        var resolvedAction = action
        var matches: List<ContactMatch> = emptyList()
        var title = "Confirm Action"
        var readBack = confirmationPrompt ?: assistantReply
        var confirmLabel = "Confirm"

        when (action) {
            is DeviceAction.FindAndCall -> {
                title = "Confirm Phone Call"
                confirmLabel = "Call Now"
                matches = ContactResolver.findContacts(appContext, action.contactQuery)
                if (matches.isEmpty()) {
                    val msg = if (_permissions.value.contactsGranted) {
                        "I couldn't find '${action.contactQuery}' in your contacts."
                    } else {
                        "Grant Contacts permission in Controls so I can look up '${action.contactQuery}'."
                    }
                    appendAssistantMessage(msg, CommandCategory.CALLING, CommandStatus.FAILED, "Contact Missing")
                    speakReply(msg)
                    recordHistory(userText, msg, CommandCategory.CALLING, "call_contact", CommandStatus.FAILED, msg)
                    return
                }
                val first = matches.first()
                resolvedAction = action.copy(resolvedName = first.displayName, resolvedNumber = first.phoneNumber)
                readBack = if (matches.size == 1) {
                    "Call ${first.displayName} (${first.phoneNumber})?"
                } else {
                    "Multiple contacts matched '${action.contactQuery}'. Choose who to call:"
                }
            }
            is DeviceAction.ComposeSms -> {
                title = "Review SMS Before Sending"
                confirmLabel = "Confirm SMS"
                matches = ContactResolver.findContacts(appContext, action.contactQuery)
                val first = matches.firstOrNull()
                resolvedAction = action.copy(
                    resolvedName = first?.displayName ?: action.contactQuery,
                    resolvedNumber = first?.phoneNumber,
                )
                readBack = "To: ${resolvedAction.resolvedName}\nMessage: \"${action.messageBody}\""
            }
            is DeviceAction.ComposeWhatsApp -> {
                title = "Review WhatsApp Message"
                confirmLabel = "Open WhatsApp"
                matches = ContactResolver.findContacts(appContext, action.contactQuery)
                val first = matches.firstOrNull()
                resolvedAction = action.copy(
                    resolvedName = first?.displayName ?: action.contactQuery,
                    resolvedNumber = first?.phoneNumber,
                )
                readBack = "To: ${resolvedAction.resolvedName}\nMessage: \"${action.messageBody}\""
            }
            DeviceAction.ClearText -> {
                title = "Confirm Clear Text"
                confirmLabel = "Clear Field"
                readBack = "This will erase text inside the currently focused input box."
            }
            DeviceAction.LockScreen -> {
                title = "Confirm Lock Screen"
                confirmLabel = "Lock Now"
                readBack = "Lock your device using your authorized security method?"
            }
            else -> Unit
        }

        _pendingConfirmation.value = PendingConfirmation(
            title = title,
            readBackText = readBack,
            action = resolvedAction,
            category = category,
            confirmButtonLabel = confirmLabel,
            disambiguationContacts = if (matches.size > 1) matches else emptyList(),
        )
        _phase.value = AssistantPhase.AWAITING_CONFIRMATION
        appendAssistantMessage(readBack, category, CommandStatus.PENDING_CONFIRMATION, title)
        speakReply(confirmationPrompt ?: assistantReply)
        recordHistory(userText, readBack, category, title, CommandStatus.PENDING_CONFIRMATION)
    }

    fun selectDisambiguatedContact(contact: ContactMatch) {
        val pending = _pendingConfirmation.value ?: return
        val updatedAction = when (val a = pending.action) {
            is DeviceAction.FindAndCall -> a.copy(resolvedName = contact.displayName, resolvedNumber = contact.phoneNumber)
            is DeviceAction.ComposeSms -> a.copy(resolvedName = contact.displayName, resolvedNumber = contact.phoneNumber)
            is DeviceAction.ComposeWhatsApp -> a.copy(resolvedName = contact.displayName, resolvedNumber = contact.phoneNumber)
            else -> a
        }
        val updatedReadBack = when (updatedAction) {
            is DeviceAction.FindAndCall -> "Call ${contact.displayName} (${contact.phoneNumber})?"
            is DeviceAction.ComposeSms -> "To: ${contact.displayName}\nMessage: \"${updatedAction.messageBody}\""
            is DeviceAction.ComposeWhatsApp -> "To: ${contact.displayName}\nMessage: \"${updatedAction.messageBody}\""
            else -> pending.readBackText
        }
        _pendingConfirmation.value = pending.copy(
            action = updatedAction,
            readBackText = updatedReadBack,
            disambiguationContacts = emptyList(),
        )
    }

    fun confirmPendingAction() {
        val pending = _pendingConfirmation.value ?: return
        val speaker = _speakerState.value
        if (speaker.isEnrolled && speaker.lastMatched == false && speaker.hasPin) {
            pinPendingAction = pending
            _pinError.value = null
            _pinDialogMode.value = PinDialogMode.VERIFY_FOR_ACTION
            return
        }
        executeConfirmedAction(pending)
    }

    private fun executeConfirmedAction(pending: PendingConfirmation) {
        _pendingConfirmation.value = null
        chatFlowState = ChatFlowState.Idle
        pinPendingAction = null
        val outcome = actionExecutor.execute(pending.action)
        val status = if (outcome.success) CommandStatus.SUCCESS else CommandStatus.FAILED
        appendAssistantMessage(outcome.message, pending.category, status, outcome.actionLabel)
        speakReply(outcome.message)
        viewModelScope.launch {
            recordHistory(
                userText = "[Confirmed] ${pending.title}",
                assistantReply = outcome.message,
                category = pending.category,
                actionName = outcome.actionLabel,
                status = status,
                errorReason = if (outcome.success) null else outcome.message,
            )
        }
    }

    fun startVoiceEnrollment() {
        refreshSystemState()
        if (!_permissions.value.microphoneGranted) {
            _enrollmentStatus.value = "Grant Microphone permission first."
            return
        }
        viewModelScope.launch {
            val captured = mutableListOf<FloatArray>()
            WakeWordService.pause(appContext)
            for (i in 1..SpeakerProfileManager.REQUIRED_SAMPLES) {
                _enrollmentStatus.value = "Recording sample $i of ${SpeakerProfileManager.REQUIRED_SAMPLES}: say \"Hey Supramani\" clearly..."
                val result = speakerProfile.recordVoiceSample()
                result.onSuccess { captured.add(it) }
                    .onFailure { err ->
                        _enrollmentStatus.value = "Enrollment stopped: ${err.localizedMessage ?: "Audio error"}"
                        if (wakeServiceRunning.value) {
                            WakeWordService.resume(appContext, preferences.value.voiceLanguage.recognitionLocale)
                        }
                        return@launch
                    }
            }
            val saved = speakerProfile.saveEnrolledSamples(captured)
            _speakerState.value = speakerProfile.getState()
            _enrollmentStatus.value = if (saved) {
                if (!speakerProfile.hasPin()) {
                    _pinError.value = null
                    _pinDialogMode.value = PinDialogMode.SET_NEW_PIN
                }
                "Voice enrolled locally (${captured.size} samples). Set a fallback PIN for noisy rooms."
            } else {
                "Could not save voice profile. Please try again in a quieter room."
            }
            if (wakeServiceRunning.value) {
                WakeWordService.resume(appContext, preferences.value.voiceLanguage.recognitionLocale)
            }
        }
    }

    fun verifyVoiceSampleNow() {
        refreshSystemState()
        if (!speakerProfile.isVoiceEnrolled()) {
            _enrollmentStatus.value = "Enroll your voice first."
            return
        }
        if (!_permissions.value.microphoneGranted) {
            _enrollmentStatus.value = "Grant Microphone permission first."
            return
        }
        viewModelScope.launch {
            WakeWordService.pause(appContext)
            _enrollmentStatus.value = "Listening to verify your voice — say \"Hey Supramani\"..."
            val result = speakerProfile.recordVoiceSample()
            result.onSuccess { vec ->
                val (matched, score) = speakerProfile.verifyVector(vec)
                _speakerState.value = speakerProfile.getState()
                val pct = (score.coerceIn(0f, 1f) * 100).toInt()
                if (matched) {
                    _enrollmentStatus.value = "Voice matched ($pct% similarity)."
                } else {
                    _enrollmentStatus.value = "Voice unsure ($pct% similarity) — asking for fallback PIN."
                    if (speakerProfile.hasPin()) {
                        _pinError.value = null
                        _pinDialogMode.value = PinDialogMode.VERIFY_FOR_ACTION
                    }
                }
            }.onFailure { err ->
                _enrollmentStatus.value = err.localizedMessage ?: "Voice check failed."
            }
            if (wakeServiceRunning.value) {
                WakeWordService.resume(appContext, preferences.value.voiceLanguage.recognitionLocale)
            }
        }
    }

    fun clearVoiceProfile() {
        speakerProfile.clearProfile()
        _speakerState.value = speakerProfile.getState()
        _enrollmentStatus.value = "Voice profile cleared from this device."
    }

    fun openSetPinDialog() {
        _pinError.value = null
        _pinDialogMode.value = PinDialogMode.SET_NEW_PIN
    }

    fun dismissPinDialog() {
        _pinDialogMode.value = null
        _pinError.value = null
        pinPendingAction = null
    }

    fun submitPin(pin: String) {
        when (_pinDialogMode.value) {
            PinDialogMode.SET_NEW_PIN -> {
                if (speakerProfile.setFallbackPin(pin)) {
                    _speakerState.value = speakerProfile.getState()
                    _enrollmentStatus.value = "Fallback PIN saved locally (salted SHA-256 hash)."
                    _pinDialogMode.value = null
                    _pinError.value = null
                } else {
                    _pinError.value = "Enter a valid 4 to 6 digit PIN."
                }
            }
            PinDialogMode.VERIFY_FOR_ACTION -> {
                if (speakerProfile.verifyFallbackPin(pin)) {
                    _pinDialogMode.value = null
                    _pinError.value = null
                    val pending = pinPendingAction
                    if (pending != null) {
                        executeConfirmedAction(pending)
                    } else {
                        _enrollmentStatus.value = "Fallback PIN verified."
                    }
                } else {
                    _pinError.value = "Incorrect PIN. Try again."
                }
            }
            null -> Unit
        }
    }

    fun cancelPendingAction() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        chatFlowState = ChatFlowState.Idle
        val msg = "Cancelled ${pending.title.lowercase()}."
        appendAssistantMessage(msg, pending.category, CommandStatus.CANCELLED, "Cancelled")
        speakReply(msg)
        _phase.value = if (wakeServiceRunning.value) AssistantPhase.WAKE_LISTENING else AssistantPhase.IDLE
        if (wakeServiceRunning.value) {
            WakeWordService.resume(appContext, preferences.value.voiceLanguage.recognitionLocale)
        }
    }

    fun setBackgroundAssistantEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepo.setBackgroundAssistantEnabled(enabled)
            preferencesRepo.setWakeWordEnabled(enabled)
        }
        if (enabled) {
            refreshSystemState()
            if (!_permissions.value.microphoneGranted) {
                _errorBanner.value = "Grant Microphone permission before starting Background Assistant."
                viewModelScope.launch {
                    preferencesRepo.setBackgroundAssistantEnabled(false)
                    preferencesRepo.setWakeWordEnabled(false)
                }
                return
            }
            WakeWordService.start(appContext, preferences.value.voiceLanguage.recognitionLocale)
            _phase.value = AssistantPhase.WAKE_LISTENING
        } else {
            WakeWordService.stop(appContext)
            if (_phase.value == AssistantPhase.WAKE_LISTENING) {
                _phase.value = AssistantPhase.IDLE
            }
        }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        setBackgroundAssistantEnabled(enabled)
    }

    fun togglePauseBackgroundService() {
        WakeWordService.togglePause(appContext)
    }

    fun stopBackgroundMicImmediately() {
        voiceController.stopListening()
        voiceController.stopSpeaking()
        setBackgroundAssistantEnabled(false)
    }

    fun setWakeSensitivity(sensitivity: Float) {
        localWakeMatcher.sensitivity = sensitivity
        viewModelScope.launch { preferencesRepo.setWakeSensitivity(sensitivity) }
    }

    fun setListeningTimeoutSeconds(seconds: Int) {
        viewModelScope.launch { preferencesRepo.setListeningTimeoutSeconds(seconds) }
    }

    fun setAutoResumeListening(enabled: Boolean) {
        viewModelScope.launch { preferencesRepo.setAutoResumeListening(enabled) }
    }

    fun setPreferOfflineWakeEngine(enabled: Boolean) {
        viewModelScope.launch { preferencesRepo.setPreferOfflineWakeEngine(enabled) }
    }

    fun setVoiceLanguage(language: VoiceLanguage) {
        viewModelScope.launch {
            preferencesRepo.setVoiceLanguage(language)
        }
        if (wakeServiceRunning.value) {
            WakeWordService.resume(appContext, language.recognitionLocale)
        }
    }

    fun setSpeakResponses(enabled: Boolean) {
        viewModelScope.launch { preferencesRepo.setSpeakResponses(enabled) }
        if (!enabled) voiceController.stopSpeaking()
    }

    fun setActivationChime(enabled: Boolean) {
        viewModelScope.launch { preferencesRepo.setActivationChime(enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { preferencesRepo.setKeepScreenOn(enabled) }
    }

    fun setSaveHistoryLocally(enabled: Boolean) {
        viewModelScope.launch { preferencesRepo.setSaveHistoryLocally(enabled) }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch { preferencesRepo.setSpeechRate(rate) }
    }

    fun testVoicePlayback() {
        val sample = when (preferences.value.voiceLanguage) {
            VoiceLanguage.TANGLISH -> "Vanakkam! Naan Supramani. Ellam ready-ah irukku!"
            VoiceLanguage.ENGLISH -> "Hello! I am Supramani, ready to help you."
            VoiceLanguage.TAMIL -> "வணக்கம்! நான் சுப்ரமணி. உங்கள் கட்டளைக்காகக் காத்திருக்கிறேன்."
        }
        voiceController.speak(sample, preferences.value.voiceLanguage, preferences.value.speechRate, enabled = true)
    }

    fun cycleDeviceTestStatus(testId: Int, current: DeviceTestStatus) {
        val next = when (current) {
            DeviceTestStatus.PENDING_REAL_DEVICE -> DeviceTestStatus.PASSED
            DeviceTestStatus.PASSED -> DeviceTestStatus.NEEDS_WORK
            DeviceTestStatus.NEEDS_WORK -> DeviceTestStatus.PENDING_REAL_DEVICE
        }
        viewModelScope.launch { preferencesRepo.setDeviceTestStatus(testId, next) }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { historyRepo.deleteById(id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch { historyRepo.clearAll() }
    }

    fun clearSessionConversation() {
        aiBrain.clearSession()
        chatFlowState = ChatFlowState.Idle
        voiceConversationActive = false
        _pendingConfirmation.value = null
        _liveTranscript.value = ""
        _sessionMessages.value = listOf(
            ChatMessage(
                isUser = false,
                text = "New session started! Sollunga, enna help venum?",
                category = CommandCategory.CHAT,
                status = CommandStatus.SUCCESS,
            ),
        )
    }

    private fun speakReply(text: String) {
        val prefs = preferences.value
        if (prefs.speakResponses) {
            voiceController.speak(text, prefs.voiceLanguage, prefs.speechRate, enabled = true)
        } else {
            if (voiceConversationActive && lastTurnWasVoice && _permissions.value.microphoneGranted) {
                _phase.value = AssistantPhase.LISTENING
                voiceController.startListening(prefs.voiceLanguage)
                return
            }
            _phase.value = when {
                _pendingConfirmation.value != null -> AssistantPhase.AWAITING_CONFIRMATION
                wakeServiceRunning.value -> AssistantPhase.WAKE_LISTENING
                else -> AssistantPhase.IDLE
            }
            if (wakeServiceRunning.value && _pendingConfirmation.value == null) {
                WakeWordService.resume(appContext, prefs.voiceLanguage.recognitionLocale)
            }
        }
    }

    private fun appendUserMessage(text: String, category: CommandCategory) {
        _sessionMessages.update { (it + ChatMessage(isUser = true, text = text, category = category)).takeLast(30) }
    }

    private fun appendAssistantMessage(
        text: String,
        category: CommandCategory,
        status: CommandStatus,
        actionLabel: String? = null,
    ) {
        _sessionMessages.update {
            (it + ChatMessage(isUser = false, text = text, category = category, status = status, actionLabel = actionLabel)).takeLast(30)
        }
    }

    private suspend fun recordHistory(
        userText: String,
        assistantReply: String,
        category: CommandCategory,
        actionName: String,
        status: CommandStatus,
        errorReason: String? = null,
    ) {
        if (!preferences.value.saveHistoryLocally) return
        historyRepo.record(
            HistoryEntity(
                userText = userText,
                assistantReply = assistantReply,
                language = preferences.value.voiceLanguage.displayLabel,
                category = category.label,
                actionName = actionName,
                status = status.name,
                errorReason = errorReason,
            ),
        )
    }

    private fun checkOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    override fun onCleared() {
        voiceController.release()
        super.onCleared()
    }
}
