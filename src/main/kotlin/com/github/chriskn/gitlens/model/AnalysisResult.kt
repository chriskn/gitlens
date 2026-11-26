package com.github.chriskn.gitlens.model

/** The outcome of one run: the data the writers need, or a failure with the exit code to report (PLAN-PRD §2.4). */
sealed interface AnalysisResult {

    data class Success(
        val summary: Summary,
        val classes: List<ClassRow>,
        val packages: List<PackageRow>,
        val changeCouplingClasses: List<CouplingRow>,
        val changeCouplingPackages: List<CouplingRow>,
    ) : AnalysisResult

    data class Failure(val message: String, val exitCode: Int) : AnalysisResult
}
