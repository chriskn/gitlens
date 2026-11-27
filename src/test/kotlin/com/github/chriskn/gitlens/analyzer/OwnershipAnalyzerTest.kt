package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.fixtures.repositorySnapshot
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class OwnershipAnalyzerTest {

    private val cfg = GitlensConfig()
    private val analyzer = OwnershipAnalyzer()

    @Test
    fun `single author owns file entirely`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            commit("a1", "alice@example.com") { added("src/Foo.kt", linesAdded = 100) }
            blame("src/Foo.kt") { lines("alice@example.com", 100) }
        }
        val result = analyzer.analyze(snap, cfg)
        val own = result.fileOwnership["src/Foo.kt"]!!
        assertThat(own.mainAuthor).isNotNull()
        assertThat(own.majorContributors.size).isEqualTo(1)
        assertThat(own.minorContributorCount).isEqualTo(0)
        assertThat(own.fragmentation < 0.01).isTrue()  // single author = no fragmentation
    }

    @Test
    fun `two authors with minor contributor`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            author("Bob", "bob@example.com")
            // Alice: 97 lines, Bob: 3 lines (3% = minor)
            commit("a1", "alice@example.com") { added("src/Foo.kt", linesAdded = 97) }
            commit("b1", "bob@example.com") { modified("src/Foo.kt", linesAdded = 3, linesDeleted = 0) }
            blame("src/Foo.kt") {
                lines("alice@example.com", 97)
                lines("bob@example.com", 3)
            }
        }
        val result = analyzer.analyze(snap, cfg)
        val own = result.fileOwnership["src/Foo.kt"]!!
        assertThat(own.majorContributors.size).isEqualTo(1)   // only Alice (97% >= 5%)
        assertThat(own.minorContributorCount).isEqualTo(1)    // Bob (3% < 5%)
        assertThat(result.minorContributorCountRepo).isEqualTo(1)
    }

    @Test
    fun `fragmentation increases with more equal authors`() {
        val snap = repositorySnapshot {
            author("A", "a@x.com"); author("B", "b@x.com"); author("C", "c@x.com")
            commit("c1", "a@x.com") { added("src/F.kt", linesAdded = 30) }
            commit("c2", "b@x.com") { modified("src/F.kt", linesAdded = 30) }
            commit("c3", "c@x.com") { modified("src/F.kt", linesAdded = 30) }
            blame("src/F.kt") {
                lines("a@x.com", 30); lines("b@x.com", 30); lines("c@x.com", 30)
            }
        }
        val result = analyzer.analyze(snap, cfg)
        val own = result.fileOwnership["src/F.kt"]!!
        assertThat(own.fragmentation > 0.9).isTrue()  // near-equal split = high entropy
    }

    @Test
    fun `DoA formula gives first author an advantage`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            author("Bob", "bob@example.com")
            commit("a1", "alice@example.com") { added("src/Foo.kt", linesAdded = 50) }
            commit("b1", "bob@example.com") { modified("src/Foo.kt", linesAdded = 5, linesDeleted = 2) }
            blame("src/Foo.kt") {
                lines("alice@example.com", 50); lines("bob@example.com", 5)
            }
        }
        val result = analyzer.analyze(snap, cfg)
        val own = result.fileOwnership["src/Foo.kt"]!!
        // Alice made the first commit (FA=1) — should have higher DoA
        val aliceId = own.doaByAuthor.keys.first { it.canonical.contains("alice") }
        val bobId = own.doaByAuthor.keys.first { it.canonical.contains("bob") }
        assertThat(own.doaByAuthor[aliceId]!! > own.doaByAuthor[bobId]!!).isTrue()
    }
}
