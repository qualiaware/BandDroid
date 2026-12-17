package dev.kb896.airgestures

import android.content.Context
import android.graphics.Canvas
import org.json.JSONArray
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * BandDroid: Drone Siege, for a high score. Rows of drones march side to side and step down;
 * your cannon slides along the ground as you turn your forearm left and right, and an index
 * pinch fires. The band warns you: soft ticks when a bomb is falling toward you (faster as it
 * nears), a tick when your shot lands, a long buzz when you're hit. Waves get faster. Two
 * players share the waves, each with their own cannon, lives and score; a player seated as the
 * computer sits out. The best scores are kept.
 */
class DroneSiege(host: GameView) : Game(host) {
    private val cols = 9
    private val rows = 5

    private class Drone(val row: Int, val col: Int) {
        var alive = true
    }

    private class Shot(var x: Float, var y: Float, val player: Int)
    private class Bomb(var x: Float, var y: Float)

    private val drones = ArrayList<Drone>()
    private val shots = ArrayList<Shot>()
    private val bombs = ArrayList<Bomb>()
    /** The shield blocks: their cell centres and whether each is still there. */
    private val shield = ArrayList<FloatArray>()
    private val cannon = FloatArray(2)
    private val score = IntArray(2)
    private val lives = IntArray(2)
    private val cooldown = FloatArray(2)
    private val hitFlash = FloatArray(2)
    private val warnIn = FloatArray(2)
    private var wave = 1
    /** The formation's offset from its start, and which way it's going. */
    private var offsetX = 0f
    private var offsetY = 0f
    private var direction = 1
    private var marchIn = 0f
    private var frame = false
    private var bombIn = 1f
    private var scoutX = -1f
    private var scoutIn = 12f
    private var waveBanner = 0f
    private var best = 0

    /** Who's playing: not a player seated as the computer. */
    private fun playing(player: Int) = (!isComputer(player) && !(alone && player == 1)) || (host.preview && player == 0)

    private val cell get() = min(w * .7f / cols, h * .5f / rows)
    private val ground get() = h - dp(56f)
    private val cannonY get() = ground - dp(18f)

    override fun begin() {
        score.fill(0)
        for (player in 0..1) {
            lives[player] = if (playing(player)) 3 else 0
            cannon[player] = if (playing(0) && playing(1)) w * (if (player == 0) .3f else .7f) else w / 2
        }
        wave = 1
        best = scores(host.context).firstOrNull() ?: 0
        newWave()
        buildShield()
    }

    private fun newWave() {
        drones.clear()
        for (r in 0 until rows) for (c in 0 until cols) drones += Drone(r, c)
        shots.clear()
        bombs.clear()
        offsetX = 0f
        offsetY = min(wave - 1, 4) * cell * .35f
        direction = 1
        marchIn = 0f
        bombIn = 1.5f
        waveBanner = 1.6f
    }

    private fun buildShield() {
        shield.clear()
        val block = cell * .22f
        for (i in 0 until 4) {
            val cx = w * (i + 1) / 5f
            for (r in 0 until 3) for (c in 0 until 6) {
                shield += floatArrayOf(cx + (c - 2.5f) * block, ground - dp(80f) - r * block, 1f)
            }
        }
    }

    override fun size(width: Float, height: Float) {
        val ow = w
        val oh = h
        super.size(width, height)
        // A fold or unfold: everything keeps its place, proportionally.
        if (ow <= 0 || oh <= 0) return
        val sx = width / ow
        val sy = height / oh
        for (player in 0..1) cannon[player] *= sx
        for (block in shield) { block[0] *= sx; block[1] *= sy }
        for (shot in shots) { shot.x *= sx; shot.y *= sy }
        for (bomb in bombs) { bomb.x *= sx; bomb.y *= sy }
        offsetX *= sx
        offsetY *= sy
        if (scoutX >= 0) scoutX *= sx
    }

    private fun left() = (w - cols * cell) / 2 + offsetX
    private fun top() = h * .12f + offsetY
    private fun droneX(d: Drone) = left() + (d.col + .5f) * cell
    private fun droneY(d: Drone) = top() + (d.row + .5f) * cell * .85f

    override fun move(player: Int, dx: Double, dy: Double) {
        if (lives[player] <= 0) return
        // About 40 degrees of turn crosses the screen.
        cannon[player] = (cannon[player] + (dx * w / 40.0).toFloat()).coerceIn(dp(24f), w - dp(24f))
    }

    override fun touch(player: Int, touch: GameView.Touch) {
        when (touch.phase) {
            GameView.Touch.DOWN -> fire(player)
            GameView.Touch.MOVE -> if (lives[player] > 0) cannon[player] = (cannon[player] + touch.dx).coerceIn(dp(24f), w - dp(24f))
            GameView.Touch.UP -> Unit
        }
    }

    override fun press(player: Int, finger: String, down: Boolean) {
        if (down && finger == "index") fire(player)
    }

    private fun fire(player: Int) {
        if (lives[player] <= 0 || cooldown[player] > 0 || shots.count { it.player == player } >= 2) return
        shots += Shot(cannon[player], cannonY - dp(14f), player)
        cooldown[player] = .32f
        buzz(player, Arcade.Buzzes.SOFT)
        sound("laser", .45f)
    }

    /** The lobby's preview plays itself: under the lowest drone it can reach, out of a bomb's way. */
    override fun computer(player: Int, dt: Float) {
        if (lives[player] <= 0) return
        val danger = bombs.firstOrNull { abs(it.x - cannon[player]) < dp(30f) && it.y > h * .5f }
        val goal = if (danger != null) cannon[player] + (if (danger.x > cannon[player]) -dp(60f) else dp(60f))
        else drones.filter { it.alive }.minByOrNull { abs(droneX(it) - cannon[player]) - it.row * cell * .5f }?.let { droneX(it) } ?: w / 2
        val speed = w * .5f * dt
        cannon[player] = (cannon[player] + (goal - cannon[player]).coerceIn(-speed, speed)).coerceIn(dp(24f), w - dp(24f))
        if (abs(goal - cannon[player]) < cell * .3f) fire(player)
    }

    override fun step(dt: Float) {
        waveBanner = max(0f, waveBanner - dt)
        for (player in 0..1) {
            cooldown[player] = max(0f, cooldown[player] - dt)
            hitFlash[player] = max(0f, hitFlash[player] - dt)
        }
        march(dt)
        dropBombs(dt)
        moveShots(dt)
        moveBombs(dt)
        scout(dt)
        warn(dt)
        if (drones.none { it.alive }) {
            wave++
            buzzBoth(Arcade.Buzzes.SCORE)
            sound("jingle", .6f)
            newWave()
        }
        if ((0..1).none { lives[it] > 0 }) end()
    }

    /** The formation steps: faster with fewer drones and later waves. */
    private fun march(dt: Float) {
        val left = drones.count { it.alive }
        val interval = (.05f + .55f * left / (rows * cols)) / (1 + (wave - 1) * .15f)
        marchIn -= dt
        if (marchIn > 0) return
        marchIn = interval
        frame = !frame
        val alive = drones.filter { it.alive }
        if (alive.isEmpty()) return
        val minX = alive.minOf { droneX(it) } - cell * .4f
        val maxX = alive.maxOf { droneX(it) } + cell * .4f
        val step = cell * .18f
        if ((direction > 0 && maxX + step > w) || (direction < 0 && minX - step < 0)) {
            direction = -direction
            offsetY += cell * .3f
        } else offsetX += step * direction
        // Drones that reach the shields wear them away; reaching the ground ends it.
        val lowest = alive.maxOf { droneY(it) } + cell * .35f
        for (block in shield) if (block[2] > 0 && block[1] < lowest && alive.any { abs(droneX(it) - block[0]) < cell * .45f && abs(droneY(it) - block[1]) < cell * .45f }) block[2] = 0f
        if (lowest >= cannonY - dp(6f)) {
            for (player in 0..1) if (lives[player] > 0) {
                lives[player] = 0
                buzz(player, Arcade.Buzzes.LOSE)
            }
        }
    }

    private fun dropBombs(dt: Float) {
        bombIn -= dt
        if (bombIn > 0) return
        bombIn = (1.1f - min(wave, 8) * .08f) * (.6f + Random.nextFloat() * .8f)
        // From the lowest drone of a column, more often one above a cannon.
        val bottoms = drones.filter { it.alive }.groupBy { it.col }.values.map { col -> col.maxBy { it.row } }
        if (bottoms.isEmpty()) return
        val targets = (0..1).filter { lives[it] > 0 }.map { cannon[it] }
        val aimed = bottoms.filter { d -> targets.any { abs(droneX(d) - it) < cell * 1.5f } }
        val from = if (aimed.isNotEmpty() && Random.nextFloat() < .55f) aimed.random() else bottoms.random()
        bombs += Bomb(droneX(from), droneY(from) + cell * .3f)
    }

    private fun moveShots(dt: Float) {
        val speed = h * 1.1f
        val it = shots.iterator()
        while (it.hasNext()) {
            val shot = it.next()
            shot.y -= speed * dt
            if (shot.y < 0) { it.remove(); continue }
            if (hitShield(shot.x, shot.y)) { it.remove(); continue }
            val hit = drones.firstOrNull { d -> d.alive && abs(droneX(d) - shot.x) < cell * .38f && abs(droneY(d) - shot.y) < cell * .3f }
            if (hit != null) {
                hit.alive = false
                score[shot.player] += when (hit.row) { 0 -> 30; 1, 2 -> 20; else -> 10 } * wave
                buzz(shot.player, Arcade.Buzzes.TICK)
                sound("pop", .6f, .8f + hit.row * .1f)
                it.remove()
                continue
            }
            if (scoutX >= 0 && abs(shot.x - scoutX) < cell * .6f && abs(shot.y - h * .07f) < cell * .3f) {
                score[shot.player] += listOf(50, 100, 150, 300).random()
                buzz(shot.player, Arcade.Buzzes.SCORE)
                sound("jingle", .5f, 1.5f)
                scoutX = -1f
                it.remove()
            }
        }
    }

    private fun moveBombs(dt: Float) {
        val speed = h * (.32f + min(wave, 8) * .03f)
        val it = bombs.iterator()
        while (it.hasNext()) {
            val bomb = it.next()
            bomb.y += speed * dt
            if (bomb.y > ground) { it.remove(); continue }
            if (hitShield(bomb.x, bomb.y)) { it.remove(); continue }
            for (player in 0..1) {
                if (lives[player] > 0 && hitFlash[player] <= 0 && abs(bomb.x - cannon[player]) < dp(20f) && abs(bomb.y - cannonY) < dp(12f)) {
                    lives[player]--
                    hitFlash[player] = 1.2f
                    buzz(player, if (lives[player] > 0) Arcade.Buzzes.MISS else Arcade.Buzzes.LOSE)
                    sound("boom", .7f, 1.3f)
                    it.remove()
                    break
                }
            }
        }
    }

    private fun hitShield(x: Float, y: Float): Boolean {
        val half = cell * .11f
        val block = shield.firstOrNull { it[2] > 0 && abs(it[0] - x) <= half && abs(it[1] - y) <= half } ?: return false
        block[2] = 0f
        return true
    }

    /** Now and then a scout crosses the top, for a bonus. */
    private fun scout(dt: Float) {
        if (scoutX >= 0) {
            scoutX += w * .18f * dt
            if (scoutX > w + cell) scoutX = -1f
            return
        }
        scoutIn -= dt
        if (scoutIn <= 0) {
            scoutX = 0f
            scoutIn = 14f + Random.nextFloat() * 10f
        }
    }

    /** The band's warning: a bomb falling toward your cannon ticks, faster as it nears. */
    private fun warn(dt: Float) {
        for (player in 0..1) {
            if (lives[player] <= 0) continue
            warnIn[player] -= dt
            val near = bombs.filter { abs(it.x - cannon[player]) < dp(36f) && it.y < cannonY }.maxByOrNull { it.y } ?: continue
            val gap = (cannonY - near.y) / (cannonY - h * .12f)
            if (gap < .6f && warnIn[player] <= 0) {
                buzz(player, Arcade.Buzzes.SOFT)
                warnIn[player] = .12f + gap * .5f
            }
        }
    }

    private fun end() {
        val total = (0..1).filter { playing(it) }.map { score[it] }
        val top = total.maxOrNull() ?: 0
        val record = top > best
        if (!host.preview) for (s in total) keep(host.context, s)
        val line = if (record) "New high score: $top" else "Best: ${max(best, top)}"
        if (playing(0) && playing(1)) {
            val winner = when {
                score[0] > score[1] -> 0
                score[1] > score[0] -> 1
                else -> null
            }
            finish(winner, "${score[0]} – ${score[1]} · $line")
        } else {
            finish(null, line, title = "Wave $wave · ${top}")
        }
    }

    override fun draw(canvas: Canvas) {
        // The ground.
        stroke.color = ArcadeTheme.LINE
        stroke.strokeWidth = dp(2f)
        canvas.drawLine(0f, ground, w, ground, stroke)
        // The shields.
        fill.color = withAlpha(ArcadeTheme.GOOD, .55f)
        val half = cell * .11f
        for (block in shield) if (block[2] > 0) canvas.drawRect(block[0] - half, block[1] - half, block[0] + half, block[1] + half, fill)
        // The drones: three kinds by row, two frames as they march.
        for (d in drones) if (d.alive) drawDrone(canvas, d)
        if (scoutX >= 0) {
            fill.color = ArcadeTheme.BAD
            host.rect.set(scoutX - cell * .45f, h * .07f - cell * .12f, scoutX + cell * .45f, h * .07f + cell * .12f)
            canvas.drawRoundRect(host.rect, cell * .12f, cell * .12f, fill)
        }
        // Shots and bombs.
        for (shot in shots) {
            fill.color = color(shot.player)
            canvas.drawRect(shot.x - dp(2f), shot.y - dp(9f), shot.x + dp(2f), shot.y + dp(9f), fill)
        }
        fill.color = ArcadeTheme.INK
        for (bomb in bombs) {
            canvas.drawCircle(bomb.x, bomb.y, dp(4f), fill)
        }
        // The cannons.
        for (player in 0..1) if (lives[player] > 0) {
            val blink = hitFlash[player] > 0 && ((hitFlash[player] * 10).toInt() % 2 == 0)
            if (blink) continue
            fill.color = color(player)
            val x = cannon[player]
            host.rect.set(x - dp(20f), cannonY - dp(6f), x + dp(20f), cannonY + dp(10f))
            canvas.drawRoundRect(host.rect, dp(4f), dp(4f), fill)
            host.rect.set(x - dp(4f), cannonY - dp(16f), x + dp(4f), cannonY)
            canvas.drawRoundRect(host.rect, dp(2f), dp(2f), fill)
        }
        // Scores, lives, wave, best.
        for (player in 0..1) if (playing(player)) {
            val x = if (player == 0) dp(24f) else w - dp(24f)
            val align = if (player == 0) android.graphics.Paint.Align.LEFT else android.graphics.Paint.Align.RIGHT
            label(canvas, "${score[player]}", x, dp(26f), 24f, color(player), ArcadeTheme.MONO, align)
            label(canvas, "♥".repeat(max(0, lives[player])), x, ground + dp(28f), 16f, color(player), ArcadeTheme.MEDIUM, align)
        }
        label(canvas, "Wave $wave · Best ${max(best, score.maxOrNull() ?: 0)}", w / 2, dp(62f), 13f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
        if (waveBanner > 0) label(canvas, "Wave $wave", w / 2, h * .55f, 36f, withAlpha(ArcadeTheme.INK, min(1f, waveBanner)))
    }

    private fun drawDrone(canvas: Canvas, d: Drone) {
        val x = droneX(d)
        val y = droneY(d)
        val s = cell * .3f
        fill.color = when (d.row) {
            0 -> ArcadeTheme.BAD
            1, 2 -> Cb.Signal.INFO.fill
            else -> ArcadeTheme.GOOD
        }
        val legs = if (frame) s * .35f else s * .7f
        when (d.row) {
            0 -> {
                // A small diamond with antennae.
                canvas.save()
                canvas.rotate(45f, x, y)
                canvas.drawRect(x - s * .55f, y - s * .55f, x + s * .55f, y + s * .55f, fill)
                canvas.restore()
                canvas.drawRect(x - legs, y + s * .7f, x - legs + s * .2f, y + s, fill)
                canvas.drawRect(x + legs - s * .2f, y + s * .7f, x + legs, y + s, fill)
            }
            1, 2 -> {
                // A wide body with two eyes and swinging arms.
                host.rect.set(x - s, y - s * .55f, x + s, y + s * .45f)
                canvas.drawRoundRect(host.rect, s * .3f, s * .3f, fill)
                canvas.drawRect(x - s - s * .25f, y - (if (frame) s * .6f else 0f), x - s, y + s * .4f, fill)
                canvas.drawRect(x + s, y - (if (frame) s * .6f else 0f), x + s + s * .25f, y + s * .4f, fill)
            }
            else -> {
                // A dome on short legs.
                canvas.drawCircle(x, y, s * .8f, fill)
                canvas.drawRect(x - legs, y + s * .5f, x - legs + s * .25f, y + s * 1.05f, fill)
                canvas.drawRect(x + legs - s * .25f, y + s * .5f, x + legs, y + s * 1.05f, fill)
            }
        }
        fill.color = ArcadeTheme.BACKGROUND
        canvas.drawCircle(x - s * .35f, y - s * .1f, s * .14f, fill)
        canvas.drawCircle(x + s * .35f, y - s * .1f, s * .14f, fill)
    }

    companion object {
        private const val KEY = "banddroid.arcade.high.siege"

        /** The best scores, highest first (five kept). */
        fun scores(context: Context): List<Int> {
            val json = context.getSharedPreferences("air-gestures", Context.MODE_PRIVATE).getString(KEY, null) ?: return emptyList()
            return runCatching { JSONArray(json).let { a -> (0 until a.length()).map { a.getInt(it) } } }.getOrDefault(emptyList())
        }

        fun keep(context: Context, score: Int) {
            if (score <= 0) return
            val list = (scores(context) + score).sortedDescending().take(5)
            context.getSharedPreferences("air-gestures", Context.MODE_PRIVATE).edit().putString(KEY, JSONArray(list).toString()).apply()
        }
    }
}
