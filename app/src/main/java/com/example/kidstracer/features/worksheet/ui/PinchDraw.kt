package com.example.kidstracer.features.worksheet.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.kidstracer.features.worksheet.engine.Hand
import com.example.kidstracer.features.worksheet.engine.HandAct
import com.example.kidstracer.features.worksheet.engine.Touch

/**
 * One finger or a pen draws, two fingers zoom and slide, and a hand that rests on the glass is ignored. [Hand] has the rules.
 *
 * Positions are in this element's own coordinates. The element must not itself be zoomed (zoom the content inside it),
 * otherwise the fingers' coordinates would shift while pinching.
 */
suspend fun PointerInputScope.detectDrawOrPinch(
    onDrawStart: (Offset) -> Unit,
    onDraw: (Offset) -> Unit,
    onDrawEnd: () -> Unit,
    onDrawCancel: () -> Unit,
    onPinch: (centroid: Offset, pan: Offset, zoom: Float) -> Unit,
    onDoubleTap: () -> Unit = {},
    onTap: (Offset) -> Unit = {},
) {
    val hand = Hand(viewConfiguration.touchSlop)
    awaitEachGesture {
        var event = awaitPointerEvent()
        while (true) {
            val pressed = event.changes.filter { it.pressed }
            hand.on(event.changes.first().uptimeMillis, pressed.map { Touch(it.id.value, it.position.x, it.position.y, it.type == PointerType.Stylus) }).forEach { a ->
                when (a) {
                    is HandAct.Start -> onDrawStart(Offset(a.x, a.y))
                    is HandAct.Draw -> onDraw(Offset(a.x, a.y))
                    HandAct.End -> onDrawEnd()
                    HandAct.Cancel -> onDrawCancel()
                    HandAct.DoubleTap -> onDoubleTap()
                    is HandAct.Tap -> onTap(Offset(a.x, a.y))
                    HandAct.Pinch -> {
                        val zoom = event.calculateZoom(); val pan = event.calculatePan()
                        if (zoom != 1f || pan != Offset.Zero) onPinch(event.calculateCentroid(useCurrent = true), pan, zoom)
                    }
                }
            }
            if (hand.busy) event.changes.forEach { if (it.positionChanged()) it.consume() }
            if (pressed.isEmpty()) break
            event = awaitPointerEvent()
        }
    }
}

/** Hides the status and navigation bars while [enabled]; a swipe from the edge shows them briefly. Always restored. */
@Composable
fun FullScreenEffect(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(enabled) {
        var ctx: Context? = view.context
        while (ctx is ContextWrapper && ctx !is Activity) ctx = ctx.baseContext
        val window = (ctx as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (enabled && controller != null) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}
