package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.model.AnalysisWindow
import com.github.chriskn.gitlens.model.utcDate
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.pipeline.StepFailure
import com.github.chriskn.gitlens.pipeline.WindowStage

/**
 * Resolves the analysed commit, the one whose files the report describes, and the read period from the settings. Only
 * commits reachable from it are read. A duration is counted back from the tip of the branch. Fails when the period is
 * empty or holds no commit of the branch.
 */
class ResolveWindowStep : Step<AnalysisWindow> {
    override val name = "ResolveWindow"
    override val produces: ResultKey<AnalysisWindow> = WindowStage.WINDOW
    override val needs: Set<ResultKey<*>> = setOf(RunInput.SETTINGS, RunInput.PARAMETERS)

    override fun run(results: Results): AnalysisWindow {
        val analysis = results[RunInput.SETTINGS].analysis
        val input = results[RunInput.PARAMETERS].input
        GitCli.requireSha1(input)
        val tipSha = GitCli.resolveCommit(input, analysis.branch)
        val tip = GitCli.committerDate(input, tipSha).utcDate()
        val period = try {
            ReadPeriod.resolve(tip, analysis.since, analysis.until)
        } catch (e: EmptyReadPeriodException) {
            throw StepFailure(e.message.orEmpty(), e)
        }
        val until = period.window.until
        val sha = if (until == null) {
            tipSha
        } else {
            GitCli.lastCommitUntil(input, tipSha, until)
                ?: throw StepFailure("No commit up to ${period.end}: the branch starts later.", null)
        }
        return AnalysisWindow(sha, period.start, period.end, period.window)
    }
}
