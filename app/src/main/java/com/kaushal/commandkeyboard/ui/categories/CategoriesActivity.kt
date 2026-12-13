package com.kaushal.commandkeyboard.ui.categories

import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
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
import com.kaushal.commandkeyboard.ui.main.ItemAdapter
import com.kaushal.commandkeyboard.ui.main.MainActivity
import kotlinx.coroutines.launch

class CategoriesActivity : BaseActivity() {
    private lateinit var body: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        body = vertical(this).apply { setPadding(dp(16), dp(8), dp(16), dp(24)) }
        setScreen(R.string.screen_categories, true, ScrollView(this).apply { addView(body) })
        body.addView(text(this, R.string.state_loading))
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { ckApp.library.observeLibrary().collect { render(it) } }
        }
    }

    private fun render(lib: Library) {
        body.removeAllViews()
        body.addView(button(this, R.string.action_add_category) { askName(null) }, lp(-2, -2))
        body.addView(text(this, R.string.categories_help, TextRole.SMALL), lp().margins(this, top = 8, bottom = 8))
        lib.categories.forEachIndexed { index, c ->
            val info = vertical(this).apply {
                addView(text(this@CategoriesActivity, c.name, TextRole.TITLE))
                val status = getString(if (c.isActive) R.string.category_active else R.string.category_inactive_badge)
                addView(text(this@CategoriesActivity, getString(R.string.count_items, formatCount(lib.countIn(c.id))) + " · " + status, TextRole.SMALL))
            }
            val up = ItemAdapter.iconButton(this, R.drawable.ic_arrow_back).apply {
                rotation = 90f; contentDescription = getString(R.string.action_move_up); isEnabled = index > 0
                setOnClickListener { lifecycleScope.launch { ckApp.library.moveCategory(c.id, -1) } }
            }
            val down = ItemAdapter.iconButton(this, R.drawable.ic_arrow_back).apply {
                rotation = -90f; contentDescription = getString(R.string.action_move_down); isEnabled = index < lib.categories.size - 1
                setOnClickListener { lifecycleScope.launch { ckApp.library.moveCategory(c.id, 1) } }
            }
            val top = horizontal(this).apply { addView(info, lp(0, -2, 1f)); addView(up); addView(down) }
            val actions = horizontal(this).apply {
                addView(button(this@CategoriesActivity, R.string.action_open, ButtonStyle.TEXT) {
                    startActivity(Intent(this@CategoriesActivity, MainActivity::class.java)
                        .putExtra(MainActivity.EXTRA_CATEGORY, c.id).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                })
                addView(button(this@CategoriesActivity, R.string.action_rename, ButtonStyle.TEXT) { askName(c) })
                addView(button(this@CategoriesActivity, if (c.isActive) R.string.action_deactivate else R.string.action_activate, ButtonStyle.TEXT) {
                    toggle(c)
                })
            }
            val col = vertical(this).apply { setPadding(dp(16), dp(8), dp(8), dp(4)); addView(top); addView(actions) }
            body.addView(card(this, col), lp().margins(this, bottom = 8))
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
