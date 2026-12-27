package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.double
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.path
import com.github.ajalt.clikt.parameters.types.restrictTo
import com.github.chriskn.gitlens.export.table.MetricText
import com.github.chriskn.gitlens.export.table.Report
import com.github.chriskn.gitlens.export.table.ReportException
import com.github.chriskn.gitlens.model.CheckOutcome
import com.github.chriskn.gitlens.model.CheckResult
import com.github.chriskn.gitlens.model.CheckRule
import com.github.chriskn.gitlens.model.CheckThresholds
import java.nio.file.Path

/**
 * Applies limits to the numbers of a report directory written by an earlier run. Exit code 0: no
 * failure, 1: a limit is violated, 2: the report cannot be read. A warning alone is exit code 0 unless `--strict` is
 * set.
 */
class CheckCommand : CliktCommand(name = "check") {
    override fun help(context: Context): String =
        "Check the numbers of a GitLens report directory against limits. Exit code 0 = no failure, 1 = limit " +
            "violated, 2 = report unreadable. " +
            "Rules that need a run with --blame are skipped and named when the report has no ownership data."
    private val input: Path by option(
        "-i",
        "--input",
        help = "The report directory (the -o of an earlier run)."
    ).path().default(Path.of("out"))
    private val strict by option("--strict", help = "Treat warnings like failures.").flag()
    private val minTruckFactor by option(
        "--min-truck-factor",
        help = "Fail below this Truck Factor."
    ).int().restrictTo(min = 0).default(CheckThresholds().minTruckFactor)
    private val failInactive by option(
        "--fail-inactive-ratio",
        help = "Fail above this share of files whose main author is inactive."
    ).double().restrictTo(0.0..1.0).default(CheckThresholds().failInactiveRatio)
    private val warnInactive by option(
        "--warn-inactive-ratio",
        help = "Warn above this share."
    ).double().restrictTo(0.0..1.0).default(CheckThresholds().warnInactiveRatio)
    private val failRefactor by option(
        "--fail-refactor-ratio",
        help = "Fail above this share of REFACTOR classes."
    ).double().restrictTo(0.0..1.0).default(CheckThresholds().failRefactorRatio)
    private val warnRefactor by option(
        "--warn-refactor-ratio",
        help = "Warn above this share."
    ).double().restrictTo(0.0..1.0).default(CheckThresholds().warnRefactorRatio)
    private val warnSingleAuthor by option(
        "--warn-single-author-ratio",
        help = "Warn above this share of single-author files."
    ).double().restrictTo(0.0..1.0).default(CheckThresholds().warnSingleAuthorRatio)

    override fun run() {
        val report = try {
            Report.load(input)
        } catch (e: ReportException) {
            echo("Error: ${e.message}", err = true)
            throw ProgramResult(2)
        }
        val limits = CheckThresholds(
            minTruckFactor,
            failInactive,
            warnInactive,
            failRefactor,
            warnRefactor,
            warnSingleAuthor
        )
        val outcomes = ReportChecker(report, limits).check()
        val violations = outcomes.filter { it.result == CheckResult.FAILED || it.result == CheckResult.WARNING }

        outcomes.filter { it.result == CheckResult.SKIPPED }
            .forEach { echo("SKIP  ${it.rule.id} (needs a run with --blame)") }
        if (violations.isEmpty()) echo("OK    All checked limits passed.")
        violations.forEach { echo(line(it)) }

        val fails = violations.count { it.result == CheckResult.FAILED }
        val warns = violations.size - fails
        if (violations.isNotEmpty()) echo("$fails failure(s), $warns warning(s).")
        if (fails > 0 || (strict && warns > 0)) throw ProgramResult(1)
    }

    /** One violation as a line: how bad, which rule, what it means, the value and the limit. */
    private fun line(outcome: CheckOutcome): String {
        val severity = if (outcome.result == CheckResult.FAILED) "FAIL" else "WARN"
        val value = outcome.value ?: 0.0
        val (message, actual, limit) = if (outcome.rule == CheckRule.TRUCK_FACTOR) {
            Triple("Truck Factor is too low", "${value.toInt()}", ">= ${outcome.limit.toInt()}")
        } else {
            val percent = MetricText.percent(outcome.limit)
            Triple("More than $percent ${meaning(outcome.rule)}", MetricText.percent(value), "<= $percent")
        }
        return "$severity  [${outcome.rule.id}]  $message  (actual=$actual, limit=$limit)"
    }

    private fun meaning(rule: CheckRule): String = when (rule) {
        CheckRule.INACTIVE_MAIN_AUTHOR -> "of the files have a main author without recent commits"
        CheckRule.SINGLE_AUTHOR_FILE -> "of the files were changed by one author only"
        else -> "of the classes have a history risk class REFACTOR"
    }
}
