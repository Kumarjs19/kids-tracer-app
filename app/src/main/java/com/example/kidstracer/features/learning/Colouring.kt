package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.random.Random

enum class Crayon(val label: String, val rgb: Int) {
    RED("red", 0xF0625A), ORANGE("orange", 0xFFA63D), YELLOW("yellow", 0xFFD94A), GREEN("green", 0x6CC36A), BLUE("blue", 0x5AAEEA), PURPLE("purple", 0xA77BDD), PINK("pink", 0xF7A1C4), BROWN("brown", 0xB07A4F)
}

/** One part of a picture, on a square of 100 by 100. A circle has its middle in [corners] and a [radius]. */
data class Region(val kind: ShapeKind, val corners: List<Pt>, val radius: Float = 0f) {
    val middle: Pt get() = if (radius > 0f) corners[0] else Pt(corners.map { it.x }.average().toFloat(), corners.map { it.y }.average().toFloat())

    fun holds(p: Pt): Boolean {
        if (radius > 0f) return hypot(p.x - corners[0].x, p.y - corners[0].y) <= radius
        var inside = false; var j = corners.lastIndex
        for (i in corners.indices) {
            val a = corners[i]; val b = corners[j]
            if (a.y > p.y != b.y > p.y && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) inside = !inside
            j = i
        }
        return inside
    }
}

/** [size] is the height of the writing, on the square of 100 by 100. */
data class SumLabel(val at: Pt, val size: Float, val stacked: Boolean)

/** [regions] go from back to front. */
data class ColourPicture(val id: String, val title: String, val regions: List<Region>) {
    /** The part under a finger. A small part also counts when the finger is just beside it. */
    fun at(p: Pt): Int? = regions.indices.lastOrNull { regions[it].holds(p) && regions[it].radius in SMALL }
        ?: regions.indices.lastOrNull { regions[it].radius in SMALL && hypot(p.x - regions[it].middle.x, p.y - regions[it].middle.y) <= regions[it].radius + 2.5f }
        ?: regions.indices.lastOrNull { regions[it].holds(p) }

    /** The part that is seen at a place: the front one. */
    private fun seen(p: Pt): Int? = regions.indices.lastOrNull { regions[it].holds(p) }

    /**
     * Where the sum of a part can be written, and how big, so that it stays inside its part. In a narrow part its three signs stand one
     * below the other. Of the places with room for the biggest writing it takes the one nearest to the middle.
     */
    fun labelAt(i: Int): SumLabel {
        val mine = BooleanArray(101 * 101) { seen(Pt(it % 101f, (it / 101).toFloat())) == i }; val m = regions[i].middle
        fun fits(x: Float, y: Float, w: Float, h: Float): Boolean {
            for (gy in floor(y - h).toInt()..ceil(y + h).toInt()) for (gx in floor(x - w).toInt()..ceil(x + w).toInt()) if (gx !in 0..100 || gy !in 0..100 || !mine[gy * 101 + gx]) return false
            return true
        }
        val spots = (0..100).flatMap { x -> (0..100).map { y -> Pt(x.toFloat(), y.toFloat()) } }.filter { mine[it.y.toInt() * 101 + it.x.toInt()] }.sortedBy { hypot(it.x - m.x, it.y - m.y) }
        // Half as wide and as high as the writing.
        fun find(stacked: Boolean) = SIZES.firstNotNullOfOrNull { z -> spots.firstOrNull { fits(it.x, it.y, z * if (stacked) .36f else .92f, z * if (stacked) 1.35f else .5f) }?.let { SumLabel(it, z, stacked) } }
        val flat = find(false); if (flat != null && flat.size >= 4.2f) return flat
        val high = find(true)
        return listOfNotNull(flat, high).maxByOrNull { it.size } ?: SumLabel(spots.firstOrNull() ?: m, SIZES.last(), false)
    }

    private companion object { val SMALL = .1f..6f; val SIZES = listOf(5.4f, 5f, 4.6f, 4.2f, 3.8f, 3.4f, 3f, 2.6f) }
}

/** FREE is only for fun. The others have a key, and a wrong colour is explained, never counted. */
enum class ColourGame(val label: String) { FREE("Any colour"), SHAPES("By shape"), SUMS("By sum") }

/** [colours] has the right crayon for each part, [labels] what is written on it. */
data class ColourKey(val lines: List<Pair<String, Crayon>>, val colours: List<Crayon>, val labels: List<String>, private val why: List<String>) {
    fun tell(region: Int): String = why[region]
    /** For a child who cannot read the list yet. */
    val aloud: String get() = lines.joinToString(" ") { "${it.first}: ${it.second.label}." }
}

object Colouring {
    private fun box(kind: ShapeKind, x: Int, y: Int, w: Int, h: Int) = Region(kind, listOf(Pt(x.toFloat(), y.toFloat()), Pt((x + w).toFloat(), y.toFloat()), Pt((x + w).toFloat(), (y + h).toFloat()), Pt(x.toFloat(), (y + h).toFloat())))
    private fun square(x: Int, y: Int, w: Int) = box(ShapeKind.SQUARE, x, y, w, w)
    private fun rect(x: Int, y: Int, w: Int, h: Int) = box(ShapeKind.RECTANGLE, x, y, w, h)
    private fun round(x: Int, y: Int, r: Int) = Region(ShapeKind.CIRCLE, listOf(Pt(x.toFloat(), y.toFloat())), r.toFloat())
    private fun tri(vararg v: Int) = Region(ShapeKind.TRIANGLE, v.toList().chunked(2).map { Pt(it[0].toFloat(), it[1].toFloat()) })

    val PICTURES = listOf(
        ColourPicture("house", "House", listOf(round(86, 14, 10), rect(80, 68, 7, 26), round(83, 58, 14), square(16, 46, 48), tri(8, 46, 72, 46, 40, 14), rect(33, 66, 14, 28), square(20, 53, 11), square(49, 53, 11), round(40, 34, 6))),
        ColourPicture("boat", "Boat", listOf(round(14, 16, 10), rect(0, 78, 100, 22), rect(16, 62, 66, 18), rect(46, 12, 5, 50), tri(51, 16, 51, 56, 84, 56), tri(46, 26, 46, 56, 20, 56), round(30, 74, 5), round(49, 74, 5), round(68, 74, 5), square(82, 6, 12))),
        ColourPicture("rocket", "Rocket", listOf(round(86, 16, 10), round(13, 30, 7), tri(35, 54, 35, 78, 16, 78), tri(65, 54, 65, 78, 84, 78), tri(40, 76, 60, 76, 50, 97), rect(35, 30, 30, 46), tri(35, 30, 65, 30, 50, 6), round(50, 39, 7), square(43, 60, 14))),
        ColourPicture("robot", "Robot", listOf(round(50, 7, 5), square(34, 12, 32), round(43, 25, 5), round(57, 25, 5), rect(41, 34, 18, 6), rect(27, 47, 46, 30), rect(14, 49, 10, 26), rect(76, 49, 10, 26), square(32, 80, 15), square(53, 80, 15), tri(50, 52, 60, 70, 40, 70))),
    )

    fun key(game: ColourGame, p: ColourPicture, seed: Long): ColourKey? {
        if (game == ColourGame.FREE) return null
        val rnd = Random(seed); val kinds = p.regions.map { it.kind }.distinct()
        val crayons = kinds.zip(Crayon.values().toList().shuffled(rnd)).toMap(); val colours = p.regions.map { crayons.getValue(it.kind) }
        if (game == ColourGame.SHAPES) return ColourKey(kinds.map { it.plural to crayons.getValue(it) }, colours, p.regions.map { "" }, p.regions.map { "This is a ${it.kind.label}. ${it.kind.plural.replaceFirstChar { c -> c.uppercase() }} are ${crayons.getValue(it.kind).label}." })
        val sums = kinds.zip((3..9).shuffled(rnd)).toMap()
        val asked = p.regions.map { r -> val n = sums.getValue(r.kind); (1 until n).random(rnd).let { it to n - it } }
        return ColourKey(kinds.map { "${sums.getValue(it)}" to crayons.getValue(it) }.sortedBy { it.first }, colours, asked.map { "${it.first}+${it.second}" }, asked.zip(colours) { (a, b), c -> "$a and $b make ${a + b}. ${a + b} is ${c.label}." })
    }
}

/** Keeps what each child coloured, only on this phone. */
class ColourBook(private val store: KeyValueStore) {
    /** The crayon of each part, or null for a white one. */
    fun of(learner: String, p: ColourPicture): List<Crayon?> = runCatching {
        val a = JSONObject(store.getString(key(learner)) ?: "{}").getJSONArray(p.id)
        List(p.regions.size) { i -> Crayon.values().firstOrNull { it.name == a.optString(i) } }
    }.getOrDefault(List(p.regions.size) { null })

    fun save(learner: String, p: ColourPicture, colours: List<Crayon?>) {
        val o = runCatching { JSONObject(store.getString(key(learner)) ?: "{}") }.getOrDefault(JSONObject())
        store.putString(key(learner), o.put(p.id, JSONArray(colours.map { it?.name ?: "" })).toString())
    }

    fun forget(learner: String) = store.remove(key(learner))

    private fun key(learner: String) = "colouring_v1_$learner"
}
