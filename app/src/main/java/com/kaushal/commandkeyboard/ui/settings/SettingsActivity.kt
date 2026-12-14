package com.kaushal.commandkeyboard.ui.settings

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar
import com.kaushal.commandkeyboard.BuildConfig
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ckApp
import com.kaushal.commandkeyboard.data.repo.SettingsRepository
import com.kaushal.commandkeyboard.data.repo.ThemeMode
import com.kaushal.commandkeyboard.domain.MultilineMode
import com.kaushal.commandkeyboard.settings.AppearanceManager
import com.kaushal.commandkeyboard.ui.about.AboutActivity
import com.kaushal.commandkeyboard.ui.categories.CategoriesActivity
import com.kaushal.commandkeyboard.ui.common.BaseActivity
import com.kaushal.commandkeyboard.ui.common.ButtonStyle
import com.kaushal.commandkeyboard.ui.common.TextRole
import com.kaushal.commandkeyboard.ui.common.button
import com.kaushal.commandkeyboard.ui.common.card
import com.kaushal.commandkeyboard.ui.common.color
import com.kaushal.commandkeyboard.ui.common.dimen
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.horizontal
import com.kaushal.commandkeyboard.ui.common.lp
import com.kaushal.commandkeyboard.ui.common.margins
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.vertical
import com.kaushal.commandkeyboard.ui.importexport.ImportExportActivity
import com.kaushal.commandkeyboard.ui.onboarding.OnboardingActivity
import com.kaushal.commandkeyboard.ui.theme.AccentTheme
import com.kaushal.commandkeyboard.ui.theme.TextScale
import com.kaushal.commandkeyboard.ui.theme.ThemeTokens
import kotlinx.coroutines.launch

class SettingsActivity : BaseActivity() {
    private lateinit var body: LinearLayout
    private var previewRow: LinearLayout? = null
    private val s get() = ckApp.settings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val padH = dimen(R.dimen.space_screen_horizontal)
        body = vertical(this).apply { setPadding(padH, dimen(R.dimen.space_2), padH, dimen(R.dimen.space_8)) }
        setScreen(R.string.screen_settings, true, ScrollView(this).apply { addView(body) })
        build()
    }

    /** Language changed: redraw this screen in place (no restart, no flash). */
    override fun onLocaleChanged() {
        toolbar.setTitle(R.string.screen_settings)
        body.removeAllViews()
        build()
    }

    private fun header(res: Int) = body.addView(
        text(this, res, TextRole.TITLE),
        lp().margins(this, top = 24, bottom = 8)
    )

    private fun toggle(parent: LinearLayout, options: List<Pair<Int, Boolean>>, onPick: (Int) -> Unit): MaterialButtonToggleGroup {
        val g = MaterialButtonToggleGroup(this).apply { isSingleSelection = true; isSelectionRequired = true }
        val ids = options.mapIndexed { i, (label, checked) ->
            val b = button(this, label, ButtonStyle.OUTLINED) {}.apply { id = View.generateViewId() }
            g.addView(b, LinearLayout.LayoutParams(0, -2, 1f))
            if (checked) g.check(b.id)
            b.id to i
        }.toMap()
        g.addOnButtonCheckedListener { _, id, checked -> if (checked) ids[id]?.let(onPick) }
        parent.addView(g, lp())
        return g
    }

    private fun switch(parent: LinearLayout, label: Int, value: Boolean, onChange: (Boolean) -> Unit) {
        parent.addView(MaterialSwitch(this).apply {
            setText(label); isChecked = value; minHeight = dimen(R.dimen.touch_min)
            setOnCheckedChangeListener { _, c -> onChange(c) }
        }, lp())
    }

    private fun build() {
        header(R.string.set_language)
        toggle(body, listOf(
            R.string.lang_hindi to (s.language == SettingsRepository.LANG_HI),
            R.string.lang_english to (s.language == SettingsRepository.LANG_EN)
        )) { i ->
            val lang = if (i == 0) SettingsRepository.LANG_HI else SettingsRepository.LANG_EN
            if (lang != s.language) { s.language = lang; AppearanceManager.applyLanguage(lang) }
        }

        buildAppearanceSection()

        header(R.string.set_keyboard)
        val kbCard = vertical(this, dimen(R.dimen.space_card_padding)).apply {
            addView(text(this@SettingsActivity, R.string.set_launcher_note, TextRole.SMALL), lp().margins(this@SettingsActivity, bottom = 8))
            switch(this, R.string.set_haptics, s.haptics) { s.haptics = it }
            switch(this, R.string.set_favorites_first, s.favoritesFirst) { s.favoritesFirst = it }
            addView(text(this@SettingsActivity, R.string.set_multiline, TextRole.BODY), lp().margins(this@SettingsActivity, top = 12, bottom = 4))
            toggle(this, listOf(
                R.string.multiline_as_saved to (s.multilineMode == MultilineMode.AS_SAVED),
                R.string.multiline_single to (s.multilineMode == MultilineMode.SINGLE_LINE)
            )) { i -> s.multilineMode = MultilineMode.entries[i] }
            addView(text(this@SettingsActivity, R.string.caveat_multiline, TextRole.SMALL), lp().margins(this@SettingsActivity, top = 6))
            addView(button(this@SettingsActivity, R.string.screen_keyboard_setup, ButtonStyle.OUTLINED) {
                startActivity(Intent(this@SettingsActivity, OnboardingActivity::class.java))
            }, lp().margins(this@SettingsActivity, top = 12))
            addView(text(this@SettingsActivity, timingText(), TextRole.SMALL), lp().margins(this@SettingsActivity, top = 8))
        }
        body.addView(card(this, kbCard), lp())

        header(R.string.set_data)
        val dataCard = vertical(this, dimen(R.dimen.space_card_padding)).apply {
            addView(text(this@SettingsActivity, R.string.set_backup_note, TextRole.SMALL), lp().margins(this@SettingsActivity, bottom = 12))
            addView(button(this@SettingsActivity, R.string.screen_import_export, ButtonStyle.OUTLINED) {
                startActivity(Intent(this@SettingsActivity, ImportExportActivity::class.java))
            }, lp())
            addView(button(this@SettingsActivity, R.string.manage_categories, ButtonStyle.OUTLINED) {
                startActivity(Intent(this@SettingsActivity, CategoriesActivity::class.java))
            }, lp().margins(this@SettingsActivity, top = 8))
        }
        body.addView(card(this, dataCard), lp())

        header(R.string.set_permissions)
        val permCard = vertical(this, dimen(R.dimen.space_card_padding)).apply {
            addView(text(this@SettingsActivity, R.string.set_permissions_body), lp())
        }
        body.addView(card(this, permCard), lp())

        header(R.string.screen_about)
        body.addView(button(this, R.string.screen_about, ButtonStyle.OUTLINED) {
            startActivity(Intent(this, AboutActivity::class.java))
        }, lp())

        if (BuildConfig.DEBUG) {
            body.addView(button(this, R.string.action_open_gallery, ButtonStyle.TEXT) {
                startActivity(Intent(this, ComponentGalleryActivity::class.java))
            }, lp().margins(this, top = 8))
        }

        header(R.string.set_danger)
        body.addView(button(this, R.string.action_erase_all) { confirmErase() }.apply {
            setBackgroundColor(color(R.color.ck_error))
            setTextColor(color(R.color.ck_on_error))
        }, lp())
    }

    /** CORE §3.8 & §3.9: Mode selector, named Accent swatch grid, side-by-side Light/Dark live preview, Text size, Reset. */
    private fun buildAppearanceSection() {
        header(R.string.set_appearance)
        val box = vertical(this, dimen(R.dimen.space_card_padding))

        box.addView(text(this, R.string.set_theme, TextRole.BODY), lp().margins(this, bottom = 6))
        val t = s.theme
        toggle(box, listOf(
            R.string.theme_system to (t == ThemeMode.SYSTEM),
            R.string.theme_light to (t == ThemeMode.LIGHT),
            R.string.theme_dark to (t == ThemeMode.DARK)
        )) { i ->
            val mode = ThemeMode.entries[i]
            if (mode != s.theme) { s.theme = mode; AppearanceManager.applyTheme(mode) }
        }

        box.addView(text(this, R.string.set_accent, TextRole.BODY), lp().margins(this, top = 16, bottom = 8))
        box.addView(buildAccentGrid(), lp())

        box.addView(text(this, R.string.set_text_size, TextRole.BODY), lp().margins(this, top = 16, bottom = 6))
        val currentScale = s.textScale
        toggle(box, TextScale.entries.map { it.labelRes to (it == currentScale) }) { i ->
            val next = TextScale.entries[i]
            if (next != s.textScale) { s.textScale = next; recreate() }
        }

        box.addView(text(this, R.string.appearance_preview, TextRole.BODY), lp().margins(this, top = 16, bottom = 8))
        previewRow = horizontal(this).apply { gravity = Gravity.TOP }
        refreshLivePreview()
        box.addView(previewRow, lp())

        box.addView(button(this, R.string.action_reset_appearance, ButtonStyle.TEXT) {
            s.theme = ThemeMode.SYSTEM
            s.accent = AccentTheme.TEAL
            s.textScale = TextScale.DEFAULT
            AppearanceManager.applyTheme(ThemeMode.SYSTEM)
            Snackbar.make(body, R.string.appearance_reset_done, Snackbar.LENGTH_SHORT).show()
            recreate()
        }, lp(-2, -2).margins(this, top = 8))

        body.addView(card(this, box), lp())
    }

    private fun buildAccentGrid(): LinearLayout {
        val grid = vertical(this)
        val night = ThemeTokens.isNight(this)
        val selected = s.accent
        val rows = AccentTheme.entries.chunked(3)
        rows.forEachIndexed { rIdx, chunk ->
            val row = horizontal(this).apply { gravity = Gravity.TOP }
            chunk.forEachIndexed { cIdx, accent ->
                val item = vertical(this).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    minimumHeight = dimen(R.dimen.touch_min)
                    setPadding(dp(4), dp(6), dp(4), dp(6))
                    isClickable = true
                    isFocusable = true
                    contentDescription = getString(accent.labelRes)
                    val tv = TypedValue()
                    theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
                    setBackgroundResource(tv.resourceId)
                    setOnClickListener {
                        if (s.accent != accent) {
                            s.accent = accent
                            recreate()
                        }
                    }
                }
                val swatchColor = ThemeTokens.swatchColor(this, accent, night)
                val onSwatch = ThemeTokens.onSwatchColor(this, accent, night)
                val isSel = accent == selected
                val circle = FrameLayout(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(swatchColor)
                        if (isSel) setStroke(dp(2), color(R.color.ck_on_surface))
                    }
                    if (isSel) {
                        addView(ImageView(this@SettingsActivity).apply {
                            setImageResource(R.drawable.ic_check)
                            imageTintList = ColorStateList.valueOf(onSwatch)
                        }, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
                    }
                }
                item.addView(circle, LinearLayout.LayoutParams(dp(40), dp(40)))
                item.addView(text(this, accent.labelRes, TextRole.SMALL).apply {
                    gravity = Gravity.CENTER
                    maxLines = 2
                    if (isSel) setTypeface(typeface, Typeface.BOLD)
                }, lp().margins(this, top = 4))

                val p = LinearLayout.LayoutParams(0, -2, 1f)
                if (cIdx > 0) p.marginStart = dp(8)
                row.addView(item, p)
            }
            // Pad incomplete row so columns stay aligned
            repeat(3 - chunk.size) {
                row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(8) })
            }
            grid.addView(row, lp().margins(this, top = if (rIdx > 0) 8 else 0))
        }
        return grid
    }

    private fun refreshLivePreview() {
        val container = previewRow ?: return
        container.removeAllViews()
        container.addView(buildModePreviewCard(night = false), LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        container.addView(buildModePreviewCard(night = true), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
    }

    private fun buildModePreviewCard(night: Boolean): MaterialCardView {
        val ctx = ThemeTokens.nightContext(this, night)
        val accent = s.accent
        val scale = s.textScale.factor
        val bg = ContextCompat.getColor(ctx, R.color.ck_background)
        val surface = ContextCompat.getColor(ctx, R.color.ck_surface)
        val onSurface = ContextCompat.getColor(ctx, R.color.ck_on_surface)
        val onVar = ContextCompat.getColor(ctx, R.color.ck_on_surface_variant)
        val outline = ContextCompat.getColor(ctx, R.color.ck_outline)
        val primary = ThemeTokens.swatchColor(this, accent, night)
        val onPrimary = ThemeTokens.onSwatchColor(this, accent, night)

        val col = vertical(this, dp(10)).apply {
            setBackgroundColor(bg)
            addView(TextView(this@SettingsActivity).apply {
                setText(if (night) R.string.preview_dark else R.string.preview_light)
                setTextColor(onVar)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.text_label_small))
                setTypeface(typeface, Typeface.BOLD)
            })
            val innerCard = MaterialCardView(this@SettingsActivity).apply {
                radius = resources.getDimension(R.dimen.radius_small)
                cardElevation = 0f
                strokeWidth = dp(1)
                strokeColor = outline
                setCardBackgroundColor(surface)
                val inner = vertical(this@SettingsActivity, dp(8)).apply {
                    addView(TextView(this@SettingsActivity).apply {
                        setText(R.string.preview_sample_title)
                        setTextColor(onSurface)
                        setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.text_body_medium) * scale)
                        setTypeface(typeface, Typeface.BOLD)
                        maxLines = 1
                    })
                    addView(TextView(this@SettingsActivity).apply {
                        setText(R.string.preview_sample_hindi)
                        setTextColor(onVar)
                        setLineSpacing(0f, 1.25f)
                        setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.text_label_small) * scale)
                        maxLines = 1
                    }, lp().margins(this@SettingsActivity, top = 2))
                    val row = horizontal(this@SettingsActivity).apply {
                        addView(TextView(this@SettingsActivity).apply {
                            setText(R.string.preview_sample_button)
                            setTextColor(onPrimary)
                            setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.text_label_small))
                            setPadding(dp(10), dp(4), dp(10), dp(4))
                            background = GradientDrawable().apply {
                                cornerRadius = dp(12).toFloat()
                                setColor(primary)
                            }
                        })
                    }
                    addView(row, lp().margins(this@SettingsActivity, top = 6))
                }
                addView(inner)
            }
            addView(innerCard, lp().margins(this@SettingsActivity, top = 6))
        }
        return MaterialCardView(this).apply {
            radius = resources.getDimension(R.dimen.radius_medium)
            cardElevation = 0f
            strokeWidth = dp(1)
            strokeColor = outline
            addView(col)
        }
    }

    private fun timingText(): String {
        val cold = s.lastColdOpenMs; val warm = s.lastWarmOpenMs
        val na = getString(R.string.timing_untested)
        return getString(R.string.timing_line, if (cold >= 0) getString(R.string.timing_ms, cold) else na, if (warm >= 0) getString(R.string.timing_ms, warm) else na)
    }

    /** Strong confirmation: the user must type the confirmation word. */
    private fun confirmErase() {
        val word = getString(R.string.erase_confirm_word)
        val et = EditText(this).apply { isSingleLine = true; hint = word }
        val box = vertical(this).apply {
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(text(this@SettingsActivity, getString(R.string.erase_body, word))); addView(et, lp())
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.erase_title).setView(box)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_erase_all) { _, _ ->
                if (et.text.toString().trim() != word) {
                    Snackbar.make(body, R.string.erase_word_mismatch, Snackbar.LENGTH_LONG).show(); return@setPositiveButton
                }
                lifecycleScope.launch {
                    try {
                        ckApp.library.eraseAll()
                        val lang = s.language
                        s.resetAll(); s.language = lang; s.onboardingDone = true
                        Snackbar.make(body, R.string.erase_done, Snackbar.LENGTH_LONG).show()
                    } catch (e: Exception) {
                        Snackbar.make(body, R.string.msg_action_failed, Snackbar.LENGTH_LONG).show()
                    }
                }
            }.show()
    }
}
