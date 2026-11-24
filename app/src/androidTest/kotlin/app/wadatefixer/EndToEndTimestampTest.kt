package app.wadatefixer

import android.os.Environment
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.wadatefixer.core.ChangeStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Runs the real pipeline on a device/emulator against files in shared storage that are owned
 * by another uid (the shell), just like WhatsApp's files are on a real phone.
 */
@RunWith(AndroidJUnit4::class)
class EndToEndTimestampTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val zone = ZoneId.systemDefault()
    private val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "wadatefixer-e2e")

    private fun shell(command: String): String =
        instrumentation.uiAutomation.executeShellCommand(command).use { pfd ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().readText()
        }

    private fun millis(dt: LocalDateTime) = dt.atZone(zone).toInstant().toEpochMilli()

    @Before
    fun setUp() {
        shell("appops set ${context.packageName} MANAGE_EXTERNAL_STORAGE allow")
        val deadline = System.currentTimeMillis() + 5_000
        while (!Environment.isExternalStorageManager() && System.currentTimeMillis() < deadline) Thread.sleep(100)
        assertTrue("All files access was not granted", Environment.isExternalStorageManager())

        shell("rm -rf ${dir.path}")
        shell("mkdir -p ${dir.path}")
        // Created by the shell user, so the app does not own them. `touch -t` uses device local time.
        shell("touch -t 202406011433.10 ${dir.path}/IMG-20190312-WA0007.jpg")
        shell("touch -t 202406011433.10 ${dir.path}/VID-20200101-WA0001.mp4")
        shell("touch -t 201903121000.00 ${dir.path}/IMG-20190312-WA0001.jpg") // already correct
        shell("touch -t 202406011433.10 ${dir.path}/IMG-20191345-WA0001.jpg") // invalid date
        shell("touch -t 202406011433.10 ${dir.path}/IMG_20190312_101010.jpg") // not WhatsApp
        assertTrue("Test files were not created", File(dir, "IMG-20190312-WA0007.jpg").exists())
    }

    @After
    fun tearDown() {
        shell("rm -rf ${dir.path}")
    }

    @Test
    fun scanPlanApplyAndReindex() = runBlocking {
        val logDir = File(context.cacheDir, "e2e-logs").apply { deleteRecursively() }
        val pipeline = DateFixPipeline(context, root = dir, excludedDirs = emptySet(), logDir = logDir, zone = zone)

        val alreadyCorrect = File(dir, "IMG-20190312-WA0001.jpg")
        val untouchedBefore = alreadyCorrect.lastModified()
        val ignoredBefore = File(dir, "IMG_20190312_101010.jpg").lastModified()

        val plan = pipeline.scan()
        assertEquals(listOf("IMG-20190312-WA0007.jpg", "VID-20200101-WA0001.mp4"), plan.toChange.map { it.name })
        assertEquals(listOf("IMG-20190312-WA0001.jpg"), plan.alreadyCorrect.map { it.name })
        assertEquals(listOf("IMG-20191345-WA0001.jpg"), plan.invalid.map { it.name })

        val run = pipeline.apply(plan.toChange)
        assertEquals(listOf(ChangeStatus.SUCCESS, ChangeStatus.SUCCESS), run.apply.results.map { it.status })

        val expectedImage = millis(LocalDateTime.of(2019, 3, 12, 12, 0, 7))
        val expectedVideo = millis(LocalDateTime.of(2020, 1, 1, 12, 0, 1))
        assertEquals(expectedImage, File(dir, "IMG-20190312-WA0007.jpg").lastModified())
        assertEquals(expectedVideo, File(dir, "VID-20200101-WA0001.mp4").lastModified())
        assertEquals("already-correct file must not be touched", untouchedBefore, alreadyCorrect.lastModified())
        assertEquals("non-WhatsApp file must not be touched", ignoredBefore, File(dir, "IMG_20190312_101010.jpg").lastModified())

        assertTrue("media index update did not finish", run.mediaIndexUpdated)
        assertEquals(expectedImage / 1000, mediaStoreDateModified(File(dir, "IMG-20190312-WA0007.jpg")))
        assertEquals(expectedVideo / 1000, mediaStoreDateModified(File(dir, "VID-20200101-WA0001.mp4")))

        assertNotNull("log file was not written: ${run.logError}", run.logFile)
        assertTrue(run.logFile!!.readText().contains("IMG-20190312-WA0007.jpg"))

        // A second scan finds nothing left to do.
        val again = pipeline.scan()
        assertTrue(again.toChange.isEmpty())
        assertEquals(3, again.alreadyCorrect.size)
    }

    private fun mediaStoreDateModified(file: File): Long? {
        context.contentResolver.query(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
            arrayOf(MediaStore.MediaColumns.DATE_MODIFIED),
            "${MediaStore.MediaColumns.DATA} = ?",
            arrayOf(file.path),
            null,
        )?.use { c -> if (c.moveToFirst()) return c.getLong(0) }
        return null
    }
}
