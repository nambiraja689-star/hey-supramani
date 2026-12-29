package com.example.core

/**
 * Deterministic on-device command parser enabling core phone automation when internet
 * is disconnected or for instant zero-latency background execution.
 * Complex conversation and ambiguous utterances return null so Gemini handles them online.
 */
object OfflineCommandParser {

    private val knownApps: List<Pair<String, String>> = listOf(
        // Camera
        "கேமரா" to "Camera",
        "காமெரா" to "Camera",
        "புகைப்பட கருவி" to "Camera",
        "camera" to "Camera",
        "cam" to "Camera",
        // YouTube
        "யூடியூப்" to "YouTube",
        "யுடியூப்" to "YouTube",
        "யூட்யூப்" to "YouTube",
        "யூ ட்யூப்" to "YouTube",
        "youtube" to "YouTube",
        "you tube" to "YouTube",
        // WhatsApp
        "வாட்ஸ்அப்" to "WhatsApp",
        "வாட்ஸப்" to "WhatsApp",
        "வாட்சப்" to "WhatsApp",
        "வாட்ஸ் அப்" to "WhatsApp",
        "whatsapp" to "WhatsApp",
        "whats app" to "WhatsApp",
        // Chrome / Browser
        "குரோம்" to "Chrome",
        "க்ரோம்" to "Chrome",
        "உலாவி" to "Chrome",
        "chrome" to "Chrome",
        "browser" to "Chrome",
        // Gallery / Photos
        "கேலரி" to "Gallery",
        "காலரி" to "Gallery",
        "படங்கள்" to "Gallery",
        "gallery" to "Gallery",
        "போட்டோஸ்" to "Photos",
        "புகைப்படங்கள்" to "Photos",
        "photos" to "Photos",
        // Settings
        "அமைப்புகள்" to "Settings",
        "செட்டிங்ஸ்" to "Settings",
        "செட்டிங்" to "Settings",
        "settings" to "Settings",
        "setting" to "Settings",
        // Maps
        "வரைபடம்" to "Maps",
        "கூகுள் மேப்ஸ்" to "Maps",
        "கூகுள் மேப்" to "Maps",
        "மேப்ஸ்" to "Maps",
        "மேப்" to "Maps",
        "google maps" to "Maps",
        "maps" to "Maps",
        // Gmail / Email
        "ஜிமெயில்" to "Gmail",
        "மின்னஞ்சல்" to "Gmail",
        "மெயில்" to "Gmail",
        "gmail" to "Gmail",
        "email" to "Gmail",
        // Telegram
        "டெலிகிராம்" to "Telegram",
        "telegram" to "Telegram",
        // Spotify / Music
        "ஸ்பாட்டிஃபை" to "Spotify",
        "ஸ்பாட்டிபை" to "Spotify",
        "spotify" to "Spotify",
        // Instagram
        "இன்ஸ்டாகிராம்" to "Instagram",
        "இன்ஸ்டா" to "Instagram",
        "instagram" to "Instagram",
        "insta" to "Instagram",
        // Clock
        "கடிகாரம்" to "Clock",
        "க்ளாக்" to "Clock",
        "கிளாக்" to "Clock",
        "clock" to "Clock",
        // Calculator
        "கால்குலேட்டர்" to "Calculator",
        "கணிப்பான்" to "Calculator",
        "கல்க்குலேட்டர்" to "Calculator",
        "calculator" to "Calculator",
        // Phone / Dialer
        "தொலைபேசி" to "Phone",
        "டயலர்" to "Phone",
        "போன்" to "Phone",
        "dialer" to "Phone",
        "phone" to "Phone",
        // Contacts
        "தொடர்புகள்" to "Contacts",
        "கான்டாக்ட்ஸ்" to "Contacts",
        "கான்டாக்ட்" to "Contacts",
        "contacts" to "Contacts",
        // Messages / SMS
        "செய்திகள்" to "Messages",
        "மெசேஜஸ்" to "Messages",
        "மெசேஜ்" to "Messages",
        "messages" to "Messages",
        "sms" to "Messages",
        // Files
        "கோப்புகள்" to "Files",
        "பைல்ஸ்" to "Files",
        "file manager" to "Files",
        "files" to "Files",
        // Calendar
        "நாட்காட்டி" to "Calendar",
        "காலண்டர்" to "Calendar",
        "calendar" to "Calendar",
        // Notes
        "குறிப்புகள்" to "Notes",
        "நோட்ஸ்" to "Notes",
        "notes" to "Notes",
        // Play Store
        "பிளே ஸ்டோர்" to "Play Store",
        "ப்ளே ஸ்டோர்" to "Play Store",
        "play store" to "Play Store",
        "playstore" to "Play Store",
    ).sortedByDescending { it.first.length }

    /**
     * Resolves a Tamil or English app name (e.g., "கேமரா") to its canonical English label ("Camera").
     */
    fun canonicalAppName(rawName: String): String {
        val cleaned = rawName.lowercase()
            .replace(Regex("[,.;!?]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return knownApps.firstOrNull { (alias, _) ->
            cleaned == alias || cleaned.contains(alias)
        }?.second ?: rawName.trim()
    }

    private val timeRegex = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?", RegexOption.IGNORE_CASE)

    fun parse(rawInput: String): AiDecision? {
        val text = rawInput.lowercase()
            .replace(Regex("[,.;!?]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (text.isBlank()) return null

        // Stop listening / end conversation commands (keep "sound off" / "mute" for volume control)
        val isConversationStop = ChatComposeFlow.isConversationExit(text) ||
            listOf("stop listening", "niruthu", "pothum", "podhum", "thoongu", "go to sleep", "நிறுத்து", "போதும்")
                .any { text.contains(it) }
        if (isConversationStop) {
            return AiDecision(
                intent = "command",
                category = CommandCategory.STOP,
                action = DeviceAction.StopListening,
                reply = "Sari, conversation off panren. Thevai patta 'Hey Supramani' nu koopidunga.",
                requiresConfirmation = false,
                confirmationPrompt = null,
                clarificationQuestion = null,
            )
        }

        // System settings
        if (text.contains("wifi") || text.contains("wi-fi")) {
            return instant(CommandCategory.SYSTEM, DeviceAction.OpenWifiSettings, "Wi-Fi settings open panren.")
        }
        if (text.contains("bluetooth")) {
            return instant(CommandCategory.SYSTEM, DeviceAction.OpenBluetoothSettings, "Bluetooth settings open panren.")
        }
        if (text.contains("display setting") || text.contains("brightness setting") || text.contains("screen setting")) {
            return instant(CommandCategory.SYSTEM, DeviceAction.OpenDisplaySettings, "Display settings open panren.")
        }

        // Battery check
        if (text.contains("battery") || text.contains("charge") || text.contains("சார்ஜ்") || text.contains("பேட்டரி")) {
            return instant(CommandCategory.SYSTEM, DeviceAction.CheckBattery, "Battery status check panren.")
        }

        // Volume controls
        when {
            text.contains("mute") || text.contains("sound off") -> {
                return instant(CommandCategory.SYSTEM, DeviceAction.SetVolume("mute"), "Volume mute panren.")
            }
            text.contains("volume up") || text.contains("increase volume") || text.contains("sound jasthi") || text.contains("louder") -> {
                return instant(CommandCategory.SYSTEM, DeviceAction.SetVolume("up"), "Volume jasthi panren.")
            }
            text.contains("volume down") || text.contains("decrease volume") || text.contains("sound kammi") || text.contains("quieter") -> {
                return instant(CommandCategory.SYSTEM, DeviceAction.SetVolume("down"), "Volume kammi panren.")
            }
            text.contains("max volume") || text.contains("full volume") -> {
                return instant(CommandCategory.SYSTEM, DeviceAction.SetVolume("max"), "Volume full-ah vechitten.")
            }
        }

        // Navigation controls
        when {
            text in listOf("go back", "back", "back po", "pinnadi po") || text.contains("go back") -> {
                return instant(CommandCategory.NAVIGATION, DeviceAction.NavigateBack, "Back poiten.")
            }
            text in listOf("go home", "home", "home screen", "home po") || text.contains("home screen") -> {
                return instant(CommandCategory.NAVIGATION, DeviceAction.NavigateHome, "Home screen open panren.")
            }
            text.contains("recent apps") || text.contains("recents") || text.contains("recent app") -> {
                return instant(CommandCategory.NAVIGATION, DeviceAction.NavigateRecents, "Recent apps open panren.")
            }
            text.contains("scroll up") || text.contains("mela scroll") -> {
                return instant(CommandCategory.NAVIGATION, DeviceAction.ScrollUp, "Mela scroll panren.")
            }
            text.contains("scroll down") || text.contains("keezh scroll") || text.contains("keela scroll") -> {
                return instant(CommandCategory.NAVIGATION, DeviceAction.ScrollDown, "Keela scroll panren.")
            }
            text.contains("screenshot") || text.contains("screen shot") -> {
                return instant(CommandCategory.NAVIGATION, DeviceAction.TakeScreenshot, "Screenshot edukuren.")
            }
            text.contains("lock screen") || text.contains("lock the phone") || text.contains("phone lock") -> {
                return AiDecision(
                    intent = "confirmation_needed",
                    category = CommandCategory.NAVIGATION,
                    action = DeviceAction.LockScreen,
                    reply = "Screen lock pannalama?",
                    requiresConfirmation = true,
                    confirmationPrompt = "Lock your screen using Android's authorized lock method?",
                    clarificationQuestion = null,
                )
            }
        }

        // Alarm parsing (e.g., "set alarm 6:30 am", "alarm 7 pm")
        if (text.contains("alarm") || text.contains("அலாரம்")) {
            val match = timeRegex.find(text)
            if (match != null) {
                var hour = match.groupValues[1].toIntOrNull() ?: 7
                val minute = match.groupValues[2].toIntOrNull() ?: 0
                val meridiem = match.groupValues[3].lowercase()
                if (meridiem == "pm" && hour in 1..11) hour += 12
                if (meridiem == "am" && hour == 12) hour = 0
                if (hour in 0..23 && minute in 0..59) {
                    val formatted = String.format("%02d:%02d", hour, minute)
                    return instant(
                        CommandCategory.SYSTEM,
                        DeviceAction.SetAlarm(hour, minute, "Supramani Alarm"),
                        "$formatted-ku alarm set panren.",
                    )
                }
            }
        }

        // App launching ("youtube open pannu", "open chrome", "கேமரா திற", or bare "கேமரா" / "camera")
        val openVerbs = listOf(
            "open", "launch", "start", "திறக்கவும்", "திறங்க", "திறந்து", "திற", "ஓபன்", "திறக்க",
        )
        val isOpenIntent = openVerbs.any { text.contains(it) }
        val strippedForBareMatch = text
            .replace(Regex("(திறக்கவும்|திறங்க|திறந்து|திறக்க|திற|ஓபன்|பண்ணு|பண்ணுங்க|செயலி|ஐ|வை)"), " ")
            .replace(Regex("\\b(open|launch|start|pannu|pannungga|panu|app|please|hey|supramani|the|a)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (isOpenIntent) {
            for ((needle, displayName) in knownApps) {
                if (text.contains(needle)) {
                    return instant(
                        CommandCategory.APP_CONTROL,
                        DeviceAction.OpenApp(displayName),
                        "Sure! $displayName open panren.",
                    )
                }
            }
            if (strippedForBareMatch.isNotEmpty() && strippedForBareMatch.length <= 28) {
                val title = strippedForBareMatch.replaceFirstChar { it.uppercase() }
                return instant(
                    CommandCategory.APP_CONTROL,
                    DeviceAction.OpenApp(title),
                    "Sure! $title open panren.",
                )
            }
        } else if (strippedForBareMatch.isNotEmpty()) {
            // Allow bare Tamil/English app name after wake prompt (e.g., "கேமரா" or "camera")
            for ((needle, displayName) in knownApps) {
                if (strippedForBareMatch == needle) {
                    return instant(
                        CommandCategory.APP_CONTROL,
                        DeviceAction.OpenApp(displayName),
                        "Sure! $displayName open panren.",
                    )
                }
            }
        }

        // Calling with safety confirmation ("amma-ku call pannu", "call ravi")
        val callMatch = Regex("(?:call\\s+([a-z0-9 ]+)|([a-z0-9]+)(?:-|\\s)?ku\\s+call)").find(text)
        if (callMatch != null && !text.contains("what")) {
            val rawName = callMatch.groupValues[1].ifBlank { callMatch.groupValues[2] }
                .replace(Regex("\\b(pannu|please|now|immediately)\\b"), "")
                .trim()
            if (rawName.isNotBlank()) {
                val display = rawName.replaceFirstChar { it.uppercase() }
                return AiDecision(
                    intent = "confirmation_needed",
                    category = CommandCategory.CALLING,
                    action = DeviceAction.FindAndCall(display),
                    reply = "$display contact kidaichirukku. Call pannalama?",
                    requiresConfirmation = true,
                    confirmationPrompt = "$display-ku call pannalama?",
                    clarificationQuestion = null,
                )
            }
        }

        // Simple offline greeting
        if (text in listOf("enna panra", "hey supramani enna panra", "how are you", "vanakkam", "வணக்கம்")) {
            return AiDecision(
                intent = "question",
                category = CommandCategory.CHAT,
                action = DeviceAction.None,
                reply = "Unnoda commands-ku wait panren! Enna help venum?",
                requiresConfirmation = false,
                confirmationPrompt = null,
                clarificationQuestion = null,
            )
        }

        return null
    }

    private fun instant(category: CommandCategory, action: DeviceAction, reply: String): AiDecision =
        AiDecision(
            intent = "command",
            category = category,
            action = action,
            reply = reply,
            requiresConfirmation = false,
            confirmationPrompt = null,
            clarificationQuestion = null,
        )
}
