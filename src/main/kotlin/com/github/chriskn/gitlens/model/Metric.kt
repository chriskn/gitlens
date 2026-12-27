package com.github.chriskn.gitlens.model

enum class ColumnType { TEXT, INTEGER, DECIMAL, ENUM, BOOLEAN }

/** What a value is measured in; [NONE] for keys, names, texts, flags and enumerations. */
enum class MetricUnit { COUNT, LINES, DAYS, RATIO, SCORE, NONE }

/** The object a value describes. */
enum class MetricLevel { CLASS, PACKAGE, COUPLING, COMMIT, AUTHOR, TICKET, SUMMARY, LEGEND }

enum class MetricCategory { CHANGE, FIXES, AUTHORSHIP, COUPLING, OWNERSHIP, RISK, WORK, PROVENANCE }

/**
 * The one place that names a value of the output and says what it is. Every column of every table and every
 * field of the summary has an entry; the tables, the summary and the legend read it. [id] is the internal name,
 * [label] the header of CSV and Excel, [key] the key of JSON and [shortLabel] the header of a narrow column. Two
 * entries may have the same id when the same name means something else in another table (`commit_count` of a ticket and
 * of an author); the legend then gives the description of the table's own entry.
 *
 * The description says what the value measures, its formula or definition, its unit and, where there is one, its
 * source: a paper or "own choice" as the legend says. It has no default on purpose.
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
        "Join key: fully qualified name of the top-level class (package plus file name without " +
            "extension); in the ownership table also the path of a file without a JVM class"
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
        "Distinct commits that touched the file, along its renames, in the read period; without a start " +
            "of the read period, since the creation of the file"
    ),
    LINES_ADDED(
        "lines_added",
        "Lines Added",
        ColumnType.INTEGER,
        MetricUnit.LINES,
        MetricLevel.CLASS,
        MetricCategory.CHANGE,
        "Total of lines added over all commits of the file in the read period, as Git counts them"
    ),
    LINES_DELETED(
        "lines_deleted",
        "Lines Deleted",
        ColumnType.INTEGER,
        MetricUnit.LINES,
        MetricLevel.CLASS,
        MetricCategory.CHANGE,
        "Total of lines deleted over all commits of the file in the read period, as Git counts them"
    ),
    LINES_CHURNED(
        "lines_churned",
        "Lines Churned",
        ColumnType.INTEGER,
        MetricUnit.LINES,
        MetricLevel.CLASS,
        MetricCategory.CHANGE,
        "Lines Added plus Lines Deleted; a changed line counts in both. This is not the churned LOC of " +
            "Nagappan and Ball",
        shortLabel = "Churn"
    ),
    BUGFIX_COMMIT_COUNT(
        "bugfix_commit_count",
        "Bugfix Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.CLASS,
        MetricCategory.FIXES,
        "Commits of the file that are fixes: a ticket of the commit has a bug type in the file of issue types, " +
            "or no ticket has a known type and the message matches a bugfix pattern"
    ),
    BUGFIX_RATIO(
        "bugfix_ratio",
        "Bugfix Commit Ratio",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.CLASS,
        MetricCategory.FIXES,
        "Bugfix Commits divided by Commits, 0 to 1; empty without commits"
    ),
    DAYS_SINCE_FIRST_COMMIT(
        "days_since_first_commit",
        "Days Since First Commit",
        ColumnType.INTEGER,
        MetricUnit.DAYS,
        MetricLevel.CLASS,
        MetricCategory.CHANGE,
        "Days from the first commit of the file in the read period to the end of the read period (UTC); " +
            "with a start of the read period this is not the age since creation"
    ),
    DAYS_SINCE_LAST_CHANGE(
        "days_since_last_change",
        "Days Since Last Change",
        ColumnType.INTEGER,
        MetricUnit.DAYS,
        MetricLevel.CLASS,
        MetricCategory.CHANGE,
        "Days from the last commit of the file to the end of the read period (UTC); code age as in " +
            "CodeScene. A high value means rarely changed code, stable or dormant",
        shortLabel = "Days Idle"
    ),
    DISTINCT_AUTHORS_TOTAL(
        "distinct_authors_total",
        "Authors",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.CLASS,
        MetricCategory.AUTHORSHIP,
        "Distinct authors of the file in the read period, after the mailmap"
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
        "Share of the commits of the file that its main author by commits made, 0 to 1; commit-based " +
            "ownership after Bird et al. 2011, not blame or DoA"
    ),
    CLASS_MAJORITY_AUTHORS(
        "class_majority_authors",
        "Majority Author Count",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.CLASS,
        MetricCategory.AUTHORSHIP,
        "Smallest number of authors whose commits together are more than half of the commits of the " +
            "file, greedy by commit count; not a Truck Factor"
    ),
    ACTIVE_AUTHORS_RATIO(
        "active_authors_ratio",
        "Active Authors Ratio",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.CLASS,
        MetricCategory.AUTHORSHIP,
        "Share of the authors of the file who wrote a commit anywhere in the repository within the " +
            "active author period before the end of the read period (by author date), 0 to 1"
    ),
    FRACTAL_VALUE(
        "fractal_value",
        "Fractal Value",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.CLASS,
        MetricCategory.AUTHORSHIP,
        "Fragmentation of the changes, 1 - sum(p^2) with p the share of the commits that each author " +
            "made (Fractal Value, D'Ambros, Lanza and Gall 2005). It counts commits, not changed lines. 0 is " +
            "one author, a value near 1 means many authors; it never reaches 1"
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
        "Sum of Lines Churned over the classes of the package",
        shortLabel = "Churn"
    ),
    PACKAGE_BUGFIX_COMMITS(
        "package_bugfix_commits",
        "Bugfix Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.PACKAGE,
        MetricCategory.FIXES,
        "Distinct commits that are fixes and changed a file of the package, by the same rule as for a class"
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
        "Smallest number of authors whose commits together are more than half of the commits of the " +
            "package, greedy by commit count; not a Truck Factor"
    ),
    CO_CHANGED_PACKAGES_COUNT(
        "co_changed_packages_count",
        "Co-Changed Packages",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.PACKAGE,
        MetricCategory.COUPLING,
        "Number of other packages that reach the Change Coupling limits together with this package"
    ),

    PACKAGE_LOC(
        "package_loc",
        "Lines of Code",
        ColumnType.INTEGER,
        MetricUnit.LINES,
        MetricLevel.PACKAGE,
        MetricCategory.CHANGE,
        "Sum of Lines of Code over the classes of the package"
    ),
    PACKAGE_DAYS_SINCE_LAST_CHANGE(
        "package_days_since_last_change",
        "Days Since Last Change",
        ColumnType.INTEGER,
        MetricUnit.DAYS,
        MetricLevel.PACKAGE,
        MetricCategory.CHANGE,
        "Days from the last commit of any class of the package to the end of the read period (UTC); " +
            "empty without commits"
    ),
    PACKAGE_BUGFIX_RATIO(
        "package_bugfix_ratio",
        "Bugfix Commit Ratio",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.PACKAGE,
        MetricCategory.FIXES,
        "Bugfix Commits of the package divided by its Commits, 0 to 1; empty without commits"
    ),

    // ---- Change Coupling
    SOURCE_ID(
        "source_id",
        "Source",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "First element of the pair: a class, or the path of a file without a JVM class; Source sorts " +
            "before Target"
    ),
    TARGET_ID(
        "target_id",
        "Target",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "Second element of the pair: a class, or the path of a file without a JVM class"
    ),
    PACKAGE_SOURCE_ID(
        "source_id",
        "Source",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "First package of the pair; Source sorts before Target"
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
        "Commits that changed both elements, among the commits that change no more files than the limit " +
            "for Change Coupling. Larger commits, such as mass refactorings, are left out of Change Coupling " +
            "only; Code Maat and Zimmermann et al. 2005 also leave out large change sets"
    ),
    SOURCE_COMMITS(
        "source_commits",
        "Commits Of Source",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "Commits of the source element (for a package: of any of its files), counted in the same set of " +
            "commits as Shared Commits"
    ),
    TARGET_COMMITS(
        "target_commits",
        "Commits Of Target",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "Commits of the target element (for a package: of any of its files), counted in the same set of " +
            "commits as Shared Commits"
    ),
    COUPLING_DEGREE(
        "coupling_degree",
        "Coupling Degree",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "Shared Commits divided by the average of Commits Of Source and Commits Of Target, 0 to 1: the " +
            "degree of Code Maat, which reports it as a whole percent from 0 to 100; it equals the " +
            "Sorensen-Dice coefficient"
    ),
    JACCARD_INDEX(
        "jaccard_index",
        "Jaccard Index",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "Shared Commits divided by the commits of either element (Commits Of Source plus Commits Of " +
            "Target minus Shared Commits), 0 to 1"
    ),
    COUPLING_TYPE(
        "coupling_type",
        "Coupling Type",
        ColumnType.ENUM,
        MetricUnit.NONE,
        MetricLevel.COUPLING,
        MetricCategory.COUPLING,
        "Class table only: INTRA_PACKAGE (two classes of one package), CROSS_PACKAGE (classes of two " +
            "packages) or CROSS_TECH (a file without a JVM class on either side); the package table has its " +
            "own description"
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
        "Mean Days Between Changes is at least the stable period of the run; false below two commits, " +
            "where there is no mean"
    ),
    CHURN_SIZE_SCORE(
        "churn_size_score",
        "Churn Size Score",
        ColumnType.DECIMAL,
        MetricUnit.SCORE,
        MetricLevel.CLASS,
        MetricCategory.RISK,
        "Commits x ln(1 + Lines of Code) x 2^(-d / h) with d = Days Since Last Change and h the " +
            "half-life of the run; own choice after the change frequency of Tornhill, no complexity in it"
    ),
    CHURN_SIZE_RANK(
        "churn_size_rank",
        "Churn Size Rank",
        ColumnType.INTEGER,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.RISK,
        "Rank by Churn Size Score, 1 is the highest score and the most critical class; ties by class"
    ),
    AVG_RISK_SCORE(
        "avg_risk_score",
        "Avg Commit Risk Score",
        ColumnType.DECIMAL,
        MetricUnit.SCORE,
        MetricLevel.CLASS,
        MetricCategory.RISK,
        "Mean Commit Risk Score of the commits that touched the class; empty unless the commit risk " +
            "insight ran"
    ),
    MAX_RISK_SCORE(
        "max_risk_score",
        "Max Commit Risk Score",
        ColumnType.DECIMAL,
        MetricUnit.SCORE,
        MetricLevel.CLASS,
        MetricCategory.RISK,
        "Highest Commit Risk Score of the commits that touched the class; empty unless the commit risk " +
            "insight ran"
    ),

    // ---- repeat offenders and bug fix storms
    REPEAT_OFFENDER_RANK(
        "repeat_offender_rank",
        "Repeat Offender Rank",
        ColumnType.INTEGER,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.FIXES,
        "Rank by Bugfix Commits, then Bugfix Commit Ratio, both descending, then class; 1 is the worst. " +
            "Only classes with at least the minimum number of commits of the run and one fix are listed"
    ),
    STORM_COUNT(
        "storm_count",
        "Bugfix Storms",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.CLASS,
        MetricCategory.FIXES,
        "Number of storms: at least the minimum number of bugfix commits of the class within the storm " +
            "window of the run, a storm starts at a fix. Storms do not overlap: the next one can only start " +
            "at a fix after the last fix of the previous one; both parameters are own choices"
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
        "Authors of the file by Avelino et al.: a DoA above their absolute minimum and above their share " +
            "of the highest DoA of the file. Avelino et al. tuned both values by hand on a sample of files " +
            "and compared them with git blame; authorship is not a strict notion"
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
        "The author with the highest DoA wrote no commit anywhere in the repository within the " +
            "inactivity period of the run before the end of the read period (by author date)"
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
        "Authors with a share of the blamed lines of the file below the major cutoff of the run; empty " +
            "for a file that was not blamed. Bird et al. 2011 count commits per binary over the whole " +
            "history, this counts the lines that survive in the analysed commit, and the two can differ"
    ),
    BLAME_LINES(
        "blame_lines",
        "Blame Lines",
        ColumnType.INTEGER,
        MetricUnit.LINES,
        MetricLevel.CLASS,
        MetricCategory.OWNERSHIP,
        "Lines of the file attributed by git blame within the read period; empty for a file that was not " +
            "blamed"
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
        "Number of files of the scope that have a history in the read period"
    ),
    TRUCK_FACTOR(
        "truck_factor",
        "Truck Factor",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.PACKAGE,
        MetricCategory.OWNERSHIP,
        "Authors removed, greedily by number of files, until fewer than the coverage share of the run of " +
            "the files still have an author (Avelino et al. 2016)"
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
        "Offboarding table: the authors of the file by DoA before anyone leaves, separated by ;"
    ),
    AUTHORS_AFTER(
        "authors_after",
        "Authors After",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.OWNERSHIP,
        "Offboarding table: the authors of the file by DoA that remain after the given authors left, " +
            "separated by ;"
    ),
    LEFT_WITHOUT_AUTHOR(
        "left_without_author",
        "Left Without Author",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.OWNERSHIP,
        "Offboarding table: the file had an author before and has none after the given authors left"
    ),

    // ---- history risk (beta)
    REL_CHURN(
        "rel_churn",
        "Relative Churn",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.CLASS,
        MetricCategory.RISK,
        "Lines Churned divided by Lines of Code, or by 1 for a file without lines. Inspired by the " +
            "relative churn of Nagappan and Ball 2005, who divide churned LOC (added and changed lines, " +
            "without deleted ones) and deleted LOC separately by total LOC; this column merges the two " +
            "numerators and claims none of the paper's results"
    ),
    HISTORY_RISK_SCORE(
        "history_risk_score",
        "History Risk Score",
        ColumnType.DECIMAL,
        MetricUnit.SCORE,
        MetricLevel.CLASS,
        MetricCategory.RISK,
        "0 to 10, and 10 is the highest risk, as in Commit Risk Score: weighted Z-scores of " +
            "Relative Churn, Blame Minor Contributors, 1 / max(1, DoA Author Count), Fractal Value and DoA " +
            "Main Author Inactive with the weights of the run, scaled between the worst and the best class " +
            "of the run, so the value is relative and not comparable between repositories; an empty " +
            "value counts as 0; beta, the weights are own choices",
        shortLabel = "History Risk"
    ),
    HISTORY_RISK_CLASS(
        "history_risk_class",
        "History Risk Class",
        ColumnType.ENUM,
        MetricUnit.NONE,
        MetricLevel.CLASS,
        MetricCategory.RISK,
        "REFACTOR above the refactor limit of the run, SUPERVISE above the supervise limit, otherwise OK"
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
        "Person who wrote the commit, or the person described by the row, after the mailmap; a pseudonym " +
            "unless anonymization is off"
    ),
    AUTOMATED_AUTHOR(
        "automated_author",
        "Automated Author",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.AUTHOR,
        MetricCategory.AUTHORSHIP,
        "The author is a bot: the name or the e-mail address matches an automation pattern of the run, " +
            "looked up before a pseudonym replaces them"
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
        "The commit is a fix: one of its tickets has a bug type in the file of issue types, or no ticket has a known " +
            "type and the message matches a bugfix pattern; Fix Source says which"
    ),
    ISSUE_TYPE(
        "issue_type",
        "Issue Type",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.FIXES,
        "Type of the ticket of the commit in the file of issue types: a bug type when one of several " +
            "tickets has one, otherwise that of the first; the opinion of whoever reported it. Empty without" +
            " a known ticket"
    ),
    FIX_SOURCE(
        "fix_source",
        "Fix Source",
        ColumnType.ENUM,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.FIXES,
        "Why the commit is a fix: TICKET when a ticket of the commit has a bug type in the file of issue" +
            " types, MESSAGE when no ticket has a known type and the message matches a bugfix pattern; empty" +
            " for a commit that is no fix"
    ),
    HAS_ISSUE_KEY(
        "has_issue_key",
        "Has Issue Key",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.WORK,
        "The message contains an issue key"
    ),
    ISSUE_KEYS(
        "issue_keys",
        "Issue Keys",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.WORK,
        "The issue keys of the commit in upper case, separated by ;"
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
        "Subject Length is below the short subject limit of the run"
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
        "Persons named in the Co-Authored-By trailers of the message"
    ),
    BIG_BANG(
        "big_bang",
        "Big Bang Commit",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.RISK,
        "The commit changes more files or more lines than the big-bang limits of the run"
    ),
    RISK_SCORE(
        "risk_score",
        "Commit Risk Score",
        ColumnType.DECIMAL,
        MetricUnit.SCORE,
        MetricLevel.COMMIT,
        MetricCategory.RISK,
        "Higher is riskier, as in History Risk Score; 0 to 10 with the default weights and higher with larger " +
            "ones: the sum of the " +
            "weights of the flags that apply, with the weights of the run; a heuristic, not validated"
    ),
    LATE_NIGHT(
        "late_night",
        "Late Night",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.RISK,
        "Written within the late-night hours of the run in the local time of the author as the commit " +
            "records it. Eyolfson et al. 2011 found commits between midnight and 4 AM buggier in two " +
            "projects, a correlation and no proof of cause; GitLens does not measure bugs"
    ),
    CHURN_SIZE_TOUCH(
        "churn_size_touch",
        "Touches Top Churn Size Class",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.RISK,
        "The commit changes one of the classes with the highest Churn Size Score (the top of Churn Size " +
            "Rank)"
    ),
    NO_ISSUE_KEY(
        "no_issue_key",
        "No Issue Key",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.RISK,
        "Neither the commit nor the merge that brought it in names an issue key; empty when too few commits of " +
            "the run have a key"
    ),
    NEW_TO_MODULE(
        "new_to_module",
        "Author New To Module",
        ColumnType.BOOLEAN,
        MetricUnit.NONE,
        MetricLevel.COMMIT,
        MetricCategory.RISK,
        "The author wrote no earlier commit (by author date) in the read period in a directory that the " +
            "commit touches; the directory of a file is its module. An own heuristic: Mockus and Weiss 2000 " +
            "measure experience as earlier changes, overall and per subsystem"
    ),

    // ---- features (tickets)
    ISSUE_KEY(
        "issue_key",
        "Issue Key",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "The key of a feature, which is the set of commits with the same key"
    ),
    FEATURE_COMMIT_COUNT(
        "commit_count",
        "Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "Number of commits with this issue key"
    ),
    FEATURE_AUTHOR_COUNT(
        "author_count",
        "Authors",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "Distinct authors of the commits with this issue key"
    ),
    FEATURE_CLASS_COUNT(
        "class_count",
        "Classes",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "Distinct classes of the analysed commit that the commits with this issue key changed"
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
        "UTC committer date of the first commit with this issue key"
    ),
    FEATURE_LAST_COMMIT_DATE(
        "last_commit_date",
        "Last Commit Date",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "UTC committer date of the last commit with this issue key"
    ),
    FEATURE_CLASS_COMMIT_COUNT(
        "commit_count",
        "Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "Number of commits with this issue key that changed the class"
    ),

    ISSUE_KEY_KIND(
        "issue_key_kind",
        "Issue Key Kind",
        ColumnType.ENUM,
        MetricUnit.NONE,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "PULL_REQUEST for a number that closes the subject of a commit, as in (#12), or stands in the " +
            "message of the merge of a pull request, both within the read period; TICKET for a key that is " +
            "more than a number, such as PROJ-12; UNKNOWN for any other number, which can be an issue or a " +
            "pull request"
    ),
    FEATURE_BUGFIX_COMMITS(
        "bugfix_commits",
        "Bugfix Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.TICKET,
        MetricCategory.FIXES,
        "Commits with this issue key that are fixes, by the type of a ticket or by a bugfix pattern"
    ),
    COMMITS_FROM_MESSAGE(
        "commits_from_message",
        "Commits From Message",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "Those of the Commits that name the issue key in their own message"
    ),
    COMMITS_FROM_MERGE(
        "commits_from_merge",
        "Commits From Merge",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "Those of the Commits that have the issue key from the merge that brought them in, because their" +
            " own message names no key of this kind"
    ),
    FEATURE_ISSUE_TYPE(
        "issue_type",
        "Issue Type",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.TICKET,
        MetricCategory.FIXES,
        "Type of this issue key in the file of issue types, the opinion of whoever reported it; empty " +
            "without a known type"
    ),
    KEY_SOURCE(
        "key_source",
        "Key Source",
        ColumnType.ENUM,
        MetricUnit.NONE,
        MetricLevel.TICKET,
        MetricCategory.WORK,
        "MESSAGE when the commit names the issue key itself, MERGE when the key comes from the merge " +
            "that brought the commit in"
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
        "Number of commits of the author in the read period"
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
        "First author of the edge; Author A sorts before Author B"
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
        "Files that both authors changed (communication of Code Maat); only edges with enough shared " +
            "files are listed"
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
        "Shared Files divided by Co-Authored Commits, or by 1 when there are none: the files two authors " +
            "both changed against their commits with a Co-Authored-By trailer. No communication is measured; " +
            "Cataldo et al. 2008 define congruence as the share of coordination needs that actual " +
            "communication met, so this shows a possible need to coordinate and no coordination that " +
            "happened. Only edges with a high enough ratio are listed"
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
        "Commits of the author on files whose main author is the owner; commits of the owner are not counted"
    ),
    LATE_NIGHT_COMMITS(
        "late_night_commits",
        "Late-Night Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.AUTHOR,
        MetricCategory.RISK,
        "Commits of the author within the late-night hours of the run in the local time of the author as " +
            "the commit records it"
    ),
    LATE_NIGHT_RATIO(
        "late_night_ratio",
        "Late-Night Commit Ratio",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.AUTHOR,
        MetricCategory.RISK,
        "Late-Night Commits divided by Commits, 0 to 1"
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
        "Table the value belongs to: the file name without prefix and extension, or summary for a field " +
            "of the summary"
    ),
    LEGEND_COLUMN(
        "column",
        "Column",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.LEGEND,
        MetricCategory.PROVENANCE,
        "Header of the column, or label of the summary field"
    ),
    LEGEND_TYPE(
        "type",
        "Type",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.LEGEND,
        MetricCategory.PROVENANCE,
        "Kind of the values: text, integer, decimal, enum or boolean"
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
        "What the value measures, its formula or definition, its unit and its source; the text of the " +
            "registry entry, also shown as comment on the header cell and as tooltip"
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
        "Version of GitLens that wrote the report"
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
        "The reference that was analysed, a branch, a tag or a commit, as given or the current commit"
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
        "Commits the filters dropped: merges plus ignored messages"
    ),
    COMMITS_FILTERED_OUT_BY_REASON(
        "commits_filtered_out_by_reason",
        "Commits Filtered Out By Reason",
        ColumnType.TEXT,
        MetricUnit.NONE,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "The dropped commits by reason, an object with merges and ignoredMessages"
    ),
    MERGES(
        "merges",
        "Merges",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "Merge commits dropped by the merge filter"
    ),
    IGNORED_MESSAGES(
        "ignored_messages",
        "Ignored Messages",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.PROVENANCE,
        "Commits dropped because the message matches an ignore pattern"
    ),
    COUPLING_COMMITS_EXCLUDED(
        "coupling_commits_excluded",
        "Coupling Commits Excluded",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.COUPLING,
        "Commits with more files than the limit for Change Coupling; they are left out of Change " +
            "Coupling only, every other table counts them"
    ),
    BUGFIX_PATTERN_COUNT(
        "bugfix_pattern_count",
        "Bugfix Pattern Count",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.FIXES,
        "Number of bugfix patterns of the run"
    ),
    BUGFIX_COMMITS_MATCHED(
        "bugfix_commits_matched",
        "Bugfix Commits Matched",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.FIXES,
        "Commits after the filters that are fixes, by the type of a ticket or by a bugfix pattern"
    ),
    COMMITS_WITH_ISSUE_KEY_RATIO(
        "commits_with_issue_key_ratio",
        "Commits With Issue Key Ratio",
        ColumnType.DECIMAL,
        MetricUnit.RATIO,
        MetricLevel.SUMMARY,
        MetricCategory.WORK,
        "Commits that name an issue key / commits after the filters, 0 to 1; empty without commits"
    ),
    COMMITS_KEYED_BY_MERGE(
        "commits_keyed_by_merge",
        "Commits Keyed By Merge",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.WORK,
        "Commits after the filters that name no issue key themselves and take the key of the merge that " +
            "brought them in; the features list them under that key"
    ),
    COMMITS_WITH_TICKET(
        "commits_with_ticket",
        "Commits With Ticket",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.WORK,
        "Commits after the filters that have at least one issue key of the kind TICKET, from their own " +
            "message or from their merge"
    ),
    COMMITS_WITH_PULL_REQUEST(
        "commits_with_pull_request",
        "Commits With Pull Request",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.WORK,
        "Commits after the filters that belong to a pull request, by their own message or by the merge " +
            "that brought them in"
    ),
    COMMITS_WITH_ANY_KEY(
        "commits_with_any_key",
        "Commits With Any Key",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.WORK,
        "Commits after the filters that have an issue key of any kind, from their own message or from " +
            "their merge"
    ),
    COMMITS_BY_AUTOMATED_AUTHORS(
        "commits_by_automated_authors",
        "Commits By Automated Authors",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.WORK,
        "Commits after the filters whose author is a bot"
    ),
    MAIN_BRANCH_COMMITS(
        "main_branch_commits",
        "Main Branch Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.WORK,
        "Commits of the read period on the chain of first parents from the analysed commit, merges " +
            "included and before the filters"
    ),
    MAIN_BRANCH_MERGE_COMMITS(
        "main_branch_merge_commits",
        "Main Branch Merge Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.WORK,
        "Those of the Main Branch Commits that are merge commits"
    ),
    MAIN_BRANCH_SQUASH_COMMITS(
        "main_branch_squash_commits",
        "Main Branch Squash Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.WORK,
        "Those of the Main Branch Commits that are no merge and close their subject with the number of a" +
            " pull request, as in (#12)"
    ),
    MAIN_BRANCH_DIRECT_COMMITS(
        "main_branch_direct_commits",
        "Main Branch Direct Commits",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.WORK,
        "Those of the Main Branch Commits that are neither; a rebase merge looks the same, because it " +
            "leaves no trace"
    ),
    COMMITS_WITH_ISSUE_TYPE(
        "commits_with_issue_type",
        "Commits With Issue Type",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.FIXES,
        "Commits after the filters with a ticket whose type is known from the file of issue types; empty" +
            " without such a file"
    ),
    BUGFIX_COMMITS_BY_TICKET(
        "bugfix_commits_by_ticket",
        "Bugfix Commits By Ticket",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.FIXES,
        "Those of the Bugfix Commits Matched that are fixes because of the type of their ticket; empty " +
            "without a file of issue types"
    ),
    ISSUE_TYPES_IN_FILE(
        "issue_types_in_file",
        "Issue Types In File",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.FIXES,
        "Tickets with a type in the file of issue types; empty without such a file"
    ),
    ISSUE_TYPES_NOT_IN_HISTORY(
        "issue_types_not_in_history",
        "Issue Types Not In History",
        ColumnType.INTEGER,
        MetricUnit.COUNT,
        MetricLevel.SUMMARY,
        MetricCategory.FIXES,
        "Those of the Issue Types In File whose key no commit after the filters has; empty without such " +
            "a file"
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
