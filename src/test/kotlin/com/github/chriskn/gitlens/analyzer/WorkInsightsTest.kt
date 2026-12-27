package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.ChurnSizeRow
import com.github.chriskn.gitlens.model.CommitRiskRow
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

/** The work insights on small histories whose values were counted by hand. */
class WorkInsightsTest {

    private val ann = Identity("Ann", null)
    private val bob = Identity("Bob", null)
    private val end = LocalDate.parse("2026-03-31")

    private var counter = 0
    private fun commit(
        author: Identity,
        utc: String,
        paths: List<String>,
        offset: Int = 0,
        keys: List<String> = emptyList(),
        co: List<Identity> = emptyList(),
        type: String? = null,
        subject: Int = 30,
        body: Boolean = false,
        bugfix: Boolean = false,
    ) = HistoryCommit(
        "sha${counter++}",
        author,
        GitTime(Instant.parse(utc), offset),
        GitTime(Instant.parse(utc), offset),
        false,
        null,
        MessageFeatures(false, bugfix, keys, type, co, subject, body),
        paths.map { FileChange(it, null, ChangeType.MODIFIED, 1, 0, false) },
    )

    private fun cls(name: String, pkg: String = "p") = SourceFile("src/$pkg/$name.java", pkg, "$pkg.$name", 10)

    private fun ctx(
        commits: List<HistoryCommit>,
        files: List<SourceFile>,
        yaml: String? = null,
        extraPaths: List<String> = emptyList()
    ): WorkContext {
        val settings = if (yaml == null) SettingsLoader.defaults() else SettingsLoader.load(yaml, "gitlens.yml")
        val history = FactsBuilder.build(
            files,
            FileHistory.build(
                commits.sortedByDescending { it.committed.instant },
                files.map { it.path }.toSet() + extraPaths
            ),
            commits,
            settings,
            end
        )
        return WorkContext(settings, history)
    }

    private fun path(name: String, pkg: String = "p") = "src/$pkg/$name.java"

    // ------------------------------------------------------------------ late night and weekend

    @Test
    fun `late night uses the local time of the committer, not utc`() {
        // window 0-4: 04:00 local is outside, 03:59 local is inside; 00:00 local at -08:00 is inside although it is
        // 08:00 UTC
        val a = cls("A")
        val commits = listOf(
            commit(ann, "2026-03-10T19:30:00Z", listOf(path("A")), offset = 9 * 3600), // 04:30 local
            commit(ann, "2026-03-10T19:00:00Z", listOf(path("A")), offset = 9 * 3600), // 04:00 local
            commit(ann, "2026-03-10T18:59:00Z", listOf(path("A")), offset = 9 * 3600), // 03:59 local
            commit(ann, "2026-03-10T08:00:00Z", listOf(path("A")), offset = -8 * 3600), // 00:00 local
            commit(ann, "2026-03-10T00:30:00Z", listOf(path("A"))), // 00:30 local at UTC
        )
        val row = AuthorGraphsInsight(ctx(commits, listOf(a)), emptyList()).lateNight().single()
        assertThat(row.commitCount).isEqualTo(5)
        assertThat(row.lateNightCommits).isEqualTo(3)
        assertThat(row.lateNightRatio).isCloseTo(0.6, within(1e-9))
    }

    @Test
    fun `a window across midnight covers the evening and the early morning`() {
        val a = cls("A")
        val commits = listOf(
            commit(ann, "2026-03-10T23:00:00Z", listOf(path("A"))),
            commit(ann, "2026-03-10T05:59:00Z", listOf(path("A"))),
            commit(ann, "2026-03-10T06:00:00Z", listOf(path("A"))),
            commit(ann, "2026-03-10T21:59:00Z", listOf(path("A"))),
        )
        val yaml = "insights:\n  lateNightHours: '22-6'\n"
        assertThat(
            AuthorGraphsInsight(ctx(commits, listOf(a), yaml), emptyList()).lateNight().single().lateNightCommits
        ).isEqualTo(2)
    }

    @Test
    fun `the weekend is counted in local time`() {
        val a = cls("A")
        // Friday 23:30 UTC is Saturday 01:30 at +02:00; Sunday 23:30 UTC at -02:00 is still Sunday 21:30; Monday 00:30
        // UTC at -02:00 is Sunday
        val commits = listOf(
            commit(ann, "2026-03-13T23:30:00Z", listOf(path("A")), offset = 2 * 3600),
            commit(ann, "2026-03-15T23:30:00Z", listOf(path("A")), offset = -2 * 3600),
            commit(ann, "2026-03-16T00:30:00Z", listOf(path("A")), offset = -2 * 3600),
            commit(ann, "2026-03-16T12:00:00Z", listOf(path("A"))),
        )
        assertThat(
            AuthorGraphsInsight(ctx(commits, listOf(a)), emptyList()).lateNight().single().weekendCommits
        ).isEqualTo(3)
    }

    // ------------------------------------------------------------------ commit_risk

    @Test
    fun `a commit with every flag has the full score of 10`() {
        val a = cls("A")
        val churn = listOf(ChurnSizeRow("p.A", "p", 10, 1, 0, null, false, 5.0, 1, repoPath = "src/p/A.java"))
        val commits = listOf(commit(ann, "2026-03-10T01:00:00Z", listOf(path("A"), path("B")), keys = emptyList()))
        val yaml = "insights:\n  bigBang:\n    maxFiles: 1\n    maxLines: 1000\n" +
            "  commitRisk:\n    minIssueKeyShare: 0.0\n"
        val row = CommitRiskInsight(ctx(commits, listOf(a), yaml), churn).analyze().single()
        assertThat(
            row.bigBang && row.lateNight && row.churnSizeTouch && row.noIssueKey == true && row.newToModule
        ).isTrue()
        assertThat(row.riskScore).isCloseTo(3.0 + 2.0 + 2.0 + 1.5 + 1.5, within(1e-9))
    }

    @Test
    fun `a calm commit with a ticket key in a known directory scores 0`() {
        val a = cls("A")
        val first = commit(ann, "2026-03-09T12:00:00Z", listOf(path("A")), keys = listOf("ABC-1"))
        val second = commit(ann, "2026-03-10T12:00:00Z", listOf(path("A")), keys = listOf("ABC-1"))
        val rows = CommitRiskInsight(
            ctx(listOf(first, second), listOf(a)),
            emptyList()
        ).analyze().associateBy { it.commitSha }
        assertThat(rows.getValue(first.sha).newToModule).isTrue()
        assertThat(rows.getValue(first.sha).riskScore).isCloseTo(1.5, within(1e-9))
        assertThat(rows.getValue(second.sha).riskScore).isEqualTo(0.0)
    }

    /** Commits of one author in a known directory by day, so that only the missing key can add to the score. */
    private fun riskByKeys(vararg keysAndMergeKeys: Pair<List<String>, List<String>>): List<CommitRiskRow> {
        val a = cls("A")
        val known = commit(ann, "2026-03-01T12:00:00Z", listOf(path("A")), keys = listOf("K-0"))
        val commits = keysAndMergeKeys.mapIndexed { i, (own, merge) ->
            commit(ann, "2026-03-1${i}T12:00:00Z", listOf(path("A")), keys = own).copy(mergeKeys = merge)
        }
        val rows = CommitRiskInsight(ctx(listOf(known) + commits, listOf(a)), emptyList()).analyze()
            .associateBy { it.commitSha }
        return commits.map { rows.getValue(it.sha) }
    }

    @Test
    fun `the key of the merge is a key for the commit risk`() {
        val row = riskByKeys(emptyList<String>() to listOf("#12")).single()
        assertThat(row.noIssueKey).isFalse()
        assertThat(row.riskScore).isEqualTo(0.0)
    }

    @Test
    fun `a missing key counts from half of the commits with a key on`() {
        // two of four commits have a key, one of them through its merge
        val none = emptyList<String>()
        val rows = riskByKeys(none to listOf("#12"), none to none, none to none)
        assertThat(rows.map { it.noIssueKey }).containsExactly(false, true, true)
        assertThat(rows.last().riskScore).isCloseTo(1.5, within(1e-9))
    }

    @Test
    fun `where few commits have a key the flag is empty and adds nothing`() {
        // one of three commits has a key
        val none = emptyList<String>()
        val rows = riskByKeys(none to none, none to none)
        assertThat(rows.map { it.noIssueKey }).containsOnlyNulls()
        assertThat(rows.map { it.riskScore }).containsOnly(0.0)
    }

    @Test
    fun `the commit risk of no commits is no row`() {
        assertThat(CommitRiskInsight(ctx(emptyList(), listOf(cls("A"))), emptyList()).analyze()).isEmpty()
    }

    @Test
    fun `new to module is decided per author`() {
        val a = cls("A")
        val c1 = commit(ann, "2026-03-09T12:00:00Z", listOf(path("A")), keys = listOf("K-1"))
        val c2 = commit(bob, "2026-03-10T12:00:00Z", listOf(path("A")), keys = listOf("K-1"))
        val rows = CommitRiskInsight(ctx(listOf(c1, c2), listOf(a)), emptyList()).analyze().associateBy { it.commitSha }
        assertThat(rows.getValue(c2.sha).newToModule).isTrue()
    }

    @Test
    fun `the risk of a class is the mean and the maximum over its commits`() {
        val a = cls("A")
        val c1 = commit(ann, "2026-03-09T12:00:00Z", listOf(path("A")), keys = listOf("K-1")) // new to module only: 1.5
        val c2 = commit(ann, "2026-03-10T12:00:00Z", listOf(path("A"))) // no issue key only: 1.5
        val c3 = commit(ann, "2026-03-11T12:00:00Z", listOf(path("A")), keys = listOf("K-1")) // 0
        val context = ctx(listOf(c1, c2, c3), listOf(a))
        val risk = CommitRiskInsight(context, emptyList()).analyze()
        val churn = listOf(ChurnSizeRow("p.A", "p", 10, 3, 0, null, false, 1.0, 1, repoPath = "src/p/A.java"))
        val row = withRiskAggregates(context, churn, risk).single()
        assertThat(row.avgRiskScore).isCloseTo(1.0, within(1e-9))
        assertThat(row.maxRiskScore).isCloseTo(1.5, within(1e-9))
    }

    // ------------------------------------------------------------------ commit_messages

    @Test
    fun `a message row shows type, ticket keys, length and big bang`() {
        val a = cls("A")
        val c = commit(
            ann,
            "2026-03-10T12:00:00Z",
            listOf(path("A"), path("B")),
            keys = listOf("ABC-1", "ABC-2"),
            co = listOf(bob),
            type = "fix",
            subject = 5,
            body = true
        )
        val yaml = "insights:\n  bigBang:\n    maxFiles: 1\n    maxLines: 1000\n"
        val row = CommitMessagesInsight(ctx(listOf(c), listOf(a), yaml)).analyze().single()
        assertThat(row.conventionalType).isEqualTo("fix")
        assertThat(row.hasIssueKey).isTrue()
        assertThat(row.issueKeys).isEqualTo("ABC-1;ABC-2")
        assertThat(row.shortMessage).isTrue()
        assertThat(row.hasBody).isTrue()
        assertThat(row.coAuthorCount).isEqualTo(1)
        assertThat(row.bigBang).isTrue()
        assertThat(row.filesChanged).isEqualTo(2)
        assertThat(row.commitDate).isEqualTo(LocalDate.parse("2026-03-10"))
    }

    @Test
    fun `a subject of exactly the short length is not short`() {
        val a = cls("A")
        val c = commit(ann, "2026-03-10T12:00:00Z", listOf(path("A")), subject = 10)
        assertThat(CommitMessagesInsight(ctx(listOf(c), listOf(a))).analyze().single().shortMessage).isFalse()
    }

    // ------------------------------------------------------------------ features

    @Test
    fun `a feature joins the commits of one ticket with the classes they changed`() {
        val a = cls("A", "p")
        val b = cls("B", "q")
        val c1 = commit(ann, "2026-03-01T12:00:00Z", listOf(path("A", "p"), path("B", "q")), keys = listOf("ABC-1"))
        val c2 = commit(bob, "2026-03-05T12:00:00Z", listOf(path("A", "p")), keys = listOf("ABC-1"))
        val c3 = commit(bob, "2026-03-06T12:00:00Z", listOf(path("B", "q")), keys = listOf("ABC-2"))
        val rows = FeaturesInsight(ctx(listOf(c1, c2, c3), listOf(a, b))).analyze()
        val (features, classes) = rows.features to rows.classes
        val f1 = features.single { it.issueKey == "ABC-1" }
        assertThat(f1.commitCount).isEqualTo(2)
        assertThat(f1.authorCount).isEqualTo(2)
        assertThat(f1.classCount).isEqualTo(2)
        assertThat(f1.packageCount).isEqualTo(2)
        assertThat(f1.firstCommitDate).isEqualTo(LocalDate.parse("2026-03-01"))
        assertThat(f1.lastCommitDate).isEqualTo(LocalDate.parse("2026-03-05"))
        assertThat(
            classes.filter { it.issueKey == "ABC-1" }.associate { it.classFqn to it.commitCount }
        ).containsExactlyInAnyOrderEntriesOf(mapOf("p.A" to 2, "q.B" to 1))
        assertThat(classes.filter { it.issueKey == "ABC-2" }.map { it.classFqn }).containsExactly("q.B")
    }

    @Test
    fun `commits without a ticket key make no feature`() {
        val a = cls("A")
        val rows = FeaturesInsight(
            ctx(listOf(commit(ann, "2026-03-01T12:00:00Z", listOf(path("A")))), listOf(a))
        ).analyze()
        assertThat(rows.features).isEmpty()
        assertThat(rows.classes).isEmpty()
        assertThat(rows.commits).isEmpty()
    }

    // ------------------------------------------------------------------ authors and graphs

    @Test
    fun `an author row has the life cycle`() {
        val a = cls("A")
        val b = cls("B")
        val commits = listOf(
            commit(ann, "2026-01-05T12:00:00Z", listOf(path("A"))),
            commit(ann, "2026-02-05T12:00:00Z", listOf(path("A"), path("B"))),
            commit(bob, "2026-03-05T12:00:00Z", listOf(path("B"))),
        )
        val rows = AuthorsInsight(ctx(commits, listOf(a, b))).analyze().associateBy { it.author }
        assertThat(rows.getValue("Ann").commitCount).isEqualTo(2)
        assertThat(rows.getValue("Ann").classCount).isEqualTo(2)
        assertThat(rows.getValue("Ann").firstCommitDate).isEqualTo(LocalDate.parse("2026-01-05"))
        assertThat(rows.getValue("Ann").lastCommitDate).isEqualTo(LocalDate.parse("2026-02-05"))
        assertThat(rows.getValue("Bob").classCount).isEqualTo(1)
    }

    private fun sharedFilesRepo(co: Int, files: Int): List<com.github.chriskn.gitlens.model.AuthorEdgeRow> {
        val names = (1..files).map { "F$it" }
        val classes = names.map { cls(it) }
        val commits = names.flatMap { n ->
            listOf(
                commit(ann, "2026-03-01T12:00:00Z", listOf(path(n))),
                commit(bob, "2026-03-02T12:00:00Z", listOf(path(n)))
            )
        } +
            (1..co).map { commit(ann, "2026-03-03T12:00:00Z", listOf(path("F1")), co = listOf(bob)) }
        val context = ctx(commits, classes)
        return AuthorGraphsInsight(context, context.facts.paths).edges()
    }

    @Test
    fun `three shared files without a common commit give a gap ratio of 3`() {
        val edge = sharedFilesRepo(co = 0, files = 3).single()
        assertThat(edge.authorA).isEqualTo("Ann")
        assertThat(edge.authorB).isEqualTo("Bob")
        assertThat(edge.sharedFiles).isEqualTo(3)
        assertThat(edge.coCommits).isEqualTo(0)
        assertThat(edge.coordinationGapRatio).isCloseTo(3.0, within(1e-9))
    }

    @Test
    fun `two shared files are below the threshold`() {
        assertThat(sharedFilesRepo(co = 0, files = 2)).isEmpty()
    }

    @Test
    fun `a ratio below 2 is not listed`() {
        // 3 shared files and 2 common commits: 3 / 2 = 1.5
        assertThat(sharedFilesRepo(co = 2, files = 3)).isEmpty()
        // one common commit: 3 / 1 = 3
        assertThat(sharedFilesRepo(co = 1, files = 3).single().coCommits).isEqualTo(1)
    }

    @Test
    fun `a change of a file whose main author is someone else is a cross owner change`() {
        val a = cls("A")
        val commits = listOf(
            commit(ann, "2026-03-01T12:00:00Z", listOf(path("A"))),
            commit(ann, "2026-03-02T12:00:00Z", listOf(path("A"))),
            commit(bob, "2026-03-03T12:00:00Z", listOf(path("A"))),
        )
        val context = ctx(commits, listOf(a))
        val rows = AuthorGraphsInsight(context, context.facts.paths).crossOwner()
        assertThat(rows.map { Triple(it.author, it.owner, it.commitCount) }).containsExactly(Triple("Bob", "Ann", 1))
    }

    @Test
    fun `a share of commits with a key exactly at the limit is enough`() {
        // 14 of 25 are 0.56, but 0.56 * 25 is a little more than 14 as a floating point number
        val commits = (1..25).map {
            commit(ann, "2026-03-02T10:00:00Z", listOf("a"), keys = if (it <= 14) listOf("P-1") else emptyList())
        }
        val context = ctx(commits, emptyList(), "insights:\n  commitRisk:\n    minIssueKeyShare: 0.56\n")
        assertThat(CommitRiskInsight(context, emptyList()).analyze().map { it.noIssueKey }).doesNotContainNull()
    }

    @Test
    fun `of two commits with one author time the first of the history is new to the module`() {
        val later = commit(ann, "2026-03-02T10:00:00Z", listOf("src/A.java")).copy(sha = "0000")
        val first = commit(ann, "2026-03-02T10:00:00Z", listOf("src/A.java")).copy(sha = "ffff")
        val rows = CommitRiskInsight(ctx(listOf(later, first), emptyList()), emptyList()).analyze()
        assertThat(rows.associate { it.commitSha to it.newToModule }).isEqualTo(mapOf("ffff" to true, "0000" to false))
    }
}
