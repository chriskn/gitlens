package com.github.chriskn.gitlens.export

import com.github.chriskn.gitlens.analyzer.BasicMetricsResult
import com.github.chriskn.gitlens.analyzer.OwnershipResult
import com.github.chriskn.gitlens.model.RepositorySnapshot
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText

// ──────── App-data JSON schema v1 ────────

@Serializable
data class AppData(
    val metadata: AppMetadata,
    val summary: AppSummary,
    val files: List<AppFile>,
    val authors: List<AppAuthor>,
    val truckFactor: AppTruckFactor? = null,
    val changeCoupling: List<AppCouplingPair>? = null,
    val features: List<AppFeature>? = null,
    val commitMessageInsights: AppCommitMessageInsights? = null,
    val codeHealth: AppCodeHealth? = null,
    val hotspots: List<AppHotspot>? = null,
    val repeatOffenders: List<AppRepeatOffender>? = null,
    val commitRhythm: AppCommitRhythm? = null,
    val bugFixStorms: List<AppBugFixStorm>? = null,
    val riskSummary: AppRiskSummary? = null,
)

@Serializable
data class AppMetadata(
    val schemaVersion: Int = 1,
    val generatedAt: String,
    val repoPath: String,
    val headSha: String,
    val branch: String,
)

@Serializable
data class AppSummary(
    val totalCommits: Int,
    val totalAuthors: Int,
    val totalFiles: Int,
    val firstCommit: String?,
    val lastCommit: String?,
    val minorContributorCountRepo: Int,
    val projectTruckFactor: Int? = null,
)

@Serializable
data class AppFile(
    val path: String,
    val totalCommits: Int,
    val absChurnAdded: Int,
    val absChurnDeleted: Int,
    val relChurn: Double,
    val firstCommit: String?,
    val lastCommit: String?,
    val mtbcDays: Double?,
    val isBinary: Boolean,
    val mainAuthorId: String?,
    val mainAuthorDoa: Double,
    val majorContributorCount: Int,
    val minorContributorCount: Int,
    val fragmentation: Double,
    val isOrphan: Boolean = false,
    val isKnowledgeIsland: Boolean = false,
    val soc: Double = 0.0,
    val healthScore: Double? = null,
    val healthClass: String? = null,
)

@Serializable
data class AppAuthor(
    val id: String,
    val name: String,
    val email: String,
    val totalCommits: Int,
    val firstSeen: String?,
    val lastSeen: String?,
    val activeSpanDays: Long?,
)

@Serializable
data class AppTruckFactor(
    val projectTruckFactor: Int,
    val orphanFiles: List<String>,
    val knowledgeIslands: List<String>,
)

@Serializable
data class AppCouplingPair(
    val fileA: String,
    val fileB: String,
    val support: Int,
    val confidenceAB: Double,
    val confidenceBA: Double,
    val lift: Double,
)

@Serializable
data class AppFeature(
    val key: String,
    val kind: String,
    val totalCommits: Int,
    val authorCount: Int,
    val fileCount: Int,
    val moduleCount: Int,
    val firstTouched: String?,
    val lastTouched: String?,
)

@Serializable
data class AppCommitMessageInsights(
    val typeDistribution: Map<String, Int>,
    val issueKeyDensity: Double,
    val bigBangCount: Int,
    val breakingChangeCount: Int,
    val hygieneScore: Double,
    val coAuthoredCommitCount: Int,
)

@Serializable
data class AppCodeHealth(
    val repoHealthClass: String,
    val refactorCount: Int,
    val superviseCount: Int,
    val beta: Boolean = true,
)

@Serializable
data class AppHotspot(val path: String, val score: Double, val revisions: Int, val loc: Int)

@Serializable
data class AppRepeatOffender(val path: String, val fixCommits: Int, val totalCommits: Int, val fixRatio: Double)

@Serializable
data class AppRhythmBucket(val hour: Int, val dow: Int, val count: Int)

@Serializable
data class AppCommitRhythm(
    val nightRatio: Double,
    val weekendRatio: Double,
    val repoHistogram: List<AppRhythmBucket>,
)

@Serializable
data class AppBugFixStorm(val path: String, val stormCount: Int, val totalFixCommits: Int)

@Serializable
data class AppRiskSummary(val avgRisk: Double, val highRiskCount: Int)

// ──────── Exporter ────────

private val ISO = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneOffset.UTC)
private val json = Json {
    prettyPrint = true
    encodeDefaults = true
}

fun Instant.toIso(): String = ISO.format(this)

class JsonExporter {

    fun export(
        snapshot: RepositorySnapshot,
        basicMetrics: BasicMetricsResult,
        ownershipResult: OwnershipResult,
        outputDir: Path,
        bundle3b: AnalysisBundle3b? = null,
        bundle5: AnalysisBundle5? = null,
    ) {
        outputDir.createDirectories()
        val appData = buildAppData(snapshot, basicMetrics, ownershipResult, bundle3b, bundle5)
        outputDir.resolve("app-data.json").writeText(json.encodeToString(appData))
    }

    private fun buildAppData(
        snapshot: RepositorySnapshot,
        metrics: BasicMetricsResult,
        ownership: OwnershipResult,
        bundle3b: AnalysisBundle3b?,
        bundle5: AnalysisBundle5? = null,
    ): AppData {
        val tf = bundle3b?.truckFactor
        val cc = bundle3b?.changeCoupling
        val ff = bundle3b?.featureFootprint
        val cm = bundle3b?.commitMessages

        val files = metrics.fileMetrics.values.map { fm ->
            val own = ownership.fileOwnership[fm.path]
            val tfFile = tf?.fileFactors?.get(fm.path)
            val health = bundle3b?.codeHealth?.fileHealth?.get(fm.path)
            AppFile(
                path = fm.path,
                totalCommits = fm.totalCommits,
                absChurnAdded = fm.absChurnAdded,
                absChurnDeleted = fm.absChurnDeleted,
                relChurn = fm.relChurn.round4(),
                firstCommit = fm.firstCommit?.toIso(),
                lastCommit = fm.lastCommit?.toIso(),
                mtbcDays = fm.mtbcDays?.round4(),
                isBinary = fm.isBinary,
                mainAuthorId = own?.mainAuthor?.canonical,
                mainAuthorDoa = (own?.mainAuthorDoa ?: 0.0).round4(),
                majorContributorCount = own?.majorContributors?.size ?: 0,
                minorContributorCount = own?.minorContributorCount ?: 0,
                fragmentation = (own?.fragmentation ?: 0.0).round4(),
                isOrphan = tfFile?.isOrphan ?: false,
                isKnowledgeIsland = tfFile?.isKnowledgeIsland ?: false,
                soc = (cc?.socByFile?.get(fm.path) ?: 0.0).round4(),
                healthScore = health?.score?.round4(),
                healthClass = health?.healthClass?.name,
            )
        }.sortedByDescending { it.totalCommits }

        val authors = snapshot.authors.values.map { author ->
            val am = metrics.authorMetrics[author.id]
            AppAuthor(
                id = author.id.canonical,
                name = author.name,
                email = author.email,
                totalCommits = am?.totalCommits ?: 0,
                firstSeen = am?.firstSeen?.toIso(),
                lastSeen = am?.lastSeen?.toIso(),
                activeSpanDays = am?.activeSpanDays,
            )
        }.sortedByDescending { it.totalCommits }

        val couplingPairs = cc?.pairs?.take(5000)?.map { p ->
            AppCouplingPair(p.fileA, p.fileB, p.support, p.confidenceAB.round4(), p.confidenceBA.round4(), p.lift.round4())
        }

        val features = ff?.features?.map { feat ->
            AppFeature(
                key = feat.key,
                kind = feat.kind,
                totalCommits = feat.totalCommits,
                authorCount = feat.authors.size,
                fileCount = feat.files.size,
                moduleCount = feat.modules.size,
                firstTouched = feat.firstTouched?.toIso(),
                lastTouched = feat.lastTouched?.toIso(),
            )
        }

        val cmInsights = cm?.let {
            AppCommitMessageInsights(
                typeDistribution = it.typeDistribution,
                issueKeyDensity = it.issueKeyDensity.round4(),
                bigBangCount = it.bigBangCount,
                breakingChangeCount = it.breakingChangeCount,
                hygieneScore = it.hygieneScore.round4(),
                coAuthoredCommitCount = it.coAuthoredCommitCount,
            )
        }

        return AppData(
            metadata = AppMetadata(
                generatedAt = Instant.now().toIso(),
                repoPath = snapshot.repoPath,
                headSha = snapshot.headSha,
                branch = snapshot.branch,
            ),
            summary = AppSummary(
                totalCommits = metrics.totalCommits,
                totalAuthors = metrics.totalAuthors,
                totalFiles = files.size,
                firstCommit = metrics.repoFirstCommit?.toIso(),
                lastCommit = metrics.repoLastCommit?.toIso(),
                minorContributorCountRepo = ownership.minorContributorCountRepo,
                projectTruckFactor = tf?.projectTruckFactor,
            ),
            files = files,
            authors = authors,
            truckFactor = tf?.let { AppTruckFactor(it.projectTruckFactor, it.orphanFiles, it.knowledgeIslands) },
            changeCoupling = couplingPairs,
            features = features,
            commitMessageInsights = cmInsights,
            codeHealth = bundle3b?.codeHealth?.let { ch ->
                AppCodeHealth(
                    repoHealthClass = ch.repoHealthClass.name,
                    refactorCount = ch.refactorFiles.size,
                    superviseCount = ch.superviseFiles.size,
                )
            },
            hotspots = bundle5?.hotspots?.hotspots?.map {
                AppHotspot(it.path, it.score.round4(), it.revisions, it.loc)
            },
            repeatOffenders = bundle5?.repeatOffenders?.offenders?.map {
                AppRepeatOffender(it.path, it.fixCommits, it.totalCommits, it.fixRatio.round4())
            },
            commitRhythm = bundle5?.commitRhythm?.let { cr ->
                AppCommitRhythm(
                    nightRatio = cr.nightRatio.round4(),
                    weekendRatio = cr.weekendRatio.round4(),
                    repoHistogram = cr.repoHistogram.map { b -> AppRhythmBucket(b.hour, b.dow, b.count) },
                )
            },
            bugFixStorms = bundle5?.bugFixStorms?.storms?.map {
                AppBugFixStorm(it.path, it.stormCount, it.totalFixCommits)
            },
            riskSummary = bundle5?.riskPerCommit?.let { rpc ->
                AppRiskSummary(
                    avgRisk = rpc.avgRisk.round4(),
                    highRiskCount = rpc.highRiskCount,
                )
            },
        )
    }
}

private fun Double.round4(): Double = (this * 10000).toLong().toDouble() / 10000
