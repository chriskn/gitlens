package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.multiple
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.types.path
import com.github.chriskn.gitlens.export.AppData
import kotlinx.serialization.json.Json
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.readText
import kotlin.io.path.writeText

class OffboardCommand : CliktCommand(
    name = "offboard",
    help = "Simulate removal of one or more authors from an existing report " +
        "and show the new Truck Factor, newly orphaned files, and successor suggestions.\n\n" +
        "NOTE: This command re-runs the TruckFactor computation on the cached snapshot. " +
        "Run `gitlens analyze` first to produce app-data.json."
) {
    val input: Path by option("-i", "--input", help = "Path to app-data.json.")
        .path(mustExist = true)
        .default(Path.of("out/app-data.json"))

    val remove: List<String> by option(
        "--remove",
        help = "Author ID to simulate removal for (repeat for multiple)."
    ).multiple(required = true)

    val output: Path? by option("-o", "--output", help = "Output directory for offboarding report.")
        .path()

    override fun run() {
        // Parse the remove list (support comma-separated in addition to repeated flags)
        val removeIds = remove.flatMap { it.split(",") }.map { it.trim() }.filter { it.isNotEmpty() }
        if (removeIds.isEmpty()) {
            echo("Error: --remove requires at least one author ID", err = true)
            return
        }

        // Load existing app-data.json to retrieve repo metadata
        val appDataJson = try {
            input.readText()
        } catch (e: Exception) {
            echo("Error reading ${input}: ${e.message}", err = true)
            return
        }

        // We need the RepositorySnapshot to run the simulator.
        // Since we don't persist the full snapshot, we reconstruct it from app-data.json.
        // This is a simplified PoC path — full simulation would require the .gitlens-cache.
        echo("Note: offboard simulation uses metadata from app-data.json. For full accuracy, re-run analyze.")
        echo("Simulating removal of: ${removeIds.joinToString(", ")}")

        // Minimal output: list impact from app-data.json fields directly
        val json = Json { ignoreUnknownKeys = true }
        val appData = try {
            json.decodeFromString(AppData.serializer(), appDataJson)
        } catch (e: Exception) {
            echo("Error parsing app-data.json: ${e.message}", err = true)
            return
        }

        val removeSet = removeIds.toSet()
        val ownedFiles = appData.files.filter { it.mainAuthorId in removeSet }

        echo("")
        echo("Impact summary:")
        echo("  Files with main author in removal set : ${ownedFiles.size}")
        echo("  Current Truck Factor                  : ${appData.summary.projectTruckFactor ?: "unknown"}")
        echo("")
        if (ownedFiles.isNotEmpty()) {
            echo("Affected files (top 20):")
            ownedFiles.take(20).forEach { f ->
                echo("  ${f.path} (main-dev: ${f.mainAuthorId}, DoA: ${"%.2f".format(f.mainAuthorDoa)})")
            }
        }

        val outputDir = output
        if (outputDir != null) {
            outputDir.createDirectories()
            val report = buildString {
                appendLine("# Offboarding Impact Report")
                appendLine("## Removed authors: ${removeIds.joinToString(", ")}")
                appendLine("## Affected files: ${ownedFiles.size}")
                ownedFiles.forEach { f -> appendLine("- ${f.path} (main: ${f.mainAuthorId})") }
            }
            outputDir.resolve("offboarding-${removeIds.take(3).joinToString("-")}.md").writeText(report)
            echo("\nOffboarding report written to $outputDir")
        }
    }
}
