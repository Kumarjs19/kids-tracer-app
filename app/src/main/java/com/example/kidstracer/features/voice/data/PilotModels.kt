package com.example.kidstracer.features.voice.data

/** Languages under test in the voice feasibility pilot. */
enum class PilotLanguage(val tag: String, val label: String, val fallbackTags: List<String> = emptyList()) {
    // The pilot log showed en-IN returning "no match" instantly on a Galaxy S24 Ultra, so
    // English retries once with other English variants before giving up.
    ENGLISH("en-IN", "English", listOf("en-US", "en-GB")),
    KANNADA("kn-IN", "ಕನ್ನಡ"),
}

/** One quiz question: a + b, answer is always 0..10 for the pilot. */
data class AdditionQuestion(val a: Int, val b: Int) {
    val answer: Int get() = a + b
}

/** One row of pilot evidence. Exported as CSV. */
data class TrialResult(
    val timestampMs: Long,
    val device: String,
    val language: String,
    val preferOffline: Boolean,
    val question: String,
    val expected: Int,
    val heardTop: String,
    val heardAll: String,
    val parsedAnswer: Int?,
    val correct: Boolean,
    val recognitionLatencyMs: Long,   // end of child's speech -> result delivered
    val errorCode: Int?,              // SpeechRecognizer.ERROR_* or null
    val speaker: String = "",         // free-text tag, e.g. "child A, age 5"
)
