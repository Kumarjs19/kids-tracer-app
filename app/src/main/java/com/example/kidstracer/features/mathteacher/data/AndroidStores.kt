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
}

/** Random, anonymous per-install id used only for server-side rate limiting. */
object InstallId {
    fun get(store: KeyValueStore): String =
        store.getString("install_id") ?: UUID.randomUUID().toString().also { store.putString("install_id", it) }
}
