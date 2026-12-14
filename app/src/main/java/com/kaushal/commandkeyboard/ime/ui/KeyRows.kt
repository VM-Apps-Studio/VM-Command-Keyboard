package com.kaushal.commandkeyboard.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ime.Key
import com.kaushal.commandkeyboard.ui.common.color
import com.kaushal.commandkeyboard.ui.common.dimen
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.onPrimaryColor
import com.kaushal.commandkeyboard.ui.common.primaryColor
import com.kaushal.commandkeyboard.ui.common.primaryContainerColor

/**
 * The keyboard's own compact English QWERTY. It only produces [Key] events for the internal buffers;
 * it has no access to the external app.
 */
class KeyRows(
    private val ctx: Context,
    private val onKey: (Key) -> Unit,
    private val onSwitchKeyboard: () -> Unit,
    private val onSwitchLongPress: () -> Unit,
    private val haptic: (View) -> Unit
) {
    val root = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(ctx.dp(3), ctx.dp(2), ctx.dp(3), ctx.dp(4)) }
    private val letters = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private val symbols = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private val letterKeys = mutableListOf<Pair<TextView, Char>>()
    private lateinit var shiftKey: View
    private val handler = Handler(Looper.getMainLooper())

    init {
        letters.addView(charRow("1234567890"))
        letters.addView(charRow("qwertyuiop", track = true))
        letters.addView(charRow("asdfghjkl", track = true, sidePad = 0.5f))
        letters.addView(row().apply {
            shiftKey = iconKey(R.drawable.ic_shift, R.string.kb_key_shift, 1.5f) { onKey(Key.Shift) }
            addView(shiftKey)
            "zxcvbnm".forEach { c -> addView(charKey(c, track = true)) }
            addView(backspaceKey(1.5f))
        })
        letters.addView(bottomRow(R.string.kb_key_symbols, ',', '.'))

        symbols.addView(charRow("1234567890"))
        symbols.addView(charRow("/\\-_.:;\"',"))
        symbols.addView(charRow("(){}[]<>|!"))
        symbols.addView(row().apply { "&\$~#@*=+?".forEach { addView(charKey(it)) }; addView(backspaceKey(1f)) })
        symbols.addView(bottomRow(R.string.kb_key_letters, '%', '^'))
        symbols.visibility = View.GONE
        root.addView(letters); root.addView(symbols)
    }

    fun update(shift: Boolean, symbolsMode: Boolean) {
        letters.visibility = if (symbolsMode) View.GONE else View.VISIBLE
        symbols.visibility = if (symbolsMode) View.VISIBLE else View.GONE
        letterKeys.forEach { (tv, c) -> tv.text = (if (shift) c.uppercaseChar() else c).toString() }
        shiftKey.isActivated = shift
        shiftKey.background = if (shift) keyBgColor(ctx.primaryContainerColor()) else keyBg(R.color.kb_key_special)
    }

    private fun row() = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }

    private fun charRow(chars: String, track: Boolean = false, sidePad: Float = 0f) = row().apply {
        if (sidePad > 0) addView(View(ctx), LinearLayout.LayoutParams(0, 1, sidePad))
        chars.forEach { addView(charKey(it, track)) }
        if (sidePad > 0) addView(View(ctx), LinearLayout.LayoutParams(0, 1, sidePad))
    }

    private fun bottomRow(modeLabel: Int, left: Char, right: Char) = row().apply {
        addView(labelKey(modeLabel, 1.5f) { onKey(Key.Symbols) })
        val sw = iconKey(R.drawable.ic_keyboard, R.string.kb_key_switch, 1.2f) { onSwitchKeyboard() }
        sw.setOnLongClickListener { onSwitchLongPress(); true }
        addView(sw)
        addView(charKey(left))
        addView(labelKey(R.string.kb_key_space, 4f) { onKey(Key.Space) })
        addView(charKey(right))
        addView(labelKey(R.string.kb_key_done, 1.8f, accent = true) { onKey(Key.Done) })
    }

    private fun keyBg(colorRes: Int) = keyBgColor(ctx.color(colorRes))

    private fun keyBgColor(colorValue: Int) = GradientDrawable().apply {
        cornerRadius = ctx.resources.getDimension(R.dimen.radius_key); setColor(colorValue)
    }

    private fun params(weight: Float) = LinearLayout.LayoutParams(0, ctx.dimen(R.dimen.kb_key_height), weight).apply {
        setMargins(ctx.dp(2), ctx.dp(3), ctx.dp(2), ctx.dp(3))
    }

    private fun charKey(c: Char, track: Boolean = false): TextView = TextView(ctx).apply {
        text = c.toString(); gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_PX, ctx.resources.getDimension(R.dimen.text_key))
        setTextColor(ctx.color(R.color.kb_key_text))
        background = keyBg(R.color.kb_key)
        layoutParams = params(1f)
        contentDescription = c.toString()
        setOnClickListener { haptic(it); onKey(Key.Char(c)) }
        if (track) letterKeys += this to c
    }

    private fun labelKey(label: Int, weight: Float, accent: Boolean = false, onClick: () -> Unit) = TextView(ctx).apply {
        setText(label); gravity = Gravity.CENTER; maxLines = 1
        setTextSize(TypedValue.COMPLEX_UNIT_PX, ctx.resources.getDimension(R.dimen.text_key_label))
        setTextColor(if (accent) ctx.onPrimaryColor() else ctx.color(R.color.kb_key_text))
        background = if (accent) keyBgColor(ctx.primaryColor()) else keyBg(R.color.kb_key_special)
        layoutParams = params(weight)
        setOnClickListener { haptic(it); onClick() }
    }

    private fun iconKey(icon: Int, desc: Int, weight: Float, onClick: () -> Unit): View = FrameLayout(ctx).apply {
        background = keyBg(R.color.kb_key_special)
        layoutParams = params(weight)
        contentDescription = ctx.getString(desc)
        addView(ImageView(ctx).apply { setImageResource(icon) }, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        setOnClickListener { haptic(it); onClick() }
    }

    /** Backspace repeats while held. */
    @SuppressLint("ClickableViewAccessibility")
    private fun backspaceKey(weight: Float): View {
        val v = iconKey(R.drawable.ic_backspace, R.string.kb_key_backspace, weight) { onKey(Key.Backspace) }
        val repeat = object : Runnable {
            override fun run() { onKey(Key.Backspace); handler.postDelayed(this, 60) }
        }
        v.setOnLongClickListener { handler.post(repeat); true }
        v.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL) handler.removeCallbacks(repeat)
            false
        }
        return v
    }

    fun release() { handler.removeCallbacksAndMessages(null) }
}
