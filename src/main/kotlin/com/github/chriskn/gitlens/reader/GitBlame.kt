package com.github.chriskn.gitlens.reader

import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * The result of blaming a set of files: for every file the number of lines per commit that last changed them, and the
 * files that could not be blamed.
 */
class BlameScan(
    val linesByCommit: Map<String, Map<String, Int>>,
    val failed: List<String>,
    /** Whether git could not read a list of commits to ignore that the repository configures. */
    val ignoreListMissing: Boolean = false,
)

/**
 * Blame by the `git blame --incremental` subprocess, one process per file, [processes] of them at the same time (no own
 * algorithm and no extra dependency). `git blame` follows the renames of a file by itself. With [since] the
 * blame is limited to that period: lines that are older belong to the boundary commit and are not counted, so every
 * counted line is attributed to a commit inside the period. Without [since] the root commit is the only boundary and it
 * counts.
 *
 * Git ends the blame at the first commit that is dated before the period. Where such a commit lies on top of newer ones
 * (a rebase, a clock that is behind) their lines would be lost, so the blame then runs without the limit, which takes
 * about twice as long, and the lines are chosen by the date of their commit.
 */
object GitBlame {

    fun blameFiles(repo: Path, sha: String, paths: List<String>, since: Instant?, processes: Int): BlameScan {
        val hidden = since != null && paths.isNotEmpty() && GitLogReader(repo).hidesCommits(sha, since)
        val limit = Limit(since, byDate = hidden)
        val pool = Executors.newFixedThreadPool(processes.coerceAtLeast(1)) { r -> Thread(r).apply { isDaemon = true } }
        try {
            val tasks = paths.map { path -> Callable { path to runCatching { blameOne(repo, sha, path, limit) } } }
            val results = pool.invokeAll(tasks).map { it.get() }
            val ok = LinkedHashMap<String, Map<String, Int>>()
            val failed = ArrayList<String>()
            var ignoreListMissing = false
            for ((path, result) in results) {
                result.onSuccess { ok[path] = it }.onFailure {
                    failed.add(path)
                    ignoreListMissing = ignoreListMissing || it.message.orEmpty().contains(MISSING_IGNORE_LIST)
                }
            }
            return BlameScan(ok, failed, ignoreListMissing)
        } finally {
            pool.shutdownNow()
        }
    }

    /** The start of the period, and whether the lines are chosen by date instead of by the boundary git draws. */
    private class Limit(val since: Instant?, val byDate: Boolean)

    private fun blameOne(repo: Path, sha: String, path: String, limit: Limit): Map<String, Int> {
        val args = ArrayList<String>()
        args.add("blame")
        args.add("--incremental")
        // the lines of the file itself, not of the text a program of the configuration makes of it
        args.add("--no-textconv")
        // A list of commits to ignore would change who wrote a line; the empty name clears the configured ones.
        args.add("--ignore-revs-file=")
        // Without it git marks the first commit as a boundary and its lines are lost in a period that starts earlier.
        args.add("--root")
        if (limit.since != null && !limit.byDate) args.add("--since=${GitCli.date(limit.since)}")
        args.add(sha)
        args.add("--")
        args.add(path)
        val running = GitCli.start(repo, args, ownConfigOnly = true, attributesOf = sha)
        val text = String(running.process.inputStream.readAllBytes(), StandardCharsets.UTF_8)
        running.finish()
        return if (limit.byDate) {
            parseIncremental(text, from = limit.since)
        } else {
            parseIncremental(text, skipBoundary = limit.since != null)
        }
    }

    private const val MISSING_IGNORE_LIST = "could not open object name list"

    private const val COMMITTER_TIME = "committer-time "

    private val hunkHeader = Regex("^([0-9a-f]{40}) \\d+ \\d+ (\\d+)$")

    /**
     * The lines per commit from the output of `git blame --incremental`. A hunk starts with `<sha> <old line> <new
     * line>
     * <count>` and ends with `filename <path>`; the header lines (`author …`, `boundary`) appear only the first time a
     * commit shows up. With [skipBoundary] the lines of a boundary commit are left out; git marks the root commit as
     * boundary too, so without a period they must be counted. With [from] the lines of a commit with an earlier
     * committer date are left out.
     */
    fun parseIncremental(text: String, skipBoundary: Boolean = false, from: Instant? = null): Map<String, Int> {
        val lines = LinkedHashMap<String, Int>()
        val outside = HashSet<String>()
        var current: String? = null
        var count = 0
        for (line in text.lineSequence()) {
            val m = hunkHeader.matchEntire(line)
            when {
                m != null -> {
                    current = m.groupValues[1]
                    count = m.groupValues[2].toInt()
                }
                skipBoundary && line == "boundary" -> current?.let { outside.add(it) }
                from != null && isBefore(line, from) -> current?.let { outside.add(it) }
                line.startsWith("filename ") -> {
                    val sha = current
                    if (sha != null && sha !in outside) lines.merge(sha, count, Int::plus)
                    current = null
                }
            }
        }
        return lines
    }

    /** Whether [line] is the header with the committer date of a commit, and that date is before [from]. */
    private fun isBefore(line: String, from: Instant): Boolean =
        line.startsWith(COMMITTER_TIME) && line.removePrefix(COMMITTER_TIME).toLong() < from.epochSecond
}
