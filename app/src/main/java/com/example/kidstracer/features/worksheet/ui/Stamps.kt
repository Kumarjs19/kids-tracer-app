package com.example.kidstracer.features.worksheet.ui

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas

/** A rubber stamp on finished work: what happened, and the date and time of it. */
class Stamp(val word: String, val date: String, val color: Int) {
    companion object {
        fun sent(date: String) = Stamp("SENT", date, 0xFF1565C0.toInt())
        fun checked(date: String, stars: Int) = Stamp("CHECKED " + "★".repeat(stars.coerceIn(0, 3)), date, 0xFF2E7D32.toInt())
    }
}

private const val STAMP_W = 172f
private const val STAMP_H = 45f
/** How far from the top edge of a page the stamps stand, so that they end above the line with the name and the date. */
internal const val STAMP_TOP = 4f
private const val STAMP_GAP = 8f

internal fun stampsWidth(n: Int): Float = if (n == 0) 0f else n * STAMP_W + (n - 1) * STAMP_GAP

/** Puts [stamps] side by side with their right end at [right], in page points. A little crooked, as a hand would. */
internal fun drawStamps(canvas: android.graphics.Canvas, stamps: List<Stamp>, right: Float, top: Float) {
    val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.2f }
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    stamps.forEachIndexed { i, s ->
        val x = right - (stamps.size - i) * STAMP_W - (stamps.size - 1 - i) * STAMP_GAP
        val mid = x + STAMP_W / 2f
        edge.color = s.color; text.color = s.color
        canvas.save()
        canvas.rotate(if (i % 2 == 0) -2f else 2f, mid, top + STAMP_H / 2f)
        canvas.drawRoundRect(RectF(x, top, x + STAMP_W, top + STAMP_H), 8f, 8f, edge)
        text.textSize = 17f
        canvas.drawText(s.word, mid, top + if (s.date.isEmpty()) 30f else 20f, text)
        text.textSize = 14f
        // A long date in another language is made smaller instead of running over the edge.
        text.measureText(s.date).let { if (it > STAMP_W - 12f) text.textSize *= (STAMP_W - 12f) / it }
        canvas.drawText(s.date, mid, top + 39f, text)
        canvas.restore()
    }
}

/** The stamps by themselves, above work that was traced letter by letter. */
@Composable
fun StampRow(stamps: List<Stamp>) {
    val w = 2 * STAMP_W + STAMP_GAP + 8f; val h = STAMP_H + 12f
    Canvas(Modifier.fillMaxWidth().aspectRatio(w / h)) {
        val s = size.width / w
        withTransform({ scale(s, s, pivot = Offset.Zero) }) { drawIntoCanvas { drawStamps(it.nativeCanvas, stamps, 4f + stampsWidth(stamps.size), 6f) } }
    }
}
