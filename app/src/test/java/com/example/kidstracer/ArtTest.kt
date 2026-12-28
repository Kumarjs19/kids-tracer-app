package com.example.kidstracer

import com.example.kidstracer.features.worksheet.data.StrokePath
import com.example.kidstracer.ui.DesignTokens
import com.example.kidstracer.ui.art.Owl
import com.example.kidstracer.ui.art.Scenery
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtTest {
    @Test fun theOwlStaysInItsSquareWhateverItDoes() {
        for (mood in Owl.Mood.values()) for (blink in listOf(0f, .5f, 1f)) for (wings in listOf(0f, .3f, .6f, 1f)) {
            val marks = Owl.draw(mood, blink, wings)
            // The wings may reach out a little, since nothing is cut off there.
            for (p in marks.flatMap { StrokePath.flatten(it.path) }) assertTrue("$mood $blink $wings $p", p.x in -25f..125f && p.y in 0f..100f)
        }
        // A spring swings past its goal: that must not break the drawing.
        Owl.draw(Owl.Mood.CHEER, -0.1f, 1.2f)
    }

    @Test fun moodsLookDifferent() {
        assertNotEquals(Owl.draw(Owl.Mood.HAPPY), Owl.draw(Owl.Mood.THINK))
        assertNotEquals(Owl.draw(Owl.Mood.HAPPY), Owl.draw(Owl.Mood.CHEER))
        assertNotEquals(Owl.draw(Owl.Mood.HAPPY), Owl.draw(Owl.Mood.HAPPY, blink = 1f))
    }

    @Test fun everySceneryFillsItsSpaceAndTheTitleCanBeReadOnTheHomeSky() {
        for (place in Scenery.Place.values()) {
            val first = StrokePath.flatten(Scenery.draw(place).first().path)
            assertTrue(first.minOf { it.x } == 0f && first.maxOf { it.x } == 100f && first.maxOf { it.y } == 60f)
        }
        assertTrue(DesignTokens.contrast(DesignTokens.SLATE, Scenery.Place.HOME.sky) >= 4.5)
        assertTrue(DesignTokens.contrast(DesignTokens.SLATE, 0xFFFFFF) >= 4.5)
    }
}
