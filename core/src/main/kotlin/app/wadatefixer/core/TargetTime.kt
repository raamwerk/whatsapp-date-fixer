package app.wadatefixer.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Computes the timestamp to assign to a file: 12:00:00 local time on the filename date,
 * plus one second per WhatsApp sequence number so same-day items keep their order.
 *
 * Noon is used because it stays on the same calendar day in every timezone offset
 * (UTC-12 .. UTC+14), so services converting to UTC never show a different date.
 */
object TargetTime {
    /** Largest offset that keeps the time on the same day: 12:00:00 + 43199 s = 23:59:59. */
    const val MAX_SEQUENCE_SECONDS = 43_199

    fun compute(date: LocalDate, sequence: Int, zone: ZoneId): Instant {
        val seconds = sequence.coerceIn(0, MAX_SEQUENCE_SECONDS).toLong()
        val zoned = LocalDateTime.of(date, LocalTime.NOON).plusSeconds(seconds).atZone(zone)
        // A DST gap late in the evening could push the zoned time past midnight;
        // fall back to plain noon in that (theoretical) case.
        return if (zoned.toLocalDate().isEqual(date)) {
            zoned.toInstant()
        } else {
            LocalDateTime.of(date, LocalTime.NOON).atZone(zone).toInstant()
        }
    }
}
