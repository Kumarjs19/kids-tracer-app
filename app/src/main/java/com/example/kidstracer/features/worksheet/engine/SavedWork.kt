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
 * Kept per learner and per sheet; each child keeps their own 20 most recent, whatever the others on this phone do.
 */
class SavedWork(private val store: KeyValueStore, private val now: () -> Long = { System.currentTimeMillis() }) {

    fun keyFor(learner: String, spec: AssignmentSpec): String =
        listOf(learner, spec.input.trim(), spec.caseMode.name, spec.ruling.name, spec.traceRows, spec.blankRows, spec.repeats)
            .joinToString("|") + if (spec.workId.isEmpty()) "" else "|${spec.workId}"

    fun list(learner: String): List<SavedEntry> = settled { readRaw(learner) }
        .map { SavedEntry(it.key, it.spec, it.updated, it.paper != null, it.pos, it.learner) }.sortedByDescending { it.updatedMs }

    private class Raw(
        var key: String, var spec: AssignmentSpec, var updated: Long, var learner: String,
        var paper: List<List<SketchStroke>>?, var pos: TracePosition?, var done: String = "",
    )

    fun savePaper(learner: String, spec: AssignmentSpec, pages: List<List<SketchStroke>>) = settled { writePaper(learner, spec, pages) }

    /**
     * The same, without making the pen wait: the pages are written in the background, and when strokes follow each other
     * quickly only the newest pages of a sheet are written. Whatever is read afterwards waits for it first.
     */
    fun savePaperSoon(learner: String, spec: AssignmentSpec, pages: List<List<SketchStroke>>) {
        val copy = pages.map { it.toList() }; val key = keyFor(learner, spec)
        val turn = synchronized(turns) { ((turns[key] ?: 0) + 1).also { turns[key] = it } }
        queue.execute { if (synchronized(turns) { turns[key] == turn }) writePaper(learner, spec, copy) }
    }

    private fun writePaper(learner: String, spec: AssignmentSpec, pages: List<List<SketchStroke>>) {
        val all = readRaw(learner)
        val key = keyFor(learner, spec)
        val e = all.firstOrNull { it.key == key } ?: Raw(key, spec, 0, learner, null, null).also { all += it }
        e.spec = spec; e.updated = now(); e.paper = pages.takeIf { p -> p.any { it.isNotEmpty() } }
        drop(all, e)
        write(learner, all)
    }

    fun loadPaper(learner: String, spec: AssignmentSpec): List<List<SketchStroke>>? =
        entry(learner, spec)?.paper

    private fun entry(learner: String, spec: AssignmentSpec) = settled { readRaw(learner) }.firstOrNull { it.key == keyFor(learner, spec) }

    /** [done] is what was traced before this place, as text, so that stopping half way does not lose it. */
    fun savePosition(learner: String, spec: AssignmentSpec, pos: TracePosition, done: String = "") = settled {
        val all = readRaw(learner)
        val key = keyFor(learner, spec)
        val e = all.firstOrNull { it.key == key } ?: Raw(key, spec, 0, learner, null, null).also { all += it }
        e.spec = spec; e.updated = now(); e.pos = pos; e.done = done
        drop(all, e)
        write(learner, all)
    }

    fun loadPosition(learner: String, spec: AssignmentSpec): TracePosition? =
        entry(learner, spec)?.pos

    fun loadDone(learner: String, spec: AssignmentSpec): String = entry(learner, spec)?.done.orEmpty()

    /** Forgets the saved work for one sheet (a finished sheet, or "start again"). */
    fun clear(learner: String, spec: AssignmentSpec) = settled {
        val key = keyFor(learner, spec)
        write(learner, readRaw(learner).filterNot { it.key == key })
    }

    /** Deletes all of a learner's saved writing and tracing places. */
    fun forget(learner: String) = settled { write(learner, emptyList()) }

    /** Waits for the pages that are still being written, so that nothing older is read or written over them. */
    private fun <T> settled(block: () -> T): T { queue.submit(Runnable { }).get(); return block() }

    private fun drop(all: MutableList<Raw>, keep: Raw) {
        // An entry with nothing left in it is not worth listing.
        all.removeAll { it.paper == null && it.pos == null }
        while (all.size > MAX) all.remove(all.filter { it !== keep }.minByOrNull { it.updated } ?: break)
    }

    /** A child's own list, and what an older version of the app still keeps for them in the list that all children shared. */
    private fun readRaw(learner: String): MutableList<Raw> {
        val own = decode(store.getString(KEY + "_" + learner))
        return (own + decode(store.getString(KEY)).filter { o -> o.learner == learner && own.none { it.key == o.key } }).toMutableList()
    }

    private fun decode(json: String?): List<Raw> = try {
        val arr = JSONArray(json ?: "[]")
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
        }.getOrNull() }
    } catch (e: Exception) {
        emptyList()
    }

    private fun write(learner: String, all: List<Raw>) = store.together { s ->
        val keep = all.filter { it.paper != null || it.pos != null }
        if (keep.isEmpty()) s.remove(KEY + "_" + learner) else s.putString(KEY + "_" + learner, encode(keep))
        val shared = decode(s.getString(KEY))
        if (shared.any { it.learner == learner }) shared.filterNot { it.learner == learner }.let { if (it.isEmpty()) s.remove(KEY) else s.putString(KEY, encode(it)) }
    }

    private fun encode(all: List<Raw>): String = JSONArray().also { arr ->
        all.forEach { e ->
            arr.put(JSONObject().apply {
                put("key", e.key); put("t", e.updated); put("who", e.learner)
                put("spec", JSONArray(AssignmentStore.encode(listOf(e.spec))).getJSONObject(0).toString())
                e.paper?.let { put("paper", encodePages(it)) }
                if (e.done.isNotEmpty()) put("done", e.done)
                e.pos?.let { put("pos", JSONArray().put(it.item).put(it.round).put(it.char)) }
            })
        }
    }.toString()

    companion object {
        private const val KEY = "saved_work_v1"
        const val MAX = 20
        private val queue = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "pages").apply { isDaemon = true } }
        private val turns = HashMap<String, Int>()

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
