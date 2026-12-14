package com.kaushal.commandkeyboard.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.provider.Settings
import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import androidx.core.content.ContextCompat
import com.kaushal.commandkeyboard.R

/**
 * Accent presets (CORE §3.8).
 * Brand Teal is first and default per CORE §0 & §3.6; remaining presets match CORE §3.8.
 * Only primary / onPrimary and their container pairs change; neutrals & status colors stay fixed.
 */
enum class AccentTheme(
    @StringRes val labelRes: Int,
    @StyleRes val overlayRes: Int,
    @ColorRes val lightPrimaryRes: Int,
    @ColorRes val lightOnPrimaryRes: Int,
    @ColorRes val darkPrimaryRes: Int,
    @ColorRes val darkOnPrimaryRes: Int
) {
    TEAL(
        R.string.accent_teal, R.style.ThemeOverlay_CK_Teal,
        R.color.ck_primary, R.color.ck_on_primary,
        R.color.ck_primary, R.color.ck_on_primary
    ),
    BLUE(
        R.string.accent_blue, R.style.ThemeOverlay_CK_Blue,
        R.color.ck_accent_blue_primary, R.color.ck_accent_blue_on_primary,
        R.color.ck_accent_blue_primary, R.color.ck_accent_blue_on_primary
    ),
    GREEN(
        R.string.accent_green, R.style.ThemeOverlay_CK_Green,
        R.color.ck_accent_green_primary, R.color.ck_accent_green_on_primary,
        R.color.ck_accent_green_primary, R.color.ck_accent_green_on_primary
    ),
    PURPLE(
        R.string.accent_purple, R.style.ThemeOverlay_CK_Purple,
        R.color.ck_accent_purple_primary, R.color.ck_accent_purple_on_primary,
        R.color.ck_accent_purple_primary, R.color.ck_accent_purple_on_primary
    ),
    SAFFRON(
        R.string.accent_saffron, R.style.ThemeOverlay_CK_Saffron,
        R.color.ck_accent_saffron_primary, R.color.ck_accent_saffron_on_primary,
        R.color.ck_accent_saffron_primary, R.color.ck_accent_saffron_on_primary
    ),
    ROSE(
        R.string.accent_rose, R.style.ThemeOverlay_CK_Rose,
        R.color.ck_accent_rose_primary, R.color.ck_accent_rose_on_primary,
        R.color.ck_accent_rose_primary, R.color.ck_accent_rose_on_primary
    );

    companion object {
        fun from(v: String?): AccentTheme = entries.firstOrNull { it.name == v } ?: TEAL
    }
}

/** Bounded in-app text-size multiplier on top of system font scale (CORE §3.9). */
enum class TextScale(val factor: Float, @StringRes val labelRes: Int) {
    SMALL(0.90f, R.string.text_size_small),
    DEFAULT(1.00f, R.string.text_size_default),
    LARGE(1.15f, R.string.text_size_large);

    companion object {
        fun from(v: String?): TextScale = entries.firstOrNull { it.name == v } ?: DEFAULT
    }
}

/** Motion durations in ms (CORE §3.5). */
object MotionTokens {
    const val FAST_MS = 100L
    const val STANDARD_MS = 200L
    const val EMPHASIS_MS = 300L

    fun isReducedMotion(context: Context): Boolean = try {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    } catch (_: Exception) {
        false
    }
}

/** Single source of truth for resolved semantic colors in Light/Dark preview & custom views. */
object ThemeTokens {
    fun isNight(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    fun nightContext(base: Context, night: Boolean): Context {
        val cfg = Configuration(base.resources.configuration)
        val mask = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mask
        return base.createConfigurationContext(cfg)
    }

    fun swatchColor(context: Context, accent: AccentTheme, night: Boolean): Int {
        val c = nightContext(context, night)
        return ContextCompat.getColor(c, if (night) accent.darkPrimaryRes else accent.lightPrimaryRes)
    }

    fun onSwatchColor(context: Context, accent: AccentTheme, night: Boolean): Int {
        val c = nightContext(context, night)
        return ContextCompat.getColor(c, if (night) accent.darkOnPrimaryRes else accent.lightOnPrimaryRes)
    }
}
