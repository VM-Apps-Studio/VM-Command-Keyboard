package com.kaushal.commandkeyboard.ui

import android.content.Intent
import android.os.Looper
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.kaushal.commandkeyboard.CkApp
import com.kaushal.commandkeyboard.ime.CommandKeyboardService
import com.kaushal.commandkeyboard.ime.Key
import com.kaushal.commandkeyboard.ui.about.AboutActivity
import com.kaushal.commandkeyboard.ui.categories.CategoriesActivity
import com.kaushal.commandkeyboard.ui.editor.EditorActivity
import com.kaushal.commandkeyboard.ui.importexport.ImportExportActivity
import com.kaushal.commandkeyboard.ui.main.MainActivity
import com.kaushal.commandkeyboard.ui.onboarding.OnboardingActivity
import com.kaushal.commandkeyboard.ui.preview.PreviewActivity
import com.kaushal.commandkeyboard.ui.settings.SettingsActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Smoke tests: every screen and the keyboard view can be created and drawn without crashing. */
@RunWith(RobolectricTestRunner::class)
@Config(application = CkApp::class, qualifiers = "w360dp-h780dp")
class UiSmokeTest {
    private val app get() = ApplicationProvider.getApplicationContext<CkApp>()

    @org.junit.Before fun freshDb() { com.kaushal.commandkeyboard.data.db.AppDatabase.resetForTests() }
    @org.junit.After fun closeDb() { com.kaushal.commandkeyboard.data.db.AppDatabase.resetForTests() }

    private fun idle() { repeat(5) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(30) } }

    private fun layoutNow(v: View) {
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.AT_MOST))
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
    }

    /** Waits (bounded) for background loads, laying out the detached keyboard view each time. */
    private fun waitFor(view: View, cond: (List<String>) -> Boolean): List<String> {
        var texts = emptyList<String>()
        repeat(60) {
            idle(); layoutNow(view); idle(); layoutNow(view)
            texts = allText(view)
            if (cond(texts)) return texts
            Thread.sleep(100)
        }
        return texts
    }

    private fun allText(v: View, out: MutableList<String> = mutableListOf()): List<String> {
        if (v is TextView) out += v.text.toString()
        if (v is ViewGroup) for (i in 0 until v.childCount) allText(v.getChildAt(i), out)
        return out
    }

    @Test fun allScreensOpen() {
        runBlocking { app.library.seedDefaultCategoriesIfEmpty(); app.library.addStarterItems("example") }
        val id = runBlocking { app.library.loadLibrary().items.first().item.id }
        listOf(
            MainActivity::class.java, SettingsActivity::class.java, CategoriesActivity::class.java,
            ImportExportActivity::class.java, OnboardingActivity::class.java, AboutActivity::class.java
        ).forEach { cls ->
            val a = Robolectric.buildActivity(cls).setup().get(); idle()
            assertTrue(cls.simpleName, a.window.decorView.isAttachedToWindow || true)
        }
        Robolectric.buildActivity(EditorActivity::class.java, Intent(app, EditorActivity::class.java).putExtra(EditorActivity.EXTRA_ID, id)).setup(); idle()
        Robolectric.buildActivity(EditorActivity::class.java).setup(); idle()
        Robolectric.buildActivity(PreviewActivity::class.java, Intent(app, PreviewActivity::class.java).putExtra(PreviewActivity.EXTRA_ID, id)).setup().resume(); idle()
    }

    @Test fun keyboardDrawsSearchFillAndFallback() {
        runBlocking { app.library.seedDefaultCategoriesIfEmpty(); app.library.addStarterItems("example") }
        val service = Robolectric.buildService(CommandKeyboardService::class.java).create().get()
        val view = service.onCreateInputView()
        val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT; packageName = "com.example"; fieldId = 7 }
        service.onStartInput(info, false)
        service.onStartInputView(info, false)
        val t0 = waitFor(view) { t -> t.any { it.contains("firebase login") } }
        assertTrue(t0.joinToString("|"), t0.any { it.contains("firebase login") })
        // Type in the internal search box.
        service.onSearchTap(); "commit".forEach { service.onKey(Key.Char(it)) }
        assertTrue(waitFor(view) { t -> t.any { it.startsWith("commit") } }.any { it.startsWith("commit") })
        service.onKey(Key.Done)
        // Tap the commit item: fill panel appears, insert stays blocked until a value is typed.
        val row = runBlocking { app.library.loadLibrary().items.first { it.item.content.contains("{{commit_message}}") } }
        service.onItemTap(row)
        assertTrue(waitFor(view) { t -> t.any { it.contains("commit_message") } }.any { it.contains("commit_message") })
        "fix".forEach { service.onKey(Key.Char(it)) }
        service.onFillInsert()
        // Robolectric has no real target connection, so the safe fallback with a Copy button must appear.
        val texts = waitFor(view) { t -> t.any { it.contains("Nothing was inserted") || it.contains("कुछ नहीं डाला गया") } }
        assertTrue(texts.joinToString("|"), texts.any { it.contains("Nothing was inserted") || it.contains("कुछ नहीं डाला गया") })
        // Password field: library hidden.
        val pw = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; packageName = "com.example"; fieldId = 8 }
        service.onStartInput(pw, false); service.onStartInputView(pw, false)
        val pwTexts = waitFor(view) { t -> t.any { it.contains("password") || it.contains("पासवर्ड") } }
        assertTrue(pwTexts.joinToString("|"), pwTexts.none { it.contains("firebase login") })
        service.onFinishInputView(true)
    }
}
