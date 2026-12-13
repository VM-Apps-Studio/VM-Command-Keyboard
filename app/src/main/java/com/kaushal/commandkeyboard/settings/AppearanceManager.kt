package com.kaushal.commandkeyboard.settings

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.kaushal.commandkeyboard.data.repo.SettingsRepository
import com.kaushal.commandkeyboard.data.repo.ThemeMode
import java.util.Locale

/** Applies language and theme. Activities use AppCompat; the keyboard service wraps its own context. */
object AppearanceManager {
    fun applyAll(settings: SettingsRepository) {
        applyLanguage(settings.language)
        applyTheme(settings.theme)
    }

    fun applyLanguage(lang: String) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang))
    }

    fun applyTheme(mode: ThemeMode) {
        AppCompatDelegate.setDefaultNightMode(
            when (mode) {
                ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
            }
        )
    }

    /** For the InputMethodService: a context with the chosen language and day/night resources. */
    fun keyboardContext(base: Context, settings: SettingsRepository): Context {
        val config = Configuration(base.resources.configuration)
        val locale = Locale.forLanguageTag(settings.language)
        config.setLocale(locale)
        val systemNight = base.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val night = when (settings.theme) {
            ThemeMode.SYSTEM -> systemNight
            ThemeMode.LIGHT -> Configuration.UI_MODE_NIGHT_NO
            ThemeMode.DARK -> Configuration.UI_MODE_NIGHT_YES
        }
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        return base.createConfigurationContext(config)
    }
}
