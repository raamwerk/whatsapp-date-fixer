package app.wadatefixer.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class ExifDateTest {
    @Test
    fun `parses standard EXIF format`() {
        assertEquals(LocalDateTime.of(2019, 3, 12, 9, 41, 5), ExifDate.parse("2019:03:12 09:41:05"))
    }

    @Test
    fun `tolerates surrounding whitespace and trailing NULs`() {
        assertEquals(LocalDateTime.of(2019, 3, 12, 9, 41, 5), ExifDate.parse(" 2019:03:12 09:41:05\u0000"))
    }

    @Test
    fun `invalid values give null`() {
        assertNull(ExifDate.parse(null))
        assertNull(ExifDate.parse(""))
        assertNull(ExifDate.parse("    :  :     :  :  "))
        assertNull(ExifDate.parse("0000:00:00 00:00:00"))
        assertNull(ExifDate.parse("2019-03-12 09:41:05"))
        assertNull(ExifDate.parse("2019:13:12 09:41:05"))
    }

    @Test
    fun `prefers DateTimeOriginal over DateTime`() {
        assertEquals(LocalDateTime.of(2019, 1, 1, 0, 0), ExifDate.pick("2019:01:01 00:00:00", "2020:01:01 00:00:00"))
        assertEquals(LocalDateTime.of(2020, 1, 1, 0, 0), ExifDate.pick(null, "2020:01:01 00:00:00"))
        assertEquals(LocalDateTime.of(2020, 1, 1, 0, 0), ExifDate.pick("garbage", "2020:01:01 00:00:00"))
        assertNull(ExifDate.pick(null, null))
    }
}
