package com.kaushal.commandkeyboard.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kaushal.commandkeyboard.data.db.AppDatabase
import com.kaushal.commandkeyboard.data.repo.ItemDraft
import com.kaushal.commandkeyboard.data.repo.LibraryRepository
import com.kaushal.commandkeyboard.data.repo.SaveResult
import com.kaushal.commandkeyboard.domain.LibraryFilter
import com.kaushal.commandkeyboard.domain.ListFilter
import com.kaushal.commandkeyboard.domain.SortOrder
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PinAndGroupTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: LibraryRepository

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = LibraryRepository(db) { 1_000L }
        repo.seedDefaultCategoriesIfEmpty()
    }

    @After fun tearDown() { db.close() }

    private suspend fun add(title: String): Long {
        val cat = repo.getCategories().first { it.name == "Git" }.id
        val d = ItemDraft(title, "content of $title", "COMMAND", cat, "", false, false, true, false, "")
        return (repo.create(d) as SaveResult.Saved).id
    }

    private suspend fun titles(sort: SortOrder): List<String> {
        val lib = repo.loadLibrary()
        return LibraryFilter.apply(lib, "", ListFilter.ALL, null, sort, false).map { it.item.title }
    }

    @Test fun newItemsGoToTheEndOfCustomOrder() = runBlocking {
        add("b"); add("a"); add("c")
        assertEquals(listOf("b", "a", "c"), titles(SortOrder.CUSTOM))
    }

    @Test fun pinnedItemsStayOnTopWhateverTheSort() = runBlocking {
        add("a"); add("b"); val c = add("c"); val d = add("d")
        repo.setItemPinned(c, true)
        repo.setItemPinned(d, true)
        assertEquals(listOf("c", "d", "a", "b"), titles(SortOrder.TITLE_AZ))
        assertEquals(listOf("c", "d", "a", "b"), titles(SortOrder.CUSTOM))
        repo.setItemPinned(c, false)
        assertEquals(listOf("d", "a", "b", "c"), titles(SortOrder.TITLE_AZ))
    }

    @Test fun pinnedGroupMovesAsOneAndKeepsTheirOrder() = runBlocking {
        val a = add("a"); val b = add("b"); add("c"); val d = add("d")
        val items = repo.loadLibrary().items.map { it.item }.sortedBy { it.customOrder }
        val grouped = items.map {
            if (it.id == a || it.id == d) it.copy(groupId = "g1", groupTitle = "Pair") else it
        }
        repo.saveOrderAndGroups(grouped)
        repo.setGroupPinned("g1", true)
        repo.setItemPinned(b, true)
        val order = titles(SortOrder.TITLE_AZ)
        assertEquals(listOf("a", "d", "b", "c"), order)
        val lib = repo.loadLibrary().items.map { it.item }
        assertTrue(lib.filter { it.groupId == "g1" }.all { it.groupPinned })
        assertFalse(lib.first { it.id == b }.groupPinned)
    }

    @Test fun dissolvedGroupKeepsItsPinOnTheLastCommand() = runBlocking {
        val a = add("a"); val b = add("b")
        val items = repo.loadLibrary().items.map { it.item }.sortedBy { it.customOrder }
        repo.saveOrderAndGroups(items.map { it.copy(groupId = "g", groupTitle = "G", groupPinned = true) })
        // take "a" out of the group: only "b" is left, so the group disappears
        repo.saveOrderAndGroups(repo.loadLibrary().items.map { it.item }.sortedBy { it.customOrder }
            .map { if (it.id == a) it.copy(groupId = "", groupTitle = "", groupPinned = false, isPinned = true) else it })
        val after = repo.loadLibrary().items.map { it.item }
        assertTrue(after.first { it.id == b }.isPinned)
        assertEquals("", after.first { it.id == b }.groupId)
        assertTrue(after.first { it.id == a }.isPinned)
    }

    private suspend fun addIn(title: String, categoryId: Long): Long {
        val d = ItemDraft(title, "content of $title", "COMMAND", categoryId, "", false, false, true, false, "")
        return (repo.create(d) as SaveResult.Saved).id
    }

    @Test fun deletingACategoryCanMoveItsCommands() = runBlocking {
        val cats = repo.getCategories()
        val git = cats.first { it.name == "Git" }
        val other = cats.first { it.name == "Other" }
        val a = addIn("a", git.id)
        assertTrue(repo.deleteCategory(git.id, other.id))
        assertEquals(other.id, repo.getItem(a)!!.categoryId)
        assertTrue(repo.getCategories().none { it.name == "Git" })
    }

    @Test fun deletingACategoryCanDeleteItsCommandsToo() = runBlocking {
        val tempId = repo.addCategory("Temp")
        val a = addIn("a", tempId)
        val keep = add("keep")
        assertTrue(repo.deleteCategory(tempId, null))
        assertEquals(null, repo.getItem(a))
        assertTrue(repo.getItem(keep) != null)
        assertTrue(repo.getCategories().none { it.name == "Temp" })
    }

    @Test fun otherCategoryCannotBeDeleted() = runBlocking {
        val other = repo.getCategories().first { it.name == "Other" }
        assertFalse(repo.deleteCategory(other.id, null))
        assertTrue(repo.getCategories().any { it.name == "Other" })
    }

    @Test fun commandMovesToAnotherActiveCategoryOnly() = runBlocking {
        val cats = repo.getCategories()
        val firebase = cats.first { it.name == "Firebase" }
        val a = add("a")
        assertTrue(repo.setItemCategory(a, firebase.id))
        assertEquals(firebase.id, repo.getItem(a)!!.categoryId)
        repo.setCategoryActive(firebase.id, false)
        val termux = cats.first { it.name == "Termux" }
        repo.setCategoryActive(termux.id, false)
        assertFalse(repo.setItemCategory(a, termux.id))
    }
}
