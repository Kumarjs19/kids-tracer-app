package com.example.kidstracer.features.accounts

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.kidstracer.features.learning.craftPhotos
import com.example.kidstracer.features.mathteacher.data.SharedPrefsStore
import com.example.kidstracer.features.progress.ProgressRepository
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

fun removals(ctx: Context) = Removals(File(ctx.noBackupFilesDir, "removing"))
fun childData(ctx: Context) = ChildData(SharedPrefsStore(ctx), craftPhotos(ctx), removals(ctx)) { WorkPdf.clear(ctx) }

private val tried = AtomicBoolean()
/** Once for each start of the app, before anything is shown, so that nobody practises as a child who then goes. */
fun finishRemovals(ctx: Context) { if (!tried.getAndSet(true)) runCatching { childData(ctx).finish() } }

/** A child whose deletion did not go through, and why. */
data class RemovalNews(val id: String, val name: String, val result: Removal) {
    companion object {
        /** Deletes the child. Null when there is nothing to tell. */
        fun delete(ctx: Context, id: String, name: String): RemovalNews? = childData(ctx).delete(id).let { r -> RemovalNews(id, name, r).takeIf { RemovalWords.text(r, name) != null } }
    }
}

@Composable
fun RemovalDialog(news: RemovalNews, onAgain: () -> Unit, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(RemovalWords.title(news.result, news.name)) }, text = { Text(RemovalWords.text(news.result, news.name).orEmpty()) },
    confirmButton = { TextButton(onClick = onAgain) { Text("Try again") } }, dismissButton = { TextButton(onClick = onClose) { Text("OK") } },
)

/** Stays on the grown-ups' pages until every deletion is finished or taken back. */
@Composable
fun RemovalNotes(onAgain: (RemovalJob) -> Unit, onKept: () -> Unit) {
    val ctx = LocalContext.current
    val jobs = removals(ctx).all()
    if (jobs.isEmpty()) return
    val here = ProgressRepository(SharedPrefsStore(ctx)).students().map { it.id }
    jobs.forEach { j ->
        val r = if (j.id in here) Removal.WAITING else Removal.UNFINISHED
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFE0D6)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("⚠️ " + RemovalWords.title(r, j.name), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(RemovalWords.text(r, j.name).orEmpty(), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onAgain(j) }) { Text("Try again") }
                if (r == Removal.WAITING) TextButton(onClick = { removals(ctx).end(j.id); onKept() }) { Text("Do not delete") }
            }
        }
    }
}
