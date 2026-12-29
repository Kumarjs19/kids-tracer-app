package com.example.kidstracer.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore

/** How the app looks and moves on this phone, chosen by a grown-up. */
object Comfort {
    /** Pictures stand still, pages do not slide and nothing is thrown in the air. What Tutu says stays the same. */
    var calm by mutableStateOf(false)
        private set
    /** On a phone held sideways the buttons stand at the left edge, where the other hand is. */
    var leftHanded by mutableStateOf(false)
        private set

    fun load(ctx: Context) = SharedPrefsStore(ctx).let { calm = it.getInt(CALM, 0) == 1; leftHanded = it.getInt(LEFT, 0) == 1 }
    fun beCalm(ctx: Context, on: Boolean) { calm = on; SharedPrefsStore(ctx).putInt(CALM, if (on) 1 else 0) }
    fun useLeft(ctx: Context, on: Boolean) { leftHanded = on; SharedPrefsStore(ctx).putInt(LEFT, if (on) 1 else 0) }

    private const val CALM = "comfort_calm"
    private const val LEFT = "comfort_left_handed"
}

@Composable
fun ComfortSwitches() {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        ComfortSwitch("🌙  Calm screen", "Pictures and pages stay still.", Comfort.calm) { Comfort.beCalm(ctx, it) }
        ComfortSwitch("✋  Left-handed", "Held sideways, the buttons are on the left.", Comfort.leftHanded) { Comfort.useLeft(ctx, it) }
    }
}

@Composable
private fun ComfortSwitch(name: String, what: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(on, role = Role.Switch, onValueChange = change).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(what, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = on, onCheckedChange = null)
    }
}

/** For grown-ups' pages: when the app was out of sight for five minutes, the PIN is asked again. Choosing a file or sharing takes less. */
@Composable
fun LockAfterAway(lock: () -> Unit) {
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val now by rememberUpdatedState(lock)
    DisposableEffect(owner) {
        var left = 0L
        val watch = androidx.lifecycle.LifecycleEventObserver { _, e ->
            val t = android.os.SystemClock.elapsedRealtime()
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) left = t
            if (e == androidx.lifecycle.Lifecycle.Event.ON_START && left > 0 && t - left >= AWAY_MS) now()
        }
        owner.lifecycle.addObserver(watch)
        onDispose { owner.lifecycle.removeObserver(watch) }
    }
}
private const val AWAY_MS = 5 * 60 * 1000L
