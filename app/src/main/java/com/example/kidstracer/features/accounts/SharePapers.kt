@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.example.kidstracer.features.accounts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role as TapRole
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.progress.Student
import com.example.kidstracer.features.worksheet.data.GlyphLibrary
import com.example.kidstracer.ui.Text
import com.example.kidstracer.ui.counted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The teacher takes out the papers of one assignment: of everybody in one PDF, or of one child for that child's parent. */
@Composable
fun SharePapersScreen(a: ClassAssignment, students: List<Student>, subs: List<Submission>, library: GlyphLibrary, onBack: () -> Unit) {
    BackHandler { onBack() }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pick by rememberSaveable { mutableStateOf(PaperPick.FIRST) }
    // Everybody is chosen until the teacher takes somebody out.
    var out by rememberSaveable { mutableStateOf(listOf<String>()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var asking by rememberSaveable { mutableStateOf(false) }
    val set = students.filter { a.appliesTo(it) || subs.any { s -> s.assignmentId == a.id && s.studentId == it.id } }
    fun papers(s: Student): List<Paper> =
        if (pick == PaperPick.EMPTY) listOf(Paper(Papers.owner(s), null)) else pick.of(subs, a.id, s.id).map { Paper(Papers.owner(s, dayText(it.submittedMs)), it, it.visibleToStudent(a)) }
    val ready = set.filter { papers(it).isNotEmpty() }
    val chosen = ready.filter { it.id !in out }

    fun send(who: List<Student>, name: String, text: String, to: String = "") {
        if (busy) return
        busy = true; error = ""
        scope.launch {
            runCatching { withContext(Dispatchers.Default) { WorkPdf.make(ctx, name, a.spec, library, who.flatMap(::papers)) } }
                .mapCatching { WorkPdf.share(ctx, it, a.spec.title, text, to) }
                .onFailure { error = "The PDF could not be made. Is there space left on this phone?" }
            busy = false
        }
    }

    fun sendAll() = send(chosen, Papers.fileName(a.spec.title, if (chosen.size == 1) chosen[0].name else "${chosen.size} students"), a.spec.title)

    // One wrong tap would show a family the work of other children, so the teacher sees first whose work it is.
    if (asking && chosen.size > 1) AlertDialog(
        onDismissRequest = { asking = false }, title = { Text("One PDF with ${chosen.size} children?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("It holds the names and work of all of them. Do not send it to a parent.")
                chosen.forEach { s ->
                    val l = papers(s).mapNotNull { it.sub }
                    Text(s.name + l.lastOrNull()?.let { p -> ", " + (if (l.size > 1) counted(l.size, "paper") else dayText(p.submittedMs)) + if (p.reviewed && p.marked) ", mark ${p.finalScore}" else "" }.orEmpty(), fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = { TextButton(onClick = { asking = false; sendAll() }) { Text("Make the PDF") } },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Not now") } },
    )

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = onBack) { Text("‹ Back") }
        Text("Share: ${a.spec.title}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PaperPick.values().forEach { p -> FilterChip(selected = pick == p, onClick = { pick = p }, label = { Text(p.label) }) }
        }
        if (set.isEmpty()) Text("Nobody has this assignment.")
        if (ready.size > 1) Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(chosen.size == ready.size, role = TapRole.Checkbox) { on -> out = if (on) emptyList() else ready.map { it.id } },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) { Checkbox(chosen.size == ready.size, null); Text("All students", fontWeight = FontWeight.Bold) }
        set.forEach { s ->
            val has = s in ready
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(s in chosen, enabled = has, role = TapRole.Checkbox) { on -> out = if (on) out - s.id else out + s.id },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(s in chosen, null, enabled = has)
                        Column {
                            Text(s.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (!has) "Nothing sent yet" else if (pick == PaperPick.EMPTY) "Name is filled in" else papers(s).let { l -> if (l.size == 1) "Sent ${whenText(l[0].sub!!.submittedMs)}" else counted(l.size, "paper") },
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (s.grade.isBlank() || s.school.isBlank()) Text("Class or school is missing. Add it under Students.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    if (has) OutlinedButton(
                        enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        onClick = { send(listOf(s), Papers.fileName(a.spec.title, s.name), Papers.mail(a.spec.title, s, pick), s.email) },
                    ) { Text("📤 Send to ${s.name}'s parent") }
                    if (has && s.email.isBlank()) Text("No parent email saved. You can still choose WhatsApp or another app.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (chosen.isNotEmpty()) {
            Button(enabled = !busy, onClick = { if (chosen.size == 1) sendAll() else asking = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(if (busy) "Making the PDF…" else "One PDF for ${counted(chosen.size, "student")}")
            }
            if (chosen.size > 1) Text("This PDF holds the work of several children. Keep it for yourself or the school, and use the button under a name for a parent.", style = MaterialTheme.typography.bodySmall)
        }
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
    }
}
