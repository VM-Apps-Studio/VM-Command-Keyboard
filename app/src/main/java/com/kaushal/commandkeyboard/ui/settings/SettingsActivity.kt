package com.kaushal.commandkeyboard.ui.settings

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.google.android.material.R as M3R
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ckApp
import com.kaushal.commandkeyboard.data.repo.AccentColor
import com.kaushal.commandkeyboard.data.repo.SettingsRepository
import com.kaushal.commandkeyboard.data.repo.ThemeMode
import com.kaushal.commandkeyboard.domain.MultilineMode
import com.kaushal.commandkeyboard.settings.AppearanceManager
import com.kaushal.commandkeyboard.ui.about.AboutActivity
import com.kaushal.commandkeyboard.ui.categories.CategoriesActivity
import com.kaushal.commandkeyboard.ui.common.BaseActivity
import com.kaushal.commandkeyboard.ui.common.ButtonStyle
import com.kaushal.commandkeyboard.ui.common.TextRole
import com.kaushal.commandkeyboard.ui.common.TonalSwitchRow
import com.kaushal.commandkeyboard.ui.common.button
import com.kaushal.commandkeyboard.ui.common.color
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.focusAndSelectBaseName
import com.kaushal.commandkeyboard.ui.common.horizontal
import com.kaushal.commandkeyboard.ui.common.lp
import com.kaushal.commandkeyboard.ui.common.margins
import com.kaushal.commandkeyboard.ui.common.segmentedControl
import com.kaushal.commandkeyboard.ui.common.settingsGroup
import com.kaushal.commandkeyboard.ui.common.softInput
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.themeColor
import com.kaushal.commandkeyboard.ui.common.vertical
import com.kaushal.commandkeyboard.ui.importexport.ImportExportActivity
import com.kaushal.commandkeyboard.ui.onboarding.OnboardingActivity
import com.kaushal.commandkeyboard.update.AppUpdateChecker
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
        addView(TonalSwitchRow(this@SettingsActivity, label, value).apply {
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

            addSwitch(R.string.set_amoled_black, s.amoledBlack) { on ->
                if (s.amoledBlack != on) {
                    s.amoledBlack = on
                    recreate()
                }
            }
            addView(text(this@SettingsActivity, R.string.set_amoled_sub, TextRole.SMALL), lp().margins(this@SettingsActivity, bottom = 10))

            addView(text(this@SettingsActivity, R.string.set_accent_color, TextRole.BODY), lp().margins(this@SettingsActivity, top = 2, bottom = 8))
            addView(buildAccentRow(), lp())

            addView(text(this@SettingsActivity, R.string.set_live_preview, TextRole.BODY), lp().margins(this@SettingsActivity, top = 12, bottom = 6))
            addView(buildLivePreview(), lp())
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
            addView(button(this@SettingsActivity, R.string.update_check_title, ButtonStyle.OUTLINED) {
                AppUpdateChecker.checkForUpdates(this@SettingsActivity, body)
            }, lp().margins(this@SettingsActivity, top = 8))
        }, lp())

        header(R.string.set_danger)
        body.addView(settingsGroup(this) {
            addView(button(this@SettingsActivity, R.string.action_erase_all) { confirmErase() }.apply {
                setBackgroundColor(color(R.color.ck_error)); setTextColor(color(R.color.ck_on_error))
            }, lp())
        }, lp())
    }

    private data class SwatchSpec(val accent: AccentColor, val labelRes: Int, val primaryLight: Int, val containerLight: Int, val primaryDark: Int, val containerDark: Int)

    private fun swatches(): List<SwatchSpec> = buildList {
        if (Build.VERSION.SDK_INT >= 31) {
            add(SwatchSpec(AccentColor.DYNAMIC, R.string.accent_dynamic, themeColor(M3R.attr.colorPrimary), themeColor(M3R.attr.colorPrimaryContainer), themeColor(M3R.attr.colorPrimary), themeColor(M3R.attr.colorPrimaryContainer)))
        }
        add(SwatchSpec(AccentColor.BLUE, R.string.accent_blue, 0xFF1565C0.toInt(), 0xFFD6E4FF.toInt(), 0xFF9ECAFF.toInt(), 0xFF00497D.toInt()))
        add(SwatchSpec(AccentColor.TEAL, R.string.accent_teal, 0xFF1D6B60.toInt(), 0xFFCDE8E2.toInt(), 0xFF7FD3C5.toInt(), 0xFF0F5148.toInt()))
        add(SwatchSpec(AccentColor.GREEN, R.string.accent_green, 0xFF2E7D32.toInt(), 0xFFD3EED5.toInt(), 0xFF9BD59D.toInt(), 0xFF14521B.toInt()))
        add(SwatchSpec(AccentColor.PURPLE, R.string.accent_purple, 0xFF674FA3.toInt(), 0xFFE9DDFF.toInt(), 0xFFCFBCFF.toInt(), 0xFF4F378B.toInt()))
        add(SwatchSpec(AccentColor.SAFFRON, R.string.accent_saffron, 0xFFB24B00.toInt(), 0xFFFFE0C7.toInt(), 0xFFFFB784.toInt(), 0xFF763400.toInt()))
        add(SwatchSpec(AccentColor.ROSE, R.string.accent_rose, 0xFFAD1457.toInt(), 0xFFFFD9E4.toInt(), 0xFFFFAFCE.toInt(), 0xFF8E004A.toInt()))
    }

    /** v2.0 Rule 2: Compact horizontal Dual-Tone Swatch strip. */
    private fun buildAccentRow(): HorizontalScrollView {
        val row = horizontal(this)
        val active = s.accent
        swatches().forEach { sw ->
            val selected = sw.accent == active
            val col = vertical(this).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(4), dp(2), dp(4), dp(2))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (s.accent != sw.accent) {
                        s.accent = sw.accent
                        recreate()
                    }
                }
            }
            val ring = FrameLayout(this).apply {
                if (selected) {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.TRANSPARENT)
                        setStroke(dp(2), sw.primaryLight)
                    }
                }
            }
            val circle = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(sw.primaryLight)
                }
            }
            val innerDot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(sw.containerLight)
                }
            }
            circle.addView(innerDot, FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER))
            if (selected) {
                val check = ImageView(this).apply {
                    setImageResource(R.drawable.ic_check)
                    imageTintList = ColorStateList.valueOf(Color.WHITE)
                }
                circle.addView(check, FrameLayout.LayoutParams(dp(15), dp(15), Gravity.CENTER))
            }
            ring.addView(circle, FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER))
            col.addView(ring, LinearLayout.LayoutParams(dp(42), dp(42)))

            val lbl = text(this, sw.labelRes, TextRole.SMALL).apply {
                textSize = 11f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                if (selected) setTextColor(themeColor(M3R.attr.colorPrimary))
            }
            col.addView(lbl, LinearLayout.LayoutParams(dp(56), -2).apply { topMargin = dp(3) })
            row.addView(col, lp(-2, -2))
        }
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }
    }

    /** v2.0 Rule 2: Compact (~118dp) side-by-side Light & Dark/AMOLED Live Preview with tonal chips. */
    private fun buildLivePreview(): LinearLayout {
        val spec = swatches().firstOrNull { it.accent == s.accent } ?: swatches().first()
        val row = horizontal(this)

        fun miniCard(isDark: Boolean): LinearLayout {
            val bg = if (!isDark) 0xFFFBFBF9.toInt() else if (s.amoledBlack) 0xFF000000.toInt() else 0xFF171917.toInt()
            val surfaceHigh = if (!isDark) 0xFFEAECE6.toInt() else if (s.amoledBlack) 0xFF1E1E1E.toInt() else 0xFF282A27.toInt()
            val onSurface = if (!isDark) 0xFF1B1C1A.toInt() else 0xFFE3E3DE.toInt()
            val onSurfaceVar = if (!isDark) 0xFF575A54.toInt() else 0xFFB4B7AF.toInt()
            val primary = if (!isDark) spec.primaryLight else spec.primaryDark
            val onPrimary = if (!isDark) Color.WHITE else 0xFF121412.toInt()

            return vertical(this).apply {
                setPadding(dp(10), dp(8), dp(10), dp(8))
                background = GradientDrawable().apply {
                    setColor(bg)
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), if (isDark) 0xFF2E312C.toInt() else 0xFFDCE0D7.toInt())
                }
                addView(text(this@SettingsActivity, if (isDark) R.string.theme_dark else R.string.theme_light, TextRole.SMALL).apply {
                    textSize = 11f
                    setTextColor(primary)
                })
                val searchBar = horizontal(this@SettingsActivity).apply {
                    setPadding(dp(8), dp(4), dp(8), dp(4))
                    background = GradientDrawable().apply {
                        setColor(surfaceHigh)
                        cornerRadius = dp(10).toFloat()
                    }
                    addView(ImageView(this@SettingsActivity).apply {
                        setImageResource(R.drawable.ic_search)
                        imageTintList = ColorStateList.valueOf(onSurfaceVar)
                    }, LinearLayout.LayoutParams(dp(13), dp(13)).apply { marginEnd = dp(6) })
                    addView(text(this@SettingsActivity, R.string.search_hint, TextRole.SMALL).apply {
                        textSize = 10.5f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setTextColor(onSurfaceVar)
                    })
                }
                addView(searchBar, lp().margins(this@SettingsActivity, top = 5, bottom = 6))

                addView(text(this@SettingsActivity, R.string.preview_sample_cmd, TextRole.BODY).apply {
                    textSize = 12f; maxLines = 1; setTextColor(onSurface)
                })
                addView(text(this@SettingsActivity, R.string.preview_sample_sub, TextRole.SMALL).apply {
                    textSize = 10f; setTextColor(onSurfaceVar)
                }, lp().margins(this@SettingsActivity, bottom = 6))

                val btnRow = horizontal(this@SettingsActivity)
                val tonalChip = text(this@SettingsActivity, R.string.preview_chip, TextRole.SMALL).apply {
                    textSize = 10.5f; gravity = Gravity.CENTER; setTextColor(onSurface)
                    setPadding(dp(8), dp(4), dp(8), dp(4))
                    background = GradientDrawable().apply { setColor(surfaceHigh); cornerRadius = dp(10).toFloat() }
                }
                val primaryBtn = text(this@SettingsActivity, R.string.preview_action, TextRole.SMALL).apply {
                    textSize = 10.5f; gravity = Gravity.CENTER; setTextColor(onPrimary)
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    background = GradientDrawable().apply { setColor(primary); cornerRadius = dp(10).toFloat() }
                }
                btnRow.addView(tonalChip, lp(0, -2, 1f).apply { marginEnd = dp(6) })
                btnRow.addView(primaryBtn, lp(0, -2, 1f))
                addView(btnRow, lp())
            }
        }

        row.addView(miniCard(false), lp(0, -2, 1f).apply { marginEnd = dp(8) })
        row.addView(miniCard(true), lp(0, -2, 1f))
        return row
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
