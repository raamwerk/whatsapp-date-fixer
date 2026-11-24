package app.wadatefixer.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate
import java.time.ZoneId

class ChangeLogTest {
    private val zone = ZoneId.of("Europe/Amsterdam")

    @Test
    fun `round trips rows, including awkward paths`() {
        val rows = listOf(
            LogRow("/storage/emulated/0/WhatsApp/IMG-20190312-WA0007.jpg", 1_700_000_000_000, 1_552_388_407_000, ChangeStatus.SUCCESS, ""),
            LogRow("/sdcard/a, \"quoted\" dir/VID-20200101-WA0001.mp4", 1, 2, ChangeStatus.SET_REJECTED, "File system refused, really"),
            LogRow("/sdcard/new\nline/IMG-20200101-WA0002.jpg", 3, 4, ChangeStatus.ERROR, "x"),
        )
        assertEquals(rows, ChangeLog.parse(ChangeLog.write(rows, zone)))
    }

    @Test
    fun `contains a header and human readable times`() {
        val csv = ChangeLog.write(listOf(LogRow("/p", 0, 1_552_388_407_000, ChangeStatus.SUCCESS, "")), zone)
        val lines = csv.split("\r\n")
        assertEquals(ChangeLog.HEADER.joinToString(","), lines[0])
        assertTrue(lines[1].contains("2019-03-12T12:00:07+01:00"), lines[1])
    }

    @Test
    fun `rows are built from an apply result`() {
        val change = PlannedChange("/p", "p", MediaKind.VIDEO, LocalDate.of(2019, 1, 1), 10, 20, null)
        val rows = ChangeLog.rows(ApplyResult(listOf(ChangeResult(change, ChangeStatus.FILE_MISSING))))
        assertEquals(listOf(LogRow("/p", 10, 20, ChangeStatus.FILE_MISSING, "")), rows)
    }

    @Test
    fun `rejects files that are not change logs`() {
        assertThrows<IllegalArgumentException> { ChangeLog.parse("a,b,c\r\n") }
    }
}
