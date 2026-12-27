package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.multiple
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.path
import com.github.chriskn.gitlens.anonymizer.GitlensHome
import com.github.chriskn.gitlens.anonymizer.Pseudonymizer
import com.github.chriskn.gitlens.anonymizer.SaltStore
import com.github.chriskn.gitlens.config.ConfigException
import com.github.chriskn.gitlens.export.table.Column
import com.github.chriskn.gitlens.export.table.CsvWriter
import com.github.chriskn.gitlens.export.table.Report
import com.github.chriskn.gitlens.export.table.ReportException
import com.github.chriskn.gitlens.export.table.TableDef
import com.github.chriskn.gitlens.export.table.text
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.Metric
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/**
 * What if these authors left? Reads the report of a run with `--blame` and needs no repository. A
 * person is given as a name or pseudonym from the report, or as an e-mail address together with the salt file of the
 * run, from which the pseudonym is computed; there is no mapping file.
 */
class OffboardCommand : CliktCommand(name = "offboard") {
    override fun help(context: Context): String =
        "Simulate that authors leave: files left without an author and the new Truck Factor. " +
            "Needs a report from a run with --blame (json/gitlens_insight_ownership_doa.json)."
    private val input: Path by option(
        "-i",
        "--input",
        help = "The report directory (the -o of an earlier run)."
    ).path().default(Path.of("out"))
    private val remove: List<String> by option(
        "--remove",
        help = "Name or pseudonym of an author, or an e-mail address with --anon-salt. Repeat or separate with commas."
    ).multiple(required = true)
    private val anonSalt: Path? by option(
        "--anon-salt",
        help = "The salt file of the run, to turn an e-mail address into its pseudonym."
    ).path()
    private val output: Path? by option(
        "-o",
        "--output",
        help = "Directory for csv/gitlens_offboarding.csv with the affected files."
    ).path()

    override fun run() {
        try {
            val report = Report.load(input)
            // A value that is a name of the report stays whole, so a name may hold a comma or a semicolon.
            val tokens = remove.map { it.trim() }
                .flatMap { if (Offboarding.isAuthor(report, it)) listOf(it) else it.split(',') }
                .map { it.trim() }.filter { it.isNotEmpty() }
            if (tokens.isEmpty()) throw OffboardException("--remove needs at least one author.")
            val known = Offboarding.knownAuthors(report, tokens)
            if (known.isEmpty()) {
                throw OffboardException(
                    "The report has no authors per file; run gitlens with --blame first."
                )
            }
            val removed = tokens.map { resolve(report, it, known) }.toSet()
            val result = Offboarding.simulate(report, removed)

            echo("gitlens offboard")
            echo("  Removed: ${removed.sorted().joinToString(", ")}")
            echo("  Files with an author in the removed set: ${result.rows.size} of ${result.files}")
            val orphaned = result.rows.filter { it.orphaned }
            echo("  Files left without an author:            ${orphaned.size}")
            echo("  Truck Factor: ${result.truckFactorBefore} -> ${result.truckFactorAfter}")
            if (result.truckFactorOfReport != null && result.truckFactorOfReport != result.truckFactorBefore) {
                echo("  Note: people of this report share a name and count as one here.")
                echo("        The Truck Factor of the report is ${result.truckFactorOfReport}.")
            }
            if (orphaned.isNotEmpty()) {
                echo("")
                echo("Files left without an author (first 20)")
                orphaned.take(LISTED_ORPHANS).forEach { echo("  ${it.classFqn}  (${it.repoPath})") }
            }
            output?.let { dir ->
                val file = write(dir, result)
                echo("")
                echo("Wrote $file")
            }
        } catch (e: ReportException) {
            echo("Error: ${e.message}", err = true)
            throw ProgramResult(2)
        } catch (e: OffboardException) {
            echo("Error: ${e.message}", err = true)
            throw ProgramResult(1)
        } catch (e: ConfigException) {
            echo("Error: ${e.message}", err = true)
            throw ProgramResult(1)
        }
    }

    private fun write(dir: Path, result: OffboardResult): Path = try {
        CsvWriter.write(Files.createDirectories(dir.resolve("csv")), TABLE, result.rows)
    } catch (e: IOException) {
        throw OffboardException("Cannot write to $dir (${e.javaClass.simpleName}: ${e.message}).", e)
    }

    private fun resolve(report: Report, token: String, known: Set<String>): String {
        if (token in known) return token
        if (!token.contains('@') || isKnownWithoutFile(report, token)) throw OffboardException(unknown(report, token))
        val pseudonym = pseudonymOf(report, token)
        if (pseudonym !in known) {
            throw OffboardException(
                "The e-mail address '$token' gives the pseudonym $pseudonym, which has no file in this report."
            )
        }
        return pseudonym
    }

    private fun isKnownWithoutFile(report: Report, name: String): Boolean =
        report.table("insight_authors").orEmpty().any { it.text(Metric.AUTHOR) == name }

    private fun unknown(report: Report, name: String): String = if (isKnownWithoutFile(report, name)) {
        "'$name' is the author of no file in this report, so nothing would change."
    } else {
        "Unknown author '$name'. Use a name or pseudonym from the report, or an e-mail address together with " +
            "--anon-salt."
    }

    /** The pseudonym of an e-mail address, with the salt file of the run that wrote [report]. */
    private fun pseudonymOf(report: Report, email: String): String {
        val saltFile = anonSalt ?: throw OffboardException(
            "'$email' is an e-mail address; give the salt file of the " +
                "run with --anon-salt to find its pseudonym."
        )
        if (report.summaryValue(Metric.ANONYMIZATION_MODE) != "pseudonymize") {
            throw OffboardException("The report was not written with pseudonyms; use the name of the author.")
        }
        return Pseudonymizer("pseudonymize", saltOf(report, saltFile)).pseudonymFor(Identity("", email))
    }

    private fun saltOf(report: Report, saltFile: Path): ByteArray {
        // The store would create a missing file, which after a typing error is a new salt in a new place.
        if (!Files.isRegularFile(GitlensHome.expand(saltFile.toString()))) {
            throw OffboardException("The salt file $saltFile does not exist.")
        }
        val salt = SaltStore.load(saltFile.toString(), input, input)
        if (SaltStore.id(salt) != report.summaryValue(Metric.SALT_ID)) {
            throw OffboardException("The salt file does not belong to this report (the salt id differs).")
        }
        return salt
    }

    private companion object {
        val TABLE = TableDef<OffboardRow>(
            fileBase = "gitlens_offboarding",
            columns = listOf(
                Column(Metric.CLASS_FQN) { it.classFqn },
                Column(Metric.REPO_PATH) { it.repoPath },
                Column(Metric.AUTHORS_BEFORE) { it.ownersBefore.joinToString(";") },
                Column(Metric.AUTHORS_AFTER) { it.ownersAfter.joinToString(";") },
                Column(Metric.LEFT_WITHOUT_AUTHOR) { it.orphaned },
            ),
            order = compareBy<OffboardRow> { it.classFqn }.thenBy { it.repoPath },
        )
    }
}

/** A person for `offboard` cannot be found, or the report cannot be used for it. */
class OffboardException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

private const val LISTED_ORPHANS = 20
