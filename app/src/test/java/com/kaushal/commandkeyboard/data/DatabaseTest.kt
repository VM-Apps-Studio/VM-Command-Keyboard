package com.kaushal.commandkeyboard.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.kaushal.commandkeyboard.data.db.AppDatabase
import com.kaushal.commandkeyboard.data.db.Migrations
import com.kaushal.commandkeyboard.data.repo.ItemDraft
import com.kaushal.commandkeyboard.data.repo.LibraryRepository
import com.kaushal.commandkeyboard.data.repo.SaveResult
import com.kaushal.commandkeyboard.domain.LibraryFilter
import com.kaushal.commandkeyboard.domain.ListFilter
import com.kaushal.commandkeyboard.domain.SortOrder
import com.kaushal.commandkeyboard.domain.ValidationError
import com.kaushal.commandkeyboard.importexport.BackupCodec
import com.kaushal.commandkeyboard.importexport.RestoreValidation
import com.kaushal.commandkeyboard.importexport.TextImport
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DatabaseTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: LibraryRepository
    private var clock = 1_000L

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = LibraryRepository(db) { clock }
        repo.seedDefaultCategoriesIfEmpty()
    }

    @After fun tearDown() { db.close() }

    private suspend fun gitId() = repo.getCategories().first { it.name == "Git" }.id
    private fun draft(title: String, content: String, cat: Long?) =
        ItemDraft(title, content, "COMMAND", cat, "", false, false, true, false, "")

    @Test fun crudAndTimestamps() = runBlocking {
        val id = (repo.create(draft("status", "git status", gitId())) as SaveResult.Saved).id
        val created = repo.getItem(id)!!
        assertEquals(1_000L, created.createdAt)
        clock = 5_000
        repo.update(id, draft("status 2", "git status -s", gitId()))
        val updated = repo.getItem(id)!!
        assertEquals(id, updated.id)
        assertEquals(1_000L, updated.createdAt)
        assertEquals(5_000L, updated.updatedAt)
        assertEquals("git status -s", updated.content)
        assertEquals(1, db.itemDao().count())
        assertNotNull(repo.delete(id))
        assertNull(repo.getItem(id))
    }

    @Test fun validationBlocksSave() = runBlocking {
        val r = repo.create(draft("", "x", gitId())) as SaveResult.Invalid
        assertTrue(ValidationError.TITLE_EMPTY in r.errors)
        assertEquals(0, db.itemDao().count())
    }

    @Test fun hindiAndLineBreaksByteForByte() = runBlocking {
        val content = "नमस्ते दुनिया\r\n\tपंक्ति  दो \n\n😀 {{x}}\n"
        val id = (repo.create(draft("हिंदी", content, gitId())) as SaveResult.Saved).id
        assertArrayEquals(content.toByteArray(Charsets.UTF_8), repo.getItem(id)!!.content.toByteArray(Charsets.UTF_8))
    }

    @Test fun usageOnlyAfterRecordedSuccess() = runBlocking {
        val id = (repo.create(draft("a", "b", gitId())) as SaveResult.Saved).id
        assertEquals(0, repo.getItem(id)!!.useCount)
        assertNull(repo.getItem(id)!!.lastUsedAt)
        clock = 9_000
        assertTrue(repo.recordSuccessfulUse(id))
        assertEquals(1, repo.getItem(id)!!.useCount)
        assertEquals(9_000L, repo.getItem(id)!!.lastUsedAt)
    }

    @Test fun categoryDeactivationKeepsItemsAndBlocksNewOnes() = runBlocking {
        val git = gitId()
        val id = (repo.create(draft("a", "b", git)) as SaveResult.Saved).id
        repo.setCategoryActive(git, false)
        assertNotNull(repo.getItem(id))
        assertEquals(git, repo.getItem(id)!!.categoryId)
        val r = repo.create(draft("c", "d", git)) as SaveResult.Invalid
        assertTrue(ValidationError.CATEGORY_INACTIVE in r.errors)
        // Editing the existing item while it stays in its (inactive) category still works.
        assertTrue(repo.update(id, draft("a2", "b", git)) is SaveResult.Saved)
        assertEquals(1, repo.loadLibrary().countIn(git))
    }

    @Test fun duplicateDetectionAndUndoDelete() = runBlocking {
        val id = (repo.create(draft("a", "git status\n", gitId())) as SaveResult.Saved).id
        assertEquals(id, repo.findDuplicate("  git status ", null))
        assertNull(repo.findDuplicate("git status", id))
        val deleted = repo.delete(id)!!
        assertNull(repo.getItem(id))
        assertTrue(repo.undoDelete(deleted))
        assertEquals(deleted, repo.getItem(id))
    }

    @Test fun thousandItemsSearchThenDelete() = runBlocking {
        val git = gitId()
        val ids = db.itemDao().insertAll((1..1000).map {
            com.kaushal.commandkeyboard.data.db.ItemEntity(title = "cmd $it", content = "echo $it", categoryId = git, createdAt = 1, updatedAt = 1)
        })
        val lib = repo.loadLibrary()
        val t0 = System.nanoTime()
        val rows = LibraryFilter.apply(lib, "echo 10", ListFilter.ALL, null, SortOrder.RECENTLY_USED, true)
        println("FILTER_1000_MS=" + (System.nanoTime() - t0) / 1_000_000)
        assertEquals(12, rows.size) // 10, 100..109, 1000
        assertEquals(1000, LibraryFilter.apply(lib, "", ListFilter.ALL, null, SortOrder.TITLE_AZ, true).size)
        db.itemDao().deleteByIds(ids)
        assertEquals(0, db.itemDao().count())
    }

    @Test fun restoreFailureMidwayLeavesDataUnchanged() = runBlocking {
        repo.create(draft("keep me", "original", gitId()))
        val before = repo.loadLibrary()
        val backup = repo.exportBackup("1", emptyMap()).let { b ->
            b.copy(items = b.items.map { it.copy(title = "changed") })
        }
        try {
            repo.replaceAll(backup) { throw IllegalStateException("simulated failure") }
        } catch (e: IllegalStateException) { }
        val after = repo.loadLibrary()
        assertEquals(before.items, after.items)
        assertEquals(before.categories, after.categories)
    }

    @Test fun exportEraseRestoreMatches() = runBlocking {
        repo.create(draft("a", "नमस्ते\n{{x|y}}", gitId()))
        repo.create(draft("b", "two", gitId()))
        val json = BackupCodec.encode(repo.exportBackup("1", mapOf("language" to "hi")))
        val before = repo.loadLibrary()
        repo.eraseAll()
        assertEquals(0, db.itemDao().count())
        val v = BackupCodec.validate(json.toByteArray()) as RestoreValidation.Valid
        assertEquals(2, v.data.items.size)
        repo.replaceAll(v.data)
        val after = repo.loadLibrary()
        assertEquals(before.items, after.items)
        assertEquals(before.categories, after.categories)
    }

    @Test fun importCreatesCategoriesInOneTransaction() = runBlocking {
        val r = TextImport.parseCsv("title,content,category\na,b,NewCat\nc,d,Git\ne,f,\n")
        assertEquals(3, repo.importCandidates(r.accepted, createMissingCategories = true))
        val lib = repo.loadLibrary()
        assertTrue(lib.categories.any { it.name == "NewCat" })
        assertEquals("Other", lib.items.first { it.item.title == "e" }.categoryName)
    }

    @Test fun importWithoutCreatingUsesOther() = runBlocking {
        val r = TextImport.parseCsv("title,content,category\na,b,NewCat\n")
        repo.importCandidates(r.accepted, createMissingCategories = false)
        val lib = repo.loadLibrary()
        assertFalse(lib.categories.any { it.name == "NewCat" })
        assertEquals("Other", lib.items.single().categoryName)
    }

    @Test fun migration1To2KeepsData() {
        val name = "migration-test.db"
        helper.createDatabase(name, 1).apply {
            execSQL("INSERT INTO categories (id, name, sortOrder, isActive) VALUES (1, 'Git', 0, 1)")
            execSQL("INSERT INTO items (id, title, content, typeLabel, categoryId, tags, isFavorite, variablesEnabled, note, createdAt, updatedAt, lastUsedAt, useCount) " +
                "VALUES (7, 'नमस्ते', 'git status\n', 'COMMAND', 1, '', 1, 1, '', 10, 20, NULL, 2)")
            close()
        }
        val migrated = helper.runMigrationsAndValidate(name, 2, true, Migrations.MIGRATION_1_2)
        migrated.query("SELECT title, content, isSensitive, pressEnterAfterInsert, useCount, createdAt FROM items WHERE id = 7").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("नमस्ते", c.getString(0))
            assertEquals("git status\n", c.getString(1))
            assertEquals(0, c.getInt(2)); assertEquals(0, c.getInt(3)); assertEquals(2, c.getInt(4)); assertEquals(10L, c.getLong(5))
        }
        migrated.close()
    }
}
