package dev.kb896.airgestures

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * BandDroid: the Arcade's sound effects. Each is made here (no recordings): written once as a
 * short WAV in the cache, then loaded into a [SoundPool] for low-latency play. Off when the
 * Arcade's Sound setting is off.
 */
object ArcadeSound {
    private const val RATE = 22050
    /** Bump to remake the files after a change to a sound. */
    private const val VERSION = 1

    private var pool: SoundPool? = null
    private val ids = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val ready = HashSet<Int>()
    /** The Arcade's volume (Arcade settings), 0 … 1; 0 plays nothing. */
    @Volatile
    var volume = .3f

    /** Make (first time) and load every sound; call early, as loading takes a moment. */
    fun prepare(context: Context) {
        volume = Arcade.Settings(context).volume
        if (pool != null) return
        val soundPool = SoundPool.Builder()
            .setMaxStreams(10)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .build()
        soundPool.setOnLoadCompleteListener { _, id, status -> if (status == 0) synchronized(ready) { ready += id } }
        pool = soundPool
        val dir = File(context.cacheDir, "arcade-sounds-$VERSION").apply { mkdirs() }
        Thread {
            for ((name, make) in sounds) {
                val file = File(dir, "$name.wav")
                if (!file.exists()) runCatching { write(file, make()) }
                runCatching { ids[name] = soundPool.load(file.path, 1) }
            }
        }.start()
    }

    /** Play [name] once; a stream id, to stop a loop with [stop]. */
    fun play(name: String, volume: Float = 1f, rate: Float = 1f, loop: Boolean = false): Int {
        if (this.volume <= 0f) return 0
        val soundPool = pool ?: return 0
        val id = ids[name] ?: return 0
        if (synchronized(ready) { id !in ready }) return 0
        val level = (volume * this.volume).coerceIn(0f, 1f)
        return soundPool.play(id, level, level, 1, if (loop) -1 else 0, rate.coerceIn(.5f, 2f))
    }

    fun stop(stream: Int) {
        if (stream != 0) pool?.stop(stream)
    }

    fun stopAll() = pool?.autoPause()
    fun resumeAll() = pool?.autoResume()

    // The sounds.

    private fun samples(seconds: Float) = FloatArray((seconds * RATE).toInt())
    private fun t(i: Int) = i.toFloat() / RATE

    private fun noise() = Random.nextFloat() * 2 - 1

    /** A one-pole low-pass over [x], [k] 0 (dull) … 1 (bright). */
    private fun lowpass(x: FloatArray, k: Float): FloatArray {
        var y = 0f
        for (i in x.indices) { y += k * (x[i] - y); x[i] = y }
        return x
    }

    private fun tone(seconds: Float, decay: Float, f: (Float) -> Float) = samples(seconds).also { a ->
        var phase = 0.0
        for (i in a.indices) {
            phase += 2 * PI * f(t(i)) / RATE
            a[i] = sin(phase).toFloat() * exp(-t(i) * decay)
        }
    }

    private fun square(seconds: Float, decay: Float, f: (Float) -> Float) = tone(seconds, decay, f).also { a ->
        for (i in a.indices) a[i] = if (a[i] >= 0) .6f * exp(-t(i) * decay) else -.6f * exp(-t(i) * decay)
    }

    private fun mix(vararg parts: FloatArray): FloatArray {
        val out = FloatArray(parts.maxOf { it.size })
        for (p in parts) for (i in p.indices) out[i] += p[i]
        return out
    }

    private fun seq(gap: Float, vararg parts: FloatArray): FloatArray {
        val step = (gap * RATE).toInt()
        val out = FloatArray(step * (parts.size - 1) + parts.last().size)
        parts.forEachIndexed { n, p -> for (i in p.indices) out[n * step + i] += p[i] }
        return out
    }

    private fun note(f: Float, seconds: Float = .16f) = square(seconds, 9f) { f }

    private val sounds: List<Pair<String, () -> FloatArray>> = listOf(
        // A gunshot: a crack of noise over a low thump.
        "bang" to {
            val crack = lowpass(samples(.4f).also { a -> for (i in a.indices) a[i] = noise() * exp(-t(i) * 18) }, .5f)
            mix(crack, tone(.4f, 10f) { 90f - it * 60 }.also { a -> for (i in a.indices) a[i] *= .9f })
        },
        // An empty click: the hammer on nothing.
        "click" to { samples(.06f).also { a -> for (i in a.indices) a[i] = (noise() * .7f + sin(2 * PI * 2200 * t(i)).toFloat() * .5f) * exp(-t(i) * 120) } },
        // A ricochet: a whine that falls away.
        "ricochet" to { tone(.45f, 5f) { 2600f - it * 3600 + 60 * sin(2 * PI * 30 * it).toFloat() }.also { a -> for (i in a.indices) a[i] *= .5f } },
        // Wind across the plain, to loop.
        "wind" to {
            val a = lowpass(samples(3f).also { a -> for (i in a.indices) a[i] = noise() }, .04f)
            for (i in a.indices) a[i] *= 3f * (.6f + .4f * sin(2 * PI * .5 * t(i)).toFloat())
            // Fade the ends so the loop doesn't click.
            val edge = RATE / 10
            for (i in 0 until edge) { a[i] *= i.toFloat() / edge; a[a.size - 1 - i] *= i.toFloat() / edge }
            a
        },
        "blip" to { square(.07f, 30f) { 660f } },
        "thud" to { tone(.14f, 22f) { 140f - it * 500 } },
        "swish" to { lowpass(samples(.3f).also { a -> for (i in a.indices) { val x = t(i) / .3f; a[i] = noise() * sin(PI * x).toFloat() } }, .35f) },
        "rim" to { mix(tone(.35f, 12f) { 520f }, tone(.35f, 14f) { 1370f }, tone(.35f, 18f) { 2210f }).also { a -> for (i in a.indices) a[i] *= .4f } },
        "pop" to { tone(.09f, 35f) { 950f - it * 7000 } },
        "laser" to { square(.16f, 14f) { 1500f - it * 7500 } },
        "boom" to {
            val a = lowpass(samples(.9f).also { a -> for (i in a.indices) a[i] = noise() * exp(-t(i) * 4) }, .08f)
            mix(a.also { for (i in it.indices) it[i] *= 3f }, tone(.9f, 5f) { 60f - it * 30 })
        },
        "tick" to { tone(.03f, 120f) { 1600f } },
        "clink" to { mix(tone(.12f, 30f) { 2500f }, tone(.12f, 40f) { 3700f }).also { a -> for (i in a.indices) a[i] *= .6f } },
        "unlock" to { seq(.09f, samples(.05f).also { a -> for (i in a.indices) a[i] = noise() * exp(-t(i) * 90) }, tone(.3f, 8f) { 500f + it * 900 }) },
        "snap" to { samples(.1f).also { a -> for (i in a.indices) a[i] = noise() * exp(-t(i) * 50) } },
        "fuse" to {
            val a = samples(1.5f)
            for (i in a.indices) if (Random.nextFloat() < .004f) for (j in 0 until 60) if (i + j < a.size) a[i + j] += noise() * exp(-j / 12f)
            for (i in a.indices) a[i] += noise() * .08f
            a
        },
        "jingle" to { seq(.1f, note(523f), note(659f), note(784f), note(1047f, .35f)) },
        "lose" to { seq(.16f, note(392f), note(330f), note(262f, .4f)) },
    )

    private fun write(file: File, data: FloatArray) {
        var peak = .001f
        for (v in data) peak = maxOf(peak, kotlin.math.abs(v))
        val pcm = ByteBuffer.allocate(44 + data.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        pcm.put("RIFF".toByteArray()).putInt(36 + data.size * 2).put("WAVE".toByteArray())
        pcm.put("fmt ".toByteArray()).putInt(16).putShort(1.toShort()).putShort(1.toShort()).putInt(RATE).putInt(RATE * 2).putShort(2.toShort()).putShort(16.toShort())
        pcm.put("data".toByteArray()).putInt(data.size * 2)
        for (v in data) pcm.putShort((v / peak * 28000).toInt().toShort())
        FileOutputStream(file).use { it.write(pcm.array()) }
    }
}
