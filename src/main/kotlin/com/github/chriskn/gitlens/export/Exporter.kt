package com.github.chriskn.gitlens.export

import com.github.chriskn.gitlens.model.RepositorySnapshot

/** Marker for all exporter input bundles. */
interface AnalysisBundle

/** Common exporter contract. */
interface Exporter {
    fun export(snapshot: RepositorySnapshot, bundle: AnalysisBundle, outputDir: java.nio.file.Path)
}
