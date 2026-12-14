package com.kaushal.commandkeyboard.ui.main

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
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
import com.kaushal.commandkeyboard.ui.common.onPrimaryContainerColor
import com.kaushal.commandkeyboard.ui.common.primaryColor
import com.kaushal.commandkeyboard.ui.common.primaryContainerColor
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.vertical

sealed class DisplayEntry {
    abstract val stableId: String
    data class Single(val row: ItemRow) : DisplayEntry() {
        override val stableId = "item_${row.item.id}"
    }
    data class Group(
        val groupId: String,
        val title: String,
        val pinned: Boolean,
        val members: List<ItemRow>
    ) : DisplayEntry() {
        override val stableId = "grp_$groupId"
    }
}

/** Pinned commands and pinned groups live in the top zone; dragging never mixes the two zones. */
fun DisplayEntry.isPinnedEntry(): Boolean = when (this) {
    is DisplayEntry.Single -> row.item.isPinned
    is DisplayEntry.Group -> pinned
}

class ItemAdapter(
    private val onOpen: (ItemRow) -> Unit,
    private val onCopy: (ItemRow) -> Unit,
    private val onMenu: (ItemRow, View) -> Unit,
    private val onRenameGroup: (String, String) -> Unit = { _, _ -> },
    private val onTogglePinGroup: (String, Boolean) -> Unit = { _, _ -> },
    private val onUngroupItem: (ItemRow) -> Unit = {},
    private val onStartDrag: (RecyclerView.ViewHolder) -> Unit = {}
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val entries = mutableListOf<DisplayEntry>()
    private val collapsedGroups = mutableSetOf<String>()
    var mergeTargetPosition: Int = -1
        set(value) {
            if (field != value) {
                val old = field
                field = value
                // Posted: this is changed while a drag is being drawn, and RecyclerView must not be touched then.
                mainHandler.post {
                    if (old in entries.indices) notifyItemChanged(old)
                    if (value in entries.indices) notifyItemChanged(value)
                }
            }
        }

    var query: String = ""
        set(v) { if (field != v) { field = v; notifyDataSetChanged() } }

    fun currentEntries(): List<DisplayEntry> = entries.toList()

    fun submitRows(rows: List<ItemRow>) {
        entries.clear()
        val usedGroups = mutableSetOf<String>()
        val groupedMap = rows.filter { it.item.groupId.isNotBlank() }.groupBy { it.item.groupId }
        for (r in rows) {
            val gid = r.item.groupId
            if (gid.isNotBlank() && (groupedMap[gid]?.size ?: 0) >= 2) {
                if (usedGroups.add(gid)) {
                    val members = groupedMap[gid]!!
                    val title = members.firstOrNull { it.item.groupTitle.isNotBlank() }?.item?.groupTitle ?: ""
                    val pinned = members.any { it.item.groupPinned }
                    entries.add(DisplayEntry.Group(gid, title, pinned, members))
                }
            } else {
                entries.add(DisplayEntry.Single(r))
            }
        }
        notifyDataSetChanged()
    }

    fun swapEntries(from: Int, to: Int) {
        if (from !in entries.indices || to !in entries.indices) return
        val item = entries.removeAt(from)
        entries.add(to, item)
        notifyItemMoved(from, to)
    }

    override fun getItemCount(): Int = entries.size

    override fun getItemViewType(position: Int): Int = when (entries[position]) {
        is DisplayEntry.Single -> 0
        is DisplayEntry.Group -> 1
    }

    class SingleHolder(
        val root: MaterialCardView,
        val title: TextView,
        val preview: TextView,
        val meta: TextView,
        val copy: ImageButton,
        val more: ImageButton,
        val pinMark: ImageView,
        var resetRunnable: Runnable? = null
    ) : RecyclerView.ViewHolder(root)

    class GroupHolder(
        val root: MaterialCardView,
        val title: TextView,
        val countBadge: TextView,
        val pinBtn: ImageButton,
        val renameBtn: ImageButton,
        val toggleBtn: ImageButton,
        val childrenBox: LinearLayout
    ) : RecyclerView.ViewHolder(root)

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val ctx = parent.context
        val touchMin = ctx.dimen(R.dimen.touch_min)
        val padH = ctx.dimen(R.dimen.space_screen_horizontal)

        if (viewType == 1) {
            val onBand = ctx.onPrimaryContainerColor()
            val title = text(ctx, "", TextRole.TITLE).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(onBand)
            }
            val badge = text(ctx, "", TextRole.SMALL).apply {
                setPadding(ctx.dp(6), ctx.dp(2), ctx.dp(6), ctx.dp(2))
                setTextColor(onBand)
            }
            val pinBtn = iconButton(ctx, R.drawable.ic_pin).apply {
                layoutParams = LinearLayout.LayoutParams(touchMin, touchMin)
            }
            val renameBtn = iconButton(ctx, R.drawable.ic_edit).apply {
                contentDescription = ctx.getString(R.string.hint_group_name)
                layoutParams = LinearLayout.LayoutParams(touchMin, touchMin)
                imageTintList = ColorStateList.valueOf(onBand)
            }
            val toggleBtn = iconButton(ctx, R.drawable.ic_arrow_back).apply {
                contentDescription = ctx.getString(R.string.action_more)
                layoutParams = LinearLayout.LayoutParams(touchMin, touchMin)
                imageTintList = ColorStateList.valueOf(onBand)
            }
            val header = horizontal(ctx).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = touchMin
                setBackgroundColor(ctx.primaryContainerColor())
                setPadding(padH, ctx.dp(4), ctx.dp(4), ctx.dp(4))
                addView(title, lp(0, -2, 1f))
                addView(badge, lp(-2, -2).margins(ctx, end = 4))
                addView(pinBtn)
                addView(renameBtn)
                addView(toggleBtn)
            }
            val childrenBox = vertical(ctx).apply {
                setPadding(ctx.dp(8), ctx.dp(8), ctx.dp(8), ctx.dp(8))
            }
            val col = vertical(ctx).apply {
                addView(header)
                addView(childrenBox)
            }
            val root = card(ctx, col).apply {
                radius = ctx.resources.getDimension(R.dimen.radius_large)
                strokeWidth = ctx.dp(2)
                layoutParams = RecyclerView.LayoutParams(-1, -2).apply {
                    setMargins(padH, ctx.dp(6), padH, ctx.dp(6))
                }
            }
            return GroupHolder(root, title, badge, pinBtn, renameBtn, toggleBtn, childrenBox)
        }

        val title = text(ctx, "", TextRole.TITLE).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val preview = text(ctx, "", TextRole.MONO).apply {
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setBackgroundColor(ctx.color(R.color.ck_surface_variant))
            setPadding(ctx.dp(8), ctx.dp(6), ctx.dp(8), ctx.dp(6))
        }
        val meta = text(ctx, "", TextRole.SMALL).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val pinMark = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_pin)
            imageTintList = ColorStateList.valueOf(ctx.primaryColor())
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ctx.dp(16), ctx.dp(16)).apply { marginStart = ctx.dp(6) }
        }
        val titleRow = horizontal(ctx).apply {
            addView(title, lp(0, -2, 1f))
            addView(pinMark)
        }
        val texts = vertical(ctx).apply {
            addView(titleRow)
            addView(preview, lp().margins(ctx, top = 6))
            addView(meta, lp().margins(ctx, top = 6))
        }
        val copy = iconButton(ctx, R.drawable.ic_content_copy).apply {
            layoutParams = LinearLayout.LayoutParams(touchMin, touchMin).apply {
                marginStart = ctx.dp(8)
            }
            imageTintList = ColorStateList.valueOf(ctx.primaryColor())
        }
        val more = iconButton(ctx, R.drawable.ic_more_vert).apply {
            contentDescription = ctx.getString(R.string.action_more)
            layoutParams = LinearLayout.LayoutParams(touchMin, touchMin)
            imageTintList = ColorStateList.valueOf(ctx.color(R.color.ck_on_surface_variant))
        }
        val row = horizontal(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, ctx.dp(12), ctx.dp(4), ctx.dp(12))
            addView(texts, lp(0, -2, 1f))
            addView(copy)
            addView(more)
        }
        val c = card(ctx, row).apply {
            radius = ctx.resources.getDimension(R.dimen.radius_large)
            layoutParams = RecyclerView.LayoutParams(-1, -2).apply {
                setMargins(padH, ctx.dp(6), padH, ctx.dp(6))
            }
            isClickable = true
            isFocusable = true
        }
        return SingleHolder(c, title, preview, meta, copy, more, pinMark)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val isMergeTarget = position == mergeTargetPosition
        when (val entry = entries[position]) {
            is DisplayEntry.Single -> bindSingle(holder as SingleHolder, entry.row, isMergeTarget)
            is DisplayEntry.Group -> bindGroup(holder as GroupHolder, entry, isMergeTarget)
        }
    }

    private fun bindSingle(h: SingleHolder, row: ItemRow, isMergeTarget: Boolean) {
        val ctx = h.root.context
        h.resetRunnable?.let { mainHandler.removeCallbacks(it) }
        h.copy.setImageResource(R.drawable.ic_content_copy)
        h.copy.imageTintList = ColorStateList.valueOf(ctx.primaryColor())

        h.root.strokeWidth = if (isMergeTarget) ctx.dp(3) else ctx.dimen(R.dimen.border_width)
        h.root.strokeColor = if (isMergeTarget) ctx.primaryColor() else ctx.color(R.color.ck_outline)
        h.root.setCardBackgroundColor(if (isMergeTarget) ctx.primaryContainerColor() else ctx.color(R.color.ck_surface))
        h.root.scaleX = if (isMergeTarget) 1.02f else 1f
        h.root.scaleY = if (isMergeTarget) 1.02f else 1f
        h.pinMark.visibility = if (row.item.isPinned) View.VISIBLE else View.GONE

        h.title.text = highlight(ctx, row.item.title, query)
        h.preview.text = if (row.item.isSensitive) MASK else highlight(ctx, row.item.content.trim(), query)
        h.meta.text = meta(ctx, row)
        h.copy.contentDescription = ctx.getString(R.string.action_copy_item, row.item.title)

        h.root.setOnClickListener { onOpen(row) }
        h.root.setOnLongClickListener {
            onStartDrag(h)
            true
        }
        h.copy.setOnClickListener { triggerCopyWithFeedback(h, row) }
        h.more.setOnClickListener { onMenu(row, it) }
    }

    private fun bindGroup(h: GroupHolder, grp: DisplayEntry.Group, isMergeTarget: Boolean) {
        val ctx = h.root.context
        val isCollapsed = collapsedGroups.contains(grp.groupId)
        val resolvedTitle = grp.title.ifBlank { ctx.getString(R.string.group_default_name) }
        h.root.strokeWidth = if (isMergeTarget) ctx.dp(3) else ctx.dp(2)
        h.root.strokeColor = if (isMergeTarget || grp.pinned) ctx.primaryColor() else ctx.color(R.color.ck_outline)
        h.root.setCardBackgroundColor(if (isMergeTarget) ctx.primaryContainerColor() else ctx.color(R.color.ck_surface_variant))
        h.root.scaleX = if (isMergeTarget) 1.02f else 1f
        h.root.scaleY = if (isMergeTarget) 1.02f else 1f

        h.title.text = resolvedTitle
        h.countBadge.text = "${grp.members.size}"
        h.pinBtn.setImageResource(R.drawable.ic_pin)
        h.pinBtn.contentDescription = ctx.getString(if (grp.pinned) R.string.action_unpin else R.string.action_pin)
        h.pinBtn.imageTintList = ColorStateList.valueOf(if (grp.pinned) ctx.primaryColor() else ctx.onPrimaryContainerColor())
        h.toggleBtn.rotation = if (isCollapsed) -90f else 90f

        h.title.setOnClickListener { onRenameGroup(grp.groupId, resolvedTitle) }
        h.renameBtn.setOnClickListener { onRenameGroup(grp.groupId, resolvedTitle) }
        h.pinBtn.setOnClickListener { onTogglePinGroup(grp.groupId, !grp.pinned) }
        h.toggleBtn.setOnClickListener {
            if (isCollapsed) collapsedGroups.remove(grp.groupId) else collapsedGroups.add(grp.groupId)
            notifyItemChanged(h.bindingAdapterPosition)
        }
        h.root.setOnLongClickListener {
            onStartDrag(h)
            true
        }

        h.childrenBox.removeAllViews()
        h.childrenBox.visibility = if (isCollapsed) View.GONE else View.VISIBLE
        if (!isCollapsed) {
            grp.members.forEach { member ->
                h.childrenBox.addView(buildMemberCard(ctx, member))
            }
        }
    }

    /** Inside a group only the title and the copy button are shown (no code), to keep groups short. */
    private fun buildMemberCard(ctx: Context, row: ItemRow): View {
        val touchMin = ctx.dimen(R.dimen.touch_min)
        val title = text(ctx, "", TextRole.TITLE).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            text = highlight(ctx, row.item.title, query)
        }
        val copy = iconButton(ctx, R.drawable.ic_content_copy).apply {
            layoutParams = LinearLayout.LayoutParams(touchMin, touchMin).apply { marginStart = ctx.dp(8) }
            imageTintList = ColorStateList.valueOf(ctx.primaryColor())
            contentDescription = ctx.getString(R.string.action_copy_item, row.item.title)
            setOnClickListener {
                onCopy(row)
                setImageResource(R.drawable.ic_check)
                mainHandler.postDelayed({ setImageResource(R.drawable.ic_content_copy) }, 1400L)
            }
        }
        val more = iconButton(ctx, R.drawable.ic_more_vert).apply {
            layoutParams = LinearLayout.LayoutParams(touchMin, touchMin)
            contentDescription = ctx.getString(R.string.action_more)
            imageTintList = ColorStateList.valueOf(ctx.color(R.color.ck_on_surface_variant))
            setOnClickListener { onMenu(row, it) }
        }
        val innerRow = horizontal(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = touchMin
            setPadding(ctx.dp(12), ctx.dp(4), ctx.dp(4), ctx.dp(4))
            addView(title, lp(0, -2, 1f))
            addView(copy)
            addView(more)
        }
        return card(ctx, innerRow).apply {
            radius = ctx.resources.getDimension(R.dimen.radius_medium)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, ctx.dp(4), 0, ctx.dp(4)) }
            setOnClickListener { onOpen(row) }
            setOnLongClickListener { onMenu(row, it); true }
        }
    }

    private fun triggerCopyWithFeedback(h: SingleHolder, row: ItemRow) {
        onCopy(row)
        h.resetRunnable?.let { mainHandler.removeCallbacks(it) }
        h.copy.setImageResource(R.drawable.ic_check)
        val r = Runnable { h.copy.setImageResource(R.drawable.ic_content_copy) }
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
        fun iconButton(ctx: Context, icon: Int): ImageButton =
            com.kaushal.commandkeyboard.ui.common.iconButton(ctx, icon)
    }
}
