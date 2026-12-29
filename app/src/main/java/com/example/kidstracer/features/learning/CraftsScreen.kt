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
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.core.content.FileProvider
import com.example.kidstracer.features.sketch.BitmapLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import java.text.DateFormat
import java.util.Date

fun craftPhotos(context: Context) = CraftPhotos(File(context.noBackupFilesDir, "crafts"))

private fun day(ms: Long) = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ms))

@Composable
private fun rememberCrafts(): List<Craft> {
    val context = LocalContext.current
    return remember { runCatching { Crafts.parse(context.assets.open("crafts.json").bufferedReader().use { it.readText() }) }.getOrDefault(emptyList()) }
}

/** The photo of one project, or nothing while it loads. [version] changes when a new photo was taken. */
@Composable
private fun CraftPhoto(file: File, version: Any) {
    val picture by produceState<Bitmap?>(null, file, version) { value = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull() } }
    picture?.let { Image(it.asImageBitmap(), "Photo of the project", Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Fit) }
}

/** Small things to make away from the screen, with what is needed, the steps, and a photo at the end. */
@Composable
fun CraftsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { SharedPrefsStore(context) }
    val learner = remember { ProgressRepository(store).current().id }
    val book = remember { CraftBook(store) }
    val photos = remember { craftPhotos(context) }
    val voice = rememberLessonVoice()
    val crafts = rememberCrafts()
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var version by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }
    val works = remember(version) { book.of(learner) }
    val craft = crafts.firstOrNull { it.id == openId }

    // The camera app writes here. Only a smaller copy without the place and time of the photo is kept.
    val shot = remember { File(File(context.cacheDir, "camera").apply { mkdirs() }, "craft_photo.jpg") }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val id = openId
        if (ok && id != null) scope.launch {
            val kept = withContext(Dispatchers.IO) {
                runCatching {
                    val b = BitmapLoader.loadPhotoFile(shot)!!; val k = 1200f / maxOf(b.width, b.height, 1200)
                    val out = photos.file(learner, id); out.parentFile!!.mkdirs()
                    out.outputStream().use { Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true).compress(Bitmap.CompressFormat.JPEG, 80, it) }
                }.getOrDefault(false).also { shot.delete() }
            }
            if (kept) { book.made(learner, id, true, System.currentTimeMillis()); message = "" } else message = "The photo could not be saved. Please try again."
            version++
        } else shot.delete()
    }

    BackHandler(enabled = craft != null) { openId = null }
    // The list and each project start at the top.
    key(openId) { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (craft != null) openId = null else onBack() }) { Text("‹ Back") }
            Text(craft?.title ?: "Make something", style = MaterialTheme.typography.titleLarge)
        }
        if (craft == null) {
            Text("Cut, paste, bend and build. Ask a grown-up to make it with you.")
            if (crafts.isEmpty()) Text("The projects could not be loaded.")
            crafts.forEach { c ->
                SoftCard(onClick = { message = ""; openId = c.id }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(c.emoji, fontSize = 36.sp)
                        Column(Modifier.weight(1f)) {
                            Text(c.title, style = MaterialTheme.typography.titleMedium)
                            Text("${c.minutes} minutes  ·  ${c.skills.joinToString(", ") { it.label.lowercase() }}", style = MaterialTheme.typography.bodySmall)
                        }
                        works[c.id]?.let { Text(if (it.stars > 0) "⭐".repeat(it.stars) else "✅", fontSize = 20.sp) }
                    }
                }
            }
        } else {
            val work = works[craft.id]
            Text(craft.emoji, Modifier.fillMaxWidth(), fontSize = 64.sp, textAlign = TextAlign.Center)
            Text("👪  For the grown-up: ${craft.adult}", Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFEFD6)).padding(12.dp))
            Text("You need", style = MaterialTheme.typography.titleLarge)
            craft.materials.forEach { Text("•  $it", fontSize = 18.sp) }
            Text("What to do", style = MaterialTheme.typography.titleLarge)
            var ticks by remember(craft.id, version) { mutableStateOf(book.ticks(learner, craft.id)) }
            Text("Tick each step when it is done.", style = MaterialTheme.typography.bodyMedium)
            craft.steps.forEachIndexed { i, s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).heightIn(min = 48.dp).toggleable(i in ticks, role = Role.Checkbox) { on -> ticks = if (on) ticks + i else ticks - i; book.saveTicks(learner, craft.id, ticks) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Checkbox(checked = i in ticks, onCheckedChange = null)
                        Text("${i + 1}.  $s", fontSize = 18.sp)
                    }
                    if (voice.ready) TextButton(onClick = { voice.say(s) }) { Text("🔊") }
                }
            }
            Text("Talk about it: ${craft.talk}", fontWeight = FontWeight.Bold)
            if (work != null) SoftCard {
                Text("You made it on ${day(work.madeMs)}!", style = MaterialTheme.typography.titleMedium)
                if (work.photo) CraftPhoto(photos.file(learner, craft.id), version)
                if (work.stars > 0) Text("${"⭐".repeat(work.stars)}  Looked at on ${day(work.checkedMs)}")
                if (work.comment.isNotBlank()) Text("“${work.comment}”")
            }
            PrimaryActionButton(if (work?.photo == true) "📷  Take a new photo" else "📷  Show it with a photo", {
                runCatching { camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", shot)) }.onFailure { message = "This phone has no camera app." }
            }, Modifier.fillMaxWidth())
            if (work == null) OutlinedButton(onClick = { book.made(learner, craft.id, false, System.currentTimeMillis()); version++ }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("I made it, without a photo") }
            if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
            Text("Photograph the project, not faces. The photo stays on this phone, and your teacher can see it here in the Teacher desk.", style = MaterialTheme.typography.bodySmall)
        }
    } }
}

/** Projects that no grown-up has looked at yet. */
fun craftsWaiting(book: CraftBook, students: List<Student>): Int = students.sumOf { s -> book.of(s.id).values.count { it.stars == 0 } }

/** For the teacher desk: finished projects of every child on this phone, either the ones that wait or the ones that were looked at. */
@Composable
fun CraftReview(students: List<Student>, waiting: Boolean, version: Int, onChanged: () -> Unit) {
    val context = LocalContext.current
    val book = remember { CraftBook(SharedPrefsStore(context)) }
    val crafts = rememberCrafts()
    var open by remember { mutableStateOf<Pair<Student, Craft>?>(null) }
    val all = remember(version, students, crafts) { students.flatMap { s -> book.of(s.id).mapNotNull { (id, w) -> crafts.firstOrNull { it.id == id }?.let { Triple(s, it, w) } } }.filter { (it.third.stars == 0) == waiting }.sortedByDescending { it.third.madeMs } }
    all.forEach { (s, c, w) -> OutlinedButton(onClick = { open = s to c }, Modifier.fillMaxWidth()) { Text("${s.name} · ${c.title} · ${if (w.stars > 0) "⭐".repeat(w.stars) else "not looked at yet"}\nMade ${day(w.madeMs)}") } }
    open?.let { (s, c) ->
        val w = book.of(s.id)[c.id]
        var stars by remember(s, c) { mutableIntStateOf(w?.stars ?: 0) }
        var comment by remember(s, c) { mutableStateOf(w?.comment.orEmpty()) }
        if (w != null) AlertDialog(
            onDismissRequest = { open = null }, title = { Text("${s.name}: ${c.title}") },
            confirmButton = { TextButton(enabled = stars > 0, onClick = { book.check(s.id, c.id, stars, comment, System.currentTimeMillis()); open = null; onChanged() }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { open = null }) { Text("Cancel") } },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (w.photo) CraftPhoto(craftPhotos(context).file(s.id, c.id), w.madeMs) else Text("Made without a photo.")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (1..3).forEach { n -> FilterChip(selected = stars == n, onClick = { stars = n }, label = { Text("⭐".repeat(n)) }) } }
                    OutlinedTextField(comment, { comment = it.take(200) }, label = { Text("A kind word (optional)") }, singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done))
                }
            },
        )
    }
}
