package dev.kb896.airgestures

import android.graphics.Canvas
import android.graphics.Path
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The look the lock games share. */
private object LockLook {
    const val BRASS = 0xFFB8913F.toInt()
    const val BRASS_DARK = 0xFF7A5E26.toInt()
    const val STEEL = 0xFFB9BEC6.toInt()
}

/**
 * BandDroid: Lockpick. Four pins in a row along the keyway, as in a real pin-tumbler lock.
 * Pinch and push your arm right to slide the pick in: the band clicks at each pin. Let go, then
 * pinch and raise your arm to lift the pin: the spring ticks, and at the shear line the band
 * gives a sharp click. Let go right there and the pin sets; lift past it and it oversets and
 * drops. Set all four and the lock turns. Most locks in 60 seconds wins.
 *
 * A pinch moves the pick one way only: along the keyway or up, whichever way you move first.
 * With thumb swipes (Arcade settings), swipes move it and a pinch lets go.
 */
class Lockpick(host: GameView) : Game(host) {
    private val length = 60f
    private val pins = 4
    private val tolerance = .075f

    private val locks = IntArray(2)
    /** Where the pick is along the keyway, in pins (0 outside, 1…4 under a pin). */
    private val pick = FloatArray(2)
    /** How far the pin over the pick is lifted (0…1.2). */
    private val lift = FloatArray(2)
    private val shear = Array(2) { FloatArray(4) }
    private val set = Array(2) { BooleanArray(4) }
    private val pinching = BooleanArray(2)
    /** What this pinch moves: 0 not decided yet, 1 along the keyway, 2 the pin. */
    private val axis = IntArray(2)
    private val drift = Array(2) { FloatArray(2) }
    private val clicked = BooleanArray(2)
    private val overset = BooleanArray(2)
    private val lastStep = IntArray(2)
    private val lastSlot = IntArray(2)
    private val message = arrayOf("", "")
    private val messageFor = FloatArray(2)
    private val messageGood = BooleanArray(2)
    private val opened = FloatArray(2)

    // The computer: where it means to let go, and a pause between moves.
    private val releaseAt = FloatArray(2)
    private val error = FloatArray(2)
    private val computerWait = FloatArray(2)

    override fun begin() {
        locks.fill(0)
        for (player in 0..1) {
            newLock(player)
            messageFor[player] = 0f
            opened[player] = 0f
        }
    }

    private fun newLock(player: Int) {
        pick[player] = 0f
        lift[player] = 0f
        set[player].fill(false)
        for (i in 0 until pins) shear[player][i] = .35f + Random.nextFloat() * .5f
        lastSlot[player] = 0
        overset[player] = false
        clicked[player] = false
        error[player] = skill(.14f, .08f, .035f)
        plan(player)
    }

    /** The pin over the pick (0…3), or -1. */
    private fun under(player: Int): Int {
        val slot = Math.round(pick[player])
        return if (slot in 1..pins && abs(pick[player] - slot) < .28f) slot - 1 else -1
    }

    private fun inWindow(player: Int, pin: Int) = abs(lift[player] - shear[player][pin]) <= tolerance

    // A pinch: press, move, let go.

    private fun grab(player: Int) {
        pinching[player] = true
        axis[player] = 0
        drift[player].fill(0f)
    }

    private fun letGo(player: Int) {
        pinching[player] = false
        val pin = under(player)
        if (pin < 0 || set[player][pin] || lift[player] <= .02f) {
            overset[player] = false
            return
        }
        if (!overset[player] && inWindow(player, pin)) {
            set[player][pin] = true
            buzz(player, Arcade.Buzzes.SCORE)
            sound("clink", .8f, .9f + pin * .08f)
            if (set[player].all { it }) open(player)
        } else {
            buzz(player, Arcade.Buzzes.pulse(110, 40))
            sound("tick", .4f, .6f)
        }
        lift[player] = 0f
        overset[player] = false
        clicked[player] = false
    }

    /** Arm movement in degrees while pinching: along the keyway (right) or the pin (up). */
    private fun nudge(player: Int, dx: Float, dy: Float) {
        if (axis[player] == 0) {
            drift[player][0] += dx
            drift[player][1] += dy
            axis[player] = when {
                abs(drift[player][0]) > 2.5f -> 1
                abs(drift[player][1]) > 2.5f -> 2
                else -> 0
            }
            if (axis[player] == 0) return
        }
        if (axis[player] == 1) slide(player, dx) else raise(player, dy)
    }

    private fun slide(player: Int, dx: Float) {
        if (lift[player] > .02f) return
        pick[player] = (pick[player] + dx * .12f).coerceIn(0f, pins + .6f)
        val slot = Math.round(pick[player])
        if (slot != lastSlot[player]) {
            lastSlot[player] = slot
            if (slot in 1..pins) {
                // A detent at each pin: a set one feels lighter.
                buzz(player, if (set[player][slot - 1]) Arcade.Buzzes.pulse(110, 20) else Arcade.Buzzes.pulse(230, 32))
                sound("tick", .45f, 1.1f)
            }
        }
    }

    private fun raise(player: Int, dy: Float) {
        val pin = under(player)
        if (pin < 0 || set[player][pin] || overset[player]) return
        val before = lift[player]
        lift[player] = (lift[player] + dy * .06f).coerceIn(0f, 1.2f)
        val step = (lift[player] / .08f).toInt()
        if (step != lastStep[player]) {
            lastStep[player] = step
            if (!inWindow(player, pin)) buzz(player, Arcade.Buzzes.pulse(100, 18))
        }
        // The shear line: one sharp click on the way up.
        if (inWindow(player, pin) && !clicked[player] && lift[player] > before) {
            clicked[player] = true
            buzz(player, "45:255:0")
            sound("click", .9f)
        }
        if (!inWindow(player, pin)) clicked[player] = false
        if (lift[player] > shear[player][pin] + tolerance + .12f) {
            overset[player] = true
            lift[player] = 0f
            buzz(player, Arcade.Buzzes.MISS)
            sound("thud", .7f)
            say(player, "Overset", false)
        }
    }

    private fun open(player: Int) {
        locks[player]++
        buzz(player, "180:255:120,70:255:0")
        sound("thud")
        sound("unlock")
        say(player, "Open!", true)
        opened[player] = .8f
        newLock(player)
    }

    private fun say(player: Int, text: String, good: Boolean) {
        message[player] = text
        messageFor[player] = 1.2f
        messageGood[player] = good
    }

    // Input.

    override fun press(player: Int, finger: String, down: Boolean) {
        if (finger != "index") return
        if (host.swipes && !isTouch(player)) {
            if (down) letGo(player)
            return
        }
        if (down) grab(player) else letGo(player)
    }

    override fun move(player: Int, dx: Double, dy: Double) {
        if (host.swipes && !isTouch(player)) {
            // Swipes: each glide moves along the keyway or the pin, whichever it goes.
            if (abs(dx) >= abs(dy)) slide(player, dx.toFloat()) else raise(player, dy.toFloat())
            return
        }
        if (pinching[player]) nudge(player, dx.toFloat(), dy.toFloat())
    }

    // The computer: slide to the next pin, lift to where it thinks the line is, let go.

    private fun plan(player: Int) {
        releaseAt[player] = -1f
        computerWait[player] = skill(.5f, .3f, .15f)
    }

    override fun computer(player: Int, dt: Float) {
        if (computerWait[player] > 0) { computerWait[player] -= dt; return }
        val next = (0 until pins).firstOrNull { !set[player][it] } ?: return
        val target = next + 1f
        if (abs(pick[player] - target) > .05f) {
            if (!pinching[player]) { grab(player); axis[player] = 1 }
            val speed = skill(2f, 3f, 4.2f) * dt
            slide(player, ((target - pick[player]).coerceIn(-speed, speed)) / .12f)
            if (abs(pick[player] - target) <= .05f) { pinching[player] = false; computerWait[player] = skill(.4f, .25f, .12f) }
            return
        }
        if (overset[player]) { letGo(player); return }
        if (!pinching[player]) {
            grab(player)
            axis[player] = 2
            releaseAt[player] = shear[player][next] + (Random.nextFloat() * 2 - 1) * error[player]
        }
        raise(player, skill(.7f, .9f, 1.1f) * dt / .06f)
        if (lift[player] >= releaseAt[player]) {
            letGo(player)
            if (!set[player][next]) error[player] *= .6f
            computerWait[player] = skill(.5f, .3f, .15f)
        }
    }

    override fun step(dt: Float) {
        for (player in 0..1) {
            messageFor[player] = max(0f, messageFor[player] - dt)
            opened[player] = max(0f, opened[player] - dt)
        }
        if (time >= length) {
            val a = locks[0] * 10 + set[0].count { it }
            val b = locks[1] * 10 + set[1].count { it }
            finish(if (a > b) 0 else if (b > a) 1 else null, "${locks[0]} – ${locks[1]} locks")
        }
    }

    // Drawing: the lock from the side, its face cut away to show the springs.

    private val path = Path()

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
        val lw = w * .36f
        val lh = min(h * .46f, lw * .75f)
        val x0 = cx - lw / 2
        val top = h * .5f - lh / 2
        label(canvas, "${locks[player]}", cx, h * .1f, 34f, color(player), ArcadeTheme.MONO)
        // The housing, and the plug below the shear line.
        fill.color = LockLook.BRASS_DARK
        host.rect.set(x0, top, x0 + lw, top + lh)
        canvas.drawRoundRect(host.rect, dp(10f), dp(10f), fill)
        val plugTop = top + lh * .55f
        fill.color = LockLook.BRASS
        host.rect.set(x0 + lw * .04f, plugTop, x0 + lw * .96f, top + lh * .92f)
        canvas.drawRoundRect(host.rect, dp(6f), dp(6f), fill)
        if (isTouch(player)) {
            // A touch player can't feel the click: the plug glows near the line.
            val pin = under(player)
            if (pin >= 0 && !set[player][pin]) {
                val near = (1 - abs(lift[player] - shear[player][pin]) / .3f).coerceIn(0f, 1f)
                fill.color = withAlpha(ArcadeTheme.GOOD, near * near * .5f)
                canvas.drawRoundRect(host.rect, dp(6f), dp(6f), fill)
            }
        }
        stroke.color = withAlpha(color(player), if (opened[player] > 0) 1f else .55f)
        stroke.strokeWidth = dp(2f)
        host.rect.set(x0, top, x0 + lw, top + lh)
        canvas.drawRoundRect(host.rect, dp(10f), dp(10f), stroke)
        // The keyway.
        val keyY = top + lh * .82f
        fill.color = ArcadeTheme.BACKGROUND
        host.rect.set(x0 - dp(2f), keyY - lh * .05f, x0 + lw * .96f, keyY + lh * .05f)
        canvas.drawRect(host.rect, fill)
        // The pins: a column each, spring on top. A set pin is latched and green.
        val gap = lw / (pins + 1.2f)
        val current = under(player)
        for (i in 0 until pins) {
            val px = x0 + gap * (i + 1.1f)
            val colTop = top + lh * .08f
            val l = when {
                set[player][i] -> shear[player][i]
                i == current -> lift[player]
                else -> 0f
            }
            val rise = l * lh * .3f
            // The spring, squeezed as the pin rises.
            stroke.color = withAlpha(LockLook.STEEL, .8f)
            stroke.strokeWidth = dp(1.5f)
            val springBottom = top + lh * .32f - rise
            val coils = 6
            path.reset()
            path.moveTo(px, colTop)
            for (c in 1..coils) {
                val y = colTop + (springBottom - colTop) * c / coils
                path.lineTo(px + (if (c % 2 == 0) -1 else 1) * gap * .16f, y)
            }
            canvas.drawPath(path, stroke)
            // The driver pin and the key pin.
            fill.color = if (set[player][i]) ArcadeTheme.GOOD else LockLook.BRASS
            host.rect.set(px - gap * .17f, springBottom, px + gap * .17f, springBottom + lh * .2f)
            canvas.drawRoundRect(host.rect, dp(3f), dp(3f), fill)
            fill.color = if (i == current && !set[player][i]) color(player) else LockLook.STEEL
            host.rect.set(px - gap * .17f, springBottom + lh * .21f, px + gap * .17f, keyY - lh * .05f - rise * .2f)
            canvas.drawRoundRect(host.rect, dp(3f), dp(3f), fill)
        }
        // The pick: in from the left along the keyway, its tip lifting the pin.
        val tipX = x0 + gap * (pick[player] + .1f)
        val tipLift = if (current >= 0 && !set[player][current]) lift[player] * lh * .06f else 0f
        stroke.color = LockLook.STEEL
        stroke.strokeWidth = dp(3f)
        canvas.drawLine(x0 - lw * .12f, keyY, tipX - gap * .15f, keyY, stroke)
        canvas.drawLine(tipX - gap * .15f, keyY, tipX, keyY - lh * .04f - tipLift, stroke)
        fill.color = color(player)
        host.rect.set(x0 - lw * .2f, keyY - dp(5f), x0 - lw * .1f, keyY + dp(5f))
        canvas.drawRoundRect(host.rect, dp(4f), dp(4f), fill)
        // Lines: what happened, or how to play.
        val y = top - dp(22f)
        if (messageFor[player] > 0) {
            label(canvas, message[player], cx, y, 20f, withAlpha(if (messageGood[player]) ArcadeTheme.GOOD else ArcadeTheme.BAD, messageFor[player]))
        } else if (!isComputer(player) && time < 10) {
            label(canvas, if (isTouch(player)) "Drag right to a pin, then up" else "Pinch: push right, then lift", cx, y, 13f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
        }
    }
}

/**
 * BandDroid: Lock Twist. A dial lock with four gates. Pinch and twist (turn your forearm) the
 * way the arrow shows: the dial ticks as it turns, rubs harder near the gate, and when you
 * cross the gate slowly it falls in with a THUNK. Too fast and it slips past: go back and try
 * again. Each gate turns the other way. Four gates open the lock; most locks in 60 seconds wins.
 */
class LockTwist(host: GameView) : Game(host) {
    private val length = 60f
    private val gates = 4
    /** Faster than this (dial degrees a second) and the gate slips past. */
    private val slow = 150f

    private val locks = IntArray(2)
    private val dial = FloatArray(2)
    private val speed = FloatArray(2)
    private val gate = IntArray(2)
    private val target = FloatArray(2)
    private val pinching = BooleanArray(2)
    private val lastTick = IntArray(2)
    private val moved = FloatArray(2)
    private val message = arrayOf("", "")
    private val messageFor = FloatArray(2)
    private val messageGood = BooleanArray(2)
    private val opened = FloatArray(2)
    private val computerSpeed = FloatArray(2)

    /** Gate [gate]'s way: clockwise (+1) on even gates, back on odd. */
    private fun way(player: Int) = if (gate[player] % 2 == 0) 1f else -1f

    override fun begin() {
        locks.fill(0)
        for (player in 0..1) {
            dial[player] = 0f
            newLock(player)
            messageFor[player] = 0f
            opened[player] = 0f
        }
    }

    private fun newLock(player: Int) {
        gate[player] = 0
        newGate(player)
    }

    private fun newGate(player: Int) {
        target[player] = dial[player] + way(player) * (50f + Random.nextFloat() * 110f)
        computerSpeed[player] = skill(110f, 120f, 125f) + (if (Random.nextFloat() < skill(.35f, .15f, .03f)) 70f else 0f)
    }

    override fun press(player: Int, finger: String, down: Boolean) {
        if (finger == "index") pinching[player] = down
    }

    override fun move(player: Int, dx: Double, dy: Double) {
        if (!pinching[player] && !(host.swipes && !isTouch(player))) return
        turn(player, dx.toFloat() * 2.5f)
    }

    private fun turn(player: Int, by: Float) {
        val before = dial[player]
        dial[player] += by
        moved[player] += by
        val now = dial[player]
        // A click every 10 degrees; it rubs harder in the last 25 degrees before the gate.
        val tick = Math.floorDiv(now.toInt(), 10)
        if (tick != lastTick[player]) {
            lastTick[player] = tick
            val toGate = (target[player] - now) * way(player)
            val near = if (toGate in 0f..25f) 1 - toGate / 25f else 0f
            buzz(player, Arcade.Buzzes.pulse((80 + 120 * near).toInt(), 16 + (near * 12).toInt()))
            sound("tick", .2f + .2f * near, .9f)
        }
        // Crossing the gate the right way.
        val t = target[player]
        val crossed = if (way(player) > 0) before < t && now >= t else before > t && now <= t
        if (!crossed) return
        if (speed[player] <= slow) {
            buzz(player, "190:255:0")
            sound("thud")
            sound("clink", .6f, .8f + gate[player] * .1f)
            gate[player]++
            if (gate[player] >= gates) {
                locks[player]++
                buzz(player, Arcade.Buzzes.WIN)
                sound("unlock")
                say(player, "Open!", true)
                opened[player] = .8f
                newLock(player)
            } else {
                newGate(player)
            }
        } else {
            buzz(player, Arcade.Buzzes.pulse(170, 22))
            say(player, "Too fast", false)
        }
    }

    private fun say(player: Int, text: String, good: Boolean) {
        message[player] = text
        messageFor[player] = 1.1f
        messageGood[player] = good
    }

    private val backing = BooleanArray(2)

    override fun computer(player: Int, dt: Float) {
        // It turns toward the gate; when it slipped past (too fast), it backs up and comes again slower.
        val toGate = (target[player] - dial[player]) * way(player)
        if (toGate <= 0) {
            backing[player] = true
            computerSpeed[player] = skill(110f, 120f, 125f)
        }
        if (backing[player]) {
            if (toGate > 25f) backing[player] = false else turn(player, -way(player) * 160f * dt)
            return
        }
        turn(player, way(player) * computerSpeed[player] * dt)
    }

    override fun step(dt: Float) {
        for (player in 0..1) {
            messageFor[player] = max(0f, messageFor[player] - dt)
            opened[player] = max(0f, opened[player] - dt)
            // How fast the dial is turning, smoothed.
            val now = if (dt > 0) abs(moved[player]) / dt else 0f
            speed[player] += (now - speed[player]) * min(1f, dt * 12f)
            moved[player] = 0f
        }
        if (time >= length) {
            val a = locks[0] * 10 + gate[0]
            val b = locks[1] * 10 + gate[1]
            finish(if (a > b) 0 else if (b > a) 1 else null, "${locks[0]} – ${locks[1]} locks")
        }
    }

    override fun draw(canvas: Canvas) {
        stroke.color = ArcadeTheme.LINE
        stroke.strokeWidth = dp(1.5f)
        canvas.drawLine(w / 2, dp(84f), w / 2, h, stroke)
        val left = (length - time).coerceAtLeast(0f)
        label(canvas, "${left.toInt()}", w / 2, dp(66f), 16f, if (left < 10) ArcadeTheme.BAD else ArcadeTheme.DIM, ArcadeTheme.MONO)
        for (player in 0..1) drawDial(canvas, player)
    }

    private fun drawDial(canvas: Canvas, player: Int) {
        val cx = player * w / 2 + w / 4
        val cy = h * .55f
        val r = min(w * .13f, h * .26f)
        label(canvas, "${locks[player]}", cx, h * .1f, 34f, color(player), ArcadeTheme.MONO)
        // The face, glowing near the gate for a touch player.
        fill.color = LockLook.BRASS_DARK
        canvas.drawCircle(cx, cy, r * 1.12f, fill)
        if (isTouch(player)) {
            val toGate = (target[player] - dial[player]) * way(player)
            val near = if (toGate in 0f..40f) 1 - toGate / 40f else 0f
            fill.color = withAlpha(ArcadeTheme.GOOD, near * near * .6f)
            canvas.drawCircle(cx, cy, r * 1.12f, fill)
        }
        fill.color = LockLook.BRASS
        canvas.drawCircle(cx, cy, r, fill)
        // Its notches, turning with the dial.
        stroke.color = withAlpha(ArcadeTheme.BACKGROUND, .7f)
        for (i in 0 until 36) {
            val a = Math.toRadians((dial[player] + i * 10).toDouble())
            val inner = if (i % 3 == 0) r * .78f else r * .86f
            stroke.strokeWidth = if (i % 3 == 0) dp(2.5f) else dp(1.5f)
            canvas.drawLine(cx + cos(a).toFloat() * inner, cy + sin(a).toFloat() * inner, cx + cos(a).toFloat() * r * .95f, cy + sin(a).toFloat() * r * .95f, stroke)
        }
        fill.color = LockLook.BRASS_DARK
        canvas.drawCircle(cx, cy, r * .3f, fill)
        // The mark at the top, and the way to turn.
        fill.color = color(player)
        path.reset()
        path.moveTo(cx, cy - r * 1.02f)
        path.lineTo(cx - dp(8f), cy - r * 1.22f)
        path.lineTo(cx + dp(8f), cy - r * 1.22f)
        path.close()
        canvas.drawPath(path, fill)
        label(canvas, if (way(player) > 0) "↻" else "↺", cx, cy, 30f, ArcadeTheme.INK)
        // The gates done.
        for (i in 0 until gates) {
            fill.color = if (i < gate[player]) ArcadeTheme.GOOD else ArcadeTheme.FIELD
            canvas.drawCircle(cx + (i - 1.5f) * dp(18f), cy + r * 1.35f, dp(5f), fill)
        }
        val y = cy - r * 1.5f
        if (messageFor[player] > 0) {
            label(canvas, message[player], cx, y, 20f, withAlpha(if (messageGood[player]) ArcadeTheme.GOOD else ArcadeTheme.BAD, messageFor[player]))
        } else if (!isComputer(player) && time < 10) {
            label(canvas, if (isTouch(player)) "Drag slowly till it thunks" else "Pinch and twist slowly", cx, y, 13f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
        }
    }

    private val path = Path()
}
