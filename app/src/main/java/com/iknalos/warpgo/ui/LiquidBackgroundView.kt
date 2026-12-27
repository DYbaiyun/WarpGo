package com.iknalos.warpgo.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/** A soft, ambient liquid-glass backdrop. Static on purpose: zero per-frame cost. */
class LiquidBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val p = Palette(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var base: Shader? = null
    private var glowA: Shader? = null
    private var glowB: Shader? = null
    private var glowC: Shader? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        base = LinearGradient(
            0f, 0f, w * 0.25f, h.toFloat(),
            intArrayOf(p.bgTop, p.bgMid, p.bgBottom),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
        )
        glowA = RadialGradient(
            w * 0.86f, h * 0.12f, w * 0.75f,
            intArrayOf(p.withAlpha(p.bgGlowA, if (p.dark) 0.55f else 0.80f), p.withAlpha(p.bgGlowA, 0f)),
            null, Shader.TileMode.CLAMP,
        )
        glowB = RadialGradient(
            w * 0.05f, h * 0.70f, w * 0.72f,
            intArrayOf(p.withAlpha(p.bgGlowB, if (p.dark) 0.42f else 0.70f), p.withAlpha(p.bgGlowB, 0f)),
            null, Shader.TileMode.CLAMP,
        )
        glowC = RadialGradient(
            w * 0.52f, h * 0.02f, w * 0.52f,
            intArrayOf(p.withAlpha(if (p.dark) p.accent else android.graphics.Color.WHITE, if (p.dark) 0.11f else 0.28f), p.withAlpha(p.accent, 0f)),
            null, Shader.TileMode.CLAMP,
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        base?.let {
            paint.shader = it
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
        glowA?.let {
            paint.shader = it
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
        glowB?.let {
            paint.shader = it
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
        glowC?.let {
            paint.shader = it
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
    }
}
