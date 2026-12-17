package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.LateNightWindow
import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.AuthorEdgeRow
import com.github.chriskn.gitlens.model.AuthorRow
import com.github.chriskn.gitlens.model.ChurnSizeRow
import com.github.chriskn.gitlens.model.CommitMessageRow
import com.github.chriskn.gitlens.model.CommitRiskRow
import com.github.chriskn.gitlens.model.CrossOwnerRow
import com.github.chriskn.gitlens.model.Facts
import com.github.chriskn.gitlens.model.FeatureClassRow
import com.github.chriskn.gitlens.model.FeatureRow
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.LateNightRow
import com.github.chriskn.gitlens.model.SourceFile
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * What the work insights share: the commits of the run (after the filters), the classes of the analysed commit, the
 * history of every file along its renames, and for every commit the classes it touched. The key of a class is its
 * `class_fqn`.
 */
class WorkContext(
    val settings: Settings,
    val commits: List<HistoryCommit>,
    val files: List<SourceFile>,
    val facts: Facts,
    val windowEnd: LocalDate,
) {
    /** For every commit the classes of the analysed commit it changed, along renames. */
    val commitClasses: Map<String, List<SourceFile>> by lazy {
        val result = HashMap<String, MutableList<SourceFile>>()
        for (f in files) for (c in facts[f.path].commits) result.getOrPut(c.sha) { ArrayList() }.add(f)
        result
    }

    /** A commit's local date and hour, from the committer's UTC offset (PLAN-PRD section 2.7, point 4). */
    fun local(c: HistoryCommit) = c.committedAt.atOffset(ZoneOffset.ofTotalSeconds(c.zoneOffsetSeconds))

    fun linesOf(c: HistoryCommit): Long = c.changes.sumOf { it.linesAdded.toLong() + it.linesDeleted }

    fun bigBang(c: HistoryCommit): Boolean =
        c.changes.size > settings.insights.bigBang.maxFiles || linesOf(c) > settings.insights.bigBang.maxLines

    fun lateNight(c: HistoryCommit): Boolean = LateNightWindow.parse(
        settings.insights.lateNightHours
    ).contains(local(c).hour)
}

/** `commit_messages`: Conventional Commits, hygiene and big-bang commits per commit. */
class CommitMessagesInsight(private val ctx: WorkContext) {
    fun analyze(): List<CommitMessageRow> = ctx.commits.map { c ->
        CommitMessageRow(
            commitSha = c.sha, author = c.author.name, commitDate = c.utcDate().toString(),
            filesChanged = c.changes.size, linesChanged = ctx.linesOf(c),
            conventionalType = c.features.conventionalType, bugfix = c.features.bugfix,
            hasIssueKey = c.features.issueKeys.isNotEmpty(), issueKeys = c.features.issueKeys.joinToString(";"),
            subjectLength = c.features.subjectLength,
            shortMessage = c.features.subjectLength < ctx.settings.insights.commitMessages.shortMessageLength,
            hasBody = c.features.hasBody, coAuthorCount = c.features.coAuthors.size, bigBang = ctx.bigBang(c),
        )
    }
}

/**
 * `commit_risk`: a heuristic score from 0 to 10, the sum of the weights of the flags that apply
 * (`insights.commitRisk.weights`, default 3, 2, 2, 1.5 and 1.5). Not validated. `big_bang` by `insights.bigBang.*`,
 * `late_night` by `insights.lateNightHours` in the committer's local time, `churn_size_touch` for a commit that changes
 * one of the 50 classes with the best `churn_size_rank`, `no_issue_key` without a ticket key, `new_to_module` when the
 * author made no earlier commit in a directory the commit touches (the directory of a file is its module).
 */
class CommitRiskInsight(private val ctx: WorkContext, private val churnSize: List<ChurnSizeRow>) {

    fun analyze(): List<CommitRiskRow> {
        val w = ctx.settings.insights.commitRisk.weights
        val top = churnSize.filter { it.churnSizeRank <= TOP }.map { it.classFqn }.toSet()
        val seen = HashMap<Identity, MutableSet<String>>()
        val rows = ArrayList<CommitRiskRow>()
        for (c in ctx.commits.sortedWith(compareBy({ it.committedAt }, { it.sha }))) {
            val dirs = c.changes.map { it.path.substringBeforeLast('/', "") }.toSet()
            val known = seen.getOrPut(c.author) { HashSet() }
            val newToModule = dirs.any { it !in known }
            known.addAll(dirs)
            val big = ctx.bigBang(c)
            val late = ctx.lateNight(c)
            val touch = ctx.commitClasses[c.sha].orEmpty().any { it.classFqn in top }
            val noKey = c.features.issueKeys.isEmpty()
            val score = (if (big) w.bigBang else 0.0) + (if (late) w.lateNight else 0.0) +
                (if (touch) w.churnSizeTouch else 0.0) +
                (if (noKey) w.noIssueKey else 0.0) + (if (newToModule) w.newToModule else 0.0)
            rows.add(
                CommitRiskRow(c.sha, c.author.name, c.utcDate().toString(), score, big, late, touch, noKey, newToModule)
            )
        }
        return rows
    }

    private companion object {
        const val TOP = 50
    }
}

/** `churn_size` gets the mean and the maximum `risk_score` of the commits that touched a class (PLAN-PRD section 6). */
fun withRiskAggregates(ctx: WorkContext, churn: List<ChurnSizeRow>, risk: List<CommitRiskRow>): List<ChurnSizeRow> {
    val score = risk.associate { it.commitSha to it.riskScore }
    val byClass = HashMap<String, MutableList<Double>>()
    for ((sha, classes) in ctx.commitClasses) for (cls in classes) score[sha]?.let {
        byClass.getOrPut(
            cls.classFqn
        ) { ArrayList() }.add(it)
    }
    return churn.map { row ->
        byClass[row.classFqn]?.let {
            row.copy(avgRiskScore = it.average(), maxRiskScore = it.max())
        } ?: row
    }
}

/**
 * `features` and `feature_classes`: the commits with the same ticket key and the classes they changed (PLAN-PRD 2.5,
 * point 8).
 */
class FeaturesInsight(private val ctx: WorkContext) {

    fun analyze(): Pair<List<FeatureRow>, List<FeatureClassRow>> {
        val byKey = HashMap<String, MutableList<HistoryCommit>>()
        for (c in ctx.commits) for (key in c.features.issueKeys) byKey.getOrPut(key) { ArrayList() }.add(c)
        val features = ArrayList<FeatureRow>()
        val classRows = ArrayList<FeatureClassRow>()
        for ((key, commits) in byKey) {
            val counts = HashMap<SourceFile, Int>()
            for (c in commits) for (cls in ctx.commitClasses[c.sha].orEmpty().distinct()) counts.merge(
                cls,
                1,
                Int::plus
            )
            val dates = commits.map { it.utcDate() }
            features.add(
                FeatureRow(
                    key,
                    commits.size,
                    commits.map { it.author }.toSet().size,
                    counts.size,
                    counts.keys.map { it.packageName }.toSet().size,
                    dates.min().toString(),
                    dates.max().toString(),
                ),
            )
            for ((cls, n) in counts) classRows.add(FeatureClassRow(key, cls.classFqn, cls.packageName, n))
        }
        return features to classRows
    }
}

/** `authors`: first and last commit, number of commits and of classes per author. */
class AuthorsInsight(private val ctx: WorkContext) {
    fun analyze(): List<AuthorRow> = ctx.commits.groupBy { it.author.name }.map { (name, commits) ->
        val dates = commits.map { it.utcDate() }
        val classes = commits.flatMap { ctx.commitClasses[it.sha].orEmpty() }.map { it.classFqn }.toSet()
        AuthorRow(name, dates.min().toString(), dates.max().toString(), commits.size, classes.size)
    }
}

/**
 * `author_graphs`: the edges `shared_files` (files two authors both changed, Code Maat `communication`) and
 * `co_commits` (commits with `Co-Authored-By`), `coordination_gap_ratio = shared_files / max(1, co_commits)` for edges
 * with at least 3 shared files and a ratio of at least 2, `cross_owner_changes` (commits of an author on files whose
 * commit-based main author is someone else) and `late_night_commits` (Eyolfson et al. 2011). The ratio approximates the
 * Socio-Technical Congruence of Cataldo et al.: need for coordination against joint work, no measure of communication.
 */
class AuthorGraphsInsight(private val ctx: WorkContext, private val paths: Collection<String>) {

    fun edges(): List<AuthorEdgeRow> {
        val shared = HashMap<Pair<String, String>, Int>()
        for (path in paths) {
            val authors = ctx.facts[path].commits.map { it.author.name }.toSortedSet().toList()
            for (i in authors.indices) for (j in i + 1 until authors.size) shared.merge(
                authors[i] to authors[j],
                1,
                Int::plus
            )
        }
        val together = HashMap<Pair<String, String>, Int>()
        for (c in ctx.commits) for (co in c.features.coAuthors) {
            if (co.name == c.author.name) continue
            val pair = if (c.author.name < co.name) c.author.name to co.name else co.name to c.author.name
            together.merge(pair, 1, Int::plus)
        }
        return shared.mapNotNull { (pair, files) ->
            val co = together[pair] ?: 0
            val ratio = files.toDouble() / maxOf(1, co)
            if (files >= MIN_SHARED && ratio >= MIN_RATIO) {
                AuthorEdgeRow(
                    pair.first,
                    pair.second,
                    files,
                    co,
                    ratio
                )
            } else {
                null
            }
        }
    }

    fun crossOwner(): List<CrossOwnerRow> {
        val owner = paths.associateWith { ctx.facts[it].authors.mainAuthor?.name }
        val counted = HashMap<Pair<String, String>, MutableSet<String>>()
        for (path in paths) {
            val o = owner[path] ?: continue
            for (c in ctx.facts[path].commits) if (c.author.name != o) {
                counted.getOrPut(
                    c.author.name to o
                ) { HashSet() }.add(c.sha)
            }
        }
        return counted.map { (pair, shas) -> CrossOwnerRow(pair.first, pair.second, shas.size) }
    }

    fun lateNight(): List<LateNightRow> = ctx.commits.groupBy { it.author.name }.map { (name, commits) ->
        val late = commits.count { ctx.lateNight(it) }
        val weekend = commits.count {
            ctx.local(
                it
            ).dayOfWeek.let { d -> d == DayOfWeek.SATURDAY || d == DayOfWeek.SUNDAY }
        }
        LateNightRow(name, commits.size, late, late.toDouble() / commits.size, weekend)
    }

    private companion object {
        const val MIN_SHARED = 3
        const val MIN_RATIO = 2.0
    }
}
