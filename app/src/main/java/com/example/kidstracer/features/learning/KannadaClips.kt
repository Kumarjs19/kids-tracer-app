package com.example.kidstracer.features.learning

import android.content.Context
import android.media.MediaPlayer

/** How a Kannada text is cut into clips and what each clip's file is called. */
object KannadaClipNames {
    /** One clip for each letter or word: "ಕ. ಕಪ್ಪೆ" is two. */
    fun parts(text: String): List<String> = text.split('.', ' ', '?', '!', ',').filter { it.isNotBlank() }

    /** The places of the letters in the Kannada block of Unicode, so that a file name is plain on every system. */
    fun name(part: String): String = part.map { "%02x".format(it.code - 0x0C80) }.joinToString("")
}

/**
 * The app's own Kannada voice: one short clip for each letter and word of the Kannada lessons, so that every phone says them,
 * also without the internet and without a Kannada voice of its own. No clips are in the app yet: until a voice is chosen, the phone's own Kannada voice is used.
 */
class KannadaClips(private val context: Context) {
    private val here: Set<String> = runCatching { context.assets.list(DIR)?.filter { it.endsWith(END) }?.map { it.removeSuffix(END) }?.toSet() }.getOrNull() ?: emptySet()
    private var player: MediaPlayer? = null

    val any: Boolean get() = here.isNotEmpty()

    fun has(text: String): Boolean = KannadaClipNames.parts(text).let { l -> l.isNotEmpty() && l.all { KannadaClipNames.name(it) in here } }

    /** Plays the clip of one letter or word. [onDone] runs when it ends or cannot be played, but not after [stop]. */
    fun play(part: String, slow: Boolean, onDone: () -> Unit) {
        stop()
        val p = MediaPlayer()
        player = p
        fun end() { if (player === p) { stop(); onDone() } }
        try {
            context.assets.openFd("$DIR/${KannadaClipNames.name(part)}$END").use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            p.setOnCompletionListener { end() }
            p.setOnErrorListener { _, _, _ -> end(); true }
            p.prepare()
            // Some phones refuse another speed; the clip is then played as it is.
            if (slow) runCatching { p.playbackParams = p.playbackParams.setSpeed(SLOWER) }
            p.start()
        } catch (e: Exception) {
            end()
        }
    }

    fun stop() { player?.release(); player = null }

    private companion object {
        const val DIR = "kannada_voice"
        const val END = ".ogg"
        const val SLOWER = 0.75f
    }
}
