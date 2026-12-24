package com.github.chriskn.gitlens.analyzer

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

/**
 * What the work insights share: the commits of the run (after the filters), the classes of the analysed commit, the
 * history of every file along its renames, and for every commit the classes it touched. A class is known by its path:
 * two files can have the same `class_fqn`.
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

    /** A commit's local date and hour, from the author's time and UTC offset. */
    fun local(c: HistoryCommit) = c.authored.local()

    fun linesOf(c: HistoryCommit): Long = c.changes.sumOf { it.linesAdded.toLong() + it.linesDeleted }

    fun bigBang(c: HistoryCommit): Boolean =
        c.changes.size > settings.insights.bigBang.maxFiles || linesOf(c) > settings.insights.bigBang.maxLines

    fun lateNight(c: HistoryCommit): Boolean = settings.typed.lateNightHours.contains(local(c).hour)
}

/** `commit_messages`: Conventional Commits, hygiene and big-bang commits per commit. */
class CommitMessagesInsight(private val ctx: WorkContext) {
    fun analyze(): List<CommitMessageRow> = ctx.commits.map { c ->
        CommitMessageRow(
            commitSha = c.sha, author = c.author.name, commitDate = c.utcDate(),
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
 * `late_night` by `insights.lateNightHours` in the author's local time, `churn_size_touch` for a commit that changes
 * one of the 50 classes with the best `churn_size_rank`, `no_issue_key` without a key of its own or of its merge,
 * null when fewer commits than `insights.commitRisk.minIssueKeyShare` have one, `new_to_module` when the author wrote
 * no earlier commit in a directory the commit touches (the directory of a file is its module).
 */
class CommitRiskInsight(private val ctx: WorkContext, private val churnSize: List<ChurnSizeRow>) {

    fun analyze(): List<CommitRiskRow> {
        val w = ctx.settings.insights.commitRisk.weights
        val top = churnSize.filter { it.churnSizeRank <= TOP }.map { it.repoPath }.toSet()
        val keysUsed = usesIssueKeys()
        val seen = HashMap<Identity, MutableSet<String>>()
        val rows = ArrayList<CommitRiskRow>()
        for (c in ctx.commits.sortedWith(compareBy({ it.authored.instant }, { it.sha }))) {
            val dirs = c.changes.map { it.path.substringBeforeLast('/', "") }.toSet()
            val known = seen.getOrPut(c.author) { HashSet() }
            val newToModule = dirs.any { it !in known }
            known.addAll(dirs)
            val big = ctx.bigBang(c)
            val late = ctx.lateNight(c)
            val touch = ctx.commitClasses[c.sha].orEmpty().any { it.path in top }
            val noKey = if (keysUsed) c.featureKeys.isEmpty() else null
            val score = (if (big) w.bigBang else 0.0) + (if (late) w.lateNight else 0.0) +
                (if (touch) w.churnSizeTouch else 0.0) +
                (if (noKey == true) w.noIssueKey else 0.0) + (if (newToModule) w.newToModule else 0.0)
            rows.add(
                CommitRiskRow(c.sha, c.author.name, c.utcDate(), score, big, late, touch, noKey, newToModule)
            )
        }
        return rows
    }

    /** Whether enough commits have a key, of their own or of their merge, for a missing one to mean something. */
    private fun usesIssueKeys(): Boolean {
        val withKey = ctx.commits.count { it.featureKeys.isNotEmpty() }
        return withKey >= ctx.settings.insights.commitRisk.minIssueKeyShare * ctx.commits.size
    }

    private companion object {
        const val TOP = 50
    }
}

/** `churn_size` gets the mean and the maximum `risk_score` of the commits that touched a class. */
fun withRiskAggregates(ctx: WorkContext, churn: List<ChurnSizeRow>, risk: List<CommitRiskRow>): List<ChurnSizeRow> {
    val score = risk.associate { it.commitSha to it.riskScore }
    val byClass = HashMap<String, MutableList<Double>>()
    for ((sha, classes) in ctx.commitClasses) for (cls in classes) score[sha]?.let {
        byClass.getOrPut(
            cls.path
        ) { ArrayList() }.add(it)
    }
    return churn.map { row ->
        byClass[row.repoPath]?.let {
            row.copy(avgRiskScore = it.average(), maxRiskScore = it.max())
        } ?: row
    }
}

/**
 * `features` and `feature_classes`: the commits with the same key and the classes they changed. A commit has the
 * keys of its own message or, without them, the keys of the merge that brought it in.
 */
class FeaturesInsight(private val ctx: WorkContext) {

    fun analyze(): Pair<List<FeatureRow>, List<FeatureClassRow>> {
        val byKey = HashMap<String, MutableList<HistoryCommit>>()
        for (c in ctx.commits) for (key in c.featureKeys) byKey.getOrPut(key) { ArrayList() }.add(c)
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
                    dates.min(),
                    dates.max(),
                ),
            )
            for ((cls, n) in counts) classRows.add(FeatureClassRow(key, cls.classFqn, cls.packageName, n))
        }
        return features to classRows
    }
}

/** `authors`: first and last commit, number of commits and of classes per author. */
class AuthorsInsight(private val ctx: WorkContext) {
    fun analyze(): List<AuthorRow> = ctx.commits.groupBy { it.author }.map { (author, commits) ->
        val dates = commits.map { it.authored.utcDate() }
        val classes = commits.flatMap { ctx.commitClasses[it.sha].orEmpty() }.map { it.path }.toSet()
        AuthorRow(author.name, dates.min(), dates.max(), commits.size, classes.size)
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
        val shared = HashMap<Pair<Identity, Identity>, Int>()
        for (path in paths) {
            val authors = ctx.facts[path].commits.map { it.author }.toSortedSet(PERSON_ORDER).toList()
            for (i in authors.indices) for (j in i + 1 until authors.size) shared.merge(
                authors[i] to authors[j],
                1,
                Int::plus
            )
        }
        val together = HashMap<Pair<Identity, Identity>, Int>()
        for (c in ctx.commits) for (co in c.features.coAuthors) {
            if (co == c.author) continue
            val pair = if (PERSON_ORDER.compare(c.author, co) < 0) c.author to co else co to c.author
            together.merge(pair, 1, Int::plus)
        }
        return shared.mapNotNull { (pair, files) ->
            val co = together[pair] ?: 0
            val ratio = files.toDouble() / maxOf(1, co)
            if (files >= MIN_SHARED && ratio >= MIN_RATIO) {
                AuthorEdgeRow(pair.first.name, pair.second.name, files, co, ratio)
            } else {
                null
            }
        }
    }

    fun crossOwner(): List<CrossOwnerRow> {
        val owner = paths.associateWith { ctx.facts[it].authors.mainAuthor }
        val counted = HashMap<Pair<Identity, Identity>, MutableSet<String>>()
        for (path in paths) {
            val o = owner[path] ?: continue
            for (c in ctx.facts[path].commits) if (c.author != o) {
                counted.getOrPut(
                    c.author to o
                ) { HashSet() }.add(c.sha)
            }
        }
        return counted.map { (pair, shas) -> CrossOwnerRow(pair.first.name, pair.second.name, shas.size) }
    }

    fun lateNight(): List<LateNightRow> = ctx.commits.groupBy { it.author }.map { (author, commits) ->
        val late = commits.count { ctx.lateNight(it) }
        val weekend = commits.count {
            ctx.local(
                it
            ).dayOfWeek.let { d -> d == DayOfWeek.SATURDAY || d == DayOfWeek.SUNDAY }
        }
        LateNightRow(author.name, commits.size, late, late.toDouble() / commits.size, weekend)
    }

    private companion object {
        val PERSON_ORDER = compareBy<Identity>({ it.name }, { it.email.orEmpty() })
        const val MIN_SHARED = 3
        const val MIN_RATIO = 2.0
    }
}
