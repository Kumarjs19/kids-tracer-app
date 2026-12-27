package com.example.kidstracer.features.mathteacher.data

import com.example.kidstracer.BuildConfig
import com.example.kidstracer.features.voice.data.PilotLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Talks to the Kids Tracer maths backend. The app never holds an AI key: it sends only the
 * recognised question text, the language and the previous expression (no name, no audio).
 */
class MathTeacherApi(
    private val store: KeyValueStore,
    private val installId: String,
) {
    /** Parents can point the app at another server (e.g. a laptop on home Wi-Fi) for testing. */
    var baseUrl: String
        get() = store.getString(K_URL) ?: BuildConfig.MATH_API_BASE_URL
        set(v) = store.putString(K_URL, v.trim().trimEnd('/'))

    suspend fun ask(text: String, lang: PilotLanguage, contextExpression: String?): Result<MathAnswer> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().apply {
                    put("text", text.take(200))
                    put("language", if (lang == PilotLanguage.KANNADA) "kn" else "en")
                    if (contextExpression != null) {
                        put("context", JSONObject().put("expression", contextExpression))
                    }
                }.toString()

                val conn = (URL("$baseUrl/v1/math/ask").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 8_000
                    readTimeout = 15_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("X-Install-Id", installId)
                }
                try {
                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
                    val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    check(text.length <= 64_000) { "response too large" }
                    MathResponseParser.parse(text)
                } finally {
                    conn.disconnect()
                }
            }
        }

    private companion object {
        const val K_URL = "server_url"
    }
}
