package com.github.chriskn.gitlens

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.versionOption
import com.github.chriskn.gitlens.cli.AnalyzeCommand
import com.github.chriskn.gitlens.cli.CheckCommand
import com.github.chriskn.gitlens.cli.DiffCommand
import com.github.chriskn.gitlens.cli.OffboardCommand
import com.github.chriskn.gitlens.cli.ScanCommand
import com.github.chriskn.gitlens.cli.SuggestMailmapCommand

class GitlensCommand : CliktCommand(
    name = "gitlens",
    help = "Analyze the Git history of a locally checked-out branch.\n\n" +
        "Produces HTML, JSON, and CSV reports focused on collaboration, " +
        "ownership, and change metrics."
) {
    init {
        versionOption(version = "0.1.0-SNAPSHOT", names = setOf("--version", "-V"))
        subcommands(
            ScanCommand(),
            AnalyzeCommand(),
            DiffCommand(),
            CheckCommand(),
            SuggestMailmapCommand(),
            OffboardCommand(),
        )
    }

    override fun run() = Unit
}
