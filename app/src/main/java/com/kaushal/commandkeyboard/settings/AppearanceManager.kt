package com.kaushal.commandkeyboard.settings

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.google.android.material.color.DynamicColors
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.data.repo.AccentColor
import com.kaushal.commandkeyboard.data.repo.SettingsRepository
import com.kaushal.commandkeyboard.data.repo.ThemeMode
import java.util.Locale

/** Applies language, theme, 6+1 Dynamic accent, and AMOLED Pure Black. */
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

    fun overlayRes(accent: AccentColor): Int = when (accent) {
        AccentColor.BLUE -> R.style.ThemeOverlay_CK_Blue
        AccentColor.TEAL, AccentColor.DYNAMIC -> R.style.ThemeOverlay_CK_Teal
        AccentColor.GREEN -> R.style.ThemeOverlay_CK_Green
        AccentColor.PURPLE -> R.style.ThemeOverlay_CK_Purple
        AccentColor.SAFFRON -> R.style.ThemeOverlay_CK_Saffron
        AccentColor.ROSE -> R.style.ThemeOverlay_CK_Rose
    }

    fun isNightActive(ctx: Context, mode: ThemeMode): Boolean = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    /** Call inside Activity.onCreate BEFORE super.onCreate() so all views resolve the active accent & AMOLED tokens. */
    fun applyActivityTheme(activity: Activity, settings: SettingsRepository) {
        if (settings.accent == AccentColor.DYNAMIC && Build.VERSION.SDK_INT >= 31) {
            DynamicColors.applyToActivityIfAvailable(activity)
        } else {
            activity.theme.applyStyle(overlayRes(settings.accent), true)
        }
        if (settings.amoledBlack && isNightActive(activity, settings.theme)) {
            activity.theme.applyStyle(R.style.ThemeOverlay_CK_Amoled, true)
        }
    }

    /** For the InputMethodService: a context with the chosen language, day/night, accent, and AMOLED resources. */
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
        var ctx = base.createConfigurationContext(config)
        if (settings.accent == AccentColor.DYNAMIC && Build.VERSION.SDK_INT >= 31) {
            ctx = DynamicColors.wrapContextIfAvailable(ctx)
        } else {
            ctx.theme.applyStyle(overlayRes(settings.accent), true)
        }
        if (settings.amoledBlack && night == Configuration.UI_MODE_NIGHT_YES) {
            ctx.theme.applyStyle(R.style.ThemeOverlay_CK_Amoled, true)
        }
        return ctx
    }
}
