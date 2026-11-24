package app.wadatefixer.core

import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Walks a directory tree and collects every file whose name looks like WhatsApp media
 * (valid or invalid date), together with its last-modified time and, for JPEGs, its EXIF date.
 *
 * The walk is iterative (no recursion depth limits) and does not follow directory symlinks,
 * so it cannot loop forever.
 */
class MediaFinder(
    /** Reads the EXIF date of a JPEG, or returns null. Only called for matched JPEG files. */
    private val exifReader: (File) -> LocalDateTime? = { null },
) {
    data class Progress(val directoriesScanned: Int, val matchesFound: Int)

    fun find(
        root: File,
        excludedDirs: Set<File> = emptySet(),
        today: LocalDate,
        onProgress: (Progress) -> Unit = {},
    ): List<MediaFileInfo> {
        val excluded = excludedDirs.map { it.canonicalFileOrSelf() }.toSet()
        val result = mutableListOf<MediaFileInfo>()
        val stack = ArrayDeque<File>()
        stack.addLast(root)
        var dirs = 0

        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            if (dir.canonicalFileOrSelf() in excluded) continue
            val children = dir.listFiles() ?: continue // unreadable directory
            dirs++
            for (child in children) {
                if (child.isDirectory) {
                    if (!isSymlink(child)) stack.addLast(child)
                } else if (child.isFile) {
                    if (FilenameDateParser.parse(child.name, today) == ParseResult.NotMatching) continue
                    val exif = if (isJpeg(child.name)) runCatching { exifReader(child) }.getOrNull() else null
                    result += MediaFileInfo(child.path, child.name, child.lastModified(), exif)
                }
            }
            onProgress(Progress(dirs, result.size))
        }
        return result
    }

    private fun isJpeg(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext == "jpg" || ext == "jpeg"
    }

    private fun isSymlink(file: File): Boolean =
        runCatching { java.nio.file.Files.isSymbolicLink(file.toPath()) }.getOrDefault(false)

    private fun File.canonicalFileOrSelf(): File = runCatching { canonicalFile }.getOrDefault(absoluteFile)
}
