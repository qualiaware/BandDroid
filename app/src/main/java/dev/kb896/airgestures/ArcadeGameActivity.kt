package dev.kb896.airgestures

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import kotlin.math.abs
import kotlin.math.hypot

/**
 * BandDroid: the colours and type of the Arcade, in one place, so a restyle changes them here.
 * Dark, with each player's own colour; the status neons come from [Cb.Signal].
 */
object ArcadeTheme {
    var BACKGROUND = 0xFF0D0E11.toInt()
    var FIELD = 0xFF16171B.toInt()
    var LINE = 0x2EFFFFFF
    var INK = 0xFFEDEDF0.toInt()
    var DIM = 0xFF7C7F85.toInt()
    /** Player 1, player 2. */
    var PLAYERS = intArrayOf(Cb.Signal.INFO.fill, Cb.Signal.WARN.fill)
    var GOOD = Cb.Signal.LIVE.fill
    var BAD = Cb.Signal.STOP.fill
    var BOLD = R.font.geist_bold
    var MEDIUM = R.font.geist_medium
    var MONO = R.font.geist_mono_medium
}

/**
 * BandDroid: one Arcade game, full screen and landscape. It has the bands while it's in front
 * ([Arcade.start] / [Arcade.stop]); folding or unfolding the phone resizes the game and keeps it
 * going.
 */
class ArcadeGameActivity : Activity() {
    private lateinit var view: GameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_GAME) ?: "paddle"
        // Player 2 by the mode picked for this game: nobody (only where the game can be played
        // alone), the computer, or the other player's band or the touch screen.
        val mode = intent.getStringExtra(EXTRA_MODE) ?: Arcade.MODE_COMPUTER
        val second = when (mode) {
            Arcade.MODE_SOLO -> if (Games.info(id).solo) Arcade.Seat.Nobody else Arcade.Seat.Computer
            Arcade.MODE_TWO -> Arcade.partner(this)
            else -> Arcade.Seat.Computer
        }
        val seats = listOf(Arcade.seat(this, 0), second)
        ArcadeSound.prepare(this)
        view = GameView(this, seats) { host -> Games.make(id, host) }
        setContentView(view)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.setBackgroundColor(ArcadeTheme.BACKGROUND)
        window.insetsController?.apply {
            hide(WindowInsets.Type.systemBars())
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onResume() {
        super.onResume()
        val settings = Arcade.Settings(this)
        Arcade.buzzScale = settings.buzz
        ArcadeSound.volume = settings.volume
        Arcade.start(view.seats, view)
        view.resume()
    }

    override fun onPause() {
        view.pause()
        Arcade.stop()
        super.onPause()
    }

    override fun onDestroy() {
        view.close()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_GAME = "game"
        const val EXTRA_MODE = "mode"

        /** Opens [game] in [mode] ([Arcade.MODE_SOLO], [Arcade.MODE_COMPUTER] or [Arcade.MODE_TWO]). */
        fun open(context: Context, game: String, mode: String) =
            context.startActivity(Intent(context, ArcadeGameActivity::class.java).putExtra(EXTRA_GAME, game).putExtra(EXTRA_MODE, mode))
    }
}

/** The games, by id: what the lobby lists and how each is made. */
object Games {
    /** [solo]: playable by one player alone, with nobody as player 2 (else the computer fills in). */
    data class Info(val id: String, val name: String, val line: String, val solo: Boolean = false)

    val all = listOf(
        Info("paddle", "Paddle Duel", "Tilt to block. Pinch as it hits to smash."),
        Info("hoops", "Hoop Shot", "Hold a pinch, let go on the strong buzz.", solo = true),
        Info("draw", "Quickdraw", "Wait for the buzz. First pinch fires."),
        Info("pop", "Pop Rush", "Aim with your arm, pinch to pop.", solo = true),
        Info("beat", "Beat Lanes", "Swipe and pinch on the beat.", solo = true),
        Info("siege", "Drone Siege", "Turn to aim, pinch to fire. High scores.", solo = true),
        Info("lock", "Lockpick", "Push to a pin, lift till it clicks.", solo = true),
        Info("fuse", "Hot Fuse", "Throw the bomb back before it blows."),
    )

    fun info(id: String) = all.firstOrNull { it.id == id } ?: all.first()

    fun make(id: String, host: GameView): Game = when (id) {
        "hoops" -> HoopShot(host)
        "draw" -> Quickdraw(host)
        "pop" -> PopRush(host)
        "beat" -> BeatLanes(host)
        "siege" -> DroneSiege(host)
        "lock" -> Lockpick(host)
        "fuse" -> HotFuse(host)
        else -> PaddleDuel(host)
    }
}

/**
 * A game: its state, a step each frame, drawing, and the players' input. Player 0 is on the
 * left, player 1 on the right. Times are seconds.
 */
abstract class Game(val host: GameView) {
    var w = 0f
        private set
    var h = 0f
        private set
    /** Seconds since the game started (after the countdown). */
    var time = 0f

    open fun size(width: Float, height: Float) {
        w = width
        h = height
    }

    /** A new game (also a rematch). */
    abstract fun begin()
    abstract fun step(dt: Float)
    abstract fun draw(canvas: Canvas)

    /** The forearm moved, degrees (right, up). */
    open fun move(player: Int, dx: Double, dy: Double) {}
    open fun press(player: Int, finger: String, down: Boolean) {}
    open fun gesture(player: Int, label: String) {}
    /** The computer's turn each frame, for a player seated as the computer. */
    open fun computer(player: Int, dt: Float) {}

    /**
     * A touch for a player seated at the touch screen. By default a finger down and up is the
     * index pinch, moving it is the forearm, and a quick flick is a swipe.
     */
    open fun touch(player: Int, touch: GameView.Touch) {
        when (touch.phase) {
            GameView.Touch.DOWN -> press(player, "index", true)
            GameView.Touch.MOVE -> move(player, (touch.dx / host.pxPerDegree).toDouble(), (-touch.dy / host.pxPerDegree).toDouble())
            GameView.Touch.UP -> {
                press(player, "index", false)
                touch.swipe()?.let { gesture(player, it) }
            }
        }
    }

    fun buzz(player: Int, wire: String) {
        if (!host.preview) Arcade.buzz(player, wire)
    }
    /** A sound effect (see [ArcadeSound]); a stream id for a loop, to stop with [ArcadeSound.stop]. */
    fun sound(name: String, volume: Float = 1f, rate: Float = 1f, loop: Boolean = false) =
        if (host.preview) 0 else ArcadeSound.play(name, volume, rate, loop)
    /** The game paused (the menu, the result, the app behind) or went on: stop or restart loops and music. */
    open fun paused(on: Boolean) {}
    fun buzzBoth(wire: String) {
        buzz(0, wire)
        buzz(1, wire)
    }
    /** A value for how well the computer plays, by the Arcade's level. */
    fun skill(easy: Float, normal: Float, hard: Float) = when (host.level) {
        0 -> easy
        2 -> hard
        else -> normal
    }
    fun isComputer(player: Int) = host.seats[player] == Arcade.Seat.Computer
    fun isTouch(player: Int) = host.seats[player] == Arcade.Seat.Touch
    /** One player alone: nobody is player 2. */
    val alone get() = host.seats.getOrNull(1) == Arcade.Seat.Nobody

    /**
     * Draws player [player]'s half of a split screen with [draw]. Alone, player 1's half moves to
     * the middle and player 2's isn't drawn.
     */
    fun half(canvas: Canvas, player: Int, draw: () -> Unit) {
        if (!alone) return draw()
        if (player != 0) return
        canvas.save()
        canvas.translate(w / 4, 0f)
        draw()
        canvas.restore()
    }
    fun color(player: Int) = ArcadeTheme.PLAYERS[player]
    fun name(player: Int) = "Player ${player + 1}"
    fun dp(value: Float) = value * host.density

    /** The game is over: [winner] (null for a draw) and a line under it; [title] in place of who won. */
    fun finish(winner: Int?, line: String, title: String? = null) = host.over(winner, line, title)

    // Drawing helpers.
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    fun font(res: Int) = Cb.font(host.context, res)

    /** Centred text, [size] in dp, its middle at [y]. */
    fun label(canvas: Canvas, value: String, x: Float, y: Float, size: Float, color: Int, res: Int = ArcadeTheme.BOLD, align: Paint.Align = Paint.Align.CENTER) {
        text.typeface = font(res)
        text.textSize = dp(size)
        text.color = color
        text.textAlign = align
        canvas.drawText(value, x, y - (text.descent() + text.ascent()) / 2, text)
    }

    fun withAlpha(color: Int, alpha: Float) = (color and 0x00FFFFFF) or ((alpha.coerceIn(0f, 1f) * 255).toInt() shl 24)
}

/**
 * The game's surface: the frame loop, the players' forearms each frame (or their swipes, by the
 * Arcade's settings), touch players, the countdown, the pause menu and the result. It's also the
 * [Arcade.Input] the bands report to.
 *
 * With [preview] it plays itself in a lobby tile: both players the computer, drawn small, no
 * countdown, no input, no buzzes or sound, a new game when one ends.
 */
class GameView(context: Context, val seats: List<Arcade.Seat>, val preview: Boolean = false, make: (GameView) -> Game) : View(context), Arcade.Input {
    val density = resources.displayMetrics.density
    /** How well the computer plays: 0 Easy, 1 Normal, 2 Hard. */
    val level = if (preview) 1 else Arcade.level(context)
    /** A touch player's finger: this many pixels count as one degree of forearm. */
    val pxPerDegree = 9f * density
    private val settings = Arcade.Settings(context)
    private val game = make(this)
    /** A preview draws the game smaller, as if on a landscape phone 760 dp wide, so it fits a tile. */
    private var scale = 1f

    private enum class Phase { COUNTDOWN, PLAY, PAUSED, OVER }
    private var phase = Phase.COUNTDOWN
    /** What a pause returns to. */
    private var before = Phase.PLAY
    private var started = false
    private var countdown = 0f
    private var lastCount = 0
    private var overAt = 0L
    private var winner: Int? = null
    private var overLine = ""
    private var overTitle: String? = null
    private var running = false
    private var last = 0L

    // Movement by thumb swipes: how far each player still has to glide, degrees (right, up).
    private val glideX = DoubleArray(2)
    private val glideY = DoubleArray(2)

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(now: Long) {
            if (!running) return
            val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceIn(0f, .05f)
            last = now
            tick(dt)
            invalidate()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    /** In front: a game in progress waits paused (the pause menu), else it starts. */
    fun resume() {
        if (running) return
        running = true
        last = 0L
        if (!started && width > 0) restart()
        Choreographer.getInstance().postFrameCallback(frame)
    }

    /** Behind something: the frame loop stops and the game pauses. */
    fun pause() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frame)
        if (phase == Phase.PLAY || phase == Phase.COUNTDOWN) togglePause(true) else game.paused(true)
    }

    /** Leaving for good: the game's sounds stop. */
    fun close() {
        game.paused(true)
        (game as? BeatLanes)?.stopMusic()
    }

    private fun restart() {
        started = true
        game.paused(true)
        game.begin()
        game.time = 0f
        glideX.fill(0.0)
        glideY.fill(0.0)
        winner = null
        if (preview) {
            phase = Phase.PLAY
            return
        }
        phase = Phase.COUNTDOWN
        countdown = 3f
        lastCount = 4
    }

    private fun togglePause(on: Boolean) {
        if (preview) return
        if (on && (phase == Phase.PLAY || phase == Phase.COUNTDOWN)) {
            before = phase
            phase = Phase.PAUSED
            game.paused(true)
            game.sound("click")
        } else if (!on && phase == Phase.PAUSED) {
            phase = before
            last = 0L
            game.paused(false)
            game.sound("blip")
        }
        invalidate()
    }

    private fun exit() {
        game.paused(true)
        (context as? Activity)?.finish()
    }

    /** Players move with thumb swipes (Arcade settings), not the forearm. */
    val swipes get() = settings.move == "swipes"
    private val armGain get() = settings.armSpeed.toDouble()
    private val upSign get() = if (settings.up == "forward") -1.0 else 1.0

    private fun tick(dt: Float) {
        if (phase == Phase.PAUSED) return
        // Each band's forearm, every frame, also during the countdown (it settles the paddles).
        // With swipes, the forearm is ignored and each swipe glides the player a step instead.
        for (player in seats.indices) {
            if (preview || seats[player] !is Arcade.Seat.Band) continue
            val (dx, dy) = Arcade.pointer(player)
            if (phase == Phase.OVER) continue
            if (swipes) {
                val k = (dt * 9f).coerceAtMost(1f).toDouble()
                val mx = glideX[player] * k
                val my = glideY[player] * k
                glideX[player] -= mx
                glideY[player] -= my
                if (abs(mx) > 1e-3 || abs(my) > 1e-3) game.move(player, mx, my)
            } else if (dx != 0.0 || dy != 0.0) {
                game.move(player, dx * armGain, dy * armGain * upSign)
            }
        }
        when (phase) {
            Phase.COUNTDOWN -> {
                countdown -= dt
                val count = kotlin.math.ceil(countdown).toInt()
                if (count < lastCount) {
                    lastCount = count
                    if (count > 0) {
                        game.buzzBoth(Arcade.Buzzes.COUNT)
                        game.sound("blip")
                    } else {
                        game.buzzBoth(Arcade.Buzzes.GO)
                        game.sound("blip", rate = 1.5f)
                    }
                }
                if (countdown <= 0f) {
                    phase = Phase.PLAY
                    game.paused(false)
                }
            }
            Phase.PLAY -> {
                game.time += dt
                for (player in seats.indices) if (game.isComputer(player)) game.computer(player, dt)
                game.step(dt)
            }
            Phase.OVER -> if (preview && System.currentTimeMillis() - overAt > 1800) restart()
            Phase.PAUSED -> Unit
        }
    }

    /** From the game: it's over. */
    fun over(winner: Int?, line: String, title: String? = null) {
        if (phase == Phase.OVER) return
        phase = Phase.OVER
        this.winner = winner
        overLine = line
        overTitle = title
        overAt = System.currentTimeMillis()
        game.paused(true)
        for (player in seats.indices) {
            when (winner) {
                null -> game.buzz(player, Arcade.Buzzes.SCORE)
                player -> game.buzz(player, Arcade.Buzzes.WIN)
                else -> game.buzz(player, Arcade.Buzzes.LOSE)
            }
        }
        // A win for someone at a band or the screen sounds like one; losing to the computer doesn't.
        val human = seats.indices.filter { !game.isComputer(it) }
        game.sound(if (winner == null || winner in human || human.size == 2 || title != null) "jingle" else "lose")
    }

    /** After the result's been up a moment, a pinch or a tap plays again. */
    private fun again() {
        if (phase == Phase.OVER && System.currentTimeMillis() - overAt > 1200) restart()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (preview) scale = (w / (760f * density)).coerceAtLeast(.2f)
        game.size(w / scale, h / scale)
        if (!started && running) restart()
    }

    // The pause button, top centre, and the pause menu's buttons.
    private val pauseX get() = width / 2f
    private val pauseY get() = 26 * density
    private val pauseR = 17 * density
    private val buttons = listOf("Resume", "Restart", "Exit")
    private val buttonRects = List(3) { RectF() }

    private fun layoutButtons() {
        val bw = 132 * density
        val bh = 52 * density
        val gap = 14 * density
        val left = width / 2f - (bw * 3 + gap * 2) / 2
        val top = height / 2f + 4 * density
        buttonRects.forEachIndexed { i, r -> r.set(left + i * (bw + gap), top, left + i * (bw + gap) + bw, top + bh) }
    }

    private val buttonPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(ArcadeTheme.BACKGROUND)
        if (preview) {
            canvas.save()
            canvas.scale(scale, scale)
            game.draw(canvas)
            canvas.restore()
            return
        }
        game.draw(canvas)
        when (phase) {
            Phase.COUNTDOWN -> {
                shade(canvas, .45f)
                val count = kotlin.math.ceil(countdown).toInt().coerceAtLeast(1)
                game.label(canvas, "$count", width / 2f, height / 2f, 96f, ArcadeTheme.INK)
                game.label(canvas, seatLine(), width / 2f, height / 2f + 90 * density, 14f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
                drawPauseButton(canvas)
            }
            Phase.PLAY -> drawPauseButton(canvas)
            Phase.PAUSED -> {
                shade(canvas, .78f)
                game.label(canvas, "Paused", width / 2f, height / 2f - 46 * density, 40f, ArcadeTheme.INK)
                layoutButtons()
                buttonRects.forEachIndexed { i, r ->
                    buttonPaint.style = Paint.Style.FILL
                    buttonPaint.color = if (i == 0) ArcadeTheme.PLAYERS[0] else ArcadeTheme.FIELD
                    canvas.drawRoundRect(r, r.height() / 2, r.height() / 2, buttonPaint)
                    if (i != 0) {
                        buttonPaint.style = Paint.Style.STROKE
                        buttonPaint.strokeWidth = 1.5f * density
                        buttonPaint.color = ArcadeTheme.LINE
                        canvas.drawRoundRect(r, r.height() / 2, r.height() / 2, buttonPaint)
                    }
                    game.label(canvas, buttons[i], r.centerX(), r.centerY(), 17f, if (i == 0) ArcadeTheme.BACKGROUND else ArcadeTheme.INK)
                }
                if (seats.any { it is Arcade.Seat.Band }) {
                    game.label(canvas, "Band: pinch to resume, middle pinch to exit", width / 2f, buttonRects[0].bottom + 30 * density, 13f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
                }
            }
            Phase.OVER -> {
                shade(canvas, .7f)
                val title = overTitle ?: winner?.let { "${game.name(it)} wins" } ?: "Draw"
                val color = winner?.let { game.color(it) } ?: ArcadeTheme.INK
                game.label(canvas, title, width / 2f, height / 2f - 24 * density, 44f, color)
                game.label(canvas, overLine, width / 2f, height / 2f + 22 * density, 16f, ArcadeTheme.INK, ArcadeTheme.MEDIUM)
                game.label(canvas, "Pinch or tap to play again", width / 2f, height / 2f + 64 * density, 13f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
                drawPauseButton(canvas, exit = true)
            }
        }
    }

    /** Two bars in a ring (an X once the game is over: it leaves). */
    private fun drawPauseButton(canvas: Canvas, exit: Boolean = false) {
        buttonPaint.style = Paint.Style.FILL
        buttonPaint.color = game.withAlpha(ArcadeTheme.FIELD, .85f)
        canvas.drawCircle(pauseX, pauseY, pauseR, buttonPaint)
        buttonPaint.style = Paint.Style.STROKE
        buttonPaint.strokeWidth = 1.5f * density
        buttonPaint.color = ArcadeTheme.LINE
        canvas.drawCircle(pauseX, pauseY, pauseR, buttonPaint)
        buttonPaint.color = ArcadeTheme.INK
        buttonPaint.strokeWidth = 2.6f * density
        buttonPaint.strokeCap = Paint.Cap.ROUND
        val a = 5.5f * density
        if (exit) {
            canvas.drawLine(pauseX - a, pauseY - a, pauseX + a, pauseY + a, buttonPaint)
            canvas.drawLine(pauseX - a, pauseY + a, pauseX + a, pauseY - a, buttonPaint)
        } else {
            canvas.drawLine(pauseX - 3.5f * density, pauseY - a, pauseX - 3.5f * density, pauseY + a, buttonPaint)
            canvas.drawLine(pauseX + 3.5f * density, pauseY - a, pauseX + 3.5f * density, pauseY + a, buttonPaint)
        }
    }

    private fun seatLine() = seats.mapIndexed { i, seat -> "P${i + 1} " + Arcade.seatName(context, seat) }
        .filterIndexed { i, _ -> seats[i] != Arcade.Seat.Nobody }.joinToString("   ·   ")

    private val shadePaint = Paint()
    private fun shade(canvas: Canvas, alpha: Float) {
        shadePaint.color = game.withAlpha(ArcadeTheme.BACKGROUND, alpha)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), shadePaint)
    }

    // Arcade.Input: the bands.
    override fun press(player: Int, finger: String, down: Boolean) {
        when (phase) {
            Phase.OVER -> if (down && finger == "index") again() else if (down && finger == "middle") exit()
            Phase.PAUSED -> if (down) { if (finger == "middle") exit() else togglePause(false) }
            Phase.PLAY -> game.press(player, finger, down)
            Phase.COUNTDOWN -> Unit
        }
    }

    override fun gesture(player: Int, label: String) {
        // A thumb double tap pauses, from anywhere in the game.
        if (label == "thumb double tap") {
            if (phase == Phase.PAUSED) togglePause(false) else togglePause(true)
            return
        }
        if (phase != Phase.PLAY && phase != Phase.COUNTDOWN) return
        if (swipes && label.startsWith("swipe ")) {
            val step = 5.0 * settings.swipeStep
            when (label) {
                "swipe left" -> glideX[player] -= step
                "swipe right" -> glideX[player] += step
                "swipe up" -> glideY[player] += step
                "swipe down" -> glideY[player] -= step
            }
        }
        if (phase == Phase.PLAY) game.gesture(player, label)
    }

    /** A finger on the screen, for a player seated at the touch screen. */
    class Touch(val phase: Int, val x: Float, val y: Float, val dx: Float, val dy: Float, val downX: Float, val downY: Float, val downAt: Long, val density: Float) {
        /** A quick flick's swipe label, else null. */
        fun swipe(): String? {
            val mx = x - downX
            val my = y - downY
            if (hypot(mx, my) < 48 * density || System.currentTimeMillis() - downAt > 450) return null
            return if (abs(mx) > abs(my)) (if (mx > 0) "swipe right" else "swipe left") else (if (my > 0) "swipe down" else "swipe up")
        }

        companion object {
            const val DOWN = 0
            const val MOVE = 1
            const val UP = 2
        }
    }

    private class Finger(val player: Int, val downX: Float, val downY: Float, val downAt: Long, var x: Float, var y: Float)
    private val fingers = HashMap<Int, Finger>()

    /** Which touch player a finger at [x] is: with two at the screen, each has a half. */
    private fun touchPlayer(x: Float): Int? {
        val touch = seats.indices.filter { seats[it] == Arcade.Seat.Touch }
        return when (touch.size) {
            0 -> null
            1 -> touch[0]
            else -> if (x < width / 2f) 0 else 1
        }
    }

    /** The pause button was pressed and that finger is still down: its lift doesn't resume. */
    private var pausePressed = false

    private fun onPauseButton(x: Float, y: Float) = hypot(x - pauseX, y - pauseY) < pauseR + 14 * density

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (preview) return false
        val index = event.actionIndex
        val id = event.getPointerId(index)
        val action = event.actionMasked
        when (phase) {
            Phase.PAUSED -> {
                if (action == MotionEvent.ACTION_DOWN) pausePressed = false
                if (action == MotionEvent.ACTION_UP && pausePressed) {
                    pausePressed = false
                } else if (action == MotionEvent.ACTION_UP) {
                    val x = event.x
                    val y = event.y
                    layoutButtons()
                    when (buttonRects.indexOfFirst { it.contains(x, y) }) {
                        0 -> togglePause(false)
                        1 -> { game.paused(true); restart() }
                        2 -> exit()
                        else -> if (onPauseButton(x, y)) togglePause(false)
                    }
                }
                fingers.clear()
                return true
            }
            Phase.OVER -> {
                if (action == MotionEvent.ACTION_UP) {
                    if (onPauseButton(event.x, event.y)) exit() else again()
                }
                fingers.clear()
                return true
            }
            else -> Unit
        }
        if ((action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) && onPauseButton(event.getX(index), event.getY(index))) {
            togglePause(true)
            pausePressed = true
            fingers.clear()
            return true
        }
        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val x = event.getX(index)
                val y = event.getY(index)
                val player = touchPlayer(x) ?: return true
                val finger = Finger(player, x, y, System.currentTimeMillis(), x, y)
                fingers[id] = finger
                if (phase == Phase.PLAY) game.touch(player, Touch(Touch.DOWN, x, y, 0f, 0f, x, y, finger.downAt, density))
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until event.pointerCount) {
                val finger = fingers[event.getPointerId(i)] ?: continue
                val x = event.getX(i)
                val y = event.getY(i)
                val dx = x - finger.x
                val dy = y - finger.y
                finger.x = x
                finger.y = y
                if (dx != 0f || dy != 0f) game.touch(finger.player, Touch(Touch.MOVE, x, y, dx, dy, finger.downX, finger.downY, finger.downAt, density))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                val finger = fingers.remove(id) ?: return true
                if (phase == Phase.PLAY) game.touch(finger.player, Touch(Touch.UP, event.getX(index), event.getY(index), 0f, 0f, finger.downX, finger.downY, finger.downAt, density))
            }
        }
        return true
    }

    /** A rounded rectangle helper for the games. */
    val rect = RectF()
}
