package com.example.kidstracer.features.accounts

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import com.example.kidstracer.features.progress.Student
import com.example.kidstracer.ui.Text
import com.example.kidstracer.ui.counted

private val CHECKED = Color(0xFF2E7D32)
private val WAITING = Color(0xFF1E88E5)
private val TO_DO = Color(0xFFBDBDBD)
private val OVERDUE = Color(0xFFC62828)
private fun WorkState.color() = when (this) { WorkState.OVERDUE -> OVERDUE; WorkState.TO_DO -> Color(0xFF616161); WorkState.WAITING -> WAITING; WorkState.CHECKED -> CHECKED }
private fun WorkState.sign() = when (this) { WorkState.OVERDUE -> "⏰"; WorkState.TO_DO -> "✏️"; WorkState.WAITING -> "📤"; WorkState.CHECKED -> "✅" }

@Composable
private fun Head(t: String) = Text(t, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

/** Numbers side by side, two rows when there are more than three. */
@Composable
private fun Tiles(all: List<Triple<String, Int, Color>>) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    all.chunked(if (all.size == 4) 2 else 3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (label, n, color) ->
                Card(Modifier.weight(1f)) {
                    Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$n", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = color)
                        Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

/** One bar for all the work: checked, with the teacher, overdue and still to do. */
@Composable
private fun ShareBar(checked: Int, waiting: Int, overdue: Int, toDo: Int) = Row(
    Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFFE0E0E0))
        .semantics { contentDescription = "$checked checked, $waiting with the teacher, $overdue overdue, $toDo to do" },
    horizontalArrangement = Arrangement.spacedBy(2.dp),
) { listOf(checked to CHECKED, waiting to WAITING, overdue to OVERDUE, toDo to TO_DO).forEach { (n, c) -> if (n > 0) Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(c)) } }

/** What a parent sees about assignments: how many are done, how many are waiting, and when each thing happened. */
@Composable
fun AssignmentsOverview(b: WorkBoard) {
    Head("Assignments")
    if (b.lines.isEmpty()) { Text("No assignments yet. A teacher can set them in the Teacher desk."); return }
    Text("${b.sent} of ${b.lines.size} done", fontSize = 20.sp, fontWeight = FontWeight.Bold)
    val n = WorkState.values().associateWith(b::count)
    ShareBar(n.getValue(WorkState.CHECKED), n.getValue(WorkState.WAITING), n.getValue(WorkState.OVERDUE), n.getValue(WorkState.TO_DO))
    Tiles(listOf(WorkState.TO_DO, WorkState.OVERDUE, WorkState.WAITING, WorkState.CHECKED).map { Triple(it.label, n.getValue(it), it.color()) })
    var all by rememberSaveable { mutableStateOf(false) }
    (if (all) b.lines else b.lines.take(FEW)).forEach { WorkTimeline(it) }
    if (b.lines.size > FEW) TextButton(onClick = { all = !all }) { Text(if (all) "Show fewer" else "Show all ${b.lines.size} assignments") }
}
private const val FEW = 4

@Composable
private fun WorkTimeline(l: WorkLine) = OutlinedCard(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(l.assignment.spec.title, style = MaterialTheme.typography.titleSmall)
        Text("${l.state.sign()} ${l.state.label}" + (if (l.late) ", sent late" else "") + if (l.assignment.dueMs > 0) "  ·  due ${dayText(l.assignment.dueMs)}" else "", color = l.state.color(), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
        l.steps.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(if (s.text.startsWith("Checked")) CHECKED else if (s.text == "Given") TO_DO else WAITING))
                Text("${s.text}  ·  ${whenText(s.atMs)}", style = MaterialTheme.typography.bodySmall)
            }
        }
        l.latest?.takeIf { it.reviewed }?.let { s ->
            Text(listOfNotNull(if (s.marked) "${s.finalScore}/100" else null, "⭐".repeat(s.teacherStars).ifEmpty { null }, s.comment.takeIf { it.isNotBlank() }?.let { "“$it”" }).joinToString("  "), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** How the whole class is doing: the numbers, then every assignment with the children who have not sent it. */
@Composable
fun ClassOverview(b: ClassBoard) {
    Head("Assignments")
    if (b.given == 0) { Text("No assignments yet. Make one under Assign, and this page shows who has sent it."); return }
    Text("${b.sent} of ${b.given} sent", fontSize = 20.sp, fontWeight = FontWeight.Bold)
    ShareBar(b.checked, b.waiting, b.overdue, b.pending - b.overdue)
    Tiles(listOf(
        Triple("Students", b.students, Color(0xFF37474F)), Triple("Not sent", b.pending, WorkState.TO_DO.color()), Triple("Overdue", b.overdue, OVERDUE),
        Triple("To check", b.waiting, WAITING), Triple("Checked", b.checked, CHECKED), Triple("Sent late", b.late, Color(0xFFB45309)),
    ))
    Text("Each number counts one assignment for one student.", style = MaterialTheme.typography.bodySmall)
    var all by rememberSaveable { mutableStateOf(false) }
    (if (all) b.assignments else b.assignments.take(FEW)).forEach { c ->
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(c.assignment.spec.title, style = MaterialTheme.typography.titleSmall)
                ShareBar(c.checked, c.sent - c.checked, c.overdue, c.given - c.sent - c.overdue)
                Text("${c.sent} of ${c.given} sent, ${c.checked} checked" + if (c.assignment.dueMs > 0) "  ·  due ${dayText(c.assignment.dueMs)}" else "", style = MaterialTheme.typography.bodyMedium)
                if (c.missing.isNotEmpty()) Text("Not sent: " + c.missing.take(8).joinToString(", ") { it.name } + if (c.missing.size > 8) " and ${c.missing.size - 8} more" else "", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (b.assignments.size > FEW) TextButton(onClick = { all = !all }) { Text(if (all) "Show fewer" else "Show all ${b.assignments.size} assignments") }
}

/** The news for one reader. What they have not seen before is marked "New" while this page is open. */
@Composable
fun NoticeList(reader: String, news: List<Notice>, /** Only for grown-ups, who may switch on the phone's own notifications. */ phone: Boolean = false) {
    val ctx = LocalContext.current
    val book = remember { NoticeBook(SharedPrefsStore(ctx)) }
    val before = rememberSaveable(reader) { book.seen(reader) }
    LaunchedEffect(reader, news) { book.saw(reader, news) }
    var all by rememberSaveable(reader) { mutableStateOf(false) }
    if (news.isEmpty() && !phone) return
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFF4D6)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val fresh = news.count { it.atMs > before }
        Head("🔔 News" + if (fresh > 0) "  ·  $fresh new" else "")
        if (news.isEmpty()) Text("Nothing yet. You see here when work is set, sent and checked.", style = MaterialTheme.typography.bodyMedium)
        (if (all) news else news.take(3)).forEach { n ->
            Column {
                Text((if (n.atMs > before) "New: " else "") + n.text, style = MaterialTheme.typography.bodyMedium, fontWeight = if (n.atMs > before) FontWeight.Bold else FontWeight.Normal)
                Text(whenText(n.atMs), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (news.size > 3) TextButton(onClick = { all = !all }) { Text(if (all) "Show fewer" else "Show all ${counted(news.size, "message")}") }
        if (phone) {
            var on by remember { mutableStateOf(PhoneNotices.allowed(ctx)) }
            fun settings() { if (Build.VERSION.SDK_INT >= 26) runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) } }
            val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes -> on = PhoneNotices.allowed(ctx); if (!yes) settings() }
            if (!on) OutlinedButton(onClick = { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else settings() }) { Text("Show on this phone's notification bar") }
        }
    }
}

/** How much news each reader on this phone has not seen yet. */
data class Fresh(val student: Int = 0, val parent: Int = 0, val teacher: Int = 0) {
    companion object {
        fun of(store: SharedPrefsStore, me: Student, students: List<Student>, now: Long): Fresh {
            val classes = ClassRepository(store); val a = classes.assignments(); val s = classes.submissions(); val book = NoticeBook(store); val b = WorkBoard.of(me, a, s, now)
            return Fresh(
                book.fresh(NoticeBook.student(me.id), Notices.forStudent(b, now)), book.fresh(NoticeBook.parent(me.id), Notices.forParent(me.name, b, now)) + store.kept.aside.unseen().size.coerceAtMost(1),
                book.fresh(NoticeBook.TEACHER, Notices.forTeacher(students, a, s, now)),
            )
        }
    }
}
