package com.github.chriskn.gitlens.export

import com.github.chriskn.gitlens.analyzer.BasicMetricsResult
import com.github.chriskn.gitlens.analyzer.OwnershipResult
import com.github.chriskn.gitlens.model.RepositorySnapshot
import java.nio.file.Path
import kotlin.io.path.bufferedWriter
import kotlin.io.path.createDirectories

class CsvExporter {

    fun export(
        snapshot: RepositorySnapshot,
        basicMetrics: BasicMetricsResult,
        ownershipResult: OwnershipResult,
        outputDir: Path,
        bundle3b: AnalysisBundle3b? = null,
        bundle5: AnalysisBundle5? = null,
    ) {
        outputDir.createDirectories()
        exportFiles(snapshot, basicMetrics, ownershipResult, bundle3b, outputDir.resolve("files.csv"))
        exportAuthors(snapshot, basicMetrics, outputDir.resolve("authors.csv"))
        bundle3b?.let {
            exportChangeCoupling(it, outputDir.resolve("change-coupling.csv"))
            exportFeatures(it, outputDir.resolve("features.csv"))
        }
        bundle5?.let { exportHotspots(it, outputDir.resolve("hotspots.csv")) }
    }

    private fun exportFiles(
        snapshot: RepositorySnapshot,
        metrics: BasicMetricsResult,
        ownership: OwnershipResult,
        bundle3b: AnalysisBundle3b?,
        path: Path,
    ) {
        path.bufferedWriter().use { w ->
            w.appendLine(
                "entity,n-revisions,abs-churn,rel-churn,first-commit,last-commit," +
                    "mtbc-days,main-dev,main-dev-doa,entity-ownership,fragmentation," +
                    "n-minor-contributors,n-major-contributors,is-orphan,is-knowledge-island,soc," +
                    "health-score,health-class"
            )
            for (fm in metrics.fileMetrics.values.sortedByDescending { it.totalCommits }) {
                val own = ownership.fileOwnership[fm.path]
                val tfFile = bundle3b?.truckFactor?.fileFactors?.get(fm.path)
                val soc = bundle3b?.changeCoupling?.socByFile?.get(fm.path) ?: 0.0
                val health = bundle3b?.codeHealth?.fileHealth?.get(fm.path)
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
                        tfFile?.isOrphan?.toString() ?: "false",
                        tfFile?.isKnowledgeIsland?.toString() ?: "false",
                        soc.fmt4(),
                        health?.score?.fmt4() ?: "",
                        health?.healthClass?.name ?: "",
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

    private fun exportChangeCoupling(bundle3b: AnalysisBundle3b, path: Path) {
        path.bufferedWriter().use { w ->
            w.appendLine("entity,coupled,degree,average-revisions")
            for (pair in bundle3b.changeCoupling.pairs) {
                // Code Maat format: entity, coupled, degree (confidence A→B), average-revisions (support)
                w.appendLine(
                    listOf(
                        pair.fileA.csvEscape(),
                        pair.fileB.csvEscape(),
                        pair.confidenceAB.fmt4(),
                        pair.support,
                    ).joinToString(",")
                )
            }
        }
    }

    private fun exportFeatures(bundle3b: AnalysisBundle3b, path: Path) {
        path.bufferedWriter().use { w ->
            w.appendLine("feature-key,kind,n-commits,n-authors,n-files,n-modules,first-touched,last-touched")
            for (feat in bundle3b.featureFootprint.features) {
                w.appendLine(
                    listOf(
                        feat.key.csvEscape(),
                        feat.kind,
                        feat.totalCommits,
                        feat.authors.size,
                        feat.files.size,
                        feat.modules.size,
                        feat.firstTouched?.toIso() ?: "",
                        feat.lastTouched?.toIso() ?: "",
                    ).joinToString(",")
                )
            }
        }
    }

    private fun exportHotspots(bundle5: AnalysisBundle5, path: Path) {
        path.bufferedWriter().use { w ->
            w.appendLine("entity,score,n-revisions,loc,days-since-last-change")
            for (hs in bundle5.hotspots.hotspots) {
                w.appendLine(
                    listOf(
                        hs.path.csvEscape(),
                        hs.score.fmt4(),
                        hs.revisions,
                        hs.loc,
                        hs.daysSinceLastChange ?: "",
                    ).joinToString(",")
                )
            }
        }
    }
}

private fun String.csvEscape(): String =
    if (contains(',') || contains('"') || contains('\n')) "\"${replace("\"", "\"\"")}\"" else this

private fun Double.fmt4(): String = "%.4f".format(this)
