package com.example

import com.example.core.WakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordMatcherTest {

    @Test
    fun detectsExactAndRequiredWakePhrases() {
        var now = 1000L
        val matcher = WakeWordMatcher(cooldownMs = 2000L, clock = { now })

        val r1 = matcher.evaluate("Hey Supramani")
        assertTrue(r1.matched)
        assertFalse(r1.isStopCommand)

        now += 3000L
        val r2 = matcher.evaluate("Hey Supramani, listen")
        assertTrue(r2.matched)
        assertEquals("", r2.trailingCommand)

        now += 3000L
        val r3 = matcher.evaluate("Supramani")
        assertTrue(r3.matched)

        now += 3000L
        val r4 = matcher.evaluate("Hey Supramani, enna panra?")
        assertTrue(r4.matched)
        assertEquals("enna panra", r4.trailingCommand)

        now += 3000L
        val r5 = matcher.evaluate("Hey Supramani, wake up")
        assertTrue(r5.matched)
        assertEquals("", r5.trailingCommand)
    }

    @Test
    fun detectsTamilAccentedVariantsAndTrailingCommand() {
        var now = 1000L
        val matcher = WakeWordMatcher(cooldownMs = 1500L, clock = { now })

        val r1 = matcher.evaluate("hey subramani youtube open pannu")
        assertTrue(r1.matched)
        assertEquals("youtube open pannu", r1.trailingCommand)

        now += 3000L
        val r2 = matcher.evaluate("super money open chrome")
        assertTrue(r2.matched)
        assertEquals("open chrome", r2.trailingCommand)

        now += 3000L
        val r3 = matcher.evaluate("சுப்ரமணி வணக்கம்")
        assertTrue(r3.matched)
    }

    @Test
    fun enforcesCooldownToPreventDoubleActivation() {
        var now = 5000L
        val matcher = WakeWordMatcher(cooldownMs = 2200L, clock = { now })

        assertTrue(matcher.evaluate("Hey Supramani").matched)
        now += 800L
        assertFalse(matcher.evaluate("Hey Supramani").matched)
        now += 2000L
        assertTrue(matcher.evaluate("Hey Supramani").matched)
    }

    @Test
    fun detectsStopCommandsInEnglishAndTanglish() {
        val matcher = WakeWordMatcher()
        assertTrue(matcher.evaluate("stop listening").isStopCommand)
        assertTrue(matcher.evaluate("supramani niruthu").isStopCommand)
        assertTrue(matcher.evaluate("pothum").isStopCommand)
        assertTrue(matcher.evaluate("நிறுத்து").isStopCommand)
    }

    @Test
    fun avoidsFalsePositivesOnUnrelatedSpeech() {
        val matcher = WakeWordMatcher()
        assertFalse(matcher.evaluate("what is the weather today").matched)
        assertFalse(matcher.evaluate("play some tamil songs").matched)
        assertFalse(matcher.evaluate("open calculator please").matched)
    }
}
