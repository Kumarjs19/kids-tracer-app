package com.example.kidstracer.features.voice.data

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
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
        val tags = listOf(lang.tag) + lang.fallbackTags
        fun attempt(i: Int): Unit = listenOnce(tags[i], preferOffline, onListening, expect, onHearing) { heard ->
            val instantNoMatch = heard.errorCode == SpeechRecognizer.ERROR_NO_MATCH &&
                heard.alternatives.isEmpty() && heard.latencyMs in -1L..INSTANT_MS
            // A phone without this kind of English may have another one. A busy microphone is free again a moment later.
            val tryNext = instantNoMatch || heard.errorCode in RETRY
            if (tryNext && i + 1 < tags.size && i < MAX_RETRIES) attempt(i + 1) else onResult(heard)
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
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        endOfSpeechAt = 0L

        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { onListening() }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { endOfSpeechAt = System.currentTimeMillis() }
            override fun onPartialResults(partialResults: Bundle?) {
                val words = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (words.isNotBlank()) { soFar = words; onHearing(words) }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onError(error: Int) {
                // Some phones show the word while listening and then end with "no match". The word was heard, so it counts.
                onResult(if (soFar.isNotBlank()) Heard(listOf(soFar), latency(), null) else Heard(emptyList(), latency(), error))
                // onResult may have started a retry with a new recognizer; only close our own.
                if (recognizer === r) cancel()
            }

            override fun onResults(results: Bundle?) {
                val list = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    .orEmpty().filter { it.isNotBlank() }.ifEmpty { listOf(soFar).filter { it.isNotBlank() } }
                onResult(Heard(list, latency(), if (list.isEmpty()) SpeechRecognizer.ERROR_NO_MATCH else null))
                if (recognizer === r) cancel()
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
        r.startListening(intent)
    }

    private companion object {
        const val INSTANT_MS = 600L
        const val MAX_RETRIES = 2
        /** ERROR_CLIENT, ERROR_RECOGNIZER_BUSY, ERROR_LANGUAGE_NOT_SUPPORTED and ERROR_LANGUAGE_UNAVAILABLE. */
        val RETRY = setOf(5, 8, 12, 13)
    }

    fun cancel() {
        recognizer?.apply { cancel(); destroy() }
        recognizer = null
    }
}
