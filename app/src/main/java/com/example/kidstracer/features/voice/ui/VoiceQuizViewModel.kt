package com.example.kidstracer.features.voice.ui

import android.os.Build
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.kidstracer.features.voice.data.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.random.Random

enum class VoicePhase { IDLE, SPEAKING, READY, LISTENING, RESULT }

data class VoiceQuizUiState(
    val language: PilotLanguage = PilotLanguage.ENGLISH,
    val preferOffline: Boolean = false,
    val speakerTag: String = "",
    val question: AdditionQuestion? = null,
    val questionText: String = "",
    val phase: VoicePhase = VoicePhase.IDLE,
    val lastHeard: String = "",
    val lastParsed: Int? = null,
    val lastCorrect: Boolean? = null,
    val lastError: Int? = null,
    val recognizerAvailable: Boolean = true,
    val ttsReady: Boolean = false,
    val ttsHasLanguage: Boolean = true,
    val trials: Int = 0,
    val correctCount: Int = 0,
    val medianLatencyMs: Long? = null,
)

class VoiceQuizViewModel(app: Application) : AndroidViewModel(app) {

    private val tts = TtsManager(app)
    private val stt = SpeechRecognizerManager(app)
    private val logger = PilotLogger()

    private val _ui = MutableStateFlow(VoiceQuizUiState())
    val ui: StateFlow<VoiceQuizUiState> = _ui.asStateFlow()

    private val device = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"

    init {
        _ui.update { it.copy(recognizerAvailable = stt.isAvailable()) }
        tts.init { ok ->
            _ui.update {
                it.copy(ttsReady = ok, ttsHasLanguage = ok && tts.isLanguageAvailable(it.language))
            }
        }
    }

    fun setLanguage(l: PilotLanguage) {
        stt.cancel(); tts.stop()
        _ui.update {
            it.copy(
                language = l, phase = VoicePhase.IDLE, question = null,
                ttsHasLanguage = it.ttsReady && tts.isLanguageAvailable(l)
            )
        }
    }

    fun setPreferOffline(v: Boolean) = _ui.update { it.copy(preferOffline = v) }
    fun setSpeaker(s: String) = _ui.update { it.copy(speakerTag = s) }

    fun nextQuestion() {
        stt.cancel()
        val a = Random.nextInt(0, 6)
        val b = Random.nextInt(0, 6)
        val q = AdditionQuestion(a, b)
        val text = questionText(q, _ui.value.language)
        _ui.update {
            it.copy(question = q, questionText = text, phase = VoicePhase.SPEAKING,
                lastHeard = "", lastParsed = null, lastCorrect = null, lastError = null)
        }
        speakQuestion()
    }

    fun replay() {
        if (_ui.value.question == null) return
        stt.cancel()
        _ui.update { it.copy(phase = VoicePhase.SPEAKING) }
        speakQuestion()
    }

    private fun speakQuestion() {
        val s = _ui.value
        tts.speak(s.questionText, s.language) {
            _ui.update { st -> if (st.phase == VoicePhase.SPEAKING) st.copy(phase = VoicePhase.READY) else st }
        }
    }

    /** Push-to-talk: mic opens only here, and closes on result, error or stop. */
    fun startListening() {
        val s = _ui.value
        val q = s.question ?: return
        if (s.phase != VoicePhase.READY && s.phase != VoicePhase.RESULT) return
        tts.stop()
        stt.listen(
            lang = s.language,
            preferOffline = s.preferOffline,
            onListening = { _ui.update { it.copy(phase = VoicePhase.LISTENING) } },
            onResult = { heard -> handleResult(q, heard) },
        )
    }

    fun stopListening() {
        stt.cancel()
        _ui.update { if (it.phase == VoicePhase.LISTENING) it.copy(phase = VoicePhase.READY) else it }
    }

    private fun handleResult(q: AdditionQuestion, heard: SpeechRecognizerManager.Heard) {
        val s = _ui.value
        // Accept the answer if ANY alternative parses to the right number; log the top one.
        val parsedAll = heard.alternatives.map { NumberParser.parse(it) }
        val parsedTop = parsedAll.firstOrNull()
        val correct = parsedAll.any { it == q.answer }

        logger.add(
            TrialResult(
                timestampMs = System.currentTimeMillis(),
                device = device,
                language = s.language.tag,
                preferOffline = s.preferOffline,
                question = "${q.a}+${q.b}",
                expected = q.answer,
                heardTop = heard.alternatives.firstOrNull().orEmpty(),
                heardAll = heard.alternatives.joinToString(" | "),
                parsedAnswer = parsedTop,
                correct = correct,
                recognitionLatencyMs = heard.latencyMs,
                errorCode = heard.errorCode,
                speaker = s.speakerTag,
            )
        )

        val all = logger.all()
        val latencies = all.map { it.recognitionLatencyMs }.filter { it >= 0 }.sorted()
        _ui.update {
            it.copy(
                phase = VoicePhase.RESULT,
                lastHeard = heard.alternatives.firstOrNull().orEmpty(),
                lastParsed = parsedTop,
                lastCorrect = correct,
                lastError = heard.errorCode,
                trials = all.size,
                correctCount = all.count { r -> r.correct },
                medianLatencyMs = latencies.getOrNull(latencies.size / 2),
            )
        }
        val feedback = if (correct) feedbackText(true, s.language) else feedbackText(false, s.language)
        tts.speak(feedback, s.language)
    }

    fun csv(): String = logger.toCsv()
    fun clearLog() {
        logger.clear()
        _ui.update { it.copy(trials = 0, correctCount = 0, medianLatencyMs = null) }
    }

    override fun onCleared() {
        stt.cancel(); tts.shutdown()
    }

    // ── spoken text ─────────────────────────────────────────────────────────
    private val enWords = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten")
    private val knWords = listOf("ಸೊನ್ನೆ", "ಒಂದು", "ಎರಡು", "ಮೂರು", "ನಾಲ್ಕು", "ಐದು", "ಆರು", "ಏಳು", "ಎಂಟು", "ಒಂಬತ್ತು", "ಹತ್ತು")

    private fun questionText(q: AdditionQuestion, l: PilotLanguage) = when (l) {
        PilotLanguage.ENGLISH -> "What is ${enWords[q.a]} plus ${enWords[q.b]}?"
        PilotLanguage.KANNADA -> "${knWords[q.a]} ಮತ್ತು ${knWords[q.b]} ಕೂಡಿದರೆ ಎಷ್ಟು?"
    }

    private fun feedbackText(correct: Boolean, l: PilotLanguage) = when (l) {
        PilotLanguage.ENGLISH -> if (correct) "Great job!" else "Nice try! Let's try another one."
        PilotLanguage.KANNADA -> if (correct) "ಭೇಷ್! ಸರಿಯಾದ ಉತ್ತರ!" else "ಪರವಾಗಿಲ್ಲ! ಇನ್ನೊಂದು ಪ್ರಯತ್ನಿಸೋಣ."
    }
}
