package dev.kb896.airgestures

import android.accessibilityservice.GestureDescription
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.os.Bundle
import android.view.WindowManager

/**
 * BandDroid: ways to call up the phone's assistant (Gemini), for the Voice assistant action.
 * Android has no public way for an app to open the assistant overlay the side key shows, so
 * there are several, to try in Settings and keep the one that works on the phone.
 */
enum class Assistant(val key: String, val label: String) {
    /** The system's own assist call (what the side key uses), through a hidden method. */
    OVERLAY("overlay", "Overlay"),
    /** A swipe up from the bottom corner, the gesture navigation shortcut to the assistant. */
    CORNER("corner", "Corner swipe"),
    /** Air Gestures' way: the voice command screen, else the assist app. */
    VOICE("voice", "Voice command"),
    /** The Gemini app itself. */
    GEMINI("gemini", "Gemini app");

    /** Run it; a reason when it couldn't. */
    fun run(context: Context): String? {
        val touch = TouchService.instance ?: return "the voice assistant needs screen gestures (Setup)"
        return when (this) {
            OVERLAY -> runCatching {
                val search = context.getSystemService(SearchManager::class.java)
                SearchManager::class.java.getMethod("launchAssist", Bundle::class.java).invoke(search, Bundle())
                null
            }.getOrElse { "the phone doesn't allow the overlay this way (${it.javaClass.simpleName})" }
            CORNER -> {
                val bounds = touch.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
                val path = Path().apply {
                    moveTo(4f, bounds.height() - 4f)
                    lineTo(bounds.width() * .22f, bounds.height() * .8f)
                }
                if (touch.dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 260)).build(), null, null)) null
                else "the corner swipe didn't go"
            }
            VOICE -> when {
                touch.startFromBackground(Intent(Intent.ACTION_VOICE_COMMAND)) -> null
                touch.startFromBackground(Intent(Intent.ACTION_ASSIST)) -> null
                else -> "no voice assistant answered"
            }
            GEMINI -> context.packageManager.getLaunchIntentForPackage("com.google.android.apps.bard")
                ?.let { if (touch.startFromBackground(it)) null else "Gemini didn't open" }
                ?: "the Gemini app isn't installed"
        }
    }

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: OVERLAY
    }
}
