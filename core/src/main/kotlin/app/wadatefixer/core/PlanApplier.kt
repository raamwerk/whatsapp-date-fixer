package app.wadatefixer.core

import kotlin.math.abs

/** Abstraction over the file system so the applier can be unit-tested. */
interface FileTimestamps {
    fun exists(path: String): Boolean

    /** Returns the last-modified time in epoch millis. */
    fun lastModified(path: String): Long

    /** Returns true if the file system accepted the new time. */
    fun setLastModified(path: String, millis: Long): Boolean
}

enum class ChangeStatus {
    SUCCESS,
    FILE_MISSING,
    SET_REJECTED,
    VERIFY_MISMATCH,
    ERROR,
}

data class ChangeResult(val change: PlannedChange, val status: ChangeStatus, val detail: String = "")

data class ApplyResult(val results: List<ChangeResult>) {
    val succeeded: List<ChangeResult> get() = results.filter { it.status == ChangeStatus.SUCCESS }
    val failed: List<ChangeResult> get() = results.filter { it.status != ChangeStatus.SUCCESS }
}

class PlanApplier(private val fs: FileTimestamps) {
    /**
     * Sets the last-modified time for each change (only the first [limit] when given) and
     * reads it back to verify. Never touches file contents.
     */
    fun apply(
        changes: List<PlannedChange>,
        limit: Int? = null,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): ApplyResult {
        val selected = if (limit != null) changes.take(limit) else changes
        val results = ArrayList<ChangeResult>(selected.size)
        selected.forEachIndexed { index, change ->
            results += applyOne(change)
            onProgress(index + 1, selected.size)
        }
        return ApplyResult(results)
    }

    private fun applyOne(change: PlannedChange): ChangeResult = try {
        when {
            !fs.exists(change.path) -> ChangeResult(change, ChangeStatus.FILE_MISSING)
            !fs.setLastModified(change.path, change.newMillis) ->
                ChangeResult(change, ChangeStatus.SET_REJECTED, "File system refused the new time")
            else -> {
                val actual = fs.lastModified(change.path)
                // Some file systems store whole seconds only; targets are whole seconds anyway.
                if (abs(actual - change.newMillis) < 1000) {
                    ChangeResult(change, ChangeStatus.SUCCESS)
                } else {
                    ChangeResult(change, ChangeStatus.VERIFY_MISMATCH, "Read back $actual, expected ${change.newMillis}")
                }
            }
        }
    } catch (e: Exception) {
        ChangeResult(change, ChangeStatus.ERROR, e.message ?: e.javaClass.simpleName)
    }
}
