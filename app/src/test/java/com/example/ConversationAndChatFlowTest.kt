package com.example

import com.example.core.ChatComposeFlow
import com.example.core.ChatFlowResult
import com.example.core.ChatFlowState
import com.example.core.DeviceAction
import com.example.core.MessageChannel
import com.example.core.OfflineCommandParser
import com.example.core.VoiceLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationAndChatFlowTest {

    @Test
    fun multiTurnChatFlow_asksWhoThenWhatThenReadsBackAndSendsOnlyOnYes() {
        val step1 = ChatComposeFlow.handleUtterance(
            currentState = ChatFlowState.Idle,
            rawUtterance = "send a message",
            language = VoiceLanguage.ENGLISH,
        )
        assertTrue(step1 is ChatFlowResult.Prompt)
        val state1 = (step1 as ChatFlowResult.Prompt).newState
        assertTrue(state1 is ChatFlowState.AwaitingRecipient)
        assertTrue(step1.spokenReply.contains("Who", ignoreCase = true))

        val step2 = ChatComposeFlow.handleUtterance(
            currentState = state1,
            rawUtterance = "Ravi",
            language = VoiceLanguage.ENGLISH,
        )
        assertTrue(step2 is ChatFlowResult.Prompt)
        val state2 = (step2 as ChatFlowResult.Prompt).newState
        assertTrue(state2 is ChatFlowState.AwaitingMessage)
        assertEquals("Ravi", (state2 as ChatFlowState.AwaitingMessage).recipient)
        assertTrue(step2.spokenReply.contains("What message", ignoreCase = true))

        val step3 = ChatComposeFlow.handleUtterance(
            currentState = state2,
            rawUtterance = "On my way home",
            language = VoiceLanguage.ENGLISH,
            contactLookup = { "Ravi Kumar" to "+919876543210" },
        )
        assertTrue(step3 is ChatFlowResult.Prompt)
        val state3 = (step3 as ChatFlowResult.Prompt).newState
        assertTrue(state3 is ChatFlowState.AwaitingConfirmation)
        assertTrue(step3.spokenReply.contains("Ravi Kumar"))
        assertTrue(step3.spokenReply.contains("On my way home"))
        assertTrue(step3.spokenReply.contains("yes", ignoreCase = true))

        // Unclear reply must NOT send — repeats read-back.
        val ambiguous = ChatComposeFlow.handleUtterance(
            currentState = state3,
            rawUtterance = "maybe later",
            language = VoiceLanguage.ENGLISH,
        )
        assertTrue(ambiguous is ChatFlowResult.Prompt)
        assertTrue((ambiguous as ChatFlowResult.Prompt).newState is ChatFlowState.AwaitingConfirmation)

        // Explicit "yes" sends.
        val confirmed = ChatComposeFlow.handleUtterance(
            currentState = state3,
            rawUtterance = "yes",
            language = VoiceLanguage.ENGLISH,
        )
        assertTrue(confirmed is ChatFlowResult.ExecuteSend)
        val action = (confirmed as ChatFlowResult.ExecuteSend).action
        assertTrue(action is DeviceAction.ComposeWhatsApp)
        val wa = action as DeviceAction.ComposeWhatsApp
        assertEquals("Ravi Kumar", wa.resolvedName)
        assertEquals("+919876543210", wa.resolvedNumber)
        assertEquals("On my way home", wa.messageBody)
    }

    @Test
    fun chatFlow_cancelsOnNoAndTamilVendaam_neverSends() {
        val state = ChatFlowState.AwaitingConfirmation(
            channel = MessageChannel.SMS,
            recipient = "Amma",
            resolvedName = "Amma",
            resolvedNumber = "+919000000001",
            message = "Dinner ready",
        )
        val enCancel = ChatComposeFlow.handleUtterance(state, "no", VoiceLanguage.ENGLISH)
        assertTrue(enCancel is ChatFlowResult.Cancelled)

        val taCancel = ChatComposeFlow.handleUtterance(state, "வேண்டாம்", VoiceLanguage.TAMIL)
        assertTrue(taCancel is ChatFlowResult.Cancelled)

        val guardNotSend = ChatComposeFlow.handleUtterance(state, "do not send", VoiceLanguage.ENGLISH)
        assertTrue(guardNotSend is ChatFlowResult.Cancelled)
    }

    @Test
    fun chatFlow_tamilConfirmationAndInlineWhatsAppParsing() {
        val prompt = ChatComposeFlow.handleUtterance(
            currentState = ChatFlowState.Idle,
            rawUtterance = "whatsapp Ravi saying reaching in 10 minutes",
            language = VoiceLanguage.TAMIL,
            contactLookup = { "Ravi" to "+919888877777" },
        )
        assertTrue(prompt is ChatFlowResult.Prompt)
        val confirmState = (prompt as ChatFlowResult.Prompt).newState
        assertTrue(confirmState is ChatFlowState.AwaitingConfirmation)
        assertTrue(prompt.useTamil)
        assertTrue(prompt.spokenReply.contains("ஆம்"))

        val sendResult = ChatComposeFlow.handleUtterance(confirmState, "ஆம்", VoiceLanguage.TAMIL)
        assertTrue(sendResult is ChatFlowResult.ExecuteSend)
        assertTrue((sendResult as ChatFlowResult.ExecuteSend).action is DeviceAction.ComposeWhatsApp)
    }

    @Test
    fun chatFlow_doesNotHijackOpenWhatsappAppCommand() {
        val res = ChatComposeFlow.handleUtterance(
            currentState = ChatFlowState.Idle,
            rawUtterance = "open whatsapp",
            language = VoiceLanguage.ENGLISH,
        )
        assertTrue(res is ChatFlowResult.NotHandled)

        val bareRes = ChatComposeFlow.handleUtterance(
            currentState = ChatFlowState.Idle,
            rawUtterance = "வாட்ஸ்அப்",
            language = VoiceLanguage.TAMIL,
        )
        assertTrue(bareRes is ChatFlowResult.NotHandled)
    }

    @Test
    fun conversationExit_matchesOffAndTamilStopWithoutBreakingSoundOff() {
        assertTrue(ChatComposeFlow.isConversationExit("off"))
        assertTrue(ChatComposeFlow.isConversationExit("turn off"))
        assertTrue(ChatComposeFlow.isConversationExit("நிறுத்து"))
        assertFalse(ChatComposeFlow.isConversationExit("sound off"))
        assertFalse(ChatComposeFlow.isConversationExit("wifi off"))

        val offDecision = OfflineCommandParser.parse("off")
        assertTrue(offDecision?.action is DeviceAction.StopListening)

        val tamilOff = OfflineCommandParser.parse("நிறுத்து")
        assertTrue(tamilOff?.action is DeviceAction.StopListening)

        val muteDecision = OfflineCommandParser.parse("sound off")
        assertEquals(DeviceAction.SetVolume("mute"), muteDecision?.action)
    }
}
