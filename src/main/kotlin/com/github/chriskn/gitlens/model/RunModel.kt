package com.github.chriskn.gitlens.model

import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

/** The part of the history to read: committer dates from [since] to [until], both inclusive and both optional. */
data class ReadWindow(val since: Instant?, val until: Instant?)

/**
 * How the commits of the read period came onto the main branch, which is the chain of first parents from the analysed
 * commit. A squash commit closes its subject with the number of its pull request; every other commit that is no merge
 * is [direct], also one of a rebase merge, which leaves no trace.
 */
data class MainBranch(val commits: Int, val merges: Int, val squashes: Int) {
    val direct: Int get() = commits - merges - squashes
}

/**
 * What the cache keeps: the history after `Read → Message features → Mailmap → Anonymize`, before the filters.
 */
data class CachedHistory(
    val commits: List<HistoryCommit>,
    val totalCommits: Int,
    val mergeCommits: Int,
    val shallow: Boolean,
    val offsetsOutOfRange: Int = 0,
    val renameDetectionSkipped: Boolean = false,
    val mainBranch: MainBranch = MainBranch(0, 0, 0),
)

/**
 * What the filter did, so the summary can say it: [commits] are the ones that count, [chain] are all commits, which the
 * rename chain of a file is built from.
 */
data class FilterResult(val commits: List<HistoryCommit>, val ignoredMessages: Int, val chain: List<HistoryCommit>)

/** The analysed commit and the read period of one run: [start] and [end] are the dates the summary names. */
data class AnalysisWindow(val sha: String, val start: LocalDate?, val end: LocalDate, val readWindow: ReadWindow)

/** The history of a run: as read or cached, the pseudonym mapping (only filled in a fresh read) and the salt id. */
data class LoadedHistory(val history: CachedHistory, val mapping: List<MappingRow>, val saltId: String?)

/** The source files of the analysed commit [analysed] and the paths of its other files; [files] are sorted by path. */
data class SourceSet(val analysed: String, val files: List<SourceFile>, val otherPaths: List<String>)

/**
 * What `GitBlame.blameCached` did: the lines per commit of every file, how many came from the cache, and the failures.
 */
class CachedBlameScan(
    val linesByCommit: Map<String, Map<String, Int>>,
    val fromCache: Int,
    val blamed: Int,
    val failed: List<String>,
    val ignoreListMissing: Boolean = false,
)

/** The blame of a run; [scan] is null when the period has no analysed commit. */
class BlameScanResult(val scan: CachedBlameScan?)

/** The blame lines per author of every blamed file; [lines] is null when nothing was blamed. */
class BlameByAuthor(val lines: Map<String, Map<Identity, Int>>?)

/** What the command line gave to one run, besides the settings. */
class RunParameters(
    val input: Path,
    val output: Path,
    val noCache: Boolean,
    val writeMapping: Boolean,
    val cacheDir: Path,
    val clock: Clock,
)

/** The warnings of one run, in the order the steps report them. */
class Warnings {
    private val messages = ArrayList<String>()
    val all: List<String> get() = messages

    operator fun plusAssign(message: String) {
        messages += message
    }
}
