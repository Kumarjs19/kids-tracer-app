@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.kidstracer.features.progress

import com.example.kidstracer.ui.LockAfterAway
import com.example.kidstracer.ui.Text
import com.example.kidstracer.ui.counted
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.accounts.RemovalDialog
import com.example.kidstracer.features.accounts.RemovalNews
import com.example.kidstracer.features.accounts.RemovalNotes
import com.example.kidstracer.features.accounts.RemovalWords
import com.example.kidstracer.features.accounts.childData
import com.example.kidstracer.features.accounts.AssignmentsOverview
import com.example.kidstracer.features.accounts.ClassRepository
import com.example.kidstracer.features.accounts.NoticeBook
import com.example.kidstracer.features.accounts.NoticeList
import com.example.kidstracer.features.accounts.Notices
import com.example.kidstracer.features.accounts.WorkBoard
import com.example.kidstracer.features.arithmetic.VoiceAttemptLog
import com.example.kidstracer.features.arithmetic.shareVoiceLog
import com.example.kidstracer.features.learning.LessonFiles
import com.example.kidstracer.features.backup.BackupButton
import com.example.kidstracer.features.backup.DataNotes
import com.example.kidstracer.features.learning.RewardBook
import com.example.kidstracer.features.learning.CheckUpBook
import com.example.kidstracer.features.learning.Evidence
import com.example.kidstracer.features.learning.GrowthCheckScreen
import com.example.kidstracer.features.learning.GrowthSection
import com.example.kidstracer.features.learning.SkillProgress
import com.example.kidstracer.features.learning.Content
import com.example.kidstracer.features.learning.LessonSummary
import com.example.kidstracer.features.learning.LessonAttempts
import com.example.kidstracer.features.learning.LessonDetail
import com.example.kidstracer.features.common.GrownUpGate
import com.example.kidstracer.features.learning.MasteryTracker
import com.example.kidstracer.features.learning.HomeActivities
import com.example.kidstracer.features.learning.HomeBook
import com.example.kidstracer.features.learning.Kannada
import com.example.kidstracer.features.learning.KannadaBook
import com.example.kidstracer.features.learning.KannadaFamilies
import com.example.kidstracer.features.learning.SentenceBook
import com.example.kidstracer.features.learning.SentenceBuilder
import com.example.kidstracer.features.learning.ShelfBook
import com.example.kidstracer.features.learning.LadderBook
import com.example.kidstracer.features.learning.WordLadder
import com.example.kidstracer.features.learning.PlanBook
import com.example.kidstracer.features.learning.StoryShelf
import com.example.kidstracer.features.learning.NextUp
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import com.example.kidstracer.features.learning.Placement
import com.example.kidstracer.features.learning.Skill
import com.example.kidstracer.features.mathteacher.data.deskPin
import com.example.kidstracer.features.mathteacher.data.parentPin
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.voice.ui.OnlineVoiceSwitch
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone

@Composable
fun rememberProgressRepository(): ProgressRepository {
    val ctx = LocalContext.current
    return remember { ProgressRepository(SharedPrefsStore(ctx)) }
}

/** "Student: Name ▾" button with a dialog to switch or add children. */
@Composable
fun StudentChip(repo: ProgressRepository, onChanged: () -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    var current by remember { mutableStateOf(repo.current()) }
    OutlinedButton(onClick = { open = true }) { Text("👤  ${current.name}  ▾") }
    if (open) {
        var students by remember { mutableStateOf(repo.students()) }
        var name by remember { mutableStateOf("") }
        fun add() {
            if (name.isNotBlank() && repo.addStudent(name) != null) { current = repo.current(); students = repo.students(); name = ""; onChanged() }
        }
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } },
            title = { Text("Who is practising?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Many children scroll here, so that the field below stays in view. "Add" stands next to it, and so does "Done" of the keyboard, which covers what is lower.
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        students.forEach { s ->
                            TextButton(onClick = {
                                repo.select(s.id); current = repo.current(); open = false; onChanged()
                            }) { Text(if (s.id == current.id) "✓  ${s.name}" else s.name) }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = name, onValueChange = { name = it.take(24) }, modifier = Modifier.weight(1f),
                            label = { Text("Add a child") }, singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { add() }),
                        )
                        TextButton(enabled = name.isNotBlank(), onClick = ::add) { Text("＋ Add") }
                    }
                }
            },
        )
    }
}

/** 4-digit PIN gate. [desk]: for the teacher's desk, which can have a PIN of its own. */
@Composable
fun PinGate(onUnlocked: () -> Unit, onBack: () -> Unit, desk: Boolean = false) {
    val ctx = LocalContext.current
    val pin = remember { if (desk) deskPin(ctx) else parentPin(ctx) }
    var setting by remember { mutableStateOf(!pin.isSet()) }
    var adult by remember { mutableStateOf(!setting) }
    var forgot by remember { mutableStateOf(false) }
    var resetWait by remember { mutableStateOf(pin.resetWaitMs()) }
    var entry by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    // At the top, so that the buttons stay under the finger when the keyboard slides in.
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (desk) "🔒 Teacher desk" else "🔒 Parent area", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (!adult) {
            GrownUpGate("To choose the PIN, answer this first.") { adult = true }
            TextButton(onClick = onBack) { Text("‹ Back") }
        } else if (forgot) {
            GrownUpGate("The PIN can be chosen again after 24 hours. Nothing about your children is deleted.") {
                pin.requestReset(); resetWait = pin.resetWaitMs(); forgot = false
            }
            TextButton(onClick = { forgot = false }) { Text("Cancel") }
        } else {
            Text(if (setting) "Choose a 4-digit PIN. You will need it to see progress." else "Enter your PIN.")
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = entry, onValueChange = { if (it.length <= 4) entry = it.filter(Char::isDigit) },
                label = { Text("PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            )
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                val wait = pin.lockedForMs()
                when {
                    setting -> if (pin.set(entry)) onUnlocked() else error = "Use exactly 4 digits."
                    wait > 0 -> error = "Too many tries. Wait ${wait / 60000 + 1} min."
                    pin.verify(entry) -> onUnlocked()
                    else -> error = if (pin.lockedForMs() > 0) "Too many tries. Locked for 5 minutes." else "Wrong PIN."
                }
                entry = ""
            }) { Text(if (setting) "Set PIN" else "Unlock") }
            if (!setting) when (val w = resetWait) {
                null -> TextButton(onClick = { forgot = true }) { Text("Forgot PIN?") }
                0L -> TextButton(onClick = { if (pin.finishReset()) { setting = true; adult = false; error = "" } }) { Text("Choose a new PIN") }
                else -> Text("A new PIN can be chosen in about ${w / 3600000 + 1} h. Using the old PIN cancels this.", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onBack) { Text("‹ Back") }
        }
    }
}

@Composable
fun DashboardScreen(onBack: () -> Unit, onVoiceTest: () -> Unit = {}, onRecordSounds: () -> Unit = {}) {
    var unlocked by rememberSaveable { mutableStateOf(false) }
    if (!unlocked) { PinGate(onUnlocked = { unlocked = true }, onBack = onBack); return }
    LockAfterAway { unlocked = false }

    val ctx = LocalContext.current
    val repo = rememberProgressRepository()
    var version by remember { mutableIntStateOf(0) }
    var restored by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var notCleared by remember { mutableStateOf(false) }
    var notDeleted by remember { mutableStateOf<RemovalNews?>(null) }
    val student = remember(version) { repo.current() }
    val summary = remember(version) {
        ProgressSummarizer.summarize(repo.records(student.id), System.currentTimeMillis()) { TimeZone.getDefault().getOffset(it) }
    }
    val content = remember { LessonFiles.journeys(ctx) }
    val lessons = remember(version) {
        content?.let { LessonSummary.of(it, MasteryTracker(SharedPrefsStore(ctx)).all(student.id), System.currentTimeMillis()) }
    }
    var growing by rememberSaveable { mutableStateOf(false) }
    if (growing) { GrowthCheckScreen(student) { growing = false; version++ }; return }
    val opNames = mapOf("ADD" to "Addition  +", "SUB" to "Subtraction  −", "MUL" to "Multiplication  ×", "DIV" to "Division  ÷")

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Spacer(Modifier.weight(1f))
            key(restored) { StudentChip(repo, onChanged = { version++ }) }
        }
        Text("Progress – ${student.name}", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        DataNotes()
        key(version) { RemovalNotes(onAgain = { j -> notDeleted = RemovalNews.delete(ctx, j.id, j.name); version++ }, onKept = { version++ }) }

        val now = System.currentTimeMillis()
        val board = remember(version) { ClassRepository(SharedPrefsStore(ctx)).let { WorkBoard.of(student, it.assignments(), it.submissions(), now) } }
        key(student.id) { NoticeList(NoticeBook.parent(student.id), Notices.forParent(student.name, board, now), phone = true); AssignmentsOverview(board) }
        Section("Growth check")
        key(version) { GrowthSection(student) { growing = true } }
        if (lessons != null && lessons.started) LessonsSection(lessons, remember(version) { CheckUpBook(SharedPrefsStore(ctx)).all(student.id) })
        val last = remember(version) { if (content == null) emptyList() else LessonDetail.of(content, LessonAttempts(SharedPrefsStore(ctx)).all(student.id)) }
        if (last.isNotEmpty()) {
            Section("The last lessons, question by question")
            last.forEach { d ->
                Text("${d.title} (${DateFormat.getDateInstance(DateFormat.SHORT).format(Date(d.atMs))})", fontWeight = FontWeight.Bold)
                d.lines.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
            }
        }
        val shelf = remember(version) { ShelfBook(SharedPrefsStore(ctx)).of(student.id) }
        if (shelf.level > 0) {
            Section("Stories just for me")
            Text("Reads on level ${shelf.level} of ${StoryShelf.LEVELS.last}: ${StoryShelf.ABOUT[shelf.level - 1]}. ${shelf.seen.size} ${if (shelf.seen.size == 1) "story" else "stories"} so far.")
            shelf.kinds.forEach { (k, v) -> Text("•  ${k.label}: ${v.first} of ${v.second} at the first try", style = MaterialTheme.typography.bodyMedium) }
            shelf.toPractise?.let { Text("To try with any book: ${it.tip}", style = MaterialTheme.typography.bodyMedium) }
            Text("The next story gets harder after one that was read and understood alone, and easier after two that were too hard. The levels are the app's own and are not a school grade.", style = MaterialTheme.typography.bodySmall)
        }
        val words = remember(version) { LadderBook(SharedPrefsStore(ctx)).of(student.id) }
        val ladder = remember { LessonFiles.ladder(ctx) }
        if (ladder != null && words.level > 0) {
            Section("New words")
            Text("Level ${words.level} of ${ladder.levels.size}: ${ladder.levels[words.level - 1].title}. ${words.alone} of ${counted(words.words.size, "word")} right at the first try, without a hint.")
            if (words.again.isNotEmpty()) Text("To read together: ${words.again.takeLast(8).joinToString(", ")}")
        }
        val sentences = remember(version) { SentenceBook(SharedPrefsStore(ctx)).of(student.id) }
        if (sentences.level > 0) {
            Section("Build a sentence")
            Text("Level ${sentences.level} of 4. ${sentences.alone} of ${counted(sentences.built.size, "sentence")} built alone at the first try.")
            sentences.due(SentenceBuilder.today()).size.let { if (it > 0) Text("${counted(it, "sentence")} from an earlier day to build again.") }
        }
        val kannada = remember { LessonFiles.kannada(ctx) }
        // The book also keeps the finished letter families, which are no items of a set.
        val allKannada = remember(version) { KannadaBook(SharedPrefsStore(ctx)).of(student.id) }
        val inKannada = allKannada.filterKeys { id -> kannada?.items?.any { it.id == id } == true }
        if (kannada != null && allKannada.isNotEmpty()) {
            Section("Kannada")
            val families = KannadaFamilies.letters.filter { KannadaFamilies.id(it) in allKannada }
            if (families.isNotEmpty()) Text("Letter families put together: ${families.size} of ${KannadaFamilies.letters.size} (${families.joinToString("  ")})")
            Text("Met ${inKannada.size} of ${kannada.items.size}, and knows ${inKannada.values.count { it.known }} of them. Known means right at the first try on two different days.")
            val hard = kannada.items.filter { i -> inKannada[i.id]?.let { it.missed > 0 && !it.known } == true }.sortedByDescending { inKannada.getValue(it.id).missed }.take(6)
            if (hard.isNotEmpty()) Text("To practise together: " + hard.joinToString("   ") { "${it.symbol} (${it.word}, ${it.english})" })
            Text("The Kannada voice is made by a computer: Indic Tiny TTS by Sulabh Katiyar, from recordings of the SYSPIN project, IISc Bangalore (CC BY 4.0). A Kannada speaker has not checked it yet.", style = MaterialTheme.typography.bodySmall)
            Text("Writing is not marked, because the app has no checked stroke order for Kannada. Please show your child how you write each letter.", style = MaterialTheme.typography.bodySmall)
        }
        val starts = remember(version) { Placement(SharedPrefsStore(ctx)).all(student.id) }
        val proved = remember(version) { CheckUpBook(SharedPrefsStore(ctx)).history(student.id) }
        if (proved.isNotEmpty()) {
            Section("Shown on new questions")
            proved.forEach { (skill, l) ->
                val days = DateFormat.getDateInstance(DateFormat.SHORT)
                Text("${skill.label}: " + l.takeLast(4).joinToString("  →  ") { "${it.right} of ${it.asked} (${days.format(Date(it.atMs))})" }, style = MaterialTheme.typography.bodyMedium)
            }
            Text("These words, sentences, sums and pictures were not in any lesson, so they show understanding better than a repeated lesson does. A few questions are still only a sign, not proof.", style = MaterialTheme.typography.bodySmall)
        }
        val weeks = remember(version) { WeekByWeek.of(repo.records(student.id), RewardBook(SharedPrefsStore(ctx)).stickers(student.id).values.map { it.earnedMs }, System.currentTimeMillis()) }
        if (weeks.isNotEmpty()) {
            Section("Week by week")
            val day = DateFormat.getDateInstance(DateFormat.SHORT)
            weeks.forEach { w ->
                Text("${day.format(Date(w.fromMs))} – ${day.format(Date(w.toMs))}: " + if (w.lessons == 0) "no lessons" else "${counted(w.lessons, "lesson")}, ${counted(w.newThings, "new thing")}" + (w.percent?.let { ", $it% right first time" } ?: ""), style = MaterialTheme.typography.bodyMedium)
            }
            Text("New lessons are harder than repeats, so a lower percentage in a week with many new things is normal.", style = MaterialTheme.typography.bodySmall)
        }
        if (content != null) {
            val home = HomeBook(SharedPrefsStore(ctx))
            var ticks by remember(version) { mutableStateOf(home.done(student.id)) }
            val activities = remember(version, ticks) { HomeActivities.of(content, MasteryTracker(SharedPrefsStore(ctx)).all(student.id), ticks, home.ticks(student.id)) }
            if (activities.isNotEmpty()) {
                Section("Do together this week")
                activities.forEach { a ->
                    Row(
                        Modifier.fillMaxWidth().toggleable(a.done, role = Role.Checkbox) { home.tick(student.id, a.skill, it); ticks = home.done(student.id) }.padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(checked = a.done, onCheckedChange = null)
                        Column {
                            Text(a.title, fontWeight = FontWeight.Bold)
                            Text(a.how)
                            Text(a.because, style = MaterialTheme.typography.bodySmall)
                            if (a.since.isNotEmpty()) Text(a.since, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text("About five minutes each, without the phone. Stop when it stops being fun.", style = MaterialTheme.typography.bodySmall)
            }
            Section("What comes next")
            val plan = remember(version) { PlanBook(SharedPrefsStore(ctx)).of(student.id) }
            if (plan != null) Text("Plan: ${plan.name}, with ${counted(plan.journeys.size, "group")} of lessons. You can change it in the Teacher desk, under Plans.")
            val next = remember(version) { NextUp.pick(content, MasteryTracker(SharedPrefsStore(ctx)).all(student.id), System.currentTimeMillis(), starts, plan?.journeys.orEmpty().toSet()) }
            if (next != null) Text("${next.journey.title}: ${next.item.name}. Why: ${next.why}")
            content.paths.forEach { p ->
                starts[p.id]?.let(content::journey)?.let { Text("${p.title}: the starting check pointed to \"${it.title}\". Easier lessons stay open.", style = MaterialTheme.typography.bodySmall) }
            }
        }
        (content?.waitingForReview().orEmpty() + "Stories just for me" + "New words" + "Craft projects" + "Kannada").let {
            var open by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { open = !open }) { Text("${it.size} groups of lessons are not yet approved by a teacher  ${if (open) "▴" else "▾"}", style = MaterialTheme.typography.bodySmall) }
            if (open) Text(it.joinToString(", "), style = MaterialTheme.typography.bodySmall)
        }
        if (summary.totalSessions == 0) {
            if (lessons?.started != true) Text("No practice recorded yet. Finish a lesson, tracing, quiz or abacus round and it appears here.")
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("Sessions", summary.totalSessions.toString(), Modifier.weight(1f))
                Stat("Day streak", summary.streakDays.toString(), Modifier.weight(1f))
                Stat("Last active", summary.lastActiveMs?.let { DateFormat.getDateInstance(DateFormat.SHORT).format(Date(it)) } ?: "–", Modifier.weight(1f))
            }

            Section("Last 7 days")
            val peak = (summary.last7Days.maxOrNull() ?: 1).coerceAtLeast(1)
            Row(Modifier.fillMaxWidth().height(70.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                summary.last7Days.forEach { n ->
                    Box(
                        Modifier.weight(1f).fillMaxHeight(if (n == 0) 0.06f else 0.2f + 0.8f * n / peak)
                            .clip(RoundedCornerShape(4.dp)).background(if (n == 0) Color(0xFFE0E0E0) else Color(0xFF1E88E5)),
                    )
                }
            }

            if (summary.traced.isNotEmpty()) {
                Section("Tracing practised")
                Text(summary.traced.take(20).joinToString("   ") { "${it.first} ×${it.second}" })
            }
            if (summary.quizOverall.total > 0) {
                Section("Maths quiz – right first time")
                Bar("All quizzes", summary.quizOverall)
                summary.quizByOp.toSortedMap().forEach { (op, sc) -> Bar(opNames[op] ?: op, sc) }
            }
            if (summary.abacus.total > 0) {
                Section("Abacus")
                Bar("Make / read numbers", summary.abacus)
            }
            if (summary.needsPractice.isNotEmpty()) {
                Section("Needs more practice")
                Text(summary.needsPractice.joinToString(", ") { opNames[it] ?: it })
                Text("Suggestion: do a short quiz with only these sums at an easier level.", style = MaterialTheme.typography.bodySmall)
            }

            Button(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, ProgressReport.text(student.name, summary, lessons))
                }
                ctx.startActivity(Intent.createChooser(send, "Share progress"))
            }, modifier = Modifier.fillMaxWidth()) { Text("📤  Share report") }
        }

        val voiceLog = remember { VoiceAttemptLog(SharedPrefsStore(ctx)) }
        var voiceCount by remember { mutableStateOf(voiceLog.count()) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { shareVoiceLog(ctx, voiceLog.toCsv()) },
                enabled = voiceCount > 0,
            ) { Text("📤 Voice log ($voiceCount)") }
            OutlinedButton(
                onClick = { voiceLog.clear(); voiceCount = 0 },
                enabled = voiceCount > 0,
            ) { Text("Clear voice log") }
        }
        var logOn by remember { mutableStateOf(voiceLog.enabled) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(checked = logOn, onCheckedChange = { voiceLog.enabled = it; logOn = it })
            Text("Keep what the maths quiz hears, as text, to study mishearings. Shared by all children on this phone.", style = MaterialTheme.typography.bodySmall)
        }
        BackupButton(Modifier.fillMaxWidth()) { version++; restored++ }
        Button(onClick = onRecordSounds, modifier = Modifier.fillMaxWidth()) { Text("🎙 Record letter sounds") }
        OutlinedButton(onClick = onVoiceTest) { Text("🎤 Voice test (pilot)") }
        OnlineVoiceSwitch()
        Text("Progress stays on this phone.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { confirmClear = true }) { Text("Clear history") }
            OutlinedButton(onClick = { confirmDelete = true }) { Text("Remove student") }
        }
    }
    if (confirmClear) ConfirmDialog("Clear ${student.name}'s history?", "Practice records, lesson levels, writing scores and growth checks for this child will be deleted. Stickers, the child's own writing and submitted assignments stay.",
        onYes = { if (!childData(ctx).clearHistory(student.id)) notCleared = true; version++; confirmClear = false }, onNo = { confirmClear = false })
    if (confirmDelete) ConfirmDialog("Remove ${student.name}?", "The child is deleted with all their records: practice, lesson levels, stickers, saved writing and submitted assignments. " +
            if (repo.students().size == 1) "The voice log is cleared too, and a new, empty profile takes their place." else "The voice log is shared by everyone on this phone, so clear it separately.",
        onYes = { notDeleted = RemovalNews.delete(ctx, student.id, student.name); version++; confirmDelete = false }, onNo = { confirmDelete = false })
    notDeleted?.let { n -> RemovalDialog(n, onAgain = { notDeleted = RemovalNews.delete(ctx, n.id, n.name); version++ }, onClose = { notDeleted = null }) }
    if (notCleared) AlertDialog(onDismissRequest = { notCleared = false }, title = { Text("The history was not cleared") }, text = { Text(RemovalWords.HISTORY) }, confirmButton = { TextButton(onClick = { notCleared = false }) { Text("OK") } })
}

@Composable
private fun ConfirmDialog(title: String, text: String, onYes: () -> Unit, onNo: () -> Unit) = AlertDialog(
    onDismissRequest = onNo, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton(onClick = onYes) { Text("Delete") } },
    dismissButton = { TextButton(onClick = onNo) { Text("Cancel") } },
)

@Composable
private fun LessonsSection(l: LessonSummary, proved: Map<Skill, Evidence>) {
    Section("Guided lessons")
    l.journeys.filter { it.met > 0 }.forEach { j ->
        Column {
            Text("${j.emoji}  ${j.title}: ${j.met} of ${j.total} met, ${j.mastered} mastered, ${j.traced} traced", style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(progress = j.met / j.total.toFloat(), modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
        }
    }
    if (l.answered > 0) Text("Right first time: ${l.percent}%  (${l.correct}/${l.answered})  ·  hints used: ${l.hints}", style = MaterialTheme.typography.bodyMedium)
    if (l.skills.isNotEmpty()) {
        Section("By skill")
        l.skills.forEach { SkillRow(it, proved[it.skill]) }
        Text("Known means right alone on three separate occasions. New questions were never in a lesson, so they are the better sign.", style = MaterialTheme.typography.bodySmall)
        if (l.skills.any { it.skill == Skill.CALCULATING }) Text("Pictures and stories show whether your child understands what a sum means. Numbers only shows whether they can work it out.", style = MaterialTheme.typography.bodySmall)
        val listening = l.skills.any { it.skill == Skill.SOUNDS || it.skill == Skill.BLENDING }
        if (!listening) Text("Hearing and blending sounds appear here once the letter sounds are recorded.", style = MaterialTheme.typography.bodySmall)
    }
    if (l.slips.isNotEmpty()) {
        Section("What the mistakes look like")
        l.slips.forEach { (slip, n) -> Text("${slip.label} ($n times). Try this: ${slip.tip}", style = MaterialTheme.typography.bodyMedium) }
        Text("Mistakes are part of learning. This only shows what to look at together.", style = MaterialTheme.typography.bodySmall)
    }
    if (l.needsHelp.isNotEmpty()) Text("Practise together: ${l.needsHelp.joinToString("   ")}")
    if (l.dueNow > 0) Text("${l.dueNow} ready to revise now", style = MaterialTheme.typography.bodySmall)
}

/** One skill: how much of it is known, and what stands behind that. */
@Composable
private fun SkillRow(s: SkillProgress, proved: Evidence?) = Column(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(s.skill.label, Modifier.weight(1f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
        Text("${s.known} of ${s.practised} known", style = MaterialTheme.typography.bodyMedium)
    }
    LinearProgressIndicator(progress = s.known / s.practised.toFloat(), modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = Color(0xFF2E7D32))
    Text("In lessons: ${s.how}" + if (proved == null) "" else "\nOn new questions: ${proved.right} of ${proved.asked} right", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Section(t: String) = Text(t, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Card(modifier) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun Bar(label: String, s: Score) {
    Column {
        Text("$label: ${s.percent}%  (${s.correct}/${s.total})", style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator(progress = s.percent / 100f, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
    }
}
