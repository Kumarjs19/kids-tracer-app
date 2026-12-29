package com.example.kidstracer.features.learning

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Geometry (the first three) and first algebra: a shape stands for a number that the child has to find. */
enum class ShapeGoal(val step: StepKind) {
    SIDES(StepKind.GEOMETRY), FOLD(StepKind.GEOMETRY), JOIN(StepKind.GEOMETRY),
    HIDDEN(StepKind.ALGEBRA), SHARE(StepKind.ALGEBRA), CLUES(StepKind.ALGEBRA), STICKS(StepKind.ALGEBRA),
    /** The big ideas: area as rows, a rectangle that is cut, and (a + b)² as four parts of a square. */
    ROWS(StepKind.ALGEBRA), CUT(StepKind.ALGEBRA), SQUARE(StepKind.ALGEBRA),
    /** Where trigonometry begins: how steep, and shadows that grow together. */
    RAMP(StepKind.GEOMETRY), SHADOW(StepKind.GEOMETRY),
}

/** A place in a picture that is 1 wide and 1 high. */
data class Pt(val x: Float, val y: Float)

/** A shape that stands for a number. */
enum class Sign(val glyph: String, val word: String) { TRIANGLE("▲", "triangle"), SQUARE("■", "square"), CIRCLE("●", "circle") }

/** A level scale: signs and blocks on the left weigh as much as the blocks on the right. */
data class Balance(val sign: Sign, val times: Int, val extra: Int, val right: Int)

/** Pictures made of sticks. Each next picture has one more shape. */
data class Sticks(val corners: Int, val joined: Boolean, val from: Int) {
    fun count(shapes: Int): Int = if (joined) 1 + shapes * (corners - 1) else shapes * corners
    val step: Int get() = count(2) - count(1)
}

/** A rectangle of small squares, cut into parts: [cols] are the widths of the parts and [rows] their heights. */
data class Area(val cols: List<Int>, val rows: List<Int>, val letters: Boolean = false) {
    val total: Int get() = cols.sum() * rows.sum()
    companion object { fun square(a: Int, b: Int, letters: Boolean = false) = Area(listOf(a, b), listOf(a, b), letters) }
}

/** A ramp on squared paper: so many blocks along and so many up. */
data class Ramp(val along: Int, val up: Int) {
    val degrees: Int get() = Math.toDegrees(kotlin.math.atan2(up.toDouble(), along.toDouble())).let { Math.round(it).toInt() }
}

/** A stick and a tree in the same sun. Each shadow is [times] as long as the thing is tall. */
data class Shadows(val stick: Int, val tree: Int, val times: Int)

data class Figure(
    val shapes: List<List<Pt>> = emptyList(), val fold: Pair<Pt, Pt>? = null, val balance: Balance? = null, val sticks: Sticks? = null,
    val area: Area? = null, val ramps: List<Ramp> = emptyList(), val shadows: Shadows? = null,
    /** For a screen reader. Never gives the answer away. */
    val spoken: String,
)

object ShapeTasks {
    private const val PARTS = HandsOnTasks.PARTS
    private fun regular(n: Int, r: Float = 0.42f): List<Pt> = List(n) { i -> (2 * PI * i / n - PI / 2).let { Pt(0.5f + r * cos(it).toFloat(), 0.5f + r * sin(it).toFloat()) } }
    private fun poly(vararg xy: Double): List<Pt> = xy.toList().chunked(2).map { Pt(it[0].toFloat(), it[1].toFloat()) }
    private fun turned(s: List<Pt>, degrees: Int): List<Pt> = Math.toRadians(degrees.toDouble()).let { a ->
        s.map { p -> val x = p.x - 0.5; val y = p.y - 0.5; Pt((0.5 + x * cos(a) - y * sin(a)).toFloat(), (0.5 + x * sin(a) + y * cos(a)).toFloat()) }
    }

    private val SQUARE = poly(.2, .2, .8, .2, .8, .8, .2, .8)
    private val RECTANGLE = poly(.1, .28, .9, .28, .9, .72, .1, .72)
    private val TRIANGLE = poly(.5, .1, .85, .85, .15, .85)
    private val KITE = poly(.5, .06, .8, .36, .5, .94, .2, .36)
    private val HOUSE = poly(.5, .1, .85, .45, .85, .9, .15, .9, .15, .45)
    private val STEP = poly(.2, .12, .5, .12, .5, .55, .85, .55, .85, .85, .2, .85)
    private val COUNTED = listOf(TRIANGLE, SQUARE, RECTANGLE, KITE, HOUSE, regular(5), regular(6), STEP, regular(8))

    private fun near(right: Int, rnd: Random, least: Int = 1): List<Int> = (listOf(right - 2, right - 1, right + 1, right + 2).filter { it >= least }.shuffled(rnd).take(2) + right).sorted()

    fun ask(task: ShapeGoal, rnd: Random): List<Question> = when (task) {
        ShapeGoal.SIDES -> COUNTED.shuffled(rnd).distinctBy { it.size }.take(PARTS).mapIndexed { i, s ->
            val n = s.size; val what = if (i % 2 == 0) "sides" else "corners"
            numbers(StepKind.GEOMETRY, "How many $what does this shape have?", n, near(n, rnd, 3), Figure(listOf(turned(s, rnd.nextInt(24) * 15)), spoken = "A shape with straight sides"),
                "Start at the orange dot. Go round once and count every ${what.dropLast(1)}.", "It has $n sides and $n corners.")
        }
        ShapeGoal.FOLD -> {
            val yes = FOLDS.filter { it.third }.shuffled(rnd); val no = FOLDS.filter { !it.third }.shuffled(rnd)
            (listOf(yes[0], no[0]) + listOf(yes[1], no[1]).random(rnd)).shuffled(rnd).map { (s, line, fits) ->
                Question(StepKind.GEOMETRY, "Fold the shape along the dotted line. Do both halves fit on each other?", "", listOf("Yes", "No"), if (fits) 0 else 1, hint = "",
                    explanation = if (fits) "Fold it in your head. Nothing sticks out." else "Fold it in your head. A corner sticks out.",
                    praise = if (fits) "Both halves fit. The dotted line is a mirror line." else "The halves do not fit, so this is not a mirror line.",
                    figure = Figure(listOf(s), line, spoken = "A shape with ${s.size} sides and a dotted line from ${place(line.first)} to ${place(line.second)}"))
            }
        }
        ShapeGoal.JOIN -> JOINS.shuffled(rnd).take(PARTS).map { j ->
            val options = (j.wrong.shuffled(rnd).take(2) + j.right).shuffled(rnd)
            Question(StepKind.GEOMETRY, "Push the pieces together. What do you get?", "", options, options.indexOf(j.right), hint = "",
                explanation = "Close the gap in your head. Then count the sides on the outside.", praise = "Together they make ${j.right}.", figure = Figure(j.pieces, spoken = j.spoken))
        }
        ShapeGoal.HIDDEN -> (1..6).shuffled(rnd).take(PARTS).zip(Sign.values().toList().shuffled(rnd)) { a, s ->
            val b = 1 + rnd.nextInt(4)
            numbers(StepKind.ALGEBRA, "The scale is level. Which number is the ${s.word}?", a, near(a, rnd), scale(Balance(s, 1, b, a + b)),
                "Take ${blocks(b)} away from each side. What is left on the right?", "The ${s.word} is $a, because $a and $b make ${a + b}.", "${s.glyph} + $b = ${a + b}")
        }
        ShapeGoal.SHARE -> (2..5).shuffled(rnd).take(PARTS).zip(Sign.values().toList().shuffled(rnd)) { a, s ->
            val times = if (a <= 3) 2 + rnd.nextInt(2) else 2
            numbers(StepKind.ALGEBRA, "The scale is level. Which number is one ${s.word}?", a, near(a, rnd), scale(Balance(s, times, 0, a * times)),
                "Share the ${a * times} blocks, so that each ${s.word} gets the same.", "One ${s.word} is $a, because ${List(times) { "$a" }.joinToString(" and ")} make ${a * times}.", List(times) { s.glyph }.joinToString(" + ") + " = ${a * times}")
        }
        ShapeGoal.CLUES -> (1..5).shuffled(rnd).take(PARTS).map { a ->
            val b = (1..5).filter { it != a }.random(rnd); val (s, t) = Sign.values().toList().shuffled(rnd)
            // The number of the first shape is always among the answers, because stopping half way is the usual mistake.
            val options = (listOf(b, a) + (1..6).filter { it != a && it != b }.random(rnd)).sorted()
            numbers(StepKind.ALGEBRA, "Which number is the ${t.word}?", b, options, null,
                "Begin with the first line. It has only the ${s.word}, two times.", "The ${s.word} is $a. Then the ${t.word} is $b, because $a and $b make ${a + b}.", "${s.glyph} + ${s.glyph} = ${2 * a}\n${s.glyph} + ${t.glyph} = ${a + b}",
                "One ${s.word} and one more ${s.word} make ${2 * a}. A ${s.word} and a ${t.word} make ${a + b}.")
        }
        ShapeGoal.STICKS -> listOf(3 to false, 3 to true, 4 to false, 4 to true).shuffled(rnd).take(PARTS).map { (corners, joined) ->
            val s = Sticks(corners, joined, 1 + rnd.nextInt(2)); val n = s.count(s.from + SHOWN)
            numbers(StepKind.ALGEBRA, "How many sticks does the next picture need?", n, near(n, rnd), Figure(sticks = s, spoken = "Pictures made of ${(0 until SHOWN).joinToString(", ") { "${s.count(s.from + it)}" }} sticks"),
                "Each new picture has ${s.step} more sticks than the one before.", "${s.count(s.from + SHOWN - 1)} and ${s.step} more make $n.")
        }
        ShapeGoal.ROWS -> (2..4).flatMap { r -> (3..5).map { r to it } }.shuffled(rnd).distinctBy { it.first * it.second }.take(PARTS).map { (r, c) ->
            // Rows and columns added is the usual mistake.
            numbers(StepKind.ALGEBRA, "How many small squares are there?", r * c, listOf(r + c, r * c, r * c + c).distinct().sorted(), area(Area(listOf(c), listOf(r))),
                "There are $r rows with $c in each. Count on: ${(1..r).joinToString(", ") { "${it * c}" }}.", "$r rows of $c make ${r * c}. We write $r × $c = ${r * c}.")
        }
        ShapeGoal.CUT -> listOf(2 to 1, 3 to 2, 1 to 3, 2 to 3, 4 to 1, 2 to 4).shuffled(rnd).take(PARTS).mapIndexed { i, (a, b) ->
            val r = 2 + i % 2; val whole = r * (a + b)
            numbers(StepKind.ALGEBRA, "The blue part has ${r * a} squares and the orange part has ${r * b}. How many are there altogether?", whole, listOf(r * maxOf(a, b), whole, whole + r).sorted(), area(Area(listOf(a, b), listOf(r))),
                "Put the two parts together again: ${r * a} and ${r * b}.", "$r × $a and $r × $b together are $r × ${a + b}. That is $whole.")
        }
        ShapeGoal.SQUARE -> {
            val (a, b) = listOf(2 to 1, 3 to 1, 3 to 2, 4 to 1).random(rnd); val f = area(Area.square(a, b)); val side = a + b
            listOf(
                numbers(StepKind.ALGEBRA, "Each side is $a and $b long. How many small squares are in the whole big square?", side * side, listOf(a * a + b * b, side * side, side * side + side).sorted(), f,
                    "Each side is $side long. So there are $side rows with $side in each.", "$side × $side = ${side * side}."),
                numbers(StepKind.ALGEBRA, "The two orange parts are the same. How many small squares are in both of them together?", 2 * a * b, listOf(a * b, 2 * a * b, 2 * a * b + 2).sorted(), f,
                    "One orange part has $a × $b = ${a * b} squares. There are two of them.", "${a * b} and ${a * b} make ${2 * a * b}."),
                listOf("a×a + b×b + a×b + a×b", "a×a + b×b", "a×b + a×b").shuffled(rnd).let { o ->
                    Question(StepKind.ALGEBRA, "Now the sides are called a and b. Which parts fill the whole square?", "", o, o.indexOf("a×a + b×b + a×b + a×b"), hint = "", canSay = false,
                        explanation = "Look at the colours. Every part has to be there: blue, green and both orange parts.", praise = "All four parts fill it: one a×a, one b×b and two times a×b.", figure = area(Area.square(a, b, letters = true)))
                },
            )
        }
        ShapeGoal.RAMP -> {
            val names = listOf("The blue ramp", "The yellow ramp"); val both = "They are the same"; val low = 1 + rnd.nextInt(2); val far = 4 + rnd.nextInt(2)
            fun steep(ramps: List<Ramp>, why: String): Question {
                val steepest = if (ramps[0].degrees == ramps[1].degrees) 2 else if (ramps[0].degrees > ramps[1].degrees) 0 else 1
                return Question(StepKind.GEOMETRY, "Which ramp is steeper?", "", names + both, steepest, hint = "", explanation = "Compare how far each ramp goes along and how far it goes up.", praise = why,
                    figure = Figure(ramps = ramps, spoken = ramps.zip(listOf("blue", "yellow")) { r, n -> "The $n ramp goes ${blocks(r.along)} along and ${blocks(r.up)} up." }.joinToString(" ")))
            }
            val each = 1 + rnd.nextInt(2); val steps = 3 + rnd.nextInt(2)
            listOf(
                steep(listOf(Ramp(far, low), Ramp(far, low + 2)).shuffled(rnd), "Both go just as far along, but this one goes higher up."),
                steep(listOf(Ramp(2, 2), Ramp(5, 2)).shuffled(rnd), "Both go just as high, but this one gets there in a shorter way."),
                numbers(StepKind.GEOMETRY, "This path goes ${blocks(each)} up for each block along. How high is it after ${blocks(steps)} along?", each * steps, listOf(each * steps, each + steps, each * steps + 1, each * steps + 2).distinct().take(3).sorted(),
                    Figure(ramps = listOf(Ramp(1, each)), spoken = "A small ramp, 1 block along and ${blocks(each)} up"), "Go one block along and ${blocks(each)} up. Do that $steps times.", "$steps times $each is ${each * steps}."),
            )
        }
        ShapeGoal.SHADOW -> listOf(Shadows(1, 3, 1), Shadows(1, 2, 2), Shadows(1, 3, 2), Shadows(2, 4, 2), Shadows(1, 2, 3), Shadows(2, 4, 1)).shuffled(rnd).take(PARTS).map { s ->
            // The length of the shadow itself is always offered, unless it is the right answer.
            val long = s.tree * s.times
            numbers(StepKind.GEOMETRY, "The sun shines on both. How many blocks tall is the tree?", s.tree, (listOf(s.tree, long, s.tree + 1, s.tree + 2).distinct().take(3)).sorted(), shadows(s),
                "The stick is ${s.stick} tall and its shadow is ${s.stick * s.times} long." + if (s.times == 1) " So a shadow is just as long as the thing is tall." else " So every shadow is ${s.times} times as long as the thing is tall.",
                if (s.times == 1) "The shadow is $long long, so the tree is $long tall." else "${s.times} times ${s.tree} is $long, and that is how long the shadow is.")
        }
    }

    /** What the lesson shows before it asks. These are the numbers in the lesson's own words. */
    fun example(task: ShapeGoal): Figure? = when (task) {
        ShapeGoal.SIDES -> Figure(listOf(HOUSE), spoken = "A shape with 5 sides and 5 corners")
        ShapeGoal.FOLD -> Figure(listOf(TRIANGLE), Pt(.5f, .02f) to Pt(.5f, .95f), spoken = "A triangle with a dotted line down the middle")
        ShapeGoal.JOIN -> Figure(JOINS[0].pieces, spoken = JOINS[0].spoken)
        ShapeGoal.HIDDEN -> scale(Balance(Sign.TRIANGLE, 1, 2, 5))
        ShapeGoal.SHARE -> scale(Balance(Sign.CIRCLE, 2, 0, 6))
        ShapeGoal.CLUES -> null
        ShapeGoal.STICKS -> Figure(sticks = Sticks(3, false, 1), spoken = "Pictures made of 3, 6, 9 sticks")
        ShapeGoal.ROWS -> area(Area(listOf(4), listOf(3)))
        ShapeGoal.CUT -> area(Area(listOf(3, 2), listOf(2)))
        // These two are moved by the child, see SquareLab and RampLab.
        ShapeGoal.SQUARE, ShapeGoal.RAMP -> null
        ShapeGoal.SHADOW -> shadows(Shadows(1, 3, 2))
    }

    private fun area(a: Area) = Figure(area = a, spoken = "A rectangle of small squares with ${a.rows.sum()} rows and ${a.cols.sum()} in each row" + if (a.cols.size > 1) ", cut into parts that are ${a.cols.joinToString(" and ")} wide" else "")
    private fun shadows(s: Shadows) = Figure(shadows = s, spoken = "A stick ${blocks(s.stick)} tall with a shadow ${blocks(s.stick * s.times)} long, and a tree with a shadow ${blocks(s.tree * s.times)} long")

    const val SHOWN = 3
    private fun blocks(n: Int) = if (n == 1) "1 block" else "$n blocks"
    private fun place(p: Pt) = listOf(if (p.y < .3f) "the top" else if (p.y > .7f) "the bottom" else "the middle", if (p.x < .3f) "left" else if (p.x > .7f) "right" else "").filter { it.isNotEmpty() }.joinToString(" ")
    private fun scale(b: Balance) = Figure(balance = b, spoken = "A level scale. On the left: ${b.times} ${b.sign.word}${if (b.times > 1) "s" else ""}${if (b.extra > 0) " and ${blocks(b.extra)}" else ""}. On the right: ${blocks(b.right)}.")

    private fun numbers(kind: StepKind, ask: String, right: Int, options: List<Int>, figure: Figure?, explain: String, praise: String, sum: String = "", clue: String = "") =
        Question(kind, ask, sum, options.map { "$it" }, options.indexOf(right), hint = "", explanation = explain, praise = praise, speak = "$clue $ask".trim(), figure = figure)

    /** A shape, a line, and whether folding along it makes both halves fit. A unit test folds every one of them. */
    internal val FOLDS: List<Triple<List<Pt>, Pair<Pt, Pt>, Boolean>> = listOf(
        Triple(SQUARE, Pt(.5f, .1f) to Pt(.5f, .9f), true), Triple(SQUARE, Pt(.12f, .12f) to Pt(.88f, .88f), true),
        Triple(RECTANGLE, Pt(.5f, .18f) to Pt(.5f, .82f), true), Triple(RECTANGLE, Pt(.1f, .28f) to Pt(.9f, .72f), false),
        Triple(TRIANGLE, Pt(.5f, .02f) to Pt(.5f, .95f), true), Triple(TRIANGLE, Pt(.1f, .5f) to Pt(.9f, .5f), false),
        Triple(KITE, Pt(.5f, .0f) to Pt(.5f, 1f), true), Triple(KITE, Pt(.1f, .36f) to Pt(.9f, .36f), false),
        Triple(HOUSE, Pt(.5f, .02f) to Pt(.5f, .98f), true), Triple(STEP, Pt(.5f, .04f) to Pt(.5f, .95f), false),
    )

    private class Join(val pieces: List<List<Pt>>, val spoken: String, val right: String, val wrong: List<String>)

    private const val FIVE = "a shape with 5 sides"
    /** Where the answer is a square, "a rectangle" is never offered, because a square is one. */
    private val JOINS = listOf(
        Join(listOf(poly(.08, .3, .48, .3, .48, .7, .08, .7), poly(.52, .3, .92, .3, .92, .7, .52, .7)), "Two squares side by side", "a rectangle", listOf("a square", "a triangle", FIVE)),
        Join(listOf(poly(.17, .2, .17, .83, .8, .83), poly(.23, .17, .86, .17, .86, .8)), "Two triangles with their longest sides together", "a square", listOf("a triangle", FIVE)),
        Join(listOf(poly(.26, .46, .74, .46, .74, .94, .26, .94), poly(.26, .41, .74, .41, .5, .06)), "A triangle on top of a square", FIVE, listOf("a square", "a triangle", "a rectangle")),
        Join(listOf(poly(.48, .15, .48, .8, .08, .8), poly(.52, .15, .52, .8, .92, .8)), "Two triangles back to back", "a triangle", listOf("a square", "a rectangle", FIVE)),
        Join(listOf(poly(.2, .18, .8, .18, .8, .48, .2, .48), poly(.2, .52, .8, .52, .8, .82, .2, .82)), "Two rectangles, one above the other", "a square", listOf("a triangle", FIVE)),
    )
}
