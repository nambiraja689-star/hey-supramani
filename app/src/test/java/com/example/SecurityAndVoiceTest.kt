package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.device.SensitiveScreenGuard
import com.example.security.SpeakerProfileManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndVoiceTest {

    @Test
    fun sensitiveScreenGuardBlocksBankingPaymentAuthAndSystemPackages() {
        val blocked = listOf(
            "com.phonepe.app",
            "com.google.android.apps.nbu.paisa.user",
            "net.one97.paytm",
            "com.sbi.lotusintouch",
            "com.google.android.apps.authenticator2",
            "com.android.systemui",
            "com.example.mybank",
            "in.some.upi.client",
            "org.demo.passwordvault",
        )
        for (pkg in blocked) {
            assertTrue("Expected $pkg to be blocked", SensitiveScreenGuard.isBlockedPackage(pkg))
        }

        val allowed = listOf(
            "com.google.android.youtube",
            "com.android.chrome",
            "com.aistudio.heysupramani.kqvrmt",
            "com.whatsapp",
            "",
        )
        for (pkg in allowed) {
            assertFalse("Expected '$pkg' to be allowed", SensitiveScreenGuard.isBlockedPackage(pkg))
        }
    }

    @Test
    fun speakerFeaturesRejectSilenceAndMatchSimilarHarmonics() {
        val sampleRate = SpeakerProfileManager.SAMPLE_RATE
        val silence = ShortArray(sampleRate)
        assertNull(SpeakerProfileManager.computeFeatures(silence, sampleRate))
        assertNull(SpeakerProfileManager.computeFeatures(ShortArray(100), sampleRate))

        val voiceA1 = synthesizeHarmonic(sampleRate, baseHz = 140.0, amp = 0.35, durationMs = 600)
        val voiceA2 = synthesizeHarmonic(sampleRate, baseHz = 142.0, amp = 0.30, durationMs = 600)
        val voiceB = synthesizeHarmonic(sampleRate, baseHz = 310.0, amp = 0.35, durationMs = 600)

        val featA1 = SpeakerProfileManager.computeFeatures(voiceA1, sampleRate)
        val featA2 = SpeakerProfileManager.computeFeatures(voiceA2, sampleRate)
        val featB = SpeakerProfileManager.computeFeatures(voiceB, sampleRate)

        assertNotNull(featA1)
        assertNotNull(featA2)
        assertNotNull(featB)
        assertEquals(SpeakerProfileManager.FEATURE_DIM, featA1!!.size)

        val norm = sqrt(featA1.sumOf { (it * it).toDouble() })
        assertEquals(1.0, norm, 1e-3)

        val selfScore = SpeakerProfileManager.cosineSimilarity(featA1, featA1)
        val nearScore = SpeakerProfileManager.cosineSimilarity(featA1, featA2!!)
        val diffScore = SpeakerProfileManager.cosineSimilarity(featA1, featB!!)

        assertEquals(1.0f, selfScore, 1e-3f)
        assertTrue("Expected near harmonic score > 0.90, got $nearScore", nearScore > 0.90f)
        assertTrue("Expected similar voice ($nearScore) > different voice ($diffScore)", nearScore > diffScore)
    }

    @Test
    fun fallbackPinHashingAndVerificationWorkAndRejectInvalidLengths() {
        val salt = ByteArray(16) { (it + 1).toByte() }
        val hash = SpeakerProfileManager.hashPin("4829", salt)
        assertTrue(SpeakerProfileManager.verifyPinHash("4829", salt, hash))
        assertFalse(SpeakerProfileManager.verifyPinHash("4820", salt, hash))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = SpeakerProfileManager(context)
        assertFalse(manager.setFallbackPin("12"))
        assertFalse(manager.setFallbackPin("1234567"))
        assertFalse(manager.setFallbackPin("abcd"))

        assertTrue(manager.setFallbackPin("2580"))
        assertTrue(manager.hasPin())
        assertTrue(manager.verifyFallbackPin("2580"))
        assertFalse(manager.verifyFallbackPin("9999"))
    }

    @Test
    fun enrollmentPersistsMatchesAndClearsCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = SpeakerProfileManager(context)
        manager.clearProfile()
        assertFalse(manager.isVoiceEnrolled())

        val sampleRate = SpeakerProfileManager.SAMPLE_RATE
        val s1 = SpeakerProfileManager.computeFeatures(synthesizeHarmonic(sampleRate, 150.0, 0.35, 500), sampleRate)!!
        val s2 = SpeakerProfileManager.computeFeatures(synthesizeHarmonic(sampleRate, 152.0, 0.35, 500), sampleRate)!!
        assertTrue(manager.saveEnrolledSamples(listOf(s1, s2)))
        assertTrue(manager.isVoiceEnrolled())
        assertEquals(2, manager.getState().sampleCount)

        val (matched, score) = manager.verifyVector(s1)
        assertTrue("Expected enrolled sample to match (score=$score)", matched)
        assertTrue(score >= SpeakerProfileManager.MATCH_THRESHOLD)

        manager.clearProfile()
        assertFalse(manager.isVoiceEnrolled())
        assertEquals(0, manager.getState().sampleCount)
    }

    private fun synthesizeHarmonic(
        sampleRate: Int,
        baseHz: Double,
        amp: Double,
        durationMs: Int,
    ): ShortArray {
        val count = (sampleRate * durationMs) / 1000
        return ShortArray(count) { i ->
            val t = i.toDouble() / sampleRate
            val wave = 0.55 * sin(2.0 * PI * baseHz * t) +
                0.30 * sin(2.0 * PI * baseHz * 2.0 * t) +
                0.15 * sin(2.0 * PI * baseHz * 4.0 * t)
            (wave * amp * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }
}
