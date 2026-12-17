package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.config.DurationParser
import com.github.chriskn.gitlens.model.AnalysisWindow
import com.github.chriskn.gitlens.model.ReadWindow
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.pipeline.StepFailure
import com.github.chriskn.gitlens.pipeline.WindowStage
import java.time.ZoneOffset

/** Resolves the analysed commit and the read period from the settings (D25). Fails when the period is empty. */
class ResolveWindowStep : Step<AnalysisWindow> {
    override val name = "ResolveWindow"
    override val produces: ResultKey<AnalysisWindow> = WindowStage.WINDOW
    override val needs: Set<ResultKey<*>> = setOf(RunInput.SETTINGS, RunInput.PARAMETERS)

    override fun run(results: Results): AnalysisWindow {
        val analysis = results[RunInput.SETTINGS].analysis
        val input = results[RunInput.PARAMETERS].input
        val sha = GitCli.resolveCommit(input, analysis.branch)
        val tip = GitCli.committerDate(input, sha).atOffset(ZoneOffset.UTC).toLocalDate()
        val start = analysis.since?.let { DurationParser.parseSpec(it).resolve(tip) }
        val untilDate = analysis.until?.let { DurationParser.parseSpec(it).resolve(tip) }
        val end = if (untilDate != null && untilDate.isBefore(tip)) untilDate else tip
        if (start != null && start.isAfter(end)) {
            throw StepFailure("The read period is empty: since ($start) is after the end of the period ($end).")
        }
        // D25: a since date counts from 00:00 UTC, an until date up to and including 23:59:59 UTC.
        val window = ReadWindow(
            since = start?.atStartOfDay(ZoneOffset.UTC)?.toInstant(),
            until = if (analysis.until != null) {
                end.plusDays(
                    1
                ).atStartOfDay(ZoneOffset.UTC).toInstant().minusSeconds(1)
            } else {
                null
            },
        )
        return AnalysisWindow(sha, start, end, window)
    }
}
