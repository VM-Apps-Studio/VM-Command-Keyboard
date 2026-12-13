package com.kaushal.commandkeyboard.importexport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportTest {
    @Test fun csvQuotesCommasMultilineHindiBom() {
        val csv = "\uFEFFtitle,content,category,tags,note,favorite\r\n" +
            "\"commit, push\",\"git commit -m \"\"msg\"\"\nsecond line\",Git,\"a,b\",note,true\n" +
            "नमस्ते,हिंदी पाठ,Messages,,,\n" +
            ",no title,Git,,,\n" +
            "x,y,Git,,,maybe\n" +
            "a,b,c,d,e,f,g\n"
        val r = TextImport.parseCsv(csv)
        assertNull(r.fileError)
        assertEquals(2, r.accepted.size)
        val first = r.accepted[0]
        assertEquals("commit, push", first.title)
        assertEquals("git commit -m \"msg\"\nsecond line", first.content)
        assertEquals("a,b", first.tags)
        assertTrue(first.favorite)
        assertEquals("हिंदी पाठ", r.accepted[1].content)
        assertEquals(3, r.rejected.size)
        assertEquals(RejectReason.TITLE_EMPTY, r.rejected[0].reason)
        assertEquals(RejectReason.BAD_FAVORITE_VALUE, r.rejected[1].reason)
        assertEquals(RejectReason.TOO_MANY_COLUMNS, r.rejected[2].reason)
        assertEquals(listOf(5, 6, 7), r.rejected.map { it.sourceLine })
    }

    @Test fun csvMissingHeaderAndUnterminated() {
        assertEquals(FileErrorCode.MISSING_HEADER, TextImport.parseCsv("a,b\n1,2").fileError)
        assertEquals(FileErrorCode.EMPTY_FILE, TextImport.parseCsv("").fileError)
        val r = TextImport.parseCsv("title,content\nok,fine\nbad,\"never closed\n")
        assertEquals(1, r.accepted.size)
        assertEquals(RejectReason.UNTERMINATED_QUOTE, r.rejected.single().reason)
    }

    @Test fun csvUnknownCategories() {
        val r = TextImport.parseCsv("title,content,category\na,b,NewCat\nc,d,Git\n")
        assertEquals(listOf("NewCat"), TextImport.unknownCategories(r.accepted, listOf("Git")))
    }

    @Test fun txtBlocks() {
        val longTitle = "x".repeat(80)
        val txt = "git status\n\n\n$longTitle\nsecond\n   \nनमस्ते दुनिया\nपंक्ति दो\n"
        val r = TextImport.parseTxt(txt)
        assertEquals(3, r.accepted.size)
        assertEquals("git status", r.accepted[0].title)
        assertEquals(60, r.accepted[1].title.length)
        assertEquals("$longTitle\nsecond", r.accepted[1].content)
        assertEquals("नमस्ते दुनिया", r.accepted[2].title)
        assertEquals("नमस्ते दुनिया\nपंक्ति दो", r.accepted[2].content)
        assertEquals(listOf(1, 4, 7), r.accepted.map { it.sourceLine })
    }

    @Test fun txtRejectsTooLong() {
        val r = TextImport.parseTxt("ok\n\n" + "a".repeat(20_001))
        assertEquals(1, r.accepted.size)
        assertEquals(RejectReason.CONTENT_TOO_LONG, r.rejected.single().reason)
    }
}
