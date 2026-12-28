package com.example.kidstracer.features.mathteacher.data

import java.security.MessageDigest
import java.security.SecureRandom

/** Tiny storage seam so limits and PIN logic can be unit-tested without Android. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun getInt(key: String, default: Int): Int
    fun putInt(key: String, value: Int)
    fun getLong(key: String, default: Long): Long
    fun putLong(key: String, value: Long)
    fun remove(key: String)
}

/** Parent-controlled daily question limit, counted per calendar day on the device. */
class UsageLimiter(
    private val store: KeyValueStore,
    private val today: () -> String,
) {
    var dailyLimit: Int
        get() = store.getInt(K_LIMIT, DEFAULT_LIMIT)
        set(v) = store.putInt(K_LIMIT, v.coerceIn(0, MAX_LIMIT))

    val used: Int
        get() = if (store.getString(K_DAY) == today()) store.getInt(K_USED, 0) else 0

    val remaining: Int get() = (dailyLimit - used).coerceAtLeast(0)
    fun canAsk(): Boolean = remaining > 0

    /** Call once per question sent. */
    fun record() {
        val day = today()
        val n = if (store.getString(K_DAY) == day) store.getInt(K_USED, 0) else 0
        store.putString(K_DAY, day)
        store.putInt(K_USED, n + 1)
    }

    fun resetToday() {
        store.putString(K_DAY, today()); store.putInt(K_USED, 0)
    }

    companion object {
        const val DEFAULT_LIMIT = 10
        const val MAX_LIMIT = 100
        private const val K_LIMIT = "math_daily_limit"
        private const val K_DAY = "math_used_day"
        private const val K_USED = "math_used_count"
    }
}

/** 4-digit parent PIN: salted SHA-256, with a lockout so a child cannot brute-force it. */
class ParentPin(
    private val store: KeyValueStore,
    private val now: () -> Long,
    private val random: SecureRandom = SecureRandom(),
) {
    fun isSet(): Boolean = store.getString(K_HASH) != null

    fun set(pin: String): Boolean {
        if (!valid(pin)) return false
        val salt = ByteArray(16).also(random::nextBytes).joinToString("") { "%02x".format(it) }
        store.putString(K_SALT, salt)
        store.putString(K_HASH, hash(salt, pin))
        store.putInt(K_FAILS, 0)
        return true
    }

    fun lockedForMs(): Long = (store.getLong(K_LOCK_UNTIL, 0L) - now()).coerceAtLeast(0L)

    fun verify(pin: String): Boolean {
        if (lockedForMs() > 0) return false
        val salt = store.getString(K_SALT) ?: return false
        val ok = valid(pin) && hash(salt, pin) == store.getString(K_HASH)
        if (ok) {
            store.putInt(K_FAILS, 0)
        } else {
            val fails = store.getInt(K_FAILS, 0) + 1
            if (fails >= MAX_FAILS) {
                store.putInt(K_FAILS, 0)
                store.putLong(K_LOCK_UNTIL, now() + LOCK_MS)
            } else store.putInt(K_FAILS, fails)
        }
        return ok
    }

    private fun valid(pin: String) = pin.length == 4 && pin.all { it in '0'..'9' }

    private fun hash(salt: String, pin: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray())
            .joinToString("") { "%02x".format(it) }

    companion object {
        const val MAX_FAILS = 5
        const val LOCK_MS = 5 * 60 * 1000L
        private const val K_SALT = "parent_pin_salt"
        private const val K_HASH = "parent_pin_hash"
        private const val K_FAILS = "parent_pin_fails"
        private const val K_LOCK_UNTIL = "parent_pin_lock_until"
    }
}
