@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.example.kidstracer.features.accounts

import com.example.kidstracer.ui.LockAfterAway
import com.example.kidstracer.ui.Text
import com.example.kidstracer.ui.counted
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role as TapRole
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.feedback.Neatness
import com.example.kidstracer.features.backup.BackupButton
import com.example.kidstracer.features.backup.DataNotes
import com.example.kidstracer.features.feedback.StrokeAnalyzer
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.mathteacher.data.teacherPin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import com.example.kidstracer.features.learning.CraftBook
import com.example.kidstracer.features.learning.GrowthCheckScreen
import com.example.kidstracer.features.learning.GrowthOfTheClass
import com.example.kidstracer.features.learning.CraftReview
import com.example.kidstracer.features.learning.craftsWaiting
import com.example.kidstracer.features.learning.PlansTab
import com.example.kidstracer.features.progress.PinGate
import com.example.kidstracer.features.progress.Student
import com.example.kidstracer.features.progress.StudentChip
import com.example.kidstracer.features.progress.rememberProgressRepository
import com.example.kidstracer.features.worksheet.data.Glyph
import com.example.kidstracer.features.worksheet.data.GlyphLibrary
import com.example.kidstracer.features.worksheet.data.Pt
import com.example.kidstracer.features.worksheet.data.StrokePath
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.SheetOwner
import com.example.kidstracer.features.worksheet.ui.ComposePathSink
import com.example.kidstracer.features.worksheet.ui.PaperTraceScreen
import com.example.kidstracer.features.worksheet.ui.PaperWork
import com.example.kidstracer.features.worksheet.ui.Stamp
import com.example.kidstracer.features.worksheet.ui.StampRow
import com.example.kidstracer.features.worksheet.ui.TracingScreen
import com.example.kidstracer.features.worksheet.ui.glyphEdge
import com.example.kidstracer.features.worksheet.ui.smooth
import com.example.kidstracer.features.worksheet.ui.WorksheetScreen
import com.example.kidstracer.features.worksheet.data.CursiveGlyphs
import com.example.kidstracer.features.worksheet.ui.glyphOffsetX
import com.example.kidstracer.features.worksheet.ui.glyphSpan
import com.example.kidstracer.features.worksheet.ui.rememberStrokeLibrary
import java.text.DateFormat
import java.util.Date

@Composable
fun rememberClassRepository(): ClassRepository {
    val ctx = LocalContext.current
    return remember { ClassRepository(SharedPrefsStore(ctx)) }
}

private fun stars(n: Int) = "⭐".repeat(n.coerceIn(0, 3))
internal fun dayText(ms: Long) = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ms))
private const val DAY_MS = 24L * 60 * 60 * 1000
/** When it was handed in and, once the teacher has looked at it, when that was. */
private fun datesOf(s: Submission) = "Sent ${whenText(s.submittedMs)}" + if (s.reviewed && s.reviewedMs > 0) "\nChecked ${whenText(s.reviewedMs)}" else ""

internal fun stampsOf(s: Submission): List<Stamp> =
    listOf(Stamp.sent(whenText(s.submittedMs))) + if (s.reviewed) listOf(Stamp.checked(if (s.reviewedMs > 0) whenText(s.reviewedMs) else "", s.teacherStars)) else emptyList()

internal fun whenText(ms: Long) = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

/** The grey guide letter with the child's own strokes drawn over it. */
@Composable
fun HandwritingView(glyph: Glyph?, strokes: List<List<Pt>>, modifier: Modifier = Modifier) {
    Canvas(modifier.clipToBounds().background(Color.White)) {
        val edge = glyphEdge(glyph); val wide = 1f + 2f * edge / 100f
        val k = size.width / (glyphSpan(glyph) * wide)
        val ox = glyphSpan(glyph) * edge / 100f + if (glyph != null) glyphOffsetX(glyph) else 0f
        drawLine(Color(0xFF1E88E5), Offset(0f, (66.67f + edge) * k), Offset(size.width, (66.67f + edge) * k), 2f)
        glyph?.strokes?.forEach { st ->
            val p = Path()
            StrokePath.emit(st.segments, ComposePathSink(p), k, k, ox * k, edge * k)
            drawPath(p, Color(0xFFD0D0D0), style = Stroke(width = 9f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        strokes.forEach { s ->
            if (s.size > 1) drawPath(smooth(s.map { Offset((it.x + ox) * k, (it.y + edge) * k) }), Color(0xFF1565C0), style = Stroke(width = 3f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Everything that was traced, as the child wrote it. [marks] adds the score and the tips, [neat] what only a grown-up reads. */
@Composable
fun TracedWork(items: List<ItemResult>, library: GlyphLibrary?, marks: Boolean, neat: Boolean = false) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    items.forEach { item ->
        val word = library?.shapes(item.item)?.singleOrNull()?.takeIf { CursiveGlyphs.isWord(item.item) }
        val skipped = item.chars.none { it.completed }
        Text(CursiveGlyphs.labelled(item.item) + if (skipped) "  —  skipped" else if (marks) "  —  ${item.score}/100" else "", style = MaterialTheme.typography.titleMedium)
        if (!skipped) item.chars.forEach { c ->
            if (word != null) HandwritingView(word, c.strokes, Modifier.fillMaxWidth().aspectRatio(glyphSpan(word) / 100f))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (word == null) HandwritingView(library?.glyph(c.ch), c.strokes, Modifier.size(96.dp))
                Column {
                    if (!c.completed) Text("${CursiveGlyphs.labelled(c.ch.toString())}: skipped")
                    else if (marks) {
                        if (word == null) Text("${CursiveGlyphs.labelled(c.ch.toString())}: ${c.score}/100")
                        Text("on the line ${c.onLinePct}% · covered ${c.coveragePct}%", style = MaterialTheme.typography.bodySmall)
                        if (neat) (word ?: library?.glyph(c.ch))?.let { g -> remember(c) { Neatness.of(g, c.strokes) } }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        c.tips.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}

/** The child's own work once more. The marks show only when the teacher lets them. */
@Composable
private fun MyWorkScreen(sub: Submission, a: ClassAssignment, library: GlyphLibrary, owner: SheetOwner, onBack: () -> Unit) {
    BackHandler { onBack() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = onBack) { Text("‹ Back") }
        Text("My work: ${a.spec.title}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(if (sub.paper.isEmpty()) "Grey is the letter. Blue is your own line." else "This is what you wrote.", style = MaterialTheme.typography.bodyMedium)
        Text(datesOf(sub), style = MaterialTheme.typography.bodySmall)
        if (sub.reviewed && sub.comment.isNotBlank()) Text("Your teacher says: “${sub.comment}”")
        if (sub.paper.isNotEmpty()) PaperWork(a.spec, library, sub.paper, stampsOf(sub), owner) else { StampRow(stampsOf(sub)); TracedWork(sub.items, library, marks = sub.visibleToStudent(a)) }
    }
}

// ───────────────────────────── Student: "My assignments" ─────────────────────────────

@Composable
fun MyAssignmentsScreen(onBack: () -> Unit) {
    val progress = rememberProgressRepository()
    val classes = rememberClassRepository()
    val library = rememberStrokeLibrary()
    var version by remember { mutableIntStateOf(0) }
    var activeId by rememberSaveable { mutableStateOf<String?>(null) }
    var onPaper by rememberSaveable { mutableStateOf(false) }
    var looking by remember { mutableStateOf<Pair<Submission, ClassAssignment>?>(null) }
    val ctx = LocalContext.current
    fun sent(sub: Submission, to: ClassAssignment, who: Student) { PhoneNotices.tell(ctx, "Work was sent", "${who.name} sent “${to.spec.title}”" + if (sub.isLate(to)) ", late." else ".") }
    var feedback by remember { mutableStateOf<Pair<Submission, ClassAssignment>?>(null) }
    val student = remember(version) { progress.current() }

    val a = remember(activeId, version) { classes.assignments().firstOrNull { it.id == activeId } }
    looking?.let { (sub, asg) -> if (library != null) { MyWorkScreen(sub, asg, library, Papers.owner(student, dayText(sub.submittedMs))) { looking = null }; return } }
    if (a != null && library != null && onPaper) {
        PaperTraceScreen(a.spec.copy(workId = a.id), library, onBack = { activeId = null }, sendTo = "Send to teacher", onSend = { pages -> feedback = classes.submit(a.id, student.id, emptyList(), pages).also { sent(it, a, student) } to a; activeId = null; version++ })
        return
    }
    if (a != null && library != null) {
        TracingScreen(
            spec = a.spec.copy(workId = a.id), library = library, onBack = { activeId = null },
            onSubmit = { items -> feedback = classes.submit(a.id, student.id, items).also { sent(it, a, student) } to a; activeId = null; version++ },
        )
        return
    }
    val mine = remember(version) { classes.forStudent(student) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Spacer(Modifier.weight(1f))
            StudentChip(progress, onChanged = { version++ })
        }
        Text("My assignments", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        if (student.grade.isNotBlank()) Text("Class: ${student.grade}", style = MaterialTheme.typography.bodySmall)
        val now = System.currentTimeMillis(); val board = remember(version) { WorkBoard.of(student, mine, classes.submissions(), now) }
        key(student.id) { NoticeList(NoticeBook.student(student.id), Notices.forStudent(board, now)) }
        if (mine.isNotEmpty()) Text("${board.sent} of ${mine.size} done", style = MaterialTheme.typography.titleMedium)
        if (mine.isEmpty()) {
            Text("No assignments yet. Your teacher can set work for your class or for you in the Teacher desk.")
        }
        // In the same order as for the parent: what is overdue first, then what is to do.
        board.lines.map { it.assignment }.forEach { asg ->
            val status = classes.status(asg.id, student.id)
            val latest = classes.submissionsFor(asg.id, student.id).lastOrNull()
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(asg.spec.title, style = MaterialTheme.typography.titleMedium)
                    Text("Trace: ${asg.spec.readable.take(40)}  ·  ${asg.spec.repeats}× each", style = MaterialTheme.typography.bodySmall)
                    if (asg.note.isNotBlank()) Text("Teacher's note: ${asg.note}", style = MaterialTheme.typography.bodySmall)
                    if (asg.dueMs > 0) {
                        val overdue = status == ReviewStatus.NOT_STARTED && System.currentTimeMillis() > asg.dueMs
                        Text("Due ${dayText(asg.dueMs)}" + if (overdue) " — overdue" else "", style = MaterialTheme.typography.bodySmall,
                            color = if (overdue) MaterialTheme.colorScheme.error else Color.Unspecified)
                    }
                    val late = latest?.isLate(asg) == true
                    val shown = latest?.takeIf { it.visibleToStudent(asg) && it.marked }
                    when (status) {
                        ReviewStatus.NOT_STARTED -> Text("Not done yet")
                        ReviewStatus.SUBMITTED -> Text(
                            (if (shown != null) "Sent ✓ — your score ${shown.score}/100 ${stars(StrokeAnalyzer.starsFor(shown.score))}. Waiting for your teacher."
                            else "Sent ✓ — your teacher will share your score after checking it.") + if (late) " (late)" else "",
                        )
                        ReviewStatus.REVIEWED -> {
                            Text("Checked by your teacher ${stars(latest?.teacherStars ?: 0)}${if (latest?.marked == true) "  ·  ${latest.finalScore}/100" else ""}", fontWeight = FontWeight.Bold)
                            if (!latest?.comment.isNullOrBlank()) Text("“${latest?.comment}”")
                        }
                    }
                    if (latest != null) Text(datesOf(latest), style = MaterialTheme.typography.bodySmall)
                    // The whole page first: that is the worksheet as the teacher made it.
                    Button(enabled = library != null, onClick = { onPaper = true; activeId = asg.id }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(if (status == ReviewStatus.NOT_STARTED) "📝 Write on the worksheet" else "📝 Do the worksheet again")
                    }
                    OutlinedButton(enabled = library != null, onClick = { onPaper = false; activeId = asg.id }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("✍ Trace step by step") }
                    if (latest != null) TextButton(enabled = library != null, onClick = { looking = latest to asg }) { Text("👀 See my work") }
                }
            }
        }
    }
    feedback?.let { (sub, asg) ->
        val visible = sub.visibleToStudent(asg) && sub.marked
        AlertDialog(
            onDismissRequest = { feedback = null },
            confirmButton = { TextButton(onClick = { feedback = null }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { looking = sub to asg; feedback = null }) { Text("See my work") } },
            title = { Text(if (visible) "Sent! ${stars(StrokeAnalyzer.starsFor(sub.score))}" else "Sent! ✓") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (visible) {
                        Text("Your tracing score: ${sub.score} out of 100", fontWeight = FontWeight.Bold)
                        sub.tips().forEach { Text("• $it") }
                        Text("Your teacher will look at it too.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("Your teacher will check your work and then show you how you did.")
                    }
                }
            },
        )
    }
}

// ───────────────────────────── Teacher desk ─────────────────────────────

@Composable
fun TeacherDeskScreen(onBack: () -> Unit) {
    var unlocked by rememberSaveable { mutableStateOf(false) }
    if (!unlocked) { PinGate(onUnlocked = { unlocked = true }, onBack = onBack, desk = true); return }
    LockAfterAway { unlocked = false }

    val progress = rememberProgressRepository()
    val classes = rememberClassRepository()
    val library = rememberStrokeLibrary()
    var version by remember { mutableIntStateOf(0) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var pendingSpec by remember { mutableStateOf<AssignmentSpec?>(null) }
    var reviewing by rememberSaveable { mutableStateOf<String?>(null) }
    var toDelete by remember { mutableStateOf<ClassAssignment?>(null) }
    val students = remember(version) { progress.students() }
    var notDeleted by remember { mutableStateOf<RemovalNews?>(null) }
    val ctx = LocalContext.current
    fun remove(id: String, name: String) { notDeleted = RemovalNews.delete(ctx, id, name); version++ }
    var sharing by rememberSaveable { mutableStateOf<String?>(null) }
    var growth by rememberSaveable { mutableStateOf<String?>(null) }

    if (creating) {
        WorksheetScreen(onBack = { creating = false }, onAssign = { pendingSpec = it }, onShare = { spec, lib ->
            runCatching { WorkPdf.share(ctx, WorkPdf.make(ctx, Papers.fileName(spec.title, ""), spec, lib, listOf(Paper(null, null))), spec.title, "Worksheet: ${spec.title}") }.onFailure { noPdf(ctx) }
        })
        pendingSpec?.let { spec ->
            AssignDialog(spec, students, onCancel = { pendingSpec = null }, onAssign = { grade, ids, note, due, reveal ->
                val set = classes.assign(spec, grade, ids, note, due, reveal)
                if (set != null) {
                    PhoneNotices.tell(ctx, "New assignment", "“${spec.title}” for ${set.targetLabel(students)}.")
                    pendingSpec = null; creating = false; tab = 2; version++; true
                } else false
            })
        }
        return
    }

    val subs = remember(version) { classes.submissions() }
    val toShare = sharing?.let { id -> classes.assignments().firstOrNull { it.id == id } }
    if (toShare != null && library != null) { SharePapersScreen(toShare, students, subs, library) { sharing = null }; return }
    val open = reviewing?.let { id -> subs.firstOrNull { it.id == id } }
    if (open != null) {
        BackHandler { reviewing = null }
        ReviewDetail(
            sub = open, student = students.firstOrNull { it.id == open.studentId }, name = students.firstOrNull { it.id == open.studentId }?.name ?: "Removed student",
            title = classes.assignments().firstOrNull { it.id == open.assignmentId }?.spec?.title ?: "Deleted assignment",
            spec = classes.assignments().firstOrNull { it.id == open.assignmentId }?.spec, library = library, onBack = { reviewing = null },
            onSave = { comment, stars, score -> classes.review(open.id, comment, stars, score)
                PhoneNotices.tell(ctx, "Work was checked", "${students.firstOrNull { it.id == open.studentId }?.name ?: "A student"}: “${classes.assignments().firstOrNull { it.id == open.assignmentId }?.spec?.title ?: "Assignment"}”.")
                reviewing = null; version++ },
        )
        return
    }

    val growing = growth?.let { id -> students.firstOrNull { it.id == id } }
    if (growing != null) { key(growing.id) { GrowthCheckScreen(growing) { growth = null; version++ } }; return }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("Teacher desk", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        DataNotes()
        key(version) { RemovalNotes(onAgain = { remove(it.id, it.name) }, onKept = { version++ }) }
        notDeleted?.let { n -> RemovalDialog(n, onAgain = { remove(n.id, n.name) }, onClose = { notDeleted = null }) }
        val pending = subs.count { !it.reviewed } + remember(version, students) { craftsWaiting(CraftBook(SharedPrefsStore(ctx)), students) }
        val tabs = listOf("Class", if (pending > 0) "Review ($pending)" else "Review", "Assign", "Students", "Plans")
        // All five fit side by side, unless the writing on this phone is set to large.
        if (LocalDensity.current.fontScale > 1.15f) ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) { tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) } }
        else TabRow(selectedTabIndex = tab) { tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }) { Text(t, Modifier.heightIn(min = 48.dp).wrapContentHeight(), fontSize = 13.sp, textAlign = TextAlign.Center) } } }
        when (tab) {
            1 -> ReviewList(subs, students, classes.assignments(), pending, { waiting -> CraftReview(students, waiting, version) { version++ } }) { reviewing = it }
            2 -> {
                Button(onClick = { creating = true }, Modifier.fillMaxWidth().height(56.dp)) { Text("＋  New assignment") }
                val all = remember(version) { classes.assignments() }
                val sentIn = remember(subs) { subs.map { it.assignmentId to it.studentId }.toSet() }
                if (all.isEmpty()) Text("No assignments yet. Make one, then choose a grade or students.")
                all.forEach { a ->
                    val targets = students.filter { a.appliesTo(it) }
                    val done = targets.count { (a.id to it.id) in sentIn }
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(a.spec.title, style = MaterialTheme.typography.titleMedium)
                            Text("For: ${a.targetLabel(students)}", style = MaterialTheme.typography.bodySmall)
                            Text("Trace: ${a.spec.readable.take(40)}  ·  ${a.spec.repeats}× each", style = MaterialTheme.typography.bodySmall)
                            Text("$done of ${targets.size} submitted" + if (a.dueMs > 0) "  ·  due ${dayText(a.dueMs)}" else "", style = MaterialTheme.typography.bodySmall)
                            Text("Score shown to student: ${a.reveal.label.lowercase()}", style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(enabled = library != null, onClick = { sharing = a.id }) { Text("📤 Share papers") }
                                TextButton(onClick = { toDelete = a }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
            3 -> { StudentsTab(progress, classes, students, ::remove) { version++ }; DeskPin() }
            4 -> PlansTab(students)
            else -> InsightsTab(students, classes.assignments(), subs) { growth = it.id }
        }
    }
    toDelete?.let { a ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            confirmButton = { TextButton(onClick = { classes.deleteAssignment(a.id); toDelete = null; version++ }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
            title = { Text("Delete “${a.spec.title}”?") },
            text = { Text("The assignment and all submitted work for it will be removed from this phone.") },
        )
    }
}

/** The teacher's desk can get a PIN of its own, so that the PIN of the parents' page does not open it, and the other way round. */
@Composable
private fun DeskPin() {
    val ctx = LocalContext.current
    val own = remember { teacherPin(ctx) }
    var has by remember { mutableStateOf(own.isSet()) }
    var choosing by remember { mutableStateOf(false) }
    var entry by remember { mutableStateOf("") }
    Text("PIN of this desk", style = MaterialTheme.typography.titleMedium)
    Text(if (has) "The teacher desk has its own PIN. The parent PIN does not open it." else "The parent PIN also opens the teacher desk. If teachers and parents share this phone, give the desk its own PIN.")
    OutlinedButton(onClick = { choosing = true }) { Text(if (has) "Change the desk PIN" else "Give the desk its own PIN") }
    if (has) TextButton(onClick = { own.clear(); has = false }) { Text("Use the parent PIN again") }
    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false; entry = "" },
        confirmButton = { TextButton(enabled = entry.length == 4, onClick = { if (own.set(entry)) { has = true; choosing = false; entry = "" } }) { Text("Save PIN") } },
        dismissButton = { TextButton(onClick = { choosing = false; entry = "" }) { Text("Cancel") } },
        title = { Text("New PIN for the teacher desk") },
        text = {
            OutlinedTextField(
                value = entry, onValueChange = { if (it.length <= 4) entry = it.filter(Char::isDigit) }, label = { Text("4 digits") }, singleLine = true,
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
            )
        },
    )
}

@Composable
private fun AssignDialog(
    spec: AssignmentSpec,
    students: List<Student>,
    onCancel: () -> Unit,
    onAssign: (grade: String, ids: List<String>, note: String, dueMs: Long, reveal: RevealMode) -> Boolean,
) {
    var grade by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var dueDays by remember { mutableIntStateOf(0) }
    var reveal by remember { mutableStateOf(RevealMode.INSTANT) }
    val chosen = remember { mutableStateListOf<String>() }
    val grades = remember(students) { students.map { it.grade }.filter { it.isNotBlank() }.distinct() }
    AlertDialog(
        onDismissRequest = onCancel,
        confirmButton = {
            TextButton(onClick = { val due = if (dueDays == 0) 0L else System.currentTimeMillis() + dueDays * DAY_MS
                if (!onAssign(grade, chosen.toList(), note, due, reveal)) error = "Choose a grade or at least one student." }) { Text("Assign") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
        title = { Text("Assign “${spec.title}”") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = grade, onValueChange = { grade = it.take(16) }, singleLine = true,
                    label = { Text("Whole grade (e.g. Grade 1)") })
                if (grades.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        grades.take(4).forEach { g -> AssistChip(onClick = { grade = g }, label = { Text(g) }) }
                    }
                }
                Text("…and/or selected students", style = MaterialTheme.typography.labelLarge)
                students.forEach { s ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(s.id in chosen, role = TapRole.Checkbox) { if (it) chosen.add(s.id) else chosen.remove(s.id) },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(checked = s.id in chosen, onCheckedChange = null)
                        Text(if (s.grade.isBlank()) s.name else "${s.name}  (${s.grade})")
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it.take(120) }, label = { Text("Note for students (optional)") })
                Text("Due", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "No date", 3 to "3 days", 7 to "1 week", 14 to "2 weeks").forEach { (d, label) ->
                        FilterChip(selected = dueDays == d, onClick = { dueDays = d }, label = { Text(label) })
                    }
                }
                Text("Student sees score and tips", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RevealMode.values().forEach { m -> FilterChip(selected = reveal == m, onClick = { reveal = m }, label = { Text(m.label) }) }
                }
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

@Composable
private fun ReviewList(subs: List<Submission>, students: List<Student>, assignments: List<ClassAssignment>, pending: Int, crafts: @Composable (waiting: Boolean) -> Unit, onOpen: (String) -> Unit) {
    if (subs.isEmpty() && pending == 0) {
        Text("Nothing submitted yet. When a student finishes an assignment it shows up here with automatic feedback.")
        crafts(false)
        return
    }
    fun name(s: Submission) = students.firstOrNull { it.id == s.studentId }?.name ?: "Removed student"
    fun title(s: Submission) = assignments.firstOrNull { it.id == s.assignmentId }?.spec?.title ?: "Deleted assignment"
    val (todo, done) = subs.sortedByDescending { it.submittedMs }.partition { !it.reviewed }
    if (pending > 0) Text("Waiting for review", style = MaterialTheme.typography.titleMedium)
    todo.forEach { s ->
        OutlinedButton(onClick = { onOpen(s.id) }, Modifier.fillMaxWidth()) {
            Text("${name(s)} · ${title(s)} · ${if (s.paper.isEmpty()) "${s.score}/100" else "worksheet page"}\n${whenText(s.submittedMs)}")
        }
    }
    crafts(true)
    if (done.isNotEmpty()) Text("Reviewed", style = MaterialTheme.typography.titleMedium)
    if (subs.size >= ClassRepository.MAX_SUBMISSIONS * 9 / 10) Text("This phone keeps ${ClassRepository.MAX_SUBMISSIONS} pieces of work. After that the oldest checked ones are removed, and then older tries that a child has sent again.", style = MaterialTheme.typography.bodySmall)
    done.forEach { s ->
        TextButton(onClick = { onOpen(s.id) }, Modifier.fillMaxWidth()) {
            Text("${name(s)} · ${title(s)} · ${if (s.marked) "${s.finalScore}/100" else "worksheet page"} ${stars(s.teacherStars)}\n${datesOf(s)}")
        }
    }
    crafts(false)
}

@Composable
private fun ReviewDetail(
    sub: Submission, student: Student?, name: String, title: String, spec: AssignmentSpec?, library: GlyphLibrary?,
    onBack: () -> Unit, onSave: (comment: String, stars: Int, score: Int) -> Unit,
) {
    var markText by remember { mutableStateOf(if (sub.teacherScore >= 0) sub.teacherScore.toString() else "") }
    var comment by remember { mutableStateOf(sub.comment) }
    var starsPicked by remember { mutableIntStateOf(sub.teacherStars) }
    val mark = markText.toIntOrNull()?.coerceIn(0, 100) ?: -1
    // Stars that the teacher did not pick follow the mark. A written page has none until there is a mark.
    val given = if (starsPicked > 0) starsPicked else if (mark >= 0 || sub.paper.isEmpty()) StrokeAnalyzer.starsFor(if (mark >= 0) mark else sub.score).coerceAtLeast(1) else 0
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = onBack) { Text("‹ Back") }
        Text("$name — $title", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Submitted ${whenText(sub.submittedMs)}" + if (sub.paper.isEmpty()) "  ·  automatic score ${sub.score}/100" else "  ·  written on the worksheet", style = MaterialTheme.typography.bodySmall)
        if (sub.reviewed && sub.reviewedMs > 0) Text("Checked ${whenText(sub.reviewedMs)}", style = MaterialTheme.typography.bodySmall)
        if (sub.paper.isNotEmpty()) {
            Text("The app does not mark a written page. Please look at it and give a mark.", style = MaterialTheme.typography.bodyMedium)
            if (library != null && spec != null) PaperWork(spec, library, sub.paper, stampsOf(sub), student?.let { Papers.owner(it, dayText(sub.submittedMs)) })
        } else {
            StampRow(stampsOf(sub))
            Text("Automatic feedback (rules, not AI):", style = MaterialTheme.typography.titleMedium)
            sub.tips().forEach { Text("• $it") }
            TracedWork(sub.items, library, marks = true, neat = true)
        }
        OutlinedTextField(
            value = markText, onValueChange = { markText = it.filter(Char::isDigit).take(3) }, singleLine = true,
            label = { Text(if (sub.paper.isEmpty()) "Your mark out of 100 (leave empty to keep ${sub.score})" else "Your mark out of 100") }, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(value = comment, onValueChange = { comment = it.take(ClassRepository.COMMENT_MAX) }, label = { Text("Your comment for the student") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Your rating:")
            (1..3).forEach { n -> FilterChip(selected = given == n, onClick = { starsPicked = n }, label = { Text(stars(n)) }) }
        }
        if (given == 0) Text("Give a mark or pick stars first.", style = MaterialTheme.typography.bodySmall)
        Button(enabled = given > 0, onClick = { onSave(comment, given, mark) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(if (sub.reviewed) "Update review" else "Mark as reviewed")
        }
        val ctx = LocalContext.current
        if (library != null && spec != null && student != null) OutlinedButton(
            onClick = {
                runCatching {
                    val file = WorkPdf.make(ctx, Papers.fileName(title, student.name), spec, library, listOf(Paper(Papers.owner(student, dayText(sub.submittedMs)), sub)))
                    WorkPdf.share(ctx, file, title, Papers.mail(title, student, PaperPick.LATEST), student.email)
                }.onFailure { noPdf(ctx) }
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text("📤 Send this paper to the parent") }
    }
}

private fun noPdf(ctx: android.content.Context) = android.widget.Toast.makeText(ctx, "The PDF could not be made. Is there space left on this phone?", android.widget.Toast.LENGTH_LONG).show()

@Composable
private fun StudentsTab(progress: com.example.kidstracer.features.progress.ProgressRepository, classes: ClassRepository, students: List<Student>, onRemove: (String, String) -> Unit, onChanged: () -> Unit) {
    var editing by remember { mutableStateOf<Student?>(null) }
    var creating by remember { mutableStateOf(false) }
    var remove by remember { mutableStateOf<Student?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current

    Button(onClick = { creating = true }, Modifier.fillMaxWidth().height(52.dp)) { Text("＋  New student profile") }
    BackupButton(Modifier.fillMaxWidth(), onRestored = onChanged)
    Text("${counted(students.size, "student")} on this phone", style = MaterialTheme.typography.bodySmall)
    students.forEach { s ->
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(s.name, style = MaterialTheme.typography.titleMedium)
                Text(listOf(s.grade, s.school).filter { it.isNotBlank() }.joinToString("  ·  ").ifEmpty { "No grade or school yet" }, style = MaterialTheme.typography.bodySmall)
                if (s.email.isNotBlank()) Text(s.email, style = MaterialTheme.typography.bodySmall)
                Row {
                    TextButton(onClick = { editing = s }) { Text("Edit") }
                    TextButton(onClick = { remove = s }) { Text("Remove") }
                }
            }
        }
    }
    if (creating || editing != null) {
        ProfileDialog(
            initial = editing,
            onCancel = { creating = false; editing = null },
            onSave = { name, grade, school, email ->
                val r = progress.saveProfile(editing?.id, name, grade, school, email)
                if (r.error == null) { creating = false; editing = null; onChanged() }
                r.error
            },
        )
    }
    remove?.let { s ->
        AlertDialog(
            onDismissRequest = { remove = null },
            confirmButton = { TextButton(onClick = { onRemove(s.id, s.name); remove = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { remove = null }) { Text("Cancel") } },
            title = { Text("Remove ${s.name}?") },
            text = { Text("Their practice history, lesson levels, stickers, saved writing and submitted work are deleted from this phone." + if (students.size == 1) " A new, empty profile takes their place." else "") },
        )
    }
    Divider()
    Text("Who can sign in", style = MaterialTheme.typography.titleMedium)
    Role.values().forEach { r ->
        Text(
            (if (r.onThisPhone) "✓ " else "◌ ") + r.label + if (r.onThisPhone) "" else "  — needs the school server (not built yet)",
            style = MaterialTheme.typography.bodySmall,
        )
    }
    Text("Emails are saved with the profile but not checked or used to sign in yet.", style = MaterialTheme.typography.bodySmall)
}

/** Create or edit a student: name, grade, school and (optional) email. [onSave] returns an error text or null. */
@Composable
private fun ProfileDialog(initial: Student?, onCancel: () -> Unit, onSave: (String, String, String, String) -> String?) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var grade by remember { mutableStateOf(initial?.grade ?: "") }
    var school by remember { mutableStateOf(initial?.school ?: "") }
    var email by remember { mutableStateOf(initial?.email ?: "") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        confirmButton = { TextButton(onClick = { error = onSave(name, grade, school, email) ?: "" }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
        title = { Text(if (initial == null) "New student" else "Edit ${initial.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it.take(24) }, singleLine = true, label = { Text("Student name") })
                OutlinedTextField(value = grade, onValueChange = { grade = it.take(16) }, singleLine = true, label = { Text("Grade / class (e.g. Grade 1)") })
                OutlinedTextField(value = school, onValueChange = { school = it.take(40) }, singleLine = true, label = { Text("School") })
                OutlinedTextField(
                    value = email, onValueChange = { email = it.take(60) }, singleLine = true, label = { Text("Parent or student email (optional)") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Email),
                )
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

/** Class overview and per-student analysis from submitted assignments. */
@Composable
private fun InsightsTab(students: List<Student>, assignments: List<ClassAssignment>, subs: List<Submission>, onGrowth: (Student) -> Unit) {
    var grade by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf<Student?>(null) }
    val grades = remember(students) { students.map { it.grade }.filter { it.isNotBlank() }.distinct() }
    val now = System.currentTimeMillis()
    NoticeList(NoticeBook.TEACHER, remember(assignments, subs, students) { Notices.forTeacher(students, assignments, subs, now) }, phone = true)
    if (grades.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = grade.isEmpty(), onClick = { grade = "" }, label = { Text("Everyone") })
        grades.forEach { g -> FilterChip(selected = grade == g, onClick = { grade = g }, label = { Text(g) }) }
    }
    ClassOverview(remember(assignments, subs, students, grade) { ClassBoard.of(students, assignments, subs, now, grade) })
    GrowthOfTheClass(students.filter { grade.isEmpty() || it.grade == grade }, onGrowth)
    if (subs.isEmpty()) {
        Text("Insights appear after students submit assignments: who is doing well, which letters need practice, and whether scores are improving.")
        return
    }
    Text("Each student", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    val rows = remember(students, assignments, subs, grade) { Analytics.classRows(students, assignments, subs, grade) }
    val scored = rows.map { it.second.avgScore }.filter { it >= 0 }
    Text(
        "Class average: ${if (scored.isEmpty()) "–" else (scored.average().toInt().toString() + "/100")}  ·  " +
            "${counted(rows.count { it.second.waitingForReview > 0 }, "student")} waiting for review",
        style = MaterialTheme.typography.bodyMedium,
    )
    Text("Students who need the most help are first.", style = MaterialTheme.typography.bodySmall)
    rows.forEach { (s, i) ->
        OutlinedButton(onClick = { detail = s }, Modifier.fillMaxWidth()) {
            Text(
                "${s.name}  ·  " + if (i.avgScore < 0) (if (i.submitted > 0) "not marked yet" else "nothing submitted") else "avg ${i.avgScore}/100  ${trendArrow(i.trend)}" +
                    "\n${i.submitted} of ${i.assigned} assignments" + if (i.late > 0) "  ·  ${i.late} late" else "",
            )
        }
    }
    detail?.let { s ->
        val i = Analytics.forStudent(s, assignments, subs)
        AlertDialog(
            onDismissRequest = { detail = null },
            confirmButton = { TextButton(onClick = { detail = null }) { Text("Close") } },
            title = { Text(s.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(listOf(s.grade, s.school, s.email).filter { it.isNotBlank() }.joinToString("  ·  "), style = MaterialTheme.typography.bodySmall)
                    Text("Submitted ${i.submitted} of ${i.assigned}  ·  waiting for review ${i.waitingForReview}  ·  late ${i.late}")
                    if (i.avgScore >= 0) Text("Average ${i.avgScore}/100, latest ${i.latestScore}/100  ${trendArrow(i.trend)}", fontWeight = FontWeight.Bold)
                    if (i.lastActiveMs > 0) Text("Last submitted ${whenText(i.lastActiveMs)}", style = MaterialTheme.typography.bodySmall)
                    if (i.weakLetters.isNotEmpty()) {
                        Text("Needs practice", style = MaterialTheme.typography.labelLarge)
                        Text(i.weakLetters.joinToString("   ") { "${it.ch}  ${it.avgScore}" })
                        Text("Tip: make an assignment with just these letters.", style = MaterialTheme.typography.bodySmall)
                    } else if (i.submitted > 0) Text("No weak letters — all average ${Analytics.WEAK_BELOW}+.")
                    if (i.topTips.isNotEmpty()) {
                        Text("Most common advice", style = MaterialTheme.typography.labelLarge)
                        i.topTips.forEach { Text("• $it") }
                    }
                }
            },
        )
    }
}

private fun trendArrow(t: Int) = when { t >= 5 -> "▲ improving"; t <= -5 -> "▼ dropping"; else -> "● steady" }
