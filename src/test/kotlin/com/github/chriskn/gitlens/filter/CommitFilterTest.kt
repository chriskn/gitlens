package com.github.chriskn.gitlens.filter

import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.GitTime
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MessageFeatures
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

class CommitFilterTest {

    private fun change(path: String) = FileChange(path, null, ChangeType.MODIFIED, 1, 0, false)

    private fun commit(sha: String, ignored: Boolean, vararg paths: String) = HistoryCommit(
        sha,
        Identity("a", null),
        GitTime(Instant.parse("2026-01-01T00:00:00Z"), 0),
        GitTime(Instant.parse("2026-01-01T00:00:00Z"), 0),
        false,
        null,
        MessageFeatures(ignored, false, emptyList(), null, emptyList(), 3, false),
        paths.map { change(it) },
    )

    private fun filter(yaml: String? = null) = CommitFilter(SettingsLoader.load(yaml, "gitlens.yml"))

    @Test
    fun `an ignored commit is dropped and counted`() {
        val r = filter().apply(listOf(commit("c1", false, "src/main/A.java"), commit("c2", true, "src/main/B.java")))
        assertThat(r.commits.map { it.sha }).isEqualTo(listOf("c1"))
        assertThat(r.ignoredMessages).isEqualTo(1)
    }

    @Test
    fun `the default path filter removes test sources and generated code from the commit`() {
        val r = filter().apply(
            listOf(
                commit("c1", false, "src/main/A.java", "src/test/ATest.java", "api/generated/G.java", "build/out.class")
            )
        )
        assertThat(r.commits.single().changes.map { it.path }).isEqualTo(listOf("src/main/A.java"))
    }

    @Test
    fun `a commit that loses all its files stays as a commit`() {
        val r = filter().apply(listOf(commit("c1", false, "src/test/ATest.java")))
        assertThat(r.commits.size).isEqualTo(1)
        assertThat(r.commits.single().changes).isEmpty()
        assertThat(r.ignoredMessages).isEqualTo(0)
    }

    @Test
    fun `include paths narrow the files`() {
        val r = filter(
            "analysis:\n  includePaths: [module-a]\n"
        ).apply(listOf(commit("c1", false, "module-a/A.java", "module-b/B.java")))
        assertThat(r.commits.single().changes.map { it.path }).isEqualTo(listOf("module-a/A.java"))
    }

    @Test
    fun `no exclude paths keep every file`() {
        val r = filter("analysis:\n  excludePaths: []\n").apply(listOf(commit("c1", false, "src/test/ATest.java")))
        assertThat(r.commits.single().changes.size).isEqualTo(1)
    }

    @Test
    fun `the order of the commits is kept and nothing is changed for an empty input`() {
        assertThat(filter().apply(emptyList()).commits).isEmpty()
        val r = filter().apply(listOf(commit("c3", false), commit("c2", false), commit("c1", false)))
        assertThat(r.commits.map { it.sha }).isEqualTo(listOf("c3", "c2", "c1"))
    }
}
