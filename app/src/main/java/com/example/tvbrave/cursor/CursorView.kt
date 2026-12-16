package com.example.tvbrave.cursor

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator

/**
 * The on-screen mouse pointer: a classic arrow with a soft drop shadow and a
 * click ripple. The cursor itself never consumes touch events, so synthetic
 * clicks pass straight through to the views underneath.
 */
class CursorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var cursorX: Float = 0f
        private set
    var cursorY: Float = 0f
        private set

    private var pointerSizeDp: Float = DEFAULT_SIZE_DP
    private var pointerColor: Int = DEFAULT_COLOR

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(60, 0, 0, 0)
    }
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }

    private var rippleProgress = -1f
    private var rippleAnimator: ValueAnimator? = null

    init {
        isClickable = false
        isFocusable = false
        setWillNotDraw(false)
    }

    fun setPosition(x: Float, y: Float) {
        cursorX = x
        cursorY = y
        invalidate()
    }

    fun setPointerSize(dp: Float) {
        pointerSizeDp = dp.coerceIn(16f, 96f)
        invalidate()
    }

    fun setPointerColor(color: Int) {
        pointerColor = color
        invalidate()
    }

    /** Expanding ripple at the cursor tip, fired on click. */
    fun clickRipple() {
        rippleAnimator?.cancel()
        rippleProgress = 0f
        rippleAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 320
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                rippleProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val scale = pointerSizeDp * resources.displayMetrics.density
        val path = arrowPath(scale)

        // Click ripple behind the pointer.
        if (rippleProgress in 0f..1f) {
            val radius = scale * (0.4f + 1.8f * rippleProgress)
            ripplePaint.color = Color.argb(
                ((1f - rippleProgress) * 130).toInt(),
                Color.red(pointerColor),
                Color.green(pointerColor),
                Color.blue(pointerColor)
            )
            ripplePaint.strokeWidth = scale * 0.12f
            canvas.drawCircle(cursorX, cursorY, radius, ripplePaint)
        }

        canvas.save()
        canvas.translate(cursorX, cursorY)

        // Soft drop shadow: three translucent offset copies.
        for (i in 1..3) {
            canvas.save()
            canvas.translate(scale * 0.05f * i, scale * 0.07f * i)
            shadowPaint.alpha = 28 + i * 14
            canvas.drawPath(path, shadowPaint)
            canvas.restore()
        }

        fillPaint.color = pointerColor
        strokePaint.color = strokeColorFor(pointerColor)
        strokePaint.strokeWidth = scale * 0.07f

        canvas.drawPath(path, strokePaint)
        canvas.drawPath(path, fillPaint)
        canvas.restore()
    }

    private fun arrowPath(scale: Float): Path {
        val path = Path()
        // Classic arrow pointer, tip at (0,0).
        path.moveTo(0f, 0f)
        path.lineTo(0f, scale * 1.02f)
        path.lineTo(scale * 0.29f, scale * 0.74f)
        path.lineTo(scale * 0.47f, scale * 1.10f)
        path.lineTo(scale * 0.64f, scale * 1.01f)
        path.lineTo(scale * 0.46f, scale * 0.66f)
        path.lineTo(scale * 0.80f, scale * 0.62f)
        path.close()
        return path
    }

    private fun strokeColorFor(fill: Int): Int {
        // Outline opposite to the fill brightness so the cursor is always visible.
        val luminance =
            (0.299 * Color.red(fill) + 0.587 * Color.green(fill) + 0.114 * Color.blue(fill))
        return if (luminance > 140) Color.BLACK else Color.WHITE
    }

    companion object {
        const val DEFAULT_SIZE_DP = 36f
        val DEFAULT_COLOR: Int = Color.rgb(59, 130, 246) // TVBrave blue
    }
}
