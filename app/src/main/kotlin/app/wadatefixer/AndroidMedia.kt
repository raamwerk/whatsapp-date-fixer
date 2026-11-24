package app.wadatefixer

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import androidx.exifinterface.media.ExifInterface
import app.wadatefixer.core.ExifDate
import app.wadatefixer.core.FileTimestamps
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/** Real file system access through java.io.File (requires All files access for WhatsApp's files). */
object AndroidFileTimestamps : FileTimestamps {
    override fun exists(path: String) = File(path).isFile
    override fun lastModified(path: String) = File(path).lastModified()
    override fun setLastModified(path: String, millis: Long) = File(path).setLastModified(millis)
}

object AndroidStorage {
    val root: File get() = Environment.getExternalStorageDirectory()

    /** App-private areas that are not accessible (and never hold WhatsApp's shared media). */
    val excludedDirs: Set<File> get() = setOf(File(root, "Android/data"), File(root, "Android/obb"))

    val logDir: File get() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "WhatsAppDateFixer")

    fun hasAllFilesAccess(): Boolean = Environment.isExternalStorageManager()
}

/** Reads (never writes) the EXIF capture date of a JPEG. */
fun readExifDate(file: File): LocalDateTime? {
    val exif = ExifInterface(file.path)
    return ExifDate.pick(
        exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL),
        exif.getAttribute(ExifInterface.TAG_DATETIME),
    )
}

/**
 * Asks MediaStore to re-index the given files so its DATE_MODIFIED column picks up the new
 * last-modified times. Returns false if indexing did not finish within the timeout.
 */
suspend fun rescanMediaIndex(
    context: Context,
    paths: List<String>,
    onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
): Boolean {
    val done = AtomicInteger(0)
    for (chunk in paths.chunked(200)) {
        val finished = withTimeoutOrNull(120_000) {
            suspendCancellableCoroutine { cont ->
                val remaining = AtomicInteger(chunk.size)
                MediaScannerConnection.scanFile(context.applicationContext, chunk.toTypedArray(), null) { _, _ ->
                    onProgress(done.incrementAndGet(), paths.size)
                    if (remaining.decrementAndGet() == 0 && cont.isActive) cont.resume(Unit)
                }
            }
        }
        if (finished == null) return false
    }
    return true
}
