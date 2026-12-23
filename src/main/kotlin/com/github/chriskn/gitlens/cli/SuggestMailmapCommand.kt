package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.path
import com.github.chriskn.gitlens.config.InvalidValueException
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.reader.GitException
import java.nio.file.Path

/**
 * Suggests `.mailmap` lines for the people who appear under more than one name or address. A person with two
 * addresses is one author only after the `.mailmap` says so; two names under one address are one author already, and a
 * line says which name is the proper one.
 */
object MailmapSuggester {

    /**
     * Lines of the form `Proper Name <proper@address> Other Name <other@address>`. [commits] are the commits as `git
     * log` reports them, so identities the `.mailmap` already merges do not appear. The most frequent form is the
     * proper one.
     */
    fun suggest(commits: List<HistoryCommit>): List<String> {
        // an address counts whatever its case, as in .mailmap
        val counts = commits.groupingBy { it.author.copy(email = it.author.email?.trim()?.lowercase()) }.eachCount()
        val lines = sortedSetOf<String>()

        // the same address under different names
        for ((_, ids) in counts.keys.filter { !it.email.isNullOrBlank() }.groupBy { it.email!!.trim().lowercase() }) {
            if (ids.size < 2) continue
            val proper = ids.sortedWith(compareBy({ -(counts[it] ?: 0) }, { it.name })).first()
            for (other in ids) if (other != proper) {
                lines.add(
                    "${proper.name} <${proper.email}> ${other.name} <${other.email}>"
                )
            }
        }
        // the same name under different addresses
        for ((_, ids) in counts.keys.filter { it.name.isNotBlank() }.groupBy { it.name.trim().lowercase() }) {
            if (ids.map { it.email?.trim()?.lowercase() }.toSet().size < 2) continue
            val proper = ids.sortedWith(compareBy({ -(counts[it] ?: 0) }, { it.email.orEmpty() })).first()
            for (other in ids) if (other.email?.trim()?.lowercase() != proper.email?.trim()?.lowercase()) {
                lines.add("${proper.name} <${proper.email.orEmpty()}> ${other.name} <${other.email.orEmpty()}>")
            }
        }
        return lines.toList()
    }
}

class SuggestMailmapCommand : CliktCommand(name = "suggest-mailmap") {
    override fun help(context: Context): String =
        "Print suggested .mailmap lines for people who appear under several names or addresses. " +
            "The output has the real names and addresses of the repository; it is meant to be reviewed and added to " +
            ".mailmap by hand."
    private val input: Path by option(
        "-i",
        "--input",
        help = "The Git repository."
    ).path(mustExist = true, canBeFile = false).default(Path.of("."))
    private val branch: String by option("-b", "--branch", help = "Branch, tag or commit.").default("HEAD")

    override fun run() {
        val scan = try {
            HistoryScan.read(input, branch, null, null, onePerPerson = false)
        } catch (e: InvalidValueException) {
            throw invalidValue(e)
        } catch (e: GitException) {
            echo("Error: ${e.message}", err = true)
            throw ProgramResult(1)
        }
        val lines = MailmapSuggester.suggest(scan.commits)
        if (lines.isEmpty()) {
            echo("No author appears under more than one name or address.")
            return
        }
        echo("# Suggested .mailmap lines: the first form is the more frequent one.")
        lines.forEach { echo(it) }
    }
}
