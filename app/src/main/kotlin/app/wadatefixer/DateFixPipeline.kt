package app.wadatefixer

import android.content.Context
import app.wadatefixer.core.ApplyResult
import app.wadatefixer.core.ChangeLog
import app.wadatefixer.core.ChangePlanner
import app.wadatefixer.core.FileTimestamps
import app.wadatefixer.core.MediaFinder
import app.wadatefixer.core.Plan
import app.wadatefixer.core.PlanApplier
import app.wadatefixer.core.PlannedChange
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Scan → plan → apply → re-index → log. Shared by the UI and the instrumented end-to-end test. */
class DateFixPipeline(
    private val context: Context,
    private val root: File = AndroidStorage.root,
    private val excludedDirs: Set<File> = AndroidStorage.excludedDirs,
    private val logDir: File = AndroidStorage.logDir,
    private val fs: FileTimestamps = AndroidFileTimestamps,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    data class RunResult(
        val apply: ApplyResult,
        val mediaIndexUpdated: Boolean,
        val logFile: File?,
        val logError: String?,
    )

    /** Read-only: finds files and decides what would change. Writes nothing. */
    fun scan(onProgress: (MediaFinder.Progress) -> Unit = {}): Plan {
        val today = LocalDate.now(zone)
        val files = MediaFinder(::readExifDate).find(root, excludedDirs, today, onProgress)
        return ChangePlanner.plan(files, zone, today)
    }

    suspend fun apply(
        changes: List<PlannedChange>,
        limit: Int? = null,
        onApplyProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
        onIndexProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): RunResult {
        val result = PlanApplier(fs).apply(changes, limit, onApplyProgress)
        val indexed = rescanMediaIndex(context, result.succeeded.map { it.change.path }, onIndexProgress)
        val (logFile, logError) = writeLog(result)
        return RunResult(result, indexed, logFile, logError)
    }

    private fun writeLog(result: ApplyResult): Pair<File?, String?> = try {
        logDir.mkdirs()
        val stamp = LocalDateTime.now(zone).format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        val file = File(logDir, "run-$stamp.csv")
        file.writeText(ChangeLog.write(ChangeLog.rows(result), zone))
        file to null
    } catch (e: Exception) {
        null to (e.message ?: e.javaClass.simpleName)
    }
}
