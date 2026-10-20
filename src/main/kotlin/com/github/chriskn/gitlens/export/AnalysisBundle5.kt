package com.github.chriskn.gitlens.export

import com.github.chriskn.gitlens.analyzer.BugFixStormResult
import com.github.chriskn.gitlens.analyzer.ChurnMatrixResult
import com.github.chriskn.gitlens.analyzer.CoAuthorGraphResult
import com.github.chriskn.gitlens.analyzer.CommitRhythmResult
import com.github.chriskn.gitlens.analyzer.HotspotResult
import com.github.chriskn.gitlens.analyzer.RepeatOffenderResult
import com.github.chriskn.gitlens.analyzer.RiskPerCommitResult
import com.github.chriskn.gitlens.analyzer.SocialGravityResult

/** Bundles Phase 5 (SOLL) analysis results for exporter handoff. */
data class AnalysisBundle5(
    val hotspots: HotspotResult,
    val repeatOffenders: RepeatOffenderResult,
    val coAuthorGraph: CoAuthorGraphResult,
    val socialGravity: SocialGravityResult,
    val commitRhythm: CommitRhythmResult,
    val churnMatrix: ChurnMatrixResult,
    val riskPerCommit: RiskPerCommitResult,
    val bugFixStorms: BugFixStormResult,
)
