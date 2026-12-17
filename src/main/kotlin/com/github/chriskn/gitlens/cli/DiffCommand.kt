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
 * Compares two report directories of the same repository (PLAN-PRD, D4). Exit code 0, or 2 when a report cannot be
 * read.
 */
class DiffCommand : CliktCommand(name = "diff") {
    override fun help(context: Context): String =
        "Compare two gitlens report directories: new and resolved risk classes, Truck Factor and the biggest churn " +
            "gainers."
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
        echo("  A: ${delta.labelA}")
        echo("  B: ${delta.labelB}")
        delta.notes.forEach { echo("  Note: $it") }
        echo("")
        echo("Summary")
        echo(
            "  Classes:        ${delta.classesBefore} -> ${delta.classesAfter} (${signed(
                delta.classesAfter - delta.classesBefore
            )})"
        )
        if (delta.truckFactorBefore != null && delta.truckFactorAfter != null) {
            echo(
                "  Truck Factor:   ${delta.truckFactorBefore} -> ${delta.truckFactorAfter} (${signed(
                    delta.truckFactorAfter - delta.truckFactorBefore
                )})"
            )
        }
        if (delta.refactorBefore != null && delta.refactorAfter != null) {
            echo(
                "  REFACTOR:       ${delta.refactorBefore} -> ${delta.refactorAfter} (${signed(
                    delta.refactorAfter - delta.refactorBefore
                )})"
            )
        }
        if (delta.newRisk.isNotEmpty()) {
            echo("")
            echo("New risk classes (${delta.newRisk.size})")
            printCapped("+", delta.newRisk)
        }
        if (delta.resolvedRisk.isNotEmpty()) {
            echo("")
            echo("Resolved risk classes (${delta.resolvedRisk.size})")
            printCapped("-", delta.resolvedRisk)
        }
        if (delta.churnGainers.isNotEmpty()) {
            echo("")
            echo("Biggest churn gainers (lines_churned)")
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
