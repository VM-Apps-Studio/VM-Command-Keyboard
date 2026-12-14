package com.kaushal.commandkeyboard.ime

import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ckApp
import com.kaushal.commandkeyboard.data.repo.ItemRow
import com.kaushal.commandkeyboard.data.repo.Library
import com.kaushal.commandkeyboard.domain.LibraryFilter
import com.kaushal.commandkeyboard.domain.ListFilter
import com.kaushal.commandkeyboard.domain.SortOrder
import com.kaushal.commandkeyboard.ime.ui.KbMessage
import com.kaushal.commandkeyboard.ime.ui.KeyboardCallbacks
import com.kaushal.commandkeyboard.ime.ui.KeyboardUi
import com.kaushal.commandkeyboard.settings.AppearanceManager
import com.kaushal.commandkeyboard.ui.common.copyToClipboard
import com.kaushal.commandkeyboard.ui.main.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The command-launcher keyboard. Typed keys only change internal buffers in [KeyboardController].
 * The external app is touched in exactly one place: [InsertEngine.insert], after an explicit Insert tap.
 * Nothing typed (search, variable values) is ever stored or logged.
 */
class CommandKeyboardService : InputMethodService(), KeyboardCallbacks {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val controller = KeyboardController()
    private var ui: KeyboardUi? = null
    private var uiContext: Context? = null
    private var uiConfigKey = ""
    private var library: Library? = null
    private var message: KbMessage? = null

    private var generation = 0L
    private var inputActive = false
    private var expectedKey: FieldKey? = null
    private var noLearning = false

    private var firstOpen = true
    private var openStartedAt = 0L
    private val serviceCreatedAt = SystemClock.elapsedRealtime()

    private val settings get() = ckApp.settings
    private val engine = InsertEngine { snapshot() }

    override fun onDestroy() { ui?.release(); scope.cancel(); super.onDestroy() }

    /** No extract/fullscreen UI: the keyboard stays a compact panel in landscape too. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        ui?.release()
        val themed = ContextThemeWrapper(AppearanceManager.keyboardContext(this, settings), R.style.Theme_CK_Keyboard)
        AppearanceManager.applyAccent(themed, settings.accent)
        uiContext = themed
        uiConfigKey = configKey()
        val newUi = KeyboardUi(themed, this)
        ui = newUi
        return newUi.root
    }

    private fun configKey() = settings.language + settings.theme.name + settings.accent.name + settings.textScale.name +
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) + resources.configuration.orientation

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        if (!restarting) generation++
        inputActive = true
    }

    override fun onFinishInput() {
        super.onFinishInput()
        inputActive = false
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        openStartedAt = if (firstOpen) serviceCreatedAt else SystemClock.elapsedRealtime()
        if (configKey() != uiConfigKey) setInputView(onCreateInputView())
        val newKey = keyOf(info)
        val busy = controller.panel == Panel.FILL || controller.panel == Panel.PREVIEW || controller.panel == Panel.CAVEAT
        if (!(restarting && newKey == expectedKey)) {
            message = if (busy && expectedKey != null && newKey != expectedKey) KbMessage(str(R.string.kb_msg_focus_changed)) else null
            controller.onStart(PrivacyRules.isPasswordField(info.inputType))
        }
        expectedKey = newKey
        noLearning = PrivacyRules.isNoLearning(info.imeOptions)
        render()
        loadLibrary()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        // Wipe every internal buffer: search text and variable values are never kept.
        controller.onHide()
        message = null
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        controller.onHide()
        message = null
    }

    private fun keyOf(info: EditorInfo?) = FieldKey(info?.packageName, info?.fieldId ?: 0, info?.inputType ?: 0, generation)

    /** Fresh connection and editor info on every call; never cached. */
    private fun snapshot(): TargetSnapshot? {
        if (!inputActive) return null
        val ic = currentInputConnection ?: return null
        val info = currentInputEditorInfo ?: return null
        val target = object : TargetField {
            override fun commitText(text: String): Boolean = ic.commitText(text, 1)
            override fun sendEnter(): Boolean {
                val t = SystemClock.uptimeMillis()
                val down = ic.sendKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, 0, 0, -1, 0,
                    KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE))
                val up = ic.sendKeyEvent(KeyEvent(t, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER, 0, 0, -1, 0,
                    KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE))
                return down && up
            }
        }
        return TargetSnapshot(target, keyOf(info))
    }

    private fun loadLibrary() {
        val warm = !firstOpen
        firstOpen = false
        scope.launch {
            val lib = try { withContext(Dispatchers.IO) { ckApp.library.loadLibrary() } } catch (e: Exception) { null }
            if (lib != null) library = lib
            render()
            val started = openStartedAt
            ui?.list()?.post {
                val ms = SystemClock.elapsedRealtime() - started
                if (warm) settings.lastWarmOpenMs = ms else settings.lastColdOpenMs = ms
            }
        }
    }

    private fun visibleRows(): List<ItemRow> {
        val lib = library ?: return emptyList()
        return LibraryFilter.apply(lib, controller.search, controller.filter, controller.categoryId, SortOrder.RECENTLY_USED, settings.favoritesFirst)
    }

    private fun quickRows(): List<ItemRow> {
        val lib = library ?: return emptyList()
        return (lib.favorites + lib.recent).distinctBy { it.item.id }.take(30)
    }

    private fun render() {
        val u = ui ?: return
        u.showMessage(message)
        u.render(controller, library, visibleRows(), quickRows())
    }

    private fun str(id: Int): String = (uiContext ?: this).getString(id)

    // ---------------- insert ----------------

    private fun handle(action: Action) {
        if (action is Action.Insert) doInsert(action)
        render()
    }

    private fun doInsert(a: Action.Insert) {
        val sensitive = library?.items?.firstOrNull { it.item.id == a.itemId }?.item?.isSensitive ?: false
        when (val outcome = engine.insert(a.text, a.pressEnter, expectedKey)) {
            is InsertOutcome.Inserted -> {
                controller.afterInsert()
                message = if (outcome.enter == EnterResult.NOT_DELIVERED) KbMessage(str(R.string.kb_msg_enter_not_delivered)) else null
                if (!noLearning) {
                    val id = a.itemId
                    ckApp.appScope.launch(Dispatchers.IO) { runCatching { ckApp.library.recordSuccessfulUse(id) } }
                }
            }
            InsertOutcome.NoConnection -> { controller.afterInsert(); message = KbMessage(str(R.string.kb_msg_no_connection), a.text, sensitive) }
            InsertOutcome.FieldChanged -> { controller.afterInsert(); message = KbMessage(str(R.string.kb_msg_field_changed), a.text, sensitive) }
            InsertOutcome.CommitFailed -> { controller.afterInsert(); message = KbMessage(str(R.string.kb_msg_commit_failed), a.text, sensitive) }
        }
    }

    // ---------------- callbacks ----------------

    override fun onKey(key: Key) { controller.onKey(key); render() }

    override fun onSwitchKeyboard() {
        val switched = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) switchToNextInputMethod(false) else {
            @Suppress("DEPRECATION")
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .switchToNextInputMethod(window.window?.attributes?.token, false)
        }
        if (!switched) onShowPicker()
    }

    override fun onShowPicker() {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
    }

    override fun onOpenApp() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun onHide() { requestHideSelf(0) }
    override fun onSearchTap() { controller.openSearch(); render() }
    override fun onClearSearch() { controller.clearSearch(); render() }
    override fun onFilter(filter: ListFilter, categoryId: Long?) { controller.filter = filter; controller.categoryId = categoryId; render() }

    override fun onItemTap(row: ItemRow) {
        message = null
        handle(controller.tapItem(row, settings.multilineMode, settings.multilineCaveatShown))
    }

    override fun onItemLongPress(row: ItemRow) { controller.openPreview(row); render() }
    override fun onFocusVariable(name: String) { controller.focus(name); render() }
    override fun onFillInsert() { handle(controller.confirmFill(settings.multilineMode, settings.multilineCaveatShown)) }
    override fun onFillCancel() { controller.cancelFill(); render() }

    override fun onPreviewInsert() {
        val row = controller.previewItem ?: return
        handle(controller.tapItem(row, settings.multilineMode, settings.multilineCaveatShown))
    }

    override fun onPreviewCopy() {
        val row = controller.previewItem ?: return
        copyToClipboard(this, row.item.title, row.item.content, row.item.isSensitive)
        message = KbMessage(str(R.string.msg_copied)); render()
    }

    override fun onPreviewReveal() { controller.reveal(); render() }
    override fun onPreviewBack() { controller.closePreview(); render() }
    override fun onShowAnyway() { controller.showAnyway(); render() }

    override fun onCaveatAccept() {
        settings.multilineCaveatShown = true
        handle(controller.acceptCaveat())
    }

    override fun onCaveatReject() { settings.multilineCaveatShown = true; controller.rejectCaveat(); render() }

    override fun onCopyFallback(message: KbMessage) {
        val text = message.copyText ?: return
        copyToClipboard(this, getString(R.string.app_name), text, message.copySensitive)
        this.message = KbMessage(str(R.string.msg_copied)); render()
    }

    override fun onDismissMessage() { message = null; render() }

    override fun haptic(v: View) {
        if (settings.haptics) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
}
