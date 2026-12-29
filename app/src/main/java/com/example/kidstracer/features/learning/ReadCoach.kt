package com.example.kidstracer.features.learning

/**
 * Listens along while a child reads a line aloud, and says which words the phone made out. A phone often mishears children, so a word
 * that was not made out is never called wrong, and nothing of it is kept.
 */
object ReadCoach {
    /** [caught] has one entry for each word of the line, in order. */
    data class Heard(val caught: List<Boolean>) {
        val all: Boolean get() = caught.all { it }
        /** Together with an [earlier] try: a word that was read once stays read, also when the phone stopped listening too soon. */
        fun with(earlier: Heard?): Heard = if (earlier == null) this else Heard(caught.mapIndexed { i, ok -> ok || earlier.caught[i] })
        /** Places of the words to look at again. */
        val again: List<Int> get() = caught.indices.filter { !caught[it] }
    }

    /** Phones leave these out all the time, so they count as read when the words around them were heard. */
    private val little = setOf("a", "an", "the", "is", "it", "in", "on", "and", "i")

    /** What was made out of [line], from the one try in [heard] that fits best. Null when none of it sounds like the line. */
    fun listen(line: String, heard: List<String>): Heard? {
        val want = ReadAlong.words(line).indices.map { ReadAlong.word(line, it) }
        val best = heard.map { inOrder(want, said(it)) }.maxByOrNull { l -> l.count { it } } ?: return null
        val big = want.indices.filter { want[it] !in little }
        val got = big.count { best[it] }
        if (if (big.isEmpty()) best.none { it } else got == 0) return null
        return Heard(best.mapIndexed { i, ok -> ok || want[i] in little && got * 2 >= big.size })
    }

    /** What the owl says after a try. */
    fun reply(line: String, h: Heard?, tries: Int): String = when {
        h == null -> "I could not follow that. Read the line once more, close to the phone."
        h.all -> if (tries == 1) "I heard every word!" else "Now I heard every word!"
        else -> h.again.map { ReadAlong.word(line, it) }.distinct().let { l ->
            "I did not catch ${l.joinToString(" and ") { "“$it”" }}. Tap ${if (l.size == 1) "it" else "them"} to hear ${if (l.size == 1) "it" else "them"}, then read the line again."
        }
    }

    /** What to do when no words came, by the number that Android gives. The names of the buttons are those of this page. */
    fun silent(error: Int?): String = VoiceAnswers.note(VoiceAnswers.Result.NotSure, emptyList(), error, practice = true)
        .replace("“Speak now”, then speak", "“Read now”, then read").replace("make out the word. Say it", "make out the words. Read the line").replace("with Next.", "with “Next line”.").replace("say it again", "read the line again")

    private fun said(alt: String): List<String> = VoiceAnswers.words(alt.lowercase().replace("cannot", "can not").replace(Regex("can['’]t"), "can not"))

    private fun same(want: String, said: String): Boolean =
        want == said || VoiceAnswers.plain(want) == VoiceAnswers.plain(said) || want.length >= 5 && VoiceAnswers.apart(want, said) <= 1

    /** The longest way to find [want] in [said] without changing the order. A word said twice or a word too many does no harm. */
    private fun inOrder(want: List<String>, said: List<String>): List<Boolean> {
        val n = Array(want.size + 1) { IntArray(said.size + 1) }
        for (i in want.indices.reversed()) for (j in said.indices.reversed()) n[i][j] = if (same(want[i], said[j])) n[i + 1][j + 1] + 1 else maxOf(n[i + 1][j], n[i][j + 1])
        val ok = BooleanArray(want.size); var i = 0; var j = 0
        while (i < want.size && j < said.size) when {
            same(want[i], said[j]) -> { ok[i] = true; i++; j++ }
            n[i + 1][j] >= n[i][j + 1] -> i++
            else -> j++
        }
        return ok.toList()
    }
}
