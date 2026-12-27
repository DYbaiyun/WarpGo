package com.iknalos.warpgo.ui

import com.iknalos.warpgo.R

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat

enum class OrbState { DISCONNECTED, CONNECTING, CONNECTED, DEGRADED, FAILED, TESTING, SWITCHING }

/** Large liquid-glass state orb; it is a real button, not decoration. */
class ConnectionOrbView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val p = Palette(context)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val splash = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val power: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_power)?.mutate()
    private var phase = 0f
    private var animator: ValueAnimator? = null
    var state: OrbState = OrbState.DISCONNECTED
        private set
    var label: CharSequence = ""
        private set

    init {
        isClickable = true
        isFocusable = true
        elevation = context.dpf(10f)
        setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> animate().scaleX(1f).scaleY(1f).setDuration(180).start()
            }
            false
        }
    }

    fun setOrbState(newState: OrbState, contentLabel: CharSequence) {
        if (state == newState) {
            label = contentLabel
            contentDescription = contentLabel
            invalidate()
            return
        }
        state = newState
        label = contentLabel
        contentDescription = contentLabel
        updateAnimation()
        invalidate()
    }

    private val animating: Boolean
        get() = state == OrbState.CONNECTING || state == OrbState.TESTING || state == OrbState.SWITCHING

    private fun updateAnimation() {
        if (animating) {
            if (animator == null || animator?.isStarted != true) {
                animator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 1700
                    repeatCount = ValueAnimator.INFINITE
                    interpolator = LinearInterpolator()
                    addUpdateListener {
                        phase = it.animatedValue as Float
                        invalidate()
                    }
                    start()
                }
            }
        } else {
            animator?.cancel()
            animator = null
            phase = 0f
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimation()
    }

    override fun performClick(): Boolean {
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        return super.performClick()
    }

    private fun statusColor(): Int = when (state) {
        OrbState.CONNECTED -> p.success
        OrbState.DEGRADED -> p.warning
        OrbState.FAILED -> p.danger
        OrbState.CONNECTING, OrbState.TESTING, OrbState.SWITCHING -> p.accent
        OrbState.DISCONNECTED -> p.orbStart
    }

    private fun blend(a: Int, b: Int, amount: Float): Int {
        val t = amount.coerceIn(0f, 1f)
        return Color.argb(
            (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t).toInt(),
            (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f
        val status = statusColor()
        val top = when (state) {
            OrbState.CONNECTED -> blend(p.orbStart, p.success, 0.78f)
            OrbState.DEGRADED -> blend(p.orbStart, p.warning, 0.78f)
            OrbState.FAILED -> blend(p.orbStart, p.danger, 0.78f)
            else -> p.orbStart
        }
        val bottom = when (state) {
            OrbState.CONNECTED -> blend(p.orbEnd, p.success, 0.78f)
            OrbState.DEGRADED -> blend(p.orbEnd, p.warning, 0.80f)
            OrbState.FAILED -> blend(p.orbEnd, p.danger, 0.80f)
            else -> p.orbEnd
        }

        // Ambient light spilling out behind the glass.
        halo.shader = RadialGradient(
            cx, cy, r * 1.02f,
            intArrayOf(p.withAlpha(status, if (p.dark) 0.26f else 0.22f), p.withAlpha(status, 0f)),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, halo)

        // Outer spherical fill.
        val outerR = r * 0.80f
        fill.shader = LinearGradient(cx - outerR, cy - outerR, cx + outerR, cy + outerR, intArrayOf(top, bottom), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, outerR, fill)

        // Thin glass edge + top-left specular arc.
        ring.strokeWidth = context.dpf(1.4f)
        ring.shader = LinearGradient(cx - outerR, cy - outerR, cx + outerR, cy + outerR,
            intArrayOf(Color.argb(150, 255, 255, 255), Color.argb(22, 255, 255, 255)), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, outerR, ring)
        ring.shader = null
        ring.color = Color.argb(115, 255, 255, 255)
        ring.strokeWidth = context.dpf(2.0f)
        val arcRect = android.graphics.RectF(cx - outerR + context.dpf(5f), cy - outerR + context.dpf(5f), cx + outerR - context.dpf(5f), cy + outerR - context.dpf(5f))
        canvas.drawArc(arcRect, 200f, 78f, false, ring)

        // Frosted inner disk.
        fill.shader = RadialGradient(cx - outerR * 0.25f, cy - outerR * 0.35f, outerR * 0.95f,
            intArrayOf(Color.argb(if (p.dark) 42 else 80, 255, 255, 255), Color.argb(if (p.dark) 10 else 18, 255, 255, 255)), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, outerR * 0.70f, fill)
        ring.color = Color.argb(60, 255, 255, 255)
        ring.strokeWidth = context.dpf(1f)
        canvas.drawCircle(cx, cy, outerR * 0.70f, ring)

        // Pulse while an operation is genuinely in flight (indeterminate, no fake percentage).
        if (animating) {
            val rr = outerR * (0.84f + phase * 0.20f)
            splash.color = Color.argb(((1f - phase) * 120).toInt().coerceIn(0, 255), Color.red(status), Color.green(status), Color.blue(status))
            splash.strokeWidth = context.dpf(2.2f)
            canvas.drawArc(
                android.graphics.RectF(cx - rr, cy - rr, cx + rr, cy + rr),
                -90f + phase * 360f, 56f, false, splash
            )
        }

        // Power glyph.
        power?.let {
            val size = (r * 0.46f).toInt()
            it.setBounds((cx - size / 2).toInt(), (cy - size / 2).toInt(), (cx + size / 2).toInt(), (cy + size / 2).toInt())
            it.setTint(Color.WHITE)
            it.draw(canvas)
        }
    }
}
