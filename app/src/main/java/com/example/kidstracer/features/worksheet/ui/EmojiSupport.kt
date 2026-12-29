package com.example.kidstracer.features.worksheet.ui

import android.graphics.Paint
import android.os.Build

/** Newer emoji are missing on older phones; a missing one would draw as an empty box, so we check first. */
object EmojiSupport {
    private val paint by lazy { Paint() }
    private val cache = HashMap<String, Boolean>()

    fun canDraw(emoji: String): Boolean = cache.getOrPut(emoji) {
        // Every phone from Android 8 has a colour emoji font; hasGlyph can wrongly say no for emoji.
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && paint.hasGlyph(emoji))
    }
}
