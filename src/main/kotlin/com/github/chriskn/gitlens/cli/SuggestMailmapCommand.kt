package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.path
import java.nio.file.Path

class SuggestMailmapCommand : CliktCommand(
    name = "suggest-mailmap",
    help = "Find authors with the same name but different emails (or vice versa) " +
        "and print suggested .mailmap lines to stdout."
) {
    val input: Path by option("-i", "--input", help = "Path to the Git repository.")
        .path(mustExist = true, canBeFile = false)
        .default(Path.of("."))

    override fun run() {
        echo("gitlens suggest-mailmap — not yet implemented")
    }
}
