package dev.kb896.airgestures

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper

/**
 * BandDroid: one finger kept on the screen through the accessibility service: [down], then
 * [moveTo] as often as you like, then [up]. Each move is a continued stroke, so Android sees one
 * touch that stays down: holding still is a long press (text selection), moving drags or
 * scrolls, a quick down and up is a tap. Moves that come while a segment plays are joined into
 * the next one. Used by the mouse's button, the arm scroll and Scroll (follows you).
 */
object VirtualFinger {
    private const val SEGMENT_MS = 16L

    private val main = Handler(Looper.getMainLooper())
    private var stroke: GestureDescription.StrokeDescription? = null
    /** Where the finger is (the end of the last stroke sent). */
    private var at = 0f to 0f
    /** Where it should go next. */
    private var target = 0f to 0f
    private var lifting = false
    private var busy = false

    /** The finger is on the screen (or about to be). */
    var isDown = false
        private set

    fun position() = target

    fun down(x: Float, y: Float) {
        if (isDown) up()
        isDown = true
        lifting = false
        at = x to y
        target = x to y
        stroke = null
        pump()
    }

    fun moveTo(x: Float, y: Float) {
        if (!isDown) return
        target = x to y
        pump()
    }

    fun moveBy(dx: Float, dy: Float) = moveTo(target.first + dx, target.second + dy)

    /** Lift the finger where it is. */
    fun up() {
        if (!isDown) return
        isDown = false
        lifting = true
        pump()
    }

    private fun pump() {
        if (busy) return
        val touch = TouchService.instance ?: run { reset(); return }
        val previous = stroke
        val path = Path().apply {
            moveTo(at.first, at.second)
            // A stroke needs some length to continue: a still finger moves a hair.
            if (target == at) lineTo(at.first + .1f, at.second) else lineTo(target.first, target.second)
        }
        val last = lifting && !isDown
        if (previous == null && last) {
            // Down and up before the first segment went: one tap.
            reset()
            touch.pressAt(at.first, at.second)
            return
        }
        if (previous != null && target == at && !last) return // nothing to do; the finger rests
        val next = previous?.continueStroke(path, 0, SEGMENT_MS, !last)
            ?: GestureDescription.StrokeDescription(path, 0, SEGMENT_MS, true)
        stroke = if (last) null else next
        at = if (target == at) at.first + .1f to at.second else target
        target = at
        if (last) lifting = false
        busy = true
        val dispatched = touch.dispatchGesture(GestureDescription.Builder().addStroke(next).build(), object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                busy = false
                if (isDown || lifting) pump()
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                // Something else touched the screen: this finger is gone.
                busy = false
                reset()
            }
        }, main)
        if (!dispatched) {
            busy = false
            reset()
        }
    }

    private fun reset() {
        stroke = null
        isDown = false
        lifting = false
    }
}
