package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.DurationParser
import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.ClassRow
import com.github.chriskn.gitlens.model.Facts
import com.github.chriskn.gitlens.model.FileFacts
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.SourceFile
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The people who committed in the last `analysis.activeAuthorPeriod` before the end of the period (PLAN-PRD §2.7, D6).
 */
class ActiveAuthors(settings: Settings, commits: List<HistoryCommit>, windowEnd: LocalDate) {
    private val active: Set<Identity>

    init {
        val from = DurationParser.parseDuration(settings.analysis.activeAuthorPeriod).before(windowEnd)
        active = commits.filter {
            val d = it.utcDate()
            !d.isBefore(from) && !d.isAfter(windowEnd)
        }.map { it.author }.toSet()
    }

    fun ratio(authors: Collection<Identity>): Double? =
        if (authors.isEmpty()) null else authors.count { it in active }.toDouble() / authors.size
}

/**
 * The 19 columns of `gitlens_classes` (PRD 3.1) for the source files of the analysed commit. All values are relative to
 * the period that was read (§2.3): `*_window` equals `*_total`. Days count from [windowEnd] (UTC dates), not from the
 * clock.
 */
class ClassMetricsAnalyzer(
    settings: Settings,
    private val commits: List<HistoryCommit>,
    private val windowEnd: LocalDate
) {

    private val activeAuthors = ActiveAuthors(settings, commits, windowEnd)

    fun analyze(files: List<SourceFile>, facts: Facts): List<ClassRow> =
        files.map { row(it, facts[it.path]) }

    private fun row(file: SourceFile, f: FileFacts): ClassRow {
        val stats = f.authors
        return ClassRow(
            classFqn = file.classFqn,
            packageName = file.packageName,
            repoPath = file.path,
            commitCountTotal = f.commitCount,
            commitCountWindow = f.commitCount,
            linesAdded = f.linesAdded,
            linesDeleted = f.linesDeleted,
            linesChurned = f.linesChurned,
            bugfixCommitCount = f.bugfixCommits,
            bugfixRatio = if (f.commitCount == 0) null else f.bugfixCommits.toDouble() / f.commitCount,
            daysSinceFirstCommit = f.firstChange?.let { ChronoUnit.DAYS.between(it, windowEnd).toInt() },
            daysSinceLastChange = f.lastChange?.let { ChronoUnit.DAYS.between(it, windowEnd).toInt() },
            distinctAuthorsTotal = stats.distinctAuthors,
            distinctAuthorsWindow = stats.distinctAuthors,
            mainAuthor = stats.mainAuthor?.name,
            ownershipRatio = stats.ownershipRatio,
            classMajorityAuthors = stats.majorityAuthors,
            activeAuthorsRatio = activeAuthors.ratio(stats.authors),
            fractalValue = stats.fractalValue,
        )
    }
}
