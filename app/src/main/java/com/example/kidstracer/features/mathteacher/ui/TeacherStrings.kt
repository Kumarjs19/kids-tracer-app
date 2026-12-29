package com.example.kidstracer.features.mathteacher.ui

import com.example.kidstracer.features.voice.data.PilotLanguage

/** Fixed child-facing messages for situations where the server is not involved. */
object TeacherStrings {
    private fun t(l: PilotLanguage, en: String, kn: String) = if (l == PilotLanguage.KANNADA) kn else en

    fun greeting(l: PilotLanguage) = t(l, "Tap the microphone and ask me a maths question!",
        "ಮೈಕ್ರೊಫೋನ್ ಒತ್ತಿ, ನನಗೆ ಗಣಿತದ ಪ್ರಶ್ನೆ ಕೇಳಿ!")
    fun listening(l: PilotLanguage) = t(l, "I am listening…", "ನಾನು ಕೇಳುತ್ತಿದ್ದೇನೆ…")
    fun thinking(l: PilotLanguage) = t(l, "Let me think…", "ನಾನು ಯೋಚಿಸುತ್ತಿದ್ದೇನೆ…")
    fun speaking(l: PilotLanguage) = t(l, "Listen to the answer", "ಉತ್ತರ ಕೇಳಿ")
    fun didntHear(l: PilotLanguage) = t(l, "I did not hear you. Tap the microphone and try again.",
        "ನನಗೆ ಕೇಳಿಸಲಿಲ್ಲ. ಮೈಕ್ರೊಫೋನ್ ಒತ್ತಿ ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಿ.")
    fun network(l: PilotLanguage) = t(l, "I cannot reach my maths brain right now. Please ask a grown-up to check the internet.",
        "ನನ್ನ ಗಣಿತ ಮೆದುಳನ್ನು ಈಗ ತಲುಪಲು ಆಗುತ್ತಿಲ್ಲ. ಇಂಟರ್ನೆಟ್ ನೋಡಲು ದೊಡ್ಡವರಿಗೆ ಹೇಳಿ.")
    fun tryAgain(l: PilotLanguage) = t(l, "Hmm, I am not sure about that one. Please ask me again.",
        "ಹ್ಮ್, ಇದರ ಬಗ್ಗೆ ನನಗೆ ಖಚಿತವಿಲ್ಲ. ದಯವಿಟ್ಟು ಮತ್ತೆ ಕೇಳಿ.")
    fun dailyLimit(l: PilotLanguage) = t(l, "That is all the maths questions for today. Come back tomorrow!",
        "ಇಂದಿನ ಗಣಿತ ಪ್ರಶ್ನೆಗಳು ಮುಗಿದವು. ನಾಳೆ ಮತ್ತೆ ಬನ್ನಿ!")
    fun askGrownUp(l: PilotLanguage) = t(l, "This phone cannot listen yet. A grown-up can switch it on in the Parent dashboard.",
        "ಈ ಫೋನ್ ಇನ್ನೂ ಮಾತು ಕೇಳುವುದಿಲ್ಲ. ಆನ್ ಮಾಡಲು ದೊಡ್ಡವರಿಗೆ ಹೇಳಿ.")
    fun noRecognizer(l: PilotLanguage) = t(l, "Speech recognition is not available on this phone.",
        "ಈ ಫೋನ್‌ನಲ್ಲಿ ಮಾತಿನ ಗುರುತಿಸುವಿಕೆ ಲಭ್ಯವಿಲ್ಲ.")
}
