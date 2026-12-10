package dev.kb896.airgestures

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Toast

/**
 * BandDroid: make a buzz by tapping it. Each press on the pad is a pulse as long as you held it,
 * the time to the next press its gap. Then a strength, a name, Try on the band, Save.
 */
class BuzzEditorActivity : Screen() {
    private var patternId: String = Buzz.newCustomId()
    private var editing = false
    private val presses = mutableListOf<Pair<Long, Long>>() // down, up (ms)
    private var downAt = 0L
    private var strength = 100
    private lateinit var name: EditText
    private lateinit var preview: PatternView
    private lateinit var summary: android.widget.TextView

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val existing = intent.getStringExtra(EXTRA_ID)?.let { want -> Buzz.custom(this).firstOrNull { it.id == want } }
        if (existing != null) {
            patternId = existing.id
            editing = true
            strength = existing.pulses.maxOfOrNull { it.strength } ?: 100
            var t = 0L
            for (pulse in existing.pulses) {
                presses += t to t + pulse.ms
                t += pulse.ms + pulse.gap
            }
        }
        name = EditText(this).apply {
            setText(existing?.name ?: "My buzz")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setTextColor(Cb.INK_900)
            setHintTextColor(Cb.INK_400)
            hint = "Name"
            textSize = 17f
            typeface = Cb.font(context, R.font.geist_medium)
            isSingleLine = true
        }
        preview = PatternView(this)
        summary = Cb.text(this, 13f, color = Cb.INK_500)

        val pad = Cb.text(this, 15f, R.font.geist_medium, Cb.INK_700).apply {
            text = "Tap your buzz here\n(hold for a longer pulse)"
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.3f)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpi(170f))
            background = GradientDrawable().apply {
                cornerRadius = dp(18f)
                setStroke(dpi(1.5f), Cb.INK_300)
                setColor(Cb.HAIRLINE)
            }
            contentDescription = "Recording pad: press and release in the rhythm of your buzz"
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        val now = SystemClock.uptimeMillis()
                        // A pause of 2 s or more starts over.
                        if (presses.isNotEmpty() && now - presses.last().second > 2000) presses.clear()
                        downAt = now
                        view.alpha = .6f
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        view.alpha = 1f
                        if (presses.size < 12) presses += downAt to SystemClock.uptimeMillis()
                        refresh()
                    }
                }
                true
            }
        }

        val strengthBar = SeekBar(this).apply {
            max = 90
            progress = strength - 10
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    strength = value + 10
                    refresh()
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = try_()
            })
        }

        show(pageColumn().apply {
            addView(card(null, column(gap = 14f).apply {
                addView(name)
                addView(pad)
                addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpi(36f)))
                addView(summary)
                addView(Cb.label(context, "Strength"))
                addView(strengthBar)
                addView(rowOrColumn(gap = 10f).apply {
                    addView(pill("Try", R.drawable.ic_play) { try_() }.first)
                    addView(pill("Clear") { presses.clear(); refresh() }.first)
                    addView(pill("Save", R.drawable.ic_check) { save() }.first)
                })
                if (editing) addView(pill("Delete") {
                    Buzz.deleteCustom(context, patternId)
                    finish()
                }.first)
            }))
            addView(note("Up to 12 pulses. Pause for two seconds to start over."))
        }, title = if (editing) "Edit buzz" else "New buzz")
        refresh()
    }

    private fun pattern(): Buzz.Pattern? {
        if (presses.isEmpty()) return null
        val pulses = presses.mapIndexed { i, (down, up) ->
            val next = presses.getOrNull(i + 1)?.first
            Buzz.Pulse(
                ms = (up - down).toInt().coerceIn(30, 1500),
                strength = strength,
                gap = if (next == null) 0 else (next - up).toInt().coerceIn(40, 1500),
            )
        }
        return Buzz.Pattern(patternId, name.text.toString().trim().ifEmpty { "My buzz" }, pulses)
    }

    private fun refresh() {
        val pattern = pattern()
        preview.pattern = pattern
        summary.text = pattern?.let(BuzzesActivity::describe) ?: "Nothing recorded yet"
    }

    @Suppress("FunctionName")
    private fun try_() {
        val pattern = pattern() ?: return
        if (BandService.instance?.previewBuzz(pattern) != true) {
            Toast.makeText(this, "Connect the band to feel it", Toast.LENGTH_SHORT).show()
        }
    }

    private fun save() {
        val pattern = pattern() ?: run {
            Toast.makeText(this, "Tap a buzz on the pad first", Toast.LENGTH_SHORT).show()
            return
        }
        Buzz.saveCustom(this, pattern)
        finish()
    }

    /** The pattern drawn as bars: length along, height by strength. */
    class PatternView(context: Context) : View(context) {
        var pattern: Buzz.Pattern? = null
            set(value) { field = value; invalidate() }
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val box = RectF()

        override fun onDraw(canvas: Canvas) {
            val p = pattern ?: return
            val total = p.lengthMs.coerceAtLeast(1).toFloat()
            val scale = width / maxOf(total, 1200f)
            var x = 0f
            paint.color = Cb.INK_900
            for (pulse in p.pulses) {
                val h = height * (.35f + .65f * pulse.strength / 100f)
                box.set(x, (height - h) / 2, x + maxOf(pulse.ms * scale, 3f), (height + h) / 2)
                canvas.drawRoundRect(box, 4f, 4f, paint)
                x += (pulse.ms + pulse.gap) * scale
            }
        }
    }

    companion object {
        const val EXTRA_ID = "id"
    }
}
