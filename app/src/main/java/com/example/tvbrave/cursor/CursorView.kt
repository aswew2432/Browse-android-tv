package com.example.tvbrave.cursor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

/**
 * The on-screen mouse pointer: a classic arrow drawn on top of the page.
 * The cursor itself never consumes touch events, so synthetic clicks pass
 * straight through to the views underneath.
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

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val scale = pointerSizeDp * resources.displayMetrics.density
        val path = Path()
        // Classic arrow pointer, roughly 0.75 aspect, tip at (0,0).
        path.moveTo(0f, 0f)
        path.lineTo(0f, scale * 1.02f)
        path.lineTo(scale * 0.29f, scale * 0.74f)
        path.lineTo(scale * 0.47f, scale * 1.10f)
        path.lineTo(scale * 0.64f, scale * 1.01f)
        path.lineTo(scale * 0.46f, scale * 0.66f)
        path.lineTo(scale * 0.80f, scale * 0.62f)
        path.close()

        canvas.save()
        canvas.translate(cursorX, cursorY)

        fillPaint.color = pointerColor
        strokePaint.color = strokeColorFor(pointerColor)
        strokePaint.strokeWidth = scale * 0.07f

        canvas.drawPath(path, strokePaint)
        canvas.drawPath(path, fillPaint)
        canvas.restore()
    }

    private fun strokeColorFor(fill: Int): Int {
        // Outline opposite to the fill brightness so the cursor is always visible.
        val luminance =
            (0.299 * Color.red(fill) + 0.587 * Color.green(fill) + 0.114 * Color.blue(fill))
        return if (luminance > 140) Color.BLACK else Color.WHITE
    }

    companion object {
        const val DEFAULT_SIZE_DP = 36f
        const val DEFAULT_COLOR = Color.rgb(59, 130, 246) // TVBrave blue
    }
}
