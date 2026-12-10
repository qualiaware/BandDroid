package dev.kb896.airgestures

import android.app.Activity
import android.os.Bundle

/**
 * BandDroid: the Wake the screen action. Shows over the lock screen, asks for the display on,
 * and closes; the phone stays at its lock screen, as after a double tap.
 */
class WakeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.decorView.postDelayed({ finish() }, 400)
    }

    override fun onPause() {
        super.onPause()
        overridePendingTransition(0, 0)
    }
}
