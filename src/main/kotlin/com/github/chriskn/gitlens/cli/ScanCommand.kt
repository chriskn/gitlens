package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.path
import com.github.chriskn.gitlens.config.InvalidValueException
import com.github.chriskn.gitlens.reader.GitException
import java.nio.file.Path
import java.time.ZoneOffset

/** A short look at a repository without running any analyzer: commits, authors, files and the time range. */
class ScanCommand : CliktCommand(name = "scan") {
    override fun help(context: Context): String =
        "Print a summary of the history (commits, authors, files, time range) without running analyzers. " +
            "The authors are shown as they appear in the repository, not as pseudonyms."
    private val input: Path by option(
        "-i",
        "--input",
        help = "The Git repository."
    ).path(mustExist = true, canBeFile = false).default(Path.of("."))
    private val branch: String by option("-b", "--branch", help = "Branch, tag or commit.").default("HEAD")
    private val since: String? by option(
        "-s",
        "--since",
        help = "Start of the read period: a duration such as 90t, 20w, 6m, 2j, or a date."
    )
    private val until: String? by option("--until", help = "End of the read period.")

    override fun run() {
        val scan = try {
            HistoryScan.read(input, branch, since, until)
        } catch (e: InvalidValueException) {
            throw UsageError(e.message ?: "Invalid value.")
        } catch (e: GitException) {
            echo("Error: ${e.message}", err = true)
            throw ProgramResult(1)
        }
        val commits = scan.commits
        val first = commits.minOfOrNull { it.committedAt }?.atOffset(ZoneOffset.UTC)?.toLocalDate()
        val last = commits.maxOfOrNull { it.committedAt }?.atOffset(ZoneOffset.UTC)?.toLocalDate()
        echo("Repository : $input")
        echo("Branch     : $branch")
        echo("Commit     : ${scan.sha.take(SHA_LENGTH)}")
        echo("Commits    : ${commits.size} (${scan.mergeCommits} merge commits left out)")
        echo("Authors    : ${commits.map { it.author }.toSet().size}")
        echo("Files      : ${commits.flatMap { it.changes }.map { it.path }.toSet().size} touched")
        echo("Time range : ${first ?: "-"} to ${last ?: "-"}")
        if (scan.shallow) echo("Warning    : shallow clone, the history before the clone depth is missing.")
    }
}

private const val SHA_LENGTH = 12
