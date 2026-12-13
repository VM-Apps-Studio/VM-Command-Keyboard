package com.kaushal.commandkeyboard.variables

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Template variables, exactly as specified:
 *  - `{{name}}` required, `{{name|default}}` with a default (may be empty, which makes it optional).
 *  - name = [A-Za-z_][A-Za-z0-9_]*, case-sensitive, no spaces inside the braces.
 *  - `\{{name}}` is an escape and produces the literal text `{{name}}`.
 *  - Anything else with braces is plain text. Malformed tokens that look like variables give a
 *    non-blocking warning and are kept literally.
 *  - `{{date}}` and `{{time}}` are reserved and resolved at insert time.
 *  - Resolution is a single pass: substituted values are never re-scanned.
 * The saved content is never modified by this class.
 */
object VariableParser {

    const val RESERVED_DATE = "date"
    const val RESERVED_TIME = "time"
    val RESERVED = setOf(RESERVED_DATE, RESERVED_TIME)

    private val NAME_START = Regex("[A-Za-z_]")
    private val TOKEN = Regex("""\{\{([A-Za-z_][A-Za-z0-9_]*)(?:\|((?:(?!\}\})[\s\S])*))?\}\}""")
    private val LOOKS_LIKE = Regex("""\{\{[A-Za-z_][A-Za-z0-9_]*""")

    private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    sealed class Segment {
        data class Literal(val text: String) : Segment()
        data class Variable(val name: String, val default: String?) : Segment()
        data class Reserved(val name: String) : Segment()
    }

    data class VariableSpec(val name: String, val default: String?) {
        /** A variable without `|` is required: it must be non-empty to insert. */
        val required: Boolean get() = default == null
    }

    sealed class Warning {
        /** Something that looks like a variable but is not a valid token, e.g. `{{name` or `{{na me}}`. */
        data class Malformed(val offset: Int, val snippet: String) : Warning()
        /** The same name appears with different defaults; the first occurrence wins. */
        data class ConflictingDefaults(val name: String, val used: String?) : Warning()
    }

    data class ParseResult(
        val segments: List<Segment>,
        val variables: List<VariableSpec>,
        val reserved: Set<String>,
        val warnings: List<Warning>
    ) {
        val hasAskedVariables: Boolean get() = variables.isNotEmpty()
    }

    sealed class ResolveResult {
        data class Success(val text: String) : ResolveResult()
        data class MissingRequired(val names: List<String>) : ResolveResult()
    }

    fun parse(content: String): ParseResult {
        val segments = mutableListOf<Segment>()
        val warnings = mutableListOf<Warning>()
        val specs = LinkedHashMap<String, VariableSpec>()
        val conflictReported = mutableSetOf<String>()
        val reserved = mutableSetOf<String>()
        val literal = StringBuilder()

        fun flush() {
            if (literal.isNotEmpty()) {
                segments += Segment.Literal(literal.toString())
                literal.setLength(0)
            }
        }

        var i = 0
        val n = content.length
        while (i < n) {
            val c = content[i]
            if (c == '\\' && content.startsWith("{{", i + 1)) {
                val m = TOKEN.matchAt(content, i + 1)
                if (m != null) {
                    // Escape: drop the backslash, keep the token text literally.
                    literal.append(m.value)
                    i = m.range.last + 1
                    continue
                }
                literal.append(c)
                i++
                continue
            }
            if (c == '{' && content.startsWith("{{", i)) {
                val m = TOKEN.matchAt(content, i)
                if (m != null) {
                    flush()
                    val name = m.groupValues[1]
                    val hasDefault = m.groups[2] != null
                    val default = if (hasDefault) m.groupValues[2] else null
                    if (name in RESERVED) {
                        reserved += name
                        segments += Segment.Reserved(name)
                    } else {
                        val existing = specs[name]
                        if (existing == null) {
                            specs[name] = VariableSpec(name, default)
                        } else if (existing.default != default && conflictReported.add(name)) {
                            warnings += Warning.ConflictingDefaults(name, existing.default)
                        }
                        segments += Segment.Variable(name, default)
                    }
                    i = m.range.last + 1
                    continue
                }
                val looks = LOOKS_LIKE.matchAt(content, i)
                if (looks != null) {
                    val end = minOf(n, i + 30)
                    warnings += Warning.Malformed(i, content.substring(i, end).lineSequence().first())
                }
                literal.append(c)
                i++
                continue
            }
            literal.append(c)
            i++
        }
        flush()
        return ParseResult(segments, specs.values.toList(), reserved, warnings)
    }

    /**
     * Builds the final text. [values] holds what the user typed per variable name; a name absent from
     * [values] falls back to its default. A required variable must end up non-empty.
     */
    fun resolve(
        parsed: ParseResult,
        values: Map<String, String>,
        now: LocalDateTime = LocalDateTime.now()
    ): ResolveResult {
        val effective = effectiveValues(parsed, values)
        val missing = parsed.variables.filter { it.required && effective[it.name].isNullOrEmpty() }.map { it.name }
        if (missing.isNotEmpty()) return ResolveResult.MissingRequired(missing)
        val out = StringBuilder()
        for (s in parsed.segments) {
            when (s) {
                is Segment.Literal -> out.append(s.text)
                is Segment.Variable -> out.append(effective[s.name] ?: "")
                is Segment.Reserved -> out.append(reservedValue(s.name, now))
            }
        }
        return ResolveResult.Success(out.toString())
    }

    /** One value per name: the user's value if given, else the first occurrence's default. */
    fun effectiveValues(parsed: ParseResult, values: Map<String, String>): Map<String, String?> =
        parsed.variables.associate { spec -> spec.name to (values[spec.name] ?: spec.default) }

    fun reservedValue(name: String, now: LocalDateTime): String = when (name) {
        RESERVED_DATE -> now.format(DATE_FORMAT)
        RESERVED_TIME -> now.format(TIME_FORMAT)
        else -> ""
    }

    /** Convenience used by the editor/keyboard for items with variables switched off. */
    fun isNameStart(c: Char): Boolean = NAME_START.matches(c.toString())
}
