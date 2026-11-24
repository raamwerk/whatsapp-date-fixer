package app.wadatefixer.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

class MediaFinderTest {
    private val today = LocalDate.of(2026, 11, 24)

    @TempDir
    lateinit var root: File

    private fun touch(relative: String, modified: Long = 1_700_000_000_000L): File =
        File(root, relative).apply {
            parentFile.mkdirs()
            writeText("x")
            setLastModified(modified)
        }

    @Test
    fun `finds WhatsApp media anywhere in the tree, ignores other files`() {
        touch("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/IMG-20190312-WA0007.jpg")
        touch("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video/VID-20200101-WA0001.mp4")
        touch("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Sent/IMG-20210101-WA0002.jpg")
        touch("DCIM/Camera/IMG-20190312-WA0008.jpg")
        touch("DCIM/Camera/20231010_101010.jpg")
        touch("Pictures/IMG-20191345-WA0001.jpg") // invalid date: still collected so it can be reported
        touch("Music/PTT-20200101-WA0001.opus")

        val found = MediaFinder().find(root, today = today).map { it.name }.sorted()
        assertEquals(
            listOf(
                "IMG-20190312-WA0007.jpg",
                "IMG-20190312-WA0008.jpg",
                "IMG-20191345-WA0001.jpg",
                "IMG-20210101-WA0002.jpg",
                "VID-20200101-WA0001.mp4",
            ),
            found,
        )
    }

    @Test
    fun `records last-modified time and path`() {
        val file = touch("a/IMG-20190312-WA0007.jpg", modified = 1_600_000_000_000L)
        val info = MediaFinder().find(root, today = today).single()
        assertEquals(file.path, info.path)
        assertEquals(1_600_000_000_000L, info.lastModifiedMillis)
    }

    @Test
    fun `excluded directories are skipped`() {
        touch("Android/data/com.whatsapp/IMG-20190312-WA0001.jpg")
        touch("Android/obb/IMG-20190312-WA0002.jpg")
        touch("Android/media/IMG-20190312-WA0003.jpg")
        val found = MediaFinder().find(
            root,
            excludedDirs = setOf(File(root, "Android/data"), File(root, "Android/obb")),
            today = today,
        )
        assertEquals(listOf("IMG-20190312-WA0003.jpg"), found.map { it.name })
    }

    @Test
    fun `EXIF is read only for JPEGs and reader failures are tolerated`() {
        touch("IMG-20190312-WA0001.jpg")
        touch("IMG-20190312-WA0002.JPEG")
        touch("IMG-20190312-WA0003.png")
        touch("VID-20190312-WA0004.mp4")
        touch("IMG-20190312-WA0005.jpg")
        val asked = mutableListOf<String>()
        val exifDate = LocalDateTime.of(2018, 5, 5, 10, 0)
        val finder = MediaFinder { f ->
            asked += f.name
            if (f.name.endsWith("0005.jpg")) error("corrupt") else exifDate
        }
        val byName = finder.find(root, today = today).associateBy { it.name }
        assertEquals(setOf("IMG-20190312-WA0001.jpg", "IMG-20190312-WA0002.JPEG", "IMG-20190312-WA0005.jpg"), asked.toSet())
        assertEquals(exifDate, byName.getValue("IMG-20190312-WA0001.jpg").exifDateTime)
        assertEquals(exifDate, byName.getValue("IMG-20190312-WA0002.JPEG").exifDateTime)
        assertNull(byName.getValue("IMG-20190312-WA0003.png").exifDateTime)
        assertNull(byName.getValue("IMG-20190312-WA0005.jpg").exifDateTime)
    }

    @Test
    fun `reports progress`() {
        touch("a/b/IMG-20190312-WA0001.jpg")
        val progress = mutableListOf<MediaFinder.Progress>()
        MediaFinder().find(root, today = today) { progress += it }
        assertEquals(3, progress.last().directoriesScanned)
        assertEquals(1, progress.last().matchesFound)
        assertTrue(progress.size == 3)
    }

    @Test
    fun `missing root yields empty result`() {
        assertTrue(MediaFinder().find(File(root, "does-not-exist"), today = today).isEmpty())
    }
}
