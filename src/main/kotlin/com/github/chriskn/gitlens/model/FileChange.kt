package com.github.chriskn.gitlens.model

enum class ChangeType { ADDED, MODIFIED, DELETED, RENAMED, COPIED }

/**
 * One change of one file in one commit, as `git log --numstat --summary` reports it. For a binary file the line counts
 * are 0.
 */
data class FileChange(
    val path: String,
    val oldPath: String? = null,
    val changeType: ChangeType,
    val linesAdded: Int,
    val linesDeleted: Int,
    val isBinary: Boolean = false,
)
