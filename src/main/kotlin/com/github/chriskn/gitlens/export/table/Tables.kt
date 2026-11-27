package com.github.chriskn.gitlens.export.table

import com.github.chriskn.gitlens.model.AnalysisResult
import com.github.chriskn.gitlens.model.BugfixStormRow
import com.github.chriskn.gitlens.model.ChurnSizeRow
import com.github.chriskn.gitlens.model.ClassRow
import com.github.chriskn.gitlens.model.HistoryRiskRow
import com.github.chriskn.gitlens.model.OwnershipRow
import com.github.chriskn.gitlens.model.TruckFactorRow
import com.github.chriskn.gitlens.model.CouplingRow
import com.github.chriskn.gitlens.model.PackageRow
import com.github.chriskn.gitlens.model.RepeatOffenderRow

enum class ColumnType { TEXT, INTEGER, DECIMAL, ENUM, BOOLEAN }

/** A column is defined once; CSV, JSON (and later Excel) all read it from here. [value] returns null for an empty cell. */
class Column<R>(val name: String, val type: ColumnType, val value: (R) -> Any?)

/** A table with its columns in contract order, a file name without extension and a deterministic row order. */
class TableDef<R>(val fileBase: String, val columns: List<Column<R>>, val order: Comparator<R>) {
    val header: List<String> get() = columns.map { it.name }
}

private fun <R> text(name: String, f: (R) -> String?) = Column(name, ColumnType.TEXT, f)
private fun <R> int(name: String, f: (R) -> Number?) = Column(name, ColumnType.INTEGER, f)
private fun <R> dec(name: String, f: (R) -> Double?) = Column(name, ColumnType.DECIMAL, f)
private fun <R> enum(name: String, f: (R) -> Enum<*>?) = Column(name, ColumnType.ENUM, f)
private fun <R> bool(name: String, f: (R) -> Boolean?) = Column(name, ColumnType.BOOLEAN, f)

/** The tables of the output contract (PRD 3.1, 3.3, 3.4). Column names and order must not change without a new schema version. */
object Tables {

    val classes = TableDef<ClassRow>(
        fileBase = "gitlens_classes",
        columns = listOf(
            text("class_fqn") { it.classFqn },
            text("package_name") { it.packageName },
            text("repo_path") { it.repoPath },
            int("commit_count_total") { it.commitCountTotal },
            int("commit_count_window") { it.commitCountWindow },
            int("lines_added") { it.linesAdded },
            int("lines_deleted") { it.linesDeleted },
            int("lines_churned") { it.linesChurned },
            int("bugfix_commit_count") { it.bugfixCommitCount },
            dec("bugfix_ratio") { it.bugfixRatio },
            int("days_since_first_commit") { it.daysSinceFirstCommit },
            int("days_since_last_change") { it.daysSinceLastChange },
            int("distinct_authors_total") { it.distinctAuthorsTotal },
            int("distinct_authors_window") { it.distinctAuthorsWindow },
            text("main_author") { it.mainAuthor },
            dec("ownership_ratio") { it.ownershipRatio },
            int("class_majority_authors") { it.classMajorityAuthors },
            dec("active_authors_ratio") { it.activeAuthorsRatio },
            dec("fractal_value") { it.fractalValue },
        ),
        order = compareBy<ClassRow> { it.classFqn }.thenBy { it.repoPath },
    )

    val packages = TableDef<PackageRow>(
        fileBase = "gitlens_packages",
        columns = listOf(
            text("package_name") { it.packageName },
            int("class_count") { it.classCount },
            int("package_commit_count") { it.packageCommitCount },
            int("package_churn_lines") { it.packageChurnLines },
            int("package_bugfix_commits") { it.packageBugfixCommits },
            int("package_distinct_authors") { it.packageDistinctAuthors },
            int("package_majority_authors") { it.packageMajorityAuthors },
            int("co_changed_packages_count") { it.coChangedPackagesCount },
        ),
        order = compareBy { it.packageName },
    )

    private fun couplingColumns(): List<Column<CouplingRow>> = listOf(
        text("source_id") { it.sourceId },
        text("target_id") { it.targetId },
        int("shared_commits") { it.sharedCommits },
        int("source_commits") { it.sourceCommits },
        int("target_commits") { it.targetCommits },
        dec("coupling_degree") { it.couplingDegree },
        dec("jaccard_index") { it.jaccardIndex },
        enum("coupling_type") { it.couplingType },
    )

    private val couplingOrder = compareBy<CouplingRow> { it.sourceId }.thenBy { it.targetId }

    val changeCouplingClasses = TableDef("gitlens_change_coupling_classes", couplingColumns(), couplingOrder)
    val changeCouplingPackages = TableDef("gitlens_change_coupling_packages", couplingColumns(), couplingOrder)

    // ---- Insights (PLAN-PRD section 6): files gitlens_insight_<name>, the first key is class_fqn

    val churnSize = TableDef<ChurnSizeRow>(
        fileBase = "gitlens_insight_churn_size",
        columns = listOf(
            text("class_fqn") { it.classFqn },
            text("package_name") { it.packageName },
            int("loc") { it.loc },
            int("commit_count_total") { it.commitCountTotal },
            int("days_since_last_change") { it.daysSinceLastChange },
            dec("mean_days_between_changes") { it.meanDaysBetweenChanges },
            bool("stable") { it.stable },
            dec("churn_size_score") { it.churnSizeScore },
            int("churn_size_rank") { it.churnSizeRank },
        ),
        order = compareBy { it.classFqn },
    )

    val repeatOffenders = TableDef<RepeatOffenderRow>(
        fileBase = "gitlens_insight_repeat_offenders",
        columns = listOf(
            text("class_fqn") { it.classFqn },
            text("package_name") { it.packageName },
            int("commit_count_total") { it.commitCountTotal },
            int("bugfix_commit_count") { it.bugfixCommitCount },
            dec("bugfix_ratio") { it.bugfixRatio },
            int("repeat_offender_rank") { it.repeatOffenderRank },
        ),
        order = compareBy { it.classFqn },
    )

    val bugfixStorms = TableDef<BugfixStormRow>(
        fileBase = "gitlens_insight_bugfix_storms",
        columns = listOf(
            text("class_fqn") { it.classFqn },
            text("package_name") { it.packageName },
            int("storm_count") { it.stormCount },
            int("bugfix_commit_count") { it.bugfixCommitCount },
            text("first_storm_start") { it.firstStormStart },
            text("last_storm_end") { it.lastStormEnd },
        ),
        order = compareBy { it.classFqn },
    )

    val ownershipDoa = TableDef<OwnershipRow>(
        fileBase = "gitlens_insight_ownership_doa",
        columns = listOf(
            text("class_fqn") { it.classFqn },
            text("package_name") { it.packageName },
            text("repo_path") { it.repoPath },
            text("doa_main_author") { it.doaMainAuthor },
            dec("doa_main_value") { it.doaMainValue },
            int("doa_author_count") { it.doaAuthorCount },
            text("doa_authors") { it.doaAuthors },
            bool("main_author_inactive") { it.mainAuthorInactive },
            bool("single_author_file") { it.singleAuthorFile },
            int("minor_contributors_blame") { it.minorContributorsBlame },
            int("blame_lines") { it.blameLines },
        ),
        order = compareBy<OwnershipRow> { it.classFqn }.thenBy { it.repoPath },
    )

    val truckFactor = TableDef<TruckFactorRow>(
        fileBase = "gitlens_insight_truck_factor",
        columns = listOf(
            text("scope") { it.scope },
            text("name") { it.name },
            int("file_count") { it.fileCount },
            int("truck_factor") { it.truckFactor },
            int("author_count") { it.authorCount },
        ),
        order = compareBy<TruckFactorRow> { it.scope }.thenBy { it.name },
    )

    val historyRisk = TableDef<HistoryRiskRow>(
        fileBase = "gitlens_insight_history_risk_score",
        columns = listOf(
            text("class_fqn") { it.classFqn },
            text("package_name") { it.packageName },
            dec("rel_churn") { it.relChurn },
            int("minor_contributors_blame") { it.minorContributorsBlame },
            int("doa_author_count") { it.doaAuthorCount },
            dec("fractal_value") { it.fractalValue },
            bool("main_author_inactive") { it.mainAuthorInactive },
            dec("history_risk_score") { it.historyRiskScore },
            enum("history_risk_class") { it.historyRiskClass },
        ),
        order = compareBy { it.classFqn },
    )

    /** Every table of a run in file order: the four of the contract, then the insights that ran. */
    fun of(result: AnalysisResult.Success): List<Pair<TableDef<*>, List<*>>> = buildList {
        add(classes to result.classes)
        add(packages to result.packages)
        add(changeCouplingClasses to result.changeCouplingClasses)
        add(changeCouplingPackages to result.changeCouplingPackages)
        result.insights.churnSize?.let { add(churnSize to it) }
        result.insights.repeatOffenders?.let { add(repeatOffenders to it) }
        result.insights.bugfixStorms?.let { add(bugfixStorms to it) }
        result.insights.ownershipDoa?.let { add(ownershipDoa to it) }
        result.insights.truckFactor?.let { add(truckFactor to it) }
        result.insights.historyRisk?.let { add(historyRisk to it) }
    }
}
