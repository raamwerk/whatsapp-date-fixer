package app.wadatefixer.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.LocalDate

class FilenameDateParserTest {
    private val today = LocalDate.of(2026, 11, 24)

    private fun parse(name: String) = FilenameDateParser.parse(name, today)

    @Test
    fun `parses image name`() {
        assertEquals(
            ParseResult.Parsed(MediaKind.IMAGE, LocalDate.of(2019, 3, 12), 7),
            parse("IMG-20190312-WA0007.jpg"),
        )
    }

    @Test
    fun `parses video name`() {
        assertEquals(
            ParseResult.Parsed(MediaKind.VIDEO, LocalDate.of(2021, 12, 31), 123),
            parse("VID-20211231-WA0123.mp4"),
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["jpg", "jpeg", "png", "webp", "gif", "mp4", "3gp", "mov", "JPG"])
    fun `accepts any extension`(ext: String) {
        assertInstanceOf(ParseResult.Parsed::class.java, parse("IMG-20200101-WA0001.$ext"))
    }

    @Test
    fun `anything may follow WA, leading digits are the sequence`() {
        assertEquals(
            ParseResult.Parsed(MediaKind.IMAGE, LocalDate.of(2020, 5, 6), 12),
            parse("IMG-20200506-WA0012(1).jpg"),
        )
        assertEquals(
            ParseResult.Parsed(MediaKind.IMAGE, LocalDate.of(2020, 5, 6), 0),
            parse("IMG-20200506-WA.jpg"),
        )
        assertEquals(
            ParseResult.Parsed(MediaKind.IMAGE, LocalDate.of(2020, 5, 6), 0),
            parse("IMG-20200506-WA0000.jpg"),
        )
    }

    @Test
    fun `huge sequence does not overflow`() {
        val result = parse("IMG-20200506-WA99999999999999.jpg") as ParseResult.Parsed
        assertEquals(Int.MAX_VALUE, result.sequence)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "STK-20200101-WA0001.webp", // stickers
            "PTT-20200101-WA0001.opus", // voice notes
            "AUD-20200101-WA0001.mp3",
            "DOC-20200101-WA0001.pdf",
            "img-20200101-WA0001.jpg", // lowercase prefix
            "IMG-20200101-wa0001.jpg", // lowercase WA
            "IMG-20200101-0001.jpg", // no WA marker
            "IMG-2020011-WA0001.jpg", // 7 digits
            "IMG-202001011-WA0001.jpg", // 9 digits
            "IMG-20200101-WA0001", // no extension
            "IMG_20200101_123456.jpg", // camera name
            "20200101_123456.mp4",
            "xIMG-20200101-WA0001.jpg",
        ],
    )
    fun `ignores names that are not WhatsApp media`(name: String) {
        assertEquals(ParseResult.NotMatching, parse(name))
    }

    @ParameterizedTest
    @ValueSource(strings = ["IMG-20191345-WA0001.jpg", "IMG-20190230-WA0001.jpg", "IMG-20190000-WA0001.jpg", "VID-20230229-WA0001.mp4"])
    fun `impossible dates are invalid`(name: String) {
        val result = parse(name)
        assertInstanceOf(ParseResult.Invalid::class.java, result)
        assertTrue((result as ParseResult.Invalid).reason.contains("not a valid calendar date"))
    }

    @Test
    fun `leap day is valid`() {
        assertInstanceOf(ParseResult.Parsed::class.java, parse("IMG-20240229-WA0001.jpg"))
    }

    @Test
    fun `dates before WhatsApp existed are invalid`() {
        assertInstanceOf(ParseResult.Invalid::class.java, parse("IMG-20081231-WA0001.jpg"))
        assertInstanceOf(ParseResult.Parsed::class.java, parse("IMG-20090101-WA0001.jpg"))
    }

    @Test
    fun `future dates are invalid, today is valid`() {
        assertInstanceOf(ParseResult.Parsed::class.java, parse("IMG-20261124-WA0001.jpg"))
        assertInstanceOf(ParseResult.Invalid::class.java, parse("IMG-20261125-WA0001.jpg"))
    }
}
