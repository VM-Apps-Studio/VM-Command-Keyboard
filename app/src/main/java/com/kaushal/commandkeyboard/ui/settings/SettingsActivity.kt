package com.kaushal.commandkeyboard.ui.settings

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.lifecycle.lifecycleScope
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
import com.kaushal.commandkeyboard.ui.common.spToPx
import androidx.core.widget.TextViewCompat
import com.kaushal.commandkeyboard.ui.common.focusAndSelectBaseName
import com.kaushal.commandkeyboard.ui.common.lp
import com.kaushal.commandkeyboard.ui.common.margins
import com.kaushal.commandkeyboard.ui.common.segmentedControl
import com.kaushal.commandkeyboard.ui.common.settingsGroup
import com.kaushal.commandkeyboard.ui.common.softInput
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.vertical
import com.kaushal.commandkeyboard.ui.importexport.ImportExportActivity
import com.kaushal.commandkeyboard.ui.onboarding.OnboardingActivity
import kotlinx.coroutines.launch

class SettingsActivity : BaseActivity() {
    private lateinit var body: LinearLayout
    private lateinit var scroll: ScrollView
    private val s get() = ckApp.settings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        body = vertical(this).apply { setPadding(dp(16), dp(8), dp(16), dp(32)) }
        scroll = ScrollView(this).apply { addView(body) }
        setScreen(R.string.screen_settings, true, scroll)
        build()
    }

    /** Language changed: redraw this screen in place (no restart, no flash). */
    override fun onLocaleChanged() {
        val y = scroll.scrollY
        toolbar.setTitle(R.string.screen_settings)
        body.removeAllViews()
        build()
        scroll.post { scroll.scrollTo(0, y) }
    }

    private fun header(res: Int) = body.addView(text(this, res, TextRole.TITLE), lp().margins(this, top = 20, bottom = 8, start = 4))

    private fun LinearLayout.addSwitch(label: Int, value: Boolean, onChange: (Boolean) -> Unit) {
        addView(MaterialSwitch(this@SettingsActivity).apply {
            setText(label); isChecked = value; minHeight = dp(48); includeFontPadding = false; maxLines = 1; TextViewCompat.setLineHeight(this, spToPx(20f))
            setOnCheckedChangeListener { _, c -> onChange(c) }
        }, lp())
    }

    private fun build() {
        header(R.string.set_language)
        body.addView(settingsGroup(this) {
            addView(segmentedControl(
                this@SettingsActivity,
                listOf(R.string.lang_hindi to (s.language == SettingsRepository.LANG_HI), R.string.lang_english to (s.language == SettingsRepository.LANG_EN))
            ) { i ->
                val lang = if (i == 0) SettingsRepository.LANG_HI else SettingsRepository.LANG_EN
                if (lang != s.language) { s.language = lang; AppearanceManager.applyLanguage(lang) }
            }, lp())
        }, lp())

        header(R.string.set_theme)
        val t = s.theme
        body.addView(settingsGroup(this) {
            addView(segmentedControl(
                this@SettingsActivity,
                listOf(R.string.theme_system to (t == ThemeMode.SYSTEM), R.string.theme_light to (t == ThemeMode.LIGHT), R.string.theme_dark to (t == ThemeMode.DARK))
            ) { i ->
                val mode = ThemeMode.entries[i]
                if (mode != s.theme) { s.theme = mode; AppearanceManager.applyTheme(mode) }
            }, lp())
        }, lp())

        header(R.string.set_keyboard)
        body.addView(settingsGroup(this) {
            addView(text(this@SettingsActivity, R.string.set_launcher_note, TextRole.SMALL), lp().margins(this@SettingsActivity, bottom = 6))
            addSwitch(R.string.set_haptics, s.haptics) { s.haptics = it }
            addSwitch(R.string.set_favorites_first, s.favoritesFirst) { s.favoritesFirst = it }
            addView(text(this@SettingsActivity, R.string.set_multiline, TextRole.BODY), lp().margins(this@SettingsActivity, top = 8, bottom = 6))
            addView(segmentedControl(
                this@SettingsActivity,
                listOf(R.string.multiline_as_saved to (s.multilineMode == MultilineMode.AS_SAVED), R.string.multiline_single to (s.multilineMode == MultilineMode.SINGLE_LINE))
            ) { i ->
                s.multilineMode = MultilineMode.entries[i]
            }, lp())
            addView(text(this@SettingsActivity, R.string.caveat_multiline, TextRole.SMALL), lp().margins(this@SettingsActivity, top = 6))
            addView(button(this@SettingsActivity, R.string.screen_keyboard_setup, ButtonStyle.OUTLINED) {
                startActivity(Intent(this@SettingsActivity, OnboardingActivity::class.java))
            }, lp().margins(this@SettingsActivity, top = 10))
            addView(text(this@SettingsActivity, timingText(), TextRole.SMALL), lp().margins(this@SettingsActivity, top = 8))
        }, lp())

        header(R.string.set_data)
        body.addView(settingsGroup(this) {
            addView(text(this@SettingsActivity, R.string.set_backup_note, TextRole.SMALL), lp().margins(this@SettingsActivity, bottom = 8))
            addView(button(this@SettingsActivity, R.string.screen_import_export, ButtonStyle.OUTLINED) {
                startActivity(Intent(this@SettingsActivity, ImportExportActivity::class.java))
            }, lp())
            addView(button(this@SettingsActivity, R.string.manage_categories, ButtonStyle.OUTLINED) {
                startActivity(Intent(this@SettingsActivity, CategoriesActivity::class.java))
            }, lp().margins(this@SettingsActivity, top = 8))
        }, lp())

        header(R.string.set_permissions)
        body.addView(settingsGroup(this) {
            addView(text(this@SettingsActivity, R.string.set_permissions_body), lp())
        }, lp())

        header(R.string.screen_about)
        body.addView(settingsGroup(this) {
            addView(button(this@SettingsActivity, R.string.screen_about, ButtonStyle.OUTLINED) {
                startActivity(Intent(this@SettingsActivity, AboutActivity::class.java))
            }, lp())
        }, lp())

        header(R.string.set_danger)
        body.addView(settingsGroup(this) {
            addView(button(this@SettingsActivity, R.string.action_erase_all) { confirmErase() }.apply {
                setBackgroundColor(color(R.color.ck_error)); setTextColor(color(R.color.ck_on_error))
            }, lp())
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
        val (til, et) = softInput(this, hintText = word, compact = true)
        val box = vertical(this).apply {
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(text(this@SettingsActivity, getString(R.string.erase_body, word)))
            addView(til, lp().margins(this@SettingsActivity, top = 10))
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
        focusAndSelectBaseName(et)
    }
}
