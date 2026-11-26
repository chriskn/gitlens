package com.github.chriskn.gitlens.export.table

import com.github.chriskn.gitlens.model.ClassRow
import com.github.chriskn.gitlens.model.CouplingRow
import com.github.chriskn.gitlens.model.PackageRow

enum class ColumnType { TEXT, INTEGER, DECIMAL, ENUM }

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
}
