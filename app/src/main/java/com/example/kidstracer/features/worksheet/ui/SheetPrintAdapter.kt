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

/**
 * Prints the sheet, or saves it as a PDF (Android's print dialog offers "Save as PDF").
 * The layout is recomputed for whatever paper size the user picks.
 */
class SheetPrintAdapter(
    private val context: Context,
    private val spec: AssignmentSpec,
    private val library: GlyphLibrary,
) : PrintDocumentAdapter() {

    private var pdf: PrintedPdfDocument? = null
    private var plan: SheetPlan? = null

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        pdf = PrintedPdfDocument(context, newAttributes)
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val ms = newAttributes.mediaSize
        val wMils = ms?.widthMils ?: 8268
        val hMils = ms?.heightMils ?: 11692
        // Sheets are portrait; use the short side as width whatever orientation was picked.
        val w = minOf(wMils, hMils) / 1000f * 72f
        val h = maxOf(wMils, hMils) / 1000f * 72f
        val p = SheetPlanner(library).plan(spec, w, h)
        plan = p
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
        val doc = pdf
        val p = plan
        if (doc == null || p == null) {
            callback.onWriteFailed("Nothing to print")
            return
        }
        try {
            val renderer = SheetRenderer(library)
            for (i in p.pages.indices) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onWriteCancelled()
                    return
                }
                if (!inRanges(pages, i)) continue
                val page = doc.startPage(i)
                renderer.draw(page.canvas, p, i)
                doc.finishPage(page)
            }
            FileOutputStream(destination.fileDescriptor).use { doc.writeTo(it) }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback.onWriteFailed(e.message)
        } finally {
            doc.close()
            pdf = null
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
