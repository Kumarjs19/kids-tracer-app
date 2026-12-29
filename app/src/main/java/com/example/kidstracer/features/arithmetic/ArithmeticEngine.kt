package com.example.kidstracer.features.arithmetic

import kotlin.random.Random

enum class Op(val symbol: String, val label: String) {
    ADD("+", "Add"), SUB("−", "Subtract"), MUL("×", "Multiply"), DIV("÷", "Divide"),
}

/** Difficulty by number size. Every answer is a whole, non-negative number. */
enum class Level(val label: String) {
    L1("Up to 10"), L2("Up to 20"), L3("Up to 100");
}

data class Question(val a: Int, val op: Op, val b: Int) {
    val answer: Int
        get() = when (op) {
            Op.ADD -> a + b
            Op.SUB -> a - b
            Op.MUL -> a * b
            Op.DIV -> a / b
        }
    val text: String get() = "$a ${op.symbol} $b"
}

/**
 * Makes questions that always have a whole, non-negative answer, and never the same
 * question twice in a row. All arithmetic is plain integer maths done here, never by an AI.
 */
class QuestionGenerator(private val rng: Random = Random.Default) {

    fun next(ops: Set<Op>, level: Level, previous: Question? = null): Question {
        require(ops.isNotEmpty()) { "choose at least one operation" }
        val list = ops.toList()
        repeat(20) {
            val q = make(list[rng.nextInt(list.size)], level)
            if (q != previous) return q
        }
        return make(list.first(), level)
    }

    private fun make(op: Op, level: Level): Question {
        val max = when (level) { Level.L1 -> 10; Level.L2 -> 20; Level.L3 -> 100 }
        return when (op) {
            Op.ADD -> {
                val a = rng.nextInt(0, max + 1)
                Question(a, op, rng.nextInt(0, max - a + 1))
            }
            Op.SUB -> {
                val a = rng.nextInt(0, max + 1)
                Question(a, op, rng.nextInt(0, a + 1))
            }
            Op.MUL -> {
                val (fa, fb) = factors(level)
                Question(fa, op, fb)
            }
            Op.DIV -> {
                val (d, q) = factors(level)
                Question(d * q, op, d) // dividend = divisor * quotient, so it always divides exactly
            }
        }
    }

    /** Times-table ranges: L1 tables 1-3, L2 tables 2-5, L3 tables 2-10. */
    private fun factors(level: Level): Pair<Int, Int> = when (level) {
        Level.L1 -> rng.nextInt(1, 4) to rng.nextInt(1, 6)
        Level.L2 -> rng.nextInt(2, 6) to rng.nextInt(1, 11)
        Level.L3 -> rng.nextInt(2, 11) to rng.nextInt(2, 11)
    }
}

/** Result for one operation across a session. */
data class OpScore(val op: Op, val correct: Int, val total: Int)

data class QuizConfig(
    val ops: Set<Op> = setOf(Op.ADD, Op.SUB),
    val level: Level = Level.L1,
    val questions: Int = 10,
)

enum class Verdict { CORRECT, TRY_AGAIN, REVEALED }

/**
 * One quiz run. A child gets two tries per question; right on the first or second try
 * counts as correct only on the first (so practice shows what needs work). Pure logic.
 */
class QuizSession(val config: QuizConfig, private val gen: QuestionGenerator = QuestionGenerator()) {
    var index = 0
        private set
    var current: Question = gen.next(config.ops, config.level)
        private set
    private var tries = 0
    private val correctBy = Op.values().associateWith { 0 }.toMutableMap()
    private val totalBy = Op.values().associateWith { 0 }.toMutableMap()

    val finished: Boolean get() = index >= config.questions
    val correctCount: Int get() = correctBy.values.sum()

    fun submit(answer: Int?): Verdict {
        check(!finished) { "quiz is finished" }
        if (answer == current.answer) {
            val op = current.op
            if (tries == 0) correctBy[op] = correctBy.getValue(op) + 1
            advance()
            return Verdict.CORRECT
        }
        tries++
        if (tries >= MAX_TRIES) {
            advance()
            return Verdict.REVEALED
        }
        return Verdict.TRY_AGAIN
    }

    /** Give up on this question (counts as wrong). */
    fun skip(): Verdict {
        check(!finished) { "quiz is finished" }
        advance()
        return Verdict.REVEALED
    }

    private fun advance() {
        totalBy[current.op] = totalBy.getValue(current.op) + 1
        index++
        tries = 0
        if (!finished) current = gen.next(config.ops, config.level, current)
    }

    /** Where the quiz stands, as numbers, so that it goes on when the phone closes the app in the middle. */
    fun save(): IntArray = intArrayOf(config.ops.sumOf { 1 shl it.ordinal }, config.level.ordinal, config.questions, index, tries, current.a, current.op.ordinal, current.b) +
        Op.values().map { correctBy.getValue(it) } + Op.values().map { totalBy.getValue(it) }

    fun scores(): List<OpScore> =
        Op.values().filter { totalBy.getValue(it) > 0 }.map { OpScore(it, correctBy.getValue(it), totalBy.getValue(it)) }

    /** 1-3 stars from the share answered right first time. */
    fun stars(): Int {
        val total = config.questions
        val pct = if (total == 0) 0f else correctCount.toFloat() / total
        return when { pct >= 0.9f -> 3; pct >= 0.6f -> 2; else -> 1 }
    }

    companion object {
        const val MAX_TRIES = 2

        /** Null when [n] is not a quiz that can go on. */
        fun of(n: IntArray?): QuizSession? = runCatching {
            val ops = Op.values(); if (n == null || n.size != 8 + 2 * ops.size) return null
            QuizSession(QuizConfig(ops.filter { n[0] and (1 shl it.ordinal) != 0 }.toSet(), Level.values()[n[1]], n[2])).apply {
                index = n[3]; tries = n[4]; current = Question(n[5], ops[n[6]], n[7])
                ops.forEach { correctBy[it] = n[8 + it.ordinal]; totalBy[it] = n[8 + ops.size + it.ordinal] }
            }.takeUnless { it.finished || it.index < 0 || it.tries < 0 }
        }.getOrNull()
    }
}

/** What the speaker says. Numbers above 20 are spoken as digits so the voice reads them itself. */
object SpokenQuestion {
    private val en = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten")
    private val kn = listOf(
        "ಸೊನ್ನೆ", "ಒಂದು", "ಎರಡು", "ಮೂರು", "ನಾಲ್ಕು", "ಐದು", "ಆರು", "ಏಳು", "ಎಂಟು", "ಒಂಬತ್ತು", "ಹತ್ತು",
        "ಹನ್ನೊಂದು", "ಹನ್ನೆರಡು", "ಹದಿಮೂರು", "ಹದಿನಾಲ್ಕು", "ಹದಿನೈದು", "ಹದಿನಾರು", "ಹದಿನೇಳು", "ಹದಿನೆಂಟು", "ಹತ್ತೊಂಬತ್ತು", "ಇಪ್ಪತ್ತು",
    )

    private fun enNum(n: Int) = if (n in en.indices) en[n] else n.toString()
    private fun knNum(n: Int) = if (n in kn.indices) kn[n] else n.toString()

    fun english(q: Question): String {
        val a = enNum(q.a)
        val b = enNum(q.b)
        return when (q.op) {
            Op.ADD -> "What is $a plus $b?"
            Op.SUB -> "What is $a minus $b?"
            Op.MUL -> "What is $a times $b?"
            Op.DIV -> "What is $a divided by $b?"
        }
    }

    /** Uses the words children hear at school (ಪ್ಲಸ್, ಮೈನಸ್, ಇಂಟು, ಡಿವೈಡೆಡ್ ಬೈ). Needs native-speaker review. */
    fun kannada(q: Question): String {
        val a = knNum(q.a)
        val b = knNum(q.b)
        return when (q.op) {
            Op.ADD -> "$a ಮತ್ತು $b ಕೂಡಿದರೆ ಎಷ್ಟು?"
            Op.SUB -> "$a ಮೈನಸ್ $b ಎಷ್ಟು?"
            Op.MUL -> "$a ಇಂಟು $b ಎಷ್ಟು?"
            Op.DIV -> "$a ಡಿವೈಡೆಡ್ ಬೈ $b ಎಷ್ಟು?"
        }
    }

    fun reveal(q: Question, kannada: Boolean): String =
        if (kannada) "ಉತ್ತರ ${knNum(q.answer)}" else "The answer is ${enNum(q.answer)}"
}
