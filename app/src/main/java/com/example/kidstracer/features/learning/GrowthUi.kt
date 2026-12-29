@file:OptIn(ExperimentalLayoutApi::class)

package com.example.kidstracer.features.learning

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.Activity
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.progress.Student
import com.example.kidstracer.ui.FitPage
import com.example.kidstracer.ui.PrimaryActionButton
import com.example.kidstracer.ui.Text
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

private val GOOD = Color(0xFF2E7D32)
private fun day(ms: Long) = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ms))

/** A grown-up listens and taps what the child could do. See [GrowthCheck]. */
@Composable
fun GrowthCheckScreen(student: Student, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val store = SharedPrefsStore(LocalContext.current)
    val formNo = rememberSaveable(student.id) { GrowthBook(store).next(student.id) }
    val form = GrowthCheck.forms[formNo]
    // -1 is the page that explains the check, and one after the last part shows how it went.
    var at by rememberSaveable { mutableIntStateOf(-1) }
    // The results so far, one after the other, so that turning the phone keeps them.
    var done by rememberSaveable { mutableStateOf("") }
    fun finish(right: Int) {
        val all = if (done.isEmpty()) "$right" else "$done,$right"
        if (at == GrowthPart.values().lastIndex) {
            GrowthBook(store).add(student.id, formNo, all.split(',').map { it.toInt() }, ProgressRepository(store).records(student.id).count { it.activity == Activity.LESSON })
        }
        done = all; at++
    }
    FitPage(gap = 12.dp, align = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(if (at in GrowthPart.values().indices) "✕ Stop" else "‹ Back") }
            Text("Growth check: ${student.name}", style = MaterialTheme.typography.titleMedium)
        }
        val part = GrowthPart.values().getOrNull(at)
        when {
            at < 0 -> {
                Text("About 5 minutes. You listen, your child reads, and you tap what went right.", style = MaterialTheme.typography.titleMedium)
                listOf("Sit together in a quiet place. The same grown-up does it every time.", "Do not help or correct. Say “Thank you” after every answer.", "When it gets too hard, tap “Too hard, go on”. That is fine.", "Do it before starting, and again every 4 weeks. The words are new each time.")
                    .forEach { Text("•  $it", Modifier.fillMaxWidth()) }
                PrimaryActionButton("Start", { at = 0 }, Modifier.fillMaxWidth())
            }
            part == GrowthPart.READING -> key(at) { ReadForAMinute(form, ::finish) }
            part != null -> key(at) { Cards(part, form, ::finish) }
            else -> {
                Text("Thank you, ${student.name}!", style = MaterialTheme.typography.titleLarge)
                GrowthLines(GrowthBook(store).all(student.id))
                PrimaryActionButton("Finish", onBack, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Top(part: GrowthPart, place: String) {
    Text("${part.ordinal + 1} of ${GrowthPart.values().size}: ${part.label}" + place, style = MaterialTheme.typography.titleMedium)
    Text(part.tell, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
}

@Composable
private fun Cards(part: GrowthPart, form: GrowthForm, onDone: (Int) -> Unit) {
    val cards = form.cards(part)
    var n by rememberSaveable { mutableIntStateOf(0) }
    var right by rememberSaveable { mutableIntStateOf(0) }
    fun next(ok: Boolean) { val r = right + if (ok) 1 else 0; if (n == cards.lastIndex) onDone(r) else { right = r; n++ } }
    Top(part, "  ·  ${n + 1}/${cards.size}")
    Box(Modifier.fillMaxWidth().heightIn(min = 170.dp).clip(RoundedCornerShape(20.dp)).background(Color.White).padding(16.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val long = cards[n].length > 10
            Text(cards[n], fontSize = if (long) 26.sp else 64.sp, lineHeight = if (long) 34.sp else 76.sp, textAlign = TextAlign.Center, color = Color(0xFF263238))
            if (part == GrowthPart.NUMBERS && n == 0) FlowRow(Modifier.widthIn(max = 200.dp).semantics { contentDescription = "Dots to count" }, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(form.dots) { Box(Modifier.size(28.dp).clip(RoundedCornerShape(50)).background(Color(0xFF1E88E5))) }
            }
        }
    }
    if (part == GrowthPart.LETTERS) Text("For you: ${GrowthCheck.hint(form.letters[n])}", style = MaterialTheme.typography.bodySmall)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = { next(false) }, Modifier.weight(1f).height(60.dp)) { Text("Not yet", fontSize = 18.sp) }
        Button(onClick = { next(true) }, Modifier.weight(1f).height(60.dp), colors = ButtonDefaults.buttonColors(containerColor = GOOD)) { Text("✓ Right", fontSize = 18.sp) }
    }
    // What was not asked counts as not yet.
    TextButton(onClick = { onDone(right) }) { Text("Too hard, go on") }
}

@Composable
private fun ReadForAMinute(form: GrowthForm, onDone: (Int) -> Unit) {
    var from by rememberSaveable { mutableLongStateOf(0L) }
    var took by rememberSaveable { mutableLongStateOf(0L) }
    // The places of the words that were not read right.
    var missed by rememberSaveable { mutableStateOf("") }
    var left by remember { mutableIntStateOf(60) }
    val out = missed.split(',').mapNotNull { it.toIntOrNull() }.toSet()
    val running = from > 0L && took == 0L
    val timeUp = took >= GrowthCheck.MINUTE_MS
    LaunchedEffect(running) {
        while (running) {
            val ms = SystemClock.elapsedRealtime() - from
            left = ((GrowthCheck.MINUTE_MS - ms + 999) / 1000).toInt().coerceAtLeast(0)
            if (ms >= GrowthCheck.MINUTE_MS) { took = GrowthCheck.MINUTE_MS; break }
            delay(200)
        }
    }
    Top(GrowthPart.READING, if (running) "  ·  $left s" else "")
    Text(when {
        from == 0L -> "Tap Start when your child begins to read. Tap each word that goes wrong. Wait 3 seconds before you say a word for them, and tap it too."
        timeUp -> "Time is up. Tap the last word that your child read."
        else -> "Tap each word that goes wrong. Tap “Read to the end” after the last word."
    }, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    var n = 0
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        form.story.forEach { l ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                l.split(' ').forEach { w ->
                    val i = n++
                    Text(w, Modifier.clip(RoundedCornerShape(8.dp)).background(if (i in out) Color(0xFFFFD9B8) else Color.Transparent)
                        .clickable(enabled = from > 0L) {
                            if (timeUp) onDone(GrowthCheck.perMinute(i + 1, out.count { it <= i }, took)) else missed = (if (i in out) out - i else out + i).joinToString(",")
                        }.padding(horizontal = 5.dp, vertical = 5.dp).then(if (i in out) Modifier.semantics { contentDescription = "$w, not yet" } else Modifier),
                        fontSize = 22.sp, color = Color(0xFF263238))
                }
            }
        }
    }
    if (from == 0L) PrimaryActionButton("Start", { from = SystemClock.elapsedRealtime() }, Modifier.fillMaxWidth())
    else if (!timeUp) PrimaryActionButton("Read to the end", { onDone(GrowthCheck.perMinute(form.storyWords.size, out.size, SystemClock.elapsedRealtime() - from)) }, Modifier.fillMaxWidth())
    if (from == 0L || timeUp) TextButton(onClick = { onDone(0) }) { Text(if (timeUp) "No word yet" else "Too hard, go on") }
}

/** Every part with its results so far, and a bar for the newest. */
@Composable
fun GrowthLines(all: List<Growth>) {
    if (all.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        GrowthPart.values().forEach { p ->
            Text(GrowthCheck.line(p, all), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            if (p != GrowthPart.READING) LinearProgressIndicator(progress = all.last().of(p) / GrowthCheck.total(p).toFloat(), modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = GOOD)
        }
        Text(if (all.size == 1) "This is the starting point, from ${day(all[0].atMs)}. The next check shows the change." else "From ${day(all[0].atMs)} to ${day(all.last().atMs)}, with ${all.last().lessons - all[0].lessons} lessons in between. Children also learn at school and at home, so this shows growth, not what caused it.", style = MaterialTheme.typography.bodySmall)
    }
}

/** On the parent dashboard. */
@Composable
fun GrowthSection(student: Student, onStart: () -> Unit) {
    val ctx = LocalContext.current; val book = GrowthBook(SharedPrefsStore(ctx)); val all = book.all(student.id)
    if (all.isEmpty()) Text("A 5-minute check of letter sounds, reading and numbers that you do together. Do it now and again in 4 weeks, and you see what has changed.")
    GrowthLines(all)
    val label = if (all.isEmpty()) "Do the first check" else "Check again"
    if (book.due(student.id)) Button(onClick = onStart, Modifier.fillMaxWidth()) { Text(label) }
    else {
        Text("Next check: from ${day(all.last().atMs + GrowthCheck.AGAIN_MS)}.", style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onStart) { Text("Check earlier") }
    }
}

/** In the teacher desk: who has been checked, who is next, and the table for a trial with a whole group. */
@Composable
fun GrowthOfTheClass(students: List<Student>, onStart: (Student) -> Unit) {
    val ctx = LocalContext.current; val book = GrowthBook(SharedPrefsStore(ctx))
    Text("Growth checks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Text("A 5-minute check of letter sounds, reading and numbers, before you start and every 4 weeks.", style = MaterialTheme.typography.bodySmall)
    students.forEach { s ->
        val all = book.all(s.id)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(s.name, fontWeight = FontWeight.Bold)
                Text(if (all.isEmpty()) "Not checked yet" else "${GrowthCheck.line(GrowthPart.LETTERS, all)}\n${GrowthCheck.line(GrowthPart.WORDS, all)}\n${GrowthCheck.line(GrowthPart.READING, all)}\n${GrowthCheck.line(GrowthPart.NUMBERS, all)}", style = MaterialTheme.typography.bodySmall)
            }
            if (book.due(s.id)) Button(onClick = { onStart(s) }) { Text("Check") } else TextButton(onClick = { onStart(s) }) { Text("Again") }
        }
    }
    val rows = students.map { Triple(book.code(it.id), it.grade, book.all(it.id)) }.filter { it.third.isNotEmpty() }
    if (rows.isNotEmpty()) {
        OutlinedButton(onClick = { share(ctx, GrowthCheck.table(rows)) }, Modifier.fillMaxWidth()) { Text("📤  Share the results as a table") }
        Text("The table has a code for each child, and no names, schools or dates.", style = MaterialTheme.typography.bodySmall)
    }
}

private fun share(ctx: Context, table: String) = ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "Growth checks"); putExtra(Intent.EXTRA_TEXT, table)
}, "Share the results"))
