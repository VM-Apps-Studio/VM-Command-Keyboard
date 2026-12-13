package com.kaushal.commandkeyboard.domain

import com.kaushal.commandkeyboard.data.repo.ItemRow
import com.kaushal.commandkeyboard.data.repo.Library
import com.kaushal.commandkeyboard.search.SearchRanker
import java.util.Locale

enum class ListFilter { ALL, FAVORITES, RECENT }
enum class SortOrder { CUSTOM, TITLE_AZ, RECENTLY_USED, MOST_USED, RECENTLY_UPDATED }

object LibraryFilter {
    fun apply(
        library: Library,
        query: String,
        filter: ListFilter,
        categoryId: Long?,
        sort: SortOrder,
        favoritesFirst: Boolean
    ): List<ItemRow> {
        var rows: List<ItemRow> = when (filter) {
            ListFilter.ALL -> library.items
            ListFilter.FAVORITES -> library.favorites
            ListFilter.RECENT -> library.recent
        }
        if (categoryId != null) rows = rows.filter { it.item.categoryId == categoryId }
        if (query.isNotBlank()) return SearchRanker.search(rows, query) { it.searchable() }
        if (filter == ListFilter.RECENT) return rows
        val base: Comparator<ItemRow> = when (sort) {
            SortOrder.CUSTOM -> compareBy<ItemRow> { it.item.customOrder }.thenBy { it.item.id }
            SortOrder.TITLE_AZ -> compareBy { it.item.title.lowercase(Locale.ROOT) }
            SortOrder.RECENTLY_USED -> compareByDescending<ItemRow> { it.item.lastUsedAt ?: Long.MIN_VALUE }
                .thenBy { it.item.title.lowercase(Locale.ROOT) }
            SortOrder.MOST_USED -> compareByDescending<ItemRow> { it.item.useCount }
                .thenBy { it.item.title.lowercase(Locale.ROOT) }
            SortOrder.RECENTLY_UPDATED -> compareByDescending { it.item.updatedAt }
        }
        val cmp = if (favoritesFirst && sort != SortOrder.CUSTOM) compareByDescending<ItemRow> { it.item.isFavorite }.then(base) else base
        val sorted = rows.sortedWith(cmp)
        return pinnedFirst(library, sorted)
    }

    /**
     * Pinned commands and pinned groups always come first, in the order the person set by dragging.
     * No sort (A-Z, recent, ...) can move them.
     */
    fun pinnedFirst(library: Library, rows: List<ItemRow>): List<ItemRow> {
        val pinnedGroups = library.items
            .filter { it.item.groupId.isNotBlank() && it.item.groupPinned }
            .map { it.item.groupId }.toSet()
        fun pinned(r: ItemRow) = r.item.isPinned || (r.item.groupId.isNotBlank() && r.item.groupId in pinnedGroups)
        val (top, rest) = rows.partition { pinned(it) }
        if (top.isEmpty()) return rows
        return top.sortedWith(compareBy<ItemRow> { it.item.customOrder }.thenBy { it.item.id }) + rest
    }
}
