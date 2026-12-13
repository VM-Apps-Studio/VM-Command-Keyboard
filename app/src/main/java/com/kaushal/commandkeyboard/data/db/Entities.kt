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
    val typeLabel: String = "COMMAND",
    val categoryId: Long,
    val tags: String = "",
    val isFavorite: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isSensitive: Boolean = false,
    val variablesEnabled: Boolean = true,
    @ColumnInfo(defaultValue = "0") val pressEnterAfterInsert: Boolean = false,
    val note: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    val lastUsedAt: Long? = null,
    @ColumnInfo(defaultValue = "0") val useCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val customOrder: Int = 0,
    @ColumnInfo(defaultValue = "") val groupId: String = "",
    @ColumnInfo(defaultValue = "") val groupTitle: String = "",
    @ColumnInfo(defaultValue = "0") val groupPinned: Boolean = false,
    /** A single command pinned to the top of Home and Library (groups use [groupPinned]). */
    @ColumnInfo(defaultValue = "0") val isPinned: Boolean = false
)
