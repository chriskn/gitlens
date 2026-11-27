package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.export.AppCodeHealth
import com.github.chriskn.gitlens.export.AppData
import com.github.chriskn.gitlens.export.AppFile
import com.github.chriskn.gitlens.export.AppMetadata
import com.github.chriskn.gitlens.export.AppSummary
import com.github.chriskn.gitlens.export.AppTruckFactor
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ThresholdCheckerTest {

    private val cfg = GitlensConfig()
    private val checker = ThresholdChecker()

    private fun minimalAppData(
        totalFiles: Int = 10,
        truckFactor: Int? = 3,
        orphanFiles: List<String> = emptyList(),
        knowledgeIslands: List<String> = emptyList(),
        totalAuthors: Int = 5,
        minorContributors: Int = 1,
        refactorCount: Int = 0,
        superviseCount: Int = 0,
    ): AppData {
        val files = (1..totalFiles).map { i ->
            AppFile(
                path = "src/File$i.kt",
                totalCommits = 3,
                absChurnAdded = 100,
                absChurnDeleted = 20,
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
                isOrphan = false,
                isKnowledgeIsland = false,
                healthClass = if (i <= refactorCount) "REFACTOR" else "OK",
            )
        }
        return AppData(
            metadata = AppMetadata(
                generatedAt = "2024-01-01T00:00:00Z",
                repoPath = "/fake/repo",
                headSha = "deadbeef",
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
            files = files,
            authors = emptyList(),
            truckFactor = AppTruckFactor(
                projectTruckFactor = truckFactor ?: 0,
                orphanFiles = orphanFiles,
                knowledgeIslands = knowledgeIslands,
            ),
            codeHealth = AppCodeHealth(
                repoHealthClass = if (refactorCount > 0) "REFACTOR" else "OK",
                refactorCount = refactorCount,
                superviseCount = superviseCount,
            ),
        )
    }

    @Test
    fun `healthy repo yields no violations and exit code 0`() {
        val data = minimalAppData(totalFiles = 10, truckFactor = 4, orphanFiles = emptyList())
        val result = checker.check(data, cfg)
        assertThat(result.violations).isEmpty()
        assertThat(result.passed).isTrue()
        assertThat(result.exitCode).isEqualTo(0)
    }

    @Test
    fun `truck factor below 2 yields FAIL violation`() {
        val data = minimalAppData(truckFactor = 1)
        val result = checker.check(data, cfg)
        assertThat(result.passed).isFalse()
        assertThat(result.violations.any { it.rule == "truck-factor-min" && it.severity == ThresholdSeverity.FAIL }).isTrue()
    }

    @Test
    fun `orphan ratio above 30 percent yields FAIL violation`() {
        val data = minimalAppData(
            totalFiles = 10,
            orphanFiles = (1..4).map { "src/Orphan$it.kt" },  // 40%
        )
        val result = checker.check(data, cfg)
        assertThat(result.violations.any { it.rule == "orphan-file-ratio" && it.severity == ThresholdSeverity.FAIL }).isTrue()
    }

    @Test
    fun `orphan ratio between 15 and 30 percent yields WARN violation`() {
        val data = minimalAppData(
            totalFiles = 10,
            orphanFiles = (1..2).map { "src/Orphan$it.kt" },  // 20%
        )
        val result = checker.check(data, cfg)
        assertThat(result.violations.any { it.rule == "orphan-file-ratio" && it.severity == ThresholdSeverity.WARN }).isTrue()
        assertThat(result.passed).isTrue()  // WARN only
    }

    @Test
    fun `refactor ratio above 40 percent yields FAIL violation`() {
        val data = minimalAppData(totalFiles = 10, refactorCount = 5)  // 50%
        val result = checker.check(data, cfg)
        assertThat(result.violations.any { it.rule == "health-refactor-ratio" && it.severity == ThresholdSeverity.FAIL }).isTrue()
    }

    @Test
    fun `multiple violations accumulate correctly`() {
        val data = minimalAppData(
            totalFiles = 10,
            truckFactor = 1,
            refactorCount = 5,
            orphanFiles = (1..4).map { "src/O$it.kt" },
        )
        val result = checker.check(data, cfg)
        assertThat(result.violations.size).isEqualTo(3)
        assertThat(result.passed).isFalse()
    }
}
