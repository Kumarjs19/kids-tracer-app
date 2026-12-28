package com.example.kidstracer.features.learning

/** The picked answer next to the right one, with what is different marked, so a child can see why without reading a sentence. */
data class SideBySide(val picked: Line, val answer: Line) {
    /** [parts] in order; true marks what the other line does not have. */
    data class Line(val label: String, val parts: List<Pair<String, Boolean>>) {
        val text: String get() = parts.joinToString("") { it.first }
        val differs: String get() = parts.filter { it.second }.joinToString("") { it.first }.trim()
    }

    companion object {
        private val written = setOf(StepKind.READ, StepKind.HEAR, StepKind.BLEND)

        /** Null when the two are not numbers up to 20, letters or whole words, because there is nothing honest to line up. */
        fun of(q: Question, picked: Int): SideBySide? {
            if (picked == q.answerIndex) return null
            val a = q.options.getOrNull(picked) ?: return null
            val b = q.options.getOrNull(q.answerIndex) ?: return null
            val m = a.toIntOrNull(); val n = b.toIntOrNull()
            if (m != null && n != null) return if (m in 0..20 && n in 0..20) SideBySide(dots(m, n), dots(n, m)) else null
            fun letter(s: String) = s.length == 1 && s[0].isLetter()
            if (letter(a) && letter(b)) return SideBySide(Line(a, listOf(a to true)), Line(b, listOf(b to true)))
            if (q.kind !in written) return null
            val x = q.said.getOrNull(picked) ?: a; val y = q.said.getOrNull(q.answerIndex) ?: b
            return if (word(x) && word(y)) SideBySide(letters(x, y), letters(y, x)) else null
        }

        private fun word(s: String) = s.isNotEmpty() && s.all { it.isLetter() }
        private fun letters(s: String, other: String) = Line(s, s.mapIndexed { i, c -> c.toString() to (c != other.getOrNull(i)) })

        /** Ten in a row, a gap after five, as in a ten frame. The extra ones of the bigger number are marked. */
        private fun dots(n: Int, other: Int) = Line("$n", (0 until n).map { i ->
            "●" + (if (i == n - 1) "" else if (i % 10 == 9) "\n" else if (i % 5 == 4) " " else "") to (i >= other)
        })
    }
}
