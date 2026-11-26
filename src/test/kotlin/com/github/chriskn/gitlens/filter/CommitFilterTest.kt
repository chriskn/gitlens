package com.github.chriskn.gitlens.filter

import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MessageFeatures
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant

class CommitFilterTest {

    private fun change(path: String) = FileChange(path, null, ChangeType.MODIFIED, 1, 0, false)

    private fun commit(sha: String, ignored: Boolean, vararg paths: String) = HistoryCommit(
        sha, Identity("a", null), Instant.parse("2026-01-01T00:00:00Z"), 0, false, null,
        MessageFeatures(ignored, false, emptyList(), null, emptyList(), 3, false), paths.map { change(it) },
    )

    private fun filter(yaml: String? = null) = CommitFilter(SettingsLoader.load(yaml, "gitlens.yml"))

    @Test
    fun `an ignored commit is dropped and counted`() {
        val r = filter().apply(listOf(commit("c1", false, "src/main/A.java"), commit("c2", true, "src/main/B.java")))
        assertEquals(listOf("c1"), r.commits.map { it.sha })
        assertEquals(1, r.ignoredMessages)
    }

    @Test
    fun `the default path filter removes test sources and generated code from the commit`() {
        val r = filter().apply(listOf(commit("c1", false, "src/main/A.java", "src/test/ATest.java", "api/generated/G.java", "build/out.class")))
        assertEquals(listOf("src/main/A.java"), r.commits.single().changes.map { it.path })
    }

    @Test
    fun `a commit that loses all its files stays as a commit`() {
        val r = filter().apply(listOf(commit("c1", false, "src/test/ATest.java")))
        assertEquals(1, r.commits.size)
        assertTrue(r.commits.single().changes.isEmpty())
        assertEquals(0, r.ignoredMessages)
    }

    @Test
    fun `include paths narrow the files`() {
        val r = filter("analysis:\n  includePaths: [module-a]\n").apply(listOf(commit("c1", false, "module-a/A.java", "module-b/B.java")))
        assertEquals(listOf("module-a/A.java"), r.commits.single().changes.map { it.path })
    }

    @Test
    fun `no exclude paths keep every file`() {
        val r = filter("analysis:\n  excludePaths: []\n").apply(listOf(commit("c1", false, "src/test/ATest.java")))
        assertEquals(1, r.commits.single().changes.size)
    }

    @Test
    fun `the order of the commits is kept and nothing is changed for an empty input`() {
        assertTrue(filter().apply(emptyList()).commits.isEmpty())
        val r = filter().apply(listOf(commit("c3", false), commit("c2", false), commit("c1", false)))
        assertEquals(listOf("c3", "c2", "c1"), r.commits.map { it.sha })
    }
}
