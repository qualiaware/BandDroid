package dev.kb896.airgestures

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.WindowManager

/**
 * BandDroid: the "Scroll (follows you)" dial and slider choice. Each step drags the screen a
 * little with the finger kept down between steps (a continued stroke), so the content follows the
 * pinch-and-turn or the hand like a finger resting on the screen. When the steps stop, the finger
 * lifts slowly, so it doesn't fling. Where the mouse cursor is when it's on, else mid-screen.
 */
object ScrollFollow {
    /** One step's share of the screen height. */
    private const val STEP = .045f
    private const val SEGMENT_MS = 40L
    /** No step for this long: the finger lifts. */
    private const val LIFT_AFTER_MS = 350L

    private val main = Handler(Looper.getMainLooper())
    private var stroke: GestureDescription.StrokeDescription? = null
    private var at = 0f to 0f
    private var pending = 0f
    private var busy = false

    fun step(forward: Boolean): String? {
        val touch = TouchService.instance ?: return "scrolling needs screen gestures on (Setup)"
        val height = touch.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds.height()
        // Forward (further down the page): the finger moves up.
        pending += height * STEP * if (forward) -1 else 1
        main.post { pump(touch) }
        return null
    }

    private fun pump(touch: TouchService) {
        if (busy) return
        main.removeCallbacks(lift)
        if (pending == 0f) {
            main.postDelayed(lift, LIFT_AFTER_MS)
            return
        }
        val bounds = touch.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
        val previous = stroke
        if (previous == null) at = Mouse.position() ?: (bounds.exactCenterX() to bounds.exactCenterY())
        // Keep the finger on the screen: past an edge, lift and start again from the middle.
        val y = at.second + pending
        if (previous != null && (y < bounds.height() * .08f || y > bounds.height() * .92f)) {
            lift.run()
            return
        }
        val path = Path().apply {
            moveTo(at.first, at.second)
            lineTo(at.first, y)
        }
        val next = previous?.continueStroke(path, 0, SEGMENT_MS, true)
            ?: GestureDescription.StrokeDescription(path, 0, SEGMENT_MS, true)
        at = at.first to y
        pending = 0f
        stroke = next
        busy = true
        val dispatched = touch.dispatchGesture(GestureDescription.Builder().addStroke(next).build(), object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                busy = false
                pump(touch)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                busy = false
                stroke = null
                pump(touch)
            }
        }, main)
        if (!dispatched) {
            busy = false
            stroke = null
        }
    }

    /** Lift the finger where it is, slowly, so the content stops there. */
    private val lift = object : Runnable {
        override fun run() {
            val touch = TouchService.instance
            val previous = stroke
            stroke = null
            if (touch == null || previous == null || busy) return
            val path = Path().apply {
                moveTo(at.first, at.second)
                lineTo(at.first, at.second + .5f)
            }
            busy = true
            val dispatched = touch.dispatchGesture(GestureDescription.Builder().addStroke(previous.continueStroke(path, 0, 120, false)).build(), object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    busy = false
                    pump(touch)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    busy = false
                    pump(touch)
                }
            }, main)
            if (!dispatched) busy = false
        }
    }
}
