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
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import kotlin.math.ln

/** `churn_size`, `repeat_offenders` and `bugfix_storms` on small histories whose values were worked out by hand. */
class CodeInsightsTest {

    private val ann = Identity("Ann", null)
    private val end = LocalDate.parse("2026-03-31")
    private val settings = SettingsLoader.defaults()

    private fun file(name: String, loc: Int = 100) = SourceFile("$name.java", "p", "p.$name", loc)

    private var counter = 0
    private fun commit(file: String, date: LocalDate, bugfix: Boolean = false) = HistoryCommit(
        "sha${counter++}",
        ann,
        GitTime(Instant.parse("${date}T10:00:00Z"), 0),
        GitTime(Instant.parse("${date}T10:00:00Z"), 0),
        false,
        null,
        MessageFeatures(false, bugfix, emptyList(), null, emptyList(), 5, false),
        listOf(FileChange("$file.java", null, ChangeType.MODIFIED, 1, 0, false)),
    )

    private fun history(files: List<SourceFile>, commits: List<HistoryCommit>) =
        FactsBuilder.build(
            files,
            FileHistory.build(commits.sortedByDescending { it.committed.instant }, files.map { it.path }.toSet()),
            commits,
            settings,
            end
        )

    // ------------------------------------------------------------------ churn_size

    @Test
    fun `a file whose last change is one half life ago has half the score`() {
        val a = file("A", loc = 99)
        val last = end.minusDays(180)
        val commits = listOf(commit("A", last.minusDays(30)), commit("A", last.minusDays(10)), commit("A", last))
        val row = ChurnSizeInsight(settings, end).analyze(listOf(a), history(listOf(a), commits)).single()
        assertThat(row.commitCountTotal).isEqualTo(3)
        assertThat(row.daysSinceLastChange).isEqualTo(180)
        assertThat(row.churnSizeScore).isCloseTo(3 * ln(100.0) * 0.5, within(1e-9))
        assertThat(row.meanDaysBetweenChanges).isEqualTo(15.0)
        assertThat(row.stable).isFalse()
    }

    @Test
    fun `a file changed on the last day has the full score and a file without lines has none`() {
        val a = file("A", loc = 9)
        val empty = file("E", loc = 0)
        val commits = listOf(commit("A", end), commit("A", end.minusDays(1)), commit("E", end))
        val rows = ChurnSizeInsight(
            settings,
            end
        ).analyze(listOf(a, empty), history(listOf(a, empty), commits)).associateBy { it.classFqn }
        assertThat(rows.getValue("p.A").churnSizeScore).isCloseTo(2 * ln(10.0), within(1e-9))
        assertThat(rows.getValue("p.E").churnSizeScore).isEqualTo(0.0)
    }

    @Test
    fun `the mean gap decides stable and a single commit has no mean`() {
        val slow = file("Slow")
        val once = file("Once")
        val commits =
            listOf(
                commit("Slow", end.minusDays(400)),
                commit("Slow", end.minusDays(200)),
                commit("Once", end.minusDays(5))
            )
        val rows = ChurnSizeInsight(
            settings,
            end
        ).analyze(listOf(slow, once), history(listOf(slow, once), commits)).associateBy { it.classFqn }
        assertThat(rows.getValue("p.Slow").meanDaysBetweenChanges).isEqualTo(200.0)
        assertThat(rows.getValue("p.Slow").stable).isTrue()
        assertThat(rows.getValue("p.Once").meanDaysBetweenChanges).isNull()
        assertThat(rows.getValue("p.Once").stable).isFalse()
    }

    @Test
    fun `a file without commits keeps its row with score zero and no day count`() {
        val a = file("A")
        val row = ChurnSizeInsight(settings, end).analyze(listOf(a), history(listOf(a), emptyList())).single()
        assertThat(row.commitCountTotal).isEqualTo(0)
        assertThat(row.daysSinceLastChange).isNull()
        assertThat(row.churnSizeScore).isEqualTo(0.0)
    }

    @Test
    fun `the rank follows the score and ties are decided by name`() {
        val a = file("A")
        val b = file("B")
        val c = file("C")
        val commits = listOf(commit("A", end), commit("B", end), commit("B", end.minusDays(1)), commit("C", end))
        val rows = ChurnSizeInsight(
            settings,
            end
        ).analyze(listOf(a, b, c), history(listOf(a, b, c), commits)).associateBy { it.classFqn }
        assertThat(rows.getValue("p.B").churnSizeRank).isEqualTo(1)
        assertThat(rows.getValue("p.A").churnSizeRank).isEqualTo(2)
        assertThat(rows.getValue("p.C").churnSizeRank).isEqualTo(3)
    }

    // ------------------------------------------------------------------ repeat_offenders

    @Test
    fun `repeat offenders need enough commits and at least one fix`() {
        val a = file("A")
        val b = file("B")
        val c = file("C")
        val d = file("D")
        val commits = listOf(
            commit("A", end.minusDays(4), bugfix = true),
            commit("A", end.minusDays(3), bugfix = true),
            commit("A", end.minusDays(2)), commit("A", end.minusDays(1)),
            commit("B", end.minusDays(4), bugfix = true), commit("B", end.minusDays(3), bugfix = true),
            commit("C", end.minusDays(4)), commit("C", end.minusDays(3)), commit("C", end.minusDays(2)),
            commit("D", end.minusDays(4), bugfix = true),
            commit("D", end.minusDays(3), bugfix = true), commit("D", end.minusDays(2), bugfix = true),
        )
        val rows = RepeatOffendersInsight(
            settings
        ).analyze(listOf(a, b, c, d), history(listOf(a, b, c, d), commits)).associateBy { it.classFqn }
        assertThat(rows.keys).containsExactlyInAnyOrder("p.A", "p.D")
        assertThat(rows.getValue("p.D").repeatOffenderRank).isEqualTo(1)
        assertThat(rows.getValue("p.D").bugfixRatio).isEqualTo(1.0)
        assertThat(rows.getValue("p.A").repeatOffenderRank).isEqualTo(2)
        assertThat(rows.getValue("p.A").bugfixRatio).isEqualTo(0.5)
        assertThat(rows.getValue("p.A").commitCountTotal).isEqualTo(4)
    }

    @Test
    fun `min commits is read from the configuration`() {
        val a = file("A")
        val commits = listOf(commit("A", end.minusDays(2), bugfix = true), commit("A", end.minusDays(1), bugfix = true))
        val yaml = "insights:\n  repeatOffenders:\n    minCommits: 2\n"
        val rows = RepeatOffendersInsight(
            SettingsLoader.load(yaml, "gitlens.yml")
        ).analyze(listOf(a), history(listOf(a), commits))
        assertThat(rows).hasSize(1)
    }

    // ------------------------------------------------------------------ bugfix_storms

    @Test
    fun `three fixes inside the window are a storm, later fixes are not`() {
        val a = file("A")
        val day0 = end.minusDays(200)
        val commits = listOf(0L, 10L, 20L, 100L, 101L).map { commit("A", day0.plusDays(it), bugfix = true) }
        val row = BugfixStormsInsight(settings).analyze(listOf(a), history(listOf(a), commits)).single()
        assertThat(row.stormCount).isEqualTo(1)
        assertThat(row.bugfixCommitCount).isEqualTo(5)
        assertThat(row.firstStormStart).isEqualTo(day0)
        assertThat(row.lastStormEnd).isEqualTo(day0.plusDays(20))
    }

    @Test
    fun `fixes spread wider than the window are no storm`() {
        val b = file("B")
        val day0 = end.minusDays(200)
        val commits = listOf(0L, 40L, 80L).map { commit("B", day0.plusDays(it), bugfix = true) }
        assertThat(BugfixStormsInsight(settings).analyze(listOf(b), history(listOf(b), commits))).isEmpty()
    }

    @Test
    fun `two separate storms are counted twice`() {
        val c = file("C")
        val day0 = end.minusDays(300)
        val commits = listOf(0L, 1L, 2L, 100L, 101L, 102L).map { commit("C", day0.plusDays(it), bugfix = true) }
        val row = BugfixStormsInsight(settings).analyze(listOf(c), history(listOf(c), commits)).single()
        assertThat(row.stormCount).isEqualTo(2)
        assertThat(row.firstStormStart).isEqualTo(day0)
        assertThat(row.lastStormEnd).isEqualTo(day0.plusDays(102))
    }

    private val twoFixes = SettingsLoader.load(
        "insights:\n  bugfixStorm:\n    minFixes: 2\n    window: 1m\n",
        "gitlens.yml"
    )

    private fun storms(first: LocalDate, second: LocalDate): Int {
        val a = file("A")
        val commits = listOf(first, second).map { commit("A", it, bugfix = true) }
        return BugfixStormsInsight(twoFixes).analyze(listOf(a), history(listOf(a), commits)).size
    }

    @Test
    fun `the window of a month is counted from the first fix`() {
        assertThat(storms(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 30))).isEqualTo(1)
    }

    @Test
    fun `a fix on the date one month after the first fix is in the storm, the next day is not`() {
        val first = LocalDate.of(2026, 1, 31)

        assertThat(storms(first, LocalDate.of(2026, 2, 28))).isEqualTo(1)
        assertThat(storms(first, LocalDate.of(2026, 3, 1))).isEqualTo(0)
    }

    @Test
    fun `commits that are no fixes never make a storm`() {
        val a = file("A")
        val commits = (0L..5L).map { commit("A", end.minusDays(it)) }
        assertThat(BugfixStormsInsight(settings).analyze(listOf(a), history(listOf(a), commits))).isEmpty()
    }
}
