package com.github.chriskn.gitlens.export.table

import com.github.chriskn.gitlens.model.AnalysisResult
import com.github.chriskn.gitlens.model.AuthorEdgeRow
import com.github.chriskn.gitlens.model.AuthorRow
import com.github.chriskn.gitlens.model.BugfixStormRow
import com.github.chriskn.gitlens.model.ChurnSizeRow
import com.github.chriskn.gitlens.model.ClassRow
import com.github.chriskn.gitlens.model.ColumnType
import com.github.chriskn.gitlens.model.CommitClassRow
import com.github.chriskn.gitlens.model.CommitMessageRow
import com.github.chriskn.gitlens.model.CommitRiskRow
import com.github.chriskn.gitlens.model.CouplingRow
import com.github.chriskn.gitlens.model.CrossOwnerRow
import com.github.chriskn.gitlens.model.FeatureClassRow
import com.github.chriskn.gitlens.model.FeatureCommitRow
import com.github.chriskn.gitlens.model.FeatureRow
import com.github.chriskn.gitlens.model.HistoryRiskRow
import com.github.chriskn.gitlens.model.InsightResults
import com.github.chriskn.gitlens.model.LateNightRow
import com.github.chriskn.gitlens.model.LegendRow
import com.github.chriskn.gitlens.model.Metric
import com.github.chriskn.gitlens.model.MetricLevel
import com.github.chriskn.gitlens.model.OwnershipRow
import com.github.chriskn.gitlens.model.PackageRow
import com.github.chriskn.gitlens.model.RepeatOffenderRow
import com.github.chriskn.gitlens.model.TruckFactorRow
import com.github.chriskn.gitlens.model.WorkInsightResults
import java.time.LocalDate

/**
 * A column is a [Metric] with the function that reads its value from a row; name and type come from the registry.
 * [value] returns null for an empty cell.
 */
class Column<R>(val metric: Metric, val value: (R) -> Any?) {
    val label: String get() = metric.label
    val key: String get() = metric.key
    val type: ColumnType get() = metric.type
}

/** The rows of a table, kept together with its definition so a writer needs no cast to read one through the other. */
class TableData<R>(val table: TableDef<R>, val rows: List<R>)

/**
 * A table with its columns in contract order, a file name without extension and a deterministic row order. [fileOf] is
 * the path of the class of a row where the columns do not hold it: two files can have one class name.
 */
class TableDef<R>(
    val fileBase: String,
    val columns: List<Column<R>>,
    val order: Comparator<R>,
    val fileOf: ((R) -> String)? = null,
) {
    val header: List<String> get() = columns.map { it.label }
}

private fun <R> column(metric: Metric, type: ColumnType, f: (R) -> Any?): Column<R> {
    require(metric.type == type) { "${metric.name} is a ${metric.type} metric, not a $type column" }
    return Column(metric, f)
}

private fun <R> text(metric: Metric, f: (R) -> String?) = column(metric, ColumnType.TEXT, f)
private fun <R> date(metric: Metric, f: (R) -> LocalDate?) =
    column(metric, ColumnType.TEXT) { row: R -> f(row)?.let(MetricText::date) }
private fun <R> int(metric: Metric, f: (R) -> Number?) = column(metric, ColumnType.INTEGER, f)
private fun <R> dec(metric: Metric, f: (R) -> Double?) = column(metric, ColumnType.DECIMAL, f)
private fun <R> enum(metric: Metric, f: (R) -> Enum<*>?) = column(metric, ColumnType.ENUM, f)
private fun <R> bool(metric: Metric, f: (R) -> Boolean?) = column(metric, ColumnType.BOOLEAN, f)

/**
 * The tables of the output contract. Column names and order must not change without a new schema
 * version.
 */
object Tables {

    val classes = TableDef<ClassRow>(
        fileBase = "gitlens_classes",
        columns = listOf(
            text(Metric.CLASS_FQN) { it.classFqn },
            text(Metric.PACKAGE_NAME) { it.packageName },
            text(Metric.REPO_PATH) { it.repoPath },
            int(Metric.COMMIT_COUNT_TOTAL) { it.commitCountTotal },
            int(Metric.LINES_ADDED) { it.linesAdded },
            int(Metric.LINES_DELETED) { it.linesDeleted },
            int(Metric.LINES_CHURNED) { it.linesChurned },
            int(Metric.BUGFIX_COMMIT_COUNT) { it.bugfixCommitCount },
            dec(Metric.BUGFIX_RATIO) { it.bugfixRatio },
            int(Metric.DAYS_SINCE_FIRST_COMMIT) { it.daysSinceFirstCommit },
            int(Metric.DAYS_SINCE_LAST_CHANGE) { it.daysSinceLastChange },
            int(Metric.DISTINCT_AUTHORS_TOTAL) { it.distinctAuthorsTotal },
            text(Metric.MAIN_AUTHOR) { it.mainAuthor },
            dec(Metric.OWNERSHIP_RATIO) { it.ownershipRatio },
            int(Metric.CLASS_MAJORITY_AUTHORS) { it.classMajorityAuthors },
            dec(Metric.ACTIVE_AUTHORS_RATIO) { it.activeAuthorsRatio },
            dec(Metric.FRACTAL_VALUE) { it.fractalValue },
            int(Metric.LOC) { it.loc },
        ),
        order = compareBy<ClassRow> { it.classFqn }.thenBy { it.repoPath },
    )

    val packages = TableDef<PackageRow>(
        fileBase = "gitlens_packages",
        columns = listOf(
            text(Metric.PACKAGE_NAME) { it.packageName },
            int(Metric.PACKAGE_CLASS_COUNT) { it.classCount },
            int(Metric.PACKAGE_COMMIT_COUNT) { it.packageCommitCount },
            int(Metric.PACKAGE_CHURN_LINES) { it.packageChurnLines },
            int(Metric.PACKAGE_BUGFIX_COMMITS) { it.packageBugfixCommits },
            int(Metric.PACKAGE_DISTINCT_AUTHORS) { it.packageDistinctAuthors },
            int(Metric.PACKAGE_MAJORITY_AUTHORS) { it.packageMajorityAuthors },
            int(Metric.CO_CHANGED_PACKAGES_COUNT) { it.coChangedPackagesCount },
            int(Metric.PACKAGE_LOC) { it.linesOfCode },
            int(Metric.PACKAGE_DAYS_SINCE_LAST_CHANGE) { it.daysSinceLastChange },
            dec(Metric.PACKAGE_BUGFIX_RATIO) { it.bugfixRatio },
        ),
        order = compareBy { it.packageName },
    )

    private fun couplingColumns(packages: Boolean): List<Column<CouplingRow>> = listOf(
        text(if (packages) Metric.PACKAGE_SOURCE_ID else Metric.SOURCE_ID) { it.sourceId },
        text(if (packages) Metric.PACKAGE_TARGET_ID else Metric.TARGET_ID) { it.targetId },
        int(Metric.SHARED_COMMITS) { it.sharedCommits },
        int(Metric.SOURCE_COMMITS) { it.sourceCommits },
        int(Metric.TARGET_COMMITS) { it.targetCommits },
        dec(Metric.COUPLING_DEGREE) { it.couplingDegree },
        dec(Metric.JACCARD_INDEX) { it.jaccardIndex },
        enum(if (packages) Metric.PACKAGE_COUPLING_TYPE else Metric.COUPLING_TYPE) { it.couplingType },
    )

    private val couplingOrder = compareBy<CouplingRow> { it.sourceId }.thenBy { it.targetId }

    val changeCouplingClasses = TableDef(
        "gitlens_change_coupling_classes",
        couplingColumns(packages = false),
        couplingOrder
    )
    val changeCouplingPackages = TableDef(
        "gitlens_change_coupling_packages",
        couplingColumns(packages = true),
        couplingOrder
    )

    // ---- Insights: files gitlens_insight_<name>, the first key is class_fqn

    val churnSize = TableDef<ChurnSizeRow>(
        fileBase = "gitlens_insight_churn_size",
        columns = listOf(
            text(Metric.CLASS_FQN) { it.classFqn },
            text(Metric.PACKAGE_NAME) { it.packageName },
            int(Metric.LOC) { it.loc },
            int(Metric.COMMIT_COUNT_TOTAL) { it.commitCountTotal },
            int(Metric.DAYS_SINCE_LAST_CHANGE) { it.daysSinceLastChange },
            dec(Metric.MEAN_DAYS_BETWEEN_CHANGES) { it.meanDaysBetweenChanges },
            bool(Metric.STABLE) { it.stable },
            dec(Metric.CHURN_SIZE_SCORE) { it.churnSizeScore },
            int(Metric.CHURN_SIZE_RANK) { it.churnSizeRank },
            dec(Metric.AVG_RISK_SCORE) { it.avgRiskScore },
            dec(Metric.MAX_RISK_SCORE) { it.maxRiskScore },
        ),
        order = compareBy({ it.classFqn }, { it.repoPath }),
        fileOf = { it.repoPath },
    )

    val repeatOffenders = TableDef<RepeatOffenderRow>(
        fileBase = "gitlens_insight_repeat_offenders",
        columns = listOf(
            text(Metric.CLASS_FQN) { it.classFqn },
            text(Metric.PACKAGE_NAME) { it.packageName },
            int(Metric.COMMIT_COUNT_TOTAL) { it.commitCountTotal },
            int(Metric.BUGFIX_COMMIT_COUNT) { it.bugfixCommitCount },
            dec(Metric.BUGFIX_RATIO) { it.bugfixRatio },
            int(Metric.REPEAT_OFFENDER_RANK) { it.repeatOffenderRank },
        ),
        order = compareBy({ it.classFqn }, { it.repoPath }),
        fileOf = { it.repoPath },
    )

    val bugfixStorms = TableDef<BugfixStormRow>(
        fileBase = "gitlens_insight_bugfix_storms",
        columns = listOf(
            text(Metric.CLASS_FQN) { it.classFqn },
            text(Metric.PACKAGE_NAME) { it.packageName },
            int(Metric.STORM_COUNT) { it.stormCount },
            int(Metric.BUGFIX_COMMIT_COUNT) { it.bugfixCommitCount },
            date(Metric.FIRST_STORM_START) { it.firstStormStart },
            date(Metric.LAST_STORM_END) { it.lastStormEnd },
        ),
        order = compareBy({ it.classFqn }, { it.repoPath }),
        fileOf = { it.repoPath },
    )

    val ownershipDoa = TableDef<OwnershipRow>(
        fileBase = "gitlens_insight_ownership_doa",
        columns = listOf(
            text(Metric.CLASS_FQN) { it.classFqn },
            text(Metric.PACKAGE_NAME) { it.packageName },
            text(Metric.REPO_PATH) { it.repoPath },
            text(Metric.DOA_MAIN_AUTHOR) { it.doaMainAuthor },
            dec(Metric.DOA_MAIN_VALUE) { it.doaMainValue },
            int(Metric.DOA_AUTHOR_COUNT) { it.doaAuthorCount },
            text(Metric.DOA_AUTHORS) { it.doaAuthors },
            bool(Metric.MAIN_AUTHOR_INACTIVE) { it.mainAuthorInactive },
            bool(Metric.SINGLE_AUTHOR_FILE) { it.singleAuthorFile },
            int(Metric.MINOR_CONTRIBUTORS_BLAME) { it.minorContributorsBlame },
            int(Metric.BLAME_LINES) { it.blameLines },
        ),
        order = compareBy<OwnershipRow> { it.classFqn }.thenBy { it.repoPath },
    )

    val truckFactor = TableDef<TruckFactorRow>(
        fileBase = "gitlens_insight_truck_factor",
        columns = listOf(
            text(Metric.SCOPE) { it.scope },
            text(Metric.NAME) { it.name },
            int(Metric.FILE_COUNT) { it.fileCount },
            int(Metric.TRUCK_FACTOR) { it.truckFactor },
            int(Metric.TRUCK_AUTHOR_COUNT) { it.authorCount },
        ),
        order = compareBy<TruckFactorRow> { it.scope }.thenBy { it.name },
    )

    val historyRisk = TableDef<HistoryRiskRow>(
        fileBase = "gitlens_insight_history_risk_score",
        columns = listOf(
            text(Metric.CLASS_FQN) { it.classFqn },
            text(Metric.PACKAGE_NAME) { it.packageName },
            dec(Metric.REL_CHURN) { it.relChurn },
            int(Metric.MINOR_CONTRIBUTORS_BLAME) { it.minorContributorsBlame },
            int(Metric.DOA_AUTHOR_COUNT) { it.doaAuthorCount },
            dec(Metric.FRACTAL_VALUE) { it.fractalValue },
            bool(Metric.MAIN_AUTHOR_INACTIVE) { it.mainAuthorInactive },
            dec(Metric.HISTORY_RISK_SCORE) { it.historyRiskScore },
            enum(Metric.HISTORY_RISK_CLASS) { it.historyRiskClass },
        ),
        order = compareBy({ it.classFqn }, { it.repoPath }),
        fileOf = { it.repoPath },
    )

    // ---- Work insights: keys are commit_sha, issue_key or author

    val commitMessages = TableDef<CommitMessageRow>(
        fileBase = "gitlens_insight_commit_messages",
        columns = listOf(
            text(Metric.COMMIT_SHA) { it.commitSha },
            text(Metric.AUTHOR) { it.author },
            date(Metric.COMMIT_DATE) { it.commitDate },
            int(Metric.FILES_CHANGED) { it.filesChanged },
            int(Metric.LINES_CHANGED) { it.linesChanged },
            text(Metric.CONVENTIONAL_TYPE) { it.conventionalType },
            bool(Metric.BUGFIX) { it.bugfix },
            bool(Metric.HAS_ISSUE_KEY) { it.hasIssueKey },
            text(Metric.ISSUE_KEYS) { it.issueKeys },
            int(Metric.SUBJECT_LENGTH) { it.subjectLength },
            bool(Metric.SHORT_MESSAGE) { it.shortMessage },
            bool(Metric.HAS_BODY) { it.hasBody },
            int(Metric.CO_AUTHOR_COUNT) { it.coAuthorCount },
            bool(Metric.BIG_BANG) { it.bigBang },
            bool(Metric.AUTOMATED_AUTHOR) { it.automatedAuthor },
            text(Metric.ISSUE_TYPE) { it.issueType },
            enum(Metric.FIX_SOURCE) { it.fixSource },
        ),
        order = compareBy { it.commitSha },
    )

    val commitRisk = TableDef<CommitRiskRow>(
        fileBase = "gitlens_insight_commit_risk",
        columns = listOf(
            text(Metric.COMMIT_SHA) { it.commitSha },
            text(Metric.AUTHOR) { it.author },
            date(Metric.COMMIT_DATE) { it.commitDate },
            dec(Metric.RISK_SCORE) { it.riskScore },
            bool(Metric.BIG_BANG) { it.bigBang },
            bool(Metric.LATE_NIGHT) { it.lateNight },
            bool(Metric.CHURN_SIZE_TOUCH) { it.churnSizeTouch },
            bool(Metric.NO_ISSUE_KEY) { it.noIssueKey },
            bool(Metric.NEW_TO_MODULE) { it.newToModule },
        ),
        order = compareBy { it.commitSha },
    )

    val features = TableDef<FeatureRow>(
        fileBase = "gitlens_insight_features",
        columns = listOf(
            text(Metric.ISSUE_KEY) { it.issueKey },
            int(Metric.FEATURE_COMMIT_COUNT) { it.commitCount },
            int(Metric.FEATURE_AUTHOR_COUNT) { it.authorCount },
            int(Metric.FEATURE_CLASS_COUNT) { it.classCount },
            int(Metric.FEATURE_PACKAGE_COUNT) { it.packageCount },
            date(Metric.FEATURE_FIRST_COMMIT_DATE) { it.firstCommitDate },
            date(Metric.FEATURE_LAST_COMMIT_DATE) { it.lastCommitDate },
            enum(Metric.ISSUE_KEY_KIND) { it.kind },
            int(Metric.FEATURE_BUGFIX_COMMITS) { it.bugfixCommits },
            int(Metric.COMMITS_FROM_MESSAGE) { it.commitsFromMessage },
            int(Metric.COMMITS_FROM_MERGE) { it.commitsFromMerge },
            text(Metric.FEATURE_ISSUE_TYPE) { it.issueType },
        ),
        order = compareBy { it.issueKey },
    )

    val featureClasses = TableDef<FeatureClassRow>(
        fileBase = "gitlens_insight_feature_classes",
        columns = listOf(
            text(Metric.ISSUE_KEY) { it.issueKey },
            text(Metric.CLASS_FQN) { it.classFqn },
            text(Metric.PACKAGE_NAME) { it.packageName },
            int(Metric.FEATURE_CLASS_COMMIT_COUNT) { it.commitCount },
        ),
        order = compareBy<FeatureClassRow> { it.issueKey }.thenBy { it.classFqn },
    )

    val featureCommits = TableDef<FeatureCommitRow>(
        fileBase = "gitlens_insight_feature_commits",
        columns = listOf(
            text(Metric.ISSUE_KEY) { it.issueKey },
            text(Metric.COMMIT_SHA) { it.commitSha },
            enum(Metric.KEY_SOURCE) { it.source },
        ),
        order = compareBy<FeatureCommitRow> { it.issueKey }.thenBy { it.commitSha },
    )

    val commitClasses = TableDef<CommitClassRow>(
        fileBase = "gitlens_insight_commit_classes",
        columns = listOf(
            text(Metric.COMMIT_SHA) { it.commitSha },
            text(Metric.CLASS_FQN) { it.classFqn },
            text(Metric.REPO_PATH) { it.repoPath },
        ),
        order = compareBy<CommitClassRow> { it.commitSha }.thenBy { it.classFqn }.thenBy { it.repoPath },
    )

    val authors = TableDef<AuthorRow>(
        fileBase = "gitlens_insight_authors",
        columns = listOf(
            text(Metric.AUTHOR) { it.author },
            date(Metric.AUTHOR_FIRST_COMMIT_DATE) { it.firstCommitDate },
            date(Metric.AUTHOR_LAST_COMMIT_DATE) { it.lastCommitDate },
            int(Metric.AUTHOR_COMMIT_COUNT) { it.commitCount },
            int(Metric.AUTHOR_CLASS_COUNT) { it.classCount },
            bool(Metric.AUTOMATED_AUTHOR) { it.automatedAuthor },
        ),
        order = compareBy { it.author },
    )

    val authorGraph = TableDef<AuthorEdgeRow>(
        fileBase = "gitlens_insight_author_graph",
        columns = listOf(
            text(Metric.AUTHOR_A) { it.authorA },
            text(Metric.AUTHOR_B) { it.authorB },
            int(Metric.SHARED_FILES) { it.sharedFiles },
            int(Metric.CO_COMMITS) { it.coCommits },
            dec(Metric.COORDINATION_GAP_RATIO) { it.coordinationGapRatio },
        ),
        order = compareBy<AuthorEdgeRow> { it.authorA }.thenBy { it.authorB },
    )

    val crossOwnerChanges = TableDef<CrossOwnerRow>(
        fileBase = "gitlens_insight_cross_owner_changes",
        columns = listOf(
            text(Metric.AUTHOR) { it.author },
            text(Metric.OWNER) { it.owner },
            int(Metric.CROSS_OWNER_COMMIT_COUNT) { it.commitCount },
        ),
        order = compareBy<CrossOwnerRow> { it.author }.thenBy { it.owner },
    )

    val lateNightCommits = TableDef<LateNightRow>(
        fileBase = "gitlens_insight_late_night_commits",
        columns = listOf(
            text(Metric.AUTHOR) { it.author },
            int(Metric.AUTHOR_COMMIT_COUNT) { it.commitCount },
            int(Metric.LATE_NIGHT_COMMITS) { it.lateNightCommits },
            dec(Metric.LATE_NIGHT_RATIO) { it.lateNightRatio },
            int(Metric.WEEKEND_COMMITS) { it.weekendCommits },
        ),
        order = compareBy { it.author },
    )

    /**
     * The legend: every column of the tables of the run and every summary field, with the text of its registry
     * entry.
     */
    val legend = TableDef<LegendRow>(
        fileBase = "gitlens_metrics_legend",
        columns = listOf(
            text(Metric.LEGEND_TABLE) { it.table },
            text(Metric.LEGEND_COLUMN) { it.column },
            text(Metric.LEGEND_TYPE) { it.type },
            text(Metric.LEGEND_UNIT) { it.unit },
            text(Metric.LEGEND_DESCRIPTION) { it.description },
        ),
        order = compareBy { it.position },
    )

    private fun legendRows(tables: List<TableDef<*>>): List<LegendRow> {
        val rows = ArrayList<LegendRow>()
        for (t in tables) for (c in t.columns) {
            rows += LegendRow(
                rows.size,
                t.fileBase.removePrefix("gitlens_"),
                c.label,
                c.type.name.lowercase(),
                c.metric.unit.name.lowercase(),
                c.metric.description
            )
        }
        for (m in Metric.entries.filter { it.level == MetricLevel.SUMMARY }) {
            rows += LegendRow(
                rows.size,
                "summary",
                m.label,
                m.type.name.lowercase(),
                m.unit.name.lowercase(),
                m.description
            )
        }
        return rows
    }

    /** Every table that a run can write, whether or not its insight ran; the inventory of the registry tests. */
    val all: List<TableDef<*>> = listOf(
        classes,
        packages,
        changeCouplingClasses,
        changeCouplingPackages,
        churnSize,
        repeatOffenders,
        bugfixStorms,
        ownershipDoa,
        truckFactor,
        historyRisk,
        commitMessages,
        commitRisk,
        features,
        featureClasses,
        featureCommits,
        commitClasses,
        authors,
        authorGraph,
        crossOwnerChanges,
        lateNightCommits, legend,
    )

    /**
     * Every table of a run in file order: the four of the contract, the insights that ran and the legend of them all.
     */
    fun of(result: AnalysisResult.Success): List<TableData<*>> = buildList {
        add(TableData(classes, result.classes))
        add(TableData(packages, result.packages))
        add(TableData(changeCouplingClasses, result.changeCouplingClasses))
        add(TableData(changeCouplingPackages, result.changeCouplingPackages))
        addInsightTables(result.insights)
        addWorkTables(result.insights.work)
        add(TableData(legend, legendRows(map { it.table } + legend)))
    }

    private fun MutableList<TableData<*>>.addInsightTables(insights: InsightResults) {
        insights.churnSize?.let { add(TableData(churnSize, it)) }
        insights.repeatOffenders?.let { add(TableData(repeatOffenders, it)) }
        insights.bugfixStorms?.let { add(TableData(bugfixStorms, it)) }
        insights.ownershipDoa?.let { add(TableData(ownershipDoa, it)) }
        insights.truckFactor?.let { add(TableData(truckFactor, it)) }
        insights.historyRisk?.let { add(TableData(historyRisk, it)) }
    }

    private fun MutableList<TableData<*>>.addWorkTables(w: WorkInsightResults) {
        w.commitMessages?.let { add(TableData(commitMessages, it)) }
        w.commitRisk?.let { add(TableData(commitRisk, it)) }
        w.features?.let { add(TableData(features, it)) }
        w.featureClasses?.let { add(TableData(featureClasses, it)) }
        w.featureCommits?.let { add(TableData(featureCommits, it)) }
        w.commitClasses?.let { add(TableData(commitClasses, it)) }
        w.authors?.let { add(TableData(authors, it)) }
        w.authorEdges?.let { add(TableData(authorGraph, it)) }
        w.crossOwnerChanges?.let { add(TableData(crossOwnerChanges, it)) }
        w.lateNight?.let { add(TableData(lateNightCommits, it)) }
    }
}
