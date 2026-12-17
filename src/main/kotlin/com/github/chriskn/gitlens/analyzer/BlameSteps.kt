package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.BlameByAuthor
import com.github.chriskn.gitlens.pipeline.BlameStage
import com.github.chriskn.gitlens.pipeline.FilterStage
import com.github.chriskn.gitlens.pipeline.HistoryStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.pipeline.WindowStage

/**
 * The cache key of a file is the last commit that touches it, counted over all commits, also the filtered ones. Without
 * a start of the read period a file with no key is blamed anyway; within a period it has no blame.
 */
class BlameKeysStep : Step<Map<String, String?>> {
    override val name = "BlameKeys"
    override val produces: ResultKey<Map<String, String?>> = BlameStage.BLAME_KEYS
    override val needs: Set<ResultKey<*>> = setOf(HistoryStage.LOADED, WindowStage.WINDOW, BlameStage.TEXT_FILES)

    override fun run(results: Results): Map<String, String?> {
        val textFiles = results[BlameStage.TEXT_FILES]
        val lastTouch = FactsBuilder.lastTouchingCommits(results[HistoryStage.LOADED].history.commits, textFiles)
        val since = results[WindowStage.WINDOW].readWindow.since
        val keys = LinkedHashMap<String, String?>()
        for (path in textFiles) {
            val key = lastTouch[path]
            if (key != null || since == null) keys[path] = key
        }
        return keys
    }
}

/** The blame lines per commit as lines per author; commits the filter dropped are left out. */
class BlameByAuthorStep : Step<BlameByAuthor> {
    override val name = "BlameByAuthor"
    override val produces: ResultKey<BlameByAuthor> = BlameStage.BLAME_BY_AUTHOR
    override val needs: Set<ResultKey<*>> = setOf(BlameStage.BLAME_SCAN, FilterStage.FILTERED)

    override fun run(results: Results): BlameByAuthor =
        BlameByAuthor(
            results[BlameStage.BLAME_SCAN].scan?.let {
                blameByAuthor(it.linesByCommit, results[FilterStage.FILTERED].commits)
            }
        )
}
