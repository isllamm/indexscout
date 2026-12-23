package io.github.isllamm.indexscout.recording

import androidx.sqlite.SQLiteStatement

/**
 * Passes every call to [statement] and calls [onRun] once per run.
 *
 * Room prepares a statement once and runs it many times, so a run starts at the first [step] after
 * the statement is created or [reset], not at `prepare`.
 */
internal class RecordingStatement(private val statement: SQLiteStatement, private val onRun: () -> Unit) :
    SQLiteStatement by statement {
    private var isNewRun = true

    override fun step(): Boolean {
        if (isNewRun) {
            isNewRun = false
            onRun()
        }
        return statement.step()
    }

    override fun reset() {
        isNewRun = true
        statement.reset()
    }
}
