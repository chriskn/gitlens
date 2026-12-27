package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.GitTime
import com.github.chriskn.gitlens.model.ReadWindow
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.Reader
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors

/** A commit as `git log` reports it; identities are already mapped by `.mailmap`. */
data class RawCommit(
    val sha: String,
    val authorName: String,
    val authorEmail: String,
    val committed: GitTime,
    val authored: GitTime,
    val isMerge: Boolean,
    val message: String,
    val changes: List<FileChange>,
    /** An offset is beyond what Java can hold (±18:00); [committed] or [authored] then carries the offset 0. */
    val offsetOutOfRange: Boolean = false,
)

/** A merge commit with its message: the message names the branch or the pull request that was merged. */
data class RawMerge(val sha: String, val committedEpoch: Long, val message: String)

/**
 * [commits] are in the order of `git rev-list` (newest committer date first). [totalCommits] and [mergeCommits] count
 * the whole window, merges included, so the summary can say what was left out.
 */
data class RawHistory(
    val commits: List<RawCommit>,
    val totalCommits: Int,
    val mergeCommits: Int,
    val shallow: Boolean,
    val offsetsOutOfRange: Int = 0,
    val renameDetectionSkipped: Boolean = false,
    /**
     * The parents of every commit that the analysed commit reaches, also outside the read period; empty when the
     * period holds no merge.
     */
    val parents: Map<String, List<String>> = emptyMap(),
    /** The merge commits of the read period with their messages, also when [commits] leaves merges out. */
    val merges: List<RawMerge> = emptyList(),
    /** The commits of the read period on the chain of first parents from the analysed commit, merges included. */
    val mainline: Set<String> = emptySet(),
)

/**
 * Reads the history with parallel `git log` processes. The commit list comes from `git rev-list`. The read period is
 * cut out of it here and not by git: `--since` ends the walk at a commit that is dated before the period and so loses
 * the newer commits below it (a rebase, a clock that is behind). The list is cut into contiguous chunks and every chunk
 * is read by one process. The chunks are joined in list order, so the result does not depend on the number of
 * processes.
 */
class GitLogReader(private val repo: Path, private val minChunk: Int = MIN_CHUNK) {

    fun read(tip: String, window: ReadWindow, ignoreMerges: Boolean, processes: Int): RawHistory {
        GitCli.requireVersion()
        val reachable = listCommits(tip)
        val period = reachable.filter { it.isIn(window) }
        val merges = period.filter { it.isMerge }
        val shas = period.filterNot { ignoreMerges && it.isMerge }.map { it.sha }
        val chunk = if (shas.isEmpty()) Chunk(emptyList(), false) else readChunks(shas, ignoreMerges, processes)
        return RawHistory(
            chunk.commits,
            period.size,
            merges.size,
            GitCli.isShallow(repo),
            chunk.commits.count { it.offsetOutOfRange },
            chunk.renameDetectionSkipped,
            if (merges.isEmpty()) emptyMap() else reachable.associate { it.sha to it.parents },
            if (merges.isEmpty()) emptyList() else readMerges(tip, merges.map { it.sha }.toSet()),
            mainline(tip, reachable, period),
        )
    }

    private fun mainline(tip: String, reachable: List<ListedCommit>, period: List<ListedCommit>): Set<String> {
        val firstParent = reachable.associate { it.sha to it.parents.firstOrNull() }
        val line = generateSequence(tip) { firstParent[it] }.toSet()
        return period.map { it.sha }.filter { it in line }.toSet()
    }

    /**
     * Whether a commit dated before [since] lies on top of one that is not: every walk of git that ends at [since] then
     * misses commits of the period.
     */
    fun hidesCommits(tip: String, since: Instant): Boolean {
        val start = since.epochSecond
        val below = HashSet<String>() // the commits that a commit from before the period reaches
        for (commit in listCommits(tip)) { // children before parents
            val isBelow = commit.sha in below
            if (isBelow && commit.committedEpoch >= start) return true
            if (isBelow || commit.committedEpoch < start) below.addAll(commit.parents)
        }
        return false
    }

    /** A commit of the list of `git rev-list`, with the committer date in seconds since 1970. */
    private class ListedCommit(val sha: String, val committedEpoch: Long, val parents: List<String>) {
        val isMerge get() = parents.size > 1

        fun isIn(window: ReadWindow): Boolean =
            (window.since == null || committedEpoch >= window.since.epochSecond) &&
                (window.until == null || committedEpoch <= window.until.epochSecond)
    }

    /**
     * Every commit that [tip] reaches: children before parents, otherwise newest committer date first, because the
     * rename chain needs a parent before its child.
     */
    private fun listCommits(tip: String): List<ListedCommit> =
        GitCli.run(repo, listOf("rev-list", "--date-order", "--parents", "--timestamp", tip))
            .lineSequence().filter { it.isNotBlank() }
            .map { line ->
                val fields = line.trim().split(' ')
                ListedCommit(fields[1], fields[0].toLong(), fields.drop(2))
            }.toList()

    /** The merges [wanted] with their messages: no diff, so it is cheap. */
    private fun readMerges(tip: String, wanted: Set<String>): List<RawMerge> {
        // NUL ends every field and every record: it is the one character a message cannot hold.
        val log = GitCli.run(
            repo,
            listOf("log", "--merges", "-z", "--encoding=UTF-8", "--no-color", "--format=%H%x00%ct%x00%B", tip)
        )
        return log.split('\u0000').chunked(MERGE_FIELDS)
            .filter { it.size == MERGE_FIELDS && it[0] in wanted }
            .map { fields -> RawMerge(fields[0], fields[1].toLong(), fields[2]) }
    }

    private fun readChunks(shas: List<String>, ignoreMerges: Boolean, processes: Int): Chunk {
        val chunkCount = maxOf(1, minOf(processes, (shas.size + minChunk - 1) / minChunk))
        val chunkSize = (shas.size + chunkCount - 1) / chunkCount
        val parts = shas.chunked(chunkSize)
        if (parts.size == 1) return readChunk(parts[0], ignoreMerges)
        val pool = Executors.newFixedThreadPool(parts.size) { r -> Thread(r).apply { isDaemon = true } }
        try {
            val futures = parts.map { part -> pool.submit(Callable { readChunk(part, ignoreMerges) }) }
            val chunks = futures.map {
                try {
                    it.get()
                } catch (e: ExecutionException) {
                    val cause = e.cause
                    throw (cause as? GitException) ?: GitException("Reading the history failed: ${cause?.message}", e)
                }
            }
            return Chunk(chunks.flatMap { it.commits }, chunks.any { it.renameDetectionSkipped })
        } finally {
            pool.shutdownNow()
        }
    }

    private fun readChunk(shas: List<String>, ignoreMerges: Boolean): Chunk {
        val args = buildList {
            addAll(
                listOf(
                    "log",
                    "--stdin",
                    // the files of the first commit, also when log.showRoot is switched off
                    "--root",
                    "--no-walk=unsorted",
                    "--encoding=UTF-8",
                    "--no-color",
                    "--no-ext-diff",
                    "--no-textconv"
                )
            )
            addAll(listOf("-M60%", "--histogram", "--raw", "--numstat", "-z"))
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
        return Chunk(commits, renameDetectionSkipped(running.stderr))
    }

    /** The commits one git process read, and whether git gave up the exhaustive rename detection for them. */
    private class Chunk(val commits: List<RawCommit>, val renameDetectionSkipped: Boolean)

    companion object {
        /**
         * Commits per process at least: small repositories are read by one process, a process start costs more than it
         * saves.
         */
        const val MIN_CHUNK = 300

        private const val MERGE_FIELDS = 3

        /** Git writes this warning to standard error when `diff.renameLimit` is exceeded. */
        fun renameDetectionSkipped(stderr: String): Boolean = "rename detection was skipped" in stderr

        /** Record start, then fields separated by NUL, the message, and an end marker before the file entries. */
        const val FORMAT = "%x01%H%x00%aN%x00%aE%x00%ct%x00%cI%x00%at%x00%aI%x00%P%x00%B%x02"
    }
}

/**
 * Parses the output of `git log -z --raw --numstat` with [GitLogReader.FORMAT]. Everything is separated by NUL, so a
 * path is read as it is: no quoting, no rename notation. A record is the header (sha, author, e-mail, committer
 * seconds, committer date, parents), the message up to its end marker, the `--raw` entries (status, then one path, or
 * two for a rename) and the same number of `--numstat` entries (counts and path, or counts, an empty path and two
 * paths for a rename).
 */
object LogParser {

    private const val START = '\u0001'
    private const val END = '\u0002'

    fun parse(reader: Reader): List<RawCommit> {
        val tokens = Tokens(reader)
        val commits = ArrayList<RawCommit>()
        while (true) {
            val first = tokens.next() ?: break
            commits += readCommit(first.trimStart('\n'), tokens)
        }
        return commits
    }

    private fun readCommit(first: String, tokens: Tokens): RawCommit {
        if (first.isEmpty() || first[0] != START) {
            throw GitException("Unexpected git log output: a commit does not start with its marker.")
        }
        val header = listOf(first.substring(1)) + List(HEADER_FIELDS - 1) { tokens.require() }
        val body = tokens.require()
        if (!body.endsWith(END)) throw GitException("Unexpected git log output: a message has no end marker.")
        val entries = readEntries(tokens)
        val changes = entries.map { readChange(it, tokens) }
        return toCommit(header, body.dropLast(1), changes)
    }

    /** The `--raw` entries: `:modes hashes status`, then the path, then the new path of a rename. */
    private fun readEntries(tokens: Tokens): List<RawEntry> {
        val entries = ArrayList<RawEntry>()
        while (true) {
            val line = tokens.peek()?.trimStart('\n')
            if (line == null || !line.startsWith(':')) break
            tokens.next()
            val status = line.substringAfterLast(' ').firstOrNull()
                ?: throw GitException("Unexpected git log output: a raw entry has no status.")
            val path = tokens.require()
            val renamed = status == 'R' || status == 'C'
            entries += RawEntry(status, path, if (renamed) tokens.require() else null)
        }
        return entries
    }

    /** The counts of the `--numstat` entry that belongs to [entry], checked against its paths. */
    private fun readChange(entry: RawEntry, tokens: Tokens): FileChange {
        val counts = tokens.require().split('\t', limit = NUMSTAT_FIELDS)
        if (counts.size != NUMSTAT_FIELDS || !isCount(counts[0]) || !isCount(counts[1])) {
            throw GitException("Unexpected git log output: ${counts.firstOrNull()?.take(SHOWN_LENGTH)} is no count.")
        }
        if (entry.newPath != null) {
            val old = tokens.require()
            val new = tokens.require()
            if (counts[2].isNotEmpty() || old != entry.path || new != entry.newPath) misaligned(entry)
        } else if (counts[2] != entry.path) {
            misaligned(entry)
        }
        val binary = counts[0] == "-"
        return FileChange(
            path = entry.newPath ?: entry.path,
            oldPath = if (entry.newPath != null) entry.path else null,
            changeType = changeTypeOf(entry.status),
            linesAdded = if (binary) 0 else counts[0].toInt(),
            linesDeleted = if (binary) 0 else counts[1].toInt(),
            isBinary = binary,
        )
    }

    private fun misaligned(entry: RawEntry): Nothing =
        throw GitException("Unexpected git log output: the counts do not belong to ${entry.path.take(SHOWN_LENGTH)}.")

    /** A type change is a modification; a copy cannot occur, because copies are not detected. */
    private fun changeTypeOf(status: Char): ChangeType = when (status) {
        'A' -> ChangeType.ADDED
        'D' -> ChangeType.DELETED
        'M', 'T' -> ChangeType.MODIFIED
        'R' -> ChangeType.RENAMED
        else -> throw GitException("Unexpected git log output: the status '$status' of a file is not known.")
    }

    private fun toCommit(h: List<String>, message: String, changes: List<FileChange>): RawCommit {
        val offset = offsetSeconds(h[ISO_DATE_INDEX])
        val authorOffset = offsetSeconds(h[AUTHOR_ISO_INDEX])
        return RawCommit(
            sha = h[0],
            authorName = h[1],
            authorEmail = h[2],
            committed = GitTime(Instant.ofEpochSecond(h[EPOCH_INDEX].toLong()), offset ?: 0),
            authored = GitTime(Instant.ofEpochSecond(h[AUTHOR_EPOCH_INDEX].toLong()), authorOffset ?: 0),
            isMerge = h[PARENTS_INDEX].trim().split(' ').count { it.isNotEmpty() } > 1,
            message = lineEndings(message),
            changes = changes,
            offsetOutOfRange = offset == null || authorOffset == null,
        )
    }

    /**
     * The offset of a strict ISO date (`...+01:00`, or `Z` for UTC) in seconds, or null if Git wrote one beyond
     * ±18:00, which Git accepts and Java does not.
     */
    private fun offsetSeconds(iso: String): Int? {
        if (iso.endsWith('Z')) return 0
        val match = OFFSET.find(iso)
            ?: throw GitException("Unexpected git log output: ${iso.take(SHOWN_LENGTH)} is no date.")
        val (sign, hours, minutes) = match.destructured
        val seconds = hours.toInt() * SECONDS_PER_HOUR + minutes.toInt() * SECONDS_PER_MINUTE
        return when {
            seconds > MAX_OFFSET_SECONDS || minutes.toInt() >= MINUTES_PER_HOUR -> null
            sign == "-" -> -seconds
            else -> seconds
        }
    }

    /** The message as lines were read before: every line end is `\n`, a lone carriage return too. */
    private fun lineEndings(text: String): String = text.replace("\r\n", "\n").replace('\r', '\n')

    /** A numstat count: digits, or `-` for a binary file. */
    private fun isCount(text: String): Boolean = text == "-" || (text.isNotEmpty() && text.all { it.isDigit() })

    private class RawEntry(val status: Char, val path: String, val newPath: String?)

    /** The NUL separated parts of the output, with a look at the next one. */
    private class Tokens(private val reader: Reader) {
        private val buffer = CharArray(READ_BUFFER_SIZE)
        private var position = 0
        private var limit = 0
        private var ahead: String? = null

        fun next(): String? = ahead?.also { ahead = null } ?: read()

        fun peek(): String? = ahead ?: read().also { ahead = it }

        fun require(): String = next() ?: throw GitException("Unexpected git log output: it ends inside a commit.")

        private fun read(): String? {
            val part = StringBuilder()
            var any = false
            while (true) {
                if (position == limit && !fill()) return if (any) part.toString() else null
                val start = position
                while (position < limit && buffer[position] != '\u0000') position++
                part.append(buffer, start, position - start)
                any = true
                if (position < limit) {
                    position++
                    return part.toString()
                }
            }
        }

        private fun fill(): Boolean {
            limit = reader.read(buffer)
            position = 0
            if (limit <= 0) {
                limit = 0
                return false
            }
            return true
        }
    }
}

private const val READ_BUFFER_SIZE = 1 shl 16
private const val HEADER_FIELDS = 8
private const val NUMSTAT_FIELDS = 3
private const val SHOWN_LENGTH = 60
private val OFFSET = Regex("""([+-])(\d{2}):(\d{2})$""")
private const val SECONDS_PER_HOUR = 3600
private const val SECONDS_PER_MINUTE = 60
private const val MINUTES_PER_HOUR = 60
private const val MAX_OFFSET_SECONDS = 18 * SECONDS_PER_HOUR
private const val ISO_DATE_INDEX = 4
private const val EPOCH_INDEX = 3
private const val AUTHOR_EPOCH_INDEX = 5
private const val AUTHOR_ISO_INDEX = 6
private const val PARENTS_INDEX = 7
