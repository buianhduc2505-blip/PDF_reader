package com.example.pdfvertical

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.recyclerview.widget.RecyclerView

class ZoomableRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : RecyclerView(context, attrs, defStyleAttr) {

    private var scaleFactor = 1f
    private val minScale = 1f
    private val maxScale = 4f

    private var translateX = 0f
    private var translateY = 0f
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val prevScale = scaleFactor
                scaleFactor = (scaleFactor * detector.scaleFactor).coerceIn(minScale, maxScale)
                val factorChange = scaleFactor / prevScale

                translateX = (translateX - detector.focusX) * factorChange + detector.focusX
                translateY = (translateY - detector.focusY) * factorChange + detector.focusY
                clampTranslation()
                invalidate()
                return true
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (scaleFactor > 1.05f) {
                    scaleFactor = 1f
                    translateX = 0f
                    translateY = 0f
                } else {
                    val targetScale = 2.2f
                    val factorChange = targetScale / scaleFactor
                    scaleFactor = targetScale
                    translateX = (translateX - e.x) * factorChange + e.x
                    translateY = (translateY - e.y) * factorChange + e.y
                    clampTranslation()
                }
                invalidate()
                return true
            }
        }
    )

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(ev)
        gestureDetector.onTouchEvent(ev)

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = ev.x
                lastTouchY = ev.y
                activePointerId = ev.getPointerId(0)
            }
            MotionEvent.ACTION_MOVE -> {
                if (scaleFactor > 1f && !scaleDetector.isInProgress) {
                    val pointerIndex = ev.findPointerIndex(activePointerId)
                    if (pointerIndex >= 0) {
                        val x = ev.getX(pointerIndex)
                        val y = ev.getY(pointerIndex)
                        val dx = x - lastTouchX
                        val dy = y - lastTouchY
                        translateX += dx
                        translateY += dy
                        clampTranslation()
                        lastTouchX = x
                        lastTouchY = y
                        invalidate()
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activePointerId = MotionEvent.INVALID_POINTER_ID
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val pointerIndex = ev.actionIndex
                val pointerId = ev.getPointerId(pointerIndex)
                if (pointerId == activePointerId) {
                    val newIndex = if (pointerIndex == 0) 1 else 0
                    lastTouchX = ev.getX(newIndex)
                    lastTouchY = ev.getY(newIndex)
                    activePointerId = ev.getPointerId(newIndex)
                }
            }
        }

        if (scaleFactor > 1f || scaleDetector.isInProgress) {
            val transformed = MotionEvent.obtain(ev)
            transformed.setLocation(
                (ev.x - translateX) / scaleFactor,
                (ev.y - translateY) / scaleFactor
            )
            val handled = super.dispatchTouchEvent(transformed)
            transformed.recycle()
            return handled
        }

        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchDraw(canvas: Canvas) {
        canvas.save()
        canvas.translate(translateX, translateY)
        canvas.scale(scaleFactor, scaleFactor)
        super.dispatchDraw(canvas)
        canvas.restore()
    }

    private fun clampTranslation() {
        if (scaleFactor <= 1f) {
            translateX = 0f
            translateY = 0f
            return
        }
        val maxDx = width * (scaleFactor - 1f)
        val maxDy = height * (scaleFactor - 1f)
        translateX = translateX.coerceIn(-maxDx, 0f)
        translateY = translateY.coerceIn(-maxDy, 0f)
    }
}
