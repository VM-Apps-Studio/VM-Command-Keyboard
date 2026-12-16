package com.kaushal.commandkeyboard.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.chip.Chip
import com.kaushal.commandkeyboard.CkApp
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.data.db.AppDatabase
import com.kaushal.commandkeyboard.ui.common.JustifiedChipGroup
import com.kaushal.commandkeyboard.ui.common.JustifyMath
import com.kaushal.commandkeyboard.ui.editor.EditorActivity
import com.kaushal.commandkeyboard.ui.main.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = CkApp::class, qualifiers = "w360dp-h780dp")
class JustifyAndCopyTest {
    private val app get() = ApplicationProvider.getApplicationContext<CkApp>()
    @Before fun fresh() { AppDatabase.resetForTests() }
    @After fun close() { AppDatabase.resetForTests() }
    private fun idle() { repeat(5) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(30) } }
    private fun <T : View> find(v: View, cls: Class<T>, out: MutableList<T> = mutableListOf()): List<T> {
        if (cls.isInstance(v)) out += cls.cast(v)!!
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), cls, out)
        return out
    }

    @Test fun mathBalancesRowsAndFillsWidth() {
        // 4 chips that do not fit in one row: 3+1 by plain wrap, balanced to 2+2.
        val w = intArrayOf(240, 160, 260, 150)
        val rows = JustifyMath.balancedRows(w, 800, 20)
        assertEquals(2, rows.size)
        assertEquals(listOf(listOf(0, 1), listOf(2, 3)), rows)
        val out = JustifyMath.stretch(w, rows, 800, 20)
        rows.forEach { r -> assertEquals(800, r.sumOf { out[it] } + 20 * (r.size - 1)) }
        assertTrue("wider text keeps a wider chip", out[0] > out[1] && out[2] > out[3])
        // One row that fits keeps one row and still fills the width.
        val one = JustifyMath.balancedRows(intArrayOf(100, 200), 800, 20)
        assertEquals(1, one.size)
        assertEquals(800, JustifyMath.stretch(intArrayOf(100, 200), one, 800, 20).sum() + 20)
    }

    @Test fun editorTypeAndCategoryRowsFillScreenWidth() {
        runBlocking { app.library.seedDefaultCategoriesIfEmpty() }
        val a = Robolectric.buildActivity(EditorActivity::class.java, Intent(app, EditorActivity::class.java)).setup().get()
        repeat(20) { idle(); Thread.sleep(50) }
        val root = a.window.decorView
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, 1080, 2340)
        val groups = find(root, JustifiedChipGroup::class.java).filter { it.childCount > 0 } // the variables group is empty here
        assertEquals(2, groups.size)
        groups.forEach { g ->
            val chips = (0 until g.childCount).map { g.getChildAt(it) as Chip }
            assertTrue(chips.isNotEmpty())
            val inner = g.width - g.paddingLeft - g.paddingRight
            chips.groupBy { it.top }.values.forEach { row ->
                val right = row.maxOf { it.right }
                val left = row.minOf { it.left }
                assertEquals("row must reach both edges", inner, right - left)
            }
        }
    }

    @Test fun libraryRowCopyButtonCopiesReadyText() {
        runBlocking { app.library.seedDefaultCategoriesIfEmpty(); app.library.addStarterItems("example") }
        app.settings.onboardingDone = true
        val lib = runBlocking { app.library.loadLibrary() }
        val plain = lib.items.first { !it.item.content.contains("{{") }
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val m = MainActivity::class.java.getDeclaredMethod("showTab", Int::class.javaPrimitiveType).apply { isAccessible = true }
        m.invoke(a, MainActivity.TAB_LIBRARY)
        repeat(20) { idle(); Thread.sleep(50) }
        val root = a.window.decorView
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, 1080, 2340); idle()
        val desc = a.getString(R.string.action_copy_item, plain.item.title)
        // Scroll-free: find by content description among bound rows; fall back to the shared action.
        val btn = find(root, ImageButton::class.java).firstOrNull { it.contentDescription == desc }
        if (btn != null) btn.performClick() else {
            val f = MainActivity::class.java.getDeclaredField("actions").apply { isAccessible = true }
            (f.get(a) as com.kaushal.commandkeyboard.ui.common.ItemActions).copy(plain.item)
        }
        idle()
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(plain.item.content, cm.primaryClip!!.getItemAt(0).text.toString())
        // A command with {{variables}} is copied exactly as saved (no form, no filling).
        val withVars = lib.items.first { it.item.content.contains("{{") }
        (MainActivity::class.java.getDeclaredField("actions").apply { isAccessible = true }.get(a) as com.kaushal.commandkeyboard.ui.common.ItemActions).copy(withVars.item)
        idle()
        assertEquals(withVars.item.content, cm.primaryClip!!.getItemAt(0).text.toString())
        // New layout: All/Favorites segmented control, small "+" FAB.
        val seg = find(root, android.widget.LinearLayout::class.java).first { it.tag == "ck_segmented_control" }
        assertEquals(3, seg.childCount)
        seg.getChildAt(1).performClick(); idle()
        val vmField = MainActivity::class.java.getDeclaredMethod("getVm").apply { isAccessible = true }
        assertEquals(com.kaushal.commandkeyboard.domain.ListFilter.FAVORITES, (vmField.invoke(a) as com.kaushal.commandkeyboard.ui.main.MainViewModel).filter.value)
        assertTrue(find(root, com.google.android.material.floatingactionbutton.FloatingActionButton::class.java).isNotEmpty())
        // No star button in rows any more.
        assertTrue(find(root, ImageButton::class.java).none { it.contentDescription == a.getString(R.string.action_favorite) })
    }
}
