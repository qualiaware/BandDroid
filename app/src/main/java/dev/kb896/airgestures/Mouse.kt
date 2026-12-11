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
    /** Pixels the cursor moves per degree the forearm turns (Setup could tune it later). */
    private var perDegree = 0f

    /** The action: on if off, off if on. A reason when it can't. */
    fun toggle(context: Context): String? {
        if (on) {
            stop()
            return null
        }
        val touch = TouchService.instance ?: return "the mouse needs screen gestures on (Setup)"
        val service = BandService.instance ?: return "the band isn't connected"
        val bounds = touch.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
        x = bounds.exactCenterX()
        y = bounds.exactCenterY()
        perDegree = 12f * touch.resources.displayMetrics.density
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
            if (dx != 0.0 || dy != 0.0) {
                val bounds = touch.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
                x = (x + (dx * perDegree).toFloat()).coerceIn(0f, bounds.width() - 1f)
                y = (y - (dy * perDegree).toFloat()).coerceIn(0f, bounds.height() - 1f)
                place()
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
        BandService.instance?.mouseTick()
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
