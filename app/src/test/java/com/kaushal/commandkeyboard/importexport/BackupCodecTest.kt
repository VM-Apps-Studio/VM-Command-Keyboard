package com.kaushal.commandkeyboard.importexport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {
    private fun sample() = BackupData(
        schemaVersion = 1, appVersion = "1.0.0", exportTimestamp = "2026-12-06T19:00:00+05:30",
        categories = listOf(BackupCategory(1, "Git", 0, true), BackupCategory(2, "Old", 1, false)),
        items = listOf(
            BackupItem(10, "commit", "git commit -m \"{{m}}\"\nनमस्ते  \r\n", "COMMAND", 1, "git", true, false, true, false, "n", 1, 2, null, 0),
            BackupItem(11, "old", "x", "TEXT", 2, "", false, true, false, true, "", 1, 2, 5, 3)
        ),
        settings = mapOf("language" to "hi")
    )

    private fun codes(json: String) = (BackupCodec.validate(json.toByteArray()) as RestoreValidation.Invalid).errors.map { it.code }

    @Test fun roundTripPreservesEverything() {
        val data = sample()
        val v = BackupCodec.validate(BackupCodec.encode(data).toByteArray())
        assertTrue(v is RestoreValidation.Valid)
        val back = (v as RestoreValidation.Valid).data
        assertEquals(data.items, back.items)
        assertEquals(data.categories, back.categories)
        assertEquals(data.settings, back.settings)
    }

    @Test fun rejectsInvalidJson() {
        assertEquals(listOf(RestoreErrorCode.INVALID_JSON), codes("{not json"))
        assertEquals(listOf(RestoreErrorCode.NOT_A_BACKUP), codes("[1,2]"))
        assertEquals(listOf(RestoreErrorCode.NOT_A_BACKUP), codes("{\"a\":1}"))
    }

    @Test fun rejectsNewerSchema() {
        val json = BackupCodec.encode(sample().copy(schemaVersion = 99))
        assertEquals(listOf(RestoreErrorCode.NEWER_SCHEMA), codes(json))
    }

    @Test fun rejectsDuplicateIdsAndMissingCategory() {
        val d = sample()
        val dupItems = d.copy(items = d.items + d.items[0])
        assertTrue(RestoreErrorCode.DUPLICATE_ITEM_ID in codes(BackupCodec.encode(dupItems)))
        val dupCats = d.copy(categories = d.categories + BackupCategory(1, "Other", 3, true))
        assertTrue(RestoreErrorCode.DUPLICATE_CATEGORY_ID in codes(BackupCodec.encode(dupCats)))
        val missing = d.copy(items = listOf(d.items[0].copy(categoryId = 77)))
        assertTrue(RestoreErrorCode.MISSING_CATEGORY in codes(BackupCodec.encode(missing)))
    }

    @Test fun rejectsMissingFieldsAndTooLong() {
        val json = "{\"schemaVersion\":1,\"categories\":[{\"id\":1,\"name\":\"Git\"}],\"items\":[{\"id\":1,\"content\":\"x\",\"categoryId\":1,\"createdAt\":1,\"updatedAt\":1}]}"
        assertTrue(RestoreErrorCode.MISSING_FIELD in codes(json))
        val long = sample().copy(items = listOf(sample().items[0].copy(content = "a".repeat(20_001))))
        assertTrue(RestoreErrorCode.FIELD_TOO_LONG in codes(BackupCodec.encode(long)))
    }

    @Test fun rejectsOversizedFile() {
        val big = ByteArray((20L * 1024 * 1024 + 1).toInt()) { ' '.code.toByte() }
        assertEquals(listOf(RestoreErrorCode.FILE_TOO_LARGE), (BackupCodec.validate(big) as RestoreValidation.Invalid).errors.map { it.code })
    }

    @Test fun jsonImportAddsWithCategoryNames() {
        val r = TextImport.parseJson(BackupCodec.encode(sample()).toByteArray())
        assertEquals(2, r.accepted.size)
        assertEquals("Git", r.accepted[0].categoryName)
        assertEquals("Old", r.accepted[1].categoryName)
    }
}
