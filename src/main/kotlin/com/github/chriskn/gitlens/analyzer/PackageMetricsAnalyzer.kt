package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.Facts
import com.github.chriskn.gitlens.model.PackageRow

/**
 * The columns of `gitlens_packages` (PRD 3.3). The values come from sets of commits, not from sums over files: a commit
 * that changes five classes of a package is one commit of the package (PLAN-PRD §2.2, the PoC counted it five times).
 * A file belongs to the package it has in the analysed commit, with its whole history.
 *
 * `co_changed_packages_count` needs the Change Coupling of Phase 12 and is 0 until then.
 */
class PackageMetricsAnalyzer {

    fun analyze(facts: Facts): List<PackageRow> =
        facts.packages.map { p ->
            PackageRow(
                packageName = p.packageName,
                classCount = p.classCount,
                packageCommitCount = p.commitCount,
                packageChurnLines = p.linesChurned,
                packageBugfixCommits = p.bugfixCommits,
                packageDistinctAuthors = p.authors.distinctAuthors,
                packageMajorityAuthors = p.authors.majorityAuthors,
                coChangedPackagesCount = 0,
            )
        }
}
