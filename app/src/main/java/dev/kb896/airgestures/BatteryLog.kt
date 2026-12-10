package dev.kb896.airgestures

import android.content.Context
import java.io.File

/**
 * BandDroid: a log of the band's battery level and what it was doing, to compare how fast it
 * drains with the controls on, off with the battery saver, and off without it.
 *
 * A line is written when the level, the charging state or the mode changes (one file per band
 * slot, `battery-<slot>.csv`: millis,level,charging,mode). The time from one line to the next
 * counts for the first line's mode; charging and time away from the band count for nothing.
 * The band reports whole percents, so a rate means little until a mode has an hour or two.
 */
object BatteryLog {
    enum class Mode(val key: String, val label: String) {
        ON("on", "Controls on"),
        SAVER("saver", "Off, saver"),
        OFF("off", "Off, no saver"),
        GONE("gone", "Disconnected"),
    }

    /** The rate for one mode: percent per hour over [hours] of counted time. */
    data class Rate(val mode: Mode, val percentPerHour: Double, val hours: Double)

    private const val KEEP_LINES = 20_000
    /** A gap this long between lines (the app or phone asleep) isn't trusted: not counted. */
    private const val MAX_GAP_MS = 3 * 60 * 60 * 1000L

    private data class Entry(val at: Long, val level: Int, val charging: Boolean, val mode: Mode)

    private val last = mutableMapOf<Int, Entry>()

    private fun file(context: Context, slot: Int) = File(context.filesDir, "battery-$slot.csv")

    @Synchronized
    fun record(context: Context, slot: Int, level: Int?, charging: Boolean, mode: Mode) {
        if (level == null) return
        val previous = last[slot] ?: read(context, slot).lastOrNull()
        if (previous != null && previous.level == level && previous.charging == charging && previous.mode == mode) return
        append(context, slot, Entry(System.currentTimeMillis(), level, charging, mode))
    }

    /** The band disconnected: what follows until it's back doesn't count. */
    @Synchronized
    fun gone(context: Context, slot: Int) {
        val previous = last[slot] ?: read(context, slot).lastOrNull() ?: return
        if (previous.mode == Mode.GONE) return
        append(context, slot, previous.copy(at = System.currentTimeMillis(), mode = Mode.GONE))
    }

    @Synchronized
    fun clear(context: Context, slot: Int) {
        file(context, slot).delete()
        last.remove(slot)
    }

    /** Drain per mode (on, saver, off), only the modes that have counted time. */
    @Synchronized
    fun rates(context: Context, slot: Int): List<Rate> {
        val entries = read(context, slot)
        val drop = mutableMapOf<Mode, Double>()
        val time = mutableMapOf<Mode, Long>()
        for ((a, b) in entries.zipWithNext()) {
            val dt = b.at - a.at
            if (a.mode == Mode.GONE || a.charging || b.charging || dt <= 0 || dt > MAX_GAP_MS) continue
            // A level that rose without charging is the band re-estimating: no drain for that stretch.
            drop[a.mode] = (drop[a.mode] ?: 0.0) + maxOf(0, a.level - b.level)
            time[a.mode] = (time[a.mode] ?: 0L) + dt
        }
        return listOf(Mode.ON, Mode.SAVER, Mode.OFF).mapNotNull { mode ->
            val ms = time[mode] ?: return@mapNotNull null
            val hours = ms / 3_600_000.0
            if (hours < 1.0 / 60) null else Rate(mode, (drop[mode] ?: 0.0) / hours, hours)
        }
    }

    /** One line for Setup: "Controls on −2.1 %/h (5.2 h) · Off, saver −0.6 %/h (3.0 h)". */
    fun summary(context: Context, slot: Int): String {
        val rates = rates(context, slot)
        if (rates.isEmpty()) return "No battery readings yet. Keep the band connected for a while."
        return rates.joinToString(" · ") { "${it.mode.label} −%.1f %%/h (%.1f h)".format(it.percentPerHour, it.hours) } +
            if (rates.all { it.hours < 1.5 }) ". Give each an hour or two before comparing." else ""
    }

    private fun append(context: Context, slot: Int, entry: Entry) {
        last[slot] = entry
        val f = file(context, slot)
        f.appendText("${entry.at},${entry.level},${if (entry.charging) 1 else 0},${entry.mode.key}\n")
        // Keep the file small: drop the oldest half when it grows past the limit.
        if (f.length() > KEEP_LINES * 32L) {
            val lines = f.readLines()
            f.writeText(lines.drop(lines.size / 2).joinToString("\n", postfix = "\n"))
        }
    }

    private fun read(context: Context, slot: Int): List<Entry> {
        val f = file(context, slot)
        if (!f.exists()) return emptyList()
        return f.readLines().mapNotNull { line ->
            val parts = line.split(',')
            if (parts.size != 4) return@mapNotNull null
            val mode = Mode.entries.firstOrNull { it.key == parts[3] } ?: return@mapNotNull null
            Entry(parts[0].toLongOrNull() ?: return@mapNotNull null, parts[1].toIntOrNull() ?: return@mapNotNull null, parts[2] == "1", mode)
        }
    }
}
