package com.iknalos.warpgo.ui

import com.iknalos.warpgo.R

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Floating, glass-backed bottom navigation with four first-class destinations. */
class BottomNavView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {
    private val p = Palette(context)
    private val icons = arrayOf(R.drawable.ic_home, R.drawable.ic_globe, R.drawable.ic_network, R.drawable.ic_settings)
    private val labels = arrayOf(R.string.nav_home, R.string.nav_nodes, R.string.nav_network, R.string.nav_settings)
    private val items = ArrayList<FrameLayout>()
    private val itemIcons = ArrayList<ImageView>()
    private val itemLabels = ArrayList<TextView>()
    var selectedIndex: Int = 0
        private set
    var onSelected: ((Int) -> Unit)? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(5), context.dp(5), context.dp(5), context.dp(5))
        background = p.navDrawable()
        elevation = context.dpf(16f)
        roundOutline(context.dp(34))
        clipToOutline = false
        minimumHeight = context.dp(66)

        icons.indices.forEach { index ->
            val item = FrameLayout(context).apply {
                isClickable = true
                isFocusable = true
                foreground = p.ripple(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT), 26f)
                contentDescription = context.getString(labels[index])
                setOnClickListener {
                    setSelected(index, true)
                    onSelected?.invoke(index)
                }
            }
            val column = LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val icon = ImageView(context).apply {
                setImageResource(icons[index])
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val label = TextView(context).apply {
                text = context.getString(labels[index])
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                includeFontPadding = false
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                setPadding(context.dp(2), context.dp(3), context.dp(2), 0)
            }
            column.addView(icon, LinearLayout.LayoutParams(context.dp(22), context.dp(22)))
            column.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            item.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER))
            val lp = LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = context.dp(2)
                marginEnd = context.dp(2)
            }
            addView(item, lp)
            items += item
            itemIcons += icon
            itemLabels += label
        }
        updateSelection(false)
    }

    fun setSelected(index: Int, fromUser: Boolean) {
        if (index !in items.indices) return
        selectedIndex = index
        updateSelection(fromUser)
    }

    private fun updateSelection(animate: Boolean) {
        items.forEachIndexed { index, item ->
            val selected = index == selectedIndex
            item.background = if (selected) p.selectedNavDrawable() else p.ripple(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT), 26f)
            item.isSelected = selected
            item.roundOutline(context.dp(26))
            val tint = if (selected) p.accent else p.textSecondary
            itemIcons[index].setColorFilter(tint)
            itemLabels[index].setTextColor(tint)
            itemLabels[index].typeface = Typeface.create(if (selected) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
            if (animate) {
                itemIcons[index].animate().scaleX(if (selected) 1.08f else 1f).scaleY(if (selected) 1.08f else 1f).setDuration(180).start()
            } else {
                itemIcons[index].scaleX = 1f
                itemIcons[index].scaleY = 1f
            }
        }
    }
}
