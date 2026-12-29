package com.example.core

import kotlin.math.abs

data class WakeDetectionResult(
    val matched: Boolean,
    val matchedPhrase: String = "",
    val trailingCommand: String = "",
    val isStopCommand: Boolean = false,
    val confidence: Float = 0f,
)

/**
 * Lightweight on-device keyword-spotting matcher tuned for Tamil-accented English,
 * varying speaking speeds, configurable sensitivity, and zero cloud audio uploads.
 */
class WakeWordMatcher(
    private val cooldownMs: Long = 2200L,
    @Volatile var sensitivity: Float = 0.6f,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private var lastActivationMs: Long = 0L

    private val coreNameVariants = listOf(
        "supramani",
        "subramani",
        "supramany",
        "subramany",
        "supraman",
        "subraman",
        "subramanian",
        "supramanian",
        "supermani",
        "supermany",
        "supramoni",
        "subramoni",
        "supramanee",
        "subramanee",
        "சுப்ரமணி",
        "சுப்பிரமணி",
        "சுப்ரமனி",
    )

    private val greetingPrefixes = listOf(
        "hey", "hai", "hi", "he", "ey", "hay", "a", "ok", "okay", "ஹே", "ஹாய்", "ஏய்",
    )

    private val stopPhrases = listOf(
        "stop listening",
        "stop supramani",
        "supramani stop",
        "hey supramani stop",
        "go to sleep",
        "sleep now",
        "niruthu",
        "pothum",
        "podhum",
        "thoongu",
        "off pannu",
        "mute yourself",
        "நிறுத்து",
        "போதும்",
        "தூங்கு",
    )

    private val multiWordWakePhrases = listOf(
        "supra mani" to 0.95f,
        "super mani" to 0.94f,
        "supreme mani" to 0.90f,
        "sub bra mani" to 0.92f,
        "sub ram mani" to 0.91f,
        "so bra mani" to 0.89f,
        "super money" to 0.88f,
        "supra money" to 0.90f,
        "subra money" to 0.90f,
        "subra mani" to 0.94f,
        "super many" to 0.87f,
        "supra many" to 0.89f,
        "super monies" to 0.86f,
        "supra monies" to 0.88f,
        "so bra money" to 0.85f,
        "super man i" to 0.84f,
        "super man knee" to 0.84f,
        "hey superman" to 0.83f,
        "sub raman" to 0.82f,
        "superman" to 0.81f,
    )

    private fun requiredConfidence(): Float = when {
        sensitivity < 0.4f -> 0.92f // Strict: minimize false wakes
        sensitivity > 0.78f -> 0.79f // Sensitive: catch soft/fast Tamil-accented speech
        else -> 0.85f // Balanced
    }

    fun evaluate(rawTranscript: String, enforceCooldown: Boolean = true): WakeDetectionResult {
        val cleaned = normalize(rawTranscript)
        if (cleaned.isBlank()) {
            return WakeDetectionResult(matched = false)
        }

        // Stop commands always bypass confidence threshold so users can stop listening immediately.
        for (stop in stopPhrases) {
            if (cleaned.contains(stop)) {
                return WakeDetectionResult(
                    matched = true,
                    matchedPhrase = stop,
                    isStopCommand = true,
                    confidence = 0.96f,
                )
            }
        }

        val threshold = requiredConfidence()
        val tokens = cleaned.split(" ").filter { it.isNotBlank() }

        for ((phrase, baseConf) in multiWordWakePhrases) {
            val idx = cleaned.indexOf(phrase)
            if (idx >= 0) {
                val prefixText = cleaned.substring(0, idx).trim()
                val lastPrefixToken = prefixText.substringAfterLast(" ")
                val hasGreeting = lastPrefixToken in greetingPrefixes
                val conf = if (hasGreeting && !phrase.startsWith("hey ")) {
                    (baseConf + 0.05f).coerceAtMost(0.99f)
                } else {
                    baseConf
                }
                if (conf >= threshold) {
                    val matchedLabel = if (hasGreeting && !phrase.startsWith("hey ")) {
                        "$lastPrefixToken $phrase"
                    } else {
                        phrase
                    }
                    val trailing = extractTrailing(cleaned, idx + phrase.length)
                    return finalizeWake(matchedLabel, trailing, conf, enforceCooldown)
                }
            }
        }

        for (i in tokens.indices) {
            val token = tokens[i]
            val exactOrFuzzy = matchNameToken(token)
            if (exactOrFuzzy > 0f) {
                val hasGreeting = i > 0 && tokens[i - 1] in greetingPrefixes
                val confidence = if (hasGreeting) {
                    (exactOrFuzzy + 0.08f).coerceAtMost(0.99f)
                } else {
                    exactOrFuzzy
                }
                if (confidence >= threshold) {
                    val startIdx = if (hasGreeting) i - 1 else i
                    val matchedPhrase = tokens.subList(startIdx, i + 1).joinToString(" ")
                    val trailingTokens = if (i + 1 < tokens.size) tokens.subList(i + 1, tokens.size) else emptyList()
                    val trailing = stripFillerPrefix(trailingTokens.joinToString(" "))
                    return finalizeWake(matchedPhrase, trailing, confidence, enforceCooldown)
                }
            }
        }

        for (tamilVariant in listOf("சுப்ரமணி", "சுப்பிரமணி", "சுப்ரமனி")) {
            val idx = cleaned.indexOf(tamilVariant)
            if (idx >= 0) {
                val trailing = extractTrailing(cleaned, idx + tamilVariant.length)
                return finalizeWake(tamilVariant, trailing, 0.95f, enforceCooldown)
            }
        }

        return WakeDetectionResult(matched = false)
    }

    fun resetCooldown() {
        lastActivationMs = 0L
    }

    private fun finalizeWake(
        phrase: String,
        trailing: String,
        confidence: Float,
        enforceCooldown: Boolean,
    ): WakeDetectionResult {
        val now = clock()
        if (enforceCooldown && lastActivationMs > 0L && (now - lastActivationMs) < cooldownMs) {
            return WakeDetectionResult(matched = false)
        }
        lastActivationMs = now
        return WakeDetectionResult(
            matched = true,
            matchedPhrase = phrase,
            trailingCommand = trailing,
            isStopCommand = false,
            confidence = confidence,
        )
    }

    private fun matchNameToken(token: String): Float {
        if (token.length < 7) return 0f
        var bestScore = 0f
        for (variant in coreNameVariants) {
            if (token == variant) return 0.94f
            if (abs(token.length - variant.length) <= 2 && variant.isAscii() && token.isAscii()) {
                val dist = levenshtein(token, variant)
                if (dist == 1) bestScore = maxOf(bestScore, 0.89f)
                if (dist == 2 && token.length >= 8) bestScore = maxOf(bestScore, 0.81f)
            }
        }
        return bestScore
    }

    private fun stripFillerPrefix(trailing: String): String {
        val lowered = trailing.trim()
        val fillers = listOf("listen", "wake up", "please", "da", "pa", "bro", "கேளு")
        for (f in fillers) {
            if (lowered.equals(f, ignoreCase = true)) {
                return ""
            }
        }
        return lowered
    }

    private fun extractTrailing(cleaned: String, afterIndex: Int): String {
        if (afterIndex >= cleaned.length) return ""
        return stripFillerPrefix(cleaned.substring(afterIndex).trim())
    }

    private fun normalize(input: String): String =
        input.lowercase()
            .replace(Regex("[,.;:!?\"'()\\[\\]{}]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun String.isAscii(): Boolean = all { it.code < 128 }

    private fun levenshtein(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = minOf(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1,
                    dp[i - 1][j - 1] + cost,
                )
            }
        }
        return dp[a.length][b.length]
    }
}
