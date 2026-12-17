package dev.kb896.airgestures

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView

/**
 * BandDroid 0.11, "Fringe Glass": the red/blue fringe and the pieces that carry it. The fringe is
 * only on what is selected (a segment, a chip, a toggle, a solid button, the active tab) and on
 * one hero number or title per screen.
 */
object Fringe {
    /** The fringe of a rounded shape: a red copy [offset] to the left and a blue one to the right. */
    fun drawEdges(canvas: Canvas, shape: RectF, radius: Float, offset: Float, paint: Paint, strength: Float = 1f) {
        paint.style = Paint.Style.FILL
        for ((color, dx) in listOf(Cb.FRINGE_RED to -offset, Cb.FRINGE_BLUE to offset)) {
            paint.color = color
            paint.alpha = (android.graphics.Color.alpha(color) * strength).toInt()
            canvas.save()
            canvas.translate(dx, 0f)
            canvas.drawRoundRect(shape, radius, radius, paint)
            canvas.restore()
        }
    }
}

/**
 * A filled rounded shape, with the fringe when [fringe] (a selected segment or chip, an on toggle).
 * Drawn inset 2 dp left and right so the fringe stays in the bounds.
 */
class FringeDrawable(context: Context, private val radiusDp: Float, private val fill: Int, private val fringe: Boolean = true) : Drawable() {
    private val density = context.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shape = RectF()

    override fun draw(canvas: Canvas) {
        shape.set(bounds)
        shape.inset(2 * density, 0f)
        val radius = minOf(radiusDp * density, shape.height() / 2)
        if (fringe) Fringe.drawEdges(canvas, shape, radius, 2 * density, paint)
        paint.color = fill
        canvas.drawRoundRect(shape, radius, radius, paint)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * Text with the fringe: the same layout drawn 1.5 dp to the left in red and 1.5 dp to the right in
 * blue, under the text itself. For a hero number or a tab's title (top or centred gravity).
 */
class FringeText(context: Context) : TextView(context) {
    /** How far the red and blue copies sit to either side, in dp (0: plain text). */
    var fringeDp = 1.5f
        set(value) {
            field = value
            invalidate()
        }
    private val offset get() = fringeDp * resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        val layout = layout
        if (layout != null && fringeDp > 0f) {
            val box = height - extendedPaddingTop - extendedPaddingBottom
            val vertical = when (gravity and Gravity.VERTICAL_GRAVITY_MASK) {
                Gravity.CENTER_VERTICAL -> (box - layout.height) / 2
                Gravity.BOTTOM -> box - layout.height
                else -> 0
            }.coerceAtLeast(0)
            val paint = paint
            val color = paint.color
            for ((fringe, dx) in listOf(Cb.FRINGE_RED to -offset, Cb.FRINGE_BLUE to offset)) {
                paint.color = fringe
                canvas.save()
                canvas.translate(compoundPaddingLeft + dx - scrollX, (extendedPaddingTop + vertical).toFloat())
                layout.draw(canvas)
                canvas.restore()
            }
            paint.color = color
        }
        super.onDraw(canvas)
    }
}

/** An icon with the fringe (the active tab): red and blue copies 1.2 dp to either side, under it. */
fun fringeIcon(context: Context, res: Int, sizePx: Int, color: Int, fringe: Boolean) = FrameLayout(context).apply {
    val offset = 1.2f * context.resources.displayMetrics.density
    val tints = if (fringe) listOf(Cb.FRINGE_RED to -offset, Cb.FRINGE_BLUE to offset, color to 0f) else listOf(color to 0f)
    for ((tint, dx) in tints) addView(ImageView(context).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(tint)
        translationX = dx
    }, FrameLayout.LayoutParams(sizePx, sizePx, Gravity.CENTER))
}

/**
 * An on/off switch, 46 × 28 dp: off, a dim track and a grey thumb; on, a white track with the
 * fringe and a dark thumb. A tap flips it and calls [onChange].
 */
class Toggle(context: Context, on: Boolean, private val onChange: (Boolean) -> Unit) : View(context) {
    private val density = context.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val track = RectF()
    /** 0 off … 1 on, animated. */
    private var position = if (on) 1f else 0f
    var on = on
        private set

    init {
        isClickable = true
        isFocusable = true
        contentDescription = null
        accessibilityDelegate = object : AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = android.widget.Switch::class.java.name
                info.isCheckable = true
                info.isChecked = this@Toggle.on
            }
        }
        setOnClickListener { set(!this.on, notify = true) }
    }

    /** Show [value]; [notify] also tells the owner (a tap). */
    fun set(value: Boolean, notify: Boolean = false) {
        if (value == on) return
        on = value
        ValueAnimator.ofFloat(position, if (value) 1f else 0f).apply {
            duration = Cb.DURATION
            interpolator = Cb.EASE
            addUpdateListener { position = it.animatedValue as Float; invalidate() }
            start()
        }
        if (notify) onChange(value)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        // 4 dp each side for the fringe; 44 dp tall to be easy to hit.
        setMeasuredDimension((54 * density).toInt(), (44 * density).toInt())

    override fun onDraw(canvas: Canvas) {
        val w = 46 * density
        val h = 28 * density
        track.set((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
        val r = h / 2
        if (position > 0f) Fringe.drawEdges(canvas, track, r, 2 * density, paint, position)
        paint.color = blend(Cb.TRACK_STRONG, Cb.INK_900, position)
        canvas.drawRoundRect(track, r, r, paint)
        val thumb = 22 * density / 2
        val cx = track.left + r + (w - h) * position
        paint.color = blend(Cb.INK_500, Cb.ON_INK, position)
        canvas.drawCircle(cx, track.centerY(), thumb, paint)
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int) = (((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t).toInt() shl shift
        return ch(24) or ch(16) or ch(8) or ch(0)
    }
}

/**
 * A small hand, palm on, with one finger lit (the fringe under it) and the rest dim: which
 * finger a group of gestures is about. [part] null: the whole hand dim.
 */
class FingerGlyph(context: Context, private val part: Part?) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        // Drawn on a 20 × 20 grid, scaled to the view.
        val unit = minOf(width, height) / 20f
        canvas.save()
        canvas.translate((width - 20 * unit) / 2, (height - 20 * unit) / 2)
        val dim = Cb.INK_400 and 0x00FFFFFF or 0x59000000
        val lit = Cb.INK_900
        val fringe = .7f * resources.displayMetrics.density
        fun bar(left: Float, top: Float, right: Float, bottom: Float, color: Int, glow: Boolean, angle: Float = 0f, px: Float = 0f, py: Float = 0f) {
            rect.set(left * unit, top * unit, right * unit, bottom * unit)
            val r = (right - left) * unit / 2
            canvas.save()
            if (angle != 0f) canvas.rotate(angle, px * unit, py * unit)
            if (glow) Fringe.drawEdges(canvas, rect, r, fringe, paint)
            paint.style = Paint.Style.FILL
            paint.color = color
            canvas.drawRoundRect(rect, r, r, paint)
            canvas.restore()
        }
        // Palm, then ring and pinky (never lit), then the three that have gestures.
        paint.color = dim
        rect.set(5.2f * unit, 9f * unit, 16f * unit, 19f * unit)
        canvas.drawRoundRect(rect, 3.2f * unit, 3.2f * unit, paint)
        bar(10.8f, 2.6f, 13.2f, 10.5f, dim, false)
        bar(13.6f, 4.6f, 16f, 10.5f, dim, false)
        bar(5.2f, 3f, 7.6f, 10.5f, if (part == Part.INDEX) lit else dim, part == Part.INDEX)
        bar(8f, 1.4f, 10.4f, 10.5f, if (part == Part.MIDDLE) lit else dim, part == Part.MIDDLE)
        bar(2.2f, 7.5f, 4.6f, 14.5f, if (part == Part.THUMB) lit else dim, part == Part.THUMB, -32f, 4.6f, 14.5f)
        canvas.restore()
    }
}
