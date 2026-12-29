package com.example.kidstracer.features.learning

import kotlin.random.Random

/** One page of a calendar. [first] is the place of day 1 in a week that starts with Sunday, [mark] the day with a ring around it. */
data class MonthPage(val month: String, val days: Int, val first: Int, val mark: Int = 0) {
    fun day(date: Int): String = CalendarTasks.DAYS[(first + date - 1) % 7]
    val rows: Int get() = (first + days + 6) / 7
}

/** Where a ball is, seen from a box. */
enum class BallSpot(val words: String) { IN("in"), ON("on"), UNDER("under"), BEHIND("behind"), FRONT("in front of"), NEXT("next to"), BETWEEN("between") }

/** Days, months and calendar pages, and the little words that say where something is. */
object CalendarTasks {
    private const val PARTS = HandsOnTasks.PARTS
    val DAYS = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    /** In a year that is not a leap year. */
    val LENGTHS = listOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)

    private fun <T> List<T>.around(n: Int): T = this[(n % size + size) % size]

    private fun choose(kind: StepKind, ask: String, right: String, wrong: List<String>, explain: String, praise: String, rnd: Random, figure: Figure? = null): Question {
        val options = (wrong.filter { it != right }.distinct().take(2) + right).shuffled(rnd)
        return Question(kind, ask, "", options, options.indexOf(right), hint = "", explanation = explain, praise = praise, figure = figure)
    }

    fun ask(task: ShapeGoal, rnd: Random): List<Question> = when (task) {
        ShapeGoal.DAYS -> listOf(1, -1, 0).zip(DAYS.indices.shuffled(rnd)) { way, n -> next(DAYS, "day", way, n, rnd) }
        ShapeGoal.MONTHS -> {
            val at = MONTHS.indices.shuffled(rnd)
            listOf(next(MONTHS, "month", 1, at[0], rnd), next(MONTHS, "month", -1, at[1], rnd), at[2].let { n ->
                val long = LENGTHS[n]
                choose(StepKind.CALENDAR, if (n == 1) "How many days does February have in most years?" else "How many days does ${MONTHS[n]} have?", "$long", listOf(if (long == 31) "30" else "31", if (long == 28) "30" else "28"),
                    if (n == 1) "It is the shortest month of all." else "April, June, September and November have 30. February is the shortest month. All the others have 31.",
                    if (n == 1) "In most years February has 28 days. Every fourth year it has 29. That is a leap year." else "${MONTHS[n]} has $long days.", rnd)
            })
        }
        ShapeGoal.TOMORROW -> listOf(1 to "tomorrow", -1 to "yesterday", 2 to "the day after tomorrow").zip(DAYS.indices.shuffled(rnd)) { (by, word), today ->
            val right = DAYS.around(today + by)
            choose(StepKind.CALENDAR, if (by < 0) "Today is ${DAYS[today]}. Which day was yesterday?" else "Today is ${DAYS[today]}. Which day is $word?", right, listOf(DAYS.around(today - (if (by == 2) -1 else by)), DAYS.around(today + 3)),
                if (by == 2) "Go one day on to tomorrow. Then go one more." else if (by == 1) "Tomorrow comes after today. Go one day on." else "Yesterday is over. Go one day back.",
                if (by < 0) "Yesterday was $right." else "${word.replaceFirstChar { it.uppercase() }} is $right.", rnd)
        }.shuffled(rnd)
        ShapeGoal.PAGE -> {
            val m = MONTHS.indices.random(rnd); val page = MonthPage(MONTHS[m], LENGTHS[m], rnd.nextInt(7)); val (a, b, c) = (2..20).shuffled(rnd)
            val day = DAYS.indexOf(page.day(a))
            listOf(
                choose(StepKind.CALENDAR, "Which day of the week is number $a?", page.day(a), listOf(DAYS.around(day + 1), DAYS.around(day - 1)).shuffled(rnd), "Find $a. Go straight up to the top.", "Number $a is a ${page.day(a)}.", rnd, figure(page.copy(mark = a))),
                choose(StepKind.CALENDAR, "Which number is one week after $b?", "${b + 7}", listOf("${b + 1}", "${b + 6}").shuffled(rnd), "One week is seven days. Look right below $b.", "$b and 7 days make ${b + 7}. It is a ${page.day(b)} again.", rnd, figure(page.copy(mark = b))),
                choose(StepKind.CALENDAR, "Which day comes after number $c?", page.day(c + 1), listOf(page.day(c), page.day(c + 6)), "Find $c, and go on to ${c + 1}. Then look at the top.", "The next day is number ${c + 1}, a ${page.day(c + 1)}.", rnd, figure(page.copy(mark = c))),
            )
        }
        else -> BallSpot.values().toList().shuffled(rnd).take(PARTS).map { s ->
            // Next to and in front of can both seem right to a child, and so can on and in: these are never offered together.
            val wrong = BallSpot.values().filter { it != s && setOf(it, s) !in CLOSE }.shuffled(rnd).take(2)
            choose(StepKind.WHERE, if (s == BallSpot.BETWEEN) "Where is the ball? It is ___ the boxes." else "Where is the ball? It is ___ the box.", s.words, wrong.map { it.words }, TELL.getValue(s), "The ball is ${s.words} the box${if (s == BallSpot.BETWEEN) "es" else ""}.", rnd, Figure(spot = s, spoken = "A red ball and a brown box"))
                .let { q -> q.copy(speak = "Where is the ball? ${q.options.dropLast(1).joinToString(", ")}, or ${q.options.last()}?") }
        }
    }

    internal val CLOSE = setOf(setOf(BallSpot.NEXT, BallSpot.FRONT), setOf(BallSpot.NEXT, BallSpot.BEHIND), setOf(BallSpot.NEXT, BallSpot.BETWEEN), setOf(BallSpot.IN, BallSpot.BEHIND), setOf(BallSpot.IN, BallSpot.FRONT))
    private val TELL = mapOf(
        BallSpot.IN to "The sides of the box are around the ball.", BallSpot.ON to "The ball touches the top of the box.", BallSpot.UNDER to "The box is above the ball.",
        BallSpot.BEHIND to "The box hides a part of the ball.", BallSpot.FRONT to "The ball hides a part of the box.", BallSpot.NEXT to "The ball is at the side of the box.", BallSpot.BETWEEN to "There is a box on each side of the ball.",
    )

    /** One step on or back in the days or months, or with 0 the one that is in the middle. */
    private fun next(all: List<String>, what: String, way: Int, n: Int, rnd: Random): Question {
        val before = all.around(n - 1); val after = all.around(n + 1)
        return when (way) {
            1 -> choose(StepKind.CALENDAR, "Which $what comes after ${all[n]}?", after, listOf(before, all.around(n + 2)), "Say them in order, and stop one after ${all[n]}.", "$after comes after ${all[n]}.", rnd)
            -1 -> choose(StepKind.CALENDAR, "Which $what comes before ${all[n]}?", before, listOf(after, all.around(n - 2)), "Say them in order, and stop just before ${all[n]}.", "$before comes before ${all[n]}.", rnd)
            else -> choose(StepKind.CALENDAR, "Which $what is between $before and $after?", all[n], listOf(all.around(n + 2), all.around(n - 2)), "Say them in order: $before, and then?", "$before, ${all[n]}, $after.", rnd)
        }
    }

    private fun figure(p: MonthPage) = Figure(page = p, spoken = "A calendar page. ${p.month} starts on a ${p.day(1)} and has ${p.days} days.")

    fun example(task: ShapeGoal): Figure = when (task) {
        ShapeGoal.MONTHS -> Figure(names = MONTHS, spoken = "The months: ${MONTHS.joinToString(", ")}")
        ShapeGoal.PAGE -> figure(MonthPage("January", 31, 5, 15))
        ShapeGoal.WHERE -> Figure(spot = BallSpot.ON, spoken = "A ball on a box")
        else -> Figure(names = DAYS, spoken = "The days: ${DAYS.joinToString(", ")}")
    }
}
