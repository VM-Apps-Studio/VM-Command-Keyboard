package com.kaushal.commandkeyboard.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRankerTest {
    private fun s(id: Long, title: String, content: String = "", tags: String = "", use: Int = 0, last: Long? = null, cat: String = "Git", note: String = "") =
        Searchable(id, title, content, tags, note, cat, use, last)

    @Test fun rankingOrder() {
        val items = listOf(
            s(1, "deploy notes", content = "nothing"),
            s(2, "my push", content = "x"),
            s(3, "push"),
            s(4, "push all"),
            s(5, "other", tags = "push,git"),
            s(6, "zzz", content = "git push origin")
        )
        val r = SearchRanker.search(items, "PUSH") { it }.map { it.id }
        assertEquals(listOf(3L, 4L, 2L, 5L, 6L), r)
    }

    @Test fun tiesByUseCountThenLastUsed() {
        val items = listOf(s(1, "git a", use = 1, last = 5), s(2, "git b", use = 3, last = 1), s(3, "git c", use = 1, last = 9))
        assertEquals(listOf(2L, 3L, 1L), SearchRanker.search(items, "git") { it }.map { it.id })
    }

    @Test fun matchesNoteAndCategory() {
        val items = listOf(s(1, "a", note = "remember zebra"), s(2, "b", cat = "Firebase"))
        assertEquals(listOf(1L), SearchRanker.search(items, "zebra") { it }.map { it.id })
        assertEquals(listOf(2L), SearchRanker.search(items, "fireb") { it }.map { it.id })
    }

    @Test fun fragmentsOfCommandsMatch() {
        val items = listOf(s(1, "deploy", content = "firebase deploy --only hosting"))
        assertEquals(1, SearchRanker.search(items, "--on") { it }.size)
        assertEquals(1, SearchRanker.search(items, "host") { it }.size)
    }

    @Test fun clearingRestoresAllAndCountsMatchVisible() {
        val items = (1..50L).map { s(it, "item $it", content = if (it % 2L == 0L) "even" else "odd") }
        val filtered = SearchRanker.search(items, "even") { it }
        assertEquals(25, filtered.size)
        assertEquals(items, SearchRanker.search(items, "") { it })
        assertEquals(items, SearchRanker.search(items, "   ") { it })
    }

    @Test fun thousandItemsFast() {
        val items = (1..1000L).map { s(it, "command $it", content = "git commit -m \"message $it\" && git push origin main\n".repeat(3), tags = "t$it") }
        SearchRanker.search(items, "warm") { it } // warm-up
        val t0 = System.nanoTime()
        val r = SearchRanker.search(items, "message 99") { it }
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals(11, r.size) // 99, 990..999
        println("SEARCH_1000_MS=$ms")
        assertTrue("search took $ms ms", ms < 300)
    }

    @Test fun highlightRanges() {
        assertEquals(listOf(0..2, 8..10), SearchRanker.matchRanges("Git and GIT", "git"))
        assertTrue(SearchRanker.matchRanges("abc", "").isEmpty())
    }
}
