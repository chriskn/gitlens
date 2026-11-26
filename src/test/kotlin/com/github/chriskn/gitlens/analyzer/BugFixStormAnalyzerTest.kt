package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.fixtures.epoch
import com.github.chriskn.gitlens.fixtures.repositorySnapshot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BugFixStormAnalyzerTest {

    private val cfg = GitlensConfig()
    private val msgAnalyzer = CommitMessageAnalyzer()
    private val analyzer = BugFixStormAnalyzer()

    @Test
    fun `empty snapshot yields no storms`() {
        val snap = repositorySnapshot { }
        val msgs = msgAnalyzer.analyze(snap, cfg)
        assertTrue(analyzer.analyze(snap, msgs, cfg).storms.isEmpty())
    }

    @Test
    fun `three fix commits within 30 days on same file constitutes a storm`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            commit("fix1", "alice@example.com", message = "fix: first",
                timestamp = epoch(2024, 3, 1)) {
                modified("src/Unstable.kt")
            }
            commit("fix2", "alice@example.com", message = "fix: second",
                timestamp = epoch(2024, 3, 10)) {
                modified("src/Unstable.kt")
            }
            commit("fix3", "alice@example.com", message = "fix: third",
                timestamp = epoch(2024, 3, 20)) {
                modified("src/Unstable.kt")
            }
        }
        val msgs = msgAnalyzer.analyze(snap, cfg)
        val result = analyzer.analyze(snap, msgs, cfg)

        val storm = result.storms.find { it.path == "src/Unstable.kt" }
        assertNotNull(storm)
        assertEquals(1, storm!!.stormCount)
        assertEquals(3, storm.totalFixCommits)
    }

    @Test
    fun `two fix commits are not enough for a storm`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            commit("fix1", "alice@example.com", message = "fix: one",
                timestamp = epoch(2024, 3, 1)) {
                modified("src/AlmostStorm.kt")
            }
            commit("fix2", "alice@example.com", message = "fix: two",
                timestamp = epoch(2024, 3, 5)) {
                modified("src/AlmostStorm.kt")
            }
        }
        val msgs = msgAnalyzer.analyze(snap, cfg)
        val result = analyzer.analyze(snap, msgs, cfg)

        assertTrue(result.storms.none { it.path == "src/AlmostStorm.kt" })
    }

    @Test
    fun `fix commits spread over more than 30 days do not form a storm`() {
        val snap = repositorySnapshot {
            author("Bob", "bob@example.com")
            commit("fix1", "bob@example.com", message = "fix: old",
                timestamp = epoch(2024, 1, 1)) {
                modified("src/Spread.kt")
            }
            commit("fix2", "bob@example.com", message = "fix: mid",
                timestamp = epoch(2024, 3, 1)) {
                modified("src/Spread.kt")
            }
            commit("fix3", "bob@example.com", message = "fix: new",
                timestamp = epoch(2024, 6, 1)) {
                modified("src/Spread.kt")
            }
        }
        val msgs = msgAnalyzer.analyze(snap, cfg)
        val result = analyzer.analyze(snap, msgs, cfg)

        assertTrue(result.storms.none { it.path == "src/Spread.kt" })
    }

    @Test
    fun `non-fix commits are not counted as storms`() {
        val snap = repositorySnapshot {
            author("Carol", "carol@example.com")
            repeat(5) { i ->
                commit("feat$i", "carol@example.com", message = "feat: feature $i",
                    timestamp = epoch(2024, 1, i + 1)) {
                    modified("src/Stable.kt")
                }
            }
        }
        val msgs = msgAnalyzer.analyze(snap, cfg)
        val result = analyzer.analyze(snap, msgs, cfg)

        assertTrue(result.storms.none { it.path == "src/Stable.kt" })
    }
}
