package com.korakey.vendorassistant.ime

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.ArrayDeque
import java.util.Locale

/**
 * Small wrapper around [TextToSpeech] used to voice payment alerts from the
 * keyboard. Utterances requested before the engine finishes initialising are
 * queued, so the first alert is not lost.
 */
class KoraKeySpeaker(context: Context) {
    private var tts: TextToSpeech? = null
    private val pending = ArrayDeque<String>()
    @Volatile private var ready = false
    private val lock = Any()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                if (chooseLanguage(engine)) {
                    ready = true
                    drainPending()
                }
            }
        }
    }

    private fun chooseLanguage(engine: TextToSpeech): Boolean {
        val candidates = listOf(
            Locale("en", "NG"),
            Locale("en", "GB"),
            Locale.US
        )
        for (locale in candidates) {
            val result = engine.setLanguage(locale)
            if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                return true
            }
        }
        return false
    }

    fun speak(text: String) {
        if (text.isBlank()) return
        synchronized(lock) {
            if (!ready) {
                pending.addLast(text)
                return
            }
        }
        speakNow(text)
    }

    private fun drainPending() {
        while (true) {
            val next = synchronized(lock) {
                if (pending.isEmpty()) null else pending.removeFirst()
            } ?: break
            speakNow(next)
        }
    }

    private fun speakNow(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "korakey-payment")
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
            // Ignore teardown races.
        }
        tts = null
        ready = false
    }
}

/**
 * Process-wide speaker used by [KoraKeyFirebaseMessagingService] when a payment
 * arrives while the app is backgrounded, locked, or the keyboard is closed.
 */
object KoraKeyBackgroundSpeaker {
    @Volatile private var speaker: KoraKeySpeaker? = null
    private val lock = Any()

    fun speak(context: Context, text: String) {
        if (text.isBlank()) return
        val instance = speaker ?: synchronized(lock) {
            speaker ?: KoraKeySpeaker(context.applicationContext).also { speaker = it }
        }
        instance.speak(text)
    }
}
