package com.github.chriskn.gitlens.export

import com.github.chriskn.gitlens.analyzer.ChangeCouplingResult
import com.github.chriskn.gitlens.analyzer.CodeHealthResult
import com.github.chriskn.gitlens.analyzer.CommitMessageResult
import com.github.chriskn.gitlens.analyzer.FeatureFootprintResult
import com.github.chriskn.gitlens.analyzer.TruckFactorResult

/** Bundles Phase 3b+3c analysis results for exporter handoff. */
data class AnalysisBundle3b(
    val commitMessages: CommitMessageResult,
    val truckFactor: TruckFactorResult,
    val changeCoupling: ChangeCouplingResult,
    val featureFootprint: FeatureFootprintResult,
    val codeHealth: CodeHealthResult? = null,
)
