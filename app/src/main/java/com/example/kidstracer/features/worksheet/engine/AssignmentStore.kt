package com.example.kidstracer.features.worksheet.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Saves named custom assignments ("Week 3 spellings") in SharedPreferences. */
class AssignmentStore(context: Context) {
    private val prefs = context.getSharedPreferences("worksheet_assignments", Context.MODE_PRIVATE)

    fun all(): List<AssignmentSpec> = decode(prefs.getString(KEY, null))

    /** Saves [spec] under its title, replacing an existing one with the same title. */
    fun save(spec: AssignmentSpec) {
        val list = all().filterNot { it.title.equals(spec.title, ignoreCase = true) } + spec
        prefs.edit().putString(KEY, encode(list)).apply()
    }

    fun delete(title: String) {
        val list = all().filterNot { it.title.equals(title, ignoreCase = true) }
        prefs.edit().putString(KEY, encode(list)).apply()
    }

    companion object {
        private const val KEY = "assignments_v1"

        fun encode(list: List<AssignmentSpec>): String = JSONArray().also { arr ->
            list.forEach { s ->
                arr.put(JSONObject().apply {
                    put("title", s.title)
                    put("input", s.input)
                    put("case", s.caseMode.name)
                    put("ruling", s.ruling.name)
                    put("trace", s.traceRows)
                    put("blank", s.blankRows)
                    put("repeats", s.repeats)
                    put("cue", s.showWordCue)
                    put("name", s.showNameLine)
                    put("dots", s.dotted)
                    if (s.workId.isNotEmpty()) put("work", s.workId)
                })
            }
        }.toString()

        fun decode(json: String?): List<AssignmentSpec> {
            if (json.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(json)
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    AssignmentSpec(
                        title = o.getString("title"),
                        input = o.getString("input"),
                        caseMode = runCatching { CaseMode.valueOf(o.getString("case")) }.getOrDefault(CaseMode.AS_TYPED),
                        ruling = runCatching { Ruling.valueOf(o.getString("ruling")) }.getOrDefault(Ruling.FOUR_LINE),
                        traceRows = o.optInt("trace", 2),
                        blankRows = o.optInt("blank", 1),
                        repeats = o.optInt("repeats", 3).coerceIn(1, 10),
                        showWordCue = o.optBoolean("cue", true),
                        showNameLine = o.optBoolean("name", true),
                        dotted = o.optBoolean("dots", false),
                        workId = o.optString("work", ""),
                    )
                }
            } catch (e: Exception) {
                emptyList()
            }
        }
    }
}
