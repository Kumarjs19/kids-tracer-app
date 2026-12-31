@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.kidstracer.features.worksheet.ui

import com.example.kidstracer.ui.Text
import com.example.kidstracer.ui.counted
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.kidstracer.ui.KidsColors
import com.example.kidstracer.features.worksheet.engine.SavedWork
import com.example.kidstracer.features.progress.ProgressRepository
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.kidstracer.features.worksheet.data.GlyphLibrary
import com.example.kidstracer.features.worksheet.data.CompositeGlyphLibrary
import com.example.kidstracer.features.worksheet.data.CursiveGlyphs
import com.example.kidstracer.features.worksheet.data.StrokeLibrary
import com.example.kidstracer.features.worksheet.engine.AssignmentSpec
import com.example.kidstracer.features.worksheet.engine.AssignmentStore
import com.example.kidstracer.features.worksheet.engine.CaseMode
import com.example.kidstracer.features.worksheet.engine.Ruling
import com.example.kidstracer.features.worksheet.engine.SheetPlanner

private val PRESETS = listOf(
    "Capitals A–Z" to "A-Z",
    "Small a–z" to "a-z",
    "Aa pairs" to "A-Z",
    "Numbers 0–9" to "0-9",
    "1 to 20" to "1-20",
    "Sentences" to "\"I can run.\" \"The cat sat.\" \"Is it hot?\"",
    "Sums" to "1+1=2 2+1=3 2+2=4 3+2=5 5-1=4 5-2=3",
    "Lines" to "#lines",
    "Curves & loops" to "#curves",
    "Shapes" to "#shapes",
    "Cursive capitals" to "#cursive-caps",
    "Cursive small" to "#cursive-small",
    "Cursive Aa pairs" to "#cursive-caps",
    "Cursive words" to CursiveGlyphs.WORDS + "cat+sun+hen+dog+pin+bus",
)

/** Keeps the typed assignment across screen rotation and process death. */
private val SpecSaver = listSaver<AssignmentSpec, Any>(
    save = { listOf(it.title, it.input, it.caseMode.name, it.ruling.name, it.traceRows, it.blankRows, it.showWordCue, it.showNameLine, it.repeats, it.dotted) },
    restore = {
        AssignmentSpec(
            title = it[0] as String, input = it[1] as String,
            caseMode = CaseMode.valueOf(it[2] as String), ruling = Ruling.valueOf(it[3] as String),
            traceRows = it[4] as Int, blankRows = it[5] as Int,
            showWordCue = it[6] as Boolean, showNameLine = it[7] as Boolean,
            repeats = it[8] as Int, dotted = it[9] as Boolean,
        )
    },
)

@Composable
fun rememberStrokeLibrary(): GlyphLibrary? {
    val context = LocalContext.current
    return remember {
        runCatching {
            val json = context.assets.open("kidstracer_stroke_data.json").bufferedReader().use { it.readText() }
            val cursive = runCatching {
                context.assets.open("kidstracer_cursive_stroke_data.json").bufferedReader().use { it.readText() }
                    .let { CursiveGlyphs.remap(StrokeLibrary.parse(it)) }
            }.getOrDefault(emptyMap())
            CompositeGlyphLibrary(StrokeLibrary.parse(json), cursive)
        }.getOrNull()
    }
}

/** Build any practice sheet: pick a preset or type your own letters/words/numbers. */
@Composable
fun WorksheetScreen(onBack: () -> Unit, onAssign: ((AssignmentSpec) -> Unit)? = null, onShare: ((AssignmentSpec, GlyphLibrary) -> Unit)? = null) {
    val context = LocalContext.current
    val library = rememberStrokeLibrary()
    val store = remember { AssignmentStore(context) }
    var saved by remember { mutableStateOf(store.all()) }
    var spec by rememberSaveable(stateSaver = SpecSaver) {
        mutableStateOf(AssignmentSpec(title = "Alphabet practice", input = "A-Z"))
    }
    var tracing by rememberSaveable { mutableStateOf(false) }
    var onPaper by rememberSaveable { mutableStateOf(false) }
    val learnerId = remember { ProgressRepository(SharedPrefsStore(context)).current().id }
    val workSaver = remember { SavedWork(SharedPrefsStore(context)) }
    // Refreshed whenever we come back from tracing or the writing page.
    // Work on an assignment is resumed from the assignment.
    fun ownWork() = workSaver.list(learnerId).filter { it.spec.workId.isEmpty() }
    var savedWork by remember(onPaper, tracing) { mutableStateOf(ownWork()) }

    BackHandler { onBack() }
    if (library == null) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("The stroke data could not be loaded.")
        }
        return
    }
    if (onPaper) {
        PaperTraceScreen(spec = spec, library = library, onBack = { onPaper = false })
        return
    }
    if (tracing) {
        TracingScreen(spec = spec, library = library, onBack = { tracing = false })
        return
    }

    val plan = remember(spec, library) { SheetPlanner(library).plan(spec) }
    var page by remember(plan) { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Text("Worksheets", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(8.dp))

        if (savedWork.isNotEmpty()) {
            Text("Continue where you stopped", style = MaterialTheme.typography.labelLarge)
            savedWork.take(4).forEach { e ->
                Card(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Column(Modifier.padding(10.dp)) {
                        Text("${e.spec.title}  ·  ${e.spec.readable.take(20)}", style = MaterialTheme.typography.titleSmall)
                        Text(
                            java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.getDefault()).format(java.util.Date(e.updatedMs)) +
                                (e.position?.let { "  ·  tracing: item ${it.item + 1}" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (e.hasPaper) Button(onClick = { spec = e.spec; onPaper = true }) { Text("📝 Writing page") }
                            if (e.position != null) OutlinedButton(onClick = { spec = e.spec; tracing = true }) { Text("✍ Tracing") }
                            TextButton(onClick = { workSaver.clear(learnerId, e.spec); savedWork = ownWork() }) { Text("Forget") }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Text("Quick start", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PRESETS) { (label, input) ->
                AssistChip(onClick = {
                    val mode = if (label.endsWith("Aa pairs")) CaseMode.PAIR else CaseMode.AS_TYPED
                    spec = spec.copy(title = label.replace("–", "-"), input = input, caseMode = mode)
                }, label = { Text(label) })
            }
        }
        Spacer(Modifier.height(8.dp))

        // Choose exactly which cursive letters to practise, instead of the whole alphabet.
        var showPicker by rememberSaveable { mutableStateOf(spec.input.contains("#cursive")) }
        var cursiveWords by rememberSaveable { mutableStateOf("") }
        var pickCaps by rememberSaveable { mutableStateOf("") }
        var pickSmall by rememberSaveable { mutableStateOf("") }
        fun applyPick() {
            val parts = listOfNotNull(pickCaps.takeIf { it.isNotEmpty() }, pickSmall.takeIf { it.isNotEmpty() })
            spec = spec.copy(title = "Cursive letters", input = parts.joinToString(" ") { "#cursive:$it" }, caseMode = if (spec.caseMode == CaseMode.PAIR) CaseMode.PAIR else CaseMode.AS_TYPED)
        }
        OutlinedButton(onClick = { showPicker = !showPicker }) { Text(if (showPicker) "🖋 Hide cursive" else "🖋 Cursive words and letters") }
        if (showPicker) {
            OutlinedTextField(
                value = cursiveWords,
                onValueChange = {
                    cursiveWords = it.take(200)
                    val list = cursiveWords.split(Regex("[\\s,;+]+")).filter(String::isNotEmpty)
                    spec = spec.copy(title = "Cursive words", input = if (list.isEmpty()) "" else CursiveGlyphs.WORDS + list.joinToString("+"), caseMode = CaseMode.AS_TYPED)
                },
                label = { Text("Words in joined-up cursive") },
                supportingText = { Text("Try: cat, sun, or your child's name") },
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Or single letters: tap the ones you want. The sheet shows only those.", style = MaterialTheme.typography.bodySmall)
            FilterChip(selected = spec.caseMode == CaseMode.PAIR, onClick = { spec = spec.copy(caseMode = if (spec.caseMode == CaseMode.PAIR) CaseMode.AS_TYPED else CaseMode.PAIR) }, label = { Text("Capital and small together: Aa") })
            Text("Capitals", style = MaterialTheme.typography.labelLarge)
            LetterGrid(('A'..'Z').toList(), pickCaps) { c -> pickCaps = toggled(pickCaps, c); applyPick() }
            Text("Small letters", style = MaterialTheme.typography.labelLarge)
            LetterGrid(('a'..'z').toList(), pickSmall) { c -> pickSmall = toggled(pickSmall, c); applyPick() }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { pickCaps = ('A'..'Z').joinToString(""); applyPick() }) { Text("All A–Z") }
                TextButton(onClick = { pickSmall = ('a'..'z').joinToString(""); applyPick() }) { Text("All a–z") }
                TextButton(onClick = { pickCaps = ""; pickSmall = ""; spec = spec.copy(input = "") }) { Text("Clear") }
            }
        }
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = spec.title,
            onValueChange = { spec = spec.copy(title = it.take(40)) },
            label = { Text("Sheet title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        // Cursive is chosen above. Its codes mean nothing to a reader, so this only says what is on the sheet.
        if (spec.input.startsWith("#cursive")) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("On this sheet: ${spec.readable}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            TextButton(onClick = { spec = spec.copy(input = "", title = "Practice sheet") }) { Text("Type something else") }
        } else OutlinedTextField(
            value = spec.input,
            onValueChange = { spec = spec.copy(input = it.take(400)) },
            label = { Text("Letters, words or numbers") },
            supportingText = { Text("Try: A-Z   or   CAT, dog, sun   or   1-10   or   2+3=5   or a sentence in quotes: \"The cat sat.\"") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        if (plan.warnings.isNotEmpty()) {
            plan.warnings.forEach { Text("⚠ $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
        Spacer(Modifier.height(8.dp))

        Text("Letter style", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(CaseMode.values().toList()) { m ->
                FilterChip(selected = spec.caseMode == m, onClick = { spec = spec.copy(caseMode = m) }, label = { Text(m.label) })
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Ruling.values().forEach { r ->
                FilterChip(selected = spec.ruling == r, onClick = { spec = spec.copy(ruling = r) }, label = { Text(r.label) })
            }
        }
        Text("On paper (worksheet)", style = MaterialTheme.typography.labelLarge)
        Stepper("Grey trace rows per item", spec.traceRows, 0, 6) { spec = spec.copy(traceRows = it) }
        Stepper("Blank writing rows per item", spec.blankRows, 0, 6) { spec = spec.copy(blankRows = it) }
        Text("On screen", style = MaterialTheme.typography.labelLarge)
        Stepper("Times to trace each item", spec.repeats, 1, 10) { spec = spec.copy(repeats = it) }
        SwitchRow("Show picture word (A for Apple)", spec.showWordCue) { spec = spec.copy(showWordCue = it) }
        SwitchRow("Dotted letters to trace", spec.dotted) { spec = spec.copy(dotted = it) }
        SwitchRow("Name, class, school and date", spec.showNameLine) { spec = spec.copy(showNameLine = it) }

        Spacer(Modifier.height(8.dp))
        Text("${counted(plan.items.size, "item")} · ${counted(plan.pages.size, "page")}", style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(enabled = page > 0, onClick = { page-- }) { Text("‹") }
            Text("Page ${page + 1} / ${plan.pages.size}")
            TextButton(enabled = page < plan.pages.size - 1, onClick = { page++ }) { Text("›") }
        }
        Text(
            "👆 This is the printed page. Tap it to write or trace on the whole page.",
            style = MaterialTheme.typography.bodySmall,
        )
        SheetPreview(plan = plan, page = page, library = library, onTap = { if (plan.items.isNotEmpty()) onPaper = true })

        Spacer(Modifier.height(12.dp))
        if (onAssign != null) {
            Button(
                enabled = plan.items.isNotEmpty(),
                onClick = { onAssign(spec) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text("📌  Assign this to students…") }
            Spacer(Modifier.height(8.dp))
            // Only at the teacher desk, which has a PIN: a child does not send things out of the app.
            OutlinedButton(
                enabled = plan.items.isNotEmpty() && onShare != null,
                onClick = { onShare?.invoke(spec, library) },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("📤  Share this worksheet (PDF)") }
            Spacer(Modifier.height(8.dp))
        }
        Button(
            enabled = plan.items.isNotEmpty(),
            onClick = { onPaper = true },
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) { Text("📝  Write on the full worksheet") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            enabled = plan.items.isNotEmpty(),
            onClick = { SheetPrintAdapter.print(context, spec, library) },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("🖨  Print or save as PDF") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            enabled = plan.items.isNotEmpty(),
            onClick = { tracing = true },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("✍  Trace on screen") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            enabled = spec.title.isNotBlank() && spec.input.isNotBlank(),
            onClick = { store.save(spec); saved = store.all() },
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) { Text("💾  Save this assignment") }

        if (saved.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("My assignments", style = MaterialTheme.typography.titleMedium)
            saved.forEach { s ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { spec = s }, modifier = Modifier.weight(1f)) {
                        Text("${s.title}  —  ${s.readable.take(24)}")
                    }
                    TextButton(onClick = { store.delete(s.title); saved = store.all() }) { Text("Delete") }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SheetPreview(plan: com.example.kidstracer.features.worksheet.engine.SheetPlan, page: Int, library: GlyphLibrary, onTap: () -> Unit) {
    val renderer = remember(library) { SheetRenderer(library) }
    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(plan.pageWidth / plan.pageHeight)
            .background(Color.White)
            .clipToBounds()
            .clickable { onTap() },
    ) {
        drawIntoCanvas { c ->
            val k = size.width / plan.pageWidth
            c.nativeCanvas.save()
            c.nativeCanvas.scale(k, k)
            renderer.draw(c.nativeCanvas, plan, page.coerceIn(0, plan.pages.size - 1))
            c.nativeCanvas.restore()
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        OutlinedButton(enabled = value > min, onClick = { onChange(value - 1) }) { Text("−") }
        Text("  $value  ")
        OutlinedButton(enabled = value < max, onClick = { onChange(value + 1) }) { Text("+") }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    // The words belong to the switch: a tap anywhere in the line changes it.
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** [letters] with [c] added or removed, kept in alphabetical order. */
private fun toggled(current: String, c: Char): String =
    (if (c in current) current.filter { it != c } else current + c).toList().sorted().joinToString("")

/** Rows of tappable letters; chosen ones are filled. Each is at least 40 dp, so small fingers can hit them. */
@Composable
private fun LetterGrid(letters: List<Char>, selected: String, onToggle: (Char) -> Unit) {
    letters.chunked(7).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { c ->
                val on = c in selected
                Box(
                    Modifier.weight(1f).heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (on) KidsColors.coral else Color.White)
                        .border(1.dp, if (on) MaterialTheme.colorScheme.onSurface else Color.Gray, RoundedCornerShape(10.dp))
                        .clickable(role = Role.Checkbox) { onToggle(c) }
                        .semantics { contentDescription = "Letter $c, ${if (on) "chosen" else "not chosen"}" },
                    contentAlignment = Alignment.Center,
                ) { Text(c.toString(), style = MaterialTheme.typography.titleMedium) }
            }
            repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
        }
        Spacer(Modifier.height(6.dp))
    }
}
