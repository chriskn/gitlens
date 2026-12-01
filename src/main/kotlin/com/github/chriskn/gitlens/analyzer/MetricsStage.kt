package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.ClassRow
import com.github.chriskn.gitlens.model.Facts
import com.github.chriskn.gitlens.model.PackageRow
import com.github.chriskn.gitlens.pipeline.ResultKey

/** The keys of the analyzer results. They live here, not in a step class, so no step knows another one (D37). */
object MetricsStage {
    val FILE_HISTORY = ResultKey<Map<String, List<Touch>>>("fileHistory")
    val FACTS = ResultKey<Facts>("facts")
    val CLASS_ROWS = ResultKey<List<ClassRow>>("classRows")
    val COUPLING = ResultKey<CouplingResult>("coupling")
    val PACKAGE_ROWS = ResultKey<List<PackageRow>>("packageRows")
}
