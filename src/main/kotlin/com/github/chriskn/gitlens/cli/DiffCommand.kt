package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.types.path
import java.nio.file.Path

class DiffCommand : CliktCommand(
    name = "diff",
    help = "Compare two app-data.json reports and show deltas (trends, new/gone risk files)."
) {
    val reportA: Path by argument("report-a", help = "First app-data.json report.").path(mustExist = true)
    val reportB: Path by argument("report-b", help = "Second app-data.json report.").path(mustExist = true)

    override fun run() {
        echo("gitlens diff — not yet implemented")
    }
}
