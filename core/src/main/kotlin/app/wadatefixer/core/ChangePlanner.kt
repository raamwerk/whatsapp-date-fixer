package app.wadatefixer.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** What the scanner found on disk for one file. */
data class MediaFileInfo(
    val path: String,
    val name: String,
    val lastModifiedMillis: Long,
    /** EXIF date of a JPEG, if present. Read-only and informational; never written. */
    val exifDateTime: LocalDateTime? = null,
)

data class PlannedChange(
    val path: String,
    val name: String,
    val kind: MediaKind,
    val filenameDate: LocalDate,
    val oldMillis: Long,
    val newMillis: Long,
    val exifDateTime: LocalDateTime?,
)

data class InvalidFile(val path: String, val name: String, val reason: String)

data class ExifStats(
    /** Matched files that carry an EXIF date. */
    val withExifDate: Int,
    /** Of those, how many have an EXIF date on a different day than the filename date. */
    val exifDiffersFromFilename: Int,
)

data class Plan(
    val toChange: List<PlannedChange>,
    val alreadyCorrect: List<PlannedChange>,
    val invalid: List<InvalidFile>,
    val exifStats: ExifStats,
) {
    val matchedCount: Int get() = toChange.size + alreadyCorrect.size
}

object ChangePlanner {
    /**
     * Decides, for each file, whether its last-modified time must change.
     *
     * A file is left alone when the calendar day (in [zone]) of its current last-modified
     * already equals the filename date; time of day is ignored. The filename date always wins
     * over any EXIF date. Files that are not WhatsApp media names are ignored entirely.
     */
    fun plan(files: List<MediaFileInfo>, zone: ZoneId, today: LocalDate): Plan {
        val toChange = mutableListOf<PlannedChange>()
        val alreadyCorrect = mutableListOf<PlannedChange>()
        val invalid = mutableListOf<InvalidFile>()
        var withExif = 0
        var exifDiffers = 0

        for (file in files) {
            when (val parsed = FilenameDateParser.parse(file.name, today)) {
                ParseResult.NotMatching -> Unit
                is ParseResult.Invalid -> invalid += InvalidFile(file.path, file.name, parsed.reason)
                is ParseResult.Parsed -> {
                    if (file.exifDateTime != null) {
                        withExif++
                        if (!file.exifDateTime.toLocalDate().isEqual(parsed.date)) exifDiffers++
                    }
                    val currentDate = Instant.ofEpochMilli(file.lastModifiedMillis).atZone(zone).toLocalDate()
                    val change = PlannedChange(
                        path = file.path,
                        name = file.name,
                        kind = parsed.kind,
                        filenameDate = parsed.date,
                        oldMillis = file.lastModifiedMillis,
                        newMillis = TargetTime.compute(parsed.date, parsed.sequence, zone).toEpochMilli(),
                        exifDateTime = file.exifDateTime,
                    )
                    if (currentDate.isEqual(parsed.date)) alreadyCorrect += change else toChange += change
                }
            }
        }

        val byDateThenName = compareBy<PlannedChange>({ it.filenameDate }, { it.name }, { it.path })
        return Plan(
            toChange = toChange.sortedWith(byDateThenName),
            alreadyCorrect = alreadyCorrect.sortedWith(byDateThenName),
            invalid = invalid.sortedBy { it.name },
            exifStats = ExifStats(withExif, exifDiffers),
        )
    }
}
