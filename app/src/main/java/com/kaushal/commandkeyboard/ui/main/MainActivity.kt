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
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.viewModels
import androidx.appcompat.widget.PopupMenu
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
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
import com.kaushal.commandkeyboard.ui.common.card
import com.kaushal.commandkeyboard.ui.common.color
import com.kaushal.commandkeyboard.ui.common.dimen
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.onPrimaryContainerColor
import com.kaushal.commandkeyboard.ui.common.populateStateBox
import com.kaushal.commandkeyboard.ui.common.primaryColor
import com.kaushal.commandkeyboard.ui.common.primaryContainerColor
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
    private lateinit var homeScroll: ScrollView
    private lateinit var libraryPane: LinearLayout
    private lateinit var categoriesScroll: LinearLayout
    private var catRvView: RecyclerView? = null
    private lateinit var categoriesContainer: LinearLayout
    private lateinit var nav: BottomNavigationView
    private lateinit var fab: FloatingActionButton
    private lateinit var search: TextInputEditText
    private lateinit var segment: MaterialButtonToggleGroup
    private lateinit var filterRow: LinearLayout
    private var syncingFilter = false
    private lateinit var categoryGroup: ChipGroup
    private lateinit var sortButton: MaterialButton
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

        homeScroll = ScrollView(this)
        homeContainer = vertical(this).apply { setPadding(dimen(R.dimen.space_screen_horizontal), dp(8), dimen(R.dimen.space_screen_horizontal), dp(96)) }
        homeScroll.addView(homeContainer)
        buildHomePinnedList()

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
            menu.add(0, TAB_HOME, 0, R.string.tab_home).setIcon(R.drawable.ic_home)
            menu.add(0, TAB_LIBRARY, 1, R.string.tab_library).setIcon(R.drawable.ic_list)
            menu.add(0, TAB_CATEGORIES, 2, R.string.screen_categories).setIcon(R.drawable.ic_category)
            setOnItemSelectedListener { applyTab(it.itemId); true }
            labelVisibilityMode = com.google.android.material.navigation.NavigationBarView.LABEL_VISIBILITY_LABELED
            itemActiveIndicatorColor = android.content.res.ColorStateList.valueOf(primaryContainerColor())
            itemIconTintList = android.content.res.ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(onPrimaryContainerColor(), color(R.color.ck_on_surface_variant)))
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
        val til = TextInputLayout(this, null, com.google.android.material.R.attr.textInputOutlinedDenseStyle).apply {
            hint = getString(R.string.search_hint)
            setStartIconDrawable(R.drawable.ic_search)
            endIconMode = TextInputLayout.END_ICON_CLEAR_TEXT
            setEndIconContentDescription(R.string.action_clear_search)
        }
        search = TextInputEditText(til.context).apply {
            maxLines = 1; isSingleLine = true
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.text_body_large)); minHeight = dimen(R.dimen.touch_min); minimumHeight = dimen(R.dimen.touch_min)
            setPadding(paddingLeft, dp(10), paddingRight, dp(10))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { vm.query.value = s?.toString() ?: "" }
            })
        }
        til.addView(search)
        pane.addView(til, lp().margins(this, top = 2, start = 16, end = 16))

        segment = MaterialButtonToggleGroup(this).apply { isSingleSelection = true; isSelectionRequired = false }
        listOf(ListFilter.ALL to R.string.filter_all, ListFilter.FAVORITES to R.string.filter_favorites, ListFilter.RECENT to R.string.filter_recent).forEach { (f, label) ->
            segment.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                id = View.generateViewId(); tag = f; setText(label); isCheckable = true
                insetTop = 0; insetBottom = 0; minHeight = dimen(R.dimen.touch_min); minimumHeight = dimen(R.dimen.touch_min)
                setPadding(dp(4), 0, dp(4), 0); minWidth = 0; minimumWidth = 0
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(0, dimen(R.dimen.touch_min), 1f))
        }
        segment.addOnButtonCheckedListener { g, id, checked ->
            if (syncingFilter) return@addOnButtonCheckedListener
            val f = g.findViewById<View>(id).tag as ListFilter
            if (checked) vm.filter.value = f
            else if (g.checkedButtonId == View.NO_ID && vm.filter.value == f) { syncingFilter = true; g.check(id); syncingFilter = false }
        }
        sortButton = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setIconResource(R.drawable.ic_sort)
            iconSize = dp(18)
            iconPadding = 0
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            insetTop = 0; insetBottom = 0
            minHeight = dimen(R.dimen.touch_min); minimumHeight = dimen(R.dimen.touch_min)
            minWidth = dimen(R.dimen.touch_min); minimumWidth = dimen(R.dimen.touch_min)
            setPadding(0, 0, 0, 0)
            setOnClickListener { showSortMenu(it) }
        }
        filterRow = horizontal(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(segment, lp(0, -2, 1f))
            addView(sortButton, lp(dimen(R.dimen.touch_min), dimen(R.dimen.touch_min)).margins(this@MainActivity, start = 8))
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
            onStartDrag = { vh -> touchHelper.startDrag(vh) }
        )
        list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            this.adapter = this@MainActivity.adapter
            clipToPadding = false; setPadding(0, dp(4), 0, dp(88))
        }
        (list.itemAnimator as? androidx.recyclerview.widget.SimpleItemAnimator)?.supportsChangeAnimations = false
        touchHelper = buildDragHelper(list, adapter)

        stateBox = vertical(this).apply { gravity = Gravity.CENTER; setPadding(dp(24), dp(32), dp(24), dp(32)) }
        val frame = FrameLayout(this).apply {
            addView(list, FrameLayout.LayoutParams(-1, -1)); addView(stateBox, FrameLayout.LayoutParams(-1, -2))
        }
        pane.addView(frame, lp(h = 0, weight = 1f))
        return pane
    }

    /** The pinned list on the Home tab: same cards, same drag-to-reorder and drag-to-group as the Library. */
    private fun buildHomePinnedList() {
        homeAdapter = ItemAdapter(
            onOpen = { openEditor(it.item.id) },
            onCopy = { actions.copy(it.item) },
            onMenu = { row, anchor -> showRowMenu(row, anchor) },
            onRenameGroup = { gid, current -> askGroupRename(gid, current) },
            onTogglePinGroup = { gid, pin -> lifecycleScope.launch { ckApp.library.setGroupPinned(gid, pin) } },
            onUngroupItem = { row -> confirmOrUngroup(row) },
            onStartDrag = { vh -> homeTouchHelper.startDrag(vh) }
        )
        homeList = object : RecyclerView(this@MainActivity) {
            override fun onMeasure(widthSpec: Int, heightSpec: Int) {
                super.onMeasure(widthSpec, View.MeasureSpec.makeMeasureSpec(Int.MAX_VALUE shr 2, View.MeasureSpec.AT_MOST))
            }
        }.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            this.adapter = this@MainActivity.homeAdapter
            isNestedScrollingEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        (homeList.itemAnimator as? androidx.recyclerview.widget.SimpleItemAnimator)?.supportsChangeAnimations = false
        homeTouchHelper = buildDragHelper(homeList, homeAdapter)
    }

    /**
     * Long-press a card, then drag. Moving it past other cards changes the order. Holding it still over another
     * card (more than half overlapping) for a moment outlines that card; letting go then makes a group.
     * Pinned and not-pinned cards never mix. Everything is tracked by stable ids (the held view is null
     * when the gesture ends, which is why the old code never grouped anything).
     */
    private fun buildDragHelper(rv: RecyclerView, ad: ItemAdapter): ItemTouchHelper {
        val handler = Handler(Looper.getMainLooper())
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

        val callback = object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
            override fun isLongPressDragEnabled(): Boolean = false

            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                    isDragging = true
                    draggedId = ad.currentEntries().getOrNull(viewHolder.bindingAdapterPosition)?.stableId
                    viewHolder.itemView.alpha = 0.9f
                } else if (actionState == ItemTouchHelper.ACTION_STATE_IDLE && isDragging) {
                    val entries = ad.currentEntries()
                    val dragPos = entries.indexOfFirst { it.stableId == draggedId }
                    val targetPos = if (hoverReady) entries.indexOfFirst { it.stableId == hoverId } else -1
                    clearHover()
                    draggedId = null
                    isDragging = false
                    persistDragResult(ad, dragPos, targetPos)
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
                var bestRatio = 0.55f                          // more than half covered
                for (i in 0 until recyclerView.childCount) {
                    val child = recyclerView.getChildAt(i)
                    if (child === viewHolder.itemView) continue
                    val pos = recyclerView.getChildAdapterPosition(child)
                    if (pos == RecyclerView.NO_POSITION) continue
                    val other = entries.getOrNull(pos) ?: continue
                    if (other.isPinnedEntry() != dragged.isPinnedEntry()) continue
                    val overlap = minOf(bottom, child.bottom.toFloat()) - maxOf(top, child.top.toFloat())
                    val ratio = overlap / child.height
                    if (ratio >= bestRatio) { bestRatio = ratio; best = other.stableId }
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
                if (a.isPinnedEntry() != b.isPinnedEntry()) return false
                ad.swapEntries(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}
        }
        val helper = ItemTouchHelper(callback)
        helper.attachToRecyclerView(rv)
        return helper
    }

    private fun persistDragResult(ad: ItemAdapter, draggedPos: Int, mergeTargetPos: Int) {
        val current = ad.currentEntries().toMutableList()
        val groupName = getString(R.string.group_default_name)
        var createdGroupId: String? = null

        if (mergeTargetPos in current.indices && draggedPos in current.indices && mergeTargetPos != draggedPos) {
            val dragged = current[draggedPos]
            val target = current[mergeTargetPos]
            if (dragged is DisplayEntry.Single) {
                when (target) {
                    is DisplayEntry.Single -> {
                        val gid = UUID.randomUUID().toString()
                        createdGroupId = gid
                        val pin = target.row.item.isPinned
                        val m1 = target.row.copy(item = target.row.item.copy(groupId = gid, groupTitle = groupName, groupPinned = pin, isPinned = false))
                        val m2 = dragged.row.copy(item = dragged.row.item.copy(groupId = gid, groupTitle = groupName, groupPinned = pin, isPinned = false))
                        current[mergeTargetPos] = DisplayEntry.Group(gid, groupName, pin, listOf(m1, m2))
                        current.removeAt(draggedPos)
                    }
                    is DisplayEntry.Group -> {
                        val mNew = dragged.row.copy(item = dragged.row.item.copy(
                            groupId = target.groupId,
                            groupTitle = target.title,
                            groupPinned = target.pinned,
                            isPinned = false
                        ))
                        current[mergeTargetPos] = target.copy(members = target.members + mNew)
                        current.removeAt(draggedPos)
                    }
                }
            }
        }

        val flattened = mutableListOf<ItemEntity>()
        for (entry in current) {
            when (entry) {
                is DisplayEntry.Single -> flattened.add(entry.row.item)
                is DisplayEntry.Group -> entry.members.forEach { flattened.add(it.item) }
            }
        }
        val stateReady = vm.view.value.state as? LoadState.Ready
        val inFlattenedIds = flattened.map { it.id }.toSet()
        val remaining = stateReady?.library?.items
            ?.filter { it.item.id !in inFlattenedIds }
            ?.map { it.item }
            ?.sortedWith(compareBy<ItemEntity> { it.customOrder }.thenBy { it.id })
            ?: emptyList()

        if (ad === adapter) vm.sort.value = SortOrder.CUSTOM
        val newGroupId = createdGroupId
        lifecycleScope.launch {
            ckApp.library.saveOrderAndGroups(flattened + remaining)
            if (newGroupId != null) askGroupRename(newGroupId, groupName)
        }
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
            Snackbar.make(root, getString(R.string.msg_ungrouped, row.item.title), Snackbar.LENGTH_SHORT).show()
        }
    }

    private fun askGroupRename(groupId: String, currentTitle: String) {
        val et = EditText(this).apply {
            setText(currentTitle)
            setSelection(text.length)
            isSingleLine = true
            hint = getString(R.string.hint_group_name)
        }
        val box = vertical(this).apply { setPadding(dp(24), dp(8), dp(24), 0); addView(et, lp()) }
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.hint_group_name))
            .setView(box)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_save) { _, _ ->
                lifecycleScope.launch { ckApp.library.renameGroup(groupId, et.text.toString()) }
            }.show()
    }

    private fun showSortMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, 0, 0, R.string.sort_custom_order)
            menu.add(0, 1, 1, getString(R.string.sort_title_az))
            setOnMenuItemClickListener {
                vm.sort.value = if (it.itemId == 0) SortOrder.CUSTOM else SortOrder.TITLE_AZ
                true
            }
        }.show()
    }

    private fun showRowMenu(row: ItemRow, anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, if (row.item.isFavorite) R.string.action_unfavorite else R.string.action_favorite)
            if (row.item.groupId.isBlank()) menu.add(0, 7, 1, if (row.item.isPinned) R.string.action_unpin else R.string.action_pin)
            else menu.add(0, 6, 1, R.string.action_ungroup)
            menu.add(0, 2, 2, R.string.action_duplicate)
            menu.add(0, 3, 3, R.string.action_copy_content)
            menu.add(0, 8, 2, R.string.action_change_category)
            menu.add(0, 4, 4, R.string.action_preview)
            menu.add(0, 5, 5, R.string.action_delete)
            setOnMenuItemClickListener {
                when (it.itemId) {
                    1 -> actions.toggleFavorite(row.item)
                    2 -> actions.duplicate(row.item)
                    3 -> actions.copy(row.item)
                    4 -> startActivity(Intent(this@MainActivity, PreviewActivity::class.java).putExtra(PreviewActivity.EXTRA_ID, row.item.id))
                    5 -> actions.delete(row.item)
                    6 -> confirmOrUngroup(row)
                    8 -> askChangeCategory(row)
                    7 -> lifecycleScope.launch { ckApp.library.setItemPinned(row.item.id, !row.item.isPinned) }
                }
                true
            }
        }.show()
    }

    private fun render(v: LibraryView) {
        sortButton.contentDescription = getString(R.string.action_sort)
        sortButton.isEnabled = vm.filter.value != ListFilter.RECENT && v.query.isBlank()
        sortButton.alpha = if (sortButton.isEnabled) 1f else 0.45f
        syncingFilter = true
        for (i in 0 until segment.childCount) (segment.getChildAt(i) as MaterialButton).let { b ->
            val want = b.tag == vm.filter.value
            if (b.isChecked != want) { if (want) segment.check(b.id) else segment.uncheck(b.id) }
        }
        syncingFilter = false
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
        populateStateBox(this, stateBox, loading, message, action, onAction)
    }

    private fun renderCategories(lib: Library) {
        val key = lib.categories.joinToString { "${it.id}:${it.name}:${it.isActive}" } + vm.categoryId.value
        if (key == lastCategoriesKey) return
        lastCategoriesKey = key
        categoryGroup.removeAllViews()
        categoryGroup.addView(Chip(this).apply {
            id = View.generateViewId(); setText(R.string.filter_all_categories); isCheckable = true
            isChecked = vm.categoryId.value == null
            setOnClickListener { vm.categoryId.value = null; lastCategoriesKey = "" }
        })
        lib.categories.forEach { c ->
            categoryGroup.addView(Chip(this).apply {
                id = View.generateViewId(); isCheckable = true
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
        val otherGroups = validGroups.filter { it.key !in pinnedGroupIds }.values.toList()
        // A plain command: not pinned, not inside any group (those are shown in their own place).
        fun plain(r: ItemRow) = !r.item.isPinned && r.item.groupId !in validGroups.keys

        if (pinnedRows.isNotEmpty()) {
            homeContainer.addView(text(this, getString(R.string.home_pinned), TextRole.HEADER), lp().margins(this, top = 8, start = 4, bottom = 6))
            homeAdapter.query = ""
            homeAdapter.submitRows(pinnedRows)
            homeContainer.addView(homeList, lp().margins(this, start = -16, end = -16))
        }

        if (otherGroups.isNotEmpty()) {
            homeContainer.addView(text(this, getString(R.string.home_groups), TextRole.HEADER), lp().margins(this, top = 12, start = 4, bottom = 6))
            otherGroups.forEach { members -> homeContainer.addView(buildHomeGroupBox(members)) }
        }

        val favs = ordered.filter { it.item.isFavorite && plain(it) }
        if (favs.isNotEmpty()) {
            homeContainer.addView(text(this, getString(R.string.filter_favorites), TextRole.HEADER), lp().margins(this, top = 12, start = 4, bottom = 6))
            favs.forEach { row -> homeContainer.addView(buildHomeCommandCard(row)) }
        }

        val quickCommands = if (favs.isEmpty() && validGroups.isEmpty() && pinnedRows.isEmpty()) ordered.take(12)
        else lib.recent.filter { plain(it) }
        if (quickCommands.isNotEmpty()) {
            homeContainer.addView(text(this, getString(R.string.home_recent), TextRole.HEADER), lp().margins(this, top = 12, start = 4, bottom = 6))
            quickCommands.forEach { row -> homeContainer.addView(buildHomeCommandCard(row)) }
        }
        if (pinnedRows.isEmpty() && otherGroups.isEmpty() && favs.isEmpty() && quickCommands.isEmpty() && homeContainer.childCount == 0) {
            val emptyBox = vertical(this).apply { gravity = Gravity.CENTER; setPadding(dp(24), dp(48), dp(24), dp(32)) }
            populateStateBox(this, emptyBox, message = R.string.home_empty_hint, action = R.string.action_add_first) { openEditor(null) }
            homeContainer.addView(emptyBox, lp())
        }
    }

    private fun buildHomeGroupBox(members: List<ItemRow>): View {
        val gid = members.first().item.groupId
        val title = members.firstOrNull { it.item.groupTitle.isNotBlank() }?.item?.groupTitle ?: getString(R.string.group_default_name)
        val pinned = members.any { it.item.groupPinned }

        val onBand = onPrimaryContainerColor()
        val touchMin = dimen(R.dimen.touch_min)
        val titleView = text(this, title, TextRole.TITLE).apply {
            setTextColor(onBand)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setOnClickListener { askGroupRename(gid, title) }
        }
        val pinBtn = ItemAdapter.iconButton(this, R.drawable.ic_pin).apply {
            contentDescription = getString(if (pinned) R.string.action_unpin else R.string.action_pin)
            layoutParams = LinearLayout.LayoutParams(touchMin, touchMin)
            imageTintList = android.content.res.ColorStateList.valueOf(if (pinned) primaryColor() else onBand)
            setOnClickListener { lifecycleScope.launch { ckApp.library.setGroupPinned(gid, !pinned) } }
        }
        val editBtn = ItemAdapter.iconButton(this, R.drawable.ic_edit).apply {
            contentDescription = getString(R.string.hint_group_name)
            layoutParams = LinearLayout.LayoutParams(touchMin, touchMin)
            imageTintList = android.content.res.ColorStateList.valueOf(onBand)
            setOnClickListener { askGroupRename(gid, title) }
        }
        val header = horizontal(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = touchMin
            setBackgroundColor(primaryContainerColor())
            setPadding(dimen(R.dimen.space_4), dp(4), dp(4), dp(4))
            addView(titleView, lp(0, -2, 1f))
            addView(editBtn)
            addView(pinBtn)
        }
        val rows = vertical(this).apply {
            setPadding(dp(6), dp(6), dp(6), dp(6))
            members.forEach { m -> addView(buildHomeMemberRow(m)) }
        }
        val col = vertical(this).apply {
            addView(header)
            addView(rows)
        }
        return card(this, col).apply {
            radius = resources.getDimension(R.dimen.radius_large)
            strokeWidth = dp(2)
            strokeColor = if (pinned) primaryColor() else color(R.color.ck_outline)
            setCardBackgroundColor(color(R.color.ck_surface_variant))
            layoutParams = lp().margins(this@MainActivity, bottom = 10)
        }
    }

    /** A command inside a group on Home: only its title and the copy button. */
    private fun buildHomeMemberRow(row: ItemRow): View {
        val title = text(this, row.item.title, TextRole.TITLE).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val copy = ItemAdapter.iconButton(this, R.drawable.ic_content_copy).apply {
            layoutParams = LinearLayout.LayoutParams(dimen(R.dimen.touch_min), dimen(R.dimen.touch_min)).apply { marginStart = dp(8) }
            imageTintList = android.content.res.ColorStateList.valueOf(primaryColor())
            contentDescription = getString(R.string.action_copy_item, row.item.title)
            setOnClickListener {
                actions.copy(row.item)
                setImageResource(R.drawable.ic_check)
                postDelayed({ setImageResource(R.drawable.ic_content_copy) }, 1400L)
            }
        }
        val inner = horizontal(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            setPadding(dp(12), dp(2), dp(4), dp(2))
            addView(title, lp(0, -2, 1f))
            addView(copy)
        }
        return card(this, inner).apply {
            radius = dp(12).toFloat()
            layoutParams = lp().margins(this@MainActivity, bottom = 4)
            setOnClickListener { openEditor(row.item.id) }
            setOnLongClickListener { showRowMenu(row, it); true }
        }
    }

    private fun buildHomeCommandCard(row: ItemRow, compact: Boolean = false): View {
        val title = text(this, row.item.title, TextRole.TITLE).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val preview = text(this, if (row.item.isSensitive) "••••••" else row.item.content.trim(), TextRole.MONO).apply {
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            textSize = 12.5f
            setBackgroundColor(color(R.color.ck_surface_variant))
            setPadding(dp(8), dp(5), dp(8), dp(5))
        }
        val texts = vertical(this).apply {
            addView(title)
            addView(preview, lp().margins(this@MainActivity, top = 4))
        }
        val copy = ItemAdapter.iconButton(this, R.drawable.ic_content_copy).apply {
            contentDescription = getString(R.string.action_copy_item, row.item.title)
            layoutParams = LinearLayout.LayoutParams(dimen(R.dimen.touch_min), dimen(R.dimen.touch_min)).apply { marginStart = dp(8) }
            imageTintList = android.content.res.ColorStateList.valueOf(primaryColor())
            setOnClickListener {
                actions.copy(row.item)
                setImageResource(R.drawable.ic_check)
                postDelayed({ setImageResource(R.drawable.ic_content_copy) }, 1400L)
            }
        }
        val inner = horizontal(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(4), dp(8))
            addView(texts, lp(0, -2, 1f))
            addView(copy)
        }
        return card(this, inner).apply {
            radius = dp(if (compact) 12 else 16).toFloat()
            layoutParams = lp().margins(this@MainActivity, bottom = if (compact) 4 else 8)
            setOnClickListener { openEditor(row.item.id) }
            setOnLongClickListener { showRowMenu(row, it); true }
        }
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
                val cView = card(this@MainActivity, row).apply {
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
                h.root.strokeWidth = if (fresh) dp(3) else dimen(R.dimen.border_width)
                h.root.strokeColor = if (fresh) primaryColor() else color(R.color.ck_outline)
                h.root.setCardBackgroundColor(if (fresh) primaryContainerColor() else color(R.color.ck_surface))
                val open = {
                    vm.filter.value = ListFilter.ALL; vm.categoryId.value = c.id; lastCategoriesKey = ""; showTab(TAB_LIBRARY)
                }
                h.root.setOnClickListener { open() }
                h.more.setOnClickListener { anchor ->
                    PopupMenu(this@MainActivity, anchor).apply {
                        menu.add(0, 1, 0, R.string.action_open)
                        menu.add(0, 2, 1, R.string.action_rename)
                        menu.add(0, 3, 2, if (c.isActive) R.string.action_deactivate else R.string.action_activate)
                        setOnMenuItemClickListener {
                            when (it.itemId) {
                                1 -> open()
                                2 -> askCategoryName(c)
                                3 -> lifecycleScope.launch { ckApp.library.setCategoryActive(c.id, !c.isActive) }
                            }
                            true
                        }
                    }.show()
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
        val et = EditText(this).apply { setText(existing?.name ?: ""); isSingleLine = true; hint = getString(R.string.field_category_name) }
        val box = vertical(this).apply { setPadding(dp(24), dp(8), dp(24), 0); addView(et, lp()) }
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
        return card(this, col).apply { layoutParams = lp().margins(this@MainActivity, top = 8, bottom = 8) }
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
