package com.kaushal.commandkeyboard.ui

import android.os.Looper
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import com.google.android.material.chip.Chip
import androidx.test.core.app.ApplicationProvider
import com.kaushal.commandkeyboard.CkApp
import com.kaushal.commandkeyboard.domain.ListFilter
import com.kaushal.commandkeyboard.ime.CommandKeyboardService
import com.kaushal.commandkeyboard.ime.Key
import com.kaushal.commandkeyboard.ui.main.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = CkApp::class, qualifiers = "w360dp-h780dp")
class CategoryCrashRegressionTest {
    private val app get() = ApplicationProvider.getApplicationContext<CkApp>()

    @org.junit.Before fun freshDb() { com.kaushal.commandkeyboard.data.db.AppDatabase.resetForTests() }
    @org.junit.After fun closeDb() { com.kaushal.commandkeyboard.data.db.AppDatabase.resetForTests() }

    private fun idle() { repeat(5) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(30) } }
    private fun <T : View> find(v: View, cls: Class<T>, out: MutableList<T> = mutableListOf()): List<T> {
        if (cls.isInstance(v)) out += cls.cast(v)!!
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), cls, out)
        return out
    }
    private fun layoutNow(v: View) {
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.AT_MOST))
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
    }

    /**
     * Regression (v1.0.0 crash): a Home card tap calls showTab(TAB_LIBRARY), which set the bottom bar, whose
     * listener called showTab again -> endless loop -> StackOverflowError. Calls the same method the card uses.
     */
    @Test fun switchingTabsFromCodeDoesNotLoop() {
        app.settings.onboardingDone = true
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle()
        val m = MainActivity::class.java.getDeclaredMethod("showTab", Int::class.javaPrimitiveType).apply { isAccessible = true }
        val nav = find(a.window.decorView, com.google.android.material.bottomnavigation.BottomNavigationView::class.java).first()
        listOf(MainActivity.TAB_LIBRARY, MainActivity.TAB_HOME, MainActivity.TAB_LIBRARY).forEach { tab ->
            m.invoke(a, tab); idle()
            org.junit.Assert.assertEquals(tab, nav.selectedItemId)
        }
        nav.selectedItemId = MainActivity.TAB_HOME; idle()
        org.junit.Assert.assertEquals(MainActivity.TAB_HOME, nav.selectedItemId)
    }

    @Test fun mainAppCategoryThenSearch() {
        runBlocking { app.library.seedDefaultCategoriesIfEmpty(); app.library.addStarterItems("example") }
        app.settings.onboardingDone = true
        val lib = runBlocking { app.library.loadLibrary() }
        val cat = lib.categories.first { lib.countIn(it.id) > 0 }
        val a = Robolectric.buildActivity(MainActivity::class.java, android.content.Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_CATEGORY, cat.id)).setup().get()
        idle(); Thread.sleep(500); idle()
        val search = find(a.window.decorView, EditText::class.java).first()
        for (s in listOf("g", "gi", "git", "git ", "gitx", "")) { search.setText(s); idle(); Thread.sleep(200); idle() }
        find(a.window.decorView, Chip::class.java).forEach { it.performClick(); idle(); search.setText("a"); idle(); Thread.sleep(200); idle() }
    }

    @Test fun keyboardCategoryThenTyping() {
        runBlocking { app.library.seedDefaultCategoriesIfEmpty(); app.library.addStarterItems("example") }
        val service = Robolectric.buildService(CommandKeyboardService::class.java).create().get()
        val view = service.onCreateInputView()
        val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT; packageName = "com.example"; fieldId = 7 }
        service.onStartInput(info, false); service.onStartInputView(info, false)
        repeat(20) { idle(); layoutNow(view); Thread.sleep(50) }
        val lib = runBlocking { app.library.loadLibrary() }
        for (cat in lib.categories.filter { lib.countIn(it.id) > 0 }) {
            // tap the real chip
            find(view, Chip::class.java).firstOrNull { it.text == cat.name }?.performClick() ?: service.onFilter(ListFilter.ALL, cat.id)
            idle(); layoutNow(view)
            service.onSearchTap(); idle(); layoutNow(view)
            "gitz".forEach { service.onKey(Key.Char(it)); idle(); layoutNow(view) }
            repeat(4) { service.onKey(Key.Backspace); idle(); layoutNow(view) }
            service.onKey(Key.Done); idle(); layoutNow(view)
        }
    }
}
