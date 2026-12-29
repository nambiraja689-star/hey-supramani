package com.example

import com.example.core.DeviceAction
import com.example.core.OfflineCommandParser
import com.example.core.WakeWordMatcher
import com.example.voice.VoskWakeEngine
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoskAndTamilCommandsTest {

    @Test
    fun offlineParserMatchesTamilAndEnglishAppNamesWithAndWithoutVerbs() {
        val cases = listOf(
            "கேமரா" to "Camera",
            "கேமரா திற" to "Camera",
            "கேமராவை திற" to "Camera",
            "camera" to "Camera",
            "open camera" to "Camera",
            "யூடியூப்" to "YouTube",
            "யூடியூப் திற" to "YouTube",
            "வாட்ஸ்அப்" to "WhatsApp",
            "குரோம் ஓபன்" to "Chrome",
            "அமைப்புகள்" to "Settings",
            "கால்குலேட்டர்" to "Calculator",
            "கடிகாரம்" to "Clock",
            "பிளே ஸ்டோர்" to "Play Store",
        )
        for ((input, expectedApp) in cases) {
            val decision = OfflineCommandParser.parse(input)
            assertTrue("Expected OpenApp for '$input'", decision?.action is DeviceAction.OpenApp)
            assertEquals("Wrong app for '$input'", expectedApp, (decision!!.action as DeviceAction.OpenApp).appName)
        }
        assertEquals("Camera", OfflineCommandParser.canonicalAppName("கேமரா"))
        assertEquals("WhatsApp", OfflineCommandParser.canonicalAppName("வாட்ஸ்அப்"))
    }

    @Test
    fun offlineParserDoesNotOpenAppsForCasualQuestions() {
        assertNull(OfflineCommandParser.parse("is camera good on this phone"))
        assertNull(OfflineCommandParser.parse("how does youtube work"))
    }

    @Test
    fun wakeMatcherHandlesVoskPhoneticCompoundsAndSensitivitySlider() {
        val strict = WakeWordMatcher(sensitivity = 0.25f, cooldownMs = 0L)
        val balanced = WakeWordMatcher(sensitivity = 0.6f, cooldownMs = 0L)
        val sensitive = WakeWordMatcher(sensitivity = 0.9f, cooldownMs = 0L)

        assertTrue(strict.evaluate("hey supra mani").matched)
        assertTrue(strict.evaluate("supra mani").matched)
        assertTrue(strict.evaluate("subramanian").matched)
        assertTrue(strict.evaluate("hey super money").matched)

        // Bare "super money" rejected in Strict mode, accepted in Balanced & Sensitive
        assertFalse(strict.evaluate("super money").matched)
        assertTrue(balanced.evaluate("super money").matched)
        assertTrue(sensitive.evaluate("super money").matched)

        // Soft drift "sub raman" accepted only in Sensitive mode
        assertFalse(balanced.evaluate("sub raman").matched)
        assertTrue(sensitive.evaluate("sub raman").matched)
    }

    @Test
    fun voskHelpersParseJsonComputeRmsAndHaveValidGrammar() {
        assertEquals("hey supra mani", VoskWakeEngine.parseVoskText("""{"text": "hey supra mani"}""", "text"))
        assertEquals("supra", VoskWakeEngine.parseVoskText("""{"partial": "supra"}""", "partial"))
        assertEquals("", VoskWakeEngine.parseVoskText("invalid-json", "text"))

        assertEquals(0f, VoskWakeEngine.computeNormalizedRms(ShortArray(256), 256), 1e-4f)
        val sine = ShortArray(256) { i -> (sin(2.0 * PI * 440.0 * i / 16000.0) * 16000).toInt().toShort() }
        assertTrue(VoskWakeEngine.computeNormalizedRms(sine, sine.size) > 0.5f)

        val grammar = JSONArray(VoskWakeEngine.WAKE_GRAMMAR_JSON)
        val items = (0 until grammar.length()).map { grammar.getString(it) }
        assertTrue(items.contains("[unk]"))
        assertTrue(items.contains("hey supra mani"))
        assertTrue(items.contains("supra mani"))
        assertTrue(items.contains("subramanian"))
    }
}
