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

    /** SOUND: hear a letter sound, pick the letter. Letters that make the same sound (c and k) are never offered together. */
    fun sound(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question? {
        if (item.sound.isBlank()) return null
        val wrong = distractors(item, pool.filter { it.sound != item.sound }, 2, rnd).map { it.symbol }
        val (opts, ans) = shuffled(item.symbol, wrong, rnd)
        return Question(
            StepKind.SOUND, "Listen! Which letter makes the sound \"${item.sound}\"?", "🔊", opts, ans,
            hint = if (item.cue.isNotBlank()) "It is the first sound in \"${item.cue}\". Say \"${item.cue}\" slowly." else "Say the sound again and listen.",
            explanation = "The sound \"${item.sound}\" is made by ${item.symbol}. ${item.symbol} is for ${item.cue}.",
            praise = "Yes! ${item.symbol} says \"${item.sound}\", like ${item.cue}.",
            speak = "Listen. ${item.sound}. ${item.sound}. Which letter makes this sound?",
        )
    }

    private fun pictures(item: LearningItem, pool: List<LearningItem>, rnd: Random): Pair<List<String>, Int>? {
        if (item.blend.isEmpty()) return null
        val words = pool.filter { it.id != item.id && it.blend.isNotEmpty() }
        // Words that share letters with the answer make the child really sound it out, so they come first.
        val like = words.filter { w -> w.symbol.toSet().intersect(item.symbol.toSet()).isNotEmpty() }.shuffled(rnd)
        val wrong = (like + words.filterNot { it in like }.shuffled(rnd)).map { it.emoji }.distinct().filter { it != item.emoji }.take(2)
        return shuffled(item.emoji, wrong, rnd)
    }

    /** BLEND: hear the separate sounds (never the whole word), pick the picture. */
    fun blend(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question? {
        val (opts, ans) = pictures(item, pool, rnd) ?: return null
        val sounds = item.blend.joinToString(". ")
        return Question(
            StepKind.BLEND, "Put the sounds together. Which picture is it?", item.symbol.toList().joinToString(" · "), opts, ans,
            hint = "Say each sound, then say them faster and faster: ${item.blend.joinToString(" ")}.",
            explanation = "${item.blend.joinToString(", ")} makes ${item.symbol}.",
            praise = "Yes! ${item.blend.joinToString(", ")} makes ${item.symbol}.",
            speak = "Listen. $sounds. Put the sounds together. Which picture is it?",
        )
    }

    /** READ: see the word, pick the picture. */
    fun read(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question? {
        val (opts, ans) = pictures(item, pool, rnd) ?: return null
        return Question(
            StepKind.READ, "Read the word. Which picture is it?", item.symbol, opts, ans,
            hint = "Say each sound: ${item.blend.joinToString(" ")}. Now say them together.",
            explanation = "The word says ${item.symbol}: ${item.blend.joinToString(", ")}.",
            praise = "Great reading! The word says ${item.symbol}.",
            speak = "Read the word. Which picture is it?",
        )
    }

    fun forStep(kind: StepKind, item: LearningItem, pool: List<LearningItem>, rnd: Random): Question? = when (kind) {
        StepKind.SOUND -> sound(item, pool, rnd)
        StepKind.BLEND -> blend(item, pool, rnd)
        StepKind.READ -> read(item, pool, rnd)
        StepKind.COUNT -> count(item, pool, rnd)
        StepKind.FIND -> find(item, pool, rnd)
        StepKind.RECALL -> recall(item, pool, rnd)
        else -> null
    }

    /** The steps to actually run for [item]: steps that do not apply (COUNT for a letter) are left out. */
    fun lessonSteps(journey: Journey, item: LearningItem): List<StepKind> =
        journey.steps.filter {
            when (it) {
                StepKind.COUNT -> item.quantity > 0
                StepKind.SOUND -> item.sound.isNotBlank()
                StepKind.BLEND, StepKind.READ -> item.blend.isNotEmpty()
                else -> true
            }
        }
}
