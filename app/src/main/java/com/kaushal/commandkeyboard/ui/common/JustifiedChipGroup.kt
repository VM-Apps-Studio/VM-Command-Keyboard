package com.kaushal.commandkeyboard.ui.common

import android.content.Context
import android.view.Gravity
import android.view.View
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

/**
 * A ChipGroup whose rows always fill the full width.
 *
 * - Chips keep their content-based width (short text = narrow chip, long text = wide chip).
 * - Rows are balanced: the same number of rows a normal wrap would need, but chips are spread so no row is
 *   left nearly empty (e.g. 4 chips become 2 + 2 instead of 3 + 1 when they do not fit on one line).
 * - The free space left in a row is shared equally by its chips, so every row ends exactly at the right edge.
 *
 * Selection behaviour (single selection, checked state) is unchanged: it is still a ChipGroup.
 */
class JustifiedChipGroup(context: Context) : ChipGroup(context) {

    private class Slot(val view: View, var x: Int, var y: Int, var w: Int, var h: Int)
    private val slots = ArrayList<Slot>()

    init { isSingleLine = false }

    override fun onViewAdded(child: View) {
        super.onViewAdded(child)
        if (child is Chip) {
            child.gravity = Gravity.CENTER
            child.textAlignment = View.TEXT_ALIGNMENT_CENTER
        }
    }

    private var useFallback = false

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (useFallback) { super.onMeasure(widthMeasureSpec, heightMeasureSpec); return }
        try { measureJustified(widthMeasureSpec, heightMeasureSpec) }
        catch (t: Throwable) {
            // Never let a layout problem kill the app: fall back to the normal ChipGroup layout.
            useFallback = true; slots.clear()
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    private fun measureJustified(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val widthMode = MeasureSpec.getMode(widthMeasureSpec)
        val widthSize = MeasureSpec.getSize(widthMeasureSpec)
        if (widthMode == MeasureSpec.UNSPECIFIED) { super.onMeasure(widthMeasureSpec, heightMeasureSpec); return }
        val avail = (widthSize - paddingLeft - paddingRight).coerceAtLeast(0)
        val gapH = chipSpacingHorizontal
        val gapV = chipSpacingVertical

        val children = (0 until childCount).map { getChildAt(it) }.filter { it.visibility != View.GONE }
        val natural = IntArray(children.size)
        children.forEachIndexed { i, c ->
            c.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            natural[i] = c.measuredWidth.coerceAtMost(avail)
        }
        val rows = JustifyMath.balancedRows(natural, avail, gapH)
        val widths = JustifyMath.stretch(natural, rows, avail, gapH)

        slots.clear()
        var y = paddingTop
        rows.forEachIndexed { r, row ->
            var x = paddingLeft
            var rowH = 0
            for (i in row) {
                val c = children[i]
                c.measure(MeasureSpec.makeMeasureSpec(widths[i], MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
                slots += Slot(c, x, y, widths[i], c.measuredHeight)
                x += widths[i] + gapH
                rowH = maxOf(rowH, c.measuredHeight)
            }
            y += rowH
            if (r < rows.size - 1) y += gapV
        }
        y += paddingBottom
        setMeasuredDimension(widthSize, resolveSize(y, heightMeasureSpec))
    }

    override fun onLayout(sizeChanged: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        if (useFallback) { super.onLayout(sizeChanged, left, top, right, bottom); return }
        val rtl = layoutDirection == View.LAYOUT_DIRECTION_RTL
        val width = right - left
        for (s in slots) {
            if (s.view.parent !== this) continue
            val l = if (rtl) width - s.x - s.w else s.x
            s.view.layout(l, s.y, l + s.w, s.y + s.h)
        }
    }
}

/** Pure row maths, unit-tested without Android. */
object JustifyMath {
    /** Greedy wrap with a width [limit]; returns rows of child indexes. */
    fun greedy(w: IntArray, limit: Int, gap: Int): List<List<Int>> {
        val rows = mutableListOf<MutableList<Int>>()
        var used = 0
        for (i in w.indices) {
            val need = if (rows.isEmpty() || rows.last().isEmpty()) w[i] else used + gap + w[i]
            if (rows.isEmpty() || (rows.last().isNotEmpty() && need > limit)) { rows += mutableListOf(i); used = w[i] }
            else { rows.last() += i; used = need }
        }
        return rows
    }

    /** Same row count as a normal wrap, but with the narrowest possible widest row (rows look even). */
    fun balancedRows(w: IntArray, avail: Int, gap: Int): List<List<Int>> {
        if (w.isEmpty()) return emptyList()
        val target = greedy(w, avail, gap).size
        if (target <= 1) return greedy(w, avail, gap)
        var lo = w.max(); var hi = avail.coerceAtLeast(lo)
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (greedy(w, mid, gap).size <= target) hi = mid else lo = mid + 1
        }
        return greedy(w, lo, gap)
    }

    /** Shares each row's free space equally, so every row fills [avail] exactly. */
    fun stretch(w: IntArray, rows: List<List<Int>>, avail: Int, gap: Int): IntArray {
        val out = w.copyOf()
        for (row in rows) {
            val used = row.sumOf { w[it] } + gap * (row.size - 1)
            val extra = (avail - used).coerceAtLeast(0)
            val each = extra / row.size
            var rest = extra - each * row.size
            for (i in row) { out[i] = w[i] + each + if (rest > 0) 1 else 0; if (rest > 0) rest-- }
        }
        return out
    }
}
