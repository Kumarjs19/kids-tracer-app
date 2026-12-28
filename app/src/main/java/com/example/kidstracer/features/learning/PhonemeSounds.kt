package com.example.kidstracer.features.learning

import android.content.Context
import android.media.MediaPlayer
import java.io.File

/**
 * Real recordings of the letter sounds. A recording made on this phone comes first, then one shipped with the app in
 * assets/phonemes. There is no third choice on purpose: without a recording the lesson asks its question another way.
 * Only an adult's voice belongs here; the recording screen is behind the parent PIN.
 */
class PhonemeSounds(private val context: Context) {
    private val dir = File(context.filesDir, "phonemes")
    private val shipped: Set<String> = runCatching {
        context.assets.list("phonemes")?.map { it.removeSuffix(".wav") }?.toSet()
    }.getOrNull() ?: emptySet()
    private var player: MediaPlayer? = null

    private fun file(id: String) = File(dir, "$id.wav")

    fun recordedHere(id: String): Boolean = file(id).exists()
    fun has(id: String): Boolean = recordedHere(id) || id in shipped

    fun save(id: String, wav: ByteArray) { dir.mkdirs(); file(id).writeBytes(wav) }
    fun delete(id: String) { file(id).delete() }
    fun files(): List<File> = dir.listFiles()?.filter { it.extension == "wav" }?.sortedBy { it.name } ?: emptyList()

    /** Plays one sound. [onDone] runs when it ends or cannot be played, but not after [stop]. */
    fun play(id: String, onDone: () -> Unit = {}) {
        stop()
        val p = MediaPlayer()
        player = p
        fun end() { if (player === p) { stop(); onDone() } }
        try {
            if (recordedHere(id)) p.setDataSource(file(id).path)
            else context.assets.openFd("phonemes/$id.wav").use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            p.setOnCompletionListener { end() }
            p.setOnErrorListener { _, _, _ -> end(); true }
            p.prepare()
            p.start()
        } catch (e: Exception) {
            end()
        }
    }

    fun stop() { player?.release(); player = null }
}
