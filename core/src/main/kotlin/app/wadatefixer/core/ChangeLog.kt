package app.wadatefixer.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** One row of the CSV audit log written after each run. */
data class LogRow(
    val path: String,
    val oldMillis: Long,
    val newMillis: Long,
    val status: ChangeStatus,
    val detail: String,
)

/**
 * CSV audit log (RFC 4180 quoting) with columns:
 * path, old_time, new_time, old_millis, new_millis, status, detail.
 * The millis columns make it possible to restore the original time if ever needed.
 */
object ChangeLog {
    val HEADER = listOf("path", "old_time", "new_time", "old_millis", "new_millis", "status", "detail")

    fun rows(result: ApplyResult): List<LogRow> = result.results.map {
        LogRow(it.change.path, it.change.oldMillis, it.change.newMillis, it.status, it.detail)
    }

    fun write(rows: List<LogRow>, zone: ZoneId): String {
        val fmt = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(zone)
        val sb = StringBuilder()
        sb.append(HEADER.joinToString(",")).append("\r\n")
        for (r in rows) {
            val fields = listOf(
                r.path,
                fmt.format(Instant.ofEpochMilli(r.oldMillis)),
                fmt.format(Instant.ofEpochMilli(r.newMillis)),
                r.oldMillis.toString(),
                r.newMillis.toString(),
                r.status.name,
                r.detail,
            )
            sb.append(fields.joinToString(",") { quote(it) }).append("\r\n")
        }
        return sb.toString()
    }

    fun parse(csv: String): List<LogRow> {
        val records = parseRecords(csv)
        require(records.isNotEmpty() && records.first() == HEADER) { "Not a change log: unexpected header" }
        return records.drop(1).map { f ->
            LogRow(
                path = f[0],
                oldMillis = f[3].toLong(),
                newMillis = f[4].toLong(),
                status = ChangeStatus.valueOf(f[5]),
                detail = f[6],
            )
        }
    }

    private fun quote(field: String): String =
        if (field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + field.replace("\"", "\"\"") + "\""
        } else {
            field
        }

    private fun parseRecords(csv: String): List<List<String>> {
        val records = mutableListOf<List<String>>()
        var fields = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < csv.length) {
            val c = csv[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < csv.length && csv[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> {
                        fields.add(field.toString())
                        field.clear()
                    }
                    '\r' -> Unit
                    '\n' -> {
                        fields.add(field.toString())
                        field.clear()
                        records.add(fields)
                        fields = mutableListOf()
                    }
                    else -> field.append(c)
                }
            }
            i++
        }
        if (field.isNotEmpty() || fields.isNotEmpty()) {
            fields.add(field.toString())
            records.add(fields)
        }
        return records
    }
}
