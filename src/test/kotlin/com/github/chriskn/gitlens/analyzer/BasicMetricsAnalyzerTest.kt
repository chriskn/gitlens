package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.fixtures.epoch
import com.github.chriskn.gitlens.fixtures.repositorySnapshot
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class BasicMetricsAnalyzerTest {

    private val cfg = GitlensConfig()
    private val analyzer = BasicMetricsAnalyzer()

    @Test
    fun `empty snapshot yields zero counts`() {
        val snap = repositorySnapshot { }
        val result = analyzer.analyze(snap, cfg)
        assertThat(result.totalCommits).isEqualTo(0)
        assertThat(result.fileMetrics).isEmpty()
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
        assertThat(fm.totalCommits).isEqualTo(2)
        assertThat(fm.absChurnAdded).isEqualTo(120)
        assertThat(fm.absChurnDeleted).isEqualTo(5)
        assertThat(fm.mtbcDays).isNotNull()
        assertThat(fm.mtbcDays!! > 100.0).describedAs("MTBC should be ~151 days").isTrue()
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
        assertThat(am.totalCommits).isEqualTo(2)
        assertThat(am.activeSpanDays).isNotNull()
        assertThat(am.activeSpanDays!!.toDouble() > 800.0).describedAs("span should be over 800 days").isTrue()
    }
}
