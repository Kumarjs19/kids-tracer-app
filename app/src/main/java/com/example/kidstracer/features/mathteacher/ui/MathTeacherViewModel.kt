package com.example.kidstracer.features.mathteacher.ui

import android.app.Application
import android.speech.SpeechRecognizer
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.kidstracer.features.mathteacher.data.*
import com.example.kidstracer.features.voice.data.PilotLanguage
import com.example.kidstracer.features.voice.data.SpeechRecognizerManager
import com.example.kidstracer.features.voice.data.TtsManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class TeacherPhase { IDLE, LISTENING, PROCESSING, SPEAKING, ERROR }

data class TeacherUiState(
    val language: PilotLanguage = PilotLanguage.ENGLISH,
    val phase: TeacherPhase = TeacherPhase.IDLE,
    val question: String = "",
    val answer: MathAnswer? = null,
    val message: String = "",
    val remaining: Int = 0,
    val dailyLimit: Int = 0,
    val recognizerAvailable: Boolean = true,
    val ttsReady: Boolean = false,
    val ttsHasLanguage: Boolean = true,
)

/**
 * Voice maths teacher. Reuses the pilot's SpeechRecognizerManager and TtsManager.
 * Nothing is persisted except the parent's settings and an anonymous install id:
 * no audio, no question history.
 */
class MathTeacherViewModel(app: Application) : AndroidViewModel(app) {

    private val tts = TtsManager(app)
    private val stt = SpeechRecognizerManager(app)
    private val store = SharedPrefsStore(app)

    val limiter = UsageLimiter(store) { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val pin = parentPin(app)
    val api = MathTeacherApi(store, InstallId.get(store))

    private var contextExpression: String? = null
    private var lastSpoken: String = ""

    private val _ui = MutableStateFlow(TeacherUiState())
    val ui: StateFlow<TeacherUiState> = _ui.asStateFlow()

    init {
        refreshUsage()
        _ui.update { it.copy(recognizerAvailable = stt.isAvailable()) }
        tts.init { ok ->
            _ui.update { it.copy(ttsReady = ok, ttsHasLanguage = ok && tts.isLanguageAvailable(it.language)) }
        }
    }

    fun refreshUsage() = _ui.update { it.copy(remaining = limiter.remaining, dailyLimit = limiter.dailyLimit) }

    fun setLanguage(l: PilotLanguage) {
        stopAll()
        _ui.update {
            it.copy(language = l, phase = TeacherPhase.IDLE, message = "",
                ttsHasLanguage = it.ttsReady && tts.isLanguageAvailable(l))
        }
    }

    /** The big microphone button. Push-to-talk: the mic is open only after this tap. */
    fun onMicTapped() {
        val s = _ui.value
        when (s.phase) {
            TeacherPhase.LISTENING -> { stt.cancel(); _ui.update { it.copy(phase = TeacherPhase.IDLE) } }
            TeacherPhase.PROCESSING -> Unit
            else -> startListening()
        }
    }

    private fun startListening() {
        val lang = _ui.value.language
        if (stt.waitsForGrownUp()) { fail(TeacherStrings.askGrownUp(lang), speak = false); return }
        if (!stt.isAvailable()) { fail(TeacherStrings.noRecognizer(lang), speak = false); return }
        if (!limiter.canAsk()) { fail(TeacherStrings.dailyLimit(lang), speak = true); return }
        tts.stop()
        _ui.update { it.copy(message = "") }
        stt.listen(
            lang = lang,
            preferOffline = true,
            onListening = { _ui.update { it.copy(phase = TeacherPhase.LISTENING) } },
            onResult = ::onHeard,
        )
    }

    private fun onHeard(h: SpeechRecognizerManager.Heard) {
        val lang = _ui.value.language
        val text = h.alternatives.firstOrNull()?.trim().orEmpty()
        if (stt.needsGrownUp(h)) { fail(TeacherStrings.askGrownUp(lang), speak = false); return }
        if (h.errorCode != null || text.isEmpty()) {
            // SpeechRecognizer.ERROR_NO_MATCH / ERROR_SPEECH_TIMEOUT are normal for small children.
            val quiet = h.errorCode == SpeechRecognizer.ERROR_NO_MATCH ||
                h.errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || h.errorCode == null
            fail(TeacherStrings.didntHear(lang), speak = quiet)
            return
        }
        sendQuestion(text)
    }

    private fun sendQuestion(text: String) {
        val lang = _ui.value.language
        limiter.record()                       // every request that leaves the phone counts
        refreshUsage()
        _ui.update { it.copy(phase = TeacherPhase.PROCESSING, question = text, message = "", answer = null) }
        viewModelScope.launch {
            api.ask(text, lang, contextExpression).fold(
                onSuccess = ::onAnswer,
                onFailure = { fail(TeacherStrings.network(lang), speak = true) },
            )
        }
    }

    private fun onAnswer(a: MathAnswer) {
        val lang = _ui.value.language
        // Never speak a calculation the app cannot reproduce itself.
        if (!AnswerValidator.check(a)) { fail(TeacherStrings.tryAgain(lang), speak = true); return }
        if (a.kind == AnswerKind.ANSWER) contextExpression = a.contextExpression
        _ui.update { it.copy(answer = a) }
        speak(a.spokenText)
    }

    private fun fail(message: String, speak: Boolean) {
        _ui.update { it.copy(phase = TeacherPhase.ERROR, message = message, answer = null) }
        if (speak) speak(message, keepPhase = true)
    }

    private fun speak(text: String, keepPhase: Boolean = false) {
        val lang = _ui.value.language
        lastSpoken = text
        if (!_ui.value.ttsReady) { _ui.update { it.copy(phase = if (keepPhase) it.phase else TeacherPhase.IDLE) }; return }
        if (!keepPhase) _ui.update { it.copy(phase = TeacherPhase.SPEAKING) }
        tts.speak(text, lang) {
            _ui.update { if (it.phase == TeacherPhase.SPEAKING) it.copy(phase = TeacherPhase.IDLE) else it }
        }
    }

    fun replay() { if (lastSpoken.isNotEmpty() && _ui.value.phase != TeacherPhase.LISTENING) speak(lastSpoken) }

    fun stopSpeaking() {
        tts.stop()
        _ui.update { if (it.phase == TeacherPhase.SPEAKING) it.copy(phase = TeacherPhase.IDLE) else it }
    }

    /** Forget the current topic so follow-ups no longer refer to the last answer. */
    fun newTopic() {
        stopAll(); contextExpression = null; lastSpoken = ""
        _ui.update { it.copy(phase = TeacherPhase.IDLE, question = "", answer = null, message = "") }
    }

    private fun stopAll() { stt.cancel(); tts.stop() }

    override fun onCleared() { stt.cancel(); tts.shutdown() }
}
