package dev.kb896.airgestures

import android.os.Bundle
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout

/**
 * BandDroid: Settings, BandDroid's own options (Home's top right), away from Setup. Each option
 * is a title, at most one short line, and its choices under it.
 */
class SettingsActivity : Screen() {
    private lateinit var look: LinearLayout
    private lateinit var gestures: LinearLayout
    private lateinit var battery: LinearLayout
    private lateinit var mouse: LinearLayout
    private lateinit var notices: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        look = column(gap = 22f)
        gestures = column(gap = 22f)
        battery = column(gap = 22f)
        mouse = column(gap = 22f)
        notices = column(gap = 22f)
        show(pageColumn().apply {
            addView(card("Gestures", gestures))
            addView(card("Mouse", mouse))
            addView(card("Battery", battery))
            addView(card("Notifications", notices))
            addView(card("Look", look))
        }, title = "Settings")
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val prefs = Prefs(this)

        gestures.removeAllViews()
        gestures.addView(navRow(R.drawable.ic_activity, "Buzzes", detail = Buzz.label(this, Buzz.defaultChoice(this))) { open<BuzzesActivity>() })
        gestures.addView(option(
            "Voice assistant",
            "How the Voice assistant action calls Gemini. Try each, keep what works",
            column(gap = 10f).apply {
                addView(choices(Assistant.entries.take(2).map { it.label to it }, { it.key == prefs.assistant }) { prefs.assistant = it.key })
                addView(choices(Assistant.entries.drop(2).map { it.label to it }, { it.key == prefs.assistant }) { prefs.assistant = it.key })
                addView(pill("Try it", R.drawable.ic_mic) {
                    Assistant.of(prefs.assistant).run(context)?.let { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show() }
                }.first)
            },
        ))
        gestures.addView(option(
            "Double tap wait",
            "Go longer if a double tap also does the single tap's action",
            choices(listOf("Quick" to .4f, "Normal" to .5f, "Relaxed" to .65f), { kotlin.math.abs(it - prefs.doubleWait) < .01f }) { seconds ->
                BandService.instance?.setDoubleWait(seconds) ?: run { prefs.doubleWait = seconds }
            },
        ))
        gestures.addView(option(
            "Thumb swipes",
            "Page: a long swipe · Step: a short nudge · Flick: keeps going",
            choices(SwipeStyle.entries.map { it.label to it }, { it.key == prefs.swipeStyle }) { prefs.swipeStyle = it.key },
        ))

        mouse.removeAllViews()
        val changed = { Mouse.refresh(this) }
        mouse.addView(option(
            "Index pinch",
            "Touch: like a finger on the screen. Pinch to click, pinch and move to scroll, hold still to select",
            choices(listOf("Touch" to "drag", "Gestures" to "click"), { it == prefs.mouseIndex }) {
                prefs.mouseIndex = it
                changed()
            },
        ))
        mouse.addView(option(
            "Middle hold",
            "Clutch: the cursor stays put while you move your arm. Scroll: your arm scrolls",
            choices(listOf("Nothing" to "none", "Clutch" to "clutch", "Scroll" to "scroll"), { it == prefs.mouseMiddle }) {
                prefs.mouseMiddle = it
                changed()
            },
        ))
        mouse.addView(option(
            "Speed",
            null,
            choices(listOf("Slow" to 8f, "Normal" to 12f, "Fast" to 18f), { kotlin.math.abs(it - prefs.mouseSpeed) < .01f }) {
                prefs.mouseSpeed = it
                changed()
            },
        ))
        mouse.addView(option(
            "Steadiness",
            "Steadier holds the cursor still better; responsive follows small moves",
            choices(listOf("Responsive" to .2f, "Balanced" to .5f, "Steady" to .8f), { kotlin.math.abs(it - prefs.mouseSteady) < .01f }) {
                BandService.instance?.setPointerFeel(it) ?: run { prefs.mouseSteady = it }
            },
        ))
        mouse.addView(option(
            "Band ticks",
            "A tick on each click, a bump at the screen's edges",
            choices(listOf("Off" to false, "On" to true), { it == prefs.mouseTicks }) { prefs.mouseTicks = it },
        ))
        mouse.addView(navRow(R.drawable.ic_mouse_pointer_click, "Mouse mode gestures", detail = null) { open<MouseLayerActivity>() })

        battery.removeAllViews()
        battery.addView(option(
            "Battery saver",
            "Motion off while the controls are off. Keep your on/off gesture palm down",
            choices(listOf("Off" to false, "On" to true), { it == prefs.motionSaver }) { on ->
                BandService.instance?.setMotionSaver(on) ?: run { prefs.motionSaver = on }
            },
        ))
        battery.addView(option(
            "While charging",
            "Rest: controls off and the band quiet on the charger, back within 20 s of lifting it",
            choices(listOf("Rest" to "rest", "Stay on" to "stay"), { it == prefs.whileCharging }) { prefs.whileCharging = it },
        ))
        val slot = Bands.selected(this)
        battery.addView(option("Band battery use", BatteryLog.summary(this, slot), pill("Reset") {
            BatteryLog.clear(this, slot)
            render()
        }.first))

        notices.removeAllViews()
        for (notice in Notice.entries) notices.addView(option(
            notice.label,
            notice.hint,
            choices(listOf("Off" to false, "On" to true), { it == notice.on(this) }) { on ->
                notice.set(this, on)
                if (!on) Alerts.clear(this, notice)
            },
        ))

        look.removeAllViews()
        val current = AppIcons.current(this)
        look.addView(option("App icon", null, row(gap = 18f).apply {
            for (icon in AppIcons.all) addView(column(gap = 6f).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                val chosen = icon === current
                addView(ImageView(context).apply {
                    setImageResource(icon.mark)
                    layoutParams = LinearLayout.LayoutParams(dpi(52f), dpi(52f))
                    alpha = if (chosen) 1f else .45f
                })
                addView(Cb.text(context, 12f, if (chosen) R.font.geist_semibold else R.font.geist_regular, if (chosen) Cb.INK_900 else Cb.INK_500).apply {
                    text = icon.label
                })
                isClickable = true
                contentDescription = icon.label + if (chosen) ", chosen" else ""
                setOnClickListener {
                    if (!chosen) {
                        AppIcons.set(context, icon)
                        render()
                    }
                }
            })
        }))
        look.addView(option(
            "Band colour",
            "For the band on Home",
            choices(listOf("Black" to "black", "Sand" to "sand"), { it == prefs.bandColor }) { prefs.bandColor = it },
        ))
    }

    /** An option: its title, at most one quiet line, then its control. */
    private fun option(title: String, hint: String?, control: android.view.View) = column(gap = 8f).apply {
        addView(Cb.text(context, 15f, R.font.geist_medium, Cb.INK_900).apply { text = title })
        if (hint != null) addView(Cb.text(context, 13f, color = Cb.INK_500).apply {
            text = hint
            setLineSpacing(0f, 1.25f)
        })
        addView(control, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    /** A segmented control over [values], the [chosen] one ink-filled; picking one runs [pick] and redraws. */
    private fun <T> choices(values: List<Pair<String, T>>, chosen: (T) -> Boolean, pick: (T) -> Unit): LinearLayout {
        val segments = values.map { (label, value) ->
            segment(label) {
                if (!chosen(value)) {
                    pick(value)
                    render()
                }
            }.also { markSegment(it, chosen(value)) }
        }
        return segmented(*segments.toTypedArray())
    }
}
