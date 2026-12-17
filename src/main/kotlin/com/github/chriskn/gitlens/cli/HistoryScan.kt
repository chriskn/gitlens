package com.github.chriskn.gitlens.cli

import com.github.chriskn.gitlens.config.DurationParser
import com.github.chriskn.gitlens.config.InvalidValueException
import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.ReadWindow
import com.github.chriskn.gitlens.reader.GitCli
import com.github.chriskn.gitlens.reader.GitLogReader
import com.github.chriskn.gitlens.reader.HistoryBuilder
import com.github.chriskn.gitlens.reader.MAX_READ_PROCESSES
import java.nio.file.Path
import java.time.ZoneOffset

/**
 * What `scan` and `suggest-mailmap` share: the history of a repository read with the defaults, without analyzers and
 * without pseudonyms.
 */
object HistoryScan {

    class Result(
        val sha: String,
        val commits: List<HistoryCommit>,
        val totalCommits: Int,
        val mergeCommits: Int,
        val shallow: Boolean
    )

    /**
     * [since] and [until] are durations or dates like the options of the analysis (PLAN-PRD 2.6); null reads
     * everything.
     */
    fun read(repo: Path, ref: String, since: String?, until: String?): Result {
        GitCli.requireVersion()
        val settings = SettingsLoader.defaults()
        val sha = GitCli.resolveCommit(repo, ref)
        val tip = GitCli.committerDate(repo, sha).atOffset(ZoneOffset.UTC).toLocalDate()
        val start = since?.let { DurationParser.parseSpec(it).resolve(tip) }
        val untilDate = until?.let { DurationParser.parseSpec(it).resolve(tip) }
        val end = if (untilDate != null && untilDate.isBefore(tip)) untilDate else tip
        if (start != null && start.isAfter(end)) {
            throw InvalidValueException(
                "The read period is empty: since ($start) is after the end of the period ($end)."
            )
        }
        val window = ReadWindow(
            since = start?.atStartOfDay(ZoneOffset.UTC)?.toInstant(),
            until = if (until != null) {
                end.plusDays(
                    1
                ).atStartOfDay(ZoneOffset.UTC).toInstant().minusSeconds(1)
            } else {
                null
            },
        )
        val processes = settings.analysis.readProcesses ?: minOf(Runtime.getRuntime().availableProcessors(), MAX_READ_PROCESSES)
        val raw = GitLogReader(repo).read(sha, window, true, processes)
        return Result(
            sha,
            HistoryBuilder(repo, settings).build(raw.commits),
            raw.totalCommits,
            raw.mergeCommits,
            raw.shallow
        )
    }
}
