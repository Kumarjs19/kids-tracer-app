package com.example.kidstracer.features.sketch

import com.example.kidstracer.features.worksheet.data.Pt
import kotlin.math.hypot

data class SketchStroke(val points: List<Pt>, val color: Long, val width: Float)

/**
 * Freehand drawing with undo and an eraser. Pure data: the screen only draws [strokes].
 * One pen stroke, one eraser drag and one clear are each a single undo step.
 */
class Sketch(private val maxUndo: Int = 60) {
    var strokes: List<SketchStroke> = emptyList()
        private set
    private val history = ArrayDeque<List<SketchStroke>>()
    private var live: MutableList<Pt>? = null
    private var liveColor = 0L
    private var liveWidth = 4f

    /** Puts saved strokes back (a resumed piece of work). Starts a fresh undo history. */
    fun load(saved: List<SketchStroke>) { strokes = saved; history.clear(); live = null }

    val canUndo: Boolean get() = history.isNotEmpty()
    val liveStroke: List<Pt> get() = live ?: emptyList()

    private fun snapshot() {
        history.addLast(strokes)
        while (history.size > maxUndo) history.removeFirst()
    }

    fun beginStroke(x: Float, y: Float, color: Long, width: Float) {
        live = mutableListOf(Pt(x, y)); liveColor = color; liveWidth = width
    }

    fun extend(x: Float, y: Float) { live?.add(Pt(x, y)) }

    /** Throws away the stroke being drawn without keeping it or touching undo history (a second finger landed). */
    fun cancelStroke() { live = null }

    fun endStroke() {
        val l = live ?: return
        live = null
        if (l.size < 2) return           // a tap makes no mark
        snapshot()
        strokes = strokes + SketchStroke(l.toList(), liveColor, liveWidth)
    }

    private var erasing = false
    fun beginErase() { erasing = false }

    /** Removes every stroke that passes within [radius] of (x, y). */
    fun erase(x: Float, y: Float, radius: Float): Boolean {
        val keep = strokes.filterNot { s -> touches(s, x, y, radius + s.width / 2f) }
        if (keep.size == strokes.size) return false
        if (!erasing) { snapshot(); erasing = true }
        strokes = keep
        return true
    }

    fun clear() { if (strokes.isEmpty()) return; snapshot(); strokes = emptyList() }

    fun undo(): Boolean {
        if (history.isEmpty()) return false
        strokes = history.removeLast()
        return true
    }

    private fun touches(s: SketchStroke, x: Float, y: Float, r: Float): Boolean {
        if (s.points.size == 1) return hypot(s.points[0].x - x, s.points[0].y - y) <= r
        for (i in 1 until s.points.size) if (segDist(x, y, s.points[i - 1], s.points[i]) <= r) return true
        return false
    }

    private fun segDist(px: Float, py: Float, a: Pt, b: Pt): Float {
        val dx = b.x - a.x; val dy = b.y - a.y
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0f) 0f else (((px - a.x) * dx + (py - a.y) * dy) / len2).coerceIn(0f, 1f)
        return hypot(px - (a.x + t * dx), py - (a.y + t * dy))
    }
}
