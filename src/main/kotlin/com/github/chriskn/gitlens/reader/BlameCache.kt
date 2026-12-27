package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.model.CachedBlameScan
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Instant
import java.util.HexFormat

/**
 * The blame of a file only changes when its content or the commits that touch it change, so the result is kept
 * per file under its path, the period and a key over both. A later run blames only
 * the files whose key changed. The cache holds paths, commit ids and line counts, no names, and lives in the user's
 * directory, never in the output.
 */
class BlameCache(
    private val dir: Path,
    private val shallowHash: String = "none",
    private val warn: (String) -> Unit = {},
) {

    class Entry(val key: String, val lines: Map<String, Int>)

    private fun file(repo: Path, since: Instant?): Path {
        val id = "${repo.toAbsolutePath().normalize()}|${since?.epochSecond}|$shallowHash|v$FORMAT_VERSION"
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
            CacheFiles.read(f).inputStream().bufferedReader(StandardCharsets.UTF_8).useLines { lines ->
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
            CacheFiles.write(file(repo, since)) { out ->
                out.bufferedWriter(StandardCharsets.UTF_8).use { w ->
                    for ((path, e) in entries.toSortedMap()) {
                        val lines = e.lines.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" }
                        w.write("$path\t${e.key}\t$lines\n")
                    }
                }
            }
        } catch (e: IOException) {
            warn("Blame cache could not be written (${e.message}).")
        }
    }

    companion object {
        const val FORMAT_VERSION = 5
    }
}

/**
 * Blames the files of [source] (only the changes since the start of its read period, when it has one) whose key is new
 * or changed and takes the others from [cache]. [keys] maps a path to its cache key (null for no key: always blame).
 * The cache then holds exactly the files of this run.
 */
fun GitBlame.blameCached(
    source: HistorySource,
    keys: Map<String, String?>,
    processes: Int,
    cache: BlameCache?,
): CachedBlameScan {
    val (repo, sha, window) = source
    val since = window.since
    val known = cache?.load(repo, since).orEmpty()
    val result = LinkedHashMap<String, Map<String, Int>>()
    val missing = ArrayList<String>()
    for ((path, key) in keys) {
        val hit = known[path]
        if (key != null && hit != null && hit.key == key) result[path] = hit.lines else missing.add(path)
    }
    // building the graph takes a few seconds on a large history, which pays off from some hundred files on
    val borrowed = if (missing.size >= BORROW_FROM) BorrowedRepository.of(repo, sha) else null
    val scan = borrowed.use { blameFiles(it?.dir ?: repo, sha, missing, since, processes) }
    result.putAll(scan.linesByCommit)
    if (cache != null) {
        cache.store(
            repo,
            since,
            result.mapValues { (path, lines) ->
                BlameCache.Entry(keys[path] ?: "", lines)
            }.filter {
                keys[it.key] != null
            }
        )
    }
    val fromCache = result.size - scan.linesByCommit.size
    return CachedBlameScan(result, fromCache, scan.linesByCommit.size, scan.failed, scan.ignoreListMissing)
}

private const val FIELDS_PER_LINE = 3
private const val BORROW_FROM = 200
