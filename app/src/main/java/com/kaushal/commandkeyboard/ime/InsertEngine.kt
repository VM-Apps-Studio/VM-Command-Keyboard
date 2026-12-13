package com.kaushal.commandkeyboard.ime

/** Identifies the focused field. Any difference means the field changed. */
data class FieldKey(val packageName: String?, val fieldId: Int, val inputType: Int, val generation: Long)

/** The external field, fetched fresh for every insert. Implemented over InputConnection by the service. */
interface TargetField {
    /** Commits final text (replacing any selection). Returns what the API reports. */
    fun commitText(text: String): Boolean
    /** Sends a real Enter key (down + up). Returns whether the events could be delivered. */
    fun sendEnter(): Boolean
}

data class TargetSnapshot(val field: TargetField, val key: FieldKey)

enum class EnterResult { NOT_REQUESTED, DELIVERED, NOT_DELIVERED }

sealed class InsertOutcome {
    data class Inserted(val enter: EnterResult) : InsertOutcome()
    /** No connection, or input already finished. Nothing was changed. */
    data object NoConnection : InsertOutcome()
    /** Focus moved to another field since the keyboard opened. Nothing was changed. */
    data object FieldChanged : InsertOutcome()
    /** commitText returned false. Enter was not sent. */
    data object CommitFailed : InsertOutcome()
}

/**
 * The ONLY code path that touches the external app. Text and Enter are two separate operations, and
 * Enter is sent only after commitText succeeded. A "\n" inside text is never treated as Enter.
 */
class InsertEngine(private val currentTarget: () -> TargetSnapshot?) {
    fun insert(text: String, pressEnter: Boolean, expected: FieldKey?): InsertOutcome {
        val snap = currentTarget() ?: return InsertOutcome.NoConnection
        if (expected == null || snap.key != expected) return InsertOutcome.FieldChanged
        val committed = try { snap.field.commitText(text) } catch (e: RuntimeException) { false }
        if (!committed) return InsertOutcome.CommitFailed
        if (!pressEnter) return InsertOutcome.Inserted(EnterResult.NOT_REQUESTED)
        val sent = try { snap.field.sendEnter() } catch (e: RuntimeException) { false }
        return InsertOutcome.Inserted(if (sent) EnterResult.DELIVERED else EnterResult.NOT_DELIVERED)
    }
}
