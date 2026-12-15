package com.kaushal.commandkeyboard.ui.common

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.Editable
import android.text.TextWatcher
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.kaushal.commandkeyboard.R

/**
 * A thin track with a soft round handle beside a multi-line text box. Dragging the handle scrolls the whole text,
 * so a long command can be scrolled without touching (and risking a change to) the text. It only shows when the
 * text is longer than the box.
 */
class ScrollHandleView(context: Context) : View(context) {
    private var target: TextView? = null
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = context.dp(3).toFloat()
        strokeCap = Paint.Cap.ROUND
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val baseColor = ContextCompat.getColor(context, R.color.ck_primary)
    private val thumbRadius = context.dp(13).toFloat()
    private var dragging = false

    fun attach(tv: TextView) {
        target = tv
        tv.setOnScrollChangeListener { _, _, _, _, _ -> invalidate() }
        tv.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { postInvalidate() }
        })
        tv.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> postInvalidate() }
    }

    private fun maxScroll(): Int {
        val tv = target ?: return 0
        val layout = tv.layout ?: return 0
        return (layout.height + tv.compoundPaddingTop + tv.compoundPaddingBottom - tv.height).coerceAtLeast(0)
    }

    private fun trackTop(): Float = thumbRadius + context.dp(6)
    private fun trackBottom(): Float = height - thumbRadius - context.dp(6)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val tv = target ?: return
        val max = maxScroll()
        if (max <= 0) return
        val top = trackTop()
        val bottom = trackBottom()
        if (bottom <= top) return
        val cx = width / 2f
        trackPaint.color = ColorUtils.setAlphaComponent(baseColor, 70)
        canvas.drawLine(cx, top, cx, bottom, trackPaint)
        val frac = (tv.scrollY.toFloat() / max).coerceIn(0f, 1f)
        val cy = top + frac * (bottom - top)
        thumbPaint.color = ColorUtils.setAlphaComponent(baseColor, if (dragging) 210 else 130)
        canvas.drawCircle(cx, cy, if (dragging) thumbRadius * 1.15f else thumbRadius, thumbPaint)
    }

    private fun scrollToTouch(y: Float) {
        val tv = target ?: return
        val max = maxScroll()
        if (max <= 0) return
        val top = trackTop()
        val bottom = trackBottom()
        if (bottom <= top) return
        val frac = ((y - top) / (bottom - top)).coerceIn(0f, 1f)
        tv.scrollTo(0, (frac * max).toInt())
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (maxScroll() <= 0) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = true
                parent?.requestDisallowInterceptTouchEvent(true)
                scrollToTouch(event.y)
            }
            MotionEvent.ACTION_MOVE -> scrollToTouch(event.y)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
                invalidate()
            }
        }
        return true
    }
}
