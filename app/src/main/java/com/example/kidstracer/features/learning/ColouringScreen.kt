@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.kidstracer.ui.InPage
import com.example.kidstracer.ui.PlayPage
import com.example.kidstracer.ui.pageHeight
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.progress.Student
import com.example.kidstracer.ui.KidsColors
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.PrimaryActionButton
import com.example.kidstracer.ui.SoftCard
import com.example.kidstracer.ui.counted
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics

private fun ink(c: Crayon) = Color(0xFF000000 or c.rgb.toLong())

/** Pictures made of shapes to colour: freely, by the name of the shape, or by a sum. */
@Composable
fun ColouringScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { SharedPrefsStore(context) }
    val learner = remember { ProgressRepository(store).current().id }
    val book = remember { ColourBook(store) }
    val voice = rememberLessonVoice()
    var pictureNo by rememberSaveable { mutableIntStateOf(0) }
    var game by rememberSaveable { mutableStateOf(ColourGame.FREE) }
    var crayon by rememberSaveable { mutableStateOf(Crayon.RED) }
    var seed by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    val picture = Colouring.PICTURES[pictureNo]
    val key = remember(picture, game, seed) { Colouring.key(game, picture, seed) }
    var colours by remember(picture, game, seed) { mutableStateOf(if (game == ColourGame.FREE) book.of(learner, picture) else List(picture.regions.size) { null }) }
    var note by remember(picture, game, seed) { mutableStateOf("") }
    val labels = remember(picture) { picture.regions.indices.map(picture::labelAt) }
    val done = key != null && colours == key.colours

    fun tellKey() { key?.let { voice.say((if (game == ColourGame.SUMS) "Work out the sum, then find its colour. " else "Find the shape, then find its colour. ") + it.aloud) } }
    LaunchedEffect(key, voice.ready) { tellKey() }
    LaunchedEffect(key) { if (key != null && key.lines.none { it.second == crayon }) crayon = key.lines.first().second }

    val tellAt = remember { BringIntoViewRequester() }
    LaunchedEffect(note, done) { if (note.isNotEmpty() || done) tellAt.bringIntoView() }

    fun tap(i: Int) {
        if (key != null && key.colours[i] != crayon) { note = key.tell(i); voice.say(note); return }
        colours = colours.toMutableList().also { it[i] = if (key == null && it[i] == crayon) null else crayon }
        note = ""
        if (key == null) book.save(learner, picture, colours) else if (colours == key.colours) voice.say("Everything has its colour. Well done!")
    }

    PlayPage(
        head = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("‹ Back") }
                Text("Colouring", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (!done) TextButton(onClick = { if (key == null) { colours = List(picture.regions.size) { null }; book.save(learner, picture, colours) } else seed = System.currentTimeMillis() }) { Text("Start again") }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Colouring.PICTURES.forEachIndexed { i, p -> FilterChip(selected = i == pictureNo, onClick = { pictureNo = i }, label = { Text(p.title, fontSize = 14.sp) }, modifier = Modifier.heightIn(min = 48.dp)) }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ColourGame.values().forEach { g -> FilterChip(selected = g == game, onClick = { game = g; seed = System.currentTimeMillis() }, label = { Text(g.label, fontSize = 14.sp) }, modifier = Modifier.heightIn(min = 48.dp)) }
            }
            // The list is the box of colours too, so that the colours that are needed are always in sight.
            if (key != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                key.lines.forEach { (what, c) ->
                    val chosen = c == crayon
                    Row(
                        Modifier.heightIn(min = 48.dp).clip(CircleShape).background(if (chosen) Color.White else Color.Transparent).border(if (chosen) 3.dp else 1.dp, KidsColors.slate, CircleShape)
                            .selectable(chosen, role = Role.RadioButton) { crayon = c }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(Modifier.size(24.dp).clip(CircleShape).background(ink(c)))
                        Text("$what: ${c.label}", fontSize = 18.sp)
                    }
                }
                if (voice.ready) TextButton(onClick = ::tellKey, Modifier.heightIn(min = 48.dp)) { Text("🔊 Hear it") }
            }
            // Above the picture, where the child is looking. The space stays the same, so that the picture does not jump under the finger.
            InPage {
                Column(Modifier.fillMaxWidth().heightIn(min = if (key == null) 0.dp else 100.dp).bringIntoViewRequester(tellAt), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                    if (done) {
                        MascotFeedback("Everything has its colour. Well done!", cheer = true)
                        PrimaryActionButton("Next picture", { pictureNo = (pictureNo + 1) % Colouring.PICTURES.size; seed = System.currentTimeMillis() }, Modifier.fillMaxWidth())
                    } else if (note.isNotEmpty()) MascotFeedback(note, thinking = true)
                    else Text(if (key == null) "Pick a colour, then tap a part. Tap it again to make it white." else "Tap a colour in the list, then tap its part.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                }
            }
        },
        picture = { sideways ->
            Canvas(
                Modifier.widthIn(max = if (sideways) pageHeight() - 32.dp else minOf(480.dp, pageHeight() * .5f)).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(Color.White)
                    .semantics {
                        contentDescription = "${picture.title} to colour"
                        customActions = picture.regions.mapIndexed { i, r -> CustomAccessibilityAction("Colour part ${i + 1}, a ${r.kind.label}${key?.labels?.get(i)?.takeIf { it.isNotEmpty() }?.let { ", $it" } ?: ""}") { tap(i); true } }
                    }
                    .pointerInput(picture, game, seed, crayon) { detectTapGestures { at -> picture.at(Pt(at.x / size.width * 100, at.y / size.height * 100))?.let(::tap) } },
            ) {
                val k = size.width / 100; val edge = Stroke(3.dp.toPx(), join = StrokeJoin.Round)
                picture.regions.forEachIndexed { i, r ->
                    val fill = colours[i]?.let(::ink) ?: Color.White; val m = Offset(r.middle.x * k, r.middle.y * k)
                    if (r.radius > 0f) { drawCircle(fill, r.radius * k, m); drawCircle(KidsColors.slate, r.radius * k, m, style = edge) }
                    else Path().apply { r.corners.forEachIndexed { n, p -> if (n == 0) moveTo(p.x * k, p.y * k) else lineTo(p.x * k, p.y * k) }; close() }.let { drawPath(it, fill); drawPath(it, KidsColors.slate, style = edge) }
                }
                // The sums go on top, each where its part can be seen.
                if (key != null) picture.regions.forEachIndexed { i, r ->
                    if (key.labels[i].isEmpty() || colours[i] != null) return@forEachIndexed
                    val l = labels[i]; val rows = if (l.stacked) key.labels[i].map { it.toString() } else listOf(key.labels[i])
                    drawIntoCanvas {
                        val paint = android.graphics.Paint().apply { isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER; color = 0xFF35445D.toInt(); textSize = l.size * k; typeface = android.graphics.Typeface.DEFAULT_BOLD }
                        rows.forEachIndexed { n, t -> it.nativeCanvas.drawText(t, l.at.x * k, l.at.y * k + paint.textSize * (.35f + (n - (rows.size - 1) / 2f) * .9f), paint) }
                    }
                }
            }
        },
        rest = {
            if (key == null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Crayon.values().forEach { c ->
                    Box(Modifier.size(52.dp).clip(CircleShape).background(ink(c)).border(if (c == crayon) 5.dp else 1.dp, KidsColors.slate, CircleShape).selectable(c == crayon, role = Role.RadioButton) { crayon = c }.semantics { contentDescription = c.label })
                }
            }
        },
    )
}
