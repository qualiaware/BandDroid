package dev.kb896.airgestures

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.animation.PathInterpolator
import android.widget.TextView

/**
 * The CargoBolt design system (~/Projects/cargobolt/design-system) for Android
 * views: a greyscale page tone that is also the light source, hairline cards,
 * soft-UI pills that sit on the page and press into it, Geist type, neon status
 * colour only on near-black chips.
 */
object Cb {
    // tokens/colors.css. BandDroid: each tone has a dark-mode twin, picked by the phone's
    // dark theme setting (read live, so a screen opened after the switch follows it).
    // Screens set [screenDark] from their own configuration, which includes BandDroid's own
    // light/dark choice (the sun/moon switch); elsewhere it's the phone's setting.
    @Volatile var screenDark: Boolean? = null
    val dark: Boolean
        get() = screenDark ?: isNight(android.content.res.Resources.getSystem().configuration)

    fun isNight(config: android.content.res.Configuration) =
        (config.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES

    /**
     * BandDroid: the sun/moon switch. Flips this app between light and dark, whatever the phone
     * uses; [followSystem] goes back to the phone's setting. Android keeps the choice and
     * recreates the open screens.
     */
    fun setNight(context: Context, night: Boolean) =
        context.getSystemService(android.app.UiModeManager::class.java).setApplicationNightMode(
            if (night) android.app.UiModeManager.MODE_NIGHT_YES else android.app.UiModeManager.MODE_NIGHT_NO,
        )

    fun followSystem(context: Context) =
        context.getSystemService(android.app.UiModeManager::class.java).setApplicationNightMode(android.app.UiModeManager.MODE_NIGHT_AUTO)

    // BandDroid 0.11: the "Fringe Glass" tokens (dark first, with a light twin). Names kept from
    // CargoBolt so every screen picks the new look up from here.
    val INK_900 get() = if (dark) 0xFFF4F4F6.toInt() else 0xFF111214.toInt()
    val INK_800 get() = if (dark) 0xFFE4E4EA.toInt() else 0xFF1E1F21.toInt()
    val INK_700 get() = if (dark) 0xFFCDCDD6.toInt() else 0xFF2A2B2E.toInt()
    /** Secondary text: details, values. */
    val INK_500 get() = if (dark) 0xFFA9A9B6.toInt() else 0xFF5C5E66.toInt()
    /** Tertiary: chevrons, times, quiet captions. */
    val INK_400 get() = if (dark) 0xFF77778A.toInt() else 0xFF85878F.toInt()
    val INK_300 get() = if (dark) 0xFF55556A.toInt() else 0xFFA3A5AD.toInt()
    /** The page behind everything. */
    val PAGE get() = if (dark) 0xFF06060C.toInt() else 0xFFF3F3F6.toInt()
    /** A bottom sheet or dialog. */
    val SHEET get() = if (dark) 0xFF121218.toInt() else 0xFFFFFFFF.toInt()
    /** A glass card's fill and border, and the line between its rows. */
    val GLASS get() = if (dark) 0x0EFFFFFF else 0xB3FFFFFF.toInt()
    val HAIRLINE get() = if (dark) 0x1CFFFFFF else 0x1A111214
    val DIVIDER get() = if (dark) 0x12FFFFFF else 0x12111214
    /** A lead icon's box, a segmented control's track, an off toggle. */
    val TRACK get() = if (dark) 0x10FFFFFF else 0x0F111214
    /** An off toggle's track. */
    val TRACK_STRONG get() = if (dark) 0x26FFFFFF else 0x24111214
    /** The floating tab bar. */
    val BAR get() = if (dark) 0xFF101016.toInt() else 0xFFFFFFFF.toInt()
    /** An opaque raised surface: under a chosen tile or a pressed outline button. */
    val RAISED get() = if (dark) 0xFF1C1C24.toInt() else 0xFFFFFFFF.toInt()
    /** An outline button's border. */
    val OUTLINE get() = if (dark) 0x59FFFFFF else 0x47111214
    /** Text on a solid fill (the white button in dark, the black one in light). */
    val ON_INK get() = if (dark) 0xFF06060C.toInt() else 0xFFFFFFFF.toInt()
    /** The fringe: red to the left, blue to the right, at 85 %, on what is selected and one hero per screen. */
    const val FRINGE_RED = 0xD9FF3B3B.toInt()
    const val FRINGE_BLUE = 0xD93B7BFF.toInt()
    /** A problem worth fixing (amber), and a destructive action. */
    const val WARN = 0xFFFFB84D.toInt()
    val STOP_TEXT get() = if (dark) 0xFFFF8A8A.toInt() else 0xFFD93B3B.toInt()
    // Kept for the screens that still draw soft shadows (the overlays over other apps).
    val NEU_LIGHT get() = if (dark) 0x12FFFFFF else 0xC7FFFFFF.toInt()
    val NEU_DARK get() = if (dark) 0x8C000000.toInt() else 0x33111214
    val SOLID_DROP get() = if (dark) 0x99000000.toInt() else 0x42111214

    /** A status: neon fill with its near-black label (never neon on the page tone). */
    enum class Signal(val fill: Int, val label: Int) {
        LIVE(0xFF4DFFA3.toInt(), 0xFF0E1A13.toInt()),
        WARN(0xFFFFC23D.toInt(), 0xFF1C1408.toInt()),
        STOP(0xFFFF5F5F.toInt(), 0xFF1E0F0E.toInt()),
        INFO(0xFF54DAFF.toInt(), 0xFF0C1620.toInt()),
        MUTE(0xFFB9BCC2.toInt(), 0xFF17181A.toInt()),
    }

    // tokens/motion.css: 140 ms controls, cubic-bezier(.2,0,0,1)
    const val DURATION = 140L
    val EASE = PathInterpolator(.2f, 0f, 0f, 1f)

    /**
     * A damped spring (overshoots about 10%, settles by the end) for the hero band.
     * CargoBolt's controls never spring; this is the one exception, on request.
     */
    val SPRING = android.animation.TimeInterpolator { t ->
        val zeta = .6f
        val omega = 12f
        val decay = kotlin.math.exp(-zeta * omega * t)
        val damped = omega * kotlin.math.sqrt(1 - zeta * zeta)
        1 - decay * (kotlin.math.cos(damped * t) + zeta * omega / damped * kotlin.math.sin(damped * t))
    }

    fun dp(context: Context, value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics)

    private val fonts = mutableMapOf<Int, Typeface>()
    fun font(context: Context, res: Int): Typeface = fonts.getOrPut(res) { context.resources.getFont(res) }

    /** A Geist text view: size in sp, tracking in em (as the tokens give it). */
    fun text(
        context: Context,
        size: Float,
        font: Int = R.font.geist_regular,
        color: Int = INK_700,
        tracking: Float = 0f,
    ) = TextView(context).apply {
        typeface = font(context, font)
        textSize = size
        setTextColor(color)
        letterSpacing = tracking
        includeFontPadding = false
    }

    /** The caption above every group and stat: Geist Mono, caps, 11 sp, 8 % tracking. */
    fun label(context: Context, text: String) =
        text(context, 11f, R.font.geist_mono_regular, INK_500, .08f).apply { this.text = text.uppercase() }

    /** Numbers a user compares: Geist Mono, tabular. */
    fun data(context: Context, size: Float = 17f) =
        text(context, size, R.font.geist_mono_medium, INK_900, 0f).apply { fontFeatureSettings = "tnum" }

    /** A glass panel: a faint fill and a hairline border, 22 dp radius. */
    fun hairlineCard(context: Context, radius: Float = 22f) = GradientDrawable().apply {
        cornerRadius = dp(context, radius)
        setStroke(maxOf(1, dp(context, 1f).toInt()), HAIRLINE)
        setColor(GLASS)
    }

    /** Status chip: a small bright plate on the grey page. */
    fun chip(context: Context, signal: Signal, text: String) = text(context, 10f, R.font.geist_semibold, signal.label, .10f).apply {
        this.text = text.uppercase()
        val h = dp(context, 10f).toInt()
        val v = dp(context, 5f).toInt()
        setPadding(h, v, h, v)
        background = GradientDrawable().apply {
            cornerRadius = dp(context, 999f)
            setColor(signal.fill)
        }
    }

    /** The coral number of paused actions (mockup 1). */
    fun count(context: Context, n: Int) = CountBadge(context, n)
}

/**
 * A button or chip shape. BandDroid 0.11 ("Fringe Glass"): an outline pill on its [fill] (the page
 * by default); [solid] fills it with [fill] and gives it the fringe, a 2 dp red edge to the left
 * and a blue one to the right. [pressed] 0…1 latches an outline shape on: a brighter fill and the
 * fringe. The shape is drawn inset by [margin] so the fringe fits in the bounds. ([soft] is kept
 * for callers; it no longer changes anything.)
 */
class NeuDrawable(
    context: Context,
    private val radiusDp: Float,
    private val fill: Int = Cb.PAGE,
    private val solid: Boolean = false,
    @Suppress("unused") private val soft: Boolean = true,
) : Drawable() {
    private val density = context.resources.displayMetrics.density
    val margin = (2 * density).toInt()
    var pressed = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidateSelf()
        }
    private var animator: ValueAnimator? = null

    private val shape = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = maxOf(1f, density)
    }

    /** Animate to off (false) or latched on (true). */
    fun press(down: Boolean) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(pressed, if (down) 1f else 0f).apply {
            duration = Cb.DURATION
            interpolator = Cb.EASE
            addUpdateListener { pressed = it.animatedValue as Float }
            start()
        }
    }

    override fun draw(canvas: Canvas) {
        shape.set(bounds)
        shape.inset(margin.toFloat(), margin.toFloat())
        val radius = minOf(radiusDp * density, shape.height() / 2)
        val fringe = if (solid) 1f else pressed
        if (fringe > 0f) {
            Fringe.drawEdges(canvas, shape, radius, 2 * density, paint, fringe)
            // A see-through fill would show the red and blue copies inside the shape: lay a raised base under it.
            if (Color.alpha(fill) < 0xFF) {
                paint.color = Cb.RAISED
                canvas.drawRoundRect(shape, radius, radius, paint)
            }
        }
        paint.color = fill
        paint.alpha = Color.alpha(fill)
        canvas.drawRoundRect(shape, radius, radius, paint)
        if (!solid) {
            if (pressed > 0f) {
                paint.color = Cb.INK_900
                paint.alpha = (0x22 * pressed).toInt()
                canvas.drawRoundRect(shape, radius, radius, paint)
            }
            stroke.color = Cb.OUTLINE
            val half = stroke.strokeWidth / 2
            canvas.drawRoundRect(shape.left + half, shape.top + half, shape.right - half, shape.bottom - half, radius, radius, stroke)
        }
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * The coral number of paused actions: just the number on a STOP plate, its digits centred on
 * their own ink (Geist's digits sit high in the line box, so the font's metrics would put them
 * off centre).
 */
class CountBadge(context: Context, count: Int) : android.view.View(context) {
    private val text = count.toString()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Cb.font(context, R.font.geist_semibold)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, context.resources.displayMetrics)
        color = Cb.Signal.STOP.label
        fontFeatureSettings = "tnum"
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Cb.Signal.STOP.fill }
    private val bounds = android.graphics.Rect().also { ink.getTextBounds(text, 0, text.length, it) }

    init {
        contentDescription = if (count == 1) "1 paused" else "$count paused"
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val size = Cb.dp(context, 20f).toInt()
        setMeasuredDimension(maxOf(size, bounds.width() + Cb.dp(context, 12f).toInt()), size)
    }

    override fun onDraw(canvas: Canvas) {
        val r = height / 2f
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, fill)
        canvas.drawText(text, width / 2f - bounds.exactCenterX(), height / 2f - bounds.exactCenterY(), ink)
    }
}
