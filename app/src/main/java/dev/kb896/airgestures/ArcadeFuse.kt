package dev.kb896.airgestures

import android.graphics.Canvas
import android.graphics.Path
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * BandDroid: Hot Fuse. One lit bomb, two players. Whoever it's heading for feels it tick on their
 * band, faster as the fuse burns down. Index pinch throws it back fast; middle pinch lobs it high
 * and slow, which burns fuse on the way. The fuse is a different length every round, and the bomb
 * belongs to whoever it's flying at. Hold it too long and it gets too hot: your band warns you
 * with a double buzz, and after [burnAt] seconds it burns you, which counts as a blast. Three
 * blasts and you're out.
 */
class HotFuse(host: GameView) : Game(host) {
    private val lives = 3
    private val blasts = IntArray(2)
    private enum class State { READY, LIT, BLAST }
    private var state = State.READY
    private var stateFor = 0f
    private var round = 0
    /** Who the bomb belongs to: holding it, or it's flying at them. */
    private var owner = 0
    private var fuse = 0f
    private var burnt = 0f
    /** A throw in the air: how far (0…1), how long it takes; below 0 when held. */
    private var flight = -1f
    private var flightTime = .45f
    private var lob = false
    /** Just caught: can't throw it straight back. */
    private var catchFor = 0f
    private var tickIn = 0f
    private var spin = 0f
    private var shake = 0f
    private var sizzle = 0
    private val charred = FloatArray(2)
    private val computerAt = FloatArray(2)
    /** How long its owner has held the bomb since catching it. */
    private var held = 0f
    private var hotIn = 0f
    private var burned = false
    /** Held this long, the bomb gets hot (a warning); this long, it burns. */
    private val hotAt = 1.4f
    private val burnAt = 2.5f

    private class Spark(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, val color: Int)
    private val sparks = ArrayList<Spark>()
    private val path = Path()

    private val floor get() = h * .82f
    private fun spot(player: Int) = if (player == 0) w * .2f else w * .8f
    private val blob get() = min(w, h) * .12f

    override fun begin() {
        blasts.fill(0)
        round = 0
        owner = Random.nextInt(2)
        charred.fill(0f)
        sparks.clear()
        ready()
    }

    private fun ready() {
        round++
        state = State.READY
        stateFor = 1.3f
        flight = -1f
        catchFor = 0f
        burnt = 0f
        held = 0f
        burned = false
        fuse = 6f + Random.nextFloat() * 8f
        tickIn = 0f
        planComputer()
    }

    override fun paused(on: Boolean) {
        if (on) {
            ArcadeSound.stop(sizzle)
            sizzle = 0
        } else if (sizzle == 0 && state == State.LIT) {
            sizzle = sound("fuse", .35f, 1f, loop = true)
        }
    }

    private fun planComputer() {
        computerAt[owner] = burnt + catchFor + skill(.4f, .3f, .25f) + Random.nextFloat() * skill(1.9f, 1.1f, .5f)
    }

    override fun press(player: Int, finger: String, down: Boolean) {
        if (down) throwBomb(player, finger == "middle")
    }

    override fun gesture(player: Int, label: String) {
        if (label == "swipe up") throwBomb(player, true)
    }

    override fun touch(player: Int, touch: GameView.Touch) {
        // A tap throws; a flick up lobs.
        if (touch.phase == GameView.Touch.UP) throwBomb(player, touch.swipe() == "swipe up")
    }

    private fun throwBomb(player: Int, high: Boolean) {
        if (state != State.LIT || player != owner || flight >= 0 || catchFor > 0) return
        lob = high
        flightTime = if (high) 1.05f else .45f
        flight = 0f
        owner = 1 - player
        tickIn = 0f
        held = 0f
        sound("swish", .7f, if (high) .8f else 1.4f)
        buzz(player, Arcade.Buzzes.TICK)
        planComputer()
    }

    override fun computer(player: Int, dt: Float) {
        if (state != State.LIT || player != owner || flight >= 0 || catchFor > 0) return
        if (burnt >= computerAt[player]) {
            // A good computer lobs when the fuse is short, to burn it out in the air.
            val short = burnt / fuse > .6f
            throwBomb(player, short && Random.nextFloat() < skill(.1f, .4f, .8f))
        }
    }

    override fun step(dt: Float) {
        shake = max(0f, shake - dt)
        for (p in 0..1) charred[p] = max(0f, charred[p] - dt * .5f)
        spin += dt * (if (flight >= 0) 720f else 40f)
        val it = sparks.iterator()
        while (it.hasNext()) {
            val s = it.next()
            s.x += s.vx * dt
            s.y += s.vy * dt
            s.vy += h * .9f * dt
            s.life -= dt
            if (s.life <= 0) it.remove()
        }
        when (state) {
            State.READY -> {
                stateFor -= dt
                if (stateFor <= 0) {
                    state = State.LIT
                    sound("snap", .6f, 1.4f)
                    if (sizzle == 0) sizzle = sound("fuse", .35f, 1f, loop = true)
                }
            }
            State.LIT -> lit(dt)
            State.BLAST -> {
                stateFor -= dt
                if (stateFor <= 0) {
                    val out = (0..1).firstOrNull { blasts[it] >= lives }
                    if (out != null) finish(1 - out, "${lives - blasts[0]} – ${lives - blasts[1]} hearts left") else ready()
                }
            }
        }
    }

    private fun lit(dt: Float) {
        burnt += dt
        catchFor = max(0f, catchFor - dt)
        if (flight >= 0) {
            flight += dt / flightTime
            if (flight >= 1f) {
                flight = -1f
                catchFor = .35f
                held = 0f
                buzz(owner, Arcade.Buzzes.HIT)
                sound("thud", .7f)
                planComputer()
            }
        }
        // The fuse's spark.
        val (bx, by) = bomb()
        if (Random.nextFloat() < .7f) sparks += Spark(bx + blob * .3f, by - blob * .55f, (Random.nextFloat() - .5f) * blob * 2, -Random.nextFloat() * blob * 2, .3f, if (Random.nextBoolean()) 0xFFFFD27A.toInt() else 0xFFFF7A3D.toInt())
        // The fuse's clock on the bands: its owner's ticks hard, faster as it burns down; the
        // other player feels it faintly.
        val left = (1 - burnt / fuse).coerceIn(0f, 1f)
        tickIn -= dt
        if (tickIn <= 0) {
            buzz(owner, Arcade.Buzzes.pulse((160 + 95 * (1 - left)).toInt(), 34 + (8 * (1 - left)).toInt()))
            buzz(1 - owner, Arcade.Buzzes.pulse(70, 18))
            sound("tick", .3f + .4f * (1 - left), 1f + (1 - left) * .6f)
            tickIn = .09f + .66f * left
        }
        // Held too long, it gets hot, then burns.
        if (flight < 0) {
            held += dt
            hotIn -= dt
            if (held >= hotAt && hotIn <= 0) {
                buzz(owner, "35:255:35,35:255:0")
                sound("fuse", .5f, 1.8f)
                hotIn = .3f
            }
            if (held >= burnAt) {
                burned = true
                return blast()
            }
        }
        if (burnt >= fuse) blast()
    }

    /** How hot the bomb is in its owner's hands, 0 (fine) … 1 (it burns). */
    private val heat get() = if (state != State.LIT || flight >= 0) 0f else ((held - hotAt * .6f) / (burnAt - hotAt * .6f)).coerceIn(0f, 1f)

    private fun blast() {
        val victim = owner
        blasts[victim]++
        charred[victim] = 1f
        state = State.BLAST
        stateFor = 2f
        shake = .5f
        ArcadeSound.stop(sizzle)
        sizzle = 0
        sound("boom")
        buzz(victim, "600:255:0")
        buzz(1 - victim, Arcade.Buzzes.SCORE)
        val (bx, by) = bomb()
        repeat(40) {
            val a = Random.nextFloat() * 6.283f
            val v = blob * (2f + Random.nextFloat() * 6f)
            sparks += Spark(bx, by, kotlin.math.cos(a) * v, sin(a) * v - blob * 3, .5f + Random.nextFloat() * .7f, listOf(0xFFFFD27A, 0xFFFF7A3D, 0xFFFF4A3D, 0xFF9A8F86).random().toInt())
        }
        flight = -1f
        owner = victim
    }

    /** Where the bomb is: over its owner's head, or on its way. */
    private fun bomb(): Pair<Float, Float> {
        val headY = floor - blob * 2.6f
        if (flight < 0) return spot(owner) to headY
        val from = spot(1 - owner)
        val to = spot(owner)
        val x = from + (to - from) * flight
        val arc = (if (lob) h * .55f else h * .22f) * 4 * flight * (1 - flight)
        return x to headY - arc
    }

    override fun draw(canvas: Canvas) {
        canvas.save()
        if (shake > 0) canvas.translate((Random.nextFloat() - .5f) * dp(16f) * shake, (Random.nextFloat() - .5f) * dp(16f) * shake)
        // The stage.
        fill.color = ArcadeTheme.FIELD
        canvas.drawRect(0f, floor, w, h, fill)
        stroke.color = ArcadeTheme.LINE
        stroke.strokeWidth = dp(1.5f)
        canvas.drawLine(0f, floor, w, floor, stroke)
        for (player in 0..1) drawBlob(canvas, player)
        if (state != State.BLAST) drawBomb(canvas)
        for (s in sparks) {
            fill.color = withAlpha(s.color, min(1f, s.life * 2))
            canvas.drawCircle(s.x, s.y, dp(2.5f) + (if (state == State.BLAST) dp(2f) else 0f), fill)
        }
        if (state == State.BLAST && stateFor > 1.5f) {
            val t = (2f - stateFor) / .5f
            val (bx, by) = bomb()
            fill.color = withAlpha(0xFFFFD27A.toInt(), 1 - t)
            canvas.drawCircle(bx, by, blob * (1 + t * 4), fill)
            fill.color = withAlpha(0xFFFF7A3D.toInt(), (1 - t) * .8f)
            canvas.drawCircle(bx, by, blob * (.6f + t * 2.6f), fill)
        }
        canvas.restore()
        // Hearts, and the round.
        for (player in 0..1) {
            val x = spot(player)
            label(canvas, "♥".repeat(max(0, lives - blasts[player])) + "♡".repeat(min(lives, blasts[player])), x, h * .12f, 26f, color(player), ArcadeTheme.MEDIUM)
        }
        when (state) {
            State.READY -> label(canvas, "Round $round", w / 2, h * .4f, 30f, ArcadeTheme.INK)
            State.BLAST -> label(canvas, "${name(owner)} " + if (burned) "got burned" else "blew up", w / 2, h * .3f, 26f, color(owner))
            State.LIT -> if (round == 1 && burnt < 4 && !isComputer(owner)) {
                label(canvas, if (isTouch(owner)) "Tap to throw, flick up to lob" else "Pinch to throw, middle pinch to lob", w / 2, h * .3f, 14f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
            }
        }
        if (heat > .35f) label(canvas, "Too hot!", spot(owner), floor - blob * 4.2f, 18f, withAlpha(ArcadeTheme.BAD, heat + .3f))
    }

    private fun drawBlob(canvas: Canvas, player: Int) {
        val x = spot(player)
        val r = blob
        val holds = state != State.BLAST && flight < 0 && owner == player
        val squash = if (holds) .94f else 1f
        val y = floor - r * squash
        fill.color = withAlpha(0xFF000000.toInt(), .3f)
        host.rect.set(x - r, floor - r * .12f, x + r, floor + r * .12f)
        canvas.drawOval(host.rect, fill)
        // Body: the player's colour, darkened when blown up.
        val body = if (charred[player] > 0) blend(color(player), 0xFF2A2A2A.toInt(), charred[player]) else color(player)
        fill.color = body
        host.rect.set(x - r, y - r * squash, x + r, y + r)
        canvas.drawOval(host.rect, fill)
        // Arms up when holding.
        stroke.color = body
        stroke.strokeWidth = r * .22f
        val armY = if (holds) y - r * 1.5f else y + r * .2f
        canvas.drawLine(x - r * .8f, y - r * .1f, x - r * .55f, armY, stroke)
        canvas.drawLine(x + r * .8f, y - r * .1f, x + r * .55f, armY, stroke)
        // Eyes: looking at the bomb; worried when it's theirs and short.
        val (bx, by) = bomb()
        val look = ((bx - x) / w * 2).coerceIn(-1f, 1f)
        val lookY = ((by - y) / h).coerceIn(-1f, 1f)
        for (side in listOf(-1, 1)) {
            val ex = x + side * r * .34f
            val ey = y - r * .2f
            fill.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(ex, ey, r * .2f, fill)
            fill.color = ArcadeTheme.BACKGROUND
            canvas.drawCircle(ex + look * r * .08f, ey + lookY * r * .08f, r * .1f, fill)
        }
        if (owner == player && state == State.LIT && burnt / fuse > .65f) {
            fill.color = 0xFF8FD3FF.toInt()
            canvas.drawCircle(x + r * .75f, y - r * .55f, r * .09f, fill)
        }
        if (charred[player] > .5f) {
            fill.color = withAlpha(0xFF9A8F86.toInt(), charred[player] - .3f)
            canvas.drawCircle(x - r * .3f, y - r * 1.3f - (1 - charred[player]) * r, r * .3f, fill)
            canvas.drawCircle(x + r * .2f, y - r * 1.6f - (1 - charred[player]) * r * 1.5f, r * .22f, fill)
        }
    }

    private fun drawBomb(canvas: Canvas) {
        val (x, y) = bomb()
        val r = blob * .55f
        canvas.save()
        canvas.rotate(spin, x, y)
        // Too hot to hold: it glows.
        if (heat > 0) {
            fill.color = withAlpha(0xFFFF4A3D.toInt(), heat * .55f)
            canvas.drawCircle(x, y, r * (1.25f + heat * .5f), fill)
        }
        fill.color = 0xFF22252B.toInt()
        canvas.drawCircle(x, y, r, fill)
        fill.color = 0x40FFFFFF
        canvas.drawCircle(x - r * .35f, y - r * .35f, r * .3f, fill)
        fill.color = 0xFF3A3F48.toInt()
        host.rect.set(x - r * .25f, y - r * 1.15f, x + r * .25f, y - r * .85f)
        canvas.drawRect(host.rect, fill)
        // The fuse: shorter as it burns.
        val left = (1 - burnt / fuse).coerceIn(0f, 1f)
        stroke.color = 0xFFC9A46A.toInt()
        stroke.strokeWidth = dp(3f)
        path.reset()
        path.moveTo(x, y - r * 1.15f)
        path.quadTo(x + r * .6f * left, y - r * (1.3f + .5f * left), x + r * .55f * left, y - r * (1.15f + .9f * left))
        canvas.drawPath(path, stroke)
        canvas.restore()
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int) = (((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t).toInt() shl shift
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }
}
