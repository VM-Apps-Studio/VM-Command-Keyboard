package com.kaushal.commandkeyboard.ui.common

import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.appbar.MaterialToolbar
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ckApp
import com.kaushal.commandkeyboard.settings.AppearanceManager

/** Shared screen frame: toolbar + content, edge-to-edge insets handled once. */
abstract class BaseActivity : AppCompatActivity() {
    lateinit var toolbar: MaterialToolbar
    lateinit var contentFrame: FrameLayout

    protected fun setScreen(@StringRes title: Int, showBack: Boolean, content: View) {
        val bg = themeColor(android.R.attr.colorBackground)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        toolbar = MaterialToolbar(this).apply {
            setTitle(title)
            setBackgroundColor(bg)
            // Compact header: 52dp instead of 64dp, title on the left, actions on the right.
            minimumHeight = dp(52)
            setTitleTextAppearance(this@BaseActivity, R.style.TextAppearance_CK_TitleLarge)
            if (showBack) {
                setNavigationIcon(R.drawable.ic_arrow_back)
                navigationContentDescription = getString(R.string.action_back)
                setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
            }
        }
        contentFrame = FrameLayout(this)
        contentFrame.addView(content, FrameLayout.LayoutParams(-1, -1))
        root.addView(toolbar, lp(h = dp(52)))
        root.addView(contentFrame, lp(h = 0, weight = 1f))
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(root)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppearanceManager.applyActivityTheme(this, ckApp.settings)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
    }

    /**
     * Screens declare android:configChanges="locale|layoutDirection", so changing the language does NOT
     * restart them (no flash). They get this call instead and refresh their texts.
     */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        onLocaleChanged()
    }

    /** Default: rebuild the screen once. Screens that can refresh in place (Settings) override this. */
    protected open fun onLocaleChanged() { recreate() }
}
