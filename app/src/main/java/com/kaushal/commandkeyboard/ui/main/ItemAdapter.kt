package com.kaushal.commandkeyboard.ui.main

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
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
    /** A small section heading (Pinned, Groups, ...). Not draggable. */
    data class Label(val text: String) : DisplayEntry() {
        override val stableId = "label_$text"
    }
}

/** Pinned commands and pinned groups live in the top zone; dragging never mixes the two zones. */
fun DisplayEntry.isPinnedEntry(): Boolean = when (this) {
    is DisplayEntry.Single -> row.item.isPinned
    is DisplayEntry.Group -> pinned
    is DisplayEntry.Label -> false
}

class ItemAdapter(
    private val onOpen: (ItemRow) -> Unit,
    private val onCopy: (ItemRow) -> Unit,
    private val onMenu: (ItemRow, View) -> Unit,
    private val onRenameGroup: (String, String) -> Unit = { _, _ -> },
    private val onTogglePinGroup: (String, Boolean) -> Unit = { _, _ -> },
    private val onUngroupItem: (ItemRow) -> Unit = {},
    private val onStartDrag: (RecyclerView.ViewHolder) -> Unit = {},
    /** (groupId, commands of the group in their new order, a command taken out of the group or null, taken out below?) */
    private val onMembersChanged: (String, List<ItemRow>, ItemRow?, Boolean) -> Unit = { _, _, _, _ -> },
    private val onDragState: (Boolean) -> Unit = {}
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

    /** Turns rows into cards: a group (2 or more rows sharing a groupId) becomes one entry. */
    fun buildEntries(rows: List<ItemRow>): List<DisplayEntry> {
        val out = mutableListOf<DisplayEntry>()
        val usedGroups = mutableSetOf<String>()
        val groupedMap = rows.filter { it.item.groupId.isNotBlank() }.groupBy { it.item.groupId }
        for (r in rows) {
            val gid = r.item.groupId
            if (gid.isNotBlank() && (groupedMap[gid]?.size ?: 0) >= 2) {
                if (usedGroups.add(gid)) {
                    val members = groupedMap[gid]!!
                    val title = members.firstOrNull { it.item.groupTitle.isNotBlank() }?.item?.groupTitle ?: "Command Group"
                    val pinned = members.any { it.item.groupPinned }
                    out.add(DisplayEntry.Group(gid, title, pinned, members))
                }
            } else {
                out.add(DisplayEntry.Single(r))
            }
        }
        return out
    }

    fun submitRows(rows: List<ItemRow>) = submitEntries(buildEntries(rows))

    fun submitEntries(list: List<DisplayEntry>) {
        entries.clear()
        entries.addAll(list)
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
        is DisplayEntry.Label -> 2
    }

    class LabelHolder(val tv: TextView) : RecyclerView.ViewHolder(tv)

    class SingleHolder(
        val root: MaterialCardView,
        val title: TextView,
        val preview: TextView,
        val meta: TextView,
        val copy: ImageButton,
        val more: ImageButton,
        val pinMark: android.widget.ImageView,
        var resetRunnable: Runnable? = null
    ) : RecyclerView.ViewHolder(root)

    class GroupHolder(
        val root: MaterialCardView,
        val title: TextView,
        val countBadge: TextView,
        val pinBtn: ImageButton,
        val renameBtn: ImageButton,
        val toggleBtn: ImageButton,
        val memberList: RecyclerView,
        val memberAdapter: MemberAdapter
    ) : RecyclerView.ViewHolder(root)

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val ctx = parent.context
        if (viewType == 2) {
            val tv = text(ctx, "", TextRole.HEADER).apply {
                layoutParams = RecyclerView.LayoutParams(-1, -2).apply { setMargins(ctx.dp(18), ctx.dp(14), ctx.dp(18), ctx.dp(2)) }
            }
            return LabelHolder(tv)
        }
        if (viewType == 1) {
            // The group name sits on its own tinted band (same colours in light and dark mode), so it stands
            // out from the commands inside the group.
            val onBand = ContextCompat.getColor(ctx, R.color.ck_on_primary_container)
            val title = text(ctx, "", TextRole.TITLE).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTypeface(typeface, Typeface.BOLD)
                textSize = 17f
                setTextColor(onBand)
            }
            val badge = text(ctx, "", TextRole.SMALL).apply {
                setPadding(ctx.dp(6), ctx.dp(2), ctx.dp(6), ctx.dp(2))
                setTextColor(onBand)
            }
            val pinBtn = iconButton(ctx, R.drawable.ic_pin).apply {
                layoutParams = LinearLayout.LayoutParams(ctx.dp(36), ctx.dp(36))
                setPadding(ctx.dp(6), ctx.dp(6), ctx.dp(6), ctx.dp(6))
            }
            val renameBtn = iconButton(ctx, R.drawable.ic_edit).apply {
                layoutParams = LinearLayout.LayoutParams(ctx.dp(36), ctx.dp(36))
                setPadding(ctx.dp(6), ctx.dp(6), ctx.dp(6), ctx.dp(6))
                imageTintList = ColorStateList.valueOf(onBand)
            }
            val toggleBtn = iconButton(ctx, R.drawable.ic_arrow_back).apply {
                layoutParams = LinearLayout.LayoutParams(ctx.dp(36), ctx.dp(36))
                setPadding(ctx.dp(6), ctx.dp(6), ctx.dp(6), ctx.dp(6))
                imageTintList = ColorStateList.valueOf(onBand)
            }
            val header = horizontal(ctx).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = ctx.dp(44)
                setBackgroundColor(ContextCompat.getColor(ctx, R.color.ck_primary_container))
                setPadding(ctx.dp(14), ctx.dp(2), ctx.dp(4), ctx.dp(2))
                addView(title, lp(0, -2, 1f))
                addView(badge, lp(-2, -2).margins(ctx, end = 4))
                addView(pinBtn)
                addView(renameBtn)
                addView(toggleBtn)
            }
            // The commands of a group are a small list of their own, so each one can be held and dragged
            // (reorder inside the group, or drag it out of the group to ungroup it).
            var memberHelper: ItemTouchHelper? = null
            val memberAdapter = MemberAdapter(onOpen, onCopy, onMenu) { vh -> memberHelper?.startDrag(vh) }
            val memberList = object : RecyclerView(ctx) {
                override fun onMeasure(widthSpec: Int, heightSpec: Int) {
                    super.onMeasure(widthSpec, View.MeasureSpec.makeMeasureSpec(Int.MAX_VALUE shr 2, View.MeasureSpec.AT_MOST))
                }
            }.apply {
                layoutManager = LinearLayoutManager(ctx)
                adapter = memberAdapter
                isNestedScrollingEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                itemAnimator = null
                clipToPadding = false
                setPadding(ctx.dp(8), ctx.dp(6), ctx.dp(8), ctx.dp(8))
            }
            memberHelper = createMemberHelper(memberList, memberAdapter) { parent.rootView as? ViewGroup }
            val col = vertical(ctx).apply {
                addView(header)
                addView(memberList, lp())
            }
            val root = card(ctx, col).apply {
                radius = ctx.dp(18).toFloat()
                strokeWidth = ctx.dp(2)
                layoutParams = RecyclerView.LayoutParams(-1, -2).apply {
                    setMargins(ctx.dp(12), ctx.dp(6), ctx.dp(12), ctx.dp(6))
                }
            }
            val holder = GroupHolder(root, title, badge, pinBtn, renameBtn, toggleBtn, memberList, memberAdapter)
            // Holding the name band moves the whole group.
            header.setOnLongClickListener { onStartDrag(holder); true }
            title.setOnLongClickListener { onStartDrag(holder); true }
            return holder
        }

        val title = text(ctx, "", TextRole.TITLE).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTypeface(typeface, Typeface.BOLD)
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
        val pinMark = android.widget.ImageView(ctx).apply {
            setImageResource(R.drawable.ic_pin)
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.ck_primary))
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
            minimumHeight = ctx.dp(102)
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
        return SingleHolder(c, title, preview, meta, copy, more, pinMark)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val isMergeTarget = position == mergeTargetPosition
        when (val entry = entries[position]) {
            is DisplayEntry.Single -> bindSingle(holder as SingleHolder, entry.row, isMergeTarget)
            is DisplayEntry.Group -> bindGroup(holder as GroupHolder, entry, isMergeTarget)
            is DisplayEntry.Label -> (holder as LabelHolder).tv.text = entry.text
        }
    }

    private fun bindSingle(h: SingleHolder, row: ItemRow, isMergeTarget: Boolean) {
        val ctx = h.root.context
        h.resetRunnable?.let { mainHandler.removeCallbacks(it) }
        h.copy.setImageResource(R.drawable.ic_content_copy)
        h.copy.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.ck_primary))

        h.root.strokeWidth = if (isMergeTarget) ctx.dp(4) else ctx.dp(1)
        h.root.strokeColor = ContextCompat.getColor(ctx, if (isMergeTarget) R.color.ck_primary else R.color.ck_surface_variant)
        h.root.setCardBackgroundColor(ContextCompat.getColor(ctx, if (isMergeTarget) R.color.ck_primary_container else R.color.ck_surface))
        h.root.scaleX = if (isMergeTarget) 1.03f else 1f
        h.root.scaleY = if (isMergeTarget) 1.03f else 1f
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
        h.root.strokeWidth = if (isMergeTarget) ctx.dp(4) else ctx.dp(2)
        h.root.strokeColor = ContextCompat.getColor(ctx, if (isMergeTarget || grp.pinned) R.color.ck_primary else R.color.ck_on_surface_variant)
        h.root.setCardBackgroundColor(ContextCompat.getColor(ctx, if (isMergeTarget) R.color.ck_primary_container else R.color.ck_surface_variant))
        h.root.scaleX = if (isMergeTarget) 1.03f else 1f
        h.root.scaleY = if (isMergeTarget) 1.03f else 1f

        h.title.text = grp.title
        h.countBadge.text = "${grp.members.size}"
        h.pinBtn.setImageResource(R.drawable.ic_pin)
        h.pinBtn.contentDescription = ctx.getString(if (grp.pinned) R.string.action_unpin else R.string.action_pin)
        h.pinBtn.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, if (grp.pinned) R.color.ck_primary else R.color.ck_on_primary_container))
        h.toggleBtn.rotation = if (isCollapsed) -90f else 90f

        h.title.setOnClickListener { onRenameGroup(grp.groupId, grp.title) }
        h.renameBtn.setOnClickListener { onRenameGroup(grp.groupId, grp.title) }
        h.pinBtn.setOnClickListener { onTogglePinGroup(grp.groupId, !grp.pinned) }
        h.toggleBtn.setOnClickListener {
            if (isCollapsed) collapsedGroups.remove(grp.groupId) else collapsedGroups.add(grp.groupId)
            notifyItemChanged(h.bindingAdapterPosition)
        }
        h.root.setOnLongClickListener {
            onStartDrag(h)
            true
        }

        h.memberList.visibility = if (isCollapsed) View.GONE else View.VISIBLE
        h.memberAdapter.submit(grp.groupId, grp.members, query)
    }

    private fun createMemberHelper(rv: RecyclerView, ma: MemberAdapter, hostOf: () -> ViewGroup?): ItemTouchHelper {
        var ghost: View? = null
        var ghostHost: ViewGroup? = null
        // While a command is held, a picture of it (with a highlighted border) is drawn in the window's top layer,
        // so it stays above the group box and every card below, however far it is dragged.
        fun showGhost(src: View) {
            val host = hostOf() ?: return
            if (src.width <= 0 || src.height <= 0) return
            val bmp = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            src.draw(Canvas(bmp))
            val ctx = src.context
            val g = android.widget.ImageView(ctx).apply {
                setImageBitmap(bmp)
                foreground = GradientDrawable().apply {
                    cornerRadius = ctx.dp(12).toFloat()
                    setColor(Color.TRANSPARENT)
                    setStroke(ctx.dp(3), ContextCompat.getColor(ctx, R.color.ck_primary))
                }
            }
            val sl = IntArray(2)
            val hl = IntArray(2)
            src.getLocationInWindow(sl)
            host.getLocationInWindow(hl)
            val x = sl[0] - hl[0]
            val y = sl[1] - hl[1]
            g.layout(x, y, x + src.width, y + src.height)
            host.overlay.add(g)
            ghost = g
            ghostHost = host
            src.alpha = 0f
        }
        fun hideGhost() {
            val g = ghost
            if (g != null) ghostHost?.overlay?.remove(g)
            ghost = null
            ghostHost = null
        }
        var dragging = false
        var draggedId = -1L
        var startOrder: List<Long> = emptyList()
        var outside = 0   // -1: dragged out above the group, 1: below, 0: still inside
        val callback = object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
            override fun isLongPressDragEnabled(): Boolean = false

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                    dragging = true
                    outside = 0
                    val rows = ma.current()
                    draggedId = rows.getOrNull(viewHolder.bindingAdapterPosition)?.item?.id ?: -1L
                    startOrder = rows.map { it.item.id }
                    showGhost(viewHolder.itemView)
                    onDragState(true)
                } else if (actionState == ItemTouchHelper.ACTION_STATE_IDLE && dragging) {
                    dragging = false
                    val rows = ma.current()
                    val dragged = rows.firstOrNull { it.item.id == draggedId }
                    val orderChanged = rows.map { it.item.id } != startOrder
                    val groupId = ma.groupId
                    val side = outside
                    outside = 0
                    draggedId = -1L
                    hideGhost()
                    onDragState(false)
                    if (side != 0 && dragged != null) onMembersChanged(groupId, rows, dragged, side > 0)
                    else if (orderChanged) onMembersChanged(groupId, rows, null, false)
                }
            }

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                viewHolder.itemView.alpha = 1f
            }

            override fun onChildDraw(
                c: Canvas, recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder,
                dX: Float, dY: Float, actionState: Int, isCurrentlyActive: Boolean
            ) {
                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
                if (!isCurrentlyActive || actionState != ItemTouchHelper.ACTION_STATE_DRAG) return
                val centerY = viewHolder.itemView.top + dY + viewHolder.itemView.height / 2f
                val margin = recyclerView.context.dp(20)
                val side = when {
                    centerY < -margin -> -1
                    centerY > recyclerView.height + margin -> 1
                    else -> 0
                }
                ghost?.translationX = dX
                ghost?.translationY = dY
                if (side != outside) {
                    outside = side
                    // A little see-through while outside the group: letting go there takes it out of the group.
                    ghost?.alpha = if (side != 0) 0.65f else 1f
                }
            }

            override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                ma.move(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}
        }
        val helper = ItemTouchHelper(callback)
        helper.attachToRecyclerView(rv)
        return helper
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

/** The commands inside one group: only the title and the copy button are shown (no code), to keep groups short. */
class MemberAdapter(
    private val onOpen: (ItemRow) -> Unit,
    private val onCopy: (ItemRow) -> Unit,
    private val onMenu: (ItemRow, View) -> Unit,
    private val onStartDrag: (RecyclerView.ViewHolder) -> Unit
) : RecyclerView.Adapter<MemberAdapter.VH>() {

    var groupId: String = ""
        private set
    private var query: String = ""
    private val rows = mutableListOf<ItemRow>()

    class VH(
        val root: MaterialCardView,
        val title: TextView,
        val copy: ImageButton,
        val more: ImageButton
    ) : RecyclerView.ViewHolder(root)

    fun current(): List<ItemRow> = rows.toList()

    fun submit(groupId: String, list: List<ItemRow>, query: String) {
        this.groupId = groupId
        this.query = query
        rows.clear()
        rows.addAll(list)
        notifyDataSetChanged()
    }

    fun move(from: Int, to: Int) {
        if (from !in rows.indices || to !in rows.indices) return
        val r = rows.removeAt(from)
        rows.add(to, r)
        notifyItemMoved(from, to)
    }

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val ctx = parent.context
        val title = text(ctx, "", TextRole.TITLE).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTypeface(typeface, Typeface.BOLD)
        }
        val copy = ItemAdapter.iconButton(ctx, R.drawable.ic_content_copy).apply {
            layoutParams = LinearLayout.LayoutParams(ctx.dp(44), ctx.dp(44)).apply { marginStart = ctx.dp(4) }
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.ck_primary))
        }
        val more = ItemAdapter.iconButton(ctx, R.drawable.ic_more_vert).apply {
            layoutParams = LinearLayout.LayoutParams(ctx.dp(32), ctx.dp(44))
            contentDescription = ctx.getString(R.string.action_more)
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.ck_on_surface_variant))
        }
        val inner = horizontal(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = ctx.dp(48)
            setPadding(ctx.dp(12), ctx.dp(2), ctx.dp(2), ctx.dp(2))
            addView(title, lp(0, -2, 1f))
            addView(copy)
            addView(more)
        }
        val c = card(ctx, inner).apply {
            radius = ctx.dp(12).toFloat()
            layoutParams = RecyclerView.LayoutParams(-1, -2).apply { setMargins(0, ctx.dp(3), 0, ctx.dp(3)) }
            isClickable = true
        }
        return VH(c, title, copy, more)
    }

    override fun onBindViewHolder(h: VH, position: Int) {
        val row = rows[position]
        val ctx = h.root.context
        h.title.text = highlight(ctx, row.item.title, query)
        h.copy.setImageResource(R.drawable.ic_content_copy)
        h.copy.contentDescription = ctx.getString(R.string.action_copy_item, row.item.title)
        h.copy.setOnClickListener {
            onCopy(row)
            h.copy.setImageResource(R.drawable.ic_check)
            h.copy.postDelayed({ h.copy.setImageResource(R.drawable.ic_content_copy) }, 1400L)
        }
        h.more.setOnClickListener { onMenu(row, it) }
        h.root.setOnClickListener { onOpen(row) }
        // Holding a command starts dragging it (no menu: the menu is on the three dots).
        h.root.setOnLongClickListener { onStartDrag(h); true }
    }
}
