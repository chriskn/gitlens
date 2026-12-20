package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.model.CachedBlameScan
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Instant
import java.util.HexFormat
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * The blame of a file only changes when a commit touches the file, so the result is kept per file under the key (path,
 * the last commit that touches the file) and the period (PLAN-PRD §5, Phase 8, D3 point 7 (d)). A later run blames only
 * the files whose key changed. The cache holds paths, commit ids and line counts, no names, and lives in the user's
 * directory, never in the output (§12.2, point 10).
 */
class BlameCache(private val dir: Path, private val warn: (String) -> Unit = {}) {

    class Entry(val key: String, val lines: Map<String, Int>)

    private fun file(repo: Path, since: Instant?): Path {
        val id = "${repo.toAbsolutePath().normalize()}|${since?.epochSecond}|v$FORMAT_VERSION"
        val hash = HexFormat.of().formatHex(
            MessageDigest.getInstance("SHA-256").digest(id.toByteArray(StandardCharsets.UTF_8))
        )
        return dir.resolve("blame-$hash.gz")
    }

    fun load(repo: Path, since: Instant?): Map<String, Entry> {
        val f = file(repo, since)
        if (!Files.isRegularFile(f)) return emptyMap()
        return try {
            val result = HashMap<String, Entry>()
            GZIPInputStream(Files.newInputStream(f)).bufferedReader(StandardCharsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    val parts = line.split('\t')
                    if (parts.size != FIELDS_PER_LINE) continue
                    val counts = if (parts[2].isEmpty()) {
                        emptyMap()
                    } else {
                        parts[2].split(',').associate {
                            it.substringBefore('=') to it.substringAfter('=').toInt()
                        }
                    }
                    result[parts[0]] = Entry(parts[1], counts)
                }
            }
            result
        } catch (e: IOException) {
            warn("Blame cache $f is unreadable (${e.message}); blaming again.")
            emptyMap()
        } catch (e: NumberFormatException) {
            warn("Blame cache $f is damaged; blaming again.")
            emptyMap()
        }
    }

    fun store(repo: Path, since: Instant?, entries: Map<String, Entry>) {
        try {
            Files.createDirectories(dir)
            val target = file(repo, since)
            val tmp = Files.createTempFile(dir, "blame-", ".tmp")
            GZIPOutputStream(Files.newOutputStream(tmp)).bufferedWriter(StandardCharsets.UTF_8).use { w ->
                for ((path, e) in entries.toSortedMap()) {
                    w.write(
                        "$path\t${e.key}\t${e.lines.entries.sortedBy { it.key }.joinToString(
                            ","
                        ) { "${it.key}=${it.value}" }}\n"
                    )
                }
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING)
        } catch (e: IOException) {
            warn("Blame cache could not be written (${e.message}).")
        }
    }

    companion object {
        const val FORMAT_VERSION = 1
    }
}

/** What a blame reads: [sha] of [repo] and, when set, only the changes since [since]. */
data class BlameTarget(val repo: Path, val sha: String, val since: Instant?)

/**
 * Blames the files whose key is new or changed and takes the others from [cache]. [keys] maps a path to the last commit
 * that touches it (null for no key: always blame). The cache then holds exactly the files of this run.
 */
fun GitBlame.blameCached(
    target: BlameTarget,
    keys: Map<String, String?>,
    processes: Int,
    cache: BlameCache?,
): CachedBlameScan {
    val (repo, sha, since) = target
    val known = cache?.load(repo, since).orEmpty()
    val result = LinkedHashMap<String, Map<String, Int>>()
    val missing = ArrayList<String>()
    for ((path, key) in keys) {
        val hit = known[path]
        if (key != null && hit != null && hit.key == key) result[path] = hit.lines else missing.add(path)
    }
    val scan = blameFiles(repo, sha, missing, since, processes)
    result.putAll(scan.linesByCommit)
    if (cache != null) {
        cache.store(
            repo,
            since,
            result.mapValues { (path, lines) ->
                BlameCache.Entry(
                    keys[path] ?: "",
                    lines
                )
            }.filter {
                keys[it.key] != null
            }
        )
    }
    return CachedBlameScan(result, result.size - scan.linesByCommit.size, scan.linesByCommit.size, scan.failed)
}

private const val FIELDS_PER_LINE = 3
