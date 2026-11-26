package com.github.chriskn.gitlens.filter

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.HistoryCommit

/** What the filter did, so the summary can say it (PLAN-PRD §2.3, point 6). */
data class FilterResult(val commits: List<HistoryCommit>, val ignoredMessages: Int)

/**
 * `ignoreCommitMessages` and the path filter of `analysis.includePaths` and `analysis.excludePaths` (PLAN-PRD Phase 10).
 * A commit whose message matches an ignore pattern is dropped: it counts neither as a commit nor as a bug fix. A commit
 * keeps existing when the path filter removes all its files; it then simply has no files.
 *
 * `maxFilesPerCommit` is not a filter here: it only applies to Change Coupling (D24).
 */
class CommitFilter(settings: Settings) {

    private val paths = PathFilter(settings.analysis.includePaths, settings.analysis.excludePaths)

    fun apply(commits: List<HistoryCommit>): FilterResult {
        var ignored = 0
        val kept = ArrayList<HistoryCommit>(commits.size)
        for (c in commits) {
            if (c.features.ignored) { ignored++; continue }
            kept += c.copy(changes = c.changes.filter { paths.accepts(it.path) })
        }
        return FilterResult(kept, ignored)
    }
}
