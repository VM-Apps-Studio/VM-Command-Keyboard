package com.kaushal.commandkeyboard

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Saves the stack trace of any crash to a private file, and shows it once at the next app start
 * (with a Copy button). Stays on the phone; nothing is sent anywhere (the app has no INTERNET permission).
 */
object CrashReport {
    private const val PREFS = "crash_report"
    private const val KEY = "last"

    fun install(app: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try { save(app, error) } catch (_: Throwable) {}
            previous?.uncaughtException(thread, error)
        }
    }

    fun record(ctx: Context, t: Throwable) {
        try { save(ctx, t) } catch (_: Throwable) {}
    }

    private fun save(ctx: Context, t: Throwable) {
        val text = "v" + BuildConfig.VERSION_NAME + "\n" + t.stackTraceToString().take(6000)
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, text).commit()
    }

    fun showIfAny(activity: Activity) {
        val prefs = activity.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val text = prefs.getString(KEY, null) ?: return
        prefs.edit().remove(KEY).apply()
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.crash_title)
            .setMessage(text.take(1800))
            .setNegativeButton(R.string.action_close, null)
            .setPositiveButton(R.string.crash_copy) { _, _ ->
                val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("crash", text))
            }
            .show()
    }
}
