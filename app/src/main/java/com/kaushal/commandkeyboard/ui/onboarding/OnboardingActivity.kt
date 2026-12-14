package com.kaushal.commandkeyboard.ui.onboarding

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ckApp
import com.kaushal.commandkeyboard.ime.KeyboardStatus
import com.kaushal.commandkeyboard.ui.common.BaseActivity
import com.kaushal.commandkeyboard.ui.common.ButtonStyle
import com.kaushal.commandkeyboard.ui.common.TextRole
import com.kaushal.commandkeyboard.ui.common.button
import com.kaushal.commandkeyboard.ui.common.card
import com.kaushal.commandkeyboard.ui.common.color
import com.kaushal.commandkeyboard.ui.common.dimen
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.lp
import com.kaushal.commandkeyboard.ui.common.margins
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.vertical

/** 3-step keyboard setup. Android itself requires steps 1 and 2 and shows its own warning. */
class OnboardingActivity : BaseActivity() {
    private lateinit var status1: TextView
    private lateinit var status2: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val body = vertical(this).apply { setPadding(dimen(R.dimen.space_screen_horizontal), dp(8), dimen(R.dimen.space_screen_horizontal), dimen(R.dimen.space_6)) }
        body.addView(text(this, R.string.onb_intro))
        status1 = text(this, "", TextRole.SMALL)
        status2 = text(this, "", TextRole.SMALL)
        body.addView(step(R.string.onb_step1_title, R.string.onb_step1_body, status1, R.string.onb_step1_action) {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        body.addView(step(R.string.onb_step2_title, R.string.onb_step2_body, status2, R.string.onb_step2_action) {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        })
        val til = TextInputLayout(this, null, com.google.android.material.R.attr.textInputOutlinedStyle).apply {
            hint = getString(R.string.onb_try_hint)
            val r = resources.getDimension(R.dimen.radius_medium); setBoxCornerRadii(r, r, r, r)
        }
        til.addView(TextInputEditText(til.context).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE; minLines = 3
        })
        val c3 = vertical(this, dp(16)).apply {
            addView(text(this@OnboardingActivity, R.string.onb_step3_title, TextRole.TITLE))
            addView(text(this@OnboardingActivity, R.string.onb_step3_body), lp().margins(this@OnboardingActivity, top = 4, bottom = 8))
            addView(til, lp())
        }
        body.addView(card(this, c3), lp().margins(this, top = 12))
        body.addView(button(this, R.string.action_done) { ckApp.settings.onboardingDone = true; finish() }, lp().margins(this, top = 24))
        body.addView(button(this, R.string.action_skip_for_now, ButtonStyle.TEXT) { ckApp.settings.onboardingDone = true; finish() }, lp())
        setScreen(R.string.screen_keyboard_setup, true, ScrollView(this).apply { addView(body) })
    }

    override fun onResume() { super.onResume(); refresh() }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) refresh() }

    private fun refresh() {
        val enabled = KeyboardStatus.isEnabled(this)
        val current = KeyboardStatus.isCurrent(this)
        status1.text = getString(if (enabled) R.string.onb_status_enabled else R.string.onb_status_not_enabled)
        status1.setTextColor(color(if (enabled) R.color.ck_success else R.color.ck_on_surface_variant))
        status2.text = getString(if (current) R.string.onb_status_current else R.string.onb_status_not_current)
        status2.setTextColor(color(if (current) R.color.ck_success else R.color.ck_on_surface_variant))
    }

    private fun step(title: Int, bodyRes: Int, status: TextView, action: Int, onClick: () -> Unit): LinearLayout {
        val col = vertical(this, dp(16)).apply {
            addView(text(this@OnboardingActivity, title, TextRole.TITLE))
            addView(text(this@OnboardingActivity, bodyRes), lp().margins(this@OnboardingActivity, top = 4))
            addView(status, lp().margins(this@OnboardingActivity, top = 4))
            addView(button(this@OnboardingActivity, action) { onClick() }, lp(-2, -2).margins(this@OnboardingActivity, top = 8))
        }
        return vertical(this).apply { addView(card(this@OnboardingActivity, col), lp().margins(this@OnboardingActivity, top = 12)) }
    }
}
