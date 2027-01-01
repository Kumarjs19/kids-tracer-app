package com.example.kidstracer

import kotlin.math.abs
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import com.example.kidstracer.features.accounts.ClassRepository
import com.example.kidstracer.features.worksheet.data.CompositeGlyphLibrary
import com.example.kidstracer.features.worksheet.data.CursiveGlyphs
import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.StrokeLibrary
import com.example.kidstracer.features.worksheet.data.StrokePath
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.WritingBook
import com.example.kidstracer.features.worksheet.ui.glyphEdge
import com.example.kidstracer.features.worksheet.ui.glyphOffsetX
import com.example.kidstracer.features.worksheet.ui.glyphSpan
import com.example.kidstracer.features.learning.craftPhotos
import com.example.kidstracer.features.learning.Journey
import com.example.kidstracer.features.learning.LearningItem
import com.example.kidstracer.features.learning.Quizzes
import com.example.kidstracer.features.learning.ShapeGoal
import com.example.kidstracer.features.learning.ShapeTasks
import java.io.ByteArrayOutputStream
import android.util.Log
import android.util.Base64
import android.graphics.Canvas
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.graphics.pdf.PdfRenderer
import com.example.kidstracer.features.accounts.WorkPdf
import com.example.kidstracer.features.accounts.removals
import com.example.kidstracer.features.learning.Growth
import com.example.kidstracer.features.learning.GrowthBook
import com.example.kidstracer.features.learning.GrowthCheck
import com.example.kidstracer.features.accounts.Papers
import com.example.kidstracer.features.accounts.PaperPick
import com.example.kidstracer.features.accounts.Paper
import android.content.Context
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import com.example.kidstracer.features.learning.ReadToTutu
import com.example.kidstracer.features.learning.rememberLessonVoice
import com.example.kidstracer.ui.KidsTheme
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.kidstracer.features.learning.CheckUpBook
import com.example.kidstracer.features.learning.Content
import com.example.kidstracer.features.learning.DayPlans
import com.example.kidstracer.features.learning.HandsOnTasks
import com.example.kidstracer.features.learning.LessonAttempts
import com.example.kidstracer.features.learning.LessonOutcome
import com.example.kidstracer.features.learning.LetterTeams
import com.example.kidstracer.features.learning.Mastery
import com.example.kidstracer.features.learning.MasteryTracker
import com.example.kidstracer.features.learning.NumberIdeas
import com.example.kidstracer.features.learning.Placement
import com.example.kidstracer.features.learning.QuestionFactory
import com.example.kidstracer.features.learning.RewardBook
import com.example.kidstracer.features.learning.Skill
import com.example.kidstracer.features.learning.SortingQuestions
import com.example.kidstracer.features.learning.Kannada
import com.example.kidstracer.features.learning.KannadaHeard
import com.example.kidstracer.features.learning.KannadaListener
import com.example.kidstracer.features.learning.KannadaBook
import com.example.kidstracer.features.learning.SentenceBook
import com.example.kidstracer.features.learning.SentenceBuilder
import com.example.kidstracer.features.learning.ShelfBook
import com.example.kidstracer.features.learning.ShelfPlace
import com.example.kidstracer.features.learning.ShelfQuestion
import com.example.kidstracer.features.learning.ShelfStory
import com.example.kidstracer.features.learning.StepKind
import com.example.kidstracer.features.learning.StoryShelf
import com.example.kidstracer.features.learning.Truths
import com.example.kidstracer.features.learning.WordLadder
import com.example.kidstracer.features.learning.LadderBook
import com.example.kidstracer.features.learning.ColourBook
import com.example.kidstracer.features.learning.Colouring
import com.example.kidstracer.features.learning.CraftBook
import com.example.kidstracer.features.learning.Grade
import com.example.kidstracer.features.learning.PlanBook
import com.example.kidstracer.features.learning.ShapeKind
import com.example.kidstracer.features.mathteacher.data.ParentPin
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onRoot
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.ProgressRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import java.io.File
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

/** Opens the real app on a device and checks what only a screen can get wrong. Rules and scores are covered by the unit tests. */
@RunWith(AndroidJUnit4::class)
class LessonFlowTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val store = SharedPrefsStore(context)
    private lateinit var app: ActivityScenario<MainActivity>

    private fun child() = ProgressRepository(store).current().id
    private fun saved() = LessonAttempts(store).all(child()).first()

    @Before fun start() {
        context.getSharedPreferences("math_teacher", Context.MODE_PRIVATE).edit().clear().commit()
        app = ActivityScenario.launch(MainActivity::class.java)
    }

    @After fun stop() = app.close()

    private fun shown(m: SemanticsMatcher) = ui.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private fun await(m: SemanticsMatcher) = try {
        ui.waitUntil(15_000) { shown(m) }
    } catch (e: ComposeTimeoutException) {
        val seen = ui.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
            .flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
        throw AssertionError("Never saw ${m.description}. On screen: $seen", e)
    }
    /** The spaces inside a sum are of the kind that never breaks at the end of a line. */
    private fun says(text: String) = SemanticsMatcher("the page says '$text'") { n -> n.config.getOrElse(SemanticsProperties.Text) { emptyList() }.any { text in it.text.replace('\u00A0', ' ') } }
    private fun waitFor(text: String) = await(hasText(text, substring = true) or says(text))
    private fun tap(text: String, exact: Boolean = false) {
        val m = hasText(text, substring = !exact) and hasClickAction()
        await(m)
        press(m)
    }

    /** Turns the phone and waits until the new page is really there. Before that, a tap goes to the old page and is lost. */
    private fun turn(sideways: Boolean) {
        app.onActivity { it.requestedOrientation = if (sideways) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        ui.waitUntil(10_000) { var there = false; runCatching { app.onActivity { there = (it.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) == sideways && it.hasWindowFocus() } }; there }
        ui.waitForIdle()
    }

    /** The big button stands below the page, where nothing scrolls. */
    private fun press(m: SemanticsMatcher) { runCatching { ui.onNode(m).performScrollTo() }; ui.onNode(m).performClick(); ui.waitForIdle() }

    /** Dialog buttons are not inside anything that scrolls. */
    private fun tapInDialog(text: String) { waitFor(text); ui.onNode(hasText(text) and hasClickAction()).performClick(); ui.waitForIdle() }

    private fun openLesson(journey: String, symbol: String) { tap("All lessons"); tap(journey); tap(symbol, exact = true) }

    @Test fun aMistakeSurvivesARestartAndLeavingTheLesson() {
        openLesson("Numbers to maths", "1")
        tap("Next", exact = true)
        tap("2", exact = true)                       // there is one, so this is wrong
        waitFor("Good try!")
        app.recreate()
        waitFor("How many are there?")
        assertEquals(listOf(false), saved().answers.map { it.correct })
        tap("Stop"); tap("1", exact = true)
        waitFor("Carrying on where you stopped.")
        tap("1", exact = true)                       // right this time, but the first answer stands
        assertEquals(StepKind.COUNT, saved().kind)
        assertEquals(listOf(false), saved().answers.map { it.correct })
    }

    @Test fun aCalmScreenAndButtonsForTheLeftHandAreKept() {
        picture("home"); tap("For grown-ups"); tap("Calm screen"); tap("Left-handed"); picture("comfort")
        com.example.kidstracer.ui.Comfort.run { assertTrue(calm && leftHanded); app.recreate(); assertTrue(calm && leftHanded) }
        openLesson("Numbers to maths", "3")
        turn(sideways = true); tap("Next", exact = true)
        val answer = ui.onNode(hasText("3") and hasClickAction()); answer.performClick(); ui.waitForIdle(); picture("lefthand")
        val next = ui.onNode(hasText("Next") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertTrue("$next", next.right < ui.onRoot().fetchSemanticsNode().size.width / 2)
        turn(sideways = false)
    }

    @Test fun backInTracingLeavesTheLessonAndSkipMovesOn() {
        openLesson("Letters to reading", "A")
        tap("Next", exact = true)
        waitFor("Skip tracing")
        tap("Stop")
        waitFor("See it, say it, trace it")          // the list of letters
        assertEquals(StepKind.TRACE, saved().kind)
        assertTrue(MasteryTracker(store).all(child()).isEmpty())
        tap("A", exact = true)
        tap("Skip tracing")
        waitFor("Which letter does this start with?")
        assertEquals(StepKind.FIND, saved().kind); assertFalse(saved().traced)
    }

    @Test fun aSentenceIsReadThenUnderstood() {
        openLesson("📚  First sentences", "The cat is on the bed.")
        waitFor("Little words to know"); tap("Next", exact = true)
        waitFor("Which picture goes with it?")
        tap("🐱 🛏️", exact = true); tap("Next", exact = true)
        ui.waitUntil(15_000) { shown(hasText("What is on the bed?")) || shown(hasText("Where is the cat?")) }
        tap(if (shown(hasText("Where is the cat?"))) "🛏️" else "🐱", exact = true); tap("Next", exact = true)
        waitFor("cat + bed lesson done!")
        assertEquals(listOf(true, true), saved().answers.map { it.correct }); assertTrue(saved().done)
    }

    @Test fun aStoryIsReadLineByLineThenRemembered() {
        openLesson("📗  First stories", "The bus")
        waitFor("Little words to know"); tap("Next", exact = true)
        repeat(4) { tap("I read it", exact = true) }
        waitFor("The hen is on the bus!"); tap("I read the story", exact = true)
        waitFor("Who is on top?"); tap("hen", exact = true); tap("Next", exact = true)
        waitFor("Who was in there with the cat and the dog?")
        assertFalse("the story is hidden now", shown(hasText("The pig is in the bus.", substring = true)))
        tap("pig", exact = true); tap("Next", exact = true)
        waitFor("The bus lesson done!")
        tap("Watch the story"); waitFor("The cat is in the bus.")
        repeat(4) { tap("What happens next?") }
        waitFor("The hen is on the bus!"); tap("The end"); waitFor("Watch it again")
        assertEquals(listOf(true, true), saved().answers.map { it.correct })
    }

    @Test fun tappingAWordOfAStoryCountsAsHelp() {
        openLesson("📗  First stories", "The bus")
        waitFor("Little words to know"); tap("Next", exact = true)
        waitFor("The cat is in the bus.")
        // Without a voice there is nothing to tap for.
        assumeTrue("this device has no English voice", runCatching { ui.waitUntil(15_000) { shown(hasText("Stuck on a word? Tap it.")) } }.isSuccess)
        val line = ui.onNode(hasText("The cat is in the bus.")).performScrollTo()
        val drawn = ArrayList<TextLayoutResult>()
        line.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(drawn)
        line.performTouchInput { click(drawn.single().getBoundingBox(5).center) }   // the a of cat
        ui.waitForIdle()
        assertTrue(StepKind.STORY in saved().hinted)
    }

    @Test fun aChainOfWordsIsMadeOneLetterAtATime() {
        openLesson("Change a letter", "From pig to bin")
        waitFor("Change one letter, and it says pin!"); tap("Next", exact = true)
        waitFor("1 of 2"); tap("n", exact = true)
        waitFor("Now it says pin!"); assertTrue("one answer for the whole chain", saved().answers.isEmpty())
        tap("Next word"); waitFor("2 of 2")
        app.recreate(); waitFor("2 of 2")
        tap("b", exact = true); waitFor("Now it says bin!"); tap("Next", exact = true)
        waitFor("Read the word. Which picture is it?")
        assertEquals(listOf(StepKind.CHANGE to true), saved().answers.map { it.kind to it.correct })
    }

    @Test fun newWordsAreReadAloneAndThenTakenApart() {
        val item = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText()).journey("new_words_alone")!!.items[0]
        openLesson("Read new words", item.symbol)
        waitFor("These words are new."); tap("Next", exact = true)
        item.fresh.forEachIndexed { n, w ->
            waitFor("Word ${n + 1} of ${item.fresh.size}")
            tap(w.emoji, exact = true); waitFor("You read ${w.symbol} on your own!")
            if (n < item.fresh.lastIndex) tap("Next word") else tap("Next", exact = true)
        }
        waitFor("of this word?")
        assertEquals(item.fresh.map { Triple(StepKind.DECODE, Skill.NEW_WORDS, true) }, saved().answers.map { Triple(it.kind, it.skill, it.correct) })
    }

    @Test fun anExperimentIsGuessedWatchedAndExplained() {
        val e = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText()).journey("try_and_see")!!.items[0].experiment!!
        openLesson("Try it and see", "Does it float?")
        waitFor("First you guess."); tap("Next", exact = true)
        waitFor("Any guess is a good guess."); tap("They both sink", exact = true)
        waitFor("You guessed: They both sink."); tap("Try it!")
        app.recreate(); waitFor("We let go."); tap("I saw it")
        waitFor("What did you see?"); tap(e.guess.right, exact = true); waitFor("That is not what you guessed."); tap("Next", exact = true)
        waitFor(e.explain.ask); tap("It is round", exact = true); waitFor("A round stone sinks"); tap(e.explain.right, exact = true); tap("Next", exact = true)
        waitFor(e.apply.ask); tap(e.apply.right, exact = true); tap("Next", exact = true)
        waitFor("Try it for real")
        assertEquals("the guess is not marked", listOf(StepKind.WATCH to true, StepKind.EXPLAIN to false, StepKind.APPLY to true), saved().answers.map { it.kind to it.correct })
    }

    @Test fun trueSentencesAreFoundWithoutPictures() {
        val item = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText()).journey("read_and_think")!!.items[0]
        openLesson("True or silly?", item.symbol)
        waitFor("There are no pictures to help you"); tap("Next", exact = true)
        Truths.ask(item, Random(saved().seed * 31 + StepKind.TRUTH.ordinal)).forEachIndexed { n, q ->
            waitFor("${n + 1} of 3"); tap(q.options[q.answerIndex], exact = true); waitFor("You read it, and it is true.")
            if (n < 2) tap("Next one") else tap("Next", exact = true)
        }
        waitFor("lesson done!")
        assertEquals(List(3) { Triple(StepKind.TRUTH, Skill.NO_PICTURES, true) }, saved().answers.map { Triple(it.kind, it.skill, it.correct) })
    }

    @Test fun linesAreReadBeforeTheTrueSentenceIsFound() {
        val item = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText()).journey("read_and_find_out")!!.items[0]
        openLesson("Read and find out", item.symbol)
        waitFor("First read the lines at the top."); tap("Next", exact = true)
        val q = Truths.ask(item, Random(saved().seed * 31 + StepKind.TRUTH.ordinal))
        waitFor(q[0].stimulus.substringBefore("."))
        tap("💡 Hint"); tap(q[0].options[q[0].answerIndex], exact = true); tap("Next one")
        waitFor("2 of 3"); tap(q[1].options[(q[1].answerIndex + 1) % 3], exact = true); waitFor("Good try!")
        app.recreate(); waitFor("2 of 3"); waitFor("Good try!"); tap(q[1].options[q[1].answerIndex], exact = true); tap("Next one")
        waitFor("3 of 3"); tap(q[2].options[q[2].answerIndex], exact = true); tap("Next", exact = true)
        waitFor("lesson done!")
        assertEquals("each on its own", listOf(true to true, false to false, true to false), saved().answers.map { it.correct to it.helped!! })
    }

    @Test fun linesAreMeasuredOrderedAndShapesFound() {
        val journey = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText()).journey("measure_and_order")!!
        fun rnd(k: StepKind) = Random(saved().seed * 31 + k.ordinal)
        val m = journey.items.first { it.hands!!.blocks != null }
        openLesson("Measure and order", m.symbol); tap("Next", exact = true); waitFor("Put blocks under it.")
        val lengths = HandsOnTasks.lengths(m.hands!!.blocks!!, rnd(StepKind.LAY))
        tap("Check", exact = true); waitFor("There is still some line without a block.")
        lengths.forEachIndexed { n, l ->
            waitFor("${n + 1} of 3"); repeat(l) { tap("＋ a block") }; tap("Check", exact = true); waitFor("The line is $l blocks long.")
            if (n < 2) tap("Next one") else tap("Next", exact = true)
        }
        val q = HandsOnTasks.differ(m.hands!!.blocks!!, rnd(StepKind.DIFFER))
        tap(q.options[q.answerIndex], exact = true); tap("Next", exact = true); waitFor("lesson done!")
        assertEquals(listOf(false, true, true, true), saved().answers.map { it.correct })
        tap("Back to the list")

        val o = journey.items.single { it.symbol == "What comes first?" }
        tap(o.symbol, exact = true); tap("Next", exact = true)
        waitFor("1 of 3")
        HandsOnTasks.orders(o.hands!!, rnd(StepKind.ORDER)).forEachIndexed { n, t ->
            waitFor(t.ask); t.right.forEach { tap(t.things[it].word, exact = true) }; waitFor("That is the right order.")
            if (n < 2) tap("Next one") else tap("Next", exact = true)
        }
        waitFor("lesson done!"); assertEquals(List(3) { true }, saved().answers.map { it.correct })
        tap("Back to the list")

        val s = journey.items.last(); tap(s.symbol, exact = true); tap("Next", exact = true); waitFor("Some are turned.")
        HandsOnTasks.shapes(rnd(StepKind.TURNED)).forEachIndexed { n, t ->
            waitFor(t.ask)
            t.right.forEach { ui.onNode(hasContentDescription("Shape ${it + 1}: ", substring = true)).performScrollTo().performClick() }
            tap("Check", exact = true); waitFor("Turning a shape does not change what it is.")
            if (n < 2) tap("Next one") else tap("Next", exact = true)
        }
        waitFor("lesson done!"); assertEquals(List(3) { true }, saved().answers.map { it.correct })
    }

    @Test fun lettersThatWorkTogetherAreFoundAndRead() {
        val i = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText()).journey("letter_teams")!!.items[0]
        openLesson("Letters that work together", i.symbol)
        waitFor("two letters work together"); tap("Next", exact = true)
        val seed = saved().seed
        val heard = LetterTeams.hear(i.teams, seed, Random(seed * 31 + StepKind.TEAM.ordinal))
        heard.forEachIndexed { n, q -> waitFor("${n + 1} of 3"); tap(q.options[q.answerIndex], exact = true); if (n < 2) tap("Next one") else tap("Next", exact = true) }
        val words = LetterTeams.toRead(i.teams, seed)
        words.forEachIndexed { n, w ->
            waitFor("Word ${n + 1} of ${words.size}"); tap(w.emoji, exact = true); waitFor("You read ${w.symbol} on your own!")
            if (n < words.lastIndex) tap("Next word") else tap("Next", exact = true)
        }
        waitFor("lesson done!"); assertEquals(List(3 + words.size) { true }, saved().answers.map { it.correct })
    }

    @Test fun theClockIsSetAndCoinsArePaid() {
        val journey = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText()).journey("clock_and_coins")!!
        fun rnd(k: StepKind) = Random(saved().seed * 31 + k.ordinal)
        fun on(n: Int) { if (n < 2) tap("Next one") else tap("Next", exact = true) }
        val half = journey.items[1]
        openLesson("Clock and coins", half.symbol); tap("Next", exact = true); waitFor("What time is it?")
        HandsOnTasks.readClock(2, rnd(StepKind.CLOCK)).forEachIndexed { n, q -> waitFor("${n + 1} of 3"); tap(q.options[q.answerIndex], exact = true); on(n) }
        waitFor("Make the clock say"); tap("Check", exact = true); waitFor("Your clock says 12 o'clock.")
        HandsOnTasks.setClock(2, rnd(StepKind.SET_CLOCK)).forEachIndexed { n, t ->
            waitFor("${n + 1} of 3"); repeat(t.quarters / 4) { tap("＋ 1 hour") }; if (t.level == 2) tap("＋ half an hour")
            tap("Check", exact = true); waitFor("That is ${t.label}."); on(n)
        }
        waitFor("lesson done!"); assertEquals(listOf(true, true, true, false, true, true), saved().answers.map { it.correct })
        tap("Back to the list")
        for ((id, tooMany) in listOf("hands:coins10" to false, "hands:fewest" to true, "hands:change" to false)) {
            val pay = journey.items.single { it.id == id }; tap(pay.symbol, exact = true); tap("Next", exact = true); waitFor("Your coins go here.")
            fun coin(c: Int) { ui.onNode(hasContentDescription("$c rupee coin") and hasClickAction()).performScrollTo().performClick(); ui.waitForIdle() }
            HandsOnTasks.pay(pay.hands!!, rnd(StepKind.PAY)).forEachIndexed { n, p ->
                waitFor(p.ask)
                if (tooMany && n == 0) { repeat(p.total) { if (it < 12) coin(1) }; if (p.total <= 12) { tap("Check", exact = true); waitFor("Now do it with fewer coins.") }; repeat(minOf(p.total, 12)) { tap("Take one back") } }
                HandsOnTasks.fewest(p.total).forEach(::coin)
                tap("Check", exact = true); waitFor("just right."); on(n)
            }
            waitFor("lesson done!"); assertEquals(3, saved().answers.size); assertTrue(saved().answers.drop(1).all { it.correct })
            if (id != "hands:change") tap("Back to the list")
        }
    }

    private fun back() { app.onActivity { it.onBackPressedDispatcher.onBackPressed() }; ui.waitForIdle() }

    @Test fun backGoesOneStepAtATime() {
        tap("Shapes", exact = true); tap("Geometry", exact = true); tap("Count the sides", exact = true); waitFor("A side is a straight line")
        back(); waitFor("Fold it in half"); waitFor("Sides, corners, folding and joining.")
        back(); waitFor("Algebra with shapes")
        back(); waitFor("Today's plan")
        tap("All lessons"); tap("Find my starting place"); waitFor("‹ Back"); back(); waitFor("What would you like to learn today?")
        back(); waitFor("Today's plan")
        tap("Writing", exact = true); waitFor("Warm up your hand"); tap("Worksheets"); waitFor("Quick start"); back(); tap("Letters and numbers"); waitFor("c  o  a"); back(); waitFor("Warm up your hand"); back(); waitFor("Today's plan")
    }

    @Test fun shapesStandForNumbers() {
        val journeys = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText()).let { c -> listOf(c.journey("geometry")!!, c.journey("shape_algebra")!!, c.journey("big_ideas")!!, c.journey("tens_and_ones")!!, c.journey("same_groups")!!) }
        tap("Shapes", exact = true)
        for (j in journeys) {
            if (j.id == "tens_and_ones") { back(); tap("Maths", exact = true) }
            tap(j.title, exact = true)
            for (i in j.items) {
                tap(i.symbol, exact = true); tap("Next", exact = true); waitFor("1 of 3")
                val step = i.hands!!.shapes!!.step
                ShapeTasks.ask(i.hands!!.shapes!!, Random(saved().seed * 31 + step.ordinal)).forEachIndexed { n, q ->
                    waitFor("${n + 1} of 3"); waitFor(q.prompt); tap(q.options[q.answerIndex], exact = true); waitFor(q.praise); if (n < 2) tap("Next one") else tap("Next", exact = true)
                }
                waitFor("lesson done!"); assertEquals(List(3) { true }, saved().answers.map { it.correct }); tap("Back to the list")
            }
            back()
        }
    }

    /** Leaves a picture of the screen in the log of the test run, to look at afterwards. */
    private fun picture(name: String) = app.onActivity { a ->
        val v = a.window.decorView; val whole = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(whole))
        log(name, whole)
    }

    private fun log(name: String, whole: Bitmap) {
        val small = Bitmap.createScaledBitmap(whole, 360, 360 * whole.height / whole.width, true)
        val out = ByteArrayOutputStream(); small.compress(Bitmap.CompressFormat.JPEG, 70, out)
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP).chunked(3000).forEachIndexed { n, part -> Log.i("KTPIC", "$name $n $part") }
    }

    /** Answers the first question of a shape lesson and waits until its picture has moved. */
    private fun solveShape(goal: ShapeGoal, step: StepKind, name: String) {
        val q = ShapeTasks.ask(goal, Random(saved().seed * 31 + step.ordinal))[0]
        tap(q.options[q.answerIndex], exact = true); ui.waitForIdle(); picture(name)
    }

    @Test fun picturesOfTheScreens() {
        waitFor("Today's plan"); picture("home")
        ui.onNode(hasText("Shapes") and hasClickAction()).performScrollTo(); ui.waitForIdle(); picture("home2")
        tap("Shapes", exact = true); picture("trail"); tap("Algebra with shapes", exact = true); picture("list")
        tap("The hidden number", exact = true); picture("meet"); tap("Next", exact = true); picture("scale"); solveShape(ShapeGoal.HIDDEN, StepKind.ALGEBRA, "scaled"); back()
        tap("Patterns that grow", exact = true); tap("Next", exact = true); picture("sticks"); solveShape(ShapeGoal.STICKS, StepKind.ALGEBRA, "sticked"); back(); back()
        tap("Geometry", exact = true); tap("Join the pieces", exact = true); tap("Next", exact = true); picture("join")
        ShapeTasks.ask(ShapeGoal.JOIN, Random(saved().seed * 31 + StepKind.GEOMETRY.ordinal))[0].let { q ->
            ui.onNode(hasContentDescription(q.figure!!.spoken)).performClick(); ui.waitForIdle(); picture("pushed")
            tap(q.options[q.answerIndex], exact = true); ui.waitForIdle(); picture("joined")
        }
        back()
        val fold = "Fold it in half"; tap(fold, exact = true); tap("Next", exact = true); picture("fold")
        val task = ShapeTasks.ask(ShapeGoal.FOLD, Random(saved().seed * 31 + StepKind.GEOMETRY.ordinal))[0]; tap(task.options[task.answerIndex], exact = true); picture("right"); back(); back(); back()
        tap("Reading", exact = true); picture("reading"); ui.onNode(hasContentDescription("Little words,", substring = true) and hasClickAction()).performScrollTo(); ui.waitForIdle(); picture("road");  tap("Stories just for me"); picture("shelf")
        val s = StoryShelf.parse(context.assets.open("story_shelf.json").bufferedReader().readText()).next(ShelfPlace())!!
        tap("I read the story"); tap(s.questions[0].wrong[0], exact = true); picture("look")
        s.questions.forEachIndexed { i, q -> tap(q.right, exact = true); if (i > 0) prove(s, q, "prove"); tap("Next", exact = true) }
        inOrder(s); tap("Watch the story"); picture("story"); tap("Now you tell the story"); picture("tell"); tap("Read it like talking"); ui.onNode(hasText("Now read it to someone.")).performScrollTo(); ui.waitForIdle(); picture("smooth")
        ShelfBook(store).save(child(), ShelfPlace(5)); tap("Another story"); val t = StoryShelf.parse(context.assets.open("story_shelf.json").bufferedReader().readText()).next(ShelfPlace(5))!!
        waitFor(t.title); tap("I read the story"); t.questions.forEach { q -> tap(q.right, exact = true); prove(t, q); tap("Next", exact = true) }; inOrder(t, "order")
        tap("Watch the story"); tap("What happens next?"); picture("storm"); back(); back()
        tap("Kannada", exact = true); picture("kannada"); tap("Vowels 1"); picture("meet"); tap("Next", exact = true); picture("write")
        back(); tap("Vowel signs 2"); picture("sign"); back(); tap("Numbers 2"); picture("number")
        back(); back(); openLesson("📚  First sentences", "The cat is on the bed."); tap("Next", exact = true); tap("🐱 🛏️", exact = true); tap("Next", exact = true)
        ui.waitUntil(15_000) { shown(hasText("What is on the bed?")) || shown(hasText("Where is the cat?")) }
        tap(if (shown(hasText("Where is the cat?"))) "🛏️" else "🐱", exact = true); tap("Next", exact = true); waitFor("lesson done!"); picture("done")
        repeat(13) { RewardBook(store).lessonFinished(child(), "sticker$it", "attempt$it") }
        repeat(3) { if (!shown(hasText("Today's plan"))) back() }
        tap("Garden ("); waitFor("makes your garden grow"); ui.mainClock.advanceTimeBy(2000); picture("garden")
    }

    /** One lesson played to the end with only right answers. */
    private fun play(i: LearningItem, name: String) {
        tap(i.symbol, exact = true); picture("${name}meet"); tap("Next", exact = true)
        val step = if (i.quiz != null) StepKind.QUIZ else i.hands!!.shapes!!.step; val rnd = Random(saved().seed * 31 + step.ordinal)
        val l = i.quiz?.let { Quizzes.ask(it, rnd) } ?: ShapeTasks.ask(i.hands!!.shapes!!, rnd)
        l.forEachIndexed { n, q ->
            waitFor("${n + 1} of ${l.size}"); waitFor(q.prompt); if (n == 0) picture(name)
            tap(q.options[q.answerIndex], exact = true); waitFor(q.praise); if (n < l.lastIndex) tap("Next one") else tap("Next", exact = true)
        }
        waitFor("lesson done!"); assertEquals(List(l.size) { true }, saved().answers.map { it.correct }); tap("Back to the list")
    }

    @Test fun storiesByEarTheBodyTheWeatherAndEqualParts() {
        val content = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText())
        tap("All lessons")
        for ((id, at) in listOf("listening_stories" to listOf(1), "my_body" to listOf(1), "safe_and_well" to listOf(2), "weather_and_seasons" to listOf(4), "our_india" to listOf(1), "zero_and_signs" to listOf(0, 1, 3, 4), "halves_and_quarters" to listOf(0, 1, 3), "same_groups" to listOf(3, 4, 5), "story_sums" to listOf(0, 5), "number_patterns" to listOf(0), "made_of" to listOf(0, 5), "light_sound_air" to listOf(5), "step_by_step" to listOf(1), "talk_and_team" to listOf(0), "good_sentences" to listOf(1), "charts_and_measures" to listOf(0, 1), "more_listening_stories" to listOf(1))) {
            val j: Journey = content.journey(id)!!; tap(j.title); at.forEach { play(j.items[it], "$id$it") }; back()
        }
    }

    @Test fun factsWordsAndTheCalendar() {
        val content = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText())
        tap("All lessons")
        for ((id, at) in listOf("animal_life" to listOf(0, 1), "fruits_and_seeds" to listOf(1), "word_meanings" to listOf(0, 1), "first_grammar" to listOf(3, 6), "days_and_months" to listOf(0, 1, 3, 4))) {
            val j: Journey = content.journey(id)!!; tap(j.title); at.forEach { play(j.items[it], "$id$it") }; back()
        }
        back(); tap("Kannada", exact = true); tap("Opposites 1"); picture("knopposite"); back()
        tap("Months of the Kannada year 1"); picture("knmonth"); repeat(4) { tap("Next", exact = true) }; picture("knask")
    }

    @Test fun newWordsColouringProjectsAndPlans() {
        // The word game: the answers are tried one by one, because the words are different every time.
        val ladder = WordLadder.parse(context.assets.open("word_ladder.json").bufferedReader().readText())
        val tries = ladder.levels[0].words.flatMap { listOf(it.word, it.emoji) + it.parts }.distinct()
        tap("Reading", exact = true); tap("Easy, medium or hard"); waitFor("24 new words"); picture("words"); tap("Start", exact = true)
        for (n in 1..WordLadder.ROUND) {
            waitFor("$n of 6"); if (n in listOf(1, 2, 3)) picture("word$n")
            for (o in tries) { val m = hasText(o) and hasClickAction() and isEnabled(); if (!shown(hasText("Next", substring = true) and hasClickAction()) && shown(m)) press(m) }
            if (n in 1..3) { ui.waitForIdle(); picture("wordok$n") }
            ui.onNode(hasText(if (n < WordLadder.ROUND) "Next one" else "Next") and hasClickAction()).assertIsDisplayed()
            if (n < WordLadder.ROUND) tap("Next one") else tap("Next", exact = true)
            // Left after two words: the other four wait.
            if (n == 2) { back(); tap("Easy, medium or hard"); waitFor("Go on: 2 of 6 words done"); picture("goon"); tap("Go on: 2 of 6") }
        }
        waitFor("You read 6 words!"); assertEquals(6, LadderBook(store).of(child()).words.size); picture("wordsend"); back(); back()

        tap("Play and make"); tap("Colouring"); waitFor("Pick a colour")
        val page = ui.onNode(hasContentDescription("House to colour")).performScrollTo()
        page.performTouchInput { click(Offset(width * .4f, height * .22f)) }; ui.waitForIdle()
        assertEquals("the roof", listOf(ShapeKind.TRIANGLE), ColourBook(store).of(child(), Colouring.PICTURES[0]).withIndex().filter { it.value != null }.map { Colouring.PICTURES[0].regions[it.index].kind })
        picture("colour"); tap("By sum"); tap("Rocket"); picture("sums"); tap("House"); picture("sumhouse"); tap("Boat"); picture("sumboat"); tap("Robot"); picture("sumrobot"); back()

        picture("more"); tap("Make something"); picture("crafts"); tap("Paper plate sun"); waitFor("You need"); picture("craft")
        tap("1.  Colour the paper plate yellow."); assertEquals(setOf(0), CraftBook(store).ticks(child(), "sun_mask")); tap("I made it, without a photo"); waitFor("You made it on"); back(); back(); back()

        ParentPin(store, now = { System.currentTimeMillis() }).set("2468")
        tap("For grown-ups"); tap("Teacher desk"); ui.onNode(hasSetTextAction()).performTextInput("2468"); tapInDialog("Unlock")
        tap("Review (1)"); waitFor("Waiting for review"); picture("review")
        tap("Paper plate sun"); tapInDialog("⭐⭐"); tapInDialog("Save"); assertEquals(2, CraftBook(store).of(child()).getValue("sun_mask").stars)
        tap("Plans", exact = true); tap("Grade 2", exact = true); tap("Grade 1", exact = true); waitFor("The plan Grade 2 was replaced."); tap("Undo", exact = true); assertEquals("Grade 2", PlanBook(store).of(child())!!.name); tap("Grade 1", exact = true); picture("plans"); assertEquals(Grade.ONE.journeys, PlanBook(store).of(child())!!.journeys); back()
        tap("All lessons"); waitFor("My plan: Grade 1"); waitFor("More to explore"); picture("myplan")
        ui.onNode(hasText("Big ideas (extra)", substring = true) and hasClickAction()).performScrollTo().performClick()
        tap("One square, four parts", exact = true); waitFor("Whole square: 5 × 5 = 25"); picture("square"); tap("Next", exact = true); picture("square1"); back()
        tap("How steep is it?", exact = true); picture("ramplab"); tap("Next", exact = true); picture("ramp"); back()
        tap("Measure with a shadow", exact = true); picture("shadow"); back(); back(); back()
        tap("Maths", exact = true); tap("Tens and ones", exact = true)
        tap("Read big numbers", exact = true); picture("tens"); back(); tap("Add two big numbers", exact = true); tap("Next", exact = true); picture("bothtens"); back(); back()
        tap("Same groups", exact = true); tap("Plates with the same", exact = true); tap("Next", exact = true); picture("plates"); back(); tap("Share fairly", exact = true); tap("Next", exact = true); picture("share"); solveShape(ShapeGoal.SHARE_OUT, StepKind.GROUPS, "shared")
    }

    /** Follows every line of [g] with the finger, a little beside it, as a child does. */
    private fun trace(g: Glyph, backFirst: Boolean = false) {
        if (backFirst) {
            draw(g, StrokePath.resample(g.strokes[0].polyline, 2f).reversed()); waitFor("Other way!"); picture("otherway")
        }
        g.strokes.forEach { draw(g, StrokePath.resample(it.polyline, 2f)) }
        waitFor("Well done!")
    }

    private fun draw(g: Glyph, way: List<Pt>) {
        val box = ui.onNode(hasContentDescription("Tracing space"))
        box.performTouchInput {
            val e = glyphEdge(g); val k = width / (glyphSpan(g) * (1f + 2f * e / 100f))
            fun at(p: Pt) = Offset((p.x + 2f + glyphSpan(g) * e / 100f + glyphOffsetX(g)) * k, (p.y + e) * k)
            down(at(way.first())); way.drop(1).forEach { moveTo(at(it)) }; up()
        }
        ui.waitForIdle()
    }

    @Test fun aLetterIsShownWrittenTakenBackAndItsDotIsATap() {
        ClassRepository(store).assign(AssignmentSpec(title = "The letter i", input = "i", repeats = 1), "", listOf(child()), "")
        val g = StrokeLibrary.parse(context.assets.open("kidstracer_stroke_data.json").bufferedReader().readText()).glyph('i')!!
        app.recreate(); tap("My assignments"); tap("Trace step by step"); waitFor("Show me")
        ui.mainClock.autoAdvance = false
        ui.onNode(hasText("Show me", substring = true) and hasClickAction()).performClick(); ui.mainClock.advanceTimeBy(700); picture("showme")
        ui.mainClock.autoAdvance = true; ui.waitForIdle()
        val stem = StrokePath.resample(g.strokes[0].polyline, 2f)
        draw(g, stem); ui.onNode(hasText("Undo", substring = true) and hasClickAction()).performClick(); ui.waitForIdle(); draw(g, stem)
        val box = ui.onNode(hasContentDescription("Tracing space"))
        box.performTouchInput {
            val e = glyphEdge(g); val k = width / (glyphSpan(g) * (1f + 2f * e / 100f)); val d = g.strokes[1].start
            down(Offset((d.x + glyphSpan(g) * e / 100f + glyphOffsetX(g)) * k, (d.y + e) * k)); advanceEventTime(120); up()
        }
        waitFor("Well done!"); picture("dot")
    }

    /** The whole of the node is on the screen, without scrolling. */
    private fun inView(m: SemanticsMatcher, name: String): androidx.compose.ui.geometry.Rect {
        ui.waitForIdle(); val n = ui.onNode(m).fetchSemanticsNode(); val whole = n.boundsInRoot; val root = ui.onAllNodes(androidx.compose.ui.test.isRoot())[0].fetchSemanticsNode().size
        assertEquals("$name is cut off", n.size.height.toFloat(), whole.height, 2f); assertEquals("$name is cut off", n.size.width.toFloat(), whole.width, 2f)
        assertTrue("$name is outside the screen", whole.top >= 0f && whole.bottom <= root.height + 1f)
        return whole
    }

    private fun aLetterIsInView(sideways: Boolean) {
        val g = StrokeLibrary.parse(context.assets.open("kidstracer_stroke_data.json").bufferedReader().readText()).glyph('l')!!
        ClassRepository(store).assign(AssignmentSpec(title = "The letter l", input = "l", repeats = 1), "", listOf(child()), "")
        app.recreate(); tap("My assignments"); tap("Trace step by step"); waitFor("Show me")
        if (sideways) { turn(true); waitFor("Show me") }
        val box = hasContentDescription("Tracing space"); var dp = 1f; app.onActivity { dp = it.resources.displayMetrics.density }
        assertTrue("big enough to trace", inView(box, "The letter").height > 230 * dp)
        val way = StrokePath.resample(g.strokes[0].polyline, 2f)
        draw(g, way.reversed()); waitFor("Other way!"); inView(hasText("Other way!", substring = true), "The hint")
        draw(g, way); waitFor("Well done!"); picture(if (sideways) "traceside" else "traceup")
        inView(hasText("Finish") and hasClickAction(), "The button"); inView(box, "The finished letter")
        if (sideways) turn(false)
    }

    @Test fun theWholeLetterAndItsButtonAreInView() = aLetterIsInView(false)
    @Test fun theWholeLetterAndItsButtonAreInViewSideways() = aLetterIsInView(true)

    @Test fun thereIsRoomForAnOwnSentenceSideways() {
        tap("Writing", exact = true); tap("On your own"); ui.onNode(hasContentDescription("Your own sentence 🎂") and hasClickAction()).performClick(); waitFor("Write your own sentence")
        turn(true); waitFor("Write your own sentence"); picture("ownside")
        assertTrue("room to write", inView(hasContentDescription("Lines to write on"), "The page").let { it.height * 6 > it.width }); inView(hasText("I'm done"), "The button"); turn(false)
    }

    @Test fun aKannadaLetterMeetsAllItsSigns() {
        tap("Kannada", exact = true); tap("Letter families"); ui.waitForIdle(); picture("families")
        ui.onNode(hasContentDescription("Family of ಕ") and hasClickAction()).performClick(); waitFor("The family of ಕ")
        ui.onNode(hasContentDescription("ಕೀ") and hasClickAction()).performClick(); waitFor("kii"); picture("family"); tap("Put them together")
        repeat(6) { n ->
            waitFor("${n + 1} of 6"); if (n == 0) picture("familyask")
            // Only the right answer brings the button to go on.
            val answers = ui.onAllNodes(hasClickAction() and SemanticsMatcher("one letter with its sign") { node -> node.config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString("") { it.text }.let { it.length == 2 && it[0] == 'ಕ' } })
            val go = hasText(if (n < 5) "Next one" else "Finish") and hasClickAction()
            for (i in 0..2) { if (ui.onAllNodes(go).fetchSemanticsNodes().isNotEmpty()) break; answers[i].performClick(); ui.waitForIdle() }
            press(go)
        }
        await(hasContentDescription("Family of ಕ, done")); back(); waitFor("1 of ${com.example.kidstracer.features.learning.KannadaFamilies.letters.size}")
    }

    @Test fun eachSubjectAsksForItsOwnLessonsAgain() {
        listOf("letter:A", "number:3").forEach { MasteryTracker(store) { MasteryTracker.DAY_MS }.apply(child(), LessonOutcome(it, listOf(true, true), 0, true)) }
        app.recreate(); tap("Reading", exact = true); waitFor("Time to remember!")
        ui.onNode(hasText("A", substring = false) and hasClickAction()).assertExists(); ui.onNode(hasText("3") and hasClickAction()).assertDoesNotExist(); picture("ownrevision")
        back(); tap("Science", exact = true); waitFor("Hello"); ui.onNode(hasText("Time to remember!", substring = true)).assertDoesNotExist()
    }

    @Test fun theWritingJourneyGoesFromLinesToOwnSentences() {
        val day = 86_400_000L
        WritingBook(store, { System.currentTimeMillis() - day }).run { add(child(), 'g', 40, 0); add(child(), 'a', 60, 1); finish(child(), "words:cat sun hen") }
        fun write(from: Float) { ui.onNode(hasContentDescription("Lines to write on")).performTouchInput { swipe(Offset(width * from, height * .15f), Offset(width * (from + .1f), height * .3f)) }; ui.waitForIdle() }
        tap("Writing", exact = true); waitFor("Practise again"); waitFor("g  a"); picture("writing")
        tap("Sentences"); picture("sentences"); tap("The cat sat.", exact = true); waitFor("Follow the grey letters"); picture("linetrace")
        tap("Skip tracing"); waitFor("Now write it yourself"); write(.1f); write(.3f); picture("linewrite"); tap("I'm done"); waitFor("Is there a space"); picture("linelook")
        tap("Yes, finished"); waitFor("Well done!"); picture("linedone"); back()
        back(); waitFor("1 of 10"); tap("On your own"); picture("ownsteps"); ui.onAllNodes(hasContentDescription("The word for", substring = true) and hasClickAction())[0].performClick(); ui.waitForIdle(); waitFor("Write the word for the picture"); write(.1f); picture("alone"); tap("I'm done"); picture("alonelook"); tap("Yes, finished"); waitFor("Well done!"); back(); back()
        tap("Practise again"); waitFor("Item 1 of 2"); picture("again"); back(); waitFor("Practise again")
        back(); tap("Write again:  g  a"); waitFor("Practise again")
    }

    /** Android asks for a few pages at a time and may ask again without a new layout. */
    @Test fun aWorksheetPrintsAndPrintsAgainAndSaysWhichPages() {
        val letters = StrokeLibrary.parse(context.assets.open("kidstracer_stroke_data.json").bufferedReader().readText())
        val adapter = com.example.kidstracer.features.worksheet.ui.SheetPrintAdapter(context, AssignmentSpec(title = "Letters", input = "A-Z"), letters)
        val all = arrayOf(android.print.PageRange.ALL_PAGES)
        for (paper in listOf(android.print.PrintAttributes.MediaSize.ISO_A4, android.print.PrintAttributes.MediaSize.NA_LETTER.asLandscape())) {
            val pages = adapter.layOut(android.print.PrintAttributes.Builder().setMediaSize(paper).setMinMargins(android.print.PrintAttributes.Margins.NO_MARGINS)
                .setResolution(android.print.PrintAttributes.Resolution("r", "r", 300, 300)).build()).pages.size
            assertTrue("$pages pages", pages > 2)
            for ((asked, count) in listOf(all to pages, arrayOf(android.print.PageRange(1, 1)) to 1, all to pages)) {
                val file = java.io.File(context.cacheDir, "print.pdf")
                val said = file.outputStream().use { adapter.write(asked, it) }!!
                assertEquals(count, said.size); if (count == 1) assertEquals(1, said.single().start)
                PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { assertEquals(count, it.pageCount) }
            }
        }
    }

    @Test fun anAssignmentIsDoneOnThePageOrLetterByLetterAndSeenAgain() {
        val classes = ClassRepository(store)
        if (android.os.Build.VERSION.SDK_INT >= 33) InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(context.packageName, "android.permission.POST_NOTIFICATIONS")
        classes.assign(AssignmentSpec(title = "Joined words for Grade 1 on Monday", input = "#cursive-words:hen+dog", repeats = 1, dotted = true), "", listOf(child()), "")
        app.recreate(); tap("My assignments"); waitFor("hen dog"); picture("assignment")
        tap("Write on the worksheet")
        ui.onNode(hasContentDescription("Worksheet page 1")).performTouchInput { swipe(Offset(width * .2f, height * .3f), Offset(width * .6f, height * .4f)) }
        ui.waitForIdle(); picture("paper")
        ui.onNode(hasText("Send to teacher", substring = true) and hasClickAction()).performClick(); tapInDialog("Send"); tapInDialog("OK")
        val page = classes.submissions().single(); assertEquals(1, page.paper.sumOf { it.size }); assertFalse(page.marked)
        // The phone really shows the news, and not on a locked screen.
        val notices = context.getSystemService(android.app.NotificationManager::class.java)
        ui.waitUntil(10_000) { notices.activeNotifications.any { it.notification.extras.getString("android.title") == "Work was sent" } }
        val notice = notices.activeNotifications.first { it.notification.extras.getString("android.title") == "Work was sent" }.notification
        assertTrue(notice.extras.getString("android.text").orEmpty().contains("Joined words for Grade 1 on Monday")); assertEquals(android.app.Notification.VISIBILITY_PRIVATE, notice.visibility)
        tap("See my work"); waitFor("This is what you wrote."); picture("mypage"); back()

        val words = CompositeGlyphLibrary(StrokeLibrary.parse(context.assets.open("kidstracer_stroke_data.json").bufferedReader().readText()),
            CursiveGlyphs.remap(StrokeLibrary.parse(context.assets.open("kidstracer_cursive_stroke_data.json").bufferedReader().readText())))
        fun word(s: String) = words.shapes(s.map { CursiveGlyphs.charFor(it)!! }.joinToString("")).single()
        tap("Trace step by step"); picture("dotted"); trace(word("hen"), backFirst = true); picture("traced"); tap("Next")
        // Stopping half way keeps the first word.
        waitFor("Item 2 of 2"); back(); tap("Trace step by step"); waitFor("Carrying on"); trace(word("dog")); tap("Finish")
        waitFor("All finished!"); picture("finished"); tapInDialog("Submit to teacher"); tapInDialog("OK")
        val traced = classes.submissions().first { it.paper.isEmpty() }
        assertEquals(2, traced.items.size); assertTrue("${traced.items.map { it.score }}", traced.items.all { it.score > 50 })
        tap("See my work"); waitFor("Blue is your own line"); picture("mywork")
        waitFor("Sent "); classes.review(traced.id, "Neat work", 3); back(); back()
        tap("My assignments"); waitFor("Checked by your teacher"); waitFor("\nChecked "); picture("checked"); tap("See my work"); picture("tracestamp"); back(); back()
        classes.submit(classes.assignments().single().id, child(), emptyList(), page.paper).let { classes.review(it.id, "Very neat", 3, score = 90) }
        tap("My assignments"); waitFor("90/100"); tap("See my work"); waitFor("This is what you wrote."); picture("pagestamp"); back(); back()

        // The teacher takes the papers out as a PDF, with name, class and school on them.
        val people = ProgressRepository(store); people.saveProfile(child(), "Asha", "Grade 1", "Green Hill School", "parent@example.com")
        val asha = people.current(); val set = classes.assignments().single()
        val file = WorkPdf.make(context, Papers.fileName(set.spec.title, asha.name), set.spec, words, PaperPick.ALL.of(classes.submissions(), set.id, asha.id).map { Paper(Papers.owner(asha, "29 Dec 2026"), it) } + Paper(null, null))
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
            assertEquals("written, traced, written, empty", 4, pdf.pageCount)
            for (i in 0 until 4) pdf.openPage(i).use { p -> val b = Bitmap.createBitmap(p.width * 2, p.height * 2, Bitmap.Config.ARGB_8888); b.eraseColor(-1); p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); log("pdf$i", b) }
        }
        // A comment too long for the foot of the page stands in full on a page of its own.
        val long = classes.submissions().first { it.id == traced.id }.copy(comment = "Lovely round letters, keep going like this. ".repeat(10))
        PdfRenderer(ParcelFileDescriptor.open(WorkPdf.make(context, "long.pdf", set.spec, words, listOf(Paper(Papers.owner(asha), long))), ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
            assertEquals("the work and the comment", 2, pdf.pageCount)
            for (i in 0 until 2) pdf.openPage(i).use { p -> val b = Bitmap.createBitmap(p.width * 2, p.height * 2, Bitmap.Config.ARGB_8888); b.eraseColor(-1); p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); log("long$i", b) }
        }
        // No length of comment loses a word: all of it is on the pages, and the pages are in the file.
        for (n in listOf(1, 38, WorkPdf.COMMENT_LINES, WorkPdf.COMMENT_LINES + 1, 80, 150)) {
            val said = (1..n).joinToString(" ") { "$it-" + "m".repeat(36) }; val parts = WorkPdf.commentPages(said)
            assertEquals("$n lines", n, parts.sumOf { it.size }); assertEquals(said, parts.flatten().joinToString(" ")); assertTrue(parts.all { it.size <= WorkPdf.COMMENT_LINES })
            val pages = PdfRenderer(ParcelFileDescriptor.open(WorkPdf.make(context, "c$n.pdf", set.spec, words, listOf(Paper(Papers.owner(asha), long.copy(comment = said)))), ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
                if (n == 80) for (i in 1 until pdf.pageCount) pdf.openPage(i).use { p -> val b = Bitmap.createBitmap(p.width * 2, p.height * 2, Bitmap.Config.ARGB_8888); b.eraseColor(-1); p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); log("comment$i", b) }
                pdf.pageCount
            }
            assertTrue("$n lines on $pages pages", if (n == 1) pages == 1 else pages in 1 + (n + WorkPdf.COMMENT_LINES - 1) / WorkPdf.COMMENT_LINES..2 + n / WorkPdf.COMMENT_LINES)
        }
        // Before the teacher has checked it, no score is on it.
        PdfRenderer(ParcelFileDescriptor.open(WorkPdf.make(context, "new.pdf", set.spec, words, listOf(Paper(Papers.owner(asha), traced))), ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
            pdf.openPage(0).use { p -> val b = Bitmap.createBitmap(p.width * 2, p.height * 2, Bitmap.Config.ARGB_8888); b.eraseColor(-1); p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); log("unchecked", b) }
        }
        val ben = people.addStudent("Ben")!!; classes.submit(set.id, ben.id, emptyList(), page.paper)
        ParentPin(store, now = { System.currentTimeMillis() }).set("2468")
        tap("For grown-ups"); tap("Teacher desk"); ui.onNode(hasSetTextAction()).performTextInput("2468"); tapInDialog("Unlock")
        tap("Assign", exact = true); tap("Share papers"); waitFor("First try"); waitFor("Send to Asha's parent"); picture("papers"); tap("One PDF for 2 students"); waitFor("Do not send it to a parent."); tapInDialog("Not now")
        tap("Every try"); waitFor("3 papers"); back(); waitFor("New assignment")

        // Everybody sees who has sent what, and the news about it.
        people.select(asha.id)
        classes.assign(AssignmentSpec(title = "Letters a to e", input = "abcde"), "Grade 1", emptyList(), "", dueMs = System.currentTimeMillis() - 1000)
        tap("Class", exact = true); waitFor("Not sent: Asha"); waitFor("⏰ Asha has not sent “Letters a to e”."); picture("class"); back()
        waitFor("Parent dashboard"); picture("bells"); tap("Parent dashboard"); ui.onNode(hasSetTextAction()).performTextInput("2468"); tapInDialog("Unlock")
        waitFor("1 of 2 done"); waitFor("Given  ·  "); waitFor("“Letters a to e” is overdue."); picture("parent")
        runCatching { ui.onAllNodes(hasText("Checked by the teacher", substring = true))[0].performScrollTo() }; ui.waitForIdle(); picture("parent2"); back()
    }

    /** The desk gets its own PIN, and the Maths Teacher stays off until the parent PIN was given. */
    @Test fun theDeskAndTheMathsTeacherAreLocked() {
        fun pin(p: String) { ui.onNode(hasSetTextAction()).performTextInput(p); tapInDialog("Unlock") }
        ParentPin(store, now = { System.currentTimeMillis() }).set("2468")
        tap("For grown-ups"); tap("Teacher desk"); waitFor("🔒 Teacher desk"); pin("2468")
        tap("Students", exact = true); tap("Give the desk its own PIN")
        ui.onNode(hasSetTextAction() and hasText("4 digits")).performTextInput("1357"); picture("deskpin"); tapInDialog("Save PIN"); waitFor("has its own PIN"); back()
        tap("Teacher desk"); pin("2468"); waitFor("Wrong PIN."); pin("1357"); waitFor("Growth checks"); back()
        tap("Ask the Maths Teacher"); waitFor("The Maths Teacher is off"); picture("mathoff"); tap("Switch on with the PIN"); pin("1357"); waitFor("Wrong PIN."); pin("2468")
        waitFor("Questions left today"); picture("mathon"); back()
    }

    /** A grown-up does the check with a child, sees the result, and the teacher finds it in the class. */
    @Test fun aGrowthCheckIsDoneAndCompared() {
        val before = Growth(3, System.currentTimeMillis() - 30L * 86_400_000L, 9, 2, 0, 5, 3, 1)
        GrowthBook(store, { before.atMs }).add(child(), 3, listOf(9, 2, 0, 5, 3), 1)
        ParentPin(store, now = { System.currentTimeMillis() }).set("2468")
        tap("For grown-ups"); tap("Parent dashboard"); ui.onNode(hasSetTextAction()).performTextInput("2468"); tapInDialog("Unlock")
        waitFor("Letter sounds: 9 of 26"); picture("growth0"); tap("Check again"); waitFor("About 5 minutes"); picture("growth1"); tap("Start", exact = true)
        val f = GrowthCheck.forms[0]
        waitFor("1 of 5: Letter sounds"); waitFor(GrowthCheck.hint(f.letters[0])); picture("growth2")
        repeat(16) { tap("✓ Right", exact = true) }; tap("Not yet", exact = true); waitFor("18/26"); tap("Too hard, go on")
        repeat(10) { n -> waitFor(f.words[n]); tap(if (n < 7) "✓ Right" else "Not yet", exact = true) }
        waitFor("not a real word"); tap("✓ Right", exact = true); tap("Too hard, go on")
        waitFor("4 of 5: Reading aloud"); tap("Start", exact = true); ui.onAllNodes(hasText("fox") and hasClickAction())[0].performClick(); ui.waitForIdle(); picture("growth3"); tap("Read to the end")
        waitFor("How many dots?"); picture("growth4"); repeat(8) { tap("✓ Right", exact = true) }
        waitFor("Thank you, Student 1!"); waitFor("Letter sounds: 9 → 16 of 26"); waitFor("Reading words: 2 → 7 of 10"); waitFor("Numbers: 3 → 8 of 8"); picture("growth5")
        val g = GrowthBook(store).all(child()).last(); assertEquals(0, g.form); assertEquals(1, g.madeUp); assertTrue("${g.perMinute}", g.perMinute > 40)
        tap("Finish", exact = true); waitFor("Next check: from"); back()
        tap("Teacher desk"); ui.onNode(hasSetTextAction()).performTextInput("2468"); tapInDialog("Unlock")
        waitFor("Growth checks"); ui.onNode(hasText("Share the results as a table", substring = true)).performScrollTo(); ui.waitForIdle(); picture("growth6"); back()
    }

    /** Starting the app tidies up the PDFs that were shared more than a day ago, and leaves newer ones alone. */
    @Test fun oldPapersGoWhenTheAppStarts() {
        val day = 24 * 60 * 60 * 1000L; val now = System.currentTimeMillis()
        fun paper(name: String, age: Long) = java.io.File(context.cacheDir, "papers/$name").also { d -> d.mkdirs(); java.io.File(d, "a.pdf").writeText("x"); assertTrue(d.setLastModified(now - age)) }
        val old = paper("old", day + 60_000); val new = paper("new", day - 600_000)
        app.close(); app = ActivityScenario.launch(MainActivity::class.java)
        ui.waitUntil(10_000) { !old.exists() }; assertTrue("a paper of today stays", java.io.File(new, "a.pdf").exists())
        // Turning the phone is not a start.
        val again = paper("old", day + 60_000); app.recreate(); waitFor("Today's plan"); Thread.sleep(500); assertTrue(again.exists()); assertTrue(new.exists())
    }

    @Test fun aKannadaLetterMustReallyBeWritten() {
        tap("Kannada", exact = true); tap("Vowels 1"); tap("Next", exact = true)
        waitFor("Write over the letter")
        val paper = ui.onNode(hasContentDescription("Writing space", substring = true)).performScrollTo()
        paper.performTouchInput { swipe(Offset(width * 0.15f, height * 0.88f), Offset(width * 0.4f, height * 0.9f)) }
        waitFor("Keep going!"); assertTrue(shown(hasText("Skip writing"))); assertFalse(shown(hasText("Next")))
        tap("Try again")
        // On a low screen the way to that button moves the paper up.
        paper.performScrollTo(); ui.waitForIdle()
        // Follow the grey letter as it is on the screen, always on to the nearest part that is left.
        val map = paper.captureToImage().toPixelMap()
        val step = map.width / 40
        val grey = Color(0xFFDCE6F2)
        val left = (step until map.height - step step step).flatMap { y -> (step until map.width - step step step).map { x -> Offset(x.toFloat(), y.toFloat()) } }
            .filter { val c = map[it.x.toInt(), it.y.toInt()]; abs(c.red - grey.red) + abs(c.green - grey.green) + abs(c.blue - grey.blue) < 0.03f }.toMutableList()
        assertTrue("the letter is on the paper", left.size > 20)
        paper.performTouchInput {
            // A page that is drawn a little smaller to fit has a smaller picture, but the finger is told in full size.
            val full = width.toFloat() / map.width
            // The hand lies on the glass the whole time.
            down(1, Offset(width * 0.95f, height * 0.95f)); advanceEventTime(400)
            var at = left.removeAt(0); down(0, at * full)
            while (left.isNotEmpty()) { at = left.minByOrNull { (it - at).getDistance() }!!; left.remove(at); moveTo(0, at * full) }
            up(0); up(1)
        }
        ui.waitForIdle(); picture("written"); waitFor("Well done!"); tap("Next", exact = true)
    }

    /** The real model on the device, with a word from a computer voice. A child's voice is harder. */
    @Test fun aSpokenKannadaWordIsHeard() {
        val b = InstrumentationRegistry.getInstrumentation().context.assets.open("akasha.wav").readBytes()
        val pcm = java.nio.ByteBuffer.wrap(b, 44, b.size - 44).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val quiet = 4800; val sound = FloatArray(pcm.remaining() + 2 * quiet).also { for (i in 0 until pcm.remaining()) it[quiet + i] = pcm[i] / 32768f }
        val ear = KannadaListener(context); val t = System.currentTimeMillis()
        val right = ear.judge(sound, "ಆಕಾಶ"); Log.i("KTPIC", "HEARD $right after ${System.currentTimeMillis() - t} ms, loading included")
        assertEquals(KannadaHeard.Yes("ಆಕಾಶ"), right); assertTrue("${ear.judge(sound, "ಮಳೆ")}", ear.judge(sound, "ಮಳೆ") is KannadaHeard.NotYet)
    }

    @Test fun aKannadaLessonIsMetWrittenAndAsked() {
        val kannada = Kannada.parse(context.assets.open("kannada.json").bufferedReader().readText()); val set = kannada.sets[0]
        tap("Kannada", exact = true); tap("Vowels 1")
        set.items.forEach { waitFor("${it.roman}  ·  ${it.english}"); tap("Next", exact = true); waitFor("Write over the letter"); tap("Skip writing") }
        // With a Kannada voice the letter is only heard, so the answers are tried one by one and the first try counts.
        // Without one the letter is shown, and finding it again counts for nothing.
        val tries = set.items.associate { it.id to mutableListOf<Boolean>() }
        repeat(4) {
            await(hasText("Listen. Which letter is it?") or hasText("Find the same letter."))
            if (shown(hasText("Listen. Which letter is it?"))) {
                val offered = set.items.filter { i -> shown(hasText(i.symbol) and hasClickAction()) }
                var n = 0
                while (!shown(hasText("Next"))) tap(offered[n++].symbol, exact = true)
                tries.getValue(offered[n - 1].id) += n == 1
            } else {
                val i = set.items.first { i -> shown(hasText(i.symbol, substring = false) and !hasClickAction()) }
                tap(i.symbol, exact = true)
            }
            tap("Next", exact = true)
        }
        var missed = ""
        repeat(4) { n ->
            waitFor("Which letter is missing?"); val i = set.items.first { i -> shown(hasText(i.gap)) }
            if (n == 0) { missed = i.id; val w = set.items.first { o -> o != i && shown(hasText(o.symbol) and hasClickAction()) }; tap(w.symbol, exact = true); waitFor("Good try!") }
            tap(i.symbol, exact = true); waitFor(i.word); tap("Next", exact = true)
            tries.getValue(i.id) += n != 0
        }
        val all = tries.values.flatten()
        waitFor("${all.count { it }} of ${all.size} right at the first try")
        val marks = KannadaBook(store).of(child())
        assertEquals(4, marks.size); assertTrue(marks.getValue(missed).missed >= 1)
        tries.forEach { (id, l) -> assertEquals(id, l.count { !it }, marks.getValue(id).missed); assertEquals(id, if (false in l) 0 else 1, marks.getValue(id).box) }
        tap("Back to the lessons"); waitFor("Practise again"); waitFor("Vowels 2  ·  next")
        back(); waitFor("Today's plan")
    }

    /** Finds the line that tells the answer, after two wrong lines when [name] is given. */
    private fun prove(s: ShelfStory, q: ShelfQuestion, name: String? = null) {
        if (!q.prove) return
        waitFor("Which line tells you?")
        if (name != null) { s.lines.filterIndexed { i, _ -> i != q.line }.take(2).forEach { tap(it, exact = true) }; waitFor("The yellow line tells you."); picture(name) }
        tap(s.lines[q.line], exact = true); waitFor(q.because)
    }

    private fun inOrder(s: ShelfStory, name: String? = null) {
        if (s.order.isEmpty()) return
        waitFor("Put the story in order"); val last = s.lines[s.order.last()]
        tap(last, exact = true); waitFor("How did it begin?")
        s.order.forEachIndexed { i, n -> tap(s.lines[n], exact = true); if (i == 0 && name != null) picture(name) }
        waitFor("You put the story in order!"); tap("Next", exact = true)
    }

    @Test fun aSentenceIsBuiltFromTiles() {
        val all = SentenceBuilder.parse(context.assets.open("sentences.json").bufferedReader().readText()).levels[0]
        tap("Reading", exact = true); tap("Build a sentence")
        repeat(SentenceBuilder.ROUND) { n ->
            waitFor("Tap the first word.")
            val s = all.first { l -> l.split(' ').all { w -> shown(hasText(w)) } }; val words = s.split(' ')
            if (n == 0) { (words.drop(1) + words[0]).forEach { tap(it, exact = true) }; waitFor("Which word has a big letter?"); picture("sentence")
                turn(sideways = true); waitFor("Tap the first word."); picture("sideways")
                turn(sideways = false); waitFor("Tap the first word.") }
            words.forEach { tap(it, exact = true) }
            ui.waitUntil(10_000) { shown(hasText(s, substring = true)) }; if (n == 0) picture("built"); tap("Next", exact = true)
        }
        waitFor("You built 4 sentences!"); assertEquals(2, SentenceBook(store).of(child()).level); back()
    }

    /** A small phone is 360 x 640 dp. The answer's page must show what comes next without scrolling. */
    @Test fun nextIsInViewAfterAnAnswer() {
        val m = context.resources.displayMetrics; Log.i("KTPIC", "SCREEN ${m.widthPixels} ${m.heightPixels} ${m.density}")
        val content = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText())
        fun inView(text: String) = ui.waitUntil(5_000) { runCatching { ui.onNode(hasText(text) and hasClickAction()).assertIsDisplayed() }.isSuccess }
        val j = content.journey("animal_life")!!; val i = j.items[1]
        openLesson(j.title, i.symbol); tap("Next", exact = true)
        val q = Quizzes.ask(i.quiz!!, Random(saved().seed * 31 + StepKind.QUIZ.ordinal))[0]
        waitFor(q.prompt); picture("smallask"); ui.onNode(hasText("✕ Stop")).fetchSemanticsNode().let { assertTrue("the page starts at the top: ${it.boundsInRoot}", it.boundsInRoot.top < 60 * m.density) }
         tap(q.options[(q.answerIndex + 1) % q.options.size], exact = true); waitFor("Good try!"); ui.waitForIdle(); picture("smallwrong")
        tap(q.options[q.answerIndex], exact = true); waitFor(q.praise); inView("Next one"); picture("smallright")
    }

    /** The emulator cannot understand speech, so the test says what was heard. */
    @Test fun aStoryIsReadToTheOwl() {
        val heard = ArrayDeque(listOf(listOf("the cat has a nut"), emptyList(), listOf("the pig has a nut"), listOf("the nut is in a bag")))
        app.onActivity { it.setContent { KidsTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            ReadToTutu("t", listOf("The pig has a nut.", "The nut is in a bag."), rememberLessonVoice(), emptyMap(), listen = { _, done -> heard.removeFirst().let { done(it, if (it.isEmpty()) 7 else null) } }, micAllowed = true)
        } } } }
        tap("Read it to Tutu"); waitFor("Line 1 of 2"); tap("Read this line"); waitFor("I did not catch “pig”"); assertTrue(shown(hasContentDescription("pig, read it again"))); picture("tutupart")
        tap("Read it once more"); waitFor("I could not make out the words"); tap("Read it once more"); waitFor("Now I heard every word!"); picture("tutuall")
        tap("Next line"); tap("Read this line"); waitFor("I heard every word!"); tap("I read it all"); waitFor("You read me the whole story")
    }

    @Test fun storiesFollowTheReader() {
        val shelf = StoryShelf.parse(context.assets.open("story_shelf.json").bufferedReader().readText())
        fun read(wrongFirst: Boolean) {
            val story = shelf.next(ShelfBook(store).of(child()))!!
            waitFor(story.title); tap("I read the story")
            story.questions.forEach { q ->
                waitFor(q.ask)
                if (wrongFirst) { tap(q.wrong[0], exact = true); waitFor("Read the yellow line again") }
                tap(q.right, exact = true); if (!wrongFirst) prove(story, q); waitFor(q.because); tap("Next", exact = true)
            }
            inOrder(story); waitFor("You read \"${story.title}\"!")
        }
        tap("Reading", exact = true); tap("Stories just for me")
        read(false); assertEquals(2, ShelfBook(store).of(child()).level)
        tap("Watch the story"); tap("What happens next?"); tap("Another story")
        read(true); assertTrue(ShelfBook(store).of(child()).hard); assertEquals(2, ShelfBook(store).of(child()).level)
        tap("Another story"); read(true); assertEquals("two hard ones: easier", 1, ShelfBook(store).of(child()).level)
        back(); waitFor("Stories just for me")
    }

    @Test fun shapesOpenFromTheHomeScreen() {
        tap("Shapes", exact = true); tap("Shapes and measuring"); tap("How many corners?")
        waitFor("It is round all the way."); tap("Next", exact = true)
        assertEquals(StepKind.SORT, saved().kind)
    }

    @Test fun aLittleWordGoesBackIntoItsSentence() {
        openLesson("🔑  Little words", "the")
        waitFor("You will see this little word"); tap("Next", exact = true)
        tap("the", exact = true); tap("Next", exact = true)
        tap("Skip tracing")
        waitFor("A cat is on ___ bed."); tap("the", exact = true)
        waitFor("A cat is on the bed."); tap("Next", exact = true)
        waitFor("the lesson done!")
        assertEquals(listOf(true, true), saved().answers.map { it.correct })
        tap("Back to today's plan"); waitFor("Today's plan")
    }

    @Test fun todaysPlanEndsAndSaysItIsEnough() {
        waitFor("Today's plan"); waitFor("A game")
        val plan = DayPlans(store).today(Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText()), child())
        assertEquals(3, plan.size)
        plan.forEach { MasteryTracker(store).apply(child(), LessonOutcome(it.pick.item.id, listOf(true), 0, true)) }
        app.recreate()
        waitFor("Today's plan is done"); waitFor("That is enough for today.")
        assertFalse(shown(hasText("▶  Play")))
    }

    @Test fun aNumberIsMadeOnTheAbacus() {
        openLesson("Numbers 11 to 20", "13")
        waitFor("One ten and three more."); tap("Next", exact = true)
        waitFor("How many dots are there?"); tap("13", exact = true); tap("Next", exact = true)
        waitFor("Make 13 on the abacus."); tap("＋ a ten"); tap("Check", exact = true)
        waitFor("You made 10.")
        repeat(3) { tap("＋ a one") }
        tap("Check", exact = true); tap("Next", exact = true)
        assertEquals(StepKind.TRACE, saved().kind)
        assertEquals("the first check counts", listOf(true, false), saved().answers.map { it.correct })
    }

    @Test fun aSumIsSeenHeardAndWorkedOut() {
        openLesson("Add and take away", "Adding up to 5")
        waitFor("put them together"); tap("Next", exact = true)
        for (kind in listOf(StepKind.SHOW, StepKind.PROBLEM, StepKind.SUM, StepKind.MISSING)) {
            assertEquals(kind, saved().kind)
            val sums = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText()).journey("adding_and_taking_away")!!
            val f = QuestionFactory.factFor(kind, sums.items[0].sums!!, saved().seed)
            tap(if (kind == StepKind.MISSING) "${f.b}" else "${f.a + f.b}", exact = true); tap("Next", exact = true)
        }
        waitFor("Adding up to 5 lesson done!")
        assertEquals(List(4) { true }, saved().answers.map { it.correct })
    }

    @Test fun theNumberLineAndOddAndEvenLessonsRunToTheEnd() {
        val content = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText())
        for ((card, title) in listOf("📏  Number line" to "Jump back from 20", "🔁  Number patterns" to "Odd and even, up to 10")) {
            val item = content.journeys.flatMap { it.items }.first { it.symbol == title }
            openLesson(card, title)
            waitFor(item.idea!!.teach); tap("Next", exact = true)
            for (kind in item.idea!!.steps) {
                assertEquals(kind, saved().kind)
                val q = NumberIdeas.ask(kind, item.idea!!, Random(saved().seed * 31 + kind.ordinal), saved().seed)!!
                tap(q.options[q.answerIndex], exact = true); tap("Next", exact = true)
            }
            waitFor("$title lesson done!")
            assertTrue(saved().answers.size == item.idea!!.steps.size && saved().answers.all { it.correct })
            tap("Back to the list"); tap("‹ Back"); tap("‹ Back")
        }
    }

    @Test fun eachSubjectOnTheHomeScreenOpensItsOwnLessons() {
        tap("Science", exact = true); waitFor("The world around us")
        assertFalse(shown(hasText("Numbers to maths", substring = true)))
        tap("‹ Back"); tap("Maths", exact = true); waitFor("Numbers to maths")
        assertFalse(shown(hasText("The world around us", substring = true)))
        // The last stop is the one furthest down the trail.
        tap("Number patterns"); waitFor("Odd and even, up to 10")
    }

    @Test fun scienceAndListeningLessonsRunToTheEnd() {
        val content = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText())
        for ((card, id) in listOf("🔬  The world around us" to "science:alive", "👂  Listening games" to "listen:rhyme-1")) {
            val item = content.journeys.flatMap { it.items }.first { it.id == id }
            openLesson(card, item.symbol)
            waitFor(item.sorting!!.groups[1].why); tap("Next", exact = true)
            for (kind in SortingQuestions.steps) {
                assertEquals(kind, saved().kind)
                val q = SortingQuestions.ask(kind, item.sorting!!, Random(saved().seed * 31 + kind.ordinal), saved().seed)!!
                tap(q.options[q.answerIndex], exact = true); tap("Next", exact = true)
            }
            waitFor("${item.symbol} lesson done!")
            assertEquals(List(3) { if (item.sorting!!.listen) Skill.LISTENING else Skill.SORTING }, saved().answers.map { it.skill })
            tap("Back to the list"); tap("‹ Back"); tap("‹ Back")
        }
    }

    @Test fun aWrongAnswerShowsWhyAndTheChildCanClapAlong() {
        openLesson("👂  Listening games", "Clap the word")
        ui.onNode(hasContentDescription("tiger, 2 claps")).performScrollTo().performClick()
        tap("Next", exact = true)
        val item = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText()).journeys.flatMap { it.items }.first { it.id == "listen:claps" }
        val q = SortingQuestions.ask(StepKind.SORT, item.sorting!!, Random(saved().seed * 31 + StepKind.SORT.ordinal), saved().seed)!!
        val wrong = q.options.indices.first { it != q.answerIndex }
        fun beats(i: Int) = q.beats[i].let { hasContentDescription("${it.word}, ${it.parts.size} ${if (it.parts.size == 1) "clap" else "claps"}") }
        tap("Clap here")
        ui.onNode(hasContentDescription("1 clap. ", substring = true), useUnmergedTree = true).assertExists()
        assertFalse("the beats would give the answer", shown(beats(0)))
        assertTrue("tapping the drum is not an answer", saved().answers.isEmpty())
        tap(q.options[wrong], exact = true)
        waitFor(q.why[wrong])
        q.options.indices.forEach { ui.onNode(beats(it)).assertExists() }
        tap(q.options[q.answerIndex], exact = true); tap("Next", exact = true)
        assertEquals(listOf(false), saved().answers.map { it.correct })
    }

    @Test fun theStartingCheckChoosesTheNextLesson() {
        tap("Find my starting place"); tap("🔢  Maths")
        val content = Content.parse(context.assets.open("learning_journeys.json").bufferedReader().readText())
        waitFor("I don't know this yet")
        tap("I don't know this yet")
        waitFor("Your starting place is ${content.journeys.first { it.id == "numbers_to_maths" }.title}.")
        assertEquals(mapOf("maths" to "numbers_to_maths"), Placement(store).all(child()))
        assertTrue("nothing is counted as learned", MasteryTracker(store).all(child()).isEmpty())
        tap("Finish"); waitFor("▶  Play")
    }

    @Test fun newQuestionsShowWhatAChildKnows() {
        // Two clean lessons on two days for a few sums, so there is something to ask about.
        for (day in 1L..2L) for (id in listOf("sums:add-5", "sums:take-5", "bond:5", "line:10"))
            MasteryTracker(store) { day * MasteryTracker.DAY_MS }.apply(child(), LessonOutcome(id, listOf(true, true), 0, false))
        DayPlans(store).forget(child())   // the plan made at the start of this test knew nothing of those lessons
        app.recreate()
        tap("Show what you know")
        val total = Regex("1 of (\\d+)").let { r -> await(hasText("1 of ", substring = true)); ui.onNode(hasText("1 of ", substring = true)).fetchSemanticsNode().config[SemanticsProperties.Text].first().text.let { r.find(it)!!.groupValues[1].toInt() } }
        repeat(total) { n -> waitFor("${n + 1} of $total"); tap("I don't know this yet") }
        waitFor("We will practise the others together.")
        val e = CheckUpBook(store).all(child())
        assertEquals(total, e.values.sumOf { it.asked }); assertEquals(0, e.values.sumOf { it.right })
        assertTrue("levels stay", MasteryTracker(store).all(child()).values.all { it.level == Mastery.DEVELOPING })
        tap("Finish"); waitFor("Let's remember")
    }

    @Test fun aGrownUpSetsThePinAndDeletesTheOnlyChild() {
        val before = child()
        tap("For grown-ups"); tap("Parent dashboard")
        waitFor("What is ")
        val sum = ui.onNode(hasText("What is ", substring = true)).fetchSemanticsNode().config[SemanticsProperties.Text].first().text
        val (a, b) = Regex("(\\d+) × (\\d+)").find(sum)!!.destructured
        ui.onNode(hasSetTextAction()).performTextInput("1"); tapInDialog("Continue")
        waitFor("Not quite")
        val next = ui.onNode(hasText("What is ", substring = true)).fetchSemanticsNode().config[SemanticsProperties.Text].first().text
        val (c, d) = Regex("(\\d+) × (\\d+)").find(next)!!.destructured
        assertTrue("$a × $b", a.toInt() * b.toInt() != 1)
        ui.onNode(hasSetTextAction()).performTextInput("${c.toInt() * d.toInt()}"); tapInDialog("Continue")
        waitFor("Choose a 4-digit PIN")
        ui.onNode(hasSetTextAction()).performTextInput("2468"); tapInDialog("Set PIN")
        tap("Remove student")
        tapInDialog("Delete")
        assertNotEquals(before, child())
        assertEquals(1, ProgressRepository(store).students().size)
        ui.onNodeWithTextShown("Progress – Student 1")
    }

    /** The folder of the saved data is closed, which the app meets like a full phone. */
    @Test fun aFullPhoneSaysThatTheChildIsNotDeletedAndFinishesLater() {
        val before = child(); val folder = File(context.applicationInfo.dataDir, "shared_prefs")
        val photo = craftPhotos(context).file(before, "puppet").apply { parentFile!!.mkdirs(); writeText("photo") }
        ParentPin(store, now = { System.currentTimeMillis() }).set("2468")
        tap("For grown-ups"); tap("Parent dashboard"); ui.onNode(hasSetTextAction()).performTextInput("2468"); tapInDialog("Unlock")
        try {
            assertTrue(folder.setWritable(false) && !folder.canWrite())
            tap("Remove student"); tapInDialog("Delete"); waitFor("Student 1 is not deleted yet"); waitFor("All of Student 1's records and photos are still on this phone"); picture("notdeleted")
            assertEquals(before, child()); assertTrue(photo.exists())
            tapInDialog("OK"); waitFor("is not deleted yet"); tap("Try again"); tapInDialog("OK"); assertEquals(before, child()); assertTrue(photo.exists())
        } finally { folder.setWritable(true) }
        tap("Try again"); ui.waitUntil(15_000) { child() != before }
        assertFalse(photo.exists()); assertTrue(removals(context).all().isEmpty()); ui.waitUntil(15_000) { !shown(hasText("is not deleted yet", substring = true)) }
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onNodeWithTextShown(text: String) {
        waitFor(text); onNode(hasText(text)).performScrollTo().assertIsDisplayed()
    }
}
