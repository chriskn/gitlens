package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.fixtures.epoch
import com.github.chriskn.gitlens.fixtures.repositorySnapshot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BasicMetricsAnalyzerTest {

    private val cfg = GitlensConfig()
    private val analyzer = BasicMetricsAnalyzer()

    @Test
    fun `empty snapshot yields zero counts`() {
        val snap = repositorySnapshot { }
        val result = analyzer.analyze(snap, cfg)
        assertEquals(0, result.totalCommits)
        assertTrue(result.fileMetrics.isEmpty())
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
        assertEquals(2, fm.totalCommits)
        assertEquals(120, fm.absChurnAdded)
        assertEquals(5, fm.absChurnDeleted)
        assertNotNull(fm.mtbcDays)
        assertTrue(fm.mtbcDays!! > 100.0, "MTBC should be ~151 days")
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
        assertEquals(2, am.totalCommits)
        assertNotNull(am.activeSpanDays)
        assertTrue(am.activeSpanDays!!.toDouble() > 800.0, "span should be over 800 days")
    }
}
