package com.example.kidstracer.features.worksheet

import com.example.kidstracer.features.worksheet.data.CompositeGlyphLibrary
import com.example.kidstracer.features.worksheet.data.CursiveGlyphs
import com.example.kidstracer.features.worksheet.data.Segment
import com.example.kidstracer.features.worksheet.data.StrokeLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class JoinedWordEdgeCasesTest {
    @Test fun aMaximumLengthLowercaseWordRemainsOneContinuousLine() {
        fun asset(name: String) = listOf("src/main/assets/$name", "app/src/main/assets/$name")
            .map(::File).first { it.exists() }.readText()
        val print = StrokeLibrary.parse(asset("kidstracer_stroke_data.json"))
        val cursive = StrokeLibrary.parse(asset("kidstracer_cursive_stroke_data.json"))
        val library = CompositeGlyphLibrary(print, CursiveGlyphs.remap(cursive))
        val input = "abcdefghijkl"
        val glyphs = library.shapes(input.map { CursiveGlyphs.charFor(it)!! }.joinToString(""))

        assertEquals(1, glyphs.size)
        val baseline = glyphs.single().strokes.first()
        assertEquals(1, baseline.segments.count { it is Segment.MoveTo })
        assertTrue(baseline.polyline.zipWithNext().all { (a, b) -> kotlin.math.abs(a.x - b.x) < 15f })
        assertTrue(baseline.end.x > baseline.start.x)
    }
}
