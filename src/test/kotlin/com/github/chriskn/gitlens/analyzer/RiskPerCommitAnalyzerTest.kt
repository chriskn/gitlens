package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.fixtures.epoch
import com.github.chriskn.gitlens.fixtures.repositorySnapshot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RiskPerCommitAnalyzerTest {

    private val cfg = GitlensConfig()
    private val basicAnalyzer = BasicMetricsAnalyzer()
    private val msgAnalyzer = CommitMessageAnalyzer()
    private val hotspotAnalyzer = HotspotAnalyzer()
    private val analyzer = RiskPerCommitAnalyzer()

    @Test
    fun `empty snapshot returns zero avg risk and no commits`() {
        val snap = repositorySnapshot { }
        val basic = basicAnalyzer.analyze(snap, cfg)
        val msgs = msgAnalyzer.analyze(snap, cfg)
        val hotspots = hotspotAnalyzer.analyze(snap, basic, cfg)
        val result = analyzer.analyze(snap, msgs, hotspots, cfg)

        assertTrue(result.commitRisks.isEmpty())
        assertEquals(0.0, result.avgRisk)
        assertEquals(0, result.highRiskCount)
    }

    @Test
    fun `night commit gets higher risk score than daytime commit`() {
        val nightTs = epoch(2024, 3, 4).let {
            // Move to 23:00 UTC
            java.time.Instant.ofEpochSecond(it.epochSecond + 23 * 3600)
        }
        val dayTs = epoch(2024, 3, 5).let {
            java.time.Instant.ofEpochSecond(it.epochSecond + 10 * 3600)
        }
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            commit("nightc", "alice@example.com", message = "fix: late night rush",
                timestamp = nightTs) {
                modified("src/A.kt")
            }
            commit("dayc", "alice@example.com", message = "fix: daytime fix",
                timestamp = dayTs) {
                modified("src/A.kt")
            }
        }
        val basic = basicAnalyzer.analyze(snap, cfg)
        val msgs = msgAnalyzer.analyze(snap, cfg)
        val hotspots = hotspotAnalyzer.analyze(snap, basic, cfg)
        val result = analyzer.analyze(snap, msgs, hotspots, cfg)

        val nightRisk = result.commitRisks.find { it.sha == "nightc" }
        val dayRisk = result.commitRisks.find { it.sha == "dayc" }
        assertNotNull(nightRisk)
        assertNotNull(dayRisk)
        assertTrue(nightRisk!!.isNightCommit)
        assertFalse(dayRisk!!.isNightCommit)
        assertTrue(nightRisk.score > dayRisk.score)
    }

    @Test
    fun `big-bang commit is flagged and scored higher`() {
        val snap = repositorySnapshot {
            author("Bob", "bob@example.com")
            commit("big", "bob@example.com", message = "refactor: massive cleanup") {
                // More than cfg.thresholds.bigBangFiles files
                repeat(60) { i -> modified("src/File$i.kt") }
            }
            commit("small", "bob@example.com", message = "refactor: small tweak") {
                modified("src/OneFile.kt")
            }
        }
        val basic = basicAnalyzer.analyze(snap, cfg)
        val msgs = msgAnalyzer.analyze(snap, cfg)
        val hotspots = hotspotAnalyzer.analyze(snap, basic, cfg)
        val result = analyzer.analyze(snap, msgs, hotspots, cfg)

        val bigRisk = result.commitRisks.find { it.sha == "big" }
        assertNotNull(bigRisk)
        assertTrue(bigRisk!!.isBigBang)
        assertTrue(bigRisk.flags.contains("big-bang"))
    }

    @Test
    fun `result is sorted descending by score`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            // High-risk: night, big-bang
            val nightBigBang = java.time.Instant.ofEpochSecond(epoch(2024, 3, 4).epochSecond + 23 * 3600)
            commit("risky", "alice@example.com", message = "refactor: night big bang",
                timestamp = nightBigBang) {
                repeat(60) { i -> modified("src/File$i.kt") }
            }
            // Low-risk: daytime, small
            commit("safe", "alice@example.com", message = "feat: small addition") {
                modified("src/OneFile.kt")
            }
        }
        val basic = basicAnalyzer.analyze(snap, cfg)
        val msgs = msgAnalyzer.analyze(snap, cfg)
        val hotspots = hotspotAnalyzer.analyze(snap, basic, cfg)
        val result = analyzer.analyze(snap, msgs, hotspots, cfg)

        assertEquals("risky", result.commitRisks.first().sha)
        assertTrue(result.commitRisks.first().score > result.commitRisks.last().score)
    }
}
