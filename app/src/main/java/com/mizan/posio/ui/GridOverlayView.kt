package com.mizan.posio.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.mizan.posio.R

/**
 * Draws a non-interactive 3x3 rule-of-thirds grid over the camera preview.
 */
class GridOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.grid_line)
        strokeWidth = resources.displayMetrics.density // 1dp
        style = Paint.Style.STROKE
    }

    init {
        isClickable = false
        isFocusable = false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val thirdW = w / 3f
        val thirdH = h / 3f

        canvas.drawLine(thirdW, 0f, thirdW, h, linePaint)
        canvas.drawLine(thirdW * 2f, 0f, thirdW * 2f, h, linePaint)
        canvas.drawLine(0f, thirdH, w, thirdH, linePaint)
        canvas.drawLine(0f, thirdH * 2f, w, thirdH * 2f, linePaint)
    }
}
