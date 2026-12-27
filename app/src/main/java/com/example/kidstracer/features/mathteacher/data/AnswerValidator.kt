package com.example.kidstracer.features.mathteacher.data

/**
 * Second line of defence: the app re-computes every answer itself and refuses to speak
 * one that disagrees with the server. Mirrors the server's rules: whole numbers, + - * /,
 * no negatives, remainders only for a top-level division.
 */
object AnswerValidator {

    data class Value(val result: Long, val remainder: Long?)

    /** True only if [a] is an ANSWER whose result and remainder match our own calculation. */
    fun check(a: MathAnswer): Boolean {
        if (a.kind != AnswerKind.ANSWER) return true
        val expr = a.expression ?: return false
        val shown = a.result ?: return false
        val v = evaluate(expr) ?: return false
        return v.result == shown.toLong() && (v.remainder ?: 0L) == (a.remainder ?: 0).toLong()
    }

    fun evaluate(expr: String): Value? = try {
        val p = Parser(expr.filter { !it.isWhitespace() })
        val v = p.parseExpr(top = true)
        if (p.atEnd()) v else null
    } catch (e: ArithmeticException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private class Parser(private val s: String) {
        private var i = 0
        fun atEnd() = i == s.length

        // expr := term (('+'|'-') term)* ; term := factor (('*'|'/') factor)* ; factor := int | '(' expr ')'
        fun parseExpr(top: Boolean): Value {
            var left = parseTerm(top)
            while (i < s.length && (s[i] == '+' || s[i] == '-')) {
                val op = s[i++]
                val right = parseTerm(false)
                requireNoRemainder(left, right)
                left = if (op == '+') Value(left.result + right.result, null) else {
                    val d = left.result - right.result
                    require(d >= 0) { "negative" }
                    Value(d, null)
                }
            }
            return left
        }

        private fun parseTerm(top: Boolean): Value {
            var left = parseFactor()
            var more = false
            while (i < s.length && (s[i] == '*' || s[i] == '/')) {
                val op = s[i++]
                val right = parseFactor()
                requireNoRemainder(left, right)
                if (op == '*') left = Value(Math.multiplyExact(left.result, right.result), null)
                else {
                    require(right.result != 0L) { "div0" }
                    val rem = left.result % right.result
                    // A remainder is only allowed when this division is the whole expression.
                    require(rem == 0L || (top && !more && atEnd())) { "remainder" }
                    left = Value(left.result / right.result, if (rem == 0L) null else rem)
                }
                more = true
            }
            return left
        }

        private fun parseFactor(): Value {
            require(i < s.length) { "eof" }
            if (s[i] == '(') {
                i++
                val v = parseExpr(top = false)
                require(i < s.length && s[i] == ')') { "paren" }
                i++
                return v
            }
            val start = i
            while (i < s.length && s[i].isDigit()) i++
            require(i > start && i - start <= 9) { "number" }
            return Value(s.substring(start, i).toLong(), null)
        }

        private fun requireNoRemainder(a: Value, b: Value) =
            require(a.remainder == null && b.remainder == null) { "remainder" }
    }
}
