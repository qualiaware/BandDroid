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
        val seats = listOf(Arcade.seat(this, 0), Arcade.seat(this, 1))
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
        Arcade.start(view.seats, view)
        view.resume()
    }

    override fun onPause() {
        view.pause()
        Arcade.stop()
        super.onPause()
    }

    companion object {
        const val EXTRA_GAME = "game"

        fun open(context: Context, game: String) =
            context.startActivity(Intent(context, ArcadeGameActivity::class.java).putExtra(EXTRA_GAME, game))
    }
}

/** The games, by id: what the lobby lists and how each is made. */
object Games {
    data class Info(val id: String, val name: String, val line: String)

    val all = listOf(
        Info("paddle", "Paddle Duel", "Tilt to block. Pinch as it hits to smash."),
        Info("hoops", "Hoop Shot", "Hold a pinch, let go on the strong buzz."),
        Info("draw", "Quickdraw", "Wait for the buzz. First pinch wins."),
        Info("pop", "Pop Rush", "Aim with your arm, pinch to pop."),
        Info("beat", "Beat Lanes", "Swipe and pinch on the beat."),
        Info("siege", "Drone Siege", "Turn to aim, pinch to fire. High scores."),
    )

    fun make(id: String, host: GameView): Game = when (id) {
        "hoops" -> HoopShot(host)
        "draw" -> Quickdraw(host)
        "pop" -> PopRush(host)
        "beat" -> BeatLanes(host)
        "siege" -> DroneSiege(host)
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

    fun buzz(player: Int, wire: String) = Arcade.buzz(player, wire)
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
 * The game's surface: the frame loop, the players' forearms each frame, touch players, the
 * countdown and the result. It's also the [Arcade.Input] the bands report to.
 */
class GameView(context: Context, val seats: List<Arcade.Seat>, make: (GameView) -> Game) : View(context), Arcade.Input {
    val density = resources.displayMetrics.density
    /** How well the computer plays: 0 Easy, 1 Normal, 2 Hard. */
    val level = Arcade.level(context)
    /** A touch player's finger: this many pixels count as one degree of forearm. */
    val pxPerDegree = 9f * density
    private val game = make(this)

    private enum class Phase { COUNTDOWN, PLAY, OVER }
    private var phase = Phase.COUNTDOWN
    private var countdown = 0f
    private var lastCount = 0
    private var overAt = 0L
    private var winner: Int? = null
    private var overLine = ""
    private var overTitle: String? = null
    private var running = false
    private var last = 0L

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

    fun resume() {
        if (running) return
        running = true
        last = 0L
        if (phase != Phase.OVER) restart()
        Choreographer.getInstance().postFrameCallback(frame)
    }

    fun pause() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frame)
        if (game is BeatLanes) game.stopMusic()
    }

    private fun restart() {
        game.begin()
        game.time = 0f
        phase = Phase.COUNTDOWN
        countdown = 3f
        lastCount = 4
        winner = null
    }

    private fun tick(dt: Float) {
        // Each band's forearm, every frame, also during the countdown (it settles the paddles).
        for (player in seats.indices) {
            val (dx, dy) = Arcade.pointer(player)
            if ((dx != 0.0 || dy != 0.0) && phase != Phase.OVER) game.move(player, dx, dy)
        }
        when (phase) {
            Phase.COUNTDOWN -> {
                countdown -= dt
                val count = kotlin.math.ceil(countdown).toInt()
                if (count < lastCount) {
                    lastCount = count
                    if (count > 0) game.buzzBoth(Arcade.Buzzes.COUNT) else game.buzzBoth(Arcade.Buzzes.GO)
                }
                if (countdown <= 0f) phase = Phase.PLAY
            }
            Phase.PLAY -> {
                game.time += dt
                for (player in seats.indices) if (game.isComputer(player)) game.computer(player, dt)
                game.step(dt)
            }
            Phase.OVER -> Unit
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
        for (player in seats.indices) {
            when (winner) {
                null -> game.buzz(player, Arcade.Buzzes.SCORE)
                player -> game.buzz(player, Arcade.Buzzes.WIN)
                else -> game.buzz(player, Arcade.Buzzes.LOSE)
            }
        }
        if (game is BeatLanes) game.stopMusic()
    }

    /** After the result's been up a moment, a pinch or a tap plays again. */
    private fun again() {
        if (phase == Phase.OVER && System.currentTimeMillis() - overAt > 1200) restart()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        game.size(w.toFloat(), h.toFloat())
        if (oldw == 0) restart()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(ArcadeTheme.BACKGROUND)
        game.draw(canvas)
        when (phase) {
            Phase.COUNTDOWN -> {
                shade(canvas, .45f)
                val count = kotlin.math.ceil(countdown).toInt().coerceAtLeast(1)
                game.label(canvas, "$count", width / 2f, height / 2f, 96f, ArcadeTheme.INK)
                game.label(canvas, seatLine(), width / 2f, height / 2f + 90 * density, 14f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
            }
            Phase.OVER -> {
                shade(canvas, .7f)
                val title = overTitle ?: winner?.let { "${game.name(it)} wins" } ?: "Draw"
                val color = winner?.let { game.color(it) } ?: ArcadeTheme.INK
                game.label(canvas, title, width / 2f, height / 2f - 24 * density, 44f, color)
                game.label(canvas, overLine, width / 2f, height / 2f + 22 * density, 16f, ArcadeTheme.INK, ArcadeTheme.MEDIUM)
                game.label(canvas, "Pinch or tap to play again", width / 2f, height / 2f + 64 * density, 13f, ArcadeTheme.DIM, ArcadeTheme.MEDIUM)
            }
            Phase.PLAY -> Unit
        }
    }

    private fun seatLine() = seats.mapIndexed { i, seat -> "P${i + 1} " + Arcade.seatName(context, seat) }.joinToString("   ·   ")

    private val shadePaint = Paint()
    private fun shade(canvas: Canvas, alpha: Float) {
        shadePaint.color = game.withAlpha(ArcadeTheme.BACKGROUND, alpha)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), shadePaint)
    }

    // Arcade.Input: the bands.
    override fun press(player: Int, finger: String, down: Boolean) {
        if (phase == Phase.OVER) {
            if (down && finger == "index") again()
            return
        }
        if (phase == Phase.PLAY) game.press(player, finger, down)
    }

    override fun gesture(player: Int, label: String) {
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

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (phase == Phase.OVER) {
            if (event.actionMasked == MotionEvent.ACTION_UP) again()
            return true
        }
        val index = event.actionIndex
        val id = event.getPointerId(index)
        when (event.actionMasked) {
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
                if (phase != Phase.OVER && (dx != 0f || dy != 0f)) game.touch(finger.player, Touch(Touch.MOVE, x, y, dx, dy, finger.downX, finger.downY, finger.downAt, density))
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
