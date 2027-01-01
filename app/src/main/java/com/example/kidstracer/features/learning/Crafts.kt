package com.example.kidstracer.features.learning

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class CraftSkill(val label: String) { CUT("Cutting"), PASTE("Pasting"), FOLD("Folding and bending"), PAINT("Drawing and painting"), BUILD("Building") }

/** Something to make with the hands. [talk] is a question for the end, [adult] says what a grown-up has to do. */
data class Craft(val id: String, val title: String, val emoji: String, val minutes: Int, val skills: List<CraftSkill>, val materials: List<String>, val steps: List<String>, val adult: String, val talk: String)

/** One finished project. [stars] is 0 until a grown-up has looked at it. */
data class CraftWork(val madeMs: Long, val photo: Boolean, val stars: Int = 0, val comment: String = "", val checkedMs: Long = 0L)

object Crafts {
    fun parse(json: String): List<Craft> {
        fun JSONArray.strings() = (0 until length()).map { getString(it) }
        val a = JSONObject(json).getJSONArray("crafts")
        return (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
            Craft(o.getString("id"), o.getString("title"), o.getString("emoji"), o.getInt("minutes"), o.getJSONArray("skills").strings().map(CraftSkill::valueOf), o.getJSONArray("materials").strings(), o.getJSONArray("steps").strings(), o.getString("adult"), o.getString("talk"))
        }
    }

    fun problems(crafts: List<Craft>): List<String> = buildList {
        if (crafts.map { it.id }.toSet().size != crafts.size) add("two projects have the same id")
        for (c in crafts) {
            if (c.materials.size < 2 || c.steps.size !in 4..8 || c.skills.isEmpty()) add("${c.id}: needs materials, 4 to 8 steps and a skill")
            if (c.steps.any { !it.endsWith(".") } || !c.talk.endsWith("?")) add("${c.id}: a step needs a full stop and the talk a question")
            // Whoever cuts needs scissors on the list and a grown-up beside them.
            if (CraftSkill.CUT in c.skills && (c.materials.none { "scissors" in it } || "cut" !in c.adult.lowercase())) add("${c.id}: cutting needs scissors on the list and a grown-up")
            if (c.adult.isBlank()) add("${c.id}: needs a line for the grown-up")
        }
    }
}

/** What each child has made. The photos are files, kept by [CraftPhotos]. */
class CraftBook(private val store: KeyValueStore) {
    fun of(learner: String): Map<String, CraftWork> = runCatching {
        val o = JSONObject(store.getString(key(learner)) ?: return emptyMap())
        o.keys().asSequence().associateWith { k -> o.getJSONObject(k).let { CraftWork(it.getLong("made"), it.getBoolean("photo"), it.optInt("stars"), it.optString("say"), it.optLong("checked")) } }
    }.getOrDefault(emptyMap())

    /** Made again: the old stars belonged to the old photo. */
    fun made(learner: String, craft: String, photo: Boolean, now: Long) { save(learner, of(learner) + (craft to CraftWork(now, photo))); saveTicks(learner, craft, emptySet()) }

    /** The steps that are ticked off, so that a project can go on tomorrow. */
    fun ticks(learner: String, craft: String): Set<Int> = allTicks(learner).optString(craft).split(' ').mapNotNull { it.toIntOrNull() }.toSet()

    fun saveTicks(learner: String, craft: String, steps: Set<Int>) {
        store.putString(tickKey(learner), allTicks(learner).apply { if (steps.isEmpty()) remove(craft) else put(craft, steps.sorted().joinToString(" ")) }.toString())
    }

    private fun allTicks(learner: String) = runCatching { JSONObject(store.getString(tickKey(learner)) ?: "{}") }.getOrDefault(JSONObject())

    fun check(learner: String, craft: String, stars: Int, comment: String, now: Long) {
        val w = of(learner)[craft] ?: return
        save(learner, of(learner) + (craft to w.copy(stars = stars.coerceIn(1, 3), comment = comment.trim().take(200), checkedMs = now)))
    }

    private fun save(learner: String, all: Map<String, CraftWork>) = store.putString(key(learner), JSONObject().also { o ->
        all.forEach { (k, v) -> o.put(k, JSONObject().put("made", v.madeMs).put("photo", v.photo).put("stars", v.stars).put("say", v.comment).put("checked", v.checkedMs)) }
    }.toString())

    fun forget(learner: String) { store.remove(key(learner)); store.remove(tickKey(learner)) }

    private fun key(learner: String) = "crafts_v1_$learner"
    private fun tickKey(learner: String) = "crafts_steps_v1_$learner"
}

/** The photos of finished projects, in a folder for each child that no other app can read and no backup copies. */
class CraftPhotos(private val folder: File) {
    private fun safe(s: String) = s.replace(Regex("[^A-Za-z0-9_-]"), "_")
    fun file(learner: String, craft: String): File = File(File(folder, safe(learner)), "${safe(craft)}.jpg")
    /** False when a photo could not be deleted. */
    fun forget(learner: String): Boolean = File(folder, safe(learner)).deleteRecursively()
}
