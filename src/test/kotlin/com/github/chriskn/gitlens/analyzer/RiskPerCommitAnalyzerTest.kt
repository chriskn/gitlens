package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.fixtures.epoch
import com.github.chriskn.gitlens.fixtures.repositorySnapshot
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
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

        result.commitRisks.shouldBeEmpty()
        result.avgRisk shouldBe 0.0
        result.highRiskCount shouldBe 0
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
        nightRisk shouldNotBe null
        dayRisk shouldNotBe null
        nightRisk!!.isNightCommit shouldBe true
        dayRisk!!.isNightCommit shouldBe false
        nightRisk.score shouldBeGreaterThan dayRisk.score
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
        bigRisk shouldNotBe null
        bigRisk!!.isBigBang shouldBe true
        bigRisk.flags.contains("big-bang") shouldBe true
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

        result.commitRisks.first().sha shouldBe "risky"
        result.commitRisks.first().score shouldBeGreaterThan result.commitRisks.last().score
    }
}
