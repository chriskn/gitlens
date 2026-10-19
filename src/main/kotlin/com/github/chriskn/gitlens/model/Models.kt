package com.github.chriskn.gitlens.model

import java.time.Instant

data class AuthorId(val canonical: String)

data class Author(
    val id: AuthorId,
    val name: String,
    val email: String,
    val firstSeen: Instant,
    val lastSeen: Instant,
)

enum class ChangeType { ADDED, MODIFIED, DELETED, RENAMED, COPIED }

data class FileChange(
    val path: String,
    val oldPath: String? = null,
    val changeType: ChangeType,
    val linesAdded: Int,
    val linesDeleted: Int,
    val isBinary: Boolean = false,
)

data class Commit(
    val sha: String,
    val authorId: AuthorId,
    val authorName: String,
    val authorEmail: String,
    val committerName: String,
    val committerEmail: String,
    val timestamp: Instant,
    val message: String,
    val isMerge: Boolean,
    val changes: List<FileChange>,
    val coAuthors: List<CoAuthor> = emptyList(),
)

data class CoAuthor(val name: String, val email: String)

data class BlameEntry(
    val path: String,
    /** Lines owned per authorId (line count). */
    val linesByAuthor: Map<AuthorId, Int>,
    val totalLines: Int,
    val isBinary: Boolean = false,
)

data class RepositorySnapshot(
    val repoPath: String,
    val headSha: String,
    val branch: String,
    val commits: List<Commit>,
    val blameEntries: Map<String, BlameEntry>,
    val authors: Map<AuthorId, Author>,
)
