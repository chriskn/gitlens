package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.AuthorStats
import com.github.chriskn.gitlens.model.PackageRow
import com.github.chriskn.gitlens.model.SourceFile

/**
 * The columns of `gitlens_packages` (PRD 3.3). The values come from sets of commits, not from sums over files: a commit
 * that changes five classes of a package is one commit of the package (PLAN-PRD §2.2, the PoC counted it five times).
 * A file belongs to the package it has in the analysed commit, with its whole history.
 *
 * `co_changed_packages_count` needs the Change Coupling of Phase 12 and is 0 until then.
 */
class PackageMetricsAnalyzer {

    fun analyze(files: List<SourceFile>, history: Map<String, List<Touch>>): List<PackageRow> =
        files.groupBy { it.packageName }.map { (name, members) ->
            val touches = members.flatMap { history[it.path].orEmpty() }
            val commits = touches.map { it.commit }.distinctBy { it.sha }
            val stats = AuthorStats.of(commits)
            PackageRow(
                packageName = name,
                classCount = members.size,
                packageCommitCount = commits.size,
                packageChurnLines = touches.sumOf { it.change.linesAdded.toLong() + it.change.linesDeleted },
                packageBugfixCommits = commits.count { it.features.bugfix },
                packageDistinctAuthors = stats.distinctAuthors,
                packageMajorityAuthors = stats.majorityAuthors,
                coChangedPackagesCount = 0,
            )
        }
}
