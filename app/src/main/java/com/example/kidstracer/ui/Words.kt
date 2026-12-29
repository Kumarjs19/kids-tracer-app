package com.example.kidstracer.ui

/** "1 day", "2 days". */
fun counted(n: Int, one: String, many: String = one + "s"): String = "$n ${if (n == 1) one else many}"

private val SUM = Regex("(?<=\\d) ([-+−×÷=<>]) (?=\\d)")

/** In a longer text, a sum such as "2 + 3 = 5" never breaks at the end of a line: its spaces hold it together. */
fun sumsWhole(text: String): String = if (text.length < 40 || text.none { it in "+−×÷=<>" }) text else SUM.replace(text, "\u00A0$1\u00A0")

private val SIGNS = mapOf("+" to "plus", "-" to "minus", "−" to "minus", "×" to "times", "÷" to "divided by", "=" to "equals", "<" to "is less than", ">" to "is more than")

/** The same text for a voice. Many voices leave out the signs of a sum such as "8 − 3 = 5". */
fun sumsSaid(text: String): String = SUM.replace(text) { " ${SIGNS.getValue(it.groupValues[1])} " }
