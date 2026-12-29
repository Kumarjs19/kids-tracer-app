package com.example.kidstracer.features.worksheet.engine

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.sketch.SketchStroke
import com.example.kidstracer.features.worksheet.data.Pt
import org.json.JSONArray
import org.json.JSONObject

/** Where a child had got to in the one-letter-at-a-time tracing. */
data class TracePosition(val item: Int, val round: Int, val char: Int)

/** One saved piece of work, as listed on the Worksheets screen. */
data class SavedEntry(
    val key: String,
    val spec: AssignmentSpec,
    val updatedMs: Long,
    val hasPaper: Boolean,
    val position: TracePosition?,
    val learner: String,
)

/**
 * Work in progress on this phone, so a child can stop and carry on later: the writing on the
 * full-page worksheet (every stroke, colour included) and the place reached in guided tracing.
 * Kept per learner and per sheet; the 20 most recent are kept.
 */
class SavedWork(private val store: KeyValueStore, private val now: () -> Long = { System.currentTimeMillis() }) {

    fun keyFor(learner: String, spec: AssignmentSpec): String =
        listOf(learner, spec.input.trim(), spec.caseMode.name, spec.ruling.name, spec.traceRows, spec.blankRows, spec.repeats)
            .joinToString("|") + if (spec.workId.isEmpty()) "" else "|${spec.workId}"

    fun list(learner: String): List<SavedEntry> = read().filter { it.learner == learner }.sortedByDescending { it.updatedMs }

    private class Raw(
        var key: String, var spec: AssignmentSpec, var updated: Long, var learner: String,
        var paper: List<List<SketchStroke>>?, var pos: TracePosition?, var done: String = "",
    )

    fun savePaper(learner: String, spec: AssignmentSpec, pages: List<List<SketchStroke>>) {
        val all = readRaw()
        val key = keyFor(learner, spec)
        val e = all.firstOrNull { it.key == key } ?: Raw(key, spec, 0, learner, null, null).also { all += it }
        e.spec = spec; e.updated = now(); e.paper = pages.takeIf { p -> p.any { it.isNotEmpty() } }
        drop(all, e)
        write(all)
    }

    fun loadPaper(learner: String, spec: AssignmentSpec): List<List<SketchStroke>>? =
        readRaw().firstOrNull { it.key == keyFor(learner, spec) }?.paper

    /** [done] is what was traced before this place, as text, so that stopping half way does not lose it. */
    fun savePosition(learner: String, spec: AssignmentSpec, pos: TracePosition, done: String = "") {
        val all = readRaw()
        val key = keyFor(learner, spec)
        val e = all.firstOrNull { it.key == key } ?: Raw(key, spec, 0, learner, null, null).also { all += it }
        e.spec = spec; e.updated = now(); e.pos = pos; e.done = done
        drop(all, e)
        write(all)
    }

    fun loadPosition(learner: String, spec: AssignmentSpec): TracePosition? =
        readRaw().firstOrNull { it.key == keyFor(learner, spec) }?.pos

    fun loadDone(learner: String, spec: AssignmentSpec): String = readRaw().firstOrNull { it.key == keyFor(learner, spec) }?.done.orEmpty()

    /** Forgets the saved work for one sheet (a finished sheet, or "start again"). */
    fun clear(learner: String, spec: AssignmentSpec) {
        val key = keyFor(learner, spec)
        write(readRaw().filterNot { it.key == key }.toMutableList())
    }

    /** Deletes all of a learner's saved writing and tracing places. */
    fun forget(learner: String) = write(readRaw().filterNot { it.learner == learner }.toMutableList())

    private fun drop(all: MutableList<Raw>, keep: Raw) {
        // An entry with nothing left in it is not worth listing.
        all.removeAll { it.paper == null && it.pos == null }
        while (all.size > MAX) all.remove(all.filter { it !== keep }.minByOrNull { it.updated } ?: break)
    }

    private fun read(): List<SavedEntry> = readRaw().map { SavedEntry(it.key, it.spec, it.updated, it.paper != null, it.pos, it.learner) }

    private fun readRaw(): MutableList<Raw> {
        val json = store.getString(KEY) ?: return mutableListOf()
        return try {
            val arr = JSONArray(json)
            // One broken entry must not take the others with it.
            (0 until arr.length()).mapNotNull { i -> runCatching {
                val o = arr.getJSONObject(i)
                val spec = AssignmentStore.decode(JSONArray().put(JSONObject(o.getString("spec"))).toString()).firstOrNull()
                    ?: return@runCatching null
                Raw(
                    o.getString("key"), spec, o.optLong("t", 0), o.optString("who"),
                    if (o.has("paper")) decodePages(o.getJSONArray("paper")) else null,
                    if (o.has("pos")) o.getJSONArray("pos").let { TracePosition(it.getInt(0), it.getInt(1), it.getInt(2)) } else null,
                    o.optString("done"),
                )
            }.getOrNull() }.toMutableList()
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    private fun write(all: MutableList<Raw>) {
        val arr = JSONArray()
        all.filter { it.paper != null || it.pos != null }.forEach { e ->
            arr.put(JSONObject().apply {
                put("key", e.key); put("t", e.updated); put("who", e.learner)
                put("spec", JSONArray(AssignmentStore.encode(listOf(e.spec))).getJSONObject(0).toString())
                e.paper?.let { put("paper", encodePages(it)) }
                if (e.done.isNotEmpty()) put("done", e.done)
                e.pos?.let { put("pos", JSONArray().put(it.item).put(it.round).put(it.char)) }
            })
        }
        store.putString(KEY, arr.toString())
    }

    companion object {
        private const val KEY = "saved_work_v1"
        const val MAX = 20

        /** Strokes are stored as [colour, width, x0, y0, x1, y1, ...] with one decimal, to keep the file small. */
        fun encodePages(pages: List<List<SketchStroke>>): JSONArray = JSONArray().also { out ->
            pages.forEach { page ->
                out.put(JSONArray().also { p ->
                    page.forEach { s ->
                        p.put(JSONArray().also { a ->
                            a.put(s.color); a.put(Math.round(s.width * 10) / 10.0)
                            s.points.forEach { pt -> a.put(Math.round(pt.x * 10) / 10.0); a.put(Math.round(pt.y * 10) / 10.0) }
                        })
                    }
                })
            }
        }

        fun decodePages(arr: JSONArray): List<List<SketchStroke>> = (0 until arr.length()).map { pi ->
            val page = arr.getJSONArray(pi)
            (0 until page.length()).map { si ->
                val a = page.getJSONArray(si)
                val pts = ArrayList<Pt>()
                var k = 2
                while (k + 1 < a.length()) { pts += Pt(a.getDouble(k).toFloat(), a.getDouble(k + 1).toFloat()); k += 2 }
                SketchStroke(pts, a.getLong(0), a.getDouble(1).toFloat())
            }
        }
    }
}
