package com.example.tvbrave.ui

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.graphics.Color
import android.view.View
import androidx.core.content.ContextCompat
import com.example.tvbrave.R
import com.google.android.material.card.MaterialCardView

/**
 * 10-foot focus styling: scale 1.05, glowing orange border, smooth animation.
 * Applied to cards, buttons and tiles across the TV UI.
 */
object TvFocus {

    fun apply(view: View, scale: Float = 1.05f, glow: Boolean = true) {
        view.isFocusable = true
        view.isFocusableInTouchMode = false
        val restScaleX = view.scaleX
        val restScaleY = view.scaleY
        view.onFocusChangeListener = View.OnFocusChangeListener { v, hasFocus ->
            val target = if (hasFocus) scale else 1f
            AnimatorSet().apply {
                playTogether(
                    ObjectAnimator.ofFloat(v, View.SCALE_X, restScaleX * target),
                    ObjectAnimator.ofFloat(v, View.SCALE_Y, restScaleY * target)
                )
                duration = 150
                start()
            }
            if (glow) {
                val elevation = if (hasFocus) dp(v, 8f) else dp(v, 2f)
                v.elevation = elevation
                if (v is MaterialCardView) {
                    v.strokeWidth = if (hasFocus) dp(v, 3f).toInt() else dp(v, 1f).toInt()
                    val strokeColor = ContextCompat.getColorStateList(
                        v.context,
                        if (hasFocus) R.color.brave_orange else R.color.surface_highlight
                    ) ?: android.content.res.ColorStateList.valueOf(FOCUS_COLOR)
                    v.setStrokeColor(strokeColor)
                }
                v.background = v.background?.mutate()
            }
            v.invalidate()
        }
    }

    /** Solid colour swatch focus ring (for the cursor colour picker). */
    fun applySwatch(view: View) {
        view.isFocusable = true
        view.onFocusChangeListener = View.OnFocusChangeListener { v, hasFocus ->
            val scale = if (hasFocus) 1.25f else 1f
            v.animate().scaleX(scale).scaleY(scale).setDuration(150).start()
            (v.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.let {
                val pad = if (hasFocus) dp(v, 4f).toInt() else dp(v, 2f).toInt()
                it.setMargins(pad, pad, pad, pad)
                v.layoutParams = it
            }
            v.alpha = if (hasFocus) 1f else 0.85f
        }
    }

    fun dp(view: View, value: Float): Float =
        value * view.resources.displayMetrics.density

    val FOCUS_COLOR: Int = Color.parseColor("#FB542B")
}
