package com.kaushal.commandkeyboard.ui.main

import android.content.Intent
import android.graphics.Canvas
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.Menu
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ckApp
import com.kaushal.commandkeyboard.data.db.CategoryEntity
import com.kaushal.commandkeyboard.data.db.ItemEntity
import com.kaushal.commandkeyboard.data.repo.CategoryNameException
import com.kaushal.commandkeyboard.data.repo.ItemRow
import com.kaushal.commandkeyboard.data.repo.Library
import com.kaushal.commandkeyboard.domain.ListFilter
import com.kaushal.commandkeyboard.domain.SortOrder
import com.kaushal.commandkeyboard.ime.KeyboardStatus
import com.kaushal.commandkeyboard.ui.about.AboutActivity
import com.kaushal.commandkeyboard.ui.common.BaseActivity
import com.kaushal.commandkeyboard.ui.common.ButtonStyle
import com.kaushal.commandkeyboard.ui.common.ItemActions
import com.kaushal.commandkeyboard.ui.common.TextRole
import com.kaushal.commandkeyboard.ui.common.button
import com.kaushal.commandkeyboard.ui.common.TonalMenuItem
import com.kaushal.commandkeyboard.ui.common.focusAndSelectBaseName
import com.kaushal.commandkeyboard.ui.common.segmentedControl
import com.kaushal.commandkeyboard.ui.common.showTonalMenu
import com.kaushal.commandkeyboard.ui.common.softCard
import com.kaushal.commandkeyboard.ui.common.softInput
import com.kaushal.commandkeyboard.ui.common.styleTonalChip
import com.kaushal.commandkeyboard.ui.common.color
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.formatCount
import com.kaushal.commandkeyboard.ui.common.horizontal
import com.kaushal.commandkeyboard.ui.common.lp
import com.kaushal.commandkeyboard.ui.common.margins
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.vertical
import com.kaushal.commandkeyboard.ui.editor.EditorActivity
import com.kaushal.commandkeyboard.ui.importexport.ImportExportActivity
import com.kaushal.commandkeyboard.ui.onboarding.OnboardingActivity
import com.kaushal.commandkeyboard.ui.preview.PreviewActivity
import com.kaushal.commandkeyboard.ui.settings.SettingsActivity
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs

class MainActivity : BaseActivity() {
    private val vm: MainViewModel by viewModels()
    private lateinit var actions: ItemActions
    private lateinit var root: FrameLayout
    private lateinit var homeContainer: LinearLayout
    private lateinit var homeScroll: LinearLayout
    private lateinit var libraryPane: LinearLayout
    private lateinit var categoriesScroll: LinearLayout
    private var catRvView: RecyclerView? = null
    private lateinit var categoriesContainer: LinearLayout
    private lateinit var nav: BottomNavigationView
    private lateinit var fab: FloatingActionButton
    private lateinit var search: TextInputEditText
    private lateinit var segment: LinearLayout
    private lateinit var filterRow: LinearLayout
    private lateinit var categoryGroup: ChipGroup
    private lateinit var sortButton: android.widget.ImageButton
    private lateinit var countText: TextView
    private lateinit var list: RecyclerView
    private lateinit var stateBox: LinearLayout
    private lateinit var adapter: ItemAdapter
    private lateinit var touchHelper: ItemTouchHelper
    private lateinit var homeAdapter: ItemAdapter
    private lateinit var homeList: RecyclerView
    private lateinit var homeTouchHelper: ItemTouchHelper
    private var lastCategoriesKey = ""
    private var isDragging = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.post { com.kaushal.commandkeyboard.CrashReport.showIfAny(this) }
        actions = ItemActions(this) { root }
        root = FrameLayout(this)
        val column = vertical(this)

        homeScroll = vertical(this)
        homeContainer = vertical(this).apply { setPadding(dp(12), dp(8), dp(12), 0) }
        homeScroll.addView(homeContainer, lp())
        buildHomePinnedList()
        homeScroll.addView(homeList, lp(h = 0, weight = 1f))

        libraryPane = buildLibraryPane()

        categoriesScroll = vertical(this)
        categoriesContainer = vertical(this).apply { setPadding(dp(16), dp(8), dp(16), dp(4)) }
        categoriesScroll.addView(categoriesContainer, lp())

        val panes = FrameLayout(this).apply {
            addView(homeScroll, FrameLayout.LayoutParams(-1, -1))
            addView(libraryPane, FrameLayout.LayoutParams(-1, -1))
            addView(categoriesScroll, FrameLayout.LayoutParams(-1, -1))
        }
        nav = BottomNavigationView(this).apply {
            setBackgroundColor(color(R.color.ck_surface_container_low))
            menu.add(0, TAB_HOME, 0, R.string.tab_home).setIcon(R.drawable.ic_home)
            menu.add(0, TAB_LIBRARY, 1, R.string.tab_library).setIcon(R.drawable.ic_list)
            menu.add(0, TAB_CATEGORIES, 2, R.string.screen_categories).setIcon(R.drawable.ic_category)
            setOnItemSelectedListener { applyTab(it.itemId); true }
            labelVisibilityMode = com.google.android.material.navigation.NavigationBarView.LABEL_VISIBILITY_LABELED
            itemActiveIndicatorColor = android.content.res.ColorStateList.valueOf(color(R.color.ck_primary_container))
            itemIconTintList = android.content.res.ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(color(R.color.ck_on_primary_container), color(R.color.ck_on_surface_variant)))
        }
        column.addView(panes, lp(h = 0, weight = 1f))
        column.addView(nav, lp())
        root.addView(column, FrameLayout.LayoutParams(-1, -1))

        fab = FloatingActionButton(this).apply {
            setImageResource(R.drawable.ic_add)
            customSize = dp(48)
            contentDescription = getString(R.string.action_add_item)
            androidx.appcompat.widget.TooltipCompat.setTooltipText(this, getString(R.string.action_add_item))
            setOnClickListener { openEditor(null) }
        }
        root.addView(fab, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply {
            setMargins(dp(16), dp(16), dp(16), dp(96))
        })
        nav.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val want = v.height + dp(16)
            (fab.layoutParams as FrameLayout.LayoutParams).let { if (it.bottomMargin != want) { it.bottomMargin = want; fab.layoutParams = it } }
        }
        setScreen(R.string.app_name, false, root)
        buildMenu()

        if (savedInstanceState == null) {
            vm.sort.value = SortOrder.CUSTOM
            showTab(TAB_HOME)
            if (!ckApp.settings.onboardingDone) startActivity(Intent(this, OnboardingActivity::class.java))
        } else showTab(savedInstanceState.getInt(KEY_TAB, TAB_HOME))
        handleIntent(intent)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.view.collect { if (!isDragging) render(it) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handleIntent(intent) }

    private fun handleIntent(intent: Intent?) {
        val cat = intent?.getLongExtra(EXTRA_CATEGORY, -1L) ?: -1L
        if (cat > 0) {
            vm.filter.value = ListFilter.ALL; vm.categoryId.value = cat
            showTab(TAB_LIBRARY)
            intent?.removeExtra(EXTRA_CATEGORY)
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshSettings()
        (vm.view.value.state as? LoadState.Ready)?.let { renderHome(it.library) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_TAB, nav.selectedItemId)
    }

    private fun buildMenu() {
        val m: Menu = toolbar.menu
        m.add(0, 1, 0, R.string.screen_settings).setIcon(R.drawable.ic_settings).setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_NEVER)
        m.add(0, 3, 2, R.string.screen_import_export)
        m.add(0, 4, 3, R.string.screen_keyboard_setup)
        m.add(0, 5, 4, R.string.screen_about)
        toolbar.setOnMenuItemClickListener {
            val target = when (it.itemId) {
                1 -> SettingsActivity::class.java
                3 -> ImportExportActivity::class.java; 4 -> OnboardingActivity::class.java
                else -> AboutActivity::class.java
            }
            startActivity(Intent(this, target)); true
        }
    }

    private fun applyTab(id: Int) {
        homeScroll.visibility = if (id == TAB_HOME) View.VISIBLE else View.GONE
        libraryPane.visibility = if (id == TAB_LIBRARY) View.VISIBLE else View.GONE
        categoriesScroll.visibility = if (id == TAB_CATEGORIES) View.VISIBLE else View.GONE
        fab.visibility = if (id == TAB_CATEGORIES) View.GONE else View.VISIBLE
    }

    private fun showTab(id: Int) {
        applyTab(id)
        if (nav.selectedItemId != id) nav.selectedItemId = id
    }

    private fun buildLibraryPane(): LinearLayout {
        val pane = vertical(this)
        val (til, searchEt) = softInput(
            this,
            hintRes = R.string.search_hint,
            clearable = true,
            startIconRes = R.drawable.ic_search,
            compact = true
        )
        search = searchEt.apply {
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { vm.query.value = s?.toString() ?: "" }
            })
        }
        pane.addView(til, lp().margins(this, top = 2, start = 16, end = 16))

        val filters = listOf(ListFilter.ALL, ListFilter.FAVORITES, ListFilter.RECENT)
        segment = segmentedControl(
            this,
            listOf(
                R.string.filter_all to (vm.filter.value == ListFilter.ALL),
                R.string.filter_favorites to (vm.filter.value == ListFilter.FAVORITES),
                R.string.filter_recent to (vm.filter.value == ListFilter.RECENT)
            ),
            heightDp = 34
        ) { idx -> vm.filter.value = filters[idx] }
        sortButton = android.widget.ImageButton(this).apply {
            setImageResource(R.drawable.ic_sort)
            imageTintList = android.content.res.ColorStateList.valueOf(color(R.color.ck_on_surface_variant))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(color(R.color.ck_surface_container_high))
                cornerRadius = dp(12).toFloat()
            }
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { showSortMenu(it) }
        }
        filterRow = horizontal(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(segment, lp(0, -2, 1f))
            addView(sortButton, lp(dp(40), dp(40)).margins(this@MainActivity, start = 8))
        }
        pane.addView(filterRow, lp().margins(this, top = 6, start = 16, end = 16))

        categoryGroup = ChipGroup(this).apply { isSingleLine = true; isSingleSelection = true; isSelectionRequired = true; chipSpacingHorizontal = dp(8) }
        pane.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; setPadding(dp(16), 0, dp(16), 0); clipToPadding = false
            addView(categoryGroup)
        }, lp())

        countText = text(this, "", TextRole.SMALL)
        pane.addView(countText, lp().margins(this, top = 4, start = 16, end = 16, bottom = 4))

        adapter = ItemAdapter(
            onOpen = { openEditor(it.item.id) },
            onCopy = { actions.copy(it.item) },
            onMenu = { row, anchor -> showRowMenu(row, anchor) },
            onRenameGroup = { gid, current -> askGroupRename(gid, current) },
            onTogglePinGroup = { gid, pin -> lifecycleScope.launch { ckApp.library.setGroupPinned(gid, pin) } },
            onUngroupItem = { row -> confirmOrUngroup(row) },
            onStartDrag = { vh -> touchHelper.startDrag(vh) },
            onMembersChanged = { gid, ordered, out, below -> persistMembers(gid, ordered, out, below) },
            onDragState = { isDragging = it }
        )
        list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            this.adapter = this@MainActivity.adapter
            clipToPadding = false; setPadding(0, dp(4), 0, dp(88))
        }
        (list.itemAnimator as? androidx.recyclerview.widget.SimpleItemAnimator)?.supportsChangeAnimations = false
        touchHelper = buildDragHelper(list, adapter, restrictUnpinned = false)

        stateBox = vertical(this).apply { gravity = Gravity.CENTER; setPadding(dp(24), dp(32), dp(24), dp(32)) }
        val frame = FrameLayout(this).apply {
            addView(list, FrameLayout.LayoutParams(-1, -1)); addView(stateBox, FrameLayout.LayoutParams(-1, -2))
        }
        pane.addView(frame, lp(h = 0, weight = 1f))
        return pane
    }

    /** The list on the Home tab: same cards, same drag-to-reorder / drag-to-group as the Library. */
    private fun buildHomePinnedList() {
        homeAdapter = ItemAdapter(
            onOpen = { openEditor(it.item.id) },
            onCopy = { actions.copy(it.item) },
            onMenu = { row, anchor -> showRowMenu(row, anchor) },
            onRenameGroup = { gid, current -> askGroupRename(gid, current) },
            onTogglePinGroup = { gid, pin -> lifecycleScope.launch { ckApp.library.setGroupPinned(gid, pin) } },
            onUngroupItem = { row -> confirmOrUngroup(row) },
            onStartDrag = { vh -> homeTouchHelper.startDrag(vh) },
            onMembersChanged = { gid, ordered, out, below -> persistMembers(gid, ordered, out, below) },
            onDragState = { isDragging = it }
        )
        homeList = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            this.adapter = this@MainActivity.homeAdapter
            clipToPadding = false
            setPadding(0, dp(4), 0, dp(96))
        }
        (homeList.itemAnimator as? androidx.recyclerview.widget.SimpleItemAnimator)?.supportsChangeAnimations = false
        homeTouchHelper = buildDragHelper(homeList, homeAdapter, restrictUnpinned = true)
    }

    /**
     * Long-press a card, then drag. Moving it past other cards changes the order. Holding it still over another
     * card (or touching the edge of a group) for a moment outlines that card; letting go then makes or joins a
     * group. Pinned and not-pinned cards never mix. Everything is tracked by stable ids (the held view is null
     * when the gesture ends).
     * [restrictUnpinned]: on Home the unpinned Favorites/Recent are ordered by use, so only groups can be reordered there.
     */
    private fun buildDragHelper(rv: RecyclerView, ad: ItemAdapter, restrictUnpinned: Boolean): ItemTouchHelper {
        val handler = Handler(Looper.getMainLooper())
        var active = false
        var draggedId: String? = null
        var hoverId: String? = null
        var hoverReady = false
        val hoverRunnable = Runnable {
            val id = hoverId
            if (id != null) {
                val pos = ad.currentEntries().indexOfFirst { it.stableId == id }
                if (pos >= 0) {
                    hoverReady = true
                    ad.mergeTargetPosition = pos
                    rv.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                }
            }
        }
        fun clearHover() {
            handler.removeCallbacks(hoverRunnable)
            hoverId = null
            hoverReady = false
            ad.mergeTargetPosition = -1
        }
        fun canReorder(a: DisplayEntry, b: DisplayEntry): Boolean {
            if (a is DisplayEntry.Label || b is DisplayEntry.Label) return false
            if (a.isPinnedEntry() != b.isPinnedEntry()) return false
            if (restrictUnpinned && !a.isPinnedEntry()) return a is DisplayEntry.Group && b is DisplayEntry.Group
            return true
        }

        val callback = object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
            override fun isLongPressDragEnabled(): Boolean = false

            override fun getMovementFlags(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int {
                val e = ad.currentEntries().getOrNull(viewHolder.bindingAdapterPosition)
                return if (e == null || e is DisplayEntry.Label) 0 else super.getMovementFlags(recyclerView, viewHolder)
            }

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                    active = true
                    isDragging = true
                    draggedId = ad.currentEntries().getOrNull(viewHolder.bindingAdapterPosition)?.stableId
                    viewHolder.itemView.alpha = 0.9f
                } else if (actionState == ItemTouchHelper.ACTION_STATE_IDLE && active) {
                    val entries = ad.currentEntries()
                    val dragPos = entries.indexOfFirst { it.stableId == draggedId }
                    val targetPos = if (hoverReady) entries.indexOfFirst { it.stableId == hoverId } else -1
                    clearHover()
                    draggedId = null
                    active = false
                    isDragging = false
                    persistDragResult(ad, dragPos, targetPos, restrictUnpinned)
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
                val entries = ad.currentEntries()
                val dragged = entries.getOrNull(viewHolder.bindingAdapterPosition) ?: return
                if (dragged !is DisplayEntry.Single) return   // only a single command can be dropped into a group

                val top = viewHolder.itemView.top + dY
                val bottom = top + viewHolder.itemView.height
                var best: String? = null
                var bestRatio = 0f
                val dragHeight = viewHolder.itemView.height.toFloat()
                for (i in 0 until recyclerView.childCount) {
                    val child = recyclerView.getChildAt(i)
                    if (child === viewHolder.itemView) continue
                    val pos = recyclerView.getChildAdapterPosition(child)
                    if (pos == RecyclerView.NO_POSITION) continue
                    val other = entries.getOrNull(pos) ?: continue
                    if (other is DisplayEntry.Label) continue
                    if (other.isPinnedEntry() != dragged.isPinnedEntry()) continue
                    val overlap = minOf(bottom, child.bottom.toFloat()) - maxOf(top, child.top.toFloat())
                    // Measured against the smaller of the two cards: a group (however many commands it holds)
                    // is tall, so measuring against its whole height could never reach "half covered".
                    val ratio = overlap / minOf(child.height.toFloat(), dragHeight)
                    // Touching the edge of a group is enough; on a single card more than half must be covered.
                    val needed = if (other is DisplayEntry.Group) 0.3f else 0.55f
                    if (ratio >= needed && ratio > bestRatio) { bestRatio = ratio; best = other.stableId }
                }
                if (best != hoverId) {
                    handler.removeCallbacks(hoverRunnable)
                    hoverId = best
                    hoverReady = false
                    ad.mergeTargetPosition = -1
                    if (best != null) handler.postDelayed(hoverRunnable, 400L)
                }
            }

            override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
                if (hoverReady) return false
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                val es = ad.currentEntries()
                val a = es.getOrNull(from) ?: return false
                val b = es.getOrNull(to) ?: return false
                if (!canReorder(a, b)) return false
                ad.swapEntries(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}
        }
        val helper = ItemTouchHelper(callback)
        helper.attachToRecyclerView(rv)
        return helper
    }

    private fun libraryInOrder(): List<ItemEntity>? =
        (vm.view.value.state as? LoadState.Ready)?.library?.items
            ?.map { it.item }
            ?.sortedWith(compareBy<ItemEntity> { it.customOrder }.thenBy { it.id })

    /** Saves what a drop did: a new/bigger group, or a new order. Only the commands involved are touched. */
    private fun persistDragResult(ad: ItemAdapter, draggedPos: Int, mergeTargetPos: Int, restrictUnpinned: Boolean) {
        val entries = ad.currentEntries()
        val all = libraryInOrder() ?: return
        val groupName = getString(R.string.group_default_name)
        val dragged = entries.getOrNull(draggedPos) ?: return
        var newGroupId: String? = null
        val result: List<ItemEntity>

        val target = entries.getOrNull(mergeTargetPos)
        if (dragged is DisplayEntry.Single && target != null && mergeTargetPos != draggedPos && target !is DisplayEntry.Label) {
            // Join: the dragged command goes right after the last command of the target.
            val gid: String
            val title: String
            val pin: Boolean
            val targetIds: Set<Long>
            when (target) {
                is DisplayEntry.Single -> {
                    gid = UUID.randomUUID().toString()
                    newGroupId = gid
                    title = groupName
                    pin = target.row.item.isPinned
                    targetIds = setOf(target.row.item.id)
                }
                is DisplayEntry.Group -> {
                    gid = target.groupId
                    title = target.title
                    pin = target.pinned
                    targetIds = target.members.map { it.item.id }.toSet()
                }
                is DisplayEntry.Label -> return
            }
            val draggedItemId = dragged.row.item.id
            val without = all.filter { it.id != draggedItemId }
            val lastIdx = without.indexOfLast { it.id in targetIds }
            if (lastIdx < 0) return
            val moved = all.first { it.id == draggedItemId }.copy(groupId = gid, groupTitle = title, groupPinned = pin, isPinned = false)
            val updated = without.map {
                if (it.id in targetIds) it.copy(groupId = gid, groupTitle = title, groupPinned = pin, isPinned = false) else it
            }.toMutableList()
            updated.add(lastIdx + 1, moved)
            result = updated
        } else {
            // Reorder: the cards of the same kind take the places of the same cards, in their new order.
            fun zone(e: DisplayEntry): Int = when {
                e is DisplayEntry.Label -> -1
                e.isPinnedEntry() -> 0
                restrictUnpinned && e is DisplayEntry.Group -> 1
                restrictUnpinned -> 2
                else -> 1
            }
            val z = zone(dragged)
            val flat = mutableListOf<ItemEntity>()
            for (e in entries) {
                if (zone(e) != z) continue
                when (e) {
                    is DisplayEntry.Single -> flat.add(e.row.item)
                    is DisplayEntry.Group -> e.members.forEach { flat.add(it.item) }
                    is DisplayEntry.Label -> {}
                }
            }
            val ids = flat.map { it.id }.toSet()
            val slots = all.indices.filter { all[it].id in ids }
            if (slots.size != flat.size) return
            val reordered = all.toMutableList()
            flat.forEachIndexed { i, e -> reordered[slots[i]] = e }
            result = reordered
        }

        if (ad === adapter) vm.sort.value = SortOrder.CUSTOM
        val groupToName = newGroupId
        lifecycleScope.launch {
            ckApp.library.saveOrderAndGroups(result)
            if (groupToName != null) askGroupRename(groupToName, groupName)
        }
    }

    /** Commands inside a group were reordered, or one was dragged out of the group (ungrouped). */
    private fun persistMembers(groupId: String, ordered: List<ItemRow>, out: ItemRow?, below: Boolean) {
        val all = libraryInOrder() ?: return
        val byId = all.associateBy { it.id }
        val orderedIds = ordered.map { it.item.id }
        val outId = out?.item?.id
        val groupPinned = all.any { it.groupId == groupId && it.groupPinned }
        val keep = orderedIds.filter { it != outId }.mapNotNull { byId[it] }
        // members hidden by a filter stay in the group, after the visible ones
        val hidden = all.filter { it.groupId == groupId && it.id !in orderedIds }
        val taken = outId?.let { byId[it] }?.copy(groupId = "", groupTitle = "", groupPinned = false, isPinned = groupPinned)

        val result = mutableListOf<ItemEntity>()
        var emitted = false
        for (e in all) {
            if (e.groupId == groupId) {
                if (!emitted) {
                    emitted = true
                    if (taken != null && !below) result.add(taken)
                    result.addAll(keep)
                    result.addAll(hidden)
                    if (taken != null && below) result.add(taken)
                }
            } else {
                result.add(e)
            }
        }
        lifecycleScope.launch { ckApp.library.saveOrderAndGroups(result) }
    }

    private fun askChangeCategory(row: ItemRow) {
        val lib = (vm.view.value.state as? LoadState.Ready)?.library ?: return
        val targets = lib.categories.filter { it.isActive && it.id != row.item.categoryId }
        if (targets.isEmpty()) return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.action_change_category)
            .setItems(targets.map { it.name }.toTypedArray()) { _, which ->
                lifecycleScope.launch { ckApp.library.setItemCategory(row.item.id, targets[which].id) }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun confirmOrUngroup(row: ItemRow) {
        val stateReady = vm.view.value.state as? LoadState.Ready ?: return
        val allOrdered = stateReady.library.items
            .sortedWith(compareBy<ItemRow> { it.item.customOrder }.thenBy { it.item.id })
            .map {
                if (it.item.id == row.item.id) it.item.copy(groupId = "", groupTitle = "", groupPinned = false, isPinned = row.item.groupPinned)
                else it.item
            }
        lifecycleScope.launch {
            ckApp.library.saveOrderAndGroups(allOrdered)
            Snackbar.make(root, "Ungrouped: ${row.item.title}", Snackbar.LENGTH_SHORT).show()
        }
    }

    private fun askGroupRename(groupId: String, currentTitle: String) {
        val (til, et) = softInput(this, hintRes = R.string.hint_group_name, compact = true)
        et.setText(currentTitle)
        val box = vertical(this).apply { setPadding(dp(24), dp(8), dp(24), 0); addView(til, lp()) }
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.hint_group_name))
            .setView(box)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_save) { _, _ ->
                lifecycleScope.launch { ckApp.library.renameGroup(groupId, et.text.toString()) }
            }.show()
        focusAndSelectBaseName(et)
    }

    private fun showSortMenu(anchor: View) {
        showTonalMenu(
            this,
            anchor,
            listOf(
                TonalMenuItem(0, getString(R.string.sort_custom), R.drawable.ic_sort),
                TonalMenuItem(1, getString(R.string.sort_title_az), R.drawable.ic_sort)
            )
        ) { id ->
            vm.sort.value = if (id == 0) SortOrder.CUSTOM else SortOrder.TITLE_AZ
        }
    }

    private fun showRowMenu(row: ItemRow, anchor: View) {
        val items = buildList {
            add(TonalMenuItem(1, getString(if (row.item.isFavorite) R.string.action_unfavorite else R.string.action_favorite), R.drawable.ic_star))
            if (row.item.groupId.isBlank()) {
                add(TonalMenuItem(7, getString(if (row.item.isPinned) R.string.action_unpin else R.string.action_pin), R.drawable.ic_pin))
            } else {
                add(TonalMenuItem(6, getString(R.string.action_ungroup), R.drawable.ic_close))
            }
            add(TonalMenuItem(8, getString(R.string.action_change_category), R.drawable.ic_category))
            add(TonalMenuItem(2, getString(R.string.action_duplicate), R.drawable.ic_add))
            add(TonalMenuItem(3, getString(R.string.action_copy_content), R.drawable.ic_content_copy))
            add(TonalMenuItem(4, getString(R.string.action_preview), R.drawable.ic_visibility))
            add(TonalMenuItem(5, getString(R.string.action_delete), R.drawable.ic_delete, destructive = true))
        }
        showTonalMenu(this, anchor, items) { id ->
            when (id) {
                1 -> actions.toggleFavorite(row.item)
                2 -> actions.duplicate(row.item)
                3 -> actions.copy(row.item)
                4 -> startActivity(Intent(this@MainActivity, PreviewActivity::class.java).putExtra(PreviewActivity.EXTRA_ID, row.item.id))
                5 -> actions.delete(row.item)
                6 -> confirmOrUngroup(row)
                8 -> askChangeCategory(row)
                7 -> lifecycleScope.launch { ckApp.library.setItemPinned(row.item.id, !row.item.isPinned) }
            }
        }
    }

    private fun render(v: LibraryView) {
        sortButton.contentDescription = "Sort"
        sortButton.isEnabled = vm.filter.value != ListFilter.RECENT && v.query.isBlank()
        sortButton.alpha = if (sortButton.isEnabled) 1f else 0.45f
        val activeIdx = when (vm.filter.value) {
            ListFilter.ALL -> 0
            ListFilter.FAVORITES -> 1
            ListFilter.RECENT -> 2
        }
        for (i in 0 until segment.childCount) {
            val tv = segment.getChildAt(i) as TextView
            val active = i == activeIdx
            tv.setTextColor(color(if (active) R.color.ck_on_primary_container else R.color.ck_on_surface_variant))
            tv.setTypeface(android.graphics.Typeface.DEFAULT, if (active) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            tv.background = android.graphics.drawable.GradientDrawable().apply {
                setColor(if (active) color(R.color.ck_primary_container) else android.graphics.Color.TRANSPARENT)
                cornerRadius = dp(17).toFloat()
            }
        }
        when (val s = v.state) {
            LoadState.Loading -> showState(loading = true, message = R.string.state_loading)
            is LoadState.Error -> showState(message = R.string.state_error)
            is LoadState.Ready -> {
                renderCategories(s.library)
                renderHome(s.library)
                renderCategoriesTab(s.library)
                adapter.query = v.query
                adapter.submitRows(v.rows)
                countText.text = getString(R.string.count_items, formatCount(v.rows.size))
                when {
                    s.library.items.isEmpty() -> showState(message = R.string.empty_library,
                        action = R.string.action_add_first) { openEditor(null) }
                    v.rows.isEmpty() && v.query.isNotBlank() -> showState(message = R.string.no_match,
                        action = R.string.action_add_as_new) { openEditor(null, prefillTitle = v.query) }
                    v.rows.isEmpty() -> showState(message = R.string.empty_filter)
                    else -> stateBox.visibility = View.GONE
                }
            }
        }
    }

    private fun showState(loading: Boolean = false, message: Int, action: Int? = null, onAction: (() -> Unit)? = null) {
        stateBox.removeAllViews()
        stateBox.visibility = View.VISIBLE
        if (loading) stateBox.addView(ProgressBar(this))
        stateBox.addView(text(this, message).apply { gravity = Gravity.CENTER }, lp().margins(this, top = 8))
        if (action != null && onAction != null) stateBox.addView(button(this, action) { onAction() }, lp(-2, -2).margins(this, top = 16))
    }

    private fun renderCategories(lib: Library) {
        val key = lib.categories.joinToString { "${it.id}:${it.name}:${it.isActive}" } + vm.categoryId.value
        if (key == lastCategoriesKey) return
        lastCategoriesKey = key
        categoryGroup.removeAllViews()
        categoryGroup.addView(Chip(this).apply {
            id = View.generateViewId(); setText(R.string.filter_all_categories); isCheckable = true; styleTonalChip(this, this@MainActivity)
            isChecked = vm.categoryId.value == null
            setOnClickListener { vm.categoryId.value = null; lastCategoriesKey = "" }
        })
        lib.categories.forEach { c ->
            categoryGroup.addView(Chip(this).apply {
                id = View.generateViewId(); isCheckable = true; styleTonalChip(this, this@MainActivity)
                text = if (c.isActive) c.name else getString(R.string.category_with_inactive, c.name)
                isChecked = vm.categoryId.value == c.id
                setOnClickListener { vm.categoryId.value = c.id; lastCategoriesKey = "" }
            })
        }
    }

    private fun renderHome(lib: Library) {
        if (isDragging) return
        homeContainer.removeAllViews()
        val s = ckApp.settings
        if (!KeyboardStatus.isEnabled(this)) {
            homeContainer.addView(infoCard(R.string.home_setup_title, R.string.home_setup_body, R.string.action_setup_keyboard) {
                startActivity(Intent(this, OnboardingActivity::class.java))
            })
        }
        if (!s.starterOffered && lib.items.isEmpty()) {
            homeContainer.addView(infoCard(R.string.starter_title, R.string.starter_body, R.string.action_add_starter,
                secondary = R.string.action_no_thanks, onSecondary = { s.starterOffered = true; renderHome(lib) }) {
                s.starterOffered = true
                lifecycleScope.launch { ckApp.library.addStarterItems(getString(R.string.starter_note)) }
            })
        }

        val ordered = lib.items.sortedWith(compareBy<ItemRow> { it.item.customOrder }.thenBy { it.item.id })
        val groupsMap = ordered.filter { it.item.groupId.isNotBlank() }.groupBy { it.item.groupId }
        val validGroups = groupsMap.filter { it.value.size >= 2 }
        val pinnedGroupIds = validGroups.filter { e -> e.value.any { it.item.groupPinned } }.keys
        val pinnedRows = ordered.filter {
            it.item.groupId in pinnedGroupIds || (it.item.isPinned && it.item.groupId !in validGroups.keys)
        }
        val otherGroupRows = ordered.filter { it.item.groupId in validGroups.keys && it.item.groupId !in pinnedGroupIds }
        // A plain command: not pinned, not inside any group (those are shown in their own place).
        fun plain(r: ItemRow) = !r.item.isPinned && r.item.groupId !in validGroups.keys

        val favs = ordered.filter { it.item.isFavorite && plain(it) }
        val recent = if (favs.isEmpty() && validGroups.isEmpty() && pinnedRows.isEmpty()) ordered.take(12)
        else lib.recent.filter { r -> plain(r) && favs.none { it.item.id == r.item.id } }

        // Everything on Home is one list, so every card can be held, dragged, grouped and ungrouped here too.
        val entries = mutableListOf<DisplayEntry>()
        fun section(title: Int, rows: List<ItemRow>) {
            if (rows.isEmpty()) return
            entries.add(DisplayEntry.Label(getString(title)))
            entries.addAll(homeAdapter.buildEntries(rows))
        }
        section(R.string.home_pinned, pinnedRows)
        section(R.string.home_groups, otherGroupRows)
        section(R.string.filter_favorites, favs)
        section(R.string.home_recent, recent)
        homeAdapter.query = ""
        homeAdapter.submitEntries(entries)
    }

    private var highlightCategoryId = -1L
    private var catDragList = mutableListOf<CategoryEntity>()
    private var isCatDragging = false

    private fun renderCategoriesTab(lib: Library) {
        if (isCatDragging) return
        categoriesContainer.removeAllViews()
        categoriesContainer.addView(button(this, R.string.action_add_category) { askCategoryName(null) }, lp(-2, -2).margins(this, bottom = 6))
        categoriesContainer.addView(text(this, R.string.categories_help, TextRole.SMALL), lp().margins(this, bottom = 8))

        catDragList = lib.categories.toMutableList()
        val catAdapter = object : RecyclerView.Adapter<CatRowHolder>() {
            override fun getItemCount(): Int = catDragList.size
            override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): CatRowHolder {
                val title = text(this@MainActivity, "", TextRole.TITLE)
                val sub = text(this@MainActivity, "", TextRole.SMALL)
                val info = vertical(this@MainActivity).apply { addView(title); addView(sub) }
                val more = ItemAdapter.iconButton(this@MainActivity, R.drawable.ic_more_vert).apply {
                    contentDescription = getString(R.string.action_more)
                    imageTintList = android.content.res.ColorStateList.valueOf(color(R.color.ck_on_surface_variant))
                }
                val row = horizontal(this@MainActivity).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(60)
                    setPadding(dp(16), dp(6), dp(4), dp(6))
                    addView(info, lp(0, -2, 1f))
                    addView(more)
                }
                val cView = softCard(this@MainActivity, row).apply {
                    layoutParams = RecyclerView.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, dp(6)) }
                    isClickable = true
                }
                return CatRowHolder(cView, title, sub, more)
            }
            override fun onBindViewHolder(h: CatRowHolder, position: Int) {
                val c = catDragList[position]
                h.title.text = c.name
                val status = getString(if (c.isActive) R.string.category_active else R.string.category_inactive_badge)
                h.sub.text = getString(R.string.count_items, formatCount(lib.countIn(c.id))) + " · " + status
                val fresh = c.id == highlightCategoryId
                h.root.strokeWidth = if (fresh) dp(3) else 0
                h.root.strokeColor = color(R.color.ck_primary)
                h.root.setCardBackgroundColor(color(if (fresh) R.color.ck_primary_container else R.color.ck_surface_container_low))
                val open = {
                    vm.filter.value = ListFilter.ALL; vm.categoryId.value = c.id; lastCategoriesKey = ""; showTab(TAB_LIBRARY)
                }
                h.root.setOnClickListener { open() }
                h.more.setOnClickListener { anchor ->
                    showTonalMenu(
                        this@MainActivity,
                        anchor,
                        listOf(
                            TonalMenuItem(1, getString(R.string.action_open), R.drawable.ic_arrow_back),
                            TonalMenuItem(2, getString(R.string.action_rename), R.drawable.ic_edit),
                            TonalMenuItem(3, getString(if (c.isActive) R.string.action_deactivate else R.string.action_activate), R.drawable.ic_visibility)
                        )
                    ) { id ->
                        when (id) {
                            1 -> open()
                            2 -> askCategoryName(c)
                            3 -> lifecycleScope.launch { ckApp.library.setCategoryActive(c.id, !c.isActive) }
                        }
                    }
                }
            }
        }

        val catRv = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            this.adapter = catAdapter
            clipToPadding = false
            setPadding(dp(16), 0, dp(16), dp(96))
        }
        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
            override fun isLongPressDragEnabled(): Boolean = true
            override fun onSelectedChanged(vh: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(vh, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                    isCatDragging = true
                    vh?.itemView?.alpha = 0.85f
                } else if (actionState == ItemTouchHelper.ACTION_STATE_IDLE && isCatDragging) {
                    vh?.itemView?.alpha = 1f
                    isCatDragging = false
                    val orderedIds = catDragList.map { it.id }
                    lifecycleScope.launch { ckApp.library.saveCategoryOrder(orderedIds) }
                }
            }
            override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
                val from = vh.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                val moved = catDragList.removeAt(from)
                catDragList.add(to, moved)
                catAdapter.notifyItemMoved(from, to)
                return true
            }
            override fun onSwiped(vh: RecyclerView.ViewHolder, dir: Int) {}
        }).attachToRecyclerView(catRv)

        catRvView?.let { categoriesScroll.removeView(it) }
        catRvView = catRv
        categoriesScroll.addView(catRv, lp(h = 0, weight = 1f))

        val freshId = highlightCategoryId
        if (freshId > 0) {
            val idx = catDragList.indexOfFirst { it.id == freshId }
            if (idx >= 0) {
                catRv.post { catRv.smoothScrollToPosition(idx) }
                catRv.postDelayed({
                    highlightCategoryId = -1L
                    if (catRv.isAttachedToWindow) catAdapter.notifyDataSetChanged()
                }, 2500L)
            }
        }
    }

    private class CatRowHolder(
        val root: com.google.android.material.card.MaterialCardView,
        val title: TextView,
        val sub: TextView,
        val more: android.widget.ImageButton
    ) : RecyclerView.ViewHolder(root)

    private fun askCategoryName(existing: CategoryEntity?) {
        val (til, et) = softInput(this, hintRes = R.string.field_category_name, compact = true)
        et.setText(existing?.name ?: "")
        val box = vertical(this).apply { setPadding(dp(24), dp(8), dp(24), 0); addView(til, lp()) }
        MaterialAlertDialogBuilder(this)
            .setTitle(if (existing == null) R.string.action_add_category else R.string.action_rename)
            .setView(box)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_save) { _, _ ->
                lifecycleScope.launch {
                    try {
                        if (existing == null) {
                            highlightCategoryId = ckApp.library.addCategory(et.text.toString())
                            (vm.view.value.state as? LoadState.Ready)?.let { renderCategoriesTab(it.library) }
                        } else ckApp.library.renameCategory(existing.id, et.text.toString())
                    } catch (e: CategoryNameException) {
                        Snackbar.make(root, R.string.msg_action_failed, Snackbar.LENGTH_SHORT).show()
                    }
                }
            }.show()
        focusAndSelectBaseName(et)
    }

    private fun infoCard(title: Int, body: Int, action: Int, secondary: Int? = null, onSecondary: (() -> Unit)? = null, onAction: () -> Unit): View {
        val col = vertical(this, dp(16)).apply {
            addView(text(this@MainActivity, title, TextRole.TITLE))
            addView(text(this@MainActivity, body), lp().margins(this@MainActivity, top = 4))
            val buttons = horizontal(this@MainActivity)
            buttons.addView(button(this@MainActivity, action) { onAction() })
            if (secondary != null && onSecondary != null) buttons.addView(button(this@MainActivity, secondary, ButtonStyle.TEXT) { onSecondary() })
            addView(buttons, lp().margins(this@MainActivity, top = 8))
        }
        return softCard(this, col).apply { layoutParams = lp().margins(this@MainActivity, top = 8, bottom = 8) }
    }

    private fun openEditor(id: Long?, prefillTitle: String? = null) {
        val i = Intent(this, EditorActivity::class.java)
        if (id != null) i.putExtra(EditorActivity.EXTRA_ID, id)
        if (prefillTitle != null) i.putExtra(EditorActivity.EXTRA_TITLE, prefillTitle)
        vm.categoryId.value?.let { i.putExtra(EditorActivity.EXTRA_CATEGORY, it) }
        startActivity(i)
    }

    companion object {
        const val TAB_HOME = 101
        const val TAB_LIBRARY = 102
        const val TAB_CATEGORIES = 103
        const val KEY_TAB = "tab"
        const val EXTRA_CATEGORY = "category"
    }
}
