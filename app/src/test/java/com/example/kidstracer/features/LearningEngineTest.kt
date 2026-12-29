package com.example.kidstracer.features

import com.example.kidstracer.features.learning.Journey
import com.example.kidstracer.features.learning.StoryScene
import com.example.kidstracer.features.learning.Content
import com.example.kidstracer.features.learning.LessonOutcome
import com.example.kidstracer.features.learning.Mastery
import com.example.kidstracer.features.learning.LearningItem
import com.example.kidstracer.features.learning.Skill
import com.example.kidstracer.features.learning.Story
import com.example.kidstracer.features.learning.MasteryTracker
import com.example.kidstracer.features.learning.QuestionFactory
import com.example.kidstracer.features.learning.Say
import com.example.kidstracer.features.learning.StepKind
import com.example.kidstracer.features.learning.VoiceAnswers
import com.example.kidstracer.features.learning.WordBuild
import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.sketch.Sketch
import com.example.kidstracer.features.sketch.SketchStroke
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.Ruling
import com.example.kidstracer.features.worksheet.engine.SavedWork
import com.example.kidstracer.features.worksheet.engine.TracePosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

private class Mem : KeyValueStore {
    val m = HashMap<String, Any>()
    override fun getString(key: String) = m[key] as String?
    override fun putString(key: String, value: String) { m[key] = value }
    override fun getInt(key: String, default: Int) = (m[key] as Int?) ?: default
    override fun putInt(key: String, value: Int) { m[key] = value }
    override fun getLong(key: String, default: Long) = (m[key] as Long?) ?: default
    override fun putLong(key: String, value: Long) { m[key] = value }
    override fun remove(key: String) { m.remove(key) }
}

class LearningEngineTest {
    private val content: Content by lazy {
        val f = listOf("src/main/assets/learning_journeys.json", "app/src/main/assets/learning_journeys.json").map(::File).first { it.exists() }
        Content.parse(f.readText())
    }
    private var clock = 1_000_000_000L
    private val day = MasteryTracker.DAY_MS
    private fun tracker(s: KeyValueStore = Mem()) = MasteryTracker(s) { clock }
    /** Three clean lessons on three days: the quickest honest way to Mastered. */
    private fun master(t: MasteryTracker, id: String) = repeat(3) { clock += day; t.apply("kid", good(id)) }
    private fun good(id: String) = LessonOutcome(id, listOf(true, true, true), 0, true)
    private fun bad(id: String) = LessonOutcome(id, listOf(true, false, true), 1, true)

    // ---- content ----
    @Test fun longerWordsHaveFourSoundsAndEveryOneIsAskedFor() {
        val j = content.journey("longer_words")!!
        assertTrue(j.items.all { it.blend.size == 4 && it.symbol.length == 4 })
        for (i in j.items) for (seed in 1..20) {
            val b = QuestionFactory.build(i, j.items, Random(seed))!!
            assertEquals(6, b.tiles.size); assertTrue(i.symbol.toList().all { it in b.tiles })
            assertEquals(3, QuestionFactory.read(i, j.items, Random(seed))!!.options.toSet().size)
        }
        assertEquals(listOf(StepKind.MEET, StepKind.BLEND, StepKind.BUILD, StepKind.HEAR, StepKind.READ), QuestionFactory.lessonSteps(j, j.items[0]))
    }

    @Test fun shippedContentHasNoProblems() { assertEquals(emptyList<String>(), content.problems()) }

    @Test fun validatorCatchesTheDefectsFoundInReview() {
        fun item(id: String, sym: String, bad: String) =
            """{"id":"$id","symbol":"$sym","cue":"","emoji":"x","quantity":1,"confusable":[$bad]}"""
        fun parse(vararg items: String) = Content.parse(
            """{"schema_version":"1","review_status":"draft","journeys":[{"id":"j","title":"t","emoji":"","blurb":"","trace_prefix":"","steps":["MEET","TRACE"],"items":[${items.joinToString(",")}]}]}"""
        ).problems()
        assertTrue(parse(item("n:1", "1", "\"2\",\"2\""), item("n:2", "2", "")).any { it.contains("duplicate look-alikes") })
        assertTrue(parse(item("n:6", "6", "\"6\",\"9\""), item("n:9", "9", "")).any { it.contains("lists itself") })
        assertTrue(parse(item("n:1", "1", "\"7\"")).any { it.contains("not in this journey") })
        assertTrue(parse(item("n:1", "1", ""), item("n:1", "2", "")).any { it.contains("duplicate item ids") })
        assertEquals(emptyList<String>(), parse(item("n:1", "1", "\"2\""), item("n:2", "2", "\"1\"")))
    }

    @Test fun contentIsValid() {
        assertEquals(54, content.journeys.size); assertEquals(emptyList<String>(), content.problems())
        for (j in content.journeys) {
            assertTrue(j.steps.contains(StepKind.MEET) && (j.steps.contains(StepKind.TRACE) || j.items.all { it.isWide || it.blend.size > 3 }))
            assertEquals("ids must be unique", j.items.size, j.items.map { it.id }.toSet().size)
            for (i in j.items) {
                assertTrue("${i.id} symbol", i.symbol.isNotBlank()); assertTrue("${i.id} picture", i.emoji.isNotBlank())
                assertEquals("${i.id} has duplicate look-alikes", i.confusableWith.size, i.confusableWith.toSet().size)
                assertTrue("${i.id} lists itself as a look-alike", i.symbol !in i.confusableWith)
                assertTrue("${i.id} look-alike not in this journey", i.confusableWith.all { c -> j.items.any { it.symbol == c } })
            }
        }
        assertEquals(26, content.journey("letters_to_reading")!!.items.size)
        assertTrue(content.journey("letters_to_reading")!!.items.all { it.cue.isNotBlank() })
        assertEquals((1..10).toList(), content.journey("numbers_to_maths")!!.items.map { it.quantity })
        assertTrue("content must say it still needs review", content.reviewStatus.startsWith("draft"))
    }

    @Test fun wordCuesMatchTheStrokeDataFile() {
        val f = listOf("src/main/assets/kidstracer_stroke_data.json", "app/src/main/assets/kidstracer_stroke_data.json").map(::File).first { it.exists() }
        val lib = com.example.kidstracer.features.worksheet.data.StrokeLibrary.parse(f.readText())
        for (i in content.journey("letters_to_reading")!!.items) assertEquals(i.id, lib.cueFor(i.symbol[0]), i.cue)
    }

    // ---- questions ----
    @Test fun everyQuestionHasExactlyOneRightAnswerAndTeachesWhenWrong() {
        for (j in content.journeys) for (item in j.items) for (kind in QuestionFactory.lessonSteps(j, item)) {
            val q = QuestionFactory.forStep(kind, item, j.items, Random(7)) ?: continue
            assertEquals("${item.id} $kind", q.options.size, q.options.toSet().size)
            assertTrue(q.options.size >= 2 && q.answerIndex in q.options.indices)
            val picture = kind == StepKind.BLEND || kind == StepKind.READ || (kind == StepKind.RECALL && item.cue.isNotBlank())
            if (item.sums != null || item.idea != null || item.sorting != null || item.experiment != null || item.hands != null) { assertTrue(kind == StepKind.PREDICT || q.explanation.isNotBlank() && q.hint.isNotBlank()); continue }   // see MathsLessonsTest, NumberIdeasTest , SortingTest and WordsAndPlanTest
            if (item.fresh.isNotEmpty()) { assertTrue(item.fresh.any { it.emoji == q.stimulus && q.options[q.answerIndex] in it.symbol }); continue }
            if (item.chain.isNotEmpty()) { assertTrue(q.options[q.answerIndex] in item.chain.dropLast(1).map { it.emoji }); continue }
            val s = item.sentence
            val shown = when {
                item.story != null -> (if (kind == StepKind.ANSWER) item.story!!.first else item.story!!.later).answer
                kind == StepKind.SENTENCE -> "${s!!.whoEmoji} ${s.whereEmoji}"
                kind == StepKind.ANSWER -> if (q.prompt.startsWith("What")) s!!.whoEmoji else s!!.whereEmoji
                picture -> item.emoji
                else -> item.symbol
            }
            assertEquals(shown, q.options[q.answerIndex])
            assertTrue(q.hint.isNotBlank()); assertTrue("explains", q.explanation.length > 10)
        }
    }

    @Test fun phonicsQuestionsNeverGiveTheAnswerAwayAndNeverOfferTwoRightAnswers() {
        val sounds = content.journey("letter_sounds")!!
        for (item in sounds.items) {
            val q = QuestionFactory.sound(item, sounds.items, Random(3))!!
            assertTrue("${item.id} speech must not say the letter", !q.speak.contains(" ${item.symbol} ", ignoreCase = true))
            // c and k both say "kuh": only the real answer may have that sound among the options.
            assertEquals(1, q.options.count { o -> sounds.items.first { it.symbol == o }.sound == item.sound })
        }
        val words = content.journey("blend_and_read")!!
        for (w in words.items) {
            val b = QuestionFactory.blend(w, words.items, Random(5))!!
            assertTrue("${w.id} blend speech must not say the word", !b.speak.lowercase().contains(w.symbol))
            assertEquals(w.symbol.length, w.blend.size)
            val r = QuestionFactory.read(w, words.items, Random(5))!!
            assertEquals(3, r.options.size)
            assertEquals(w.symbol, r.stimulus)
        }
    }

    @Test fun noQuestionPrintsItsOwnAnswer() {
        for (j in content.journeys) for (item in j.items) for (kind in QuestionFactory.lessonSteps(j, item)) for (seed in 1..20) {
            val q = QuestionFactory.forStep(kind, item, j.items, Random(seed)) ?: continue
            val right = q.options[q.answerIndex]
            for ((where, text) in listOf("prompt" to q.prompt, "stimulus" to q.stimulus, "quiet prompt" to q.quietPrompt, "quiet stimulus" to q.quietStimulus, "hint" to q.hint)) {
                val at = "${item.id} $kind $where: '$text'"
                // A hint needs words such as "the", and without a voice the child matches the written word.
                if (item.gap != null && where in listOf("hint", "quiet prompt", "quiet stimulus")) continue
                // Finding the answer in the story is the task here; every line is in view, so none is singled out.
                // The answer can be a number of the sum itself (4 take away 2), so only the hint is held to this.
                if ((item.sums != null || item.idea != null) && where != "hint") continue
                if (item.story != null && kind == StepKind.ANSWER && where == "stimulus") { assertEquals(item.story!!.lines.joinToString("\n"), text); continue }
                assertFalse(at, text.split(Regex("[^\\p{L}\\p{N}]+")).any { it.equals(right, ignoreCase = true) })
                assertFalse(at, right in text && right.any { it.code > 0x2000 })
                // Letter answers: neither the picture's word nor the spelled sound may be on screen, both show the letter.
                if (item.cue.isNotBlank() && kind != StepKind.RECALL) {
                    assertFalse(at, text.split(Regex("[^\\p{L}\\p{N}]+")).any { it.equals(item.cue, ignoreCase = true) })
                }
            }
        }
    }

    @Test fun lettersThatSoundTheSameAreNeverBothOffered() {
        for (id in listOf("letters_to_reading", "letter_sounds")) {
            val j = content.journey(id)!!
            val byAnswer = j.items.associateBy { it.symbol } + j.items.associateBy { it.emoji }
            for (item in j.items) for (kind in listOf(StepKind.FIND, StepKind.RECALL)) for (seed in 1..30) {
                val q = QuestionFactory.forStep(kind, item, j.items, Random(seed))!!
                val shown = q.options.map { byAnswer.getValue(it).symbol.lowercase() }.toSet()
                assertEquals(3, shown.size)
                for (pair in listOf(setOf("c", "k"), setOf("c", "q"), setOf("k", "q"), setOf("g", "j"), setOf("x", "z")))
                    assertFalse("${item.id} $kind offers $shown", item.symbol.lowercase() in pair && shown.containsAll(pair))
            }
        }
    }

    @Test fun numberRecallAsksForTheNextNumber() {
        val j = content.journey("numbers_to_maths")!!
        assertEquals("Remember! Which number comes just after six?", QuestionFactory.recall(j.items[6], j.items, Random(1)).prompt)
        assertEquals("Remember! Which number comes just before two?", QuestionFactory.recall(j.items[0], j.items, Random(1)).prompt)
        assertFalse("the question says the number aloud", QuestionFactory.find(j.items[6], j.items, Random(1)).canSay)
    }

    /** Everything the app can print or give to the phone's voice for a question. */
    private fun allText(q: com.example.kidstracer.features.learning.Question) =
        listOf(q.prompt, q.stimulus, q.hint, q.explanation, q.praise, q.speak, q.quietPrompt) + q.script.filterIsInstance<Say.Words>().map { it.text }

    @Test fun noMadeUpSoundIsEverPrintedOrSpoken() {
        val fake = Regex("\\b([b-df-hj-np-tv-z]+(uh|eh|ah|aw)|ah|aw|uh|eh|ih|ks)\\b", RegexOption.IGNORE_CASE)
        assertTrue(fake.containsMatchIn("say buh now")); assertFalse(fake.containsMatchIn("the sun is up"))
        for (j in content.journeys) for (item in j.items) for (kind in QuestionFactory.lessonSteps(j, item)) {
            val q = QuestionFactory.forStep(kind, item, j.items, Random(4)) ?: continue
            for (text in allText(q)) assertFalse("${item.id} $kind: $text", fake.containsMatchIn(text))
        }
    }

    @Test fun everySoundIsARealPhonemeAndWordsUseTheSoundsAlreadyTaught() {
        val byId = content.phonemes.associateBy { it.id }
        val taught = content.journey("letter_sounds")!!.items.associate { it.symbol to it.sound }
        assertEquals(26, taught.size)
        assertEquals("every sound listed is taught", byId.keys, taught.values.toSet())
        assertEquals("c and k share one sound", taught["c"], taught["k"])
        fun ipa(word: String) = content.journey("blend_and_read")!!.items.first { it.symbol == word }.blend.joinToString("") { byId.getValue(it).ipa }
        assertEquals(
            listOf("kæt", "dɒɡ", "pɪɡ", "sʌn", "bʌs", "hæt", "bɛd", "fɒks", "bʌɡ", "hɛn", "kæp", "mæp"),
            content.journey("blend_and_read")!!.items.map { ipa(it.symbol) },
        )
    }

    @Test fun theValidatorCatchesBadSounds() {
        fun withWord(blend: String, ipa: String = "k") = Content.parse(
            """{"schema_version":"1","phonemes":[{"id":"k","ipa":"$ipa","kind":"STOP","example":"cat","guide":"g"},{"id":"a","ipa":"æ","kind":"VOWEL","example":"a","guide":"g"}],
            "journeys":[{"id":"j","title":"t","steps":["MEET","TRACE"],"items":[
            {"id":"s:c","symbol":"c","emoji":"x","sound":"k"},{"id":"w:ca","symbol":"ca","emoji":"y","blend":[$blend]}]}]}""").problems()
        assertEquals(emptyList<String>(), withWord("\"k\",\"a\""))
        assertTrue(withWord("\"k\"").any { "one sound for each letter" in it })
        assertTrue(withWord("\"kuh\",\"a\"").any { "unknown sound" in it })
        assertTrue(withWord("\"a\",\"a\"").any { "was taught as" in it })
        assertTrue(withWord("\"k\",\"a\"", ipa = "kə").any { "extra vowel" in it })
    }

    @Test fun recordingAsksForPartOfAWordNotTheWord() {
        val by = content.phonemes.associateBy { it.id }
        assertEquals("only the start of ball", by.getValue("b").part); assertEquals("ball", by.getValue("b").word)
        assertEquals("only the start of cat or kite", by.getValue("k").part); assertEquals("cat", by.getValue("k").word)
        assertEquals("only the end of fox", by.getValue("ks").part); assertEquals("fox", by.getValue("ks").word)
    }

    @Test fun soundsArePlayedOnlyWhenEveryRecordingExists() {
        val words = content.journey("blend_and_read")!!
        val q = QuestionFactory.blend(words.items[0], words.items, Random(1))!!
        assertEquals(listOf("k", "a", "t"), q.sounds)
        assertEquals(q.script, VoiceAnswers.script(q) { true })
        val partly = VoiceAnswers.script(q) { it != "t" }
        assertTrue("one missing sound means words only", partly.all { it is Say.Words })
        assertFalse("the word is not given away", partly.any { "cat" in (it as Say.Words).text })
    }

    @Test fun xIsTaughtAtTheEndOfAWordAndNeverClashesWithF() {
        val j = content.journey("letter_sounds")!!
        val x = j.items.first { it.symbol == "x" }; val f = j.items.first { it.symbol == "f" }
        assertEquals("Which letter does this end with?", QuestionFactory.find(x, j.items, Random(1)).prompt)
        assertTrue(QuestionFactory.recall(x, j.items, Random(1)).prompt.contains("ends with x"))
        for (seed in 1..60) assertFalse("fox also starts with f", x.emoji in QuestionFactory.recall(f, j.items, Random(seed)).options)
    }

    @Test fun blendingIsByEarWheneverTheVoiceWorks() {
        val words = content.journey("blend_and_read")!!
        for (w in words.items) {
            val q = QuestionFactory.blend(w, words.items, Random(2))!!
            assertFalse(w.id, w.symbol.any { c -> q.stimulus.contains(c) })
            assertEquals("with no voice the letters are needed", w.symbol, q.quietStimulus.filter { it.isLetter() })
        }
    }

    @Test fun everyWordCanBeBuiltFromItsTilesAndTheExtraTilesAreFair() {
        val words = content.journey("blend_and_read")!!
        for (w in words.items) for (seed in 1..20) {
            val b = QuestionFactory.build(w, words.items, Random(seed))!!
            assertEquals(w.symbol.length + 2, b.tiles.size)
            val extra = b.tiles.toMutableList().also { t -> w.symbol.forEach { t.remove(it) } }
            assertEquals(2, extra.size); assertTrue(extra.none { it in w.symbol })
            assertEquals("one wrong vowel", 1, extra.count { it in "aeiou" })
            if (w.symbol.any { it in "ck" }) assertTrue("k spells the same sound as c", extra.none { it in "ckq" })
            var s = b
            for (c in w.symbol) s = s.place(s.tiles.indices.first { s.tiles[it] == c && !s.used(it) })
            assertTrue(w.id, s.solved); assertEquals(0, s.misses)
        }
        assertNull(QuestionFactory.build(content.journey("letters_to_reading")!!.items[0], words.items, Random(1)))
    }

    @Test fun aWrongWordKeepsItsRightLettersAndCountsAsOneMiss() {
        var b = WordBuild("cat", listOf('t', 'o', 'c', 'a', 'm'))
        b = b.place(2).place(1).place(0)                       // c o t
        assertTrue(b.full); assertFalse(b.solved)
        b = b.settle()
        assertEquals(listOf('c', null, 't'), listOf(b.letterAt(0), b.letterAt(1), b.letterAt(2))); assertEquals(1, b.misses)
        b = b.place(3)
        assertTrue(b.solved); assertEquals(b, b.lift(0)); assertEquals(b, b.settle())
        // A word with the same letter twice needs both tiles, and either tile fits either place.
        val mum = WordBuild("mum", listOf('m', 'u', 'm')).place(2).place(1).place(0)
        assertTrue(mum.solved)
        val part = WordBuild("cat", listOf('c', 'a', 't')).place(0)
        assertEquals("a used tile cannot be placed twice", part, part.place(0)); assertFalse(part.lift(0).used(0))
    }

    @Test fun wordPicturesAreDistinctSoNoTwoWordsShareAnEmoji() {
        val words = content.journey("blend_and_read")!!.items
        assertEquals(words.size, words.map { it.emoji }.toSet().size)
    }

    @Test fun phonicsStepsApplyOnlyWhereTheContentSupportsThem() {
        val sounds = content.journey("letter_sounds")!!; val words = content.journey("blend_and_read")!!
        assertTrue(QuestionFactory.lessonSteps(sounds, sounds.items[0]).contains(StepKind.SOUND))
        assertFalse(QuestionFactory.lessonSteps(sounds, sounds.items[0]).contains(StepKind.BLEND))
        assertTrue(QuestionFactory.lessonSteps(words, words.items[0]).containsAll(listOf(StepKind.BLEND, StepKind.READ)))
        assertNull(QuestionFactory.sound(content.journey("letters_to_reading")!!.items[0], emptyList(), Random(1)))
    }

    @Test fun hearingAWordAsksForTheWrittenWordAndNeverShowsIt() {
        val words = content.journey("blend_and_read")!!
        for (w in words.items) {
            val q = QuestionFactory.hear(w, words.items, Random(4))!!
            assertEquals(w.symbol, q.options[q.answerIndex]); assertTrue(q.options.all { o -> words.items.any { it.symbol == o } })
            assertFalse(q.prompt.contains(w.symbol) || q.stimulus.contains(w.symbol) || q.quietPrompt.contains(w.symbol))
            assertEquals("with no voice the picture asks", w.emoji, q.quietStimulus)
            assertTrue("no letter sound is claimed", q.sounds.isEmpty()); assertFalse("repeating it proves nothing", q.canSay)
        }
    }

    @Test fun aSentenceCannotBeAnsweredFromOneWordOrByEar() {
        val j = content.journey("first_sentences")!!
        for (i in j.items) for (seed in 1..20) {
            val s = i.sentence!!
            val q = QuestionFactory.sentence(i, j.items, Random(seed))!!
            assertEquals(4, q.options.toSet().size)
            assertTrue("no picture stands out", q.options.flatMap { it.split(" ") }.groupingBy { it }.eachCount().values.all { it == 2 })
            assertEquals("two pictures have the first word", 2, q.options.count { it.startsWith(s.whoEmoji + " ") })
            assertEquals("two pictures have the last word", 2, q.options.count { it.endsWith(" " + s.whereEmoji) })
            assertFalse("the voice does not read it for the child", s.who in q.speak || s.where in q.speak)
            val a = QuestionFactory.answer(i, j.items, Random(seed))!!
            assertTrue("both words are offered", s.whoEmoji in a.options && s.whereEmoji in a.options)
            val fits = j.items.map { if (a.prompt.startsWith("What")) it.sentence!!.who else it.sentence!!.where }
            assertTrue("the third choice fits the question", a.said.first { it != s.who && it != s.where } in fits)
            assertFalse("the question does not name the answer", a.said[a.answerIndex] in a.prompt.lowercase().split(" ", "?"))
        }
        assertEquals("both questions are asked", 2, (1..20).map { QuestionFactory.answer(j.items[0], j.items, Random(it))!!.prompt }.toSet().size)
    }

    @Test fun sentencesUseOnlyWordsAlreadyTaughtAndAllTwelveOfThem() {
        val j = content.journey("first_sentences")!!
        assertEquals(content.journey("blend_and_read")!!.items.map { it.symbol }.toSet(), j.items.flatMap { listOf(it.sentence!!.who, it.sentence!!.where) }.toSet())
        assertTrue("a sentence" , j.items.all { it.symbol.first().isUpperCase() && it.symbol.endsWith(".") })
        fun with(i: LearningItem) = content.copy(paths = emptyList(), journeys = content.journeys.takeWhile { it.id != j.id } + j.copy(items = listOf(i))).problems()
        val first = j.items[0]
        assertTrue(with(first.copy(symbol = "The cat is under the bed.")).any { "\"under\" has not been taught" in it })
        assertTrue(with(first.copy(symbol = "The cat is on the hat.")).any { "does not match" in it })
        assertTrue("words come first", content.copy(journeys = content.journeys.reversed()).problems().any { "has not been taught" in it })
    }

    @Test fun aStoryCanBeWatchedAfterwards() {
        for (j in listOf("first_stories", "more_stories")) for (i in content.journey(j)!!.items) {
            val scenes = StoryScene.of(i.story!!, content.pictures)
            assertEquals(i.story!!.lines, scenes.map { it.line })
            assertTrue(i.symbol, scenes.all { s -> s.pictures.any { it != StoryScene.NOT } })
            for (s in scenes) assertEquals(s.line, " not " in s.line, StoryScene.NOT in s.pictures)
        }
        fun scene(line: String) = StoryScene.of(content.journey("first_stories")!!.items[0].story!!.copy(lines = listOf(line)), content.pictures)[0]
        assertEquals(StoryScene.Place("🐔", StoryScene.Spot.ON, "🚌"), scene("The hen is on the bus!").place)
        assertEquals(StoryScene.Place("🐔", StoryScene.Spot.BESIDE, "🚌"), scene("The hen is not in the bus.").place)
        assertEquals(StoryScene.Place("👨", StoryScene.Spot.IN, "🚕"), scene("The man is in a red cab.").place)
        assertNull(scene("The man has a cap.").place); assertTrue(scene("The pig can run and run.").runs)
        assertEquals(listOf("🐔", StoryScene.NOT, "🚌"), StoryScene.of(content.journey("first_stories")!!.items[0].story!!, content.pictures)[3].pictures)
    }

    @Test fun storiesAreReadableAndTheirQuestionsNeedTheStory() {
        for ((id, n) in listOf("first_stories" to 5, "more_stories" to 6)) checkStories(content.journey(id)!!, n)
    }

    private fun checkStories(j: Journey, n: Int) {
        assertEquals(n, j.items.size)
        assertEquals(listOf(StepKind.MEET, StepKind.STORY, StepKind.ANSWER, StepKind.RECALL), QuestionFactory.lessonSteps(j, j.items[0]))
        for (i in j.items) {
            val seen = QuestionFactory.forStep(StepKind.ANSWER, i, j.items, Random(1))!!
            assertEquals(i.story!!.lines.joinToString("\n"), seen.stimulus)
            val hidden = QuestionFactory.forStep(StepKind.RECALL, i, j.items, Random(1))!!
            assertEquals("the story is hidden", "", hidden.stimulus); assertTrue(seen.prompt != hidden.prompt)
            assertTrue("answers are words to read, not pictures", (seen.options + hidden.options).all { o -> o.all { it in 'a'..'z' } })
            assertEquals(Skill.STORIES, Skill.of(StepKind.ANSWER, i, false)); assertEquals(Skill.STORIES, Skill.of(StepKind.RECALL, i, false))
        }
        fun with(change: (Story) -> Story) = j.items[0].let { i ->
            content.copy(paths = emptyList(), journeys = content.journeys.takeWhile { it.id != j.id } + j.copy(items = listOf(i.copy(story = change(i.story!!))))).problems()
        }
        assertEquals(emptyList<String>(), with { it })
        assertTrue(with { it.copy(lines = it.lines + "The cat ran.") }.any { "\"ran\" has not been taught" in it })
        assertTrue(with { it.copy(first = it.first.copy(ask = "Is the ${it.first.answer} on top?")) }.any { "gives the answer away" in it })
        assertTrue(with { it.copy(first = it.first.copy(line = 0)) }.any { "does not hold the answer" in it })
        assertTrue(with { it.copy(first = it.first.copy(wrong = listOf(it.first.answer, "cat"))) }.any { "three different answers" in it })
    }

    @Test fun readingWordsAndUnderstandingSentencesAreDifferentSkills() {
        val w = content.journey("blend_and_read")!!.items[0]; val s = content.journey("first_sentences")!!.items[0]
        assertEquals(Skill.READING, Skill.of(StepKind.HEAR, w, false)); assertEquals(Skill.SENTENCES, Skill.of(StepKind.SENTENCE, s, false))
        assertEquals(Skill.SENTENCES, Skill.of(StepKind.ANSWER, s, false))
        assertNull(QuestionFactory.hear(s, listOf(s), Random(1))); assertNull(QuestionFactory.sentence(w, listOf(w), Random(1)))
        assertEquals("the name does not read the sentence out", "cat + bed", s.name)
    }

    @Test fun countQuestionsShowTheRightNumberOfObjects() {
        val j = content.journey("numbers_to_maths")!!
        for (item in j.items) {
            val q = QuestionFactory.count(item, j.items, Random(1))!!
            assertEquals(item.quantity, q.stimulus.split(" ").size)
        }
        assertNull(QuestionFactory.count(content.journey("letters_to_reading")!!.items[0], emptyList(), Random(1)))
    }

    @Test fun lookAlikeLettersAreOfferedAsWrongAnswers() {
        val pool = content.journey("letters_to_reading")!!.items
        val b = pool.first { it.symbol == "B" }
        val seen = (1..30).flatMap { QuestionFactory.distractors(b, pool, 2, Random(it)) }.map { it.symbol }.toSet()
        assertTrue("B should be tested against P or R", "P" in seen || "R" in seen)
        assertFalse(QuestionFactory.distractors(b, pool, 2, Random(3)).any { it.id == b.id })
    }

    @Test fun lettersSkipTheCountStep() {
        val letters = content.journey("letters_to_reading")!!
        val nums = content.journey("numbers_to_maths")!!
        assertFalse(QuestionFactory.lessonSteps(nums, letters.items[0]).contains(StepKind.COUNT))
        assertTrue(QuestionFactory.lessonSteps(nums, nums.items[0]).contains(StepKind.COUNT))
    }

    // ---- mastery & revision ----
    @Test fun repeatingALessonInOneSittingDoesNotCountTwice() {
        val t = tracker(); val id = "word:cat"
        repeat(10) { t.apply("kid", good(id)); clock += 5 * 60_000 }
        assertEquals(Mastery.PRACTISING, t.levelOf("kid", id)); assertEquals(1, t.record("kid", id)!!.streak)
        clock += day; assertEquals(Mastery.DEVELOPING, t.apply("kid", good(id)).level)
        clock += 60_000; assertEquals(Mastery.DEVELOPING, t.apply("kid", good(id)).level)
        clock += day; assertEquals(Mastery.MASTERED, t.apply("kid", good(id)).level)
    }

    @Test fun anythingNotYetMasteredComesBackTheNextDay() {
        val t = tracker()
        t.apply("kid", good("letter:A")); t.apply("kid", bad("letter:B"))
        assertTrue(t.due("kid").isEmpty())
        clock += day
        assertEquals(setOf("letter:A", "letter:B"), t.due("kid").map { it.itemId }.toSet())
    }

    @Test fun tracingIsRecordedApartFromKnowing() {
        val s = Mem()
        tracker(s).apply("kid", good("letter:A").copy(traced = false))
        assertFalse(tracker(s).record("kid", "letter:A")!!.traced)
        tracker(s).apply("kid", good("letter:A")); tracker(s).apply("kid", good("letter:A").copy(traced = false))
        assertTrue("traced once is remembered", tracker(s).record("kid", "letter:A")!!.traced)
    }

    @Test fun masteryClimbsOnlyThroughIndependentSuccess() {
        val t = tracker(); val id = "letter:B"
        fun next(o: LessonOutcome) = run { clock += day; t.apply("kid", o) }
        assertEquals(Mastery.PRACTISING, next(good(id)).level)          // one lesson proves nothing
        assertEquals(Mastery.PRACTISING, next(bad(id)).level)           // hints/mistakes: no progress
        assertEquals(Mastery.PRACTISING, next(good(id)).level)          // streak 1
        assertEquals(Mastery.DEVELOPING, next(good(id)).level)          // streak 2
        val r = next(good(id))                                          // streak 3
        assertEquals(Mastery.MASTERED, r.level); assertEquals(clock + day, r.dueMs)
    }

    @Test fun hintsPreventMastery() {
        val t = tracker()
        repeat(6) { assertTrue(t.apply("kid", LessonOutcome("x", listOf(true, true), 1, true)).level < Mastery.DEVELOPING) }
    }

    @Test fun spacedRevisionLeadsToRetained() {
        val t = tracker(); val id = "number:5"
        master(t, id)
        assertEquals(Mastery.MASTERED, t.levelOf("kid", id))
        assertTrue("not due yet", t.due("kid").isEmpty())
        clock += day + 1
        assertEquals(listOf(id), t.due("kid").map { it.itemId })
        var r = t.apply("kid", good(id))                                          // first revision remembered
        assertEquals(Mastery.MASTERED, r.level); assertEquals(clock + 3 * day, r.dueMs)
        clock += 3 * day + 1
        r = t.apply("kid", good(id))                                              // second: retained
        assertEquals(Mastery.RETAINED, r.level); assertEquals(clock + 7 * day, r.dueMs)
    }

    @Test fun forgettingAfterAGapStepsBackAndRevisesSoon() {
        val t = tracker(); val id = "letter:d"
        master(t, id)
        clock += day + 1
        val r = t.apply("kid", bad(id))
        assertEquals(Mastery.DEVELOPING, r.level); assertEquals(0, r.reviews)
        assertEquals(clock + MasteryTracker.SOON_MS, r.dueMs)
        assertEquals(1, r.mistakes["answer"])
    }

    @Test fun practisingEarlyDoesNotChangeTheSchedule() {
        val t = tracker(); val id = "letter:A"
        master(t, id)
        val due = t.record("kid", id)!!.dueMs
        clock += 1000
        assertEquals(due, t.apply("kid", good(id)).dueMs)
    }

    @Test fun learnersAreKeptApartAndSurviveRestart() {
        val s = Mem()
        tracker(s).apply("ann", good("letter:A")); tracker(s).apply("ben", bad("letter:A"))
        assertEquals(1, tracker(s).all("ann").size)
        assertEquals(3, tracker(s).record("ann", "letter:A")!!.attempts)
        assertEquals(1, tracker(s).record("ben", "letter:A")!!.hintsUsed)
        assertNull(tracker(s).record("cara", "letter:A"))
    }

    @Test fun corruptStoreIsIgnored() {
        val s = Mem(); s.putString("mastery_v1_kid", "{{ not json")
        assertTrue(tracker(s).all("kid").isEmpty()); assertNotNull(tracker(s).apply("kid", good("a")))
    }

    // ---- saved work ----
    private val spec = AssignmentSpec(title = "A-Z", input = "A-Z", ruling = Ruling.GRID)
    private fun stroke(c: Long) = SketchStroke(listOf(Pt(1.04f, 2f), Pt(30.5f, 40.25f), Pt(99f, 3f)), c, 2.4f)

    @Test fun paperWorkIsSavedAndRestoredExactlyWithColours() {
        val s = Mem(); var t = 5L
        val w = SavedWork(s) { t }
        assertNull(w.loadPaper("kid", spec))
        w.savePaper("kid", spec, listOf(listOf(stroke(0xFF1565C0L), stroke(0xFFD32F2FL)), emptyList(), listOf(stroke(0xFF2E7D32L))))
        val back = SavedWork(s).loadPaper("kid", spec)!!
        assertEquals(3, back.size); assertEquals(2, back[0].size); assertTrue(back[1].isEmpty())
        assertEquals(0xFFD32F2FL, back[0][1].color); assertEquals(3, back[0][0].points.size)
        assertEquals(30.5f, back[0][0].points[1].x, 0.06f); assertEquals(2.4f, back[0][0].width, 0.01f)
        assertNull("another child has none", SavedWork(s).loadPaper("other", spec))
        val sk = Sketch(); sk.load(back[0]); assertEquals(2, sk.strokes.size); assertFalse(sk.canUndo)
        assertTrue(sk.undo().not())
    }

    @Test fun savedWorkIsListedNewestFirstAndCanBeCleared() {
        val s = Mem(); var t = 100L
        val w = SavedWork(s) { t }
        val other = spec.copy(title = "CVC", input = "cat dog")
        w.savePaper("kid", spec, listOf(listOf(stroke(1L))))
        t = 200; w.savePosition("kid", other, TracePosition(3, 2, 1))
        val list = w.list("kid")
        assertEquals(listOf("cat dog", "A-Z"), list.map { it.spec.input })
        assertEquals(TracePosition(3, 2, 1), list[0].position); assertTrue(list[1].hasPaper)
        assertEquals(TracePosition(3, 2, 1), w.loadPosition("kid", other))
        w.clear("kid", spec)
        assertEquals(1, w.list("kid").size); assertNull(w.loadPaper("kid", spec))
    }

    @Test fun anEmptyPageIsNotSavedAndOldEntriesAreDropped() {
        val s = Mem(); var t = 1L
        val w = SavedWork(s) { t }
        w.savePaper("kid", spec, listOf(emptyList()))
        assertTrue(w.list("kid").isEmpty())
        for (i in 1..30) { t = i.toLong(); w.savePaper("kid", spec.copy(input = "n$i"), listOf(listOf(stroke(1L)))) }
        assertEquals(SavedWork.MAX, w.list("kid").size)
        assertEquals("n30", w.list("kid").first().spec.input)
        for (i in 31..60) { t = i.toLong(); w.savePosition("kid", spec.copy(workId = "a$i"), TracePosition(0, 0, 1)) }
        assertEquals("tracing makes room too", SavedWork.MAX, w.list("kid").size); assertEquals(TracePosition(0, 0, 1), w.loadPosition("kid", spec.copy(workId = "a60")))
    }

    @Test fun eachChildKeepsTheirOwnSheetsAndOldOnesAreFound() {
        val s = Mem(); var t = 1L; val w = SavedWork(s) { t }
        w.savePaper("a", spec, listOf(listOf(stroke(1L)))); w.savePosition("b", spec, TracePosition(1, 1, 1))
        // As an older version kept it: the sheets of all children in one list.
        val old = org.json.JSONArray(listOf("a", "b").flatMap { k -> org.json.JSONArray(s.getString("saved_work_v1_$k")).let { l -> List(l.length()) { l.get(it) } } }).toString()
        val m = Mem(); m.putString("saved_work_v1", old); val v = SavedWork(m) { t }
        assertEquals(1, v.loadPaper("a", spec)!!.size); assertEquals(TracePosition(1, 1, 1), v.loadPosition("b", spec))
        for (i in 1..25) { t = 10L + i; v.savePaper("b", spec.copy(input = "n$i"), listOf(listOf(stroke(1L)))) }
        assertEquals(SavedWork.MAX, v.list("b").size); assertEquals("the other child's sheet stays", 1, v.list("a").size)
        v.forget("b"); assertTrue(v.list("b").isEmpty()); assertEquals(1, v.list("a").size)
        v.forget("a"); assertNull(m.getString("saved_work_v1")); assertNull(m.getString("saved_work_v1_a"))
    }

    @Test fun pagesWrittenInTheBackgroundAreNeverReadTooEarly() {
        val w = SavedWork(Mem()); val other = spec.copy(input = "B")
        for (n in 1..40) w.savePaperSoon("kid", spec, listOf(List(n) { stroke(it.toLong()) }))
        w.savePaperSoon("kid", other, listOf(listOf(stroke(1L)))); assertEquals(40, w.loadPaper("kid", spec)!![0].size); assertEquals(1, w.loadPaper("kid", other)!![0].size)
        w.savePaperSoon("kid", spec, listOf(listOf(stroke(1L)))); w.clear("kid", spec); assertNull(w.loadPaper("kid", spec))
    }

    @Test fun savedWorkSurvivesCorruption() {
        val s = Mem(); s.putString("saved_work_v1", "garbage")
        assertTrue(SavedWork(s).list("kid").isEmpty()); assertNotEquals(null, SavedWork(s).keyFor("kid", spec))
    }
}
