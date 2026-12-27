package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.GitTime
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MessageFeatures
import com.github.chriskn.gitlens.model.SourceFile
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate

/** The facts against values counted by hand. */
class FactsBuilderTest {

    private val ann = Identity("Ann", null)
    private val bob = Identity("Bob", null)

    private fun added(path: String, lines: Int = 10) = FileChange(path, null, ChangeType.ADDED, lines, 0, false)
    private fun modified(path: String, add: Int = 1, del: Int = 0) = FileChange(
        path,
        null,
        ChangeType.MODIFIED,
        add,
        del,
        false
    )
    private fun renamed(from: String, to: String) = FileChange(to, from, ChangeType.RENAMED, 0, 0, false)

    private fun commit(
        sha: String,
        date: String,
        author: Identity,
        vararg changes: FileChange,
        bugfix: Boolean = false,
        merge: Boolean = false
    ) = HistoryCommit(
        sha,
        author,
        GitTime(Instant.parse("${date}T10:00:00Z"), 0),
        GitTime(Instant.parse("${date}T10:00:00Z"), 0),
        merge,
        null,
        MessageFeatures(false, bugfix, emptyList(), null, emptyList(), 5, false),
        changes.toList(),
    )

    private fun file(path: String, pkg: String) = SourceFile(
        path,
        pkg,
        "$pkg.${path.substringAfterLast('/').substringBeforeLast('.')}",
        10
    )

    /** Newest first, like the reader delivers them. */
    private fun facts(
        commits: List<HistoryCommit>,
        files: List<SourceFile>,
        limit: Int = 50,
        others: Set<String> = emptySet()
    ) =
        FactsBuilder.build(
            files,
            FileHistory.build(commits, files.map { it.path }.toSet() + others),
            commits,
            SettingsLoader.load("filters:\n  maxFilesPerCommit: $limit\n", "gitlens.yml"),
            LocalDate.parse("2026-03-31")
        )

    @Test
    fun `a rename chain gives one commit per commit and the order of the first touch`() {
        val commits = listOf(
            commit("c4", "2026-03-04", ann, modified("B.java", 2, 1)),
            commit("c3", "2026-03-03", ann, renamed("A.java", "B.java")),
            commit("c2", "2026-03-02", bob, modified("A.java", 3, 0), bugfix = true),
            commit("c1", "2026-03-01", ann, added("A.java")),
        )
        val f = facts(commits, listOf(file("B.java", "p")))["B.java"]

        assertThat(f.commits.map { it.sha }).containsExactly("c1", "c2", "c3", "c4")
        assertThat(f.commitCount).isEqualTo(4)
        assertThat(f.linesAdded).isEqualTo(10 + 3 + 0 + 2)
        assertThat(f.linesDeleted).isEqualTo(1)
        assertThat(f.linesChurned).isEqualTo(16)
        assertThat(f.bugfixCommits).isEqualTo(1)
        assertThat(f.bugfixes.map { it.sha }).containsExactly("c2")
        assertThat(f.bugfixRatio).isEqualTo(0.25)
        assertThat(f.daysSinceFirstCommit).isEqualTo(30)
        assertThat(f.daysSinceLastChange).isEqualTo(27)
        assertThat(f.firstChange).isEqualTo(LocalDate.parse("2026-03-01"))
        assertThat(f.lastChange).isEqualTo(LocalDate.parse("2026-03-04"))
        assertThat(
            f.changeDates
        ).containsExactly(
            LocalDate.parse("2026-03-01"),
            LocalDate.parse("2026-03-02"),
            LocalDate.parse("2026-03-03"),
            LocalDate.parse("2026-03-04")
        )
        assertThat(f.authors.mainAuthor).isEqualTo(ann)
        assertThat(f.authors.distinctAuthors).isEqualTo(2)
        assertThat(f.authors.ownershipRatio).isEqualTo(0.75)
    }

    @Test
    fun `a commit that touches the file twice is one commit but both touches count their lines`() {
        val commits = listOf(
            commit("c2", "2026-03-02", bob, modified("A.java", 2, 0), modified("A.java", 3, 1)),
            commit("c1", "2026-03-01", ann, added("A.java", 4)),
        )
        val f = facts(commits, listOf(file("A.java", "p")))["A.java"]

        assertThat(f.commitCount).isEqualTo(2)
        assertThat(f.linesAdded).isEqualTo(4 + 2 + 3)
        assertThat(f.linesChurned).isEqualTo(4 + 2 + 3 + 1)
    }

    @Test
    fun `the chronological commits are ordered by time and then sha`() {
        val commits = listOf(
            commit("b", "2026-03-02", ann, modified("A.java")),
            commit("a", "2026-03-02", bob, modified("A.java")),
            commit("c", "2026-03-01", ann, added("A.java")),
        )
        val f = facts(commits, listOf(file("A.java", "p")))["A.java"]

        assertThat(f.commitsChronological.map { it.sha }).containsExactly("c", "a", "b")
    }

    @Test
    fun `the coupling commits leave out commits with more files than the limit but the commits of the file stay`() {
        val commits = listOf(
            commit("big", "2026-03-03", ann, modified("A.java"), modified("B.java"), modified("C.java")),
            commit("small", "2026-03-02", ann, modified("A.java"), modified("B.java")),
            commit("c1", "2026-03-01", ann, added("A.java")),
        )
        val f = facts(commits, listOf(file("A.java", "p")), limit = 2)["A.java"]

        assertThat(f.couplingCommits).containsExactlyInAnyOrder("small", "c1")
        assertThat(f.commitCount).isEqualTo(3)
    }

    @Test
    fun `a package counts the union of the commits of its classes, not the sum`() {
        val commits = listOf(
            commit("c3", "2026-03-03", bob, modified("A.java", 1, 1), bugfix = true),
            commit("c2", "2026-03-02", ann, modified("A.java", 2, 0), modified("B.java", 5, 0), bugfix = true),
            commit("c1", "2026-03-01", ann, added("A.java", 4), added("B.java", 6)),
        )
        val facts = facts(commits, listOf(file("A.java", "p"), file("B.java", "p"), file("C.java", "q")))
        val p = facts.packages.single { it.packageName == "p" }

        assertThat(facts["A.java"].commitCount + facts["B.java"].commitCount).isEqualTo(5)
        assertThat(p.commitCount).isEqualTo(3)
        assertThat(p.classCount).isEqualTo(2)
        assertThat(p.bugfixCommits).isEqualTo(2)
        assertThat(p.linesChurned).isEqualTo((4 + 2 + 1 + 1) + (6 + 5))
        assertThat(p.authors.distinctAuthors).isEqualTo(2)
        assertThat(facts.packages.map { it.packageName }).containsExactly("p", "q")
    }

    @Test
    fun `a commit has its lines, its marks and the classes it changed along a rename`() {
        val commits = listOf(
            commit("c3", "2026-03-07", ann, modified("B.java", 900, 200), bugfix = true),
            commit("c2", "2026-03-05", bob, renamed("A.java", "B.java"), modified("conf.yml", 1000)),
            commit("c1", "2026-03-04", ann, added("A.java")),
        )
        val facts = facts(commits, listOf(file("B.java", "p")))
        val bySha = facts.commits.associateBy { it.commit.sha }

        assertThat(facts.commits.map { it.commit.sha }).containsExactly("c3", "c2", "c1")
        assertThat(facts.commits.map { it.classes.map { cls -> cls.path } }).containsOnly(listOf("B.java"))
        assertThat(facts.commits.map { it.linesChanged }).containsExactly(1100L, 1000L, 10L)
        assertThat(facts.commits.filter { it.bigBang }).containsExactly(bySha.getValue("c3"))
        assertThat(facts.commits.filter { it.weekend }).containsExactly(bySha.getValue("c3"))
        assertThat(facts.commits.filter { it.bugfix }).containsExactly(bySha.getValue("c3"))
        assertThat(facts.commits.filter { it.lateNight || it.hasKey }).isEmpty()
        assertThat(facts.commitTotals.count).isEqualTo(3)
        assertThat(facts.commitTotals.bugfixCommits).isEqualTo(1)
    }

    @Test
    fun `a file without history has facts with no commits and the paths of other files are covered`() {
        val commits = listOf(commit("c1", "2026-03-01", ann, added("A.java"), added("conf.yml")))
        val facts = facts(commits, listOf(file("A.java", "p"), file("Empty.java", "p")), others = setOf("conf.yml"))

        assertThat(facts["Empty.java"].commitCount).isEqualTo(0)
        assertThat(facts["Empty.java"].firstChange).isNull()
        assertThat(facts["Empty.java"].bugfixRatio).isNull()
        assertThat(facts["Empty.java"].daysSinceLastChange).isNull()
        assertThat(facts["Empty.java"].authors.mainAuthor).isNull()
        assertThat(facts["conf.yml"].commitCount).isEqualTo(1)
        assertThat(facts["unknown"].commitCount).isEqualTo(0)
        assertThat(facts.paths).containsExactlyInAnyOrder("A.java", "Empty.java", "conf.yml")
    }
}
