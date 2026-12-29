package com.example.kidstracer.features

import org.junit.Assert.assertFalse
import com.example.kidstracer.features.learning.Question
import com.example.kidstracer.features.learning.QuestionFactory
import com.example.kidstracer.features.learning.StepKind
import com.example.kidstracer.features.learning.VoiceAnswers
import com.example.kidstracer.features.learning.VoiceAnswers.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class VoiceAnswersTest {
    private fun q(options: List<String>, answer: Int) =
        Question(StepKind.FIND, "Which one?", "", options, answer, "hint", "Because.", "Wonderful! B is for Ball.")

    private fun picked(r: Result) = (r as? Result.Picked)?.index
    private val letters = q(listOf("D", "B", "P"), 1)
    private val numbers = q(listOf("5", "8", "3"), 1)

    @Test fun lettersAreAcceptedHowChildrenAndRecognisersSayThem() {
        for (said in listOf("b", "B", "bee", "be", "the letter b", "it is bee", "B for ball")) {
            assertEquals("said '$said'", 1, picked(VoiceAnswers.match(letters, listOf(said))))
        }
        assertEquals(0, picked(VoiceAnswers.match(letters, listOf("dee"))))
        assertEquals(2, picked(VoiceAnswers.match(letters, listOf("pee"))))
    }

    @Test fun aNumberCountsOnlyWhenItIsTheOneNumberSaid() {
        for (said in listOf("not eight", "it is not 8", "five or eight", "5 8", "three four five", "ಎಂಟು ಅಲ್ಲ")) assertEquals("said '$said'", null, picked(VoiceAnswers.match(numbers, listOf(said))))
        for (said in listOf("eight", "ate", "it is 8", "eight eight", "I want to say eight", "ಎಂಟು", "8.")) assertEquals("said '$said'", 1, picked(VoiceAnswers.match(numbers, listOf(said))))
        val big = q(listOf("20", "21", "105"), 1)
        assertEquals(1, picked(VoiceAnswers.match(big, listOf("twenty one")))); assertEquals(1, picked(VoiceAnswers.match(big, listOf("twenty-one"))))
        assertEquals(2, picked(VoiceAnswers.match(big, listOf("one hundred and five")))); assertEquals(null, picked(VoiceAnswers.match(big, listOf("twenty or twenty one"))))
    }

    @Test fun namingThePictureIsNotTheSameAsKnowingItsLetter() {
        assertTrue(VoiceAnswers.match(letters, listOf("ball")) is Result.NotSure)
    }

    @Test fun picturesAreAnsweredByTheirWord() {
        val pics = q(listOf("K", "B"), 1).copy(options = listOf("\uD83E\uDE81", "\u26BD"), said = listOf("Kite", "Ball"))
        assertEquals(1, picked(VoiceAnswers.match(pics, listOf("the ball"))))
        assertEquals(0, picked(VoiceAnswers.match(pics, listOf("kite"))))
        assertTrue(VoiceAnswers.match(pics, listOf("ball or kite")) is Result.NotSure)
    }

    @Test fun answersOfMoreThanOneWordAreUnderstood() {
        fun said(answers: List<String>, heard: String) = picked(VoiceAnswers.match(q(listOf("1", "2", "3"), 0).copy(options = answers.map { "🔹 $it" }, said = answers), listOf(heard)))
        val alive = listOf("an animal", "a plant", "not alive")
        assertEquals(listOf(0, 0, 1, 2, null, null, null), listOf("an animal", "it's an animal", "plant", "it is not alive", "alive", "it is not an animal", "a plant or an animal").map { said(alive, it) })
        assertEquals(listOf(0, 2, 1), listOf("two legs", "it has 6 legs", "four legs").map { said(listOf("2 legs", "4 legs", "6 legs"), it) })
        assertEquals(listOf(1, 0), listOf("palm tree", "the tree").map { said(listOf("tree", "palm tree", "car"), it) })
        assertEquals(0, said(listOf("in the sea", "on a farm", "in the forest"), "the sea"))
    }

    @Test fun numbersAreAcceptedAsWordsOrDigits() {
        for (said in listOf("eight", "8", "it is eight", "Eight!")) {
            assertEquals("said '$said'", 1, picked(VoiceAnswers.match(numbers, listOf(said))))
        }
        assertEquals(0, picked(VoiceAnswers.match(numbers, listOf("five"))))
    }

    @Test fun doesNotGuessWhenUnsureAndNeverCountsThatAsWrong() {
        assertTrue(VoiceAnswers.match(letters, emptyList()) is Result.NotSure)
        assertTrue(VoiceAnswers.match(letters, listOf("")) is Result.NotSure)
        assertTrue(VoiceAnswers.match(letters, listOf("banana")) is Result.NotSure)
        assertTrue("two options fit", VoiceAnswers.match(letters, listOf("b or d")) is Result.NotSure)
        assertTrue(VoiceAnswers.match(numbers, listOf("seven")) is Result.NotSure)
    }

    @Test fun laterAlternativesAreUsedWhenTheFirstIsUnclear() {
        assertEquals(1, picked(VoiceAnswers.match(letters, listOf("hmm", "b d", "bee"))))
    }

    @Test fun aWrongSpokenAnswerIsStillAnOption() {
        // Saying D is a real (wrong) answer, so it is graded like tapping D.
        assertEquals(0, picked(VoiceAnswers.match(letters, listOf("d"))))
    }

    @Test fun feedbackPraisesTheRightAnswerAndTeachesAfterAWrongOne() {
        assertEquals("Wonderful! B is for Ball.", VoiceAnswers.feedback(letters, true, true))
        assertTrue(VoiceAnswers.feedback(letters, false, true).contains("Because."))
        assertTrue(VoiceAnswers.feedback(letters, false, true).startsWith("Good try!"))
        assertTrue(VoiceAnswers.feedback(letters, true, false).startsWith("That's it!"))
    }

    @Test fun spokenQuestionDoesNotLeakTheAnswerAndEveryFactoryQuestionHasPraise() {
        val content = com.example.kidstracer.features.learning.Content.parse(
            listOf("src/main/assets/learning_journeys.json", "app/src/main/assets/learning_journeys.json")
                .map { java.io.File(it) }.first { it.exists() }.readText()
        )
        val rnd = Random(7)
        for (j in content.journeys) for (item in j.items) for (k in QuestionFactory.lessonSteps(j, item)) {
            val qq = QuestionFactory.forStep(k, item, j.items, rnd) ?: continue
            assertTrue("${item.id} $k needs praise", qq.praise.isNotBlank())
            val said = VoiceAnswers.spoken(qq)
            assertTrue(said.isNotBlank())
            // A picture of a whole sentence has no one word to say, so the microphone is not offered there.
            if (k == StepKind.SENTENCE) { assertFalse(qq.canSay); continue }
            // The right answer is always understood when spoken.
            val right = qq.options[qq.answerIndex]
            // Picture options are answered by saying the word ("cat"), not by naming an emoji.
            val heard = if (qq.said.isNotEmpty()) qq.said[qq.answerIndex] else right
            assertEquals("${item.id} $k said '$heard'", qq.answerIndex, picked(VoiceAnswers.match(qq, listOf(heard))))
        }
    }

    private val pictures = q(listOf("⚽", "🌳", "☀️"), 0).copy(said = listOf("ball", "tree", "sun"))

    @Test fun wordsThatSoundTheSameAndPluralsCount() {
        assertEquals(2, picked(VoiceAnswers.match(pictures, listOf("son"))))
        for ((said, i) in listOf("balls" to 0, "trees" to 1, "suns" to 2, "three" to 1)) assertEquals(said, i, picked(VoiceAnswers.match(pictures, listOf(said))))
        assertEquals(1, picked(VoiceAnswers.match(q(listOf("2", "3", "4"), 1), listOf("tree"))))
        assertEquals(0, picked(VoiceAnswers.match(q(listOf("Yes", "No"), 0), listOf("yeah"))))
        // The very word wins over one that only sounds like it.
        assertEquals(1, picked(VoiceAnswers.match(q(listOf("to", "two"), 1), listOf("two"))))
        assertTrue(VoiceAnswers.match(q(listOf("Yes", "No"), 0), listOf("i don't know")) is Result.NotSure)
    }

    @Test fun aWordThatIsOnlyCloseIsAskedAboutAndNeverCounted() {
        assertEquals(Result.Maybe(0, "bell"), VoiceAnswers.match(pictures, listOf("bell")))
        assertEquals(Result.Maybe(1, "sevin"), VoiceAnswers.match(q(listOf("5", "7", "9"), 1), listOf("sevin")))
        assertTrue("as close to both", VoiceAnswers.match(q(listOf("🐱", "🎩"), 0).copy(said = listOf("cat", "hat")), listOf("bat")) is Result.NotSure)
        assertTrue("letters are too alike", VoiceAnswers.match(letters, listOf("dog")) is Result.NotSure)
    }

    @Test fun lettersInsideAShortSentenceAreFound() {
        val ab = q(listOf("A", "B", "I", "N"), 1)
        for (said in listOf("it's a b", "a b", "i think b", "bb", "the letter b")) assertEquals(said, 1, picked(VoiceAnswers.match(ab, listOf(said))))
        for ((said, i) in listOf("a" to 0, "a for apple" to 0, "the letter i" to 2)) assertEquals(said, i, picked(VoiceAnswers.match(ab, listOf(said))))
        // "And" may be the letter N, so the child is asked.
        assertEquals(Result.Maybe(3, "and"), VoiceAnswers.match(ab, listOf("and"))); assertEquals(Result.Maybe(0, "hey"), VoiceAnswers.match(ab, listOf("hey")))
        assertTrue(VoiceAnswers.match(ab, listOf("he")) is Result.NotSure)
    }

    @Test fun clockTimesAreUnderstoodAsPhonesWriteThem() {
        val times = q(listOf("3 o'clock", "half past 3", "quarter to 4"), 0)
        listOf("3:00" to 0, "three o'clock" to 0, "3 o'clock" to 0, "3:30" to 1, "half past three" to 1, "3:45" to 2, "quarter to four" to 2)
            .forEach { (said, i) -> assertEquals(said, i, picked(VoiceAnswers.match(times, listOf(said)))) }
    }

    @Test fun theChildAlwaysReadsWhatWasHeardOrWhatToDo() {
        for (words in listOf("ball", "bell", "elephant")) assertTrue(words in VoiceAnswers.note(VoiceAnswers.match(pictures, listOf(words)), listOf(words), null))
        for (error in (1..13) + null) VoiceAnswers.note(Result.NotSure, emptyList(), error).let { assertTrue(it.length > 20); assertFalse("nothing" in it) }
        for (words in listOf(emptyList(), listOf("elephant"))) for (error in (1..13) + null) VoiceAnswers.note(Result.NotSure, words, error, practice = true).let { assertFalse(it, "answer" in it); assertTrue(it.length > 15) }
    }

    @Test fun letterNamesDoNotCollide() {
        // Every letter's name must pick only itself among all 26 options, so no letter is ambiguous with another.
        val all = ('A'..'Z').map { it.toString() }
        for (c in all) {
            val r = VoiceAnswers.match(q(all, 0), listOf(c.lowercase()))
            assertEquals(c, all[picked(r)!!])
        }
    }
}
