package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.path
import java.nio.file.Path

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

    override fun run() {
        echo("gitlens check — not yet implemented")
    }
}
