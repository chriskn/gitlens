package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.path
import com.github.chriskn.gitlens.config.AnonymizeMode
import com.github.chriskn.gitlens.config.ConfigLoader
import com.github.chriskn.gitlens.reader.GitHistoryReader
import java.nio.file.Path
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class ScanCommand : CliktCommand(
    name = "scan",
    help = "Print a summary (commits, authors, files, time range) without running analyzers."
) {
    val input: Path by option("-i", "--input", help = "Path to the Git repository.")
        .path(mustExist = true, canBeFile = false)
        .default(Path.of("."))

    val config: Path? by option("--config", help = "Path to gitlens.yml (defaults to <repo>/gitlens.yml).")
        .path(mustExist = false)

    val since: String? by option("--since", help = "Include commits after this date (ISO-8601).")
    val until: String? by option("--until", help = "Include commits up to and including this date.")

    val anonymize: String? by option(
        "--anonymize",
        help = "Anonymization mode: off | pseudonymize | role-only (default: off)."
    )

    val noCache: Boolean by option("--no-cache").flag()

    override fun run() {
        val cfg = ConfigLoader.load(config).copy(
            since = since,
            until = until,
            noCache = noCache,
            anonymize = cfg_anonymize(),
        )
        val snapshot = try {
            GitHistoryReader().read(input, cfg)
        } catch (e: Exception) {
            echo("Error reading repository: ${e.message}", err = true)
            return
        }

        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault())
        val firstDate = snapshot.commits.minOfOrNull { it.timestamp }?.let { fmt.format(it) } ?: "—"
        val lastDate = snapshot.commits.maxOfOrNull { it.timestamp }?.let { fmt.format(it) } ?: "—"
        val fileCount = snapshot.commits.flatMap { it.changes }.map { it.path }.toSet().size

        echo("Repository : ${snapshot.repoPath}")
        echo("Branch     : ${snapshot.branch}")
        echo("HEAD SHA   : ${snapshot.headSha.take(12)}")
        echo("Commits    : ${snapshot.commits.size}")
        echo("Authors    : ${snapshot.authors.size}")
        echo("Files      : $fileCount")
        echo("Time range : $firstDate — $lastDate")
    }

    private fun cfg_anonymize() = com.github.chriskn.gitlens.config.AnonymizeConfig(
        mode = when (anonymize?.lowercase()) {
            "pseudonymize" -> AnonymizeMode.PSEUDONYMIZE
            "role-only" -> AnonymizeMode.ROLE_ONLY
            else -> AnonymizeMode.OFF
        }
    )
}
