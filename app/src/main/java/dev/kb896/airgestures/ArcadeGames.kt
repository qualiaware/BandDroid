package dev.kb896.airgestures

import android.graphics.Canvas
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * BandDroid: Paddle Duel. A paddle each, left and right, moved by tilting the forearm up and
 * down. The band ticks faster as the ball comes at you, thumps when you block it, and a pinch
 * just before it reaches you smashes it back faster. First to 7.
 */
class PaddleDuel(host: GameView) : Game(host) {
    private val target = 7
    private val paddle = FloatArray(2)
    private val score = IntArray(2)
    private val pressedAt = floatArrayOf(-9f, -9f)
    private val tickIn = FloatArray(2)
    private var x = 0f
    private var y = 0f
    private var vx = 0f
    private var vy = 0f
    private var serve = 0f
    /** Who the next serve goes to. */
    private var receiver = 0
    private var smashFlash = 0f
    private var computerAim = 0f
    private val trail = ArrayDeque<Pair<Float, Float>>()

    private val half get() = h * .11f
    private val inset get() = w * .05f
    private val thickness get() = max(dp(8f), w * .012f)
    private val radius get() = max(dp(7f), h * .02f)

    override fun begin() {
        score.fill(0)
        paddle[0] = h / 2
        paddle[1] = h / 2
        receiver = Random.nextInt(2)
        newServe()
    }

    private fun newServe() {
        x = w / 2
        y = h / 2
        vx = 0f
        vy = 0f
        serve = 1.1f
        trail.clear()
    }

    override fun size(width: Float, height: Float) {
        val oldH = h
        super.size(width, height)
        // A fold or unfold: keep the paddles and ball where they were, proportionally.
        if (oldH > 0) {
            paddle[0] *= height / oldH
            paddle[1] *= height / oldH
            y *= height / oldH
        }
    }

    override fun move(player: Int, dx: Double, dy: Double) {
        // About 26 degrees of tilt crosses the screen.
        paddle[player] = (paddle[player] - (dy * h / 26.0).toFloat()).coerceIn(half, h - half)
    }

    override fun touch(player: Int, touch: GameView.Touch) {
        // A finger drags its paddle directly; touching is also the smash pinch.
        if (touch.phase == GameView.Touch.MOVE) paddle[player] = (paddle[player] + touch.dy).coerceIn(half, h - half)
        if (touch.phase == GameView.Touch.DOWN) pressedAt[player] = time
    }

    override fun press(player: Int, finger: String, down: Boolean) {
        if (down && finger == "index") pressedAt[player] = time
    }

    override fun computer(player: Int, dt: Float) {
        val coming = (player == 0 && vx < 0) || (player == 1 && vx > 0)
        val goal = if (coming) y + computerAim else h / 2
        val speed = h * skill(.42f, .75f, 1.15f) * dt
        paddle[player] += (goal - paddle[player]).coerceIn(-speed, speed)
        paddle[player] = paddle[player].coerceIn(half, h - half)
        // It smashes now and then, just in time.
        val gap = if (player == 0) x - inset else w - inset - x
        if (coming && gap < w * .06f && Random.nextFloat() < skill(0f, .02f, .05f)) pressedAt[player] = time
    }

    override fun step(dt: Float) {
        smashFlash = max(0f, smashFlash - dt)
        if (serve > 0) {
            serve -= dt
            if (serve <= 0) {
                val speed = w * .42f
                val angle = (Random.nextFloat() - .5f) * .7f
                vx = speed * cos(angle) * (if (receiver == 0) -1 else 1)
                vy = speed * sin(angle)
                computerAim = (Random.nextFloat() - .5f) * half * skill(2.6f, 1.4f, .9f)
            }
            return
        }
        x += vx * dt
        y += vy * dt
        trail.addLast(x to y)
        if (trail.size > 10) trail.removeFirst()
        if (y < radius) { y = radius; vy = abs(vy) }
        if (y > h - radius) { y = h - radius; vy = -abs(vy) }

        // The ball coming at a player: their band ticks, faster as it nears.
        val player = if (vx < 0) 0 else 1
        val gap = (if (player == 0) x - inset else w - inset - x) / (w - 2 * inset)
        tickIn[player] -= dt
        if (gap in 0f..0.55f && tickIn[player] <= 0) {
            buzz(player, Arcade.Buzzes.SOFT)
            tickIn[player] = .12f + gap * .55f
        }

        hit(0)
        hit(1)

        if (x < -radius * 2) point(1)
        if (x > w + radius * 2) point(0)
    }

    private fun hit(player: Int) {
        val face = if (player == 0) inset + thickness / 2 else w - inset - thickness / 2
        val coming = if (player == 0) vx < 0 else vx > 0
        val reached = if (player == 0) x - radius <= face && x > face - thickness * 2 else x + radius >= face && x < face + thickness * 2
        if (!coming || !reached || abs(y - paddle[player]) > half + radius) return
        val offset = ((y - paddle[player]) / half).coerceIn(-1f, 1f)
        var speed = min(hypot(vx, vy) * 1.06f, w * 1.5f)
        val smash = time - pressedAt[player] < .22f
        if (smash) {
            speed = min(speed * 1.35f, w * 2f)
            smashFlash = .35f
        }
        val angle = offset * 0.95f
        vx = speed * cos(angle) * (if (player == 0) 1 else -1)
        vy = speed * sin(angle)
        x = if (player == 0) face + radius else face - radius
        buzz(player, if (smash) Arcade.Buzzes.SCORE else Arcade.Buzzes.HIT)
        computerAim = (Random.nextFloat() - .5f) * half * skill(2.6f, 1.4f, .9f)
    }

    private fun point(scorer: Int) {
        score[scorer]++
        buzz(1 - scorer, Arcade.Buzzes.MISS)
        buzz(scorer, Arcade.Buzzes.SCORE)
        receiver = 1 - scorer
        if (score[scorer] >= target) finish(scorer, "${score[0]} – ${score[1]}") else newServe()
    }

    override fun draw(canvas: Canvas) {
        // The net.
        stroke.color = ArcadeTheme.LINE
        stroke.strokeWidth = dp(3f)
        stroke.pathEffect = android.graphics.DashPathEffect(floatArrayOf(dp(10f), dp(12f)), 0f)
        canvas.drawLine(w / 2, 0f, w / 2, h, stroke)
        stroke.pathEffect = null
        label(canvas, "${score[0]}", w / 4, h * .16f, 64f, withAlpha(color(0), .5f), ArcadeTheme.MONO)
        label(canvas, "${score[1]}", w * 3 / 4, h * .16f, 64f, withAlpha(color(1), .5f), ArcadeTheme.MONO)
        // The paddles.
        for (player in 0..1) {
            val cx = if (player == 0) inset else w - inset
            fill.color = color(player)
            host.rect.set(cx - thickness / 2, paddle[player] - half, cx + thickness / 2, paddle[player] + half)
            canvas.drawRoundRect(host.rect, thickness / 2, thickness / 2, fill)
        }
        // The ball and its trail.
        trail.forEachIndexed { i, (tx, ty) ->
            fill.color = withAlpha(ArcadeTheme.INK, .05f + i * .03f)
            canvas.drawCircle(tx, ty, radius * (.5f + i * .04f), fill)
        }
        fill.color = if (smashFlash > 0) ArcadeTheme.GOOD else ArcadeTheme.INK
        canvas.drawCircle(x, y, radius, fill)
        if (smashFlash > 0) label(canvas, "SMASH", x, y - radius * 3, 18f, ArcadeTheme.GOOD)
        label(canvas, "First to $target", w / 2, h - dp(18f), 12f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
    }
}

/**
 * BandDroid: Hoop Shot. Each player has a hoop. Hold an index pinch to wind up: the band ticks
 * as the power rises and falls, and gives a strong buzz in the sweet spot. Let go there to
 * score. 45 seconds; the sweet spot moves every shot and narrows on a streak.
 */
class HoopShot(host: GameView) : Game(host) {
    private val length = 45f
    private val score = IntArray(2)
    private val streak = IntArray(2)
    private val holding = BooleanArray(2)
    private val power = FloatArray(2)
    private val rising = BooleanArray(2)
    private val zone = FloatArray(2)
    private val lastStep = IntArray(2)
    private val inZone = BooleanArray(2)
    /** A shot in the air: how far along (0…1), or below 0 when there's none. */
    private val flight = floatArrayOf(-1f, -1f)
    private val made = BooleanArray(2)
    private val points = IntArray(2)
    private val message = arrayOf("", "")
    private val messageFor = FloatArray(2)
    private val computerIn = FloatArray(2)

    private fun width(player: Int) = (.075f - streak[player] * .006f).coerceAtLeast(.04f)

    override fun begin() {
        score.fill(0)
        streak.fill(0)
        holding.fill(false)
        flight.fill(-1f)
        messageFor.fill(0f)
        for (player in 0..1) {
            zone[player] = newZone()
            computerIn[player] = 1.5f + Random.nextFloat()
        }
    }

    private fun newZone() = .4f + Random.nextFloat() * .5f

    private fun left(player: Int) = player * w / 2
    private fun center(player: Int) = left(player) + w / 4

    override fun press(player: Int, finger: String, down: Boolean) {
        if (finger != "index") return
        if (down && flight[player] < 0 && !holding[player]) {
            holding[player] = true
            power[player] = 0f
            rising[player] = true
            lastStep[player] = 0
            inZone[player] = false
        } else if (!down && holding[player]) {
            shoot(player)
        }
    }

    override fun touch(player: Int, touch: GameView.Touch) {
        when (touch.phase) {
            GameView.Touch.DOWN -> press(player, "index", true)
            GameView.Touch.UP -> press(player, "index", false)
        }
    }

    private fun shoot(player: Int) {
        holding[player] = false
        val off = abs(power[player] - zone[player])
        val good = off <= width(player)
        val perfect = off <= .02f
        made[player] = good
        points[player] = if (perfect) 3 else if (good) 2 else 0
        flight[player] = 0f
    }

    override fun computer(player: Int, dt: Float) {
        if (flight[player] >= 0) return
        computerIn[player] -= dt
        if (computerIn[player] > 0) return
        computerIn[player] = skill(2.2f, 1.6f, 1.3f) + Random.nextFloat() * .9f
        val roll = Random.nextFloat()
        made[player] = roll < skill(.35f, .55f, .75f)
        points[player] = if (roll < skill(.05f, .14f, .3f)) 3 else if (made[player]) 2 else 0
        flight[player] = 0f
    }

    override fun step(dt: Float) {
        for (player in 0..1) {
            messageFor[player] = max(0f, messageFor[player] - dt)
            if (holding[player]) {
                // Up in 1.1 s and back down: hold too long and the moment passes.
                power[player] += (if (rising[player]) dt else -dt) / 1.1f
                if (power[player] >= 1f) { power[player] = 1f; rising[player] = false }
                if (power[player] <= 0f) { power[player] = 0f; rising[player] = true }
                val now = abs(power[player] - zone[player]) <= width(player)
                val step = (power[player] * 6).toInt()
                if (now && !inZone[player]) buzz(player, Arcade.Buzzes.HIT)
                else if (step != lastStep[player] && !now) buzz(player, Arcade.Buzzes.SOFT)
                inZone[player] = now
                lastStep[player] = step
            }
            if (flight[player] >= 0) {
                flight[player] += dt / .6f
                if (flight[player] >= 1f) landed(player)
            }
        }
        if (time >= length) {
            val winner = when {
                score[0] > score[1] -> 0
                score[1] > score[0] -> 1
                else -> null
            }
            finish(winner, "${score[0]} – ${score[1]}")
        }
    }

    private fun landed(player: Int) {
        flight[player] = -1f
        score[player] += points[player]
        if (made[player]) {
            streak[player]++
            buzz(player, if (points[player] == 3) Arcade.Buzzes.WIN else Arcade.Buzzes.SCORE)
            message[player] = if (points[player] == 3) "Perfect +3" else "+2"
        } else {
            streak[player] = 0
            buzz(player, "90:110:0")
            message[player] = "Off the rim"
        }
        messageFor[player] = 1f
        zone[player] = newZone()
    }

    override fun draw(canvas: Canvas) {
        stroke.color = ArcadeTheme.LINE
        stroke.strokeWidth = dp(1.5f)
        // The divider starts under the timer.
        canvas.drawLine(w / 2, dp(48f), w / 2, h, stroke)
        val left = (length - time).coerceAtLeast(0f)
        label(canvas, "${left.toInt()}", w / 2, dp(26f), 16f, if (left < 10) ArcadeTheme.BAD else ArcadeTheme.DIM, ArcadeTheme.MONO)
        for (player in 0..1) drawSide(canvas, player)
    }

    private fun drawSide(canvas: Canvas, player: Int) {
        val cx = center(player)
        val hoopY = h * .28f
        val rim = min(w / 4, h) * .2f
        val ballR = rim * .38f
        val floor = h * .86f
        // The backboard and the rim.
        stroke.color = ArcadeTheme.DIM
        stroke.strokeWidth = dp(3f)
        canvas.drawLine(cx - rim * 1.2f, hoopY - rim * 1.3f, cx + rim * 1.2f, hoopY - rim * 1.3f, stroke)
        stroke.color = color(player)
        stroke.strokeWidth = dp(4f)
        canvas.drawLine(cx - rim, hoopY, cx + rim, hoopY, stroke)
        stroke.color = withAlpha(ArcadeTheme.INK, .3f)
        stroke.strokeWidth = dp(1.5f)
        for (i in 0..4) {
            val t = i / 4f
            canvas.drawLine(cx - rim + t * 2 * rim, hoopY, cx - rim * .6f + t * 1.2f * rim, hoopY + rim * 1.1f, stroke)
        }
        // The score.
        label(canvas, "${score[player]}", cx, h * .08f, 34f, color(player), ArcadeTheme.MONO)
        // The ball: on the floor, or on its way.
        val f = flight[player]
        val (bx, by) = if (f >= 0) {
            val endX = if (made[player]) cx else cx + rim * 1.4f * (if (player == 0) 1 else -1)
            val endY = if (made[player]) hoopY + rim * .5f else hoopY - rim * .2f
            val px = cx + (endX - cx) * f
            val arc = h * .25f * 4 * f * (1 - f)
            px to (floor + (endY - floor) * f - arc)
        } else cx to (floor - (if (holding[player]) power[player] * ballR * 1.2f else 0f))
        fill.color = color(player)
        canvas.drawCircle(bx, by, ballR, fill)
        // The meter: the power, and the sweet spot.
        val mx = if (player == 0) left(player) + dp(28f) else left(player) + w / 2 - dp(28f)
        val top = h * .22f
        val bottom = h * .9f
        val span = bottom - top
        fill.color = ArcadeTheme.FIELD
        host.rect.set(mx - dp(8f), top, mx + dp(8f), bottom)
        canvas.drawRoundRect(host.rect, dp(8f), dp(8f), fill)
        val zw = width(player)
        fill.color = withAlpha(ArcadeTheme.GOOD, .45f)
        host.rect.set(mx - dp(8f), bottom - (zone[player] + zw) * span, mx + dp(8f), bottom - (zone[player] - zw) * span)
        canvas.drawRoundRect(host.rect, dp(4f), dp(4f), fill)
        if (holding[player]) {
            fill.color = color(player)
            canvas.drawCircle(mx, bottom - power[player] * span, dp(10f), fill)
        }
        if (messageFor[player] > 0) {
            label(canvas, message[player], cx, h * .5f, 22f, withAlpha(if (made[player]) ArcadeTheme.GOOD else ArcadeTheme.DIM, messageFor[player]))
        } else if (!holding[player] && flight[player] < 0 && !isComputer(player) && time < 6) {
            label(canvas, "Hold a pinch", cx, h * .5f, 14f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
        }
    }
}

/**
 * BandDroid: Quickdraw. Both players wait; after a random moment both bands buzz at once and the
 * first index pinch wins the round. Pinch early and the other player gets it. With every player on
 * a band the screen stays dark: you only feel it. First to 3.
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

    /** Nobody needs the screen to see Go: every player is on a band. */
    private val blind get() = !isTouch(0) && !isTouch(1)

    override fun begin() {
        score.fill(0)
        round()
    }

    private fun round() {
        state = State.WAIT
        waitFor = 1.8f + Random.nextFloat() * 3.4f
        roundWinner = null
        line = ""
    }

    override fun press(player: Int, finger: String, down: Boolean) {
        if (!down || finger != "index") return
        when (state) {
            State.WAIT -> {
                // Too soon: the round goes to the other player.
                buzz(player, Arcade.Buzzes.MISS)
                award(1 - player, "${name(player)} was too soon")
            }
            State.GO -> {
                val ms = ((time - goAt) * 1000).toInt()
                buzz(1 - player, Arcade.Buzzes.LOSE)
                award(player, "$ms ms")
            }
            State.RESULT -> Unit
        }
    }

    private fun award(player: Int, why: String) {
        score[player]++
        buzz(player, Arcade.Buzzes.SCORE)
        roundWinner = player
        line = why
        state = State.RESULT
        resultFor = 2f
    }

    override fun computer(player: Int, dt: Float) {
        if (state == State.GO && time >= computerAt[player]) press(player, "index", true)
    }

    override fun step(dt: Float) {
        when (state) {
            State.WAIT -> {
                waitFor -= dt
                if (waitFor <= 0) {
                    state = State.GO
                    goAt = time
                    buzzBoth(Arcade.Buzzes.GO)
                    for (player in 0..1) computerAt[player] = time + skill(.36f, .22f, .17f) + Random.nextFloat() * skill(.3f, .22f, .12f)
                }
            }
            State.GO -> if (time - goAt > 3f) {
                roundWinner = null
                line = "Nobody drew"
                state = State.RESULT
                resultFor = 1.5f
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

    override fun draw(canvas: Canvas) {
        label(canvas, "${score[0]}", w / 4, h * .14f, 48f, color(0), ArcadeTheme.MONO)
        label(canvas, "${score[1]}", w * 3 / 4, h * .14f, 48f, color(1), ArcadeTheme.MONO)
        val r = min(w, h) * .2f
        when (state) {
            State.WAIT -> {
                stroke.color = ArcadeTheme.LINE
                stroke.strokeWidth = dp(3f)
                canvas.drawCircle(w / 2, h / 2, r, stroke)
                label(canvas, if (blind) "Feel for the buzz" else "Wait for Go", w / 2, h / 2, 18f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
            }
            State.GO -> {
                if (blind) {
                    stroke.color = ArcadeTheme.LINE
                    stroke.strokeWidth = dp(3f)
                    canvas.drawCircle(w / 2, h / 2, r, stroke)
                    label(canvas, "Feel for the buzz", w / 2, h / 2, 18f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
                } else {
                    fill.color = ArcadeTheme.GOOD
                    canvas.drawCircle(w / 2, h / 2, r, fill)
                    label(canvas, "GO", w / 2, h / 2, 48f, ArcadeTheme.BACKGROUND)
                }
            }
            State.RESULT -> {
                val winner = roundWinner
                fill.color = if (winner == null) ArcadeTheme.FIELD else color(winner)
                canvas.drawCircle(w / 2, h / 2, r, fill)
                label(canvas, winner?.let { "P${it + 1}" } ?: "–", w / 2, h / 2, 40f, if (winner == null) ArcadeTheme.DIM else ArcadeTheme.BACKGROUND)
                label(canvas, line, w / 2, h / 2 + r + dp(28f), 16f, ArcadeTheme.INK, ArcadeTheme.MEDIUM)
            }
        }
        label(canvas, "First to $target", w / 2, h - dp(18f), 12f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
    }
}

/**
 * BandDroid: Pop Rush. A cursor each, aimed with the forearm like the air mouse. Bubbles come
 * and go; the band ticks when your cursor is over one, and an index pinch pops it (gold: 3
 * points). A middle pinch brings your cursor back to your side. 45 seconds.
 */
class PopRush(host: GameView) : Game(host) {
    private val length = 45f
    private class Bubble(var x: Float, var y: Float, val r: Float, val life: Float, val gold: Boolean) {
        var age = 0f
        var popped = -1f
    }

    private val bubbles = ArrayList<Bubble>()
    private val cx = FloatArray(2)
    private val cy = FloatArray(2)
    private val score = IntArray(2)
    private val over = arrayOfNulls<Bubble>(2)
    private var spawnIn = 0f
    private val computerWait = FloatArray(2)

    override fun begin() {
        bubbles.clear()
        score.fill(0)
        home(0)
        home(1)
        spawnIn = 0f
    }

    private fun home(player: Int) {
        cx[player] = if (player == 0) w * .25f else w * .75f
        cy[player] = h / 2
    }

    override fun size(width: Float, height: Float) {
        val ow = w
        val oh = h
        super.size(width, height)
        if (ow > 0 && oh > 0) for (player in 0..1) {
            cx[player] *= width / ow
            cy[player] *= height / oh
        }
    }

    override fun move(player: Int, dx: Double, dy: Double) {
        cx[player] = (cx[player] + (dx * w / 45.0).toFloat()).coerceIn(0f, w)
        cy[player] = (cy[player] - (dy * h / 28.0).toFloat()).coerceIn(0f, h)
    }

    override fun touch(player: Int, touch: GameView.Touch) {
        // On the screen a tap pops where it lands.
        if (touch.phase == GameView.Touch.DOWN) {
            cx[player] = touch.x
            cy[player] = touch.y
            pop(player)
        }
    }

    override fun press(player: Int, finger: String, down: Boolean) {
        if (!down) return
        when (finger) {
            "index" -> pop(player)
            "middle" -> home(player)
        }
    }

    private fun under(player: Int) = bubbles.filter { it.popped < 0 && hypot(it.x - cx[player], it.y - cy[player]) <= it.r }
        .minByOrNull { hypot(it.x - cx[player], it.y - cy[player]) }

    private fun pop(player: Int) {
        val bubble = under(player) ?: return
        bubble.popped = 0f
        score[player] += if (bubble.gold) 3 else 1
        buzz(player, if (bubble.gold) Arcade.Buzzes.SCORE else Arcade.Buzzes.HIT)
    }

    override fun computer(player: Int, dt: Float) {
        val goal = bubbles.filter { it.popped < 0 }.minByOrNull { hypot(it.x - cx[player], it.y - cy[player]) } ?: return
        val speed = w * skill(.22f, .38f, .55f) * dt
        val dx = goal.x - cx[player]
        val dy = goal.y - cy[player]
        val d = hypot(dx, dy)
        if (d > speed) {
            cx[player] += dx / d * speed
            cy[player] += dy / d * speed
            computerWait[player] = skill(.45f, .25f, .12f)
        } else {
            computerWait[player] -= dt
            if (computerWait[player] <= 0) pop(player)
        }
    }

    override fun step(dt: Float) {
        spawnIn -= dt
        if (spawnIn <= 0 && bubbles.count { it.popped < 0 } < 7) {
            val r = min(w, h) * (.06f + Random.nextFloat() * .05f)
            bubbles += Bubble(r + Random.nextFloat() * (w - 2 * r), r + Random.nextFloat() * (h - 2 * r), r, 3f + Random.nextFloat() * 1.5f, Random.nextFloat() < .1f)
            spawnIn = .45f + Random.nextFloat() * .4f
        }
        val it = bubbles.iterator()
        while (it.hasNext()) {
            val bubble = it.next()
            if (bubble.popped >= 0) {
                bubble.popped += dt
                if (bubble.popped > .3f) it.remove()
            } else {
                bubble.age += dt
                bubble.y -= h * .02f * dt
                if (bubble.age > bubble.life) it.remove()
            }
        }
        // A tick as your cursor comes over a bubble.
        for (player in 0..1) {
            val now = under(player)
            if (now != null && now !== over[player]) buzz(player, Arcade.Buzzes.TICK)
            over[player] = now
        }
        if (time >= length) {
            val winner = when {
                score[0] > score[1] -> 0
                score[1] > score[0] -> 1
                else -> null
            }
            finish(winner, "${score[0]} – ${score[1]}")
        }
    }

    override fun draw(canvas: Canvas) {
        for (bubble in bubbles) {
            val color = if (bubble.gold) Cb.Signal.WARN.fill else ArcadeTheme.INK
            if (bubble.popped >= 0) {
                stroke.color = withAlpha(color, 1 - bubble.popped / .3f)
                stroke.strokeWidth = dp(2f)
                canvas.drawCircle(bubble.x, bubble.y, bubble.r * (1 + bubble.popped * 2), stroke)
                continue
            }
            // Shrinks away in its last second.
            val r = bubble.r * min(1f, (bubble.life - bubble.age).coerceAtLeast(0f) + .2f)
            fill.color = withAlpha(color, if (bubble.gold) .3f else .1f)
            canvas.drawCircle(bubble.x, bubble.y, r, fill)
            stroke.color = withAlpha(color, .7f)
            stroke.strokeWidth = dp(2f)
            canvas.drawCircle(bubble.x, bubble.y, r, stroke)
        }
        for (player in 0..1) {
            stroke.color = color(player)
            stroke.strokeWidth = dp(3f)
            val r = dp(14f)
            canvas.drawCircle(cx[player], cy[player], r, stroke)
            canvas.drawLine(cx[player] - r * 1.6f, cy[player], cx[player] - r * .6f, cy[player], stroke)
            canvas.drawLine(cx[player] + r * .6f, cy[player], cx[player] + r * 1.6f, cy[player], stroke)
            canvas.drawLine(cx[player], cy[player] - r * 1.6f, cx[player], cy[player] - r * .6f, stroke)
            canvas.drawLine(cx[player], cy[player] + r * .6f, cx[player], cy[player] + r * 1.6f, stroke)
        }
        label(canvas, "${score[0]}", dp(36f), dp(30f), 28f, color(0), ArcadeTheme.MONO)
        label(canvas, "${score[1]}", w - dp(36f), dp(30f), 28f, color(1), ArcadeTheme.MONO)
        val left = (length - time).coerceAtLeast(0f)
        label(canvas, "${left.toInt()}", w / 2, dp(26f), 16f, if (left < 10) ArcadeTheme.BAD else ArcadeTheme.DIM, ArcadeTheme.MONO)
    }
}
