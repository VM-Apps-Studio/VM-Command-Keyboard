package com.kaushal.commandkeyboard.variables

import com.kaushal.commandkeyboard.variables.VariableParser.ResolveResult
import com.kaushal.commandkeyboard.variables.VariableParser.Warning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class VariableParserTest {
    private val now = LocalDateTime.of(2026, 12, 6, 9, 5)
    private fun ok(content: String, values: Map<String, String> = emptyMap()): String {
        val r = VariableParser.resolve(VariableParser.parse(content), values, now)
        assertTrue("expected success, got $r", r is ResolveResult.Success)
        return (r as ResolveResult.Success).text
    }

    @Test fun requiredVariable() {
        val p = VariableParser.parse("git commit -m \"{{a}}\"")
        assertEquals(listOf(VariableParser.VariableSpec("a", null)), p.variables)
        assertTrue(p.variables[0].required)
        assertEquals("git commit -m \"hi\"", ok("git commit -m \"{{a}}\"", mapOf("a" to "hi")))
    }

    @Test fun defaultValueUsed() {
        assertEquals("push origin main", ok("push origin {{a|main}}"))
        assertEquals("push origin dev", ok("push origin {{a|main}}", mapOf("a" to "dev")))
    }

    @Test fun emptyDefaultIsOptional() {
        val p = VariableParser.parse("x{{a|}}y")
        assertFalse(p.variables[0].required)
        assertEquals("xy", ok("x{{a|}}y"))
    }

    @Test fun emptyVersusMissing() {
        val p = VariableParser.parse("{{a}}")
        assertEquals(ResolveResult.MissingRequired(listOf("a")), VariableParser.resolve(p, emptyMap(), now))
        assertEquals(ResolveResult.MissingRequired(listOf("a")), VariableParser.resolve(p, mapOf("a" to ""), now))
        // Optional with intentionally empty value is fine.
        assertEquals(ResolveResult.Success(""), VariableParser.resolve(VariableParser.parse("{{b|}}"), mapOf("b" to ""), now))
    }

    @Test fun repeatedNameAskedOnce() {
        val p = VariableParser.parse("cp -r {{project}} {{project}}-backup")
        assertEquals(1, p.variables.size)
        assertEquals("cp -r web web-backup", ok("cp -r {{project}} {{project}}-backup", mapOf("project" to "web")))
    }

    @Test fun conflictingDefaultsFirstWinsWithWarning() {
        val p = VariableParser.parse("{{a|x}} {{a|y}}")
        assertEquals("x", p.variables.single().default)
        assertTrue(p.warnings.any { it is Warning.ConflictingDefaults && it.name == "a" })
        assertEquals("x x", ok("{{a|x}} {{a|y}}"))
    }

    @Test fun caseSensitive() {
        val p = VariableParser.parse("{{Branch}} {{branch}}")
        assertEquals(listOf("Branch", "branch"), p.variables.map { it.name })
    }

    @Test fun escapeProducesLiteralToken() {
        val p = VariableParser.parse("""echo \{{a}}""")
        assertTrue(p.variables.isEmpty())
        assertEquals("echo {{a}}", ok("""echo \{{a}}"""))
    }

    @Test fun githubActionsAndJsonStayLiteral() {
        val gh = "token: \${{ secrets.TOKEN }}"
        val p = VariableParser.parse(gh)
        assertTrue(p.variables.isEmpty()); assertTrue(p.warnings.isEmpty())
        assertEquals(gh, ok(gh))
        val json = """{"a":{"b":1}}"""
        assertEquals(json, ok(json))
        assertTrue(VariableParser.parse(json).warnings.isEmpty())
        val spaced = "Hello {{ user.name }}"
        assertEquals(spaced, ok(spaced)); assertTrue(VariableParser.parse(spaced).warnings.isEmpty())
        val shell = "echo \${var} \$HOME"
        assertEquals(shell, ok(shell))
    }

    @Test fun malformedTokensWarnAndStayLiteral() {
        val p = VariableParser.parse("echo {{a")
        assertTrue(p.warnings.single() is Warning.Malformed)
        assertEquals("echo {{a", ok("echo {{a"))
        val p2 = VariableParser.parse("{{na me}}")
        assertTrue(p2.warnings.any { it is Warning.Malformed })
        assertTrue(p2.variables.isEmpty())
    }

    @Test fun reservedDateAndTime() {
        val p = VariableParser.parse("b-{{date}} {{time}}")
        assertTrue(p.variables.isEmpty())
        assertEquals(setOf("date", "time"), p.reserved)
        assertEquals("b-06/12/2026 09:05", ok("b-{{date}} {{time}}"))
    }

    @Test fun singlePassNoRescan() {
        assertEquals("x {{b}} y", ok("x {{a}} y", mapOf("a" to "{{b}}")))
        assertEquals("{{date}}", ok("{{a}}", mapOf("a" to "{{date}}")))
    }

    @Test fun originalTemplateUnchanged() {
        val template = "git push origin {{branch|main}}"
        val copy = String(template.toCharArray())
        VariableParser.resolve(VariableParser.parse(template), mapOf("branch" to "x"), now)
        assertEquals(copy, template)
    }

    @Test fun hindiAndLineBreaksPreserved() {
        val c = "नमस्ते {{name}}\nदूसरी पंक्ति\r\n  अंत"
        assertEquals("नमस्ते राम\nदूसरी पंक्ति\r\n  अंत", ok(c, mapOf("name" to "राम")))
    }

    @Test fun tripleBraces() {
        assertEquals("{x}", ok("{{{a}}}", mapOf("a" to "x")))
    }
}
