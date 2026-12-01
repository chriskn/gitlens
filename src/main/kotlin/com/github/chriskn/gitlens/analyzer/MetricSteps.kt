package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.ClassRow
import com.github.chriskn.gitlens.model.PackageRow
import com.github.chriskn.gitlens.pipeline.FilterStage
import com.github.chriskn.gitlens.pipeline.IndexStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.pipeline.WindowStage

/** The touches of every file of the analysed commit along its renames, from the filtered commits. */
class FileHistoryStep : Step<Map<String, List<Touch>>> {
    override val name = "FileHistory"
    override val produces: ResultKey<Map<String, List<Touch>>> = MetricsStage.FILE_HISTORY
    override val needs: Set<ResultKey<*>> = setOf(FilterStage.FILTERED, IndexStage.SOURCES)

    override fun run(results: Results): Map<String, List<Touch>> {
        val sources = results[IndexStage.SOURCES]
        return FileHistory.build(results[FilterStage.FILTERED].commits, (sources.files.map { it.path } + sources.otherPaths).toSet())
    }
}

/** The class table (PRD 3.1). */
class ClassRowsStep : Step<List<ClassRow>> {
    override val name = "ClassRows"
    override val produces: ResultKey<List<ClassRow>> = MetricsStage.CLASS_ROWS
    override val needs: Set<ResultKey<*>> =
        setOf(RunInput.SETTINGS, FilterStage.FILTERED, WindowStage.WINDOW, IndexStage.SOURCES, MetricsStage.FILE_HISTORY)

    override fun run(results: Results): List<ClassRow> =
        ClassMetricsAnalyzer(results[RunInput.SETTINGS], results[FilterStage.FILTERED].commits, results[WindowStage.WINDOW].end)
            .analyze(results[IndexStage.SOURCES].files, results[MetricsStage.FILE_HISTORY])
}

/** The Change Coupling tables (PRD 3.4). */
class CouplingStep : Step<CouplingResult> {
    override val name = "Coupling"
    override val produces: ResultKey<CouplingResult> = MetricsStage.COUPLING
    override val needs: Set<ResultKey<*>> = setOf(RunInput.SETTINGS, FilterStage.FILTERED, IndexStage.SOURCES, MetricsStage.FILE_HISTORY)

    override fun run(results: Results): CouplingResult {
        val sources = results[IndexStage.SOURCES]
        return CouplingAnalyzer(results[RunInput.SETTINGS])
            .analyze(results[FilterStage.FILTERED].commits, sources.files, sources.otherPaths, results[MetricsStage.FILE_HISTORY])
    }
}

/** The package table (PRD 3.2) with the number of coupled packages from the coupling result. */
class PackageRowsStep : Step<List<PackageRow>> {
    override val name = "PackageRows"
    override val produces: ResultKey<List<PackageRow>> = MetricsStage.PACKAGE_ROWS
    override val needs: Set<ResultKey<*>> = setOf(IndexStage.SOURCES, MetricsStage.FILE_HISTORY, MetricsStage.COUPLING)

    override fun run(results: Results): List<PackageRow> {
        val coupling = results[MetricsStage.COUPLING]
        return PackageMetricsAnalyzer().analyze(results[IndexStage.SOURCES].files, results[MetricsStage.FILE_HISTORY])
            .map { it.copy(coChangedPackagesCount = coupling.coChangedPackages[it.packageName] ?: 0) }
    }
}
