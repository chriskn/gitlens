package com.github.chriskn.gitlens.reader

import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Duration
import java.time.Instant
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** The compressed files of the cache directory, which is GitLens' own. */
internal object CacheFiles {

    /**
     * The content of [file], unpacked as a whole before anything is decoded: the checksum of gzip then refuses a
     * damaged file, and no damaged number is ever taken for a size.
     */
    fun read(file: Path): ByteArray = GZIPInputStream(Files.newInputStream(file)).use { it.readAllBytes() }

    /** Writes [file] in one move, so another run never sees half of it. */
    fun write(file: Path, content: (OutputStream) -> Unit) {
        val dir = file.parent
        Files.createDirectories(dir)
        removeLeftOvers(dir)
        val tmp = Files.createTempFile(dir, file.fileName.toString().substringBefore('.'), UNFINISHED)
        try {
            GZIPOutputStream(Files.newOutputStream(tmp)).use(content)
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(tmp)
        }
    }

    /** A run that was killed while it wrote leaves its unfinished file; one of another run can still be in use. */
    private fun removeLeftOvers(dir: Path) {
        val limit = Instant.now().minus(LEFT_OVER_AGE)
        val old = Files.list(dir).use { files ->
            files.filter { it.toString().endsWith(UNFINISHED) }.toList()
        }
        for (file in old) {
            try {
                if (Files.getLastModifiedTime(file).toInstant().isBefore(limit)) Files.deleteIfExists(file)
            } catch (ignored: IOException) {
                // another run removed it or still holds it; the next run tries again
            }
        }
    }

    private const val UNFINISHED = ".tmp"
    private val LEFT_OVER_AGE = Duration.ofDays(1)
}
