package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.sumsSaid
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.kidstracer.features.voice.data.PilotLanguage
import com.example.kidstracer.features.voice.data.SpeechRecognizerManager
import com.example.kidstracer.features.voice.data.TtsManager

/**
 * Voice for the guided lessons: the app reads a question aloud, the child can answer by speaking.
 * It reuses the pilot's [TtsManager] and [SpeechRecognizerManager], so there is one voice layer for the whole app.
 *
 * Privacy: the microphone is open only while a child has tapped the mic button and a result is awaited. The phone's own
 * recogniser comes first; only a phone without one, or without its language, uses its speech app, which is asked to stay offline. Neither audio nor the heard words are stored.
 * The lessons speak English. [sayKannada] adds Kannada: with the app's own clips, and for other words with the phone's Kannada voice where it has one.
 */
class LessonVoice(context: Context) {
    private val tts = TtsManager(context)
    private val stt = SpeechRecognizerManager(context)
    private val lang = PilotLanguage.ENGLISH
    private val sounds = PhonemeSounds(context)
    private val clips = KannadaClips(context)
    private val claps = ClapSound()
    private val main = Handler(Looper.getMainLooper())

    /** Changes with every new thing to say, so an older sequence stops instead of talking over it. */
    private var turn = 0

    /** True once a voice that can speak English is ready. */
    var ready by mutableStateOf(false)
        private set
    /** True when Kannada can be heard: from the app's own clips, or because the phone has a Kannada voice. */
    var kannadaReady by mutableStateOf(clips.any)
        private set
    private var phoneKannada = false
    /** True once the phone has answered which voices it has. */
    var started by mutableStateOf(false)
        private set
    var listening by mutableStateOf(false)
        private set
    /** True once the microphone is really open. Until then a child who speaks is not heard. */
    var micOpen by mutableStateOf(false)
        private set
    /** The child (or parent) can switch the voice off; the written lesson still works. */
    var soundOn by mutableStateOf(true)
    val canListen: Boolean = stt.isAvailable()

    init {
        tts.init { ok -> ready = ok && tts.isLanguageAvailable(lang); phoneKannada = ok && tts.isLanguageAvailable(PilotLanguage.KANNADA); kannadaReady = clips.any || phoneKannada; started = true }
    }

    fun say(text: String, slow: Boolean = false, onDone: () -> Unit = {}) {
        quieten()
        if (!ready || !soundOn || text.isBlank()) return
        tts.speak(sumsSaid(text), lang, if (slow) SLOW else NORMAL, onDone = onDone)
    }

    /** Whether this very text can be heard: as a clip of the app, or with the phone's Kannada voice. */
    fun canSayKannada(kannada: String): Boolean = clips.has(kannada) || kannadaReady && phoneKannada

    /** Says [english] and then [kannada], each with its own voice. A part without a voice, or without words, is left out. */
    fun sayKannada(english: String, kannada: String, slow: Boolean = false) {
        stopSpeaking()
        if (!soundOn) return
        val mine = turn
        val parts = KannadaClipNames.parts(kannada)
        fun clip(i: Int) {
            if (mine == turn && i < parts.size) clips.play(parts[i], slow) { main.postDelayed({ clip(i + 1) }, if (slow) SLOW_GAP_MS else GAP_MS) }
        }
        fun second() {
            if (mine != turn || kannada.isBlank()) return
            if (clips.has(kannada)) clip(0) else if (phoneKannada) tts.speak(kannada, PilotLanguage.KANNADA, if (slow) SLOW else NORMAL)
        }
        if (ready && english.isNotBlank()) tts.speak(english, lang, NORMAL) { second() } else second()
    }

    /** The line being read aloud and which word of it is spoken now. Null when nothing is. */
    var reading by mutableStateOf<Pair<String, Int>?>(null)
        private set

    /** Reads a line of a story and follows it word by word in [reading]. */
    fun readAloud(line: String, slow: Boolean = false) {
        quieten()
        if (!ready || !soundOn) return
        val mine = turn
        tts.speak(line, lang, if (slow) SLOW else NORMAL, onWord = { if (mine == turn) reading = line to ReadAlong.spoken(line, it) }) { if (mine == turn) reading = null }
    }

    /** Says word [n] of a line, sounded out first when every one of [parts] is recorded. */
    fun sayWord(line: String, n: Int, parts: List<String>?) {
        perform(ReadAlong.script(ReadAlong.word(line, n), parts, ::canPlay)) { reading = null }
        if (ready && soundOn) reading = line to n
    }

    /** True when every one of these letter sounds has a real recording and can be heard now. */
    fun canPlay(ids: List<String>): Boolean = ready && soundOn && ids.all { sounds.has(it) }

    fun hasSound(id: String): Boolean = sounds.has(id)

    /** Speaks words and plays letter sounds one after another. */
    fun perform(script: List<Say>, slow: Boolean = false, onDone: () -> Unit = {}) {
        stopSpeaking() // a script can open with a recording, which does not interrupt the voice by itself
        if (!ready || !soundOn) return
        val mine = turn
        fun step(i: Int) {
            if (mine != turn) return
            if (i >= script.size) { onDone(); return }
            when (val s = script[i]) {
                is Say.Words -> tts.speak(s.text, lang, if (slow) SLOW else NORMAL) { step(i + 1) }
                is Say.Sound -> sounds.play(s.phoneme) { main.postDelayed({ step(i + 1) }, if (slow) SLOW_GAP_MS else GAP_MS) }
            }
        }
        step(0)
    }

    /** Says [parts] one after another, with a small rest between them. [onPart] gets the number of each and -1 at the end. */
    fun sayInParts(parts: List<String>, onPart: (Int) -> Unit) {
        stopSpeaking()
        if (!ready || !soundOn) return
        val mine = turn
        fun step(i: Int) {
            if (mine != turn) return
            if (i >= parts.size) { onPart(-1); return }
            onPart(i)
            tts.speak(parts[i], lang, NORMAL) { step(i + 1) }
        }
        step(0)
    }

    /** Says [word], then claps [count] times. [onBeat] gets 0, 1, 2… with each clap and -1 at the end, also when the sound is off. */
    fun clap(word: String, count: Int, onBeat: (Int) -> Unit) {
        stopSpeaking()
        val mine = turn
        fun beat(i: Int) {
            if (mine != turn || i >= count) { onBeat(-1); return }
            onBeat(i)
            if (soundOn) claps.play()
            main.postDelayed({ beat(i + 1) }, BEAT_MS)
        }
        if (ready && soundOn) tts.speak(word, lang, SLOW) { main.postDelayed({ beat(0) }, GAP_MS) } else beat(0)
    }

    /** One clap, for a child who taps along. */
    fun clapOnce() { if (soundOn) claps.play() }

    private fun quieten() { turn++; reading = null; sounds.stop(); clips.stop() }

    fun stopSpeaking() { quieten(); tts.stop() }

    /** The words that the phone makes out while the child is still speaking. */
    var hearing by mutableStateOf("")
        private set

    /** Opens the microphone once. [expect] is every answer that may be said. [onHeard] gets what was heard (best first) and an error code, or null. */
    fun listen(expect: List<String> = emptyList(), reading: Boolean = false, onHeard: (List<String>, Int?) -> Unit) {
        stopSpeaking()
        listening = true; micOpen = false; hearing = ""
        stt.listen(lang, preferOffline = true, onListening = { micOpen = true }, expect = expect, onHearing = { micOpen = true; hearing = it }, reading = reading) { heard ->
            listening = false; micOpen = false
            onHeard(heard.alternatives, heard.errorCode)
        }
    }

    /** Stops a pending listen without delivering a result (used when the question on screen changes). */
    fun cancelListening() {
        stt.cancel()
        listening = false; micOpen = false
    }

    fun close() {
        listening = false
        quieten()
        claps.close()
        stt.cancel()
        tts.shutdown()
    }

    private companion object {
        const val NORMAL = 0.85f
        const val SLOW = 0.55f
        const val GAP_MS = 200L
        const val BEAT_MS = 550L
        const val SLOW_GAP_MS = 700L
    }
}

@Composable
fun rememberLessonVoice(): LessonVoice {
    val ctx = LocalContext.current
    val voice = remember { LessonVoice(ctx.applicationContext) }
    DisposableEffect(voice) { onDispose { voice.close() } }
    // Nobody is listened to, and nothing is read out, once the app is off the screen.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(voice, owner) {
        val watch = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) { voice.cancelListening(); voice.stopSpeaking() } }
        owner.lifecycle.addObserver(watch)
        onDispose { owner.lifecycle.removeObserver(watch) }
    }
    return voice
}
