package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.export.AppCodeHealth
import com.github.chriskn.gitlens.export.AppData
import com.github.chriskn.gitlens.export.AppFile
import com.github.chriskn.gitlens.export.AppMetadata
import com.github.chriskn.gitlens.export.AppSummary
import com.github.chriskn.gitlens.export.AppTruckFactor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DeltaAnalyzerTest {

    private val analyzer = DeltaAnalyzer()

    private fun makeAppData(
        repoPath: String,
        sha: String,
        generatedAt: String,
        totalFiles: Int = 5,
        totalAuthors: Int = 3,
        truckFactor: Int? = 4,
        orphanFiles: List<String> = emptyList(),
        refactorCount: Int = 0,
        superviseCount: Int = 0,
        minorContributors: Int = 0,
        files: List<AppFile> = emptyList(),
    ): AppData {
        val fileList = files.ifEmpty {
            (1..totalFiles).map { i ->
                AppFile(
                    path = "src/File$i.kt",
                    totalCommits = 3,
                    absChurnAdded = 100 * i,
                    absChurnDeleted = 10 * i,
                    relChurn = 0.1,
                    firstCommit = null,
                    lastCommit = null,
                    mtbcDays = null,
                    isBinary = false,
                    mainAuthorId = "alice@example.com",
                    mainAuthorDoa = 0.8,
                    majorContributorCount = 1,
                    minorContributorCount = 0,
                    fragmentation = 0.1,
                )
            }
        }
        return AppData(
            metadata = AppMetadata(
                generatedAt = generatedAt,
                repoPath = repoPath,
                headSha = sha,
                branch = "main",
            ),
            summary = AppSummary(
                totalCommits = 100,
                totalAuthors = totalAuthors,
                totalFiles = totalFiles,
                firstCommit = null,
                lastCommit = null,
                minorContributorCountRepo = minorContributors,
                projectTruckFactor = truckFactor,
            ),
            files = fileList,
            authors = emptyList(),
            truckFactor = AppTruckFactor(
                projectTruckFactor = truckFactor ?: 0,
                orphanFiles = orphanFiles,
                knowledgeIslands = emptyList(),
            ),
            codeHealth = AppCodeHealth(
                repoHealthClass = if (refactorCount > 0) "REFACTOR" else "OK",
                refactorCount = refactorCount,
                superviseCount = superviseCount,
            ),
        )
    }

    @Test
    fun `identical snapshots yield zero deltas and no risk changes`() {
        val a = makeAppData("/repo", "aaaa1234", "2024-01-01T00:00:00Z")
        val result = analyzer.diff(a, a)

        assertEquals(0, result.truckFactorDelta)
        assertEquals(0, result.totalFilesDelta)
        assertEquals(0, result.totalAuthorsDelta)
        assertTrue(result.newRiskFiles.isEmpty())
        assertTrue(result.resolvedRiskFiles.isEmpty())
        assertEquals(0, result.refactorCountDelta)
    }

    @Test
    fun `new file appearing as REFACTOR in B is detected as new risk`() {
        val a = makeAppData("/repo", "aaa", "2024-01-01T00:00:00Z", totalFiles = 1, files = listOf(
            AppFile("src/Old.kt", 3, 100, 10, 0.1, null, null, null, false,
                "alice@example.com", 0.8, 1, 0, 0.1, healthClass = "OK"),
        ))
        val b = makeAppData("/repo", "bbb", "2024-06-01T00:00:00Z", totalFiles = 2, files = listOf(
            AppFile("src/Old.kt", 3, 100, 10, 0.1, null, null, null, false,
                "alice@example.com", 0.8, 1, 0, 0.1, healthClass = "OK"),
            AppFile("src/NewRisky.kt", 10, 500, 200, 0.5, null, null, null, false,
                "alice@example.com", 0.4, 1, 2, 0.6, healthClass = "REFACTOR"),
        ))
        val result = analyzer.diff(a, b)

        assertTrue(result.newRiskFiles.contains("src/NewRisky.kt"))
        assertEquals(1, result.totalFilesDelta)
    }

    @Test
    fun `file improving from REFACTOR to OK is detected as resolved`() {
        val a = makeAppData("/repo", "aaa", "2024-01-01T00:00:00Z", files = listOf(
            AppFile("src/Fixed.kt", 5, 300, 50, 0.3, null, null, null, false,
                "alice@example.com", 0.6, 1, 1, 0.4, healthClass = "REFACTOR"),
        ))
        val b = makeAppData("/repo", "bbb", "2024-06-01T00:00:00Z", files = listOf(
            AppFile("src/Fixed.kt", 6, 310, 55, 0.2, null, null, null, false,
                "alice@example.com", 0.9, 1, 0, 0.1, healthClass = "OK"),
        ))
        val result = analyzer.diff(a, b)

        assertTrue(result.resolvedRiskFiles.contains("src/Fixed.kt"))
        assertFalse(result.newRiskFiles.contains("src/Fixed.kt"))
    }

    @Test
    fun `truck factor delta is computed correctly`() {
        val a = makeAppData("/repo", "aaa", "2024-01-01T00:00:00Z", truckFactor = 3)
        val b = makeAppData("/repo", "bbb", "2024-06-01T00:00:00Z", truckFactor = 5)
        val result = analyzer.diff(a, b)

        assertEquals(2, result.truckFactorDelta)
    }

    @Test
    fun `biggest churn gainers are identified`() {
        val a = makeAppData("/repo", "aaa", "2024-01-01T00:00:00Z", files = listOf(
            AppFile("src/Growing.kt", 3, 100, 10, 0.1, null, null, null, false,
                "alice@example.com", 0.8, 1, 0, 0.1),
            AppFile("src/Stable.kt", 3, 50, 5, 0.05, null, null, null, false,
                "alice@example.com", 0.9, 1, 0, 0.05),
        ))
        val b = makeAppData("/repo", "bbb", "2024-06-01T00:00:00Z", files = listOf(
            AppFile("src/Growing.kt", 8, 900, 200, 0.5, null, null, null, false,
                "alice@example.com", 0.7, 1, 1, 0.3),
            AppFile("src/Stable.kt", 4, 55, 6, 0.05, null, null, null, false,
                "alice@example.com", 0.9, 1, 0, 0.05),
        ))
        val result = analyzer.diff(a, b)

        assertTrue(result.biggestChurnGainers.isNotEmpty())
        assertEquals("src/Growing.kt", result.biggestChurnGainers.first().path)
    }
}
