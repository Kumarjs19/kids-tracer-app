package com.example.kidstracer.features.learning

import kotlin.random.Random

/** Builds the questions of a lesson from content. Deterministic for a given [Random] seed, so it is testable. */
object QuestionFactory {

    /** Up to [n] wrong answers: look-alikes first (b/d), then others from the same journey. */
    fun distractors(item: LearningItem, pool: List<LearningItem>, n: Int, rnd: Random): List<LearningItem> {
        val others = pool.filter { it.id != item.id }
        val like = others.filter { it.symbol in item.confusableWith || item.symbol in it.confusableWith }.shuffled(rnd)
        val rest = others.filterNot { it in like }.shuffled(rnd)
        return (like + rest).take(n)
    }

    private fun shuffled(correct: String, wrong: List<String>, rnd: Random): Pair<List<String>, Int> {
        val all = (wrong + correct).shuffled(rnd)
        return all to all.indexOf(correct)
    }

    /** [n] copies of [emoji] separated by spaces, so the screen can wrap them and tests can count them. */
    fun row(emoji: String, n: Int): String = List(n) { emoji }.joinToString(" ")

    /** COUNT: show N objects, ask how many. Numbers only. */
    fun count(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question? {
        if (item.quantity <= 0) return null
        val wrong = distractors(item, pool.filter { it.quantity > 0 }, 2, rnd).map { it.symbol }
        val (opts, ans) = shuffled(item.symbol, wrong, rnd)
        return Question(
            StepKind.COUNT, "How many are there?", row(item.emoji, item.quantity), opts, ans,
            hint = "Touch each one and count out loud: 1, 2, 3...",
            explanation = "Let's count them together. There are ${item.quantity}. The number ${item.quantity} is written ${item.symbol}.",
            praise = "Excellent! There are ${item.quantity}.",
        )
    }

    /** FIND: see the picture and word, pick the matching symbol. */
    fun find(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question {
        val wrong = distractors(item, pool, 2, rnd).map { it.symbol }
        val (opts, ans) = shuffled(item.symbol, wrong, rnd)
        return if (item.cue.isNotBlank()) Question(
            StepKind.FIND, "Which letter is for ${item.cue}?", item.emoji, opts, ans,
            hint = "Say \"${item.cue}\" slowly. Which letter does it start with?",
            explanation = "${item.cue} starts with ${item.symbol}. ${item.symbol} is for ${item.cue}.",
            praise = "Wonderful! ${item.symbol} is for ${item.cue}.",
        ) else Question(
            StepKind.FIND, "Which one is ${item.symbol}?", row(item.emoji, item.quantity.coerceAtLeast(1)), opts, ans,
            hint = "Look at the picture. Count the objects.",
            explanation = "This is the number ${item.symbol}.",
            praise = "Yes! This is the number ${item.symbol}.",
        )
    }

    /** RECALL: nothing on screen to copy from. The child must remember. */
    fun recall(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question {
        val wrong = distractors(item, pool, 2, rnd).map { it.symbol }
        val (opts, ans) = shuffled(item.symbol, wrong, rnd)
        return if (item.cue.isNotBlank()) Question(
            StepKind.RECALL, "Remember! Which letter does \"${item.cue}\" start with?", "", opts, ans,
            hint = "Say \"${item.cue}\" slowly and listen to the first sound.",
            explanation = "${item.cue} starts with ${item.symbol}. Try saying it again: ${item.cue}, ${item.symbol}.",
            praise = "Great remembering! ${item.cue} starts with ${item.symbol}.",
        ) else Question(
            StepKind.RECALL, "Remember! Which number is ${item.quantity}?", "", opts, ans,
            hint = "Count on your fingers to ${item.quantity}.",
            explanation = "${item.quantity} is written ${item.symbol}.",
            praise = "Great remembering! ${item.quantity} is written ${item.symbol}.",
        )
    }

    fun forStep(kind: StepKind, item: LearningItem, pool: List<LearningItem>, rnd: Random): Question? = when (kind) {
        StepKind.COUNT -> count(item, pool, rnd)
        StepKind.FIND -> find(item, pool, rnd)
        StepKind.RECALL -> recall(item, pool, rnd)
        else -> null
    }

    /** The steps to actually run for [item]: steps that do not apply (COUNT for a letter) are left out. */
    fun lessonSteps(journey: Journey, item: LearningItem): List<StepKind> =
        journey.steps.filter { it != StepKind.COUNT || item.quantity > 0 }
}
