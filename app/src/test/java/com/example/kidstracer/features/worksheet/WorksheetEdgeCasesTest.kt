package com.example.kidstracer.features.worksheet

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.worksheet.data.StrokeLibrary
import com.example.kidstracer.features.worksheet.engine.AssignmentParser
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.RowKind
import com.example.kidstracer.features.worksheet.engine.SavedWork
import com.example.kidstracer.features.worksheet.engine.SheetPlanner
import com.example.kidstracer.features.worksheet.engine.StrokeProgress
import com.example.kidstracer.features.worksheet.engine.TracePosition
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WorksheetEdgeCasesTest {
    private class Store : KeyValueStore {
        val values = mutableMapOf<String, Any>()
        override fun getString(key: String) = values[key] as String?
        override fun putString(key: String, value: String) { values[key] = value }
        override fun getInt(key: String, default: Int) = values[key] as? Int ?: default
        override fun putInt(key: String, value: Int) { values[key] = value }
        override fun getLong(key: String, default: Long) = values[key] as? Long ?: default
        override fun putLong(key: String, value: Long) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
    }

    private fun library() = StrokeLibrary.parse(
        listOf("src/main/assets/kidstracer_stroke_data.json", "app/src/main/assets/kidstracer_stroke_data.json")
            .map(::File).first { it.exists() }.readText()
    )

    @Test fun parserAcceptsItsExactWordLimitAndReportsLongOrKannadaTokens() {
        val exactLimit = "abcdefghijkl"
        val tooLong = "abcdefghijklm"
        val veryLong = "a".repeat(10_000)
        val result = AssignmentParser.parse("$exactLimit $tooLong $veryLong ಅ")

        assertEquals(listOf(exactLimit), result.items)
        assertTrue(result.warnings.any { tooLong in it })
        assertTrue(result.warnings.any { "is longer than" in it && veryLong.take(20) in it })
        assertTrue(result.warnings.any { "Kannada" in it })
        assertTrue(AssignmentParser.parse("").items.isEmpty())
    }

    @Test fun plannerClampsTraceAndBlankRowsToTheirSupportedBounds() {
        val planner = SheetPlanner(library())

        val manyTraceRows = planner.plan(AssignmentSpec(input = "A", traceRows = Int.MAX_VALUE, blankRows = -1))
        assertEquals(8, manyTraceRows.pages.flatMap { it.rows }.count { it.kind == RowKind.TRACE })
        assertEquals(0, manyTraceRows.pages.flatMap { it.rows }.count { it.kind == RowKind.BLANK })

        val manyBlankRows = planner.plan(AssignmentSpec(input = "A", traceRows = Int.MIN_VALUE, blankRows = Int.MAX_VALUE))
        assertEquals(0, manyBlankRows.pages.flatMap { it.rows }.count { it.kind == RowKind.TRACE })
        assertEquals(8, manyBlankRows.pages.flatMap { it.rows }.count { it.kind == RowKind.BLANK })
    }

    @Test fun savedWorkSkipsOneDamagedEntryWithoutLosingNeighboringWork() {
        val store = Store()
        val spec = AssignmentSpec(title = "First", input = "A")
        SavedWork(store).savePosition("kid", spec, TracePosition(0, 0, 1))
        val saved = JSONArray(store.getString("saved_work_v1_kid"))
        store.putString(
            "saved_work_v1_kid",
            JSONArray().put(JSONObject().put("key", "broken")).put(saved.getJSONObject(0)).toString(),
        )

        val entries = SavedWork(store).list("kid")

        assertEquals(1, entries.size)
        assertEquals(spec, entries.single().spec)
        assertEquals(TracePosition(0, 0, 1), entries.single().position)
    }

    @Test fun resumeClampsBeforeTheFirstAndAfterTheLastStroke() {
        val glyph = library().glyph('A')!!
        val progress = StrokeProgress(glyph)

        progress.resumeAt(-1)
        assertEquals(0, progress.strokeIndex)
        assertFalse(progress.isComplete)

        progress.resumeAt(Int.MAX_VALUE)
        assertEquals(glyph.strokes.size, progress.strokeIndex)
        assertTrue(progress.isComplete)
        assertEquals(1f, progress.currentFraction, 0f)
    }
}
