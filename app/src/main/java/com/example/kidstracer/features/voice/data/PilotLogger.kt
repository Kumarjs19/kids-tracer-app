package com.example.kidstracer.features.voice.data

/** In-memory log of trials for the current run, exportable as CSV text. */
class PilotLogger {
    private val rows = mutableListOf<TrialResult>()

    fun add(r: TrialResult) { rows += r }
    fun all(): List<TrialResult> = rows.toList()
    fun clear() = rows.clear()

    fun toCsv(): String {
        val header = "timestamp,device,language,preferOffline,speaker,question,expected," +
            "heardTop,heardAll,parsed,correct,latencyMs,errorCode"
        val body = rows.joinToString("\n") { r ->
            listOf(
                r.timestampMs, esc(r.device), r.language, r.preferOffline, esc(r.speaker),
                esc(r.question), r.expected, esc(r.heardTop), esc(r.heardAll),
                r.parsedAnswer ?: "", r.correct, r.recognitionLatencyMs, r.errorCode ?: ""
            ).joinToString(",")
        }
        return "$header\n$body"
    }

    private fun esc(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
}
