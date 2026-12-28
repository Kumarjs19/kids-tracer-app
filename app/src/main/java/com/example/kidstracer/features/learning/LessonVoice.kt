package com.example.kidstracer.features.learning

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.kidstracer.features.voice.data.PilotLanguage
import com.example.kidstracer.features.voice.data.SpeechRecognizerManager
import com.example.kidstracer.features.voice.data.TtsManager

/**
 * Voice for the guided lessons: the app reads a question aloud, the child can answer by speaking.
 * It reuses the pilot's [TtsManager] and [SpeechRecognizerManager], so there is one voice layer for the whole app.
 *
 * Privacy: the microphone is open only while a child has tapped the mic button and a result is awaited, offline
 * recognition is preferred, and neither audio nor the heard words are stored.
 * Only English is wired up, because the learning content is English. Kannada voice needs reviewed Kannada content first.
 */
class LessonVoice(context: Context) {
    private val tts = TtsManager(context)
    private val stt = SpeechRecognizerManager(context)
    private val lang = PilotLanguage.ENGLISH

    /** True once a voice that can speak English is ready. */
    var ready by mutableStateOf(false)
        private set
    var listening by mutableStateOf(false)
        private set
    /** The child (or parent) can switch the voice off; the written lesson still works. */
    var soundOn by mutableStateOf(true)
    val canListen: Boolean = stt.isAvailable()

    init {
        tts.init { ok -> ready = ok && tts.isLanguageAvailable(lang) }
    }

    fun say(text: String, slow: Boolean = false, onDone: () -> Unit = {}) {
        if (!ready || !soundOn || text.isBlank()) return
        tts.speak(text, lang, if (slow) SLOW else NORMAL, onDone)
    }

    fun stopSpeaking() = tts.stop()

    /** Opens the microphone once. [onHeard] gets what was heard (best first) and an error code, or null. */
    fun listen(onHeard: (List<String>, Int?) -> Unit) {
        tts.stop()
        listening = true
        stt.listen(lang, preferOffline = true, onListening = { listening = true }) { heard ->
            listening = false
            onHeard(heard.alternatives, heard.errorCode)
        }
    }

    /** Stops a pending listen without delivering a result (used when the question on screen changes). */
    fun cancelListening() {
        stt.cancel()
        listening = false
    }

    fun close() {
        listening = false
        stt.cancel()
        tts.shutdown()
    }

    private companion object {
        const val NORMAL = 0.85f
        const val SLOW = 0.55f
    }
}

@Composable
fun rememberLessonVoice(): LessonVoice {
    val ctx = LocalContext.current
    val voice = remember { LessonVoice(ctx.applicationContext) }
    DisposableEffect(voice) { onDispose { voice.close() } }
    return voice
}
