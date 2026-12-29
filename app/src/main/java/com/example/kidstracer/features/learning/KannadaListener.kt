package com.example.kidstracer.features.learning

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.concurrent.thread

/**
 * Hears if a child said a known Kannada word. All of it happens on the phone, without the internet: the sound is kept in memory
 * for a few seconds, is never written to a file and never sent. See [KannadaEar].
 */
class KannadaListener(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var turn = 0

    /** Opens the microphone and tells on the main thread: [onOpen] when it is open, then [onHeard] once. Nothing is told after [cancel]. */
    fun listen(word: String, onOpen: () -> Unit, onThinking: () -> Unit, onHeard: (KannadaHeard) -> Unit) {
        val mine = ++turn
        fun tell(f: () -> Unit) = main.post { if (mine == turn) f() }
        thread {
            val r = try {
                val sound = record({ mine == turn }) { tell(onOpen) }
                if (mine != turn) return@thread
                if (sound == null) KannadaHeard.Silence else { tell(onThinking); judge(sound, word) }
            } catch (e: Throwable) { KannadaHeard.Broken }   // also a phone whose processor the model was not built for
            tell { onHeard(r) }
        }
    }

    fun cancel() { turn++ }

    /** The permission is asked for before [listen]. */
    @SuppressLint("MissingPermission")
    private fun record(go: () -> Boolean, onOpen: () -> Unit): FloatArray? {
        val part = ShortArray(SoundPicture.RATE / 20)
        val room = AudioRecord.getMinBufferSize(SoundPicture.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SoundPicture.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(room, part.size * 8))
        try {
            check(mic.state == AudioRecord.STATE_INITIALIZED)
            mic.startRecording(); onOpen()
            val all = ArrayList<FloatArray>(); val end = WordEnd()
            while (go()) {
                val n = mic.read(part, 0, part.size); check(n >= 0)
                val f = FloatArray(n) { part[it] / 32768f }; all += f
                if (end.add(f, n)) break
            }
            if (!end.spoke) return null
            // The word with a little silence around it.
            val sound = FloatArray(all.sumOf { it.size }); var i = 0
            for (f in all) { f.copyInto(sound, i); i += f.size }
            return sound
        } finally { runCatching { mic.stop() }; mic.release() }
    }

    internal fun judge(sound: FloatArray, word: String): KannadaHeard {
        val (ear, heard) = hear(sound)
        return if (ear.says(heard, word)) KannadaHeard.Yes(word) else KannadaHeard.NotYet(ear.reading(heard))
    }

    /** The chances of every piece for each step of time. */
    internal fun hear(sound: FloatArray): Pair<KannadaEar, Array<FloatArray>> {
        val m = Model.get(context); val picture = SoundPicture.of(sound); val steps = picture[0].size
        val flat = FloatBuffer.allocate(SoundPicture.BANDS * steps); picture.forEach { flat.put(it) }; flat.rewind()
        val out = OnnxTensor.createTensor(m.env, flat, longArrayOf(1, SoundPicture.BANDS.toLong(), steps.toLong())).use { a ->
            OnnxTensor.createTensor(m.env, LongBuffer.wrap(longArrayOf((sound.size / 160).toLong())), longArrayOf(1)).use { n ->
                m.session.run(mapOf("audio_signal" to a, "length" to n)).use { r ->
                    @Suppress("UNCHECKED_CAST") (r[0].value as Array<Array<FloatArray>>)[0]
                }
            }
        }
        return m.ear to Array(out.size) { KannadaEar.chances(out[it]) }
    }

    /** Loaded once, when somebody speaks for the first time. */
    private class Model(val env: OrtEnvironment, val session: OrtSession, val ear: KannadaEar) {
        companion object {
            private var one: Model? = null
            @Synchronized fun get(context: Context): Model = one ?: run {
                val a = context.applicationContext.assets
                val pieces = JSONArray(a.open("kannada_ear/pieces.json").bufferedReader().use { it.readText() }).let { j -> List(j.length()) { j.getString(it) } }
                val env = OrtEnvironment.getEnvironment()
                val s = OrtSession.SessionOptions().use { o -> o.setIntraOpNumThreads(2); env.createSession(a.open("kannada_ear/model.onnx").use { it.readBytes() }, o) }
                Model(env, s, KannadaEar(pieces)).also { one = it }
            }
        }
    }
}
