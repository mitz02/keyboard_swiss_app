package com.korakey.vendorassistant.ime.prediction

import java.util.Locale
import kotlin.math.abs

data class KoraSpellMatch(
    val word: String,
    val distance: Double,
    val confidence: Double
)

object KoraSpellCorrector {
    private val QWERTY_NEIGHBORS = mapOf(
        'q' to "wa", 'w' to "qeas", 'e' to "wsdr", 'r' to "edft", 't' to "rfgy",
        'y' to "tghu", 'u' to "yhji", 'i' to "ujko", 'o' to "iklp", 'p' to "ol",
        'a' to "qwsz", 's' to "awedxz", 'd' to "serfcx", 'f' to "drtgvc", 'g' to "ftyhbv",
        'h' to "gyujnb", 'j' to "huikmn", 'k' to "jiolm", 'l' to "kop",
        'z' to "asx", 'x' to "zsdc", 'c' to "xdfv", 'v' to "cfgb", 'b' to "vghn",
        'n' to "bhjm", 'm' to "njk"
    )

    private val NEIGHBOR_TABLE: BooleanArray = BooleanArray(26 * 26).also { table ->
        for ((ch, neighbors) in QWERTY_NEIGHBORS) {
            val a = ch - 'a'
            if (a !in 0..25) continue
            for (nb in neighbors) {
                val b = nb - 'a'
                if (b in 0..25) table[a * 26 + b] = true
            }
        }
    }

    private val scratchLocal = object : ThreadLocal<Array<DoubleArray>>() {
        override fun initialValue(): Array<DoubleArray> =
            arrayOf(DoubleArray(0), DoubleArray(0), DoubleArray(0))
    }

    private fun isNeighbor(a: Char, b: Char): Boolean {
        val ai = a - 'a'
        if (ai !in 0..25) return false
        val bi = b - 'a'
        if (bi !in 0..25) return false
        return NEIGHBOR_TABLE[ai * 26 + bi]
    }

    private fun charBit(c: Char): Int {
        val code = c.code
        return if (code in 97..122) 1 shl (code - 97) else 1 shl 26
    }

    private fun distanceLowerBound(
        s: String,
        t: String,
        maskS: Int,
        maskT: Int,
        maxDist: Double
    ): Double {
        val lenDiff = abs(s.length - t.length)
        if (lenDiff > maxDist) return Double.POSITIVE_INFINITY

        val cheapestOp = 0.65
        val maxMissing = maxDist / cheapestOp

        var missingInT = 0
        for (i in s.indices) {
            if (maskT and charBit(s[i]) == 0) {
                missingInT++
                if (missingInT > maxMissing) return Double.POSITIVE_INFINITY
            }
        }
        var missingInS = 0
        for (i in t.indices) {
            if (maskS and charBit(t[i]) == 0) {
                missingInS++
                if (missingInS > maxMissing) return Double.POSITIVE_INFINITY
            }
        }

        val lb = maxOf(lenDiff.toDouble(), cheapestOp * missingInT, cheapestOp * missingInS)
        return if (lb > maxDist) Double.POSITIVE_INFINITY else lb
    }

    fun weightedEditDistance(a: String, b: String): Double {
        val s = a.lowercase(Locale.US)
        val t = b.lowercase(Locale.US)
        val m = s.length
        val n = t.length
        if (m == 0) return n.toDouble()
        if (n == 0) return m.toDouble()

        val cols = n + 1
        val scratch = scratchLocal.get()!!
        if (scratch[0].size < cols) {
            scratch[0] = DoubleArray(cols)
            scratch[1] = DoubleArray(cols)
            scratch[2] = DoubleArray(cols)
        }
        var prev1 = scratch[0]
        var prev2 = scratch[1]
        var cur = scratch[2]

        for (j in 0 until cols) prev1[j] = j.toDouble()
        for (j in 0 until cols) prev2[j] = 0.0

        for (i in 1..m) {
            cur[0] = i.toDouble()
            val cs = s[i - 1]
            val cs2 = if (i > 1) s[i - 2] else cs
            for (j in 1 until cols) {
                val ct = t[j - 1]
                val sub = when {
                    cs == ct -> 0.0
                    isNeighbor(cs, ct) -> 0.65
                    else -> 1.0
                }
                var best = prev1[j] + 1.0
                val ins = cur[j - 1] + 1.0
                if (ins < best) best = ins
                val del = prev1[j - 1] + sub
                if (del < best) best = del
                if (i > 1 && j > 1 && cs == t[j - 2] && cs2 == ct) {
                    val trans = prev2[j - 2] + 0.6
                    if (trans < best) best = trans
                }
                cur[j] = best
            }
            val recycled = prev2
            prev2 = prev1
            prev1 = cur
            cur = recycled
        }
        return prev1[n]
    }

    fun matchCase(source: String, target: String): String {
        if (source.isEmpty()) return target
        if (source.length > 1 && source == source.uppercase(Locale.US)) {
            return target.uppercase(Locale.US)
        }
        if (source[0].isUpperCase()) {
            return target.replaceFirstChar { it.uppercase(Locale.US) }
        }
        return target
    }

    fun findBestCorrection(
        rawWord: String,
        entries: Collection<KoraDictEntry>,
        protectedWords: Set<String>
    ): KoraSpellMatch? = findBestCorrectionCore(rawWord, entries, protectedWords, { it.normalized }, { it.word })

    fun findBestCorrectionFromWords(
        rawWord: String,
        words: Collection<String>,
        protectedWords: Set<String>
    ): KoraSpellMatch? = findBestCorrectionCore(rawWord, words, protectedWords, { it }, { it })

    private inline fun <T> findBestCorrectionCore(
        rawWord: String,
        entries: Collection<T>,
        protectedWords: Set<String>,
        crossinline normalized: (T) -> String,
        crossinline display: (T) -> String
    ): KoraSpellMatch? {
        val lower = rawWord.lowercase(Locale.US).trim()
        if (lower.length < 3) return null
        if (protectedWords.contains(lower)) return null

        val hint = KoraTrieDictionary.COMMON_TYPO_HINTS[lower]
        if (hint != null) {
            return KoraSpellMatch(matchCase(rawWord, hint), 0.6, 0.95)
        }

        var best: KoraSpellMatch? = null
        val maxDist = when {
            lower.length <= 4 -> 1.1
            lower.length <= 7 -> 1.75
            else -> 2.2
        }

        var maskLower = 0
        for (ch in lower) maskLower = maskLower or charBit(ch)

        for (cand in entries) {
            val norm = normalized(cand)
            if (norm == lower) return null
            if (abs(norm.length - lower.length) > 2) continue
            if (lower.length <= 4 && norm[0] != lower[0]) continue

            var maskCand = 0
            for (ch in norm) maskCand = maskCand or charBit(ch)
            if (distanceLowerBound(lower, norm, maskLower, maskCand, maxDist) ==
                Double.POSITIVE_INFINITY
            ) {
                continue
            }

            val dist = weightedEditDistance(lower, norm)
            if (dist <= maxDist) {
                val conf = (1.0 - dist / (maxDist + 0.8)).coerceIn(0.5, 0.95)
                if (best == null || dist < best.distance - 0.1) {
                    best = KoraSpellMatch(matchCase(rawWord, display(cand)), dist, conf)
                }
            }
        }
        return best
    }
}
