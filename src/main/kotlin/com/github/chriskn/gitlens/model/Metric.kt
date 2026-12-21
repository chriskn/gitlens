package com.github.chriskn.gitlens.model

enum class ColumnType { TEXT, INTEGER, DECIMAL, ENUM, BOOLEAN }

/** What a value is measured in; [NONE] for keys, names, texts, flags and enumerations. */
enum class MetricUnit { COUNT, LINES, DAYS, RATIO, SCORE, NONE }

/** The object a value describes. */
enum class MetricLevel { CLASS, PACKAGE, COUPLING, COMMIT, AUTHOR, TICKET, SUMMARY, LEGEND }

enum class MetricCategory { CHANGE, FIXES, AUTHORSHIP, COUPLING, OWNERSHIP, RISK, WORK, PROVENANCE }

/**
 * The one place that names a value of the output and says what it is (R2, D38). Every column of every table and every
 * field of the summary has an entry; the tables, the summary and the legend read it. [id] is the internal name,
 * [label] the header of CSV and Excel, [key] the key of JSON and [shortLabel] the header of a narrow column. Two
 * entries may have the same id when the same name means something else in another table (`commit_count` of a ticket and
 * of an author); the legend then gives the description of the table's own entry.
 *
 * The description says what the value measures, its formula or definition, its unit and, where there is one, its
 * source: a paper or "own choice" as in `research/METRICS-VERIFICATION.md`. It has no default on purpose.
 */
@Suppress("LongParameterList") // one row of a table of values, every field is a column of the legend
enum class Metric(
    val id: String,
    val label: String,
    val type: ColumnType,
    val unit: MetricUnit,
    val level: MetricLevel,
    val category: MetricCategory,
    val description: String,
    val shortLabel: String? = null,
) {
    // ---- keys and provenance
    CLASS_FQN(
        "class_fqn",
        "Class",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.PROVENANCE,
        "Join key: fully qualified name of the top-level class (package plus file name without extension); in " +
            "gitlens_insight_ownership_doa also the repo path of a file without a JVM class"
    ),
    PACKAGE_NAME(
        "package_name",
        "Package",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.PACKAGE,
        MetricCategory.PROVENANCE,
        "Join key: dot-separated package name, (default) for the default package"
    ),
    REPO_PATH(
        "repo_path",
        "File Path",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.PROVENANCE,
        "Path of the file in the repository at the analysed commit"
    ),

    // ---- gitlens_classes
    COMMIT_COUNT_TOTAL(
        "commit_count_total",
        "Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.CLASS,
        MetricCategory.CHANGE,
        "Distinct commits that touched the file, along its renames, in the read period (since the creation of the " +
            "file when no since is set)"
    ),
    COMMIT_COUNT_WINDOW(
        "commit_count_window",
        "Commits In Read Period",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.CLASS,
        MetricCategory.CHANGE,
        "Commits in the read period; always equal to commit_count_total because only the read period is analysed. " +
            "The column stays so that the set of columns does not change"
    ),
    LINES_ADDED(
        "lines_added",
        "Lines Added",
        ColumnType.INTEGER,
        MetricUnit.LINES,
        MetricLevel.CLASS,
        MetricCategory.CHANGE,
        "Lines added over all commits of the file in the read period, as git log --numstat reports them"
    ),
    LINES_DELETED(
        "lines_deleted",
        "Lines Deleted",
        ColumnType.INTEGER,
        MetricUnit.LINES,
        MetricLevel.CLASS,
        MetricCategory.CHANGE,
        "Lines deleted over all commits of the file in the read period, as git log --numstat reports them"
    ),
    LINES_CHURNED(
        "lines_churned",
        "Lines Churned",
        ColumnType.INTEGER,
        MetricUnit.LINES,
        MetricLevel.CLASS,
        MetricCategory.CHANGE,
        "lines_added + lines_deleted; a changed line counts in both. This is not the churned LOC of Nagappan and Ball",
        shortLabel = "Churn"
    ),
    BUGFIX_COMMIT_COUNT(
        "bugfix_commit_count",
        "Bugfix Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.CLASS,
        MetricCategory.FIXES,
        "Commits of the file whose message matches filters.bugfixPatterns"
    ),
    BUGFIX_RATIO(
        "bugfix_ratio",
        "Bugfix Commit Ratio",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.CLASS,
        MetricCategory.FIXES,
        "bugfix_commit_count / commit_count_total, 0 to 1; empty without commits"
    ),
    DAYS_SINCE_FIRST_COMMIT(
        "days_since_first_commit",
        "Days Since First Commit",
        ColumnType.INTEGER,
        MetricUnit.DAYS,
        MetricLevel.CLASS,
        MetricCategory.CHANGE,
        "Days from the first commit of the file in the read period to window_end_date (UTC); with a since this is " +
            "not the age since creation"
    ),
    DAYS_SINCE_LAST_CHANGE(
        "days_since_last_change",
        "Days Since Last Change",
        ColumnType.INTEGER,
        MetricUnit.DAYS,
        MetricLevel.CLASS,
        MetricCategory.CHANGE,
        "Days from the last commit of the file to window_end_date (UTC); code age as in CodeScene. A high value " +
            "means rarely changed code, stable or dormant",
        shortLabel = "Days Idle"
    ),
    DISTINCT_AUTHORS_TOTAL(
        "distinct_authors_total",
        "Authors",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.CLASS,
        MetricCategory.AUTHORSHIP,
        "Distinct authors of the file in the read period, after .mailmap"
    ),
    DISTINCT_AUTHORS_WINDOW(
        "distinct_authors_window",
        "Authors In Read Period",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.CLASS,
        MetricCategory.AUTHORSHIP,
        "Distinct authors in the read period; always equal to distinct_authors_total. The column stays so that the " +
            "set of columns does not change"
    ),
    MAIN_AUTHOR(
        "main_author",
        "Main Author By Commits",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.AUTHORSHIP,
        "Author with the highest share of the commits of the file, ties by name; a pseudonym unless anonymization is " +
            "off"
    ),
    OWNERSHIP_RATIO(
        "ownership_ratio",
        "Main Author Commit Ratio",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.CLASS,
        MetricCategory.OWNERSHIP,
        "Commits of the main author / commit_count_total, 0 to 1; commit-based ownership after Bird et al. 2011, not " +
            "blame or DoA"
    ),
    CLASS_MAJORITY_AUTHORS(
        "class_majority_authors",
        "Majority Author Count",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.CLASS,
        MetricCategory.AUTHORSHIP,
        "Smallest number of authors whose commits together are more than 50 % of the commits of the file, greedy by " +
            "commit count; not a Truck Factor"
    ),
    ACTIVE_AUTHORS_RATIO(
        "active_authors_ratio",
        "Active Authors Ratio",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.CLASS,
        MetricCategory.AUTHORSHIP,
        "Share of the authors of the file who wrote a commit anywhere in the repository within " +
            "analysis.activeAuthorPeriod (default 2m) before window_end_date (by author date), 0 to 1"
    ),
    FRACTAL_VALUE(
        "fractal_value",
        "Fractal Value",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.CLASS,
        MetricCategory.AUTHORSHIP,
        "Fragmentation of the changes, 1 - sum(p_i^2) with p_i the share of the commits that author i made (Fractal " +
            "Value, D'Ambros, Lanza and Gall 2005). It counts commits, not changed lines. 0 is one author, a value " +
            "near 1 means many authors; it never reaches 1"
    ),

    // ---- gitlens_packages
    PACKAGE_CLASS_COUNT(
        "class_count",
        "Classes",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.PACKAGE,
        MetricCategory.CHANGE,
        "Number of source files (classes) of the package at the analysed commit"
    ),
    PACKAGE_COMMIT_COUNT(
        "package_commit_count",
        "Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.PACKAGE,
        MetricCategory.CHANGE,
        "Distinct commits that changed at least one file of the package; a commit that changes five classes counts once"
    ),
    PACKAGE_CHURN_LINES(
        "package_churn_lines",
        "Lines Churned",
        ColumnType.INTEGER,
        MetricUnit.LINES,
        MetricLevel.PACKAGE,
        MetricCategory.CHANGE,
        "Sum of lines_churned over the classes of the package",
        shortLabel = "Churn"
    ),
    PACKAGE_BUGFIX_COMMITS(
        "package_bugfix_commits",
        "Bugfix Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.PACKAGE,
        MetricCategory.FIXES,
        "Distinct bug-fix commits that changed a file of the package"
    ),
    PACKAGE_DISTINCT_AUTHORS(
        "package_distinct_authors",
        "Authors",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.PACKAGE,
        MetricCategory.AUTHORSHIP,
        "Distinct authors of the commits of the package"
    ),
    PACKAGE_MAJORITY_AUTHORS(
        "package_majority_authors",
        "Majority Author Count",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.PACKAGE,
        MetricCategory.AUTHORSHIP,
        "Smallest number of authors whose commits together are more than 50 % of the commits of the package, greedy " +
            "by commit count; not a Truck Factor"
    ),
    CO_CHANGED_PACKAGES_COUNT(
        "co_changed_packages_count",
        "Co-Changed Packages",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.PACKAGE,
        MetricCategory.COUPLING,
        "Number of other packages that reach the Change Coupling thresholds together with this package"
    ),

    // ---- Change Coupling
    SOURCE_ID(
        "source_id",
        "Source",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "First element of the pair: class_fqn, or the repo path of a file without a JVM class; source_id sorts " +
            "before target_id"
    ),
    TARGET_ID(
        "target_id",
        "Target",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "Second element of the pair: class_fqn, or the repo path of a file without a JVM class"
    ),
    PACKAGE_SOURCE_ID(
        "source_id",
        "Source",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "First package of the pair; source_id sorts before target_id"
    ),
    PACKAGE_TARGET_ID(
        "target_id",
        "Target",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "Second package of the pair"
    ),
    SHARED_COMMITS(
        "shared_commits",
        "Shared Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "Commits that changed both elements, among the commits with at most filters.maxFilesPerCommit files (default " +
            "30). Larger commits, such as mass refactorings, are left out of Change Coupling only; Code Maat " +
            "(default 30) and Zimmermann et al. 2005 also leave out large change sets"
    ),
    SOURCE_COMMITS(
        "source_commits",
        "Commits Of Source",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "Commits of the source element (for a package: of any of its files), counted in the same set of commits as " +
            "shared_commits"
    ),
    TARGET_COMMITS(
        "target_commits",
        "Commits Of Target",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "Commits of the target element (for a package: of any of its files), counted in the same set of commits as " +
            "shared_commits"
    ),
    COUPLING_DEGREE(
        "coupling_degree",
        "Coupling Degree",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "shared_commits / average(source_commits, target_commits), 0 to 1: the degree of Code Maat, which reports it " +
            "as a whole percent from 0 to 100; it equals the Sorensen-Dice coefficient"
    ),
    JACCARD_INDEX(
        "jaccard_index",
        "Jaccard Index",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "shared_commits / (source_commits + target_commits - shared_commits), 0 to 1"
    ),
    COUPLING_TYPE(
        "coupling_type",
        "Coupling Type",
        ColumnType.ENUM,
        MetricUnit.NONE,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "Class table only: INTRA_PACKAGE (two classes of one package), CROSS_PACKAGE (classes of two packages) or " +
            "CROSS_TECH (a file without a JVM class on either side). The package table has its own entry"
    ),

    PACKAGE_COUPLING_TYPE(
        "coupling_type",
        "Coupling Type",
        ColumnType.ENUM,
        MetricUnit.NONE,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "Package table: always CROSS_PACKAGE, because a pair of packages is two packages; INTRA_PACKAGE and " +
            "CROSS_TECH occur only in the class table"
    ),

    // ---- gitlens_insight_churn_size
    LOC(
        "loc",
        "Lines of Code",
        ColumnType.INTEGER,
        MetricUnit.LINES,
        MetricLevel.CLASS,
        MetricCategory.CHANGE,
        "Number of lines of the file at the analysed commit as an editor counts them (blank lines and comments " +
            "included), read from the Git object",
        shortLabel = "LOC"
    ),
    MEAN_DAYS_BETWEEN_CHANGES(
        "mean_days_between_changes",
        "Mean Days Between Changes",
        ColumnType.DECIMAL,
        MetricUnit.DAYS,
        MetricLevel.CLASS,
        MetricCategory.CHANGE,
        "Days between the first and the last commit divided by the number of gaps (commits - 1); empty below two " +
            "commits",
        shortLabel = "Mean Gap"
    ),
    STABLE(
        "stable",
        "Stable Class",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.CHANGE,
        "mean_days_between_changes is at least insights.stableMeanPeriod; false below two commits, where there is no " +
            "mean"
    ),
    CHURN_SIZE_SCORE(
        "churn_size_score",
        "Churn Size Score",
        ColumnType.DECIMAL,
        MetricUnit.SCORE,
        MetricLevel.CLASS,
        MetricCategory.RISK,
        "commit_count_total x ln(1 + loc) x 2^(-d / halfLife) with d = days_since_last_change and halfLife = " +
            "insights.churnSize.halfLife (default 180 days); own choice after the change frequency of Tornhill, no " +
            "complexity in it"
    ),
    CHURN_SIZE_RANK(
        "churn_size_rank",
        "Churn Size Rank",
        ColumnType.INTEGER,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.RISK,
        "Rank by churn_size_score, 1 is the highest score and the most critical class; ties by class_fqn"
    ),
    AVG_RISK_SCORE(
        "avg_risk_score",
        "Avg Commit Risk Score",
        ColumnType.DECIMAL,
        MetricUnit.SCORE,
        MetricLevel.CLASS,
        MetricCategory.RISK,
        "Mean risk_score of the commits that touched the class; empty unless the insight commit_risk ran"
    ),
    MAX_RISK_SCORE(
        "max_risk_score",
        "Max Commit Risk Score",
        ColumnType.DECIMAL,
        MetricUnit.SCORE,
        MetricLevel.CLASS,
        MetricCategory.RISK,
        "Highest risk_score of the commits that touched the class; empty unless the insight commit_risk ran"
    ),

    // ---- repeat offenders and bug fix storms
    REPEAT_OFFENDER_RANK(
        "repeat_offender_rank",
        "Repeat Offender Rank",
        ColumnType.INTEGER,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.FIXES,
        "Rank by bugfix_commit_count, then bugfix_ratio, both descending, then class_fqn; 1 is the worst. Only " +
            "classes with at least insights.repeatOffenders.minCommits commits and one fix are listed"
    ),
    STORM_COUNT(
        "storm_count",
        "Bugfix Storms",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.CLASS,
        MetricCategory.FIXES,
        "Number of storms: at least insights.bugfixStorm.minFixes bug-fix commits of the class within " +
            "insights.bugfixStorm.window, a storm starts at a fix. Storms do not overlap: the next one can only " +
            "start at a fix after the last fix of the previous one; both parameters are own choices"
    ),
    FIRST_STORM_START(
        "first_storm_start",
        "First Storm Start",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.FIXES,
        "UTC date of the first fix of the first storm"
    ),
    LAST_STORM_END(
        "last_storm_end",
        "Last Storm End",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.FIXES,
        "UTC date of the last fix of the last storm"
    ),

    // ---- ownership and Truck Factor (need --blame)
    DOA_MAIN_AUTHOR(
        "doa_main_author",
        "DoA Main Author",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.OWNERSHIP,
        "Author with the highest degree of authorship (DoA) of the file, ties by name"
    ),
    DOA_MAIN_VALUE(
        "doa_main_value",
        "DoA Main Author Value",
        ColumnType.DECIMAL,
        MetricUnit.SCORE,
        MetricLevel.CLASS,
        MetricCategory.OWNERSHIP,
        "DoA = 3.293 + 1.098 FA + 0.164 DL - 0.321 ln(1 + AC), the model of Avelino et al. 2016, whose weights come " +
            "from Fritz et al. 2010 (a regression on developers' ratings of their own knowledge, fitted on other " +
            "systems). FA is 1 for the author of the first change in the read period (the creator of the file " +
            "when the whole history is read), DL the number of commits of the author to the file and AC the " +
            "number of commits of all others"
    ),
    DOA_AUTHOR_COUNT(
        "doa_author_count",
        "DoA Author Count",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.CLASS,
        MetricCategory.OWNERSHIP,
        "Authors of the file by Avelino et al.: DoA of at least 3.293 and more than 0.75 of the highest DoA of the " +
            "file. Avelino et al. tuned both values by hand on 120 files and compared them with git blame; " +
            "authorship is not a strict notion"
    ),
    DOA_AUTHORS(
        "doa_authors",
        "DoA Authors",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.OWNERSHIP,
        "The names of these authors, sorted and separated by ;"
    ),
    MAIN_AUTHOR_INACTIVE(
        "main_author_inactive",
        "DoA Main Author Inactive",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.OWNERSHIP,
        "The author with the highest DoA wrote no commit anywhere in the repository within " +
            "insights.mainAuthorInactivePeriod before window_end_date (by author date)"
    ),
    SINGLE_AUTHOR_FILE(
        "single_author_file",
        "Single Author File",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.OWNERSHIP,
        "Exactly one author changed the file in the read period"
    ),
    MINOR_CONTRIBUTORS_BLAME(
        "minor_contributors_blame",
        "Blame Minor Contributors",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.CLASS,
        MetricCategory.OWNERSHIP,
        "Authors with less than insights.ownership.majorCutoff (default 0.05) of the blamed lines of the file; empty " +
            "for a file that was not blamed. Bird et al. 2011 count commits per binary over the whole history, this " +
            "counts the lines that survive in the analysed commit, and the two can differ"
    ),
    BLAME_LINES(
        "blame_lines",
        "Blame Lines",
        ColumnType.INTEGER,
        MetricUnit.LINES,
        MetricLevel.CLASS,
        MetricCategory.OWNERSHIP,
        "Lines of the file attributed by git blame within the read period; empty for a file that was not blamed"
    ),
    SCOPE(
        "scope",
        "Scope",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.PACKAGE,
        MetricCategory.OWNERSHIP,
        "PROJECT for the whole analysed commit or PACKAGE for one package"
    ),
    NAME(
        "name",
        "Scope Name",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.PACKAGE,
        MetricCategory.OWNERSHIP,
        "(project) or the package name"
    ),
    FILE_COUNT(
        "file_count",
        "Files",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.PACKAGE,
        MetricCategory.OWNERSHIP,
        "Files of the scope that have a history in the read period"
    ),
    TRUCK_FACTOR(
        "truck_factor",
        "Truck Factor",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.PACKAGE,
        MetricCategory.OWNERSHIP,
        "Authors removed, greedily by number of files, until fewer than insights.truckFactor.coverage (default 0.5) " +
            "of the files still have an author (Avelino et al. 2016)"
    ),
    TRUCK_AUTHOR_COUNT(
        "author_count",
        "Authors",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.PACKAGE,
        MetricCategory.OWNERSHIP,
        "Distinct authors by DoA among the files of the scope"
    ),

    AUTHORS_BEFORE(
        "authors_before",
        "Authors Before",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.OWNERSHIP,
        "gitlens offboard: the authors of the file by DoA before anyone leaves, separated by ;"
    ),
    AUTHORS_AFTER(
        "authors_after",
        "Authors After",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.OWNERSHIP,
        "gitlens offboard: the authors of the file by DoA that remain after the given authors left, separated by ;"
    ),
    LEFT_WITHOUT_AUTHOR(
        "left_without_author",
        "Left Without Author",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.OWNERSHIP,
        "gitlens offboard: the file had an author before and has none after the given authors left"
    ),

    // ---- history risk (beta)
    REL_CHURN(
        "rel_churn",
        "Relative Churn",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.CLASS,
        MetricCategory.RISK,
        "lines_churned / max(1, loc). Inspired by the relative churn of Nagappan and Ball 2005, who divide churned " +
            "LOC (added and changed lines, without deleted ones) and deleted LOC separately by total LOC; this " +
            "column merges the two numerators and claims none of the paper's results"
    ),
    HISTORY_RISK_SCORE(
        "history_risk_score",
        "History Risk Score",
        ColumnType.DECIMAL,
        MetricUnit.SCORE,
        MetricLevel.CLASS,
        MetricCategory.RISK,
        "0 to 10, and 10 is calm (the opposite direction of risk_score): weighted Z-scores of rel_churn, " +
            "minor_contributors_blame, 1 / max(1, doa_author_count), fractal_value and main_author_inactive " +
            "(insights.historyRisk.weights), scaled between the worst and the best class of the run, so the " +
            "value is relative and not comparable between repositories; a missing blame value counts as 0; " +
            "beta, the weights are own choices",
        shortLabel = "History Risk"
    ),
    HISTORY_RISK_CLASS(
        "history_risk_class",
        "History Risk Class",
        ColumnType.ENUM,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.RISK,
        "REFACTOR below insights.historyRisk.refactorBelow, SUPERVISE below insights.historyRisk.superviseBelow, " +
            "otherwise OK"
    ),

    // ---- commits (commit_messages and commit_risk)
    COMMIT_SHA(
        "commit_sha",
        "Commit SHA",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.PROVENANCE,
        "Full sha of the commit"
    ),
    AUTHOR(
        "author",
        "Author",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.AUTHOR,
        MetricCategory.AUTHORSHIP,
        "Author of the commit or the person described by the row, after .mailmap; a pseudonym unless anonymization " +
            "is off"
    ),
    COMMIT_DATE(
        "commit_date",
        "Commit Date",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.PROVENANCE,
        "Committer date of the commit, as a UTC date; it can differ from the author date after a rebase or a " +
            "cherry-pick"
    ),
    FILES_CHANGED(
        "files_changed",
        "Files Changed",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.COMMIT,
        MetricCategory.WORK,
        "Files the commit changed, after the path filter"
    ),
    LINES_CHANGED(
        "lines_changed",
        "Lines Changed",
        ColumnType.INTEGER,
        MetricUnit.LINES,
        MetricLevel.COMMIT,
        MetricCategory.WORK,
        "Lines added plus lines deleted over the files of the commit; a changed line counts once as added and once " +
            "as deleted"
    ),
    CONVENTIONAL_TYPE(
        "conventional_type",
        "Conventional Type",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.WORK,
        "Conventional Commits type of the subject (fix, feat, ...) if it is one of the configured types, in lower " +
            "case; empty otherwise"
    ),
    BUGFIX(
        "bugfix",
        "Bugfix",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.FIXES,
        "The message matches filters.bugfixPatterns"
    ),
    HAS_ISSUE_KEY(
        "has_issue_key",
        "Has Issue Key",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.WORK,
        "The message contains a ticket key that insights.issueKeyPatterns finds"
    ),
    ISSUE_KEYS(
        "issue_keys",
        "Issue Keys",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.WORK,
        "The ticket keys of the commit in upper case, separated by ;"
    ),
    SUBJECT_LENGTH(
        "subject_length",
        "Subject Length",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.COMMIT,
        MetricCategory.WORK,
        "Characters of the first line of the message"
    ),
    SHORT_MESSAGE(
        "short_message",
        "Short Subject",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.WORK,
        "subject_length is below insights.commitMessages.shortMessageLength"
    ),
    HAS_BODY(
        "has_body",
        "Has Message Body",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.WORK,
        "The message has text after the subject"
    ),
    CO_AUTHOR_COUNT(
        "co_author_count",
        "Co-Authors",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.COMMIT,
        MetricCategory.WORK,
        "Co-Authored-By trailers of the message"
    ),
    BIG_BANG(
        "big_bang",
        "Big Bang Commit",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.RISK,
        "The commit changes more than insights.bigBang.maxFiles files or more than insights.bigBang.maxLines lines"
    ),
    RISK_SCORE(
        "risk_score",
        "Commit Risk Score",
        ColumnType.DECIMAL,
        MetricUnit.SCORE,
        MetricLevel.COMMIT,
        MetricCategory.RISK,
        "0 to 10, and higher is riskier (the opposite direction of history_risk_score): the sum of the weights " +
            "(insights.commitRisk.weights) of the flags that apply; a heuristic, not validated"
    ),
    LATE_NIGHT(
        "late_night",
        "Late Night",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.RISK,
        "Written within insights.lateNightHours (default 0-4) in the local time of the author as the commit " +
            "records it. Eyolfson et al. 2011 found commits between midnight and 4 AM buggier in two projects, a " +
            "correlation and no proof of cause; gitlens does not measure bugs"
    ),
    CHURN_SIZE_TOUCH(
        "churn_size_touch",
        "Touches Top Churn Size Class",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.RISK,
        "The commit changes one of the 50 classes with the highest churn_size_score (churn_size_rank 1 to 50)"
    ),
    NO_ISSUE_KEY(
        "no_issue_key",
        "No Issue Key",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.RISK,
        "The commit names no ticket key"
    ),
    NEW_TO_MODULE(
        "new_to_module",
        "Author New To Module",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.RISK,
        "The author wrote no earlier commit (by author date) in the read period in a directory that the commit " +
            "touches; the directory " +
            "of a file is its module. An own heuristic: Mockus and Weiss 2000 measure experience as earlier changes, " +
            "overall and per subsystem"
    ),

    // ---- features (tickets)
    ISSUE_KEY(
        "issue_key",
        "Issue Key",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "Ticket key; a feature is the set of commits with the same key"
    ),
    FEATURE_COMMIT_COUNT(
        "commit_count",
        "Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "Commits with this ticket key"
    ),
    FEATURE_AUTHOR_COUNT(
        "author_count",
        "Authors",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "Distinct authors of the commits with this ticket key"
    ),
    FEATURE_CLASS_COUNT(
        "class_count",
        "Classes",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "Distinct classes of the analysed commit that the commits with this ticket key changed"
    ),
    FEATURE_PACKAGE_COUNT(
        "package_count",
        "Packages",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "Distinct packages of these classes"
    ),
    FEATURE_FIRST_COMMIT_DATE(
        "first_commit_date",
        "First Commit Date",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "UTC date of the first commit with this ticket key"
    ),
    FEATURE_LAST_COMMIT_DATE(
        "last_commit_date",
        "Last Commit Date",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "UTC date of the last commit with this ticket key"
    ),
    FEATURE_CLASS_COMMIT_COUNT(
        "commit_count",
        "Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "Commits with this ticket key that changed the class"
    ),

    // ---- authors and the work between them
    AUTHOR_FIRST_COMMIT_DATE(
        "first_commit_date",
        "First Commit Date",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.AUTHOR,
        MetricCategory.AUTHORSHIP,
        "UTC author date of the first commit of the author in the read period"
    ),
    AUTHOR_LAST_COMMIT_DATE(
        "last_commit_date",
        "Last Commit Date",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.AUTHOR,
        MetricCategory.AUTHORSHIP,
        "UTC author date of the last commit of the author in the read period"
    ),
    AUTHOR_COMMIT_COUNT(
        "commit_count",
        "Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.AUTHOR,
        MetricCategory.AUTHORSHIP,
        "Commits of the author in the read period"
    ),
    AUTHOR_CLASS_COUNT(
        "class_count",
        "Classes",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.AUTHOR,
        MetricCategory.AUTHORSHIP,
        "Distinct classes of the analysed commit that the commits of the author changed"
    ),
    AUTHOR_A(
        "author_a",
        "Author A",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.AUTHOR,
        MetricCategory.AUTHORSHIP,
        "First author of the edge; author_a sorts before author_b"
    ),
    AUTHOR_B(
        "author_b",
        "Author B",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.AUTHOR,
        MetricCategory.AUTHORSHIP,
        "Second author of the edge"
    ),
    SHARED_FILES(
        "shared_files",
        "Shared Files",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.AUTHOR,
        MetricCategory.AUTHORSHIP,
        "Files that both authors changed (communication of Code Maat); only edges with at least 3 shared files are " +
            "listed"
    ),
    CO_COMMITS(
        "co_commits",
        "Co-Authored Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.AUTHOR,
        MetricCategory.AUTHORSHIP,
        "Commits of one of the two authors with the other in a Co-Authored-By trailer"
    ),
    COORDINATION_GAP_RATIO(
        "coordination_gap_ratio",
        "Coordination Gap Ratio",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.AUTHOR,
        MetricCategory.RISK,
        "shared_files / max(1, co_commits): the files two authors both changed against their commits with a " +
            "Co-Authored-By trailer. No communication is measured; Cataldo et al. 2008 define congruence as the " +
            "share of coordination needs that actual communication met, so this shows a possible need to " +
            "coordinate and no coordination that happened. Only edges with a ratio of at least 2 are listed"
    ),
    OWNER(
        "owner",
        "File Owner",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.AUTHOR,
        MetricCategory.OWNERSHIP,
        "Commit-based main author of the files that the author changed"
    ),
    CROSS_OWNER_COMMIT_COUNT(
        "commit_count",
        "Commits On Owned Files",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.AUTHOR,
        MetricCategory.OWNERSHIP,
        "Commits of the author on files whose main author is the owner; commits of the owner himself are not counted"
    ),
    LATE_NIGHT_COMMITS(
        "late_night_commits",
        "Late-Night Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.AUTHOR,
        MetricCategory.RISK,
        "Commits of the author within insights.lateNightHours (default 0-4) in the local time of the author as " +
            "the commit records it"
    ),
    LATE_NIGHT_RATIO(
        "late_night_ratio",
        "Late-Night Commit Ratio",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.AUTHOR,
        MetricCategory.RISK,
        "late_night_commits / commit_count, 0 to 1"
    ),
    WEEKEND_COMMITS(
        "weekend_commits",
        "Weekend Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.AUTHOR,
        MetricCategory.RISK,
        "Commits of the author on a Saturday or Sunday in the author's local time"
    ),

    // ---- gitlens_metrics_legend
    LEGEND_TABLE(
        "table",
        "File",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.LEGEND,
        MetricCategory.PROVENANCE,
        "Table the value belongs to: the file name without gitlens_ and the extension, or summary for a field of " +
            "gitlens_summary.json"
    ),
    LEGEND_COLUMN(
        "column",
        "Column",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.LEGEND,
        MetricCategory.PROVENANCE,
        "Name of the column or of the summary field"
    ),
    LEGEND_TYPE(
        "type",
        "Type",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.LEGEND,
        MetricCategory.PROVENANCE,
        "Type of the values: text, integer, decimal, enum or boolean"
    ),
    LEGEND_UNIT(
        "unit",
        "Unit",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.LEGEND,
        MetricCategory.PROVENANCE,
        "What the value is measured in: count, lines, days, ratio, score or none"
    ),
    LEGEND_DESCRIPTION(
        "description",
        "Description",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.LEGEND,
        MetricCategory.PROVENANCE,
        "What the value measures, its formula or definition, its unit and its source, the text of the registry entry"
    ),

    // ---- gitlens_summary.json
    SCHEMA_VERSION(
        "schema_version",
        "Schema Version",
        ColumnType.INTEGER,
        MetricUnit.NONE,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "Version of the output contract: file names, column names and their order"
    ),
    TOOL_VERSION(
        "tool_version",
        "Tool Version",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "Version of gitlens that wrote the report"
    ),
    GIT_COMMIT_SHA(
        "git_commit_sha",
        "Git Commit SHA",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "Full sha of the analysed commit"
    ),
    BRANCH(
        "branch",
        "Branch",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "Branch, tag or commit that was analysed as given (HEAD by default)"
    ),
    ANALYSIS_TIMESTAMP(
        "analysis_timestamp",
        "Analysis Timestamp",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "UTC time of the run, ISO-8601 with whole seconds; the only value in the CSV and JSON files that differs " +
            "between two runs on the same input (the HTML report and the workbook also hold the time they were made)"
    ),
    WINDOW_START_DATE(
        "window_start_date",
        "Read Period Start",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "First day of the read period (UTC); empty when the whole history is read"
    ),
    WINDOW_END_DATE(
        "window_end_date",
        "Read Period End",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "Last day of the read period (UTC); the day that all day counts refer to"
    ),
    TOTAL_COMMITS_SCANNED(
        "total_commits_scanned",
        "Total Commits Scanned",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "Commits read in the period, before the filters"
    ),
    COMMITS_FILTERED_OUT(
        "commits_filtered_out",
        "Commits Filtered Out",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "Commits the filters dropped: merges (filters.ignoreMergeCommits) plus ignored messages"
    ),
    COMMITS_FILTERED_OUT_BY_REASON(
        "commits_filtered_out_by_reason",
        "Commits Filtered Out By Reason",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "The dropped commits by reason, an object with merges and ignored_messages"
    ),
    MERGES(
        "merges",
        "Merges",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "Merge commits dropped by filters.ignoreMergeCommits"
    ),
    IGNORED_MESSAGES(
        "ignored_messages",
        "Ignored Messages",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "Commits dropped because the message matches filters.ignoreCommitMessages"
    ),
    COUPLING_COMMITS_EXCLUDED(
        "coupling_commits_excluded",
        "Coupling Commits Excluded",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.COUPLING,
        "Commits with more than filters.maxFilesPerCommit files (default 30); they are left out of Change Coupling " +
            "only, every other table counts them"
    ),
    BUGFIX_PATTERN_COUNT(
        "bugfix_pattern_count",
        "Bugfix Pattern Count",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.FIXES,
        "Number of patterns in filters.bugfixPatterns"
    ),
    BUGFIX_COMMITS_MATCHED(
        "bugfix_commits_matched",
        "Bugfix Commits Matched",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.FIXES,
        "Commits whose message matches a bug-fix pattern, among the commits that remain after the filters"
    ),
    COMMITS_WITH_ISSUE_KEY_RATIO(
        "commits_with_issue_key_ratio",
        "Commits With Issue Key Ratio",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.SUMMARY,
        MetricCategory.WORK,
        "Commits that name a ticket key / commits after the filters, 0 to 1; empty without commits"
    ),
    INSIGHTS_RUN(
        "insights_run",
        "Insights Run",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "The insights that ran, a list of names"
    ),
    ANONYMIZATION_MODE(
        "anonymization_mode",
        "Anonymization Mode",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "pseudonymize, role-only or off"
    ),
    SALT_ID(
        "salt_id",
        "Salt ID",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "First 8 hex digits of the SHA-256 of the pseudonym salt; empty without pseudonyms. Equal ids mean equal " +
            "pseudonyms"
    ),
    CONFIG_HASH(
        "config_hash",
        "Config Hash",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "Hash of the resolved configuration, to see whether two reports used the same settings"
    ),
    CONFIG(
        "config",
        "Config",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "The resolved configuration of the run as a JSON object"
    );

    /** The JSON key: the label in camel case (`Lines Added` is `linesAdded`, `Git Commit SHA` is `gitCommitSha`). */
    val key: String get() = camelKey(label)

    init {
        require(
            description.isNotBlank() && description != id
        ) { "Metric $name needs a description that says more than its id" }
    }
}

/** The words of [label] joined in camel case: the first in lower case, each other with a capital and the rest lower. */
fun camelKey(label: String): String = label.split(Regex("[^A-Za-z0-9]+")).filter { it.isNotEmpty() }
    .mapIndexed { i, word -> if (i == 0) word.lowercase() else word.lowercase().replaceFirstChar { it.uppercase() } }
    .joinToString("")
