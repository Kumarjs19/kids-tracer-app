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
            hint = "Touch each one as you count out loud. The last number you say is the answer.",
            explanation = "Let's count them together. There are ${item.quantity}. The number ${item.quantity} is written ${item.symbol}.",
            praise = "Excellent! There are ${item.quantity}.",
        )
    }

    /** Letters that can start with the same sound, so a child going by ear could rightly pick either. */
    private val soundAlike = listOf(setOf("c", "k", "q"), setOf("g", "j"), setOf("c", "s"), setOf("x", "z"))

    private fun soundsLike(a: LearningItem, b: LearningItem): Boolean =
        soundAlike.any { a.symbol.lowercase() in it && b.symbol.lowercase() in it }

    /** Everything that could be a fair wrong answer for a question about the first sound of a word. */
    private fun fairPool(item: LearningItem, pool: List<LearningItem>) = pool.filter { it.id == item.id || !soundsLike(item, it) }

    private val numberWords = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten")

    private fun word(n: Int): String = numberWords.getOrElse(n) { n.toString() }

    /**
     * FIND: pick the matching symbol. The answer is never printed: for a letter the child sees only the picture,
     * for a number the child hears (or reads) the word "seven" and finds the numeral.
     */
    fun find(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question {
        val wrong = distractors(item, if (item.cue.isNotBlank()) fairPool(item, pool) else pool, 2, rnd).map { it.symbol }
        val (opts, ans) = shuffled(item.symbol, wrong, rnd)
        return if (item.cue.isNotBlank()) Question(
            StepKind.FIND, "Which letter does this ${if (item.soundAtEnd) "end" else "start"} with?", item.emoji, opts, ans,
            hint = "Say the name of the picture slowly. What is the ${if (item.soundAtEnd) "last" else "first"} sound?",
            explanation = "${item.cue} ${item.startsOrEnds} with ${item.symbol}. ${item.link()}.",
            praise = "Wonderful! ${item.link()}.",
            speak = "${item.cue}. Which letter does ${item.cue} ${if (item.soundAtEnd) "end" else "start"} with?",
        ) else Question(
            StepKind.FIND, "Find the number ${word(item.quantity)}.", "", opts, ans,
            hint = "Hold up ${word(item.quantity)} fingers and count them. Then look for that number.",
            explanation = "This is the number ${item.symbol}.",
            praise = "Yes! This is the number ${item.symbol}.",
            canSay = false,
        )
    }

    /**
     * RECALL: the question is turned round, so it cannot be answered by matching what was just seen.
     * Letters: from the letter to a picture. Numbers: which number comes next.
     */
    fun recall(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question {
        if (item.cue.isNotBlank()) {
            val wrong = distractors(item, fairPool(item, pool).filter { !it.soundAtEnd }, 2, rnd).filter { it.emoji != item.emoji }.distinctBy { it.emoji }
            val choices = (wrong + item).shuffled(rnd)
            return Question(
                StepKind.RECALL, "Remember! Which picture ${item.startsOrEnds} with ${item.symbol}?", "", choices.map { it.emoji }, choices.indexOf(item),
                hint = "Say each name and listen to the ${if (item.soundAtEnd) "last" else "first"} sound: ${choices.joinToString(", ") { it.cue }}.",
                explanation = "${item.cue} ${item.startsOrEnds} with ${item.symbol}. Try saying it again: ${item.cue}, ${item.symbol}.",
                praise = "Great remembering! ${item.cue} ${item.startsOrEnds} with ${item.symbol}.",
                said = choices.map { it.cue },
            )
        }
        val wrong = distractors(item, pool, 2, rnd).map { it.symbol }
        val (opts, ans) = shuffled(item.symbol, wrong, rnd)
        val first = item.quantity <= 1
        val near = if (first) word(item.quantity + 1) else word(item.quantity - 1)
        return Question(
            StepKind.RECALL, "Remember! Which number comes just ${if (first) "before" else "after"} $near?", "", opts, ans,
            hint = if (first) "Count backwards on your fingers from $near." else "Count from one. Stop at the number after $near.",
            explanation = "${word(item.quantity).replaceFirstChar { it.uppercase() }} comes just ${if (first) "before" else "after"} $near. It is written ${item.symbol}.",
            praise = "Great remembering! ${item.symbol} comes just ${if (first) "before" else "after"} $near.",
        )
    }

    /**
     * SOUND: hear a letter sound, pick the letter. Letters that make the same sound (c and k) are never offered together.
     * The sound is only ever a real recording. Until there is one, the child finds the first letter of a spoken word instead,
     * because the phone's voice would say "buh" and teach the wrong sound.
     */
    fun sound(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question? {
        if (item.sound.isBlank()) return null
        val wrong = distractors(item, fairPool(item, pool).filter { it.sound != item.sound }, 2, rnd).map { it.symbol }
        val (opts, ans) = shuffled(item.symbol, wrong, rnd)
        return Question(
            StepKind.SOUND, "Listen! Which letter makes this sound?", "🔊", opts, ans,
            hint = "Think of this picture and say its name slowly: ${item.emoji}",
            explanation = "It is the sound at the ${if (item.soundAtEnd) "end" else "start"} of ${item.cue}. ${item.link()}.",
            praise = "Yes! ${item.link()}.",
            speak = "${item.cue}. Which letter does ${item.cue} ${if (item.soundAtEnd) "end" else "start"} with?",
            script = listOf(Say.Words("Listen."), Say.Sound(item.sound), Say.Sound(item.sound), Say.Words("Which letter makes this sound?")),
            quietPrompt = "Which letter does this ${if (item.soundAtEnd) "end" else "start"} with?", quietStimulus = item.emoji,
        )
    }

    private fun pictures(item: LearningItem, pool: List<LearningItem>, rnd: Random): List<LearningItem>? {
        if (item.blend.isEmpty()) return null
        val words = pool.filter { it.id != item.id && it.blend.isNotEmpty() }
        // Words that share letters with the answer make the child really sound it out, so they come first.
        val like = words.filter { w -> w.symbol.toSet().intersect(item.symbol.toSet()).isNotEmpty() }.shuffled(rnd)
        val wrong = (like + words.filterNot { it in like }.shuffled(rnd)).distinctBy { it.emoji }.filter { it.emoji != item.emoji }.take(2)
        return (wrong + item).shuffled(rnd)
    }

    /** BLEND: hear the separate sounds (never the whole word), pick the picture. The letters show only when the sounds cannot be heard. */
    fun blend(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question? {
        val choices = pictures(item, pool, rnd) ?: return null
        return Question(
            StepKind.BLEND, "Listen! Put the sounds together. Which picture is it?", "🔊", choices.map { it.emoji }, choices.indexOf(item),
            hint = "Say the sounds one after another, then faster and faster until they join up.",
            explanation = "The sounds join up to make ${item.symbol}.",
            praise = "Yes! The sounds make ${item.symbol}.",
            speak = "Say the sound of each letter. Put the sounds together. Which picture is it?",
            script = listOf(Say.Words("Listen.")) + item.blend.map { Say.Sound(it) } + Say.Words("Put the sounds together. Which picture is it?"),
            quietPrompt = "Put the sounds together. Which picture is it?", quietStimulus = item.symbol.toList().joinToString(" · "),
            said = choices.map { it.symbol },
        )
    }

    /** READ: see the word, pick the picture. */
    fun read(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question? {
        val choices = pictures(item, pool, rnd) ?: return null
        return Question(
            StepKind.READ, "Read the word. Which picture is it?", item.symbol, choices.map { it.emoji }, choices.indexOf(item),
            hint = "Point to each letter and say its sound. Now say them together.",
            explanation = "The word says ${item.symbol}.",
            praise = "Great reading! The word says ${item.symbol}.",
            speak = "Read the word. Which picture is it?",
            said = choices.map { it.symbol },
        )
    }

    /**
     * HEAR: hear the whole word, pick it out in writing. The wrong words share letters with it, so one letter is not enough.
     * This is reading, not phonics: no letter sound is played. Without a voice the picture asks instead.
     */
    fun hear(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question? {
        val choices = pictures(item, pool, rnd) ?: return null
        return Question(
            StepKind.HEAR, "Listen! Find the word you hear.", "🔊", choices.map { it.symbol }, choices.indexOf(item),
            hint = "Say the word slowly. Look at the first letter, then check the last one.",
            explanation = "This word says ${item.symbol}: ${item.symbol.toList().joinToString(" · ")}.",
            praise = "Yes! You found ${item.symbol}.",
            speak = "Find the word ${item.symbol}. ${item.symbol}.",
            canSay = false,
            quietPrompt = "Find the word for this picture.", quietStimulus = item.emoji,
        )
    }

    /** Another word for one place in a sentence, never one that is already in it. */
    private fun other(s: Sentence, from: List<Pair<String, String>>, rnd: Random): Pair<String, String>? =
        from.distinct().filter { it.first != s.who && it.first != s.where }.shuffled(rnd).firstOrNull()

    /**
     * SENTENCE: read alone, then pick the picture. Two people and two places give four pictures, so reading only the first or
     * only the last word leaves two, and no picture stands out as the one that shares most with the others. The voice never reads the sentence before the answer.
     */
    fun sentence(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question? {
        val s = item.sentence ?: return null
        val all = pool.mapNotNull { it.sentence }
        val who = other(s, all.map { it.who to it.whoEmoji }, rnd) ?: return null
        val where = other(s, all.map { it.where to it.whereEmoji }.filter { it != who }, rnd) ?: return null
        val right = "${s.whoEmoji} ${s.whereEmoji}"
        val (opts, ans) = shuffled(right, listOf("${who.second} ${s.whereEmoji}", "${s.whoEmoji} ${where.second}", "${who.second} ${where.second}"), rnd)
        return Question(
            StepKind.SENTENCE, "Read the sentence. Which picture goes with it?", item.symbol, opts, ans,
            hint = "Put your finger under each word. Say it, then go on to the next one.",
            explanation = "It says: ${item.symbol}",
            praise = "Great reading! ${item.symbol}",
            speak = "Read the sentence on your own. Which picture goes with it?",
            canSay = false,
        )
    }

    /** ANSWER: a question about the sentence. The other word of the sentence is always offered, so spotting a word is not enough. */
    fun answer(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question? {
        val s = item.sentence ?: return null
        val askWho = rnd.nextBoolean()
        val who = s.who to s.whoEmoji; val where = s.where to s.whereEmoji
        val right = if (askWho) who else where
        // A place for a "where" question and a thing for a "what" question, so it cannot be ruled out without reading.
        val third = other(s, pool.mapNotNull { it.sentence }.map { if (askWho) it.who to it.whoEmoji else it.where to it.whereEmoji }, rnd) ?: return null
        val choices = listOf(who, where, third).shuffled(rnd)
        val ask = if (askWho) "What is ${s.link} the ${s.where}?" else "Where is the ${s.who}?"
        return Question(
            StepKind.ANSWER, ask, item.symbol, choices.map { it.second }, choices.indexOf(right),
            hint = "Read the sentence again. ${if (askWho) "Which word comes first?" else "What does the end of it say?"}",
            explanation = "It says: ${item.symbol}",
            praise = "Yes! ${item.symbol}",
            said = choices.map { it.first },
        )
    }

    /** A story question. The answers are written words, so they have to be read too. */
    private fun about(kind: StepKind, story: Story, q: StoryQuestion, shown: Boolean, rnd: Random): Question {
        val (opts, ans) = shuffled(q.answer, q.wrong, rnd)
        val line = story.lines[q.line]
        return Question(
            kind, q.ask, if (shown) story.lines.joinToString("\n") else "", opts, ans,
            hint = if (shown) "Read the story again, one line at a time." else "Close your eyes and tell yourself the story from the start.",
            explanation = "The story says: $line",
            praise = "Yes! $line",
            said = opts,
        )
    }

    /** BUILD: the letters of the word plus two fair wrong ones, shuffled. Null for anything that is not a word. */
    fun build(item: LearningItem, pool: List<LearningItem>, rnd: Random): WordBuild? {
        if (item.blend.isEmpty()) return null
        val word = item.symbol.toList()
        val fair = pool.filter { it.blend.isNotEmpty() }.flatMap { it.symbol.toList() }.distinct().filter { c ->
            c !in word && soundAlike.none { set -> c.toString() in set && word.any { it.toString() in set } }
        }
        // One wrong vowel, so the middle sound has to be heard, and one wrong consonant.
        val (vowels, consonants) = fair.partition { it in "aeiou" }
        val wrong = vowels.shuffled(rnd).take(1) + consonants.shuffled(rnd).take(1)
        return WordBuild(item.symbol, (word + wrong).shuffled(rnd))
    }

    fun forStep(kind: StepKind, item: LearningItem, pool: List<LearningItem>, rnd: Random): Question? = when (kind) {
        StepKind.SOUND -> sound(item, pool, rnd)
        StepKind.BLEND -> blend(item, pool, rnd)
        StepKind.READ -> read(item, pool, rnd)
        StepKind.HEAR -> hear(item, pool, rnd)
        StepKind.SENTENCE -> sentence(item, pool, rnd)
        StepKind.ANSWER -> item.story?.let { about(kind, it, it.first, shown = true, rnd) } ?: answer(item, pool, rnd)
        StepKind.COUNT -> count(item, pool, rnd)
        StepKind.FIND -> find(item, pool, rnd)
        StepKind.RECALL -> item.story?.let { about(kind, it, it.later, shown = false, rnd) } ?: recall(item, pool, rnd)
        else -> null
    }

    /** The steps to actually run for [item]: steps that do not apply (COUNT for a letter) are left out. */
    fun lessonSteps(journey: Journey, item: LearningItem): List<StepKind> =
        journey.steps.filter {
            when (it) {
                StepKind.COUNT -> item.quantity > 0
                StepKind.SOUND -> item.sound.isNotBlank()
                StepKind.BLEND, StepKind.BUILD, StepKind.HEAR, StepKind.READ -> item.blend.isNotEmpty()
                StepKind.SENTENCE -> item.sentence != null
                StepKind.STORY -> item.story != null
                StepKind.ANSWER -> item.isText
                else -> true
            }
        }
}
