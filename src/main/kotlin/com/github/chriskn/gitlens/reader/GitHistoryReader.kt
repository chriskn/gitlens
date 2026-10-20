package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.Author
import com.github.chriskn.gitlens.model.AuthorId
import com.github.chriskn.gitlens.model.BlameEntry
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.Commit
import com.github.chriskn.gitlens.model.CoAuthor
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.RepositorySnapshot
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.diff.DiffFormatter
import org.eclipse.jgit.diff.RawText
import org.eclipse.jgit.lib.ConfigConstants
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.revwalk.RevCommit
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.revwalk.filter.RevFilter
import org.eclipse.jgit.storage.file.FileRepositoryBuilder
import org.eclipse.jgit.util.io.DisabledOutputStream
import org.slf4j.LoggerFactory
import java.nio.charset.CodingErrorAction
import java.nio.file.FileSystems
import java.nio.file.Path
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

private val log = LoggerFactory.getLogger("GitHistoryReader")

class GitHistoryReader : RepositoryReader {

    override fun read(repoPath: Path, config: GitlensConfig): RepositorySnapshot {
        val repo = openRepo(repoPath)
        return repo.use { r ->
            val headSha = r.resolve(Constants.HEAD)?.name ?: error("Repository has no HEAD commit")
            val branch = r.branch ?: "HEAD"

            log.info("Reading history of {} @ {}", repoPath, branch)

            val commits = readCommits(r, config)
            val authors = buildAuthors(commits)
            val blameEntries = readBlame(r, config)

            RepositorySnapshot(
                repoPath = repoPath.toAbsolutePath().toString(),
                headSha = headSha,
                branch = branch,
                commits = commits,
                blameEntries = blameEntries,
                authors = authors,
            )
        }
    }

    private fun openRepo(repoPath: Path): Repository =
        FileRepositoryBuilder()
            .setGitDir(repoPath.resolve(".git").toFile())
            .readEnvironment()
            .findGitDir()
            .also { it.setup() }
            .build()

    private fun readCommits(repo: Repository, config: GitlensConfig): List<Commit> {
        val since = config.sinceDate()
        val until = config.untilDate()
        val pathMatchers = buildPathMatchers(config)

        val commits = mutableListOf<Commit>()
        RevWalk(repo).use { walk ->
            walk.markStart(walk.parseCommit(repo.resolve(Constants.HEAD)))
            walk.revFilter = RevFilter.NO_MERGES // default: merges excluded

            val formatter = DiffFormatter(DisabledOutputStream.INSTANCE)
            formatter.setRepository(repo)
            formatter.isDetectRenames = true
            repo.config.setInt(
                ConfigConstants.CONFIG_DIFF_SECTION,
                null,
                ConfigConstants.CONFIG_KEY_RENAMELIMIT,
                200
            )

            for (revCommit in walk) {
                val ts = Instant.ofEpochSecond(revCommit.commitTime.toLong())

                if (since != null && ts.isBefore(since)) break   // walk is newest-first; older commits follow
                if (until != null && ts.isAfter(until)) continue  // too new, keep looking for in-range commits

                val isMerge = revCommit.parentCount > 1
                val changes = readChanges(revCommit, formatter, repo, pathMatchers)
                val msg = decodeMessage(revCommit)
                val coAuthors = parseCoAuthors(msg)
                val authorName = revCommit.authorIdent.name ?: ""
                val authorEmail = revCommit.authorIdent.emailAddress ?: ""

                commits += Commit(
                    sha = revCommit.name,
                    authorId = AuthorId(canonicalize(authorName, authorEmail)),
                    authorName = authorName,
                    authorEmail = authorEmail,
                    committerName = revCommit.committerIdent.name ?: "",
                    committerEmail = revCommit.committerIdent.emailAddress ?: "",
                    timestamp = ts,
                    message = msg,
                    isMerge = isMerge,
                    changes = changes,
                    coAuthors = coAuthors,
                )
            }
        }

        log.info("Read {} commits", commits.size)
        return commits
    }

    private fun readChanges(
        revCommit: RevCommit,
        formatter: DiffFormatter,
        repo: Repository,
        pathMatchers: PathMatcherSet,
    ): List<FileChange> {
        val parentTree = revCommit.parentCount.let {
            if (it == 0) null else repo.parseCommit(revCommit.getParent(0))?.tree
        }
        val diffs = try {
            formatter.scan(parentTree, revCommit.tree)
        } catch (e: Exception) {
            log.warn("Failed to read diff for {}: {}", revCommit.name, e.message)
            return emptyList()
        }

        return diffs.mapNotNull { diff ->
            val newPath = diff.newPath?.takeIf { it != "/dev/null" }
            val oldPath = diff.oldPath?.takeIf { it != "/dev/null" }
            val effectivePath = newPath ?: oldPath ?: return@mapNotNull null

            if (!pathMatchers.matches(effectivePath)) return@mapNotNull null

            val changeType = when (diff.changeType) {
                org.eclipse.jgit.diff.DiffEntry.ChangeType.ADD -> ChangeType.ADDED
                org.eclipse.jgit.diff.DiffEntry.ChangeType.MODIFY -> ChangeType.MODIFIED
                org.eclipse.jgit.diff.DiffEntry.ChangeType.DELETE -> ChangeType.DELETED
                org.eclipse.jgit.diff.DiffEntry.ChangeType.RENAME -> ChangeType.RENAMED
                org.eclipse.jgit.diff.DiffEntry.ChangeType.COPY -> ChangeType.COPIED
                else -> ChangeType.MODIFIED
            }

            val isBinary = isBinaryEntry(diff, repo)
            val (added, deleted) = if (isBinary) Pair(0, 0) else countLines(diff, formatter)

            FileChange(
                path = effectivePath,
                oldPath = if (changeType == ChangeType.RENAMED || changeType == ChangeType.COPIED) oldPath else null,
                changeType = changeType,
                linesAdded = added,
                linesDeleted = deleted,
                isBinary = isBinary,
            )
        }
    }

    private fun isBinaryEntry(diff: org.eclipse.jgit.diff.DiffEntry, repo: Repository): Boolean {
        return try {
            val objectId = if (diff.newId.toObjectId() == ObjectId.zeroId()) diff.oldId.toObjectId()
                          else diff.newId.toObjectId()
            if (objectId == ObjectId.zeroId()) return false
            val loader = repo.open(objectId)
            val bytes = loader.getCachedBytes(4096)
            RawText.isBinary(bytes)
        } catch (e: Exception) {
            false
        }
    }

    private fun countLines(
        diff: org.eclipse.jgit.diff.DiffEntry,
        formatter: DiffFormatter,
    ): Pair<Int, Int> {
        return try {
            val editList = formatter.toFileHeader(diff).toEditList()
            var added = 0; var deleted = 0
            for (edit in editList) {
                added += edit.endB - edit.beginB
                deleted += edit.endA - edit.beginA
            }
            Pair(added, deleted)
        } catch (e: Exception) {
            Pair(0, 0)
        }
    }

    private fun readBlame(repo: Repository, config: GitlensConfig): Map<String, BlameEntry> {
        if (config.skipBlame) {
            log.info("Blame skipped (--no-blame)")
            return emptyMap()
        }

        val git = Git(repo)
        val pathMatchers = buildPathMatchers(config)
        val blameMap = ConcurrentHashMap<String, BlameEntry>()

        // Single tree-walk pass: separate text files from binary files
        val headCommit = repo.resolve(Constants.HEAD) ?: return emptyMap()
        val treeWalk = org.eclipse.jgit.treewalk.TreeWalk(repo)
        treeWalk.addTree(repo.parseCommit(headCommit).tree)
        treeWalk.isRecursive = true

        val textFiles = mutableListOf<String>()
        while (treeWalk.next()) {
            val path = treeWalk.pathString
            if (!pathMatchers.matches(path)) continue
            try {
                val bytes = repo.open(treeWalk.getObjectId(0)).getCachedBytes(8192)
                if (RawText.isBinary(bytes)) {
                    blameMap[path] = BlameEntry(path, emptyMap(), 0, isBinary = true)
                } else {
                    textFiles += path
                }
            } catch (e: Exception) {
                log.warn("Could not read {}: {}", path, e.message)
            }
        }

        val totalText = textFiles.size
        val binaryCount = blameMap.size
        log.info("Starting blame: {} text files, {} binary skipped", totalText, binaryCount)

        val threads = minOf(4, Runtime.getRuntime().availableProcessors())
        val pool = Executors.newFixedThreadPool(threads)
        val done = AtomicInteger(0)

        try {
            val futures = textFiles.map { path ->
                pool.submit {
                    try {
                        val result = git.blame().setFilePath(path).setFollowFileRenames(true).call()
                        if (result != null) {
                            val linesByAuthor = mutableMapOf<AuthorId, Int>()
                            var totalLines = 0
                            for (i in 0 until result.resultContents.size()) {
                                val name = result.getSourceAuthor(i)?.name ?: ""
                                val email = result.getSourceAuthor(i)?.emailAddress ?: ""
                                val id = AuthorId(canonicalize(name, email))
                                linesByAuthor[id] = (linesByAuthor[id] ?: 0) + 1
                                totalLines++
                            }
                            blameMap[path] = BlameEntry(path, linesByAuthor, totalLines, isBinary = false)
                        }
                    } catch (e: Exception) {
                        log.warn("Blame failed for {}: {}", path, e.message)
                    }
                    val n = done.incrementAndGet()
                    if (n % 50 == 0 || n == totalText) log.info("  Blame: {}/{}", n, totalText)
                }
            }
            futures.forEach { it.get() }
        } finally {
            pool.shutdown()
        }

        log.info("Blame complete: {} text files, {} binary", totalText, binaryCount)
        return blameMap
    }

    private fun buildAuthors(commits: List<Commit>): Map<AuthorId, Author> {
        val authorMap = mutableMapOf<AuthorId, Author>()
        for (commit in commits) {
            val id = commit.authorId
            val existing = authorMap[id]
            authorMap[id] = Author(
                id = id,
                name = commit.authorName,
                email = commit.authorEmail,
                firstSeen = if (existing == null || commit.timestamp < existing.firstSeen) commit.timestamp
                            else existing.firstSeen,
                lastSeen = if (existing == null || commit.timestamp > existing.lastSeen) commit.timestamp
                           else existing.lastSeen,
            )
        }
        return authorMap
    }

    private fun parseCoAuthors(message: String): List<CoAuthor> {
        val regex = Regex("""Co-Authored-By:\s+(.+?)\s+<(.+?)>""", RegexOption.IGNORE_CASE)
        return regex.findAll(message).map { CoAuthor(it.groupValues[1], it.groupValues[2]) }.toList()
    }

    private fun decodeMessage(revCommit: RevCommit): String {
        return try {
            revCommit.fullMessage ?: ""
        } catch (e: Exception) {
            // Fallback for non-UTF-8 messages
            val raw = revCommit.rawBuffer
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE)
            decoder.decode(java.nio.ByteBuffer.wrap(raw)).toString()
        }
    }

    private fun canonicalize(name: String, email: String): String =
        email.lowercase().trim().ifEmpty { name.lowercase().trim() }
}

// ──────── path filtering ────────

private class PathMatcherSet(
    private val includeMatchers: List<java.nio.file.PathMatcher>,
    private val excludeMatchers: List<java.nio.file.PathMatcher>,
) {
    fun matches(path: String): Boolean {
        val p = Path.of(path)
        if (includeMatchers.isNotEmpty() && includeMatchers.none { it.matches(p) }) return false
        if (excludeMatchers.any { it.matches(p) }) return false
        return true
    }
}

private fun buildPathMatchers(config: GitlensConfig): PathMatcherSet {
    val fs = FileSystems.getDefault()
    val effectiveInclude = config.includePaths + config.extraIncludePaths
    val effectiveExclude = config.excludePaths + config.extraExcludePaths
    val include = effectiveInclude.map { fs.getPathMatcher("glob:$it") }
    val exclude = effectiveExclude.map { fs.getPathMatcher("glob:$it") }
    return PathMatcherSet(include, exclude)
}

// ──────── date parsing for --since / --until ────────

private fun GitlensConfig.sinceDate(): Instant? = since?.let { parseDate(it) }
private fun GitlensConfig.untilDate(): Instant? = until?.let { parseDate(it) }

private fun parseDate(s: String): Instant? = try {
    LocalDate.parse(s).atStartOfDay().toInstant(ZoneOffset.UTC)
} catch (e: DateTimeParseException) {
    log.warn("Could not parse date '{}', ignoring filter", s)
    null
}
