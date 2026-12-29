package com.example.kidstracer.features.feedback

import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.StrokeLibrary
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class NeatnessEdgeCasesTest {
    private val library: StrokeLibrary by lazy {
        val file = listOf("src/main/assets/kidstracer_stroke_data.json", "app/src/main/assets/kidstracer_stroke_data.json")
            .map(::File).first { it.exists() }
        StrokeLibrary.parse(file.readText())
    }

    private fun glyph(ch: Char): Glyph = library.glyph(ch)!!

    @Test fun aSingleRecordedPointIsNotConsideredWriting() {
        assertNull(Neatness.of(glyph('A'), listOf(listOf(Pt(12f, 20f)))))
    }

    @Test fun multipleOnePointDragsStillDoNotFormAStroke() {
        assertNull(Neatness.of(glyph('A'), listOf(listOf(Pt(12f, 20f)), listOf(Pt(24f, 30f)))))
    }
}
