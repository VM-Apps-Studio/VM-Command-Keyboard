package com.kaushal.commandkeyboard.ui.categories

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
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
import com.kaushal.commandkeyboard.ui.common.BaseActivity
import com.kaushal.commandkeyboard.ui.common.ButtonStyle
import com.kaushal.commandkeyboard.ui.common.TextRole
import com.kaushal.commandkeyboard.ui.common.button
import com.kaushal.commandkeyboard.ui.common.card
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
            val openBtn = button(ctx, R.string.action_open, ButtonStyle.TEXT) {}
            val renameBtn = button(ctx, R.string.action_rename, ButtonStyle.TEXT) {}
            val toggleBtn = button(ctx, R.string.action_deactivate, ButtonStyle.TEXT) {}
            val actions = horizontal(ctx).apply {
                addView(openBtn)
                addView(renameBtn)
                addView(toggleBtn)
            }
            val col = vertical(ctx).apply {
                setPadding(ctx.dp(16), ctx.dp(10), ctx.dp(12), ctx.dp(6))
                addView(info)
                addView(actions)
            }
            val c = card(ctx, col).apply {
                layoutParams = RecyclerView.LayoutParams(-1, -2).apply {
                    setMargins(0, 0, 0, ctx.dp(8))
                }
            }
            return CatVH(c, title, sub, openBtn, renameBtn, toggleBtn)
        }

        override fun onBindViewHolder(h: CatVH, position: Int) {
            val c = items[position]
            val lib = currentLib
            h.title.text = c.name
            val status = getString(if (c.isActive) R.string.category_active else R.string.category_inactive_badge)
            val count = lib?.countIn(c.id) ?: 0
            h.sub.text = getString(R.string.count_items, formatCount(count)) + " · " + status
            h.openBtn.setOnClickListener {
                startActivity(Intent(this@CategoriesActivity, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_CATEGORY, c.id)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            }
            h.renameBtn.setOnClickListener { askName(c) }
            h.toggleBtn.setText(if (c.isActive) R.string.action_deactivate else R.string.action_activate)
            h.toggleBtn.setOnClickListener { toggle(c) }
        }
    }

    private class CatVH(
        val root: MaterialCardView,
        val title: android.widget.TextView,
        val sub: android.widget.TextView,
        val openBtn: android.widget.Button,
        val renameBtn: android.widget.Button,
        val toggleBtn: android.widget.Button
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
        val et = EditText(this).apply { setText(existing?.name ?: ""); isSingleLine = true; hint = getString(R.string.field_category_name) }
        val box = vertical(this).apply { setPadding(dp(24), dp(8), dp(24), 0); addView(et, lp()) }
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
    }
}
