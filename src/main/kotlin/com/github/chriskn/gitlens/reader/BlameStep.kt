package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.model.BlameScanResult
import com.github.chriskn.gitlens.pipeline.BlameStage
import com.github.chriskn.gitlens.pipeline.IndexStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.pipeline.WindowStage

/** Blames the files whose key is new or changed and takes the others from the blame cache. */
class BlameStep : Step<BlameScanResult> {
    override val name = "Blame"
    override val produces: ResultKey<BlameScanResult> = BlameStage.BLAME_SCAN
    override val needs: Set<ResultKey<*>> =
        setOf(
            RunInput.SETTINGS,
            RunInput.PARAMETERS,
            RunInput.WARNINGS,
            IndexStage.SOURCES,
            WindowStage.WINDOW,
            BlameStage.BLAME_KEYS
        )

    override fun run(results: Results): BlameScanResult {
        val options = results[RunInput.PARAMETERS]
        val warnings = results[RunInput.WARNINGS]
        val analysed = results[IndexStage.SOURCES].analysed ?: return BlameScanResult(null)
        val processes = results[RunInput.SETTINGS].analysis.readProcesses ?: minOf(
            Runtime.getRuntime().availableProcessors(),
            MAX_READ_PROCESSES
        )
        val blame = GitBlame.blameCached(
            options.input,
            analysed,
            results[BlameStage.BLAME_KEYS],
            results[WindowStage.WINDOW].readWindow.since,
            processes,
            if (options.noCache) null else BlameCache(options.cacheDir) { warnings += it },
        )
        if (blame.failed.isNotEmpty()) {
            warnings += "${blame.failed.size} files could not be blamed and have no blame " +
                "values, for example ${blame.failed.first()}."
        }
        return BlameScanResult(blame)
    }
}
