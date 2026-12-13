package com.kaushal.commandkeyboard.importexport

import com.kaushal.commandkeyboard.domain.ItemType
import com.kaushal.commandkeyboard.domain.Limits
import com.kaushal.commandkeyboard.domain.charCount
import com.kaushal.commandkeyboard.domain.takeChars
import org.json.JSONObject

/** One item proposed by an import file, before it is saved. */
data class ImportCandidate(
    val title: String,
    val content: String,
    val categoryName: String?,
    val tags: String = "",
    val note: String = "",
    val favorite: Boolean = false,
    val typeLabel: String = ItemType.COMMAND.name,
    val isSensitive: Boolean = false,
    val variablesEnabled: Boolean = true,
    val pressEnterAfterInsert: Boolean = false,
    /** 1-based line (CSV/TXT) or index (JSON) where this item started. */
    val sourceLine: Int
)

enum class RejectReason {
    TITLE_EMPTY, CONTENT_EMPTY, TITLE_TOO_LONG, CONTENT_TOO_LONG, TAGS_TOO_LONG, NOTE_TOO_LONG,
    TOO_MANY_COLUMNS, UNTERMINATED_QUOTE, BAD_FAVORITE_VALUE, CATEGORY_NAME_TOO_LONG
}

data class RejectedRow(val sourceLine: Int, val reason: RejectReason, val preview: String)

enum class FileErrorCode { EMPTY_FILE, MISSING_HEADER, FILE_TOO_LARGE, INVALID_JSON, NOT_A_BACKUP }

data class ImportParseResult(
    val accepted: List<ImportCandidate>,
    val rejected: List<RejectedRow>,
    val fileError: FileErrorCode? = null
)

object TextImport {

    private fun previewOf(s: String) = s.replace('\n', ' ').takeChars(40)

    /** Shared per-row checks for every import format. */
    fun check(c: ImportCandidate): RejectReason? = when {
        c.title.isBlank() -> RejectReason.TITLE_EMPTY
        c.content.isBlank() -> RejectReason.CONTENT_EMPTY
        c.title.charCount() > Limits.TITLE_MAX -> RejectReason.TITLE_TOO_LONG
        c.content.charCount() > Limits.CONTENT_MAX -> RejectReason.CONTENT_TOO_LONG
        c.tags.charCount() > Limits.TAGS_MAX -> RejectReason.TAGS_TOO_LONG
        c.note.charCount() > Limits.NOTE_MAX -> RejectReason.NOTE_TOO_LONG
        (c.categoryName?.charCount() ?: 0) > Limits.CATEGORY_NAME_MAX -> RejectReason.CATEGORY_NAME_TOO_LONG
        else -> null
    }

    // ---------------- CSV (RFC 4180) ----------------

    data class CsvRow(val startLine: Int, val fields: List<String>, val unterminated: Boolean = false)

    /** RFC 4180 parser: quoted fields, "" escapes, commas and line breaks inside quotes, CRLF or LF. BOM tolerated. */
    fun parseCsvRows(raw: String): List<CsvRow> {
        val text = raw.removePrefix("\uFEFF")
        val rows = mutableListOf<CsvRow>()
        var fields = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var line = 1
        var rowStart = 1
        var i = 0
        var rowHasContent = false
        fun endField() { fields.add(field.toString()); field.setLength(0) }
        fun endRow() {
            endField()
            if (rowHasContent || fields.size > 1 || fields[0].isNotEmpty()) rows += CsvRow(rowStart, fields)
            fields = mutableListOf(); rowHasContent = false
        }
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { field.append('"'); i += 2; continue }
                    inQuotes = false; i++; continue
                }
                if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') { field.append("\r\n"); line++; i += 2; continue }
                if (c == '\n') line++
                field.append(c); i++; continue
            }
            when (c) {
                '"' -> { inQuotes = true; rowHasContent = true; i++ }
                ',' -> { endField(); rowHasContent = true; i++ }
                '\r' -> { endRow(); if (i + 1 < text.length && text[i + 1] == '\n') i++; i++; line++; rowStart = line }
                '\n' -> { endRow(); i++; line++; rowStart = line }
                else -> { field.append(c); rowHasContent = true; i++ }
            }
        }
        if (inQuotes) {
            endField()
            rows += CsvRow(rowStart, fields, unterminated = true)
        } else if (field.isNotEmpty() || fields.isNotEmpty() || rowHasContent) {
            endRow()
        }
        return rows
    }

    val CSV_COLUMNS = listOf("title", "content", "category", "tags", "note", "favorite")

    fun parseCsv(raw: String): ImportParseResult {
        val rows = parseCsvRows(raw)
        if (rows.isEmpty()) return ImportParseResult(emptyList(), emptyList(), FileErrorCode.EMPTY_FILE)
        val header = rows.first().fields.map { it.trim().lowercase() }
        val idx = CSV_COLUMNS.associateWith { header.indexOf(it) }
        if (idx["title"]!! < 0 || idx["content"]!! < 0) return ImportParseResult(emptyList(), emptyList(), FileErrorCode.MISSING_HEADER)
        val accepted = mutableListOf<ImportCandidate>()
        val rejected = mutableListOf<RejectedRow>()
        for (row in rows.drop(1)) {
            val f = row.fields
            val prev = previewOf(f.firstOrNull() ?: "")
            if (row.unterminated) { rejected += RejectedRow(row.startLine, RejectReason.UNTERMINATED_QUOTE, prev); continue }
            if (f.size > header.size) { rejected += RejectedRow(row.startLine, RejectReason.TOO_MANY_COLUMNS, prev); continue }
            fun col(name: String): String { val k = idx[name]!!; return if (k >= 0 && k < f.size) f[k] else "" }
            val favRaw = col("favorite").trim().lowercase()
            val fav = when (favRaw) {
                "", "0", "false", "no", "n" -> false
                "1", "true", "yes", "y" -> true
                else -> { rejected += RejectedRow(row.startLine, RejectReason.BAD_FAVORITE_VALUE, prev); continue }
            }
            val cand = ImportCandidate(
                title = col("title").trim(), content = col("content"),
                categoryName = col("category").trim().ifEmpty { null },
                tags = col("tags").trim(), note = col("note"), favorite = fav, sourceLine = row.startLine
            )
            val reason = check(cand)
            if (reason != null) rejected += RejectedRow(row.startLine, reason, prev) else accepted += cand
        }
        return ImportParseResult(accepted, rejected)
    }

    // ---------------- TXT ----------------

    /**
     * Blocks are separated by one or more blank lines. Each block becomes one item: the title is the
     * first non-empty line, cut to 60 characters; the content is the whole block as written.
     */
    fun parseTxt(raw: String): ImportParseResult {
        val text = raw.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val lines = text.split('\n')
        val accepted = mutableListOf<ImportCandidate>()
        val rejected = mutableListOf<RejectedRow>()
        var block = mutableListOf<String>()
        var blockStart = 1
        fun flush() {
            if (block.isEmpty()) return
            val content = block.joinToString("\n")
            val title = block.first { it.isNotBlank() }.trim().takeChars(Limits.TXT_TITLE_MAX)
            val cand = ImportCandidate(title = title, content = content, categoryName = null, sourceLine = blockStart)
            val reason = check(cand)
            if (reason != null) rejected += RejectedRow(blockStart, reason, previewOf(title)) else accepted += cand
            block = mutableListOf()
        }
        lines.forEachIndexed { i, l ->
            if (l.isBlank()) flush()
            else {
                if (block.isEmpty()) blockStart = i + 1
                block.add(l)
            }
        }
        flush()
        if (accepted.isEmpty() && rejected.isEmpty()) return ImportParseResult(emptyList(), emptyList(), FileErrorCode.EMPTY_FILE)
        return ImportParseResult(accepted, rejected)
    }

    // ---------------- JSON (backup format, added as new items) ----------------

    fun parseJson(bytes: ByteArray): ImportParseResult {
        if (bytes.size > Limits.BACKUP_MAX_BYTES) return ImportParseResult(emptyList(), emptyList(), FileErrorCode.FILE_TOO_LARGE)
        val root = try {
            org.json.JSONTokener(String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")).nextValue() as? JSONObject
        } catch (e: Exception) { null } ?: return ImportParseResult(emptyList(), emptyList(), FileErrorCode.INVALID_JSON)
        val items = root.optJSONArray("items") ?: return ImportParseResult(emptyList(), emptyList(), FileErrorCode.NOT_A_BACKUP)
        val catNames = HashMap<Long, String>()
        root.optJSONArray("categories")?.let { arr ->
            for (k in 0 until arr.length()) arr.optJSONObject(k)?.let { o ->
                if (o.has("id")) catNames[o.optLong("id")] = o.optString("name", "")
            }
        }
        val accepted = mutableListOf<ImportCandidate>()
        val rejected = mutableListOf<RejectedRow>()
        for (k in 0 until items.length()) {
            val o = items.optJSONObject(k)
            if (o == null) { rejected += RejectedRow(k + 1, RejectReason.CONTENT_EMPTY, ""); continue }
            val title = (o.opt("title") as? String).orEmpty()
            val cand = ImportCandidate(
                title = title.trim(), content = (o.opt("content") as? String).orEmpty(),
                categoryName = (o.opt("category") as? String) ?: catNames[o.optLong("categoryId", Long.MIN_VALUE)]?.ifEmpty { null },
                tags = (o.opt("tags") as? String).orEmpty(), note = (o.opt("note") as? String).orEmpty(),
                favorite = o.optBoolean("isFavorite", false),
                typeLabel = ItemType.from(o.optString("typeLabel")).name,
                isSensitive = o.optBoolean("isSensitive", false),
                variablesEnabled = o.optBoolean("variablesEnabled", true),
                pressEnterAfterInsert = o.optBoolean("pressEnterAfterInsert", false),
                sourceLine = k + 1
            )
            val reason = check(cand)
            if (reason != null) rejected += RejectedRow(k + 1, reason, previewOf(title)) else accepted += cand
        }
        return ImportParseResult(accepted, rejected)
    }

    /** Category names in [candidates] that do not exist yet (case-sensitive, like the database). */
    fun unknownCategories(candidates: List<ImportCandidate>, existing: Collection<String>): List<String> =
        candidates.mapNotNull { it.categoryName }.distinct().filter { it !in existing }
}
