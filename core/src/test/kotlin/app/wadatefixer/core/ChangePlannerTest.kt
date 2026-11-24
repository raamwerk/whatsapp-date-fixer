package app.wadatefixer.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ChangePlannerTest {
    private val zone = ZoneId.of("Europe/Amsterdam")
    private val today = LocalDate.of(2026, 11, 24)
    private val transferDay = LocalDateTime.of(2026, 11, 20, 14, 33, 10)

    private fun millis(dt: LocalDateTime) = dt.atZone(zone).toInstant().toEpochMilli()

    private fun file(name: String, modified: LocalDateTime = transferDay, exif: LocalDateTime? = null) =
        MediaFileInfo("/storage/emulated/0/WhatsApp/$name", name, millis(modified), exif)

    private fun plan(vararg files: MediaFileInfo) = ChangePlanner.plan(files.toList(), zone, today)

    @Test
    fun `file with wrong date is planned for change to noon plus sequence`() {
        val result = plan(file("IMG-20190312-WA0007.jpg"))
        assertEquals(1, result.toChange.size)
        val change = result.toChange.single()
        assertEquals(millis(transferDay), change.oldMillis)
        assertEquals(millis(LocalDateTime.of(2019, 3, 12, 12, 0, 7)), change.newMillis)
        assertEquals(MediaKind.IMAGE, change.kind)
        assertEquals(LocalDate.of(2019, 3, 12), change.filenameDate)
    }

    @Test
    fun `file whose last-modified is already on the filename date is left alone, regardless of time`() {
        val result = plan(
            file("IMG-20190312-WA0001.jpg", LocalDateTime.of(2019, 3, 12, 0, 0, 0)),
            file("IMG-20190312-WA0002.jpg", LocalDateTime.of(2019, 3, 12, 23, 59, 59)),
            file("VID-20190312-WA0003.mp4", LocalDateTime.of(2019, 3, 12, 8, 15, 0)),
        )
        assertEquals(0, result.toChange.size)
        assertEquals(3, result.alreadyCorrect.size)
    }

    @Test
    fun `skip rule edges - one minute either side of the day is changed`() {
        val result = plan(
            file("IMG-20190312-WA0001.jpg", LocalDateTime.of(2019, 3, 11, 23, 59, 0)),
            file("IMG-20190312-WA0002.jpg", LocalDateTime.of(2019, 3, 13, 0, 0, 0)),
        )
        assertEquals(2, result.toChange.size)
        assertEquals(0, result.alreadyCorrect.size)
    }

    @Test
    fun `skip rule uses the given zone, not UTC`() {
        // 2019-03-12 00:30 in Amsterdam is 2019-03-11 23:30 UTC: must count as correct.
        val result = plan(file("IMG-20190312-WA0001.jpg", LocalDateTime.of(2019, 3, 12, 0, 30)))
        assertEquals(1, result.alreadyCorrect.size)
    }

    @Test
    fun `non WhatsApp files are ignored and invalid names are reported`() {
        val result = plan(
            file("IMG_20190312_101010.jpg"),
            file("STK-20190312-WA0001.webp"),
            file("IMG-20191345-WA0001.jpg"),
            file("IMG-20190312-WA0001.jpg"),
        )
        assertEquals(1, result.toChange.size)
        assertEquals(0, result.alreadyCorrect.size)
        assertEquals(1, result.invalid.size)
        assertEquals("IMG-20191345-WA0001.jpg", result.invalid.single().name)
        assertEquals(1, result.matchedCount)
    }

    @Test
    fun `filename date wins over EXIF`() {
        val exif = LocalDateTime.of(2017, 8, 1, 9, 30)
        val result = plan(file("IMG-20190312-WA0007.jpg", exif = exif))
        val change = result.toChange.single()
        assertEquals(millis(LocalDateTime.of(2019, 3, 12, 12, 0, 7)), change.newMillis)
        assertEquals(exif, change.exifDateTime)
    }

    @Test
    fun `EXIF stats count files with EXIF and those differing from the filename date`() {
        val result = plan(
            file("IMG-20190312-WA0001.jpg", exif = LocalDateTime.of(2019, 3, 12, 9, 0)),
            file("IMG-20190312-WA0002.jpg", exif = LocalDateTime.of(2018, 1, 1, 9, 0)),
            file("IMG-20190312-WA0003.jpg", LocalDateTime.of(2019, 3, 12, 10, 0), exif = LocalDateTime.of(2017, 1, 1, 9, 0)),
            file("IMG-20190312-WA0004.jpg"),
            file("IMG-20191345-WA0005.jpg", exif = LocalDateTime.of(2017, 1, 1, 9, 0)), // invalid: not counted
        )
        assertEquals(ExifStats(withExifDate = 3, exifDiffersFromFilename = 2), result.exifStats)
    }

    @Test
    fun `changes are sorted by date then name`() {
        val result = plan(
            file("VID-20200101-WA0002.mp4"),
            file("IMG-20190101-WA0001.jpg"),
            file("IMG-20200101-WA0001.jpg"),
        )
        assertEquals(
            listOf("IMG-20190101-WA0001.jpg", "IMG-20200101-WA0001.jpg", "VID-20200101-WA0002.mp4"),
            result.toChange.map { it.name },
        )
    }

    @Test
    fun `empty input gives empty plan`() {
        val result = plan()
        assertTrue(result.toChange.isEmpty() && result.alreadyCorrect.isEmpty() && result.invalid.isEmpty())
        assertEquals(ExifStats(0, 0), result.exifStats)
    }
}
