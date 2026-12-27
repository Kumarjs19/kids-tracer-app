package com.example.kidstracer.features.arithmetic

import android.content.Context
import android.content.Intent

/** Opens the share sheet with the spoken-answer log as CSV text. */
fun shareVoiceLog(ctx: Context, csv: String) {
    val i = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "KidsTracer voice quiz log")
        putExtra(Intent.EXTRA_TEXT, csv)
    }
    ctx.startActivity(Intent.createChooser(i, "Share voice log"))
}
