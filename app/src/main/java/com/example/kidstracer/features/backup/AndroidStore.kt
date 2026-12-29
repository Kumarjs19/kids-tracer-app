package com.example.kidstracer.features.backup

import android.content.Context
import android.content.SharedPreferences
import com.example.kidstracer.features.accounts.ClassRepository
import java.io.File

/** One preferences file. Android writes such a file as a whole, away from the screen's thread. */
class PrefsFile(private val context: Context, private val name: String) : WholeStore {
    private val p: SharedPreferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    override fun getString(key: String) = p.getString(key, null)
    override fun putString(key: String, value: String) = p.edit().putString(key, value).apply()
    override fun getInt(key: String, default: Int) = p.getInt(key, default)
    override fun putInt(key: String, value: Int) = p.edit().putInt(key, value).apply()
    override fun getLong(key: String, default: Long) = p.getLong(key, default)
    override fun putLong(key: String, value: Long) = p.edit().putLong(key, value).apply()
    override fun remove(key: String) = p.edit().remove(key).apply()

    @Suppress("UNCHECKED_CAST")
    override fun all(): Map<String, Any> = p.all.filterValues { it is String || it is Int || it is Long } as Map<String, Any>

    override fun change(changes: Map<String, Any?>, wait: Boolean): Boolean {
        val e = p.edit()
        changes.forEach { (k, v) ->
            when (v) {
                null -> e.remove(k)
                is String -> e.putString(k, v)
                is Int -> e.putInt(k, v)
                is Long -> e.putLong(k, v)
            }
        }
        if (wait) return e.commit()
        e.apply()
        return true
    }

    override fun raw(): String? = File(context.applicationInfo.dataDir, "shared_prefs/$name.xml").takeIf { it.isFile }?.let { f -> runCatching { f.readText() }.getOrNull() }
}

/**
 * The second copy. Values with whole pages of writing in them go to files of their own, because Android writes the whole file
 * again for every change, also when it is only one answer in a lesson. [big] holds the start of such keys.
 */
class SplitStore(private val rest: WholeStore, private val big: Map<String, WholeStore>) : WholeStore {
    private fun at(key: String) = big.entries.firstOrNull { key.startsWith(it.key) }?.value ?: rest
    override fun getString(key: String) = at(key).getString(key)
    override fun putString(key: String, value: String) = at(key).putString(key, value)
    override fun getInt(key: String, default: Int) = at(key).getInt(key, default)
    override fun putInt(key: String, value: Int) = at(key).putInt(key, value)
    override fun getLong(key: String, default: Long) = at(key).getLong(key, default)
    override fun putLong(key: String, value: Long) = at(key).putLong(key, value)
    override fun remove(key: String) = at(key).remove(key)
    override fun all(): Map<String, Any> = big.values.toSet().fold(rest.all()) { m, s -> m + s.all() }
    override fun change(changes: Map<String, Any?>, wait: Boolean): Boolean =
        changes.entries.groupBy { at(it.key) }.map { (s, e) -> s.change(e.associate { it.key to it.value }, wait) }.all { it }
}

private var shared: KeptStore? = null
private val lock = Any()

/** The one store of the app. Two of them would not know what the other has already checked. */
fun keptStore(context: Context): KeptStore = synchronized(lock) {
    shared ?: context.applicationContext.let { app ->
        KeptStore(
            main = PrefsFile(app, "math_teacher"),
            copy = SplitStore(
                PrefsFile(app, "second_copy"),
                PrefsFile(app, "second_copy_pages").let { pages -> mapOf(ClassRepository.K_SUBS to PrefsFile(app, "second_copy_sent"), Restore.K_PAGES to pages, Restore.K_WRITING to pages) },
            ),
            aside = SetAside(File(app.noBackupFilesDir, "set_aside")),
        )
    }.also { shared = it }
}
