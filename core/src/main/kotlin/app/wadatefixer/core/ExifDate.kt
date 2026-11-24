package app.wadatefixer.core

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** Parses EXIF date strings (`yyyy:MM:dd HH:mm:ss`). Blank, zeroed or malformed values give null. */
object ExifDate {
    private val format = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")

    fun parse(value: String?): LocalDateTime? {
        val trimmed = value?.trim()?.trimEnd('\u0000') ?: return null
        if (trimmed.isEmpty()) return null
        return try {
            LocalDateTime.parse(trimmed, format)
        } catch (e: DateTimeParseException) {
            null
        }
    }

    /** Prefers DateTimeOriginal, falls back to DateTime. */
    fun pick(dateTimeOriginal: String?, dateTime: String?): LocalDateTime? = parse(dateTimeOriginal) ?: parse(dateTime)
}
