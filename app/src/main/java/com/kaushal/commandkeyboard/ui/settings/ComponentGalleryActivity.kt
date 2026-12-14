package com.kaushal.commandkeyboard.ui.settings

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ui.common.BaseActivity
import com.kaushal.commandkeyboard.ui.common.ButtonStyle
import com.kaushal.commandkeyboard.ui.common.TextRole
import com.kaushal.commandkeyboard.ui.common.button
import com.kaushal.commandkeyboard.ui.common.card
import com.kaushal.commandkeyboard.ui.common.color
import com.kaushal.commandkeyboard.ui.common.dimen
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.horizontal
import com.kaushal.commandkeyboard.ui.common.iconButton
import com.kaushal.commandkeyboard.ui.common.lp
import com.kaushal.commandkeyboard.ui.common.margins
import com.kaushal.commandkeyboard.ui.common.populateStateBox
import com.kaushal.commandkeyboard.ui.common.primaryColor
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.vertical

/** Debug-only Component Gallery / Theme Preview screen (CORE §3.10.7). */
class ComponentGalleryActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = dimen(R.dimen.space_screen_horizontal)
        val body = vertical(this).apply { setPadding(pad, dimen(R.dimen.space_2), pad, dimen(R.dimen.space_8)) }

        body.addView(text(this, "Typography & Devanagari", TextRole.HEADER), lp().margins(this, top = 8, bottom = 8))
        body.addView(card(this, vertical(this, dimen(R.dimen.space_card_padding)).apply {
            addView(text(this@ComponentGalleryActivity, "Header (20sp)", TextRole.HEADER))
            addView(text(this@ComponentGalleryActivity, "Title (17sp) — हिंदी और English", TextRole.TITLE), lp().margins(this@ComponentGalleryActivity, top = 4))
            addView(text(this@ComponentGalleryActivity, "Body (16sp) — सभी कमांड और टेक्स्ट आपके फ़ोन पर सुरक्षित रहते हैं।", TextRole.BODY), lp().margins(this@ComponentGalleryActivity, top = 4))
            addView(text(this@ComponentGalleryActivity, "Mono (14sp) — git commit -m \"ui: tokens\"", TextRole.MONO), lp().margins(this@ComponentGalleryActivity, top = 4))
            addView(text(this@ComponentGalleryActivity, "Small metadata (12sp)", TextRole.SMALL), lp().margins(this@ComponentGalleryActivity, top = 4))
        }), lp())

        body.addView(text(this, "Buttons & Touch Targets (48dp)", TextRole.HEADER), lp().margins(this, top = 24, bottom = 8))
        body.addView(card(this, vertical(this, dimen(R.dimen.space_card_padding)).apply {
            addView(button(this@ComponentGalleryActivity, R.string.action_save, ButtonStyle.FILLED) {
                Snackbar.make(body, R.string.msg_saved, Snackbar.LENGTH_SHORT).show()
            }, lp())
            addView(button(this@ComponentGalleryActivity, R.string.action_preview, ButtonStyle.OUTLINED) {}, lp().margins(this@ComponentGalleryActivity, top = 8))
            addView(button(this@ComponentGalleryActivity, R.string.action_cancel, ButtonStyle.TEXT) {}, lp().margins(this@ComponentGalleryActivity, top = 4))
            val icons = horizontal(this@ComponentGalleryActivity).apply {
                addView(iconButton(this@ComponentGalleryActivity, R.drawable.ic_content_copy, R.string.action_copy_content, primaryColor()))
                addView(iconButton(this@ComponentGalleryActivity, R.drawable.ic_pin, R.string.action_pin, primaryColor()), lp(-2, -2).margins(this@ComponentGalleryActivity, start = 8))
                addView(iconButton(this@ComponentGalleryActivity, R.drawable.ic_more_vert, R.string.action_more, color(R.color.ck_on_surface_variant)), lp(-2, -2).margins(this@ComponentGalleryActivity, start = 8))
            }
            addView(icons, lp().margins(this@ComponentGalleryActivity, top = 8))
        }), lp())

        body.addView(text(this, "Chips, Inputs & Switches", TextRole.HEADER), lp().margins(this, top = 24, bottom = 8))
        body.addView(card(this, vertical(this, dimen(R.dimen.space_card_padding)).apply {
            val chips = ChipGroup(this@ComponentGalleryActivity).apply { isSingleSelection = true }
            chips.addView(Chip(this@ComponentGalleryActivity).apply { text = "All"; isCheckable = true; isChecked = true })
            chips.addView(Chip(this@ComponentGalleryActivity).apply { text = "Favorites"; isCheckable = true })
            chips.addView(Chip(this@ComponentGalleryActivity).apply { text = "Disabled"; isEnabled = false })
            addView(chips, lp())

            val til = TextInputLayout(this@ComponentGalleryActivity, null, com.google.android.material.R.attr.textInputOutlinedStyle).apply {
                hint = getString(R.string.field_title)
            }
            til.addView(TextInputEditText(til.context).apply { setText(R.string.preview_sample_title) })
            addView(til, lp().margins(this@ComponentGalleryActivity, top = 12))

            addView(MaterialSwitch(this@ComponentGalleryActivity).apply {
                setText(R.string.opt_favorite); isChecked = true; minHeight = dimen(R.dimen.touch_min)
            }, lp().margins(this@ComponentGalleryActivity, top = 8))
        }), lp())

        body.addView(text(this, "Status & States", TextRole.HEADER), lp().margins(this, top = 24, bottom = 8))
        val stateCard = vertical(this, dimen(R.dimen.space_card_padding))
        val stateInner = vertical(this)
        populateStateBox(this, stateInner, loading = true, message = R.string.state_loading)
        stateCard.addView(stateInner, lp())
        stateCard.addView(text(this, "Success token sample", TextRole.BODY).apply { setTextColor(color(R.color.ck_success)) }, lp().margins(this, top = 8))
        stateCard.addView(text(this, "Warning token sample", TextRole.BODY).apply { setTextColor(color(R.color.ck_warning)) }, lp().margins(this, top = 4))
        stateCard.addView(text(this, "Error token sample", TextRole.BODY).apply { setTextColor(color(R.color.ck_error)) }, lp().margins(this, top = 4))
        body.addView(card(this, stateCard), lp())

        setScreen(R.string.screen_component_gallery, true, ScrollView(this).apply { addView(body) })
    }
}
