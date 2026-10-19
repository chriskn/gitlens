package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.AuthorId
import com.github.chriskn.gitlens.model.RepositorySnapshot
import kotlinx.serialization.Serializable

// ──────── DTOs ────────

data class OffboardingImpact(
    val removedAuthorIds: List<String>,
    val newTruckFactor: Int,
    val newOrphanFiles: List<String>,
    val previouslyOwnedFiles: List<String>,
    val successorSuggestions: Map<String, String?>,  // path → successor authorId
)

// ──────── Simulator ────────

/**
 * Simulates removal of one or more authors from a RepositorySnapshot and
 * re-computes Truck Factor. Invoked by the `gitlens offboard` subcommand.
 */
class OffboardingSimulator {

    fun simulate(
        snapshot: RepositorySnapshot,
        config: GitlensConfig,
        removeAuthorIds: List<String>,
    ): OffboardingImpact {
        val removeSet = removeAuthorIds.map { AuthorId(it) }.toSet()

        // Re-run TruckFactorAnalyzer on the modified snapshot (authors removed)
        val reducedSnapshot = snapshot.copy(
            authors = snapshot.authors.filterKeys { it !in removeSet },
            commits = snapshot.commits.filter { it.authorId !in removeSet },
            blameEntries = snapshot.blameEntries.mapValues { (_, blame) ->
                blame.copy(
                    linesByAuthor = blame.linesByAuthor.filterKeys { it !in removeSet },
                    totalLines = blame.linesByAuthor.filterKeys { it !in removeSet }.values.sum(),
                )
            },
        )

        val originalTF = TruckFactorAnalyzer().analyze(snapshot, config)
        val newTF = TruckFactorAnalyzer().analyze(reducedSnapshot, config)

        val previouslyOwned = originalTF.fileFactors.entries
            .filter { (_, ff) -> ff.owners.any { it in removeSet } }
            .map { it.key }

        val newOrphans = newTF.orphanFiles.filter { it !in originalTF.orphanFiles }

        val suggestions = previouslyOwned.associateWith { path ->
            newTF.fileFactors[path]?.successorSuggestion?.canonical
        }

        return OffboardingImpact(
            removedAuthorIds = removeAuthorIds,
            newTruckFactor = newTF.projectTruckFactor,
            newOrphanFiles = newOrphans,
            previouslyOwnedFiles = previouslyOwned,
            successorSuggestions = suggestions,
        )
    }
}
