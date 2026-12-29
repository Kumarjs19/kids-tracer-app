package com.example.kidstracer.features.voice.data

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Push-to-talk wrapper over SpeechRecognizer. Must be used from the main thread.
 * The microphone is open ONLY between listen() and a result/error/cancel.
 * Raw audio is never stored: SpeechRecognizer does not expose it to us.
 */
class SpeechRecognizerManager(private val context: Context) {
    data class Heard(
        val alternatives: List<String>,
        val latencyMs: Long,
        val errorCode: Int?,
    )

    private var recognizer: SpeechRecognizer? = null
    private var endOfSpeechAt = 0L
    private val main = Handler(Looper.getMainLooper())

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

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
        onResult: (Heard) -> Unit,
    ) {
        cancel()
        val tags = listOf(lang.tag) + lang.fallbackTags
        // A language that is missing is the real reason, also when a later try fails in another way.
        var missing: Int? = null
        fun attempt(i: Int): Unit = listenOnce(tags[i], preferOffline, onListening, expect, onHearing) { heard ->
            if (heard.errorCode in NO_LANGUAGE && missing == null) missing = heard.errorCode
            val instantNoMatch = heard.errorCode == SpeechRecognizer.ERROR_NO_MATCH &&
                heard.alternatives.isEmpty() && heard.latencyMs in -1L..INSTANT_MS
            // A phone without this kind of English may have another one. A busy microphone is free again a moment later.
            val tryNext = instantNoMatch || heard.errorCode in RETRY
            // The old recogniser needs a moment to let go. Started at once, the next one may fail without ever saying so.
            if (tryNext && i + 1 < tags.size && i < MAX_RETRIES) main.postDelayed({ attempt(i + 1) }, PAUSE_MS)
            else onResult(if (heard.errorCode in NOT_THE_REASON && missing != null) heard.copy(errorCode = missing) else heard)
        }
        attempt(0)
    }

    private fun listenOnce(
        tag: String,
        preferOffline: Boolean,
        onListening: () -> Unit,
        expect: List<String>,
        onHearing: (String) -> Unit,
        onResult: (Heard) -> Unit,
    ) {
        cancel()
        var soFar = ""
        var told = false
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        endOfSpeechAt = 0L

        // Every try gives exactly one answer, also when the phone's speech service never calls back.
        fun answer(h: Heard) {
            if (told || recognizer !== r) return
            told = true
            cancel()
            onResult(h)
        }
        fun watch(ms: Long) {
            main.removeCallbacksAndMessages(null)
            main.postDelayed({ answer(if (soFar.isNotBlank()) Heard(listOf(soFar), -1L, null) else Heard(emptyList(), -1L, SpeechRecognizer.ERROR_RECOGNIZER_BUSY)) }, ms)
        }

        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { watch(QUIET_MS); onListening() }
            override fun onBeginningOfSpeech() { watch(QUIET_MS) }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { watch(START_MS); endOfSpeechAt = System.currentTimeMillis() }
            override fun onPartialResults(partialResults: Bundle?) {
                val words = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (words.isNotBlank()) { soFar = words; watch(QUIET_MS); onHearing(words) }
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
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2500)
        }
        watch(START_MS)
        r.startListening(intent)
    }

    private companion object {
        const val INSTANT_MS = 600L
        const val MAX_RETRIES = 2
        /** ERROR_CLIENT, ERROR_RECOGNIZER_BUSY, ERROR_SERVER_DISCONNECTED, ERROR_LANGUAGE_NOT_SUPPORTED and ERROR_LANGUAGE_UNAVAILABLE. */
        val RETRY = setOf(5, 8, 11, 12, 13)
        val NO_LANGUAGE = setOf(12, 13)
        /** Client, busy and disconnected: what a phone may say after a quick second try. */
        val NOT_THE_REASON = setOf(5, 8, 11, 12, 13)
        const val PAUSE_MS = 300L
        /** How long the speech service may take to start, or to answer after the child stopped speaking. */
        const val START_MS = 6_000L
        /** How long a child may be silent or speak without a new word being heard. Phones end sooner by themselves. */
        const val QUIET_MS = 12_000L
    }

    fun cancel() {
        main.removeCallbacksAndMessages(null)
        recognizer?.apply { cancel(); destroy() }
        recognizer = null
    }
}
