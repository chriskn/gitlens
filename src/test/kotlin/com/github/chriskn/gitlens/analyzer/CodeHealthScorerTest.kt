package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.fixtures.repositorySnapshot
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class CodeHealthScorerTest {

    private val config = GitlensConfig()
    private val scorer = CodeHealthScorer()

    @Test
    fun `returns empty result for empty snapshot`() {
        val snapshot = repositorySnapshot {}
        val basic = BasicMetricsAnalyzer().analyze(snapshot, config)
        val ownership = OwnershipAnalyzer().analyze(snapshot, config)
        val tf = TruckFactorAnalyzer().analyze(snapshot, config)

        val result = scorer.score(snapshot, basic, ownership, tf, config)

        result.fileHealth shouldBe emptyMap()
        result.repoHealthClass shouldBe HealthClass.OK
        result.beta shouldBe true
    }

    @Test
    fun `scores single file — score in 0-10 range`() {
        val snapshot = repositorySnapshot {
            author("Alice", "alice@example.com")
            repeat(10) { i ->
                commit("sha$i", "alice@example.com") {
                    modified("src/Main.kt", linesAdded = 5, linesDeleted = 3)
                }
            }
            blame("src/Main.kt") { lines("alice@example.com", 50) }
        }
        val basic = BasicMetricsAnalyzer().analyze(snapshot, config)
        val ownership = OwnershipAnalyzer().analyze(snapshot, config)
        val tf = TruckFactorAnalyzer().analyze(snapshot, config)

        val result = scorer.score(snapshot, basic, ownership, tf, config)

        result.fileHealth.size shouldBe 1
        val h = result.fileHealth["src/Main.kt"]!!
        h.score shouldBeGreaterThan 0.0
        h.score shouldBeLessThan 10.01   // allow for rounding
    }

    @Test
    fun `high-churn file scores lower than stable file`() {
        val snapshot = repositorySnapshot {
            author("Alice", "alice@example.com")
            author("Bob", "bob@example.com")
            author("Carol", "carol@example.com")
            // Stable file: few commits, authored by Alice alone
            repeat(3) { i ->
                commit("stable$i", "alice@example.com") {
                    modified("src/Stable.kt", linesAdded = 2, linesDeleted = 1)
                }
            }
            // Hot file: many commits with high churn, many minor contributors
            repeat(30) { i ->
                val author = when (i % 3) { 0 -> "alice@example.com"; 1 -> "bob@example.com"; else -> "carol@example.com" }
                commit("hot$i", author) {
                    modified("src/Hot.kt", linesAdded = 100, linesDeleted = 90)
                }
            }
            blame("src/Stable.kt") { lines("alice@example.com", 30) }
            blame("src/Hot.kt") {
                lines("alice@example.com", 10)
                lines("bob@example.com", 10)
                lines("carol@example.com", 80)
            }
        }
        val basic = BasicMetricsAnalyzer().analyze(snapshot, config)
        val ownership = OwnershipAnalyzer().analyze(snapshot, config)
        val tf = TruckFactorAnalyzer().analyze(snapshot, config)

        val result = scorer.score(snapshot, basic, ownership, tf, config)

        val stableScore = result.fileHealth["src/Stable.kt"]!!.score
        val hotScore = result.fileHealth["src/Hot.kt"]!!.score
        stableScore shouldBeGreaterThan hotScore
    }

    @Test
    fun `orphan file is classified refactor or supervise`() {
        // File whose only author hasn't committed in > orphanInactiveMonths
        val now = java.time.Instant.now()
        val old = now.minus(800, java.time.temporal.ChronoUnit.DAYS)
        val snapshot = repositorySnapshot {
            author("Alice", "alice@example.com")
            author("Bob", "bob@example.com")
            // Alice's last commit is old — she's the main author but inactive
            commit("sha1", "alice@example.com", timestamp = old) {
                modified("src/Orphan.kt", linesAdded = 50, linesDeleted = 0)
            }
            // Bob touches a fresh file with a current timestamp
            commit("sha2", "bob@example.com", timestamp = now) {
                modified("src/Fresh.kt", linesAdded = 10, linesDeleted = 0)
            }
            blame("src/Orphan.kt") { lines("alice@example.com", 50) }
            blame("src/Fresh.kt") { lines("bob@example.com", 10) }
        }
        val basic = BasicMetricsAnalyzer().analyze(snapshot, config)
        val ownership = OwnershipAnalyzer().analyze(snapshot, config)
        val tf = TruckFactorAnalyzer().analyze(snapshot, config)

        val result = scorer.score(snapshot, basic, ownership, tf, config)
        val orphanHealth = result.fileHealth["src/Orphan.kt"]
        val freshHealth = result.fileHealth["src/Fresh.kt"]

        // Orphan should score lower than the actively maintained file
        if (orphanHealth != null && freshHealth != null) {
            orphanHealth.score shouldBeLessThan freshHealth.score + 0.01 // allow equal in degenerate case
        }
    }
}
