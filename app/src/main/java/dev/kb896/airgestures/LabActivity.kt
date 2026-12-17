package dev.kb896.airgestures

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.io.File

/**
 * BandDroid: Gesture Lab, step 1. Raw muscle readings (sEMG) from the band: a live level per
 * channel, whether the stream keeps up, battery use while it runs, every gesture name the band
 * sends, and recordings saved as CSV (format in rust/bridge/src/lab.rs).
 */
class LabActivity : Screen() {
    private lateinit var content: LinearLayout
    private val main = Handler(Looper.getMainLooper())
    private var status: JSONObject? = null
    /** What [content] was built for; it's rebuilt only when this changes. */
    private var built = ""

    private var bars: Bars? = null
    private var stream: TextView? = null
    private var recorded: TextView? = null
    private var battery: TextView? = null

    private val ticker = object : Runnable {
        override fun run() {
            tick()
            main.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = column(gap = 20f)
        show(pageColumn().apply { addView(content) }, title = bandTitle("Gesture Lab"))
    }

    override fun onResume() {
        super.onResume()
        main.post(ticker)
    }

    override fun onPause() {
        main.removeCallbacks(ticker)
        super.onPause()
    }

    private fun link() = BandService.instance?.labLink()

    private fun tick() {
        status = link()?.emgStatus()
        val s = status
        val key = listOf(
            s != null,
            link()?.emgWanted,
            s?.optBoolean("recording"),
            s?.optBoolean("saveable"),
            s?.optJSONArray("seen")?.toString(),
            s?.optString("error"),
            Lab.label,
        ).joinToString("|")
        if (key != built) {
            built = key
            build()
        }
        update()
    }

    private fun build() {
        content.removeAllViews()
        val link = link()
        val s = status
        content.addView(note("Raw muscle readings from the band, for working out new gestures."))
        if (link == null || s == null) {
            content.addView(warnLine("Connect the band to see readings."))
            bars = null; stream = null; recorded = null; battery = null
            return
        }
        val on = link.emgWanted
        content.addView(card(null, list().apply {
            addView(toggleRow("Readings", "Stays on until you turn it off", on) { turn(it) })
        }))
        s.optString("error").takeIf { it.isNotEmpty() && it != "null" }?.let { content.addView(warnLine(it)) }

        bars = Bars(this)
        stream = Cb.data(this, 14f)
        content.addView(card("Channels", column(gap = 10f).apply {
            addView(bars, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpi(140f)))
            addView(stream)
        }))

        recorded = Cb.data(this, 14f)
        val recording = s.optBoolean("recording")
        content.addView(card("Record", column(gap = 12f).apply {
            addView(row(gap = 8f).apply {
                addView(recorded, weighted())
                addView(pill(if (recording) "Stop" else "Record", solid = !recording) { record(!recording) }.first)
            })
            if (recording) addView(row(gap = 8f).apply {
                addView(pill("Mark: ${Lab.label}") { link.emgMark(Lab.label) }.first, weighted())
                addView(pill("Label") { askLabel() }.first)
            })
            if (!recording && s.optBoolean("saveable")) addView(pill("Save as CSV", iconRes = R.drawable.ic_arrow_down) { save() }.first)
        }))

        battery = Cb.data(this, 14f)
        content.addView(card("Band battery", battery!!))

        val seen = s.optJSONArray("seen")
        if (seen != null && seen.length() > 0) {
            content.addView(card("What the band sent", list().apply {
                for (i in 0 until seen.length()) {
                    val item = seen.getJSONObject(i)
                    addView(row(gap = 12f).apply {
                        minimumHeight = dpi(40f)
                        addView(Cb.data(context, 13f).apply { text = item.getString("name") }, weighted())
                        addView(Cb.data(context, 13f).apply { text = item.getInt("count").toString(); setTextColor(Cb.INK_500) })
                    })
                }
            }))
        }
    }

    /** The live numbers, every tick. */
    private fun update() {
        val s = status ?: return
        val levels = s.optJSONArray("levels")
        val peaks = s.optJSONArray("peaks")
        if (levels != null && peaks != null) {
            bars?.set(FloatArray(levels.length()) { levels.optDouble(it).toFloat() }, FloatArray(peaks.length()) { peaks.optDouble(it).toFloat() })
        }
        stream?.text = if (link()?.emgWanted != true) "Off" else if (!s.optBoolean("on")) "Waiting for the band" else
            "${s.optInt("rate")} samples/s · ${s.optInt("missed")} missed"
        recorded?.text = "%.1f s".format(s.optDouble("recorded_s"))
        battery?.text = Lab.drain(this)
    }

    private fun turn(on: Boolean) {
        link()?.setEmg(on)
        Lab.started(this, on)
        built = ""
    }

    private fun record(on: Boolean) {
        link()?.emgRecord(on)
        built = ""
    }

    private fun askLabel() = ask("Label", Lab.label, "Use") { text ->
        text.trim().takeIf { it.isNotEmpty() }?.let { Lab.label = it.take(40) }
    }

    private fun save() {
        val name = "banddroid-emg-" + java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.ROOT).format(java.util.Date()) + ".csv"
        startActivityForResult(
            Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/csv").putExtra(Intent.EXTRA_TITLE, name),
            SAVE,
        )
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != SAVE || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val message = runCatching {
            val temp = File(cacheDir, "lab-recording.csv")
            val state = BandService.stateOf(Bands.selected(this)).value
            val header = listOf(
                "app ${UpdateCheck.version(this)}",
                "wrist ${Prefs(this).handInUse() ?: "unknown"}",
                "firmware ${state.firmware ?: "unknown"}",
                "rate 2048, channels 8, raw 16-bit ADC values",
            ).joinToString("\n")
            link()?.emgSave(temp.path, header) ?: error("not connected")
            contentResolver.openOutputStream(uri, "w")?.use { out -> temp.inputStream().use { it.copyTo(out) } }
                ?: error("couldn't open the file")
            temp.delete()
            "Saved"
        }.getOrElse { "Not saved: ${it.message}" }
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
    }

    /** Eight vertical bars: each channel's level against the highest it reached, with a tick at that peak. */
    private class Bars(context: Context) : View(context) {
        private var levels = FloatArray(8)
        private var peaks = FloatArray(8)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Cb.font(context, R.font.geist_mono_regular)
            textSize = 11f * context.resources.displayMetrics.scaledDensity
            textAlign = Paint.Align.CENTER
        }
        private val shape = RectF()

        fun set(levels: FloatArray, peaks: FloatArray) {
            this.levels = levels
            this.peaks = peaks
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val n = levels.size.coerceAtLeast(1)
            val density = resources.displayMetrics.density
            val labelSpace = 18f * density
            val slot = width.toFloat() / n
            val barWidth = minOf(slot * .55f, 22f * density)
            val height = height - labelSpace
            val radius = barWidth / 2
            for (i in 0 until n) {
                val x = slot * i + (slot - barWidth) / 2
                paint.color = Cb.TRACK
                shape.set(x, 0f, x + barWidth, height)
                canvas.drawRoundRect(shape, radius, radius, paint)
                val scale = maxOf(peaks.getOrElse(i) { 0f }, MIN_SCALE)
                val level = (levels[i] / scale).coerceIn(0f, 1f)
                if (level > 0f) {
                    paint.color = Cb.INK_900
                    shape.set(x, height * (1 - level), x + barWidth, height)
                    canvas.drawRoundRect(shape, radius, radius, paint)
                }
                text.color = Cb.INK_500
                canvas.drawText("${i + 1}", x + barWidth / 2, height + labelSpace - 3 * density, text)
            }
        }

        companion object {
            /** Below this the bars stay low: noise on a quiet channel isn't a full bar. */
            const val MIN_SCALE = 40f
        }
    }

    companion object {
        private const val TICK_MS = 66L
        private const val SAVE = 1
    }
}

/** BandDroid: the Lab's state that outlives its screen: the mark label and the battery when readings went on. */
object Lab {
    var label = "gesture"
    private var since: Pair<Long, Int>? = null

    fun started(context: Context, on: Boolean) {
        since = if (on) BandService.stateOf(Bands.selected(context)).value.battery?.let { SystemClock.elapsedRealtime() to it } else null
    }

    /** "82% → 79% in 40 min" since readings went on, or the level alone. */
    fun drain(context: Context): String {
        val now = BandService.stateOf(Bands.selected(context)).value.battery ?: return "–"
        val (at, level) = since ?: return "$now%"
        val minutes = (SystemClock.elapsedRealtime() - at) / 60_000
        if (minutes < 1) return "$level% when readings went on"
        val used = level - now
        val perHour = if (minutes >= 10 && used > 0) " · %.1f%%/h".format(used * 60f / minutes) else ""
        return "$level% → $now% in $minutes min$perHour"
    }
}
