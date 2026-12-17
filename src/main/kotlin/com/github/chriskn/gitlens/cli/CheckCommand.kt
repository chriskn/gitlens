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
import com.github.chriskn.gitlens.export.table.Report
import com.github.chriskn.gitlens.export.table.ReportException
import java.nio.file.Path

/**
 * Applies limits to the numbers of a report directory written by an earlier run (PLAN-PRD, D4). Exit code 0: no
 * failure, 1: a limit is violated, 2: the report cannot be read. A warning alone is exit code 0 unless `--strict` is
 * set.
 */
class CheckCommand : CliktCommand(name = "check") {
    override fun help(context: Context): String =
        "Check the numbers of a gitlens report directory against limits. Exit code 0 = no failure, 1 = limit " +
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
    ).int().default(CheckThresholds().minTruckFactor)
    private val failInactive by option(
        "--fail-inactive-ratio",
        help = "Fail above this share of files whose main author is inactive."
    ).double().default(CheckThresholds().failInactiveRatio)
    private val warnInactive by option(
        "--warn-inactive-ratio",
        help = "Warn above this share."
    ).double().default(CheckThresholds().warnInactiveRatio)
    private val failRefactor by option(
        "--fail-refactor-ratio",
        help = "Fail above this share of REFACTOR classes."
    ).double().default(CheckThresholds().failRefactorRatio)
    private val warnRefactor by option(
        "--warn-refactor-ratio",
        help = "Warn above this share."
    ).double().default(CheckThresholds().warnRefactorRatio)
    private val warnSingleAuthor by option(
        "--warn-single-author-ratio",
        help = "Warn above this share of single-author files."
    ).double().default(CheckThresholds().warnSingleAuthorRatio)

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
        val result = ReportChecker(report, limits).check()

        result.skipped.forEach { echo("SKIP  $it") }
        if (result.violations.isEmpty()) echo("OK    All checked limits passed.")
        for (v in result.violations) echo(
            "${v.severity.name.padEnd(
                SEVERITY_WIDTH
            )}  [${v.rule}]  ${v.message}  (actual=${v.actual}, limit=${v.threshold})"
        )

        val fails = result.violations.count { it.severity == CheckSeverity.FAIL }
        val warns = result.violations.count { it.severity == CheckSeverity.WARN }
        if (result.violations.isNotEmpty()) echo("$fails failure(s), $warns warning(s).")
        if (fails > 0 || (strict && warns > 0)) throw ProgramResult(1)
    }
}

private const val SEVERITY_WIDTH = 4
