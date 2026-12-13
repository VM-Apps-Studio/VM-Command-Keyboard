package com.kaushal.commandkeyboard.ime

import com.kaushal.commandkeyboard.data.repo.ItemRow
import com.kaushal.commandkeyboard.domain.InsertTextBuilder
import com.kaushal.commandkeyboard.domain.ListFilter
import com.kaushal.commandkeyboard.domain.MultilineMode
import com.kaushal.commandkeyboard.variables.VariableParser
import java.time.LocalDateTime

/** A tap on the keyboard's own keys. */
sealed class Key {
    data class Char(val c: kotlin.Char) : Key()
    data object Backspace : Key()
    data object Space : Key()
    data object Shift : Key()
    data object Symbols : Key()
    /** Enter-as-confirm: ends typing in the internal field. Never sent to the app. */
    data object Done : Key()
}

enum class Panel { LIBRARY, SEARCH, FILL, PREVIEW, PASSWORD_NOTICE, CAVEAT }

/** What the service must do next with the external app. */
sealed class Action {
    data object None : Action()
    data class Insert(val itemId: Long, val text: String, val pressEnter: Boolean) : Action()
}

/**
 * Pure state machine for the keyboard. It has NO access to the external InputConnection: typed keys can
 * only ever change the internal buffers (search text, variable values). Only [Action.Insert] returned from
 * an explicit Insert tap leads the service to the InsertEngine.
 */
class KeyboardController(
    private val now: () -> LocalDateTime = LocalDateTime::now
) {
    var panel: Panel = Panel.LIBRARY; private set
    var search: String = ""; private set
    var filter: ListFilter = ListFilter.ALL
    var categoryId: Long? = null
    var shift: Boolean = false; private set
    var symbols: Boolean = false; private set
    var passwordOverride: Boolean = false; private set

    // Fill panel state (never persisted, cleared on insert/cancel/hide).
    var fillItem: ItemRow? = null; private set
    var fillParsed: VariableParser.ParseResult? = null; private set
    val fillValues: LinkedHashMap<String, String> = LinkedHashMap()
    var focusedVar: String? = null; private set

    var previewItem: ItemRow? = null; private set
    var previewRevealed: Boolean = false; private set
    private var pending: Action.Insert? = null
    private var returnPanel: Panel = Panel.LIBRARY

    /** Called when the keyboard is shown for a field. */
    fun onStart(isPassword: Boolean) {
        clearTransient()
        passwordOverride = false
        panel = if (isPassword) Panel.PASSWORD_NOTICE else Panel.LIBRARY
    }

    /** Called when the keyboard hides: values are wiped, nothing is kept. */
    fun onHide() { clearTransient(); search = ""; panel = Panel.LIBRARY }

    private fun clearTransient() {
        fillItem = null; fillParsed = null; fillValues.clear(); focusedVar = null
        previewItem = null; previewRevealed = false; pending = null
        shift = false; symbols = false
    }

    fun showAnyway() { passwordOverride = true; panel = Panel.LIBRARY }

    fun openSearch() { if (panel == Panel.LIBRARY || panel == Panel.SEARCH) panel = Panel.SEARCH }
    fun closeSearch() { panel = Panel.LIBRARY }
    fun clearSearch() { search = "" }

    /** Applies a key to the active INTERNAL buffer only. */
    fun onKey(key: Key) {
        when (key) {
            Key.Shift -> { shift = !shift; return }
            Key.Symbols -> { symbols = !symbols; return }
            else -> {}
        }
        when (panel) {
            Panel.SEARCH -> search = edit(search, key) { if (it == Key.Done) closeSearch() }
            Panel.FILL -> {
                val name = focusedVar ?: return
                val v = fillValues[name] ?: ""
                fillValues[name] = edit(v, key) { if (it == Key.Done) focusNext() }
            }
            else -> {}
        }
    }

    private fun edit(buf: String, key: Key, onDone: (Key) -> Unit): String = when (key) {
        is Key.Char -> {
            val ch = if (shift) key.c.uppercaseChar() else key.c
            if (shift && !symbols) shift = false
            buf + ch
        }
        Key.Space -> "$buf "
        Key.Backspace -> if (buf.isEmpty()) buf else buf.substring(0, buf.offsetByCodePoints(buf.length, -1))
        Key.Done -> { onDone(key); buf }
        else -> buf
    }

    fun focus(name: String) { if (fillParsed?.variables?.any { it.name == name } == true) focusedVar = name }

    private fun focusNext() {
        val names = fillParsed?.variables?.map { it.name } ?: return
        val i = names.indexOf(focusedVar)
        focusedVar = if (i in 0 until names.size - 1) names[i + 1] else focusedVar
    }

    /** Plain tap on a row. Either asks for variables or produces an insert. */
    fun tapItem(row: ItemRow, mode: MultilineMode, caveatAlreadyShown: Boolean): Action {
        val item = row.item
        if (!item.variablesEnabled) return finish(item.id, item.content, item.pressEnterAfterInsert, mode, caveatAlreadyShown)
        val parsed = VariableParser.parse(item.content)
        if (parsed.hasAskedVariables) {
            returnPanel = if (panel == Panel.PREVIEW) Panel.LIBRARY else panel
            fillItem = row; fillParsed = parsed; fillValues.clear()
            parsed.variables.forEach { fillValues[it.name] = it.default ?: "" }
            focusedVar = parsed.variables.first().name
            previewItem = null
            panel = Panel.FILL
            return Action.None
        }
        val r = VariableParser.resolve(parsed, emptyMap(), now()) as VariableParser.ResolveResult.Success
        return finish(item.id, r.text, item.pressEnterAfterInsert, mode, caveatAlreadyShown)
    }

    /** Names of required variables that are still empty. Insert is blocked while non-empty. */
    fun missingRequired(): List<String> {
        val p = fillParsed ?: return emptyList()
        return p.variables.filter { it.required && fillValues[it.name].isNullOrEmpty() }.map { it.name }
    }

    fun confirmFill(mode: MultilineMode, caveatAlreadyShown: Boolean): Action {
        val row = fillItem ?: return Action.None
        val parsed = fillParsed ?: return Action.None
        return when (val r = VariableParser.resolve(parsed, fillValues, now())) {
            is VariableParser.ResolveResult.MissingRequired -> Action.None
            is VariableParser.ResolveResult.Success ->
                finish(row.item.id, r.text, row.item.pressEnterAfterInsert, mode, caveatAlreadyShown)
        }
    }

    fun cancelFill() {
        fillItem = null; fillParsed = null; fillValues.clear(); focusedVar = null
        panel = returnPanel
    }

    private fun finish(id: Long, resolved: String, enter: Boolean, mode: MultilineMode, caveatShown: Boolean): Action {
        val text = InsertTextBuilder.apply(resolved, mode)
        val action = Action.Insert(id, text, enter)
        if (InsertTextBuilder.isMultiline(text) && !caveatShown) {
            pending = action
            panel = Panel.CAVEAT
            return Action.None
        }
        return action
    }

    /** First multi-line insert: user read the caveat and chose to continue. */
    fun acceptCaveat(): Action {
        val p = pending ?: return Action.None
        pending = null
        return p
    }

    fun rejectCaveat() { pending = null; afterInsert() }

    /** Called by the service after any insert attempt: values are wiped and we go back to the list. */
    fun afterInsert() {
        fillItem = null; fillParsed = null; fillValues.clear(); focusedVar = null
        previewItem = null; previewRevealed = false; pending = null
        panel = Panel.LIBRARY
    }

    fun openPreview(row: ItemRow) {
        returnPanel = panel
        previewItem = row; previewRevealed = !row.item.isSensitive
        panel = Panel.PREVIEW
    }

    fun reveal() { previewRevealed = true }
    fun closePreview() { previewItem = null; previewRevealed = false; panel = Panel.LIBRARY }
}
