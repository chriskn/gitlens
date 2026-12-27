package com.github.chriskn.gitlens.pipeline

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.AnalysisWindow
import com.github.chriskn.gitlens.model.BlameByAuthor
import com.github.chriskn.gitlens.model.BlameScanResult
import com.github.chriskn.gitlens.model.FilterResult
import com.github.chriskn.gitlens.model.LoadedHistory
import com.github.chriskn.gitlens.model.LoadedIssueTypes
import com.github.chriskn.gitlens.model.RunParameters
import com.github.chriskn.gitlens.model.SourceSet
import com.github.chriskn.gitlens.model.TypedCommits
import com.github.chriskn.gitlens.model.Warnings

// The keys of the results whose types live in Model, so that steps of every layer can read them. A key never lives in
// a step class: a step must not know the class of another step. Keys of analyzer types sit in the analyzer.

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

/** The file of issue types and the commits after it has decided which of them are fixes. */
object IssueTypeStage {
    val LOADED = ResultKey<LoadedIssueTypes>("issueTypes")
    val COMMITS = ResultKey<TypedCommits>("typedCommits")
}

object IndexStage {
    val SOURCES = ResultKey<SourceSet>("sourceSet")
}

/** The blame chain: text files, the cache key of each file, the blame itself and its lines per author. */
object BlameStage {
    val TEXT_FILES = ResultKey<Map<String, String>>("textFiles")
    val BLAME_KEYS = ResultKey<Map<String, String?>>("blameKeys")
    val BLAME_SCAN = ResultKey<BlameScanResult>("blameScan")
    val BLAME_BY_AUTHOR = ResultKey<BlameByAuthor>("blameByAuthor")
}
