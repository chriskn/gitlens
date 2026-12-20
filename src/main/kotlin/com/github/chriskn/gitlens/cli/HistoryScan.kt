package com.github.chriskn.gitlens.cli

import com.github.chriskn.gitlens.config.InvalidValueException
import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.utcDate
import com.github.chriskn.gitlens.reader.EmptyReadPeriodException
import com.github.chriskn.gitlens.reader.GitCli
import com.github.chriskn.gitlens.reader.GitLogReader
import com.github.chriskn.gitlens.reader.HistoryBuilder
import com.github.chriskn.gitlens.reader.ReadPeriod
import com.github.chriskn.gitlens.reader.readProcessCount
import java.nio.file.Path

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
        val tip = GitCli.committerDate(repo, sha).utcDate()
        val period = try {
            ReadPeriod.resolve(tip, since, until)
        } catch (e: EmptyReadPeriodException) {
            throw InvalidValueException(e.message.orEmpty(), e)
        }
        val processes = settings.readProcessCount()
        val raw = GitLogReader(repo).read(sha, period.window, true, processes)
        return Result(
            sha,
            HistoryBuilder(repo, settings).build(raw.commits),
            raw.totalCommits,
            raw.mergeCommits,
            raw.shallow
        )
    }
}
