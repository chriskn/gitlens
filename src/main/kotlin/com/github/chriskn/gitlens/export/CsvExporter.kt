package com.github.chriskn.gitlens.export

import com.github.chriskn.gitlens.analyzer.BasicMetricsResult
import com.github.chriskn.gitlens.analyzer.OwnershipResult
import com.github.chriskn.gitlens.model.RepositorySnapshot
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.bufferedWriter

class CsvExporter {

    fun export(
        snapshot: RepositorySnapshot,
        basicMetrics: BasicMetricsResult,
        ownershipResult: OwnershipResult,
        outputDir: Path,
    ) {
        outputDir.createDirectories()
        exportFiles(snapshot, basicMetrics, ownershipResult, outputDir.resolve("files.csv"))
        exportAuthors(snapshot, basicMetrics, outputDir.resolve("authors.csv"))
    }

    private fun exportFiles(
        snapshot: RepositorySnapshot,
        metrics: BasicMetricsResult,
        ownership: OwnershipResult,
        path: Path,
    ) {
        path.bufferedWriter().use { w ->
            w.appendLine(
                "entity,n-revisions,abs-churn,rel-churn,first-commit,last-commit," +
                    "mtbc-days,main-dev,main-dev-doa,entity-ownership,fragmentation," +
                    "n-minor-contributors,n-major-contributors"
            )
            for (fm in metrics.fileMetrics.values.sortedByDescending { it.totalCommits }) {
                val own = ownership.fileOwnership[fm.path]
                val blameShare = own?.let { o ->
                    val lines = o.blameLinesByAuthor[o.mainAuthor] ?: 0
                    if (o.totalBlameLines > 0) lines.toDouble() / o.totalBlameLines else 0.0
                } ?: 0.0
                w.appendLine(
                    listOf(
                        fm.path.csvEscape(),
                        fm.totalCommits,
                        fm.absChurnAdded + fm.absChurnDeleted,
                        fm.relChurn.fmt4(),
                        fm.firstCommit?.toIso() ?: "",
                        fm.lastCommit?.toIso() ?: "",
                        fm.mtbcDays?.fmt4() ?: "",
                        own?.mainAuthor?.canonical?.csvEscape() ?: "",
                        own?.mainAuthorDoa?.fmt4() ?: "0",
                        blameShare.fmt4(),
                        own?.fragmentation?.fmt4() ?: "0",
                        own?.minorContributorCount ?: 0,
                        own?.majorContributors?.size ?: 0,
                    ).joinToString(",")
                )
            }
        }
    }

    private fun exportAuthors(
        snapshot: RepositorySnapshot,
        metrics: BasicMetricsResult,
        path: Path,
    ) {
        path.bufferedWriter().use { w ->
            w.appendLine("author-id,name,email,n-commits,first-seen,last-seen,active-span-days")
            for (author in snapshot.authors.values.sortedBy { it.id.canonical }) {
                val am = metrics.authorMetrics[author.id]
                w.appendLine(
                    listOf(
                        author.id.canonical.csvEscape(),
                        author.name.csvEscape(),
                        author.email.csvEscape(),
                        am?.totalCommits ?: 0,
                        am?.firstSeen?.toIso() ?: "",
                        am?.lastSeen?.toIso() ?: "",
                        am?.activeSpanDays ?: "",
                    ).joinToString(",")
                )
            }
        }
    }
}

private fun String.csvEscape(): String =
    if (contains(',') || contains('"') || contains('\n')) "\"${replace("\"", "\"\"")}\"" else this

private fun Double.fmt4(): String = "%.4f".format(this)
