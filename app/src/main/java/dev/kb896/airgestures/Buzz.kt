package dev.kb896.airgestures

import android.app.NotificationChannel
import android.content.Context
import android.media.AudioManager
import org.json.JSONArray
import org.json.JSONObject

/**
 * BandDroid: buzz patterns for notifications and calls. A pattern is a few pulses, each with a
 * length, a strength and a gap after it. There are built-in ones, the ones you make (recorded by
 * tapping, see [BuzzEditorActivity]), "Same as phone" (the vibration the app's notification
 * channel asks the phone for) and Off. Every app uses the default choice unless it has its own.
 */
object Buzz {
    /** [strength] in percent, 1–100. */
    data class Pulse(val ms: Int, val strength: Int, val gap: Int)

    data class Pattern(val id: String, val name: String, val pulses: List<Pulse>) {
        /** For the band: `ms:strength(1–255):gap,…`. */
        fun wire() = pulses.joinToString(",") { "${it.ms}:${(it.strength * 255 / 100).coerceIn(1, 255)}:${it.gap}" }
        val lengthMs get() = pulses.sumOf { it.ms + it.gap }
    }

    const val DEFAULT = "default"
    const val OFF = "off"
    const val PHONE = "phone"
    private const val CUSTOM = "custom:"

    private fun p(vararg pulses: Int) = pulses.toList().chunked(3).map { (ms, s, gap) -> Pulse(ms, s, gap) }

    val builtIn = listOf(
        Pattern("one", "One buzz", p(80, 100, 0)),
        Pattern("two", "Two buzzes", p(80, 100, 140, 80, 100, 0)),
        Pattern("three", "Three quick", p(60, 100, 90, 60, 100, 90, 60, 100, 0)),
        Pattern("long", "Long", p(450, 100, 0)),
        Pattern("heartbeat", "Heartbeat", p(70, 100, 110, 120, 100, 0)),
        Pattern("soft", "Soft tap", p(50, 45, 0)),
        Pattern("ring", "Ring", p(600, 100, 350, 600, 100, 0)),
    )

    /** Android's own default notification vibration (0, 250, 250, 250). */
    private val phoneDefault = Pattern(PHONE, "Same as phone", p(250, 100, 250, 250, 100, 0))

    private fun prefs(context: Context) = context.getSharedPreferences("banddroid_buzz", Context.MODE_PRIVATE)

    // The choices.

    fun defaultChoice(context: Context) = prefs(context).getString("default", PHONE) ?: PHONE
    fun setDefaultChoice(context: Context, id: String) = prefs(context).edit().putString("default", id).apply()

    fun callChoice(context: Context) = prefs(context).getString("call", "ring") ?: "ring"
    fun setCallChoice(context: Context, id: String) = prefs(context).edit().putString("call", id).apply()

    /** Each app's own choice (package → id); apps not in it use the default. */
    fun appChoices(context: Context): Map<String, String> {
        val json = JSONObject(prefs(context).getString("apps", "{}") ?: "{}")
        return json.keys().asSequence().associateWith { json.getString(it) }
    }

    fun setAppChoice(context: Context, app: String, id: String?) {
        val json = JSONObject(prefs(context).getString("apps", "{}") ?: "{}")
        if (id == null || id == DEFAULT) json.remove(app) else json.put(app, id)
        prefs(context).edit().putString("apps", json.toString()).apply()
    }

    /** Apps that posted a notification lately (package → time), newest 40, for the list. */
    fun seen(context: Context): Map<String, Long> {
        val json = JSONObject(prefs(context).getString("seen", "{}") ?: "{}")
        return json.keys().asSequence().associateWith { json.getLong(it) }
    }

    fun noteSeen(context: Context, app: String) {
        val all = seen(context).toMutableMap().apply { put(app, System.currentTimeMillis()) }
        val kept = all.entries.sortedByDescending { it.value }.take(40)
        prefs(context).edit().putString("seen", JSONObject().apply { kept.forEach { put(it.key, it.value) } }.toString()).apply()
    }

    // Your own patterns.

    fun custom(context: Context): List<Pattern> {
        val array = JSONArray(prefs(context).getString("custom", "[]") ?: "[]")
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val pulses = o.optJSONArray("pulses") ?: return@mapNotNull null
            Pattern(o.getString("id"), o.getString("name"), (0 until pulses.length()).map { j ->
                val q = pulses.getJSONArray(j)
                Pulse(q.getInt(0), q.getInt(1), q.getInt(2))
            })
        }
    }

    fun saveCustom(context: Context, pattern: Pattern) {
        val list = custom(context).filter { it.id != pattern.id } + pattern
        writeCustom(context, list)
    }

    /** Remove one of yours; apps and calls that used it go back to the default. */
    fun deleteCustom(context: Context, id: String) {
        writeCustom(context, custom(context).filter { it.id != id })
        appChoices(context).filterValues { it == id }.keys.forEach { setAppChoice(context, it, null) }
        if (defaultChoice(context) == id) setDefaultChoice(context, "one")
        if (callChoice(context) == id) setCallChoice(context, "ring")
    }

    fun newCustomId() = CUSTOM + System.currentTimeMillis().toString(36)

    private fun writeCustom(context: Context, list: List<Pattern>) {
        val array = JSONArray()
        for (pattern in list) array.put(JSONObject().apply {
            put("id", pattern.id)
            put("name", pattern.name)
            put("pulses", JSONArray().apply { pattern.pulses.forEach { put(JSONArray(listOf(it.ms, it.strength, it.gap))) } })
        })
        prefs(context).edit().putString("custom", array.toString()).apply()
    }

    // Looking choices up.

    /** Every pattern you can pick, built-in then yours. */
    fun all(context: Context) = builtIn + custom(context)

    fun pattern(context: Context, id: String): Pattern? = all(context).firstOrNull { it.id == id }

    /** A choice's name for the screens. */
    fun label(context: Context, id: String): String = when (id) {
        DEFAULT -> "Default (${label(context, defaultChoice(context))})"
        OFF -> "Off"
        PHONE -> "Same as phone"
        else -> pattern(context, id)?.name ?: "One buzz"
    }

    /**
     * What a notification from [app] plays on the band, or null for nothing. [channel] is the
     * notification's channel, for "Same as phone".
     */
    fun forNotification(context: Context, app: String, channel: NotificationChannel?): Pattern? {
        val choice = appChoices(context)[app] ?: defaultChoice(context)
        return when (choice) {
            OFF -> null
            PHONE -> asPhone(context, channel)
            else -> pattern(context, choice) ?: builtIn.first()
        }
    }

    /**
     * The phone's vibration for a notification on [channel]: nothing when the phone is on
     * silent or the channel doesn't vibrate, its own pattern if it has one, else Android's
     * default. Apps can't read the vibration motor itself, so this is what the app asks for.
     */
    fun asPhone(context: Context, channel: NotificationChannel?): Pattern? {
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio?.ringerMode == AudioManager.RINGER_MODE_SILENT) return null
        if (channel == null) return phoneDefault
        // A channel that doesn't vibrate still does on vibrate mode (its sound becomes a buzz).
        if (!channel.shouldVibrate()) return if (audio?.ringerMode == AudioManager.RINGER_MODE_VIBRATE) phoneDefault else null
        val timings = channel.vibrationPattern ?: return phoneDefault
        // Android's pattern: wait, on, off, on, off… (the first wait is dropped).
        val pulses = timings.drop(1).chunked(2).mapNotNull { pair ->
            val on = pair[0].toInt()
            if (on <= 0) null else Pulse(on.coerceIn(30, 2000), 100, (pair.getOrNull(1) ?: 0L).toInt().coerceIn(0, 2000))
        }.take(12)
        return if (pulses.isEmpty()) phoneDefault else Pattern(PHONE, "Same as phone", pulses.dropLast(1) + pulses.last().copy(gap = 0))
    }
}
