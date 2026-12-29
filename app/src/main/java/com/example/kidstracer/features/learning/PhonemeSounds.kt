package com.example.kidstracer.features.learning

import android.content.Context
import android.media.MediaPlayer
import java.io.File

/**
 * Real recordings of the letter sounds. Lessons use them only when an adult switches them on; otherwise the phone's voice says
 * whole words, which is how the app comes. A recording made on this phone comes first, then one shipped with the app in
 * assets/phonemes. There is no third choice on purpose: without a recording the lesson asks its question another way.
 * A recording made here is used only after an adult has listened to it and said that it holds just the sound, because a
 * whole word ("ball" for b) would turn blending into nonsense. Only an adult's voice belongs here; the recording screen is behind the parent PIN.
 */
class PhonemeSounds(private val context: Context) {
    private val dir = File(context.filesDir, "phonemes")
    private val shipped: Set<String> = runCatching {
        context.assets.list("phonemes")?.map { it.removeSuffix(".wav") }?.toSet()
    }.getOrNull() ?: emptySet()
    private var player: MediaPlayer? = null

    private fun file(id: String) = File(dir, "$id.wav")

    private fun mark(id: String) = File(dir, "$id.checked")

    fun recordedHere(id: String): Boolean = file(id).exists()
    fun checked(id: String): Boolean = recordedHere(id) && mark(id).length() > 0 // an empty mark is from before the app looked for whole words, so it is asked again
    /** Good enough to use, whether or not lessons use recordings now. */
    fun ready(id: String): Boolean = checked(id) || id in shipped
    /** Ready for lessons and switched on. */
    fun has(id: String): Boolean = inLessons && ready(id)

    private val switch = File(dir, "in_lessons")
    /** Off until an adult turns it on, also for recordings made before there was a switch. */
    var inLessons: Boolean
        get() = switch.exists()
        set(on) { if (on) { dir.mkdirs(); switch.writeText("on") } else switch.delete() }

    /** A new recording waits for [confirm]. */
    fun save(id: String, wav: ByteArray) { dir.mkdirs(); mark(id).delete(); file(id).writeBytes(wav) }
    fun confirm(id: String) { if (recordedHere(id)) mark(id).writeText("heard") }
    fun delete(id: String) { mark(id).delete(); file(id).delete() }
    /** The recorded clip, to look at again. Null when there is none. */
    fun clip(id: String): ShortArray? = if (recordedHere(id)) runCatching { SoundClip.samples(file(id).readBytes()) }.getOrNull()?.takeIf { it.isNotEmpty() } else null
    fun files(): List<File> = dir.listFiles()?.filter { it.extension == "wav" }?.sortedBy { it.name } ?: emptyList()

    /** Plays one sound. [unchecked] also allows a recording nobody has confirmed yet, for the recording screen. [onDone] runs when it ends or cannot be played, but not after [stop]. */
    fun play(id: String, unchecked: Boolean = false, onDone: () -> Unit = {}) {
        stop()
        val p = MediaPlayer()
        player = p
        fun end() { if (player === p) { stop(); onDone() } }
        try {
            if (if (unchecked) recordedHere(id) else checked(id)) p.setDataSource(file(id).path)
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
