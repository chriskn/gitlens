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

/**
 * What a person did and when follows the author time, what the period and the history walk need follows the committer
 * time. The commits here were written long before they were committed (a rebase, a cherry-pick, a patch that waited).
 */
class AuthorTimeTest {

    private val ann = Identity("Ann", "ann@example.org")
    private val bob = Identity("Bob", "bob@example.org")
    private val end = LocalDate.parse("2026-03-01")
    private val settings = SettingsLoader.load(
        "analysis:\n  activeAuthorPeriod: 2m\ninsights:\n  mainAuthorInactivePeriod: 3m\n",
        "gitlens.yml"
    )
    private val file = SourceFile("src/p/A.java", "p", "p.A", 100)

    private var counter = 0

    private fun commit(author: Identity, authored: String, committed: String, path: String = "src/p/A.java") =
        HistoryCommit(
            "sha${counter++}",
            author,
            GitTime(Instant.parse(committed), 0),
            GitTime(Instant.parse(authored), 0),
            false,
            null,
            MessageFeatures(false, false, emptyList(), null, emptyList(), 5, false),
            listOf(FileChange(path, null, ChangeType.MODIFIED, 1, 0, false)),
        )

    /** Ann wrote her commit in June 2025 and it was committed on 1 March 2026; Bob wrote and committed in February. */
    private val rebased = commit(ann, "2025-06-01T10:00:00Z", "2026-03-01T10:00:00Z")
    private val recent = commit(bob, "2026-02-20T10:00:00Z", "2026-02-20T10:00:00Z")

    private fun facts(commits: List<HistoryCommit>) = FactsBuilder.build(
        listOf(file),
        FileHistory.build(commits.sortedByDescending { it.committed.instant }, setOf(file.path)),
        commits,
        settings,
        end
    )

    @Test
    fun `a person is active by the author date of the commits`() {
        val commits = listOf(rebased, recent)

        val row = ClassMetricsAnalyzer(settings, commits, end).analyze(listOf(file), facts(commits)).single()

        assertThat(row.activeAuthorsRatio).isCloseTo(0.5, within(1e-9))
    }

    @Test
    fun `a main author is inactive by the author date of the commits`() {
        val commits = listOf(rebased)

        val row = OwnershipInsight(settings, commits, end)
            .analyze(listOf(OwnershipElement("p.A", "p", file.path)), facts(commits), null).rows.single()

        assertThat(row.mainAuthorInactive).isTrue()
    }

    @Test
    fun `the first and last date of an author are author dates`() {
        val commits = listOf(rebased, recent)
        val ctx = WorkContext(settings, commits, listOf(file), facts(commits), end)

        val rows = AuthorsInsight(ctx).analyze().associateBy { it.author }

        assertThat(rows.getValue("Ann").firstCommitDate).isEqualTo(LocalDate.of(2025, 6, 1))
        assertThat(rows.getValue("Ann").lastCommitDate).isEqualTo(LocalDate.of(2025, 6, 1))
        assertThat(rows.getValue("Bob").firstCommitDate).isEqualTo(LocalDate.of(2026, 2, 20))
    }

    @Test
    fun `new to module follows the order in which the author wrote the commits`() {
        // Committed first, written second: the commit written first is the one that is new to the directory.
        val committedFirst = commit(ann, "2025-02-01T10:00:00Z", "2026-02-01T10:00:00Z")
        val committedSecond = commit(ann, "2025-01-01T10:00:00Z", "2026-02-02T10:00:00Z")
        val commits = listOf(committedFirst, committedSecond)
        val ctx = WorkContext(settings, commits, listOf(file), facts(commits), end)

        val rows = CommitRiskInsight(ctx, emptyList()).analyze().associateBy { it.commitSha }

        assertThat(rows.getValue(committedSecond.sha).newToModule).isTrue()
        assertThat(rows.getValue(committedFirst.sha).newToModule).isFalse()
    }

    @Test
    fun `late night and weekend use the author's local time`() {
        // Written at 03:00 on Saturday 7 March in UTC, committed on Monday noon.
        val written = commit(ann, "2026-03-07T03:00:00Z", "2026-03-09T12:00:00Z")
        val ctx = WorkContext(settings, listOf(written), listOf(file), facts(listOf(written)), end)

        val row = AuthorGraphsInsight(ctx, emptyList()).lateNight().single()

        assertThat(row.lateNightCommits).isEqualTo(1)
        assertThat(row.weekendCommits).isEqualTo(1)
    }

    @Test
    fun `the author's offset gives the local time, not the committer's`() {
        // 19:00 UTC on Friday is 04:00 on Saturday in Tokyo (+09:00) where it was written, 14:00 in New York.
        val written = HistoryCommit(
            "sha-offset",
            ann,
            GitTime(Instant.parse("2026-03-06T19:00:00Z"), -5 * 3600),
            GitTime(Instant.parse("2026-03-06T19:00:00Z"), 9 * 3600),
            false,
            null,
            MessageFeatures(false, false, emptyList(), null, emptyList(), 5, false),
            listOf(FileChange(file.path, null, ChangeType.MODIFIED, 1, 0, false)),
        )
        val ctx = WorkContext(settings, listOf(written), listOf(file), facts(listOf(written)), end)

        val row = AuthorGraphsInsight(ctx, emptyList()).lateNight().single()

        assertThat(row.weekendCommits).isEqualTo(1)
        assertThat(row.lateNightCommits).isEqualTo(0)
    }
}
