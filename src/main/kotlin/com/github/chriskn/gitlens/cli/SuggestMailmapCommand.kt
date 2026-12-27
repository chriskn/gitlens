package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.path
import com.github.chriskn.gitlens.config.InvalidValueException
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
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
     * log` reports them, so identities the `.mailmap` already merges do not appear. Identities that share an address or
     * a name are one person, also over a third identity; every one of them gets a line to the most frequent form,
     * because git follows a line only once.
     */
    fun suggest(commits: List<HistoryCommit>): List<String> {
        // an address counts whatever its case, as in .mailmap
        val counts = commits.groupingBy { it.author.copy(email = it.author.email?.trim()?.lowercase()) }.eachCount()
        return people(counts.keys).flatMap { ids ->
            val proper = ids.sortedWith(
                compareBy({ -counts.getValue(it) }, { it.name }, { it.email.orEmpty() })
            ).first()
            ids.filter { it != proper }.map { "${form(proper)} ${form(it)}" }
        }.sorted()
    }

    private fun form(id: Identity) = "${id.name} <${id.email.orEmpty()}>"

    /** The identities by person: joined by a common address or a common name, whatever its case. */
    private fun people(ids: Collection<Identity>): List<Set<Identity>> {
        val groups = ArrayList<Pair<Set<String>, Set<Identity>>>()
        for (id in ids) {
            val marks = setOfNotNull(
                id.email?.ifBlank { null }?.let { "address $it" },
                id.name.trim().lowercase().ifEmpty { null }?.let { "name $it" }
            )
            val (same, _) = groups.partition { (known, _) -> known.any { it in marks } }
            groups.removeAll(same)
            groups += same.flatMap { it.first }.toSet() + marks to same.flatMap { it.second }.toSet() + id
        }
        return groups.map { it.second }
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
