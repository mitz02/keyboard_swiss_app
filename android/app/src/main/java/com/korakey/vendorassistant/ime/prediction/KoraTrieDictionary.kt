package com.korakey.vendorassistant.ime.prediction

import java.util.Locale

data class KoraDictEntry(
    val word: String,
    val normalized: String = word.lowercase(Locale.US),
    val baseWeight: Int = 80,
    val locales: Set<String> = setOf("en-NG", "en-GB", "en-US"),
    val context: String = "general",
    val isProtected: Boolean = false
)

class KoraTrieDictionary {
    private class Node {
        val children = HashMap<Char, Node>()
        val entries = ArrayList<KoraDictEntry>()
    }

    private val root = Node()
    private val byNorm = HashMap<String, KoraDictEntry>()

    // Lazily-built length buckets so spell correction never has to walk the
    // whole dictionary. Cleared whenever the dictionary changes.
    private val spellCandidatesCache = HashMap<Int, List<KoraDictEntry>>()

    init {
        for (e in CORE_ENTRIES) {
            insert(e)
        }
    }

    @Synchronized
    fun insert(entry: KoraDictEntry) {
        val key = entry.normalized
        if (key.isEmpty()) return
        byNorm[key] = entry
        if (spellCandidatesCache.isNotEmpty()) spellCandidatesCache.clear()
        var node = root
        for (ch in key) {
            node = node.children.getOrPut(ch) { Node() }
        }
        val idx = node.entries.indexOfFirst { it.normalized == key }
        if (idx >= 0) node.entries[idx] = entry else node.entries.add(entry)
    }

    fun has(word: String): Boolean = byNorm.containsKey(word.lowercase(Locale.US))
    fun get(word: String): KoraDictEntry? = byNorm[word.lowercase(Locale.US)]
    fun allEntries(): Collection<KoraDictEntry> = byNorm.values

    /**
     * Entries whose normalized length is within ±[delta] of [length], cached
     * per (length, delta) so the per-keystroke spell scan is bounded.
     */
    @Synchronized
    fun spellCandidates(length: Int, delta: Int = 2): List<KoraDictEntry> {
        val key = length * 64 + delta
        spellCandidatesCache[key]?.let { return it }
        val out = ArrayList<KoraDictEntry>(64)
        for (e in byNorm.values) {
            if (kotlin.math.abs(e.normalized.length - length) <= delta) out.add(e)
        }
        val frozen: List<KoraDictEntry> = out
        spellCandidatesCache[key] = frozen
        return frozen
    }

    fun searchPrefix(prefix: String, limit: Int = 18): List<KoraDictEntry> {
        val norm = prefix.lowercase(Locale.US).trim()
        if (norm.isEmpty()) return emptyList()
        var node: Node? = root
        for (ch in norm) {
            node = node?.children?.get(ch) ?: return emptyList()
        }
        val results = ArrayList<KoraDictEntry>()
        val stack = ArrayDeque<Node>()
        if (node != null) stack.addLast(node)

        while (stack.isNotEmpty() && results.size < limit * 3) {
            val cur = stack.removeLast()
            results.addAll(cur.entries)
            for (child in cur.children.values) {
                stack.addLast(child)
            }
        }
        return results.sortedByDescending { it.baseWeight }.take(limit)
    }

    companion object {
        private fun w(
            word: String,
            weight: Int = 85,
            locales: Set<String> = setOf("en-NG", "en-GB", "en-US"),
            context: String = "general",
            isProtected: Boolean = false
        ) = KoraDictEntry(word, word.lowercase(Locale.US), weight, locales, context, isProtected)

        val CORE_ENTRIES: List<KoraDictEntry> = listOf(
            // Core English & contractions
            w("I", 97), w("I'm", 91), w("I'll", 89), w("I've", 84), w("I'd", 80),
            w("you", 97), w("your", 95), w("you're", 87), w("you'll", 82), w("yours", 80),
            w("we", 93), w("we're", 85), w("we'll", 82), w("our", 90), w("us", 89),
            w("they", 87), w("them", 86), w("their", 85), w("they're", 80),
            w("the", 99), w("this", 94), w("that", 93), w("these", 85), w("those", 84),
            w("is", 97), w("are", 94), w("was", 89), w("were", 84), w("will", 94), w("would", 88),
            w("can", 92), w("could", 86), w("should", 86), w("must", 82), w("may", 82), w("might", 80),
            w("has", 92), w("have", 94), w("had", 86), w("been", 90), w("being", 87),
            w("do", 92), w("does", 88), w("did", 87), w("done", 90), w("doing", 86),
            w("for", 95), w("and", 97), w("or", 92), w("but", 91), w("so", 92), w("because", 88),
            w("with", 93), w("without", 82), w("from", 90), w("to", 98), w("in", 96), w("on", 94),
            w("at", 92), w("by", 88), w("of", 96), w("about", 89), w("into", 84), w("over", 83),
            w("it", 95), w("it's", 88), w("its", 84), w("don't", 90), w("didn't", 85), w("doesn't", 84),
            w("can't", 87), w("won't", 84), w("haven't", 82), w("isn't", 82), w("aren't", 80),
            w("yes", 94), w("no", 92), w("yeah", 88), w("okay", 93), w("ok", 91), w("alright", 88),
            w("sure", 91), w("maybe", 85), w("actually", 83), w("really", 86), w("very", 90),
            w("please", 95), w("thank", 95), w("thanks", 92), w("welcome", 90), w("sorry", 91),
            w("hello", 93, context = "greeting"), w("hi", 91, context = "greeting"),
            w("hey", 89, context = "greeting"), w("dear", 89, context = "greeting"),
            w("good", 94, context = "greeting"), w("morning", 91, context = "greeting"),
            w("afternoon", 88, context = "greeting"), w("evening", 88, context = "greeting"),
            w("night", 86, context = "greeting"), w("bro", 86, context = "greeting"),
            w("sis", 85, context = "greeting"), w("friend", 86, context = "greeting"),
            w("boss", 88, setOf("en-NG"), "greeting"), w("chief", 85, setOf("en-NG"), "greeting"),
            w("sir", 90, setOf("en-NG"), "greeting"), w("ma", 90, setOf("en-NG"), "greeting"),
            w("tomorrow", 90), w("today", 93), w("tonight", 86), w("yesterday", 85),
            w("now", 92), w("later", 88), w("soon", 88), w("already", 86), w("still", 88),
            w("always", 86), w("never", 84), w("weekend", 84), w("week", 86), w("month", 85),
            w("minute", 87), w("minutes", 86), w("hour", 85), w("hours", 84), w("time", 90),
            w("here", 90), w("there", 88), w("how", 92), w("much", 91), w("many", 88),
            w("what", 92), w("which", 86), w("who", 87), w("when", 89), w("where", 90), w("why", 88),
            w("need", 90), w("want", 90), w("like", 91), w("love", 89), w("know", 91),
            w("think", 88), w("hope", 88), w("wish", 85), w("feel", 84), w("believe", 82),
            w("check", 91), w("checked", 86), w("checking", 86), w("wait", 89), w("waiting", 87),
            w("come", 90), w("coming", 89), w("go", 90), w("going", 88), w("went", 84),
            w("call", 90), w("called", 85), w("calling", 84), w("text", 87), w("message", 89),
            w("reply", 89), w("replied", 83), w("share", 87), w("shared", 83),
            w("send", 94), w("sending", 88), w("sent", 90), w("drop", 87), w("pick", 88),
            w("bring", 86), w("take", 88), w("give", 88), w("make", 89), w("get", 91), w("got", 89),
            w("see", 90), w("look", 87), w("looking", 87), w("find", 86), w("keep", 86),
            w("start", 86), w("started", 84), w("finish", 85), w("finished", 84),
            w("work", 89), w("working", 86), w("home", 88), w("office", 86), w("shop", 88),
            w("great", 90), w("awesome", 86), w("perfect", 88), w("amazing", 86),
            w("lovely", 86), w("beautiful", 88), w("nice", 90), w("fine", 90),
            w("good", 93), w("best", 89), w("better", 87), w("happy", 87),
            w("receive", 89), w("received", 92, context = "payment"),
            w("successfully", 88, context = "payment"),
            w("ready", 92, context = "delivery"), w("pickup", 88, context = "delivery"),
            w("processed", 88, context = "delivery"), w("processing", 88, context = "delivery"),
            w("way", 89), w("shopping", 89, context = "business_sales"),
            w("colour", 82, setOf("en-GB", "en-NG")), w("color", 82, setOf("en-US")),

            // Business, Sales, Payment & Delivery
            w("delivery", 95, context = "delivery"), w("deliver", 90, context = "delivery"),
            w("delivered", 88, context = "delivery"), w("dispatch", 90, setOf("en-NG"), "delivery"),
            w("rider", 88, setOf("en-NG"), "delivery"), w("waybill", 86, setOf("en-NG"), "delivery"),
            w("courier", 84, context = "delivery"), w("tracking", 84, context = "delivery"),
            w("available", 96, context = "business_sales"), w("availability", 88, context = "business_sales"),
            w("restock", 86, context = "business_sales"), w("restocked", 85, context = "business_sales"),
            w("preorder", 84, context = "business_sales"), w("promo", 86, context = "business_sales"),
            w("offer", 86, context = "business_sales"), w("quality", 89, context = "business_sales"),
            w("original", 88, context = "business_sales"), w("authentic", 84, context = "business_sales"),
            w("size", 88, context = "business_sales"), w("sizes", 86, context = "business_sales"),
            w("quantity", 86, context = "business_sales"), w("total", 90, context = "business_sales"),
            w("balance", 89, context = "payment"), w("deposit", 86, context = "payment"),
            w("refund", 85, context = "support"), w("exchange", 84, context = "support"),
            w("order", 96, context = "business_sales"), w("orders", 88, context = "business_sales"),
            w("payment", 96, context = "payment"), w("payments", 87, context = "payment"),
            w("confirmed", 94, context = "payment"), w("pending", 89, context = "payment"),
            w("transfer", 92, setOf("en-NG"), "payment"), w("account", 92, context = "payment"),
            w("receipt", 92, context = "payment"), w("invoice", 89, context = "business_sales"),
            w("price", 93, context = "business_sales"), w("discount", 89, context = "business_sales"),
            w("stock", 92, context = "business_sales"), w("patronage", 92, setOf("en-NG"), "business_sales"),
            w("purchase", 90, context = "business_sales"), w("catalogue", 89, setOf("en-NG", "en-GB"), "business_sales"),
            w("wholesale", 86, context = "business_sales"), w("retail", 85, context = "business_sales"),
            w("kindly", 92, setOf("en-NG"), "support"), w("address", 92, context = "delivery"),
            w("location", 92, setOf("en-NG"), "delivery"), w("nationwide", 88, setOf("en-NG"), "delivery"),
            w("business", 89), w("days", 89), w("customer", 89, context = "business_sales"),
            w("WhatsApp", 91, context = "general", isProtected = true),

            // Nigerian locations, brands & names (Protected)
            w("Lagos", 92, setOf("en-NG"), "delivery", true),
            w("Lekki", 89, setOf("en-NG"), "delivery", true),
            w("Ikeja", 86, setOf("en-NG"), "delivery", true),
            w("Abuja", 90, setOf("en-NG"), "delivery", true),
            w("Ibadan", 84, setOf("en-NG"), "delivery", true),
            w("Kano", 82, setOf("en-NG"), "delivery", true),
            w("Enugu", 82, setOf("en-NG"), "delivery", true),
            w("Opay", 89, setOf("en-NG"), "payment", true),
            w("Moniepoint", 88, setOf("en-NG"), "payment", true),
            w("GTBank", 88, setOf("en-NG"), "payment", true),
            w("Paystack", 86, setOf("en-NG"), "payment", true),
            w("Naira", 88, setOf("en-NG"), "payment", true),
            w("Ankara", 88, setOf("en-NG"), "business_sales", true),
            w("Amina", 85, setOf("en-NG"), "general", true),
            w("Chidi", 84, setOf("en-NG"), "general", true),

            // Nigerian Pidgin (Protected)
            w("abeg", 88, setOf("pcm", "en-NG"), "general", true),
            w("dey", 90, setOf("pcm", "en-NG"), "general", true),
            w("wahala", 84, setOf("pcm", "en-NG"), "general", true),
            w("sabi", 85, setOf("pcm", "en-NG"), "general", true),
            w("sharpaly", 83, setOf("pcm", "en-NG"), "delivery", true),
            w("oga", 84, setOf("pcm", "en-NG"), "greeting", true),
            w("madam", 86, setOf("pcm", "en-NG"), "greeting", true),
            w("vex", 82, setOf("pcm", "en-NG"), "general", true),
            w("chop", 80, setOf("pcm", "en-NG"), "general", true),
            w("confirm", 88, setOf("pcm", "en-NG"), "payment", true),

            // Yoruba, Igbo, Hausa (Protected)
            w("bawo", 78, setOf("yo"), "greeting", true),
            w("ese", 80, setOf("yo"), "greeting", true),
            w("daadaa", 76, setOf("yo"), "greeting", true),
            w("oya", 82, setOf("yo", "pcm"), "general", true),
            w("ndewo", 78, setOf("ig"), "greeting", true),
            w("daalu", 80, setOf("ig"), "greeting", true),
            w("kedu", 78, setOf("ig"), "greeting", true),
            w("biko", 80, setOf("ig"), "support", true),
            w("sannu", 78, setOf("ha"), "greeting", true),
            w("nagode", 80, setOf("ha"), "greeting", true),
            w("lafiya", 78, setOf("ha"), "greeting", true)
        )

        val SEED_BIGRAMS: Map<String, List<String>> = mapOf(
            "thank" to listOf("you", "God", "sir", "ma"),
            "you" to listOf("for", "are", "can", "soon"),
            "for" to listOf("your", "the", "shopping", "now"),
            "your" to listOf("order", "patronage", "payment", "location"),
            "order" to listOf("is", "has", "will", "now"),
            "payment" to listOf("received", "confirmed", "pending", "link"),
            "has" to listOf("been", "arrived", "confirmed"),
            "how" to listOf("much", "are", "many", "far"),
            "good" to listOf("morning", "afternoon", "evening", "day"),
            "morning" to listOf("sir", "ma", "dear", "boss"),
            "is" to listOf("available", "ready", "it?", "fine"),
            "delivery" to listOf("is", "takes", "fee", "today"),
            "available" to listOf("in", "now", "for", "today"),
            "send" to listOf("your", "me", "the", "it"),
            "abeg" to listOf("send", "check", "no", "help"),
            "no" to listOf("wahala", "vex", "problem", "worries"),
            "please" to listOf("send", "check", "hold", "confirm"),
            "kindly" to listOf("send", "confirm", "check", "share"),
            "on" to listOf("my", "the", "your", "time"),
            "my" to listOf("way", "account", "location", "order"),
            "i" to listOf("will", "have", "am", "need"),
            "i'm" to listOf("on", "here", "ready", "sorry"),
            "let" to listOf("me", "us", "you"),
            "give" to listOf("me", "you", "us"),
            "see" to listOf("you", "it", "now"),
            "sounds" to listOf("good", "great", "fine")
        )

        val SEED_TRIGRAMS: Map<String, List<String>> = mapOf(
            "thank you" to listOf("for", "so", "very", "sir"),
            "you for" to listOf("your", "shopping", "patronage", "reaching"),
            "for your" to listOf("order", "patronage", "purchase", "patience"),
            "your order" to listOf("is", "has", "will"),
            "order is" to listOf("ready", "on", "being", "confirmed"),
            "payment has" to listOf("been", "successfully", "now"),
            "has been" to listOf("confirmed", "received", "processed", "dispatched"),
            "how much" to listOf("is", "for", "does"),
            "good morning" to listOf("sir", "ma", "dear", "everyone"),
            "good afternoon" to listOf("sir", "ma", "dear"),
            "good evening" to listOf("sir", "ma", "dear"),
            "available in" to listOf("stock", "Lagos", "Abuja"),
            "send your" to listOf("location", "address", "phone", "account"),
            "ready for" to listOf("pickup", "delivery", "dispatch"),
            "on my" to listOf("way", "way!"),
            "on the" to listOf("way", "way!"),
            "let me" to listOf("check", "know", "send"),
            "give me" to listOf("a", "some"),
            "how are" to listOf("you", "you?")
        )

        val SENTENCE_COMPLETIONS: Map<String, List<String>> = mapOf(
            "your order is" to listOf("ready for pickup.", "on its way.", "being processed."),
            "thank you for your" to listOf("order.", "patronage.", "purchase.", "patience."),
            "thank you for" to listOf("your patronage.", "shopping with us.", "your order."),
            "thank you so" to listOf("much!", "much for your patronage."),
            "payment has been" to listOf("confirmed.", "received.", "verified."),
            "how much" to listOf("is it?", "for delivery?"),
            "how are" to listOf("you doing?", "you today?"),
            "please send your" to listOf("delivery address.", "location and phone number."),
            "kindly send your" to listOf("delivery address.", "account details."),
            "i'm on my" to listOf("way now.", "way!"),
            "let me check" to listOf("and get back to you.", "our stock now."),
            "give me a" to listOf("minute please.", "moment."),
            "yes it is" to listOf("available in stock.", "ready for delivery.")
        )

        val SHORT_PHRASES: List<Pair<String, String>> = listOf(
            "Thank you" to "general",
            "Thank you so much" to "general",
            "You're welcome" to "general",
            "No problem" to "general",
            "How are you?" to "greeting",
            "Good morning" to "greeting",
            "Good afternoon" to "greeting",
            "Good evening" to "greeting",
            "I'm on my way" to "delivery",
            "Give me a minute" to "general",
            "Let me check" to "general",
            "I will let you know" to "general",
            "Please hold on" to "support",
            "Sounds good" to "general",
            "See you soon" to "greeting",
            "Have a great day" to "greeting",
            "Yes, it's available" to "business_sales",
            "Available in stock" to "business_sales",
            "Out of stock" to "business_sales",
            "Just restocked!" to "business_sales",
            "Send your location" to "delivery",
            "Send your address" to "delivery",
            "Delivery is ₦2,500" to "delivery",
            "Same day delivery" to "delivery",
            "Nationwide delivery" to "delivery",
            "Ready for pickup" to "delivery",
            "Payment confirmed" to "payment",
            "Payment received" to "payment",
            "Kindly make transfer" to "payment",
            "Send proof of payment" to "payment",
            "Thank you for your patronage" to "business_sales",
            "How much is it?" to "business_sales",
            "What's your location?" to "delivery",
            "No wahala" to "general"
        )

        val COMMON_TYPO_HINTS: Map<String, String> = mapOf(
            "availble" to "available",
            "avalable" to "available",
            "recieve" to "receive",
            "recieved" to "received",
            "tommorow" to "tomorrow",
            "tomorow" to "tomorrow",
            "tmrw" to "tomorrow",
            "delivry" to "delivery",
            "delievry" to "delivery",
            "paymnt" to "payment",
            "confrm" to "confirm",
            "thnak" to "thank",
            "thnks" to "thanks",
            "pls" to "please",
            "plz" to "please",
            "adress" to "address",
            "addres" to "address",
            "locaton" to "location",
            "numbr" to "number",
            "teh" to "the",
            "adn" to "and",
            "wiht" to "with",
            "whatsapp" to "WhatsApp"
        )
    }
}
