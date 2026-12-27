package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.CachedHistory
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.GitTime
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MainBranch
import com.github.chriskn.gitlens.model.MessageFeatures
import com.github.chriskn.gitlens.model.ReadWindow
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Instant
import java.util.HexFormat

/** The version of the tool and of the output schema that wrote a snapshot. */
data class ToolVersion(val tool: String, val schema: Int)

/** What a snapshot was read from: the commit [sha] of [repo] within [window]. */
data class HistorySource(val repo: Path, val sha: String, val window: ReadWindow)

/**
 * What outside the repository history and the settings changes what is read: the `.mailmap`, the git program, the
 * depth of a shallow clone, and what only this clone says about its commits and files ([localHash]).
 */
data class ReaderEnvironment(
    val mailmapHash: String,
    val gitVersion: String,
    val shallowHash: String = "none",
    val localHash: String = "none",
)

/**
 * The key is a SHA-256 over everything that influences the cached state: repository, commit, period, merge handling,
 * path filter, the patterns, `.mailmap`, the git version, the shallow state, replaced commits and local attributes,
 * anonymization mode, salt id, and the versions of tool and cache format. A snapshot is only reused for exactly the
 * same key.
 */
object CacheKey {

    const val FORMAT_VERSION = 15

    fun of(
        version: ToolVersion,
        source: HistorySource,
        settings: Settings,
        environment: ReaderEnvironment,
        saltId: String?,
    ): String {
        val s = settings
        val (repo, sha, window) = source
        val parts = listOf(
            "cache-format=$FORMAT_VERSION", "tool=${version.tool}", "schema=${version.schema}",
            "repo=${repo.toAbsolutePath().normalize()}", "sha=$sha",
            "since=${window.since?.epochSecond}", "until=${window.until?.epochSecond}",
            "ignoreMerges=${s.filters.ignoreMergeCommits}",
            list("include", s.analysis.includePaths), list("exclude", s.analysis.excludePaths),
            list("bugfix", s.filters.bugfixPatterns), list("ignore", s.filters.ignoreCommitMessages),
            list("issueKeys", s.insights.issueKeyPatterns),
            list("automation", s.insights.automationPatterns),
            list("types", s.insights.conventionalCommits.types.map { it.lowercase() }.sorted()),
            "mailmap=${environment.mailmapHash}", "git=${environment.gitVersion}",
            "shallow=${environment.shallowHash}", "local=${environment.localHash}",
            "anonymize=${s.anonymize.mode}", "salt=${saltId.orEmpty()}",
            "blame=false",
        )
        return sha256(parts.joinToString("\u0000"))
    }

    /** The values with their lengths: one value with a comma is not the same as two values. */
    private fun list(name: String, values: List<String>): String =
        "$name=" + values.joinToString("") { "${it.length}:$it" }

    /** Hash of the `.mailmap` that counts (the file at the root, or the blob of a bare repository), or `none`. */
    fun mailmapHash(repo: Path): String =
        if (GitCli.isBare(repo)) GitCli.bareMailmap(repo) ?: "none" else fileHash(repo.resolve(".mailmap"))

    /** Hash of the list of commits at which a shallow clone ends, or `none` for a complete clone. */
    fun shallowHash(repo: Path): String =
        fileHash(repo.resolve(GitCli.run(repo, "rev-parse", "--git-path", "shallow").trim()))

    /**
     * Hash of what only this clone holds and Git applies to every read: replaced commits (`git replace`), grafts and
     * the attributes in `info/attributes`.
     */
    fun localHash(repo: Path): String {
        val files = GitCli.run(repo, "rev-parse", "--git-path", "info/grafts", "--git-path", "info/attributes")
            .lines().filter { it.isNotBlank() }.map { fileHash(repo.resolve(it.trim())) }
        return sha256(GitCli.run(repo, "for-each-ref", "refs/replace") + files.joinToString("\n"))
    }

    private fun fileHash(file: Path): String = if (Files.isRegularFile(file)) {
        sha256(String(Files.readAllBytes(file), StandardCharsets.UTF_8))
    } else {
        "none"
    }

    private fun sha256(text: String): String =
        HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.toByteArray(StandardCharsets.UTF_8)))
}

/** Gzip-compressed binary files in the user's directory, never in the output directory. */
class SnapshotCache(private val dir: Path, private val warn: (String) -> Unit = {}) {

    // A damaged cache file can fail anywhere while it is decoded; it is dropped and the history is read again.
    @Suppress("TooGenericExceptionCaught")
    fun load(key: String): CachedHistory? {
        val file = dir.resolve("$key.glc")
        if (!Files.isRegularFile(file)) return null
        return try {
            read(DataInputStream(ByteArrayInputStream(CacheFiles.read(file))))
        } catch (e: IOException) {
            warn("Cache file $file is unreadable (${e.message}); reading the history again.")
            runCatching { Files.deleteIfExists(file) }
            null
        } catch (e: RuntimeException) {
            warn("Cache file $file is not valid (${e.message}); reading the history again.")
            runCatching { Files.deleteIfExists(file) }
            null
        }
    }

    fun store(key: String, history: CachedHistory) {
        try {
            CacheFiles.write(dir.resolve("$key.glc")) { out ->
                DataOutputStream(out.buffered()).use { write(it, history) }
            }
        } catch (e: IOException) {
            warn("Could not write the cache (${e.message}); the run continues without it.")
        }
    }

    // ------------------------------------------------------------------ format

    private fun write(o: DataOutputStream, h: CachedHistory) {
        o.writeInt(MAGIC)
        o.writeInt(CacheKey.FORMAT_VERSION)
        o.writeInt(h.totalCommits)
        o.writeInt(h.mergeCommits)
        o.writeBoolean(h.shallow)
        o.writeInt(h.timesNotReadable)
        o.writeBoolean(h.renameDetectionSkipped)
        o.writeInt(h.mainBranch.commits)
        o.writeInt(h.mainBranch.merges)
        o.writeInt(h.mainBranch.squashes)
        o.writeInt(h.commits.size)
        for (c in h.commits) {
            str(o, c.sha)
            identity(o, c.author)
            o.writeLong(c.committed.instant.epochSecond)
            o.writeInt(c.committed.offsetSeconds)
            o.writeLong(c.authored.instant.epochSecond)
            o.writeInt(c.authored.offsetSeconds)
            o.writeBoolean(c.isMerge)
            nullable(o, c.message)
            val f = c.features
            o.writeBoolean(f.ignored)
            o.writeBoolean(f.bugfix)
            o.writeInt(f.issueKeys.size)
            f.issueKeys.forEach { str(o, it) }
            nullable(o, f.conventionalType)
            o.writeInt(f.coAuthors.size)
            f.coAuthors.forEach { identity(o, it) }
            o.writeInt(f.subjectLength)
            o.writeBoolean(f.hasBody)
            o.writeInt(c.mergeKeys.size)
            c.mergeKeys.forEach { str(o, it) }
            o.writeInt(c.pullRequests.size)
            c.pullRequests.forEach { str(o, it) }
            o.writeBoolean(c.fromPullRequest)
            o.writeBoolean(c.automated)
            o.writeInt(c.changes.size)
            for (ch in c.changes) {
                str(o, ch.path)
                nullable(o, ch.oldPath)
                o.writeByte(ch.changeType.ordinal)
                o.writeInt(ch.linesAdded)
                o.writeInt(ch.linesDeleted)
                o.writeBoolean(ch.isBinary)
            }
        }
    }

    private fun read(i: DataInputStream): CachedHistory {
        checkHeader(i)
        val total = i.readInt()
        val merges = i.readInt()
        val shallow = i.readBoolean()
        val offsets = i.readInt()
        val renamesSkipped = i.readBoolean()
        val mainBranch = MainBranch(i.readInt(), i.readInt(), i.readInt())
        val n = i.readInt()
        val commits = ArrayList<HistoryCommit>(n)
        repeat(n) {
            val sha = str(i)
            val author = identity(i)
            val committed = GitTime(Instant.ofEpochSecond(i.readLong()), i.readInt())
            val authored = GitTime(Instant.ofEpochSecond(i.readLong()), i.readInt())
            val merge = i.readBoolean()
            val message = nullable(i)
            val ignored = i.readBoolean()
            val bugfix = i.readBoolean()
            val keys = List(i.readInt()) { str(i) }
            val type = nullable(i)
            val co = List(i.readInt()) { identity(i) }
            val subject = i.readInt()
            val body = i.readBoolean()
            val mergeKeys = List(i.readInt()) { str(i) }
            val pullRequests = List(i.readInt()) { str(i) }.toSet()
            val fromPullRequest = i.readBoolean()
            val automated = i.readBoolean()
            val changes = List(i.readInt()) {
                FileChange(
                    str(i),
                    nullable(i),
                    ChangeType.entries[i.readUnsignedByte()],
                    i.readInt(),
                    i.readInt(),
                    i.readBoolean()
                )
            }
            commits += HistoryCommit(
                sha,
                author,
                committed,
                authored,
                merge,
                message,
                MessageFeatures(ignored, bugfix, keys, type, co, subject, body),
                changes,
                mergeKeys,
                pullRequests,
                fromPullRequest,
                automated,
            )
        }
        if (i.read() != -1) throw EOFException("trailing data")
        return CachedHistory(commits, total, merges, shallow, offsets, renamesSkipped, mainBranch)
    }

    private fun str(o: DataOutputStream, s: String) {
        val b = s.toByteArray(
            StandardCharsets.UTF_8
        )
        o.writeInt(b.size)
        o.write(b)
    }
    private fun str(i: DataInputStream): String {
        val b = ByteArray(
            i.readInt().also { require(it in 0..MAX_STRING) { "string length $it" } }
        )
        i.readFully(b)
        return String(b, StandardCharsets.UTF_8)
    }
    private fun nullable(o: DataOutputStream, s: String?) {
        o.writeBoolean(s != null)
        if (s != null) str(o, s)
    }
    private fun nullable(i: DataInputStream): String? = if (i.readBoolean()) str(i) else null
    private fun identity(o: DataOutputStream, id: Identity) {
        str(o, id.name)
        nullable(o, id.email)
    }
    private fun identity(i: DataInputStream): Identity = Identity(str(i), nullable(i))

    private companion object {
        const val MAX_STRING = 64 * 1024 * 1024
    }
}

private fun checkHeader(i: DataInputStream) {
    if (i.readInt() != MAGIC) throw IOException("not a GitLens cache file")
    val version = i.readInt()
    if (version != CacheKey.FORMAT_VERSION) throw IOException("cache format $version")
}

private const val MAGIC = 0x474C4331 // "GLC1"
