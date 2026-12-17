package dev.kb896.airgestures

import android.graphics.Canvas
import android.graphics.Path
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTimestamp
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * BandDroid: Beat Lanes, the rhythm game. Notes fall down a lane each: thumb swipes (◀ ▲ ▼ ▶) and
 * pinches (●), the same chart for both players. The band pulses on every beat, so the rhythm is
 * felt as much as heard, and ticks on a perfect hit. Each player's timing is learned as they
 * play (a swipe is named a moment after it's made, a pinch at once), so the windows follow the
 * player rather than the other way round.
 */
class BeatLanes(host: GameView) : Game(host) {
    private val bpm = 108f
    private val beat = 60f / bpm
    private val beats = 64
    private val countIn = 4
    private val travel = 1.5f

    /** A note: when (seconds from the first beat), its lane (0 ◀, 1 ▲, 2 ●, 3 ▼, 4 ▶), and how each player did. */
    private class Note(val t: Float, val lane: Int) {
        /** Per player: 0 not yet, 1 good, 2 perfect, -1 missed. */
        val result = IntArray(2)
    }

    private var notes = emptyList<Note>()
    private val score = IntArray(2)
    private val combo = IntArray(2)
    private val best = IntArray(2)
    /** How late each player's input arrives, learned: [player][0 pinch, 1 swipe], seconds. */
    private val late = arrayOf(floatArrayOf(.05f, .16f), floatArrayOf(.05f, .16f))
    private val judged = arrayOf("", "")
    private val judgedFor = FloatArray(2)
    private val judgedGood = BooleanArray(2)
    private var lastBeat = -99
    private var startedAt = 0L

    private var track: AudioTrack? = null
    private val stamp = AudioTimestamp()
    private val rate = 44100

    override fun begin() {
        stopMusic()
        notes = chart(Random.nextInt())
        score.fill(0)
        combo.fill(0)
        best.fill(0)
        judgedFor.fill(0f)
        lastBeat = -99
        startedAt = 0L
        pausedAt = 0L
    }

    private var pausedAt = 0L

    /** The pause menu: the song stops where it is and goes on from there. */
    override fun paused(on: Boolean) {
        if (on) {
            if (pausedAt == 0L) pausedAt = System.nanoTime()
            track?.let { runCatching { it.pause() } }
        } else if (pausedAt != 0L) {
            if (startedAt != 0L) startedAt += System.nanoTime() - pausedAt
            pausedAt = 0L
            track?.let { runCatching { it.play() } }
        }
    }

    /** The chart: busier as the song goes on; swipes a beat apart at least (they take longer to make). */
    private fun chart(seed: Int): List<Note> {
        val random = Random(seed)
        val list = ArrayList<Note>()
        var lastSwipe = -9
        for (b in 0 until beats) {
            val section = b / 16
            val swipeChance = floatArrayOf(.25f, .4f, .45f, .55f)[section]
            val t = b * beat
            when {
                b % 8 == 0 -> list += Note(t, 2)
                b - lastSwipe >= 2 && random.nextFloat() < swipeChance -> {
                    list += Note(t, listOf(0, 1, 3, 4).random(random))
                    lastSwipe = b
                }
                random.nextFloat() < .35f + section * .15f -> list += Note(t, 2)
            }
            // Later on, a pinch on the off-beat too (not right before a swipe).
            if (section >= 2 && b % 2 == 1 && random.nextFloat() < .35f && b + 1 - lastSwipe >= 2) list += Note(t + beat / 2, 2)
        }
        return list.sortedBy { it.t }
    }

    // The music: made here, a short loop of drums and bass, with each note's own blip.

    private fun music(): ShortArray {
        val total = ((countIn + beats + 3) * beat * rate).toInt()
        val mix = FloatArray(total)
        val lead = countIn * beat
        fun add(at: Float, seconds: Float, gain: Float, wave: (Float) -> Float) {
            val start = (at * rate).toInt()
            val n = (seconds * rate).toInt()
            for (i in 0 until n) {
                val j = start + i
                if (j !in mix.indices) break
                mix[j] += gain * wave(i.toFloat() / rate)
            }
        }
        // Count-in clicks.
        for (b in 0 until countIn) add(b * beat, .05f, .35f) { t -> sin(2 * PI * 1600 * t).toFloat() * exp(-t * 60) }
        val roots = floatArrayOf(55f, 43.65f, 65.41f, 49f)
        for (b in 0 until beats) {
            val at = lead + b * beat
            // Kick: a falling sine.
            add(at, .22f, .55f) { t -> sin(2 * PI * (50 + 90 * exp(-t * 30)) * t).toFloat() * exp(-t * 14) }
            // Hat on the off-beat.
            add(at + beat / 2, .04f, .12f) { t -> (Random.nextFloat() * 2 - 1) * exp(-t * 90) }
            // Bass on 1 and 3.
            if (b % 2 == 0) {
                val f = roots[(b / 4) % roots.size]
                add(at, beat * .9f, .22f) { t -> (sin(2 * PI * f * t) + .4 * sin(4 * PI * f * t)).toFloat() * exp(-t * 3) }
            }
        }
        // Each note sounds: a pinch a bright blip, each swipe its own pitch.
        val pitches = floatArrayOf(523f, 659f, 880f, 587f, 784f)
        for (note in notes) {
            val f = pitches[note.lane]
            add(lead + note.t, .12f, .16f) { t -> (if (sin(2 * PI * f * t) > 0) 1f else -1f) * exp(-t * 25) }
        }
        var peak = 1f
        for (v in mix) peak = maxOf(peak, abs(v))
        return ShortArray(total) { (mix[it] / peak * 30000).toInt().toShort() }
    }

    private fun startMusic() {
        startedAt = System.nanoTime()
        // A lobby preview keeps time without playing the song.
        if (host.preview) return
        val pcm = music()
        track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * 2)
                .build()
                .also {
                    it.write(pcm, 0, pcm.size)
                    // The song at the Arcade's volume (a little under the effects).
                    it.setVolume(ArcadeSound.volume * .8f)
                    it.play()
                }
        }.getOrNull()
        startedAt = System.nanoTime()
    }

    fun stopMusic() {
        track?.let { runCatching { it.stop(); it.release() } }
        track = null
    }

    /** Seconds since the first beat (negative in the count-in), from what the speaker has played. */
    private fun songTime(): Float {
        val now = System.nanoTime()
        val played = track?.let { t ->
            if (t.getTimestamp(stamp)) (stamp.framePosition + (now - stamp.nanoTime) * rate / 1e9) / rate else null
        } ?: ((now - startedAt) / 1e9)
        return (played - countIn * beat).toFloat()
    }

    // Input.

    override fun press(player: Int, finger: String, down: Boolean) {
        if (down) judge(player, 2, songTime())
    }

    override fun gesture(player: Int, label: String) {
        lane(label)?.let { judge(player, it, songTime()) }
    }

    private fun lane(label: String) = when (label) {
        "swipe left" -> 0
        "swipe up" -> 1
        "swipe down" -> 3
        "swipe right" -> 4
        else -> null
    }

    override fun touch(player: Int, touch: GameView.Touch) {
        // On the screen: a flick is a swipe, a tap is a pinch, both timed from the finger landing.
        if (touch.phase != GameView.Touch.UP) return
        val at = songTime() - (System.currentTimeMillis() - touch.downAt) / 1000f
        val swipe = touch.swipe()
        if (swipe != null) lane(swipe)?.let { judge(player, it, at, learn = false) } else judge(player, 2, at, learn = false)
    }

    private fun window(lane: Int) = if (lane == 2) .14f else .24f
    private fun perfect(lane: Int) = if (lane == 2) .06f else .09f
    private fun kind(lane: Int) = if (lane == 2) 0 else 1

    private fun judge(player: Int, lane: Int, at: Float, learn: Boolean = true) {
        val t = at - if (learn) late[player][kind(lane)] else 0f
        val note = notes.filter { it.lane == lane && it.result[player] == 0 && abs(it.t - t) <= window(lane) }
            .minByOrNull { abs(it.t - t) } ?: return
        val off = t - note.t
        // Learn this player's lateness a little from every hit.
        if (learn) late[player][kind(lane)] = (late[player][kind(lane)] + off * .2f).coerceIn(0f, .35f)
        val great = abs(off) <= perfect(lane)
        hit(player, note, great)
    }

    private fun hit(player: Int, note: Note, great: Boolean) {
        note.result[player] = if (great) 2 else 1
        combo[player]++
        best[player] = maxOf(best[player], combo[player])
        val multiplier = 1 + minOf(combo[player] / 10, 3)
        score[player] += (if (great) 300 else 100) * multiplier
        show(player, if (great) "Perfect" else "Good", true)
        if (great) buzz(player, Arcade.Buzzes.TICK)
    }

    private fun show(player: Int, text: String, good: Boolean) {
        judged[player] = text
        judgedGood[player] = good
        judgedFor[player] = .5f
    }

    override fun computer(player: Int, dt: Float) {
        val now = songTime()
        for (note in notes) {
            if (note.result[player] != 0 || note.t > now) continue
            if (Random.nextFloat() < skill(.65f, .86f, .97f)) hit(player, note, Random.nextFloat() < skill(.25f, .5f, .8f)) else note.result[player] = -1
        }
    }

    override fun step(dt: Float) {
        if (startedAt == 0L) startMusic()
        val now = songTime()
        for (player in 0..1) judgedFor[player] = maxOf(0f, judgedFor[player] - dt)
        // The beat on the bands, a moment early for the radio's delay.
        val b = kotlin.math.floor((now + .04f) / beat).toInt()
        if (b != lastBeat && b >= -countIn && b < beats) {
            lastBeat = b
            buzzBoth(if (b < 0) Arcade.Buzzes.COUNT else Arcade.Buzzes.SOFT)
        }
        // Notes that went by.
        for (note in notes) for (player in 0..1) {
            if (note.result[player] == 0 && now - late[player][kind(note.lane)] > note.t + window(note.lane)) {
                note.result[player] = -1
                combo[player] = 0
                show(player, "Miss", false)
            }
        }
        if (notes.isNotEmpty() && now > notes.last().t + 1.5f && alone) finish(null, "Best combo ${best[0]}", title = "${score[0]} points")
        if (notes.isNotEmpty() && now > notes.last().t + 1.5f) {
            val winner = when {
                score[0] > score[1] -> 0
                score[1] > score[0] -> 1
                else -> null
            }
            finish(winner, "${score[0]} – ${score[1]} · best combo ${best[0]} / ${best[1]}")
        }
    }

    // Drawing: a lane each, side by side.

    private val path = Path()

    override fun draw(canvas: Canvas) {
        val now = if (startedAt == 0L) -countIn * beat else songTime()
        for (player in 0..1) half(canvas, player) { drawLane(canvas, player, now) }
    }

    private fun drawLane(canvas: Canvas, player: Int, now: Float) {
        val margin = w * .04f
        val left = player * w / 2 + margin
        val width = w / 2 - 2 * margin
        val lane = width / 5
        val top = h * .12f
        val hitY = h * .84f
        fill.color = ArcadeTheme.FIELD
        host.rect.set(left, top - dp(8f), left + width, h)
        canvas.drawRoundRect(host.rect, dp(12f), dp(12f), fill)
        // The beat lines scrolling down.
        stroke.strokeWidth = dp(1f)
        stroke.color = ArcadeTheme.LINE
        val firstBeat = kotlin.math.floor(now / beat).toInt()
        for (b in firstBeat..firstBeat + 4) {
            val y = hitY - (b * beat - now) / travel * (hitY - top)
            if (y in top..h) canvas.drawLine(left, y, left + width, y, stroke)
        }
        // The targets.
        for (i in 0 until 5) {
            val x = left + lane * (i + .5f)
            stroke.color = withAlpha(if (i == 2) color(player) else ArcadeTheme.INK, .35f)
            stroke.strokeWidth = dp(2f)
            symbol(canvas, i, x, hitY, lane * .32f, filled = false)
        }
        // The notes.
        for (note in notes) {
            val y = hitY - (note.t - now) / travel * (hitY - top)
            if (y < top - lane || y > h + lane) continue
            if (note.result[player] > 0) continue
            val x = left + lane * (note.lane + .5f)
            val alpha = if (note.result[player] < 0) .25f else 1f
            fill.color = withAlpha(if (note.lane == 2) color(player) else ArcadeTheme.INK, alpha)
            symbol(canvas, note.lane, x, y, lane * .3f, filled = true)
        }
        val cx = left + width / 2
        label(canvas, "${score[player]}", cx, top - dp(30f), 22f, color(player), ArcadeTheme.MONO)
        if (combo[player] >= 5) label(canvas, "${combo[player]} combo", cx, hitY + dp(34f), 12f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
        if (judgedFor[player] > 0) {
            label(canvas, judged[player], cx, hitY - lane * 1.4f, 18f, withAlpha(if (judgedGood[player]) ArcadeTheme.GOOD else ArcadeTheme.BAD, judgedFor[player] * 2))
        }
        if (now < 0) label(canvas, "${kotlin.math.ceil(-now / beat).toInt()}", cx, h * .45f, 40f, ArcadeTheme.DIM, ArcadeTheme.MONO)
    }

    /** A lane's mark: an arrow for a swipe, a dot for a pinch. */
    private fun symbol(canvas: Canvas, lane: Int, x: Float, y: Float, r: Float, filled: Boolean) {
        if (lane == 2) {
            if (filled) canvas.drawCircle(x, y, r, fill) else canvas.drawCircle(x, y, r, stroke)
            return
        }
        // The arrow points: ◀ ▲ ▼ ▶.
        val (ax, ay) = when (lane) {
            0 -> -1f to 0f
            1 -> 0f to -1f
            3 -> 0f to 1f
            else -> 1f to 0f
        }
        path.reset()
        path.moveTo(x + ax * r, y + ay * r)
        path.lineTo(x - ax * r * .7f - ay * r, y - ay * r * .7f + ax * r)
        path.lineTo(x - ax * r * .7f + ay * r, y - ay * r * .7f - ax * r)
        path.close()
        canvas.drawPath(path, if (filled) fill else stroke)
    }
}
