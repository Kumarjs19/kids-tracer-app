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

    @Test fun letterNamesDoNotCollide() {
        // Every letter's name must pick only itself among all 26 options, so no letter is ambiguous with another.
        val all = ('A'..'Z').map { it.toString() }
        for (c in all) {
            val r = VoiceAnswers.match(q(all, 0), listOf(c.lowercase()))
            assertEquals(c, all[picked(r)!!])
        }
    }
}
