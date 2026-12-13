package com.kaushal.commandkeyboard.resources

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Acceptance A-8: every user-visible string is a resource and both languages are complete. */
class StringResourcesTest {
    private fun load(path: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path))
        val nodes = doc.getElementsByTagName("string")
        return (0 until nodes.length).associate { i ->
            val n = nodes.item(i); n.attributes.getNamedItem("name").nodeValue to n.textContent
        }
    }

    private val en = load("src/main/res/values/strings.xml")
    private val hi = load("src/main/res/values-hi/strings.xml")

    @Test fun bothLanguagesHaveSameKeysAndNoEmptyValues() {
        assertEquals(en.keys, hi.keys)
        en.forEach { (k, v) -> assertTrue("empty en $k", v.isNotBlank()) }
        hi.forEach { (k, v) -> assertTrue("empty hi $k", v.isNotBlank()) }
    }

    @Test fun placeholdersMatch() {
        val ph = Regex("%\\d\\$[sd]")
        en.forEach { (k, v) ->
            assertEquals("placeholders differ for $k", ph.findAll(v).map { it.value }.toSet(), ph.findAll(hi[k]!!).map { it.value }.toSet())
        }
    }

    @Test fun hindiIsDevanagari() {
        val devanagari = Regex("[\\u0900-\\u097F]")
        val technicalOnly = setOf("lang_english", "kb_key_shift", "kb_key_symbols", "kb_key_letters", "var_with_default",
            "kb_var_required_label", "timing_ms", "app_name", "kb_name")
        hi.filterKeys { it !in technicalOnly }.forEach { (k, v) -> assertTrue("hi $k is not Hindi: $v", devanagari.containsMatchIn(v)) }
    }

    @Test fun everyReferencedStringExists() {
        val used = Regex("R\\.string\\.([a-z0-9_]+)")
        File("src/main/java").walk().filter { it.extension == "kt" }.forEach { f ->
            used.findAll(f.readText()).forEach { m -> assertTrue("missing ${m.groupValues[1]} in ${f.name}", m.groupValues[1] in en) }
        }
    }

    /** No user-visible sentences hard-coded in screens or in the keyboard. */
    @Test fun noHardcodedUiText() {
        val bad = Regex("""(\.text\s*=\s*"[A-Za-z\u0900-\u097F]|setText\("[A-Za-z]|hint\s*=\s*"[A-Za-z]|makeText\([^,]+,\s*"|setTitle\("|setMessage\(")""")
        val offenders = File("src/main/java").walk().filter { it.extension == "kt" }.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, l -> if (bad.containsMatchIn(l)) "${f.name}:${i + 1}: ${l.trim()}" else null }
        }.toList()
        assertTrue(offenders.joinToString("\n"), offenders.isEmpty())
    }
}
