package com.example.kidstracer.features.backup

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.kidstracer.ui.Text
import com.example.kidstracer.ui.counted
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun day(ms: Long) = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ms))
private fun time(ms: Long) = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

/** Tells a grown-up that saved data was damaged and what became of it. Nothing is shown when nothing happened. */
@Composable
fun DataNotes() {
    val ctx = LocalContext.current
    val aside = remember { keptStore(ctx).aside }
    var notes by remember { mutableStateOf(aside.unseen()) }
    if (notes.isEmpty()) return
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFE0D6)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("🛟 Saved data was repaired", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        notes.distinctBy { RepairWords.of(it) }.take(4).forEach { n ->
            Text(RepairWords.of(n), style = MaterialTheme.typography.bodyMedium)
            Text(time(n.atMs), style = MaterialTheme.typography.bodySmall)
        }
        Text("The damaged text was put aside on this phone and not deleted.", style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { notes.forEach(aside::saw); notes = emptyList() }) { Text("OK, I have read this") }
    }
}

/**
 * Saving and restoring go on when the page is gone. The grown-ups' pages lock after five minutes away, and looking for a file can
 * take longer. After the PIN, the button shows what became of it.
 */
internal class BackupWork(app: Context) {
    val backups = Backups(app)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    var busy by mutableStateOf(false); private set
    var message by mutableStateOf("")
    var chosen by mutableStateOf<Backups.Opened?>(null)
    /** Goes up with every restore, so that the page reads everything again. */
    var restores by mutableStateOf(0); private set

    private fun <T> start(run: () -> T, then: (T) -> Unit) {
        if (busy) return
        busy = true; message = ""
        scope.launch {
            try { then(withContext(Dispatchers.IO) { run() }) } finally { busy = false }
        }
    }
    fun save(to: Uri) = start({ backups.save(to) }) { message = it }
    fun open(from: Uri) = start({ backups.open(from) }) { r -> r.fold({ chosen = it }, { message = it.message.orEmpty() }) }
    /** The question may have waited behind the PIN. When its answer is different by now, it is asked again and nothing is changed. */
    fun restore(c: Backups.Opened) = start({ backups.again(c).let { now -> now to if (now.plan.says(c.plan)) backups.restore(now) else null } }) { (now, done) ->
        if (done == null) chosen = now else { message = done; chosen = null; restores++ }
    }
    fun leave(say: String = "") { chosen = null; backups.close(); message = say }

    companion object {
        private var one: BackupWork? = null
        fun of(context: Context) = one ?: BackupWork(context.applicationContext).also { one = it }
    }
}

/** One button that opens saving and restoring. It belongs only on pages behind the grown-ups' PIN. */
@Composable
fun BackupButton(modifier: Modifier = Modifier, onRestored: () -> Unit) {
    val ctx = LocalContext.current
    val work = remember { BackupWork.of(ctx) }
    val busy = work.busy; val message = work.message
    var open by remember { mutableStateOf(work.busy || work.message.isNotEmpty()) }
    val seen = remember { work.restores }
    val restored by rememberUpdatedState(onRestored)
    LaunchedEffect(work.restores) { if (work.restores != seen) restored() }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { to: Uri? -> if (to != null) { open = true; work.save(to) } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { from: Uri? -> if (from != null) { open = true; work.open(from) } }
    fun startSaving() { runCatching { save.launch("KidsTracer-backup-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.zip") }.onFailure { work.message = "This phone has no app for choosing a place for the file." } }

    OutlinedButton(onClick = { if (!work.busy) work.message = ""; open = true }, modifier.heightIn(min = 52.dp)) { Text("💾 Backup and restore") }

    val c = work.chosen
    if (c != null) {
        RestoreQuestion(c.content.madeMs, c.plan, busy, onSaveFirst = { work.leave(); startSaving() },
            onYes = { open = true; work.restore(c) }, onNo = { if (!busy) { open = true; work.leave("Nothing was changed.") } })
    } else if (open) AlertDialog(
        onDismissRequest = { if (!busy) { open = false; work.message = "" } },
        confirmButton = { TextButton(enabled = !busy, onClick = { open = false; work.message = "" }) { Text("Close") } },
        title = { Text("Backup and restore") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("A backup is one file with the names, progress, stickers, writing and photos of all children on this phone. Anyone who has the file can read it, so keep it in a private place.")
                Text("Your PIN and recorded letter sounds are not in it.", style = MaterialTheme.typography.bodySmall)
                Button(enabled = !busy, onClick = ::startSaving, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Save a backup file") }
                OutlinedButton(enabled = !busy, onClick = { runCatching { pick.launch(arrayOf("*/*")) }.onFailure { work.message = "This phone has no app for choosing a file." } }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Restore from a file") }
                Text("Before a restore changes anything, you see what will be replaced.", style = MaterialTheme.typography.bodySmall)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (message.isNotEmpty()) Text(message, fontWeight = FontWeight.Bold)
            }
        },
    )
}

private fun Practice.words() = if (count == 0) "no practice results" else "${counted(count, "practice result")}, the last on ${day(lastMs)}"

/** Says who will be replaced, who is new and who stays as they are. Nothing has been changed yet. */
@Composable
fun RestoreQuestion(madeMs: Long, plan: RestorePlan, busy: Boolean, onSaveFirst: () -> Unit, onYes: () -> Unit, onNo: () -> Unit) = AlertDialog(
    onDismissRequest = onNo,
    confirmButton = { TextButton(enabled = !busy, onClick = onYes) { Text(if (plan.replaced.isEmpty()) "Restore" else "Replace and restore") } },
    dismissButton = { TextButton(enabled = !busy, onClick = onNo) { Text("Cancel") } },
    title = { Text("Restore the backup of ${day(madeMs)}?") },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (plan.replaced.isNotEmpty()) {
                Text("⚠️ What this phone has saved for ${Backups.names(plan.replaced.map { it.name })} will be replaced. This cannot be undone.", fontWeight = FontWeight.Bold)
                plan.replaced.forEach { r ->
                    Text("${r.name}\nThis phone: ${r.phone.words()}\nBackup: ${r.backup.words()}")
                    if (r.losesNewer) Text("This phone has newer work, which would be lost.", color = MaterialTheme.colorScheme.error)
                }
                OutlinedButton(enabled = !busy, onClick = onSaveFirst) { Text("Save this phone first") }
            }
            if (plan.added.isNotEmpty()) Text("Will be added: ${Backups.names(plan.added)}.")
            plan.renamed.forEach { (old, new) -> Text("$old will be called “$new”, because another child here has that name.") }
            if (plan.untouched.isNotEmpty()) Text("Not in the backup, and stays as it is: ${Backups.names(plan.untouched)}.")
            Text("Class assignments from the backup are added to the ones on this phone.", style = MaterialTheme.typography.bodySmall)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    },
)
