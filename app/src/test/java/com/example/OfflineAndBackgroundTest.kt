package com.example

import com.example.core.CommandCategory
import com.example.core.DeviceAction
import com.example.core.OfflineCommandParser
import com.example.core.WakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineAndBackgroundTest {

    @Test
    fun offlineParserLaunchesCommonAppsInTanglishAndEnglish() {
        val yt = OfflineCommandParser.parse("YouTube open pannu")
        assertNotNull(yt)
        assertTrue(yt!!.action is DeviceAction.OpenApp)
        assertEquals("YouTube", (yt.action as DeviceAction.OpenApp).appName)

        val chrome = OfflineCommandParser.parse("open chrome")
        assertNotNull(chrome)
        assertEquals("Chrome", (chrome!!.action as DeviceAction.OpenApp).appName)
    }

    @Test
    fun offlineParserHandlesSystemNavigationBatteryAndAlarm() {
        assertEquals(DeviceAction.OpenWifiSettings, OfflineCommandParser.parse("wifi settings open pannu")?.action)
        assertEquals(DeviceAction.CheckBattery, OfflineCommandParser.parse("battery evlo irukku?")?.action)
        assertEquals(DeviceAction.NavigateBack, OfflineCommandParser.parse("go back")?.action)
        assertEquals(DeviceAction.NavigateHome, OfflineCommandParser.parse("home screen")?.action)

        val alarm = OfflineCommandParser.parse("set alarm 6:30 am")
        assertTrue(alarm?.action is DeviceAction.SetAlarm)
        assertEquals(6, (alarm?.action as DeviceAction.SetAlarm).hour)
        assertEquals(30, alarm.action.minute)
    }

    @Test
    fun offlineParserRequiresConfirmationForCallingAndLockScreen() {
        val call = OfflineCommandParser.parse("Amma-ku call pannu")
        assertNotNull(call)
        assertEquals(CommandCategory.CALLING, call!!.category)
        assertTrue(call.requiresConfirmation)
        assertTrue(call.action is DeviceAction.FindAndCall)

        val lock = OfflineCommandParser.parse("lock screen")
        assertNotNull(lock)
        assertTrue(lock!!.requiresConfirmation)
        assertEquals(DeviceAction.LockScreen, lock.action)
    }

    @Test
    fun offlineParserDefersGeneralChatToGemini() {
        assertNull(OfflineCommandParser.parse("Explain quantum computing in simple Tamil"))
        assertNull(OfflineCommandParser.parse("Give me dinner ideas for tonight"))
    }

    @Test
    fun wakeWordMatcherRespectsSensitivityLevels() {
        val strictMatcher = WakeWordMatcher(sensitivity = 0.25f, cooldownMs = 0L)
        val sensitiveMatcher = WakeWordMatcher(sensitivity = 0.9f, cooldownMs = 0L)

        // Exact phrase works in both modes
        assertTrue(strictMatcher.evaluate("Hey Supramani").matched)
        assertTrue(sensitiveMatcher.evaluate("Hey Supramani").matched)

        // Softer multi-word drift "super money" rejected in strict mode, accepted in sensitive mode
        assertFalse(strictMatcher.evaluate("super money").matched)
        assertTrue(sensitiveMatcher.evaluate("super money").matched)
    }
}
