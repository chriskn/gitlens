package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.RepositorySnapshot

/** Base marker for all analysis result types. */
interface AnalysisResult

/** All analyzers implement this interface. */
interface Analyzer<R : AnalysisResult> {
    fun analyze(snapshot: RepositorySnapshot, config: GitlensConfig): R
}
