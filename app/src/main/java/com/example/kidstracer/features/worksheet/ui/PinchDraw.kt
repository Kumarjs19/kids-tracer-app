package com.example.kidstracer.features.worksheet.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * One finger draws. Two or more fingers only zoom and pan, and never leave a mark.
 *
 * - A stroke starts only after the finger has moved past the touch slop, so a pinch that begins with one finger
 *   landing a moment early does not start drawing.
 * - If a second finger lands during a stroke, the stroke is cancelled with [onDrawCancel] (the caller discards it),
 *   and the gesture stays a pinch until every finger is lifted, so a lifted finger cannot suddenly start drawing.
 * - A quick tap that did not draw or pinch, followed by another within 350 ms, is a double tap ([onDoubleTap]).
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
) {
    var lastTapAt = 0L
    var lastTapPos = Offset.Zero
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val slop = viewConfiguration.touchSlop
        var started = false
        var pinching = false
        var lastUp = down.uptimeMillis
        var lastPos = down.position
        do {
            val event = awaitPointerEvent()
            lastUp = event.changes.first().uptimeMillis
            val pressed = event.changes.filter { it.pressed }
            if (pressed.size >= 2) {
                if (started) { onDrawCancel(); started = false }
                pinching = true
                val zoom = event.calculateZoom()
                val pan = event.calculatePan()
                val centroid = event.calculateCentroid(useCurrent = true)
                if (zoom != 1f || pan != Offset.Zero) onPinch(centroid, pan, zoom)
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            } else if (!pinching && pressed.size == 1) {
                val ch = pressed[0]
                lastPos = ch.position
                if (!started) {
                    if ((ch.position - down.position).getDistance() > slop) {
                        started = true
                        onDrawStart(down.position)
                        onDraw(ch.position)
                        ch.consume()
                    }
                } else if (ch.positionChanged()) {
                    onDraw(ch.position)
                    ch.consume()
                }
            }
        } while (event.changes.any { it.pressed })
        if (started) onDrawEnd()
        else if (!pinching && lastUp - down.uptimeMillis < 300L) {
            if (lastUp - lastTapAt < 350L && (lastPos - lastTapPos).getDistance() < slop * 6) {
                lastTapAt = 0L
                onDoubleTap()
            } else { lastTapAt = lastUp; lastTapPos = lastPos }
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
