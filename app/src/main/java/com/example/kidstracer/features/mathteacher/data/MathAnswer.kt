package com.example.kidstracer.features.mathteacher.data

import org.json.JSONObject

enum class AnswerKind { ANSWER, NUMBER, REDIRECT, LIMIT, ERROR }

/** What the backend returns for one maths question. */
data class MathAnswer(
    val kind: AnswerKind,
    val spokenText: String,
    val answerText: String,
    val expression: String?,
    val result: Int?,
    val remainder: Int?,
    val steps: List<String>,
    val contextExpression: String?,
    val source: String,
)

object MathResponseParser {
    /** Throws IllegalArgumentException on anything unexpected; callers treat that as an error. */
    fun parse(json: String): MathAnswer {
        val o = JSONObject(json)
        val kind = when (o.getString("kind")) {
            "answer" -> AnswerKind.ANSWER
            "number" -> AnswerKind.NUMBER
            "redirect" -> AnswerKind.REDIRECT
            "limit" -> AnswerKind.LIMIT
            "error" -> AnswerKind.ERROR
            else -> throw IllegalArgumentException("unknown kind")
        }
        val spoken = o.getString("spoken_text")
        require(spoken.isNotBlank() && spoken.length <= 1500) { "bad spoken_text" }
        val stepsArr = o.optJSONArray("steps")
        val steps = (0 until (stepsArr?.length() ?: 0)).map { stepsArr!!.getString(it) }
        return MathAnswer(
            kind = kind,
            spokenText = spoken,
            answerText = o.optString("answer_text", ""),
            expression = o.optStringOrNull("expression"),
            result = o.optIntOrNull("result"),
            remainder = o.optIntOrNull("remainder"),
            steps = steps,
            contextExpression = o.optJSONObject("context")?.optStringOrNull("expression"),
            source = o.optString("source", ""),
        )
    }

    private fun JSONObject.optStringOrNull(k: String): String? =
        if (isNull(k) || !has(k)) null else getString(k)

    private fun JSONObject.optIntOrNull(k: String): Int? =
        if (isNull(k) || !has(k)) null else getInt(k)
}
