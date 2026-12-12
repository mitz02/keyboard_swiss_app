package com.korakey.vendorassistant.ime.prediction

import android.content.Context
import com.korakey.vendorassistant.ime.KoraProduct
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

data class KoraPredictionCandidate(
    val text: String,
    val isAutocorrect: Boolean = false,
    val isPersonal: Boolean = false,
    val score: Double = 0.0,
    val originalWord: String? = null
)

data class KoraPredictionResult(
    val suggestions: List<KoraPredictionCandidate>,
    val autocorrect: KoraPredictionCandidate?,
    val sentenceCompletion: String?,
    val unknownWordToAdd: String?,
    val detectedContext: String
)

class KoraPredictionEngine(context: Context) {
    private val db = KoraLearningDbHelper(context.applicationContext)
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val trie = KoraTrieDictionary()

    /** Large asset-backed word list; loads on the IO thread after startup. */
    @Volatile
    private var staticDict: KoraStaticDictionary? = null

    private val learnedWords = HashMap<String, LearnedWordEntity>()
    private val ngrams = HashMap<String, MutableList<NgramEntity>>()
    private val protectedWords = HashSet<String>()
    private var products: List<KoraProduct> = emptyList()
    var learningEnabled: Boolean = true

    init {
        for (e in KoraTrieDictionary.CORE_ENTRIES) {
            if (e.isProtected) protectedWords.add(e.normalized)
        }
        ioExecutor.execute {
            val sd = KoraStaticDictionary.load(context.applicationContext)
            if (sd != null) staticDict = sd
        }
        ioExecutor.execute {
            val loadedWords = db.loadAllWords()
            val loadedNgrams = db.loadAllNgrams()
            synchronized(this) {
                learnedWords.putAll(loadedWords)
                ngrams.putAll(loadedNgrams)
                for (lw in loadedWords.values) {
                    if (lw.source == "user") protectedWords.add(lw.normalized)
                    if (!trie.has(lw.normalized)) {
                        trie.insert(
                            KoraDictEntry(
                                word = lw.preferredCase.ifBlank { lw.word },
                                normalized = lw.normalized,
                                baseWeight = min(98, 72 + lw.frequency * 2),
                                context = lw.contextTag,
                                isProtected = lw.source == "user"
                            )
                        )
                    }
                }
            }
        }
    }

    @Synchronized
    fun syncPersonalAndProducts(personalDict: List<String>, catalogue: List<KoraProduct>) {
        products = catalogue
        for (w in personalDict) {
            val cleaned = w.trim()
            if (cleaned.isEmpty()) continue
            val norm = cleaned.lowercase(Locale.US)
            protectedWords.add(norm)
            if (!trie.has(norm)) {
                trie.insert(
                    KoraDictEntry(
                        word = cleaned,
                        normalized = norm,
                        baseWeight = 92,
                        isProtected = true
                    )
                )
            }
        }
        for (p in catalogue) {
            for (tok in p.name.split(WHITESPACE_RE)) {
                if (tok.length < 2) continue
                val norm = tok.lowercase(Locale.US)
                protectedWords.add(norm)
                if (!trie.has(norm)) {
                    trie.insert(
                        KoraDictEntry(
                            word = tok,
                            normalized = norm,
                            baseWeight = 84,
                            context = "business_sales",
                            isProtected = true
                        )
                    )
                }
            }
        }
    }

    fun inferContext(text: String): String {
        // Context keywords show up near the cursor — only scan the tail so the
        // cost stays flat as the message grows.
        val source = if (text.length > 240) {
            text.substring(text.length - 240).replaceFirst(LEADING_PARTIAL_WORD_RE, "")
        } else {
            text
        }
        val lower = source.lowercase(Locale.US)
        return when {
            PAYMENT_RE.containsMatchIn(lower) -> "payment"
            DELIVERY_RE.containsMatchIn(lower) -> "delivery"
            SALES_RE.containsMatchIn(lower) -> "business_sales"
            SUPPORT_RE.containsMatchIn(lower) -> "support"
            GREETING_RE.containsMatchIn(lower) -> "greeting"
            else -> "general"
        }
    }

    @Synchronized
    fun learnConfirmedWord(rawWord: String, prevTokens: List<String>, fullText: String, isSensitive: Boolean) {
        if (isSensitive || !learningEnabled) return
        val cleaned = rawWord.trim { it in ".,!?;:\"'()" }
        if (cleaned.length < 2 || cleaned.all { it.isDigit() }) return

        val norm = cleaned.lowercase(Locale.US)
        val now = System.currentTimeMillis()
        val ctx = inferContext(fullText)
        val prev = learnedWords[norm]

        val updated = LearnedWordEntity(
            word = cleaned,
            normalized = norm,
            frequency = (prev?.frequency ?: 0) + 1,
            lastUsedMs = now,
            source = prev?.source ?: "auto",
            preferredCase = cleaned,
            contextTag = ctx,
            rejectedCount = max(0, (prev?.rejectedCount ?: 0) - 1)
        )
        learnedWords[norm] = updated
        if (!trie.has(norm)) {
            trie.insert(KoraDictEntry(cleaned, norm, 74, context = ctx))
        }
        ioExecutor.execute { db.upsertWord(updated) }

        if (prevTokens.isNotEmpty()) {
            upsertNgram(prevTokens.last().lowercase(Locale.US), cleaned, now)
        }
        if (prevTokens.size >= 2) {
            val trigramKey = "${prevTokens[prevTokens.size - 2].lowercase(Locale.US)} ${prevTokens.last().lowercase(Locale.US)}"
            upsertNgram(trigramKey, cleaned, now)
        }
    }

    private fun upsertNgram(contextKey: String, nextWord: String, nowMs: Long) {
        val list = ngrams.getOrPut(contextKey) { ArrayList() }
        val idx = list.indexOfFirst { it.nextWord.equals(nextWord, ignoreCase = true) }
        val updated = if (idx >= 0) {
            val old = list[idx]
            old.copy(nextWord = nextWord, frequency = old.frequency + 1, lastUsedMs = nowMs).also { list[idx] = it }
        } else {
            NgramEntity(contextKey, nextWord, 1, nowMs, 0).also { list.add(it) }
        }
        ioExecutor.execute { db.upsertNgram(updated) }
    }

    @Synchronized
    fun addUserWord(word: String) {
        val cleaned = word.trim()
        if (cleaned.isEmpty()) return
        val norm = cleaned.lowercase(Locale.US)
        protectedWords.add(norm)
        val prev = learnedWords[norm]
        val entity = LearnedWordEntity(
            word = cleaned,
            normalized = norm,
            frequency = (prev?.frequency ?: 0) + 3,
            lastUsedMs = System.currentTimeMillis(),
            source = "user",
            preferredCase = cleaned,
            contextTag = prev?.contextTag ?: "general",
            rejectedCount = 0
        )
        learnedWords[norm] = entity
        trie.insert(KoraDictEntry(cleaned, norm, 92, isProtected = true))
        ioExecutor.execute { db.upsertWord(entity) }
    }

    @Synchronized
    fun recordCorrectionUndo(originalWord: String) {
        if (!learningEnabled) return
        addUserWord(originalWord)
    }

    @Synchronized
    fun clearLearningData() {
        learnedWords.clear()
        ngrams.clear()
        ioExecutor.execute { db.clearAll() }
    }

    /**
     * Cheap dictionary membership test. The space-key path uses this to skip
     * [predict] entirely when no autocorrection could possibly apply, keeping
     * space commits instant.
     */
    @Synchronized
    fun isKnownWord(word: String): Boolean {
        val lower = word.lowercase(Locale.US)
        return trie.has(lower) || staticDict?.has(lower) == true || learnedWords.containsKey(lower)
    }

    @Synchronized
    fun predict(
        textBeforeCursor: String,
        isSensitiveField: Boolean,
        autocorrectEnabled: Boolean = true,
        sentenceCompletionEnabled: Boolean = true
    ): KoraPredictionResult {
        if (isSensitiveField) {
            return KoraPredictionResult(emptyList(), null, null, null, "general")
        }

        val ctx = inferContext(textBeforeCursor)
        val endsWithSpace = textBeforeCursor.isEmpty() || textBeforeCursor.last().isWhitespace()
        val tokens = textBeforeCursor.trim().split(WHITESPACE_RE).filter { it.isNotEmpty() }

        if (!endsWithSpace && tokens.isNotEmpty()) {
            val currentWord = tokens.last()
            val prevTokens = tokens.dropLast(1)
            val candidates = predictCurrentWord(currentWord, prevTokens, ctx).toMutableList()

            var autocorrect: KoraPredictionCandidate? = null
            if (autocorrectEnabled && currentWord.length >= 3) {
                // `spellCandidates` is a cached, length-bounded view; words that
                // are already in the dictionary short-circuit before any scan.
                val lowerWord = currentWord.lowercase(Locale.US)
                val sd = staticDict
                val spell = if (trie.has(lowerWord) || sd?.has(lowerWord) == true) {
                    null
                } else {
                    val fromTrie = KoraSpellCorrector.findBestCorrection(
                        currentWord,
                        trie.spellCandidates(lowerWord.length),
                        protectedWords
                    )
                    val fromStatic = sd?.let {
                        KoraSpellCorrector.findBestCorrectionFromWords(
                            currentWord,
                            it.spellCandidates(lowerWord.length),
                            protectedWords
                        )
                    }
                    when {
                        fromTrie == null -> fromStatic
                        fromStatic == null -> fromTrie
                        fromStatic.distance < fromTrie.distance - 0.05 -> fromStatic
                        else -> fromTrie
                    }
                }
                if (spell != null && !spell.word.equals(currentWord, ignoreCase = true)) {
                    autocorrect = KoraPredictionCandidate(
                        text = spell.word,
                        isAutocorrect = true,
                        score = 90.0 * spell.confidence,
                        originalWord = currentWord
                    )
                    if (candidates.none { it.text.equals(autocorrect.text, ignoreCase = true) }) {
                        candidates.add(0, autocorrect)
                    }
                }
            }

            val unknown = if (currentWord.length >= 3 &&
                currentWord.all { it.isLetter() || it == '\'' || it == '-' } &&
                !trie.has(currentWord) &&
                !learnedWords.containsKey(currentWord.lowercase(Locale.US)) &&
                staticDict?.has(currentWord.lowercase(Locale.US)) != true
            ) currentWord else null

            return KoraPredictionResult(
                suggestions = candidates.take(3),
                autocorrect = autocorrect,
                sentenceCompletion = null,
                unknownWordToAdd = unknown,
                detectedContext = ctx
            )
        }

        val nextList = predictNextWord(tokens, ctx)
        var sentence: String? = null
        if (sentenceCompletionEnabled && tokens.size >= 2) {
            val last3 = tokens.takeLast(3).joinToString(" ").lowercase(Locale.US)
            val last2 = tokens.takeLast(2).joinToString(" ").lowercase(Locale.US)
            sentence = KoraTrieDictionary.SENTENCE_COMPLETIONS[last3]?.firstOrNull()
                ?: KoraTrieDictionary.SENTENCE_COMPLETIONS[last2]?.firstOrNull()
        }

        return KoraPredictionResult(
            suggestions = nextList.take(3),
            autocorrect = null,
            sentenceCompletion = sentence,
            unknownWordToAdd = null,
            detectedContext = ctx
        )
    }

    private fun predictCurrentWord(rawPrefix: String, prevTokens: List<String>, ctx: String): List<KoraPredictionCandidate> {
        val lower = rawPrefix.lowercase(Locale.US)
        val now = System.currentTimeMillis()
        val prev1 = prevTokens.lastOrNull()?.lowercase(Locale.US) ?: ""

        // Trie first (learned/personal entries win), then the big static list.
        val byNorm = LinkedHashMap<String, KoraDictEntry>()
        for (e in trie.searchPrefix(lower, 18)) byNorm[e.normalized] = e
        staticDict?.prefixMatches(lower, 12)?.forEach { e ->
            if (!byNorm.containsKey(e.normalized)) byNorm[e.normalized] = e
        }
        val matches = byNorm.values

        val scored = matches.map { entry ->
            val learned = learnedWords[entry.normalized]
            val prefixScore = 35.0 * (lower.length.toDouble() / max(1, entry.normalized.length))
            val globalScore = (entry.baseWeight / 100.0) * 14.0
            val personalScore = if (learned != null) min(1.0, learned.frequency / 12.0) * 24.0 else 0.0
            val recencyScore = if (learned != null) exp(-(now - learned.lastUsedMs) / 86_400_000.0) * 16.0 else 0.0
            val contextScore = if (entry.context == ctx) 18.0 else 0.0
            val negPenalty = (learned?.rejectedCount ?: 0) * 14.0

            var ngramScore = 0.0
            if (prev1.isNotEmpty()) {
                if (KoraTrieDictionary.SEED_BIGRAMS[prev1]?.any { it.equals(entry.normalized, ignoreCase = true) } == true) {
                    ngramScore += 16.0
                }
                val learnedNg = ngrams[prev1]?.find { it.nextWord.equals(entry.normalized, ignoreCase = true) }
                if (learnedNg != null) {
                    ngramScore += min(1.0, learnedNg.frequency / 5.0) * 32.0
                }
            }

            val display = if (learned != null && rawPrefix == lower) learned.preferredCase
            else KoraSpellCorrector.matchCase(rawPrefix, entry.word)

            KoraPredictionCandidate(
                text = display,
                isPersonal = learned != null,
                score = prefixScore + globalScore + personalScore + recencyScore + contextScore + ngramScore - negPenalty
            )
        }.toMutableList()

        for (p in products) {
            if (p.name.lowercase(Locale.US).startsWith(lower) &&
                scored.none { it.text.equals(p.name, ignoreCase = true) }
            ) {
                scored.add(KoraPredictionCandidate(p.name, isPersonal = true, score = 68.0))
            }
        }

        if (lower.length >= 2) {
            for ((phrase, pCtx) in KoraTrieDictionary.SHORT_PHRASES) {
                if (phrase.lowercase(Locale.US).startsWith(lower) &&
                    scored.none { it.text.equals(phrase, ignoreCase = true) }
                ) {
                    val bonus = if (pCtx == ctx) 12.0 else 0.0
                    scored.add(KoraPredictionCandidate(phrase, score = 52.0 + bonus))
                }
            }
        }

        return scored.sortedByDescending { it.score }
    }

    private fun predictNextWord(tokens: List<String>, ctx: String): List<KoraPredictionCandidate> {
        val map = LinkedHashMap<String, KoraPredictionCandidate>()
        val now = System.currentTimeMillis()

        fun add(word: String, score: Double, isPersonal: Boolean = false) {
            val norm = word.lowercase(Locale.US)
            val prev = map[norm]
            if (prev == null || score > prev.score) {
                map[norm] = KoraPredictionCandidate(word, isPersonal = isPersonal, score = score)
            }
        }

        val last2 = if (tokens.size >= 2) "${tokens[tokens.size - 2].lowercase(Locale.US)} ${tokens.last().lowercase(Locale.US)}" else ""
        val last1 = tokens.lastOrNull()?.lowercase(Locale.US) ?: ""

        if (last2.isNotEmpty()) {
            ngrams[last2]?.forEach { ng ->
                val recency = exp(-(now - ng.lastUsedMs) / 86_400_000.0) * 16.0
                val score = 44.0 + min(1.0, ng.frequency / 4.0) * 24.0 + recency - ng.rejectedCount * 14.0
                add(ng.nextWord, score, isPersonal = true)
            }
            KoraTrieDictionary.SEED_TRIGRAMS[last2]?.forEachIndexed { idx, w ->
                add(w, 38.0 - idx * 4.0)
            }
        }

        if (last1.isNotEmpty()) {
            ngrams[last1]?.forEach { ng ->
                val recency = exp(-(now - ng.lastUsedMs) / 86_400_000.0) * 16.0
                val score = 32.0 + min(1.0, ng.frequency / 5.0) * 24.0 + recency - ng.rejectedCount * 14.0
                add(ng.nextWord, score, isPersonal = true)
            }
            KoraTrieDictionary.SEED_BIGRAMS[last1]?.forEachIndexed { idx, w ->
                add(w, 30.0 - idx * 4.0)
            }
        }

        if (map.size < 3) {
            val fallback = when (ctx) {
                "greeting" -> listOf("How are you?", "Good morning", "You're welcome")
                "business_sales" -> listOf("Yes, it's available", "Thank you for your patronage", "How much is it?")
                "payment" -> listOf("Payment confirmed", "Payment received", "Kindly make transfer")
                "delivery" -> listOf("Send your location", "I'm on my way", "Ready for pickup")
                "support" -> listOf("Please hold on", "Let me check", "No problem")
                else -> listOf("Hello", "Thank you", "Yes, it's available")
            }
            fallback.forEachIndexed { idx, w -> add(w, 22.0 - idx * 3.0) }
        }

        return map.values.sortedByDescending { it.score }
    }

    private companion object {
        // Compiled once — constructing these per keystroke was pure overhead.
        private val PAYMENT_RE =
            Regex("\\b(pay|paid|transfer|account|bank|opay|moniepoint|receipt|gtbank)\\b")
        private val DELIVERY_RE =
            Regex("\\b(deliver|delivery|dispatch|rider|pickup|address|location|lagos|abuja|lekki)\\b")
        private val SALES_RE =
            Regex("\\b(order|price|available|stock|catalogue|patronage|buy|purchase|discount)\\b")
        private val SUPPORT_RE =
            Regex("\\b(sorry|unavailable|refund|issue|help)\\b")
        private val GREETING_RE =
            Regex("\\b(good morning|good afternoon|good evening|hello|hi|bawo|ndewo|sannu)\\b")
        private val LEADING_PARTIAL_WORD_RE = Regex("^\\S*\\s")
        private val WHITESPACE_RE = Regex("\\s+")
    }
}
