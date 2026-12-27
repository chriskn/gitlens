package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.Facts
import com.github.chriskn.gitlens.model.PackageRow

/**
 * The columns of `gitlens_packages`. The values come from sets of commits, not from sums over files: a commit
 * that changes five classes of a package is one commit of the package, not five.
 * A file belongs to the package it has in the analysed commit, with its whole history.
 *
 * `co_changed_packages_count` is the number of packages the package is coupled to by the Change Coupling.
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
                linesOfCode = p.linesOfCode,
                daysSinceLastChange = p.daysSinceLastChange,
                bugfixRatio = p.bugfixRatio,
            )
        }
}
