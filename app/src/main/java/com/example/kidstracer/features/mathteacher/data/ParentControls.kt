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

    /** Runs [block] on a store whose changes are all kept or, if the app stops half way, all lost. A plain store just runs it. */
    fun <T> together(block: (KeyValueStore) -> T): T = block(this)
}

/** Holds changes back until they can be written in one go. Reads see the changes already made here. */
class HeldChanges(private val base: KeyValueStore) : KeyValueStore {
    /** Null means the key is to be removed. */
    val changes = linkedMapOf<String, Any?>()
    override fun getString(key: String) = if (key in changes) changes[key] as String? else base.getString(key)
    override fun putString(key: String, value: String) { changes[key] = value }
    override fun getInt(key: String, default: Int) = if (key in changes) changes[key] as Int? ?: default else base.getInt(key, default)
    override fun putInt(key: String, value: Int) { changes[key] = value }
    override fun getLong(key: String, default: Long) = if (key in changes) changes[key] as Long? ?: default else base.getLong(key, default)
    override fun putLong(key: String, value: Long) { changes[key] = value }
    override fun remove(key: String) { changes[key] = null }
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

/** A sum that is easy with a pen and hard for a 5 to 8 year old. Beyond anything the app teaches (tables up to 10). */
data class GrownUpCheck(val a: Int, val b: Int) {
    val question: String get() = "What is $a × $b?"
    fun passes(answer: String): Boolean = answer.trim().toIntOrNull() == a * b

    companion object {
        fun next(random: kotlin.random.Random = kotlin.random.Random.Default) = GrownUpCheck(random.nextInt(13, 30), random.nextInt(6, 10))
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
        store.remove(K_RESET_AT)
        return true
    }

    /**
     * For a forgotten PIN. The wait is what protects it: a child cannot get in now, and a parent who still knows the PIN
     * cancels the reset simply by using it. Nothing about the children is deleted.
     */
    fun requestReset() { if (resetWaitMs() == null) store.putLong(K_RESET_AT, now() + RESET_WAIT_MS) }

    /** Time left until the PIN may be chosen again, 0 when it may, null when no reset was asked for. */
    fun resetWaitMs(): Long? = store.getLong(K_RESET_AT, 0L).takeIf { it > 0 }?.let { (it - now()).coerceAtLeast(0L) }

    /** Forgets the old PIN once the wait is over. */
    fun finishReset(): Boolean {
        if (resetWaitMs() != 0L) return false
        listOf(K_HASH, K_SALT, K_RESET_AT, K_LOCK_UNTIL, K_FAILS).forEach { store.remove(it) }
        return true
    }

    fun lockedForMs(): Long = (store.getLong(K_LOCK_UNTIL, 0L) - now()).coerceAtLeast(0L)

    fun verify(pin: String): Boolean {
        if (lockedForMs() > 0) return false
        val salt = store.getString(K_SALT) ?: return false
        val ok = valid(pin) && hash(salt, pin) == store.getString(K_HASH)
        if (ok) {
            store.putInt(K_FAILS, 0)
            store.remove(K_RESET_AT)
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
        const val RESET_WAIT_MS = 24 * 60 * 60 * 1000L
        private const val K_RESET_AT = "parent_pin_reset_at"
        private const val K_SALT = "parent_pin_salt"
        private const val K_HASH = "parent_pin_hash"
        private const val K_FAILS = "parent_pin_fails"
        private const val K_LOCK_UNTIL = "parent_pin_lock_until"
    }
}
