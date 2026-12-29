package com.example.kidstracer.features.learning

import kotlin.random.Random

/** Things in their right order. Without [things] they are lines of different lengths, made new for every lesson. */
data class Order(val ask: String, val things: List<Thing> = emptyList())

/** Something to do and not only to choose: measure with blocks, put in order, or find shapes that were turned. */
data class HandsOn(
    val teach: String, val hint: String,
    /** How many blocks long the thing to measure can be. Null when nothing is measured. */
    val blocks: IntRange? = null,
    val orders: List<Order> = emptyList(),
    val turned: Boolean = false,
    /** Reading and setting a clock: 1 for whole hours, 2 with half hours, 3 with quarter hours. 0 when it is not about time. */
    val clock: Int = 0,
    /** With a clock: what time it is some hours later. */
    val later: Boolean = false,
    /** Prices in rupees to pay with coins. */
    val prices: IntRange? = null,
    val money: Money = Money.PAY,
    val shapes: ShapeGoal? = null,
)

enum class Money { PAY, FEWEST, CHANGE }

/** A time on a clock face, counted in quarter hours from 12 o'clock. */
data class ClockTime(val quarters: Int) {
    private val past: Int get() = quarters % 4
    private val number: Int get() = (quarters / 4 % 12).let { if (it == 0) 12 else it }
    private val next: Int get() = number % 12 + 1
    val label: String get() = when (past) { 0 -> "$number o'clock"; 1 -> "quarter past $number"; 2 -> "half past $number"; else -> "quarter to $next" }
    /** The hardest level that this time needs. */
    val level: Int get() = when (past) { 0 -> 1; 2 -> 2; else -> 3 }
    /** In degrees from the top. The short hand moves on slowly, so at half past it is half way to the next number. */
    val shortHand: Float get() = quarters % 48 * 7.5f
    val longHand: Float get() = past * 90f
    fun plus(n: Int) = ClockTime((quarters + n) % 48)
    /** For a screen reader: where the hands are, not the time. */
    val spoken: String get() {
        val short = when (past) { 0 -> "to $number"; 1 -> "just after $number"; 2 -> "between $number and $next"; else -> "just before $next" }
        return "The short hand points $short. The long hand points to ${listOf(12, 3, 6, 9)[past]}."
    }
}

/** [given] is the coin the child has paid with, when the task is to give change. */
data class Price(val thing: Thing, val rupees: Int, val given: Int = 0, val fewest: Boolean = false) {
    /** What the coins must come to. */
    val total: Int get() = if (given > 0) given - rupees else rupees
    val ask: String get() = "The ${thing.word} costs $rupees rupees. " + when { given > 0 -> "You get $given rupees. Give the change back."; fewest -> "Pay with as few coins as you can."; else -> "Pay for it." }
}

enum class ShapeKind(val label: String, val plural: String, val sides: Int, val rule: String) {
    TRIANGLE("triangle", "triangles", 3, "A triangle has 3 straight sides."),
    SQUARE("square", "squares", 4, "A square has 4 sides that are all the same length, and 4 square corners."),
    /** A square is a rectangle too, so the two are never shown together. */
    RECTANGLE("rectangle", "rectangles", 4, "A rectangle has 4 sides and 4 square corners."),
    PENTAGON("pentagon", "pentagons", 5, "A pentagon has 5 sides."),
    CIRCLE("circle", "circles", 0, "A circle is round all the way."),
}

/** One shape on the page. [form] is 0, 1 or 2: a triangle can be even, thin or lopsided and still be a triangle. */
data class TurnedShape(val kind: ShapeKind, val turn: Int, val form: Int, val size: Float) {
    /** For a screen reader: what can be counted, not the name. */
    val spoken: String get() = when (kind) {
        ShapeKind.CIRCLE -> "round shape"
        ShapeKind.SQUARE -> "shape with 4 sides, all the same length, and corners like a page"
        ShapeKind.RECTANGLE -> "shape with 4 sides, two long and two short"
        else -> "shape with ${kind.sides} sides"
    }
}

/** What to put in order. [right] lists the places in [things] or [lengths] from first to last. */
data class OrderTask(val ask: String, val things: List<Thing>, val lengths: List<Int>, /** Where each line begins, so that the end alone does not tell which is longer. */ val starts: List<Int>, val right: List<Int>)

data class ShapeTask(val target: ShapeKind, val shapes: List<TurnedShape>) {
    val ask: String get() = "Tap all the ${target.plural}. Some are turned."
    val right: Set<Int> get() = shapes.indices.filter { shapes[it].kind == target }.toSet()
}

object HandsOnTasks {
    /** Every line is drawn on a page this many blocks wide. */
    const val WIDE = 10
    const val PARTS = 3

    fun steps(h: HandsOn): List<StepKind> = when {
        h.blocks != null -> listOf(StepKind.LAY, StepKind.DIFFER)
        h.orders.isNotEmpty() -> listOf(StepKind.ORDER)
        h.later -> listOf(StepKind.LATER)
        h.clock > 0 -> listOf(StepKind.CLOCK, StepKind.SET_CLOCK)
        h.prices != null -> listOf(StepKind.PAY)
        h.shapes != null -> listOf(h.shapes.step)
        else -> listOf(StepKind.TURNED)
    }

    /** Two different lengths, so the second one cannot be answered from the first. */
    fun lengths(blocks: IntRange, rnd: Random): List<Int> = blocks.shuffled(rnd).take(PARTS)

    /** Two lines measured with the same blocks. How many blocks longer is one of them? */
    fun differ(blocks: IntRange, rnd: Random): Question {
        val short = (blocks.first..blocks.last - 1).random(rnd); val long = (short + 1..blocks.last).random(rnd)
        val answer = long - short; val top = rnd.nextBoolean()
        val wrong = listOf(long, short, answer + 1, answer - 1, answer + 2).filter { it > 0 && it != answer }.distinct().shuffled(rnd).take(2)
        val options = (wrong + answer).shuffled(rnd).map { "$it" }
        val fact = "$long blocks is $answer more than $short."
        return Question(StepKind.DIFFER, "How many blocks longer is the long line?", "", options, options.indexOf("$answer"),
            hint = "Count only the blocks that stick out past the short line.", explanation = "$fact Count only the blocks that stick out.", praise = "Yes! $fact",
            bars = if (top) listOf(long, short) else listOf(short, long))
    }

    fun orders(h: HandsOn, rnd: Random): List<OrderTask> = h.orders.shuffled(rnd).take(PARTS).map { o ->
        if (o.things.isEmpty()) {
            val lengths = (2..7).shuffled(rnd).take(4)
            val up = "shortest to the longest" in o.ask
            OrderTask(o.ask, emptyList(), lengths, lengths.map { rnd.nextInt(WIDE - it + 1) }, lengths.indices.sortedBy { if (up) lengths[it] else -lengths[it] })
        } else {
            // Never already in order.
            val places = generateSequence { o.things.indices.shuffled(rnd) }.first { it != o.things.indices.toList() }
            OrderTask(o.ask, places.map { o.things[it] }, emptyList(), emptyList(), o.things.indices.map { places.indexOf(it) })
        }
    }

    private fun times(clock: Int, rnd: Random): List<ClockTime> {
        val all = (1 until 48).map(::ClockTime).filter { it.level <= clock }.shuffled(rnd)
        // One of the newest kind for certain, then the easier ones, so that the child has to look each time.
        val sure = (clock downTo 1).map { k -> all.first { it.level == k } }.take(PARTS)
        return (sure + (all - sure.toSet()).take(PARTS - sure.size)).shuffled(rnd)
    }

    /** What time it is later. The wrong answers are the same clock moved on by too much or too little. */
    fun later(clock: Int, rnd: Random): List<Question> = times(clock, rnd).zip(LATER.shuffled(rnd)) { t, (n, word) ->
        val options = LATER.map { t.plus(it.first).label }.shuffled(rnd); val end = t.plus(n)
        val ask = "It is ${t.label}. What time is it $word later?"
        Question(StepKind.LATER, ask, "", options, options.indexOf(end.label), hint = "", clock = t,
            explanation = "Move the hands on in your head by $word.", praise = "$word after ${t.label} it is ${end.label}.".replaceFirstChar { it.uppercase() }, speak = "$ask ${options.joinToString(", ")}?")
    }

    private val LATER = listOf(2 to "half an hour", 4 to "one hour", 8 to "two hours")

    /** The fewest coins that make [n] rupees. With these four coins, taking the biggest each time is always best. */
    fun fewest(n: Int): List<Int> = buildList { var left = n; while (left > 0) COINS.last { it <= left }.let { add(it); left -= it } }

    fun readClock(clock: Int, rnd: Random): List<Question> = times(clock, rnd).map { t ->
        val near = when (clock) { 1 -> listOf(4, 44, 12); 2 -> listOf(4, 44, 2, 46); else -> listOf(4, 1, 47, 2) }.map(t::plus)
        val options = (near.shuffled(rnd).take(2) + t).shuffled(rnd).map { it.label }
        Question(StepKind.CLOCK, "What time is it?", "", options, options.indexOf(t.label), hint = "", clock = t,
            explanation = t.spoken + " It is ${t.label}.", praise = "${t.spoken} It is ${t.label}.", speak = "What time is it? ${options.joinToString(", ")}?")
    }

    fun setClock(clock: Int, rnd: Random): List<ClockTime> = times(clock, rnd)

    val COINS = listOf(1, 2, 5, 10)
    private val GOODS = listOf(Thing("banana", "🍌"), Thing("pencil", "✏️"), Thing("biscuit", "🍪"), Thing("balloon", "🎈"), Thing("sweet", "🍬"))

    fun pay(h: HandsOn, rnd: Random): List<Price> = h.prices!!.shuffled(rnd).take(PARTS).zip(GOODS.shuffled(rnd)) { p, g ->
        when (h.money) { Money.PAY -> Price(g, p); Money.FEWEST -> Price(g, p, fewest = true); Money.CHANGE -> Price(g, p, given = if (p < 10) 10 else 20) }
    }

    fun shapes(rnd: Random): List<ShapeTask> = listOf(ShapeKind.TRIANGLE, ShapeKind.SQUARE, ShapeKind.RECTANGLE).shuffled(rnd).map { target ->
        val unlike = ShapeKind.values().filter { it != target && !(target == ShapeKind.RECTANGLE && it == ShapeKind.SQUARE) }
        val n = 2 + rnd.nextInt(2)
        // One stands straight, because that is the one a child knows. The others are turned.
        val same = List(n) { TurnedShape(target, if (it == 0) 0 else listOf(20, 35, 50, 160, 200, 320).random(rnd), it % 3, 0.75f + 0.25f * rnd.nextFloat()) }
        val rest = List(6 - n) { TurnedShape(unlike[it % unlike.size], listOf(0, 25, 70, 110).random(rnd), rnd.nextInt(3), 0.75f + 0.25f * rnd.nextFloat()) }
        ShapeTask(target, (same + rest).shuffled(rnd))
    }

    fun problems(id: String, h: HandsOn): List<String> = buildList {
        if (listOf(h.blocks != null, h.orders.isNotEmpty(), h.turned, h.clock > 0, h.prices != null, h.shapes != null).count { it } != 1) add("$id: needs one thing to do")
        if (!h.teach.endsWith(".") || h.hint.last() !in ".?") add("$id: needs something to teach and a hint")
        h.blocks?.let { if (it.first < 1 || it.last > WIDE || it.count() < PARTS) add("$id: does not fit on the page") }
        if (h.clock !in 0..3 || h.later && h.clock == 0 || h.prices?.let { it.first < 2 || it.count() < PARTS || h.money == Money.CHANGE && it.last > 19 } == true) add("$id: needs other times or prices")
        if (h.orders.isNotEmpty() && h.orders.size < PARTS) add("$id: needs $PARTS things to put in order")
        for (o in h.orders) if (o.ask.isBlank() || o.things.isNotEmpty() && (o.things.size < 3 || o.things.map { it.word }.toSet().size != o.things.size || o.things.map { it.emoji }.toSet().size != o.things.size)) add("$id: \"${o.ask}\" needs three different things")
    }
}
