package app.wadatefixer

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wadatefixer.core.ChangePlanner
import app.wadatefixer.core.MediaFileInfo
import app.wadatefixer.ui.PreviewScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class PreviewScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val zone = ZoneId.of("Europe/Amsterdam")
    private fun millis(dt: LocalDateTime) = dt.atZone(zone).toInstant().toEpochMilli()
    private val transfer = millis(LocalDateTime.of(2026, 11, 20, 14, 33))

    private val plan = ChangePlanner.plan(
        listOf(
            MediaFileInfo("/s/IMG-20190312-WA0007.jpg", "IMG-20190312-WA0007.jpg", transfer, LocalDateTime.of(2018, 1, 1, 9, 0)),
            MediaFileInfo("/s/VID-20200101-WA0001.mp4", "VID-20200101-WA0001.mp4", transfer),
            MediaFileInfo("/s/IMG-20210505-WA0003.jpg", "IMG-20210505-WA0003.jpg", millis(LocalDateTime.of(2021, 5, 5, 8, 0))),
            MediaFileInfo("/s/IMG-20191345-WA0001.jpg", "IMG-20191345-WA0001.jpg", transfer),
        ),
        zone,
        LocalDate.of(2026, 11, 24),
    )

    private var testRuns = 0
    private var applyAlls = 0

    private fun show() = compose.setContent {
        MaterialTheme {
            PreviewScreen(plan, zone, testRunSize = 5, onTestRun = { testRuns++ }, onApplyAll = { applyAlls++ }, onRescan = {})
        }
    }

    @Test
    fun showsCountsAndChangesWithoutWritingAnything() {
        show()
        compose.onNodeWithTag("countToChange").assertTextContains("2 to change", substring = true)
        compose.onNodeWithTag("countCorrect").assertTextContains("1 already correct", substring = true)
        compose.onNodeWithTag("countInvalid").assertTextContains("1 with an invalid date", substring = true)
        compose.onNodeWithTag("exifStats").assertTextContains("1 of 3 files have an EXIF date", substring = true)
        compose.onNodeWithText("IMG-20190312-WA0007.jpg").assertIsDisplayed()
        compose.onNodeWithText("20 Nov 2026 14:33  →  12 Mar 2019 12:00:07", substring = true).assertIsDisplayed()
        assertEquals(0, testRuns)
        assertEquals(0, applyAlls)
    }

    @Test
    fun applyAllRequiresConfirmation() {
        show()
        compose.onNodeWithTag("applyAll").performClick()
        assertEquals(0, applyAlls)
        compose.onNodeWithText("Change 2 files?").assertIsDisplayed()
        compose.onNodeWithTag("confirmApplyAll").performClick()
        assertEquals(1, applyAlls)
        assertEquals(0, testRuns)
    }

    @Test
    fun testRunButtonIsCappedAtPlanSize() {
        show()
        compose.onNodeWithTag("testRun").assertTextContains("Test on 2 files").performClick()
        assertEquals(1, testRuns)
        assertEquals(0, applyAlls)
    }
}
