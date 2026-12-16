package com.kaushal.commandkeyboard.ui.categories

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ckApp
import com.kaushal.commandkeyboard.data.db.CategoryEntity
import com.kaushal.commandkeyboard.data.repo.CategoryNameException
import com.kaushal.commandkeyboard.data.repo.Library
import com.kaushal.commandkeyboard.data.repo.LibraryRepository
import com.kaushal.commandkeyboard.ui.common.BaseActivity
import com.kaushal.commandkeyboard.ui.common.ButtonStyle
import com.kaushal.commandkeyboard.ui.common.TextRole
import com.kaushal.commandkeyboard.ui.common.button
import com.kaushal.commandkeyboard.ui.common.TonalMenuItem
import com.kaushal.commandkeyboard.ui.common.focusAndSelectBaseName
import com.kaushal.commandkeyboard.ui.common.showTonalMenu
import com.kaushal.commandkeyboard.ui.common.softCard
import com.kaushal.commandkeyboard.ui.common.softInput
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.formatCount
import com.kaushal.commandkeyboard.ui.common.horizontal
import com.kaushal.commandkeyboard.ui.common.lp
import com.kaushal.commandkeyboard.ui.common.margins
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.vertical
import com.kaushal.commandkeyboard.ui.main.MainActivity
import kotlinx.coroutines.launch

class CategoriesActivity : BaseActivity() {
    private lateinit var body: LinearLayout
    private lateinit var recycler: RecyclerView
    private val items = mutableListOf<CategoryEntity>()
    private var currentLib: Library? = null
    private var isDragging = false

    private val adapter = object : RecyclerView.Adapter<CatVH>() {
        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CatVH {
            val ctx = parent.context
            val title = text(ctx, "", TextRole.TITLE)
            val sub = text(ctx, "", TextRole.SMALL)
            val info = vertical(ctx).apply {
                addView(title)
                addView(sub)
            }
            val more = ImageButton(ctx).apply {
                setImageResource(R.drawable.ic_more_vert)
                contentDescription = ctx.getString(R.string.action_more)
                val tv = android.util.TypedValue()
                ctx.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)
                setBackgroundResource(tv.resourceId)
                layoutParams = LinearLayout.LayoutParams(ctx.dp(48), ctx.dp(48))
            }
            val row = horizontal(ctx).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = ctx.dp(60)
                setPadding(ctx.dp(16), ctx.dp(6), ctx.dp(4), ctx.dp(6))
                addView(info, lp(0, -2, 1f))
                addView(more)
            }
            val c = softCard(ctx, row).apply {
                layoutParams = RecyclerView.LayoutParams(-1, -2).apply {
                    setMargins(0, 0, 0, ctx.dp(6))
                }
                isClickable = true
            }
            return CatVH(c, title, sub, more)
        }

        override fun onBindViewHolder(h: CatVH, position: Int) {
            val c = items[position]
            val lib = currentLib
            h.title.text = c.name
            val status = getString(if (c.isActive) R.string.category_active else R.string.category_inactive_badge)
            val count = lib?.countIn(c.id) ?: 0
            h.sub.text = getString(R.string.count_items, formatCount(count)) + " · " + status
            val open = {
                startActivity(Intent(this@CategoriesActivity, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_CATEGORY, c.id)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            }
            h.root.setOnClickListener { open() }
            h.more.setOnClickListener { anchor ->
                showTonalMenu(
                    this@CategoriesActivity,
                    anchor,
                    listOf(
                        TonalMenuItem(1, getString(R.string.action_open), R.drawable.ic_arrow_back),
                        TonalMenuItem(2, getString(R.string.action_rename), R.drawable.ic_edit),
                        TonalMenuItem(3, getString(if (c.isActive) R.string.action_deactivate else R.string.action_activate), R.drawable.ic_visibility),
                        TonalMenuItem(4, getString(R.string.action_delete), R.drawable.ic_delete, destructive = true)
                    )
                ) { id ->
                    when (id) {
                        1 -> open()
                        2 -> askName(c)
                        3 -> toggle(c)
                        4 -> confirmDelete(c)
                    }
                }
            }
        }
    }

    private class CatVH(
        val root: MaterialCardView,
        val title: android.widget.TextView,
        val sub: android.widget.TextView,
        val more: ImageButton
    ) : RecyclerView.ViewHolder(root)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        body = vertical(this).apply { setPadding(dp(16), dp(8), dp(16), dp(8)) }
        body.addView(button(this, R.string.action_add_category) { askName(null) }, lp(-2, -2))
        body.addView(text(this, R.string.categories_help, TextRole.SMALL), lp().margins(this, top = 8, bottom = 8))

        recycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@CategoriesActivity)
            this.adapter = this@CategoriesActivity.adapter
            clipToPadding = false
            setPadding(0, 0, 0, dp(24))
        }
        val helper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
            override fun isLongPressDragEnabled(): Boolean = true
            override fun onSelectedChanged(vh: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(vh, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                    isDragging = true
                    vh?.itemView?.alpha = 0.85f
                } else if (actionState == ItemTouchHelper.ACTION_STATE_IDLE && isDragging) {
                    vh?.itemView?.alpha = 1f
                    isDragging = false
                    val orderedIds = items.map { it.id }
                    lifecycleScope.launch { ckApp.library.saveCategoryOrder(orderedIds) }
                }
            }
            override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
                val from = vh.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                val moved = items.removeAt(from)
                items.add(to, moved)
                adapter.notifyItemMoved(from, to)
                return true
            }
            override fun onSwiped(vh: RecyclerView.ViewHolder, dir: Int) {}
        })
        helper.attachToRecyclerView(recycler)
        body.addView(recycler, lp(h = 0, weight = 1f))
        setScreen(R.string.screen_categories, true, body)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ckApp.library.observeLibrary().collect { lib ->
                    if (!isDragging) {
                        currentLib = lib
                        items.clear()
                        items.addAll(lib.categories)
                        adapter.notifyDataSetChanged()
                    }
                }
            }
        }
    }

    /** Deleting lives only here (Settings > Manage categories), never on the front screens. */
    private fun confirmDelete(c: CategoryEntity) {
        val lib = currentLib ?: return
        val isOther = c.name == LibraryRepository.DEFAULT_OTHER
        if (isOther || lib.categories.size <= 1) {
            Snackbar.make(body, R.string.cat_cannot_delete, Snackbar.LENGTH_LONG).show()
            return
        }
        val count = lib.countIn(c.id)
        val countText = formatCount(count)
        if (count == 0) {
            MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.cat_delete_title, c.name))
                .setMessage(R.string.cat_delete_empty_body)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_delete) { _, _ -> doDelete(c, null) }
                .show()
            return
        }
        val other = lib.categories.firstOrNull { it.name == LibraryRepository.DEFAULT_OTHER && it.id != c.id }
        val options = mutableListOf<Pair<Int, () -> Unit>>()
        if (other != null) options += R.string.cat_opt_move_other to { doDelete(c, other.id) }
        options += R.string.cat_opt_move_pick to { pickTargetAndDelete(c, lib) }
        options += R.string.cat_opt_delete_all to { confirmDeleteAll(c, countText) }
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.cat_delete_title, c.name))
            .setMessage(getString(R.string.cat_delete_has_items, countText))
            .setItems(options.map { getString(it.first) }.toTypedArray()) { _, which -> options[which].second() }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun pickTargetAndDelete(c: CategoryEntity, lib: Library) {
        val targets = lib.categories.filter { it.id != c.id }
        if (targets.isEmpty()) return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.cat_pick_target)
            .setItems(targets.map { it.name }.toTypedArray()) { _, which -> doDelete(c, targets[which].id) }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun confirmDeleteAll(c: CategoryEntity, countText: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.cat_delete_title, c.name))
            .setMessage(getString(R.string.cat_delete_all_confirm, countText))
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ -> doDelete(c, null) }
            .show()
    }

    private fun doDelete(c: CategoryEntity, moveTo: Long?) {
        lifecycleScope.launch {
            val ok = try { ckApp.library.deleteCategory(c.id, moveTo) } catch (e: Exception) { false }
            if (!ok) Snackbar.make(body, R.string.msg_action_failed, Snackbar.LENGTH_LONG).show()
        }
    }

    private fun toggle(c: CategoryEntity) {
        if (!c.isActive) { lifecycleScope.launch { ckApp.library.setCategoryActive(c.id, true) }; return }
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.deactivate_title, c.name))
            .setMessage(R.string.deactivate_body)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_deactivate) { _, _ -> lifecycleScope.launch { ckApp.library.setCategoryActive(c.id, false) } }
            .show()
    }

    private fun askName(existing: CategoryEntity?) {
        val (til, et) = softInput(this, hintRes = R.string.field_category_name, compact = true)
        et.setText(existing?.name ?: "")
        val box = vertical(this).apply { setPadding(dp(24), dp(8), dp(24), 0); addView(til, lp()) }
        MaterialAlertDialogBuilder(this)
            .setTitle(if (existing == null) R.string.action_add_category else R.string.action_rename)
            .setView(box)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_save) { _, _ ->
                val name = et.text.toString()
                lifecycleScope.launch {
                    try {
                        if (existing == null) ckApp.library.addCategory(name) else ckApp.library.renameCategory(existing.id, name)
                    } catch (e: CategoryNameException) {
                        val msg = when (e.reason) {
                            CategoryNameException.Reason.EMPTY -> R.string.err_category_name_empty
                            CategoryNameException.Reason.TOO_LONG -> R.string.err_category_name_long
                            CategoryNameException.Reason.DUPLICATE -> R.string.err_category_name_duplicate
                        }
                        Snackbar.make(body, msg, Snackbar.LENGTH_LONG).show()
                    } catch (e: Exception) {
                        Snackbar.make(body, R.string.msg_action_failed, Snackbar.LENGTH_LONG).show()
                    }
                }
            }.show()
        focusAndSelectBaseName(et)
    }
}
