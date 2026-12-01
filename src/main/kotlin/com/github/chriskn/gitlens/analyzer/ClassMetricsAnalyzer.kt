package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.AuthorStats
import com.github.chriskn.gitlens.config.DurationParser
import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.ClassRow
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.SourceFile
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The people who committed in the last `analysis.activeAuthorPeriod` before the end of the period (PLAN-PRD §2.7, D6). */
class ActiveAuthors(settings: Settings, commits: List<HistoryCommit>, windowEnd: LocalDate) {
    private val active: Set<Identity>

    init {
        val from = DurationParser.parseDuration(settings.analysis.activeAuthorPeriod).before(windowEnd)
        active = commits.filter { val d = it.utcDate(); !d.isBefore(from) && !d.isAfter(windowEnd) }.map { it.author }.toSet()
    }

    fun ratio(authors: Collection<Identity>): Double? =
        if (authors.isEmpty()) null else authors.count { it in active }.toDouble() / authors.size
}

/**
 * The 19 columns of `gitlens_classes` (PRD 3.1) for the source files of the analysed commit. All values are relative to
 * the period that was read (§2.3): `*_window` equals `*_total`. Days count from [windowEnd] (UTC dates), not from the clock.
 */
class ClassMetricsAnalyzer(settings: Settings, private val commits: List<HistoryCommit>, private val windowEnd: LocalDate) {

    private val activeAuthors = ActiveAuthors(settings, commits, windowEnd)

    fun analyze(files: List<SourceFile>, history: Map<String, List<Touch>>): List<ClassRow> =
        files.map { row(it, history[it.path].orEmpty()) }

    private fun row(file: SourceFile, touches: List<Touch>): ClassRow {
        val distinct = touches.map { it.commit }.distinctBy { it.sha }
        val stats = AuthorStats.of(distinct)
        val added = touches.sumOf { it.change.linesAdded.toLong() }
        val deleted = touches.sumOf { it.change.linesDeleted.toLong() }
        val bugfixes = distinct.count { it.features.bugfix }
        val first = distinct.minOfOrNull { it.utcDate() }
        val last = distinct.maxOfOrNull { it.utcDate() }
        return ClassRow(
            classFqn = file.classFqn,
            packageName = file.packageName,
            repoPath = file.path,
            commitCountTotal = distinct.size,
            commitCountWindow = distinct.size,
            linesAdded = added,
            linesDeleted = deleted,
            linesChurned = added + deleted,
            bugfixCommitCount = bugfixes,
            bugfixRatio = if (distinct.isEmpty()) null else bugfixes.toDouble() / distinct.size,
            daysSinceFirstCommit = first?.let { ChronoUnit.DAYS.between(it, windowEnd).toInt() },
            daysSinceLastChange = last?.let { ChronoUnit.DAYS.between(it, windowEnd).toInt() },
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
