package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.fixtures.repositorySnapshot
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class CommitRhythmAnalyzerTest {

    private val cfg = GitlensConfig()
    private val analyzer = CommitRhythmAnalyzer()

    private fun ts(year: Int, month: Int, day: Int, hour: Int = 10, minute: Int = 0) =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC)

    @Test
    fun `empty snapshot returns zero ratios`() {
        val snap = repositorySnapshot { }
        val result = analyzer.analyze(snap, cfg)
        assertThat(result.nightRatio).isEqualTo(0.0)
        assertThat(result.weekendRatio).isEqualTo(0.0)
        assertThat(result.repoHistogram).isEmpty()
        assertThat(result.authorRhythms).isEmpty()
    }

    @Test
    fun `night commits detected correctly at hour 23 and 2`() {
        val snap = repositorySnapshot {
            author("NightOwl", "owl@example.com")
            commit("n1", "owl@example.com", timestamp = ts(2024, 3, 4, 23)) {
                modified("src/A.kt")
            }
            commit("n2", "owl@example.com", timestamp = ts(2024, 3, 5, 2)) {
                modified("src/A.kt")
            }
            commit("d1", "owl@example.com", timestamp = ts(2024, 3, 6, 10)) {
                modified("src/A.kt")
            }
            commit("d2", "owl@example.com", timestamp = ts(2024, 3, 7, 14)) {
                modified("src/A.kt")
            }
        }
        val result = analyzer.analyze(snap, cfg)
        assertThat(result.nightRatio > 0.4).isTrue()
        assertThat(result.nightRatio < 0.6).isTrue()
    }

    @Test
    fun `weekend commits detected for Saturday and Sunday`() {
        val snap = repositorySnapshot {
            author("Weekend Warrior", "ww@example.com")
            // 2024-03-02 is Saturday, 2024-03-03 is Sunday
            commit("sat", "ww@example.com", timestamp = ts(2024, 3, 2, 10)) {
                modified("src/A.kt")
            }
            commit("sun", "ww@example.com", timestamp = ts(2024, 3, 3, 11)) {
                modified("src/A.kt")
            }
            commit("mon", "ww@example.com", timestamp = ts(2024, 3, 4, 9)) {
                modified("src/A.kt")
            }
            commit("tue", "ww@example.com", timestamp = ts(2024, 3, 5, 9)) {
                modified("src/A.kt")
            }
        }
        val result = analyzer.analyze(snap, cfg)
        assertThat(result.weekendRatio).isEqualTo(0.5)
    }

    @Test
    fun `author rhythms are tracked separately`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            author("Bob", "bob@example.com")
            repeat(3) { i ->
                commit("a$i", "alice@example.com", timestamp = ts(2024, 1, i + 1, 9)) {
                    modified("src/A.kt")
                }
            }
            repeat(5) { i ->
                commit("b$i", "bob@example.com", timestamp = ts(2024, 1, i + 1, 22)) {
                    modified("src/B.kt")
                }
            }
        }
        val result = analyzer.analyze(snap, cfg)
        assertThat(result.authorRhythms.size).isEqualTo(2)

        val bobRhythm = result.authorRhythms.first { it.authorId.canonical == "bob@example.com" }
        assertThat(bobRhythm.nightCommits).isEqualTo(5)
        assertThat(bobRhythm.peakHour).isEqualTo(22)
    }
}
