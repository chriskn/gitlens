package com.github.chriskn.gitlens.fixtures

import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test

class RepositorySnapshotBuilderTest {

    @Test
    fun `empty snapshot is valid`() {
        val snap = repositorySnapshot { }
        snap.commits shouldHaveSize 0
        snap.authors.isEmpty() shouldBe true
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

        snap.commits shouldHaveSize 1
        snap.authors.size shouldBe 1
        snap.blameEntries.size shouldBe 1

        val blame = snap.blameEntries["src/Main.kt"]!!
        blame.totalLines shouldBe 42
        blame.linesByAuthor.values.sum() shouldBe 42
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
        blame.totalLines shouldBe 95
        withClue("Alice owns 75 lines") {
            blame.linesByAuthor.entries.first { it.value == 75 } shouldNotBe null
        }
    }

    @Test
    fun `rename tracking`() {
        val snap = repositorySnapshot {
            author("Carol", "carol@example.com")
            commit("c1", "carol@example.com") { added("src/Old.kt") }
            commit("c2", "carol@example.com") { renamed("src/Old.kt", "src/New.kt") }
        }
        val renamedChange = snap.commits.last().changes.first()
        renamedChange.oldPath shouldBe "src/Old.kt"
        renamedChange.path shouldBe "src/New.kt"
    }
}
