package com.mizan.posio.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.appcompat.widget.AppCompatImageView
import kotlin.math.min

/**
 * UI-only overlay that displays the user's pose reference above the camera preview.
 * Supports drag, pinch-to-scale (0.3x–4x), horizontal flip, opacity, and touch locking.
 * When locked, all touch events pass through to the underlying camera preview.
 */
class ReferenceOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatImageView(context, attrs, defStyleAttr) {

    companion object {
        const val MIN_SCALE = 0.3f
        const val MAX_SCALE = 4.0f
    }

    private val drawMatrix = Matrix()
    private var currentBitmap: Bitmap? = null

    private var userScale = 1f
    private var userTranslationX = 0f
    private var userTranslationY = 0f
    private var isFlipped = false
    var isLocked: Boolean = false

    var onTransformChanged: ((scale: Float, tx: Float, ty: Float) -> Unit)? = null

    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var lastTouchX = 0f
    private var lastTouchY = 0f

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val oldScale = userScale
                val newScale = (oldScale * detector.scaleFactor).coerceIn(MIN_SCALE, MAX_SCALE)
                val factor = newScale / oldScale
                if (factor != 1f && width > 0 && height > 0) {
                    val cx = width / 2f
                    val cy = height / 2f
                    val fx = detector.focusX
                    val fy = detector.focusY
                    userTranslationX = fx - cx + (userTranslationX + cx - fx) * factor
                    userTranslationY = fy - cy + (userTranslationY + cy - fy) * factor
                    userScale = newScale
                    applyTransformMatrix()
                    onTransformChanged?.invoke(userScale, userTranslationX, userTranslationY)
                }
                return true
            }
        }
    )

    init {
        scaleType = ScaleType.MATRIX
    }

    fun setReferenceBitmap(bitmap: Bitmap?) {
        if (currentBitmap === bitmap) return
        currentBitmap = bitmap
        setImageBitmap(bitmap)
        applyTransformMatrix()
    }

    fun setTransformState(
        scale: Float,
        translationX: Float,
        translationY: Float,
        flipped: Boolean,
        alphaValue: Float,
        locked: Boolean
    ) {
        val clampedScale = scale.coerceIn(MIN_SCALE, MAX_SCALE)
        val changed = userScale != clampedScale ||
            userTranslationX != translationX ||
            userTranslationY != translationY ||
            isFlipped != flipped

        userScale = clampedScale
        userTranslationX = translationX
        userTranslationY = translationY
        isFlipped = flipped
        alpha = alphaValue
        isLocked = locked

        if (changed) {
            applyTransformMatrix()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyTransformMatrix()
    }

    private fun applyTransformMatrix() {
        val bitmap = currentBitmap ?: return
        val vw = width.toFloat()
        val vh = height.toFloat()
        if (vw <= 0f || vh <= 0f) return

        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        if (bw <= 0f || bh <= 0f) return

        val baseScale = min(vw / bw, vh / bh)
        val dx = (vw - bw * baseScale) / 2f
        val dy = (vh - bh * baseScale) / 2f

        val cx = vw / 2f
        val cy = vh / 2f

        drawMatrix.reset()
        drawMatrix.postScale(baseScale, baseScale)
        drawMatrix.postTranslate(dx, dy)

        if (isFlipped) {
            drawMatrix.postScale(-1f, 1f, cx, cy)
        }
        drawMatrix.postScale(userScale, userScale, cx, cy)
        drawMatrix.postTranslate(userTranslationX, userTranslationY)

        imageMatrix = drawMatrix
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isLocked || visibility != VISIBLE || currentBitmap == null) {
            return false
        }

        scaleDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                lastTouchX = event.x
                lastTouchY = event.y
            }

            MotionEvent.ACTION_MOVE -> {
                if (!scaleDetector.isInProgress) {
                    val pointerIndex = event.findPointerIndex(activePointerId)
                    if (pointerIndex >= 0) {
                        val x = event.getX(pointerIndex)
                        val y = event.getY(pointerIndex)
                        userTranslationX += x - lastTouchX
                        userTranslationY += y - lastTouchY
                        lastTouchX = x
                        lastTouchY = y
                        applyTransformMatrix()
                        onTransformChanged?.invoke(userScale, userTranslationX, userTranslationY)
                    }
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val pointerIndex = event.actionIndex
                val pointerId = event.getPointerId(pointerIndex)
                if (pointerId == activePointerId) {
                    val newIndex = if (pointerIndex == 0) 1 else 0
                    activePointerId = event.getPointerId(newIndex)
                    lastTouchX = event.getX(newIndex)
                    lastTouchY = event.getY(newIndex)
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activePointerId = MotionEvent.INVALID_POINTER_ID
            }
        }
        return true
    }
}
