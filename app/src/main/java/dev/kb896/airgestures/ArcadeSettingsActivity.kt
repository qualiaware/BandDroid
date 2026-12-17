package dev.kb896.airgestures

import android.content.res.ColorStateList
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.SeekBar

/**
 * BandDroid: Arcade › Settings. Only for the games: how players move (the forearm, or a step
 * per thumb swipe) and how far, which way is up, how strong the buzzes are, and sound.
 */
class ArcadeSettingsActivity : Screen() {
    private lateinit var page: LinearLayout
    private val settings by lazy { Arcade.Settings(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ArcadeSound.prepare(this)
        page = column(gap = 20f)
        show(pageColumn().apply { addView(page) }, title = "Arcade settings")
        render()
    }

    private fun render() {
        page.removeAllViews()
        val arm = settings.move == "arm"
        page.addView(card("Moving", column(gap = 16f).apply {
            addView(settingRow("Move with", "Your forearm, or a step per swipe", choice(listOf("Arm" to "arm", "Swipes" to "swipes"), settings.move) {
                settings.move = it
                render()
            }))
            if (arm) {
                addView(slider("Arm speed", settings.armSpeed, .5f, 2f, { "%.1f×".format(it) }) { settings.armSpeed = it })
                addView(settingRow("Up on screen", "Tip forward: like pushing a stick", choice(listOf("Raise" to "raise", "Tip forward" to "forward"), settings.up) {
                    settings.up = it
                    render()
                }))
            } else {
                addView(slider("Swipe step", settings.swipeStep, .5f, 2f, { "%.1f×".format(it) }) { settings.swipeStep = it })
            }
        }))
        page.addView(card("Feel and sound", column(gap = 16f).apply {
            addView(slider("Buzz strength", settings.buzz, .4f, 1.6f, { "${(it * 100).toInt()}%" }, onRelease = ::testBuzz) { settings.buzz = it })
            addView(slider("Sound", settings.volume, 0f, 1f, { if (it <= 0f) "Off" else "${(it * 100).toInt()}%" }, onRelease = {
                ArcadeSound.volume = settings.volume
                ArcadeSound.play("blip")
            }) { settings.volume = it })
        }))
    }

    private fun choice(options: List<Pair<String, String>>, current: String, set: (String) -> Unit): LinearLayout {
        val segments = options.map { (label, value) ->
            segment(label) { if (value != current) set(value) }.also { markSegment(it, value == current) }
        }
        return segmented(*segments.toTypedArray())
    }

    /** A labelled slider from [min] to [max], its value shown on the right. */
    private fun slider(label: String, value: Float, min: Float, max: Float, format: (Float) -> String, onRelease: (() -> Unit)? = null, set: (Float) -> Unit) =
        column(gap = 6f).apply {
            val shown = Cb.text(context, 13f, R.font.geist_mono_medium, Cb.INK_500)
            shown.text = format(value)
            addView(row(gap = 12f).apply {
                addView(Cb.label(context, label), weighted())
                addView(shown)
            })
            val steps = 30
            addView(SeekBar(context).apply {
                this.max = steps
                progress = (((value - min) / (max - min)) * steps).toInt().coerceIn(0, steps)
                progressTintList = ColorStateList.valueOf(Cb.INK_900)
                thumbTintList = ColorStateList.valueOf(Cb.INK_900)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, step: Int, fromUser: Boolean) {
                        val v = min + (max - min) * step / steps
                        shown.text = format(v)
                        if (fromUser) set(v)
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) { onRelease?.invoke() }
                })
            })
        }

    /** A buzz at the new strength on each player's band. */
    private fun testBuzz() {
        val service = BandService.instance ?: return
        val wire = Arcade.scaled(Arcade.Buzzes.HIT, settings.buzz)
        for (player in 0..1) (Arcade.seat(this, player) as? Arcade.Seat.Band)?.let { service.arcadeBuzz(it.slot, wire) }
    }
}
