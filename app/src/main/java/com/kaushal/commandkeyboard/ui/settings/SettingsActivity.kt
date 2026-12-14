package com.kaushal.commandkeyboard.ui.settings

import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar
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
import com.kaushal.commandkeyboard.ui.common.color
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.lp
import com.kaushal.commandkeyboard.ui.common.margins
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.vertical
import com.kaushal.commandkeyboard.ui.importexport.ImportExportActivity
import com.kaushal.commandkeyboard.ui.onboarding.OnboardingActivity
import kotlinx.coroutines.launch

class SettingsActivity : BaseActivity() {
    private lateinit var body: LinearLayout
    private val s get() = ckApp.settings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        body = vertical(this).apply { setPadding(dp(16), dp(8), dp(16), dp(32)) }
        setScreen(R.string.screen_settings, true, ScrollView(this).apply { addView(body) })
        build()
    }

    /** Language changed: redraw this screen in place (no restart, no flash). */
    override fun onLocaleChanged() {
        toolbar.setTitle(R.string.screen_settings)
        body.removeAllViews()
        build()
    }

    private fun header(res: Int) = body.addView(text(this, res, TextRole.TITLE), lp().margins(this, top = 24, bottom = 8))

    private fun toggle(options: List<Pair<Int, Boolean>>, onPick: (Int) -> Unit): MaterialButtonToggleGroup {
        val g = MaterialButtonToggleGroup(this).apply { isSingleSelection = true; isSelectionRequired = true }
        val ids = options.mapIndexed { i, (label, checked) ->
            val b = button(this, label, ButtonStyle.OUTLINED) {}.apply { id = android.view.View.generateViewId() }
            g.addView(b, LinearLayout.LayoutParams(0, -2, 1f))
            if (checked) g.check(b.id)
            b.id to i
        }.toMap()
        g.addOnButtonCheckedListener { _, id, checked -> if (checked) ids[id]?.let(onPick) }
        body.addView(g, lp())
        return g
    }

    private fun switch(label: Int, value: Boolean, onChange: (Boolean) -> Unit) {
        body.addView(MaterialSwitch(this).apply {
            setText(label); isChecked = value; minHeight = dp(48)
            setOnCheckedChangeListener { _, c -> onChange(c) }
        }, lp())
    }

    private fun build() {
        header(R.string.set_language)
        toggle(listOf(R.string.lang_hindi to (s.language == SettingsRepository.LANG_HI), R.string.lang_english to (s.language == SettingsRepository.LANG_EN))) { i ->
            val lang = if (i == 0) SettingsRepository.LANG_HI else SettingsRepository.LANG_EN
            if (lang != s.language) { s.language = lang; AppearanceManager.applyLanguage(lang) }
        }

        header(R.string.set_theme)
        val t = s.theme
        toggle(listOf(R.string.theme_system to (t == ThemeMode.SYSTEM), R.string.theme_light to (t == ThemeMode.LIGHT), R.string.theme_dark to (t == ThemeMode.DARK))) { i ->
            val mode = ThemeMode.entries[i]
            if (mode != s.theme) { s.theme = mode; AppearanceManager.applyTheme(mode) }
        }

        header(R.string.set_keyboard)
        body.addView(text(this, R.string.set_launcher_note, TextRole.SMALL), lp().margins(this, bottom = 8))
        switch(R.string.set_haptics, s.haptics) { s.haptics = it }
        switch(R.string.set_favorites_first, s.favoritesFirst) { s.favoritesFirst = it }
        body.addView(text(this, R.string.set_multiline, TextRole.BODY), lp().margins(this, top = 8, bottom = 4))
        toggle(listOf(R.string.multiline_as_saved to (s.multilineMode == MultilineMode.AS_SAVED), R.string.multiline_single to (s.multilineMode == MultilineMode.SINGLE_LINE))) { i ->
            s.multilineMode = MultilineMode.entries[i]
        }
        body.addView(text(this, R.string.caveat_multiline, TextRole.SMALL), lp().margins(this, top = 4))
        body.addView(button(this, R.string.screen_keyboard_setup, ButtonStyle.OUTLINED) {
            startActivity(Intent(this, OnboardingActivity::class.java))
        }, lp().margins(this, top = 8))
        body.addView(text(this, timingText(), TextRole.SMALL), lp().margins(this, top = 8))

        header(R.string.set_data)
        body.addView(text(this, R.string.set_backup_note, TextRole.SMALL), lp().margins(this, bottom = 8))
        body.addView(button(this, R.string.screen_import_export, ButtonStyle.OUTLINED) {
            startActivity(Intent(this, ImportExportActivity::class.java))
        }, lp())
        body.addView(button(this, R.string.manage_categories, ButtonStyle.OUTLINED) {
            startActivity(Intent(this, CategoriesActivity::class.java))
        }, lp().margins(this, top = 8))

        header(R.string.set_permissions)
        body.addView(text(this, R.string.set_permissions_body), lp())

        header(R.string.screen_about)
        body.addView(button(this, R.string.screen_about, ButtonStyle.OUTLINED) { startActivity(Intent(this, AboutActivity::class.java)) }, lp())

        header(R.string.set_danger)
        body.addView(button(this, R.string.action_erase_all) { confirmErase() }.apply {
            setBackgroundColor(color(R.color.ck_error)); setTextColor(color(R.color.ck_on_error))
        }, lp())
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
