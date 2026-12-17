package dev.kb896.airgestures

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * BandDroid: Quickdraw. Two gunslingers face off on a dusty street at sundown. After a random
 * wait both bands buzz at once and the first index pinch draws and fires; the other one falls.
 * Draw early and your gun clicks on nothing: the round goes to the other player. With every
 * player on a band the screen and speaker give nothing away: you only feel it. First to 3.
 */
class Quickdraw(host: GameView) : Game(host) {
    private val target = 3
    private val score = IntArray(2)
    private enum class State { WAIT, GO, RESULT }
    private var state = State.WAIT
    private var waitFor = 0f
    private var goAt = 0f
    private var resultFor = 0f
    private var roundWinner: Int? = null
    private var line = ""
    private val computerAt = FloatArray(2)

    // Each gunslinger: how far the gun is drawn (0…1), the muzzle flash, falling (0…1).
    private val drawn = FloatArray(2)
    private val drawing = BooleanArray(2)
    private val flash = FloatArray(2)
    private val falling = FloatArray(2)
    private val shot = BooleanArray(2)
    // A hat knocked off: where, how fast, its spin.
    private val hatX = FloatArray(2)
    private val hatY = FloatArray(2)
    private val hatVX = FloatArray(2)
    private val hatVY = FloatArray(2)
    private val hatSpin = FloatArray(2)
    private val hatOff = BooleanArray(2)

    private class Puff(var x: Float, var y: Float, var r: Float, var life: Float, val grey: Boolean)
    private val puffs = ArrayList<Puff>()
    private var tracer = 0f
    private var tracerFrom = 0
    private var weed = false
    private var weedX = 0f
    private var weedSpin = 0f
    private var windStream = 0

    /** Nobody needs the screen to see Go: every player is on a band. */
    private val blind get() = !isTouch(0) && !isTouch(1)

    private val ground get() = h * .76f
    private val unit get() = h * .3f
    private fun feet(player: Int) = if (player == 0) w * .2f else w * .8f
    private fun facing(player: Int) = if (player == 0) 1f else -1f

    override fun begin() {
        score.fill(0)
        round()
    }

    private fun round() {
        state = State.WAIT
        waitFor = 1.8f + Random.nextFloat() * 3.4f
        roundWinner = null
        line = ""
        drawn.fill(0f)
        drawing.fill(false)
        flash.fill(0f)
        falling.fill(0f)
        shot.fill(false)
        hatOff.fill(false)
        tracer = 0f
        // Now and then a tumbleweed rolls through while they wait.
        if (Random.nextFloat() < .35f) rollWeed()
    }

    override fun paused(on: Boolean) {
        if (on) {
            ArcadeSound.stop(windStream)
            windStream = 0
        } else if (windStream == 0) {
            windStream = sound("wind", .3f, 1f, loop = true)
        }
    }

    override fun press(player: Int, finger: String, down: Boolean) {
        if (!down || finger != "index") return
        when (state) {
            State.WAIT -> {
                // Too soon: the gun clicks on nothing and the round goes to the other player.
                drawing[player] = true
                sound("click")
                puff(gunTip(player).first, gunTip(player).second, false)
                buzz(player, Arcade.Buzzes.MISS)
                award(1 - player, "${name(player)} drew too soon")
            }
            State.GO -> {
                val ms = ((time - goAt) * 1000).toInt()
                drawing[player] = true
                drawn[player] = max(drawn[player], .6f)
                fire(player)
                award(player, "$ms ms")
            }
            State.RESULT -> Unit
        }
    }

    private fun fire(player: Int) {
        val other = 1 - player
        flash[player] = .1f
        tracer = .08f
        tracerFrom = player
        sound("bang")
        if (Random.nextFloat() < .4f) sound("ricochet", .4f, .9f + Random.nextFloat() * .3f)
        val (tx, ty) = gunTip(player)
        puff(tx, ty, true)
        shot[other] = true
        buzz(other, Arcade.Buzzes.LOSE)
        // The hat goes flying.
        hatOff[other] = true
        hatX[other] = feet(other)
        hatY[other] = ground - unit * 1.0f
        hatVX[other] = -facing(other) * unit * (1.2f + Random.nextFloat())
        hatVY[other] = -unit * (2.2f + Random.nextFloat())
        hatSpin[other] = 0f
    }

    private fun puff(x: Float, y: Float, grey: Boolean) {
        repeat(if (grey) 7 else 4) {
            puffs += Puff(x + (Random.nextFloat() - .5f) * dp(10f), y + (Random.nextFloat() - .5f) * dp(8f), dp(4f + Random.nextFloat() * 5f), 1f, grey)
        }
    }

    private fun award(player: Int, why: String) {
        score[player]++
        buzz(player, Arcade.Buzzes.SCORE)
        roundWinner = player
        line = why
        state = State.RESULT
        resultFor = 2.4f
    }

    override fun computer(player: Int, dt: Float) {
        if (state == State.GO && time >= computerAt[player]) press(player, "index", true)
    }

    override fun step(dt: Float) {
        for (p in 0..1) {
            if (drawing[p]) drawn[p] = min(1f, drawn[p] + dt / .12f)
            flash[p] = max(0f, flash[p] - dt)
            if (shot[p]) {
                val was = falling[p]
                falling[p] = min(1f, falling[p] + dt / .55f)
                if (was < 1f && falling[p] >= 1f) {
                    sound("thud")
                    repeat(6) { puffs += Puff(feet(p) - facing(p) * unit * .9f + (Random.nextFloat() - .5f) * unit * .5f, ground, dp(5f + Random.nextFloat() * 6f), 1f, false) }
                }
            }
            if (hatOff[p]) {
                hatVY[p] += unit * 7f * dt
                hatX[p] += hatVX[p] * dt
                hatY[p] = min(ground - dp(3f), hatY[p] + hatVY[p] * dt)
                if (hatY[p] >= ground - dp(3f)) { hatVX[p] *= .9f; hatVY[p] = 0f } else hatSpin[p] += dt * 540f
            }
        }
        tracer = max(0f, tracer - dt)
        val it = puffs.iterator()
        while (it.hasNext()) {
            val puff = it.next()
            puff.life -= dt * (if (puff.grey) .9f else 1.4f)
            puff.y -= dp(14f) * dt
            puff.r += dp(10f) * dt
            if (puff.life <= 0) it.remove()
        }
        if (weed) {
            weedX += dp(110f) * dt
            weedSpin += dt * 360f
            if (weedX > w + dp(40f)) weed = false
        }
        when (state) {
            State.WAIT -> {
                waitFor -= dt
                if (waitFor <= 0) {
                    state = State.GO
                    goAt = time
                    buzzBoth(Arcade.Buzzes.GO)
                    if (!blind) sound("blip", 1f, 1.8f)
                    for (player in 0..1) computerAt[player] = time + skill(.36f, .22f, .17f) + Random.nextFloat() * skill(.3f, .22f, .12f)
                }
            }
            State.GO -> if (time - goAt > 3f) {
                roundWinner = null
                line = "Nobody drew"
                state = State.RESULT
                resultFor = 1.6f
                rollWeed()
            }
            State.RESULT -> {
                resultFor -= dt
                if (resultFor <= 0) {
                    val leader = (0..1).firstOrNull { score[it] >= target }
                    if (leader != null) finish(leader, "${score[0]} – ${score[1]}") else round()
                }
            }
        }
    }

    // Drawing.

    private var sky: LinearGradient? = null
    private var skyFor = 0f
    private val skyPaint = Paint()
    private val path = Path()

    private val SKY_TOP = 0xFF120F1F.toInt()
    private val SKY_LOW = 0xFF7A3328.toInt()
    private val SUN = 0xFFF2A65A.toInt()
    private val MESA = 0xFF2B1820.toInt()
    private val DIRT = 0xFF2E2019.toInt()
    private val DIRT_LINE = 0xFF443026.toInt()
    private val CACTUS = 0xFF1E2B22.toInt()
    private val SKIN = 0xFFD9A77E.toInt()
    private val DARK = 0xFF1A1411.toInt()
    private val HAT = 0xFF3B2A1F.toInt()
    private val GUN = 0xFF9FA4AB.toInt()

    private fun gunTip(player: Int): Pair<Float, Float> {
        val f = facing(player)
        val u = unit
        val sx = feet(player) + f * u * .05f
        val sy = ground - u * .74f
        val t = ease(drawn[player])
        val hx = sx + f * u * (.05f + .37f * t)
        val hy = sy + u * (.24f - .26f * t)
        return (hx + f * u * .16f) to (hy - u * .02f)
    }

    private fun ease(t: Float) = 1 - (1 - t) * (1 - t)

    override fun draw(canvas: Canvas) {
        drawScene(canvas)
        for (player in 0..1) drawSlinger(canvas, player)
        // The shot: a streak from the gun to the other one.
        if (tracer > 0) {
            val (tx, ty) = gunTip(tracerFrom)
            stroke.color = withAlpha(0xFFFFE6A8.toInt(), tracer / .08f)
            stroke.strokeWidth = dp(2.5f)
            canvas.drawLine(tx, ty, feet(1 - tracerFrom), ground - unit * .65f, stroke)
        }
        for (puff in puffs) {
            fill.color = withAlpha(if (puff.grey) 0xFFD8D4CC.toInt() else 0xFF8A6A50.toInt(), puff.life * .55f)
            canvas.drawCircle(puff.x, puff.y, puff.r, fill)
        }
        // The score: a notch per round won, over each.
        for (player in 0..1) {
            label(canvas, "${score[player]}", feet(player), h * .14f, 40f, color(player), ArcadeTheme.MONO)
        }
        when (state) {
            State.WAIT -> label(canvas, if (blind) "Feel for the buzz" else "Wait for it", w / 2, h * .36f, 18f, withAlpha(ArcadeTheme.INK, .7f), ArcadeTheme.MEDIUM)
            State.GO -> if (blind) {
                label(canvas, "Feel for the buzz", w / 2, h * .36f, 18f, withAlpha(ArcadeTheme.INK, .7f), ArcadeTheme.MEDIUM)
            } else {
                label(canvas, "DRAW!", w / 2, h * .36f, 64f, SUN)
            }
            State.RESULT -> {
                val winner = roundWinner
                if (winner != null) label(canvas, name(winner), w / 2, h * .3f, 30f, color(winner))
                label(canvas, line, w / 2, h * .3f + dp(36f), 16f, ArcadeTheme.INK, ArcadeTheme.MEDIUM)
            }
        }
        label(canvas, "First to $target", w / 2, h - dp(18f), 12f, withAlpha(ArcadeTheme.INK, .5f), ArcadeTheme.MEDIUM)
    }

    private fun drawScene(canvas: Canvas) {
        if (sky == null || skyFor != h) {
            sky = LinearGradient(0f, 0f, 0f, ground, SKY_TOP, SKY_LOW, Shader.TileMode.CLAMP)
            skyFor = h
        }
        skyPaint.shader = sky
        canvas.drawRect(0f, 0f, w, ground, skyPaint)
        // The sun, low, and a flash of it at Draw when the screen may show it.
        fill.color = withAlpha(SUN, .9f)
        canvas.drawCircle(w / 2, ground - h * .08f, h * .13f, fill)
        fill.color = withAlpha(SUN, .15f)
        canvas.drawCircle(w / 2, ground - h * .08f, h * .2f, fill)
        // Mesas on the horizon.
        fill.color = MESA
        path.reset()
        path.moveTo(0f, ground)
        path.lineTo(0f, ground - h * .1f)
        path.lineTo(w * .08f, ground - h * .1f)
        path.lineTo(w * .11f, ground - h * .16f)
        path.lineTo(w * .26f, ground - h * .16f)
        path.lineTo(w * .29f, ground - h * .07f)
        path.lineTo(w * .62f, ground - h * .05f)
        path.lineTo(w * .66f, ground - h * .13f)
        path.lineTo(w * .74f, ground - h * .13f)
        path.lineTo(w * .78f, ground - h * .2f)
        path.lineTo(w * .9f, ground - h * .2f)
        path.lineTo(w * .93f, ground - h * .09f)
        path.lineTo(w, ground - h * .09f)
        path.lineTo(w, ground)
        path.close()
        canvas.drawPath(path, fill)
        // The street.
        fill.color = DIRT
        canvas.drawRect(0f, ground, w, h, fill)
        stroke.color = DIRT_LINE
        stroke.strokeWidth = dp(1.5f)
        for (i in 1..3) {
            val y = ground + (h - ground) * i / 4f
            canvas.drawLine(w * (.05f * i), y, w * (1 - .05f * i), y, stroke)
        }
        // Two cacti.
        cactus(canvas, w * .42f, ground, h * .13f)
        cactus(canvas, w * .6f, ground, h * .09f)
        // A tumbleweed.
        if (weed) {
            val r = dp(14f)
            val y = ground - r - abs(sin(weedX / dp(40f))) * dp(12f)
            stroke.color = 0xFF8B6B45.toInt()
            stroke.strokeWidth = dp(1.5f)
            canvas.save()
            canvas.rotate(weedSpin, weedX, y)
            canvas.drawCircle(weedX, y, r, stroke)
            canvas.drawLine(weedX - r, y, weedX + r, y, stroke)
            canvas.drawLine(weedX, y - r, weedX, y + r, stroke)
            canvas.drawCircle(weedX + r * .2f, y - r * .1f, r * .55f, stroke)
            canvas.restore()
        }
    }

    private fun cactus(canvas: Canvas, x: Float, y: Float, tall: Float) {
        stroke.color = CACTUS
        stroke.strokeWidth = tall * .18f
        canvas.drawLine(x, y, x, y - tall, stroke)
        stroke.strokeWidth = tall * .12f
        canvas.drawLine(x, y - tall * .45f, x - tall * .3f, y - tall * .45f, stroke)
        canvas.drawLine(x - tall * .3f, y - tall * .45f, x - tall * .3f, y - tall * .72f, stroke)
        canvas.drawLine(x, y - tall * .6f, x + tall * .26f, y - tall * .6f, stroke)
        canvas.drawLine(x + tall * .26f, y - tall * .6f, x + tall * .26f, y - tall * .82f, stroke)
    }

    /** A gunslinger, feet on the street, facing the other one; falling backwards when shot. */
    private fun drawSlinger(canvas: Canvas, player: Int) {
        val u = unit
        val f = facing(player)
        val x = feet(player)
        val y = ground
        canvas.save()
        val fall = ease(falling[player])
        canvas.rotate(-f * 82f * fall, x - f * u * .05f, y)
        // Shadow.
        fill.color = withAlpha(0xFF000000.toInt(), .35f)
        host.rect.set(x - u * .2f, y - u * .03f, x + u * .2f, y + u * .03f)
        canvas.drawOval(host.rect, fill)
        // Legs and boots.
        stroke.color = DARK
        stroke.strokeWidth = u * .07f
        canvas.drawLine(x - u * .03f, y - u * .45f, x - u * .1f, y - u * .03f, stroke)
        canvas.drawLine(x + u * .03f, y - u * .45f, x + u * .1f, y - u * .03f, stroke)
        stroke.strokeWidth = u * .05f
        canvas.drawLine(x - u * .1f, y - u * .02f, x - u * .1f + f * u * .07f, y - u * .02f, stroke)
        canvas.drawLine(x + u * .1f, y - u * .02f, x + u * .1f + f * u * .07f, y - u * .02f, stroke)
        // The coat, in the player's colour, and a belt with the holster.
        fill.color = color(player)
        host.rect.set(x - u * .12f, y - u * .8f, x + u * .12f, y - u * .4f)
        canvas.drawRoundRect(host.rect, u * .05f, u * .05f, fill)
        fill.color = DARK
        host.rect.set(x - u * .125f, y - u * .5f, x + u * .125f, y - u * .46f)
        canvas.drawRect(host.rect, fill)
        host.rect.set(x + f * u * .07f - u * .035f, y - u * .5f, x + f * u * .07f + u * .035f, y - u * .36f)
        canvas.drawRoundRect(host.rect, u * .015f, u * .015f, fill)
        // The far arm hangs.
        stroke.color = withAlpha(color(player), .8f)
        stroke.strokeWidth = u * .06f
        canvas.drawLine(x - f * u * .08f, y - u * .74f, x - f * u * .12f, y - u * .5f, stroke)
        // Head and hat (unless it's been shot off).
        fill.color = SKIN
        canvas.drawCircle(x + f * u * .01f, y - u * .88f, u * .075f, fill)
        if (!hatOff[player]) drawHat(canvas, x, y - u * .95f, u, player, 0f)
        // The gun arm: from the holster up to level, pointing at the other one.
        val t = ease(drawn[player])
        val sx = x + f * u * .05f
        val sy = y - u * .74f
        val hx = sx + f * u * (.05f + .37f * t)
        val hy = sy + u * (.24f - .26f * t)
        stroke.color = color(player)
        stroke.strokeWidth = u * .06f
        canvas.drawLine(sx, sy, hx, hy, stroke)
        if (t > .05f) {
            // The gun: grip in the hand, barrel along the arm's aim.
            stroke.color = GUN
            stroke.strokeWidth = u * .035f
            val bx = hx + f * u * .16f
            val by = hy - u * .02f
            canvas.drawLine(hx, hy - u * .01f, bx, by, stroke)
            stroke.color = DARK
            stroke.strokeWidth = u * .04f
            canvas.drawLine(hx, hy, hx - f * u * .02f, hy + u * .06f, stroke)
            if (flash[player] > 0) {
                val r = u * .07f * (flash[player] / .1f + .4f)
                fill.color = withAlpha(0xFFFFE6A8.toInt(), .95f)
                canvas.drawCircle(bx + f * r * .6f, by, r, fill)
                fill.color = withAlpha(SUN, .7f)
                canvas.drawCircle(bx + f * r * 1.4f, by, r * .6f, fill)
            }
        }
        canvas.restore()
        if (hatOff[player]) drawHat(canvas, hatX[player], hatY[player], u, player, hatSpin[player])
    }

    private fun drawHat(canvas: Canvas, x: Float, y: Float, u: Float, player: Int, spin: Float) {
        canvas.save()
        canvas.rotate(spin, x, y)
        fill.color = HAT
        host.rect.set(x - u * .17f, y - u * .02f, x + u * .17f, y + u * .02f)
        canvas.drawRoundRect(host.rect, u * .02f, u * .02f, fill)
        host.rect.set(x - u * .09f, y - u * .13f, x + u * .09f, y)
        canvas.drawRoundRect(host.rect, u * .03f, u * .03f, fill)
        fill.color = color(player)
        host.rect.set(x - u * .09f, y - u * .045f, x + u * .09f, y - u * .015f)
        canvas.drawRect(host.rect, fill)
        canvas.restore()
    }

    private fun rollWeed() {
        weed = true
        weedX = -dp(40f)
    }
}
