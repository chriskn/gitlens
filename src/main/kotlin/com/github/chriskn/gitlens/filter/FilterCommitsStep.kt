package com.github.chriskn.gitlens.filter

import com.github.chriskn.gitlens.model.FilterResult
import com.github.chriskn.gitlens.pipeline.FilterStage
import com.github.chriskn.gitlens.pipeline.HistoryStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step

/** Drops ignored commits and applies the path filter to the files of each commit. */
class FilterCommitsStep : Step<FilterResult> {
    override val name = "FilterCommits"
    override val produces: ResultKey<FilterResult> = FilterStage.FILTERED
    override val needs: Set<ResultKey<*>> = setOf(RunInput.SETTINGS, HistoryStage.LOADED)

    override fun run(results: Results): FilterResult =
        CommitFilter(results[RunInput.SETTINGS]).apply(results[HistoryStage.LOADED].history.commits)
}
