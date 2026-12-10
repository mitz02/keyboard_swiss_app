package com.korakey.vendorassistant.bridge

/**
 * Relays live voice-dictation text from the IME process surface to the
 * React Native app. The in-app message box is RN state, not a native
 * EditText, so InputConnection alone cannot update it.
 */
object KoraKeyVoiceRelay {
    sealed class Event {
        data class Start(val baseline: String) : Event()
        data class Live(val voiceText: String) : Event()
        data class End(val voiceText: String, val cancelled: Boolean) : Event()
    }

    @Volatile
    var listener: ((Event) -> Unit)? = null

    fun publish(event: Event) {
        listener?.invoke(event)
    }
}
