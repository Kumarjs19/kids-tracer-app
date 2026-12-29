package com.example.kidstracer.features.mathteacher.data

import android.content.Context
import com.example.kidstracer.features.backup.KeptStore
import com.example.kidstracer.features.backup.keptStore
import java.util.UUID

/** Everything the app saves on this phone. Behind it is one [KeptStore] for the whole app, which checks lists and keeps a second copy. */
class SharedPrefsStore private constructor(val kept: KeptStore) : KeyValueStore by kept {
    constructor(context: Context) : this(keptStore(context))
}

/** Random, anonymous per-install id used only for server-side rate limiting. */
object InstallId {
    fun get(store: KeyValueStore): String =
        store.getString("install_id") ?: UUID.randomUUID().toString().also { store.putString("install_id", it) }
}

/** The PIN that opens the teacher's desk. */
fun deskPin(ctx: Context): ParentPin = ParentPin.ofDesk(teacherPin(ctx), parentPin(ctx))
fun teacherPin(ctx: Context): ParentPin = pinAt(ctx, ParentPin.TEACHER)
fun parentPin(ctx: Context): ParentPin = pinAt(ctx, ParentPin.PARENT)

private fun pinAt(ctx: Context, place: String): ParentPin = ctx.applicationContext.let { app ->
    ParentPin(
        SharedPrefsStore(app), now = { System.currentTimeMillis() }, upMs = { android.os.SystemClock.elapsedRealtime() },
        // Counted by Android 7 and newer. Before that only the clock is left.
        start = { android.provider.Settings.Global.getInt(app.contentResolver, "boot_count", 0) },
        place = place,
    )
}
