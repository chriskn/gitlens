package com.github.chriskn.gitlens.fixtures

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RepositorySnapshotBuilderTest {

    @Test
    fun `empty snapshot is valid`() {
        val snap = repositorySnapshot { }
        assertEquals(0, snap.commits.size)
        assertTrue(snap.authors.isEmpty())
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

        assertEquals(1, snap.commits.size)
        assertEquals(1, snap.authors.size)
        assertEquals(1, snap.blameEntries.size)

        val blame = snap.blameEntries["src/Main.kt"]!!
        assertEquals(42, blame.totalLines)
        assertEquals(42, blame.linesByAuthor.values.sum())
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
        assertEquals(95, blame.totalLines)
        assertNotNull(blame.linesByAuthor.entries.first { it.value == 75 }, "Alice owns 75 lines")
    }

    @Test
    fun `rename tracking`() {
        val snap = repositorySnapshot {
            author("Carol", "carol@example.com")
            commit("c1", "carol@example.com") { added("src/Old.kt") }
            commit("c2", "carol@example.com") { renamed("src/Old.kt", "src/New.kt") }
        }
        val renamedChange = snap.commits.last().changes.first()
        assertEquals("src/Old.kt", renamedChange.oldPath)
        assertEquals("src/New.kt", renamedChange.path)
    }
}
