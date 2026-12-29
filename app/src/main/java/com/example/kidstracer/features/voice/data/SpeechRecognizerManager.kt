package com.example.kidstracer.features.voice.data

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore

/**
 * Push-to-talk wrapper over SpeechRecognizer. Must be used from the main thread.
 * The microphone is open ONLY between listen() and a result/error/cancel.
 * Raw audio is never stored: SpeechRecognizer does not expose it to us.
 * The phone's speech app, which may use the internet, listens only when a grown-up has allowed it ([OnlineVoice]). This holds for every screen.
 */
class SpeechRecognizerManager(private val context: Context) {
    data class Heard(
        val alternatives: List<String>,
        val latencyMs: Long,
        val errorCode: Int?,
    )

    private var recognizer: SpeechRecognizer? = null
    private var endOfSpeechAt = 0L
    /** Retries and the time limit of one try. */
    private val main = Handler(Looper.getMainLooper())
    /** The time limit of a whole [listen]. Only its end or [cancel] clears it. */
    private val overall = Handler(Looper.getMainLooper())

    private val online = OnlineVoice(SharedPrefsStore(context))

    /** True when a child can be heard here with what a grown-up has allowed. */
    fun isAvailable(): Boolean = hasOwn() || (online.allowed && hasApp())

    /** True when speaking would work here if a grown-up allowed the phone's speech app. */
    fun waitsForGrownUp(): Boolean = !isAvailable() && hasApp()

    /** True when [h] failed for want of that permission. */
    fun needsGrownUp(h: Heard): Boolean = h.alternatives.isEmpty() && OnlineVoice.wouldHelp(online.allowed, h.errorCode) && hasApp()

    private fun hasApp() = SpeechRecognizer.isRecognitionAvailable(context)

    /**
     * Listens in [lang]. If the recogniser answers "no match" (error 7) almost instantly, nothing
     * was captured, so the next language variant in [PilotLanguage.fallbackTags] is tried once
     * automatically before the failure is reported.
     */
    fun listen(
        lang: PilotLanguage,
        preferOffline: Boolean,
        onListening: () -> Unit,
        /** The answers that may be said. Newer phones listen for them more closely. All of them are given, never only the right one. */
        expect: List<String> = emptyList(),
        /** The words so far, while the child is still speaking. */
        onHearing: (String) -> Unit = {},
        /** True for a whole line that a child reads word by word: pauses between the words do not end it. */
        reading: Boolean = false,
        onResult: (Heard) -> Unit,
    ) {
        cancel()
        var done = false
        var words = ""
        fun finish(h: Heard) {
            if (done) return
            done = true
            cancel()
            onResult(h)
        }
        // Whatever the speech service does or leaves out, the child gets an answer. No callback can take this back.
        overall.postDelayed({ finish(if (words.isNotBlank()) Heard(listOf(words), -1L, null) else Heard(emptyList(), -1L, missingNow(lang, preferOffline) ?: SpeechRecognizer.ERROR_RECOGNIZER_BUSY)) }, if (reading) READING_MS else WHOLE_MS)
        val known = missingNow(lang, preferOffline)
        // Languages that this phone has just said it does not have are not asked for again.
        // Asking for offline is only a wish that a phone's speech app may ignore. The recogniser on the phone itself never sends the voice away, so it comes first.
        val tags = ListenWays.plan(listOf(lang.tag) + lang.fallbackTags, hasOwn(), online.allowed, preferOffline) { isMissing(it.tag, preferOffline, it.onDevice) }
        if (tags.isEmpty()) { overall.post { finish(Heard(emptyList(), -1L, known ?: OnlineVoice.NOT_ALLOWED)) }; return }
        // A language that is missing is the real reason, also when a later try fails in another way.
        var missing: Int? = known
        fun attempt(i: Int): Unit = listenOnce(tags[i].tag, tags[i].onDevice, preferOffline, { if (!done) onListening() }, expect, { if (!done) { words = it; onHearing(it) } }, reading) { heard ->
            val code = heard.errorCode
            if (code != null && code in NO_LANGUAGE) { missing = missing ?: code; absent[key(tags[i].tag, preferOffline, tags[i].onDevice)] = code to SystemClock.elapsedRealtime() }
            val instantNoMatch = code == SpeechRecognizer.ERROR_NO_MATCH &&
                heard.alternatives.isEmpty() && heard.latencyMs in -1L..INSTANT_MS
            // A phone without this kind of English may have another one. A busy microphone is free again a moment later.
            val tryNext = instantNoMatch || code in RETRY
            // The old recogniser needs a moment to let go. Started at once, the next one may fail without ever saying so.
            if (tryNext && i + 1 < tags.size) main.postDelayed({ if (!done) attempt(i + 1) }, PAUSE_MS)
            else finish(if (code in NOT_THE_REASON && missing != null) heard.copy(errorCode = missing) else heard)
        }
        attempt(0)
    }

    /** True when this phone has a recogniser that works on the phone itself. */
    private fun hasOwn() = Build.VERSION.SDK_INT >= 31 && runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

    private fun key(tag: String, offline: Boolean, onDevice: Boolean) = "$tag $offline $onDevice"
    /** For a short time only, so that a speech pack that a grown-up adds is found without closing the app. */
    private fun missingCode(tag: String, offline: Boolean, onDevice: Boolean): Int? = absent[key(tag, offline, onDevice)]?.takeIf { SystemClock.elapsedRealtime() - it.second < REMEMBER_MS }?.first
    private fun isMissing(tag: String, offline: Boolean, onDevice: Boolean) = missingCode(tag, offline, onDevice) != null
    private fun missingNow(lang: PilotLanguage, offline: Boolean): Int? = (listOf(lang.tag) + lang.fallbackTags).firstNotNullOfOrNull { missingCode(it, offline, false) ?: missingCode(it, offline, true) }

    private fun listenOnce(
        tag: String,
        onDevice: Boolean,
        preferOffline: Boolean,
        onListening: () -> Unit,
        expect: List<String>,
        onHearing: (String) -> Unit,
        reading: Boolean,
        onResult: (Heard) -> Unit,
    ) {
        release()
        var soFar = ""
        var told = false
        // When the phone's own recogniser cannot be made, the speech app must not take its place unasked: it is a try of its own, or not in the list.
        val r = if (!onDevice) SpeechRecognizer.createSpeechRecognizer(context)
            else (if (Build.VERSION.SDK_INT >= 31) runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull() else null)
                ?: run { main.post { onResult(Heard(emptyList(), -1L, NOT_HERE)) }; return }
        recognizer = r
        endOfSpeechAt = 0L

        // Every try gives exactly one answer, also when the phone's speech service never calls back.
        fun answer(h: Heard) {
            if (told || recognizer !== r) return
            told = true
            release()
            onResult(h)
        }
        // A recogniser that has been let go may still call back. It must not touch the try that comes after it.
        fun current() = !told && recognizer === r
        fun watch(ms: Long) {
            if (!current()) return
            main.removeCallbacksAndMessages(null)
            main.postDelayed({ answer(if (soFar.isNotBlank()) Heard(listOf(soFar), -1L, null) else Heard(emptyList(), -1L, SpeechRecognizer.ERROR_RECOGNIZER_BUSY)) }, ms)
        }

        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { if (current()) { watch(QUIET_MS); onListening() } }
            override fun onBeginningOfSpeech() { watch(QUIET_MS) }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { if (current()) { watch(START_MS); endOfSpeechAt = System.currentTimeMillis() } }
            override fun onPartialResults(partialResults: Bundle?) {
                val words = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (words.isNotBlank() && current()) { soFar = words; watch(QUIET_MS); onHearing(words) }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onError(error: Int) {
                // Some phones show the word while listening and then end with "no match". The word was heard, so it counts.
                answer(if (soFar.isNotBlank()) Heard(listOf(soFar), latency(), null) else Heard(emptyList(), latency(), error))
            }

            override fun onResults(results: Bundle?) {
                val list = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    .orEmpty().filter { it.isNotBlank() }.ifEmpty { listOf(soFar).filter { it.isNotBlank() } }
                answer(Heard(list, latency(), if (list.isEmpty()) SpeechRecognizer.ERROR_NO_MATCH else null))
            }

            private fun latency(): Long =
                if (endOfSpeechAt == 0L) -1L else System.currentTimeMillis() - endOfSpeechAt
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            if (Build.VERSION.SDK_INT >= 33 && expect.isNotEmpty()) putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(expect))
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            // Children answer with one short word; give them time to start and don't cut them off. These have to be Int: a Long is ignored.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, if (reading) 3500 else 1500)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, if (reading) 3000 else 1200)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, if (reading) 5000 else 2500)
        }
        watch(START_MS)
        r.startListening(intent)
    }

    private companion object {
        const val INSTANT_MS = 600L
        /** ERROR_LANGUAGE_UNAVAILABLE. */
        const val NOT_HERE = 13
        /** ERROR_CLIENT, ERROR_RECOGNIZER_BUSY, ERROR_SERVER_DISCONNECTED, ERROR_LANGUAGE_NOT_SUPPORTED and ERROR_LANGUAGE_UNAVAILABLE. */
        val RETRY = setOf(5, 8, 11, 12, 13)
        val NO_LANGUAGE = setOf(12, 13)
        /** Client, busy and disconnected: what a phone may say after a quick second try. */
        val NOT_THE_REASON = setOf(5, 8, 11, 12, 13)
        /** The languages this phone does not have: the error it gave, and when. */
        val absent = HashMap<String, Pair<Int, Long>>()
        const val REMEMBER_MS = 120_000L
        /** The longest a child ever waits after tapping the microphone. */
        const val WHOLE_MS = 25_000L
        /** The same for a line of a story: eleven words with a rest of three seconds between them. */
        const val READING_MS = 45_000L
        const val PAUSE_MS = 300L
        /** How long the speech service may take to start, or to answer after the child stopped speaking. */
        const val START_MS = 6_000L
        /** How long a child may be silent or speak without a new word being heard. Phones end sooner by themselves. */
        const val QUIET_MS = 12_000L
    }

    fun cancel() {
        overall.removeCallbacksAndMessages(null)
        release()
    }

    private fun release() {
        main.removeCallbacksAndMessages(null)
        val old = recognizer
        recognizer = null
        old?.apply { cancel(); destroy() }
    }
}
