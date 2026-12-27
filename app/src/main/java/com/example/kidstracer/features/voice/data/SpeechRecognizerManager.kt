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

    fun listen(
        lang: PilotLanguage,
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
                cancel()
            }

            override fun onResults(results: Bundle?) {
                val list = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    .orEmpty()
                onResult(Heard(list, latency(), null))
                cancel()
            }

            private fun latency(): Long =
                if (endOfSpeechAt == 0L) -1L else System.currentTimeMillis() - endOfSpeechAt
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.tag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang.tag)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        r.startListening(intent)
    }

    fun cancel() {
        recognizer?.apply { cancel(); destroy() }
        recognizer = null
    }
}
