package com.github.chriskn.gitlens.export

import com.github.chriskn.gitlens.analyzer.BasicMetricsResult
import com.github.chriskn.gitlens.analyzer.OwnershipResult
import com.github.chriskn.gitlens.model.AuthorId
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
    ) {
        outputDir.createDirectories()

        val appData = buildAppData(snapshot, basicMetrics, ownershipResult)
        outputDir.resolve("app-data.json").writeText(json.encodeToString(appData))
    }

    private fun buildAppData(
        snapshot: RepositorySnapshot,
        metrics: BasicMetricsResult,
        ownership: OwnershipResult,
    ): AppData {
        val files = metrics.fileMetrics.values.map { fm ->
            val own = ownership.fileOwnership[fm.path]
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
            ),
            files = files,
            authors = authors,
        )
    }
}

private fun Double.round4(): Double = (this * 10000).toLong().toDouble() / 10000
