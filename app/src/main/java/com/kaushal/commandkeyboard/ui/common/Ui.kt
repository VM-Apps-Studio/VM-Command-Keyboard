package com.kaushal.commandkeyboard.ui.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.annotation.AttrRes
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ckApp
import com.kaushal.commandkeyboard.search.SearchRanker
import com.kaushal.commandkeyboard.ui.theme.TextScale
import java.text.NumberFormat
import java.util.Locale

/** Small helpers so screens are built from the same tokens (no duplicated styling logic). */
fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dimen(id: Int): Int = resources.getDimensionPixelSize(id)
fun Context.color(@ColorRes id: Int): Int = ContextCompat.getColor(this, id)

fun Context.themeColor(@AttrRes attr: Int): Int {
    val tv = TypedValue()
    theme.resolveAttribute(attr, tv, true)
    return if (tv.resourceId != 0) ContextCompat.getColor(this, tv.resourceId) else tv.data
}

fun Context.primaryColor(): Int = themeColor(androidx.appcompat.R.attr.colorPrimary)
fun Context.onPrimaryColor(): Int = themeColor(com.google.android.material.R.attr.colorOnPrimary)
fun Context.primaryContainerColor(): Int = themeColor(com.google.android.material.R.attr.colorPrimaryContainer)
fun Context.onPrimaryContainerColor(): Int = themeColor(com.google.android.material.R.attr.colorOnPrimaryContainer)

fun Context.textScaleFactor(): Float = try {
    ckApp.settings.textScale.factor
} catch (_: Exception) {
    TextScale.DEFAULT.factor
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

fun text(ctx: Context, value: CharSequence = "", role: TextRole = TextRole.BODY): TextView = TextView(ctx).apply {
    text = value
    val scale = ctx.textScaleFactor()
    setTextColor(ctx.color(if (role == TextRole.SMALL) R.color.ck_on_surface_variant else R.color.ck_on_surface))
    // Devanagari-safe line spacing (CORE §3.4: 1.6-1.7 effective height for body text, no clipped matras)
    if (role == TextRole.BODY || role == TextRole.SMALL) {
        setLineSpacing(0f, 1.25f)
    }
    when (role) {
        TextRole.TITLE -> {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ctx.resources.getDimension(R.dimen.text_title_small) * scale)
            setTypeface(typeface, Typeface.BOLD)
        }
        TextRole.HEADER -> {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ctx.resources.getDimension(R.dimen.text_title_medium) * scale)
            setTypeface(typeface, Typeface.BOLD)
        }
        TextRole.SMALL -> setTextSize(TypedValue.COMPLEX_UNIT_PX, ctx.resources.getDimension(R.dimen.text_label_small) * scale)
        TextRole.MONO -> {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ctx.resources.getDimension(R.dimen.text_body_medium) * scale)
            typeface = MONO
        }
        TextRole.BODY -> setTextSize(TypedValue.COMPLEX_UNIT_PX, ctx.resources.getDimension(R.dimen.text_body_large) * scale)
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
        setOnClickListener(onClick)
    }
}

enum class ButtonStyle { FILLED, OUTLINED, TEXT }

/** Shared 48x48dp accessible icon button (CORE §3.3 & §8). */
fun iconButton(ctx: Context, @DrawableRes icon: Int, @StringRes desc: Int? = null, tintColor: Int? = null): ImageButton =
    ImageButton(ctx).apply {
        setImageResource(icon)
        if (desc != null) contentDescription = ctx.getString(desc)
        val tv = TypedValue()
        ctx.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)
        setBackgroundResource(tv.resourceId)
        val s = ctx.dimen(R.dimen.touch_min)
        layoutParams = LinearLayout.LayoutParams(s, s)
        scaleType = ImageView.ScaleType.CENTER
        if (tintColor != null) imageTintList = ColorStateList.valueOf(tintColor)
    }

fun card(ctx: Context, content: View): MaterialCardView = MaterialCardView(ctx).apply {
    radius = ctx.resources.getDimension(R.dimen.radius_medium)
    cardElevation = 0f
    strokeWidth = ctx.dimen(R.dimen.border_width)
    strokeColor = ctx.color(R.color.ck_outline)
    setCardBackgroundColor(ctx.color(R.color.ck_surface))
    addView(content)
}

/** Shared empty/loading/error state block (CORE §7). */
fun populateStateBox(
    ctx: Context,
    box: LinearLayout,
    loading: Boolean = false,
    @StringRes message: Int,
    @StringRes action: Int? = null,
    onAction: (() -> Unit)? = null
) {
    box.removeAllViews()
    box.visibility = View.VISIBLE
    if (loading) box.addView(ProgressBar(ctx))
    box.addView(text(ctx, message).apply { gravity = Gravity.CENTER }, lp().margins(ctx, top = 8))
    if (action != null && onAction != null) {
        box.addView(button(ctx, action) { onAction() }, lp(-2, -2).margins(ctx, top = 16))
    }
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
