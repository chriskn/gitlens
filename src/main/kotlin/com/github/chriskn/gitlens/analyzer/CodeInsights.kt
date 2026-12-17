package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.DurationParser
import com.github.chriskn.gitlens.config.GitDuration
import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.BugfixStormRow
import com.github.chriskn.gitlens.model.ChurnSizeRow
import com.github.chriskn.gitlens.model.Facts
import com.github.chriskn.gitlens.model.RepeatOffenderRow
import com.github.chriskn.gitlens.model.SourceFile
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ln
import kotlin.math.pow

/** The days of a configured duration, counted back from [reference] (months and years are calendar units). */
internal fun days(duration: String, reference: LocalDate): Long {
    val parsed: GitDuration = DurationParser.parseDuration(duration)
    return ChronoUnit.DAYS.between(parsed.before(reference), reference)
}

/**
 * `churn_size`: how often and how recently a class changed, weighted by its size (PLAN-PRD §2.7, point 8): `score =
 * commit_count_total × ln(1 + loc) × 2^(−d / halfLife)`, with `d` the days from the last change to the end of the
 * period. "Churn" is the frequency of change like in Tornhill, not `lines_churned`. This is no hotspot in his sense,
 * because no complexity is in it; the hotspot comes with the join to jarlens. The size is the number of lines of the
 * blob at the analysed commit, so the score needs no blame (D27).
 */
class ChurnSizeInsight(private val settings: Settings, private val windowEnd: LocalDate) {

    fun analyze(files: List<SourceFile>, facts: Facts): List<ChurnSizeRow> {
        val halfLife = days(settings.insights.churnSize.halfLife, windowEnd).coerceAtLeast(1).toDouble()
        val stable = days(settings.insights.stableMeanPeriod, windowEnd).toDouble()
        val unranked = files.map { file ->
            val f = facts[file.path]
            val dates = f.changeDates
            val d = f.lastChange?.let { ChronoUnit.DAYS.between(it, windowEnd) }
            val mean = if (dates.size < 2) {
                null
            } else {
                ChronoUnit.DAYS.between(
                    dates.first(),
                    dates.last()
                ).toDouble() / (dates.size - 1)
            }
            val score = if (d == null) 0.0 else f.commitCount * ln(1.0 + file.loc) * 2.0.pow(-d.toDouble() / halfLife)
            Triple(file, f.commitCount, Triple(d?.toInt(), mean, score))
        }
        val order = unranked.sortedWith(compareBy({ -it.third.third }, { it.first.classFqn }))
        val rank = order.withIndex().associate { (i, t) -> t.first.path to i + 1 }
        return unranked.map { (file, count, rest) ->
            ChurnSizeRow(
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
        val candidates = files.mapNotNull { file ->
            val f = facts[file.path]
            if (f.commitCount < settings.insights.repeatOffenders.minCommits || f.bugfixCommits == 0) {
                null
            } else {
                Triple(file, f.commitCount, f.bugfixCommits)
            }
        }
        val order = candidates.sortedWith(
            compareBy({ -it.third }, { -it.third.toDouble() / it.second }, { it.first.classFqn })
        )
        val rank = order.withIndex().associate { (i, t) -> t.first.path to i + 1 }
        return candidates.map { (file, total, fixes) ->
            RepeatOffenderRow(
                file.classFqn,
                file.packageName,
                total,
                fixes,
                fixes.toDouble() / total,
                rank.getValue(file.path)
            )
        }
    }
}

/**
 * `bugfix_storms`: at least `insights.bugfixStorm.minFixes` bug-fix commits of one class inside
 * `insights.bugfixStorm.window`. A storm starts at a fix and takes every fix up to the window after it; the next one
 * starts after the last fix of the storm. Both parameters are own choices without a source (PLAN-PRD §6).
 */
class BugfixStormsInsight(private val settings: Settings, private val windowEnd: LocalDate) {

    fun analyze(files: List<SourceFile>, facts: Facts): List<BugfixStormRow> {
        val windowDays = days(settings.insights.bugfixStorm.window, windowEnd)
        val minFixes = settings.insights.bugfixStorm.minFixes
        return files.mapNotNull { file ->
            val fixes = facts[file.path].commitsChronological.filter { it.features.bugfix }.map { it.committedAt }
            val storms = ArrayList<Pair<java.time.Instant, java.time.Instant>>()
            var i = 0
            while (i < fixes.size) {
                val limit = fixes[i].plusSeconds(windowDays * SECONDS_PER_DAY)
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
                    storms.first().first.atOffset(java.time.ZoneOffset.UTC).toLocalDate().toString(),
                    storms.last().second.atOffset(java.time.ZoneOffset.UTC).toLocalDate().toString(),
                )
            }
        }
    }
}

private const val SECONDS_PER_DAY = 86_400L
