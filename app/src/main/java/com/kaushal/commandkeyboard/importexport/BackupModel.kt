package com.kaushal.commandkeyboard.importexport

/** Plain data used by backup/restore. Mirrors the Room entities but has no Android dependency. */
data class BackupCategory(val id: Long, val name: String, val sortOrder: Int, val isActive: Boolean)

data class BackupItem(
    val id: Long,
    val title: String,
    val content: String,
    val typeLabel: String,
    val categoryId: Long,
    val tags: String,
    val isFavorite: Boolean,
    val isSensitive: Boolean,
    val variablesEnabled: Boolean,
    val pressEnterAfterInsert: Boolean,
    val note: String,
    val createdAt: Long,
    val updatedAt: Long,
    val lastUsedAt: Long?,
    val useCount: Int,
    // Order, groups and pins (older backups do not have these; they restore as "no order, no group, not pinned").
    val customOrder: Int = 0,
    val groupId: String = "",
    val groupTitle: String = "",
    val groupPinned: Boolean = false,
    val isPinned: Boolean = false
)

data class BackupData(
    val schemaVersion: Int,
    val appVersion: String,
    val exportTimestamp: String,
    val categories: List<BackupCategory>,
    val items: List<BackupItem>,
    val settings: Map<String, String>
)

object BackupFormat {
    /** Version of the JSON backup format (independent from the Room schema version). */
    const val CURRENT_SCHEMA_VERSION = 1
}
