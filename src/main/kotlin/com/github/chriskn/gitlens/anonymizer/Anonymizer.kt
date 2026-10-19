package com.github.chriskn.gitlens.anonymizer

import com.github.chriskn.gitlens.model.RepositorySnapshot

/** Applies the configured anonymization mode to a snapshot. */
interface Anonymizer {
    fun anonymize(snapshot: RepositorySnapshot): RepositorySnapshot
}
