package dev.kb896.airgestures

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** The runtime permissions' request code. */
const val PERMISSIONS = 1

private const val LIGHT_BARS =
    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS

/**
 * Every screen in the CargoBolt soft-UI language: the page tone, light system bars, a
 * page that scrolls inside them, and the shared pieces (cards, pills, the picker,
 * confirmations).
 */
abstract class Screen : Activity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        // BandDroid: this screen's light or dark, before anything is built with the palette.
        Cb.screenDark = Cb.isNight(resources.configuration)
        super.onCreate(savedInstanceState)
    }

    fun dp(value: Float) = Cb.dp(this, value)
    fun dpi(value: Float) = dp(value).toInt()

    override fun onResume() {
        super.onResume()
        // The phone permission may have been granted in system settings meanwhile.
        BandService.instance?.watchCalls()
        // Bluetooth or a permission may have changed while the band was off: the widget follows.
        Surfaces.refresh(this)
    }

    /** A page's column: 16 dp at the sides, 12 between blocks, [bottom] dp of room under the last card. */
    fun pageColumn(bottom: Float = 24f) = column(gap = 12f).apply {
        setPadding(dpi(16f), dpi(8f), dpi(16f), dpi(bottom))
    }

    /** The tab this screen is, when it's one of the four (no back button, the tab bar at the bottom). */
    var tab: Tab? = null
        private set

    /**
     * Shows a tab's [page]: its [title] large on top (with [action] at the right, such as a gear),
     * the page scrolling inside the system bars, and the floating tab bar over its bottom.
     */
    fun showTab(page: LinearLayout, tab: Tab, title: String, action: View? = null) {
        this.tab = tab
        window.decorView.setBackgroundColor(Cb.PAGE)
        window.insetsController?.setSystemBarsAppearance(if (Cb.dark) 0 else LIGHT_BARS, LIGHT_BARS)
        page.addView(row(gap = 8f).apply {
            minimumHeight = dpi(48f)
            titleView = FringeText(context).apply {
                fringeDp = 1f
                typeface = Cb.font(context, R.font.geist_semibold)
                textSize = 28f
                setTextColor(Cb.INK_900)
                letterSpacing = -.01f
                includeFontPadding = false
                text = title
            }
            addView(titleView, weighted())
            if (action != null) addView(action)
        }, 0)
        val bar = tabBar(tab)
        val scroll = ScrollView(this).apply {
            addView(page)
            clipToPadding = false
        }
        setContentView(FrameLayout(this).apply {
            addView(scroll)
            addView(bar, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dpi(64f), Gravity.BOTTOM))
            setOnApplyWindowInsetsListener { _, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                // The page scrolls under the floating bar; its last card clears it.
                scroll.setPadding(bars.left, bars.top, bars.right, bars.bottom + dpi(64f + 14f + 8f))
                (bar.layoutParams as FrameLayout.LayoutParams).setMargins(bars.left + dpi(12f), 0, bars.right + dpi(12f), bars.bottom + dpi(14f))
                bar.requestLayout()
                insets
            }
        })
    }

    /** A round icon button for a tab's header (the Arcade's gear) or a sheet. */
    fun iconButton(res: Int, description: String, filled: Boolean = true, onClick: () -> Unit) = FrameLayout(this).apply {
        addView(icon(res, 20f, Cb.INK_900), FrameLayout.LayoutParams(dpi(20f), dpi(20f), Gravity.CENTER))
        layoutParams = LinearLayout.LayoutParams(dpi(44f), dpi(44f))
        if (filled) background = GradientDrawable().apply {
            cornerRadius = dp(22f)
            setColor(Cb.TRACK)
            setStroke(maxOf(1, dpi(1f)), Cb.HAIRLINE)
        }
        foreground = ripple(22f)
        contentDescription = description
        isClickable = true
        setOnClickListener { onClick() }
    }

    /** The floating bar of the four tabs, [current] lit with the fringe. */
    private fun tabBar(current: Tab) = row().apply {
        background = GradientDrawable().apply {
            cornerRadius = dp(22f)
            setColor(Cb.BAR)
            setStroke(maxOf(1, dpi(1f)), Cb.HAIRLINE)
        }
        elevation = dp(8f)
        setPadding(dpi(6f), 0, dpi(6f), 0)
        for (each in Tab.entries) {
            val on = each == current
            addView(column(gap = 4f).apply {
                gravity = Gravity.CENTER
                addView(fringeIcon(context, each.icon, dpi(22f), if (on) Cb.INK_900 else Cb.INK_400, on),
                    LinearLayout.LayoutParams(dpi(28f), dpi(22f)))
                addView(Cb.text(context, 11f, if (on) R.font.geist_semibold else R.font.geist_medium, if (on) Cb.INK_900 else Cb.INK_400).apply {
                    text = each.label
                    gravity = Gravity.CENTER
                })
                isClickable = true
                background = ripple(18f)
                contentDescription = each.label
                isSelected = on
                setOnClickListener { goTab(each) }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        }
    }

    /**
     * Moves to another tab. Home stays at the bottom of the stack and holds at most one other tab
     * above it, so Back from any tab goes Home and Back from Home leaves the app.
     */
    @Suppress("DEPRECATION")
    fun goTab(to: Tab) {
        if (to == tab) return
        if (to == Tab.HOME) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        } else {
            startActivity(Intent(this, to.screen))
        }
        if (tab != null && tab != Tab.HOME) finish()
        overridePendingTransition(0, 0)
    }

    /**
     * Shows [page] scrolling inside the system bars (edge-to-edge is enforced from API 35),
     * with a back row on top when it has a [title], and [floating] pinned bottom-right.
     */
    fun show(page: LinearLayout, title: String? = null, floating: View? = null) {
        tab = null
        window.decorView.setBackgroundColor(Cb.PAGE)
        // BandDroid: light bars on the light page only (dark mode gets light icons).
        window.insetsController?.setSystemBarsAppearance(if (Cb.dark) 0 else LIGHT_BARS, LIGHT_BARS)
        if (title != null) page.addView(titleRow(title), 0)
        val scroll = ScrollView(this).apply {
            addView(page)
            clipToPadding = true
        }
        setContentView(FrameLayout(this).apply {
            addView(scroll)
            if (floating != null) addView(floating, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END,
            ))
            setOnApplyWindowInsetsListener { _, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                scroll.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                if (floating != null) {
                    (floating.layoutParams as FrameLayout.LayoutParams).setMargins(0, 0, bars.right + dpi(16f), bars.bottom + dpi(16f))
                    floating.requestLayout()
                }
                insets
            }
        })
    }

    /** A sub-screen's top: back, then its title in the wordmark's type. */
    private fun titleRow(title: String) = row(gap = 4f).apply {
        minimumHeight = dpi(48f)
        // The back arrow sits in the screen's 16 dp margin.
        (this as LinearLayout).setPadding(-dpi(10f), 0, 0, 0)
        addView(FrameLayout(context).apply {
            addView(icon(R.drawable.ic_arrow_left, 22f), FrameLayout.LayoutParams(dpi(22f), dpi(22f), Gravity.CENTER))
            layoutParams = LinearLayout.LayoutParams(dpi(44f), dpi(44f))
            contentDescription = "Back"
            isClickable = true
            background = ripple(999f)
            setOnClickListener { finish() }
        })
        titleView = Cb.text(context, 22f, R.font.geist_semibold, Cb.INK_900, -.01f).apply {
            text = title
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        // The title takes its own width, so an edit button can sit right after it.
        addView(titleView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT).apply { weight = 0f; width = LinearLayout.LayoutParams.WRAP_CONTENT })
        titleRow = this
    }

    private var titleRow: LinearLayout? = null

    /** A small button right after the title (a profile's rename), before the rest of the row. */
    fun titleButton(iconRes: Int, description: String, onClick: () -> Unit) {
        val row = titleRow ?: return
        row.addView(FrameLayout(this).apply {
            addView(icon(iconRes, 18f, Cb.INK_500), FrameLayout.LayoutParams(dpi(18f), dpi(18f), Gravity.CENTER))
            layoutParams = LinearLayout.LayoutParams(dpi(36f), dpi(36f))
            contentDescription = description
            isClickable = true
            background = ripple(999f)
            setOnClickListener { onClick() }
        })
    }

    /** A screen about one band: with two, its title says which. */
    fun bandTitle(title: String) = if (Bands.two(this)) "$title · ${Bands.name(this, Bands.selected(this))}" else title

    /** A sub-screen's title, to change it later (a renamed profile). */
    var titleView: TextView? = null
        private set

    inline fun <reified T : Activity> open() = startActivity(Intent(this, T::class.java))

    /** The pressed state of a tappable row: a quiet ink ripple inside rounded corners. */
    fun ripple(radius: Float = 10f) = RippleDrawable(
        ColorStateList.valueOf(if (Cb.dark) 0x1FFFFFFF else 0x14111214), null, GradientDrawable().apply { setColor(-1); cornerRadius = dp(radius) },
    )

    /**
     * A row that opens another screen: a lead icon in its box, the label, a quiet [detail] or a
     * WARN [badge], the coral [count] of paused actions (when there are any), chevron.
     */
    fun navRow(iconRes: Int, label: String, badge: String? = null, detail: String? = null, count: Int = 0, onClick: () -> Unit) = row(gap = 12f).apply {
        minimumHeight = dpi(54f)
        setPadding(0, dpi(8f), 0, dpi(8f))
        addView(leadIcon(iconRes))
        // A short detail ("GitHub", "4 left") keeps its line and the label takes the rest; a long one
        // (a band control limited to palm positions) wraps beside a label capped at 3/5 of the screen.
        val short = (detail?.length ?: 0) <= 14
        addView(Cb.text(context, 16f, color = Cb.INK_900).apply {
            text = label
            isSingleLine = true
            // A label longer than its room ends in "…" rather than pushing the detail off.
            ellipsize = android.text.TextUtils.TruncateAt.END
            if (!short) maxWidth = resources.displayMetrics.widthPixels * 3 / 5
        }, if (short) weighted() else LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        addView(Cb.text(context, 14f, color = Cb.INK_500).apply {
            text = detail.orEmpty()
            if (short) isSingleLine = true else maxLines = 3
            gravity = Gravity.END
        }, if (short) LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT) else weighted())
        if (badge != null) addView(Cb.chip(context, Cb.Signal.WARN, badge))
        if (count > 0) addView(Cb.count(context, count))
        addView(icon(R.drawable.ic_chevron_right, 16f, Cb.INK_400))
        isClickable = true
        background = ripple()
        setOnClickListener { onClick() }
    }

    /** A row's lead icon: 18 dp in a 34 dp box with 11 dp corners. */
    fun leadIcon(iconRes: Int, tint: Int = Cb.INK_900) = FrameLayout(this).apply {
        background = GradientDrawable().apply {
            cornerRadius = dp(11f)
            setColor(Cb.TRACK)
        }
        addView(icon(iconRes, 18f, tint), FrameLayout.LayoutParams(dpi(18f), dpi(18f), Gravity.CENTER))
        layoutParams = LinearLayout.LayoutParams(dpi(34f), dpi(34f))
    }

    /** A row with a title, at most one quiet line, and an on/off [Toggle] at the right. */
    fun toggleRow(label: String, detail: String?, on: Boolean, iconRes: Int? = null, onChange: (Boolean) -> Unit) = row(gap = 12f).apply {
        minimumHeight = dpi(54f)
        setPadding(0, dpi(6f), 0, dpi(6f))
        if (iconRes != null) addView(leadIcon(iconRes))
        addView(column(gap = 2f).apply {
            addView(Cb.text(context, 16f, color = Cb.INK_900).apply { text = label })
            if (detail != null) addView(Cb.text(context, 13f, color = Cb.INK_500).apply {
                text = detail
                setLineSpacing(0f, 1.2f)
            })
        }, weighted())
        val toggle = Toggle(context, on, onChange).apply { contentDescription = label }
        addView(toggle)
        // The whole row flips it.
        isClickable = true
        background = ripple()
        setOnClickListener { toggle.set(!toggle.on, notify = true) }
    }

    /** A problem worth fixing: one amber line, with the button that fixes it when there is one. */
    fun warnLine(text: String, button: String? = null, onFix: (() -> Unit)? = null) = row(gap = 10f).apply {
        background = GradientDrawable().apply {
            cornerRadius = dp(16f)
            setColor((Cb.WARN and 0xFFFFFF) or 0x17000000)
            setStroke(maxOf(1, dpi(1f)), (Cb.WARN and 0xFFFFFF) or 0x4D000000)
        }
        setPadding(dpi(12f), dpi(10f), dpi(10f), dpi(10f))
        addView(icon(R.drawable.ic_circle_alert, 18f, Cb.WARN))
        addView(Cb.text(context, 13f, color = Cb.INK_900).apply {
            this.text = text
            setLineSpacing(0f, 1.25f)
        }, weighted())
        if (button != null && onFix != null) addView(pill(button) { onFix() }.first)
    }

    /** A caption over a group: Geist Mono caps, with room for a [right] word (a count). */
    /** A finger's group heading: the hand with that finger lit, and its name. */
    fun partCaption(part: Part) = row(gap = 8f).apply {
        setPadding(dpi(2f), 0, dpi(2f), 0)
        addView(FingerGlyph(context, part), LinearLayout.LayoutParams(dpi(18f), dpi(18f)))
        addView(Cb.label(context, part.label), weighted())
    }

    fun caption(text: String, right: String? = null) = row().apply {
        setPadding(dpi(2f), dpi(6f), dpi(2f), 0)
        addView(Cb.label(context, text), weighted())
        if (right != null) addView(Cb.label(context, right))
    }

    /** A column of rows with a hairline between each (the inside of a list card). */
    fun list() = column().apply {
        showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
        dividerDrawable = GradientDrawable().apply {
            setColor(Cb.DIVIDER)
            setSize(1, maxOf(1, dpi(1f)))
        }
    }

    /** A card; [title] null for a sub-screen's single card under its own title. */
    fun card(title: String?, content: View): LinearLayout {
        val glass = column(gap = 12f).apply {
            background = Cb.hairlineCard(context)
            setPadding(dpi(16f), dpi(10f), dpi(16f), dpi(12f))
            addView(content)
        }
        if (title == null) return glass
        // A titled card: the title is the caption above the glass.
        return column(gap = 8f).apply {
            addView(caption(title))
            addView(glass)
        }
    }

    /** A quiet line of explanation under or between cards. */
    fun note(text: String) = Cb.text(this, 13f, color = Cb.INK_500).apply {
        this.text = text
        setLineSpacing(0f, 1.3f)
    }

    /** A segmented control's segment, active (ink-filled, selected) or not. */
    fun markSegment(view: TextView, active: Boolean) {
        view.setTextColor(if (active) Cb.ON_INK else Cb.INK_500)
        view.background = if (active) FringeDrawable(this, 999f, Cb.INK_900) else null
        view.isSelected = active
    }

    /** A coral PAUSED chip: an action a band control holds back. */
    fun pausedChip() = Cb.chip(this, Cb.Signal.STOP, "Paused")

    /** A coral WILL PAUSE chip: what moving a band control would hold back. */
    fun willPauseChip() = Cb.chip(this, Cb.Signal.STOP, "Will pause")

    /** A hairline card: [chip] and [text] in a row, then a [link] pill under it (mockup 6). */
    fun banner(chip: View, text: String, link: String?, onLink: () -> Unit) = column(gap = 10f).apply {
        background = Cb.hairlineCard(context)
        setPadding(dpi(14f), dpi(12f), dpi(14f), dpi(12f))
        addView(row(gap = 10f).apply {
            gravity = Gravity.TOP
            addView(chip)
            addView(Cb.text(context, 14f, color = Cb.INK_700).apply {
                this.text = text
                setLineSpacing(0f, 1.3f)
            }, weighted())
        })
        if (link != null) addView(row().apply { addView(pill(link) { onLink() }.first) })
    }

    fun log(line: String) = BandService.log(line)

    /** The band needs Bluetooth: say so and offer Android's own prompt to switch it on. */
    fun askForBluetooth() = confirm(
        "Bluetooth is off",
        "The band connects over Bluetooth. Turn it on to use the band.",
        "Turn on",
    ) {
        val settings = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        // The system's prompt needs the Bluetooth permission; without it, the settings page.
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            startActivity(settings)
        } else {
            runCatching { startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }.onFailure { startActivity(settings) }
        }
    }

    /** Asks before stopping a claim in progress. */
    fun stopClaim() = confirm("Stop claiming?", "The claim stops here. If the band already accepted this phone, its key is kept.", "Stop") {
        BandClaim.cancel()
    }

    // ---- layout pieces ----

    fun column(gap: Float = 0f) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        if (gap > 0) {
            showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
            dividerDrawable = GradientDrawable().apply { setSize(1, dpi(gap)) }
        }
    }

    fun row(gap: Float = 0f) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        if (gap > 0) {
            showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
            dividerDrawable = GradientDrawable().apply { setSize(dpi(gap), 1) }
        }
    }

    /** A [row] while its children fit side by side, else a [column] (a narrow phone, large text). */
    fun rowOrColumn(gap: Float = 0f): LinearLayout = object : LinearLayout(this) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                val shown = (0 until childCount).map(::getChildAt).filter { it.visibility != GONE }
                val any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                val wanted = shown.sumOf { it.measure(any, any); it.measuredWidth } + dpi(gap) * (shown.size - 1).coerceAtLeast(0)
                orientation = if (wanted <= MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight) HORIZONTAL else VERTICAL
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }.apply {
        gravity = Gravity.CENTER_VERTICAL
        if (gap > 0) {
            showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
            dividerDrawable = GradientDrawable().apply { setSize(dpi(gap), dpi(gap)) }
        }
    }

    fun weighted() = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

    fun icon(res: Int, size: Float = 16f, color: Int = Cb.INK_900) = ImageView(this).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(color)
        layoutParams = LinearLayout.LayoutParams(dpi(size), dpi(size))
    }

    /** A pill that sits on the page and presses into it; `latched` keeps it pushed. */
    @SuppressLint("ClickableViewAccessibility")
    fun pill(text: String, iconRes: Int? = null, solid: Boolean = false, onClick: () -> Unit): Pair<TextView, NeuDrawable> {
        val shape = NeuDrawable(this, 999f, fill = if (solid) Cb.INK_900 else 0, solid = solid, soft = false)
        val ink = if (solid) Cb.ON_INK else Cb.INK_900
        val view = Cb.text(this, 14f, R.font.geist_medium, ink, -.005f).apply {
            this.text = text
            isSingleLine = true
            gravity = Gravity.CENTER
            background = shape
            val m = shape.margin
            minHeight = dpi(40f)
            setPadding(m + dpi(16f), m + dpi(9f), m + dpi(16f), m + dpi(9f))
            if (iconRes != null) {
                val drawable = context.getDrawable(iconRes)!!.mutate().apply {
                    setBounds(0, 0, dpi(16f), dpi(16f))
                    setTint(ink)
                }
                setCompoundDrawables(drawable, null, null, null)
                compoundDrawablePadding = dpi(8f)
            }
            setOnTouchListener { view, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> view.animate().scaleX(.985f).scaleY(.985f).setDuration(Cb.DURATION).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        view.animate().scaleX(1f).scaleY(1f).setDuration(Cb.DURATION).start()
                }
                false
            }
            setOnClickListener { onClick() }
        }
        return view to shape
    }

    /** Segmented control: an ink-filled active pill on a pushed track. */
    fun segment(text: String, onClick: () -> Unit) = Cb.text(this, 14f, R.font.geist_medium, Cb.INK_500).apply {
        this.text = text
        gravity = Gravity.CENTER
        isSingleLine = true
        minHeight = dpi(38f)
        setPadding(dpi(12f), dpi(8f), dpi(12f), dpi(8f))
        isClickable = true
        setOnClickListener { onClick() }
    }

    /** Segmented control: equal segments on a faint round track, the chosen one white with the fringe. */
    fun segmented(vararg segments: TextView) = row(gap = 4f).apply {
        background = GradientDrawable().apply {
            cornerRadius = dp(999f)
            setColor(Cb.TRACK)
        }
        setPadding(dpi(4f), dpi(4f), dpi(4f), dpi(4f))
        // Each keeps its own width and shares what is left, so a long label isn't cut to an even split.
        segments.forEach { addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)) }
    }

    /** An on/off switch ([Toggle]); [set] runs only on a change. */
    fun onOff(on: Boolean, set: (Boolean) -> Unit): View = Toggle(this, on) { set(it) }

    /** A setting: its label and a line of detail on the left, the control on the right. */
    fun settingRow(label: String, detail: String, control: View): LinearLayout {
        val text = column(gap = 2f).apply {
            addView(Cb.text(context, 16f, color = Cb.INK_900).apply { text = label })
            if (detail.isNotEmpty()) addView(Cb.text(context, 13f, color = Cb.INK_500).apply {
                text = detail
                setLineSpacing(0f, 1.2f)
            })
        }
        // A switch sits at the right; anything wider (a segmented choice) goes under the label, full width.
        if (control !is Toggle) return column(gap = 10f).apply {
            setPadding(0, dpi(8f), 0, dpi(8f))
            addView(text)
            addView(control, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        return row(gap = 12f).apply {
            minimumHeight = dpi(54f)
            addView(text, weighted())
            addView(control)
        }
    }

    /** One line in the picker: a Lucide icon (tinted) or an app's own icon (as is), and a quiet [detail] on the right. */
    class Option(
        val label: String,
        val selected: Boolean,
        val iconRes: Int = 0,
        val image: android.graphics.drawable.Drawable? = null,
        val detail: String? = null,
    )

    /** The picker: a bottom sheet of options, the chosen one marked; [note] under the list. */
    fun choose(title: String, options: List<Option>, heading: String = "Gesture", note: String? = null, onChoice: (Int) -> Unit): android.app.Dialog {
        val list = column(gap = 2f)
        val body = column(gap = 12f).apply {
            addView(Cb.label(context, heading))
            addView(Cb.text(context, 20f, R.font.geist_semibold, Cb.INK_900, -.01f).apply { text = title })
            // Long lists (the actions, the apps) scroll inside the sheet.
            addView(object : ScrollView(context) {
                override fun onMeasure(widthSpec: Int, heightSpec: Int) {
                    val most = (resources.displayMetrics.heightPixels * .6f).toInt()
                    super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(most, MeasureSpec.AT_MOST))
                }
            }.apply {
                isVerticalScrollBarEnabled = false
                // Rows cut by the scroll's edge fade out instead.
                isVerticalFadingEdgeEnabled = true
                setFadingEdgeLength(dpi(24f))
                addView(list)
            })
            if (note != null) {
                addView(Cb.text(context, 13f, color = Cb.INK_500).apply {
                    text = note
                    setLineSpacing(0f, 1.3f)
                })
            }
        }
        val dialog = bottomSheet(body)
        options.forEachIndexed { index, option ->
            val selected = option.selected
            list.addView(row(gap = 12f).apply {
                minimumHeight = dpi(50f)
                setPadding(dpi(12f), dpi(10f), dpi(12f), dpi(10f))
                if (option.image != null) {
                    addView(ImageView(context).apply {
                        setImageDrawable(option.image)
                        layoutParams = LinearLayout.LayoutParams(dpi(24f), dpi(24f))
                    })
                } else if (option.iconRes != 0) {
                    addView(icon(option.iconRes, 18f))
                }
                addView(Cb.text(context, 16f, if (selected) R.font.geist_semibold else R.font.geist_regular, Cb.INK_900).apply {
                    text = option.label
                    isSingleLine = true
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }, weighted())
                if (option.detail != null) addView(Cb.text(context, 13f, color = Cb.INK_500).apply { text = option.detail })
                if (selected) addView(icon(R.drawable.ic_check, 18f))
                background = if (selected) GradientDrawable().apply {
                    cornerRadius = dp(14f)
                    setColor(Cb.TRACK)
                } else ripple(14f)
                isClickable = true
                // Dismissed first, so a choice that opens another picker isn't stacked on this one.
                setOnClickListener {
                    dialog.dismiss()
                    onChoice(index)
                }
            })
        }
        dialog.show()
        return dialog
    }

    /**
     * A bottom sheet holding [body]: #121218 with 28 dp top corners and a grab handle, over the
     * dimmed screen. A tap above it closes it. Not shown yet: call show().
     */
    fun bottomSheet(body: View): android.app.Dialog {
        val dialog = android.app.Dialog(this)
        val sheet = column(gap = 14f).apply {
            background = GradientDrawable().apply {
                val r = dp(28f)
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setColor(Cb.SHEET)
            }
            elevation = dp(24f)
            addView(FrameLayout(context).apply {
                addView(View(context).apply {
                    background = GradientDrawable().apply {
                        cornerRadius = dp(2f)
                        setColor(Cb.INK_300)
                    }
                }, FrameLayout.LayoutParams(dpi(36f), dpi(4f), Gravity.CENTER))
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpi(12f)))
            addView(body)
            // The sheet takes its own taps, so they don't reach the scrim.
            isClickable = true
        }
        dialog.setContentView(FrameLayout(this).apply {
            setOnApplyWindowInsetsListener { _, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                setPadding(bars.left, bars.top + dpi(24f), bars.right, 0)
                sheet.setPadding(dpi(18f), dpi(8f), dpi(18f), bars.bottom + dpi(18f))
                insets
            }
            setOnClickListener { dialog.cancel() }
            addView(sheet, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        })
        sheetWindow(dialog)
        return dialog
    }

    /** A sheet's window: the whole screen under the system bars, dimmed, with no frame of its own. */
    @Suppress("DEPRECATION")
    private fun sheetWindow(dialog: android.app.Dialog) = dialog.window?.apply {
        setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0))
        setDimAmount(.6f)
        setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
        setDecorFitsSystemWindows(false)
        // Over the navigation bar too, drawing its (transparent) background: otherwise the system puts a black bar there.
        addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        statusBarColor = 0
        navigationBarColor = 0
        isNavigationBarContrastEnforced = false
        setWindowAnimations(android.R.style.Animation_InputMethod)
    }

    /** A confirmation in the picker's style: title, body, Cancel and the action. */
    fun confirm(title: String, body: String, action: String, onConfirm: () -> Unit) =
        sheet(title, Cb.text(this, 14f, color = Cb.INK_500).apply { text = body; setLineSpacing(0f, 1.3f) }, action) {
            onConfirm()
            true
        }

    /** Ask for a line of text (a profile's name): the field starts with [initial]; [note] under it. */
    fun ask(title: String, initial: String, action: String, note: String? = null, onDone: (String) -> Unit) {
        val field = android.widget.EditText(this).apply {
            setText(initial)
            setSelection(initial.length)
            isSingleLine = true
            textSize = 16f
            typeface = Cb.font(context, R.font.geist_medium)
            setTextColor(Cb.INK_900)
            background = Cb.hairlineCard(context, 14f)
            setPadding(dpi(14f), dpi(12f), dpi(14f), dpi(12f))
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
        }
        val body = if (note == null) field else column(gap = 10f).apply {
            addView(field)
            addView(this@Screen.note(note))
        }
        val dialog = sheet(title, body, action) {
            onDone(field.text.toString())
            true
        }
        field.setOnEditorActionListener { _, _, _ ->
            onDone(field.text.toString())
            dialog.dismiss()
            true
        }
        field.requestFocus()
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    }

    /** A modal sheet in the picker's style: title, [body], Cancel (unless [cancel] is off) and [action]. */
    /** [withAction] gets the action button once it's made (to hold it until the body allows). */
    fun sheet(
        title: String,
        body: View,
        action: String,
        cancel: Boolean = true,
        withAction: (TextView) -> Unit = {},
        onAction: () -> Boolean,
    ): android.app.Dialog {
        lateinit var dialog: android.app.Dialog
        val content = column(gap = 14f).apply {
            addView(Cb.text(context, 20f, R.font.geist_semibold, Cb.INK_900, -.01f).apply { text = title })
            addView(body)
            addView(row(gap = 10f).apply {
                if (cancel) addView(pill("Cancel") { dialog.dismiss() }.first, weighted())
                addView(pill(action, solid = true) { if (onAction()) dialog.dismiss() }.first.also(withAction), weighted())
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        dialog = bottomSheet(content)
        dialog.show()
        return dialog
    }
}

/** The four tabs, each its own screen. */
enum class Tab(val label: String, val icon: Int, val screen: Class<out Activity>) {
    HOME("Home", R.drawable.ic_house, MainActivity::class.java),
    GESTURES("Gestures", R.drawable.ic_hand, GesturesActivity::class.java),
    ARCADE("Arcade", R.drawable.ic_gamepad, ArcadeActivity::class.java),
    SETTINGS("Settings", R.drawable.ic_sliders, SettingsActivity::class.java),
}
