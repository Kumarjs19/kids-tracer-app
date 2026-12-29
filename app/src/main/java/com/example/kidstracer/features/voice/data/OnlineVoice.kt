package com.example.kidstracer.features.voice.data

import com.example.kidstracer.features.mathteacher.data.KeyValueStore

/**
 * A grown-up's permission for the phone's speech app, which may send what a child says over the internet.
 * It is off until a grown-up turns it on behind the PIN. It belongs to this phone and to all children on it.
 */
class OnlineVoice(private val store: KeyValueStore) {
    var allowed: Boolean
        get() = store.getInt(KEY, 0) == 1
        set(v) = store.putInt(KEY, if (v) 1 else 0)

    companion object {
        const val KEY = "speech_online_allowed"
        /** Our own answer, next to Android's error numbers: only the speech app could listen here, and no grown-up has allowed it. */
        const val NOT_ALLOWED = -100

        /** True when a grown-up could help by allowing the speech app: there is no recogniser on the phone itself, or not for this language. */
        fun wouldHelp(allowed: Boolean, error: Int?) = !allowed && (error == NOT_ALLOWED || error == 12 || error == 13)
    }
}

/** One try at listening: in which language, and with the recogniser that works on the phone itself or with the phone's speech app. */
data class ListenWay(val tag: String, val onDevice: Boolean)

object ListenWays {
    private const val OWN = 2
    private const val APP = 3

    /**
     * The tries in their order. The recogniser on the phone itself never sends the voice away. The speech app may do so even when it is
     * asked to stay offline, so without [allowed] it is never in the list.
     */
    fun plan(tags: List<String>, hasOwn: Boolean, allowed: Boolean, preferOffline: Boolean, missing: (ListenWay) -> Boolean): List<ListenWay> {
        fun ways(onDevice: Boolean, most: Int) = tags.map { ListenWay(it, onDevice) }.filterNot(missing).take(most)
        val own = if (hasOwn && (preferOffline || !allowed)) ways(true, OWN) else emptyList()
        return own + if (allowed) ways(false, APP) else emptyList()
    }
}
