package com.kaushal.commandkeyboard.ui.importexport

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.kaushal.commandkeyboard.BuildConfig
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ckApp
import com.kaushal.commandkeyboard.domain.Limits
import com.kaushal.commandkeyboard.importexport.BackupCodec
import com.kaushal.commandkeyboard.importexport.BackupData
import com.kaushal.commandkeyboard.importexport.ImportParseResult
import com.kaushal.commandkeyboard.importexport.RestoreValidation
import com.kaushal.commandkeyboard.importexport.TextImport
import com.kaushal.commandkeyboard.ui.common.BaseActivity
import com.kaushal.commandkeyboard.ui.common.ButtonStyle
import com.kaushal.commandkeyboard.ui.common.Labels
import com.kaushal.commandkeyboard.ui.common.TextRole
import com.kaushal.commandkeyboard.ui.common.button
import com.kaushal.commandkeyboard.ui.common.card
import com.kaushal.commandkeyboard.ui.common.color
import com.kaushal.commandkeyboard.ui.common.dimen
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.formatCount
import com.kaushal.commandkeyboard.ui.common.lp
import com.kaushal.commandkeyboard.ui.common.margins
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.vertical
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** All file access goes through the system file picker (Storage Access Framework). No storage permission. */
class ImportExportActivity : BaseActivity() {
    private lateinit var body: LinearLayout
    private lateinit var status: android.widget.TextView
    private var pendingRestore: BackupData? = null

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) { setStatus(R.string.msg_cancelled, false); return@registerForActivityResult }
        lifecycleScope.launch {
            val ok = writeBackup(uri)
            setStatus(if (ok) R.string.export_done else R.string.export_failed, !ok)
        }
    }

    /** Safety backup written before a replacing restore. Restore only runs if this write succeeded. */
    private val safetyBackupLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val data = pendingRestore
        if (uri == null || data == null) { pendingRestore = null; setStatus(R.string.restore_cancelled_no_backup, true); return@registerForActivityResult }
        lifecycleScope.launch {
            if (!writeBackup(uri)) { pendingRestore = null; setStatus(R.string.restore_cancelled_backup_failed, true); return@launch }
            doRestore(data)
        }
    }

    private val restoreLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch { onRestorePicked(uri) }
    }

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch { onImportPicked(uri) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        body = vertical(this).apply { setPadding(dimen(R.dimen.space_screen_horizontal), dp(8), dimen(R.dimen.space_screen_horizontal), dimen(R.dimen.space_8)) }
        status = text(this, "", TextRole.BODY)
        body.addView(status, lp().margins(this, bottom = 8))
        section(R.string.ie_backup_title, R.string.ie_backup_body, R.string.action_export_backup) {
            exportLauncher.launch(backupFileName())
        }
        section(R.string.ie_restore_title, R.string.ie_restore_body, R.string.action_restore) {
            restoreLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        }
        section(R.string.ie_import_title, R.string.ie_import_body, R.string.action_import) {
            importLauncher.launch(arrayOf("application/json", "text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream"))
        }
        body.addView(text(this, R.string.ie_formats, TextRole.SMALL), lp().margins(this, top = 16))
        setScreen(R.string.screen_import_export, true, ScrollView(this).apply { addView(body) })
    }

    private fun section(title: Int, desc: Int, action: Int, onClick: () -> Unit) {
        val col = vertical(this, dimen(R.dimen.space_card_padding)).apply {
            addView(text(this@ImportExportActivity, title, TextRole.TITLE))
            addView(text(this@ImportExportActivity, desc), lp().margins(this@ImportExportActivity, top = 4))
            addView(button(this@ImportExportActivity, action) { onClick() }, lp(-2, -2).margins(this@ImportExportActivity, top = 8))
        }
        body.addView(card(this, col), lp().margins(this, top = 8))
    }

    private fun setStatus(res: Int, error: Boolean, vararg args: Any) {
        status.text = getString(res, *args)
        status.setTextColor(color(if (error) R.color.ck_error else R.color.ck_success))
    }

    private fun backupFileName(): String =
        "command-keyboard-backup-" + LocalDate.now().format(DateTimeFormatter.ofPattern("dd-MM-yyyy")) + ".json"

    private suspend fun writeBackup(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val data = ckApp.library.exportBackup(BuildConfig.VERSION_NAME, ckApp.settings.exportable())
            val bytes = BackupCodec.encode(data).toByteArray(Charsets.UTF_8)
            contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes); it.flush() } ?: return@withContext false
            true
        } catch (e: Exception) { false }
    }

    /** Reads at most 20 MB + 1 byte, so oversized files are rejected without loading them fully. */
    private suspend fun readLimited(uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream(); val buf = ByteArray(64 * 1024); var total = 0L
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    total += n; out.write(buf, 0, n)
                    if (total > Limits.BACKUP_MAX_BYTES) break
                }
                out.toByteArray()
            }
        } catch (e: Exception) { null }
    }

    private fun displayName(uri: Uri): String {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) ?: "" else ""
            } ?: ""
        } catch (e: Exception) { "" }
    }

    // ---------------- Restore ----------------

    private suspend fun onRestorePicked(uri: Uri) {
        val bytes = readLimited(uri) ?: run { setStatus(R.string.file_read_failed, true); return }
        val v = withContext(Dispatchers.Default) { BackupCodec.validate(bytes) }
        when (v) {
            is RestoreValidation.Invalid -> {
                val lines = v.errors.take(30).joinToString("\n") { e ->
                    Labels.restore(this, e.code) + if (e.where.isNotEmpty()) " (${e.where})" else ""
                } + if (v.errors.size > 30) "\n" + getString(R.string.more_errors, formatCount(v.errors.size - 30)) else ""
                setStatus(R.string.restore_rejected, true)
                MaterialAlertDialogBuilder(this).setTitle(R.string.restore_rejected).setMessage(lines)
                    .setPositiveButton(R.string.action_close, null).show()
            }
            is RestoreValidation.Valid -> showRestorePreview(v.data)
        }
    }

    private fun showRestorePreview(data: BackupData) {
        val backupFirst = CheckBox(this).apply { setText(R.string.restore_backup_first); isChecked = true; minHeight = dp(48) }
        val box = vertical(this).apply {
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(text(this@ImportExportActivity, getString(R.string.restore_preview,
                formatCount(data.items.size), formatCount(data.categories.size), data.exportTimestamp.ifEmpty { "-" })))
            addView(text(this@ImportExportActivity, R.string.restore_replace_warning).apply { setTextColor(color(R.color.ck_error)) },
                lp().margins(this@ImportExportActivity, top = 8))
            addView(backupFirst, lp())
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.restore_confirm_title).setView(box)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_restore) { _, _ ->
                if (backupFirst.isChecked) {
                    pendingRestore = data
                    safetyBackupLauncher.launch("before-restore-" + backupFileName())
                } else lifecycleScope.launch { doRestore(data) }
            }.show()
    }

    private suspend fun doRestore(data: BackupData) {
        pendingRestore = null
        try {
            ckApp.library.replaceAll(data)
            ckApp.settings.applyImported(data.settings)
            setStatus(R.string.restore_done, false, formatCount(data.items.size), formatCount(data.categories.size))
        } catch (e: Exception) {
            setStatus(R.string.restore_failed_unchanged, true)
        }
    }

    // ---------------- Import ----------------

    private suspend fun onImportPicked(uri: Uri) {
        val bytes = readLimited(uri) ?: run { setStatus(R.string.file_read_failed, true); return }
        if (bytes.size > Limits.BACKUP_MAX_BYTES) { setStatus(R.string.restore_err_too_large, true); return }
        val name = displayName(uri).lowercase()
        val mime = contentResolver.getType(uri) ?: ""
        val result: ImportParseResult = withContext(Dispatchers.Default) {
            when {
                name.endsWith(".json") || mime.contains("json") -> TextImport.parseJson(bytes)
                name.endsWith(".csv") || mime.contains("csv") || mime.contains("comma") -> TextImport.parseCsv(String(bytes, Charsets.UTF_8))
                else -> TextImport.parseTxt(String(bytes, Charsets.UTF_8))
            }
        }
        result.fileError?.let { setStatus(R.string.import_file_error, true, Labels.fileError(this, it)); return }
        val existing = ckApp.library.getCategories()
        val unknown = TextImport.unknownCategories(result.accepted, existing.map { it.name })
        val inactive = existing.filter { !it.isActive }.map { it.name }.toSet()
        showImportPreview(result, unknown, result.accepted.mapNotNull { it.categoryName }.distinct().filter { it in inactive })
    }

    private fun showImportPreview(result: ImportParseResult, unknown: List<String>, inactiveUsed: List<String>) {
        val createNew = CheckBox(this).apply {
            text = getString(R.string.import_create_categories, unknown.joinToString(", ")); isChecked = true; minHeight = dp(48)
        }
        val box = vertical(this).apply {
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(text(this@ImportExportActivity, getString(R.string.import_preview_counts, formatCount(result.accepted.size), formatCount(result.rejected.size))))
            if (unknown.isNotEmpty()) addView(createNew, lp())
            if (unknown.isNotEmpty() || inactiveUsed.isNotEmpty()) addView(text(this@ImportExportActivity, R.string.import_other_note, TextRole.SMALL), lp())
            if (result.rejected.isNotEmpty()) {
                addView(text(this@ImportExportActivity, R.string.import_rejected_title, TextRole.TITLE), lp().margins(this@ImportExportActivity, top = 12))
                val lines = result.rejected.take(100).joinToString("\n") {
                    getString(R.string.import_rejected_line, it.sourceLine, Labels.reject(this@ImportExportActivity, it.reason), it.preview)
                } + if (result.rejected.size > 100) "\n" + getString(R.string.more_errors, formatCount(result.rejected.size - 100)) else ""
                addView(text(this@ImportExportActivity, lines, TextRole.MONO), lp())
            }
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.import_preview_title)
            .setView(ScrollView(this).apply { addView(box) })
            .setNegativeButton(R.string.action_cancel) { _, _ -> setStatus(R.string.msg_cancelled, false) }
        if (result.accepted.isNotEmpty()) {
            dialog.setPositiveButton(getString(R.string.action_import_n, formatCount(result.accepted.size))) { _, _ ->
                lifecycleScope.launch {
                    try {
                        val n = ckApp.library.importCandidates(result.accepted, unknown.isNotEmpty() && createNew.isChecked)
                        setStatus(R.string.import_done, false, formatCount(n), formatCount(result.rejected.size))
                    } catch (e: Exception) {
                        setStatus(R.string.import_failed_unchanged, true)
                    }
                }
            }
        }
        dialog.show()
    }
}
