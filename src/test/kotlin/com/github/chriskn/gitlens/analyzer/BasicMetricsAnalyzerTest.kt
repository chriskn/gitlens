package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.fixtures.epoch
import com.github.chriskn.gitlens.fixtures.repositorySnapshot
import io.kotest.assertions.withClue
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test

class BasicMetricsAnalyzerTest {

    private val cfg = GitlensConfig()
    private val analyzer = BasicMetricsAnalyzer()

    @Test
    fun `empty snapshot yields zero counts`() {
        val snap = repositorySnapshot { }
        val result = analyzer.analyze(snap, cfg)
        result.totalCommits shouldBe 0
        result.fileMetrics.isEmpty() shouldBe true
    }

    @Test
    fun `single file metrics`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            commit("a1", "alice@example.com", timestamp = epoch(2023, 1, 1)) {
                added("src/Foo.kt", linesAdded = 100)
            }
            commit("a2", "alice@example.com", timestamp = epoch(2023, 6, 1)) {
                modified("src/Foo.kt", linesAdded = 20, linesDeleted = 5)
            }
        }
        val result = analyzer.analyze(snap, cfg)
        val fm = result.fileMetrics["src/Foo.kt"]!!
        fm.totalCommits shouldBe 2
        fm.absChurnAdded shouldBe 120
        fm.absChurnDeleted shouldBe 5
        fm.mtbcDays shouldNotBe null
        withClue("MTBC should be ~151 days") { fm.mtbcDays!! shouldBeGreaterThan 100.0 }
    }

    @Test
    fun `author lifecycle is tracked`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            commit("a1", "alice@example.com", timestamp = epoch(2022, 3, 15)) {
                added("src/A.kt")
            }
            commit("a2", "alice@example.com", timestamp = epoch(2024, 7, 1)) {
                modified("src/A.kt")
            }
        }
        val result = analyzer.analyze(snap, cfg)
        val am = result.authorMetrics.values.first()
        am.totalCommits shouldBe 2
        am.activeSpanDays shouldNotBe null
        withClue("span should be over 800 days") { am.activeSpanDays!!.toDouble() shouldBeGreaterThan 800.0 }
    }
}
