package com.github.chriskn.gitlens.fixtures

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class RepositorySnapshotBuilderTest {

    @Test
    fun `empty snapshot is valid`() {
        val snap = repositorySnapshot { }
        assertThat(snap.commits.size).isEqualTo(0)
        assertThat(snap.authors).isEmpty()
    }

    @Test
    fun `single author single commit`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            commit("abc1", "alice@example.com", message = "feat: initial") {
                added("src/Main.kt", linesAdded = 42)
            }
            blame("src/Main.kt") {
                lines("alice@example.com", 42)
            }
        }

        assertThat(snap.commits.size).isEqualTo(1)
        assertThat(snap.authors.size).isEqualTo(1)
        assertThat(snap.blameEntries.size).isEqualTo(1)

        val blame = snap.blameEntries["src/Main.kt"]!!
        assertThat(blame.totalLines).isEqualTo(42)
        assertThat(blame.linesByAuthor.values.sum()).isEqualTo(42)
    }

    @Test
    fun `two authors with blame ownership`() {
        val snap = repositorySnapshot {
            author("Alice", "alice@example.com")
            author("Bob", "bob@example.com")
            commit("a1", "alice@example.com") { added("src/Foo.kt", linesAdded = 80) }
            commit("b1", "bob@example.com") { modified("src/Foo.kt", linesAdded = 20, linesDeleted = 5) }
            blame("src/Foo.kt") {
                lines("alice@example.com", 75)
                lines("bob@example.com", 20)
            }
        }

        val blame = snap.blameEntries["src/Foo.kt"]!!
        assertThat(blame.totalLines).isEqualTo(95)
        assertThat(blame.linesByAuthor.entries.first { it.value == 75 }).describedAs("Alice owns 75 lines").isNotNull()
    }

    @Test
    fun `rename tracking`() {
        val snap = repositorySnapshot {
            author("Carol", "carol@example.com")
            commit("c1", "carol@example.com") { added("src/Old.kt") }
            commit("c2", "carol@example.com") { renamed("src/Old.kt", "src/New.kt") }
        }
        val renamedChange = snap.commits.last().changes.first()
        assertThat(renamedChange.oldPath).isEqualTo("src/Old.kt")
        assertThat(renamedChange.path).isEqualTo("src/New.kt")
    }
}
