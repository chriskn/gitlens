package com.github.chriskn.gitlens.model

/** The outcome of one run: the data the writers need, or a failure with the exit code to report (PLAN-PRD §2.4). */
sealed interface AnalysisResult {

    data class Success(
        val summary: Summary,
        val classes: List<ClassRow>,
        val packages: List<PackageRow>,
        val changeCouplingClasses: List<CouplingRow>,
        val changeCouplingPackages: List<CouplingRow>,
        /** The insights that ran; the others are null (PLAN-PRD section 6). */
        val insights: InsightResults = InsightResults(),
        /** The commits the tables are computed from, after pseudonymization and filters. */
        val commits: List<HistoryCommit> = emptyList(),
        /** Who is behind which pseudonym; only filled when the run needs to write the mapping. */
        val mapping: List<MappingRow> = emptyList(),
        /** Things the user should know that did not stop the run (a shallow clone, an unreadable cache). */
        val warnings: List<String> = emptyList(),
    ) : AnalysisResult

    data class Failure(val message: String, val exitCode: Int) : AnalysisResult
}
