package com.kaushal.commandkeyboard.update

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.ProgressBar
import androidx.core.content.FileProvider
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.kaushal.commandkeyboard.BuildConfig
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ui.common.dp
import com.kaushal.commandkeyboard.ui.common.lp
import com.kaushal.commandkeyboard.ui.common.margins
import com.kaushal.commandkeyboard.ui.common.text
import com.kaushal.commandkeyboard.ui.common.vertical
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class RemoteUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String = ""
)

/**
 * Manual-only VM Apps Studio Hybrid In-App Auto-Update checker.
 * Checks versions.json only when the user explicitly taps "Check for Updates".
 */
object AppUpdateChecker {
    const val APP_KEY = "VM-Command-Keyboard"
    const val MANIFEST_URL =
        "https://raw.githubusercontent.com/VM-Apps-Studio/vm-app-releases/main/versions.json"

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val DOWNLOAD_TIMEOUT_MS = 60_000

    fun checkForUpdates(activity: Activity, anchor: View) {
        val owner = activity as? LifecycleOwner ?: return
        val checkingDialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.update_check_title)
            .setMessage(R.string.update_checking)
            .setCancelable(false)
            .show()

        owner.lifecycleScope.launch {
            val info = fetchManifest()
            checkingDialog.dismiss()
            if (activity.isFinishing || activity.isDestroyed) return@launch

            if (info == null) {
                Snackbar.make(anchor, R.string.update_error, Snackbar.LENGTH_LONG).show()
                return@launch
            }

            if (info.versionCode > BuildConfig.VERSION_CODE) {
                showUpdateDialog(activity, anchor, owner, info)
            } else {
                Snackbar.make(
                    anchor,
                    activity.getString(R.string.update_up_to_date, BuildConfig.VERSION_NAME),
                    Snackbar.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun showUpdateDialog(
        activity: Activity,
        anchor: View,
        owner: LifecycleOwner,
        info: RemoteUpdateInfo
    ) {
        val body = activity.getString(
            R.string.update_available_body,
            BuildConfig.VERSION_NAME,
            info.versionName
        ) + if (info.notes.isNotBlank()) "\n\n${info.notes}" else ""

        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.update_available_title)
            .setMessage(body)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.update_download_install) { _, _ ->
                if (!ensureInstallPermission(activity, anchor)) return@setPositiveButton
                downloadAndInstall(activity, anchor, owner, info)
            }
            .show()
    }

    private fun ensureInstallPermission(activity: Activity, anchor: View): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !activity.packageManager.canRequestPackageInstalls()
        ) {
            MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.update_available_title)
                .setMessage(R.string.update_install_permission)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.update_open_settings) { _, _ ->
                    val intent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activity.packageName}")
                    )
                    activity.startActivity(intent)
                }
                .show()
            return false
        }
        return true
    }

    private fun downloadAndInstall(
        activity: Activity,
        anchor: View,
        owner: LifecycleOwner,
        info: RemoteUpdateInfo
    ) {
        val progress = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            isIndeterminate = true
        }
        val statusLabel = text(activity, R.string.update_downloading)
        val box = vertical(activity).apply {
            setPadding(activity.dp(24), activity.dp(12), activity.dp(24), activity.dp(8))
            addView(statusLabel, lp())
            addView(progress, lp().margins(activity, top = 12))
        }
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.update_available_title)
            .setView(box)
            .setCancelable(false)
            .show()

        owner.lifecycleScope.launch {
            val apkFile = downloadApk(activity, info.apkUrl) { pct ->
                activity.runOnUiThread {
                    if (pct in 0..100) {
                        progress.isIndeterminate = false
                        progress.progress = pct
                        statusLabel.text = activity.getString(R.string.update_downloading_pct, pct)
                    }
                }
            }
            dialog.dismiss()
            if (activity.isFinishing || activity.isDestroyed) return@launch

            if (apkFile == null || !apkFile.exists() || apkFile.length() == 0L) {
                Snackbar.make(anchor, R.string.update_error, Snackbar.LENGTH_LONG).show()
                return@launch
            }
            launchInstaller(activity, anchor, apkFile)
        }
    }

    private suspend fun fetchManifest(): RemoteUpdateInfo? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(MANIFEST_URL)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                useCaches = false
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) return@withContext null
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseManifest(raw)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    internal fun parseManifest(raw: String): RemoteUpdateInfo? {
        return try {
            val root = JSONObject(raw)
            val entry = root.optJSONObject(APP_KEY)
                ?: root.optJSONObject("apps")?.optJSONObject(APP_KEY)
                ?: return null
            val code = entry.optInt("versionCode", -1)
            val name = entry.optString("versionName", "").trim()
            val url = entry.optString("apkUrl", entry.optString("downloadUrl", "")).trim()
            val notes = entry.optString("notes", entry.optString("changelog", "")).trim()
            if (code <= 0 || name.isEmpty() || url.isEmpty()) return null
            RemoteUpdateInfo(code, name, url, notes)
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun downloadApk(
        activity: Activity,
        apkUrl: String,
        onProgress: (Int) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val dir = File(activity.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "update.apk")
            if (outFile.exists()) outFile.delete()

            val url = URL(apkUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = DOWNLOAD_TIMEOUT_MS
            }
            if (conn.responseCode !in 200..299) return@withContext null

            val total = conn.contentLengthLong
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        downloaded += n
                        if (total > 0) {
                            onProgress(((downloaded * 100L) / total).toInt().coerceIn(0, 100))
                        }
                    }
                    output.flush()
                }
            }
            outFile
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun launchInstaller(activity: Activity, anchor: View, apkFile: File) {
        try {
            val uri = FileProvider.getUriForFile(
                activity,
                "${activity.packageName}.updateprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(intent)
        } catch (_: Exception) {
            Snackbar.make(anchor, R.string.update_error, Snackbar.LENGTH_LONG).show()
        }
    }
}
