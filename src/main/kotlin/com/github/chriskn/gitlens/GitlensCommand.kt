package com.github.chriskn.gitlens

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.options.convert
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.multiple
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.versionOption
import com.github.ajalt.clikt.parameters.types.choice
import com.github.ajalt.clikt.parameters.types.path
import com.github.chriskn.gitlens.cli.AnalysisRunner
import com.github.chriskn.gitlens.cli.CheckCommand
import com.github.chriskn.gitlens.cli.DiffCommand
import com.github.chriskn.gitlens.cli.OffboardCommand
import com.github.chriskn.gitlens.cli.OutputFormat
import com.github.chriskn.gitlens.cli.RunOptions
import com.github.chriskn.gitlens.cli.ScanCommand
import com.github.chriskn.gitlens.cli.SuggestMailmapCommand
import com.github.chriskn.gitlens.cli.ToolVersion
import com.github.chriskn.gitlens.cli.invalidValue
import com.github.chriskn.gitlens.config.ANONYMIZE_MODES
import com.github.chriskn.gitlens.config.CliOverrides
import com.github.chriskn.gitlens.config.ConfigException
import com.github.chriskn.gitlens.config.DurationParser
import com.github.chriskn.gitlens.config.InvalidValueException
import com.github.chriskn.gitlens.config.KNOWN_INSIGHTS
import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.config.withOverrides
import com.github.chriskn.gitlens.model.AnalysisResult
import java.io.IOException
import java.time.Clock

/**
 * Root command. Without a subcommand it runs the analysis and writes the contract files:
 * `gitlens -i <repo> -o <out> [options]`. Exit codes: 0 success, 1 technical or configuration error,
 * 2 invalid command line arguments.
 */
class GitlensCommand(private val clock: Clock = Clock.systemUTC()) : CliktCommand(name = "gitlens") {
    override fun help(context: Context): String =
        "Analyse the Git history of a locally checked-out branch.\n\n" +
            "Without a subcommand it writes json/gitlens_summary.json and the class, package and change coupling " +
            "tables (CSV and JSON) to the output directory."

    override val invokeWithoutSubcommand = true

    private val input by option(
        "-i",
        "--input",
        help = "Path to the Git repository."
    ).path(mustExist = true, canBeFile = false)
    private val output by option(
        "-o",
        "--output",
        help = "Output directory (created if missing)."
    ).path(canBeFile = false)
    private val config by option(
        "-c",
        "--config",
        help = "Configuration file. Default: <input>/gitlens.yml if present."
    ).path(mustExist = true, canBeDir = false)

    private val since by option(
        "-s",
        "--since",
        help = "Start of the read period: a duration before the tip of the branch (90d, 20w, 6m, 2y) or a date " +
            "(2025-01-01). Default: full history."
    )
        .convert { spec(it) }
    private val until by option(
        "--until",
        help = "End of the read period: a duration before the tip of the branch or a date. Default: the tip."
    )
        .convert { spec(it) }
    private val branch by option("-b", "--branch", help = "Branch, tag or commit to analyse. Default: HEAD.")

    private val formats by option(
        "-f",
        "--formats",
        help = "Comma-separated output formats: csv, json, xlsx, html. Default: csv,json."
    )
        .convert { text ->
            text.split(',').map {
                it.trim()
            }.filter { it.isNotEmpty() }.map { name -> guard { OutputFormat.parse(name) } }.toSet()
                .ifEmpty { fail("names no format; use csv, json, xlsx or html") }
        }
        .default(setOf(OutputFormat.CSV, OutputFormat.JSON), defaultForHelp = "csv,json")

    private val insights by option(
        "--insights",
        help = "Comma-separated insights that replace the standard set, or 'none'."
    )
        .convert { text ->
            if (text.trim() == "none") {
                emptyList()
            } else {
                text.split(
                    ','
                ).map { it.trim() }.filter { it.isNotEmpty() }.also { names ->
                    names.firstOrNull {
                        it !in KNOWN_INSIGHTS
                    }?.let { fail("Unknown insight '$it'. Known: ${KNOWN_INSIGHTS.joinToString(", ")}, or 'none'.") }
                }
            }
        }
    private val blame by option(
        "--blame",
        help = "Add the insights that need blame (ownership_doa, history_risk_score)."
    ).flag()
    private val anonymize by option("--anonymize", help = "Anonymization mode.").choice(ANONYMIZE_MODES)
    private val anonSalt by option("--anon-salt", help = "File with the salt for pseudonyms.")
    private val writeMapping by option(
        "--write-mapping",
        help = "Write gitlens_anon_mapping.csv into the output directory (pseudonym to name)."
    ).flag()
    private val noCache by option("--no-cache", help = "Do not use the snapshot cache.").flag()
    private val bugfixPatterns by option(
        "--bugfix-pattern",
        help = "Regular expression for bugfix commits; replaces filters.bugfixPatterns. Repeatable."
    )
        .convert { pattern(it) }.multiple()
    private val issueKeyPatterns by option(
        "--issue-key-pattern",
        help = "Regular expression for issue keys; replaces insights.issueKeyPatterns. Repeatable."
    )
        .convert { pattern(it) }.multiple()

    init {
        versionOption(version = ToolVersion.current(), names = setOf("--version", "-V"))
        subcommands(ScanCommand(), DiffCommand(), CheckCommand(), SuggestMailmapCommand(), OffboardCommand())
    }

    override fun run() {
        if (currentContext.invokedSubcommand != null) return
        val inputPath = input ?: throw UsageError("Missing option '-i' / '--input': the Git repository to analyse.")
        val outputPath = output ?: throw UsageError(
            "Missing option '-o' / '--output': the directory for the result " +
                "files."
        )
        try {
            val file = SettingsLoader.resolveUserFile(config, inputPath)
            val base = SettingsLoader.load(file) { echo("Warning: $it", err = true) }
            val settings = base.withOverrides(
                CliOverrides(
                    branch = branch, since = since, until = until, insights = insights, blame = blame,
                    anonymize = anonymize,
                    anonSalt = anonSalt,
                    bugfixPatterns = bugfixPatterns,
                    issueKeyPatterns = issueKeyPatterns,
                )
            )
            val errors = SettingsLoader.validate(settings) + AnalysisRunner.pathPatternErrors(settings)
            if (errors.isNotEmpty()) throw ConfigException(errors)
            val options = RunOptions(inputPath, outputPath, formats, noCache = noCache, writeMapping = writeMapping)
            when (val result = AnalysisRunner.run(settings, options, clock)) {
                is AnalysisResult.Failure -> {
                    echo("Error: ${result.message}", err = true)
                    throw ProgramResult(result.exitCode)
                }
                is AnalysisResult.Success -> {
                    (result.warnings + AnalysisRunner.formatWarnings(result, options))
                        .forEach { echo("Warning: $it", err = true) }
                    write(result, options, settings)
                }
            }
        } catch (e: ConfigException) {
            echo("Error: ${e.message}", err = true)
            throw ProgramResult(1)
        }
    }

    private fun write(result: AnalysisResult.Success, options: RunOptions, settings: Settings) {
        val files = try {
            AnalysisRunner.write(result, options, settings)
        } catch (e: IOException) {
            // for example a workbook that is open in Excel, or a file where a folder belongs
            echo("Error: Cannot write the report: ${e.message}", err = true)
            throw ProgramResult(1)
        }
        echo("Wrote ${files.size} files to ${options.output}")
    }

    private fun spec(text: String): String = guard {
        DurationParser.parseSpec(text)
        text
    }

    private fun pattern(text: String): String = guard {
        try {
            Regex(text)
        } catch (e: java.util.regex.PatternSyntaxException) {
            throw InvalidValueException(
                "Invalid regular expression '${text.take(SHOWN_PATTERN_LENGTH)}': ${e.description}",
                e
            )
        }
        text
    }

    private inline fun <T> guard(block: () -> T): T = try {
        block()
    } catch (e: InvalidValueException) {
        throw invalidValue(e)
    }
}

private const val SHOWN_PATTERN_LENGTH = 60
