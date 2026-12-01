package com.github.chriskn.gitlens.pipeline

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.AnalysisWindow
import com.github.chriskn.gitlens.model.FilterResult
import com.github.chriskn.gitlens.model.LoadedHistory
import com.github.chriskn.gitlens.model.RunParameters
import com.github.chriskn.gitlens.model.SourceSet
import com.github.chriskn.gitlens.model.Warnings

// The keys of the results whose types live in Model, so that steps of every layer can read them. A key never lives in
// a step class: a step must not know the class of another step (D37). Keys of analyzer types sit in the analyzer.

/** What a run starts from. */
object RunInput {
    val SETTINGS = ResultKey<Settings>("settings")
    val PARAMETERS = ResultKey<RunParameters>("parameters")
    val WARNINGS = ResultKey<Warnings>("warnings")
}

object WindowStage {
    val WINDOW = ResultKey<AnalysisWindow>("window")
}

object HistoryStage {
    val LOADED = ResultKey<LoadedHistory>("loadedHistory")
}

object FilterStage {
    val FILTERED = ResultKey<FilterResult>("filteredHistory")
}

object IndexStage {
    val SOURCES = ResultKey<SourceSet>("sourceSet")
}
