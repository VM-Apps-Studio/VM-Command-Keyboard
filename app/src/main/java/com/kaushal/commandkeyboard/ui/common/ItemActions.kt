package com.kaushal.commandkeyboard.ui.common

import android.os.Build
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.kaushal.commandkeyboard.R
import com.kaushal.commandkeyboard.ckApp
import com.kaushal.commandkeyboard.data.db.ItemEntity
import kotlinx.coroutines.launch

/** Item actions shared by the library and the preview screen (one implementation). */
class ItemActions(private val activity: AppCompatActivity, private val snackbarAnchor: () -> View) {
    private val repo = activity.ckApp.library

    fun toggleFavorite(item: ItemEntity) {
        activity.lifecycleScope.launch { repo.setFavorite(item.id, !item.isFavorite) }
    }

    fun duplicate(item: ItemEntity) {
        activity.lifecycleScope.launch {
            val id = repo.duplicate(item.id, activity.getString(R.string.copy_suffix))
            snack(if (id != null) R.string.msg_duplicated else R.string.msg_action_failed)
        }
    }

    /** Copies the content exactly as saved. Used by the list Copy button and the Preview screen. Nothing else happens. */
    fun copy(item: ItemEntity) {
        copyToClipboard(activity, item.title, item.content, item.isSensitive)
        confirmCopied()
    }

    /** Android 13+ already shows its own "Copied" bubble; a second message there would just be noise. */
    private fun confirmCopied() { if (Build.VERSION.SDK_INT < 33) snack(R.string.msg_copied) }

    /** Confirm, delete, then offer Undo for 10 seconds. */
    fun delete(item: ItemEntity, after: (() -> Unit)? = null) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.delete_confirm_title)
            .setMessage(activity.getString(R.string.delete_confirm_message, item.title))
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                activity.lifecycleScope.launch {
                    val removed = repo.delete(item.id)
                    if (removed == null) { snack(R.string.msg_action_failed); return@launch }
                    after?.invoke()
                    Snackbar.make(snackbarAnchor(), R.string.msg_deleted, UNDO_MS)
                        .setAction(R.string.action_undo) {
                            activity.ckApp.appScope.launch {
                                val ok = repo.undoDelete(removed)
                                if (!ok) Snackbar.make(snackbarAnchor(), R.string.msg_action_failed, Snackbar.LENGTH_LONG).show()
                            }
                        }.show()
                }
            }.show()
    }

    private fun snack(res: Int) = Snackbar.make(snackbarAnchor(), res, Snackbar.LENGTH_SHORT).show()

    companion object { const val UNDO_MS = 10_000 }
}
