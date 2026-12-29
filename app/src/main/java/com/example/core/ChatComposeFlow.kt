package com.example.core

enum class MessageChannel(val label: String) {
    WHATSAPP("WhatsApp"),
    SMS("SMS"),
}

sealed interface ChatFlowState {
    data object Idle : ChatFlowState
    data class AwaitingRecipient(val channel: MessageChannel) : ChatFlowState
    data class AwaitingMessage(val channel: MessageChannel, val recipient: String) : ChatFlowState
    data class AwaitingConfirmation(
        val channel: MessageChannel,
        val recipient: String,
        val resolvedName: String? = null,
        val resolvedNumber: String? = null,
        val message: String,
    ) : ChatFlowState
}

sealed interface ChatFlowResult {
    data object NotHandled : ChatFlowResult
    data class Prompt(
        val newState: ChatFlowState,
        val spokenReply: String,
        val useTamil: Boolean,
        val readBackSummary: String? = null,
    ) : ChatFlowResult

    data class ExecuteSend(
        val action: DeviceAction,
        val spokenReply: String,
        val useTamil: Boolean,
    ) : ChatFlowResult

    data class Cancelled(
        val spokenReply: String,
        val useTamil: Boolean,
    ) : ChatFlowResult
}

/**
 * Deterministic multi-turn state machine for chat/messaging commands:
 * trigger -> ask who -> ask what -> read back -> send ONLY after explicit yes.
 *
 * Pure Kotlin so it is shared cleanly by WakeWordService, SupramaniViewModel, and unit tests.
 */
object ChatComposeFlow {

    private val cancelWords = listOf(
        "cancel", "stop", "don't send", "dont send", "do not send", "abort", "never mind",
        "nevermind", "nope", "no", "venam", "vendaam", "vendam", "illa", "illai",
        "ரத்து", "வேண்டாம்", "வேணாம்", "இல்லை", "நிறுத்து",
    )

    private val yesWords = listOf(
        "yes", "yeah", "yep", "yup", "ok", "okay", "sure", "confirm", "confirmed",
        "send it", "send", "go ahead", "proceed", "anuppu", "anuppunga", "sari", "aama",
        "aamaam", "aam", "ஆம்", "ஆமா", "ஆமாம்", "சரி", "அனுப்பு", "அனுப்புங்க", "ஓகே", "எஸ்",
    )

    private val openAppVerbs = listOf(
        "open", "launch", "start", "திறக்கவும்", "திறங்க", "திறந்து", "திறக்க", "திற", "ஓபன்",
    )

    private val chatTriggerWords = listOf(
        "send message", "send a message", "send sms", "send a sms", "send text", "send a text",
        "whatsapp message", "message", "msg", "sms", "chat", "whatsapp", "what's app",
        "மெசேஜ்", "செய்தி", "சாட்", "வாட்ஸ்அப்", "வாட்ஸப்", "வாட்சப்", "குறுஞ்செய்தி",
    )

    private val smsHints = listOf("sms", "text", "குறுஞ்செய்தி")

    private val inlineBodySplitters = listOf(
        " saying ", " say ", " that ", " message ", " msg ", " text ", " nu ", " என்று ",
    )

    private val inlinePatterns = listOf(
        // "send whatsapp message to Ravi saying Hello"
        Regex("(?:send\\s+(?:a\\s+)?(?:whatsapp\\s+)?(?:message|msg|sms|text|chat)\\s+to|whatsapp\\s+to|message\\s+to|sms\\s+to|text\\s+to|chat\\s+(?:with|to))\\s+(.+)", RegexOption.IGNORE_CASE),
        // "Ravi-ku whatsapp message Hello" / "Ravi ku message Hi"
        Regex("^([\\p{L}0-9 .]{2,30}?)(?:-|\\s)?(?:ku|க்கு)\\s+(?:whatsapp\\s+)?(?:message|msg|sms|text|chat)(?:\\s+(?:anuppu|anuppunga|send|pannu|அனுப்பு))?\\s*(.*)$", RegexOption.IGNORE_CASE),
        // "whatsapp Ravi Hello" / "message Ravi saying Hi" / "sms Amma On my way"
        Regex("^(?:send\\s+)?(?:whatsapp|message|msg|sms|text|chat)\\s+(.+)$", RegexOption.IGNORE_CASE),
        // Tamil: "செய்தி அனுப்பு ரவி வணக்கம்" / "மெசேஜ் ரவி வணக்கம்"
        Regex("^(?:செய்தி|மெசேஜ்|குறுஞ்செய்தி|சாட்)\\s*(?:அனுப்பு|அனுப்பவும்|அனுப்புங்க)?\\s*(.+)$", RegexOption.IGNORE_CASE),
    )

    fun isConversationExit(rawUtterance: String): Boolean {
        val cleaned = normalize(rawUtterance)
        if (cleaned.isEmpty()) return false
        if (cleaned.contains("sound off") || cleaned.contains("mute") || cleaned.contains("wifi off") || cleaned.contains("bluetooth off")) {
            return false
        }
        return cleaned == "off" ||
            cleaned == "turn off" ||
            cleaned == "go off" ||
            cleaned == "ஆஃப்" ||
            cleaned == "அணை" ||
            cleaned.contains("stop listening") ||
            cleaned.contains("turn off assistant") ||
            cleaned.contains("நிறுத்து") ||
            cleaned.contains("niruthu") ||
            cleaned.contains("go to sleep")
    }

    fun isExplicitYes(rawUtterance: String): Boolean {
        val cleaned = normalize(rawUtterance)
        if (cleaned.isEmpty()) return false
        // Guard against "no" or "not" overriding a word like "send" ("do not send")
        if (cleaned.startsWith("no ") || cleaned.contains("don't") || cleaned.contains("dont") ||
            cleaned.contains("do not") || cleaned.contains("இல்லை") || cleaned.contains("வேண்டாம்") ||
            cleaned.contains("ரத்து")
        ) {
            return false
        }
        val tokens = cleaned.split(" ")
        return yesWords.any { word ->
            if (word.contains(" ")) cleaned.contains(word) else tokens.contains(word)
        }
    }

    fun isExplicitCancel(rawUtterance: String): Boolean {
        val cleaned = normalize(rawUtterance)
        if (cleaned.isEmpty()) return false
        val tokens = cleaned.split(" ")
        return cancelWords.any { word ->
            if (word.contains(" ")) cleaned.contains(word) else tokens.contains(word)
        }
    }

    fun buildConfirmationPrompt(
        channel: MessageChannel,
        displayName: String,
        message: String,
        language: VoiceLanguage,
    ): Pair<String, Boolean> {
        return when (language) {
            VoiceLanguage.TAMIL -> {
                "$displayName அவர்களுக்கு ${channel.label}-இல் \"$message\" என்று அனுப்பவா? அனுப்ப 'ஆம்' சொல்லுங்கள், ரத்து செய்ய 'இல்லை' சொல்லுங்கள்." to true
            }
            VoiceLanguage.TANGLISH -> {
                "$displayName-ku ${channel.label}-la \"$message\" nu anuppava? Anuppa 'yes' sollunga, cancel panna 'no' sollunga." to false
            }
            VoiceLanguage.ENGLISH -> {
                "Sending via ${channel.label} to $displayName: \"$message\". Say yes to send, or no to cancel." to false
            }
        }
    }

    fun handleUtterance(
        currentState: ChatFlowState,
        rawUtterance: String,
        language: VoiceLanguage,
        contactLookup: (String) -> Pair<String, String?>? = { null },
    ): ChatFlowResult {
        val cleaned = rawUtterance.trim()
        val lower = normalize(rawUtterance)
        if (lower.isEmpty()) return ChatFlowResult.NotHandled

        return when (currentState) {
            ChatFlowState.Idle -> handleIdle(cleaned, lower, language, contactLookup)
            is ChatFlowState.AwaitingRecipient -> handleRecipient(currentState, cleaned, lower, language)
            is ChatFlowState.AwaitingMessage -> handleMessage(currentState, cleaned, lower, language, contactLookup)
            is ChatFlowState.AwaitingConfirmation -> handleConfirmation(currentState, lower, language)
        }
    }

    private fun handleIdle(
        raw: String,
        lower: String,
        language: VoiceLanguage,
        contactLookup: (String) -> Pair<String, String?>?,
    ): ChatFlowResult {
        // Keep "open whatsapp" / "வாட்ஸ்அப் திற" as an app launch unless user asks to send/message/chat.
        val hasOpenVerb = openAppVerbs.any { lower.contains(it) }
        val hasMessagingAction = listOf(
            "message", "msg", "sms", "send", "chat", "text", "மெசேஜ்", "செய்தி", "அனுப்பு", "சாட்", "குறுஞ்செய்தி",
        ).any { lower.contains(it) }
        if (hasOpenVerb && !hasMessagingAction) {
            return ChatFlowResult.NotHandled
        }
        // Bare app name "whatsapp" / "வாட்ஸ்அப்" alone should open the app, not start chat compose.
        if (lower in listOf("whatsapp", "whats app", "வாட்ஸ்அப்", "வாட்ஸப்", "வாட்சப்", "messages", "செய்திகள்")) {
            return ChatFlowResult.NotHandled
        }

        val triggered = chatTriggerWords.any { word ->
            if (word.contains(" ") || !word.all { it.code < 128 }) lower.contains(word)
            else Regex("\\b${Regex.escape(word)}\\b").containsMatchIn(lower)
        }
        if (!triggered) return ChatFlowResult.NotHandled

        val channel = if (smsHints.any { lower.contains(it) }) MessageChannel.SMS else MessageChannel.WHATSAPP
        val (recipient, body) = extractRecipientAndBody(raw, lower)

        if (recipient.isNotBlank() && body.isNotBlank()) {
            return buildConfirmationStep(channel, recipient, body, language, contactLookup)
        }
        if (recipient.isNotBlank()) {
            val (prompt, useTamil) = askWhatPrompt(recipient, language)
            return ChatFlowResult.Prompt(
                newState = ChatFlowState.AwaitingMessage(channel, recipient),
                spokenReply = prompt,
                useTamil = useTamil,
            )
        }
        val (prompt, useTamil) = askWhoPrompt(channel, language)
        return ChatFlowResult.Prompt(
            newState = ChatFlowState.AwaitingRecipient(channel),
            spokenReply = prompt,
            useTamil = useTamil,
        )
    }

    private fun handleRecipient(
        state: ChatFlowState.AwaitingRecipient,
        raw: String,
        lower: String,
        language: VoiceLanguage,
    ): ChatFlowResult {
        if (isExplicitCancel(lower)) {
            return cancelledResult(language)
        }
        val recipient = cleanRecipient(raw)
        if (recipient.isBlank()) {
            val (prompt, useTamil) = askWhoPrompt(state.channel, language)
            return ChatFlowResult.Prompt(state, prompt, useTamil)
        }
        val (prompt, useTamil) = askWhatPrompt(recipient, language)
        return ChatFlowResult.Prompt(
            newState = ChatFlowState.AwaitingMessage(state.channel, recipient),
            spokenReply = prompt,
            useTamil = useTamil,
        )
    }

    private fun handleMessage(
        state: ChatFlowState.AwaitingMessage,
        raw: String,
        lower: String,
        language: VoiceLanguage,
        contactLookup: (String) -> Pair<String, String?>?,
    ): ChatFlowResult {
        if (isExplicitCancel(lower)) {
            return cancelledResult(language)
        }
        val messageBody = raw.trim().trim('"', '\'')
        if (messageBody.isBlank()) {
            val (prompt, useTamil) = askWhatPrompt(state.recipient, language)
            return ChatFlowResult.Prompt(state, prompt, useTamil)
        }
        return buildConfirmationStep(state.channel, state.recipient, messageBody, language, contactLookup)
    }

    private fun handleConfirmation(
        state: ChatFlowState.AwaitingConfirmation,
        lower: String,
        language: VoiceLanguage,
    ): ChatFlowResult {
        if (isExplicitYes(lower)) {
            val displayName = state.resolvedName ?: state.recipient
            val action = when (state.channel) {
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
            val (reply, useTamil) = when (language) {
                VoiceLanguage.TAMIL -> "சரி, $displayName அவர்களுக்கு ${state.channel.label} செய்தியைத் திறக்கிறேன்." to true
                VoiceLanguage.TANGLISH -> "Sari, $displayName-ku ${state.channel.label} message ready panren." to false
                VoiceLanguage.ENGLISH -> "Okay, opening ${state.channel.label} message to $displayName." to false
            }
            return ChatFlowResult.ExecuteSend(action = action, spokenReply = reply, useTamil = useTamil)
        }

        if (isExplicitCancel(lower)) {
            return cancelledResult(language)
        }

        // Neither clear yes nor clear no: repeat the read-back and NEVER send without yes.
        val displayName = state.resolvedName ?: state.recipient
        val (prompt, useTamil) = buildConfirmationPrompt(state.channel, displayName, state.message, language)
        return ChatFlowResult.Prompt(
            newState = state,
            spokenReply = prompt,
            useTamil = useTamil,
            readBackSummary = "${state.channel.label} to $displayName: \"${state.message}\"",
        )
    }

    private fun buildConfirmationStep(
        channel: MessageChannel,
        recipient: String,
        message: String,
        language: VoiceLanguage,
        contactLookup: (String) -> Pair<String, String?>?,
    ): ChatFlowResult.Prompt {
        val resolved = runCatching { contactLookup(recipient) }.getOrNull()
        val displayName = resolved?.first?.takeIf { it.isNotBlank() } ?: recipient
        val phoneNumber = resolved?.second
        val (prompt, useTamil) = buildConfirmationPrompt(channel, displayName, message, language)
        return ChatFlowResult.Prompt(
            newState = ChatFlowState.AwaitingConfirmation(
                channel = channel,
                recipient = recipient,
                resolvedName = displayName,
                resolvedNumber = phoneNumber,
                message = message,
            ),
            spokenReply = prompt,
            useTamil = useTamil,
            readBackSummary = "${channel.label} to $displayName: \"$message\"",
        )
    }

    private fun extractRecipientAndBody(raw: String, lower: String): Pair<String, String> {
        val trimmed = raw.trim().replace(Regex("[,.;!?]+$"), "").trim()
        for (pattern in inlinePatterns) {
            val match = pattern.find(trimmed) ?: continue
            if (match.groupValues.size >= 3) {
                val r = cleanRecipient(match.groupValues[1])
                val b = match.groupValues[2].trim().trim('"', '\'')
                if (r.isNotBlank()) return r to b
            } else {
                val rest = match.groupValues[1].trim()
                if (rest.isBlank()) return "" to ""
                // Ignore filler-only tails like "send message please" / "message pannu"
                val strippedRest = normalize(rest)
                    .replace(Regex("\\b(please|pannu|pannungga|anuppu|anuppunga|now|someone|a|the)\\b"), "")
                    .replace(Regex("(பண்ணு|பண்ணுங்க|அனுப்பு|அனுப்புங்க)"), "")
                    .trim()
                if (strippedRest.isBlank()) return "" to ""

                for (splitter in inlineBodySplitters) {
                    val idx = rest.lowercase().indexOf(splitter)
                    if (idx > 0) {
                        val r = cleanRecipient(rest.substring(0, idx))
                        val b = rest.substring(idx + splitter.length)
                            .replace(Regex("\\b(anuppu|anuppunga|send)\\s*$", RegexOption.IGNORE_CASE), "")
                            .trim()
                            .trim('"', '\'')
                        if (r.isNotBlank()) return r to b
                    }
                }
                // Check quoted body: "message Ravi 'on the way'"
                val quoteMatch = Regex("^(.+?)\\s+[\"'](.+)[\"']$").find(rest)
                if (quoteMatch != null) {
                    val r = cleanRecipient(quoteMatch.groupValues[1])
                    val b = quoteMatch.groupValues[2].trim()
                    if (r.isNotBlank()) return r to b
                }
                // If only "to <name>" or a short single name remains, ask for message body.
                val onlyRecipient = cleanRecipient(rest)
                if (onlyRecipient.isNotBlank() && onlyRecipient.split(" ").size <= 2) {
                    return onlyRecipient to ""
                }
            }
        }
        // Fallback when user just said "I want to message someone" / "chat"
        return "" to ""
    }

    private fun cleanRecipient(raw: String): String =
        raw.trim()
            .replace(Regex("^(?:to|with|for)\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("(?:[-\\s]?ku|க்கு)$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\b(please|pannu|pannungga|anuppu|anuppunga|message|msg|sms|whatsapp|chat)\\b", RegexOption.IGNORE_CASE), "")
            .replace(Regex("(பண்ணு|பண்ணுங்க|அனுப்பு|அனுப்புங்க|மெசேஜ்|செய்தி)"), "")
            .replace(Regex("[,.;!?\"']+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .replaceFirstChar { it.uppercase() }

    private fun askWhoPrompt(channel: MessageChannel, language: VoiceLanguage): Pair<String, Boolean> = when (language) {
        VoiceLanguage.TAMIL -> "யாருக்கு ${channel.label} செய்தி அனுப்ப வேண்டும்?" to true
        VoiceLanguage.TANGLISH -> "Yaarukku ${channel.label} message anuppanum?" to false
        VoiceLanguage.ENGLISH -> "Who would you like to message on ${channel.label}?" to false
    }

    private fun askWhatPrompt(recipient: String, language: VoiceLanguage): Pair<String, Boolean> = when (language) {
        VoiceLanguage.TAMIL -> "$recipient அவர்களுக்கு என்ன செய்தி அனுப்ப வேண்டும்?" to true
        VoiceLanguage.TANGLISH -> "$recipient-ku enna message anuppanum?" to false
        VoiceLanguage.ENGLISH -> "What message should I send to $recipient?" to false
    }

    private fun cancelledResult(language: VoiceLanguage): ChatFlowResult.Cancelled {
        val (reply, useTamil) = when (language) {
            VoiceLanguage.TAMIL -> "சரி, செய்தி ரத்து செய்யப்பட்டது." to true
            VoiceLanguage.TANGLISH -> "Sari, message cancel panniten." to false
            VoiceLanguage.ENGLISH -> "Okay, message cancelled." to false
        }
        return ChatFlowResult.Cancelled(reply, useTamil)
    }

    private fun normalize(input: String): String =
        input.lowercase()
            .replace(Regex("[,.;:!?\"'()\\[\\]{}]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
