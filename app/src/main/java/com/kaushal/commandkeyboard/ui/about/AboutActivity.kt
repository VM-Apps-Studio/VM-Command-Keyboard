package com.kaushal.commandkeyboard.ui.about

import android.os.Bundle
import android.widget.ScrollView
import com.kaushal.commandkeyboard.BuildConfig
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ui.common.BaseActivity
import com.kaushal.commandkeyboard.ui.common.TextRole
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.lp
import com.kaushal.commandkeyboard.ui.common.margins
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.vertical

class AboutActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val body = vertical(this).apply { setPadding(dp(16), dp(8), dp(16), dp(24)) }
        body.addView(text(this, R.string.app_name, TextRole.HEADER))
        body.addView(text(this, getString(R.string.about_version, BuildConfig.VERSION_NAME), TextRole.SMALL))
        body.addView(text(this, R.string.about_what, TextRole.BODY), lp().margins(this, top = 16))
        body.addView(text(this, R.string.about_limitations_title, TextRole.TITLE), lp().margins(this, top = 24))
        body.addView(text(this, R.string.about_limitations), lp().margins(this, top = 8))
        body.addView(text(this, R.string.about_newline_title, TextRole.TITLE), lp().margins(this, top = 24))
        body.addView(text(this, R.string.caveat_multiline), lp().margins(this, top = 8))
        body.addView(text(this, R.string.about_privacy_title, TextRole.TITLE), lp().margins(this, top = 24))
        body.addView(text(this, R.string.about_privacy), lp().margins(this, top = 8))
        setScreen(R.string.screen_about, true, ScrollView(this).apply { addView(body) })
    }
}
