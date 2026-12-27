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

/**
 * A commit date is whatever the clock of the committer said. Here Ann commits with a clock that is three weeks ahead,
 * Bob commits on top of her commit with a right clock: the parent is newer than its child and than the tip.
 */
class ClockSkewTest {

    private val ann = Identity("Ann", "ann@example.org")
    private val bob = Identity("Bob", "bob@example.org")
    private val end = LocalDate.parse("2026-03-01")
    private val settings = SettingsLoader.load("analysis:\n  activeAuthorPeriod: 2m\n", "gitlens.yml")
    private val file = SourceFile("A.java", "p", "p.A", 100)

    private fun commit(sha: String, author: Identity, date: String, type: ChangeType) = HistoryCommit(
        sha,
        author,
        GitTime(Instant.parse("${date}T10:00:00Z"), 0),
        GitTime(Instant.parse("${date}T10:00:00Z"), 0),
        false,
        null,
        MessageFeatures(false, false, emptyList(), null, emptyList(), 5, false),
        listOf(FileChange("A.java", null, type, 10, 0, false)),
    )

    private val skewed = commit("c1", ann, "2026-03-22", ChangeType.ADDED)
    private val tip = commit("c2", bob, "2026-03-01", ChangeType.MODIFIED)

    /** Newest first as the walk lists them: the tip, then its parent. */
    private val commits = listOf(tip, skewed)

    private val facts = FactsBuilder.build(
        listOf(file),
        FileHistory.build(commits, setOf("A.java")),
        commits,
        settings,
        end
    )

    @Test
    fun `the days since the last change are never negative`() {
        val row = ClassMetricsAnalyzer(settings, commits, end).analyze(listOf(file), facts).single()

        assertThat(row.daysSinceLastChange).isEqualTo(0)
        assertThat(row.daysSinceFirstCommit).isEqualTo(0)
    }

    @Test
    fun `the churn size score does not grow with a change after the end of the period`() {
        val row = ChurnSizeInsight(settings, end).analyze(listOf(file), facts).single()

        assertThat(row.daysSinceLastChange).isEqualTo(0)
        assertThat(row.churnSizeScore).isCloseTo(2 * ln(1.0 + 100), within(1e-9))
    }

    @Test
    fun `an author whose commit is dated after the end of the period is active`() {
        val row = ClassMetricsAnalyzer(settings, commits, end).analyze(listOf(file), facts).single()

        assertThat(row.activeAuthorsRatio).isCloseTo(1.0, within(1e-9))
    }

    @Test
    fun `the creator is the author of the first change in history, not of the oldest date`() {
        val row = OwnershipInsight(settings, commits, end)
            .analyze(listOf(OwnershipElement("p.A", "p", "A.java")), facts, null).rows.single()

        assertThat(row.doaMainAuthor).isEqualTo("Ann")
        assertThat(row.doaMainValue).isCloseTo(3.293 + 1.098 + 0.164 - 0.321 * ln(2.0), within(1e-9))
    }
}
