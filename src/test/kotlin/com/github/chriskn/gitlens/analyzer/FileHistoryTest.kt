package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.GitTime
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MessageFeatures
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

class FileHistoryTest {

    private val author = Identity("A", "a@example.org")

    private fun commit(sha: String, date: String, vararg changes: FileChange) = HistoryCommit(
        sha,
        author,
        GitTime(Instant.parse("${date}T10:00:00Z"), 0),
        GitTime(Instant.parse("${date}T10:00:00Z"), 0),
        false,
        null,
        MessageFeatures(false, false, emptyList(), null, emptyList(), 5, false),
        changes.toList(),
    )

    private fun added(path: String) = FileChange(path, null, ChangeType.ADDED, 10, 0, false)
    private fun modified(path: String) = FileChange(path, null, ChangeType.MODIFIED, 1, 0, false)
    private fun deleted(path: String) = FileChange(path, null, ChangeType.DELETED, 0, 5, false)
    private fun renamed(from: String, to: String) = FileChange(to, from, ChangeType.RENAMED, 0, 0, false)

    private fun shas(history: Map<String, List<Touch>>, path: String) = history.getValue(path).map { it.commit.sha }

    @Test
    fun `a rename moves the history to the new path`() {
        val commits = listOf(
            commit("c3", "2026-01-03", modified("New.java")),
            commit("c2", "2026-01-02", renamed("Old.java", "New.java")),
            commit("c1", "2026-01-01", added("Old.java")),
        )

        val history = FileHistory.build(commits, setOf("New.java"))

        assertThat(shas(history, "New.java")).containsExactly("c1", "c2", "c3")
    }

    @Test
    fun `a change of a path that a rename removed belongs to the renamed file`() {
        // The commits are listed newest first; c3 is on main and changes the path that c2 (a branch) renamed.
        val commits = listOf(
            commit("c4", "2026-01-04", modified("New.java")),
            commit("c3", "2026-01-03", modified("Old.java")),
            commit("c2", "2026-01-02", renamed("Old.java", "New.java")),
            commit("c1", "2026-01-01", added("Old.java")),
        )

        val history = FileHistory.build(commits, setOf("New.java"))

        assertThat(shas(history, "New.java")).containsExactly("c1", "c2", "c3", "c4")
    }

    @Test
    fun `a deletion of a path that a rename removed belongs to the renamed file`() {
        val commits = listOf(
            commit("c3", "2026-01-03", deleted("Old.java")),
            commit("c2", "2026-01-02", renamed("Old.java", "New.java")),
            commit("c1", "2026-01-01", added("Old.java")),
        )

        val history = FileHistory.build(commits, setOf("New.java"))

        assertThat(shas(history, "New.java")).containsExactly("c1", "c2", "c3")
    }

    @Test
    fun `a path that is added again after its rename is a new file`() {
        val commits = listOf(
            commit("c4", "2026-01-04", modified("Old.java")),
            commit("c3", "2026-01-03", added("Old.java")),
            commit("c2", "2026-01-02", renamed("Old.java", "New.java")),
            commit("c1", "2026-01-01", added("Old.java")),
        )

        val history = FileHistory.build(commits, setOf("New.java", "Old.java"))

        assertThat(shas(history, "New.java")).containsExactly("c1", "c2")
        assertThat(shas(history, "Old.java")).containsExactly("c3", "c4")
    }
}
