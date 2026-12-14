package com.kaushal.commandkeyboard.ui.about

import android.os.Bundle
import android.widget.ScrollView
import com.kaushal.commandkeyboard.BuildConfig
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ui.common.BaseActivity
import com.kaushal.commandkeyboard.ui.common.TextRole
import com.kaushal.commandkeyboard.ui.common.card
import com.kaushal.commandkeyboard.ui.common.dimen
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.lp
import com.kaushal.commandkeyboard.ui.common.margins
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.vertical

class AboutActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val padH = dimen(R.dimen.space_screen_horizontal)
        val cardPad = dimen(R.dimen.space_card_padding)
        val body = vertical(this).apply { setPadding(padH, dp(8), padH, dimen(R.dimen.space_6)) }

        body.addView(text(this, R.string.app_name, TextRole.HEADER))
        body.addView(text(this, getString(R.string.about_version, BuildConfig.VERSION_NAME), TextRole.SMALL), lp().margins(this, top = 2))
        body.addView(text(this, R.string.about_what, TextRole.BODY), lp().margins(this, top = 12))

        fun sectionCard(titleRes: Int, bodyRes: Int) {
            val col = vertical(this, cardPad).apply {
                addView(text(this@AboutActivity, titleRes, TextRole.TITLE))
                addView(text(this@AboutActivity, bodyRes, TextRole.BODY), lp().margins(this@AboutActivity, top = 8))
            }
            body.addView(card(this, col), lp().margins(this, top = 16))
        }

        sectionCard(R.string.about_limitations_title, R.string.about_limitations)
        sectionCard(R.string.about_newline_title, R.string.caveat_multiline)
        sectionCard(R.string.about_privacy_title, R.string.about_privacy)

        setScreen(R.string.screen_about, true, ScrollView(this).apply { addView(body) })
    }
}
