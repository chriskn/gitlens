package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.multiple
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.types.path
import java.nio.file.Path

class OffboardCommand : CliktCommand(
    name = "offboard",
    help = "Simulate removal of one or more authors from an existing report " +
        "and show the new Truck Factor, newly orphaned files, and successor suggestions."
) {
    val input: Path by option("-i", "--input", help = "Path to app-data.json.")
        .path(mustExist = true)
        .default(Path.of("out/app-data.json"))

    val remove: List<String> by option(
        "--remove",
        help = "Author ID(s) to simulate removal for (comma-separated or repeated)."
    ).multiple(required = true)

    val output: Path? by option("-o", "--output", help = "Output directory for offboarding report.")
        .path()

    override fun run() {
        echo("gitlens offboard — not yet implemented")
    }
}
