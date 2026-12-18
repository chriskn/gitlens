package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.ReadWindow
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.time.Instant
import java.time.OffsetDateTime
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors

/** A commit as `git log` reports it; identities are already mapped by `.mailmap`. */
data class RawCommit(
    val sha: String,
    val authorName: String,
    val authorEmail: String,
    val committedAt: Instant,
    val zoneOffsetSeconds: Int,
    val isMerge: Boolean,
    val message: String,
    val changes: List<FileChange>,
)

/**
 * [commits] are in the order of `git rev-list` (newest committer date first). [totalCommits] and [mergeCommits] count
 * the whole window, merges included, so the summary can say what was left out.
 */
data class RawHistory(val commits: List<RawCommit>, val totalCommits: Int, val mergeCommits: Int, val shallow: Boolean)

/**
 * Reads the history with parallel `git log` processes (D3, measured in Phase 8): the commit list comes from
 * `git rev-list`, is cut into contiguous chunks and every chunk is read by one process. The chunks are joined in list
 * order, so the result does not depend on the number of processes.
 */
class GitLogReader(private val repo: Path, private val minChunk: Int = MIN_CHUNK) {

    fun read(tip: String, window: ReadWindow, ignoreMerges: Boolean, processes: Int): RawHistory {
        GitCli.requireVersion()
        val windowArgs = windowArgs(window)
        val total = GitCli.run(repo, listOf("rev-list", "--count") + windowArgs + tip).trim().toInt()
        val merges = GitCli.run(repo, listOf("rev-list", "--merges", "--count") + windowArgs + tip).trim().toInt()
        val listArgs = buildList {
            add("rev-list")
            // Children before parents, otherwise newest committer date first: the rename chain of Phase 11 needs a
            // parent before its child.
            add("--date-order")
            if (ignoreMerges) add("--no-merges")
            addAll(windowArgs)
            add(tip)
        }
        val shas = GitCli.run(repo, listArgs).lineSequence().filter { it.isNotBlank() }.toList()
        val commits = if (shas.isEmpty()) emptyList() else readChunks(shas, ignoreMerges, processes)
        return RawHistory(commits, total, merges, GitCli.isShallow(repo))
    }

    private fun windowArgs(w: ReadWindow): List<String> = buildList {
        w.since?.let { add("--since=${it.epochSecond}") }
        w.until?.let { add("--until=${it.epochSecond}") }
    }

    private fun readChunks(shas: List<String>, ignoreMerges: Boolean, processes: Int): List<RawCommit> {
        val chunkCount = maxOf(1, minOf(processes, (shas.size + minChunk - 1) / minChunk))
        val chunkSize = (shas.size + chunkCount - 1) / chunkCount
        val parts = shas.chunked(chunkSize)
        if (parts.size == 1) return readChunk(parts[0], ignoreMerges)
        val pool = Executors.newFixedThreadPool(parts.size) { r -> Thread(r).apply { isDaemon = true } }
        try {
            val futures = parts.map { part -> pool.submit(Callable { readChunk(part, ignoreMerges) }) }
            return futures.flatMap {
                try {
                    it.get()
                } catch (e: ExecutionException) {
                    val cause = e.cause
                    throw (cause as? GitException) ?: GitException("Reading the history failed: ${cause?.message}", e)
                }
            }
        } finally {
            pool.shutdownNow()
        }
    }

    private fun readChunk(shas: List<String>, ignoreMerges: Boolean): List<RawCommit> {
        val args = buildList {
            addAll(
                listOf(
                    "log",
                    "--stdin",
                    "--no-walk=unsorted",
                    "--encoding=UTF-8",
                    "--no-color",
                    "--no-ext-diff",
                    "--no-textconv"
                )
            )
            addAll(listOf("-M60%", "--histogram", "--numstat", "--summary"))
            if (!ignoreMerges) add("--diff-merges=first-parent")
            add("--format=$FORMAT")
        }
        val running = GitCli.start(repo, args)
        val writer = Thread {
            running.process.outputStream.use {
                it.write(
                    (shas.joinToString("\n") + "\n").toByteArray(StandardCharsets.US_ASCII)
                )
            }
        }.apply {
            isDaemon = true
            start()
        }
        val commits = BufferedReader(
            InputStreamReader(running.process.inputStream, StandardCharsets.UTF_8),
            READ_BUFFER_SIZE
        ).use { LogParser.parse(it) }
        writer.join(WRITER_JOIN_MILLIS)
        running.finish()
        return commits
    }

    companion object {
        /**
         * Commits per process at least: small repositories are read by one process, a process start costs more than it
         * saves.
         */
        const val MIN_CHUNK = 300

        /** Record start, then fields separated by NUL, the message, and an end marker before the file lines. */
        const val FORMAT = "%x01%H%x00%aN%x00%aE%x00%ct%x00%cI%x00%P%x00%B%x02"
    }
}

/** Parses the output of `git log` with [GitLogReader.FORMAT], `--numstat` and `--summary`. */
object LogParser {

    private val CREATE_DELETE = Regex("""^ (create|delete) mode \d+ (.+)$""")

    // a state machine over the lines of the git log format; each branch is one kind of line
    @Suppress("CyclomaticComplexMethod", "LongMethod", "LoopWithTooManyJumpStatements")
    fun parse(reader: BufferedReader): List<RawCommit> {
        val commits = ArrayList<RawCommit>()
        var header: List<String>? = null
        var message = StringBuilder()
        var inMessage = false
        var numstat = ArrayList<NumstatLine>()
        var created = HashSet<String>()
        var deleted = HashSet<String>()

        fun flush() {
            val h = header ?: return
            commits += toCommit(h, message.toString(), numstat, created, deleted)
            header = null
        }

        while (true) {
            val line = reader.readLine() ?: break
            if (line.isNotEmpty() && line[0] == '\u0001') {
                flush()
                val fields = line.substring(1).split('\u0000', limit = 7)
                if (fields.size < HEADER_FIELDS) {
                    throw GitException(
                        "Unexpected git log output: a commit header has ${fields.size} fields."
                    )
                }
                header = fields
                message = StringBuilder()
                numstat = ArrayList()
                created = HashSet()
                deleted = HashSet()
                val first = fields[MESSAGE_INDEX]
                val end = first.indexOf('\u0002')
                if (end >= 0) {
                    message.append(
                        first,
                        0,
                        end
                    )
                    inMessage = false
                } else {
                    message.append(first)
                    inMessage = true
                }
                continue
            }
            if (header == null) continue
            if (inMessage) {
                val end = line.indexOf('\u0002')
                if (end >= 0) {
                    message.append(
                        '\n'
                    ).append(line, 0, end)
                    inMessage = false
                } else {
                    message.append('\n').append(line)
                }
                continue
            }
            if (line.isEmpty()) continue
            val tab = line.split('\t', limit = 3)
            if (tab.size == NUMSTAT_FIELDS && isCount(tab[0])) {
                numstat += NumstatLine(tab[0], tab[1], tab[2])
                continue
            }
            CREATE_DELETE.matchEntire(line)?.let {
                val path = unquote(it.groupValues[2])
                if (it.groupValues[1] == "create") created += path else deleted += path
            }
        }
        flush()
        return commits
    }

    private class NumstatLine(val added: String, val deleted: String, val path: String)

    private fun toCommit(
        h: List<String>,
        message: String,
        numstat: List<NumstatLine>,
        created: Set<String>,
        deleted: Set<String>
    ): RawCommit {
        val changes = numstat.map { n ->
            val binary = n.added == "-"
            val renamed = parseRename(n.path)
            val path = renamed?.second ?: unquote(n.path)
            val type = when {
                renamed != null -> ChangeType.RENAMED
                path in created -> ChangeType.ADDED
                path in deleted -> ChangeType.DELETED
                else -> ChangeType.MODIFIED
            }
            FileChange(
                path = path,
                oldPath = renamed?.first,
                changeType = type,
                linesAdded = if (binary) 0 else n.added.toInt(),
                linesDeleted = if (binary) 0 else n.deleted.toInt(),
                isBinary = binary,
            )
        }
        val committed = OffsetDateTime.parse(h[ISO_DATE_INDEX])
        return RawCommit(
            sha = h[0],
            authorName = h[1],
            authorEmail = h[2],
            committedAt = Instant.ofEpochSecond(h[EPOCH_INDEX].toLong()),
            zoneOffsetSeconds = committed.offset.totalSeconds,
            isMerge = h[5].trim().split(' ').count { it.isNotEmpty() } > 1,
            message = message,
            changes = changes,
        )
    }

    /**
     * `old => new`, `dir/{old => new}/file` and `{ => sub}/file` as written by `--numstat`; null if the path is no
     * rename.
     */
    fun parseRename(raw: String): Pair<String, String>? {
        if (!raw.contains(RENAME_ARROW)) return null
        return parseBraceRename(raw) ?: run {
            val arrow = raw.indexOf(RENAME_ARROW)
            unquote(raw.substring(0, arrow)) to unquote(raw.substring(arrow + RENAME_ARROW.length))
        }
    }

    /** A numstat count: digits, or `-` for a binary file. */
    private fun isCount(text: String): Boolean = text == "-" || (text.isNotEmpty() && text.all { it.isDigit() })

    private fun parseBraceRename(raw: String): Pair<String, String>? {
        val open = raw.indexOf('{')
        val close = raw.indexOf('}', open + 1)
        if (open < 0 || close <= open || raw.indexOf(RENAME_ARROW, open) !in open..close) return null
        val prefix = raw.substring(0, open)
        val suffix = raw.substring(close + 1)
        val inner = raw.substring(open + 1, close)
        val arrow = inner.indexOf(RENAME_ARROW)
        val a = inner.substring(0, arrow)
        val b = inner.substring(arrow + RENAME_ARROW.length)
        return normalize(prefix + a + suffix) to normalize(prefix + b + suffix)
    }

    private fun normalize(path: String): String = unquote(path.replace("//", "/").trimStart('/'))

    /** Git writes a path with a quote, backslash or control character in double quotes with C escapes. */
    // the escapes of a C-quoted git path, one case per escape
    @Suppress("CyclomaticComplexMethod")
    fun unquote(path: String): String {
        if (path.length < 2 || path[0] != '"' || path.last() != '"') return path
        val out = java.io.ByteArrayOutputStream()
        var i = 1
        val end = path.length - 1
        while (i < end) {
            val c = path[i]
            if (c != '\\' || i + 1 >= end) {
                out.write(c.toString().toByteArray(StandardCharsets.UTF_8))
                i++
                continue
            }
            val n = path[i + 1]
            when {
                n in '0'..'7' -> {
                    var j = i + 1
                    var v = 0
                    while (j < end && j < i + OCTAL_ESCAPE_LENGTH && path[j] in '0'..'7') {
                        v = v * OCTAL_BASE + (path[j] - '0')
                        j++
                    }
                    out.write(v)
                    i = j
                }
                else -> {
                    val b = when (n) { 't' -> '\t'
                        'n' -> '\n'
                        'r' -> '\r'
                        'a' -> '\u0007'
                        'b' -> '\b'
                        'f' -> '\u000c'
                        'v' -> '\u000b'
                        else -> n }
                    out.write(b.toString().toByteArray(StandardCharsets.UTF_8))
                    i += 2
                }
            }
        }
        return String(out.toByteArray(), StandardCharsets.UTF_8)
    }
}

private const val READ_BUFFER_SIZE = 1 shl 16
private const val HEADER_FIELDS = 7
private const val MESSAGE_INDEX = 6
private const val NUMSTAT_FIELDS = 3
private const val ISO_DATE_INDEX = 4
private const val EPOCH_INDEX = 3
private const val RENAME_ARROW = " => "
private const val OCTAL_ESCAPE_LENGTH = 4
private const val OCTAL_BASE = 8
