package com.kaushal.commandkeyboard.ui.main

import android.content.Context
import android.content.res.ColorStateList
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.data.repo.ItemRow
import com.kaushal.commandkeyboard.domain.ItemType
import com.kaushal.commandkeyboard.ui.common.Labels
import com.kaushal.commandkeyboard.ui.common.MASK
import com.kaushal.commandkeyboard.ui.common.TextRole
import com.kaushal.commandkeyboard.ui.common.card
import com.kaushal.commandkeyboard.ui.common.color
import com.kaushal.commandkeyboard.ui.common.dimen
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.highlight
import com.kaushal.commandkeyboard.ui.common.horizontal
import com.kaushal.commandkeyboard.ui.common.lp
import com.kaushal.commandkeyboard.ui.common.margins
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.vertical

class ItemAdapter(
    private val onOpen: (ItemRow) -> Unit,
    private val onCopy: (ItemRow) -> Unit,
    private val onMenu: (ItemRow, View) -> Unit
) : ListAdapter<ItemRow, ItemAdapter.Holder>(Diff) {

    var query: String = ""
        set(v) { if (field != v) { field = v; notifyDataSetChanged() } }

    object Diff : DiffUtil.ItemCallback<ItemRow>() {
        override fun areItemsTheSame(a: ItemRow, b: ItemRow) = a.item.id == b.item.id
        override fun areContentsTheSame(a: ItemRow, b: ItemRow) = a == b
    }

    class Holder(
        val root: MaterialCardView,
        val title: TextView,
        val preview: TextView,
        val meta: TextView,
        val copy: ImageButton,
        val more: ImageButton,
        var resetRunnable: Runnable? = null
    ) : RecyclerView.ViewHolder(root)

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val ctx = parent.context
        val title = text(ctx, "", TextRole.TITLE).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val preview = text(ctx, "", TextRole.MONO).apply {
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            textSize = 13f
            setBackgroundColor(ctx.color(R.color.ck_surface_variant))
            setPadding(ctx.dp(8), ctx.dp(6), ctx.dp(8), ctx.dp(6))
        }
        val meta = text(ctx, "", TextRole.SMALL).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            textSize = 12f
        }
        val texts = vertical(ctx).apply {
            addView(title)
            addView(preview, lp().margins(ctx, top = 6))
            addView(meta, lp().margins(ctx, top = 6))
        }
        val copy = iconButton(ctx, R.drawable.ic_content_copy).apply {
            layoutParams = LinearLayout.LayoutParams(ctx.dp(42), ctx.dimen(R.dimen.touch_min)).apply {
                marginStart = ctx.dp(6)
            }
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.ck_primary))
        }
        val more = iconButton(ctx, R.drawable.ic_more_vert).apply {
            contentDescription = ctx.getString(R.string.action_more)
            layoutParams = LinearLayout.LayoutParams(ctx.dp(34), ctx.dimen(R.dimen.touch_min))
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.ck_on_surface_variant))
        }
        val row = horizontal(ctx).apply {
            gravity = android.view.Gravity.CENTER_VERTICAL
            minimumHeight = ctx.dp(106)
            setPadding(ctx.dp(14), ctx.dp(10), ctx.dp(4), ctx.dp(10))
            addView(texts, lp(0, -2, 1f))
            addView(copy)
            addView(more)
        }
        val c = card(ctx, row).apply {
            radius = ctx.dp(16).toFloat()
            layoutParams = RecyclerView.LayoutParams(-1, -2).apply {
                setMargins(ctx.dp(14), ctx.dp(5), ctx.dp(14), ctx.dp(5))
            }
            isClickable = true
            isFocusable = true
        }
        return Holder(c, title, preview, meta, copy, more)
    }

    override fun onBindViewHolder(h: Holder, position: Int) {
        val row = getItem(position)
        val ctx = h.root.context
        h.resetRunnable?.let { mainHandler.removeCallbacks(it) }
        h.copy.setImageResource(R.drawable.ic_content_copy)
        h.copy.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.ck_primary))

        h.title.text = highlight(ctx, row.item.title, query)
        h.preview.text = if (row.item.isSensitive) MASK else highlight(ctx, row.item.content.trim(), query)
        h.meta.text = meta(ctx, row)
        h.copy.contentDescription = ctx.getString(R.string.action_copy_item, row.item.title)
        h.root.contentDescription = row.item.title

        h.root.setOnClickListener { onOpen(row) }
        h.root.setOnLongClickListener {
            triggerCopyWithFeedback(h, row)
            true
        }
        h.copy.setOnClickListener {
            triggerCopyWithFeedback(h, row)
        }
        h.more.setOnClickListener { onMenu(row, it) }
    }

    private fun triggerCopyWithFeedback(h: Holder, row: ItemRow) {
        onCopy(row)
        h.resetRunnable?.let { mainHandler.removeCallbacks(it) }
        h.copy.setImageResource(R.drawable.ic_check)
        val r = Runnable {
            h.copy.setImageResource(R.drawable.ic_content_copy)
        }
        h.resetRunnable = r
        mainHandler.postDelayed(r, 1500L)
    }

    private fun meta(ctx: Context, row: ItemRow): String {
        val parts = mutableListOf(row.categoryName)
        if (!row.categoryActive) parts += ctx.getString(R.string.category_inactive_badge)
        parts += Labels.type(ctx, ItemType.from(row.item.typeLabel))
        if (row.item.isSensitive) parts += ctx.getString(R.string.badge_sensitive)
        if (row.item.isFavorite) parts += ctx.getString(R.string.badge_favorite)
        return parts.joinToString(" · ")
    }

    companion object {
        fun iconButton(ctx: Context, icon: Int): ImageButton = ImageButton(ctx).apply {
            setImageResource(icon)
            val tv = android.util.TypedValue()
            ctx.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)
            setBackgroundResource(tv.resourceId)
            val s = ctx.dimen(R.dimen.touch_min)
            layoutParams = LinearLayout.LayoutParams(s, s)
            scaleType = android.widget.ImageView.ScaleType.CENTER
        }
    }
}
