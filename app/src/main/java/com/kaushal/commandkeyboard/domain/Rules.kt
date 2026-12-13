package com.kaushal.commandkeyboard.domain

/** Limits and validation shared by the editor, import and restore. */
object Limits {
    const val CONTENT_MAX = 20_000
    const val TITLE_MAX = 200
    const val TAGS_MAX = 500
    const val NOTE_MAX = 5_000
    const val CATEGORY_NAME_MAX = 60
    const val BACKUP_MAX_BYTES = 20L * 1024 * 1024
    const val TXT_TITLE_MAX = 60
    const val RECENT_COUNT = 20
}

enum class ItemType { COMMAND, TEXT, CODE, PROMPT;
    companion object {
        fun from(value: String?): ItemType = entries.firstOrNull { it.name == value } ?: COMMAND
    }
}

enum class ValidationError { TITLE_EMPTY, TITLE_TOO_LONG, CONTENT_EMPTY, CONTENT_TOO_LONG, TAGS_TOO_LONG, NOTE_TOO_LONG, CATEGORY_MISSING, CATEGORY_INACTIVE }

/** Unicode-safe character count (code points), so Hindi and emoji are counted correctly. */
fun String.charCount(): Int = codePointCount(0, length)

/** Cuts to at most [max] code points without splitting a surrogate pair. */
fun String.takeChars(max: Int): String {
    if (charCount() <= max) return this
    val end = offsetByCodePoints(0, max)
    return substring(0, end)
}

object ItemValidator {
    fun validate(
        title: String,
        content: String,
        tags: String,
        note: String,
        categoryId: Long?,
        categoryIsActive: Boolean?
    ): List<ValidationError> {
        val errors = mutableListOf<ValidationError>()
        if (title.isBlank()) errors += ValidationError.TITLE_EMPTY
        else if (title.charCount() > Limits.TITLE_MAX) errors += ValidationError.TITLE_TOO_LONG
        if (content.isEmpty() || content.isBlank()) errors += ValidationError.CONTENT_EMPTY
        else if (content.charCount() > Limits.CONTENT_MAX) errors += ValidationError.CONTENT_TOO_LONG
        if (tags.charCount() > Limits.TAGS_MAX) errors += ValidationError.TAGS_TOO_LONG
        if (note.charCount() > Limits.NOTE_MAX) errors += ValidationError.NOTE_TOO_LONG
        if (categoryId == null || categoryIsActive == null) errors += ValidationError.CATEGORY_MISSING
        else if (!categoryIsActive) errors += ValidationError.CATEGORY_INACTIVE
        return errors
    }
}

object DuplicateDetector {
    /** Trimmed, with CRLF / CR line endings normalised to LF. */
    fun normalize(content: String): String = content.replace("\r\n", "\n").replace('\r', '\n').trim()

    fun findDuplicate(content: String, existing: List<Pair<Long, String>>, excludeId: Long?): Long? {
        val n = normalize(content)
        return existing.firstOrNull { (id, c) -> id != excludeId && normalize(c) == n }?.first
    }
}

enum class MultilineMode { AS_SAVED, SINGLE_LINE;
    companion object { fun from(v: String?) = entries.firstOrNull { it.name == v } ?: AS_SAVED }
}

object InsertTextBuilder {
    /** Applies the multi-line setting to already-resolved text. Never touches the saved content. */
    fun apply(text: String, mode: MultilineMode): String = when (mode) {
        MultilineMode.AS_SAVED -> text
        MultilineMode.SINGLE_LINE -> text.replace("\r\n", "\n").replace('\r', '\n')
            .split('\n').map { it.trimEnd() }.filter { it.isNotEmpty() }.joinToString(" ")
    }

    fun isMultiline(text: String): Boolean = text.contains('\n') || text.contains('\r')
}
