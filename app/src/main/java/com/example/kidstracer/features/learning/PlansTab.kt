@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.example.kidstracer.features.learning

import com.example.kidstracer.ui.Text
import androidx.compose.foundation.background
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
import androidx.compose.ui.unit.sp
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.progress.Student
import com.example.kidstracer.ui.KidsColors
import com.example.kidstracer.ui.MascotFeedback
import com.example.kidstracer.ui.PrimaryActionButton
import com.example.kidstracer.ui.SoftCard
import com.example.kidstracer.ui.counted
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role

/** For the teacher desk: a ready plan for each year, which can be changed for every child. */
@Composable
fun PlansTab(students: List<Student>) {
    val context = LocalContext.current
    val store = remember { SharedPrefsStore(context) }
    val book = remember { PlanBook(store) }
    val content = remember { runCatching { Content.parse(context.assets.open("learning_journeys.json").bufferedReader().use { it.readText() }) }.getOrNull() }
    var childId by rememberSaveable { mutableStateOf(students.firstOrNull()?.id) }
    var version by remember { mutableIntStateOf(0) }
    var said by remember { mutableStateOf("") }
    var before by remember { mutableStateOf<Map<String, StudyPlan?>>(emptyMap()) }
    val child = students.firstOrNull { it.id == childId } ?: students.firstOrNull()
    if (content == null || child == null) Text("The lessons could not be loaded.")
    else {
        val plan = remember(version, child.id) { book.of(child.id) }
        /** Every change can be taken back, because a plan made by hand is quickly lost. */
        fun save(p: StudyPlan?, to: List<Student> = listOf(child), say: String = "") { before = to.associate { it.id to book.of(it.id) }; to.forEach { book.save(it.id, p) }; said = say; version++ }
        Text("A plan decides which new lessons come first. Nothing is locked: a child can always learn more.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            students.forEach { s -> FilterChip(selected = s.id == child.id, onClick = { childId = s.id; said = "" }, label = { Text(if (s.grade.isBlank()) s.name else "${s.name} (${s.grade})") }) }
        }
        Text("Start with a ready plan", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = plan == null, onClick = { if (plan != null) save(null, say = "The plan ${plan.name} was taken away.") }, label = { Text("No plan") })
            Grade.values().forEach { g -> FilterChip(selected = plan?.name == g.label, onClick = { StudyPlan(g.label, g.journeys).let { if (it != plan) save(it, say = if (plan == null) "" else "The plan ${plan.name} was replaced.") } }, label = { Text(g.label + if (Grade.of(child.grade) == g) " ✓" else "") }) }
        }
        if (said.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(said, Modifier.weight(1f), color = Color(0xFF2E7D32))
            TextButton(onClick = { before.forEach { (id, p) -> book.save(id, p) }; said = ""; version++ }) { Text("Undo") }
        }
        val early = remember(plan, child.id) { plan?.before(content, MasteryTracker(store).all(child.id), Placement(store).all(child.id)).orEmpty() }
        if (plan != null && early.isNotEmpty()) SoftCard {
            Text("Easier lessons to check first", style = MaterialTheme.typography.titleMedium)
            Text("${child.name} has not learned these yet, and the plan starts after them: ${early.take(4).joinToString(", ") { it.title }}${if (early.size > 4) " and ${early.size - 4} more" else ""}.")
            OutlinedButton(onClick = { save(plan.copy(journeys = early.map { it.id } + plan.journeys)) }, Modifier.fillMaxWidth()) { Text("Add them to the plan") }
        }
        val mates = students.filter { it.id != child.id && it.grade.isNotBlank() && it.grade.equals(child.grade, ignoreCase = true) }
        if (plan != null && mates.isNotEmpty()) OutlinedButton(onClick = { save(plan, mates, "Given to ${counted(mates.size, "more student")} in ${child.grade}.") }, Modifier.fillMaxWidth()) { Text("Give this plan to all of ${child.grade}") }
        Text("Add or take away for ${child.name}", style = MaterialTheme.typography.titleMedium)
        content.paths.forEach { p ->
            Text("${p.emoji}  ${p.title}", fontWeight = FontWeight.Bold)
            p.journeys.mapNotNull(content::journey).forEach { j ->
                val on = plan != null && j.id in plan.journeys
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Checkbox) { add ->
                        val ids = plan?.journeys.orEmpty(); save(StudyPlan(plan?.name ?: "My plan", if (add) ids + j.id else ids - j.id))
                    },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(checked = on, onCheckedChange = null)
                    Column(Modifier.weight(1f)) { Text(j.title); Text(j.blurb, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        Text("These plans follow the app's own order. They have not been checked against ICSE or another syllabus.", style = MaterialTheme.typography.bodySmall)
    }
}
