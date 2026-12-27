package com.iknalos.warpgo.ui

import com.iknalos.warpgo.R

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatEditText
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat

class GlassCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    radiusDp: Float = 28f,
    strong: Boolean = false,
) : LinearLayout(context, attrs) {
    private val palette = Palette(context)
    private val radiusPx = context.dp(radiusDp)
    private var strongCard = strong

    init {
        orientation = VERTICAL
        setPadding(context.dp(20), context.dp(20), context.dp(20), context.dp(20))
        refresh()
    }

    fun setStrong(value: Boolean) {
        strongCard = value
        refresh()
    }

    fun refresh() {
        val p = Palette(context)
        background = p.cardDrawable(radiusPx / resources.displayMetrics.density, strongCard)
        elevation = context.dpf(if (strongCard) 4f else 2.5f)
        roundOutline(radiusPx)
    }
}

enum class ButtonVariant { PRIMARY, SECONDARY, TONAL, GHOST, DANGER }

class GlassButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    var variant: ButtonVariant = ButtonVariant.PRIMARY,
) : AppCompatButton(context, attrs) {
    private val p = Palette(context)

    init {
        isAllCaps = false
        includeFontPadding = false
        minHeight = context.dp(52)
        minimumHeight = context.dp(52)
        setPadding(context.dp(20), context.dp(12), context.dp(20), context.dp(12))
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        stateListAnimator = null
        isClickable = true
        isFocusable = true
        applyVariant()
        setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    animate().scaleX(1f).scaleY(1f).setDuration(150).start()
                }
            }
            false
        }
    }

    fun updateVariant(v: ButtonVariant) {
        variant = v
        applyVariant()
    }

    private fun applyVariant() {
        val glass: Drawable = when (variant) {
            ButtonVariant.PRIMARY -> p.primaryDrawable()
            ButtonVariant.SECONDARY -> p.secondaryDrawable()
            ButtonVariant.TONAL -> GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = context.dpf(26f)
                colors = intArrayOf(p.withAlpha(p.accent, if (p.dark) 0.32f else 0.19f), p.withAlpha(p.accent, if (p.dark) 0.20f else 0.10f))
                setStroke(context.dp(1), p.withAlpha(p.accent, 0.35f))
            }
            ButtonVariant.GHOST -> GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = context.dpf(26f)
                setColor(Color.TRANSPARENT)
            }
            ButtonVariant.DANGER -> p.dangerDrawable()
        }
        background = p.ripple(glass, 26f)
        setTextColor(
            when (variant) {
                ButtonVariant.PRIMARY -> p.accentOn
                ButtonVariant.DANGER -> p.danger
                ButtonVariant.TONAL -> p.accent
                ButtonVariant.SECONDARY, ButtonVariant.GHOST -> p.textPrimary
            }
        )
        roundOutline(context.dp(26))
        elevation = context.dpf(if (variant == ButtonVariant.PRIMARY) 4f else 0.5f)
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        alpha = if (enabled) 1f else 0.45f
    }
}

class GlassEditText @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : AppCompatEditText(context, attrs) {
    private val p = Palette(context)

    init {
        background = p.inputDrawable()
        setTextColor(p.textPrimary)
        setHintTextColor(p.inputHint)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
        includeFontPadding = false
        setSingleLine(true)
        setPadding(context.dp(16), context.dp(13), context.dp(16), context.dp(13))
        minHeight = context.dp(52)
        roundOutline(context.dp(24))
        setSelectAllOnFocus(false)
        isFocusableInTouchMode = true
    }
}

fun Context.iconBadge(@DrawableRes res: Int, tint: Int, bgColor: Int, sizeDp: Int = 42, iconDp: Int = 21): FrameLayout {
    val badge = FrameLayout(this)
    val bg = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(bgColor)
        setStroke(dp(1), Palette(this@iconBadge).withAlpha(Color.WHITE, if (Palette(this@iconBadge).dark) 0.14f else 0.55f))
    }
    badge.background = bg
    val icon = ImageView(this).apply {
        setImageResource(res)
        setColorFilter(tint)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    badge.addView(icon, FrameLayout.LayoutParams(dp(iconDp), dp(iconDp), Gravity.CENTER))
    badge.layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    return badge
}

fun Context.pillLabel(text: CharSequence, backgroundColor: Int, textColor: Int, textSize: Float = 11f): TextView =
    TextView(this).apply {
        this.text = text
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
        includeFontPadding = false
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER
        setPadding(dp(10), dp(5), dp(10), dp(5))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpf(20f)
            setColor(backgroundColor)
            setStroke(dp(1), Palette(this@pillLabel).withAlpha(textColor, 0.18f))
        }
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    }

fun Context.sectionTitle(text: CharSequence, topDp: Int = 22): TextView =
    TextView(this).apply {
        this.text = text
        setTextColor(Palette(this@sectionTitle).textSecondary)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        letterSpacing = 0.09f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.START
        setPadding(dp(4), dp(topDp), dp(4), dp(8))
        isAllCaps = true
    }

/**
 * A tappable glass row used by Settings and quick actions.
 */
fun Context.glassRow(
    @DrawableRes iconRes: Int,
    titleText: CharSequence,
    subtitleText: CharSequence? = null,
    chevron: Boolean = true,
    onClick: (() -> Unit)? = null,
): LinearLayout {
    val p = Palette(this)
    val row = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(12), dp(10), dp(12))
        minimumHeight = dp(64)
        background = p.ripple(p.cardDrawable(22f), 22f)
        elevation = dpf(1.5f)
        roundOutline(dp(22))
        if (onClick != null) {
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    }
    row.addView(iconBadge(iconRes, p.accent, p.accentSoft))
    val texts = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), 0, dp(4), 0)
    }
    val title = textView(titleText, 14.5f, p.textPrimary, medium = true).apply {
        maxLines = 2
        ellipsize = android.text.TextUtils.TruncateAt.END
    }
    texts.addView(title, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    if (subtitleText != null) {
        val subtitle = textView(subtitleText, 11.5f, p.textSecondary).apply {
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(3), 0, 0)
        }
        texts.addView(subtitle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    if (chevron) {
        row.addView(iconView(R.drawable.ic_chevron_right, p.textTertiary, 18))
    }
    val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    lp.bottomMargin = dp(10)
    row.layoutParams = lp
    return row
}

fun Context.themedSwitch(checked: Boolean): SwitchCompat {
    val p = Palette(this)
    val view = SwitchCompat(this)
    view.isChecked = checked
    view.thumbTintList = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf(-android.R.attr.state_checked)),
        intArrayOf(p.accent, p.textTertiary),
    )
    view.trackTintList = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf(-android.R.attr.state_checked)),
        intArrayOf(p.withAlpha(p.accent, 0.42f), p.withAlpha(p.textTertiary, 0.28f)),
    )
    view.minimumHeight = dp(48)
    view.minimumWidth = dp(52)
    view.gravity = Gravity.CENTER_VERTICAL
    return view
}

fun Context.centerText(text: CharSequence, sizeSp: Float, color: Int, bold: Boolean = false): TextView =
    textView(text, sizeSp, color, bold = bold, medium = !bold).apply {
        gravity = Gravity.CENTER
    }
