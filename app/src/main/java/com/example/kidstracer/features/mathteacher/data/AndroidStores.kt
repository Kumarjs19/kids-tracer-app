package com.example.kidstracer.features.mathteacher.data

import android.content.Context
import android.content.SharedPreferences
import java.util.UUID

class SharedPrefsStore(context: Context) : KeyValueStore {
    private val p: SharedPreferences =
        context.applicationContext.getSharedPreferences("math_teacher", Context.MODE_PRIVATE)

    override fun getString(key: String) = p.getString(key, null)
    override fun putString(key: String, value: String) = p.edit().putString(key, value).apply()
    override fun getInt(key: String, default: Int) = p.getInt(key, default)
    override fun putInt(key: String, value: Int) = p.edit().putInt(key, value).apply()
    override fun getLong(key: String, default: Long) = p.getLong(key, default)
    override fun putLong(key: String, value: Long) = p.edit().putLong(key, value).apply()
    override fun remove(key: String) = p.edit().remove(key).apply()

    override fun <T> together(block: (KeyValueStore) -> T): T {
        val held = HeldChanges(this)
        val result = block(held)
        // One edit is written to the file as a whole.
        p.edit().apply {
            held.changes.forEach { (k, v) ->
                when (v) {
                    null -> remove(k)
                    is String -> putString(k, v)
                    is Int -> putInt(k, v)
                    is Long -> putLong(k, v)
                }
            }
        }.apply()
        return result
    }
}

/** Random, anonymous per-install id used only for server-side rate limiting. */
object InstallId {
    fun get(store: KeyValueStore): String =
        store.getString("install_id") ?: UUID.randomUUID().toString().also { store.putString("install_id", it) }
}

/** The grown-ups' PIN on this phone. */
fun parentPin(ctx: Context): ParentPin = ctx.applicationContext.let { app ->
    ParentPin(
        SharedPrefsStore(app), now = { System.currentTimeMillis() }, upMs = { android.os.SystemClock.elapsedRealtime() },
        // Counted by Android 7 and newer. Before that only the clock is left.
        start = { android.provider.Settings.Global.getInt(app.contentResolver, "boot_count", 0) },
    )
}
