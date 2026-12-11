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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        look = column(gap = 22f)
        gestures = column(gap = 22f)
        battery = column(gap = 22f)
        show(pageColumn().apply {
            addView(card("Gestures", gestures))
            addView(card("Battery", battery))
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

        battery.removeAllViews()
        battery.addView(option(
            "Battery saver",
            "Motion off while the controls are off. Keep your on/off gesture palm down",
            choices(listOf("Off" to false, "On" to true), { it == prefs.motionSaver }) { on ->
                BandService.instance?.setMotionSaver(on) ?: run { prefs.motionSaver = on }
            },
        ))
        val slot = Bands.selected(this)
        battery.addView(option("Band battery use", BatteryLog.summary(this, slot), pill("Reset") {
            BatteryLog.clear(this, slot)
            render()
        }.first))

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
