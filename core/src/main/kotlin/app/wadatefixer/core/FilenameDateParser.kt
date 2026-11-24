package app.wadatefixer.core

import java.time.DateTimeException
import java.time.LocalDate

enum class MediaKind { IMAGE, VIDEO }

sealed interface ParseResult {
    /** Filename has the WhatsApp pattern and a valid date. */
    data class Parsed(val kind: MediaKind, val date: LocalDate, val sequence: Int) : ParseResult

    /** Filename has the WhatsApp pattern, but the date part is unusable. */
    data class Invalid(val reason: String) : ParseResult

    /** Filename is not a WhatsApp media name at all; ignored entirely. */
    data object NotMatching : ParseResult
}

/**
 * Parses WhatsApp media filenames of the form `IMG-yyyyMMdd-WA*.*` and `VID-yyyyMMdd-WA*.*`.
 *
 * Matching is case-sensitive on the `IMG`/`VID`/`WA` markers, exactly as WhatsApp writes them.
 * Anything may follow `WA` (usually a 4-digit sequence number such as `0007`, sometimes with
 * suffixes like `(1)` added by file managers); its leading digits are used as sequence number.
 */
object FilenameDateParser {
    /** WhatsApp launched in 2009; earlier dates cannot be real WhatsApp media. */
    val EARLIEST_DATE: LocalDate = LocalDate.of(2009, 1, 1)

    private val pattern = Regex("""^(IMG|VID)-(\d{8})-WA(.*)\.[^.]+$""")
    private val leadingDigits = Regex("""^\d+""")

    fun parse(fileName: String, today: LocalDate): ParseResult {
        val match = pattern.matchEntire(fileName) ?: return ParseResult.NotMatching
        val (prefix, digits, rest) = match.destructured
        val kind = if (prefix == "IMG") MediaKind.IMAGE else MediaKind.VIDEO

        val date = try {
            LocalDate.of(
                digits.substring(0, 4).toInt(),
                digits.substring(4, 6).toInt(),
                digits.substring(6, 8).toInt(),
            )
        } catch (e: DateTimeException) {
            return ParseResult.Invalid("\"$digits\" is not a valid calendar date")
        }
        if (date.isBefore(EARLIEST_DATE)) {
            return ParseResult.Invalid("$date is before WhatsApp existed")
        }
        if (date.isAfter(today)) {
            return ParseResult.Invalid("$date is in the future")
        }

        val sequence = leadingDigits.find(rest)?.value
            ?.trimStart('0')?.ifEmpty { "0" }
            ?.let { if (it.length > 9) Int.MAX_VALUE else it.toInt() }
            ?: 0
        return ParseResult.Parsed(kind, date, sequence)
    }
}
