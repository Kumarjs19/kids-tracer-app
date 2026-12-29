package com.example.kidstracer.features.learning

import android.content.Context
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/** The lesson files, read once for each start of the app and then shared by every screen. Null when a file cannot be read. */
object LessonFiles {
    private val kept = ConcurrentHashMap<String, Any>()

    fun journeys(ctx: Context): Content? = read(ctx, "learning_journeys.json", Content::parse)
    fun ladder(ctx: Context): WordLadder? = read(ctx, "word_ladder.json", WordLadder::parse)
    fun kannada(ctx: Context): Kannada? = read(ctx, "kannada.json", Kannada::parse)

    /** Starts reading while the first screen is still being drawn. */
    fun warmUp(ctx: Context) { thread(name = "lessons") { journeys(ctx); ladder(ctx) } }

    private fun <T : Any> read(ctx: Context, name: String, parse: (String) -> T): T? {
        @Suppress("UNCHECKED_CAST") (kept[name] as T?)?.let { return it }
        return synchronized(this) {
            @Suppress("UNCHECKED_CAST")
            (kept[name] as T?) ?: runCatching { parse(ctx.applicationContext.assets.open(name).bufferedReader().use { it.readText() }) }.getOrNull()?.also { kept[name] = it }
        }
    }
}
