package dev.kb896.airgestures

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * The live log: connection, claim and gesture lines, newest on top, in a box of its own that
 * scrolls inside the screen (the page itself stays put).
 */
class ActivityLogActivity : Screen() {
    private val watch: (BandService.State) -> Unit = { state ->
        lines.text = state.log.asReversed().joinToString("\n").ifEmpty { "Nothing yet." }
    }
    private lateinit var lines: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lines = Cb.text(this, 12f, R.font.geist_mono_regular, Cb.INK_500).apply {
            setLineSpacing(0f, 1.35f)
            setTextIsSelectable(true)
        }
        val box = ScrollView(this).apply {
            addView(lines)
            isVerticalScrollBarEnabled = true
            scrollBarStyle = android.view.View.SCROLLBARS_INSIDE_INSET
            background = Cb.hairlineCard(context, 22f)
            setPadding(dpi(16f), dpi(14f), dpi(16f), dpi(14f))
            clipToPadding = false
        }
        show(pageColumn().apply {
            addView(caption("Newest first"))
            // About two thirds of the screen: room for the title above, and the box never runs off it.
            addView(box, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (resources.displayMetrics.heightPixels * .68f).toInt()))
        }, title = "Activity")
    }

    override fun onResume() {
        super.onResume()
        BandService.state.observe(watch)
    }

    override fun onPause() {
        BandService.state.remove(watch)
        super.onPause()
    }
}
