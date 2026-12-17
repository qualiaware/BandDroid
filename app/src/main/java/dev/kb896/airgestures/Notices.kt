package dev.kb896.airgestures

import android.content.Context

/**
 * BandDroid: which of the app's own notifications are posted. The connection notification is
 * not here: Android requires it while the band service runs.
 */
enum class Notice(val key: String, val label: String, val hint: String?, val default: Boolean) {
    LOW("low", "Low battery", "At 20 % and 10 %", true),
    CHARGED("charged", "Charged", null, true),
    REMINDER("reminder", "Charge reminder", "At 9 PM, when the band won't last the night", false),
    IDLE("idle", "Controls left off", "After 15 minutes, offers to disconnect", false),
    UPDATES("updates", "New version", null, true),
    ;

    private val pref get() = "banddroid.notice.$key"

    fun on(context: Context): Boolean =
        context.getSharedPreferences("air-gestures", Context.MODE_PRIVATE).getBoolean(pref, default)

    fun set(context: Context, on: Boolean) =
        context.getSharedPreferences("air-gestures", Context.MODE_PRIVATE).edit().putBoolean(pref, on).apply()
}
