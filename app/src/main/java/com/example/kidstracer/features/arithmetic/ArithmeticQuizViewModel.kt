package com.example.kidstracer.features.arithmetic

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.voice.data.NumberParser
import com.example.kidstracer.features.voice.data.PilotLanguage
import com.example.kidstracer.features.voice.data.SpeechRecognizerManager
import com.example.kidstracer.features.voice.data.TtsManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class QuizPhase { SETUP, RUNNING, DONE }

data class ArithmeticUi(
    val phase: QuizPhase = QuizPhase.SETUP,
    val language: PilotLanguage = PilotLanguage.ENGLISH,
    val ops: Set<Op> = setOf(Op.ADD, Op.SUB),
    val level: Level = Level.L1,
    val count: Int = 10,
    val question: Question? = null,
    val index: Int = 0,
    val typed: String = "",
    val listening: Boolean = false,
    val heard: String = "",
    val message: String = "",
    val scores: List<OpScore> = emptyList(),
    val stars: Int = 0,
    val studentName: String = "",
)

/**
 * Voice (and keypad) arithmetic quiz: add, subtract, multiply, divide.
 * Questions and answers are produced and checked by [QuizSession] (plain integer maths).
 * The microphone opens only while the child taps the mic button.
 */
class ArithmeticQuizViewModel(app: Application, private val kept: SavedStateHandle) : AndroidViewModel(app) {
    private val tts = TtsManager(app)
    private val stt = SpeechRecognizerManager(app)
    private val progress = ProgressRepository(SharedPrefsStore(app))
    private val voiceLog = VoiceAttemptLog(SharedPrefsStore(app))
    private val device = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
    private var session: QuizSession? = null

    private val _ui = MutableStateFlow(ArithmeticUi(studentName = progress.current().name))
    val ui: StateFlow<ArithmeticUi> = _ui.asStateFlow()

    init {
        tts.init { }
        // The phone may have closed the app in the middle of a quiz: the same question is asked again.
        QuizSession.of(kept.get<IntArray>(KEPT))?.let { ses ->
            session = ses
            _ui.update { it.copy(
                phase = QuizPhase.RUNNING, ops = ses.config.ops, level = ses.config.level, count = ses.config.questions, question = ses.current, index = ses.index,
                language = PilotLanguage.values().firstOrNull { l -> l.name == kept.get<String>(KEPT_LANGUAGE) } ?: it.language,
            ) }
        }
    }

    private fun keep() { kept[KEPT] = session?.takeUnless { it.finished }?.save(); kept[KEPT_LANGUAGE] = _ui.value.language.name }

    val recognizerAvailable: Boolean get() = stt.isAvailable()
    /** Speaking works on this phone only after a grown-up has allowed it. */
    val micWaitsForGrownUp: Boolean get() = stt.waitsForGrownUp()

    fun setLanguage(l: PilotLanguage) = _ui.update { it.copy(language = l) }
    fun setLevel(l: Level) = _ui.update { it.copy(level = l) }
    fun setCount(n: Int) = _ui.update { it.copy(count = n) }
    fun toggleOp(op: Op) = _ui.update {
        val next = if (op in it.ops) it.ops - op else it.ops + op
        if (next.isEmpty()) it else it.copy(ops = next)
    }

    fun start() {
        val s = _ui.value
        session = QuizSession(QuizConfig(s.ops, s.level, s.count))
        _ui.update { it.copy(phase = QuizPhase.RUNNING, typed = "", heard = "", message = "", studentName = progress.current().name) }
        showQuestion()
    }

    private fun showQuestion() {
        val ses = session ?: return
        keep()
        _ui.update { it.copy(question = ses.current, index = ses.index, typed = "", heard = "") }
        speakQuestion()
    }

    fun speakQuestion() {
        val q = session?.current ?: return
        stt.cancel()
        val l = _ui.value.language
        tts.speak(if (l == PilotLanguage.KANNADA) SpokenQuestion.kannada(q) else SpokenQuestion.english(q), l)
    }

    fun typeDigit(d: Int) = _ui.update { if (it.typed.length >= 4) it else it.copy(typed = it.typed + d) }
    fun backspace() = _ui.update { it.copy(typed = it.typed.dropLast(1)) }

    fun submitTyped() {
        val n = _ui.value.typed.toIntOrNull() ?: return
        submit(n)
    }

    fun startListening() {
        if (session == null) return
        tts.stop()
        val l = _ui.value.language
        stt.listen(l, preferOffline = true,
            onListening = { _ui.update { it.copy(listening = true, message = "") } },
            onResult = { heard ->
                _ui.update { it.copy(listening = false) }
                val q = session?.current
                val parsed = heard.alternatives.map { NumberParser.parse(it) }
                val top = heard.alternatives.firstOrNull().orEmpty()
                if (q != null) {
                    // Kept only when a parent has turned the voice log on.
                    voiceLog.add(
                        VoiceAttempt(
                            timestampMs = System.currentTimeMillis(), device = device, language = l.tag,
                            question = "${q.a} ${q.op.symbol} ${q.b}", expected = q.answer,
                            heardTop = top, heardAll = heard.alternatives.joinToString(" | "),
                            parsedTop = parsed.firstOrNull(),
                            status = VoiceAttemptClassifier.classify(heard.alternatives, parsed, q.answer),
                            latencyMs = heard.latencyMs, errorCode = heard.errorCode,
                        )
                    )
                }
                val understood = parsed.firstOrNull { it != null }
                _ui.update { it.copy(heard = if (top.isEmpty()) "" else if (understood != null) "$top  →  $understood" else "$top  →  (not a number)") }
                when {
                    q == null -> Unit
                    stt.needsGrownUp(heard) -> say(if (l == PilotLanguage.KANNADA) "ಈ ಫೋನ್ ಇನ್ನೂ ಮಾತು ಕೇಳುವುದಿಲ್ಲ. ಉತ್ತರ ಟೈಪ್ ಮಾಡಿ" else "This phone can't listen yet. Type the answer.", false)
                    heard.alternatives.isEmpty() -> say(if (l == PilotLanguage.KANNADA) "ಕೇಳಿಸಲಿಲ್ಲ, ಮತ್ತೆ ಹೇಳಿ ಅಥವಾ ಟೈಪ್ ಮಾಡಿ" else "I didn't hear that. Tap the mic again, or type the answer.", false)
                    // Any of the recogniser's guesses matching counts: speech engines often rank them oddly.
                    parsed.any { it == q.answer } -> submit(q.answer)
                    else -> submit(parsed.firstOrNull())
                }
            })
    }

    fun stopListening() {
        stt.cancel()
        _ui.update { it.copy(listening = false) }
    }

    private fun submit(answer: Int?) {
        val ses = session ?: return
        if (ses.finished) return
        val l = _ui.value.language
        val q = ses.current
        when (ses.submit(answer)) {
            Verdict.CORRECT -> say(if (l == PilotLanguage.KANNADA) "ಭೇಷ್!" else "Great job!", true)
            Verdict.TRY_AGAIN -> {
                keep()
                _ui.update { it.copy(typed = "") }
                say(if (l == PilotLanguage.KANNADA) "ಇನ್ನೊಂದು ಬಾರಿ ಪ್ರಯತ್ನಿಸಿ" else "Not quite. Try once more!", false)
                return
            }
            Verdict.REVEALED -> say(SpokenQuestion.reveal(q, l == PilotLanguage.KANNADA), false)
        }
        afterQuestion()
    }

    fun skip() {
        val ses = session ?: return
        val q = ses.current
        val l = _ui.value.language
        ses.skip()
        say(SpokenQuestion.reveal(q, l == PilotLanguage.KANNADA), false)
        afterQuestion()
    }

    private fun afterQuestion() {
        val ses = session ?: return
        if (ses.finished) {
            keep()
            ses.scores().forEach { progress.record(Activity.QUIZ, it.op.name, it.correct, it.total) }
            _ui.update { it.copy(phase = QuizPhase.DONE, scores = ses.scores(), stars = ses.stars(), question = null) }
        } else showQuestion()
    }

    private fun say(text: String, spoken: Boolean) {
        _ui.update { it.copy(message = text) }
        if (spoken) tts.speak(text, _ui.value.language)
    }

    fun backToSetup() {
        stt.cancel(); tts.stop()
        session = null; keep()
        _ui.update { it.copy(phase = QuizPhase.SETUP, question = null, message = "") }
    }

    override fun onCleared() {
        stt.cancel(); tts.shutdown()
    }

    private companion object { const val KEPT = "quiz"; const val KEPT_LANGUAGE = "quiz_language" }
}
