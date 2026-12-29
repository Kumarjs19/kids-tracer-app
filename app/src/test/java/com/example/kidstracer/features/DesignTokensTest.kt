package com.example.kidstracer.features

import com.example.kidstracer.features.learning.Stars
import com.example.kidstracer.ui.DesignTokens as T
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignTokensTest {
    @Test fun contrastMatchesKnownValues() {
        assertEquals(21.0, T.contrast(0x000000, 0xFFFFFF), 0.01)
        assertEquals(1.0, T.contrast(T.SLATE, T.SLATE), 0.001)
    }

    @Test fun textColoursMeetWcagAaOnTheirBackgrounds() {
        // Normal text needs 4.5:1. Slate text is used on ivory, coral buttons and every subject colour.
        for (bg in listOf(T.IVORY, T.CORAL, T.READING, T.MATHS, T.SCIENCE, T.CREATIVITY, T.WHITE)) {
            assertTrue("slate on #${bg.toString(16)} = ${T.contrast(T.SLATE, bg)}", T.contrast(T.SLATE, bg) >= 4.5)
        }
        assertTrue("white on slate", T.contrast(T.WHITE, T.SLATE) >= 4.5)
        assertTrue("white on success green", T.contrast(T.WHITE, T.SUCCESS) >= 4.5)
        assertTrue("encouragement amber on white", T.contrast(T.ENCOURAGE, T.WHITE) >= 4.5)
    }

    @Test fun whiteTextOnCoralWouldFailSoButtonsUseSlate() {
        assertTrue(T.contrast(T.WHITE, T.CORAL) < 3.0)
    }

    @Test fun fadedComingSoonCardsKeepReadableText() {
        for (c in listOf(T.READING, T.MATHS, T.SCIENCE, T.CREATIVITY)) {
            val bg = T.blend(c, T.IVORY, T.COMING_SOON_ALPHA)
            assertTrue("slate on faded #${c.toString(16)} = ${T.contrast(T.SLATE, bg)}", T.contrast(T.SLATE, bg) >= 4.5)
        }
        assertEquals(0xFFFFFF, T.blend(0xFFFFFF, 0x000000, 1.0))
        assertEquals(0x000000, T.blend(0xFFFFFF, 0x000000, 0.0))
    }

    @Test fun starsAndWarningsCanBeSeenOnEveryTile() {
        for (bg in T.TILES + T.WHITE + T.IVORY) for (star in listOf(T.STAR, T.STAR_TO_COME)) assertTrue("star on #${bg.toString(16)} = ${T.contrast(star, bg)}", T.contrast(star, bg) >= if (star == T.STAR || bg != 0x81C784) 4.5 else 3.0)
        assertTrue("warning", T.contrast(T.WARNING, 0xFFF3E0) >= 4.5)
    }

    @Test fun aSumInATextStaysOnOneLine() {
        assertEquals("The wide side looks at the bigger number. 5\u00A0>\u00A03 and 2\u00A0+\u00A03\u00A0=\u00A05.", com.example.kidstracer.ui.sumsWhole("The wide side looks at the bigger number. 5 > 3 and 2 + 3 = 5."))
        assertEquals("5 > 3", com.example.kidstracer.ui.sumsWhole("5 > 3"))
        assertEquals("First 6 plus 4 equals 10, then 10 minus 3 equals 7. A well-known 5 is more than 3.", com.example.kidstracer.ui.sumsSaid("First 6 + 4 = 10, then 10 − 3 = 7. A well-known 5 > 3."))
    }

    @Test fun touchTargetIsLargeEnoughForChildren() { assertTrue(T.MIN_TOUCH_DP >= 48) }

    @Test fun effortAlwaysEarnsAStarAndHelpedLessonsStillEarnMore() {
        assertEquals(3, Stars.forLesson(listOf(true, true, true), 0))
        assertEquals(2, Stars.forLesson(listOf(true, false, true), 0))
        assertEquals(2, Stars.forLesson(listOf(true, true, true), 2))
        assertEquals(1, Stars.forLesson(listOf(false, false, true), 3))
        assertEquals(1, Stars.forLesson(emptyList(), 0))
    }
}
