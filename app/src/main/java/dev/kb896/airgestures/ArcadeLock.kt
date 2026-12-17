package dev.kb896.airgestures

import android.graphics.Canvas
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * BandDroid: Lockpick. A lock each. Turn the forearm to move the pick: the band clicks as it
 * goes, harder the nearer it is to the pin's sweet spot. There, hold an index pinch for tension
 * and the pin turns and sets. Hold tension off the spot and the pick strains, then snaps. Four
 * pins open a lock; most locks in 60 seconds wins. On a band you find the spot by feel; at the
 * touch screen the lock glows instead.
 */
class Lockpick(host: GameView) : Game(host) {
    private val length = 60f
    private val pinsPerLock = 4
    /** The pick's travel, degrees either side. */
    private val travel = 70f

    private val locks = IntArray(2)
    private val pin = IntArray(2)
    private val pick = FloatArray(2)
    private val spot = FloatArray(2)
    private val holding = BooleanArray(2)
    /** How far the current pin has turned (0…1) while tension is on the spot. */
    private val turn = FloatArray(2)
    /** How long the pick has strained (seconds) holding off the spot. */
    private val strain = FloatArray(2)
    /** A snapped pick: seconds until the new one's in. */
    private val stunned = FloatArray(2)
    private val lastTick = FloatArray(2)
    private val buzzIn = FloatArray(2)
    private val message = arrayOf("", "")
    private val messageFor = FloatArray(2)
    private val messageGood = BooleanArray(2)
    private val opened = FloatArray(2)

    // The computer: where it thinks the spot is, and what it's doing.
    private val guess = FloatArray(2)
    private val guessError = FloatArray(2)
    private val computerWait = FloatArray(2)
    private val computerHeld = FloatArray(2)

    private fun tolerance(player: Int) = 7.5f - pin[player] * 1.1f

    override fun begin() {
        locks.fill(0)
        for (player in 0..1) {
            newLock(player)
            pick[player] = 0f
            stunned[player] = 0f
            messageFor[player] = 0f
            opened[player] = 0f
        }
    }

    private fun newLock(player: Int) {
        pin[player] = 0
        newPin(player)
    }

    private fun newPin(player: Int) {
        spot[player] = (Random.nextFloat() * 2 - 1) * (travel - 12f)
        turn[player] = 0f
        strain[player] = 0f
        guessError[player] = skill(16f, 9f, 4.5f) * (if (Random.nextBoolean()) 1 else -1) * (.5f + Random.nextFloat())
        guess[player] = spot[player] + guessError[player]
        computerWait[player] = skill(.6f, .35f, .2f)
        computerHeld[player] = 0f
    }

    /** 0 far … 1 on the spot. */
    private fun closeness(player: Int) = (1 - abs(pick[player] - spot[player]) / 35f).coerceIn(0f, 1f)
    private fun onSpot(player: Int) = abs(pick[player] - spot[player]) <= tolerance(player)

    override fun move(player: Int, dx: Double, dy: Double) {
        if (stunned[player] > 0) return
        val before = pick[player]
        pick[player] = (pick[player] + (dx * 1.6).toFloat()).coerceIn(-travel, travel)
        clicks(player, before)
    }

    /** The pick passing over the wards: a click every 3 degrees, stronger near the spot. */
    private fun clicks(player: Int, before: Float) {
        val now = pick[player]
        if ((before / 3f).toInt() == (now / 3f).toInt() && abs(now - before) < 3f) return
        if (time - lastTick[player] < .035f) return
        lastTick[player] = time
        val near = closeness(player)
        if (onSpot(player)) buzz(player, Arcade.Buzzes.pulse(255, 45))
        else buzz(player, Arcade.Buzzes.pulse((50 + 205 * near * near).toInt(), 25 + (near * 12).toInt()))
        sound("tick", .25f, .8f + Random.nextFloat() * .3f)
    }

    override fun press(player: Int, finger: String, down: Boolean) {
        if (finger != "index") return
        holding[player] = down && stunned[player] <= 0
        if (!down) strain[player] = 0f
    }

    override fun touch(player: Int, touch: GameView.Touch) {
        // The bottom of your side is the tension button; a drag anywhere else moves the pick.
        val tension = touch.downY > h * .74f
        when (touch.phase) {
            GameView.Touch.DOWN -> if (tension) press(player, "index", true)
            GameView.Touch.MOVE -> if (!tension) move(player, (touch.dx / host.pxPerDegree).toDouble(), 0.0)
            GameView.Touch.UP -> if (tension) press(player, "index", false)
        }
    }

    override fun computer(player: Int, dt: Float) {
        if (stunned[player] > 0) { holding[player] = false; return }
        val gap = guess[player] - pick[player]
        val speed = skill(38f, 60f, 90f) * dt
        if (abs(gap) > .5f) {
            holding[player] = false
            val before = pick[player]
            pick[player] += gap.coerceIn(-speed, speed)
            clicks(player, before)
            return
        }
        if (computerWait[player] > 0) { computerWait[player] -= dt; return }
        holding[player] = true
        computerHeld[player] += dt
        // Off the spot: it gives up after a while (on Easy, sometimes too late) and guesses closer.
        if (!onSpot(player) && computerHeld[player] > skill(1.3f, .8f, .5f)) {
            holding[player] = false
            strain[player] = 0f
            computerHeld[player] = 0f
            guessError[player] *= -.5f
            guess[player] = spot[player] + guessError[player]
            computerWait[player] = skill(.5f, .3f, .15f)
        }
    }

    override fun step(dt: Float) {
        for (player in 0..1) {
            messageFor[player] = max(0f, messageFor[player] - dt)
            opened[player] = max(0f, opened[player] - dt)
            buzzIn[player] -= dt
            if (stunned[player] > 0) {
                stunned[player] -= dt
                continue
            }
            if (!holding[player]) {
                turn[player] = max(0f, turn[player] - dt * 2f)
                continue
            }
            if (onSpot(player)) {
                strain[player] = max(0f, strain[player] - dt)
                turn[player] += dt / .55f
                if (buzzIn[player] <= 0) { buzz(player, Arcade.Buzzes.pulse(210, 30)); buzzIn[player] = .11f }
                if (turn[player] >= 1f) setPin(player)
            } else {
                strain[player] += dt
                if (buzzIn[player] <= 0) { buzz(player, Arcade.Buzzes.pulse(255, 70)); buzzIn[player] = .2f }
                if (strain[player] > 1.2f) snap(player)
            }
        }
        if (time >= length) {
            val a = locks[0] * 10 + pin[0]
            val b = locks[1] * 10 + pin[1]
            finish(if (a > b) 0 else if (b > a) 1 else null, "${locks[0]} – ${locks[1]} locks")
        }
    }

    private fun setPin(player: Int) {
        pin[player]++
        sound("clink", .8f, .9f + pin[player] * .08f)
        if (pin[player] >= pinsPerLock) {
            locks[player]++
            buzz(player, Arcade.Buzzes.WIN)
            sound("unlock")
            say(player, "Open!", true)
            opened[player] = .8f
            holding[player] = false
            newLock(player)
        } else {
            buzz(player, Arcade.Buzzes.SCORE)
            newPin(player)
        }
    }

    private fun snap(player: Int) {
        holding[player] = false
        strain[player] = 0f
        turn[player] = 0f
        stunned[player] = 1.3f
        buzz(player, Arcade.Buzzes.MISS)
        sound("snap")
        say(player, "Snapped", false)
    }

    private fun say(player: Int, text: String, good: Boolean) {
        message[player] = text
        messageFor[player] = 1.2f
        messageGood[player] = good
    }

    // Drawing.

    private val BRASS = 0xFFB8913F.toInt()
    private val BRASS_DARK = 0xFF7A5E26.toInt()
    private val STEEL = 0xFFB9BEC6.toInt()

    override fun draw(canvas: Canvas) {
        stroke.color = ArcadeTheme.LINE
        stroke.strokeWidth = dp(1.5f)
        canvas.drawLine(w / 2, dp(84f), w / 2, h, stroke)
        val left = (length - time).coerceAtLeast(0f)
        label(canvas, "${left.toInt()}", w / 2, dp(66f), 16f, if (left < 10) ArcadeTheme.BAD else ArcadeTheme.DIM, ArcadeTheme.MONO)
        for (player in 0..1) drawLock(canvas, player)
    }

    private fun drawLock(canvas: Canvas, player: Int) {
        val cx = player * w / 2 + w / 4
        val cy = h * .5f
        val r = min(w * .13f, h * .2f)
        label(canvas, "${locks[player]}", cx, h * .1f, 34f, color(player), ArcadeTheme.MONO)
        // The lock's body, and a glow for a touch player (who can't feel the clicks).
        fill.color = ArcadeTheme.FIELD
        host.rect.set(cx - r * 1.5f, cy - r * 1.25f, cx + r * 1.5f, cy + r * 1.35f)
        canvas.drawRoundRect(host.rect, r * .3f, r * .3f, fill)
        if (isTouch(player) && stunned[player] <= 0) {
            fill.color = withAlpha(ArcadeTheme.GOOD, closeness(player) * closeness(player) * .35f)
            canvas.drawRoundRect(host.rect, r * .3f, r * .3f, fill)
        }
        stroke.color = withAlpha(color(player), if (opened[player] > 0) 1f else .5f)
        stroke.strokeWidth = dp(2f)
        canvas.drawRoundRect(host.rect, r * .3f, r * .3f, stroke)
        // The pins: set ones up and green, the one you're on in your colour.
        val pinW = r * .22f
        for (i in 0 until pinsPerLock) {
            val px = cx + (i - (pinsPerLock - 1) / 2f) * pinW * 1.8f
            val set = i < pin[player]
            val lift = if (set) r * .18f else if (i == pin[player]) r * .18f * turn[player] else 0f
            fill.color = when {
                set -> ArcadeTheme.GOOD
                i == pin[player] -> color(player)
                else -> ArcadeTheme.DIM
            }
            host.rect.set(px - pinW / 2, cy - r * 1.1f - lift, px + pinW / 2, cy - r * .8f - lift)
            canvas.drawRoundRect(host.rect, pinW * .3f, pinW * .3f, fill)
        }
        // The cylinder turns a little with tension; off the spot it shakes.
        val shake = if (holding[player] && !onSpot(player)) (Random.nextFloat() - .5f) * 6f * min(1f, strain[player]) else 0f
        val angle = turn[player] * 25f + shake
        fill.color = BRASS_DARK
        canvas.drawCircle(cx, cy + r * .1f, r * .72f, fill)
        fill.color = BRASS
        canvas.drawCircle(cx, cy + r * .1f, r * .64f, fill)
        canvas.save()
        canvas.rotate(angle, cx, cy + r * .1f)
        fill.color = ArcadeTheme.BACKGROUND
        host.rect.set(cx - r * .07f, cy - r * .3f, cx + r * .07f, cy + r * .5f)
        canvas.drawRoundRect(host.rect, r * .05f, r * .05f, fill)
        canvas.restore()
        // The pick, by its angle, and the gauge under the lock.
        val a = Math.toRadians((90 + pick[player] * .9f).toDouble())
        val tipX = cx
        val tipY = cy + r * .1f
        stroke.color = if (stunned[player] > 0) ArcadeTheme.DIM else STEEL
        stroke.strokeWidth = dp(3f)
        if (stunned[player] <= 0) canvas.drawLine(tipX, tipY, tipX + cos(a).toFloat() * r * 1.15f, tipY + sin(a).toFloat() * r * 1.15f, stroke)
        val gy = cy + r * 1.2f
        stroke.color = ArcadeTheme.LINE
        stroke.strokeWidth = dp(2f)
        canvas.drawLine(cx - r * 1.2f, gy, cx + r * 1.2f, gy, stroke)
        fill.color = color(player)
        canvas.drawCircle(cx + pick[player] / travel * r * 1.2f, gy, dp(5f), fill)
        // Strain: a red bar filling toward the snap.
        if (strain[player] > 0) {
            fill.color = withAlpha(ArcadeTheme.BAD, .85f)
            host.rect.set(cx - r * 1.2f, gy + dp(8f), cx - r * 1.2f + r * 2.4f * min(1f, strain[player] / 1.2f), gy + dp(12f))
            canvas.drawRoundRect(host.rect, dp(2f), dp(2f), fill)
        }
        if (messageFor[player] > 0) {
            label(canvas, message[player], cx, cy - r * 1.6f, 20f, withAlpha(if (messageGood[player]) ArcadeTheme.GOOD else ArcadeTheme.BAD, messageFor[player]))
        } else if (stunned[player] > 0) {
            label(canvas, "New pick…", cx, cy - r * 1.6f, 14f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
        } else if (!isComputer(player) && time < 8) {
            label(canvas, if (isTouch(player)) "Drag to feel, hold below" else "Turn to feel, pinch to turn", cx, cy - r * 1.6f, 13f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
        }
        // A touch player's tension button.
        if (isTouch(player)) {
            fill.color = if (holding[player]) color(player) else ArcadeTheme.FIELD
            host.rect.set(cx - r, h * .8f, cx + r, h * .8f + dp(44f))
            canvas.drawRoundRect(host.rect, dp(22f), dp(22f), fill)
            label(canvas, "Hold", cx, h * .8f + dp(22f), 14f, if (holding[player]) ArcadeTheme.BACKGROUND else ArcadeTheme.INK, ArcadeTheme.MEDIUM)
        }
    }
}
