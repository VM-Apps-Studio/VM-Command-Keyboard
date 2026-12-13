package com.kaushal.commandkeyboard.ui.main

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.Menu
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.floatingactionbutton.FloatingActionButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.viewModels
import androidx.appcompat.widget.PopupMenu
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.kaushal.commandkeyboard.ui.common.color
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ckApp
import com.kaushal.commandkeyboard.data.repo.ItemRow
import com.kaushal.commandkeyboard.data.repo.Library
import com.kaushal.commandkeyboard.domain.ListFilter
import com.kaushal.commandkeyboard.domain.SortOrder
import com.kaushal.commandkeyboard.ime.KeyboardStatus
import com.kaushal.commandkeyboard.ui.about.AboutActivity
import com.kaushal.commandkeyboard.ui.categories.CategoriesActivity
import com.kaushal.commandkeyboard.ui.common.BaseActivity
import com.kaushal.commandkeyboard.ui.common.ButtonStyle
import com.kaushal.commandkeyboard.ui.common.ItemActions
import com.kaushal.commandkeyboard.ui.common.TextRole
import com.kaushal.commandkeyboard.ui.common.button
import com.kaushal.commandkeyboard.ui.common.card
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.formatCount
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

class MainActivity : BaseActivity() {
    private val vm: MainViewModel by viewModels()
    private lateinit var actions: ItemActions
    private lateinit var root: FrameLayout
    private lateinit var homeContainer: LinearLayout
    private lateinit var homeScroll: ScrollView
    private lateinit var libraryPane: LinearLayout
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
    private var lastCategoriesKey = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actions = ItemActions(this) { root }
        root = FrameLayout(this)
        val column = vertical(this)
        homeScroll = ScrollView(this)
        homeContainer = vertical(this).apply { setPadding(dp(16), dp(8), dp(16), dp(96)) }
        homeScroll.addView(homeContainer)
        libraryPane = buildLibraryPane()
        val panes = FrameLayout(this).apply {
            addView(homeScroll, FrameLayout.LayoutParams(-1, -1))
            addView(libraryPane, FrameLayout.LayoutParams(-1, -1))
        }
        nav = BottomNavigationView(this).apply {
            menu.add(0, TAB_HOME, 0, R.string.tab_home).setIcon(R.drawable.ic_home)
            menu.add(0, TAB_LIBRARY, 1, R.string.tab_library).setIcon(R.drawable.ic_list)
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
        // Small "+" FAB, sitting 16dp above the bottom navigation on the right.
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
            showTab(TAB_HOME)
            if (!ckApp.settings.onboardingDone) startActivity(Intent(this, OnboardingActivity::class.java))
        } else showTab(savedInstanceState.getInt(KEY_TAB, TAB_HOME))
        handleIntent(intent)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.view.collect { render(it) }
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
        m.add(0, 2, 1, R.string.screen_categories)
        m.add(0, 3, 2, R.string.screen_import_export)
        m.add(0, 4, 3, R.string.screen_keyboard_setup)
        m.add(0, 5, 4, R.string.screen_about)
        toolbar.setOnMenuItemClickListener {
            val target = when (it.itemId) {
                1 -> SettingsActivity::class.java; 2 -> CategoriesActivity::class.java
                3 -> ImportExportActivity::class.java; 4 -> OnboardingActivity::class.java
                else -> AboutActivity::class.java
            }
            startActivity(Intent(this, target)); true
        }
    }

    /** Switches the visible pane only. Called by the bottom bar's own listener, so it never touches the bar. */
    private fun applyTab(id: Int) {
        homeScroll.visibility = if (id == TAB_HOME) View.VISIBLE else View.GONE
        libraryPane.visibility = if (id == TAB_LIBRARY) View.VISIBLE else View.GONE
    }

    /**
     * Switches tab from code (Home cards, intents). The bar's listener runs BEFORE its selectedItemId changes,
     * so calling showTab from that listener used to recurse forever (StackOverflowError crash when a
     * category card was tapped). Now the listener only calls [applyTab], and this updates the bar once.
     */
    private fun showTab(id: Int) {
        applyTab(id)
        if (nav.selectedItemId != id) nav.selectedItemId = id
    }

    // ---------------- Library ----------------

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
            // Compact search box (~44dp instead of 56dp).
            textSize = 15f; minHeight = dp(44); minimumHeight = dp(44)
            setPadding(paddingLeft, dp(10), paddingRight, dp(10))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { vm.query.value = s?.toString() ?: "" }
            })
        }
        til.addView(search)
        pane.addView(til, lp().margins(this, top = 2, start = 16, end = 16))

        // One row: [All | Favorites | Recent] segmented control + a plain sort symbol (no button border).
        segment = MaterialButtonToggleGroup(this).apply { isSingleSelection = true; isSelectionRequired = false }
        listOf(ListFilter.ALL to R.string.filter_all, ListFilter.FAVORITES to R.string.filter_favorites, ListFilter.RECENT to R.string.filter_recent).forEach { (f, label) ->
            segment.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                id = View.generateViewId(); tag = f; setText(label); isCheckable = true
                insetTop = 0; insetBottom = 0; minHeight = dp(38); minimumHeight = dp(38)
                setPadding(dp(4), 0, dp(4), 0); minWidth = 0; minimumWidth = 0
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(0, dp(38), 1f))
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
            iconPadding = 0; iconGravity = com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START
            insetTop = 0; insetBottom = 0
            minHeight = dp(38); minimumHeight = dp(38)
            minWidth = 0; minimumWidth = 0
            setPadding(dp(10), 0, dp(10), 0)
            textSize = 12.5f
            isAllCaps = false
            setOnClickListener { showSortMenu(it) }
        }
        filterRow = com.kaushal.commandkeyboard.ui.common.horizontal(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(segment, lp(0, -2, 1f))
            addView(sortButton, lp(-2, dp(38)).margins(this@MainActivity, start = 8))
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
            onCopy = { actions.copy(it.item) },  // Copy button: copies the command exactly as saved, nothing else.
            onMenu = { row, anchor -> showRowMenu(row, anchor) }
        )
        list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            this.adapter = this@MainActivity.adapter
            clipToPadding = false; setPadding(0, dp(4), 0, dp(88))
        }
        stateBox = vertical(this).apply { gravity = Gravity.CENTER; setPadding(dp(24), dp(32), dp(24), dp(32)) }
        val frame = FrameLayout(this).apply {
            addView(list, FrameLayout.LayoutParams(-1, -1)); addView(stateBox, FrameLayout.LayoutParams(-1, -2))
        }
        pane.addView(frame, lp(h = 0, weight = 1f))
        return pane
    }

    private fun showSortMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            SortOrder.entries.forEachIndexed { i, s -> menu.add(0, i, i, sortLabel(s)) }
            setOnMenuItemClickListener { vm.sort.value = SortOrder.entries[it.itemId]; true }
        }.show()
    }

    private fun sortLabel(s: SortOrder) = getString(
        when (s) {
            SortOrder.TITLE_AZ -> R.string.sort_title_az
            SortOrder.RECENTLY_USED -> R.string.sort_recently_used
            SortOrder.MOST_USED -> R.string.sort_most_used
            SortOrder.RECENTLY_UPDATED -> R.string.sort_recently_updated
        }
    )

    private fun sortShortLabel(s: SortOrder) = getString(
        when (s) {
            SortOrder.TITLE_AZ -> R.string.sort_short_az
            SortOrder.RECENTLY_USED -> R.string.sort_short_used
            SortOrder.MOST_USED -> R.string.sort_short_top
            SortOrder.RECENTLY_UPDATED -> R.string.sort_short_edited
        }
    )

    private fun showRowMenu(row: ItemRow, anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, if (row.item.isFavorite) R.string.action_unfavorite else R.string.action_favorite)
            menu.add(0, 2, 1, R.string.action_duplicate)
            menu.add(0, 3, 2, R.string.action_copy_content)
            menu.add(0, 4, 3, R.string.action_preview)
            menu.add(0, 5, 4, R.string.action_delete)
            setOnMenuItemClickListener {
                when (it.itemId) {
                    1 -> actions.toggleFavorite(row.item)
                    2 -> actions.duplicate(row.item)
                    3 -> actions.copy(row.item)
                    4 -> startActivity(Intent(this@MainActivity, PreviewActivity::class.java).putExtra(PreviewActivity.EXTRA_ID, row.item.id))
                    5 -> actions.delete(row.item)
                }
                true
            }
        }.show()
    }

    private fun render(v: LibraryView) {
        sortButton.text = sortShortLabel(vm.sort.value)
        sortButton.contentDescription = getString(R.string.sort_chip_desc, sortLabel(vm.sort.value))
        androidx.appcompat.widget.TooltipCompat.setTooltipText(sortButton, sortLabel(vm.sort.value))
        // Sort order does not apply to Recent (always newest first) or while searching (best match first).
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
                adapter.query = v.query
                adapter.submitList(v.rows)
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

    // ---------------- Home ----------------

    private fun renderHome(lib: Library) {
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
        homeContainer.addView(text(this, R.string.home_quick, TextRole.HEADER), lp().margins(this, top = 16, bottom = 8))
        homeContainer.addView(summaryCard(getString(R.string.filter_favorites), lib.favorites.size, null) {
            vm.categoryId.value = null; vm.filter.value = ListFilter.FAVORITES; showTab(TAB_LIBRARY)
        })
        homeContainer.addView(summaryCard(getString(R.string.home_recent), lib.recent.size, null) {
            vm.categoryId.value = null; vm.filter.value = ListFilter.RECENT; showTab(TAB_LIBRARY)
        })
        homeContainer.addView(summaryCard(getString(R.string.home_all_items), lib.items.size, null) {
            vm.categoryId.value = null; vm.filter.value = ListFilter.ALL; showTab(TAB_LIBRARY)
        })
        homeContainer.addView(text(this, R.string.screen_categories, TextRole.HEADER), lp().margins(this, top = 16, bottom = 8))
        lib.categories.forEach { c ->
            homeContainer.addView(summaryCard(c.name, lib.countIn(c.id), if (c.isActive) null else getString(R.string.category_inactive_badge)) {
                vm.filter.value = ListFilter.ALL; vm.categoryId.value = c.id; lastCategoriesKey = ""; showTab(TAB_LIBRARY)
            })
        }
    }

    private fun summaryCard(title: String, count: Int, badge: String?, onClick: () -> Unit): View {
        val row = com.kaushal.commandkeyboard.ui.common.horizontal(this).apply {
            setPadding(dp(16), dp(12), dp(16), dp(12)); minimumHeight = dp(56)
            addView(text(this@MainActivity, if (badge != null) "$title · $badge" else title, TextRole.TITLE), lp(0, -2, 1f))
            addView(text(this@MainActivity, getString(R.string.count_items, formatCount(count)), TextRole.SMALL))
        }
        return card(this, row).apply {
            radius = dp(16).toFloat()
            isClickable = true; isFocusable = true; setOnClickListener { onClick() }
            layoutParams = lp().margins(this@MainActivity, bottom = 8)
        }
    }

    private fun infoCard(title: Int, body: Int, action: Int, secondary: Int? = null, onSecondary: (() -> Unit)? = null, onAction: () -> Unit): View {
        val col = vertical(this, dp(16)).apply {
            addView(text(this@MainActivity, title, TextRole.TITLE))
            addView(text(this@MainActivity, body), lp().margins(this@MainActivity, top = 4))
            val buttons = com.kaushal.commandkeyboard.ui.common.horizontal(this@MainActivity)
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
        const val KEY_TAB = "tab"
        const val EXTRA_CATEGORY = "category"
    }
}
