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
    /** Reading and setting a clock: 1 for whole hours, 2 with half hours. 0 when it is not about time. */
    val clock: Int = 0,
    /** Prices in rupees to pay with coins. */
    val prices: IntRange? = null,
)

/** A time on a clock face, counted in half hours from 12 o'clock. */
data class ClockTime(val halves: Int) {
    val hour: Int get() = (halves / 2 % 12).let { if (it == 0) 12 else it }
    val isHalf: Boolean get() = halves % 2 == 1
    val label: String get() = if (isHalf) "half past $hour" else "$hour o'clock"
    /** In degrees from the top. At half past, the short hand is half way to the next number. */
    val shortHand: Float get() = halves % 24 * 15f
    val longHand: Float get() = if (isHalf) 180f else 0f
    fun plus(n: Int) = ClockTime((halves + n) % 24)
    /** For a screen reader: where the hands are, not the time. */
    val spoken: String get() = "The short hand points ${if (isHalf) "between $hour and ${hour % 12 + 1}" else "to $hour"}. The long hand points to ${if (isHalf) 6 else 12}."
}

data class Price(val thing: Thing, val rupees: Int) {
    val ask: String get() = "The ${thing.word} costs $rupees rupees. Pay for it."
}

enum class ShapeKind(val label: String, val plural: String, val sides: Int, val rule: String) {
    TRIANGLE("triangle", "triangles", 3, "A triangle has 3 straight sides."),
    SQUARE("square", "squares", 4, "A square has 4 sides that are all the same length."),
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
        ShapeKind.SQUARE -> "shape with 4 sides, all the same length"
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
        h.clock > 0 -> listOf(StepKind.CLOCK, StepKind.SET_CLOCK)
        h.prices != null -> listOf(StepKind.PAY)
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

    private fun times(clock: Int, rnd: Random): List<ClockTime> =
        (0 until 24).map(::ClockTime).filter { it.halves != 0 && (clock == 2 || !it.isHalf) }.shuffled(rnd).let { l ->
            // With half hours there is always one of each kind.
            if (clock == 1) l.take(PARTS) else listOf(l.first { it.isHalf }, l.first { !it.isHalf }).let { it + (l - it.toSet()).first() }.shuffled(rnd)
        }

    fun readClock(clock: Int, rnd: Random): List<Question> = times(clock, rnd).map { t ->
        val near = listOf(t.plus(2), t.plus(22)) + if (clock == 2) listOf(t.plus(1), t.plus(23)) else listOf(t.plus(6))
        val options = (near.shuffled(rnd).take(2) + t).shuffled(rnd).map { it.label }
        Question(StepKind.CLOCK, "What time is it?", "", options, options.indexOf(t.label), hint = "", clock = t,
            explanation = t.spoken + " It is ${t.label}.", praise = "${t.spoken} It is ${t.label}.", speak = "What time is it? ${options.joinToString(", ")}?")
    }

    fun setClock(clock: Int, rnd: Random): List<ClockTime> = times(clock, rnd)

    val COINS = listOf(1, 2, 5, 10)
    private val GOODS = listOf(Thing("banana", "🍌"), Thing("pencil", "✏️"), Thing("biscuit", "🍪"), Thing("balloon", "🎈"), Thing("sweet", "🍬"))

    fun pay(prices: IntRange, rnd: Random): List<Price> = prices.shuffled(rnd).take(PARTS).zip(GOODS.shuffled(rnd)) { p, g -> Price(g, p) }

    fun shapes(rnd: Random): List<ShapeTask> = listOf(ShapeKind.TRIANGLE, ShapeKind.SQUARE, ShapeKind.RECTANGLE).shuffled(rnd).map { target ->
        val unlike = ShapeKind.values().filter { it != target && !(target == ShapeKind.RECTANGLE && it == ShapeKind.SQUARE) }
        val n = 2 + rnd.nextInt(2)
        // One stands straight, because that is the one a child knows. The others are turned.
        val same = List(n) { TurnedShape(target, if (it == 0) 0 else listOf(20, 35, 50, 160, 200, 320).random(rnd), it % 3, 0.75f + 0.25f * rnd.nextFloat()) }
        val rest = List(6 - n) { TurnedShape(unlike[it % unlike.size], listOf(0, 25, 70, 110).random(rnd), rnd.nextInt(3), 0.75f + 0.25f * rnd.nextFloat()) }
        ShapeTask(target, (same + rest).shuffled(rnd))
    }

    fun problems(id: String, h: HandsOn): List<String> = buildList {
        if (listOf(h.blocks != null, h.orders.isNotEmpty(), h.turned, h.clock > 0, h.prices != null).count { it } != 1) add("$id: needs one thing to do")
        if (!h.teach.endsWith(".") || h.hint.last() !in ".?") add("$id: needs something to teach and a hint")
        h.blocks?.let { if (it.first < 1 || it.last > WIDE || it.count() < PARTS) add("$id: does not fit on the page") }
        if (h.clock !in 0..2 || h.prices?.let { it.first < 2 || it.count() < PARTS } == true) add("$id: needs other times or prices")
        if (h.orders.isNotEmpty() && h.orders.size < PARTS) add("$id: needs $PARTS things to put in order")
        for (o in h.orders) if (o.ask.isBlank() || o.things.isNotEmpty() && (o.things.size < 3 || o.things.map { it.word }.toSet().size != o.things.size || o.things.map { it.emoji }.toSet().size != o.things.size)) add("$id: \"${o.ask}\" needs three different things")
    }
}
