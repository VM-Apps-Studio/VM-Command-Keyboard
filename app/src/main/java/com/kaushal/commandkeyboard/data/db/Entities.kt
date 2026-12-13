package com.kaushal.commandkeyboard.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "categories",
    indices = [Index(value = ["name"], unique = true), Index(value = ["sortOrder"])]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sortOrder: Int,
    val isActive: Boolean = true
)

@Entity(
    tableName = "items",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["categoryId"]),
        Index(value = ["title"]),
        Index(value = ["lastUsedAt"]),
        Index(value = ["isFavorite"])
    ]
)
data class ItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    /** Label only: COMMAND, TEXT, CODE, PROMPT. No behavioural difference. */
    val typeLabel: String = "COMMAND",
    val categoryId: Long,
    /** Comma-separated tags, optional. */
    val tags: String = "",
    val isFavorite: Boolean = false,
    /** Masked in lists and previews; keyboard shows only the title. Added in schema v2. */
    @ColumnInfo(defaultValue = "0") val isSensitive: Boolean = false,
    val variablesEnabled: Boolean = true,
    /** Sends a real Enter key event after a successful insert. Added in schema v2. */
    @ColumnInfo(defaultValue = "0") val pressEnterAfterInsert: Boolean = false,
    val note: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    val lastUsedAt: Long? = null,
    @ColumnInfo(defaultValue = "0") val useCount: Int = 0
)
