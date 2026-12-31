package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.counted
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
        if (item.quantity > 10) return Question(
            StepKind.COUNT, "How many dots are there?", "", opts, ans,
            hint = "The first frame is full, so that is ten. Count on from ten.",
            explanation = "${tens(item.quantity)} That is ${item.symbol}.",
            praise = "Excellent! ${tens(item.quantity)} That is ${item.symbol}.",
            dots = Dots(item.quantity),
        )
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

    private val numberWords = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty")

    private fun word(n: Int): String = numberWords.getOrElse(n) { n.toString() }

    /** "One ten and three more." In words, so it never prints the number itself. For 11 to 20. */
    fun tens(n: Int): String = if (n == 20) "Two tens." else "One ten and ${word(n - 10)} more."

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
            hint = if (item.quantity > 10) "${tens(item.quantity)} Look for the number that says that."
            else "Hold up ${word(item.quantity)} fingers and count them. Then look for that number.",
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

    /** HEAR for a little word. It has no picture, so without a voice the child matches the written word instead. */
    fun hearLittle(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question? {
        if (item.gap == null) return null
        // Words that look most like it first: "in" beside "is" makes the child look at every letter.
        val wrong = pool.filter { it.gap != null && it.id != item.id }.shuffled(rnd)
            .sortedByDescending { w -> w.symbol.toSet().intersect(item.symbol.toSet()).size * 2 - kotlin.math.abs(w.symbol.length - item.symbol.length) }.take(2)
        val (opts, ans) = shuffled(item.symbol, wrong.map { it.symbol }, rnd)
        return Question(
            StepKind.HEAR, "Listen! Tap what you hear.", "🔊", opts, ans,
            hint = "Look at the first letter, then at the letters after it.",
            explanation = "This word says ${item.symbol}.",
            praise = "Yes! You found ${item.symbol}.",
            speak = "Find the word ${item.symbol}. ${item.gap.with(item.symbol)} ${item.symbol}.",
            canSay = false,
            quietPrompt = "Find the same word.", quietStimulus = item.symbol,
        )
    }

    /** DECODE: one question for each new word, with the pictures of the other new words beside it. */
    fun decode(item: LearningItem, rnd: Random): List<Question> = item.fresh.mapNotNull { read(it, item.fresh, rnd) }

    /** SPLIT: the word is only heard, never written, so the child has to take it apart by ear. */
    fun split(item: LearningItem, letters: Set<Char>, rnd: Random): Question? {
        if (item.fresh.isEmpty()) return null
        val w = item.fresh.random(rnd); val at = rnd.nextInt(w.symbol.length)
        val tiles = WordChain.tiles(w.symbol[at], letters, rnd); val part = WordChain.part(w.symbol, at)
        return Question(
            StepKind.SPLIT, "Which letter do you hear at the $part of this word?".replace("at the middle", "in the middle"), w.emoji, tiles.map { "$it" }, tiles.indexOf(w.symbol[at]),
            hint = "Say the word very slowly. Stop at the $part.",
            explanation = "The word is ${w.symbol}: ${w.symbol.toList().joinToString(" · ")}.",
            praise = "Yes! ${w.symbol.toList().joinToString(" · ")} makes ${w.symbol}.",
            speak = "${w.symbol}. Which letter do you hear ${if (part == "middle") "in" else "at"} the $part of ${w.symbol}?",
            canSay = false,
        )
    }

    /** GAP: the voice never reads the sentence before the answer, because the missing word would be in it. */
    fun gap(item: LearningItem, rnd: Random): Question? {
        val g = item.gap ?: return null
        val (opts, ans) = shuffled(item.symbol, g.wrong, rnd)
        val whole = g.with(item.symbol)
        return Question(
            StepKind.GAP, "Fill this gap!", g.text, opts, ans,
            hint = "Read the sentence with each word in the gap. Which one sounds right?",
            explanation = "It says: $whole",
            praise = "Yes! $whole",
            speak = "Read the sentence on your own. Which little word is missing?",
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

    /** COMPARE: this number is the biggest or the smallest of three. */
    fun compare(item: LearningItem, pool: List<LearningItem>, rnd: Random): Question? {
        val numbers = pool.filter { it.quantity > 0 }
        val lower = numbers.filter { it.quantity < item.quantity }; val higher = numbers.filter { it.quantity > item.quantity }
        if (item.quantity <= 0 || lower.size < 2 && higher.size < 2) return null
        val biggest = higher.size < 2 || lower.size >= 2 && rnd.nextBoolean()
        val (opts, ans) = shuffled(item.symbol, (if (biggest) lower else higher).shuffled(rnd).take(2).map { it.symbol }, rnd)
        val end = if (biggest) "last" else "first"
        return Question(
            StepKind.COMPARE, "Which number is the ${if (biggest) "biggest" else "smallest"}?", "", opts, ans,
            hint = "Count up out loud from one. Which of these numbers do you say $end?",
            explanation = "When you count up, you say ${item.symbol} $end. So ${item.symbol} is the ${if (biggest) "biggest" else "smallest"}.",
            praise = "Yes! ${item.symbol} is the ${if (biggest) "biggest" else "smallest"}.",
        )
    }

    /** The steps that ask a sum, in the order they choose one. PROBLEM is first because fewer sums fit it. */
    val sumSteps = listOf(StepKind.PROBLEM, StepKind.SHOW, StepKind.MISSING, StepKind.SUM)

    /** "1 birds" is not English, so a word problem never uses one of anything. */
    fun fitsAProblem(f: Fact): Boolean = f.a > 1 && f.b > 1

    /** Every sum of the rule in the order one lesson uses them. Mixed kinds take turns, so both come up. */
    private fun order(rule: SumRule, lesson: Long): List<Fact> {
        val rnd = Random(lesson)
        val lists = rule.kinds.shuffled(rnd).map { rule.facts(it).shuffled(rnd) }
        return (0 until lists.maxOf { it.size }).flatMap { n -> lists.mapNotNull { it.getOrNull(n) } }
    }

    /** The sum for one step. Every step of a lesson has a different one, and another [lesson] has others. */
    fun factFor(kind: StepKind, rule: SumRule, lesson: Long): Fact {
        val all = order(rule, lesson)
        val problem = if (SumKind.PARTS in rule.kinds) null else all.firstOrNull(::fitsAProblem)
        if (kind == StepKind.PROBLEM && problem != null) return problem
        val rest = all - setOfNotNull(problem)
        return rest[(sumSteps.indexOf(kind) - 1).coerceAtLeast(0) % rest.size]
    }

    /** What the lesson shows before it asks: every pair for the parts of a number, else one sum of each kind that is not asked later. */
    fun examples(rule: SumRule, lesson: Long): List<Fact> {
        if (SumKind.PARTS in rule.kinds) return rule.facts().filter { it.b <= it.answer }
        val asked = sumSteps.map { factFor(it, rule, lesson) }
        return rule.kinds.mapNotNull { k -> order(rule, lesson).firstOrNull { it.kind == k && it !in asked } }
    }

    /** The sum in words, for the voice and for teaching: "5 take away 2 leaves 3." */
    fun inWords(f: Fact): String = when (f.kind) {
        SumKind.ADD -> "${f.a} and ${f.b} make ${f.answer}."
        SumKind.TAKE_AWAY -> "${f.a} take away ${f.b} leaves ${f.answer}."
        SumKind.PARTS -> "${f.b} and ${f.answer} make ${f.a}."
    }

    fun inSigns(f: Fact): String = when (f.kind) {
        SumKind.ADD -> "${f.a} + ${f.b} = ${f.answer}"
        SumKind.TAKE_AWAY -> "${f.a} − ${f.b} = ${f.answer}"
        SumKind.PARTS -> "${f.b} + ${f.answer} = ${f.a}"
    }

    fun dotsFor(f: Fact): Dots = when (f.kind) {
        SumKind.ADD -> Dots(f.a, orange = f.b)
        SumKind.TAKE_AWAY -> Dots(f.a, crossed = f.b)
        SumKind.PARTS -> Dots(f.b, orange = f.answer, boxes = f.a)
    }

    /** SHOW, PROBLEM, SUM and MISSING. The right answer is always worked out here, never read from the content. */
    private fun sum(kind: StepKind, item: LearningItem, rnd: Random, lesson: Long): Question? {
        val rule = item.sums ?: return null
        val f = factFor(kind, rule, lesson)
        val take = f.kind == SumKind.TAKE_AWAY
        // The hidden number of "3 + ? = 5" and "5 − ? = 3" is the second one. A pair's other part is its answer already.
        val answer = if (kind == StepKind.MISSING && f.kind != SumKind.PARTS) f.b else f.answer
        // Near misses, and the number a child gets by adding instead of taking away or by copying one that is shown.
        val slip = if (kind == StepKind.MISSING) f.a else if (take) f.a + f.b else kotlin.math.abs(f.a - f.b)
        val wrong = listOf(answer - 2, answer - 1, answer + 1, answer + 2, slip).filter { it in 1..20 && it != answer }.distinct().shuffled(rnd).take(2)
        val (opts, ans) = shuffled("$answer", wrong.map { "$it" }, rnd)
        val all = Question(kind, "", "", opts, ans, hint = "", explanation = inWords(f), praise = "Yes! ${inWords(f)}")
        return when (kind) {
            StepKind.SHOW -> when (f.kind) {
                SumKind.ADD -> all.copy(prompt = "${counted(f.a, "blue dot")} and ${counted(f.b, "orange dot")}. How many altogether?", hint = "Start with the blue dots. Then count on through the orange ones.", dots = dotsFor(f))
                SumKind.TAKE_AWAY -> all.copy(prompt = "There were ${f.a} dots. ${f.b} are crossed out. How many are left?", hint = "Count only the dots that are not crossed out.", dots = dotsFor(f))
                SumKind.PARTS -> all.copy(prompt = "Here are ${f.a} boxes. ${f.b} have a dot. How many more dots do we need?", hint = "Count the empty boxes.", dots = Dots(f.b, boxes = f.a))
            }
            StepKind.PROBLEM -> {
                val p = rule.problems.filter { it.kind == f.kind }.ifEmpty { return null }.random(rnd)
                all.copy(
                    prompt = p.fill(f), stimulus = p.emoji, hintPicture = if (take) row(p.emoji, f.a) else row(p.emoji, f.a) + "\n" + row(p.emoji, f.b),
                    hint = if (take) "Here is the picture. Cover the ones that go away with your hand. Count the rest." else "Here is the picture. Count the first row. Then keep counting on the next row.",
                )
            }
            StepKind.SUM -> all.copy(
                prompt = if (take) "How many are left?" else "How many altogether?",
                stimulus = inSigns(f).substringBeforeLast(" ") + " ?",
                speak = "${f.a} ${if (take) "take away" else "add"} ${f.b}. How many is that?",
                hint = if (take) "Hold up that many fingers, or use small things. Take some away. Count what is left." else "Start with the bigger number. Count on from there.",
            )
            else -> all.copy(
                prompt = "Which number is hiding?",
                stimulus = if (take) "${f.a} − ? = ${f.answer}" else if (f.kind == SumKind.PARTS) "${f.b} + ? = ${f.a}" else "${f.a} + ? = ${f.answer}",
                speak = if (take) "${f.a} take away something leaves ${f.answer}. Which number is hiding?"
                else "${if (f.kind == SumKind.PARTS) f.b else f.a} and something make ${if (f.kind == SumKind.PARTS) f.a else f.answer}. Which number is hiding?",
                hint = if (take) "Start at the first number. Count back until you reach the last one. How many steps?" else "Start at the first number. Count on until you reach the last one. How many steps?",
            )
        }
    }

    /** [lesson] picks the sums of a maths lesson; it stays the same for every step of one lesson. */
    fun forStep(kind: StepKind, item: LearningItem, pool: List<LearningItem>, rnd: Random, lesson: Long = 0L): Question? = if (item.idea != null) NumberIdeas.ask(kind, item.idea, rnd, lesson) else if (item.sorting != null) SortingQuestions.ask(kind, item.sorting, rnd, lesson) else if (item.hands != null) item.hands.blocks?.takeIf { kind == StepKind.DIFFER }?.let { HandsOnTasks.differ(it, rnd) } else if (item.experiment != null) Experiments.ask(kind, item.experiment, rnd) else when (kind) {
        StepKind.COMPARE -> compare(item, pool, rnd)
        StepKind.SHOW, StepKind.PROBLEM, StepKind.SUM, StepKind.MISSING -> sum(kind, item, rnd, lesson)
        StepKind.SOUND -> sound(item, pool, rnd)
        StepKind.BLEND -> blend(item, pool, rnd)
        // Not the last word of a chain, which the child has just made.
        StepKind.READ -> if (item.chain.isNotEmpty()) read(item.chain.dropLast(1).random(rnd), item.chain, rnd) else read(item, pool, rnd)
        StepKind.HEAR -> hearLittle(item, pool, rnd) ?: hear(item, pool, rnd)
        StepKind.GAP -> gap(item, rnd)
        StepKind.SPLIT -> split(item, pool.flatMap { it.fresh }.flatMap { it.symbol.toList() }.toSet(), rnd)
        StepKind.SENTENCE -> sentence(item, pool, rnd)
        StepKind.ANSWER -> item.story?.let { about(kind, it, it.first, shown = true, rnd) } ?: answer(item, pool, rnd)
        StepKind.COUNT -> count(item, pool, rnd)
        StepKind.FIND -> find(item, pool, rnd)
        StepKind.RECALL -> item.story?.let { about(kind, it, it.later, shown = false, rnd) } ?: recall(item, pool, rnd)
        else -> null
    }

    /** The steps to actually run for [item]: steps that do not apply (COUNT for a letter) are left out. */
    fun lessonSteps(journey: Journey, item: LearningItem): List<StepKind> =
        journey.steps.filter { if (item.idea != null) it == StepKind.MEET || it in item.idea.steps else
            when (it) {
                StepKind.COUNT -> item.quantity > 0
                StepKind.SOUND -> item.sound.isNotBlank()
                StepKind.BLEND, StepKind.BUILD -> item.blend.isNotEmpty()
                StepKind.READ -> item.blend.isNotEmpty() || item.chain.isNotEmpty()
                StepKind.HEAR -> item.blend.isNotEmpty() || item.gap != null
                StepKind.CHANGE -> item.chain.isNotEmpty()
                StepKind.GAP -> item.gap != null
                StepKind.DECODE, StepKind.SPLIT -> item.fresh.isNotEmpty()
                StepKind.TEAM, StepKind.TEAM_READ -> item.teams.isNotEmpty()
                StepKind.LAY, StepKind.DIFFER, StepKind.ORDER, StepKind.TURNED, StepKind.CLOCK, StepKind.SET_CLOCK, StepKind.PAY, StepKind.LATER, StepKind.GEOMETRY, StepKind.ALGEBRA, StepKind.TENS_ONES, StepKind.GROUPS, StepKind.CALENDAR, StepKind.WHERE, StepKind.SIGNS, StepKind.PARTS, StepKind.STAGES -> item.hands?.let { h -> it in HandsOnTasks.steps(h) } == true
                StepKind.QUIZ -> item.quiz != null
                StepKind.TRUTH -> item.truths.isNotEmpty()
                StepKind.PREDICT, StepKind.WATCH, StepKind.EXPLAIN, StepKind.APPLY -> item.experiment != null
                StepKind.SENTENCE -> item.sentence != null
                StepKind.STORY -> item.story != null
                StepKind.ANSWER -> item.isText
                StepKind.COMPARE -> item.quantity > 0
                StepKind.ABACUS -> item.quantity > 10
                StepKind.SHOW, StepKind.SUM, StepKind.MISSING -> item.sums != null
                StepKind.SORT, StepKind.ODD_ONE, StepKind.PLACE -> item.sorting != null
                StepKind.PROBLEM -> item.sums?.problems?.isNotEmpty() == true
                else -> true
            }
        }
}
