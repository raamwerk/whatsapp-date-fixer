package app.wadatefixer.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class TargetTimeTest {
    private val amsterdam = ZoneId.of("Europe/Amsterdam")

    @Test
    fun `noon plus sequence seconds in local time`() {
        val instant = TargetTime.compute(LocalDate.of(2019, 3, 12), 7, amsterdam)
        assertEquals(LocalDateTime.of(2019, 3, 12, 12, 0, 7), instant.atZone(amsterdam).toLocalDateTime())
    }

    @Test
    fun `sequence zero is exactly noon`() {
        val instant = TargetTime.compute(LocalDate.of(2019, 3, 12), 0, amsterdam)
        assertEquals(LocalDateTime.of(2019, 3, 12, 12, 0, 0), instant.atZone(amsterdam).toLocalDateTime())
    }

    @Test
    fun `sequence is clamped to stay on the same day`() {
        val instant = TargetTime.compute(LocalDate.of(2019, 3, 12), Int.MAX_VALUE, amsterdam)
        assertEquals(LocalDateTime.of(2019, 3, 12, 23, 59, 59), instant.atZone(amsterdam).toLocalDateTime())
    }

    @Test
    fun `negative sequence is treated as zero`() {
        val instant = TargetTime.compute(LocalDate.of(2019, 3, 12), -5, amsterdam)
        assertEquals(LocalDateTime.of(2019, 3, 12, 12, 0, 0), instant.atZone(amsterdam).toLocalDateTime())
    }

    @Test
    fun `DST transition days keep the right local time`() {
        // Spring forward (2019-03-31) and fall back (2019-10-27) in Europe/Amsterdam.
        for (date in listOf(LocalDate.of(2019, 3, 31), LocalDate.of(2019, 10, 27))) {
            val instant = TargetTime.compute(date, 42, amsterdam)
            assertEquals(LocalDateTime.of(date, java.time.LocalTime.of(12, 0, 42)), instant.atZone(amsterdam).toLocalDateTime())
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["-12", "-10", "-03", "+00", "+05:30", "+09", "+12", "+14"])
    fun `result is on the filename date in the device zone for any offset`(offset: String) {
        val date = LocalDate.of(2020, 6, 15)
        val instant = TargetTime.compute(date, 9999, ZoneId.of(offset))
        assertEquals(date, instant.atZone(ZoneId.of(offset)).toLocalDate())
    }

    @ParameterizedTest
    @ValueSource(strings = ["-11", "-05", "+00", "+01", "+02", "+05:30", "+09", "+11"])
    fun `noon local time reads as the same date when converted to UTC`(offset: String) {
        val date = LocalDate.of(2020, 6, 15)
        val instant = TargetTime.compute(date, 0, ZoneId.of(offset))
        assertEquals(date, instant.atZone(ZoneOffset.UTC).toLocalDate())
    }

    @Test
    fun `amsterdam noon reads as the same date in UTC`() {
        val instant = TargetTime.compute(LocalDate.of(2020, 6, 15), 0, amsterdam)
        assertEquals(LocalDate.of(2020, 6, 15), instant.atZone(ZoneOffset.UTC).toLocalDate())
    }
}
