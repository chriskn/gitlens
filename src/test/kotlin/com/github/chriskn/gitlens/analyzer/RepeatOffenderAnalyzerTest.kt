package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.fixtures.repositorySnapshot
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test

class RepeatOffenderAnalyzerTest {

    private val cfg = GitlensConfig()
    private val msgAnalyzer = CommitMessageAnalyzer()
    private val analyzer = RepeatOffenderAnalyzer()

    @Test
    fun `empty snapshot yields no offenders`() {
        val snap = repositorySnapshot { }
        val msgs = msgAnalyzer.analyze(snap, cfg)
        analyzer.analyze(snap, msgs, cfg).offenders.shouldBeEmpty()
    }

    @Test
    fun `file with mostly fix commits is a repeat offender`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            commit("feat1", "alice@example.com", message = "feat: initial") {
                modified("src/Buggy.kt")
                modified("src/Other.kt")
            }
            commit("fix1", "alice@example.com", message = "fix: crash on null") {
                modified("src/Buggy.kt")
            }
            commit("fix2", "alice@example.com", message = "fix: edge case") {
                modified("src/Buggy.kt")
            }
            commit("fix3", "alice@example.com", message = "fix: another edge") {
                modified("src/Buggy.kt")
            }
        }
        val msgs = msgAnalyzer.analyze(snap, cfg)
        val result = analyzer.analyze(snap, msgs, cfg)

        val offender = result.offenders.find { it.path == "src/Buggy.kt" }
        offender shouldNotBe null
        offender!!.fixCommits shouldBe 3
        offender.fixRatio shouldBeGreaterThan 0.5
    }

    @Test
    fun `file touched fewer than minTotalCommits is excluded`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            commit("fix1", "alice@example.com", message = "fix: something") {
                modified("src/Rare.kt")
            }
            commit("fix2", "alice@example.com", message = "fix: something else") {
                modified("src/Rare.kt")
            }
        }
        val msgs = msgAnalyzer.analyze(snap, cfg)
        val result = analyzer.analyze(snap, msgs, cfg)

        result.offenders.none { it.path == "src/Rare.kt" } shouldBe true
    }

    @Test
    fun `file with no fix commits is not an offender`() {
        val snap = repositorySnapshot {
            author("Bob", "bob@example.com")
            commit("feat1", "bob@example.com", message = "feat: add feature") {
                modified("src/Clean.kt")
            }
            commit("refactor1", "bob@example.com", message = "refactor: cleanup") {
                modified("src/Clean.kt")
            }
            commit("docs1", "bob@example.com", message = "docs: update") {
                modified("src/Clean.kt")
            }
            commit("feat2", "bob@example.com", message = "feat: extend") {
                modified("src/Clean.kt")
            }
        }
        val msgs = msgAnalyzer.analyze(snap, cfg)
        val result = analyzer.analyze(snap, msgs, cfg)

        result.offenders.none { it.path == "src/Clean.kt" } shouldBe true
    }

    @Test
    fun `results are sorted descending by fixCommits`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            // Most buggy: 5 fix commits
            repeat(5) { i ->
                commit("fix-buggy$i", "alice@example.com", message = "fix: issue $i") {
                    modified("src/MostBuggy.kt")
                }
            }
            commit("feat-buggy", "alice@example.com", message = "feat: add") {
                modified("src/MostBuggy.kt")
            }
            // Less buggy: 2 fix commits
            commit("fix-less1", "alice@example.com", message = "fix: minor") {
                modified("src/LessBuggy.kt")
            }
            commit("fix-less2", "alice@example.com", message = "fix: other") {
                modified("src/LessBuggy.kt")
            }
            repeat(2) { i ->
                commit("feat-less$i", "alice@example.com", message = "feat: $i") {
                    modified("src/LessBuggy.kt")
                }
            }
        }
        val msgs = msgAnalyzer.analyze(snap, cfg)
        val result = analyzer.analyze(snap, msgs, cfg)

        result.offenders.first().path shouldBe "src/MostBuggy.kt"
    }
}
