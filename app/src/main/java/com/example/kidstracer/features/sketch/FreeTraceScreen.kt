@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.kidstracer.features.sketch

import com.example.kidstracer.ui.Text
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onSizeChanged
import com.example.kidstracer.features.worksheet.engine.ViewState
import com.example.kidstracer.features.worksheet.engine.ViewTransform
import com.example.kidstracer.features.worksheet.ui.detectDrawOrPinch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.kidstracer.features.worksheet.data.Pt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class Tool { PEN, ERASER }

private const val FREE_MAX_ZOOM = 5f

private val PEN_COLORS = listOf(0xFF1565C0L, 0xFFD32F2FL, 0xFF2E7D32L, 0xFF212121L)

/**
 * Trace over your own picture: a photo from the camera, an image from the gallery, a PDF page,
 * or a blank page. The picture is shown faintly; draw on top with the pen, take strokes back
 * with Undo, or rub them out with the eraser.
 */
@Composable
fun FreeTraceScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sketch = remember { Sketch() }
    var tick by remember { mutableIntStateOf(0) }
    var tool by remember { mutableStateOf(Tool.PEN) }
    var color by remember { mutableStateOf(PEN_COLORS[0]) }
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var strength by remember { mutableFloatStateOf(0.45f) }
    var pdfUri by remember { mutableStateOf<Uri?>(null) }
    var pdfPages by remember { mutableIntStateOf(0) }
    var pdfPage by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var vs by remember { mutableStateOf(ViewState.FIT) }
    var canvasW by remember { mutableFloatStateOf(0f) }
    var canvasH by remember { mutableFloatStateOf(0f) }

    fun show(bmp: Bitmap?, failMsg: String) {
        if (bmp == null) message = failMsg else { image = bmp; message = "" }
        sketch.clear(); tick++
        vs = ViewState.FIT
        busy = false
    }

    fun loadPdfPage(uri: Uri, page: Int) {
        busy = true
        scope.launch { show(withContext(Dispatchers.IO) { BitmapLoader.renderPdfPage(ctx, uri, page) }, "That PDF page could not be opened.") }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            if (withContext(Dispatchers.IO) { BitmapLoader.isPdf(ctx, uri) }) {
                val n = withContext(Dispatchers.IO) { BitmapLoader.pdfPageCount(ctx, uri) }
                if (n == 0) { message = "That PDF could not be opened."; busy = false; return@launch }
                pdfUri = uri; pdfPages = n; pdfPage = 0
                loadPdfPage(uri, 0)
            } else {
                pdfUri = null; pdfPages = 0
                show(withContext(Dispatchers.IO) { BitmapLoader.loadImage(ctx, uri) }, "That picture could not be opened.")
            }
        }
    }

    // The photo is only needed until it is on the screen, so it does not stay on the phone.
    val photoFile = remember { File(ctx.cacheDir, "camera").apply { mkdirs() }.let { File(it, "trace_photo.jpg") } }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (!ok) { photoFile.delete(); return@rememberLauncherForActivityResult }
        busy = true; pdfUri = null; pdfPages = 0
        scope.launch { show(withContext(Dispatchers.IO) { BitmapLoader.loadPhotoFile(photoFile).also { photoFile.delete() } }, "The photo could not be opened.") }
    }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("Trace a picture", style = MaterialTheme.typography.titleLarge)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", photoFile)
                camera.launch(uri)
            }) { Text("📷 Camera") }
            OutlinedButton(onClick = { picker.launch(arrayOf("image/*", "application/pdf")) }) { Text("🖼 Image / PDF") }
            OutlinedButton(onClick = { image = null; pdfUri = null; pdfPages = 0; sketch.clear(); vs = ViewState.FIT; tick++ }) { Text("📄 Blank") }
        }
        if (pdfPages > 1) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = pdfPage > 0 && !busy, onClick = { pdfPage--; pdfUri?.let { loadPdfPage(it, pdfPage) } }) { Text("‹ Page") }
                Text("Page ${pdfPage + 1} of $pdfPages")
                TextButton(enabled = pdfPage < pdfPages - 1 && !busy, onClick = { pdfPage++; pdfUri?.let { loadPdfPage(it, pdfPage) } }) { Text("Page ›") }
            }
        }
        if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)

        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = tool == Tool.PEN, onClick = { tool = Tool.PEN }, label = { Text("✏ Pen") })
            FilterChip(selected = tool == Tool.ERASER, onClick = { tool = Tool.ERASER }, label = { Text("⌫ Eraser") })
            PEN_COLORS.forEach { c ->
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Color(c))
                        .border(if (c == color && tool == Tool.PEN) 3.dp else 0.dp, Color.Gray, CircleShape)
                        .clickable { color = c; tool = Tool.PEN },
                )
            }
            OutlinedButton(enabled = sketch.canUndo, onClick = { sketch.undo(); tick++ }) { Text("↶ Undo") }
            OutlinedButton(onClick = { sketch.clear(); tick++ }) { Text("Clear") }
        }
        if (image != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Picture", style = MaterialTheme.typography.bodySmall)
                Slider(value = strength, onValueChange = { strength = it }, valueRange = 0.15f..1f, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth().border(1.dp, Color.LightGray)) {
            val current by rememberUpdatedState(vs)
            Canvas(
                Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .clipToBounds()
                    .onSizeChanged { canvasW = it.width.toFloat(); canvasH = it.height.toFloat() }
                    .pointerInput(tool, color) {
                        fun local(o: Offset): Offset {
                            val w = size.width.toFloat(); val h = size.height.toFloat()
                            val (x, y) = ViewTransform.toContent(current, w, h, w, h, 1f, o.x, o.y)
                            return Offset(x, y)
                        }
                        // One finger draws; two fingers zoom and slide the picture and drawing together, never drawing.
                        detectDrawOrPinch(
                            onDrawStart = { o ->
                                val p = local(o)
                                if (tool == Tool.PEN) sketch.beginStroke(p.x, p.y, color, 7f)
                                else { sketch.beginErase(); sketch.erase(p.x, p.y, 22f) }
                                tick++
                            },
                            onDraw = { o ->
                                val p = local(o)
                                if (tool == Tool.PEN) sketch.extend(p.x, p.y) else sketch.erase(p.x, p.y, 22f)
                                tick++
                            },
                            onDrawEnd = { if (tool == Tool.PEN) sketch.endStroke(); tick++ },
                            onDrawCancel = { sketch.cancelStroke(); tick++ },
                            onPinch = { c, pan, z ->
                                val w = size.width.toFloat(); val h = size.height.toFloat()
                                vs = ViewTransform.pinch(current, w, h, w, h, 1f, c.x, c.y, pan.x, pan.y, z, maxZoom = FREE_MAX_ZOOM)
                            },
                            onDoubleTap = { vs = ViewState.FIT },
                        )
                    },
            ) {
                tick.let { }
                withTransform({
                    translate(ViewTransform.originX(vs, size.width, size.width, 1f), ViewTransform.originY(vs, size.height, size.height, 1f))
                    scale(vs.zoom, vs.zoom, pivot = Offset.Zero)
                }) {
                image?.let { bmp ->
                    val scale = minOf(size.width / bmp.width, size.height / bmp.height)
                    val w = (bmp.width * scale).toInt().coerceAtLeast(1)
                    val h = (bmp.height * scale).toInt().coerceAtLeast(1)
                    drawImage(
                        bmp.asImageBitmap(),
                        srcOffset = IntOffset.Zero, srcSize = IntSize(bmp.width, bmp.height),
                        dstOffset = IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()),
                        dstSize = IntSize(w, h), alpha = strength,
                    )
                }
                sketch.strokes.forEach { drawStroke(it.points, Color(it.color), it.width) }
                if (sketch.liveStroke.size > 1) drawStroke(sketch.liveStroke, Color(color), 7f)
                }
            }
            // Zoom buttons sit on the picture itself, always in view, for anyone who finds pinching hard.
            val zoomStep = { f: Float ->
                if (canvasW > 0f) vs = ViewTransform.pinch(vs, canvasW, canvasH, canvasW, canvasH, 1f, canvasW / 2f, canvasH / 2f, 0f, 0f, f, maxZoom = FREE_MAX_ZOOM)
            }
            Row(Modifier.align(Alignment.BottomEnd).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalButton(onClick = { zoomStep(1f / 1.3f) }) { Text("－") }
                FilledTonalButton(onClick = { vs = ViewState.FIT }) { Text("Fit") }
                FilledTonalButton(onClick = { zoomStep(1.3f) }) { Text("＋") }
            }
            if (busy) CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
        Text(
            if (image == null) "Pick a picture, PDF or take a photo, then trace over it. Or draw on the blank page."
            else "Trace over the faded picture. One finger draws; two fingers zoom and slide. Double-tap fits it again.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStroke(pts: List<Pt>, color: Color, width: Float) {
    if (pts.size < 2) return
    val p = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
    drawPath(p, color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
