package com.kaushal.commandkeyboard.ui.common

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.appbar.MaterialToolbar
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ckApp
import com.kaushal.commandkeyboard.settings.AppearanceManager
import com.kaushal.commandkeyboard.ui.theme.AccentTheme
import com.kaushal.commandkeyboard.ui.theme.TextScale
import com.kaushal.commandkeyboard.ui.theme.ThemeTokens

/** Shared screen frame: applies saved accent/textScale before paint, handles insets, system bars, and tablet max width. */
abstract class BaseActivity : AppCompatActivity() {
    lateinit var toolbar: MaterialToolbar
    lateinit var contentFrame: FrameLayout
    private var appliedAccent: AccentTheme? = null
    private var appliedScale: TextScale? = null

    protected open val constrainContentWidth: Boolean get() = true

    protected fun setScreen(@StringRes title: Int, showBack: Boolean, content: View) {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        toolbar = MaterialToolbar(this).apply {
            setTitle(title)
            minimumHeight = dimen(R.dimen.toolbar_height)
            setTitleTextAppearance(this@BaseActivity, com.google.android.material.R.style.TextAppearance_Material3_TitleLarge)
            if (showBack) {
                setNavigationIcon(R.drawable.ic_arrow_back)
                navigationContentDescription = getString(R.string.action_back)
                setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
            }
        }
        contentFrame = FrameLayout(this)
        val inner = if (constrainContentWidth) {
            val maxW = dimen(R.dimen.max_content_width)
            val screenW = resources.displayMetrics.widthPixels
            val lp = if (screenW > maxW) FrameLayout.LayoutParams(maxW, -1, Gravity.CENTER_HORIZONTAL)
            else FrameLayout.LayoutParams(-1, -1)
            FrameLayout(this).apply { addView(content, lp) }
        } else content
        contentFrame.addView(inner, FrameLayout.LayoutParams(-1, -1))
        root.addView(toolbar, lp(h = dimen(R.dimen.toolbar_height)))
        root.addView(contentFrame, lp(h = 0, weight = 1f))
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(root)
        syncSystemBars()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val s = ckApp.settings
        appliedAccent = s.accent
        appliedScale = s.textScale
        AppearanceManager.applyAccent(this, s.accent)
        super.onCreate(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        val s = ckApp.settings
        if ((appliedAccent != null && appliedAccent != s.accent) ||
            (appliedScale != null && appliedScale != s.textScale)) {
            recreate()
        } else {
            syncSystemBars()
        }
    }

    private fun syncSystemBars() {
        val lightBars = !ThemeTokens.isNight(this)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
    }

    /**
     * Screens declare android:configChanges="locale|layoutDirection", so changing the language does NOT
     * restart them (no flash). They get this call instead and refresh their texts.
     */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        syncSystemBars()
        onLocaleChanged()
    }

    /** Default: rebuild the screen once. Screens that can refresh in place (Settings) override this. */
    protected open fun onLocaleChanged() { recreate() }
}
