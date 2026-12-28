package com.example.kidstracer.features.voice.data

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

/** Thin wrapper over Android TextToSpeech that reports availability and completion. */
class TtsManager(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private val callbacks = mutableMapOf<String, () -> Unit>()
    private var words: Pair<String, (Int) -> Unit>? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    fun init(onReady: (ready: Boolean) -> Unit) {
        if (tts != null) { onReady(ready); return }
        tts = TextToSpeech(context) { status ->
            ready = status == TextToSpeech.SUCCESS
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                // Only from Android 8, and only from voices that report it.
                override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                    main.post { words?.let { (id, onWord) -> if (id == utteranceId) onWord(start) } }
                }
                override fun onDone(utteranceId: String?) { finish(utteranceId) }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { finish(utteranceId) }
            })
            onReady(ready)
        }
    }

    /** True if the device can speak this language with an installed voice. */
    fun isLanguageAvailable(lang: PilotLanguage): Boolean {
        val engine = tts ?: return false
        val r = engine.isLanguage(Locale.forLanguageTag(lang.tag))
        return r == TextToSpeech.LANG_AVAILABLE ||
            r == TextToSpeech.LANG_COUNTRY_AVAILABLE ||
            r == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
    }

    private fun TextToSpeech.isLanguage(locale: Locale) = isLanguageAvailable(locale)

    /** [onWord] gets the place in [text] where each word begins, as it is spoken. */
    fun speak(text: String, lang: PilotLanguage, rate: Float = 0.85f, onWord: ((Int) -> Unit)? = null, onDone: () -> Unit = {}) {
        val engine = tts ?: return
        engine.language = Locale.forLanguageTag(lang.tag)
        engine.setSpeechRate(rate) // default is slightly slow for young children
        val id = UUID.randomUUID().toString()
        callbacks[id] = onDone
        words = onWord?.let { id to it }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    fun stop() { tts?.stop() }

    fun shutdown() {
        tts?.stop(); tts?.shutdown(); tts = null; ready = false; callbacks.clear()
    }

    private fun finish(id: String?) {
        val cb = callbacks.remove(id) ?: return
        main.post(cb)
    }
}
