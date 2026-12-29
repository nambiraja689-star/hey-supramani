package com.example.core

enum class VoiceLanguage(
    val displayLabel: String,
    val nativeLabel: String,
    val recognitionLocale: String,
    val ttsLanguageTag: String,
    val promptHint: String,
) {
    TANGLISH(
        displayLabel = "Tanglish",
        nativeLabel = "Tanglish",
        recognitionLocale = "en-IN",
        ttsLanguageTag = "en-IN",
        promptHint = "Respond warmly in natural Tanglish (Tamil words written in English letters mixed with simple English) matching the user's tone.",
    ),
    ENGLISH(
        displayLabel = "English",
        nativeLabel = "English",
        recognitionLocale = "en-IN",
        ttsLanguageTag = "en-IN",
        promptHint = "Respond warmly in natural, concise conversational English.",
    ),
    TAMIL(
        displayLabel = "Tamil",
        nativeLabel = "தமிழ்",
        recognitionLocale = "ta-IN",
        ttsLanguageTag = "ta-IN",
        promptHint = "Respond warmly in natural spoken Tamil script (or Tanglish if the user asks in English letters).",
    ),
}

enum class AssistantPhase {
    IDLE,
    WAKE_LISTENING,
    LISTENING,
    THINKING,
    SPEAKING,
    AWAITING_CONFIRMATION,
    ERROR,
}

enum class MainTab(val label: String) {
    CORE("Core"),
    BACKGROUND("Background"),
    CONTROLS("Controls"),
    HISTORY("History"),
    SETTINGS("Settings"),
}

enum class WakeEngineMode(val label: String) {
    STOPPED("Stopped"),
    PAUSED("Paused"),
    OFFLINE_KEYWORD_GATE("Offline Keyword Gate"),
    COMMAND_CAPTURE("Command Speech Capture"),
    PROCESSING("Command Processing"),
    SPEAKING_REPLY("Speaking TTS Reply"),
}

enum class CommandCategory(val label: String) {
    CHAT("Chat"),
    APP_CONTROL("App"),
    NAVIGATION("Nav"),
    TEXT_CONTROL("Text"),
    CALLING("Call"),
    MESSAGING("Message"),
    SYSTEM("System"),
    STOP("Stop"),
}

enum class CommandStatus {
    SUCCESS,
    PENDING_CONFIRMATION,
    CANCELLED,
    FAILED,
    CLARIFICATION,
}

data class AssistantPreferences(
    val backgroundAssistantEnabled: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val wakeSensitivity: Float = 0.6f,
    val listeningTimeoutSeconds: Int = 10,
    val autoResumeListening: Boolean = true,
    val preferOfflineWakeEngine: Boolean = true,
    val voiceLanguage: VoiceLanguage = VoiceLanguage.TANGLISH,
    val speakResponses: Boolean = true,
    val activationChime: Boolean = true,
    val keepScreenOnWhileOpen: Boolean = true,
    val saveHistoryLocally: Boolean = true,
    val speechRate: Float = 1.0f,
)

data class BackgroundDiagnostics(
    val serviceRunning: Boolean = false,
    val engineMode: WakeEngineMode = WakeEngineMode.STOPPED,
    val statusMessage: String = "Stopped",
    val isScreenOn: Boolean = true,
    val isBatterySaverOn: Boolean = false,
    val isNetworkAvailable: Boolean = true,
    val lastActivationTimeMs: Long = 0L,
    val lastInterruptionTimeMs: Long = 0L,
    val lastInterruptionReason: String = "None recorded",
    val serviceRestartCount: Int = 0,
    val activeWakePhrase: String = "",
    val lastHeardText: String = "",
    val lastHeardCommand: String = "",
    val lastActionResult: String = "",
    val lastError: String? = null,
    val engineLabel: String = "Offline Vosk (bundled en-in)",
    val commandLocalesLabel: String = "ta-IN + en-IN",
)

data class ChatMessage(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val category: CommandCategory = CommandCategory.CHAT,
    val status: CommandStatus = CommandStatus.SUCCESS,
    val actionLabel: String? = null,
)

data class ContactMatch(
    val displayName: String,
    val phoneNumber: String,
    val typeLabel: String = "Mobile",
)

sealed interface DeviceAction {
    data object None : DeviceAction
    data class OpenApp(val appName: String, val packageHint: String? = null) : DeviceAction
    data object NavigateBack : DeviceAction
    data object NavigateHome : DeviceAction
    data object NavigateRecents : DeviceAction
    data object ScrollUp : DeviceAction
    data object ScrollDown : DeviceAction
    data object LockScreen : DeviceAction
    data object TakeScreenshot : DeviceAction
    data object WakeScreen : DeviceAction
    data object AuthenticateUser : DeviceAction
    data class TypeText(val text: String) : DeviceAction
    data class EditText(val text: String) : DeviceAction
    data object ClearText : DeviceAction
    data class CopyText(val text: String) : DeviceAction
    data object PasteText : DeviceAction
    data class FindAndCall(val contactQuery: String, val resolvedNumber: String? = null, val resolvedName: String? = null) : DeviceAction
    data class ComposeSms(val contactQuery: String, val resolvedNumber: String? = null, val resolvedName: String? = null, val messageBody: String) : DeviceAction
    data class ComposeWhatsApp(val contactQuery: String, val resolvedNumber: String? = null, val resolvedName: String? = null, val messageBody: String) : DeviceAction
    data object OpenWifiSettings : DeviceAction
    data object OpenBluetoothSettings : DeviceAction
    data object OpenDisplaySettings : DeviceAction
    data class SetVolume(val direction: String, val percent: Int? = null) : DeviceAction
    data object CheckBattery : DeviceAction
    data class SetAlarm(val hour: Int, val minute: Int, val label: String) : DeviceAction
    data class CreateReminder(val title: String, val notes: String) : DeviceAction
    data class OpenWebsite(val urlOrQuery: String) : DeviceAction
    data class WebSearch(val query: String) : DeviceAction
    data object StopListening : DeviceAction
}

data class AiDecision(
    val intent: String,
    val category: CommandCategory,
    val action: DeviceAction,
    val reply: String,
    val requiresConfirmation: Boolean,
    val confirmationPrompt: String?,
    val clarificationQuestion: String?,
)

data class PendingConfirmation(
    val title: String,
    val readBackText: String,
    val action: DeviceAction,
    val category: CommandCategory,
    val confirmButtonLabel: String = "Confirm",
    val disambiguationContacts: List<ContactMatch> = emptyList(),
)

data class PermissionSnapshot(
    val microphoneGranted: Boolean = false,
    val notificationsGranted: Boolean = false,
    val contactsGranted: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val speechRecognitionAvailable: Boolean = false,
    val onDeviceRecognitionAvailable: Boolean = false,
    val isDefaultAssistant: Boolean = false,
)

enum class DeviceTestStatus(val label: String) {
    PENDING_REAL_DEVICE("Pending device test"),
    PASSED("Verified on device"),
    NEEDS_WORK("Needs tuning"),
}

data class DeviceTestItem(
    val id: Int,
    val title: String,
    val note: String,
    val status: DeviceTestStatus = DeviceTestStatus.PENDING_REAL_DEVICE,
)

val DEFAULT_DEVICE_TESTS = listOf(
    DeviceTestItem(1, "Wake phrase (Screen On)", "Test 'Hey Supramani' in quiet & noisy rooms"),
    DeviceTestItem(2, "Wake phrase (Screen Off)", "Verify OEM/Samsung background allowance; never assume"),
    DeviceTestItem(3, "Tamil speech recognition", "Test ta-IN natural phrases & accents"),
    DeviceTestItem(4, "Tanglish speech recognition", "Test mixed commands like 'YouTube open pannu'"),
    DeviceTestItem(5, "App launching", "YouTube, Chrome, WhatsApp, Camera, Gallery, Settings"),
    DeviceTestItem(6, "Voice typing & edit", "Accessibility non-password field safety check"),
    DeviceTestItem(7, "Contact lookup & calling", "Amma/Appa disambiguation & confirmation gate"),
    DeviceTestItem(8, "SMS & WhatsApp compose", "Read-back confirmation before sending"),
    DeviceTestItem(9, "Screen navigation", "Back, Home, Recents, Scroll Up/Down, Screenshot"),
    DeviceTestItem(10, "Lock-screen behavior", "Authorized lock + biometric/PIN without bypass"),
    DeviceTestItem(11, "Background service recovery", "Foreground mic notification & stop/restart"),
    DeviceTestItem(12, "Battery consumption", "Measure 1-hour wake session drain on device"),
)

val DEFAULT_BACKGROUND_TESTS = listOf(
    DeviceTestItem(101, "App in foreground", "Say 'Hey Supramani' with app open"),
    DeviceTestItem(102, "App minimized", "Press Home, then say 'Hey Supramani'"),
    DeviceTestItem(103, "Switched to another app", "Test while YouTube or Chrome is open"),
    DeviceTestItem(104, "Screen turned off", "Check Samsung allowance; never assume"),
    DeviceTestItem(105, "Screen turned on", "Verify listening resumes cleanly"),
    DeviceTestItem(106, "Internet disconnected", "Offline wake + local app/system commands"),
    DeviceTestItem(107, "Internet reconnected", "Auto return to Gemini + offline mode"),
    DeviceTestItem(108, "Battery saver enabled", "Verify honest status & fallback notification"),
    DeviceTestItem(109, "Service interrupted", "Swipe/kill & confirm health log updates"),
    DeviceTestItem(110, "Device restarted", "Check tap-to-resume notification after boot"),
)
