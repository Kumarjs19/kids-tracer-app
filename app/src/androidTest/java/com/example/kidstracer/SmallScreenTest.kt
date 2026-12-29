package com.example.kidstracer

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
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
import com.example.kidstracer.features.abacus.AbacusScreen
import com.example.kidstracer.features.arithmetic.ArithmeticQuizScreen
import com.example.kidstracer.features.learning.ColouringScreen
import com.example.kidstracer.features.learning.Content
import com.example.kidstracer.features.learning.LessonTrail
import com.example.kidstracer.features.learning.PhonemeSounds
import com.example.kidstracer.features.learning.RecordSoundsScreen
import com.example.kidstracer.features.learning.SoundClip
import com.example.kidstracer.features.learning.TrailStop
import com.example.kidstracer.features.worksheet.data.CursiveGlyphs
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.CaseMode
import com.example.kidstracer.features.worksheet.ui.TracingScreen
import com.example.kidstracer.features.worksheet.ui.WorksheetScreen
import com.example.kidstracer.features.worksheet.ui.rememberStrokeLibrary
import com.example.kidstracer.ui.LocalPageHeight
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

    /** Tracing on phones of many sizes, drawn small so that all of them fit on this one. The letter, and what to tap next, are always there. */
    @Test fun aLetterAndAWordFitOnEveryPhone() {
        class Phone(val wide: Int, val high: Int, val letters: Float = 1f)
        var phone by mutableStateOf(Phone(360, 592)); var what by mutableStateOf("g")
        ui.setContent {
            val real = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(real.density * .4f, phone.letters), LocalPageHeight provides phone.high.dp) {
                Box(Modifier.requiredSize(phone.wide.dp, phone.high.dp).testTag("phone")) {
                    val library = rememberStrokeLibrary()!!
                    key(phone, what) { TracingScreen(AssignmentSpec(title = what, input = what, repeats = 1, caseMode = CaseMode.AS_TYPED), library, onBack = {}, saveProgress = false) }
                }
            }
        }
        for (p in listOf(Phone(320, 520), Phone(360, 592), Phone(360, 592, 1.3f), Phone(411, 850), Phone(592, 330), Phone(800, 360, 1.3f), Phone(800, 1200), Phone(1200, 750))) for (w in listOf("g", "ship", CursiveGlyphs.WORDS + "orange")) {
            phone = p; what = w; ui.waitForIdle()
            val name = "$w on ${p.wide} x ${p.high}, letters ${p.letters}"; val screen = ui.onNodeWithTag("phone").getUnclippedBoundsInRoot(); val one = 1.dp
            for ((part, node) in listOf("the letter" to ui.onNodeWithContentDescription("Tracing space"), "what to tap" to ui.onNodeWithText("Skip this one", substring = true))) {
                val at = node.getUnclippedBoundsInRoot()
                assertTrue("$name: $part is cut off: $at of $screen", at.left >= screen.left - one && at.right <= screen.right + one && at.top >= screen.top - one && at.bottom <= screen.bottom + one)
            }
            val box = ui.onNodeWithContentDescription("Tracing space").getUnclippedBoundsInRoot(); val k = (screen.right - screen.left) / p.wide.dp
            assertTrue("$name: only ${(box.bottom - box.top) / k} high", (box.bottom - box.top) / k >= (if (w.length > 4) 90.dp else 170.dp))
        }
    }

    /** The abacus, the quiz and colouring: the picture and everything that has to be tapped, on phones of many sizes, upright and sideways. */
    @Test fun thePagesToPlayOnFitOnEveryPhone() {
        class Phone(val wide: Int, val high: Int)
        var phone by mutableStateOf(Phone(360, 592)); var page by mutableStateOf(""); val cut = ArrayList<String>()
        ui.setContent {
            val real = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(real.density * .4f, 1f), LocalPageHeight provides phone.high.dp) {
                Box(Modifier.requiredSize(phone.wide.dp, phone.high.dp).testTag("phone")) {
                    key(phone, page) { when (page) { "abacus" -> AbacusScreen(onBack = {}); "quiz" -> ArithmeticQuizScreen(onBack = {}); "colouring" -> ColouringScreen(onBack = {}) } }
                }
            }
        }
        fun button(text: String) = ui.onNode(hasText(text) and hasClickAction())
        for (p in listOf(Phone(360, 592), Phone(411, 850), Phone(640, 336), Phone(800, 360), Phone(800, 1200))) {
            fun seen(what: String, node: SemanticsNodeInteraction) {
                ui.waitForIdle()
                // Both corners as they are drawn: a page that is drawn smaller has bounds that forget the scale.
                fun corners(n: SemanticsNodeInteraction) = n.fetchSemanticsNode().let { it.layoutInfo.coordinates.localToRoot(Offset.Zero) to it.layoutInfo.coordinates.localToRoot(Offset(it.size.width.toFloat(), it.size.height.toFloat())) }
                val (from, to) = corners(ui.onNodeWithTag("phone")); val (a, b) = corners(node)
                if (!(a.x >= from.x - 2 && b.x <= to.x + 2 && a.y >= from.y - 2 && b.y <= to.y + 2)) cut += "$page on ${p.wide} x ${p.high}: $what is at $a to $b of $from to $to"
            }
            phone = p
            page = "abacus"; ui.waitForIdle()
            for (kind in listOf("Counting frame", "Soroban")) {
                button(kind).performClick(); button("3 rods").performClick()
                button("Make the number").performClick(); seen("Check with $kind", button("Check"))
                button("Read the number").performClick(); seen("OK with $kind", button("OK")); seen("Next with $kind", ui.onNode(hasText("Next number", substring = true) and hasClickAction()))
            }
            page = "colouring"; ui.waitForIdle()
            seen("the house", ui.onNodeWithContentDescription("House to colour")); seen("the last crayon", ui.onNodeWithContentDescription("brown"))
            button("By sum").performClick(); seen("the house with sums", ui.onNodeWithContentDescription("House to colour"))
            page = "quiz"; ui.waitForIdle()
            seen("Start", ui.onNode(hasText("Start quiz", substring = true) and hasClickAction()))
            ui.onNode(hasText("Start quiz", substring = true) and hasClickAction()).performClick()
            seen("OK", button("OK")); seen("Skip", ui.onNode(hasText("Skip", substring = true) and hasClickAction()))
            ui.onNodeWithText("‹ Stop").performClick(); ui.waitForIdle()
        }
        assertTrue(cut.joinToString("\n"), cut.isEmpty())
    }
}
