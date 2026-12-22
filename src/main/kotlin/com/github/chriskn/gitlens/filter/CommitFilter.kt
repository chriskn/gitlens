package com.github.chriskn.gitlens.filter

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.FilterResult
import com.github.chriskn.gitlens.model.HistoryCommit

/**
 * `ignoreCommitMessages` and the path filter of `analysis.includePaths` and `analysis.excludePaths`. A commit whose
 * message matches an ignore pattern is dropped: it counts neither as a commit nor as a bug fix, but its renames are
 * kept for the history of the files. That history is also built before the path filter, so a file that was moved into
 * the included paths keeps its commits. A commit keeps
 * existing when the path filter removes all its files; it then simply has no files.
 *
 * `maxFilesPerCommit` is not a filter here: it only applies to Change Coupling.
 */
class CommitFilter(settings: Settings) {

    private val paths = PathFilter(settings.analysis.includePaths, settings.analysis.excludePaths)

    fun apply(commits: List<HistoryCommit>): FilterResult {
        var ignored = 0
        val kept = ArrayList<HistoryCommit>(commits.size)
        for (c in commits) {
            if (c.features.ignored) {
                ignored++
            } else {
                kept += c.copy(changes = c.changes.filter { paths.accepts(it.path) })
            }
        }
        return FilterResult(kept, ignored, commits)
    }
}
