package com.example.kidstracer.features.voice.data

import android.content.Context
import android.content.Intent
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
        onResult: (Heard) -> Unit,
    ) {
        val tags = listOf(lang.tag) + lang.fallbackTags
        fun attempt(i: Int): Unit = listenOnce(tags[i], preferOffline, onListening) { heard ->
            val instantNoMatch = heard.errorCode == SpeechRecognizer.ERROR_NO_MATCH &&
                heard.alternatives.isEmpty() && heard.latencyMs in -1L..INSTANT_MS
            if (instantNoMatch && i + 1 < tags.size && i < MAX_RETRIES) attempt(i + 1) else onResult(heard)
        }
        attempt(0)
    }

    private fun listenOnce(
        tag: String,
        preferOffline: Boolean,
        onListening: () -> Unit,
        onResult: (Heard) -> Unit,
    ) {
        cancel()
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        endOfSpeechAt = 0L

        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { onListening() }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { endOfSpeechAt = System.currentTimeMillis() }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onError(error: Int) {
                onResult(Heard(emptyList(), latency(), error))
                // onResult may have started a retry with a new recognizer; only close our own.
                if (recognizer === r) cancel()
            }

            override fun onResults(results: Bundle?) {
                val list = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    .orEmpty()
                onResult(Heard(list, latency(), null))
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
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            // Children answer with one short word; give them time to start and don't cut them off.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2500L)
        }
        r.startListening(intent)
    }

    private companion object {
        const val INSTANT_MS = 600L
        const val MAX_RETRIES = 2
    }

    fun cancel() {
        recognizer?.apply { cancel(); destroy() }
        recognizer = null
    }
}
