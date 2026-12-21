package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.model.AuthorStats
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.GitTime
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MessageFeatures
import com.github.chriskn.gitlens.model.SourceFile
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate

class ClassAndPackageMetricsTest {

    private val ann = Identity("Ann", null)
    private val bob = Identity("Bob", null)
    private val cy = Identity("Cy", null)
    private val settings = SettingsLoader.defaults()

    private fun added(path: String, lines: Int = 10) = FileChange(path, null, ChangeType.ADDED, lines, 0, false)
    private fun modified(path: String, add: Int = 1, del: Int = 0) = FileChange(
        path,
        null,
        ChangeType.MODIFIED,
        add,
        del,
        false
    )
    private fun renamed(from: String, to: String, add: Int = 0, del: Int = 0) = FileChange(
        to,
        from,
        ChangeType.RENAMED,
        add,
        del,
        false
    )
    private fun deleted(path: String, del: Int = 5) = FileChange(path, null, ChangeType.DELETED, 0, del, false)

    private fun commit(
        sha: String,
        date: String,
        author: Identity,
        vararg changes: FileChange,
        bugfix: Boolean = false
    ) = HistoryCommit(
        sha,
        author,
        GitTime(Instant.parse("${date}T10:00:00Z"), 0),
        GitTime(Instant.parse("${date}T10:00:00Z"), 0),
        false,
        null,
        MessageFeatures(false, bugfix, emptyList(), null, emptyList(), 5, false),
        changes.toList(),
    )

    private fun file(path: String, pkg: String = "p") = SourceFile(
        path,
        pkg,
        "$pkg.${path.substringAfterLast('/').substringBeforeLast('.')}",
        10
    )

    private fun facts(commits: List<HistoryCommit>, files: List<SourceFile>) =
        FactsBuilder.build(
            files,
            FileHistory.build(commits, files.map { it.path }.toSet()),
            settings.filters.maxFilesPerCommit,
            emptyList()
        )

    /** Newest first, like the reader delivers them. */
    private fun classes(
        commits: List<HistoryCommit>,
        files: List<SourceFile>,
        end: String = "2026-03-31",
        yaml: String? = null
    ) =
        ClassMetricsAnalyzer(
            SettingsLoader.load(yaml, "gitlens.yml"),
            commits,
            LocalDate.parse(end)
        ).analyze(files, facts(commits, files))

    private fun packages(commits: List<HistoryCommit>, files: List<SourceFile>) =
        PackageMetricsAnalyzer().analyze(facts(commits, files))

    // ------------------------------------------------------------------ the rename chain

    @Test
    fun `the history follows a file across a rename`() {
        val commits = listOf(
            commit("c4", "2026-03-04", ann, modified("B.java")),
            commit("c3", "2026-03-03", ann, renamed("A.java", "B.java")),
            commit("c2", "2026-03-02", bob, modified("A.java")),
            commit("c1", "2026-03-01", ann, added("A.java")),
        )
        val row = classes(commits, listOf(file("B.java"))).single()
        assertThat(row.commitCountTotal).isEqualTo(4)
        assertThat(row.linesAdded).isEqualTo(10 + 1 + 1)
    }

    @Test
    fun `a chain of renames is followed to the first name`() {
        val commits = listOf(
            commit("c3", "2026-03-03", ann, renamed("B.java", "C.java")),
            commit("c2", "2026-03-02", ann, renamed("A.java", "B.java")),
            commit("c1", "2026-03-01", ann, added("A.java")),
        )
        assertThat(classes(commits, listOf(file("C.java"))).single().commitCountTotal).isEqualTo(3)
    }

    @Test
    fun `a rename before since is not seen and the chain starts at the period`() {
        // The period starts after the add and the first modification; the first change it sees is the rename.
        val commits = listOf(
            commit("c4", "2026-03-04", ann, modified("B.java")),
            commit("c3", "2026-03-03", ann, renamed("A.java", "B.java")),
        )
        assertThat(classes(commits, listOf(file("B.java"))).single().commitCountTotal).isEqualTo(2)
    }

    @Test
    fun `a file that is deleted and added again is a new file`() {
        val commits = listOf(
            commit("c3", "2026-03-03", ann, modified("A.java")),
            commit("c2", "2026-03-02", bob, added("A.java")),
            commit("c1", "2026-03-01", cy, added("A.java")),
        )
        // c1 added it, c2 added it again without a delete in between (a new file); only c2 and c3 belong to the file at
        // the tip.
        val row = classes(commits, listOf(file("A.java"))).single()
        assertThat(row.commitCountTotal).isEqualTo(2)
        assertThat(row.mainAuthor).isEqualTo("Ann")
    }

    @Test
    fun `a deletion ends the file and the same path later starts a new one`() {
        val commits = listOf(
            commit("c4", "2026-03-04", ann, added("A.java", 3)),
            commit("c3", "2026-03-03", bob, deleted("A.java")),
            commit("c2", "2026-03-02", bob, modified("A.java")),
            commit("c1", "2026-03-01", cy, added("A.java")),
        )
        val row = classes(commits, listOf(file("A.java"))).single()
        assertThat(row.commitCountTotal).isEqualTo(1)
        assertThat(row.linesAdded).isEqualTo(3)
    }

    @Test
    fun `a file that was not touched in the period has a row with zeros and no ratios`() {
        val row = classes(emptyList(), listOf(file("Old.java"))).single()
        assertThat(row.commitCountTotal).isEqualTo(0)
        assertThat(row.distinctAuthorsTotal).isEqualTo(0)
        assertThat(row.linesChurned).isEqualTo(0L)
        assertThat(row.bugfixRatio).isNull()
        assertThat(row.mainAuthor).isNull()
        assertThat(row.ownershipRatio).isNull()
        assertThat(row.classMajorityAuthors).isNull()
        assertThat(row.activeAuthorsRatio).isNull()
        assertThat(row.fractalValue).isNull()
        assertThat(row.daysSinceFirstCommit).isNull()
        assertThat(row.daysSinceLastChange).isNull()
    }

    // ------------------------------------------------------------------ the numbers

    @Test
    fun `lines, churn and commit counts add up`() {
        val commits = listOf(
            commit("c2", "2026-03-02", bob, modified("A.java", 4, 2)),
            commit("c1", "2026-03-01", ann, added("A.java", 10)),
        )
        val row = classes(commits, listOf(file("A.java"))).single()
        assertThat(row.linesAdded).isEqualTo(14L)
        assertThat(row.linesDeleted).isEqualTo(2L)
        assertThat(row.linesChurned).isEqualTo(16L)
        assertThat(row.commitCountTotal).isEqualTo(2)
        assertThat(row.commitCountWindow).isEqualTo(row.commitCountTotal)
        assertThat(row.distinctAuthorsWindow).isEqualTo(row.distinctAuthorsTotal)
    }

    @Test
    fun `bug fix commits and their share`() {
        val commits = listOf(
            commit("c3", "2026-03-03", ann, modified("A.java"), bugfix = true),
            commit("c2", "2026-03-02", ann, modified("A.java")),
            commit("c1", "2026-03-01", ann, added("A.java"), bugfix = true),
            commit("c0", "2026-02-28", ann, modified("Other.java"), bugfix = true),
        )
        val row = classes(commits, listOf(file("A.java"))).single()
        assertThat(row.bugfixCommitCount).isEqualTo(2)
        assertThat(row.bugfixRatio!!).isCloseTo(2.0 / 3.0, within(1e-9))
    }

    @Test
    fun `days count from the end of the period and not from the clock`() {
        val commits = listOf(
            commit("c2", "2026-03-01", ann, modified("A.java")),
            commit("c1", "2026-01-01", ann, added("A.java")),
        )
        val row = classes(commits, listOf(file("A.java")), end = "2026-03-31").single()
        assertThat(row.daysSinceFirstCommit).isEqualTo(89)
        assertThat(row.daysSinceLastChange).isEqualTo(30)
    }

    @Test
    fun `main author is the one with most commits, ties go to the name`() {
        val tie = listOf(
            commit("c2", "2026-03-02", bob, modified("A.java")),
            commit("c1", "2026-03-01", ann, added("A.java")),
        )
        assertThat(classes(tie, listOf(file("A.java"))).single().mainAuthor).isEqualTo("Ann")
        assertThat(classes(tie, listOf(file("A.java"))).single().ownershipRatio!!).isCloseTo(0.5, within(1e-9))
        val clear = listOf(commit("c3", "2026-03-03", bob, modified("A.java"))) + tie
        assertThat(classes(clear, listOf(file("A.java"))).single().mainAuthor).isEqualTo("Bob")
        assertThat(classes(clear, listOf(file("A.java"))).single().ownershipRatio!!).isCloseTo(2.0 / 3.0, within(1e-9))
    }

    @Test
    fun `the statistics do not depend on the order of the commits`() {
        val list = listOf(
            commit("c1", "2026-03-01", ann, modified("A.java")),
            commit("c2", "2026-03-02", bob, modified("A.java")),
            commit("c3", "2026-03-03", cy, modified("A.java")),
            commit("c4", "2026-03-04", bob, modified("A.java")),
            commit("c5", "2026-03-05", ann, modified("A.java")),
            commit("c6", "2026-03-06", cy, modified("A.java")),
        )
        val base = AuthorStats.of(list)
        repeat(5) { seed ->
            val other = AuthorStats.of(list.shuffled(java.util.Random(seed.toLong())))
            assertThat(other.mainAuthor).isEqualTo(base.mainAuthor)
            assertThat(other.authors).isEqualTo(base.authors)
            assertThat(other.majorityAuthors).isEqualTo(base.majorityAuthors)
        }
        assertThat(base.mainAuthor).isEqualTo(ann)
    }

    @Test
    fun `majority authors is the smallest group above half of the commits`() {
        fun majority(vararg counts: Int): Int? {
            var n = 0
            val authors = listOf(ann, bob, cy)
            val commits = ArrayList<HistoryCommit>()
            counts.forEachIndexed { i, c ->
                repeat(c) {
                    commits += commit("c${n++}", "2026-03-%02d".format(n), authors[i], modified("A.java"))
                }
            }
            return classes(
                commits.sortedByDescending { it.committed.instant },
                listOf(file("A.java"))
            ).single().classMajorityAuthors
        }
        assertThat(majority(3, 1, 1)).isEqualTo(1)
        assertThat(majority(2, 2, 1)).isEqualTo(2)
        assertThat(majority(1, 1)).isEqualTo(2)
        assertThat(majority(1)).isEqualTo(1)
        assertThat(majority(5, 5, 1)).isEqualTo(2)
    }

    @Test
    fun `fractal value is one minus the sum of the squared shares`() {
        fun fractal(vararg counts: Int): Double? {
            var n = 0
            val authors = listOf(ann, bob, cy)
            val commits = ArrayList<HistoryCommit>()
            counts.forEachIndexed { i, c ->
                repeat(c) {
                    commits += commit("c${n++}", "2026-03-%02d".format(n), authors[i], modified("A.java"))
                }
            }
            return classes(
                commits.sortedByDescending { it.committed.instant },
                listOf(file("A.java"))
            ).single().fractalValue
        }
        assertThat(fractal(4)!!).isCloseTo(0.0, within(1e-9))
        assertThat(fractal(2, 2)!!).isCloseTo(0.5, within(1e-9))
        assertThat(fractal(3, 1, 1)!!).isCloseTo(0.56, within(1e-9))
    }

    // ------------------------------------------------------------------ active authors

    @Test
    fun `an author is active if they committed within the period before the end, anywhere in the repository`() {
        val commits = listOf(
            commit("c4", "2026-03-31", cy, modified("Elsewhere.java")),
            commit("c3", "2026-02-01", bob, modified("A.java")),
            commit("c2", "2025-06-01", ann, added("A.java")),
        )
        // Period 2m from 2026-03-31: since 2026-01-31. Bob committed on 2026-02-01 (active), Ann in 2025 (not), Cy is
        // no author of A.
        val row = classes(commits, listOf(file("A.java")), end = "2026-03-31").single()
        assertThat(row.activeAuthorsRatio!!).isCloseTo(0.5, within(1e-9))
    }

    @Test
    fun `the first day of the active period still counts`() {
        val commits = listOf(
            commit("c2", "2026-01-31", bob, modified("A.java")),
            commit("c1", "2026-01-30", ann, added("A.java")),
        )
        // 2m before 2026-03-31 is 2026-01-31: Bob is active, Ann (one day earlier) is not.
        assertThat(
            classes(commits, listOf(file("A.java")), end = "2026-03-31").single().activeAuthorsRatio!!
        ).isCloseTo(0.5, within(1e-9))
    }

    @Test
    fun `the period is configurable and understands every unit`() {
        val commits = listOf(
            commit("c2", "2026-03-20", bob, modified("A.java")),
            commit("c1", "2026-03-01", ann, added("A.java")),
        )
        val end = "2026-03-31"
        fun ratio(period: String) = classes(
            commits,
            listOf(file("A.java")),
            end,
            "analysis:\n  activeAuthorPeriod: $period\n"
        ).single().activeAuthorsRatio!!
        assertThat(ratio("20t")).isCloseTo(0.5, within(1e-9))
        assertThat(ratio("5w")).isCloseTo(1.0, within(1e-9))
        assertThat(ratio("1m")).isCloseTo(1.0, within(1e-9))
        assertThat(ratio("1j")).isCloseTo(1.0, within(1e-9))
        assertThat(ratio("1w")).isCloseTo(0.0, within(1e-9))
    }

    @Test
    fun `nobody active gives zero, everybody active gives one`() {
        val old = listOf(commit("c1", "2020-01-01", ann, added("A.java")))
        assertThat(
            classes(old, listOf(file("A.java")), end = "2026-03-31").single().activeAuthorsRatio!!
        ).isCloseTo(0.0, within(1e-9))
        val recent = listOf(commit("c1", "2026-03-30", ann, added("A.java")))
        assertThat(
            classes(recent, listOf(file("A.java")), end = "2026-03-31").single().activeAuthorsRatio!!
        ).isCloseTo(1.0, within(1e-9))
    }

    // ------------------------------------------------------------------ packages

    @Test
    fun `a commit that changes several classes of a package is one commit of the package`() {
        val commits = listOf(
            commit("c2", "2026-03-02", bob, modified("A.java", 2, 1), modified("B.java", 3, 0), bugfix = true),
            commit("c1", "2026-03-01", ann, added("A.java", 10), added("B.java", 5)),
        )
        val p = packages(commits, listOf(file("A.java"), file("B.java"))).single()
        assertThat(p.packageName).isEqualTo("p")
        assertThat(p.classCount).isEqualTo(2)
        assertThat(p.packageCommitCount).isEqualTo(2)
        assertThat(p.packageChurnLines).isEqualTo(10L + 5 + 3 + 3)
        assertThat(p.packageBugfixCommits).isEqualTo(1)
        assertThat(p.packageDistinctAuthors).isEqualTo(2)
        assertThat(p.coChangedPackagesCount).isEqualTo(0)
    }

    @Test
    fun `package majority authors count commits, not files`() {
        // Ann has one commit that touches three classes, Bob has two commits that touch one class each: Bob has more
        // commits.
        val commits = listOf(
            commit("c3", "2026-03-03", bob, modified("A.java")),
            commit("c2", "2026-03-02", bob, modified("B.java")),
            commit("c1", "2026-03-01", ann, added("A.java"), added("B.java"), added("C.java")),
        )
        assertThat(
            packages(commits, listOf(file("A.java"), file("B.java"), file("C.java"))).single().packageMajorityAuthors
        ).isEqualTo(1)
    }

    @Test
    fun `classes are grouped by their package at the tip, with their whole history`() {
        val commits = listOf(
            commit("c2", "2026-03-02", ann, renamed("old/A.java", "new/A.java")),
            commit("c1", "2026-03-01", ann, added("old/A.java")),
        )
        val rows = packages(commits, listOf(file("new/A.java", "new.pkg")))
        assertThat(rows.single().packageName).isEqualTo("new.pkg")
        assertThat(rows.single().packageCommitCount).isEqualTo(2)
    }

    @Test
    fun `packages are listed with their class count even without commits`() {
        val rows = packages(emptyList(), listOf(file("a/A.java", "a"), file("a/B.java", "a"), file("b/C.java", "b")))
        assertThat(rows.associate { it.packageName to it.classCount }).isEqualTo(mapOf("a" to 2, "b" to 1))
        assertThat(rows.all { it.packageCommitCount == 0 && it.packageMajorityAuthors == null }).isTrue()
    }
}
