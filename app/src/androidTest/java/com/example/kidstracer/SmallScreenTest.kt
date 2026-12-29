package com.example.kidstracer

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.kidstracer.features.learning.Content
import com.example.kidstracer.features.learning.LessonTrail
import com.example.kidstracer.features.learning.PhonemeSounds
import com.example.kidstracer.features.learning.RecordSoundsScreen
import com.example.kidstracer.features.learning.SoundClip
import com.example.kidstracer.features.learning.TrailStop
import com.example.kidstracer.features.worksheet.ui.WorksheetScreen
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Single screens on a narrow phone and with large text, where words are the first thing to get cut. */
@RunWith(AndroidJUnit4::class)
class SmallScreenTest {
    @get:Rule val ui = createComposeRule()
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun titlesFit(fontScale: Float) {
        val content = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText())
        val stops = content.journeys.mapIndexed { i, j -> TrailStop(j, 0, 0, next = i == 0) }
        ui.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                // A phone 320 dp wide with the lesson screen's 16 dp on both sides.
                Box(Modifier.width(288.dp).verticalScroll(rememberScrollState())) { LessonTrail(place = com.example.kidstracer.ui.art.Scenery.Place.MATHS, stops = stops) {} }
            }
        }
        for (s in stops) {
            val node = ui.onNodeWithText(s.journey.title, useUnmergedTree = true)
            val at = node.getUnclippedBoundsInRoot()
            assertTrue("${s.journey.title}: ${at.left} to ${at.right}", at.left >= 0.dp && at.right <= 288.5.dp)
            val lines = ArrayList<TextLayoutResult>()
            node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(lines)
            val l = lines.single()
            assertFalse("${s.journey.title} is cut", l.hasVisualOverflow)
            for (n in 0 until l.lineCount - 1)
                assertTrue("${s.journey.title} breaks inside a word", s.journey.title[l.getLineEnd(n) - 1].let { it == ' ' || it == '-' })
        }
    }

    @Test fun trailTitlesFitOnANarrowPhone() = titlesFit(1f)
    @Test fun trailTitlesFitWithLargeText() = titlesFit(2f)

    @Test fun aRecordingThatLooksWrongHasToBeListenedToBeforeItIsShared() {
        val sounds = PhonemeSounds(context)
        try {
            sounds.save("s", SoundClip.wav(ShortArray(4410) { (it % 100 * 100).toShort() }))
            ui.setContent { RecordSoundsScreen(onBack = {}) }
            fun find(text: String) { ui.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text, substring = true)) }
            ui.onNodeWithText("Share recordings", substring = true).assertDoesNotExist()
            ui.waitUntil(15_000) { runCatching { find("Too short") }.isSuccess }
            find("I listened"); ui.onNodeWithText("I listened", substring = true).performClick()
            assertTrue(sounds.checked("s"))
            find("Share recordings (1)")
        } finally { sounds.delete("s") }
    }

    @Test fun aCursiveWordIsTypedAndTracedAsOneWord() {
        ui.setContent { WorksheetScreen(onBack = {}) }
        ui.onNodeWithText("Cursive words and letters", substring = true).performScrollTo().performClick()
        ui.onNode(hasText("Words in joined-up cursive", substring = true) and hasSetTextAction()).performScrollTo().performTextInput("orange")
        ui.onNodeWithText("Trace on screen", substring = true).performScrollTo().performClick()
        ui.onNodeWithText("Write the whole word in one go", substring = true).assertExists()
        ui.onNodeWithText("orange").assertExists()
        ui.onNodeWithText("Item 1 of 1").assertExists()
    }
}
