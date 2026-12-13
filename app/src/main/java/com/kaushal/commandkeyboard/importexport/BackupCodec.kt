package com.kaushal.commandkeyboard.importexport

import com.kaushal.commandkeyboard.domain.ItemType
import com.kaushal.commandkeyboard.domain.Limits
import com.kaushal.commandkeyboard.domain.charCount
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

enum class RestoreErrorCode {
    FILE_TOO_LARGE, INVALID_JSON, NOT_A_BACKUP, NEWER_SCHEMA, MISSING_FIELD, WRONG_TYPE,
    DUPLICATE_ITEM_ID, DUPLICATE_CATEGORY_ID, DUPLICATE_CATEGORY_NAME, MISSING_CATEGORY,
    FIELD_TOO_LONG, EMPTY_REQUIRED
}

/** [where] is a short technical locator such as `items[3].title`; it is shown as-is. */
data class RestoreError(val code: RestoreErrorCode, val where: String = "")

sealed class RestoreValidation {
    data class Valid(val data: BackupData) : RestoreValidation()
    data class Invalid(val errors: List<RestoreError>) : RestoreValidation()
}

object BackupCodec {

    fun encode(data: BackupData): String {
        val root = JSONObject()
        root.put("schemaVersion", data.schemaVersion)
        root.put("appVersion", data.appVersion)
        root.put("exportTimestamp", data.exportTimestamp)
        root.put("categories", JSONArray().apply {
            data.categories.forEach { c ->
                put(JSONObject().put("id", c.id).put("name", c.name).put("sortOrder", c.sortOrder).put("isActive", c.isActive))
            }
        })
        root.put("items", JSONArray().apply {
            data.items.forEach { i ->
                put(JSONObject()
                    .put("id", i.id).put("title", i.title).put("content", i.content)
                    .put("typeLabel", i.typeLabel).put("categoryId", i.categoryId).put("tags", i.tags)
                    .put("isFavorite", i.isFavorite).put("isSensitive", i.isSensitive)
                    .put("variablesEnabled", i.variablesEnabled).put("pressEnterAfterInsert", i.pressEnterAfterInsert)
                    .put("note", i.note).put("createdAt", i.createdAt).put("updatedAt", i.updatedAt)
                    .put("lastUsedAt", i.lastUsedAt ?: JSONObject.NULL).put("useCount", i.useCount)
                    .put("customOrder", i.customOrder).put("groupId", i.groupId).put("groupTitle", i.groupTitle)
                    .put("groupPinned", i.groupPinned).put("isPinned", i.isPinned))
            }
        })
        root.put("settings", JSONObject().apply { data.settings.forEach { (k, v) -> put(k, v) } })
        return root.toString(2)
    }

    fun timestampNow(): String = OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

    /** Validates everything before any data is touched. [bytes] is the raw file content. */
    fun validate(bytes: ByteArray): RestoreValidation {
        if (bytes.size > Limits.BACKUP_MAX_BYTES) return invalid(RestoreErrorCode.FILE_TOO_LARGE)
        val text = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        val root: JSONObject = try {
            val v = JSONTokener(text).nextValue()
            v as? JSONObject ?: return invalid(RestoreErrorCode.NOT_A_BACKUP)
        } catch (e: JSONException) {
            return invalid(RestoreErrorCode.INVALID_JSON)
        } catch (e: RuntimeException) {
            return invalid(RestoreErrorCode.INVALID_JSON)
        }
        val errors = mutableListOf<RestoreError>()
        if (!root.has("schemaVersion") || !root.has("items") || !root.has("categories")) {
            return invalid(RestoreErrorCode.NOT_A_BACKUP)
        }
        val schema = root.opt("schemaVersion")
        if (schema !is Int && schema !is Long) return invalid(RestoreErrorCode.WRONG_TYPE, "schemaVersion")
        val schemaVersion = (schema as Number).toInt()
        if (schemaVersion > BackupFormat.CURRENT_SCHEMA_VERSION) return invalid(RestoreErrorCode.NEWER_SCHEMA, schemaVersion.toString())
        if (schemaVersion < 1) return invalid(RestoreErrorCode.WRONG_TYPE, "schemaVersion")

        val catsJson = root.opt("categories") as? JSONArray ?: return invalid(RestoreErrorCode.WRONG_TYPE, "categories")
        val itemsJson = root.opt("items") as? JSONArray ?: return invalid(RestoreErrorCode.WRONG_TYPE, "items")

        val categories = mutableListOf<BackupCategory>()
        val catIds = HashSet<Long>()
        val catNames = HashSet<String>()
        for (idx in 0 until catsJson.length()) {
            val o = catsJson.opt(idx) as? JSONObject
            val w = "categories[$idx]"
            if (o == null) { errors += RestoreError(RestoreErrorCode.WRONG_TYPE, w); continue }
            val id = reqLong(o, "id", w, errors) ?: continue
            val name = reqString(o, "name", w, errors) ?: continue
            if (name.isBlank()) { errors += RestoreError(RestoreErrorCode.EMPTY_REQUIRED, "$w.name"); continue }
            if (name.charCount() > Limits.CATEGORY_NAME_MAX) errors += RestoreError(RestoreErrorCode.FIELD_TOO_LONG, "$w.name")
            val sort = optInt(o, "sortOrder", idx, w, errors)
            val active = optBool(o, "isActive", true, w, errors)
            if (!catIds.add(id)) errors += RestoreError(RestoreErrorCode.DUPLICATE_CATEGORY_ID, "$w.id=$id")
            if (!catNames.add(name)) errors += RestoreError(RestoreErrorCode.DUPLICATE_CATEGORY_NAME, "$w.name")
            categories += BackupCategory(id, name, sort, active)
        }

        val items = mutableListOf<BackupItem>()
        val itemIds = HashSet<Long>()
        for (idx in 0 until itemsJson.length()) {
            val o = itemsJson.opt(idx) as? JSONObject
            val w = "items[$idx]"
            if (o == null) { errors += RestoreError(RestoreErrorCode.WRONG_TYPE, w); continue }
            val id = reqLong(o, "id", w, errors) ?: continue
            val title = reqString(o, "title", w, errors) ?: continue
            val content = reqString(o, "content", w, errors) ?: continue
            val categoryId = reqLong(o, "categoryId", w, errors) ?: continue
            val createdAt = reqLong(o, "createdAt", w, errors) ?: continue
            val updatedAt = reqLong(o, "updatedAt", w, errors) ?: continue
            if (title.isBlank()) errors += RestoreError(RestoreErrorCode.EMPTY_REQUIRED, "$w.title")
            if (content.isBlank()) errors += RestoreError(RestoreErrorCode.EMPTY_REQUIRED, "$w.content")
            if (title.charCount() > Limits.TITLE_MAX) errors += RestoreError(RestoreErrorCode.FIELD_TOO_LONG, "$w.title")
            if (content.charCount() > Limits.CONTENT_MAX) errors += RestoreError(RestoreErrorCode.FIELD_TOO_LONG, "$w.content")
            val tags = optString(o, "tags", w, errors)
            val note = optString(o, "note", w, errors)
            if (tags.charCount() > Limits.TAGS_MAX) errors += RestoreError(RestoreErrorCode.FIELD_TOO_LONG, "$w.tags")
            if (note.charCount() > Limits.NOTE_MAX) errors += RestoreError(RestoreErrorCode.FIELD_TOO_LONG, "$w.note")
            if (!itemIds.add(id)) errors += RestoreError(RestoreErrorCode.DUPLICATE_ITEM_ID, "$w.id=$id")
            if (categoryId !in catIds) errors += RestoreError(RestoreErrorCode.MISSING_CATEGORY, "$w.categoryId=$categoryId")
            val lastUsed = if (!o.has("lastUsedAt") || o.isNull("lastUsedAt")) null else reqLong(o, "lastUsedAt", w, errors)
            items += BackupItem(
                id = id, title = title, content = content,
                typeLabel = ItemType.from(o.optString("typeLabel", "COMMAND")).name,
                categoryId = categoryId, tags = tags,
                isFavorite = optBool(o, "isFavorite", false, w, errors),
                isSensitive = optBool(o, "isSensitive", false, w, errors),
                variablesEnabled = optBool(o, "variablesEnabled", true, w, errors),
                pressEnterAfterInsert = optBool(o, "pressEnterAfterInsert", false, w, errors),
                note = note, createdAt = createdAt, updatedAt = updatedAt, lastUsedAt = lastUsed,
                useCount = optInt(o, "useCount", 0, w, errors).coerceAtLeast(0),
                customOrder = optInt(o, "customOrder", 0, w, errors),
                groupId = optString(o, "groupId", w, errors),
                groupTitle = optString(o, "groupTitle", w, errors),
                groupPinned = optBool(o, "groupPinned", false, w, errors),
                isPinned = optBool(o, "isPinned", false, w, errors)
            )
        }
        val settings = LinkedHashMap<String, String>()
        (root.opt("settings") as? JSONObject)?.let { s ->
            s.keys().forEach { k -> settings[k] = s.opt(k)?.toString() ?: "" }
        }
        if (errors.isNotEmpty()) return RestoreValidation.Invalid(errors)
        return RestoreValidation.Valid(
            BackupData(
                schemaVersion = schemaVersion,
                appVersion = root.optString("appVersion", ""),
                exportTimestamp = root.optString("exportTimestamp", ""),
                categories = categories, items = items, settings = settings
            )
        )
    }

    private fun invalid(code: RestoreErrorCode, where: String = "") =
        RestoreValidation.Invalid(listOf(RestoreError(code, where)))

    private fun reqLong(o: JSONObject, key: String, w: String, errors: MutableList<RestoreError>): Long? {
        if (!o.has(key) || o.isNull(key)) { errors += RestoreError(RestoreErrorCode.MISSING_FIELD, "$w.$key"); return null }
        val v = o.opt(key)
        return if (v is Int || v is Long) (v as Number).toLong() else {
            errors += RestoreError(RestoreErrorCode.WRONG_TYPE, "$w.$key"); null
        }
    }

    private fun reqString(o: JSONObject, key: String, w: String, errors: MutableList<RestoreError>): String? {
        if (!o.has(key) || o.isNull(key)) { errors += RestoreError(RestoreErrorCode.MISSING_FIELD, "$w.$key"); return null }
        val v = o.opt(key)
        return if (v is String) v else { errors += RestoreError(RestoreErrorCode.WRONG_TYPE, "$w.$key"); null }
    }

    private fun optString(o: JSONObject, key: String, w: String, errors: MutableList<RestoreError>): String {
        if (!o.has(key) || o.isNull(key)) return ""
        val v = o.opt(key)
        return if (v is String) v else { errors += RestoreError(RestoreErrorCode.WRONG_TYPE, "$w.$key"); "" }
    }

    private fun optInt(o: JSONObject, key: String, def: Int, w: String, errors: MutableList<RestoreError>): Int {
        if (!o.has(key) || o.isNull(key)) return def
        val v = o.opt(key)
        return if (v is Int || v is Long) (v as Number).toInt() else { errors += RestoreError(RestoreErrorCode.WRONG_TYPE, "$w.$key"); def }
    }

    private fun optBool(o: JSONObject, key: String, def: Boolean, w: String, errors: MutableList<RestoreError>): Boolean {
        if (!o.has(key) || o.isNull(key)) return def
        val v = o.opt(key)
        return if (v is Boolean) v else { errors += RestoreError(RestoreErrorCode.WRONG_TYPE, "$w.$key"); def }
    }
}
