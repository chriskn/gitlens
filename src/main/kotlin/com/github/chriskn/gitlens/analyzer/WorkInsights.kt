package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.AuthorEdgeRow
import com.github.chriskn.gitlens.model.AuthorRow
import com.github.chriskn.gitlens.model.ChurnSizeRow
import com.github.chriskn.gitlens.model.CommitClassRow
import com.github.chriskn.gitlens.model.CommitFact
import com.github.chriskn.gitlens.model.CommitKey
import com.github.chriskn.gitlens.model.CommitMessageRow
import com.github.chriskn.gitlens.model.CommitRiskRow
import com.github.chriskn.gitlens.model.CrossOwnerRow
import com.github.chriskn.gitlens.model.Facts
import com.github.chriskn.gitlens.model.FeatureClassRow
import com.github.chriskn.gitlens.model.FeatureCommitRow
import com.github.chriskn.gitlens.model.FeatureRow
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.KeySource
import com.github.chriskn.gitlens.model.LateNightRow
import com.github.chriskn.gitlens.model.SourceFile

/** What the work insights share: the settings and the facts of the commits and files. */
class WorkContext(val settings: Settings, val facts: Facts, val issueTypes: Map<String, String> = emptyMap())

/** `commit_messages`: Conventional Commits, hygiene and big-bang commits per commit. */
class CommitMessagesInsight(private val ctx: WorkContext) {
    fun analyze(): List<CommitMessageRow> = ctx.facts.commits.map { fact ->
        val c = fact.commit
        CommitMessageRow(
            commitSha = c.sha, author = c.author.name, commitDate = c.utcDate(),
            filesChanged = c.changes.size, linesChanged = fact.linesChanged,
            conventionalType = c.features.conventionalType, bugfix = fact.bugfix,
            hasIssueKey = fact.hasOwnKey, issueKeys = c.features.issueKeys.joinToString(";"),
            subjectLength = c.features.subjectLength,
            shortMessage = c.features.subjectLength < ctx.settings.insights.commitMessages.shortMessageLength,
            hasBody = c.features.hasBody, coAuthorCount = c.features.coAuthors.size, bigBang = fact.bigBang,
            automatedAuthor = c.automated, issueType = c.issueType, fixSource = c.fixSource,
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
        // oldest first; commits with the same author time stay in the order of the history
        for (fact in ctx.facts.commits.asReversed().sortedBy { it.commit.authored.instant }) {
            val c = fact.commit
            val dirs = c.changes.map { it.path.substringBeforeLast('/', "") }.toSet()
            val known = seen.getOrPut(c.author) { HashSet() }
            val newToModule = dirs.any { it !in known }
            known.addAll(dirs)
            val big = fact.bigBang
            val late = fact.lateNight
            val touch = fact.classes.any { it.path in top }
            val noKey = if (keysUsed) !fact.hasKey else null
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
        val totals = ctx.facts.commitTotals
        return totals.commitsWithKey.toDouble() / totals.count >= ctx.settings.insights.commitRisk.minIssueKeyShare
    }

    private companion object {
        const val TOP = 50
    }
}

/** `churn_size` gets the mean and the maximum `risk_score` of the commits that touched a class. */
fun withRiskAggregates(ctx: WorkContext, churn: List<ChurnSizeRow>, risk: List<CommitRiskRow>): List<ChurnSizeRow> {
    val score = risk.associate { it.commitSha to it.riskScore }
    val byClass = HashMap<String, MutableList<Double>>()
    for (fact in ctx.facts.commits) for (cls in fact.classes) score[fact.commit.sha]?.let {
        byClass.getOrPut(cls.path) { ArrayList() }.add(it)
    }
    return churn.map { row ->
        byClass[row.repoPath]?.let {
            row.copy(avgRiskScore = it.average(), maxRiskScore = it.max())
        } ?: row
    }
}

/**
 * `features`, `feature_classes`, `feature_commits` and `commit_classes`: the commits with the same key, the classes
 * they changed, and the traces from a key to its commits and from any commit to its classes.
 */
class FeaturesInsight(private val ctx: WorkContext) {

    /** A commit of a feature with the way it got the key. */
    private class Keyed(val fact: CommitFact, val key: CommitKey)

    fun analyze(): FeatureRows {
        val byKey = HashMap<String, MutableList<Keyed>>()
        for (fact in ctx.facts.commits) for (key in fact.keys) {
            byKey.getOrPut(key.key) { ArrayList() }.add(Keyed(fact, key))
        }
        val features = ArrayList<FeatureRow>()
        val classRows = ArrayList<FeatureClassRow>()
        for ((key, commits) in byKey) {
            val counts = HashMap<SourceFile, Int>()
            for (commit in commits) for (cls in commit.fact.classes) counts.merge(cls, 1, Int::plus)
            features.add(feature(key, commits, counts.keys))
            for ((cls, n) in counts) classRows.add(FeatureClassRow(key, cls.classFqn, cls.packageName, n))
        }
        val trace = byKey.flatMap { (key, commits) ->
            commits.map { FeatureCommitRow(key, it.fact.commit.sha, it.key.source) }
        }
        val commitClasses = ctx.facts.commits.flatMap { fact ->
            fact.classes.map { CommitClassRow(fact.commit.sha, it.classFqn, it.path) }
        }
        return FeatureRows(features, classRows, trace, commitClasses)
    }

    private fun feature(key: String, commits: List<Keyed>, classes: Set<SourceFile>): FeatureRow {
        val dates = commits.map { it.fact.commit.utcDate() }
        return FeatureRow(
            issueKey = key,
            commitCount = commits.size,
            authorCount = commits.map { it.fact.commit.author }.toSet().size,
            classCount = classes.size,
            packageCount = classes.map { it.packageName }.toSet().size,
            firstCommitDate = dates.min(),
            lastCommitDate = dates.max(),
            kind = commits.first().key.kind,
            bugfixCommits = commits.count { it.fact.bugfix },
            commitsFromMessage = commits.count { it.key.source == KeySource.MESSAGE },
            commitsFromMerge = commits.count { it.key.source == KeySource.MERGE },
            issueType = ctx.issueTypes[key],
        )
    }
}

/** `authors`: first and last commit, number of commits and of classes per author. */
class AuthorsInsight(private val ctx: WorkContext) {
    fun analyze(): List<AuthorRow> = ctx.facts.authors.map { a ->
        val classes = a.commits.flatMap { it.classes }.map { it.path }.toSet()
        AuthorRow(a.author.name, a.firstCommit, a.lastCommit, a.commits.size, classes.size, a.automated)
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
        for (c in ctx.facts.commits.map { it.commit }) for (co in c.features.coAuthors) {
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

    fun lateNight(): List<LateNightRow> = ctx.facts.authors.map { a ->
        val late = a.commits.count { it.lateNight }
        val weekend = a.commits.count { it.weekend }
        LateNightRow(a.author.name, a.commits.size, late, late.toDouble() / a.commits.size, weekend)
    }

    private companion object {
        val PERSON_ORDER = compareBy<Identity>({ it.name }, { it.email.orEmpty() })
        const val MIN_SHARED = 3
        const val MIN_RATIO = 2.0
    }
}
