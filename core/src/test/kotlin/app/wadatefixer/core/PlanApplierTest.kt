package app.wadatefixer.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.file.Path
import java.time.LocalDate
import org.junit.jupiter.api.io.TempDir

class PlanApplierTest {
    private class FakeFs(
        val times: MutableMap<String, Long>,
        val reject: Set<String> = emptySet(),
        val ignoreWrites: Set<String> = emptySet(),
        val throwOn: Set<String> = emptySet(),
    ) : FileTimestamps {
        val writes = mutableListOf<String>()
        override fun exists(path: String) = path in times
        override fun lastModified(path: String) = times.getValue(path)
        override fun setLastModified(path: String, millis: Long): Boolean {
            if (path in throwOn) throw SecurityException("denied")
            writes += path
            if (path in reject) return false
            if (path !in ignoreWrites) times[path] = millis
            return true
        }
    }

    private fun change(path: String, old: Long = 5_000_000L, new: Long = 1_000_000L) =
        PlannedChange(path, path, MediaKind.IMAGE, LocalDate.of(2019, 1, 1), old, new, null)

    @Test
    fun `successful change is verified by reading back`() {
        val fs = FakeFs(mutableMapOf("a" to 5_000_000L))
        val result = PlanApplier(fs).apply(listOf(change("a")))
        assertEquals(listOf(ChangeStatus.SUCCESS), result.results.map { it.status })
        assertEquals(1_000_000L, fs.times["a"])
    }

    @Test
    fun `failures are classified and do not stop the run`() {
        val fs = FakeFs(
            times = mutableMapOf("ok" to 0L, "rejected" to 0L, "ignored" to 0L, "throws" to 0L),
            reject = setOf("rejected"),
            ignoreWrites = setOf("ignored"),
            throwOn = setOf("throws"),
        )
        val changes = listOf("missing", "rejected", "ignored", "throws", "ok").map { change(it) }
        val result = PlanApplier(fs).apply(changes)
        assertEquals(
            listOf(
                ChangeStatus.FILE_MISSING,
                ChangeStatus.SET_REJECTED,
                ChangeStatus.VERIFY_MISMATCH,
                ChangeStatus.ERROR,
                ChangeStatus.SUCCESS,
            ),
            result.results.map { it.status },
        )
        assertEquals(1, result.succeeded.size)
        assertEquals(4, result.failed.size)
    }

    @Test
    fun `limit applies only the first N changes`() {
        val fs = FakeFs((1..10).associate { "f$it" to 0L }.toMutableMap())
        val changes = (1..10).map { change("f$it") }
        val progress = mutableListOf<Pair<Int, Int>>()
        val result = PlanApplier(fs).apply(changes, limit = 5) { done, total -> progress += done to total }
        assertEquals(5, result.results.size)
        assertEquals(listOf("f1", "f2", "f3", "f4", "f5"), fs.writes)
        assertEquals((1..5).map { it to 5 }, progress)
    }

    @Test
    fun `sub-second rounding by the file system still counts as success`() {
        val fs = object : FileTimestamps {
            var t = 0L
            override fun exists(path: String) = true
            override fun lastModified(path: String) = t
            override fun setLastModified(path: String, millis: Long): Boolean { t = millis / 1000 * 1000; return true }
        }
        val result = PlanApplier(fs).apply(listOf(change("a", new = 1_000_999L)))
        assertEquals(ChangeStatus.SUCCESS, result.results.single().status)
    }

    @Test
    fun `works against the real JVM file system and leaves contents untouched`(@TempDir dir: Path) {
        val file = File(dir.toFile(), "IMG-20190312-WA0007.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val fs = object : FileTimestamps {
            override fun exists(path: String) = File(path).exists()
            override fun lastModified(path: String) = File(path).lastModified()
            override fun setLastModified(path: String, millis: Long) = File(path).setLastModified(millis)
        }
        val target = 1_552_388_407_000L
        val result = PlanApplier(fs).apply(listOf(change(file.path, old = file.lastModified(), new = target)))
        assertEquals(ChangeStatus.SUCCESS, result.results.single().status)
        assertEquals(target, file.lastModified())
        assertEquals(listOf<Byte>(1, 2, 3, 4), file.readBytes().toList())
    }
}
