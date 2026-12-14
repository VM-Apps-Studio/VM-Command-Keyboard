package com.kaushal.commandkeyboard.ui.preview

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ckApp
import com.kaushal.commandkeyboard.data.db.ItemEntity
import com.kaushal.commandkeyboard.ui.common.BaseActivity
import com.kaushal.commandkeyboard.ui.common.ButtonStyle
import com.kaushal.commandkeyboard.ui.common.ItemActions
import com.kaushal.commandkeyboard.ui.common.MASK
import com.kaushal.commandkeyboard.ui.common.TextRole
import com.kaushal.commandkeyboard.ui.common.button
import com.kaushal.commandkeyboard.ui.common.card
import com.kaushal.commandkeyboard.ui.common.color
import com.kaushal.commandkeyboard.ui.common.dimen
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.horizontal
import com.kaushal.commandkeyboard.ui.common.lp
import com.kaushal.commandkeyboard.ui.common.margins
import com.kaushal.commandkeyboard.ui.common.populateStateBox
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.vertical
import com.kaushal.commandkeyboard.ui.editor.EditorActivity
import kotlinx.coroutines.launch

/** Full-screen preview. Sensitive items stay masked until Reveal. */
class PreviewActivity : BaseActivity() {
    private lateinit var body: LinearLayout
    private var revealed = false
    private var item: ItemEntity? = null
    private lateinit var actions: ItemActions

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val padH = dimen(R.dimen.space_screen_horizontal)
        body = vertical(this).apply { setPadding(padH, dp(8), padH, dimen(R.dimen.space_6)) }
        actions = ItemActions(this) { body }
        setScreen(R.string.screen_preview, true, ScrollView(this).apply { addView(body) })
    }

    override fun onResume() {
        super.onResume()
        val id = intent.getLongExtra(EXTRA_ID, -1)
        populateStateBox(this, body, loading = true, message = R.string.state_loading)
        lifecycleScope.launch {
            item = ckApp.library.getItem(id)
            revealed = item?.isSensitive == false
            render()
        }
    }

    private fun render() {
        body.removeAllViews()
        val e = item ?: run { populateStateBox(this, body, message = R.string.state_item_missing); return }
        body.addView(text(this, e.title, TextRole.HEADER))

        val content: TextView = text(this, if (revealed) e.content else MASK, TextRole.MONO).apply {
            setTextIsSelectable(revealed)
        }
        val contentBox = vertical(this, dimen(R.dimen.space_card_padding)).apply {
            setBackgroundColor(color(R.color.ck_surface_variant))
            addView(content, lp())
        }
        body.addView(card(this, contentBox), lp().margins(this, top = 16))

        if (e.note.isNotEmpty()) {
            body.addView(text(this, getString(R.string.note_label, e.note), TextRole.SMALL), lp().margins(this, top = 12))
        }

        val row = horizontal(this)
        if (!revealed) {
            row.addView(button(this, R.string.action_reveal, ButtonStyle.OUTLINED) { revealed = true; render() }, lp(-2, -2).margins(this, end = 8))
        }
        row.addView(button(this, R.string.action_copy_content, ButtonStyle.OUTLINED) { actions.copy(e) }, lp(-2, -2).margins(this, end = 8))
        row.addView(button(this, R.string.action_edit) {
            startActivity(Intent(this, EditorActivity::class.java).putExtra(EditorActivity.EXTRA_ID, e.id))
        })
        body.addView(row, lp().margins(this, top = 24))
        body.addView(button(this, R.string.action_delete, ButtonStyle.TEXT) { actions.delete(e) { finish() } }, lp(-2, -2).margins(this, top = 8))
        row.visibility = View.VISIBLE
    }

    companion object { const val EXTRA_ID = "id" }
}
