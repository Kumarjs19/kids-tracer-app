package com.example.kidstracer.features.worksheet.data

import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pre-writing lines, curves, loops and the five basic shapes, built as stroke glyphs so they
 * are traced, checked and printed exactly like letters. Each pattern is stored under a private
 * character (U+E000...) that never appears in normal text; type `#circle` or `#shapes` instead.
 */
object PatternGlyphs {
    private data class Def(val name: String, val label: String, val path: String)

    private val defs: List<Def> by lazy {
        listOf(
            Def("horizontal", "Horizontal line", "M 5 40 L 95 40"),
            Def("vertical", "Vertical line", "M 50 6 L 50 64"),
            Def("slant", "Slanting line", "M 22 6 L 78 64"),
            Def("zigzag", "Zig-zag line", "M 5 54 L 20 18 L 35 54 L 50 18 L 65 54 L 80 18 L 95 54"),
            Def("wave", "Wavy line", "M 5 36 C 18 6, 33 6, 50 36 C 67 66, 82 66, 95 36"),
            Def("arch", "Arch curve", "M 10 62 C 10 6, 90 6, 90 62"),
            Def("loops", "Curly loops", loopsPath()),
            Def("circle", "Circle", "M 50 10 C 35.64 10, 24 21.64, 24 36 C 24 50.36, 35.64 62, 50 62 C 64.36 62, 76 50.36, 76 36 C 76 21.64, 64.36 10, 50 10"),
            Def("square", "Square", "M 24 10 L 76 10 L 76 62 L 24 62 L 24 10"),
            Def("rectangle", "Rectangle", "M 10 18 L 90 18 L 90 56 L 10 56 L 10 18"),
            Def("triangle", "Triangle", "M 50 8 L 80 62 L 20 62 L 50 8"),
            Def("star", "Star", starPath()),
        )
    }

    private const val BASE = 0xE000

    /** Names accepted after `#`, in the order they are stored. */
    val names: List<String> get() = defs.map { it.name }

    val groups: Map<String, List<String>> = mapOf(
        "lines" to listOf("horizontal", "vertical", "slant", "zigzag"),
        "curves" to listOf("wave", "arch", "loops"),
        "shapes" to listOf("circle", "square", "triangle", "rectangle", "star"),
    )

    fun charFor(name: String): Char? = defs.indexOfFirst { it.name == name }.takeIf { it >= 0 }?.let { (BASE + it).toChar() }

    /** `circle` -> one item; `shapes` -> five. Null when the name is unknown. */
    fun expand(name: String): List<Char>? =
        groups[name]?.map { charFor(it)!! } ?: charFor(name)?.let { listOf(it) }

    fun isPattern(ch: Char): Boolean = ch.code - BASE in defs.indices

    fun labelFor(ch: Char): String? = if (isPattern(ch)) defs[ch.code - BASE].label else null

    val glyphs: Map<Char, Glyph> by lazy {
        defs.mapIndexed { i, d -> (BASE + i).toChar().let { it to glyphOf("pattern_${d.name}", it, "pattern", listOf(d.path)) } }.toMap()
    }

    /** A glyph from the paths of its strokes, in the order they are drawn. */
    internal fun glyphOf(id: String, ch: Char, category: String, paths: List<String>) = Glyph(id, ch, category, category, "", paths.mapIndexed { n, path ->
        val segs = StrokePath.parse(path)
        val poly = StrokePath.flatten(segs)
        val end = poly.last()
        val prev = poly[poly.size - 2]
        Stroke(n + 1, segs, (segs.first() as Segment.MoveTo).p, end, Math.toDegrees(atan2((end.y - prev.y).toDouble(), (end.x - prev.x).toDouble())).toFloat())
    })

    private fun f(v: Double) = String.format(Locale.US, "%.2f", v)

    /** A prolate cycloid: a line that loops three times, left to right. */
    private fun loopsPath(): String {
        val n = 150
        val raw = (0..n).map { i -> val t = i * 6 * PI / n; (t - 1.6 * sin(t)) to (36 - 22 * cos(t)) }
        val lo = raw.minOf { it.first }; val hi = raw.maxOf { it.first }
        return raw.mapIndexed { i, p ->
            (if (i == 0) "M " else "L ") + f(5 + (p.first - lo) / (hi - lo) * 90) + " " + f(p.second)
        }.joinToString(" ")
    }

    /** One continuous five-point star: top, then every second corner. */
    private fun starPath(): String {
        val corners = (0 until 5).map { k ->
            val a = Math.toRadians(-90.0 + 72.0 * k)
            (50 + 30 * cos(a)) to (38 + 30 * sin(a))
        }
        return listOf(0, 2, 4, 1, 3, 0).mapIndexed { i, k ->
            (if (i == 0) "M " else "L ") + f(corners[k].first) + " " + f(corners[k].second)
        }.joinToString(" ")
    }
}

/** The marks that sentences and sums need, on the same lines as the letters, and the space between two words. */
object SignGlyphs {
    /** How wide a space is, without the free edge that every letter has. */
    const val SPACE = 12f

    private val paths = mapOf(
        '.' to listOf("M 50 63 L 50 65"),
        ',' to listOf("M 51 62 C 53 68, 51 74, 45 79"),
        '!' to listOf("M 50 0 L 50 48", "M 50 63 L 50 65"),
        '?' to listOf("M 32 14 C 34 -3, 68 -3, 68 16 C 68 30, 50 30, 50 48", "M 50 63 L 50 65"),
        '+' to listOf("M 50 16 L 50 56", "M 30 36 L 70 36"),
        '−' to listOf("M 30 36 L 70 36"),
        '=' to listOf("M 30 28 L 70 28", "M 30 44 L 70 44"),
    )
    private val names = mapOf('.' to "full stop", ',' to "comma", '!' to "exclamation mark", '?' to "question mark", '+' to "plus", '−' to "minus", '=' to "equals")

    val glyphs: Map<Char, Glyph> by lazy {
        paths.mapValues { (ch, p) -> PatternGlyphs.glyphOf("sign_${names.getValue(ch).replace(' ', '_')}", ch, "sign", p) } + (' ' to Glyph("space", ' ', "sign", "sign", "", emptyList()))
    }

    val all: Set<Char> get() = paths.keys
    fun nameOf(ch: Char): String? = names[ch]
}

/**
 * Single-line cursive letters. They share letters with the print alphabet, so each one is stored
 * under a private character (U+E100...): A-Z first, then a-z. Type `#cursive`, `#cursive-caps`
 * or `#cursive-small` to use them.
 */
object CursiveGlyphs {
    private const val BASE = 0xE100

    private fun index(letter: Char): Int? = when (letter) {
        in 'A'..'Z' -> letter - 'A'
        in 'a'..'z' -> 26 + (letter - 'a')
        else -> null
    }

    fun charFor(letter: Char): Char? = index(letter)?.let { (BASE + it).toChar() }
    fun isCursive(ch: Char): Boolean = ch.code - BASE in 0 until 52
    fun plain(ch: Char): Char = if (!isCursive(ch)) ch else (ch.code - BASE).let { if (it < 26) 'A' + it else 'a' + (it - 26) }

    val tokens = mapOf(
        "cursive" to ('A'..'Z').toList() + ('a'..'z').toList(),
        "cursive-caps" to ('A'..'Z').toList(),
        "cursive-small" to ('a'..'z').toList(),
    )

    fun expand(name: String): List<Char>? = tokens[name]?.map { charFor(it)!! }

    /**
     * Picks cursive letters: "#cursive:aeim" or "#cursive:A-F" (a range of one case). The letters keep their case,
     * so "#cursive:aB" is a small a and a capital B. Anything that is not a letter is reported, never dropped silently.
     */
    fun pick(spec: String): Pair<List<Char>, List<String>> {
        val out = ArrayList<Char>(); val warnings = ArrayList<String>()
        var i = 0
        while (i < spec.length) {
            val c = spec[i]
            if (c !in 'A'..'Z' && c !in 'a'..'z') { warnings += "'$c' is not a letter that can be traced in cursive."; i++; continue }
            if (i + 2 < spec.length && spec[i + 1] == '-' && spec[i + 2].let { it in 'A'..'Z' || it in 'a'..'z' }) {
                val e = spec[i + 2]
                if (c.isUpperCase() != e.isUpperCase()) warnings += "'$c-$e': use two capitals or two small letters."
                else if (c > e) warnings += "'$c-$e': the range goes backwards."
                else for (x in c..e) out += charFor(x)!!
                i += 3
            } else { out += charFor(c)!!; i++ }
        }
        return out to warnings
    }

    /** Cursive letters that belong together are written as one joined word. */
    fun isWord(text: String): Boolean = text.length > 1 && text.all(::isCursive) && !isPair(text)

    /** A capital and its own small letter side by side, "Aa". These stay two letters, each written and checked by itself. */
    fun isPair(text: String): Boolean = text.length == 2 && text.all(::isCursive) && plain(text[0]).isUpperCase() && plain(text[1]) == plain(text[0]).lowercaseChar()

    /** "Aa" for either of the two letters. */
    fun pair(ch: Char): String = plain(ch).let { "${charFor(it.uppercaseChar())}${charFor(it.lowercaseChar())}" }

    /** The text as a person would type it: a cursive "cat" reads as "cat" again. */
    fun readable(text: String): String = text.map(::plain).joinToString("")

    /** For lists of what was practised: "cat (cursive)". Other text stays as it is. */
    fun labelled(text: String): String = if (text.any(::isCursive)) readable(text) + " (cursive)" else text

    const val WORDS = "#cursive-words:"

    /** The words in "#cursive-words:cat+sun". */
    fun words(spec: String): List<String> = spec.split('+').filter { it.isNotEmpty() }

    /** Re-keys the cursive file's glyphs to their private characters. */
    fun remap(lib: StrokeLibrary): Map<Char, Glyph> {
        val out = LinkedHashMap<Char, Glyph>()
        for (letter in ('A'..'Z') + ('a'..'z')) {
            val g = lib.glyph(letter) ?: continue
            val ch = charFor(letter)!!
            out[ch] = Glyph(g.id, ch, g.category, g.heightClass, g.wordCue, g.strokes)
        }
        return out
    }
}

/** Letters plus the pattern and cursive glyphs, behind the one [GlyphLibrary] the rest of the app uses. */
class CompositeGlyphLibrary(
    private val base: GlyphLibrary,
    cursive: Map<Char, Glyph> = emptyMap(),
    private val extra: Map<Char, Glyph> = PatternGlyphs.glyphs + SignGlyphs.glyphs + cursive,
) : GlyphLibrary {
    override val metrics: Metrics get() = base.metrics
    override fun glyph(ch: Char): Glyph? = extra[ch] ?: base.glyph(ch)
    private val words = HashMap<String, Glyph>()
    override fun shapes(text: String): List<Glyph> =
        if (CursiveGlyphs.isWord(text)) listOf(words.getOrPut(text) { JoinedWord.of(super.shapes(text), CursiveGlyphs::plain) }) else super.shapes(text)
    override fun cueFor(ch: Char): String? = when {
        CursiveGlyphs.isCursive(ch) -> base.cueFor(CursiveGlyphs.plain(ch))
        ch in extra -> null
        else -> base.cueFor(ch)
    }
    override fun label(ch: Char): String = PatternGlyphs.labelFor(ch)
        ?: if (CursiveGlyphs.isCursive(ch)) "${CursiveGlyphs.plain(ch)} (cursive)" else base.label(ch)
    override fun plain(ch: Char): Char = CursiveGlyphs.plain(ch)
}

/** One picture per letter, as an emoji. Screens only show it when the phone's font can draw it. */
object PictureCues {
    private val byLetter = mapOf(
        'A' to "🍎", 'B' to "⚽", 'C' to "🐱", 'D' to "🥁", 'E' to "🥚", 'F' to "🌸", 'G' to "🍇",
        'H' to "🏠", 'I' to "🐞", 'J' to "🏺", 'K' to "🪁", 'L' to "🍃", 'M' to "🥭", 'N' to "🪺",
        'O' to "🍊", 'P' to "🦚", 'Q' to "👑", 'R' to "🌹", 'S' to "⭐", 'T' to "🌳", 'U' to "☂",
        'V' to "🚐", 'W' to "💧", 'X' to "🦴", 'Y' to "🧶", 'Z' to "🦓",
    )

    fun emoji(ch: Char): String? = byLetter[ch.uppercaseChar()]
}
