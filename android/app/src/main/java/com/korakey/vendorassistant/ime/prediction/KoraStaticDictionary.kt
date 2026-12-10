package com.korakey.vendorassistant.ime.prediction

import android.content.Context
import java.util.Locale

/**
 * Large static English word list loaded from assets/prediction/en_words.txt
 * (format: "word<TAB>weight", frequency-ordered highest first).
 *
 * Backed by a single alphabetically-sorted array instead of a trie so that
 * several hundred thousand words stay memory-cheap. Prefix lookups binary
 * search the range, then keep the top-[limit] by weight.
 */
class KoraStaticDictionary private constructor(
    private val words: Array<String>,
    private val weights: IntArray,
    private val byLen: Array<IntArray>
) {
    fun size(): Int = words.size

    fun has(word: String): Boolean = indexOf(word) >= 0

    private fun indexOf(word: String): Int {
        var lo = 0
        var hi = words.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val c = words[mid].compareTo(word)
            when {
                c < 0 -> lo = mid + 1
                c > 0 -> hi = mid - 1
                else -> return mid
            }
        }
        return -1
    }

    /** Lower-bound index of the first word >= [prefix]. */
    private fun lowerBound(prefix: String): Int {
        var lo = 0
        var hi = words.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (words[mid] < prefix) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /**
     * Top [limit] dictionary entries whose normalized form starts with
     * [prefix], ranked by static weight (most common English first).
     */
    fun prefixMatches(prefix: String, limit: Int = 12): List<KoraDictEntry> {
        if (prefix.isEmpty()) return emptyList()
        var i = lowerBound(prefix)
        // Small selection: keep the best `limit` by weight while scanning the
        // whole prefix range (ranges are small for real typed prefixes).
        val best = ArrayList<KoraDictEntry>(limit + 1)
        var minWeight = Int.MIN_VALUE
        while (i < words.size && words[i].startsWith(prefix)) {
            val w = weights[i]
            if (best.size < limit) {
                best.add(KoraDictEntry(words[i], words[i], w))
                if (best.size == limit) {
                    best.sortByDescending { it.baseWeight }
                    minWeight = best.last().baseWeight
                }
            } else if (w > minWeight) {
                best[best.size - 1] = KoraDictEntry(words[i], words[i], w)
                best.sortByDescending { it.baseWeight }
                minWeight = best.last().baseWeight
            }
            i++
        }
        return best
    }

    /** Static words whose length is within ±[delta] of [length] (spell scan pool). */
    private val poolCache = arrayOfNulls<List<String>>(MAX_LEN + 1)

    fun spellCandidates(length: Int, delta: Int = 2): List<String> {
        val key = length.coerceIn(0, MAX_LEN)
        if (delta == 2) poolCache[key]?.let { return it }
        val lo = (length - delta).coerceAtLeast(0)
        val hi = (length + delta).coerceAtMost(byLen.size - 1)
        if (lo > hi) return emptyList()
        var count = 0
        for (l in lo..hi) count += byLen[l].size
        val out = ArrayList<String>(count)
        for (l in lo..hi) {
            val bucket = byLen[l]
            for (idx in bucket) out.add(words[idx])
        }
        if (delta == 2) poolCache[key] = out
        return out
    }

    companion object {
        private const val ASSET_PATH = "prediction/en_words.txt"
        private const val MAX_LEN = 15
        private val WORD_RE = Regex("^[a-z]{1,$MAX_LEN}$")

        /** Loads synchronously — call from a background thread. */
        fun load(context: Context): KoraStaticDictionary? {
            return try {
                val raw = ArrayList<String>(380_000)
                val rawWeights = ArrayList<Int>(380_000)
                context.assets.open(ASSET_PATH).bufferedReader().use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        if (line.isNotEmpty()) {
                            val tab = line.indexOf('\t')
                            if (tab > 0) {
                                val word = line.substring(0, tab)
                                if (WORD_RE.matches(word)) {
                                    raw.add(word)
                                    rawWeights.add(line.substring(tab + 1).toIntOrNull() ?: 48)
                                }
                            }
                        }
                        line = reader.readLine()
                    }
                }
                if (raw.isEmpty()) return null

                // Sort alphabetically while keeping weights aligned.
                val order = raw.indices.sortedBy { raw[it] }.toIntArray()
                val sortedWords = Array(raw.size) { raw[order[it]] }
                val sortedWeights = IntArray(raw.size) { rawWeights[order[it]] }

                // Length buckets for the spell-corrector pool.
                val counts = IntArray(MAX_LEN + 1)
                for (w in sortedWords) counts[w.length]++
                val byLen = Array(MAX_LEN + 1) { IntArray(counts[it]) }
                val fill = IntArray(MAX_LEN + 1)
                for (i in sortedWords.indices) {
                    val len = sortedWords[i].length
                    byLen[len][fill[len]++] = i
                }
                KoraStaticDictionary(sortedWords, sortedWeights, byLen)
            } catch (e: Exception) {
                null
            }
        }

        fun localeLowerCase(s: String): String = s.lowercase(Locale.US)
    }
}
