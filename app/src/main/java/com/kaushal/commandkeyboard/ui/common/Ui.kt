package com.kaushal.commandkeyboard.ui.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.annotation.AttrRes
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.R as M3R
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.search.SearchRanker
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/** Small helpers so screens are built from the same tokens (no duplicated styling logic). */
fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
fun Context.spToPx(sp: Float): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics).roundToInt()
fun Context.dimen(id: Int): Int = resources.getDimensionPixelSize(id)
fun Context.color(@ColorRes id: Int): Int = ContextCompat.getColor(this, id)


fun Context.resolveSurfaceColor(@ColorRes fallbackRes: Int): Int = when (fallbackRes) {
    R.color.ck_primary -> themeColor(M3R.attr.colorPrimary)
    R.color.ck_on_primary -> themeColor(M3R.attr.colorOnPrimary)
    R.color.ck_primary_container -> themeColor(M3R.attr.colorPrimaryContainer)
    R.color.ck_on_primary_container -> themeColor(M3R.attr.colorOnPrimaryContainer)
    R.color.ck_surface_container_lowest -> themeColor(M3R.attr.colorSurfaceContainerLowest)
    R.color.ck_surface_container_low -> themeColor(M3R.attr.colorSurfaceContainerLow)
    R.color.ck_surface_container -> themeColor(M3R.attr.colorSurfaceContainer)
    R.color.ck_surface_container_high -> themeColor(M3R.attr.colorSurfaceContainerHigh)
    R.color.ck_surface_container_highest -> themeColor(M3R.attr.colorSurfaceContainerHighest)
    else -> color(fallbackRes)
}

fun Context.themeColor(@AttrRes attr: Int): Int {
    val tv = TypedValue(); theme.resolveAttribute(attr, tv, true); return tv.data
}

val MONO: Typeface = Typeface.MONOSPACE

/** Indian digit grouping (1,00,000) regardless of UI language. */
fun formatCount(n: Int): String = NumberFormat.getIntegerInstance(Locale("en", "IN")).format(n)

fun vertical(ctx: Context, padding: Int = 0): LinearLayout = LinearLayout(ctx).apply {
    orientation = LinearLayout.VERTICAL
    if (padding > 0) setPadding(padding, padding, padding, padding)
}

fun horizontal(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}

fun lp(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT, weight: Float = 0f) =
    LinearLayout.LayoutParams(w, h, weight)

fun LinearLayout.LayoutParams.margins(ctx: Context, top: Int = 0, bottom: Int = 0, start: Int = 0, end: Int = 0) = apply {
    setMargins(ctx.dp(start), ctx.dp(top), ctx.dp(end), ctx.dp(bottom))
}

enum class TextRole { TITLE, BODY, SMALL, HEADER, MONO }

/** v2.0 Rule 8: Bounded AutoFitText (86%–100% scale floor) + includeFontPadding=false for bilingual parity. */
fun applyBoundedAutoFit(tv: TextView, baseSp: Float) {
    tv.includeFontPadding = false
    tv.maxLines = 1
    tv.ellipsize = TextUtils.TruncateAt.END
    val maxSp = baseSp.roundToInt().coerceAtLeast(10)
    val minSp = (baseSp * 0.86f).roundToInt().coerceAtLeast(9).coerceAtMost(maxSp)
    TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
        tv, minSp, maxSp, 1, TypedValue.COMPLEX_UNIT_SP
    )
}

fun text(ctx: Context, value: CharSequence = "", role: TextRole = TextRole.BODY): TextView = TextView(ctx).apply {
    text = value
    includeFontPadding = false
    setTextColor(ctx.color(if (role == TextRole.SMALL) R.color.ck_on_surface_variant else R.color.ck_on_surface))
    when (role) {
        TextRole.TITLE -> {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ctx.resources.getDimension(R.dimen.text_title))
            setTypeface(typeface, Typeface.BOLD)
            TextViewCompat.setLineHeight(this, ctx.spToPx(22f))
        }
        TextRole.HEADER -> {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(typeface, Typeface.BOLD)
            TextViewCompat.setLineHeight(this, ctx.spToPx(26f))
        }
        TextRole.SMALL -> {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ctx.resources.getDimension(R.dimen.text_small))
            TextViewCompat.setLineHeight(this, ctx.spToPx(18f))
        }
        TextRole.MONO -> {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ctx.resources.getDimension(R.dimen.text_small))
            typeface = MONO
            TextViewCompat.setLineHeight(this, ctx.spToPx(18f))
        }
        TextRole.BODY -> {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ctx.resources.getDimension(R.dimen.text_body))
            TextViewCompat.setLineHeight(this, ctx.spToPx(20f))
        }
    }
}

fun text(ctx: Context, @StringRes res: Int, role: TextRole = TextRole.BODY) = text(ctx, ctx.getString(res), role)

fun button(ctx: Context, @StringRes label: Int, style: ButtonStyle = ButtonStyle.FILLED, onClick: (View) -> Unit): MaterialButton {
    val attr = when (style) {
        ButtonStyle.FILLED -> 0
        ButtonStyle.OUTLINED -> com.google.android.material.R.attr.materialButtonOutlinedStyle
        ButtonStyle.TEXT -> com.google.android.material.R.attr.borderlessButtonStyle
    }
    return (if (attr == 0) MaterialButton(ctx) else MaterialButton(ctx, null, attr)).apply {
        text = ctx.getString(label)
        minHeight = ctx.dimen(R.dimen.touch_min)
        isAllCaps = false
        includeFontPadding = false
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setOnClickListener(onClick)
    }
}

enum class ButtonStyle { FILLED, OUTLINED, TEXT }

/** Legacy bordered card kept for drag/merge compatibility; prefer [softCard] for v2.0 surfaces. */
fun card(ctx: Context, content: View): MaterialCardView = MaterialCardView(ctx).apply {
    radius = ctx.resources.getDimension(R.dimen.radius_card)
    cardElevation = 0f
    strokeWidth = ctx.dp(1)
    strokeColor = ctx.color(R.color.ck_outline)
    setCardBackgroundColor(ctx.color(R.color.ck_surface))
    addView(content)
}

/** v2.0 Rule 1: Surface contrast over borders (zero stroke, tonal container). */
fun softCard(
    ctx: Context,
    content: View,
    @ColorRes bgColorRes: Int = R.color.ck_surface_container_low,
    radiusDp: Int = 14
): MaterialCardView = MaterialCardView(ctx).apply {
    radius = ctx.dp(radiusDp).toFloat()
    cardElevation = 0f
    strokeWidth = 0
    setCardBackgroundColor(ctx.resolveSurfaceColor(bgColorRes))
    addView(content)
}

/** v2.0 Rule 6: Soft tonal borderless Chip styling (no outline stroke). */
fun styleTonalChip(chip: Chip, ctx: Context) {
    chip.chipStrokeWidth = 0f
    chip.includeFontPadding = false
    chip.chipBackgroundColor = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(ctx.themeColor(M3R.attr.colorPrimaryContainer), ctx.themeColor(M3R.attr.colorSurfaceContainerHigh))
    )
    chip.setTextColor(
        ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(ctx.themeColor(M3R.attr.colorOnPrimaryContainer), ctx.color(R.color.ck_on_surface))
        )
    )
}

/** v2.0 Rule 3: Soft-filled borderless input / search bar with inline icon & clear button. */
@android.annotation.SuppressLint("ClickableViewAccessibility")
fun softInput(
    ctx: Context,
    @StringRes hintRes: Int = 0,
    hintText: CharSequence? = null,
    multiLine: Boolean = false,
    mono: Boolean = false,
    clearable: Boolean = false,
    @DrawableRes startIconRes: Int = 0,
    compact: Boolean = false
): Pair<TextInputLayout, TextInputEditText> {
    val til = TextInputLayout(ctx).apply {
        boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_FILLED
        boxBackgroundColor = ctx.themeColor(M3R.attr.colorSurfaceContainerHigh)
        boxStrokeWidth = 0
        boxStrokeWidthFocused = 0
        val r = ctx.dp(14).toFloat()
        setBoxCornerRadii(r, r, r, r)
        if (hintRes != 0) hint = ctx.getString(hintRes) else if (hintText != null) hint = hintText
        if (startIconRes != 0) setStartIconDrawable(startIconRes)
        if (clearable) {
            endIconMode = TextInputLayout.END_ICON_CLEAR_TEXT
            setEndIconContentDescription(R.string.action_clear_search)
        }
    }
    val et = (if (mono) LayoutInflater.from(til.context).inflate(R.layout.field_code, null) as TextInputEditText
    else TextInputEditText(til.context)).apply {
        id = View.generateViewId()
        includeFontPadding = false
        backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        if (compact) {
            maxLines = 1
            isSingleLine = true
            textSize = 15f
            minHeight = ctx.dp(44)
            minimumHeight = ctx.dp(44)
            setPadding(paddingLeft, ctx.dp(10), paddingRight, ctx.dp(10))
        } else if (multiLine) {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            isSingleLine = false
            minLines = if (mono) 6 else 2
            maxLines = if (mono) 10 else 4
            gravity = Gravity.TOP or Gravity.START
            setOnTouchListener { v, event ->
                val tv = v as? TextView
                if (tv != null && (tv.canScrollVertically(1) || tv.canScrollVertically(-1))) {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    val action = event.action and MotionEvent.ACTION_MASK
                    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                false
            }
        } else {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            isSingleLine = true
        }
        if (mono) {
            typeface = MONO
            textSize = 13.5f
        }
    }
    til.addView(et)
    return til to et
}

/** v2.0 Rule 3: Auto-focus input and select base name (excluding file extension if present). */
fun focusAndSelectBaseName(et: EditText) {
    et.requestFocus()
    val txt = et.text?.toString().orEmpty()
    if (txt.isNotEmpty()) {
        val dot = txt.lastIndexOf('.')
        val end = if (dot > 0) dot else txt.length
        et.setSelection(0, end)
    }
    et.post {
        val imm = et.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT)
    }
}

/** v2.0 Rule 6 & 8: Soft borderless Pill Segmented Control with bounded auto-fit (86%-100%). */
fun segmentedControl(
    ctx: Context,
    options: List<Pair<Int, Boolean>>,
    heightDp: Int = 36,
    onPick: (Int) -> Unit
): LinearLayout {
    val track = LinearLayout(ctx).apply {
        tag = "ck_segmented_control"
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val pad = ctx.dp(3)
        setPadding(pad, pad, pad, pad)
        background = GradientDrawable().apply {
            setColor(ctx.themeColor(M3R.attr.colorSurfaceContainerHigh))
            cornerRadius = ctx.dp(heightDp / 2 + 4).toFloat()
        }
    }
    var selected = options.indexOfFirst { it.second }.coerceAtLeast(0)
    val pills = mutableListOf<TextView>()

    fun renderSelection() {
        pills.forEachIndexed { idx, tv ->
            val active = idx == selected
            tv.setTextColor(ctx.color(if (active) R.color.ck_on_primary_container else R.color.ck_on_surface_variant))
            tv.setTypeface(Typeface.DEFAULT, if (active) Typeface.BOLD else Typeface.NORMAL)
            tv.background = GradientDrawable().apply {
                setColor(if (active) ctx.themeColor(M3R.attr.colorPrimaryContainer) else Color.TRANSPARENT)
                cornerRadius = ctx.dp(heightDp / 2).toFloat()
            }
        }
    }

    options.forEachIndexed { idx, (labelRes, _) ->
        val tv = TextView(ctx).apply {
            setText(labelRes)
            textSize = 13f
            gravity = Gravity.CENTER
            applyBoundedAutoFit(this, 13f)
            setPadding(ctx.dp(6), 0, ctx.dp(6), 0)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                if (selected != idx) {
                    selected = idx
                    renderSelection()
                }
                onPick(idx)
            }
        }
        pills.add(tv)
        track.addView(tv, LinearLayout.LayoutParams(0, ctx.dp(heightDp), 1f))
    }
    renderSelection()
    return track
}

data class TonalMenuItem(
    val id: Int,
    val label: CharSequence,
    @DrawableRes val iconRes: Int = 0,
    val destructive: Boolean = false
)

/** v2.0 Rule 6: 20dp rounded TonalDropdownMenu with tinted icon badges replacing raw PopupMenu. */
fun showTonalMenu(
    ctx: Context,
    anchor: View,
    items: List<TonalMenuItem>,
    onPick: (Int) -> Unit
) {
    val container = vertical(ctx).apply {
        setPadding(ctx.dp(6), ctx.dp(6), ctx.dp(6), ctx.dp(6))
        background = GradientDrawable().apply {
            setColor(ctx.themeColor(M3R.attr.colorSurfaceContainerHigh))
            cornerRadius = ctx.dp(20).toFloat()
        }
        elevation = ctx.dp(6).toFloat()
    }
    val popup = PopupWindow(container, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
        elevation = ctx.dp(8).toFloat()
        isOutsideTouchable = true
    }
    val ripple = TypedValue().also { ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true) }.resourceId

    items.forEach { item ->
        val row = horizontal(ctx).apply {
            minimumWidth = ctx.dp(188)
            minimumHeight = ctx.dp(42)
            setPadding(ctx.dp(10), ctx.dp(6), ctx.dp(14), ctx.dp(6))
            setBackgroundResource(ripple)
            isClickable = true
            isFocusable = true
        }
        if (item.iconRes != 0) {
            val badge = FrameLayout(ctx).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ctx.color(if (item.destructive) R.color.ck_error else R.color.ck_primary_container))
                    alpha = if (item.destructive) 36 else 255
                }
            }
            val iv = ImageView(ctx).apply {
                setImageResource(item.iconRes)
                imageTintList = ColorStateList.valueOf(
                    ctx.color(if (item.destructive) R.color.ck_error else R.color.ck_on_primary_container)
                )
            }
            badge.addView(iv, FrameLayout.LayoutParams(ctx.dp(16), ctx.dp(16), Gravity.CENTER))
            row.addView(badge, LinearLayout.LayoutParams(ctx.dp(28), ctx.dp(28)).apply { marginEnd = ctx.dp(10) })
        }
        val tv = text(ctx, item.label, TextRole.BODY).apply {
            textSize = 14f
            setTextColor(ctx.color(if (item.destructive) R.color.ck_error else R.color.ck_on_surface))
        }
        row.addView(tv, lp(-2, -2))
        row.setOnClickListener {
            popup.dismiss()
            onPick(item.id)
        }
        container.addView(row, lp())
    }
    popup.showAsDropDown(anchor, 0, ctx.dp(4))
}

/** v2.0 Rule 6: Tonal selection card with check circle replacing raw CheckBox. */
fun tonalCheckRow(
    ctx: Context,
    @StringRes labelRes: Int,
    initialChecked: Boolean,
    onChanged: (Boolean) -> Unit
): LinearLayout = tonalCheckRow(ctx, ctx.getString(labelRes), initialChecked, onChanged)

fun tonalCheckRow(
    ctx: Context,
    labelText: CharSequence,
    initialChecked: Boolean,
    onChanged: (Boolean) -> Unit
): LinearLayout {
    var checked = initialChecked
    val row = horizontal(ctx).apply {
        minimumHeight = ctx.dp(46)
        setPadding(ctx.dp(12), ctx.dp(8), ctx.dp(12), ctx.dp(8))
        isClickable = true
        isFocusable = true
    }
    val circle = FrameLayout(ctx)
    val icon = ImageView(ctx).apply {
        setImageResource(R.drawable.ic_check)
        imageTintList = ColorStateList.valueOf(ctx.themeColor(M3R.attr.colorOnPrimary))
    }
    circle.addView(icon, FrameLayout.LayoutParams(ctx.dp(14), ctx.dp(14), Gravity.CENTER))
    val label = text(ctx, labelText, TextRole.BODY).apply { textSize = 14f }

    fun render() {
        row.background = GradientDrawable().apply {
            setColor(ctx.color(if (checked) R.color.ck_primary_container else R.color.ck_surface_container_high))
            cornerRadius = ctx.dp(12).toFloat()
        }
        circle.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (checked) {
                setColor(ctx.themeColor(M3R.attr.colorPrimary))
            } else {
                setColor(Color.TRANSPARENT)
                setStroke(ctx.dp(2), ctx.color(R.color.ck_outline))
            }
        }
        icon.visibility = if (checked) View.VISIBLE else View.INVISIBLE
        label.setTextColor(ctx.color(if (checked) R.color.ck_on_primary_container else R.color.ck_on_surface))
    }

    row.addView(circle, LinearLayout.LayoutParams(ctx.dp(22), ctx.dp(22)).apply { marginEnd = ctx.dp(10) })
    row.addView(label, lp(0, -2, 1f))
    render()
    row.setOnClickListener {
        checked = !checked
        render()
        onChanged(checked)
    }
    return row
}


/** v2.0 Rule 6: Sleek borderless 44dp x 24dp tonal switch replacing bulky MaterialSwitch. */
class TonalSwitchRow(
    ctx: Context,
    @StringRes labelRes: Int,
    initialChecked: Boolean = false
) : LinearLayout(ctx) {
    private val labelView: TextView
    private val track: FrameLayout
    private val thumb: View
    private var listener: ((TonalSwitchRow, Boolean) -> Unit)? = null

    var isChecked: Boolean = initialChecked
        set(value) {
            if (field == value) return
            field = value
            render(animate = true)
            listener?.invoke(this, value)
        }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = ctx.dp(46)
        isClickable = true
        isFocusable = true
        val ripple = TypedValue().also { ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true) }.resourceId
        setBackgroundResource(ripple)

        labelView = text(ctx, labelRes, TextRole.BODY).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        addView(labelView, lp(0, -2, 1f).apply { marginEnd = ctx.dp(12) })

        track = FrameLayout(ctx).apply {
            setPadding(ctx.dp(3), ctx.dp(3), ctx.dp(3), ctx.dp(3))
        }
        thumb = View(ctx)
        track.addView(thumb, FrameLayout.LayoutParams(ctx.dp(18), ctx.dp(18), Gravity.CENTER_VERTICAL or Gravity.START))
        addView(track, LinearLayout.LayoutParams(ctx.dp(44), ctx.dp(24)))

        render(animate = false)
        setOnClickListener { isChecked = !isChecked }
    }

    fun setOnCheckedChangeListener(l: ((TonalSwitchRow, Boolean) -> Unit)?) {
        listener = l
    }

    private fun render(animate: Boolean) {
        val ctx = context
        track.background = GradientDrawable().apply {
            setColor(ctx.color(if (isChecked) R.color.ck_primary else R.color.ck_surface_container_highest))
            cornerRadius = ctx.dp(12).toFloat()
        }
        thumb.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ctx.color(if (isChecked) R.color.ck_on_primary else R.color.ck_on_surface_variant))
        }
        val targetX = if (isChecked) ctx.dp(20).toFloat() else 0f
        if (animate) {
            thumb.animate().translationX(targetX).setDuration(140).start()
        } else {
            thumb.translationX = targetX
        }
    }
}

/** v2.0 Rule 2: Grouped Settings container under section headers. */
fun settingsGroup(ctx: Context, build: LinearLayout.() -> Unit): MaterialCardView {
    val inner = vertical(ctx).apply {
        setPadding(ctx.dp(14), ctx.dp(10), ctx.dp(14), ctx.dp(10))
        build()
    }
    return softCard(ctx, inner, R.color.ck_surface_container_low, radiusDp = 16)
}

fun highlight(ctx: Context, value: String, query: String): CharSequence {
    val ranges = SearchRanker.matchRanges(value, query)
    if (ranges.isEmpty()) return value
    val s = SpannableString(value)
    ranges.forEach { r ->
        s.setSpan(BackgroundColorSpan(ctx.color(R.color.ck_highlight)), r.first, r.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        s.setSpan(ForegroundColorSpan(ctx.color(R.color.ck_on_highlight)), r.first, r.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    return s
}

const val MASK = "••••••••"

/** The ONLY place the app writes to the clipboard. Called only from an explicit user tap. */
fun copyToClipboard(ctx: Context, label: String, value: String, sensitive: Boolean) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, value)
    if (sensitive && android.os.Build.VERSION.SDK_INT >= 24) {
        clip.description.extras = android.os.PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
    }
    cm.setPrimaryClip(clip)
}
