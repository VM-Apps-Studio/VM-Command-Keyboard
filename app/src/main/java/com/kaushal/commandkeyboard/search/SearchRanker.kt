package com.kaushal.commandkeyboard.search

import java.util.Locale

/** Minimal searchable view of an item, independent of Room so it can be unit-tested. */
data class Searchable(
    val id: Long,
    val title: String,
    val content: String,
    val tags: String,
    val note: String,
    val categoryName: String,
    val useCount: Int,
    val lastUsedAt: Long?
)

/**
 * Case-insensitive search over title, content, tags, note and category name.
 * Ranking: exact title, title starts with, title contains, tag match, content contains,
 * then note / category matches. Ties: useCount desc, then lastUsedAt desc, then title.
 */
object SearchRanker {

    const val RANK_EXACT_TITLE = 0
    const val RANK_TITLE_PREFIX = 1
    const val RANK_TITLE_CONTAINS = 2
    const val RANK_TAG = 3
    const val RANK_CONTENT = 4
    const val RANK_NOTE = 5
    const val RANK_CATEGORY = 6
    const val NO_MATCH = -1

    private fun norm(s: String) = s.lowercase(Locale.ROOT)

    fun rankOf(item: Searchable, query: String): Int {
        val q = norm(query.trim())
        if (q.isEmpty()) return RANK_EXACT_TITLE
        val title = norm(item.title)
        return when {
            title == q -> RANK_EXACT_TITLE
            title.startsWith(q) -> RANK_TITLE_PREFIX
            title.contains(q) -> RANK_TITLE_CONTAINS
            splitTags(item.tags).any { norm(it).contains(q) } -> RANK_TAG
            norm(item.content).contains(q) -> RANK_CONTENT
            norm(item.note).contains(q) -> RANK_NOTE
            norm(item.categoryName).contains(q) -> RANK_CATEGORY
            else -> NO_MATCH
        }
    }

    /** Returns matching items ordered by rank. A blank query returns the input unchanged. */
    fun <T> search(items: List<T>, query: String, toSearchable: (T) -> Searchable): List<T> {
        if (query.isBlank()) return items
        val q = norm(query.trim())
        class Hit<T>(val value: T, val s: Searchable, val rank: Int, val title: String)
        val hits = ArrayList<Hit<T>>()
        for (it in items) {
            val s = toSearchable(it)
            val r = rankOf(s, q)
            if (r != NO_MATCH) hits += Hit(it, s, r, norm(s.title))
        }
        hits.sortWith(
            compareBy<Hit<T>> { it.rank }
                .thenByDescending { it.s.useCount }
                .thenByDescending { it.s.lastUsedAt ?: Long.MIN_VALUE }
                .thenBy { it.title }
        )
        return hits.map { it.value }
    }

    fun splitTags(tags: String): List<String> =
        tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** Character ranges of every case-insensitive occurrence of [query] in [text], for highlighting. */
    fun matchRanges(text: String, query: String): List<IntRange> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val result = mutableListOf<IntRange>()
        var from = 0
        while (from <= text.length - q.length) {
            val idx = text.indexOf(q, from, ignoreCase = true)
            if (idx < 0) break
            result += idx until idx + q.length
            from = idx + q.length
        }
        return result
    }
}
