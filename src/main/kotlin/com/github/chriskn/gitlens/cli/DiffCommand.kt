package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.types.path
import com.github.chriskn.gitlens.analyzer.DeltaAnalyzer
import com.github.chriskn.gitlens.export.AppData
import kotlinx.serialization.json.Json
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.system.exitProcess

class DiffCommand : CliktCommand(
    name = "diff",
    help = "Compare two app-data.json reports and show deltas (trends, new/gone risk files)."
) {
    val reportA: Path by argument("report-a", help = "First (older) app-data.json report.").path(mustExist = true)
    val reportB: Path by argument("report-b", help = "Second (newer) app-data.json report.").path(mustExist = true)

    private val lenientJson = Json { ignoreUnknownKeys = true }

    override fun run() {
        val a = load(reportA) ?: return
        val b = load(reportB) ?: return

        val delta = DeltaAnalyzer().diff(a, b)

        echo("=== gitlens diff ===")
        echo("  A: ${delta.reportA}")
        echo("  B: ${delta.reportB}")
        echo("")

        echo("── Summary ────────────────────────────────────")
        printDelta("Total files",      delta.totalFilesDelta)
        printDelta("Total authors",    delta.totalAuthorsDelta)
        printDelta("Minor contributors", delta.minorContributorDelta)
        delta.truckFactorDelta?.let   { printDelta("Truck Factor", it, higherIsBetter = true) }
        delta.refactorCountDelta?.let { printDelta("Refactor files", it, higherIsBetter = false) }
        delta.superviseCountDelta?.let { printDelta("Supervise files", it, higherIsBetter = false) }
        echo("")

        if (delta.newRiskFiles.isNotEmpty()) {
            echo("── New risk files (${delta.newRiskFiles.size}) ─────────────────")
            delta.newRiskFiles.forEach { echo("  + $it") }
            echo("")
        }

        if (delta.resolvedRiskFiles.isNotEmpty()) {
            echo("── Resolved risk files (${delta.resolvedRiskFiles.size}) ──────────────")
            delta.resolvedRiskFiles.forEach { echo("  ✓ $it") }
            echo("")
        }

        if (delta.biggestChurnGainers.isNotEmpty()) {
            echo("── Biggest churn gainers ───────────────────")
            delta.biggestChurnGainers.forEach { fd ->
                echo("  ${fd.path}  ${fd.before} → ${fd.after}  (${fd.trend})")
            }
        }
    }

    private fun load(path: Path): AppData? = try {
        lenientJson.decodeFromString<AppData>(path.readText())
    } catch (e: Exception) {
        echo("Error reading ${path}: ${e.message}", err = true)
        exitProcess(2)
    }

    private fun printDelta(label: String, delta: Int, higherIsBetter: Boolean = true) {
        val sign = if (delta > 0) "+" else ""
        val indicator = when {
            delta == 0 -> "  "
            (delta > 0) == higherIsBetter -> "↑ "
            else -> "↓ "
        }
        echo("  $indicator$label: $sign$delta")
    }
}
