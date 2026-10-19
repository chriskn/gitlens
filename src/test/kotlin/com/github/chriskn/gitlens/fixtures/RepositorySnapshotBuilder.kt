package com.github.chriskn.gitlens.fixtures

import com.github.chriskn.gitlens.model.Author
import com.github.chriskn.gitlens.model.AuthorId
import com.github.chriskn.gitlens.model.BlameEntry
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.CoAuthor
import com.github.chriskn.gitlens.model.Commit
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.RepositorySnapshot
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Kotlin DSL for constructing RepositorySnapshot test fixtures without a real Git repo.
 *
 * Usage:
 * ```
 * val snapshot = repositorySnapshot {
 *   author("alice", "alice@example.com")
 *   commit("abc123", "alice@example.com") {
 *     modified("src/Foo.kt", linesAdded = 10, linesDeleted = 2)
 *   }
 *   blame("src/Foo.kt") {
 *     lines("alice@example.com", 8)
 *   }
 * }
 * ```
 */
fun repositorySnapshot(
    repoPath: String = "/fake/repo",
    headSha: String = "deadbeef",
    branch: String = "main",
    block: RepositorySnapshotBuilder.() -> Unit,
): RepositorySnapshot = RepositorySnapshotBuilder(repoPath, headSha, branch).apply(block).build()

@DslMarker
annotation class SnapshotDsl

@SnapshotDsl
class RepositorySnapshotBuilder(
    private val repoPath: String,
    private val headSha: String,
    private val branch: String,
) {
    private val authorsByEmail = mutableMapOf<String, AuthorEntry>()
    private val commits = mutableListOf<CommitEntry>()
    private val blameEntries = mutableMapOf<String, BlameEntryBuilder>()

    fun author(
        name: String,
        email: String,
        firstSeen: Instant = epoch(2020, 1, 1),
        lastSeen: Instant = epoch(2024, 1, 1),
    ) {
        authorsByEmail[email] = AuthorEntry(name, email, firstSeen, lastSeen)
    }

    fun commit(
        sha: String,
        authorEmail: String,
        message: String = "fix: some change",
        timestamp: Instant = epoch(2023, 6, 1),
        isMerge: Boolean = false,
        coAuthors: List<CoAuthor> = emptyList(),
        block: CommitBuilder.() -> Unit = {},
    ) {
        val author = authorsByEmail[authorEmail]
            ?: AuthorEntry(name = authorEmail.substringBefore("@"), email = authorEmail)
                .also { authorsByEmail[authorEmail] = it }
        val changes = CommitBuilder().apply(block).build()
        commits += CommitEntry(sha, author, message, timestamp, isMerge, changes, coAuthors)
    }

    fun blame(path: String, block: BlameEntryBuilder.() -> Unit) {
        blameEntries.getOrPut(path) { BlameEntryBuilder(path) }.apply(block)
    }

    fun build(): RepositorySnapshot {
        // Derive author lifecycle from commits if not explicitly set
        val derivedAuthors = authorsByEmail.values.associate { entry ->
            val id = AuthorId(entry.email)
            val commitsForAuthor = commits.filter { it.author.email == entry.email }
            val first = commitsForAuthor.minOfOrNull { it.timestamp } ?: entry.firstSeen
            val last = commitsForAuthor.maxOfOrNull { it.timestamp } ?: entry.lastSeen
            id to Author(id, entry.name, entry.email, first, last)
        }

        val builtCommits = commits.map { e ->
            Commit(
                sha = e.sha,
                authorId = AuthorId(e.author.email),
                authorName = e.author.name,
                authorEmail = e.author.email,
                committerName = e.author.name,
                committerEmail = e.author.email,
                timestamp = e.timestamp,
                message = e.message,
                isMerge = e.isMerge,
                changes = e.changes,
                coAuthors = e.coAuthors,
            )
        }

        val builtBlame = blameEntries.mapValues { (path, builder) ->
            builder.build(derivedAuthors)
        }

        return RepositorySnapshot(
            repoPath = repoPath,
            headSha = headSha,
            branch = branch,
            commits = builtCommits,
            blameEntries = builtBlame,
            authors = derivedAuthors,
        )
    }
}

@SnapshotDsl
class CommitBuilder {
    private val changes = mutableListOf<FileChange>()

    fun added(path: String, linesAdded: Int = 10) =
        changes.add(FileChange(path, null, ChangeType.ADDED, linesAdded, 0))

    fun modified(path: String, linesAdded: Int = 5, linesDeleted: Int = 3) =
        changes.add(FileChange(path, null, ChangeType.MODIFIED, linesAdded, linesDeleted))

    fun deleted(path: String, linesDeleted: Int = 10) =
        changes.add(FileChange(path, null, ChangeType.DELETED, 0, linesDeleted))

    fun renamed(oldPath: String, newPath: String, linesAdded: Int = 0, linesDeleted: Int = 0) =
        changes.add(FileChange(newPath, oldPath, ChangeType.RENAMED, linesAdded, linesDeleted))

    fun binary(path: String, changeType: ChangeType = ChangeType.ADDED) =
        changes.add(FileChange(path, null, changeType, 0, 0, isBinary = true))

    fun build(): List<FileChange> = changes.toList()
}

@SnapshotDsl
class BlameEntryBuilder(private val path: String) {
    private val linesByEmail = mutableMapOf<String, Int>()
    var isBinary: Boolean = false

    fun lines(email: String, count: Int) {
        linesByEmail[email] = (linesByEmail[email] ?: 0) + count
    }

    fun build(authors: Map<AuthorId, Author>): BlameEntry {
        val emailToId = authors.values.associate { it.email to it.id }
        val byId = linesByEmail.mapKeys { (email, _) ->
            emailToId[email] ?: AuthorId(email)
        }
        return BlameEntry(
            path = path,
            linesByAuthor = byId,
            totalLines = byId.values.sum(),
            isBinary = isBinary,
        )
    }
}

private data class AuthorEntry(
    val name: String,
    val email: String,
    val firstSeen: Instant = epoch(2020, 1, 1),
    val lastSeen: Instant = epoch(2024, 1, 1),
)

private data class CommitEntry(
    val sha: String,
    val author: AuthorEntry,
    val message: String,
    val timestamp: Instant,
    val isMerge: Boolean,
    val changes: List<FileChange>,
    val coAuthors: List<CoAuthor>,
)

fun epoch(year: Int, month: Int, day: Int): Instant =
    LocalDate.of(year, month, day).atStartOfDay().toInstant(ZoneOffset.UTC)
