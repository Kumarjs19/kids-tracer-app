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
    /** Numbers up to 100 as tens and ones, up to sums where ten ones become a ten, or a ten is opened. */
    READ_TENS(StepKind.TENS_ONES), TEN_MORE(StepKind.TENS_ONES), BIGGER(StepKind.TENS_ONES), ADD_TENS(StepKind.TENS_ONES), NEW_TEN(StepKind.TENS_ONES), OPEN_TEN(StepKind.TENS_ONES), ADD_BOTH(StepKind.TENS_ONES),
    /** Equal groups: times, sharing, and how it is written. */
    PLATES(StepKind.GROUPS), SHARE_OUT(StepKind.GROUPS), TIMES(StepKind.GROUPS),
    /** Days, months and a calendar page, and where a ball is. See [CalendarTasks]. */
    DAYS(StepKind.CALENDAR), TOMORROW(StepKind.CALENDAR), MONTHS(StepKind.CALENDAR), PAGE(StepKind.CALENDAR), WHERE(StepKind.WHERE),
    /** Zero, and the signs for more, less and the same. */
    ZERO(StepKind.GROUPS), SIGNS(StepKind.SIGNS), SIGN_SUM(StepKind.SIGNS),
    /** Halves and quarters: fair cuts, their names, and a part of a heap. */
    FAIR(StepKind.PARTS), PART_NAME(StepKind.PARTS), PART_OF(StepKind.PARTS), WHOLE(StepKind.PARTS),
    /** More with equal groups: doubles, turning the groups round, and what is left over. */
    DOUBLE(StepKind.GROUPS), TURN(StepKind.GROUPS), LEFT_OVER(StepKind.GROUPS),
    /** A number that is missing in a sum, and a number that fits a sign. */
    MISSING(StepKind.SIGNS), SIGN_FIT(StepKind.SIGNS),
    /** Area: count squares, compare two shapes, put halves together, and tell the edge from the inside. See [AreaTasks]. */
    COVER(StepKind.GEOMETRY), COVER_MORE(StepKind.GEOMETRY), HALVES(StepKind.GEOMETRY), EDGE(StepKind.GEOMETRY),
    /** The planets from the Sun outwards, and a plant from seed to new seeds. See [StageTasks]. */
    PLANETS(StepKind.STAGES), GROW(StepKind.STAGES),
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

/** Where the dots of one plate lie, like the dots of a dice: steps to the right and down from its middle. */
fun plateDots(n: Int): List<Pair<Int, Int>> {
    val corners = listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1); val sides = listOf(-1 to 0, 1 to 0); val ends = listOf(0 to -1, 0 to 1); val middle = listOf(0 to 0)
    return when (n) {
        0 -> emptyList(); 1 -> middle; 2 -> sides; 3 -> listOf(0 to -1, -1 to 1, 1 to 1); 4 -> corners; 5 -> corners + middle; 6 -> corners + sides
        7 -> corners + sides + middle; 8 -> corners + sides + ends; 9 -> corners + sides + ends + middle
        else -> throw IllegalArgumentException("no place for $n dots on a plate")
    }
}

/** Plates with the same number of dots. With [each] 0 the plates are empty and the [loose] dots wait to be shared. */
data class Plates(val count: Int, val each: Int, val loose: Int = 0, /** The loose dots are crossed out: they went away. */ val gone: Boolean = false)

/** Something round, or else a bar, that is cut into [parts]. The first [coloured] of them have a colour. When it is not [fair], the first part is much bigger. */
data class Cut(val round: Boolean, val parts: Int, val coloured: Int = 0, val fair: Boolean = true) {
    /** How much of the whole each part is. */
    val shares: List<Float> get() = if (fair) List(parts) { 1f / parts } else List(parts) { if (it == 0) BIG else (1 - BIG) / (parts - 1) }
    private companion object { const val BIG = .7f }
}

data class Figure(
    val shapes: List<List<Pt>> = emptyList(), val fold: Pair<Pt, Pt>? = null, val balance: Balance? = null, val sticks: Sticks? = null,
    val area: Area? = null, val ramps: List<Ramp> = emptyList(), val shadows: Shadows? = null,
    /** Numbers shown as bars of ten and single cubes, one below the other. */
    val tens: List<Int> = emptyList(), val plates: Plates? = null,
    /** A list in its order, a calendar page, or a ball and a box. */
    val names: List<String> = emptyList(), val page: MonthPage? = null, val spot: BallSpot? = null, val cut: Cut? = null,
    /** Sums or signs in big writing, one below the other. */
    val lines: List<String> = emptyList(),
    /** A picture chart, or the same rows as counting marks. */
    val chart: List<ChartRow> = emptyList(), val tally: Boolean = false,
    /** Pieces that the child pushes together: how far the first one goes, the second goes the other way, and what they make. See [ShapeMoves]. */
    val push: Pt? = null, val whole: List<Pt> = emptyList(),
    /** Shapes on squared paper, and whether the edge is what counts. */
    val patches: List<Patch> = emptyList(), val edge: Boolean = false,
    val stages: Stages? = null,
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
                explanation = "Push the pieces with your finger. Then count the sides on the outside.", praise = "Together they make ${j.right}.", figure = Figure(j.pieces, spoken = j.spoken, push = j.push, whole = j.whole))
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
        ShapeGoal.READ_TENS, ShapeGoal.TEN_MORE, ShapeGoal.BIGGER, ShapeGoal.ADD_TENS, ShapeGoal.NEW_TEN, ShapeGoal.OPEN_TEN, ShapeGoal.ADD_BOTH -> tensAndOnes(task, rnd)
        ShapeGoal.PLATES, ShapeGoal.SHARE_OUT, ShapeGoal.TIMES -> groups(task, rnd)
        ShapeGoal.DAYS, ShapeGoal.TOMORROW, ShapeGoal.MONTHS, ShapeGoal.PAGE, ShapeGoal.WHERE -> CalendarTasks.ask(task, rnd)
        ShapeGoal.COVER, ShapeGoal.COVER_MORE, ShapeGoal.HALVES, ShapeGoal.EDGE -> AreaTasks.ask(task, rnd)
        ShapeGoal.PLANETS, ShapeGoal.GROW -> StageTasks.ask(task, rnd)
        ShapeGoal.ZERO -> (2..9).shuffled(rnd).take(PARTS).let { (a, b, c) ->
            // Zero for "plus nothing", or the number itself for "take all away", is the usual mistake.
            listOf(
                numbers(StepKind.GROUPS, "All of them go away. How many are left?", 0, listOf(0, 1, a), plates(Plates(0, 0, a)), "Take away every single one. Is there still one there?", "$a take away $a is 0. None are left.", "$a − $a"),
                numbers(StepKind.GROUPS, "You add nothing. How many are there now?", b, listOf(0, b, b + 1), plates(Plates(0, 0, b)), "Nothing new comes. Count the dots.", "$b and 0 more is still $b.", "$b + 0"),
                numbers(StepKind.GROUPS, "You take nothing away. How many are there now?", c, listOf(0, c - 1, c), plates(Plates(0, 0, c)), "None goes away. Count the dots.", "$c take away 0 is still $c.", "$c − 0"),
            ).shuffled(rnd)
        }
        ShapeGoal.SIGNS -> TWO_DIGITS.shuffled(rnd).let { t ->
            val small = (1..9).shuffled(rnd); val lo = minOf(small[0], small[1]); val hi = maxOf(small[0], small[1])
            // One question for each sign. The biggest number is made of a number and the same number turned round, or of two small ones.
            val far = t.first { turnedRound(it) > it }
            listOf(if (rnd.nextBoolean()) hi to lo else turnedRound(far) to far, if (rnd.nextBoolean()) lo to hi else far to turnedRound(far), small[2].let { it to it }).shuffled(rnd).map { (a, b) -> sign("$a", "$b", a, b, "Which sign fits between the numbers?") }
        }
        ShapeGoal.SIGN_SUM -> (1..5).flatMap { a -> (1..5).map { a to it } }.shuffled(rnd).take(PARTS).zip(listOf(0, 1 + rnd.nextInt(2), -1 - rnd.nextInt(2))).shuffled(rnd).map { (s, more) ->
            val sum = s.first + s.second; sign("${s.first} + ${s.second}", "${sum + more}", sum, sum + more, "Work out the sum. Which sign fits?")
        }
        ShapeGoal.FAIR -> listOf(true, false, rnd.nextBoolean()).shuffled(rnd).zip(listOf(2, 4, 3).shuffled(rnd)) { fair, n ->
            Question(StepKind.PARTS, "Are all the parts just as big?", "", listOf("Yes", "No"), if (fair) 0 else 1, hint = "",
                explanation = if (fair) "Look at every part. Is one of them really bigger?" else "Look for the biggest part. Would you give all the others the same?",
                praise = if (fair) "It is cut into $n equal parts. That is fair." else "One part is much bigger. That is not fair.", figure = cut(Cut(rnd.nextBoolean(), n, fair = fair)))
        }
        ShapeGoal.PART_NAME -> listOf(Triple(2, 1, "one half"), Triple(4, 1, "one quarter"), Triple(4, 3, "three quarters")).let { all ->
            all.shuffled(rnd).map { (n, c, name) ->
                val o = all.map { it.third }.shuffled(rnd)
                Question(StepKind.PARTS, "How much of it is blue?", "", o, o.indexOf(name), hint = "", explanation = "How many equal parts are there? How many of them are blue?",
                    praise = "It has $n equal parts and $c of them ${if (c == 1) "is" else "are"} blue. That is $name.", speak = "How much of it is blue? ${o[0]}, ${o[1]}, or ${o[2]}?", figure = cut(Cut(rnd.nextBoolean(), n, c)))
            }
        }
        ShapeGoal.PART_OF -> ((2..5).shuffled(rnd).take(2).map { 2 to it } + (4 to 1 + rnd.nextInt(3))).map { (n, each) ->
            val all = n * each; val name = if (n == 2) "half" else "one quarter"
            // The number that was taken off, or all of them halved only once, is the usual mistake.
            numbers(StepKind.PARTS, "What is $name of $all?", each, (listOf(all - n, if (n == 4) 2 * each else each + 1, each + 1, each + 2, all).filter { it != each && it > 0 }.distinct().take(2) + each).sorted(), plates(Plates(n, 0, all)),
                "Share the $all dots on the $n plates, one by one. How many does one plate get?", "$n plates get $each each, so $name of $all is $each.")
        }
        ShapeGoal.WHOLE -> ((2..6).shuffled(rnd).take(2).map { 2 to it } + (4 to 2 + rnd.nextInt(2))).map { (n, each) ->
            val name = if (n == 2) "One half" else "One quarter"; val all = n * each
            // The part itself with one or two more is the usual mistake.
            numbers(StepKind.PARTS, "$name of a heap is $each. How many are in the whole heap?", all, (listOf(each + n, 2 * each, all + 1, all - 1).filter { it != all && it > each }.distinct().take(2) + all).sorted(), plates(Plates(1, each)),
                "The whole heap has $n parts like this one: ${(1..n).joinToString(", ") { "${it * each}" }}.", "$n times $each is $all, so the whole heap is $all.")
        }
        ShapeGoal.DOUBLE -> (2..9).shuffled(rnd).take(PARTS).map { n ->
            numbers(StepKind.GROUPS, "What is double $n?", 2 * n, listOf(n + 2, 2 * n, 2 * n + 1).distinct().let { if (it.size == 3) it else listOf(2 * n - 1, 2 * n, 2 * n + 1) }.sorted(), twice(n),
                "Double means the same number twice. Count the blue cubes, then keep counting on the green ones.", "$n and $n make ${2 * n}.", "$n + $n")
        }
        ShapeGoal.TURN -> (2..5).flatMap { a -> (2..5).map { a to it } }.filter { it.first != it.second }.shuffled(rnd).take(PARTS).map { (c, e) ->
            fun say(a: Int, b: Int) = "$a plates with $b each"
            val o = listOf(say(e, c), say(c, e + 1), say(e, e)).shuffled(rnd)
            Question(StepKind.GROUPS, "Which has just as many dots as this?", "", o, o.indexOf(say(e, c)), hint = "", canSay = false, explanation = "Here are ${c * e} dots. Count on by the number on one plate and find out which is ${c * e} too.",
                praise = "$c × $e and $e × $c are both ${c * e}. You can turn it round.", figure = plates(Plates(c, e)))
        }
        ShapeGoal.LEFT_OVER -> (2..4).shuffled(rnd).map { c ->
            val each = 1 + rnd.nextInt(3); val left = 1 + rnd.nextInt(c - 1); val all = c * each + left
            numbers(StepKind.GROUPS, "Share $all dots fairly on $c plates. How many are left over?", left, (listOf(each, 0, left + 1, left + 2).filter { it != left }.distinct().take(2) + left).sorted(), plates(Plates(c, 0, all)),
                "Go round and give one to every plate. Stop when there are not enough for all of them.", "Each plate gets $each. That uses ${c * each}, so $left ${if (left == 1) "is" else "are"} left over.")
        }
        ShapeGoal.MISSING -> (2..5).flatMap { a -> (1..5).map { a to it } }.filter { it.first != it.second }.shuffled(rnd).distinctBy { it.second }.take(PARTS).map { (a, b) ->
            // Adding both numbers that can be seen is the usual mistake.
            numbers(StepKind.SIGNS, "Which number is missing?", b, listOf(b, a + b, if (b == 1) 2 else b - 1).distinct().let { if (it.size == 3) it else it + (a + b + 1) }.sorted(), plates(Plates(0, 0, a)),
                "Start with the $a dots. How many more do you need to get to ${a + b}?", "$a and $b make ${a + b}.", "$a + ? = ${a + b}", "$a and how many more make ${a + b}?")
        }
        ShapeGoal.SIGN_FIT -> (4..15).shuffled(rnd).take(PARTS).mapIndexed { i, n ->
            // The number itself is always offered, because it is neither more nor less.
            val more = if (i < 2) i == 0 else rnd.nextBoolean(); val right = if (more) n + 1 + rnd.nextInt(4) else n - 1 - rnd.nextInt(3); val other = if (more) n - 1 - rnd.nextInt(3) else n + 1 + rnd.nextInt(4)
            numbers(StepKind.SIGNS, "Which number can stand in the gap?", right, listOf(right, n, other).sorted(), null,
                "The wide side of the sign looks at the bigger number. Is $n the bigger or the smaller one here?", "$right is ${if (more) "more" else "less"} than $n.", "? ${if (more) ">" else "<"} $n")
        }.shuffled(rnd)
        ShapeGoal.SHADOW -> listOf(Shadows(1, 3, 1), Shadows(1, 2, 2), Shadows(1, 3, 2), Shadows(2, 4, 2), Shadows(1, 2, 3), Shadows(2, 4, 1)).shuffled(rnd).take(PARTS).map { s ->
            // The length of the shadow itself is always offered, unless it is the right answer.
            val long = s.tree * s.times
            numbers(StepKind.GEOMETRY, "The sun shines on both. How many blocks tall is the tree?", s.tree, (listOf(s.tree, long, s.tree + 1, s.tree + 2).distinct().take(3)).sorted(), shadows(s),
                "The stick is ${s.stick} tall and its shadow is ${s.stick * s.times} long." + if (s.times == 1) " So a shadow is just as long as the thing is tall." else " So every shadow is ${s.times} times as long as the thing is tall.",
                if (s.times == 1) "The shadow is $long long, so the tree is $long tall." else "${s.times} times ${s.tree} is $long, and that is how long the shadow is.")
        }
    }

    private val SIGN = listOf("> more than", "< less than", "= the same as")
    private fun sign(left: String, right: String, a: Int, b: Int, ask: String): Question {
        val o = if (a > b) 0 else if (a < b) 1 else 2; val words = SIGN[o].drop(2)
        fun said(s: String) = s.replace("+", "and")
        return Question(StepKind.SIGNS, ask, "$left ? $right", SIGN, o, hint = "", canSay = false, explanation = if (left.length > 3) "First find out what ${said(left)} make. Then compare it with $right." else "Which number is bigger? The wide side of the sign opens to it.",
            praise = (if (left.length > 3) "${said(left)} make $a. " else "") + "$a is $words $b. We write $left ${SIGN[o].first()} $right.", speak = "$ask ${said(left)}, and $right. More than, less than, or the same as?")
    }
    private fun cut(c: Cut) = Figure(cut = c, spoken = (if (c.round) "A circle" else "A bar") + " cut into ${c.parts} parts" + if (c.coloured > 0) ", ${c.coloured} of them blue" else if (c.fair) ". The cuts are evenly spaced." else ". One cut is far to one side.")

    private val TWO_DIGITS = (21..98).filter { it % 10 != 0 && it % 10 != it / 10 }
    private fun turnedRound(n: Int) = n % 10 * 10 + n / 10

    private fun tensAndOnes(task: ShapeGoal, rnd: Random): List<Question> {
        fun ask(prompt: String, right: Int, wrong: List<Int>, figure: Figure?, explain: String, praise: String, sum: String = "", say: String = "") =
            numbers(StepKind.TENS_ONES, prompt, right, (wrong.filter { it != right && it in 1..100 }.distinct().take(2) + right).sorted(), figure, explain, praise, sum, say)
        fun of(n: Int, what: String) = if (n == 1) "1 $what" else "$n ${what}s"
        fun parts(n: Int) = "${of(n / 10, "ten")} and ${of(n % 10, "one")}"
        return when (task) {
            // The number turned round, 34 for 43, is the usual mistake.
            ShapeGoal.READ_TENS -> TWO_DIGITS.filter { it < 70 }.shuffled(rnd).take(PARTS).map { n -> ask("Which number do the blocks show?", n, listOf(turnedRound(n), n + 10), tens(n), "Count the long bars in tens: ${(1..n / 10).joinToString(", ") { "${it * 10}" }}. Then add the single ones.", "${parts(n)} make $n.") }
            ShapeGoal.TEN_MORE -> TWO_DIGITS.filter { it in 21..69 }.shuffled(rnd).take(PARTS).mapIndexed { i, n ->
                val more = i % 2 == 0; val right = if (more) n + 10 else n - 10
                ask("What is 10 ${if (more) "more" else "less"} than $n?", right, listOf(if (more) n + 1 else n - 1, if (more) n - 10 else n + 10), tens(n), "Only the bars of ten change. The single ones stay the same.", "${parts(right)}. That is $right.")
            }
            ShapeGoal.BIGGER -> TWO_DIGITS.filter { it % 10 > it / 10 && it % 10 < 9 }.shuffled(rnd).take(PARTS).map { n ->
                val big = turnedRound(n); val three = listOf(n, big, n + 1).sorted().shuffled(rnd)
                Question(StepKind.TENS_ONES, "Which number is the biggest?", "", three.map { "$it" }, three.indexOf(big), hint = "", explanation = "Look at the tens first. They are worth more than all the ones together.", praise = "$big has the most tens: ${big / 10}.")
            }
            ShapeGoal.ADD_TENS -> TWO_DIGITS.filter { it < 60 }.shuffled(rnd).take(PARTS).map { n ->
                val t = 1 + rnd.nextInt(3); val right = n + t * 10
                ask("How many altogether?", right, listOf(n + t, right + 10), tens(n, t * 10), "Add the tens: ${n / 10} and $t more. The ones stay the same.", "${of(n / 10, "ten")} and ${of(t, "ten")} are ${of(n / 10 + t, "ten")}. So it is $right.", "$n + ${t * 10} = ?", "$n and ${t * 10}.")
            }
            ShapeGoal.NEW_TEN -> (1..5).flatMap { t -> (5..9).map { t * 10 + it } }.shuffled(rnd).take(PARTS).map { n ->
                val b = (11 - n % 10..9).random(rnd); val right = n + b; val full = (n / 10 + 1) * 10; val need = full - n
                // Ten less: the new ten was forgotten.
                ask("How many altogether?", right, listOf(right - 10, right + 1), tens(n, b), "Fill up the ten first: $n and $need make $full. Then add what is left.", if (b == need) "$n and $need make $full." else "$n and $need make $full. $full and ${b - need} make $right.", "$n + $b = ?", "$n and $b.")
            }
            ShapeGoal.OPEN_TEN -> (2..6).flatMap { t -> (1..5).map { t * 10 + it } }.shuffled(rnd).take(PARTS).map { n ->
                val b = (n % 10 + 1..9).random(rnd); val right = n - b; val down = n / 10 * 10
                // The smaller digit taken from the bigger one, 32 − 5 = 33, is the usual mistake.
                ask("How many are left?", right, listOf(down + b - n % 10, right + 10, right - 1), tens(n), "First take away the ${if (n % 10 == 1) "single one" else "${n % 10} single ones"}. Then open one bar of ten and take away ${b - n % 10} more.", "$n take away ${n % 10} is $down. $down take away ${b - n % 10} is $right.", "$n − $b = ?", "$n take away $b.")
            }
            else -> (1..4).flatMap { t -> (4..9).map { t * 10 + it } }.shuffled(rnd).take(PARTS).map { n ->
                val b = 10 * (1 + rnd.nextInt(3)) + (11 - n % 10..9).random(rnd); val right = n + b; val ones = n % 10 + b % 10
                ask("How many altogether?", right, listOf(right - 10, right + 10), tens(n, b), "Put the ones together first. When there are ten of them, they make one more bar of ten.", "The ones make $ones: one new ten and ${ones % 10}. With it there are ${right / 10} tens. That is $right.", "$n + $b = ?", "$n and $b.")
            }
        }
    }

    private fun groups(task: ShapeGoal, rnd: Random): List<Question> {
        val sizes = (2..5).flatMap { c -> (2..5).map { c to it } }.filter { it.first != it.second }.shuffled(rnd).distinctBy { it.first * it.second }.take(PARTS)
        return sizes.map { (c, e) ->
            val all = c * e; val row = List(c) { "$e" }
            when (task) {
                ShapeGoal.PLATES -> numbers(StepKind.GROUPS, "Every plate has the same. How many dots are there altogether?", all, listOf(c + e, all, all + e).distinct().let { if (it.size == 3) it else it + (all + 1) }.sorted(), plates(Plates(c, e)), "Count on by $e for each plate: ${(1..c).joinToString(", ") { "${it * e}" }}.", "${row.joinToString(" + ")} = $all.")
                ShapeGoal.SHARE_OUT -> numbers(StepKind.GROUPS, "Share the $all dots fairly on the $c plates. How many does each plate get?", e, near(e, rnd), plates(Plates(c, 0, all)), "Put one dot on every plate, again and again, until none is left.", "$c plates with $e each use up all $all.")
                else -> listOf("$c × $e", "$c + $e", "${c + 1} × $e").shuffled(rnd).let { o ->
                    Question(StepKind.GROUPS, "Which one is a short way to write this?", row.joinToString(" + "), o, o.indexOf("$c × $e"), hint = "", canSay = false, explanation = "Count how many times you see the number $e.", praise = "$e comes $c times. We write $c × $e = $all.", speak = "${row.joinToString(" and ")}. Which one is a short way to write this?", figure = plates(Plates(c, e)))
                }
            }
        }
    }

    private fun tens(vararg n: Int) = Figure(tens = n.toList(), spoken = n.joinToString(", and ") { "${it / 10} ${if (it / 10 == 1) "bar" else "bars"} of ten with ${it % 10} single ${if (it % 10 == 1) "cube" else "cubes"}" })
    private fun twice(n: Int) = Figure(tens = listOf(n, n), spoken = "$n blue cubes and $n green cubes")
    private fun plates(p: Plates) = Figure(plates = p, spoken = if (p.each > 0) "${if (p.count == 1) "1 plate" else "${p.count} plates"} with ${p.each} dots each" else if (p.count == 0) "${p.loose} dots" else "${p.loose} dots and ${p.count} empty plates")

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
        ShapeGoal.READ_TENS -> tens(43)
        ShapeGoal.TEN_MORE -> tens(35, 45)
        ShapeGoal.BIGGER -> tens(41, 14)
        ShapeGoal.ADD_TENS -> tens(24, 30)
        ShapeGoal.NEW_TEN -> tens(18, 5)
        ShapeGoal.OPEN_TEN -> tens(23)
        ShapeGoal.ADD_BOTH -> tens(17, 25)
        ShapeGoal.PLATES -> plates(Plates(3, 4))
        ShapeGoal.SHARE_OUT -> plates(Plates(3, 0, 6))
        ShapeGoal.TIMES -> plates(Plates(4, 2))
        ShapeGoal.ZERO -> Figure(plates = Plates(0, 0, 3, gone = true), lines = listOf("3 − 3 = 0"), spoken = "3 dots, and all of them are crossed out. 3 take away 3 is 0")
        ShapeGoal.SIGNS -> Figure(lines = listOf("5 > 3", "3 < 5", "4 = 4"), spoken = "5 is more than 3, 3 is less than 5, 4 is the same as 4")
        ShapeGoal.SIGN_SUM -> Figure(lines = listOf("2 + 3 = 5"), spoken = "2 and 3 is the same as 5")
        ShapeGoal.FAIR -> cut(Cut(true, 2))
        ShapeGoal.PART_NAME -> cut(Cut(true, 4, 1))
        ShapeGoal.PART_OF -> plates(Plates(2, 3))
        ShapeGoal.WHOLE -> plates(Plates(2, 4))
        ShapeGoal.DOUBLE -> twice(4)
        ShapeGoal.TURN -> plates(Plates(2, 5))
        ShapeGoal.LEFT_OVER -> plates(Plates(3, 2, 1))
        ShapeGoal.MISSING -> Figure(plates = Plates(0, 0, 3), lines = listOf("3 + ? = 5"), spoken = "3 dots. 3 and how many more make 5?")
        ShapeGoal.SIGN_FIT -> Figure(lines = listOf("? > 6"), spoken = "A gap, the sign for more than, and 6")
        ShapeGoal.DAYS, ShapeGoal.TOMORROW, ShapeGoal.MONTHS, ShapeGoal.PAGE, ShapeGoal.WHERE -> CalendarTasks.example(task)
        ShapeGoal.COVER, ShapeGoal.COVER_MORE, ShapeGoal.HALVES, ShapeGoal.EDGE -> AreaTasks.example(task)
        ShapeGoal.PLANETS, ShapeGoal.GROW -> StageTasks.example(task)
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

    private class Join(val pieces: List<List<Pt>>, /** From the first piece halfway to the second. */ val push: Pt, val whole: List<Pt>, val spoken: String, val right: String, val wrong: List<String>)

    private const val FIVE = "a shape with 5 sides"
    /** Where the answer is a square, "a rectangle" is never offered, because a square is one. */
    private val JOINS = listOf(
        Join(listOf(poly(.08, .3, .48, .3, .48, .7, .08, .7), poly(.52, .3, .92, .3, .92, .7, .52, .7)), Pt(.02f, 0f), poly(.1, .3, .9, .3, .9, .7, .1, .7), "Two squares side by side", "a rectangle", listOf("a square", "a triangle", FIVE)),
        Join(listOf(poly(.17, .2, .17, .83, .8, .83), poly(.23, .17, .86, .17, .86, .8)), Pt(.03f, -.015f), poly(.2, .185, .83, .185, .83, .815, .2, .815), "Two triangles with their longest sides together", "a square", listOf("a triangle", FIVE)),
        Join(listOf(poly(.26, .46, .74, .46, .74, .94, .26, .94), poly(.26, .41, .74, .41, .5, .06)), Pt(0f, -.025f), poly(.5, .085, .74, .435, .74, .915, .26, .915, .26, .435), "A triangle on top of a square", FIVE, listOf("a square", "a triangle", "a rectangle")),
        Join(listOf(poly(.48, .15, .48, .8, .08, .8), poly(.52, .15, .52, .8, .92, .8)), Pt(.02f, 0f), poly(.5, .15, .9, .8, .1, .8), "Two triangles back to back", "a triangle", listOf("a square", "a rectangle", FIVE)),
        Join(listOf(poly(.2, .18, .8, .18, .8, .48, .2, .48), poly(.2, .52, .8, .52, .8, .82, .2, .82)), Pt(0f, .02f), poly(.2, .2, .8, .2, .8, .8, .2, .8), "Two rectangles, one above the other", "a square", listOf("a triangle", FIVE)),
    )
}
