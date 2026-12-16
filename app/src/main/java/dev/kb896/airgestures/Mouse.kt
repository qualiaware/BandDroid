package dev.kb896.airgestures

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * BandDroid: the air mouse. A gesture turns it on (the "Mouse on or off" action): a cursor
 * appears over every app and the forearm moves it, like Band Lab on the Aura. While it's on,
 * the Mouse mode layer ([MouseLayer], Gestures › Mouse mode) decides what each gesture does:
 * clicks and scrolls at the cursor ([act]), other actions, or as usual.
 *
 * The cursor is drawn by the screen gestures accessibility service (an overlay that never takes
 * touches), which also makes the clicks.
 */
object Mouse {
    @Volatile
    var on = false
        private set

    private val main = Handler(Looper.getMainLooper())
    private var cursor: CursorView? = null
    private var x = 0f
    private var y = 0f
    /** Pixels the cursor moves per degree the forearm turns (Settings › Mouse › Speed). */
    private var perDegree = 0f
    /** Up and down count this much more than left and right: arms move less easily up and down (Band Lab). */
    private const val VERTICAL = 1.2f
    /** Arm scroll: pixels the content moves per degree, at Normal speed. */
    private const val SCROLL_PER_DEGREE = 2.2f
    /** The middle pinch is held, as clutch or scroll. */
    private var middleHeld = false
    /** The index pinch holds the virtual finger down (Hold to drag). */
    private var dragging = false
    /** The cursor was at an edge last frame (one bump per arrival). */
    private var atEdge = false
    private var prefs: Prefs? = null

    /** The action: on if off, off if on. A reason when it can't. */
    fun toggle(context: Context): String? {
        if (on) {
            stop()
            return null
        }
        if (Arcade.playing) return "the Arcade has the band"
        val touch = TouchService.instance ?: return "the mouse needs screen gestures on (Setup)"
        val service = BandService.instance ?: return "the band isn't connected"
        val bounds = touch.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
        x = bounds.exactCenterX()
        y = bounds.exactCenterY()
        val settings = Prefs(touch)
        prefs = settings
        perDegree = settings.mouseSpeed * touch.resources.displayMetrics.density
        middleHeld = false
        dragging = false
        atEdge = false
        val view = CursorView(touch)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        runCatching { touch.getSystemService(WindowManager::class.java).addView(view, params) }
            .onFailure { return "couldn't show the cursor: ${it.message}" }
        cursor = view
        on = true
        service.setMouse(true)
        service.takePointer() // drop what built up before
        service.remap() // the Mouse mode layer takes over its gestures
        place()
        main.post(frame)
        return null
    }

    /** Off: the cursor goes, the gestures do their actions again. */
    fun stop() {
        if (!on) return
        on = false
        if (dragging || VirtualFinger.isDown) VirtualFinger.up()
        dragging = false
        middleHeld = false
        main.removeCallbacks(frame)
        BandService.instance?.setMouse(false)
        BandService.instance?.remap() // the gestures go back to the profiles
        cursor?.let { view -> runCatching { view.context.getSystemService(WindowManager::class.java).removeView(view) } }
        cursor = null
    }

    /** Where the cursor points, while the mouse is on. */
    fun position(): Pair<Float, Float>? = if (on) x to y else null

    /** About 60 times a second: the forearm's movement since the last frame moves the cursor. */
    private val frame = object : Runnable {
        override fun run() {
            if (!on) return
            val touch = TouchService.instance
            val service = BandService.instance
            if (touch == null || service == null) {
                stop()
                return
            }
            val (dx, dy) = service.takePointer()
            val mode = prefs?.mouseMiddle
            when {
                dx == 0.0 && dy == 0.0 -> Unit
                // Clutch: the arm moves, the cursor stays where it is.
                middleHeld && mode == "clutch" -> Unit
                // Arm scroll: up and down scroll what's under the cursor; the cursor stays.
                middleHeld && mode == "scroll" -> ScrollFollow.drag((-dy * SCROLL_PER_DEGREE * perDegree / 12f).toFloat())
                else -> {
                    val bounds = touch.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
                    val nx = x + (dx * perDegree).toFloat()
                    val ny = y - (dy * perDegree * VERTICAL).toFloat()
                    x = nx.coerceIn(0f, bounds.width() - 1f)
                    y = ny.coerceIn(0f, bounds.height() - 1f)
                    // A bump when the cursor meets an edge.
                    val edge = nx != x || ny != y
                    if (edge && !atEdge && prefs?.mouseTicks == true) service.mouseBump()
                    atEdge = edge
                    place()
                    if (dragging) VirtualFinger.moveTo(x, y)
                }
            }
            main.postDelayed(this, 16)
        }
    }

    private fun place() {
        val view = cursor ?: return
        val params = view.layoutParams as? WindowManager.LayoutParams ?: return
        params.x = x.toInt()
        params.y = y.toInt()
        runCatching { view.context.getSystemService(WindowManager::class.java).updateViewLayout(view, params) }
    }

    /**
     * A pinch pressed or let go (the bridge's raw press and release). With Hold to drag, the
     * index is a mouse button: a finger down at the cursor until it lets go. The middle starts
     * and ends clutch or the arm scroll.
     */
    fun button(finger: String, down: Boolean) {
        if (!on) return
        val settings = prefs ?: return
        when (finger) {
            "index" -> if (settings.mouseIndex == "drag") {
                if (down) {
                    dragging = true
                    VirtualFinger.down(x, y)
                    if (settings.mouseTicks) BandService.instance?.mouseTick()
                    cursor?.pulse()
                } else if (dragging) {
                    dragging = false
                    VirtualFinger.up()
                }
            }
            "middle" -> if (settings.mouseMiddle != "none") {
                middleHeld = down
                if (!down && settings.mouseMiddle == "scroll") ScrollFollow.release()
                cursor?.alpha = if (down) .5f else 1f
            }
        }
    }

    /** Settings changed: speed and feel now, and the gestures the pinches take (a remap). */
    fun refresh(context: Context) {
        val settings = Prefs(context)
        prefs = settings
        perDegree = settings.mouseSpeed * context.resources.displayMetrics.density
        if (on) BandService.instance?.remap()
    }

    /** A mouse action from the Mouse mode layer ([Action.mouseOnly]); a reason when it can't. */
    fun act(id: String): String? {
        if (!on) return "the mouse is off"
        val touch = TouchService.instance ?: return "the mouse needs screen gestures on (Setup)"
        val bounds = touch.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
        val style = SwipeStyle.of(Prefs(touch).swipeStyle)
        val scroll = bounds.height() * (if (style == SwipeStyle.PAGE) .25f else style.reach)
        val ms = style.ms
        when (id) {
            "mouse.click" -> click(touch)
            "mouse.double" -> {
                click(touch)
                main.postDelayed({ touch.pressAt(x, y) }, 120)
            }
            "mouse.press" -> {
                touch.pressAt(x, y, 650)
                BandService.instance?.mouseTick()
            }
            // The finger drags the other way: Scroll down moves the content up.
            "mouse.scroll_down" -> touch.dragFrom(x, y, 0f, -scroll, ms)
            "mouse.scroll_up" -> touch.dragFrom(x, y, 0f, scroll, ms)
            "mouse.scroll_right" -> touch.dragFrom(x, y, -scroll, 0f, ms)
            "mouse.scroll_left" -> touch.dragFrom(x, y, scroll, 0f, ms)
        }
        return null
    }

    private fun click(touch: TouchService) {
        touch.pressAt(x, y)
        if (prefs?.mouseTicks != false) BandService.instance?.mouseTick()
        cursor?.pulse()
    }

    /** The arrow: white with a dark edge, its tip at the view's top-left corner. */
    private class CursorView(context: Context) : View(context) {
        private val d = context.resources.displayMetrics.density
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF111214.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * d
            strokeJoin = Paint.Join.ROUND
        }
        private val arrow = Path().apply {
            moveTo(1f * d, 1f * d)
            lineTo(1f * d, 19f * d)
            lineTo(6f * d, 14.5f * d)
            lineTo(9.5f * d, 22f * d)
            lineTo(12.5f * d, 20.6f * d)
            lineTo(9f * d, 13.4f * d)
            lineTo(15f * d, 13.4f * d)
            close()
        }

        fun pulse() {
            animate().cancel()
            scaleX = .8f
            scaleY = .8f
            pivotX = 0f
            pivotY = 0f
            animate().scaleX(1f).scaleY(1f).setDuration(140).start()
        }

        override fun onMeasure(widthSpec: Int, heightSpec: Int) = setMeasuredDimension((18 * d).toInt(), (24 * d).toInt())

        override fun onDraw(canvas: Canvas) {
            canvas.drawPath(arrow, fill)
            canvas.drawPath(arrow, edge)
        }
    }
}
