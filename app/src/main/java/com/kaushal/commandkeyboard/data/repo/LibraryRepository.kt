package com.kaushal.commandkeyboard.data.repo

import androidx.room.withTransaction
import com.kaushal.commandkeyboard.data.db.AppDatabase
import com.kaushal.commandkeyboard.data.db.CategoryEntity
import com.kaushal.commandkeyboard.data.db.ItemEntity
import com.kaushal.commandkeyboard.domain.DuplicateDetector
import com.kaushal.commandkeyboard.domain.ItemValidator
import com.kaushal.commandkeyboard.domain.Limits
import com.kaushal.commandkeyboard.domain.ValidationError
import com.kaushal.commandkeyboard.domain.charCount
import com.kaushal.commandkeyboard.importexport.BackupCategory
import com.kaushal.commandkeyboard.importexport.BackupCodec
import com.kaushal.commandkeyboard.importexport.BackupData
import com.kaushal.commandkeyboard.importexport.BackupFormat
import com.kaushal.commandkeyboard.importexport.BackupItem
import com.kaushal.commandkeyboard.importexport.ImportCandidate
import com.kaushal.commandkeyboard.search.Searchable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** What the editor submits. */
data class ItemDraft(
    val title: String,
    val content: String,
    val typeLabel: String,
    val categoryId: Long?,
    val tags: String,
    val isFavorite: Boolean,
    val isSensitive: Boolean,
    val variablesEnabled: Boolean,
    val pressEnterAfterInsert: Boolean,
    val note: String
)

/** An item joined with its category name, for lists and search. */
data class ItemRow(val item: ItemEntity, val categoryName: String, val categoryActive: Boolean) {
    fun searchable() = Searchable(
        item.id, item.title, item.content, item.tags, item.note, categoryName, item.useCount, item.lastUsedAt
    )
}

data class Library(val items: List<ItemRow>, val categories: List<CategoryEntity>) {
    fun countIn(categoryId: Long) = items.count { it.item.categoryId == categoryId }
    val favorites: List<ItemRow> get() = items.filter { it.item.isFavorite }
    val recent: List<ItemRow>
        get() = items.sortedByDescending { maxOf(it.item.lastUsedAt ?: 0L, it.item.updatedAt, it.item.createdAt) }
            .take(Limits.RECENT_COUNT)
}

sealed class SaveResult {
    data class Saved(val id: Long) : SaveResult()
    data class Invalid(val errors: List<ValidationError>) : SaveResult()
    data class Failed(val error: Throwable) : SaveResult()
}

class CategoryNameException(val reason: Reason) : Exception(reason.name) {
    enum class Reason { EMPTY, TOO_LONG, DUPLICATE }
}

class LibraryRepository(private val db: AppDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    private val items = db.itemDao()
    private val cats = db.categoryDao()

    fun observeLibrary(): Flow<Library> = combine(items.observeAll(), cats.observeAll()) { i, c -> join(i, c) }

    suspend fun loadLibrary(): Library = join(items.getAll(), cats.getAll())

    private fun join(i: List<ItemEntity>, c: List<CategoryEntity>): Library {
        val byId = c.associateBy { it.id }
        return Library(i.map { ItemRow(it, byId[it.categoryId]?.name ?: "", byId[it.categoryId]?.isActive ?: false) }, c)
    }

    suspend fun getItem(id: Long): ItemEntity? = items.getById(id)
    suspend fun getCategories(): List<CategoryEntity> = cats.getAll()

    // ---------- items ----------

    suspend fun validate(draft: ItemDraft): List<ValidationError> {
        val cat = draft.categoryId?.let { cats.getById(it) }
        return ItemValidator.validate(draft.title, draft.content, draft.tags, draft.note, cat?.id, cat?.isActive)
    }

    /**
     * Validation for an edit: an item may stay in its own (now inactive) category, but cannot be moved
     * into an inactive one.
     */
    private suspend fun validateFor(draft: ItemDraft, existing: ItemEntity?): List<ValidationError> {
        val errors = validate(draft).toMutableList()
        if (existing != null && draft.categoryId == existing.categoryId) errors.remove(ValidationError.CATEGORY_INACTIVE)
        return errors
    }

    suspend fun findDuplicate(content: String, excludeId: Long?): Long? =
        DuplicateDetector.findDuplicate(content, items.getAll().map { it.id to it.content }, excludeId)

    suspend fun create(draft: ItemDraft): SaveResult {
        val errors = validateFor(draft, null)
        if (errors.isNotEmpty()) return SaveResult.Invalid(errors)
        return try {
            val now = clock()
            val nextOrder = (items.getAll().maxOfOrNull { it.customOrder } ?: -1) + 1
            val id = items.insert(
                ItemEntity(
                    title = draft.title.trim(), content = draft.content, typeLabel = draft.typeLabel,
                    categoryId = draft.categoryId!!, tags = draft.tags.trim(), isFavorite = draft.isFavorite,
                    isSensitive = draft.isSensitive, variablesEnabled = draft.variablesEnabled,
                    pressEnterAfterInsert = draft.pressEnterAfterInsert, note = draft.note,
                    createdAt = now, updatedAt = now, customOrder = nextOrder
                )
            )
            SaveResult.Saved(id)
        } catch (t: Throwable) { SaveResult.Failed(t) }
    }

    /** Updates the same record. createdAt never changes; updatedAt always does. */
    suspend fun update(id: Long, draft: ItemDraft): SaveResult {
        val existing = items.getById(id) ?: return SaveResult.Failed(IllegalStateException("missing"))
        val errors = validateFor(draft, existing)
        if (errors.isNotEmpty()) return SaveResult.Invalid(errors)
        return try {
            val now = maxOf(clock(), existing.updatedAt + 1)
            val updated = existing.copy(
                title = draft.title.trim(), content = draft.content, typeLabel = draft.typeLabel,
                categoryId = draft.categoryId!!, tags = draft.tags.trim(), isFavorite = draft.isFavorite,
                isSensitive = draft.isSensitive, variablesEnabled = draft.variablesEnabled,
                pressEnterAfterInsert = draft.pressEnterAfterInsert, note = draft.note, updatedAt = now
            )
            if (items.update(updated) != 1) SaveResult.Failed(IllegalStateException("not updated")) else SaveResult.Saved(id)
        } catch (t: Throwable) { SaveResult.Failed(t) }
    }

    /** Deletes and returns the removed row so the caller can offer Undo. */
    suspend fun delete(id: Long): ItemEntity? {
        val existing = items.getById(id) ?: return null
        return if (items.deleteById(id) == 1) existing else null
    }

    /** Undo: puts the exact same record back, same id and timestamps. */
    suspend fun undoDelete(item: ItemEntity): Boolean = try { items.insert(item); true } catch (t: Throwable) { false }

    suspend fun duplicate(id: Long, titleSuffix: String): Long? {
        val src = items.getById(id) ?: return null
        val now = clock()
        val cat = cats.getById(src.categoryId)
        val targetCat = if (cat?.isActive == true) src.categoryId else fallbackActiveCategoryId() ?: return null
        val title = (src.title + titleSuffix).let { if (it.charCount() > Limits.TITLE_MAX) src.title else it }
        return items.insert(src.copy(id = 0, title = title, categoryId = targetCat, createdAt = now, updatedAt = now, lastUsedAt = null, useCount = 0))
    }


    /** Called only after the keyboard reports a successful commitText. */
    suspend fun recordSuccessfulUse(id: Long): Boolean = items.recordUse(id, clock()) == 1

    // ---------- categories ----------

    private suspend fun checkName(name: String, selfId: Long?) {
        val n = name.trim()
        if (n.isEmpty()) throw CategoryNameException(CategoryNameException.Reason.EMPTY)
        if (n.charCount() > Limits.CATEGORY_NAME_MAX) throw CategoryNameException(CategoryNameException.Reason.TOO_LONG)
        val other = cats.getByName(n)
        if (other != null && other.id != selfId) throw CategoryNameException(CategoryNameException.Reason.DUPLICATE)
    }

    suspend fun addCategory(name: String): Long {
        checkName(name, null)
        return cats.insert(CategoryEntity(name = name.trim(), sortOrder = cats.maxSortOrder() + 1, isActive = true))
    }

    suspend fun renameCategory(id: Long, name: String) {
        checkName(name, id)
        val c = cats.getById(id) ?: return
        cats.update(c.copy(name = name.trim()))
    }

    /** Deactivating never touches items: they stay in the category and keep working. */
    suspend fun setCategoryActive(id: Long, active: Boolean) {
        val c = cats.getById(id) ?: return
        cats.update(c.copy(isActive = active))
    }

    suspend fun moveCategory(id: Long, delta: Int) = db.withTransaction {
        val list = cats.getAll().toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        val target = idx + delta
        if (idx < 0 || target !in list.indices) return@withTransaction
        val moved = list.removeAt(idx); list.add(target, moved)
        cats.updateAll(list.mapIndexed { i, c -> c.copy(sortOrder = i) })
    }

    private suspend fun fallbackActiveCategoryId(): Long? {
        val all = cats.getAll()
        return (all.firstOrNull { it.name == DEFAULT_OTHER && it.isActive } ?: all.firstOrNull { it.isActive })?.id
    }

    suspend fun seedDefaultCategoriesIfEmpty() {
        if (cats.getAll().isNotEmpty()) return
        db.withTransaction {
            if (cats.getAll().isEmpty()) cats.insertAll(DEFAULT_CATEGORIES.mapIndexed { i, n -> CategoryEntity(name = n, sortOrder = i) })
        }
    }

    // ---------- starter content ----------

    suspend fun addStarterItems(exampleNote: String): Int = db.withTransaction {
        seedDefaultCategoriesIfEmpty()
        val byName = cats.getAll().associateBy { it.name }
        val now = clock()
        val list = STARTER.map { (title, content, cat) ->
            val c = byName[cat]?.takeIf { it.isActive } ?: byName.values.first { it.isActive }
            ItemEntity(title = title, content = content, categoryId = c.id, tags = "example", note = exampleNote,
                createdAt = now, updatedAt = now)
        }
        items.insertAll(list).size
    }

    // ---------- import (adds new items) ----------

    /**
     * Adds accepted candidates as new items in ONE transaction. Unknown categories are created when
     * [createMissingCategories] is true, otherwise those items go to "Other" (or the first active category).
     * Inactive categories are never assigned; such items go to the fallback too.
     */
    suspend fun importCandidates(candidates: List<ImportCandidate>, createMissingCategories: Boolean): Int = db.withTransaction {
        seedDefaultCategoriesIfEmpty()
        val now = clock()
        val byName = cats.getAll().associateBy { it.name }.toMutableMap()
        if (createMissingCategories) {
            var order = cats.maxSortOrder() + 1
            candidates.mapNotNull { it.categoryName }.distinct().filter { it !in byName }.forEach { n ->
                val id = cats.insert(CategoryEntity(name = n, sortOrder = order++))
                byName[n] = CategoryEntity(id, n, order - 1, true)
            }
        }
        val fallback = fallbackActiveCategoryId() ?: throw IllegalStateException("no active category")
        val list = candidates.map { c ->
            val cat = c.categoryName?.let { byName[it] }?.takeIf { it.isActive }?.id ?: fallback
            ItemEntity(
                title = c.title, content = c.content, typeLabel = c.typeLabel, categoryId = cat, tags = c.tags,
                isFavorite = c.favorite, isSensitive = c.isSensitive, variablesEnabled = c.variablesEnabled,
                pressEnterAfterInsert = c.pressEnterAfterInsert, note = c.note, createdAt = now, updatedAt = now
            )
        }
        items.insertAll(list).size
    }

    // ---------- backup / restore ----------

    suspend fun exportBackup(appVersion: String, settings: Map<String, String>): BackupData {
        val c = cats.getAll(); val i = items.getAll()
        return BackupData(
            schemaVersion = BackupFormat.CURRENT_SCHEMA_VERSION, appVersion = appVersion,
            exportTimestamp = BackupCodec.timestampNow(),
            categories = c.map { BackupCategory(it.id, it.name, it.sortOrder, it.isActive) },
            items = i.map {
                BackupItem(it.id, it.title, it.content, it.typeLabel, it.categoryId, it.tags, it.isFavorite,
                    it.isSensitive, it.variablesEnabled, it.pressEnterAfterInsert, it.note, it.createdAt,
                    it.updatedAt, it.lastUsedAt, it.useCount,
                    customOrder = it.customOrder, groupId = it.groupId, groupTitle = it.groupTitle,
                    groupPinned = it.groupPinned, isPinned = it.isPinned)
            },
            settings = settings
        )
    }

    /**
     * Replaces everything in ONE transaction. If any step throws, Room rolls back and the existing
     * data stays exactly as it was. [beforeCommitHook] exists for tests that simulate a mid-way failure.
     */
    suspend fun replaceAll(data: BackupData, beforeCommitHook: (() -> Unit)? = null) = db.withTransaction {
        items.deleteAll()
        cats.deleteAll()
        cats.insertAll(data.categories.map { CategoryEntity(it.id, it.name, it.sortOrder, it.isActive) })
        items.insertAll(data.items.map {
            ItemEntity(it.id, it.title, it.content, it.typeLabel, it.categoryId, it.tags, it.isFavorite,
                it.isSensitive, it.variablesEnabled, it.pressEnterAfterInsert, it.note, it.createdAt,
                it.updatedAt, it.lastUsedAt, it.useCount,
                customOrder = it.customOrder, groupId = it.groupId, groupTitle = it.groupTitle,
                groupPinned = it.groupPinned, isPinned = it.isPinned)
        })
        beforeCommitHook?.invoke()
    }

    /** Erase all my data: removes every item and category, then puts the default categories back. */
    suspend fun eraseAll() = db.withTransaction {
        items.deleteAll()
        cats.deleteAll()
        cats.insertAll(DEFAULT_CATEGORIES.mapIndexed { i, n -> CategoryEntity(name = n, sortOrder = i) })
    }

    companion object {
        const val DEFAULT_OTHER = "Other"
        val DEFAULT_CATEGORIES = listOf(
            "GitHub", "Firebase", "Termux", "Git", "HTML", "CSS", "JavaScript", "JSON", "AI Prompts", "Messages", DEFAULT_OTHER
        )
        /** Optional examples, offered (never forced) on first run. Title, content, category. */
        val STARTER = listOf(
            Triple("git status", "git status", "Git"),
            Triple("git add + commit + push", "git add . && git commit -m \"{{commit_message}}\" && git push origin {{branch|main}}", "Git"),
            Triple("firebase deploy hosting", "firebase deploy --only hosting", "Firebase"),
            Triple("firebase login", "firebase login", "Firebase"),
            Triple("firebase projects:list", "firebase projects:list", "Firebase"),
            Triple("zip folder", "zip -r {{name}}.zip {{folder}}", "Termux"),
            Triple("list zip contents", "unzip -l {{file}}", "Termux"),
            Triple("backup project folder", "cp -r {{project}} {{project}}-backup-{{date}}", "Termux")
        )
    }

    suspend fun setFavorite(id: Long, favorite: Boolean) { items.setFavorite(id, favorite) }

    suspend fun saveOrderAndGroups(orderedItems: List<ItemEntity>) = db.withTransaction { writeOrdered(orderedItems) }

    private suspend fun writeOrdered(orderedItems: List<ItemEntity>) {
        val counts = orderedItems.filter { it.groupId.isNotBlank() }.groupingBy { it.groupId }.eachCount()
        val normalized = orderedItems.mapIndexed { idx, item ->
            val validGroup = item.groupId.isNotBlank() && (counts[item.groupId] ?: 0) >= 2
            item.copy(
                customOrder = idx,
                groupId = if (validGroup) item.groupId else "",
                groupTitle = if (validGroup) item.groupTitle else "",
                groupPinned = if (validGroup) item.groupPinned else false,
                // A group that dissolved (fewer than 2 members) keeps its pin on the remaining command.
                isPinned = if (validGroup) false else (item.isPinned || (item.groupId.isNotBlank() && item.groupPinned))
            )
        }
        items.updateAll(normalized)
    }

    private fun isPinnedEntity(e: ItemEntity) = e.isPinned || (e.groupId.isNotBlank() && e.groupPinned)

    private suspend fun allInCustomOrder(): List<ItemEntity> =
        items.getAll().sortedWith(compareBy<ItemEntity> { it.customOrder }.thenBy { it.id })

    /** Pinned things first (in their order); something newly pinned goes to the end of the pinned part. */
    private fun rezone(list: List<ItemEntity>, moved: Set<Long>): List<ItemEntity> {
        val pinnedOld = list.filter { isPinnedEntity(it) && it.id !in moved }
        val movedPinned = list.filter { isPinnedEntity(it) && it.id in moved }
        val movedUnpinned = list.filter { !isPinnedEntity(it) && it.id in moved }
        val restUnpinned = list.filter { !isPinnedEntity(it) && it.id !in moved }
        return (pinnedOld + movedPinned + movedUnpinned + restUnpinned).mapIndexed { i, e -> e.copy(customOrder = i) }
    }

    suspend fun setItemPinned(id: Long, pinned: Boolean) = db.withTransaction {
        val updated = allInCustomOrder().map { if (it.id == id && it.groupId.isBlank()) it.copy(isPinned = pinned) else it }
        items.updateAll(rezone(updated, setOf(id)))
    }

    /** Moves one command to another (active) category. */
    suspend fun setItemCategory(itemId: Long, categoryId: Long): Boolean = db.withTransaction {
        val item = items.getById(itemId) ?: return@withTransaction false
        val cat = cats.getById(categoryId) ?: return@withTransaction false
        if (!cat.isActive) return@withTransaction false
        items.update(item.copy(categoryId = categoryId, updatedAt = clock()))
        true
    }

    /**
     * Deletes a category. Its commands are moved to [moveToCategoryId], or deleted with it when that is null.
     * "Other" and the last remaining category can never be deleted. Returns false when nothing was changed.
     */
    suspend fun deleteCategory(id: Long, moveToCategoryId: Long?): Boolean = db.withTransaction {
        val cat = cats.getById(id) ?: return@withTransaction false
        if (cat.name == DEFAULT_OTHER) return@withTransaction false
        if (cats.getAll().size <= 1) return@withTransaction false
        val inCat = items.getAll().filter { it.categoryId == id }
        if (moveToCategoryId != null) {
            if (moveToCategoryId == id || cats.getById(moveToCategoryId) == null) return@withTransaction false
            if (inCat.isNotEmpty()) items.updateAll(inCat.map { it.copy(categoryId = moveToCategoryId) })
        } else {
            inCat.map { it.id }.chunked(500).forEach { items.deleteByIds(it) }
        }
        cats.deleteById(id)
        writeOrdered(allInCustomOrder())   // a group left with one command dissolves, its pin is kept
        true
    }

    suspend fun renameGroup(groupId: String, newTitle: String) = db.withTransaction {
        val clean = newTitle.trim().ifEmpty { "Group" }
        val updated = items.getAll().filter { it.groupId == groupId }.map { it.copy(groupTitle = clean) }
        if (updated.isNotEmpty()) items.updateAll(updated)
    }

    suspend fun setGroupPinned(groupId: String, pinned: Boolean) = db.withTransaction {
        val updated = allInCustomOrder().map { if (it.groupId == groupId) it.copy(groupPinned = pinned) else it }
        val moved = updated.filter { it.groupId == groupId }.map { it.id }.toSet()
        if (moved.isNotEmpty()) items.updateAll(rezone(updated, moved))
    }


    suspend fun saveCategoryOrder(orderedIds: List<Long>) = db.withTransaction {
        val current = cats.getAll().associateBy { it.id }
        orderedIds.forEachIndexed { idx, id ->
            current[id]?.let { cat ->
                if (cat.sortOrder != idx) cats.update(cat.copy(sortOrder = idx))
            }
        }
    }

}
