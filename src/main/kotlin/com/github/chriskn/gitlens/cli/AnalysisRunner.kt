package com.github.chriskn.gitlens.cli

import com.github.chriskn.gitlens.anonymizer.GitlensHome
import com.github.chriskn.gitlens.config.InvalidValueException
import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.config.hash
import com.github.chriskn.gitlens.config.toJson
import com.github.chriskn.gitlens.export.table.ExcelWriter
import com.github.chriskn.gitlens.export.table.HtmlReportWriter
import com.github.chriskn.gitlens.export.table.TableDef
import com.github.chriskn.gitlens.export.table.CsvWriter
import com.github.chriskn.gitlens.export.table.JsonTableWriter
import com.github.chriskn.gitlens.export.table.SCHEMA_VERSION
import com.github.chriskn.gitlens.export.table.SummaryWriter
import com.github.chriskn.gitlens.export.table.Tables
import com.github.chriskn.gitlens.analyzer.ClassMetricsAnalyzer
import com.github.chriskn.gitlens.analyzer.FileHistory
import com.github.chriskn.gitlens.analyzer.BugfixStormsInsight
import com.github.chriskn.gitlens.analyzer.ChurnSizeInsight
import com.github.chriskn.gitlens.analyzer.CouplingAnalyzer
import com.github.chriskn.gitlens.analyzer.RepeatOffendersInsight
import com.github.chriskn.gitlens.analyzer.AuthorGraphsInsight
import com.github.chriskn.gitlens.config.KNOWN_INSIGHTS
import com.github.chriskn.gitlens.analyzer.AuthorsInsight
import com.github.chriskn.gitlens.analyzer.CommitMessagesInsight
import com.github.chriskn.gitlens.analyzer.CommitRiskInsight
import com.github.chriskn.gitlens.analyzer.FeaturesInsight
import com.github.chriskn.gitlens.analyzer.HistoryRiskInsight
import com.github.chriskn.gitlens.analyzer.WorkContext
import com.github.chriskn.gitlens.analyzer.withRiskAggregates
import com.github.chriskn.gitlens.model.WorkInsightResults
import com.github.chriskn.gitlens.analyzer.OwnershipElement
import com.github.chriskn.gitlens.analyzer.OwnershipInsight
import com.github.chriskn.gitlens.analyzer.blameByAuthor
import com.github.chriskn.gitlens.model.HistoryRiskRow
import com.github.chriskn.gitlens.model.InsightResults
import com.github.chriskn.gitlens.model.OwnershipRow
import com.github.chriskn.gitlens.model.TruckFactorRow
import com.github.chriskn.gitlens.reader.BlameCache
import com.github.chriskn.gitlens.reader.GitBlame
import com.github.chriskn.gitlens.reader.blameCached
import com.github.chriskn.gitlens.analyzer.PackageMetricsAnalyzer
import com.github.chriskn.gitlens.index.IndexSourcesStep
import com.github.chriskn.gitlens.filter.FilterCommitsStep
import com.github.chriskn.gitlens.model.RunParameters
import com.github.chriskn.gitlens.model.Warnings
import com.github.chriskn.gitlens.pipeline.FilterStage
import com.github.chriskn.gitlens.pipeline.HistoryStage
import com.github.chriskn.gitlens.pipeline.IndexStage
import com.github.chriskn.gitlens.pipeline.Pipeline
import com.github.chriskn.gitlens.pipeline.PipelineInput
import com.github.chriskn.gitlens.pipeline.PipelineRun
import com.github.chriskn.gitlens.pipeline.PipelineRunner
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Stage
import com.github.chriskn.gitlens.pipeline.WindowStage
import com.github.chriskn.gitlens.reader.LoadHistoryStep
import com.github.chriskn.gitlens.reader.ResolveWindowStep
import com.github.chriskn.gitlens.filter.PathFilter
import com.github.chriskn.gitlens.index.SourceIndex
import com.github.chriskn.gitlens.reader.BlobReader
import com.github.chriskn.gitlens.model.AnalysisResult
import com.github.chriskn.gitlens.model.FilteredByReason
import com.github.chriskn.gitlens.model.MappingRow
import com.github.chriskn.gitlens.model.Summary
import com.github.chriskn.gitlens.reader.GitCli
import com.github.chriskn.gitlens.reader.GitException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock

enum class OutputFormat(val option: String) {
    CSV("csv"), JSON("json"), EXCEL("excel"), HTML("html");

    companion object {
        fun parse(text: String): OutputFormat = entries.firstOrNull { it.option == text }
            ?: throw InvalidValueException("Unknown format '$text'. Use csv, json, excel or html.")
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
 * `Read → Message features → Mailmap → Anonymize → Filter → …` (PLAN-PRD §2.4). Phase 10 delivers the reading side:
 * the history is read (or taken from the cache), pseudonymized and filtered, and the summary carries the counters.
 * The tables stay empty until Phases 11 and 12 compute them.
 */
object AnalysisRunner {

    fun run(settings: Settings, options: RunOptions, clock: Clock): AnalysisResult {
        val warnings = Warnings()
        try {
            val input = PipelineInput.Builder()
                .with(RunInput.SETTINGS, settings)
                .with(RunInput.PARAMETERS, RunParameters(options.input, options.output, options.noCache, options.writeMapping, options.cacheDir, clock))
                .with(RunInput.WARNINGS, warnings)
                .build()
            val stages = listOf(
                Stage("Window", listOf(ResolveWindowStep())),
                Stage("History", listOf(LoadHistoryStep(ToolVersion.current(), SCHEMA_VERSION))),
                Stage("Filter", listOf(FilterCommitsStep())),
                Stage("Index", listOf(IndexSourcesStep())),
            )
            val completed = when (val run = PipelineRunner().run(Pipeline(stages, input))) {
                is PipelineRun.Failed -> return AnalysisResult.Failure(run.message, 1)
                is PipelineRun.Completed -> run.results
            }
            val window = completed[WindowStage.WINDOW]
            val sha = window.sha
            val start = window.start
            val end = window.end
            val readWindow = window.readWindow
            val loaded = completed[HistoryStage.LOADED]
            val history = loaded.history
            val mapping = loaded.mapping
            val saltId = loaded.saltId
            val mode = settings.anonymize.mode
            val filtered = completed[FilterStage.FILTERED]
            val sources = completed[IndexStage.SOURCES]
            val analysed = sources.analysed
            val files = sources.files
            val otherPaths = sources.otherPaths
            val paths = PathFilter(settings.analysis.includePaths, settings.analysis.excludePaths)
            val fileHistory = FileHistory.build(filtered.commits, (files.map { it.path } + otherPaths).toSet())
            val classRows = ClassMetricsAnalyzer(settings, filtered.commits, end).analyze(files, fileHistory)
            val coupling = CouplingAnalyzer(settings).analyze(filtered.commits, files, otherPaths, fileHistory)
            val enabled = settings.insights.enabled.toSet()
            var ownershipRows: List<OwnershipRow>? = null
            var truckRows: List<TruckFactorRow>? = null
            var historyRiskRows: List<HistoryRiskRow>? = null
            if ("ownership_doa" in enabled || "history_risk_score" in enabled) {
                val blameProcesses = settings.analysis.readProcesses ?: minOf(Runtime.getRuntime().availableProcessors(), 8)
                val textFiles = if (analysed == null) emptyList() else GitCli.textFiles(options.input, analysed).filter { paths.accepts(it) }
                // The key of a file is the last commit that touches it, counted over all commits, also the filtered ones.
                val allTouches = FileHistory.build(history.commits, textFiles.toSet())
                val keys = LinkedHashMap<String, String?>()
                for (path in textFiles) {
                    val key = allTouches[path]?.lastOrNull()?.commit?.sha
                    if (key != null || readWindow.since == null) keys[path] = key
                }
                val blame = if (analysed == null) null else GitBlame.blameCached(
                    options.input, analysed, keys, readWindow.since, blameProcesses, if (options.noCache) null else BlameCache(options.cacheDir) { warnings += it },
                )
                if (blame != null && blame.failed.isNotEmpty()) warnings += "${blame.failed.size} files could not be blamed and have no blame values, for example ${blame.failed.first()}."
                val byAuthor = blame?.let { blameByAuthor(it.linesByCommit, filtered.commits) }
                val sourcePaths = files.map { it.path }.toSet()
                val elements = files.map { OwnershipElement(it.classFqn, it.packageName, it.path) } +
                    textFiles.filter { it !in sourcePaths }.map { OwnershipElement(it, "", it) }
                val ownership = OwnershipInsight(settings, filtered.commits, end).analyze(elements, fileHistory, byAuthor)
                ownershipRows = ownership.rows.takeIf { "ownership_doa" in enabled }
                truckRows = ownership.truckFactors.takeIf { "ownership_doa" in enabled }
                if ("history_risk_score" in enabled) historyRiskRows = HistoryRiskInsight(settings).analyze(files, fileHistory, ownership.rows.associateBy { it.classFqn })
            }
            val ctx = WorkContext(settings, filtered.commits, files, fileHistory, end)
            val churnAll = ChurnSizeInsight(settings, end).analyze(files, fileHistory)
            val riskRows = if ("commit_risk" in enabled) CommitRiskInsight(ctx, churnAll).analyze() else null
            val graphs = AuthorGraphsInsight(ctx, fileHistory.keys)
            val featureRows = if ("features" in enabled) FeaturesInsight(ctx).analyze() else null
            val work = WorkInsightResults(
                commitMessages = if ("commit_messages" in enabled) CommitMessagesInsight(ctx).analyze() else null,
                commitRisk = riskRows,
                features = featureRows?.first, featureClasses = featureRows?.second,
                authors = if ("authors" in enabled) AuthorsInsight(ctx).analyze() else null,
                authorEdges = if ("author_graphs" in enabled) graphs.edges() else null,
                crossOwnerChanges = if ("author_graphs" in enabled) graphs.crossOwner() else null,
                lateNight = if ("author_graphs" in enabled) graphs.lateNight() else null,
            )
            val insights = InsightResults(
                work = work,
                ownershipDoa = ownershipRows, truckFactor = truckRows, historyRisk = historyRiskRows,
                churnSize = if ("churn_size" in enabled) (if (riskRows != null) withRiskAggregates(ctx, churnAll, riskRows) else churnAll) else null,
                repeatOffenders = if ("repeat_offenders" in enabled) RepeatOffendersInsight(settings).analyze(files, fileHistory) else null,
                bugfixStorms = if ("bugfix_storms" in enabled) BugfixStormsInsight(settings, end).analyze(files, fileHistory) else null,
            )
            val packageRows = PackageMetricsAnalyzer().analyze(files, fileHistory).map { it.copy(coChangedPackagesCount = coupling.coChangedPackages[it.packageName] ?: 0) }
            val merges = if (settings.filters.ignoreMergeCommits) history.mergeCommits else 0
            val withKey = filtered.commits.count { it.features.issueKeys.isNotEmpty() }
            val ran = setOfNotNull(
                "churn_size".takeIf { insights.churnSize != null }, "repeat_offenders".takeIf { insights.repeatOffenders != null },
                "bugfix_storms".takeIf { insights.bugfixStorms != null }, "ownership_doa".takeIf { insights.ownershipDoa != null },
                "history_risk_score".takeIf { insights.historyRisk != null }, "commit_risk".takeIf { work.commitRisk != null },
                "commit_messages".takeIf { work.commitMessages != null }, "features".takeIf { work.features != null },
                "authors".takeIf { work.authors != null }, "author_graphs".takeIf { work.authorEdges != null },
            )
            val summary = Summary(
                schemaVersion = SCHEMA_VERSION,
                toolVersion = ToolVersion.current(),
                gitCommitSha = sha,
                branch = settings.analysis.branch,
                analysisTimestamp = SummaryWriter.timestamp(clock),
                windowStartDate = start?.toString(),
                windowEndDate = end.toString(),
                totalCommitsScanned = history.totalCommits,
                commitsFilteredOut = merges + filtered.ignoredMessages,
                commitsFilteredOutByReason = FilteredByReason(merges = merges, ignoredMessages = filtered.ignoredMessages),
                couplingCommitsExcluded = coupling.excludedCommits,
                bugfixPatternCount = settings.filters.bugfixPatterns.size,
                bugfixCommitsMatched = filtered.commits.count { it.features.bugfix },
                commitsWithIssueKeyRatio = if (filtered.commits.isEmpty()) null else withKey.toDouble() / filtered.commits.size,
                insightsRun = KNOWN_INSIGHTS.filter { it in ran },
                anonymizationMode = mode,
                saltId = saltId,
                configHash = settings.hash(),
                config = settings.toJson(),
            )
            return AnalysisResult.Success(summary, classRows, packageRows, coupling.classes, coupling.packages, insights, filtered.commits, mapping, warnings.all)
        } catch (e: GitException) {
            return AnalysisResult.Failure(e.message ?: "git failed.", 1)
        }
    }

    fun write(result: AnalysisResult.Success, options: RunOptions): List<Path> {
        Files.createDirectories(options.output)
        val written = mutableListOf(SummaryWriter.write(options.output, result.summary))
        val tables = Tables.of(result)
        if (OutputFormat.CSV in options.formats) for ((table, rows) in tables) written.add(CsvWriter.writeAny(options.output, table, rows))
        if (OutputFormat.JSON in options.formats) for ((table, rows) in tables) written.add(JsonTableWriter.writeAny(options.output, table, rows))
        if (OutputFormat.EXCEL in options.formats) written.add(ExcelWriter.write(options.output, result.summary, tables))
        if (OutputFormat.HTML in options.formats) written.add(HtmlReportWriter.write(options.output, result.summary, tables))
        if (options.writeMapping && result.mapping.isNotEmpty()) written.add(writeMapping(options.output, result.mapping))
        return written
    }

    private fun writeMapping(dir: Path, rows: List<MappingRow>): Path {
        val file = dir.resolve("gitlens_anon_mapping.csv")
        fun q(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
        val text = "pseudonym,name,email\n" + rows.joinToString("") { "${q(it.pseudonym)},${q(it.name)},${q(it.email)}\n" }
        Files.writeString(file, text, StandardCharsets.UTF_8)
        return file
    }
}
