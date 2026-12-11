package dev.kb896.airgestures

import android.os.Bundle
import android.widget.LinearLayout

/**
 * BandDroid: Mouse mode. What each gesture does while the mouse is on, in every profile: a mouse
 * action (at the cursor), any other action, As usual (what it does in your profile) or Nothing.
 * While it's on, the pinch dials, drags and Draw are off, so a held pinch is the mouse's.
 */
class MouseLayerActivity : GestureScreen() {
    private lateinit var rows: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        rows = column()
        show(pageColumn().apply {
            addView(Cb.text(context, 13f, color = Cb.INK_500).apply {
                text = "While the mouse is on, in every profile. As usual keeps what the gesture does in your profile: " +
                    "leave the one that turns the mouse off As usual. Pinch dials, drags and Draw are off while it's on."
                setLineSpacing(0f, 1.3f)
            })
            addView(card(null, rows))
        }, title = "Mouse mode")
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun render() {
        rows.removeAllViews()
        val prefs = Prefs(this)
        rows.addView(column(gap = 14f).apply {
            for (part in Part.entries) {
                addView(Cb.label(context, part.label))
                addView(column(gap = 4f).apply {
                    for (gesture in Gesture.entries.filter { it.part == part && !it.drag }) {
                        val id = prefs.mouseActionId(gesture)
                        val plain = id == Mappings.AS_USUAL || id == Mappings.NOTHING
                        val icon = if (plain) R.drawable.ic_minus else Action.of(id).icon
                        addView(gestureRow(icon, gesture.short, label(id, calls = true), plain) {
                            pickAction(gesture.label, prefs.mouseActionId(gesture), mouse = true) { chosen ->
                                prefs.setMouseAction(gesture, chosen)
                                BandService.instance?.remap()
                                render()
                            }
                        })
                    }
                })
            }
        })
    }
}
