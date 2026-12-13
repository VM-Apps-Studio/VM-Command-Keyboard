package com.kaushal.commandkeyboard.ui.common

import android.content.Context
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.domain.ItemType
import com.kaushal.commandkeyboard.domain.ValidationError
import com.kaushal.commandkeyboard.importexport.FileErrorCode
import com.kaushal.commandkeyboard.importexport.RejectReason
import com.kaushal.commandkeyboard.importexport.RestoreErrorCode

/** Maps domain codes to localized strings, in one place. */
object Labels {
    fun type(ctx: Context, t: ItemType) = ctx.getString(
        when (t) {
            ItemType.COMMAND -> R.string.type_command
            ItemType.TEXT -> R.string.type_text
            ItemType.CODE -> R.string.type_code
            ItemType.PROMPT -> R.string.type_prompt
        }
    )

    fun validation(ctx: Context, e: ValidationError) = ctx.getString(
        when (e) {
            ValidationError.TITLE_EMPTY -> R.string.err_title_empty
            ValidationError.TITLE_TOO_LONG -> R.string.err_title_too_long
            ValidationError.CONTENT_EMPTY -> R.string.err_content_empty
            ValidationError.CONTENT_TOO_LONG -> R.string.err_content_too_long
            ValidationError.TAGS_TOO_LONG -> R.string.err_tags_too_long
            ValidationError.NOTE_TOO_LONG -> R.string.err_note_too_long
            ValidationError.CATEGORY_MISSING -> R.string.err_category_missing
            ValidationError.CATEGORY_INACTIVE -> R.string.err_category_inactive
        }
    )

    fun reject(ctx: Context, r: RejectReason) = ctx.getString(
        when (r) {
            RejectReason.TITLE_EMPTY -> R.string.err_title_empty
            RejectReason.CONTENT_EMPTY -> R.string.err_content_empty
            RejectReason.TITLE_TOO_LONG -> R.string.err_title_too_long
            RejectReason.CONTENT_TOO_LONG -> R.string.err_content_too_long
            RejectReason.TAGS_TOO_LONG -> R.string.err_tags_too_long
            RejectReason.NOTE_TOO_LONG -> R.string.err_note_too_long
            RejectReason.TOO_MANY_COLUMNS -> R.string.reject_too_many_columns
            RejectReason.UNTERMINATED_QUOTE -> R.string.reject_unterminated_quote
            RejectReason.BAD_FAVORITE_VALUE -> R.string.reject_bad_favorite
            RejectReason.CATEGORY_NAME_TOO_LONG -> R.string.reject_category_too_long
        }
    )

    fun fileError(ctx: Context, f: FileErrorCode) = ctx.getString(
        when (f) {
            FileErrorCode.EMPTY_FILE -> R.string.file_err_empty
            FileErrorCode.MISSING_HEADER -> R.string.file_err_missing_header
            FileErrorCode.FILE_TOO_LARGE -> R.string.restore_err_too_large
            FileErrorCode.INVALID_JSON -> R.string.restore_err_invalid_json
            FileErrorCode.NOT_A_BACKUP -> R.string.restore_err_not_backup
        }
    )

    fun restore(ctx: Context, c: RestoreErrorCode) = ctx.getString(
        when (c) {
            RestoreErrorCode.FILE_TOO_LARGE -> R.string.restore_err_too_large
            RestoreErrorCode.INVALID_JSON -> R.string.restore_err_invalid_json
            RestoreErrorCode.NOT_A_BACKUP -> R.string.restore_err_not_backup
            RestoreErrorCode.NEWER_SCHEMA -> R.string.restore_err_newer
            RestoreErrorCode.MISSING_FIELD -> R.string.restore_err_missing_field
            RestoreErrorCode.WRONG_TYPE -> R.string.restore_err_wrong_type
            RestoreErrorCode.DUPLICATE_ITEM_ID -> R.string.restore_err_dup_item
            RestoreErrorCode.DUPLICATE_CATEGORY_ID -> R.string.restore_err_dup_category
            RestoreErrorCode.DUPLICATE_CATEGORY_NAME -> R.string.restore_err_dup_category_name
            RestoreErrorCode.MISSING_CATEGORY -> R.string.restore_err_missing_category
            RestoreErrorCode.FIELD_TOO_LONG -> R.string.restore_err_too_long
            RestoreErrorCode.EMPTY_REQUIRED -> R.string.restore_err_empty
        }
    )
}
