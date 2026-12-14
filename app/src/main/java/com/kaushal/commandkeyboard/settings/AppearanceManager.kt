package com.kaushal.commandkeyboard.settings

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.kaushal.commandkeyboard.data.repo.SettingsRepository
import com.kaushal.commandkeyboard.data.repo.ThemeMode
import com.kaushal.commandkeyboard.ui.theme.AccentTheme
import java.util.Locale

/** Applies language, theme mode, and accent. Activities use AppCompat; the keyboard service wraps its own context. */
object AppearanceManager {
    fun applyAll(settings: SettingsRepository) {
        applyLanguage(settings.language)
        applyTheme(settings.theme)
    }

    fun applyLanguage(lang: String) {
        // Setting the same language again makes Android recreate screens (a flicker), so only act on a real change.
        val current = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        if (current.equals(lang, ignoreCase = true) || current.startsWith("$lang-", ignoreCase = true)) return
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang))
    }

    fun applyTheme(mode: ThemeMode) {
        val wanted = when (mode) {
            ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
        }
        if (AppCompatDelegate.getDefaultNightMode() != wanted) AppCompatDelegate.setDefaultNightMode(wanted)
    }

    fun applyAccent(context: Context, accent: AccentTheme) {
        context.theme.applyStyle(accent.overlayRes, true)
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
