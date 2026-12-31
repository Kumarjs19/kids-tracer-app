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

private var shared: KeptStore? = null
private var sheets: KeptStore? = null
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

/**
 * The worksheets saved by name, for all children together. They stay in the file that they always had, and get a second copy.
 * A store of their own, because the one above must still notice when the file with the children in it is lost.
 */
fun sheetStore(context: Context): KeptStore = synchronized(lock) {
    sheets ?: context.applicationContext.let { app ->
        KeptStore(PrefsFile(app, "worksheet_assignments"), PrefsFile(app, "second_copy_sheets"), keptStore(app).aside)
    }.also { sheets = it }
}
