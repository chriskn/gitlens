package com.github.chriskn.gitlens.cli

import com.github.chriskn.gitlens.analyzer.BlameByAuthorStep
import com.github.chriskn.gitlens.analyzer.BlameKeysStep
import com.github.chriskn.gitlens.analyzer.CheckRules
import com.github.chriskn.gitlens.analyzer.ClassRowsStep
import com.github.chriskn.gitlens.analyzer.CouplingStep
import com.github.chriskn.gitlens.analyzer.FactsStep
import com.github.chriskn.gitlens.analyzer.InsightStage
import com.github.chriskn.gitlens.analyzer.InsightSteps
import com.github.chriskn.gitlens.analyzer.MetricsStage
import com.github.chriskn.gitlens.analyzer.PackageRowsStep
import com.github.chriskn.gitlens.analyzer.RootPackage
import com.github.chriskn.gitlens.analyzer.SummaryStage
import com.github.chriskn.gitlens.analyzer.SummaryStep
import com.github.chriskn.gitlens.analyzer.TypeCommitsStep
import com.github.chriskn.gitlens.anonymizer.GitlensHome
import com.github.chriskn.gitlens.config.InvalidValueException
import com.github.chriskn.gitlens.config.LinkSettings
import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.export.report.ReportWriter
import com.github.chriskn.gitlens.export.report.StaleReports
import com.github.chriskn.gitlens.export.table.CsvWriter
import com.github.chriskn.gitlens.export.table.ExcelWriter
import com.github.chriskn.gitlens.export.table.JsonTableWriter
import com.github.chriskn.gitlens.export.table.SCHEMA_VERSION
import com.github.chriskn.gitlens.export.table.SummaryWriter
import com.github.chriskn.gitlens.export.table.Tables
import com.github.chriskn.gitlens.filter.FilterCommitsStep
import com.github.chriskn.gitlens.filter.patternErrors
import com.github.chriskn.gitlens.index.IndexSourcesStep
import com.github.chriskn.gitlens.index.TextFilesStep
import com.github.chriskn.gitlens.model.AnalysisResult
import com.github.chriskn.gitlens.model.CheckThresholds
import com.github.chriskn.gitlens.model.MappingRow
import com.github.chriskn.gitlens.model.ReportContext
import com.github.chriskn.gitlens.model.RunParameters
import com.github.chriskn.gitlens.model.Warnings
import com.github.chriskn.gitlens.pipeline.HistoryStage
import com.github.chriskn.gitlens.pipeline.IssueTypeStage
import com.github.chriskn.gitlens.pipeline.Pipeline
import com.github.chriskn.gitlens.pipeline.PipelineInput
import com.github.chriskn.gitlens.pipeline.PipelineRun
import com.github.chriskn.gitlens.pipeline.PipelineRunner
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Stage
import com.github.chriskn.gitlens.reader.BlameStep
import com.github.chriskn.gitlens.reader.GitCli
import com.github.chriskn.gitlens.reader.GitException
import com.github.chriskn.gitlens.reader.LoadHistoryStep
import com.github.chriskn.gitlens.reader.LoadIssueTypesStep
import com.github.chriskn.gitlens.reader.ResolveWindowStep
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock

enum class OutputFormat(val option: String) {
    CSV("csv"), JSON("json"), XLSX("xlsx"), HTML("html");

    companion object {
        fun parse(text: String): OutputFormat = entries.firstOrNull { it.option == text }
            ?: throw InvalidValueException("Unknown format '$text'. Use csv, json, xlsx or html.")
    }
}

class RunOptions(
    val input: Path,
    val output: Path,
    val formats: Set<OutputFormat>,
    val noCache: Boolean = false,
    val writeMapping: Boolean = false,
    val cacheDir: Path = GitlensHome.dir().resolve("cache"),
)

/**
 * `Read → Message features → Mailmap → Anonymize → Filter → …`: the history is read (or taken from the cache),
 * pseudonymized and filtered, the metrics and insights are computed from it, and the summary carries the counters.
 */
object AnalysisRunner {

    /** The path patterns are compiled before the run, so a bad one is a message about the configuration. */
    fun pathPatternErrors(settings: Settings): List<String> =
        patternErrors("analysis.includePaths", settings.analysis.includePaths) +
            patternErrors("analysis.excludePaths", settings.analysis.excludePaths)

    fun run(settings: Settings, options: RunOptions, clock: Clock): AnalysisResult = try {
        execute(settings, options, clock)
    } catch (e: GitException) {
        AnalysisResult.Failure(e.message ?: "git failed.", 1)
    }

    private fun execute(settings: Settings, options: RunOptions, clock: Clock): AnalysisResult {
        val warnings = Warnings()
        val input = PipelineInput.Builder()
            .with(RunInput.SETTINGS, settings)
            .with(
                RunInput.PARAMETERS,
                RunParameters(
                    GitCli.top(options.input),
                    options.output,
                    options.noCache,
                    options.writeMapping,
                    options.cacheDir,
                    clock
                )
            )
            .with(RunInput.WARNINGS, warnings)
            .build()
        val enabled = settings.insights.enabled.toSet()
        val needsBlame = InsightSteps.needsBlame(enabled)
        val stages = listOfNotNull(
            Stage("Window", listOf(ResolveWindowStep())),
            Stage("IssueTypes", listOf(LoadIssueTypesStep())),
            Stage("History", listOf(LoadHistoryStep(ToolVersion.current(), SCHEMA_VERSION))),
            Stage("Filter", listOf(FilterCommitsStep(), TypeCommitsStep())),
            Stage("Index", listOf(IndexSourcesStep())),
            Stage("Metrics", listOf(FactsStep(), ClassRowsStep(), CouplingStep(), PackageRowsStep())),
            Stage(
                "Blame",
                listOf(TextFilesStep(), BlameKeysStep(), BlameStep(), BlameByAuthorStep())
            ).takeIf { needsBlame },
            Stage("Insights", InsightSteps.of(enabled)),
            Stage("Summary", listOf(SummaryStep(ToolVersion.current(), SCHEMA_VERSION, SummaryWriter::timestamp))),
        )
        val completed = when (val run = PipelineRunner().run(Pipeline(stages, input))) {
            is PipelineRun.Failed -> return AnalysisResult.Failure(run.message, 1)
            is PipelineRun.Completed -> run.results
        }
        return AnalysisResult.Success(
            summary = completed[SummaryStage.SUMMARY],
            classes = completed[MetricsStage.CLASS_ROWS],
            packages = completed[MetricsStage.PACKAGE_ROWS],
            changeCouplingClasses = completed[MetricsStage.COUPLING].classes,
            changeCouplingPackages = completed[MetricsStage.COUPLING].packages,
            insights = completed[InsightStage.INSIGHTS],
            commits = completed[IssueTypeStage.COMMITS].commits,
            mapping = completed[HistoryStage.LOADED].mapping,
            warnings = warnings.all,
        )
    }

    /** What the user should know about the files of this run before they are written. */
    fun formatWarnings(result: AnalysisResult.Success, options: RunOptions): List<String> =
        if (OutputFormat.XLSX !in options.formats) {
            emptyList()
        } else {
            ExcelWriter.cutTables(Tables.of(result)).map {
                "The table $it has more rows than a sheet can hold: the workbook has the first ones, CSV and " +
                    "JSON have all."
            }
        }

    fun write(result: AnalysisResult.Success, options: RunOptions, settings: Settings): List<Path> {
        val jsonDir = Files.createDirectories(options.output.resolve(OutputFormat.JSON.option))
        val written = mutableListOf(SummaryWriter.write(jsonDir, result.summary))
        val tables = Tables.of(result)
        if (OutputFormat.CSV in options.formats) {
            val csvDir = Files.createDirectories(options.output.resolve(OutputFormat.CSV.option))
            for (data in tables) written.add(
                CsvWriter.write(csvDir, data)
            )
        }
        if (OutputFormat.JSON in options.formats) {
            for (data in tables) written.add(
                JsonTableWriter.write(jsonDir, data)
            )
        }
        if (OutputFormat.XLSX in options.formats) {
            written.add(
                ExcelWriter.write(options.output, result.summary, tables)
            )
        }
        if (OutputFormat.HTML in options.formats) {
            written.addAll(ReportWriter.write(options.output, result, tables, reportContext(result, options, settings)))
        }
        if (options.writeMapping && result.mapping.isNotEmpty()) {
            written.add(
                writeMapping(options.output, result.mapping)
            )
        }
        StaleReports.remove(options.output, written)
        return written
    }

    private fun reportContext(result: AnalysisResult.Success, options: RunOptions, settings: Settings) = ReportContext(
        repository = GitCli.top(options.input).toAbsolutePath().normalize().fileName?.toString().orEmpty(),
        rootPackage = RootPackage.of(result.classes.map { it.packageName }),
        checks = CheckRules(CheckThresholds()).check(CheckRules.inputOf(result.insights)),
        itemLinks = itemLinks(result, settings.links),
    )

    /** The first pattern of `links.issueKeys` that finds something in a key gives its address. */
    private fun itemLinks(result: AnalysisResult.Success, links: LinkSettings): Map<String, Int> {
        val patterns = links.issueKeys.map { Regex(it.pattern) }
        val keys = result.insights.work.features.orEmpty().map { it.issueKey }
        return keys.associateWith { key -> patterns.indexOfFirst { it.containsMatchIn(key) } }.filterValues { it >= 0 }
    }

    private fun writeMapping(dir: Path, rows: List<MappingRow>): Path {
        val file = dir.resolve("gitlens_anon_mapping.csv")
        val q = CsvWriter::quote
        val text = "pseudonym,name,email\n" +
            rows.joinToString("") { "${q(it.pseudonym)},${q(it.name)},${q(it.email)}\n" }
        Files.writeString(file, text, StandardCharsets.UTF_8)
        return file
    }
}
