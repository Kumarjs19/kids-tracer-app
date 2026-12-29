package com.example.kidstracer.features.worksheet.ui

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import com.example.kidstracer.features.worksheet.data.GlyphLibrary
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.SheetPlan
import com.example.kidstracer.features.worksheet.engine.SheetPlanner
import java.io.FileOutputStream
import java.io.OutputStream

/**
 * Prints the sheet, or saves it as a PDF (Android's print dialog offers "Save as PDF").
 * The layout is recomputed for whatever paper size the user picks.
 */
class SheetPrintAdapter(
    private val context: Context,
    private val spec: AssignmentSpec,
    private val library: GlyphLibrary,
) : PrintDocumentAdapter() {

    private var paper: PrintAttributes? = null
    private var plan: SheetPlan? = null

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val p = layOut(newAttributes)
        val info = PrintDocumentInfo.Builder("kidstracer_${spec.title.filter { it.isLetterOrDigit() }.ifEmpty { "sheet" }}.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(p.pages.size)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        try {
            val written = FileOutputStream(destination.fileDescriptor).use { write(pages, it) { cancellationSignal?.isCanceled == true } }
            when {
                written == null -> callback.onWriteCancelled()
                written.isEmpty() -> callback.onWriteFailed("Nothing to print")
                else -> callback.onWriteFinished(written)
            }
        } catch (e: Exception) {
            callback.onWriteFailed(e.message)
        }
    }

    internal fun layOut(attributes: PrintAttributes): SheetPlan {
        paper = attributes
        val wMils = attributes.mediaSize?.widthMils ?: 8268
        val hMils = attributes.mediaSize?.heightMils ?: 11692
        // Sheets are portrait; use the short side as width whatever orientation was picked.
        return SheetPlanner(library).plan(spec, minOf(wMils, hMils) / 1000f * 72f, maxOf(wMils, hMils) / 1000f * 72f).also { plan = it }
    }

    /**
     * Writes the asked [pages] and says which ones they were, or null when it was cancelled. Android may ask again for other
     * pages without a new layout, so each call makes its own document.
     */
    internal fun write(pages: Array<out PageRange>, out: OutputStream, cancelled: () -> Boolean = { false }): Array<PageRange>? {
        val p = plan ?: return emptyArray()
        val doc = PrintedPdfDocument(context, paper ?: return emptyArray())
        try {
            val renderer = SheetRenderer(library)
            val asked = p.pages.indices.filter { inRanges(pages, it) }
            for (i in asked) {
                if (cancelled()) return null
                val page = doc.startPage(i)
                renderer.draw(page.canvas, p, i)
                doc.finishPage(page)
            }
            if (asked.isNotEmpty()) doc.writeTo(out)
            return asked.map { PageRange(it, it) }.toTypedArray()
        } finally {
            doc.close()
        }
    }

    private fun inRanges(ranges: Array<out PageRange>, index: Int) =
        ranges.any { index >= it.start && index <= it.end }

    companion object {
        fun print(context: Context, spec: AssignmentSpec, library: GlyphLibrary) {
            val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
            val attrs = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
            pm.print("KidsTracer – ${spec.title}", SheetPrintAdapter(context, spec, library), attrs)
        }
    }
}
