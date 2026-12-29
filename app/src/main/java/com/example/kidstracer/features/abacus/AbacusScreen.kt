@file:OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.kidstracer.features.abacus

import com.example.kidstracer.ui.Text
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.common.NumberPad
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressRepository
import kotlin.math.abs
import kotlin.math.min

private enum class Mode(val label: String) { FREE("Play"), MAKE("Make the number"), READ("Read the number") }

private val RED = Color(0xFFE53935)
private val BLUE = Color(0xFF1E88E5)
private val ORANGE = Color(0xFFFB8C00)
private val BROWN = Color(0xFF8D6E63)
private val WOOD = Color(0xFFFFF3E0)
private val BAR = Color(0xFF5D4037)

/** Counting frame (tens and ones) and soroban, with "make this number" and "read this number" challenges. */
@Composable
fun AbacusScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val progress = remember { ProgressRepository(SharedPrefsStore(context)) }
    var kind by rememberSaveable { mutableStateOf(AbacusKind.COUNTING_FRAME) }
    var rods by rememberSaveable { mutableIntStateOf(2) }
    var mode by rememberSaveable { mutableStateOf(Mode.FREE) }
    var easy by rememberSaveable { mutableStateOf(true) }

    val abacus = remember(kind, rods) { Abacus(kind, rods) }
    var tick by remember(kind, rods) { mutableIntStateOf(0) }
    var challenge by remember(kind, rods, mode, easy) { mutableStateOf<AbacusChallenge?>(null) }
    var typed by remember(kind, rods, mode, easy) { mutableStateOf("") }
    var feedback by remember(kind, rods, mode, easy) { mutableStateOf("") }

    fun newChallenge() {
        typed = ""; feedback = ""; abacus.clear()
        val max = if (easy) min(20, abacus.maxValue) else abacus.maxValue
        when (mode) {
            Mode.FREE -> challenge = null
            Mode.MAKE -> challenge = AbacusChallenge.random(ChallengeKind.MAKE, max)
            Mode.READ -> {
                val c = AbacusChallenge.random(ChallengeKind.READ, max)
                abacus.setValue(c.target); challenge = c
            }
        }
        tick++
    }
    LaunchedEffect(kind, rods, mode, easy) { newChallenge() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Spacer(Modifier.weight(1f))
        }
        Text("Abacus", fontSize = 28.sp, fontWeight = FontWeight.Bold)

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            AbacusKind.values().forEach { k ->
                FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Rods:")
            listOf(2, 3).forEach { n -> FilterChip(selected = rods == n, onClick = { rods = n }, label = { Text("$n") }) }
            Spacer(Modifier.width(8.dp))
            Text(if (rods == 2) "tens · ones" else "hundreds · tens · ones", style = MaterialTheme.typography.bodySmall)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Mode.values().forEach { m ->
                FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label) })
            }
        }
        if (mode != Mode.FREE) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Easy numbers (up to 20)", Modifier.weight(1f))
                Switch(checked = easy, onCheckedChange = { easy = it })
            }
        }

        // Value / task line
        when (mode) {
            Mode.FREE -> Text("Number: ${abacus.value.also { tick }}", fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Mode.MAKE -> Text("Make  ${challenge?.target ?: ""}", fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Mode.READ -> Text("What number is this?  ${if (typed.isEmpty()) "?" else typed}", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }

        AbacusCanvas(abacus, tick, onChanged = { tick++ }, enabled = mode != Mode.READ)

        if (kind == AbacusKind.COUNTING_FRAME) {
            Text("Beads slid to the right count. 10 beads on the ones rod make 1 ten.", style = MaterialTheme.typography.bodySmall)
        } else {
            Text("Top bead = 5, each bottom bead = 1. Push beads to the middle bar to count them.", style = MaterialTheme.typography.bodySmall)
        }

        if (feedback.isNotEmpty()) Text(feedback, style = MaterialTheme.typography.titleMedium)

        when (mode) {
            Mode.FREE -> OutlinedButton(onClick = { abacus.clear(); tick++ }) { Text("Clear") }
            Mode.MAKE -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val c = challenge ?: return@Button
                    val ok = c.isMade(abacus)
                    progress.record(Activity.ABACUS, "MAKE", if (ok) 1 else 0, 1)
                    if (ok) { feedback = "⭐ Yes! That is ${c.target}."; } else {
                        feedback = "Not yet — you have ${abacus.value}. Try again!"
                    }
                }) { Text("Check") }
                OutlinedButton(onClick = { abacus.clear(); tick++ }) { Text("Clear") }
                OutlinedButton(onClick = ::newChallenge) { Text("Next ›") }
            }
            Mode.READ -> {
                NumberPad(
                    onDigit = { if (typed.length < 3) typed += it },
                    onBackspace = { typed = typed.dropLast(1) },
                    onOk = {
                        val c = challenge ?: return@NumberPad
                        val ok = c.isReadCorrect(typed.toIntOrNull())
                        progress.record(Activity.ABACUS, "READ", if (ok) 1 else 0, 1)
                        if (ok) feedback = "⭐ Right! It is ${c.target}." else { feedback = "Look at the beads again."; typed = "" }
                    },
                )
                OutlinedButton(onClick = ::newChallenge) { Text("Next number ›") }
            }
        }
    }
}

@Composable
internal fun AbacusCanvas(abacus: Abacus, tick: Int, onChanged: () -> Unit, enabled: Boolean) {
    val height = if (abacus.kind == AbacusKind.COUNTING_FRAME) (abacus.rods * 70).dp else 260.dp
    Column {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .background(WOOD)
                .pointerInput(abacus, enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { p ->
                        val g = if (abacus.kind == AbacusKind.COUNTING_FRAME) FrameGeometry(abacus.rods, size.width.toFloat(), size.height.toFloat())
                        else null
                        if (g != null) frameTap(abacus, g, p)
                        else sorobanTap(abacus, size.width.toFloat(), size.height.toFloat(), p)
                        onChanged()
                    }
                },
        ) {
            tick.let { }
            if (abacus.kind == AbacusKind.COUNTING_FRAME) drawFrame(abacus) else drawSoroban(abacus)
        }
        val labels = when (abacus.rods) { 2 -> listOf("Tens", "Ones"); 3 -> listOf("Hundreds", "Tens", "Ones"); else -> emptyList() }
        if (abacus.kind == AbacusKind.SOROBAN) {
            Row(Modifier.fillMaxWidth()) {
                labels.forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
        }
    }
}

// ───────────────────────── counting frame ─────────────────────────

private class FrameGeometry(val rods: Int, val w: Float, val h: Float) {
    val pad = 16f
    val rowH = h / rods
    val slot = (w - 2 * pad) / 10f
    val radius = min(slot * 0.46f, rowH * 0.36f)
    fun rowCenterY(rod: Int) = rowH * (rod + 0.5f)
    /** Centre x of bead [i] (0..9) when [counted] beads sit on the right. */
    fun beadX(i: Int, counted: Int): Float =
        if (i < 10 - counted) pad + (i + 0.5f) * slot else w - pad - (9.5f - i) * slot
}

private fun DrawScope.drawFrame(a: Abacus) {
    val g = FrameGeometry(a.rods, size.width, size.height)
    for (rod in 0 until a.rods) {
        val y = g.rowCenterY(rod)
        drawLine(BAR, Offset(g.pad / 2, y), Offset(size.width - g.pad / 2, y), strokeWidth = 6f)
        val c = a.frameCount(rod)
        for (i in 0 until 10) {
            drawCircle(if (i < 5) RED else BLUE, g.radius, Offset(g.beadX(i, c), y))
            drawCircle(Color(0x33FFFFFF), g.radius * 0.45f, Offset(g.beadX(i, c) - g.radius * 0.25f, y - g.radius * 0.3f))
        }
        if (rod < a.rods - 1) drawLine(Color(0x22000000), Offset(0f, g.rowH * (rod + 1)), Offset(size.width, g.rowH * (rod + 1)), 2f)
    }
}

private fun frameTap(a: Abacus, g: FrameGeometry, p: Offset) {
    val rod = (p.y / g.rowH).toInt().coerceIn(0, a.rods - 1)
    val c = a.frameCount(rod)
    var best = -1
    var bestD = Float.MAX_VALUE
    for (i in 0 until 10) {
        val d = abs(g.beadX(i, c) - p.x)
        if (d < bestD) { bestD = d; best = i }
    }
    if (best >= 0 && bestD <= g.slot * 0.7f) a.tapFrameBead(rod, best)
}

// ───────────────────────── soroban ─────────────────────────

private fun DrawScope.drawSoroban(a: Abacus) {
    val w = size.width
    val h = size.height
    val beam = h * 0.30f
    val bh = (h - beam) / 5.4f
    val cw = w / a.rods
    val bw = min(cw * 0.78f, 120f)
    drawRect(BAR, Offset(0f, beam - 5f), Size(w, 10f))
    for (rod in 0 until a.rods) {
        val cx = cw * (rod + 0.5f)
        drawLine(Color(0xFF9E9E9E), Offset(cx, 0f), Offset(cx, h), strokeWidth = 5f)
        // heaven bead
        val hy = if (a.heavenDown(rod)) beam - bh / 2 - 6f else bh * 0.6f
        bead(cx, hy, bw, bh * 0.9f, ORANGE)
        // earth beads
        val e = a.earthUp(rod)
        for (p in 0 until 4) {
            val y = if (p < e) beam + bh * (p + 0.5f) + 6f else h - bh * (3.5f - p)
            bead(cx, y, bw, bh * 0.9f, BROWN)
        }
    }
}

private fun DrawScope.bead(cx: Float, cy: Float, bw: Float, bh: Float, color: Color) {
    drawRoundRect(color, Offset(cx - bw / 2, cy - bh / 2), Size(bw, bh), CornerRadius(bh / 2, bh / 2))
    drawRoundRect(Color(0x33FFFFFF), Offset(cx - bw * 0.3f, cy - bh * 0.35f), Size(bw * 0.4f, bh * 0.25f), CornerRadius(bh / 4, bh / 4))
}

private fun sorobanTap(a: Abacus, w: Float, h: Float, p: Offset) {
    val beam = h * 0.30f
    val bh = (h - beam) / 5.4f
    val cw = w / a.rods
    val rod = (p.x / cw).toInt().coerceIn(0, a.rods - 1)
    if (p.y < beam) { a.tapHeaven(rod); return }
    var best = -1
    var bestD = Float.MAX_VALUE
    val e = a.earthUp(rod)
    for (pos in 0 until 4) {
        val y = if (pos < e) beam + bh * (pos + 0.5f) + 6f else h - bh * (3.5f - pos)
        val d = abs(y - p.y)
        if (d < bestD) { bestD = d; best = pos }
    }
    if (best >= 0 && bestD <= bh) a.tapEarthBead(rod, best)
}
