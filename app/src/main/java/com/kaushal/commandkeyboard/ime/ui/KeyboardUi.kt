package com.kaushal.commandkeyboard.ime.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.data.repo.ItemRow
import com.kaushal.commandkeyboard.data.repo.Library
import com.kaushal.commandkeyboard.domain.ListFilter
import com.kaushal.commandkeyboard.ime.Key
import com.kaushal.commandkeyboard.ime.KeyboardController
import com.kaushal.commandkeyboard.ime.Panel
import com.kaushal.commandkeyboard.ui.common.MASK
import com.kaushal.commandkeyboard.ui.common.MONO
import com.kaushal.commandkeyboard.ui.common.color
import com.kaushal.commandkeyboard.ui.common.dimen
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.onPrimaryContainerColor
import com.kaushal.commandkeyboard.ui.common.primaryContainerColor
import com.kaushal.commandkeyboard.variables.VariableParser

/** A calm message shown inside the keyboard; [copyText] enables the explicit Copy button (K-8). */
data class KbMessage(val text: String, val copyText: String? = null, val copySensitive: Boolean = false)

interface KeyboardCallbacks {
    fun onKey(key: Key)
    fun onSwitchKeyboard()
    fun onShowPicker()
    fun onOpenApp()
    fun onHide()
    fun onSearchTap()
    fun onClearSearch()
    fun onFilter(filter: ListFilter, categoryId: Long?)
    fun onItemTap(row: ItemRow)
    fun onItemLongPress(row: ItemRow)
    fun onFocusVariable(name: String)
    fun onFillInsert()
    fun onFillCancel()
    fun onPreviewInsert()
    fun onPreviewCopy()
    fun onPreviewReveal()
    fun onPreviewBack()
    fun onShowAnyway()
    fun onCaveatAccept()
    fun onCaveatReject()
    fun onCopyFallback(message: KbMessage)
    fun onDismissMessage()
    fun haptic(v: View)
}

/** Draws the keyboard from [KeyboardController] state. All text fields here are plain TextViews (internal buffers). */
class KeyboardUi(private val ctx: Context, private val cb: KeyboardCallbacks) {
    val root = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(ctx.color(R.color.kb_background))
    }
    private val searchBox = TextView(ctx)
    private val clearSearch: ImageButton
    private val banner = LinearLayout(ctx)
    private val bannerText = TextView(ctx)
    private val bannerCopy: MaterialButton
    private val content = FrameLayout(ctx)
    private val keys = KeyRows(ctx, cb::onKey, cb::onSwitchKeyboard, cb::onShowPicker, cb::haptic)
    private val adapter = KbAdapter(cb)
    private val list = RecyclerView(ctx).apply {
        layoutManager = LinearLayoutManager(ctx); adapter = this@KeyboardUi.adapter
        itemAnimator = null
    }
    private var currentMessage: KbMessage? = null
    private var lastFilterKey = ""
    private val filterRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
    private val quickRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
    private val quickScroll = HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false; addView(quickRow) }
    private val listState = TextView(ctx)

    init {
        val top = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(4), ctx.dp(4), ctx.dp(4), ctx.dp(2))
        }
        top.addView(icon(R.drawable.ic_keyboard, R.string.kb_key_switch) { cb.onSwitchKeyboard() }.apply {
            setOnLongClickListener { cb.onShowPicker(); true }
        })
        searchBox.apply {
            minHeight = ctx.dp(44); gravity = Gravity.CENTER_VERTICAL; maxLines = 1
            setPadding(ctx.dp(12), 0, ctx.dp(12), 0)
            background = rounded(R.color.kb_field)
            setTextColor(ctx.color(R.color.kb_key_text))
            setHintTextColor(ctx.color(R.color.ck_on_surface_variant))
            hint = ctx.getString(R.string.kb_search_hint)
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_search, 0, 0, 0)
            compoundDrawablePadding = ctx.dp(8)
            contentDescription = ctx.getString(R.string.kb_search_hint)
            setOnClickListener { cb.onSearchTap() }
        }
        top.addView(searchBox, LinearLayout.LayoutParams(0, -2, 1f))
        clearSearch = icon(R.drawable.ic_close, R.string.action_clear_search) { cb.onClearSearch() }
        top.addView(clearSearch)
        top.addView(icon(R.drawable.ic_settings, R.string.kb_open_app) { cb.onOpenApp() })
        top.addView(icon(R.drawable.ic_keyboard_hide, R.string.kb_hide) { cb.onHide() })
        root.addView(top, LinearLayout.LayoutParams(-1, -2))

        banner.apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(12), ctx.dp(4), ctx.dp(4), ctx.dp(4))
            background = roundedColor(ctx.primaryContainerColor())
            visibility = View.GONE
        }
        bannerText.apply { setTextColor(ctx.onPrimaryContainerColor()); textSize = 13f }
        banner.addView(bannerText, LinearLayout.LayoutParams(0, -2, 1f))
        bannerCopy = textButton(R.string.kb_copy_to_clipboard) { currentMessage?.let { cb.onCopyFallback(it) } }
        banner.addView(bannerCopy)
        banner.addView(icon(R.drawable.ic_close, R.string.action_dismiss) { cb.onDismissMessage() })
        root.addView(banner, LinearLayout.LayoutParams(-1, -2).apply { setMargins(ctx.dp(6), ctx.dp(2), ctx.dp(6), ctx.dp(2)) })

        root.addView(content, LinearLayout.LayoutParams(-1, -2))
        root.addView(keys.root, LinearLayout.LayoutParams(-1, -2))
        listState.apply { setPadding(ctx.dp(16), ctx.dp(16), ctx.dp(16), ctx.dp(16)); setTextColor(ctx.color(R.color.ck_on_surface_variant)) }
    }

    private fun isLandscape() = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    fun showMessage(m: KbMessage?) {
        currentMessage = m
        banner.visibility = if (m == null) View.GONE else View.VISIBLE
        bannerText.text = m?.text ?: ""
        bannerCopy.visibility = if (m?.copyText != null) View.VISIBLE else View.GONE
    }

    /** Re-draws from state. [library] null = still loading. */
    fun render(c: KeyboardController, library: Library?, rows: List<ItemRow>, quick: List<ItemRow>) {
        searchBox.text = if (c.panel == Panel.SEARCH) c.search + "▏" else c.search
        searchBox.background = if (c.panel == Panel.SEARCH) roundedColor(ctx.primaryContainerColor()) else rounded(R.color.kb_field)
        clearSearch.visibility = if (c.search.isNotEmpty()) View.VISIBLE else View.GONE
        val typing = c.panel == Panel.SEARCH || c.panel == Panel.FILL
        keys.root.visibility = if (typing) View.VISIBLE else View.GONE
        keys.update(c.shift, c.symbols)
        content.removeAllViews()
        when (c.panel) {
            Panel.LIBRARY, Panel.SEARCH -> content.addView(libraryPanel(c, library, rows, quick))
            Panel.FILL -> content.addView(fillPanel(c))
            Panel.PREVIEW -> content.addView(previewPanel(c))
            Panel.PASSWORD_NOTICE -> content.addView(noticePanel(R.string.kb_password_notice, R.string.kb_show_anyway, null, cb::onShowAnyway, null))
            Panel.CAVEAT -> content.addView(noticePanel(R.string.caveat_multiline, R.string.kb_insert_anyway, R.string.action_cancel, cb::onCaveatAccept, cb::onCaveatReject))
        }
    }

    private fun libraryPanel(c: KeyboardController, library: Library?, rows: List<ItemRow>, quick: List<ItemRow>): View {
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        if (c.panel == Panel.LIBRARY && library != null) {
            renderFilters(c, library)
            col.addView(HorizontalScrollView(ctx).apply {
                isHorizontalScrollBarEnabled = false; setPadding(ctx.dp(6), 0, ctx.dp(6), 0); clipToPadding = false
                (filterRow.parent as? ViewGroup)?.removeView(filterRow); addView(filterRow)
            })
            if (quick.isNotEmpty() && c.search.isEmpty() && c.filter == ListFilter.ALL && c.categoryId == null) {
                quickRow.removeAllViews()
                quick.forEach { r ->
                    quickRow.addView(Chip(ctx).apply {
                        text = r.item.title; isCheckable = false
                        if (r.item.isFavorite) setChipIconResource(R.drawable.ic_star_fill1)
                        setOnClickListener { cb.haptic(it); cb.onItemTap(r) }
                        setOnLongClickListener { cb.onItemLongPress(r); true }
                    })
                }
                (quickScroll.parent as? ViewGroup)?.removeView(quickScroll)
                quickScroll.setPadding(ctx.dp(6), 0, ctx.dp(6), 0); quickScroll.clipToPadding = false
                col.addView(quickScroll)
            }
        }
        val h = when {
            c.panel == Panel.SEARCH -> ctx.dimen(R.dimen.kb_list_height_typing)
            isLandscape() -> ctx.dimen(R.dimen.kb_list_height_land)
            else -> ctx.dimen(R.dimen.kb_list_height)
        }
        val frame = FrameLayout(ctx)
        (list.parent as? ViewGroup)?.removeView(list)
        (listState.parent as? ViewGroup)?.removeView(listState)
        frame.addView(list, FrameLayout.LayoutParams(-1, -1))
        frame.addView(listState, FrameLayout.LayoutParams(-1, -2))
        adapter.submit(rows)
        listState.visibility = View.VISIBLE
        listState.text = when {
            library == null -> ctx.getString(R.string.state_loading)
            library.items.isEmpty() -> ctx.getString(R.string.kb_empty_library)
            rows.isEmpty() && c.search.isNotBlank() -> ctx.getString(R.string.no_match)
            rows.isEmpty() -> ctx.getString(R.string.empty_filter)
            else -> { listState.visibility = View.GONE; "" }
        }
        col.addView(frame, LinearLayout.LayoutParams(-1, h))
        return col
    }

    private fun renderFilters(c: KeyboardController, library: Library) {
        val key = "${c.filter}|${c.categoryId}|" + library.categories.joinToString { "${it.id}${it.name}${it.isActive}" }
        if (key == lastFilterKey) return
        lastFilterKey = key
        filterRow.removeAllViews()
        fun chip(label: String, checked: Boolean, onClick: () -> Unit) = filterRow.addView(Chip(ctx).apply {
            text = label; isCheckable = true; isChecked = checked
            setOnClickListener { cb.haptic(it); onClick() }
        }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = ctx.dp(6) })
        chip(ctx.getString(R.string.filter_all), c.filter == ListFilter.ALL && c.categoryId == null) { cb.onFilter(ListFilter.ALL, null) }
        chip(ctx.getString(R.string.filter_favorites), c.filter == ListFilter.FAVORITES) { cb.onFilter(ListFilter.FAVORITES, null) }
        chip(ctx.getString(R.string.filter_recent), c.filter == ListFilter.RECENT) { cb.onFilter(ListFilter.RECENT, null) }
        library.categories.filter { cat -> library.countIn(cat.id) > 0 }.forEach { cat ->
            chip(cat.name, c.categoryId == cat.id) { cb.onFilter(ListFilter.ALL, cat.id) }
        }
    }

    private fun fillPanel(c: KeyboardController): View {
        val row = c.fillItem ?: return View(ctx)
        val parsed = c.fillParsed ?: return View(ctx)
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(ctx.dp(8), ctx.dp(2), ctx.dp(8), 0) }
        col.addView(TextView(ctx).apply {
            text = ctx.getString(R.string.kb_fill_title, row.item.title); maxLines = 1
            setTypeface(typeface, Typeface.BOLD); setTextColor(ctx.color(R.color.kb_key_text))
            setPadding(ctx.dp(4), ctx.dp(2), ctx.dp(4), ctx.dp(4))
        })
        val fields = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        parsed.variables.forEach { v -> fields.addView(fieldRow(c, v)) }
        col.addView(ScrollView(ctx).apply { addView(fields) },
            LinearLayout.LayoutParams(-1, minOf(ctx.dp(52) * parsed.variables.size, ctx.dp(if (isLandscape()) 60 else 112))))
        val missing = c.missingRequired()
        val buttons = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        buttons.addView(TextView(ctx).apply {
            text = if (missing.isNotEmpty()) ctx.getString(R.string.kb_fill_missing, missing.joinToString(", ")) else ""
            setTextColor(ctx.color(R.color.ck_error)); textSize = 12f; maxLines = 2
        }, LinearLayout.LayoutParams(0, -2, 1f))
        buttons.addView(textButton(R.string.action_cancel) { cb.onFillCancel() })
        buttons.addView(filledButton(R.string.kb_insert) { cb.onFillInsert() }.apply { isEnabled = missing.isEmpty() })
        col.addView(buttons)
        return col
    }

    private fun fieldRow(c: KeyboardController, v: VariableParser.VariableSpec): View {
        val focused = c.focusedVar == v.name
        val value = c.fillValues[v.name] ?: ""
        val r = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, ctx.dp(2), 0, ctx.dp(2))
        }
        r.addView(TextView(ctx).apply {
            text = if (v.required) ctx.getString(R.string.kb_var_required_label, v.name) else v.name
            typeface = MONO; textSize = 12f; maxLines = 1; setTextColor(ctx.color(R.color.kb_key_text))
        }, LinearLayout.LayoutParams(0, -2, 0.38f))
        r.addView(TextView(ctx).apply {
            text = if (focused) value + "▏" else value
            hint = if (v.required) ctx.getString(R.string.kb_var_required_hint) else ctx.getString(R.string.kb_var_optional_hint)
            typeface = MONO; textSize = 14f; maxLines = 1; minHeight = ctx.dp(44); gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(10), 0, ctx.dp(10), 0)
            setTextColor(ctx.color(R.color.kb_key_text)); setHintTextColor(ctx.color(R.color.ck_on_surface_variant))
            background = if (focused) roundedColor(ctx.primaryContainerColor()) else rounded(R.color.kb_field)
            contentDescription = v.name
            setOnClickListener { cb.onFocusVariable(v.name) }
        }, LinearLayout.LayoutParams(0, -2, 0.62f))
        return r
    }

    private fun previewPanel(c: KeyboardController): View {
        val row = c.previewItem ?: return View(ctx)
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(ctx.dp(12), ctx.dp(2), ctx.dp(8), 0) }
        col.addView(TextView(ctx).apply {
            text = row.item.title; setTypeface(typeface, Typeface.BOLD); setTextColor(ctx.color(R.color.kb_key_text))
        })
        col.addView(ScrollView(ctx).apply {
            addView(TextView(ctx).apply {
                text = if (c.previewRevealed) row.item.content else MASK
                typeface = MONO; textSize = 13f; setTextColor(ctx.color(R.color.kb_key_text))
                setPadding(0, ctx.dp(6), 0, ctx.dp(6))
            })
        }, LinearLayout.LayoutParams(-1, ctx.dp(if (isLandscape()) 90 else 180)))
        val buttons = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        buttons.addView(textButton(R.string.action_back) { cb.onPreviewBack() })
        if (!c.previewRevealed) buttons.addView(textButton(R.string.action_reveal) { cb.onPreviewReveal() })
        buttons.addView(textButton(R.string.kb_copy_to_clipboard) { cb.onPreviewCopy() })
        buttons.addView(filledButton(R.string.kb_insert) { cb.onPreviewInsert() })
        col.addView(buttons)
        return col
    }

    private fun noticePanel(textRes: Int, primary: Int, secondary: Int?, onPrimary: () -> Unit, onSecondary: (() -> Unit)?): View {
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(ctx.dp(16), ctx.dp(12), ctx.dp(16), ctx.dp(12)) }
        col.addView(TextView(ctx).apply { setText(textRes); setTextColor(ctx.color(R.color.kb_key_text)); textSize = 14f })
        val buttons = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
        if (secondary != null && onSecondary != null) buttons.addView(textButton(secondary) { onSecondary() })
        buttons.addView(filledButton(primary) { onPrimary() })
        col.addView(buttons, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ctx.dp(8) })
        return col
    }

    // ------------- small widgets -------------
    private fun rounded(colorRes: Int) = roundedColor(ctx.color(colorRes))

    private fun roundedColor(colorValue: Int) = GradientDrawable().apply {
        cornerRadius = ctx.resources.getDimension(R.dimen.radius_key); setColor(colorValue)
    }

    private fun icon(res: Int, desc: Int, onClick: () -> Unit) = ImageButton(ctx).apply {
        setImageResource(res); contentDescription = ctx.getString(desc)
        val tv = TypedValue(); ctx.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)
        setBackgroundResource(tv.resourceId)
        layoutParams = LinearLayout.LayoutParams(ctx.dimen(R.dimen.touch_min), ctx.dimen(R.dimen.touch_min))
        setOnClickListener { cb.haptic(it); onClick() }
    }

    private fun textButton(label: Int, onClick: () -> Unit) =
        MaterialButton(ctx, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
            setText(label); isAllCaps = false; minHeight = ctx.dimen(R.dimen.touch_min)
            setOnClickListener { cb.haptic(it); onClick() }
        }

    private fun filledButton(label: Int, onClick: () -> Unit) = MaterialButton(ctx).apply {
        setText(label); isAllCaps = false; minHeight = ctx.dimen(R.dimen.touch_min)
        setOnClickListener { cb.haptic(it); onClick() }
    }

    fun list(): RecyclerView = list
    fun release() = keys.release()
}

/** Keyboard rows: title + one monospace line. Sensitive items show only the title. Tap inserts, long-press previews. */
class KbAdapter(private val cb: KeyboardCallbacks) : RecyclerView.Adapter<KbAdapter.H>() {
    private var rows: List<ItemRow> = emptyList()
    class H(val root: LinearLayout, val title: TextView, val sub: TextView) : RecyclerView.ViewHolder(root)

    fun submit(newRows: List<ItemRow>) {
        if (newRows == rows) return
        rows = newRows; notifyDataSetChanged()
    }

    override fun getItemCount() = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): H {
        val ctx = parent.context
        val title = TextView(ctx).apply { maxLines = 1; setTypeface(typeface, Typeface.BOLD); setTextColor(ctx.color(R.color.kb_key_text)); textSize = 15f }
        val sub = TextView(ctx).apply { maxLines = 1; typeface = MONO; textSize = 12f; setTextColor(ctx.color(R.color.ck_on_surface_variant)) }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL; minimumHeight = ctx.dp(52); gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(16), ctx.dp(6), ctx.dp(16), ctx.dp(6))
            val tv = TypedValue(); ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
            setBackgroundResource(tv.resourceId)
            addView(title); addView(sub)
            layoutParams = RecyclerView.LayoutParams(-1, -2)
        }
        return H(root, title, sub)
    }

    override fun onBindViewHolder(h: H, position: Int) {
        val r = rows[position]
        val ctx = h.root.context
        val star = if (r.item.isFavorite) "★ " else ""
        h.title.text = star + r.item.title
        if (r.item.isSensitive) {
            h.sub.text = ctx.getString(R.string.badge_sensitive)
        } else {
            h.sub.text = r.item.content.lineSequence().firstOrNull { it.isNotBlank() } ?: ""
        }
        h.root.contentDescription = r.item.title
        h.root.setOnClickListener { cb.haptic(it); cb.onItemTap(r) }
        h.root.setOnLongClickListener { cb.onItemLongPress(r); true }
    }
}
