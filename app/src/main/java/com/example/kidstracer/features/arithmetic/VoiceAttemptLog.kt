package com.example.kidstracer.features.arithmetic

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject

/** How a spoken answer turned out, so a log reader can separate recogniser faults from wrong answers. */
enum class HeardStatus {
    /** Some recogniser guess parsed to the expected number. */
    MATCH,
    /** Heard and understood as a number, but not the expected one (a real wrong answer, or a mis-hearing). */
    WRONG,
    /** Words were heard but none could be read as a number: a candidate gap in the number parser. */
    UNPARSED,
    /** The recogniser returned nothing (error, silence, instant no-match). */
    NO_SPEECH,
}

/** One spoken answer, whether or not it matched. */
data class VoiceAttempt(
    val timestampMs: Long,
    val device: String,
    val language: String,
    val question: String,
    val expected: Int,
    val heardTop: String,
    val heardAll: String,
    val parsedTop: Int?,
    val status: HeardStatus,
    val latencyMs: Long,
    val errorCode: Int?,
)

object VoiceAttemptClassifier {
    fun classify(alternatives: List<String>, parsed: List<Int?>, expected: Int): HeardStatus = when {
        alternatives.isEmpty() -> HeardStatus.NO_SPEECH
        parsed.any { it == expected } -> HeardStatus.MATCH
        parsed.all { it == null } -> HeardStatus.UNPARSED
        else -> HeardStatus.WRONG
    }
}

/**
 * Keeps what the phone heard, as text and never as sound, so mishearings can be studied. Off until a parent turns it on.
 * Persisted as JSON in [store] and capped at [MAX] rows, oldest dropped first.
 */
class VoiceAttemptLog(private val store: KeyValueStore) {
    fun all(): List<VoiceAttempt> = decode(store.getString(KEY))

    var enabled: Boolean
        get() = store.getInt(KEY_ON, 0) == 1
        set(v) = store.putInt(KEY_ON, if (v) 1 else 0)

    /** Does nothing unless a parent has turned the log on. */
    fun add(a: VoiceAttempt) {
        if (!enabled) return
        store.putString(KEY, encode((all() + a).takeLast(MAX)))
    }

    fun clear() = store.putString(KEY, "[]")

    fun count(): Int = all().size

    fun toCsv(): String {
        val header = "timestamp,device,language,question,expected,heardTop,heardAll,parsedTop,status,latencyMs,errorCode"
        val body = all().joinToString("\n") { r ->
            listOf(
                r.timestampMs, esc(r.device), r.language, esc(r.question), r.expected,
                esc(r.heardTop), esc(r.heardAll), r.parsedTop ?: "", r.status.name, r.latencyMs, r.errorCode ?: "",
            ).joinToString(",")
        }
        return if (body.isEmpty()) header else "$header\n$body"
    }

    private fun esc(s: String) = "\"" + s.replace("\"", "\"\"").replace("\n", " ") + "\""

    private fun encode(list: List<VoiceAttempt>): String {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(JSONObject().apply {
                put("t", a.timestampMs); put("d", a.device); put("l", a.language); put("q", a.question)
                put("e", a.expected); put("ht", a.heardTop); put("ha", a.heardAll)
                put("s", a.status.name); put("lat", a.latencyMs)
                if (a.parsedTop != null) put("p", a.parsedTop)
                if (a.errorCode != null) put("err", a.errorCode)
            })
        }
        return arr.toString()
    }

    private fun decode(json: String?): List<VoiceAttempt> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { i ->
                try {
                    val o = arr.getJSONObject(i)
                    VoiceAttempt(
                        timestampMs = o.getLong("t"), device = o.getString("d"), language = o.getString("l"),
                        question = o.getString("q"), expected = o.getInt("e"),
                        heardTop = o.getString("ht"), heardAll = o.getString("ha"),
                        parsedTop = if (o.has("p")) o.getInt("p") else null,
                        status = HeardStatus.valueOf(o.getString("s")), latencyMs = o.getLong("lat"),
                        errorCode = if (o.has("err")) o.getInt("err") else null,
                    )
                } catch (e: Exception) { null }
            }
        } catch (e: Exception) { emptyList() }
    }

    companion object {
        private const val KEY = "voice_attempt_log"
        private const val KEY_ON = "voice_attempt_log_on"
        const val MAX = 2000
    }
}
