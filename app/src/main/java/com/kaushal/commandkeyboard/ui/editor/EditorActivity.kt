package com.kaushal.commandkeyboard.ui.editor

import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.lifecycle.lifecycleScope
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ckApp
import com.kaushal.commandkeyboard.data.db.CategoryEntity
import com.kaushal.commandkeyboard.data.db.ItemEntity
import com.kaushal.commandkeyboard.data.repo.ItemDraft
import com.kaushal.commandkeyboard.data.repo.SaveResult
import com.kaushal.commandkeyboard.domain.ItemType
import com.kaushal.commandkeyboard.domain.Limits
import com.kaushal.commandkeyboard.domain.ValidationError
import com.kaushal.commandkeyboard.domain.charCount
import com.kaushal.commandkeyboard.ui.common.BaseActivity
import com.kaushal.commandkeyboard.ui.common.ButtonStyle
import com.kaushal.commandkeyboard.ui.common.Labels
import com.kaushal.commandkeyboard.ui.common.MONO
import com.kaushal.commandkeyboard.ui.common.TextRole
import com.kaushal.commandkeyboard.ui.common.button
import com.kaushal.commandkeyboard.ui.common.color
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.formatCount
import com.kaushal.commandkeyboard.ui.common.lp
import com.kaushal.commandkeyboard.ui.common.margins
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.vertical
import com.kaushal.commandkeyboard.variables.VariableParser
import kotlinx.coroutines.launch

class EditorActivity : BaseActivity() {
    private var itemId: Long? = null
    private var existing: ItemEntity? = null
    private var categories: List<CategoryEntity> = emptyList()
    private var selectedCategory: Long? = null
    private var selectedType = ItemType.COMMAND
    private var saving = false
    private var loaded = false

    private lateinit var titleLayout: TextInputLayout
    private lateinit var titleInput: TextInputEditText
    private lateinit var contentLayout: TextInputLayout
    private lateinit var contentInput: TextInputEditText
    private lateinit var counter: TextView
    private lateinit var varsGroup: ChipGroup
    private lateinit var varsEmpty: TextView
    private lateinit var warnings: TextView
    private lateinit var typeGroup: ChipGroup
    private lateinit var categoryGroup: ChipGroup
    private lateinit var categoryError: TextView
    private lateinit var tagsInput: TextInputEditText
    private lateinit var noteInput: TextInputEditText
    private lateinit var favSwitch: MaterialSwitch
    private lateinit var sensitiveSwitch: MaterialSwitch
    private lateinit var varsSwitch: MaterialSwitch
    private lateinit var enterSwitch: MaterialSwitch
    private lateinit var saveButton: View
    private lateinit var body: LinearLayout
    private var ignoreEnterSwitch = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        itemId = intent.getLongExtra(EXTRA_ID, -1).takeIf { it > 0 }
        body = vertical(this).apply { setPadding(dp(16), dp(8), dp(16), dp(24)) }
        val scroll = ScrollView(this).apply { addView(body) }
        setScreen(if (itemId == null) R.string.screen_add_item else R.string.screen_edit_item, true, scroll)
        try {
            buildForm()
        } catch (t: Throwable) {
            com.kaushal.commandkeyboard.CrashReport.record(this, t)
            body.removeAllViews()
            body.addView(text(this, "CRASH: " + t.toString() + "\n" + t.stackTraceToString().take(800), TextRole.MONO))
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!hasChanges()) { finish(); return }
                MaterialAlertDialogBuilder(this@EditorActivity)
                    .setMessage(R.string.discard_changes)
                    .setNegativeButton(R.string.action_keep_editing, null)
                    .setPositiveButton(R.string.action_discard) { _, _ -> finish() }.show()
            }
        })
        lifecycleScope.launch {
            categories = ckApp.library.getCategories()
            existing = itemId?.let { ckApp.library.getItem(it) }
            if (itemId != null && existing == null) {
                body.removeAllViews(); body.addView(text(this@EditorActivity, R.string.state_item_missing)); return@launch
            }
            if (savedInstanceState == null) fill(existing)
            else selectedCategory = savedInstanceState.getLong(KEY_CAT, -1).takeIf { it > 0 }
            renderCategories()
            loaded = true
            updateLive()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        selectedCategory?.let { outState.putLong(KEY_CAT, it) }
        outState.putString(KEY_TYPE, selectedType.name)
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        selectedType = ItemType.from(savedInstanceState.getString(KEY_TYPE))
        checkType()
    }

        @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun input(hint: Int, multiLine: Boolean = false, mono: Boolean = false): Pair<TextInputLayout, TextInputEditText> {
        val til = TextInputLayout(this, null, com.google.android.material.R.attr.textInputOutlinedStyle).apply {
            this.hint = getString(hint)
            val r = dp(12).toFloat(); setBoxCornerRadii(r, r, r, r)
        }
        val et = (if (mono) android.view.LayoutInflater.from(til.context).inflate(R.layout.field_code, null) as TextInputEditText
                  else TextInputEditText(til.context)).apply {
            id = View.generateViewId()
            if (multiLine) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                // Order matters: isSingleLine = false resets maxLines, so the height limit is set AFTER it.
                isSingleLine = false
                minLines = if (mono) 6 else 2
                maxLines = if (mono) 10 else 4
                gravity = android.view.Gravity.TOP or android.view.Gravity.START
                // NOTE: do NOT enable scrollbars from code here. A programmatic scrollbar has no thumb
                // drawable and crashes on a real phone at the first draw (Robolectric never draws it).
                setOnTouchListener { v, event ->
                    val tv = v as? android.widget.TextView
                    if (tv != null && (tv.canScrollVertically(1) || tv.canScrollVertically(-1))) {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        if ((event.action and android.view.MotionEvent.ACTION_MASK) == android.view.MotionEvent.ACTION_UP ||
                            (event.action and android.view.MotionEvent.ACTION_MASK) == android.view.MotionEvent.ACTION_CANCEL) {
                            v.parent?.requestDisallowInterceptTouchEvent(false)
                        }
                    }
                    false
                }
            } else {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }
            if (mono) {
                typeface = MONO
                textSize = 13.5f
            }
        }
        til.addView(et)
        return til to et
    }

    private fun section(label: Int) = text(this, label, TextRole.TITLE).also { body.addView(it, lp().margins(this, top = 16, bottom = 4)) }

    private fun switch(label: Int): MaterialSwitch = MaterialSwitch(this).apply {
        setText(label); minHeight = dp(48)
    }.also { body.addView(it, lp()) }

    private fun buildForm() {
        input(R.string.field_title).let { (l, e) -> titleLayout = l; titleInput = e; body.addView(l, lp().margins(this, top = 8)) }
        input(R.string.field_content, multiLine = true, mono = true).let { (l, e) ->
            contentLayout = l; contentInput = e
            // A draggable scroll handle next to the box: long code can be scrolled by dragging the handle,
            // without touching the text itself.
            val handle = com.kaushal.commandkeyboard.ui.common.ScrollHandleView(this).also { it.attach(e) }
            val row = com.kaushal.commandkeyboard.ui.common.horizontal(this).apply {
                addView(l, lp(0, -2, 1f))
                addView(handle, android.widget.LinearLayout.LayoutParams(dp(40), -1))
            }
            body.addView(row, lp().margins(this, top = 8))
        }
        counter = text(this, "", TextRole.SMALL).also { body.addView(it, lp().margins(this, top = 4)) }

        section(R.string.vars_detected)
        varsGroup = com.kaushal.commandkeyboard.ui.common.JustifiedChipGroup(this).also { body.addView(it, lp()) }
        varsEmpty = text(this, R.string.vars_none, TextRole.SMALL).also { body.addView(it, lp()) }
        warnings = text(this, "", TextRole.SMALL).apply { setTextColor(color(R.color.ck_error)) }.also { body.addView(it, lp().margins(this, top = 4)) }
        body.addView(button(this, R.string.action_preview_samples, ButtonStyle.OUTLINED) { previewWithSamples() }, lp(-2, -2).margins(this, top = 8))
        body.addView(text(this, R.string.vars_help, TextRole.SMALL), lp().margins(this, top = 4))

        section(R.string.field_type)
        typeGroup = com.kaushal.commandkeyboard.ui.common.JustifiedChipGroup(this).apply { isSingleSelection = true; isSelectionRequired = true }
        ItemType.entries.forEach { t ->
            typeGroup.addView(Chip(this).apply {
                id = View.generateViewId(); tag = t; text = Labels.type(this@EditorActivity, t); isCheckable = true
                setOnClickListener { selectedType = t }
            })
        }
        body.addView(typeGroup, lp())

        section(R.string.field_category)
        categoryGroup = com.kaushal.commandkeyboard.ui.common.JustifiedChipGroup(this).apply { isSingleSelection = true }
        body.addView(categoryGroup, lp())
        categoryError = text(this, "", TextRole.SMALL).apply { setTextColor(color(R.color.ck_error)); visibility = View.GONE }
        body.addView(categoryError, lp())

        input(R.string.field_tags).let { (l, e) -> tagsInput = e; l.helperText = getString(R.string.field_tags_help); body.addView(l, lp().margins(this, top = 16)) }
        input(R.string.field_note, multiLine = true).let { (l, e) -> noteInput = e; e.minLines = 2; body.addView(l, lp().margins(this, top = 8)) }

        section(R.string.section_options)
        favSwitch = switch(R.string.opt_favorite)
        sensitiveSwitch = switch(R.string.opt_sensitive)
        body.addView(text(this, R.string.opt_sensitive_help, TextRole.SMALL), lp())
        varsSwitch = switch(R.string.opt_variables).apply { isChecked = true; setOnCheckedChangeListener { _, _ -> updateLive() } }
        enterSwitch = switch(R.string.opt_enter)
        body.addView(text(this, R.string.opt_enter_help, TextRole.SMALL), lp())
        enterSwitch.setOnCheckedChangeListener { sw, checked ->
            if (ignoreEnterSwitch || !checked) return@setOnCheckedChangeListener
            ignoreEnterSwitch = true; sw.isChecked = false; ignoreEnterSwitch = false
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.enter_warning_title)
                .setMessage(R.string.enter_warning_body)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_enable) { _, _ -> ignoreEnterSwitch = true; enterSwitch.isChecked = true; ignoreEnterSwitch = false }
                .show()
        }

        saveButton = button(this, R.string.action_save) { save(skipDuplicateCheck = false) }
        body.addView(saveButton, lp().margins(this, top = 24))

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { if (loaded) updateLive() }
        }
        contentInput.addTextChangedListener(watcher)
        titleInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { titleLayout.error = null }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun fill(e: ItemEntity?) {
        if (e == null) {
            intent.getStringExtra(EXTRA_TITLE)?.let { titleInput.setText(it) }
            val requested = intent.getLongExtra(EXTRA_CATEGORY, -1)
            selectedCategory = categories.firstOrNull { it.id == requested && it.isActive }?.id
                ?: categories.firstOrNull { it.name == "Other" && it.isActive }?.id
                ?: categories.firstOrNull { it.isActive }?.id
            selectedType = ItemType.COMMAND
        } else {
            titleInput.setText(e.title); contentInput.setText(e.content)
            tagsInput.setText(e.tags); noteInput.setText(e.note)
            favSwitch.isChecked = e.isFavorite; sensitiveSwitch.isChecked = e.isSensitive
            varsSwitch.isChecked = e.variablesEnabled
            ignoreEnterSwitch = true; enterSwitch.isChecked = e.pressEnterAfterInsert; ignoreEnterSwitch = false
            selectedCategory = e.categoryId
            selectedType = ItemType.from(e.typeLabel)
        }
        checkType()
    }

    private fun checkType() {
        for (i in 0 until typeGroup.childCount) (typeGroup.getChildAt(i) as Chip).let { it.isChecked = it.tag == selectedType }
    }

    /** Active categories, plus the item's own category when it was deactivated (marked, not selectable for others). */
    private fun renderCategories() {
        categoryGroup.removeAllViews()
        categories.filter { it.isActive || it.id == existing?.categoryId }.forEach { c ->
            categoryGroup.addView(Chip(this).apply {
                id = View.generateViewId(); isCheckable = true
                text = if (c.isActive) c.name else getString(R.string.category_with_inactive, c.name)
                isChecked = c.id == selectedCategory
                setOnClickListener { selectedCategory = c.id; categoryError.visibility = View.GONE }
            })
        }
    }

    private fun updateLive() {
        val content = contentInput.text?.toString() ?: ""
        val n = content.charCount()
        counter.text = getString(R.string.char_counter, formatCount(n), formatCount(Limits.CONTENT_MAX))
        counter.setTextColor(color(if (n > Limits.CONTENT_MAX) R.color.ck_error else R.color.ck_on_surface_variant))
        contentLayout.error = if (n > Limits.CONTENT_MAX) getString(R.string.err_content_too_long) else null
        varsGroup.removeAllViews()
        if (!varsSwitch.isChecked) {
            varsEmpty.setText(R.string.vars_disabled); varsEmpty.visibility = View.VISIBLE; warnings.visibility = View.GONE; return
        }
        val parsed = VariableParser.parse(content)
        parsed.variables.forEach { v ->
            varsGroup.addView(Chip(this).apply {
                isClickable = false; isCheckable = false
                text = when {
                    v.default == null -> getString(R.string.var_required, v.name)
                    v.default.isEmpty() -> getString(R.string.var_optional_empty, v.name)
                    else -> getString(R.string.var_with_default, v.name, v.default)
                }
            })
        }
        parsed.reserved.forEach { r -> varsGroup.addView(Chip(this).apply { isClickable = false; text = getString(R.string.var_reserved, r) }) }
        varsEmpty.setText(R.string.vars_none)
        varsEmpty.visibility = if (parsed.variables.isEmpty() && parsed.reserved.isEmpty()) View.VISIBLE else View.GONE
        val w = parsed.warnings.map {
            when (it) {
                is VariableParser.Warning.Malformed -> getString(R.string.warn_malformed, it.snippet)
                is VariableParser.Warning.ConflictingDefaults -> getString(R.string.warn_conflicting_defaults, it.name, it.used ?: "")
            }
        }
        warnings.text = w.joinToString("\n")
        warnings.visibility = if (w.isEmpty()) View.GONE else View.VISIBLE
    }

    /** Sample values are only for this preview; they are never stored and can never be inserted. */
    private fun previewWithSamples() {
        val content = contentInput.text?.toString() ?: ""
        if (!varsSwitch.isChecked) { showPreviewResult(content); return }
        val parsed = VariableParser.parse(content)
        if (parsed.variables.isEmpty()) {
            showPreviewResult((VariableParser.resolve(parsed, emptyMap()) as VariableParser.ResolveResult.Success).text); return
        }
        val form = vertical(this).apply { setPadding(dp(24), dp(8), dp(24), 0) }
        val fields = parsed.variables.associate { v ->
            val et = EditText(this).apply { hint = v.name; setText(v.default ?: ""); isSingleLine = true }
            form.addView(text(this, v.name, TextRole.SMALL)); form.addView(et, lp())
            v.name to et
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.sample_values_title)
            .setView(ScrollView(this).apply { addView(form) })
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_preview) { _, _ ->
                val values = fields.mapValues { it.value.text.toString() }
                when (val r = VariableParser.resolve(parsed, values)) {
                    is VariableParser.ResolveResult.Success -> showPreviewResult(r.text)
                    is VariableParser.ResolveResult.MissingRequired ->
                        showPreviewResult(getString(R.string.sample_missing, r.names.joinToString(", ")))
                }
            }.show()
    }

    private fun showPreviewResult(value: String) {
        val tv = text(this, value, TextRole.MONO).apply { setPadding(dp(24), dp(16), dp(24), dp(8)) }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.sample_preview_title)
            .setView(ScrollView(this).apply { addView(tv) })
            .setMessage(R.string.sample_preview_note)
            .setPositiveButton(R.string.action_close, null).show()
    }

    private fun draft() = ItemDraft(
        title = titleInput.text?.toString() ?: "",
        content = contentInput.text?.toString() ?: "",
        typeLabel = selectedType.name,
        categoryId = selectedCategory,
        tags = tagsInput.text?.toString() ?: "",
        isFavorite = favSwitch.isChecked, isSensitive = sensitiveSwitch.isChecked,
        variablesEnabled = varsSwitch.isChecked, pressEnterAfterInsert = enterSwitch.isChecked,
        note = noteInput.text?.toString() ?: ""
    )

    private fun hasChanges(): Boolean {
        if (!loaded) return false
        val d = draft(); val e = existing
        if (e == null) return d.title.isNotBlank() || d.content.isNotEmpty() || d.note.isNotEmpty() || d.tags.isNotEmpty()
        return d.title.trim() != e.title || d.content != e.content || d.tags.trim() != e.tags || d.note != e.note ||
            d.isFavorite != e.isFavorite || d.isSensitive != e.isSensitive || d.variablesEnabled != e.variablesEnabled ||
            d.pressEnterAfterInsert != e.pressEnterAfterInsert || d.categoryId != e.categoryId || d.typeLabel != e.typeLabel
    }

    private fun save(skipDuplicateCheck: Boolean) {
        if (saving || !loaded) return  // blocks double taps
        saving = true; saveButton.isEnabled = false
        val d = draft()
        lifecycleScope.launch {
            val repo = ckApp.library
            val errors = repo.validate(d).toMutableList()
            if (existing != null && d.categoryId == existing!!.categoryId) errors.remove(ValidationError.CATEGORY_INACTIVE)
            if (errors.isNotEmpty()) { showErrors(errors); done(); return@launch }
            if (!skipDuplicateCheck && repo.findDuplicate(d.content, itemId) != null) {
                done()
                MaterialAlertDialogBuilder(this@EditorActivity)
                    .setTitle(R.string.duplicate_title).setMessage(R.string.duplicate_body)
                    .setNegativeButton(R.string.action_cancel, null)
                    .setPositiveButton(R.string.action_save_anyway) { _, _ -> save(skipDuplicateCheck = true) }.show()
                return@launch
            }
            val result = if (itemId == null) repo.create(d) else repo.update(itemId!!, d)
            when (result) {
                is SaveResult.Saved -> { setResult(RESULT_OK); finishAfterSaved() }
                is SaveResult.Invalid -> { showErrors(result.errors); done() }
                is SaveResult.Failed -> { Snackbar.make(body, R.string.msg_save_failed, Snackbar.LENGTH_LONG).show(); done() }
            }
        }
    }

    private fun finishAfterSaved() {
        android.widget.Toast.makeText(this, R.string.msg_saved, android.widget.Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun done() { saving = false; saveButton.isEnabled = true }

    private fun showErrors(errors: List<ValidationError>) {
        titleLayout.error = errors.firstOrNull { it == ValidationError.TITLE_EMPTY || it == ValidationError.TITLE_TOO_LONG }?.let { Labels.validation(this, it) }
        contentLayout.error = errors.firstOrNull { it == ValidationError.CONTENT_EMPTY || it == ValidationError.CONTENT_TOO_LONG }?.let { Labels.validation(this, it) }
        val cat = errors.firstOrNull { it == ValidationError.CATEGORY_MISSING || it == ValidationError.CATEGORY_INACTIVE }
        categoryError.visibility = if (cat != null) View.VISIBLE else View.GONE
        cat?.let { categoryError.text = Labels.validation(this, it) }
        val other = errors.filter { it == ValidationError.TAGS_TOO_LONG || it == ValidationError.NOTE_TOO_LONG }
        if (other.isNotEmpty()) Snackbar.make(body, other.joinToString("\n") { Labels.validation(this, it) }, Snackbar.LENGTH_LONG).show()
    }

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_CATEGORY = "category"
        private const val KEY_CAT = "cat"
        private const val KEY_TYPE = "type"
    }
}
