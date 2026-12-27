package com.github.chriskn.gitlens.model

/** One row of `gitlens_classes`. A value is null when the class has no commits in the read period. */
data class ClassRow(
    val classFqn: String,
    val packageName: String,
    val repoPath: String,
    val commitCountTotal: Int,
    val linesAdded: Long,
    val linesDeleted: Long,
    val linesChurned: Long,
    val bugfixCommitCount: Int,
    val bugfixRatio: Double?,
    val daysSinceFirstCommit: Int?,
    val daysSinceLastChange: Int?,
    val distinctAuthorsTotal: Int,
    val mainAuthor: String?,
    val ownershipRatio: Double?,
    val classMajorityAuthors: Int?,
    val activeAuthorsRatio: Double?,
    val fractalValue: Double?,
    val loc: Int,
)

/** One row of `gitlens_packages`. */
data class PackageRow(
    val packageName: String,
    val classCount: Int,
    val packageCommitCount: Int,
    val packageChurnLines: Long,
    val packageBugfixCommits: Int,
    val packageDistinctAuthors: Int,
    val packageMajorityAuthors: Int?,
    val coChangedPackagesCount: Int,
    val linesOfCode: Long,
    val daysSinceLastChange: Int?,
    val bugfixRatio: Double?,
)

enum class CouplingType { INTRA_PACKAGE, CROSS_PACKAGE, CROSS_TECH }

/** One row of `gitlens_change_coupling_classes` or `gitlens_change_coupling_packages`. */
data class CouplingRow(
    val sourceId: String,
    val targetId: String,
    val sharedCommits: Int,
    val sourceCommits: Int,
    val targetCommits: Int,
    val couplingDegree: Double,
    val jaccardIndex: Double,
    val couplingType: CouplingType,
)
