package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.fixtures.epoch
import com.github.chriskn.gitlens.fixtures.repositorySnapshot
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.ints.shouldBeLessThan as intShouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class HotspotAnalyzerTest {

    private val cfg = GitlensConfig()
    private val basicAnalyzer = BasicMetricsAnalyzer()
    private val analyzer = HotspotAnalyzer()

    @Test
    fun `empty snapshot yields empty hotspots`() {
        val snap = repositorySnapshot { }
        val basic = basicAnalyzer.analyze(snap, cfg)
        val result = analyzer.analyze(snap, basic, cfg)
        result.hotspots.shouldBeEmpty()
    }

    @Test
    fun `single heavily-touched file scores higher than lightly-touched file`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            repeat(10) { i ->
                commit("hot$i", "alice@example.com", timestamp = epoch(2024, 1, i + 1)) {
                    modified("src/Hot.kt", linesAdded = 5, linesDeleted = 3)
                }
            }
            commit("cold1", "alice@example.com", timestamp = epoch(2024, 1, 1)) {
                modified("src/Cold.kt", linesAdded = 2, linesDeleted = 1)
            }
            blame("src/Hot.kt") { lines("alice@example.com", 200) }
            blame("src/Cold.kt") { lines("alice@example.com", 50) }
        }
        val basic = basicAnalyzer.analyze(snap, cfg)
        val result = analyzer.analyze(snap, basic, cfg)

        val hotIdx = result.hotspots.indexOfFirst { it.path == "src/Hot.kt" }
        val coldIdx = result.hotspots.indexOfFirst { it.path == "src/Cold.kt" }
        hotIdx shouldBe 0
        hotIdx intShouldBeLessThan coldIdx
        result.hotspots[hotIdx].score shouldBeGreaterThan result.hotspots[coldIdx].score
    }

    @Test
    fun `binary files are excluded from hotspots`() {
        val snap = repositorySnapshot {
            author("Bob", "bob@example.com")
            commit("b1", "bob@example.com") {
                binary("assets/logo.png")
            }
            commit("b2", "bob@example.com") {
                binary("assets/logo.png")
            }
        }
        val basic = basicAnalyzer.analyze(snap, cfg)
        val result = analyzer.analyze(snap, basic, cfg)

        result.hotspots.none { it.path == "assets/logo.png" } shouldBe true
    }

    @Test
    fun `recently-changed file scores higher than stale file with same revisions`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            repeat(5) { i ->
                commit("recent$i", "alice@example.com", timestamp = epoch(2024, 10, i + 1)) {
                    modified("src/Recent.kt", linesAdded = 5, linesDeleted = 2)
                }
            }
            repeat(5) { i ->
                commit("stale$i", "alice@example.com", timestamp = epoch(2020, 1, i + 1)) {
                    modified("src/Stale.kt", linesAdded = 5, linesDeleted = 2)
                }
            }
            blame("src/Recent.kt") { lines("alice@example.com", 100) }
            blame("src/Stale.kt") { lines("alice@example.com", 100) }
        }
        val basic = basicAnalyzer.analyze(snap, cfg)
        val result = analyzer.analyze(snap, basic, cfg)

        val recentScore = result.hotspots.first { it.path == "src/Recent.kt" }.score
        val staleScore = result.hotspots.first { it.path == "src/Stale.kt" }.score
        recentScore shouldBeGreaterThan staleScore
    }
}
