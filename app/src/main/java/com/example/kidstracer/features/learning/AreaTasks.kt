package com.example.kidstracer.features.learning

import kotlin.random.Random

/** A shape on squared paper: its whole squares and its half squares, each as a column and a row. */
data class Patch(val cells: List<Pair<Int, Int>>, val halves: List<Pair<Int, Int>> = emptyList()) {
    val cols: Int get() = (cells + halves).maxOf { it.first } + 1
    val rows: Int get() = (cells + halves).maxOf { it.second } + 1
    /** Two halves make one square. */
    val area: Int get() = cells.size + halves.size / 2
    /** How many sides of its whole squares lie on the outside. */
    val edge: Int get() = cells.toSet().let { all -> all.sumOf { (x, y) -> listOf(x + 1 to y, x - 1 to y, x to y + 1, x to y - 1).count { it !in all } } }

    companion object {
        /** Drawn with letters: # is a square, / is half of one. */
        fun of(vararg lines: String) = Patch(at(lines, '#'), at(lines, '/'))
        fun box(cols: Int, rows: Int) = Patch((0 until rows).flatMap { y -> (0 until cols).map { it to y } })
        private fun at(lines: Array<out String>, c: Char) = lines.flatMapIndexed { y, l -> l.indices.filter { l[it] == c }.map { it to y } }
    }
}

/** What area is: how much a shape covers, and not how long it is or how far it is round the edge. */
object AreaTasks {
    private val COVERED = listOf(
        Patch.of("##", "#."), Patch.of("###", "#.."), Patch.of("##.", ".##"), Patch.of(".#.", "###", ".#."), Patch.of("###", "#.#"), Patch.of("#..", "##.", "###"),
        Patch.of("###", "#.#", "###"), Patch.of("####", "#..#"), Patch.of("##", "##", "##", "#."), Patch.of("####", "####", "#..."), Patch.of("#...", "####", "...#"),
    )
    /** A longer shape beside a short, thick one. The long one covers less, more, or just as much. */
    private val LESS = listOf(Patch.box(5, 1) to Patch.box(3, 2), Patch.box(4, 1) to Patch.of("###", "##."), Patch.of("####", "...#") to Patch.box(3, 3))
    private val MORE = listOf(Patch.box(5, 1) to Patch.box(2, 2), Patch.of("####", "#..#") to Patch.of("###", "##."), Patch.of("#####", "#....") to Patch.of("##", "##", "#."))
    private val SAME = listOf(Patch.box(4, 1) to Patch.box(2, 2), Patch.of("####", "#..#") to Patch.box(3, 2), Patch.of("####", "#...") to Patch.of("##", "##", "#."))
    private val HALVED = listOf(
        Patch.of("##", "//"), Patch.of("###", "/./"), Patch.of("/#/", "##."), Patch.of("/#/", "/#/"), Patch.of("/##/", "####"), Patch.of("###", "###", "/./"), Patch.of("/#/", "###", "/#/"),
    )
    /** Never one where the edge and the inside have the same number. */
    private val BOXES = listOf(3 to 1, 4 to 1, 3 to 2, 4 to 2, 5 to 2, 3 to 3, 4 to 3)

    private fun choose(ask: String, options: List<String>, right: String, explain: String, praise: String, figure: Figure) =
        Question(StepKind.GEOMETRY, ask, "", options, options.indexOf(right), hint = "", explanation = explain, praise = praise, figure = figure)

    private fun squares(n: Int) = if (n == 1) "1 square" else "$n squares"

    fun ask(task: ShapeGoal, rnd: Random): List<Question> = when (task) {
        ShapeGoal.COVER -> COVERED.shuffled(rnd).distinctBy { it.area }.take(HandsOnTasks.PARTS).map { p ->
            val n = p.area; val least = n - rnd.nextInt(3)
            choose("How many squares cover this shape?", List(3) { least + it }.map { "$it" }, "$n", "Touch every square once and count again.", "The area is ${squares(n)}.", example(p, "A shape made of squares, ${p.rows} rows high"))
        }
        ShapeGoal.COVER_MORE -> listOf(LESS.random(rnd), MORE.random(rnd), SAME.random(rnd)).shuffled(rnd).map { (long, thick) ->
            val pair = listOf(long, thick).shuffled(rnd); val (a, b) = pair.map { it.area }
            choose("Which shape covers more?", listOf("The blue shape", "The orange shape", "They are the same"), if (a > b) "The blue shape" else if (a < b) "The orange shape" else "They are the same",
                "Do not look at how long they are. Count the squares.", if (a == b) "Both have an area of ${squares(a)}." else "Blue covers ${squares(a)} and orange covers ${squares(b)}.", Figure(patches = pair, spoken = "A blue shape and an orange shape made of squares"))
        }
        ShapeGoal.HALVES -> HALVED.shuffled(rnd).distinctBy { it.area }.take(HandsOnTasks.PARTS).map { p ->
            // Every half counted as a whole square is the usual mistake, and so is leaving the halves out.
            val all = p.cells.size + p.halves.size
            choose("What is the area? Two halves make one square.", listOf(p.cells.size, p.area, all).shuffled(rnd).map { "$it" }, "${p.area}", "Two halves together are only one square.",
                "${squares(p.cells.size)} and ${p.halves.size} halves make ${squares(p.area)}.", example(p, "A shape made of whole squares and half squares"))
        }
        else -> BOXES.shuffled(rnd).take(HandsOnTasks.PARTS).map { (c, r) ->
            val p = Patch.box(c, r)
            choose("The ant walks once round the edge. How many square sides does it pass?", listOf(c * r, p.edge, c + r).shuffled(rnd).map { "$it" }, "${p.edge}", "Count the sides on the outside, and not the squares inside.",
                "$c and $r and $c and $r make ${p.edge}.", example(p, "A rectangle with $r ${if (r == 1) "row" else "rows"} and $c squares in each row").copy(edge = true))
        }
    }

    private fun example(p: Patch, spoken: String) = Figure(patches = listOf(p), spoken = spoken)

    fun example(task: ShapeGoal): Figure = when (task) {
        ShapeGoal.COVER -> example(Patch.of("###", "##."), "A shape made of 5 squares")
        ShapeGoal.COVER_MORE -> Figure(patches = listOf(Patch.box(4, 1), Patch.box(2, 2)), spoken = "A long blue shape and a square orange shape, both made of 4 squares")
        ShapeGoal.HALVES -> example(Patch.of("##", "//"), "2 whole squares and 2 halves")
        else -> example(Patch.box(3, 2), "A rectangle with 2 rows of 3 squares and a thick edge").copy(edge = true)
    }
}
