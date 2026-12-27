package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.BugfixStormRow
import com.github.chriskn.gitlens.model.ChurnSizeRow
import com.github.chriskn.gitlens.model.Facts
import com.github.chriskn.gitlens.model.FileFacts
import com.github.chriskn.gitlens.model.RepeatOffenderRow
import com.github.chriskn.gitlens.model.SourceFile
import com.github.chriskn.gitlens.model.utcDate
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ln
import kotlin.math.pow

/**
 * `churn_size`: how often and how recently a class changed, weighted by its size: `score =
 * commit_count_total × ln(1 + loc) × 2^(−d / halfLife)`, with `d` the days from the last change to the end of the
 * period. "Churn" is the frequency of change like in Tornhill, not `lines_churned`. This is no hotspot in his sense,
 * because no complexity is in it; the hotspot comes with the join to jarlens. The size is the number of lines of the
 * blob at the analysed commit, so the score needs no blame.
 */
class ChurnSizeInsight(private val settings: Settings, private val windowEnd: LocalDate) {

    fun analyze(files: List<SourceFile>, facts: Facts): List<ChurnSizeRow> {
        val halfLife = settings.typed.churnHalfLife.daysBefore(windowEnd).coerceAtLeast(1).toDouble()
        val stable = settings.typed.stableMeanPeriod.daysBefore(windowEnd).toDouble()
        val unranked = files.map { file ->
            val f = facts[file.path]
            val dates = f.changeDates
            val d = f.daysSinceLastChange
            val mean = if (dates.size < 2) {
                null
            } else {
                ChronoUnit.DAYS.between(dates.first(), dates.last()).toDouble() / (dates.size - 1)
            }
            val score = if (d == null) 0.0 else f.commitCount * ln(1.0 + file.loc) * 2.0.pow(-d.toDouble() / halfLife)
            Triple(file, f.commitCount, Triple(d, mean, score))
        }
        val order = unranked.sortedWith(compareBy({ -it.third.third }, { it.first.classFqn }))
        val rank = order.withIndex().associate { (i, t) -> t.first.path to i + 1 }
        return unranked.map { (file, count, rest) ->
            ChurnSizeRow(
                repoPath = file.path,
                classFqn = file.classFqn, packageName = file.packageName, loc = file.loc, commitCountTotal = count,
                daysSinceLastChange = rest.first, meanDaysBetweenChanges = rest.second,
                stable = rest.second?.let { it >= stable } ?: false,
                churnSizeScore = rest.third, churnSizeRank = rank.getValue(file.path),
            )
        }
    }
}

/**
 * `repeat_offenders`: classes with at least `insights.repeatOffenders.minCommits` commits of which at least one is a
 * bug fix.
 */
class RepeatOffendersInsight(private val settings: Settings) {

    fun analyze(files: List<SourceFile>, facts: Facts): List<RepeatOffenderRow> {
        val candidates = files.map { it to facts[it.path] }.filter { (_, f) ->
            f.commitCount >= settings.insights.repeatOffenders.minCommits && f.bugfixCommits > 0
        }
        val order = candidates.sortedWith(
            compareBy({ -it.second.bugfixCommits }, { -ratio(it.second) }, { it.first.classFqn })
        )
        val rank = order.withIndex().associate { (i, candidate) -> candidate.first.path to i + 1 }
        return candidates.map { (file, f) ->
            RepeatOffenderRow(
                file.classFqn,
                file.packageName,
                f.commitCount,
                f.bugfixCommits,
                ratio(f),
                rank.getValue(file.path),
                file.path
            )
        }
    }
}

/** The ratio of a file with commits, which every candidate has. */
private fun ratio(facts: FileFacts): Double = checkNotNull(facts.bugfixRatio)

/**
 * `bugfix_storms`: at least `insights.bugfixStorm.minFixes` bug-fix commits of one class inside
 * `insights.bugfixStorm.window`. A storm starts at a fix and takes every fix up to the window after it, counted in UTC
 * calendar dates from the date of that first fix (`1m` after 31 January is 28 February); the next storm starts after
 * the last fix of the storm. Both parameters are own choices without a source.
 */
class BugfixStormsInsight(private val settings: Settings) {

    fun analyze(files: List<SourceFile>, facts: Facts): List<BugfixStormRow> {
        val window = settings.typed.bugfixStormWindow
        val minFixes = settings.insights.bugfixStorm.minFixes
        return files.mapNotNull { file ->
            val fixes = facts[file.path].bugfixes.map { it.utcDate() }
            val storms = ArrayList<Pair<LocalDate, LocalDate>>()
            var i = 0
            while (i < fixes.size) {
                val limit = window.after(fixes[i])
                var j = i
                while (j < fixes.size && !fixes[j].isAfter(limit)) j++
                if (j - i >= minFixes) {
                    storms.add(fixes[i] to fixes[j - 1])
                    i = j
                } else {
                    i++
                }
            }
            if (storms.isEmpty()) {
                null
            } else {
                BugfixStormRow(
                    file.classFqn,
                    file.packageName,
                    storms.size,
                    fixes.size,
                    storms.first().first,
                    storms.last().second,
                    file.path,
                )
            }
        }
    }
}
