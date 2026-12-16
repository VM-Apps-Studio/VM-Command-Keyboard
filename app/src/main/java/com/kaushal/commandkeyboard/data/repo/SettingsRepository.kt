package com.kaushal.commandkeyboard.data.repo

import android.content.Context
import android.content.SharedPreferences
import com.kaushal.commandkeyboard.domain.MultilineMode

enum class ThemeMode { SYSTEM, LIGHT, DARK;
    companion object { fun from(v: String?) = entries.firstOrNull { it.name == v } ?: SYSTEM }
}

enum class AccentColor { DYNAMIC, BLUE, TEAL, GREEN, PURPLE, SAFFRON, ROSE;
    companion object { fun from(v: String?) = entries.firstOrNull { it.name == v } ?: TEAL }
}

/** Device-only settings (SharedPreferences, excluded from cloud backup). */
class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var language: String
        get() = prefs.getString(KEY_LANGUAGE, LANG_HI) ?: LANG_HI
        set(v) = prefs.edit().putString(KEY_LANGUAGE, if (v == LANG_EN) LANG_EN else LANG_HI).apply()

    var theme: ThemeMode
        get() = ThemeMode.from(prefs.getString(KEY_THEME, null))
        set(v) = prefs.edit().putString(KEY_THEME, v.name).apply()

    var accent: AccentColor
        get() = AccentColor.from(prefs.getString(KEY_ACCENT, null))
        set(v) = prefs.edit().putString(KEY_ACCENT, v.name).apply()

    var amoledBlack: Boolean
        get() = prefs.getBoolean(KEY_AMOLED, false)
        set(v) = prefs.edit().putBoolean(KEY_AMOLED, v).apply()

    var haptics: Boolean
        get() = prefs.getBoolean(KEY_HAPTICS, true)
        set(v) = prefs.edit().putBoolean(KEY_HAPTICS, v).apply()

    var multilineMode: MultilineMode
        get() = MultilineMode.from(prefs.getString(KEY_MULTILINE, null))
        set(v) = prefs.edit().putString(KEY_MULTILINE, v.name).apply()

    var favoritesFirst: Boolean
        get() = prefs.getBoolean(KEY_FAV_FIRST, true)
        set(v) = prefs.edit().putBoolean(KEY_FAV_FIRST, v).apply()

    var multilineCaveatShown: Boolean
        get() = prefs.getBoolean(KEY_ML_CAVEAT, false)
        set(v) = prefs.edit().putBoolean(KEY_ML_CAVEAT, v).apply()

    var onboardingDone: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING, false)
        set(v) = prefs.edit().putBoolean(KEY_ONBOARDING, v).apply()

    var starterOffered: Boolean
        get() = prefs.getBoolean(KEY_STARTER, false)
        set(v) = prefs.edit().putBoolean(KEY_STARTER, v).apply()

    /** Keyboard timing, numbers only (never content). -1 = not measured yet. */
    var lastColdOpenMs: Long
        get() = prefs.getLong(KEY_COLD, -1)
        set(v) = prefs.edit().putLong(KEY_COLD, v).apply()
    var lastWarmOpenMs: Long
        get() = prefs.getLong(KEY_WARM, -1)
        set(v) = prefs.edit().putLong(KEY_WARM, v).apply()

    /** Settings that go into a JSON backup. */
    fun exportable(): Map<String, String> = mapOf(
        KEY_LANGUAGE to language, KEY_THEME to theme.name, KEY_ACCENT to accent.name,
        KEY_AMOLED to amoledBlack.toString(), KEY_HAPTICS to haptics.toString(),
        KEY_MULTILINE to multilineMode.name, KEY_FAV_FIRST to favoritesFirst.toString()
    )

    fun applyImported(map: Map<String, String>) {
        map[KEY_LANGUAGE]?.let { language = it }
        map[KEY_THEME]?.let { theme = ThemeMode.from(it) }
        map[KEY_ACCENT]?.let { accent = AccentColor.from(it) }
        map[KEY_AMOLED]?.let { amoledBlack = it == "true" }
        map[KEY_HAPTICS]?.let { haptics = it == "true" }
        map[KEY_MULTILINE]?.let { multilineMode = MultilineMode.from(it) }
        map[KEY_FAV_FIRST]?.let { favoritesFirst = it == "true" }
    }

    fun resetAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        const val FILE = "settings"
        const val LANG_HI = "hi"
        const val LANG_EN = "en"
        const val KEY_LANGUAGE = "language"
        const val KEY_THEME = "theme"
        const val KEY_ACCENT = "accent"
        const val KEY_AMOLED = "amoledBlack"
        const val KEY_HAPTICS = "haptics"
        const val KEY_MULTILINE = "multilineMode"
        const val KEY_FAV_FIRST = "favoritesFirst"
        private const val KEY_ML_CAVEAT = "multilineCaveatShown"
        private const val KEY_ONBOARDING = "onboardingDone"
        private const val KEY_STARTER = "starterOffered"
        private const val KEY_COLD = "kbColdMs"
        private const val KEY_WARM = "kbWarmMs"
    }
}
