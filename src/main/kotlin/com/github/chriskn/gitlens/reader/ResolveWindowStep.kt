package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.model.AnalysisWindow
import com.github.chriskn.gitlens.model.utcDate
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.pipeline.StepFailure
import com.github.chriskn.gitlens.pipeline.WindowStage

/** Resolves the analysed commit and the read period from the settings (D25). Fails when the period is empty. */
class ResolveWindowStep : Step<AnalysisWindow> {
    override val name = "ResolveWindow"
    override val produces: ResultKey<AnalysisWindow> = WindowStage.WINDOW
    override val needs: Set<ResultKey<*>> = setOf(RunInput.SETTINGS, RunInput.PARAMETERS)

    override fun run(results: Results): AnalysisWindow {
        val analysis = results[RunInput.SETTINGS].analysis
        val input = results[RunInput.PARAMETERS].input
        val sha = GitCli.resolveCommit(input, analysis.branch)
        val tip = GitCli.committerDate(input, sha).utcDate()
        val period = try {
            ReadPeriod.resolve(tip, analysis.since, analysis.until)
        } catch (e: EmptyReadPeriodException) {
            throw StepFailure(e.message.orEmpty(), e)
        }
        return AnalysisWindow(sha, period.start, period.end, period.window)
    }
}
