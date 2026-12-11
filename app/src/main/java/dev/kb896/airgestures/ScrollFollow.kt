package dev.kb896.airgestures

import android.os.Handler
import android.os.Looper
import android.view.WindowManager

/**
 * BandDroid: the "Scroll (follows you)" dial and slider choice, and the mouse's arm scroll. A
 * finger ([VirtualFinger]) goes down and follows each step or movement, so the content moves
 * with the turn or the hand; when it stops, the finger lifts (a still finger lifting doesn't
 * fling). Where the mouse cursor is when it's on, else mid-screen.
 */
object ScrollFollow {
    /** One dial or slider step's share of the screen height. */
    private const val STEP = .045f
    /** No movement for this long: the finger lifts. */
    private const val LIFT_AFTER_MS = 350L

    private val main = Handler(Looper.getMainLooper())
    private val lift = Runnable { VirtualFinger.up() }

    /** A dial or slider step: forward (further down the page) or back. */
    fun step(forward: Boolean): String? {
        val touch = TouchService.instance ?: return "scrolling needs screen gestures on (Setup)"
        val height = touch.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds.height()
        // Forward: the finger moves up.
        drag(height * STEP * if (forward) -1 else 1)
        return null
    }

    /** Move the content by [dy] pixels (positive: the finger moves down, the content follows it). */
    fun drag(dy: Float) {
        val touch = TouchService.instance ?: return
        val bounds = touch.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
        main.removeCallbacks(lift)
        if (!VirtualFinger.isDown) {
            val (x, y) = Mouse.position() ?: (bounds.exactCenterX() to bounds.exactCenterY())
            VirtualFinger.down(x, y)
        }
        val (x, y) = VirtualFinger.position()
        val next = y + dy
        if (next < bounds.height() * .06f || next > bounds.height() * .94f) {
            // At an edge: lift, and the next movement starts again from where it began.
            VirtualFinger.up()
            return
        }
        VirtualFinger.moveTo(x, next)
        main.postDelayed(lift, LIFT_AFTER_MS)
    }

    /** Lift now (the arm scroll's middle pinch let go). */
    fun release() {
        main.removeCallbacks(lift)
        VirtualFinger.up()
    }
}
