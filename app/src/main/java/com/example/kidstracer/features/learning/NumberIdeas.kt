package com.example.kidstracer.features.learning

import kotlin.random.Random

enum class IdeaKind { /** Reading a number line. */ LINE, FORWARD, BACK, /** 9 + 5 is 10 + 4. */ MAKE_TEN, /** Counting in twos, fives or tens. */ COUNT_IN, /** Odd and even. */ PAIRS }

/**
 * An idea about numbers that is practised with many different numbers between [low] and [high].
 * The wording of [teach] and [story] and the numbers of [example] come from the content file.
 */
data class NumberIdea(
    val kind: IdeaKind, val low: Int, val high: Int,
    /** COUNT_IN: the size of a jump. */
    val step: Int = 1,
    val teach: String, val example: List<Int>,
    val story: String = "", val storyEmoji: String = "",
) {
    /** The steps this idea has questions for. */
    val steps: List<StepKind> get() = when (kind) {
        IdeaKind.COUNT_IN -> listOf(StepKind.SHOW, StepKind.MISSING, StepKind.PROBLEM)
        IdeaKind.PAIRS -> listOf(StepKind.SHOW, StepKind.MISSING, StepKind.SUM, StepKind.PROBLEM)
        else -> listOf(StepKind.SHOW, StepKind.MISSING, StepKind.SUM)
    }
}

/** A number line from 0 to [max] with a mark every [every] numbers. Only [labels] are written, so the rest has to be worked out. */
data class NumberLine(
    val max: Int, val every: Int = 1, val labels: Set<Int>,
    val arrow: Int? = null,
    /** Jumps start here; [hop] is negative for jumping back. */
    val from: Int? = null, val hops: Int = 0, val hop: Int = 1,
) {
    /** For a screen reader: where things are, never the number asked for. */
    val spoken: String get() = buildList {
        add("Number line from 0 to $max")
        arrow?.let { a -> val near = labels.filter { it < a }.max(); add("the arrow is ${(a - near) / every} marks after $near") }
        if (from != null) add(if (hops > 0) "$hops jumps ${if (hop > 0) "forward" else "back"} from $from" else "starting at $from")
    }.joinToString(", ")
}

/** Questions about a [NumberIdea]. Every one is listed first and then one is picked, so a wrong or unclear question cannot come up by chance. */
object NumberIdeas {

    /** One possible question, before the answers are mixed. [wrong] holds the likely mistakes. */
    private class Case(val answer: String, val wrong: List<String>, val question: Question)

    private fun near(n: Int, vararg more: Int) = (listOf(n - 2, n - 1, n + 1, n + 2) + more.toList()).filter { it > 0 && it != n }.distinct().map { "$it" }

    private fun question(kind: StepKind, prompt: String, hint: String, teach: String, stimulus: String = "", speak: String = "", dots: Dots? = null, line: NumberLine? = null, picture: String = "") =
        Question(kind, prompt, stimulus, emptyList(), 0, hint, teach, praise = "Yes! $teach", speak = speak, dots = dots, line = line, hintPicture = picture)

    private fun fives(max: Int) = (0..max step 5).toSet()

    /** Dots two by two: an odd number leaves one alone. */
    fun pairs(n: Int): String = (List(n / 2) { "🔵 🔵" } + List(n % 2) { "🔵" }).joinToString("\n")

    fun parity(n: Int) = if (n % 2 == 0) "even" else "odd"

    private fun whyParity(n: Int) = if (n % 2 == 0) "In twos, everyone in $n has a partner, so $n is even." else "In twos, one of $n is left over, so $n is odd."

    /** Counts up to [n] in jumps: "2, 4, 6". */
    private fun jumps(step: Int, n: Int) = (step..n step step).joinToString(", ")

    /** Start and jump for each number-line jump of this idea. */
    private fun hops(i: NumberIdea): List<Pair<Int, Int>> = (1..20).flatMap { a -> (1..5).map { a to it } }.filter { (a, b) ->
        val end = if (i.kind == IdeaKind.FORWARD) a + b else a - b
        maxOf(a, end) in i.low..i.high && end >= 1 && listOf(a, b) != i.example
    }

    private fun cases(kind: StepKind, i: NumberIdea): List<Case> = when (i.kind) {
        IdeaKind.LINE -> when (kind) {
            StepKind.SHOW -> (i.low until i.high).filter { it % 5 != 0 }.map { n ->
                Case("$n", near(n), question(kind, "Which number is the arrow pointing at?", "Find a number you can see before the arrow. Count the marks from there.",
                    "Count on from ${n / 5 * 5}. The arrow is at $n.", line = NumberLine(i.high, labels = fives(i.high), arrow = n)))
            }
            StepKind.MISSING -> (maxOf(2, i.low) until i.high).map { n ->
                Case("$n", near(n, n + 3).filter { it != "${n - 1}" && it != "${n + 1}" }, question(kind, "Which number is between ${n - 1} and ${n + 1}?", "Start at the first number and count one more.", "${n - 1}, $n, ${n + 1}. So $n is in between."))
            }
            else -> (i.low..i.high - 3).map { n ->
                Case("$n", near(n, n + 4), question(kind, "Keep counting back. What comes next?", "Think of the number line. Go one mark back from the last number.",
                    "${n + 2}, ${n + 1}, $n. One less than ${n + 1} is $n.", stimulus = "${n + 3}, ${n + 2}, ${n + 1}, ?", speak = "Keep counting back. ${n + 3}, ${n + 2}, ${n + 1}. What comes next?"))
            }
        }
        IdeaKind.FORWARD, IdeaKind.BACK -> hops(i).map { (a, b) ->
            val on = i.kind == IdeaKind.FORWARD
            val end = if (on) a + b else a - b
            val way = if (on) "forward" else "back"
            val jumps = if (b == 1) "1 jump" else "$b jumps"
            val teach = "Start at $a. $jumps $way ${if (b == 1) "lands" else "land"} on $end."
            when (kind) {
                StepKind.SHOW -> Case("$end", near(end), question(kind, "Start at $a. Make $jumps $way. Where do you land?", "Put your finger on $a. Say the next number for every jump.", teach,
                    line = NumberLine(i.high, labels = fives(i.high) - end + a, from = a, hops = b, hop = if (on) 1 else -1)))
                StepKind.MISSING -> Case("$b", near(b, a), question(kind, "Start at $a. You land on $end. How many jumps $way?", "Put your finger on $a. Count each jump until you reach $end. Do not count the start.", teach,
                    line = NumberLine(i.high, labels = fives(i.high) + a + end, from = a)))
                else -> Case("$end", near(end, if (on) maxOf(1, a - b) else a + b), question(kind, "Do this one in your head.", "Think of the number line. Where do you start? Which way do you jump?", teach,
                    stimulus = "$a ${if (on) "+" else "−"} $b = ?", speak = "$a ${if (on) "add" else "take away"} $b. How many is that?"))
            }
        }
        // Filling the frame is asked for any start from 5, or there would be only two different questions.
        IdeaKind.MAKE_TEN -> if (kind == StepKind.SHOW) (5..9).map { a ->
            Case("${10 - a}", near(10 - a, a), question(kind, "Here are $a dots. How many more make ten?", "Count the empty boxes.", "$a and ${10 - a} make 10.", dots = Dots(a)))
        } else (i.low..i.high).flatMap { a -> (11 - a..9).map { a to it } }.filter { (a, b) -> listOf(a, b) != i.example }.map { (a, b) ->
            val need = 10 - a; val left = b - need
            val teach = "$a and $need make 10. 10 and $left make ${a + b}."
            when (kind) {
                StepKind.MISSING -> Case("$left", near(left, b), question(kind, "Make ten first. Which number is hiding?", "Take some from the second number to turn the first one into ten. How many are left?", teach,
                    stimulus = "$a + $b = 10 + ?", speak = "$a and $b is the same as ten and what?"))
                else -> Case("${a + b}", near(a + b), question(kind, "How many altogether?", "Make ten first. Then add what is left.", teach, stimulus = "$a + $b = ?", speak = "$a add $b. How many is that?"))
            }
        }
        IdeaKind.COUNT_IN -> {
            val s = i.step
            when (kind) {
                StepKind.SHOW -> (3..i.high / s).map { k ->
                    Case("${k * s}", near(k * s, k * s - s, k * s + s), question(kind, "Count in ${s}s. Where does the last jump land?", "Every jump is $s more. Say the numbers as you jump.", "${jumps(s, k * s)}.",
                        line = NumberLine(i.high, every = s, labels = (0 until k * s step s).toSet(), from = 0, hops = k, hop = s)))
                }
                StepKind.MISSING -> (3 until i.high / s).map { k ->
                    val row = listOf(k - 2, k - 1, k, k + 1).map { it * s }
                    Case("${k * s}", listOf(k * s - 1, k * s + 1, k * s + 2 * s).map { "$it" }, question(kind, "Count in ${s}s. Which number is hiding?", "How much bigger is the second number than the first? Add the same again.",
                        "${row.joinToString(", ")}. Each number is $s more.", stimulus = row.joinToString(", ") { if (it == k * s) "?" else "$it" },
                        speak = "Count in ${s}s. ${row[0]}, ${row[1]}, then a hiding number, then ${row[3]}. Which number is hiding?"))
                }
                else -> (2..i.high / s).map { n ->
                    Case("${n * s}", near(n * s, n * s + s, n + s), question(kind, i.story.replace("{n}", "$n"), "Count in ${s}s, once for each one in the picture.", "${jumps(s, n * s)}.", stimulus = i.storyEmoji, picture = QuestionFactory.row(i.storyEmoji, n)))
                }
            }
        }
        IdeaKind.PAIRS -> (i.low..i.high).let { all ->
            if (kind == StepKind.SHOW) all.map { n ->
                Case(parity(n), listOf(parity(n + 1)), question(kind, "Here are $n dots in twos. Is $n odd or even?", "Does every dot have a partner? If one is alone, the number is odd.", whyParity(n), stimulus = pairs(n)))
            } else {
                // SUM asks for the odd one, the others for the even one.
                val want = if (kind == StepKind.SUM) 1 else 0
                all.filter { it % 2 == want }.map { n ->
                    Case("$n", all.filter { it % 2 != want }.sortedBy { kotlin.math.abs(it - n) }.take(4).map { "$it" }, question(kind,
                        if (kind == StepKind.PROBLEM) i.story else "Which number is ${parity(n)}?", "Put that many fingers or small things in twos. Look for one left alone.", whyParity(n), stimulus = if (kind == StepKind.PROBLEM) i.storyEmoji else ""))
                }
            }
        }
    }

    /** How many different questions one step can ask. */
    fun count(kind: StepKind, i: NumberIdea): Int = cases(kind, i).size

    /** The same [lesson] always asks the same. Steps take different places in one shuffled order, so jumps and sums are not repeated. */
    fun ask(kind: StepKind, i: NumberIdea, rnd: Random, lesson: Long): Question? {
        if (kind !in i.steps) return null
        val all = cases(kind, i)
        val c = all.shuffled(Random(lesson))[i.steps.indexOf(kind) % all.size]
        val options = (c.wrong.distinct().filter { it != c.answer }.shuffled(rnd).take(2) + c.answer).shuffled(rnd)
        return c.question.copy(options = options, answerIndex = options.indexOf(c.answer))
    }

    /** The number line of the first screen, with everything written on it. Null when the idea is shown with dots. */
    fun exampleLine(i: NumberIdea): NumberLine? = when (i.kind) {
        IdeaKind.LINE -> NumberLine(i.high, labels = if (i.high > 10) (0..i.high step 2).toSet() else (0..i.high).toSet())
        IdeaKind.FORWARD, IdeaKind.BACK -> NumberLine(i.high, labels = fives(i.high) + i.example[0] + (if (i.kind == IdeaKind.FORWARD) i.example[0] + i.example[1] else i.example[0] - i.example[1]),
            from = i.example[0], hops = i.example[1], hop = if (i.kind == IdeaKind.FORWARD) 1 else -1)
        IdeaKind.COUNT_IN -> NumberLine(i.high, every = i.step, labels = (0..i.high step i.step).toSet(), from = 0, hops = i.example[0], hop = i.step)
        else -> null
    }

    /** Which skill one answer shows. */
    fun skill(kind: StepKind, i: NumberIdea): Skill = when {
        kind == StepKind.PROBLEM -> Skill.MATHS_STORIES
        i.kind == IdeaKind.COUNT_IN || i.kind == IdeaKind.PAIRS -> Skill.PATTERNS
        i.kind == IdeaKind.MAKE_TEN -> if (kind == StepKind.SHOW) Skill.TENS else Skill.CALCULATING
        kind == StepKind.SUM && i.kind != IdeaKind.LINE -> Skill.CALCULATING
        else -> Skill.NUMBER_LINE
    }

    /** Content defects of one idea. */
    fun problems(id: String, i: NumberIdea): List<String> = buildList {
        val examples = when (i.kind) { IdeaKind.LINE -> 0; IdeaKind.COUNT_IN -> 1; else -> 2 }
        if (i.teach.isBlank()) add("$id: nothing to teach")
        if (i.example.size != examples) add("$id: needs $examples example numbers")
        else if (i.example.any { "$it" !in i.teach }) add("$id: the example is not in the text that teaches it")
        if (i.low < 1 || i.high > 100 || i.low >= i.high || i.step < 1 || i.high % i.step != 0) add("$id: numbers out of range")
        else for (k in i.steps) if (cases(k, i).size < i.steps.size) add("$id: too few questions for $k")
        if (StepKind.PROBLEM in i.steps && (!i.story.endsWith("?") || i.storyEmoji.isBlank() || i.kind == IdeaKind.COUNT_IN && i.story.split("{n}").size != 2)) add("$id: the story needs a picture, a question and one {n} when it counts")
    }
}
