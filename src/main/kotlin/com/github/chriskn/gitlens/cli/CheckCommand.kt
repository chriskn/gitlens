package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.path
import com.github.chriskn.gitlens.analyzer.ThresholdChecker
import com.github.chriskn.gitlens.analyzer.ThresholdSeverity
import com.github.chriskn.gitlens.config.ConfigLoader
import com.github.chriskn.gitlens.export.AppData
import kotlinx.serialization.json.Json
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.system.exitProcess

class CheckCommand : CliktCommand(
    name = "check",
    help = "Evaluate thresholds from an existing app-data.json. " +
        "Exit code 0 = all OK, 1 = threshold violation, 2 = error."
) {
    val input: Path by option("-i", "--input", help = "Path to app-data.json.")
        .path(mustExist = true)
        .default(Path.of("out/app-data.json"))

    val config: Path? by option("--config", help = "Path to gitlens.yml with threshold overrides.")
        .path(mustExist = false)

    private val lenientJson = Json { ignoreUnknownKeys = true }

    override fun run() {
        val cfg = ConfigLoader.load(config)

        val appData = try {
            lenientJson.decodeFromString<AppData>(input.readText())
        } catch (e: Exception) {
            echo("Error reading ${input}: ${e.message}", err = true)
            exitProcess(2)
        }

        val result = ThresholdChecker().check(appData, cfg)

        if (result.violations.isEmpty()) {
            echo("✓ All thresholds passed.")
            return
        }

        for (v in result.violations) {
            val icon = if (v.severity == ThresholdSeverity.FAIL) "✗ FAIL" else "⚠ WARN"
            echo("$icon  [${v.rule}]  ${v.message}  (actual=${v.actual}, threshold=${v.threshold})")
        }

        val failCount = result.violations.count { it.severity == ThresholdSeverity.FAIL }
        val warnCount = result.violations.count { it.severity == ThresholdSeverity.WARN }
        echo("")
        echo("${failCount} failure(s), ${warnCount} warning(s).")

        exitProcess(result.exitCode)
    }
}
