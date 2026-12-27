package com.iknalos.warpgo.ui

import com.iknalos.warpgo.R

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat

fun Context.dp(value: Number): Int =
    (value.toFloat() * resources.displayMetrics.density + 0.5f).toInt()

fun Context.dpf(value: Number): Float = value.toFloat() * resources.displayMetrics.density

fun Context.sp(value: Number): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value.toFloat(), resources.displayMetrics)

fun Context.color(@ColorRes id: Int): Int = ContextCompat.getColor(this, id)

/** Resolved Liquid Glass palette for the current configuration. */
class Palette(val context: Context) {
    val dark: Boolean = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    val bgTop = context.color(R.color.bg_top)
    val bgMid = context.color(R.color.bg_mid)
    val bgBottom = context.color(R.color.bg_bottom)
    val bgGlowA = context.color(R.color.bg_glow_a)
    val bgGlowB = context.color(R.color.bg_glow_b)
    val textPrimary = context.color(R.color.text_primary)
    val textSecondary = context.color(R.color.text_secondary)
    val textTertiary = context.color(R.color.text_tertiary)
    val accent = context.color(R.color.accent)
    val accentStrong = context.color(R.color.accent_strong)
    val accentSoft = context.color(R.color.accent_soft)
    val accentOn = context.color(R.color.accent_on)
    val glassTop = context.color(R.color.glass_fill_top)
    val glassBottom = context.color(R.color.glass_fill_bottom)
    val glassStroke = context.color(R.color.glass_stroke)
    val glassStrokeSoft = context.color(R.color.glass_stroke_soft)
    val glassHighlight = context.color(R.color.glass_highlight)
    val navFill = context.color(R.color.nav_fill)
    val navSelected = context.color(R.color.nav_selected)
    val success = context.color(R.color.success)
    val successSoft = context.color(R.color.success_soft)
    val warning = context.color(R.color.warning)
    val warningSoft = context.color(R.color.warning_soft)
    val danger = context.color(R.color.danger)
    val dangerSoft = context.color(R.color.danger_soft)
    val islandTop = context.color(R.color.island_fill_top)
    val islandBottom = context.color(R.color.island_fill_bottom)
    val islandStroke = context.color(R.color.island_stroke)
    val islandText = context.color(R.color.island_text)
    val islandTextDim = context.color(R.color.island_text_dim)
    val divider = context.color(R.color.divider)
    val primaryStart = context.color(R.color.primary_grad_start)
    val primaryEnd = context.color(R.color.primary_grad_end)
    val chipSelected = context.color(R.color.chip_selected_fill)
    val chipSelectedText = context.color(R.color.chip_selected_text)
    val orbStart = context.color(R.color.orb_start)
    val orbEnd = context.color(R.color.orb_end)
    val orbHalo = context.color(R.color.orb_halo)
    val orbInner = context.color(R.color.orb_inner)
    val inputHint = context.color(R.color.input_hint)
    val rippleColor = context.color(R.color.ripple)

    /** Dialogs need higher opacity: text must stay readable over an arbitrary list. */
    fun modalDrawable(radiusDp: Float = 30f): GlassDrawable = GlassDrawable(
        context = context,
        fillTop = opaque(glassTop, if (dark) 0.94f else 0.96f),
        fillBottom = opaque(glassBottom, if (dark) 0.87f else 0.90f),
        strokeTop = withAlpha(glassStroke, 0.95f),
        strokeBottom = glassStrokeSoft,
        strokeWidth = context.dpf(1.2f),
        radius = context.dpf(radiusDp),
        highlight = glassHighlight,
    )

    fun cardDrawable(radiusDp: Float = 28f, strong: Boolean = false): GlassDrawable =
        GlassDrawable(
            context = context,
            fillTop = if (strong) opaque(glassTop, if (dark) 0.78f else 0.86f) else glassTop,
            fillBottom = if (strong) opaque(glassBottom, if (dark) 0.56f else 0.60f) else glassBottom,
            strokeTop = if (strong) withAlpha(glassStroke, 0.95f) else glassStroke,
            strokeBottom = glassStrokeSoft,
            strokeWidth = context.dpf(1.1f),
            radius = context.dpf(radiusDp),
            highlight = glassHighlight,
        )

    fun islandDrawable(radiusPx: Float): GlassDrawable = GlassDrawable(
        context = context,
        fillTop = islandTop,
        fillBottom = islandBottom,
        strokeTop = withAlpha(Color.WHITE, 0.25f),
        strokeBottom = withAlpha(Color.WHITE, 0.08f),
        strokeWidth = context.dpf(1.0f),
        radius = radiusPx,
        highlight = withAlpha(Color.WHITE, 0.12f),
    )

    fun navDrawable(): GlassDrawable = GlassDrawable(
        context = context,
        fillTop = opaque(navFill, if (dark) 0.82f else 0.88f),
        fillBottom = opaque(navFill, if (dark) 0.70f else 0.62f),
        strokeTop = if (dark) withAlpha(Color.WHITE, 0.22f) else withAlpha(Color.WHITE, 0.95f),
        strokeBottom = withAlpha(Color.WHITE, if (dark) 0.07f else 0.35f),
        strokeWidth = context.dpf(1.2f),
        radius = context.dpf(34f),
        highlight = glassHighlight,
    )

    fun selectedNavDrawable(): GlassDrawable = GlassDrawable(
        context = context,
        fillTop = withAlpha(accent, if (dark) 0.28f else 0.16f),
        fillBottom = withAlpha(accent, if (dark) 0.16f else 0.07f),
        strokeTop = withAlpha(accent, 0.35f),
        strokeBottom = withAlpha(Color.WHITE, if (dark) 0.06f else 0.25f),
        strokeWidth = context.dpf(1.0f),
        radius = context.dpf(26f),
        highlight = withAlpha(Color.WHITE, if (dark) 0.14f else 0.35f),
    )

    fun primaryDrawable(): GlassDrawable = GlassDrawable(
        context = context,
        fillTop = primaryStart,
        fillBottom = primaryEnd,
        strokeTop = withAlpha(Color.WHITE, 0.55f),
        strokeBottom = withAlpha(Color.WHITE, 0.08f),
        strokeWidth = context.dpf(1.0f),
        radius = context.dpf(26f),
        highlight = withAlpha(Color.WHITE, if (dark) 0.20f else 0.28f),
    )

    fun dangerDrawable(): GlassDrawable = GlassDrawable(
        context = context,
        fillTop = withAlpha(danger, if (dark) 0.34f else 0.20f),
        fillBottom = withAlpha(danger, if (dark) 0.18f else 0.10f),
        strokeTop = withAlpha(danger, 0.45f),
        strokeBottom = withAlpha(Color.WHITE, 0.08f),
        strokeWidth = context.dpf(1.0f),
        radius = context.dpf(26f),
        highlight = withAlpha(Color.WHITE, if (dark) 0.12f else 0.25f),
    )

    fun secondaryDrawable(): GlassDrawable = GlassDrawable(
        context = context,
        fillTop = withAlpha(textPrimary, if (dark) 0.12f else 0.045f),
        fillBottom = withAlpha(textPrimary, if (dark) 0.07f else 0.020f),
        strokeTop = withAlpha(textSecondary, if (dark) 0.45f else 0.32f),
        strokeBottom = withAlpha(textSecondary, if (dark) 0.18f else 0.12f),
        strokeWidth = context.dpf(1.0f),
        radius = context.dpf(26f),
        highlight = withAlpha(Color.WHITE, if (dark) 0.14f else 0.35f),
    )

    fun chipDrawable(selected: Boolean): GlassDrawable = if (selected) {
        GlassDrawable(
            context, chipSelected, withAlpha(chipSelected, 0.72f),
            withAlpha(Color.WHITE, if (dark) 0.25f else 0.70f),
            withAlpha(Color.WHITE, 0.10f), context.dpf(1.0f), context.dpf(22f),
            glassHighlight,
        )
    } else {
        GlassDrawable(
            context, withAlpha(glassTop, if (dark) 0.55f else 0.68f),
            withAlpha(glassBottom, if (dark) 0.45f else 0.55f),
            withAlpha(glassStroke, 0.7f), glassStrokeSoft, context.dpf(1.0f), context.dpf(22f),
            glassHighlight,
        )
    }

    fun inputDrawable(): GlassDrawable = GlassDrawable(
        context,
        withAlpha(glassTop, if (dark) 0.66f else 0.78f),
        withAlpha(glassBottom, if (dark) 0.55f else 0.62f),
        glassStroke, glassStrokeSoft, context.dpf(1.0f), context.dpf(24f), glassHighlight,
    )

    fun staticIconTint(alpha: Float = 1f): ColorStateList =
        ColorStateList.valueOf(withAlpha(textSecondary, alpha))

    fun withAlpha(color: Int, alpha: Float): Int {
        val a = (Color.alpha(color) * alpha.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun opaque(color: Int, alpha: Float): Int =
        Color.argb((255f * alpha.coerceIn(0f, 1f)).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}

/**
 * Hand-drawn Liquid Glass surface: vertical frosted fill, soft top sheen and a
 * thin light-catching border. Real background blur is intentionally avoided so
 * the tunnel threads and long node lists stay smooth on low-end devices.
 */
class GlassDrawable(
    private val context: Context,
    private val fillTop: Int,
    private val fillBottom: Int,
    private val strokeTop: Int,
    private val strokeBottom: Int,
    private val strokeWidth: Float,
    var radius: Float,
    private val highlight: Int? = null,
) : Drawable() {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = this@GlassDrawable.strokeWidth
    }
    private val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private var alphaValue = 255

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        path.reset()
        path.addRoundRect(rect, radius, radius, Path.Direction.CW)

        fillPaint.shader = LinearGradient(
            0f, rect.top, 0f, rect.bottom, intArrayOf(fillTop, fillBottom), null, Shader.TileMode.CLAMP
        )
        fillPaint.alpha = alphaValue
        canvas.drawPath(path, fillPaint)

        highlight?.let { topColor ->
            canvas.save()
            canvas.clipPath(path)
            val h = (rect.height() * 0.34f).coerceAtLeast(context.dpf(12f))
            glossPaint.shader = LinearGradient(
                0f, rect.top, 0f, rect.top + h, topColor, Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
            glossPaint.alpha = alphaValue
            canvas.drawRect(rect.left, rect.top, rect.right, rect.top + h, glossPaint)
            canvas.restore()
        }

        strokePaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom, intArrayOf(strokeTop, strokeBottom), null, Shader.TileMode.CLAMP
        )
        strokePaint.alpha = alphaValue
        canvas.drawPath(path, strokePaint)
    }

    override fun getOutline(outline: Outline) {
        outline.setRoundRect(bounds, radius)
    }

    override fun setAlpha(alpha: Int) {
        alphaValue = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

fun Palette.ripple(glass: Drawable, radiusDp: Float = 24f): Drawable {
    val mask = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = context.dpf(radiusDp)
        setColor(Color.WHITE)
    }
    return RippleDrawable(ColorStateList.valueOf(rippleColor), glass, mask)
}

fun View.roundOutline(radiusPx: Int) {
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radiusPx.toFloat())
        }
    }
    clipToOutline = false
}

fun Context.textView(
    text: CharSequence = "",
    sizeSp: Float = 14f,
    color: Int = Palette(this).textPrimary,
    bold: Boolean = false,
    medium: Boolean = false,
): TextView = TextView(this).apply {
    this.text = text
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    setTextColor(color)
    includeFontPadding = false
    typeface = when {
        bold -> Typeface.create("sans-serif", Typeface.BOLD)
        medium -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
        else -> Typeface.create("sans-serif", Typeface.NORMAL)
    }
    background = null
}

fun Context.iconView(@DrawableRes res: Int, tint: Int, sizeDp: Int = 22): ImageView =
    ImageView(this).apply {
        setImageResource(res)
        setColorFilter(tint)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        contentDescription = null
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

fun View.setMargins(left: Int = 0, top: Int = 0, right: Int = 0, bottom: Int = 0) {
    val lp = layoutParams ?: LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    if (lp is android.view.ViewGroup.MarginLayoutParams) {
        lp.setMargins(left, top, right, bottom)
        layoutParams = lp
    }
}

fun View.setMarginStartDp(start: Int, end: Int = 0) {
    val lp = layoutParams ?: return
    if (lp is android.view.ViewGroup.MarginLayoutParams) {
        val density = resources.displayMetrics.density
        lp.marginStart = (start * density + 0.5f).toInt()
        lp.marginEnd = (end * density + 0.5f).toInt()
        layoutParams = lp
    }
}

fun Context.dividerView(): View {
    val v = View(this)
    v.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
    v.setBackgroundColor(Palette(this).divider)
    return v
}
