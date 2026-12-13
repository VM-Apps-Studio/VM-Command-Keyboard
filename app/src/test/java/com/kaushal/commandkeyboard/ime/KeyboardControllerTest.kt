package com.kaushal.commandkeyboard.ime

import com.kaushal.commandkeyboard.data.db.ItemEntity
import com.kaushal.commandkeyboard.data.repo.ItemRow
import com.kaushal.commandkeyboard.domain.MultilineMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class KeyboardControllerTest {
    private val now = LocalDateTime.of(2026, 12, 6, 10, 0)
    private fun row(content: String, enter: Boolean = false, vars: Boolean = true, id: Long = 1) =
        ItemRow(ItemEntity(id = id, title = "t", content = content, categoryId = 1, createdAt = 0, updatedAt = 0,
            pressEnterAfterInsert = enter, variablesEnabled = vars), "Git", true)

    /** Fake target that records every call: used to prove typed keys never reach the app. */
    class RecordingTarget : TargetField {
        val calls = mutableListOf<String>()
        var commitResult = true
        override fun commitText(text: String): Boolean { calls += "commit:$text"; return commitResult }
        override fun sendEnter(): Boolean { calls += "enter"; return true }
    }

    @Test fun typingInSearchNeverLeaks() {
        val target = RecordingTarget()
        val c = KeyboardController { now }
        c.onStart(isPassword = false)
        c.openSearch()
        "git".forEach { c.onKey(Key.Char(it)) }
        c.onKey(Key.Space); c.onKey(Key.Char('p')); c.onKey(Key.Backspace); c.onKey(Key.Done)
        assertEquals("git ", c.search)
        assertTrue(target.calls.isEmpty())
    }

    @Test fun fillPanelAsksOnceBlocksWhileEmptyThenInserts() {
        val c = KeyboardController { now }
        c.onStart(false)
        val r = row("git commit -m \"{{commit_message}}\" && git push origin {{branch|main}} {{commit_message}}")
        assertEquals(Action.None, c.tapItem(r, MultilineMode.AS_SAVED, true))
        assertEquals(Panel.FILL, c.panel)
        assertEquals(listOf("commit_message", "branch"), c.fillValues.keys.toList())
        assertEquals("main", c.fillValues["branch"])
        assertEquals(listOf("commit_message"), c.missingRequired())
        assertEquals(Action.None, c.confirmFill(MultilineMode.AS_SAVED, true))
        "fix".forEach { c.onKey(Key.Char(it)) }
        val a = c.confirmFill(MultilineMode.AS_SAVED, true) as Action.Insert
        assertEquals("git commit -m \"fix\" && git push origin main fix", a.text)
        c.afterInsert()
        assertTrue(c.fillValues.isEmpty())
        assertEquals(Panel.LIBRARY, c.panel)
    }

    @Test fun shiftUppercasesOnce() {
        val c = KeyboardController { now }
        c.onStart(false); c.openSearch()
        c.onKey(Key.Shift); c.onKey(Key.Char('a')); c.onKey(Key.Char('b'))
        assertEquals("Ab", c.search)
    }

    @Test fun variablesDisabledIsLiteral() {
        val c = KeyboardController { now }
        val a = c.tapItem(row("{{x}} {{date}}", vars = false), MultilineMode.AS_SAVED, true) as Action.Insert
        assertEquals("{{x}} {{date}}", a.text)
    }

    @Test fun reservedResolvedWithoutAsking() {
        val c = KeyboardController { now }
        val a = c.tapItem(row("b-{{date}}"), MultilineMode.AS_SAVED, true) as Action.Insert
        assertEquals("b-06/12/2026", a.text)
    }

    @Test fun multilineCaveatShownFirstTimeAndJoinMode() {
        val c = KeyboardController { now }
        c.onStart(false)
        assertEquals(Action.None, c.tapItem(row("a\nb"), MultilineMode.AS_SAVED, caveatAlreadyShown = false))
        assertEquals(Panel.CAVEAT, c.panel)
        assertEquals("a\nb", (c.acceptCaveat() as Action.Insert).text)
        val joined = c.tapItem(row("a\nb"), MultilineMode.SINGLE_LINE, caveatAlreadyShown = false) as Action.Insert
        assertEquals("a b", joined.text)
    }

    @Test fun passwordFieldHidesLibraryUntilShowAnyway() {
        val c = KeyboardController { now }
        c.onStart(isPassword = true)
        assertEquals(Panel.PASSWORD_NOTICE, c.panel)
        c.showAnyway()
        assertEquals(Panel.LIBRARY, c.panel)
    }

    @Test fun hideClearsEverything() {
        val c = KeyboardController { now }
        c.onStart(false); c.openSearch(); c.onKey(Key.Char('x'))
        c.tapItem(row("{{a}}"), MultilineMode.AS_SAVED, true); c.onKey(Key.Char('s'))
        c.onHide()
        assertEquals("", c.search); assertTrue(c.fillValues.isEmpty()); assertEquals(Panel.LIBRARY, c.panel)
    }

    // ---------------- InsertEngine ----------------
    private val key = FieldKey("com.app", 5, 1, 3)

    @Test fun insertCommitsThenEnterOnlyAfterSuccess() {
        val t = RecordingTarget()
        val e = InsertEngine { TargetSnapshot(t, key) }
        assertEquals(InsertOutcome.Inserted(EnterResult.DELIVERED), e.insert("ls\nx", true, key))
        assertEquals(listOf("commit:ls\nx", "enter"), t.calls)
    }

    @Test fun noEnterUnlessRequested() {
        val t = RecordingTarget()
        assertEquals(InsertOutcome.Inserted(EnterResult.NOT_REQUESTED), InsertEngine { TargetSnapshot(t, key) }.insert("a", false, key))
        assertEquals(listOf("commit:a"), t.calls)
    }

    @Test fun failedCommitNeverSendsEnter() {
        val t = RecordingTarget().apply { commitResult = false }
        assertEquals(InsertOutcome.CommitFailed, InsertEngine { TargetSnapshot(t, key) }.insert("a", true, key))
        assertEquals(listOf("commit:a"), t.calls)
    }

    @Test fun noConnectionOrChangedFieldCancelsSafely() {
        val t = RecordingTarget()
        assertEquals(InsertOutcome.NoConnection, InsertEngine { null }.insert("a", true, key))
        assertEquals(InsertOutcome.FieldChanged, InsertEngine { TargetSnapshot(t, key.copy(generation = 4)) }.insert("a", true, key))
        assertTrue(t.calls.isEmpty())
    }

    @Test fun connectionFetchedFreshEachInsert() {
        var fetches = 0
        val t = RecordingTarget()
        val e = InsertEngine { fetches++; TargetSnapshot(t, key) }
        e.insert("a", false, key); e.insert("b", false, key)
        assertEquals(2, fetches)
    }
}
