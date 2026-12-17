package com.github.chriskn.gitlens.index

import com.github.chriskn.gitlens.filter.PathFilter
import com.github.chriskn.gitlens.model.SourceSet
import com.github.chriskn.gitlens.pipeline.IndexStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.pipeline.WindowStage
import com.github.chriskn.gitlens.reader.BlobReader
import com.github.chriskn.gitlens.reader.GitCli

/**
 * The files are those of the last commit of the period (the tip, unless `until` ends the period earlier). Unreadable
 * source files are left out with a warning.
 */
class IndexSourcesStep : Step<SourceSet> {
    override val name = "IndexSources"
    override val produces: ResultKey<SourceSet> = IndexStage.SOURCES
    override val needs: Set<ResultKey<*>> =
        setOf(RunInput.SETTINGS, RunInput.PARAMETERS, RunInput.WARNINGS, WindowStage.WINDOW)

    override fun run(results: Results): SourceSet {
        val settings = results[RunInput.SETTINGS]
        val input = results[RunInput.PARAMETERS].input
        val warnings = results[RunInput.WARNINGS]
        val window = results[WindowStage.WINDOW]
        val analysed = if (window.readWindow.until == null) {
            window.sha
        } else {
            GitCli.lastCommitUntil(
                input,
                window.sha,
                window.readWindow.until
            )
        }
        val paths = PathFilter(settings.analysis.includePaths, settings.analysis.excludePaths)
        val scan = if (analysed == null) {
            null
        } else {
            BlobReader.readFiles(input, analysed, {
                SourceIndex.isSource(it) && paths.accepts(it)
            }, { path, text -> SourceIndex.entry(path, text) })
        }
        val files = scan?.items.orEmpty().sortedBy { it.path }
        if (scan != null && scan.skipped.isNotEmpty()) {
            warnings += "${scan.skipped.size} source files could not be " +
                "read and are left out, for example ${scan.skipped.first()}."
        }
        val otherPaths = if (analysed == null) {
            emptyList()
        } else {
            BlobReader.listPaths(input, analysed) {
                !SourceIndex.isSource(it) && paths.accepts(it)
            }
        }
        return SourceSet(analysed, files, otherPaths)
    }
}
