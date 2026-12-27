package com.iknalos.warpgo.ui

import com.iknalos.warpgo.R

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

data class IslandState(
    val status: CharSequence,
    val node: CharSequence,
    val location: CharSequence,
    val traffic: CharSequence,
    val tone: Int,
)

/**
 * In-app floating capsule. It shows only real controller data and never creates
 * a system overlay. Collapsed: 48dp; expanded: node, location and traffic.
 */
class DynamicIslandView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {
    private val p = Palette(context)
    private var collapsedWidth = 0
    private var expandedWidth = 0
    private val collapsedHeight = context.dp(48)
    private val expandedHeight = context.dp(122)
    private var progress = 0f
    private var animator: ValueAnimator? = null
    private var expanded = false

    private val mark = ImageView(context).apply {
        setImageResource(R.drawable.ic_warpgo_mark)
        scaleType = ImageView.ScaleType.FIT_CENTER
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val statusDot = View(context)
    private val statusText = TextView(context).apply {
        setTextColor(p.islandText)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        includeFontPadding = false
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    }
    private val chevron = ImageView(context).apply {
        setImageResource(R.drawable.ic_chevron_down)
        setColorFilter(p.islandTextDim)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val mainRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(13), 0, context.dp(12), 0)
    }
    private val details = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(context.dp(18), 0, context.dp(18), 0)
        alpha = 0f
        visibility = View.INVISIBLE
    }
    private val detailNode = detailText()
    private val detailLocation = detailText()
    private val detailTraffic = detailText()

    private var lastState: IslandState? = null

    init {
        background = p.islandDrawable(context.dpf(25f))
        elevation = context.dpf(14f)
        roundOutline(context.dp(25))
        clipToOutline = false
        isClickable = true
        isFocusable = true
        contentDescription = context.getString(R.string.island_expand)

        addView(mainRow, LayoutParams(LayoutParams.MATCH_PARENT, collapsedHeight, Gravity.TOP))
        mark.layoutParams = LinearLayout.LayoutParams(context.dp(25), context.dp(25)).apply { marginEnd = context.dp(9) }
        mainRow.addView(mark)
        statusDot.layoutParams = LinearLayout.LayoutParams(context.dp(7), context.dp(7)).apply { marginEnd = context.dp(8) }
        mainRow.addView(statusDot)
        mainRow.addView(statusText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        mainRow.addView(chevron, LinearLayout.LayoutParams(context.dp(18), context.dp(18)))

        addView(details, LayoutParams(LayoutParams.MATCH_PARENT, expandedHeight - collapsedHeight, Gravity.TOP))
        (details.layoutParams as LayoutParams).topMargin = collapsedHeight
        details.addView(detailNode, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        details.addView(detailLocation, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        details.addView(detailTraffic, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        setOnClickListener { setExpanded(!expanded, true) }
    }

    private fun detailText(): TextView = TextView(context).apply {
        setTextColor(p.islandTextDim)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        includeFontPadding = false
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    }

    fun setWidths(collapsed: Int, expanded: Int) {
        collapsedWidth = collapsed
        expandedWidth = expanded
        if (layoutParams != null) applyProgress(progress)
    }

    fun update(state: IslandState) {
        lastState = state
        statusText.text = state.status
        detailNode.text = "${context.getString(R.string.home_node)}  ·  ${state.node}"
        detailLocation.text = "${context.getString(R.string.island_location_label)}  ·  ${state.location}"
        detailTraffic.text = "${context.getString(R.string.island_traffic_label)}  ·  ${state.traffic}"
        statusText.contentDescription = state.status
        statusDot.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(state.tone)
            setStroke(context.dp(1), p.withAlpha(Color.WHITE, 0.35f))
        }
        if (isAttachedToWindow && collapsedWidth == 0) {
            collapsedWidth = context.dp(232)
            expandedWidth = resources.displayMetrics.widthPixels - context.dp(32)
            applyProgress(progress)
        }
        invalidate()
    }

    fun setExpanded(value: Boolean, animate: Boolean) {
        expanded = value
        contentDescription = context.getString(if (expanded) R.string.island_collapse else R.string.island_expand)
        chevron.animate().rotation(if (expanded) 180f else 0f).setDuration(if (animate) 220 else 0).start()
        if (!animate) {
            applyProgress(if (expanded) 1f else 0f)
            return
        }
        animator?.cancel()
        animator = ValueAnimator.ofFloat(progress, if (expanded) 1f else 0f).apply {
            duration = 260
            interpolator = DecelerateInterpolator(1.8f)
            addUpdateListener {
                applyProgress(it.animatedValue as Float)
            }
            start()
        }
    }

    fun isExpanded(): Boolean = expanded

    private fun applyProgress(value: Float) {
        progress = value.coerceIn(0f, 1f)
        val w = (collapsedWidth + (expandedWidth - collapsedWidth) * progress).toInt()
        val h = (collapsedHeight + (expandedHeight - collapsedHeight) * progress).toInt()
        val lp = layoutParams
        if (lp != null && collapsedWidth > 0 && expandedWidth > 0) {
            lp.width = w.coerceAtLeast(context.dp(160))
            lp.height = h.coerceAtLeast(collapsedHeight)
            layoutParams = lp
        }
        details.alpha = ((progress - 0.28f) / 0.72f).coerceIn(0f, 1f)
        details.visibility = if (progress > 0.02f) View.VISIBLE else View.INVISIBLE
        chevron.rotation = 180f * progress
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (collapsedWidth == 0) {
            collapsedWidth = context.dp(232)
            expandedWidth = resources.displayMetrics.widthPixels - context.dp(32)
            applyProgress(progress)
        }
    }
}
