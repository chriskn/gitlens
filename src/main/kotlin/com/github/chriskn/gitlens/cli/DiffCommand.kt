package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.types.path
import com.github.chriskn.gitlens.export.table.Report
import com.github.chriskn.gitlens.export.table.ReportException
import java.nio.file.Path

/**
 * Compares two report directories of the same repository. Exit code 0, or 2 when a report cannot be
 * read.
 */
class DiffCommand : CliktCommand(name = "diff") {
    override fun help(context: Context): String =
        "Compare two GitLens report directories: Truck Factor, classes whose main author became inactive or active " +
            "again and the biggest churn gainers."
    private val reportA: Path by argument("report-a", help = "The older report directory.").path()
    private val reportB: Path by argument("report-b", help = "The newer report directory.").path()

    override fun run() {
        val delta = try {
            ReportDiff(Report.load(reportA), Report.load(reportB)).diff()
        } catch (e: ReportException) {
            echo("Error: ${e.message}", err = true)
            throw ProgramResult(2)
        }
        echo("gitlens diff")
        echo("  A: ${delta.labels.before}")
        echo("  B: ${delta.labels.after}")
        delta.notes.forEach { echo("  Note: $it") }
        echo("")
        echo("Summary")
        echo(
            "  Classes:        ${delta.summary.classes.before} -> ${delta.summary.classes.after} (${signed(
                delta.summary.classes.after - delta.summary.classes.before
            )})"
        )
        if (delta.summary.truckFactor.before != null && delta.summary.truckFactor.after != null) {
            echo(
                "  Truck Factor:   ${delta.summary.truckFactor.before} -> ${delta.summary.truckFactor.after} (${signed(
                    delta.summary.truckFactor.after - delta.summary.truckFactor.before
                )})"
            )
        }
        if (delta.inactive.new.isNotEmpty()) {
            echo("")
            echo("New with an inactive main author (${delta.inactive.new.size})")
            printCapped("+", delta.inactive.new)
        }
        if (delta.inactive.resolved.isNotEmpty()) {
            echo("")
            echo("No longer with an inactive main author (${delta.inactive.resolved.size})")
            printCapped("-", delta.inactive.resolved)
        }
        if (delta.churnGainers.isNotEmpty()) {
            echo("")
            echo("Biggest churn gainers (Lines Churned)")
            delta.churnGainers.forEach { (cls, before, after) ->
                echo(
                    "  $cls  $before -> $after (+${after - before})"
                )
            }
        }
    }

    /** At most [LIMIT] lines; a long list says how many more there are. */
    private fun printCapped(mark: String, items: List<String>) {
        items.take(LIMIT).forEach { echo("  $mark $it") }
        if (items.size > LIMIT) echo("  ... and ${items.size - LIMIT} more")
    }

    private companion object {
        const val LIMIT = 20
    }

    private fun signed(n: Int) = if (n > 0) "+$n" else n.toString()
}
