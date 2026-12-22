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
     * [since] and [until] are durations or dates like the options of the analysis; null reads
     * everything. Without [onePerPerson] the names are those of the commits.
     */
    fun read(repo: Path, ref: String, since: String?, until: String?, onePerPerson: Boolean = true): Result {
        GitCli.requireVersion()
        val settings = SettingsLoader.defaults()
        val tipSha = GitCli.resolveCommit(repo, ref)
        val tip = GitCli.committerDate(repo, tipSha).utcDate()
        val period = try {
            ReadPeriod.resolve(tip, since, until)
        } catch (e: EmptyReadPeriodException) {
            throw InvalidValueException(e.message.orEmpty(), e)
        }
        val end = period.window.until
        // Without a commit up to the end nothing is in the period, and the scan reports no commits.
        val sha = end?.let { GitCli.lastCommitUntil(repo, tipSha, it) } ?: tipSha
        val processes = settings.readProcessCount()
        val raw = GitLogReader(repo).read(sha, period.window, true, processes)
        return Result(
            sha,
            HistoryBuilder(repo, settings).build(raw.commits, onePerPerson = onePerPerson),
            raw.totalCommits,
            raw.mergeCommits,
            raw.shallow
        )
    }
}
