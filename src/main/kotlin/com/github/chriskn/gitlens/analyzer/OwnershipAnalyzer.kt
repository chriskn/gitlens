package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.AuthorId
import com.github.chriskn.gitlens.model.RepositorySnapshot
import kotlin.math.ln
import kotlin.math.log

// ──────── Result DTOs ────────

data class FileOwnership(
    val path: String,
    val blameLinesByAuthor: Map<AuthorId, Int>,
    val totalBlameLines: Int,
    val doaByAuthor: Map<AuthorId, Double>,    // Degree of Authorship (Avelino 2016)
    val mainAuthor: AuthorId?,                  // highest DoA
    val mainAuthorDoa: Double,
    val majorContributors: List<AuthorId>,      // blade >= 5% blame
    val minorContributors: List<AuthorId>,      // blame < 5%
    val minorContributorCount: Int,
    val fragmentation: Double,                  // Shannon entropy of blame distribution
    val isBinary: Boolean,
)

data class OwnershipResult(
    val fileOwnership: Map<String, FileOwnership>,
    val minorContributorCountRepo: Int,        // Bird 2011 headline metric
) : AnalysisResult

// ──────── Analyzer ────────

class OwnershipAnalyzer : Analyzer<OwnershipResult> {

    override fun analyze(snapshot: RepositorySnapshot, config: GitlensConfig): OwnershipResult {
        val majorCutoff = config.thresholds.ownershipMajorCutoff

        // Pre-compute per-file commit stats needed for DoA
        val firstAuthorCommit = mutableMapOf<Pair<String, AuthorId>, Int>()   // FA count
        val deliveredLines = mutableMapOf<Pair<String, AuthorId>, Int>()       // DL = lines added
        val acceptedChanges = mutableMapOf<Pair<String, AuthorId>, Int>()      // AC = commits to file

        for (commit in snapshot.commits) {
            for (change in commit.changes) {
                val key = Pair(change.path, commit.authorId)
                acceptedChanges[key] = (acceptedChanges[key] ?: 0) + 1
                deliveredLines[key] = (deliveredLines[key] ?: 0) + change.linesAdded
            }
        }

        // Find "first author" per file = who made the ADDED commit (or earliest commit)
        val fileFirstAuthor = mutableMapOf<String, AuthorId>()
        for (commit in snapshot.commits.sortedBy { it.timestamp }) {
            for (change in commit.changes) {
                if (!fileFirstAuthor.containsKey(change.path)) {
                    fileFirstAuthor[change.path] = commit.authorId
                }
            }
        }

        val fileOwnership = mutableMapOf<String, FileOwnership>()

        for ((path, blame) in snapshot.blameEntries) {
            val totalLines = blame.totalLines
            if (blame.isBinary) {
                fileOwnership[path] = FileOwnership(
                    path = path,
                    blameLinesByAuthor = emptyMap(),
                    totalBlameLines = 0,
                    doaByAuthor = emptyMap(),
                    mainAuthor = null,
                    mainAuthorDoa = 0.0,
                    majorContributors = emptyList(),
                    minorContributors = emptyList(),
                    minorContributorCount = 0,
                    fragmentation = 0.0,
                    isBinary = true,
                )
                continue
            }

            // Compute DoA for each contributing author
            val doaByAuthor = mutableMapOf<AuthorId, Double>()
            val allAuthorsForFile = blame.linesByAuthor.keys +
                acceptedChanges.keys.filter { it.first == path }.map { it.second }

            for (authorId in allAuthorsForFile) {
                val fa = if (fileFirstAuthor[path] == authorId) 1 else 0
                val dl = deliveredLines[Pair(path, authorId)] ?: 0
                val ac = acceptedChanges[Pair(path, authorId)] ?: 0
                // Avelino 2016: DoA = 3.293 + 1.098·FA + 0.164·DL − 0.321·ln(1+AC)
                val doa = 3.293 + 1.098 * fa + 0.164 * dl - 0.321 * ln(1.0 + ac)
                doaByAuthor[authorId] = doa
            }

            // Blame-based ownership percentage
            val blameByAuthor = blame.linesByAuthor
            val majorContributors = blameByAuthor.entries
                .filter { (_, lines) -> totalLines > 0 && lines.toDouble() / totalLines >= majorCutoff }
                .map { it.key }
            val minorContributors = blameByAuthor.keys.filter { it !in majorContributors }

            // Main author = highest DoA (not just blame)
            val mainEntry = doaByAuthor.maxByOrNull { it.value }
            val fragmentation = shannonEntropy(blameByAuthor, totalLines)

            fileOwnership[path] = FileOwnership(
                path = path,
                blameLinesByAuthor = blameByAuthor,
                totalBlameLines = totalLines,
                doaByAuthor = doaByAuthor,
                mainAuthor = mainEntry?.key,
                mainAuthorDoa = mainEntry?.value ?: 0.0,
                majorContributors = majorContributors,
                minorContributors = minorContributors,
                minorContributorCount = minorContributors.size,
                fragmentation = fragmentation,
                isBinary = false,
            )
        }

        val repoMinorCount = fileOwnership.values
            .filter { !it.isBinary }
            .sumOf { it.minorContributorCount }

        return OwnershipResult(fileOwnership, repoMinorCount)
    }

    /** Shannon entropy H = -Σ p·log2(p) normalised to [0,1] by dividing by log2(N). */
    private fun shannonEntropy(linesByAuthor: Map<AuthorId, Int>, total: Int): Double {
        if (total == 0 || linesByAuthor.size <= 1) return 0.0
        var h = 0.0
        for (lines in linesByAuthor.values) {
            val p = lines.toDouble() / total
            if (p > 0) h -= p * ln(p)
        }
        val maxH = ln(linesByAuthor.size.toDouble())
        return if (maxH > 0) h / maxH else 0.0
    }
}
