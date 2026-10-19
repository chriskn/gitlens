package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.multiple
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.path
import com.github.chriskn.gitlens.analyzer.BasicMetricsAnalyzer
import com.github.chriskn.gitlens.analyzer.ChangeCouplingAnalyzer
import com.github.chriskn.gitlens.analyzer.CodeHealthScorer
import com.github.chriskn.gitlens.analyzer.CommitMessageAnalyzer
import com.github.chriskn.gitlens.analyzer.FeatureFootprintAnalyzer
import com.github.chriskn.gitlens.analyzer.OwnershipAnalyzer
import com.github.chriskn.gitlens.analyzer.TruckFactorAnalyzer
import com.github.chriskn.gitlens.anonymizer.AuthorAnonymizer
import com.github.chriskn.gitlens.config.AnonymizeConfig
import com.github.chriskn.gitlens.config.AnonymizeMode
import com.github.chriskn.gitlens.config.ConfigLoader
import com.github.chriskn.gitlens.export.AnalysisBundle3b
import com.github.chriskn.gitlens.export.CsvExporter
import com.github.chriskn.gitlens.export.HtmlReportBuilder
import com.github.chriskn.gitlens.export.JsonExporter
import com.github.chriskn.gitlens.reader.GitHistoryReader
import java.nio.file.Path

class AnalyzeCommand : CliktCommand(
    name = "analyze",
    help = "Run the full analysis pipeline and produce HTML + JSON + CSV reports."
) {
    val input: Path by option("-i", "--input", help = "Path to the Git repository.")
        .path(mustExist = true, canBeFile = false)
        .default(Path.of("."))

    val output: Path by option("-o", "--output", help = "Output directory for reports.")
        .path()
        .default(Path.of("out"))

    val config: Path? by option("--config", help = "Path to gitlens.yml.")
        .path(mustExist = false)

    val since: String? by option("--since", help = "Include commits after this date (ISO-8601).")
    val until: String? by option("--until", help = "Include commits up to and including this date.")

    val excludePath: List<String> by option("--exclude-path", help = "Glob pattern to exclude files.")
        .multiple()

    val includePath: List<String> by option("--include-path", help = "Glob pattern to include files.")
        .multiple()

    val anonymize: String? by option("--anonymize", help = "Anonymization mode: off | pseudonymize | role-only.")

    val noCache: Boolean by option("--no-cache").flag()

    override fun run() {
        val cfg = ConfigLoader.load(config).copy(
            since = since,
            until = until,
            extraExcludePaths = excludePath,
            extraIncludePaths = includePath,
            noCache = noCache,
            anonymize = AnonymizeConfig(
                mode = when (anonymize?.lowercase()) {
                    "pseudonymize" -> AnonymizeMode.PSEUDONYMIZE
                    "role-only" -> AnonymizeMode.ROLE_ONLY
                    else -> AnonymizeMode.OFF
                }
            ),
        )

        echo("Reading Git history from $input …")
        var snapshot = try {
            GitHistoryReader().read(input, cfg)
        } catch (e: Exception) {
            echo("Error reading repository: ${e.message}", err = true)
            return
        }
        echo("  ${snapshot.commits.size} commits, ${snapshot.authors.size} authors read.")

        if (cfg.anonymize.mode != AnonymizeMode.OFF) {
            echo("Anonymizing (mode=${cfg.anonymize.mode}) …")
            snapshot = AuthorAnonymizer(cfg, input).anonymize(snapshot)
        }

        echo("Running BasicMetricsAnalyzer …")
        val basicMetrics = BasicMetricsAnalyzer().analyze(snapshot, cfg)

        echo("Running OwnershipAnalyzer …")
        val ownershipResult = OwnershipAnalyzer().analyze(snapshot, cfg)

        echo("Running CommitMessageAnalyzer …")
        val commitMessages = CommitMessageAnalyzer().analyze(snapshot, cfg)

        echo("Running TruckFactorAnalyzer …")
        val truckFactor = TruckFactorAnalyzer().analyze(snapshot, cfg)

        echo("Running ChangeCouplingAnalyzer …")
        val changeCoupling = ChangeCouplingAnalyzer().analyze(snapshot, cfg)

        echo("Running FeatureFootprintAnalyzer …")
        val featureFootprint = FeatureFootprintAnalyzer().analyze(snapshot, cfg)

        echo("Running CodeHealthScorer …")
        val codeHealth = CodeHealthScorer().score(snapshot, basicMetrics, ownershipResult, truckFactor, cfg)

        val bundle3b = AnalysisBundle3b(commitMessages, truckFactor, changeCoupling, featureFootprint, codeHealth)

        echo("Exporting to $output …")
        JsonExporter().export(snapshot, basicMetrics, ownershipResult, output, bundle3b)
        CsvExporter().export(snapshot, basicMetrics, ownershipResult, output, bundle3b)
        HtmlReportBuilder().build(snapshot, basicMetrics, ownershipResult, output, bundle3b)

        echo("")
        echo("Done. Reports written to $output:")
        echo("  report.html        — open in browser")
        echo("  app-data.json      — machine-readable")
        echo("  files.csv")
        echo("  authors.csv")
        echo("  change-coupling.csv (${changeCoupling.pairs.size} pairs)")
        echo("  features.csv        (${featureFootprint.features.size} features)")
        echo("  Code Health: REFACTOR=${codeHealth.refactorFiles.size}, SUPERVISE=${codeHealth.superviseFiles.size} (beta)")
    }
}
