package com.example.kidstracer.features.sketch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File

/** Loads pictures and PDF pages for tracing. Call from a background thread. */
object BitmapLoader {
    private const val MAX_DIM = 1600

    fun isPdf(ctx: Context, uri: Uri): Boolean =
        ctx.contentResolver.getType(uri) == "application/pdf" || uri.toString().lowercase().endsWith(".pdf")

    /** A photo or image from the gallery, shrunk to a sensible size. */
    fun loadImage(ctx: Context, uri: Uri): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight) }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }.getOrNull()

    /** A photo just taken by the camera app. Fixes the rotation stored in the file. */
    fun loadPhotoFile(file: File): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight) }
        val bmp = BitmapFactory.decodeFile(file.path, opts) ?: return null
        val degrees = when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees) }, true)
    }.getOrNull()

    /** Number of pages in a PDF, or 0 when it cannot be opened. */
    fun pdfPageCount(ctx: Context, uri: Uri): Int = withPdf(ctx, uri) { it.pageCount } ?: 0

    /** One PDF page drawn on a white background. */
    fun renderPdfPage(ctx: Context, uri: Uri, page: Int, width: Int = MAX_DIM): Bitmap? = withPdf(ctx, uri) { r ->
        val p = r.openPage(page.coerceIn(0, r.pageCount - 1))
        try {
            val scale = width.toFloat() / p.width
            val bmp = Bitmap.createBitmap(width, (p.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            Canvas(bmp).drawColor(Color.WHITE)
            p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        } finally { p.close() }
    }

    private fun <T> withPdf(ctx: Context, uri: Uri, f: (PdfRenderer) -> T): T? {
        var pfd: ParcelFileDescriptor? = null
        return try {
            pfd = ctx.contentResolver.openFileDescriptor(uri, "r") ?: return null
            val r = PdfRenderer(pfd)
            try { f(r) } finally { r.close() }
        } catch (e: Exception) { null } finally { runCatching { pfd?.close() } }
    }

    private fun sampleSize(w: Int, h: Int): Int {
        var s = 1
        while (w / (s * 2) >= MAX_DIM || h / (s * 2) >= MAX_DIM) s *= 2
        return s
    }
}
