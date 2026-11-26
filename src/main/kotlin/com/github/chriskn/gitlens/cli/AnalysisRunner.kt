package com.github.chriskn.gitlens.cli

import com.github.chriskn.gitlens.config.DurationParser
import com.github.chriskn.gitlens.config.InvalidValueException
import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.config.hash
import com.github.chriskn.gitlens.config.toJson
import com.github.chriskn.gitlens.export.table.CsvWriter
import com.github.chriskn.gitlens.export.table.JsonTableWriter
import com.github.chriskn.gitlens.export.table.SCHEMA_VERSION
import com.github.chriskn.gitlens.export.table.SummaryWriter
import com.github.chriskn.gitlens.export.table.Tables
import com.github.chriskn.gitlens.model.AnalysisResult
import com.github.chriskn.gitlens.model.FilteredByReason
import com.github.chriskn.gitlens.model.Summary
import com.github.chriskn.gitlens.reader.GitCli
import com.github.chriskn.gitlens.reader.GitException
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset

enum class OutputFormat(val option: String) {
    CSV("csv"), JSON("json"), EXCEL("excel"), HTML("html");

    companion object {
        fun parse(text: String): OutputFormat = entries.firstOrNull { it.option == text }
            ?: throw InvalidValueException("Unknown format '$text'. Use csv, json, excel or html.")
    }
}

class RunOptions(val input: Path, val output: Path, val formats: Set<OutputFormat>)

/**
 * `Read → … → Writers` (PLAN-PRD §2.4). Phase 9 delivers the skeleton: it resolves the commit and the read period and
 * writes the summary and the correctly named, still empty tables. The reader, filters and analyzers arrive in Phases 10 to 12.
 */
object AnalysisRunner {

    fun run(settings: Settings, options: RunOptions, clock: Clock): AnalysisResult {
        val unsupported = options.formats.filter { it == OutputFormat.EXCEL || it == OutputFormat.HTML }
        if (unsupported.isNotEmpty()) {
            return AnalysisResult.Failure("The format ${unsupported.joinToString(", ") { it.option }} is not available yet (planned for Phase 14).", 1)
        }
        val sha: String
        val tip: LocalDate
        try {
            sha = GitCli.resolveCommit(options.input, settings.analysis.branch)
            tip = GitCli.committerDate(options.input, sha).atOffset(ZoneOffset.UTC).toLocalDate()
        } catch (e: GitException) {
            return AnalysisResult.Failure(e.message ?: "git failed.", 1)
        }
        val start = settings.analysis.since?.let { DurationParser.parseSpec(it).resolve(tip) }
        val untilDate = settings.analysis.until?.let { DurationParser.parseSpec(it).resolve(tip) }
        val end = if (untilDate != null && untilDate.isBefore(tip)) untilDate else tip
        if (start != null && start.isAfter(end)) {
            return AnalysisResult.Failure("The read period is empty: since ($start) is after the end of the period ($end).", 1)
        }
        val summary = Summary(
            schemaVersion = SCHEMA_VERSION,
            toolVersion = ToolVersion.current(),
            gitCommitSha = sha,
            branch = settings.analysis.branch,
            analysisTimestamp = SummaryWriter.timestamp(clock),
            windowStartDate = start?.toString(),
            windowEndDate = end.toString(),
            totalCommitsScanned = 0,
            commitsFilteredOut = 0,
            commitsFilteredOutByReason = FilteredByReason(merges = 0, ignoredMessages = 0),
            couplingCommitsExcluded = 0,
            bugfixPatternCount = settings.filters.bugfixPatterns.size,
            bugfixCommitsMatched = 0,
            commitsWithIssueKeyRatio = null,
            insightsRun = emptyList(),
            anonymizationMode = settings.anonymize.mode,
            saltId = null,
            configHash = settings.hash(),
            config = settings.toJson(),
        )
        return AnalysisResult.Success(summary, emptyList(), emptyList(), emptyList(), emptyList())
    }

    fun write(result: AnalysisResult.Success, options: RunOptions): List<Path> {
        Files.createDirectories(options.output)
        val written = mutableListOf(SummaryWriter.write(options.output, result.summary))
        if (OutputFormat.CSV in options.formats) {
            written.add(CsvWriter.write(options.output, Tables.classes, result.classes))
            written.add(CsvWriter.write(options.output, Tables.packages, result.packages))
            written.add(CsvWriter.write(options.output, Tables.changeCouplingClasses, result.changeCouplingClasses))
            written.add(CsvWriter.write(options.output, Tables.changeCouplingPackages, result.changeCouplingPackages))
        }
        if (OutputFormat.JSON in options.formats) {
            written.add(JsonTableWriter.write(options.output, Tables.classes, result.classes))
            written.add(JsonTableWriter.write(options.output, Tables.packages, result.packages))
            written.add(JsonTableWriter.write(options.output, Tables.changeCouplingClasses, result.changeCouplingClasses))
            written.add(JsonTableWriter.write(options.output, Tables.changeCouplingPackages, result.changeCouplingPackages))
        }
        return written
    }
}
