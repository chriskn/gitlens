package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.BlameByAuthor
import com.github.chriskn.gitlens.pipeline.BlameStage
import com.github.chriskn.gitlens.pipeline.FilterStage
import com.github.chriskn.gitlens.pipeline.HistoryStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.pipeline.WindowStage
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.HexFormat

/**
 * The cache key of a file is a hash of its blob id and of all commits that touch it, also the filtered ones. The newest
 * commit alone is not enough, because a merge can bring in an older change; the blob id also covers a change made in a
 * merge commit itself. Without a start of the read period a file with no key is blamed anyway; within a period it has
 * no blame.
 */
class BlameKeysStep : Step<Map<String, String?>> {
    override val name = "BlameKeys"
    override val produces: ResultKey<Map<String, String?>> = BlameStage.BLAME_KEYS
    override val needs: Set<ResultKey<*>> = setOf(HistoryStage.LOADED, WindowStage.WINDOW, BlameStage.TEXT_FILES)

    override fun run(results: Results): Map<String, String?> {
        val blobs = results[BlameStage.TEXT_FILES]
        val touching = FactsBuilder.touchingCommits(results[HistoryStage.LOADED].history.commits, blobs.keys)
        val since = results[WindowStage.WINDOW].readWindow.since
        val keys = LinkedHashMap<String, String?>()
        for ((path, blob) in blobs) {
            val commits = touching.getValue(path)
            if (commits.isNotEmpty()) {
                keys[path] = key(blob, commits)
            } else if (since == null) {
                keys[path] = null
            }
        }
        return keys
    }

    private fun key(blob: String, commits: List<String>): String {
        val text = "$blob\n${commits.sorted().joinToString("\n")}"
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(StandardCharsets.UTF_8))
        return HexFormat.of().formatHex(digest)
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
