---
title: "Files and columns"
description: "Every file GitLens writes with its key and its columns, in the order of the files."
---

# Files and columns

Tables are written as `csv/gitlens_<name>.csv` and `json/gitlens_<name>.json`; the table names below omit the folder and the extension. A column is named by its label; in JSON the key is the label in camel case. What a value means is in the [legend](legend.md) and on the [metrics pages](../metrics/index.md); this page lists what exists.

| File | Key | Columns |
|---|---|---|
| `json/gitlens_summary.json` | | `Schema Version`, `Tool Version`, `Git Commit SHA`, `Branch`, `Analysis Timestamp`, `Read Period Start`, `Read Period End`, `Total Commits Scanned`, `Commits Filtered Out`, `Commits Filtered Out By Reason` (`Merges`, `Ignored Messages`), `Coupling Commits Excluded`, `Bugfix Pattern Count`, `Bugfix Commits Matched`, `Commits With Issue Key Ratio`, `Commits Keyed By Merge`, `Commits With Ticket`, `Commits With Pull Request`, `Commits With Any Key`, `Commits By Automated Authors`, `Main Branch Commits`, `Main Branch Merge Commits`, `Main Branch Squash Commits`, `Main Branch Direct Commits`, `Commits With Issue Type`, `Bugfix Commits By Ticket`, `Issue Types In File`, `Issue Types Not In History`, `Insights Run`, `Anonymization Mode`, `Salt ID`, `Config Hash` and the resolved `Config` |
| `gitlens_classes` | `Class` | `Package`, `File Path`, `Commits`, `Lines Added`, `Lines Deleted`, `Lines Churned`, `Bugfix Commits`, `Bugfix Commit Ratio`, `Days Since First Commit`, `Days Since Last Change`, `Authors`, `Main Author By Commits`, `Main Author Commit Ratio`, `Majority Author Count`, `Active Authors Ratio`, `Fractal Value`, `Lines of Code` |
| `gitlens_packages` | `Package` | `Classes`, `Commits`, `Lines Churned`, `Bugfix Commits`, `Authors`, `Majority Author Count`, `Co-Changed Packages`, `Lines of Code`, `Days Since Last Change`, `Bugfix Commit Ratio` |
| `gitlens_change_coupling_classes`, `..._packages` | `Source`, `Target` | `Shared Commits`, `Commits Of Source`, `Commits Of Target`, `Coupling Degree` (`shared / average(source, target)`), `Jaccard Index`, `Coupling Type` (`INTRA_PACKAGE`, `CROSS_PACKAGE`, `CROSS_TECH`) |
| `gitlens_insight_churn_size` | `Class` | `Package`, `Lines of Code`, `Commits`, `Days Since Last Change`, `Mean Days Between Changes`, `Stable Class`, `Churn Size Score`, `Churn Size Rank`, `Avg Commit Risk Score`, `Max Commit Risk Score` |
| `gitlens_insight_repeat_offenders` | `Class` | `Package`, `Commits`, `Bugfix Commits`, `Bugfix Commit Ratio`, `Repeat Offender Rank`: classes with many fixes |
| `gitlens_insight_bugfix_storms` | `Class` | `Package`, `Bugfix Storms`, `Bugfix Commits`, `First Storm Start`, `Last Storm End`: classes with bursts of fixes |
| `gitlens_insight_ownership_doa` (`--blame`) | `Class` or `File Path` | `Package`, `File Path`, `DoA Main Author`, `DoA Main Author Value`, `DoA Author Count`, `DoA Authors`, `DoA Main Author Inactive`, `Single Author File`, `Blame Minor Contributors`, `Blame Lines` |
| `gitlens_insight_truck_factor` (`--blame`) | `Scope`, `Scope Name` | `Files`, `Truck Factor`, `Authors` for the project and every package with a commit in the read period |
| `gitlens_insight_history_risk_score` (`--blame`, [deprecated](../metrics/insights.md#history-risk)) | `Class` | `Package`, `Relative Churn`, `Blame Minor Contributors`, `DoA Author Count`, `Fractal Value`, `DoA Main Author Inactive`, `History Risk Score` (0 to 10, 10 is the highest risk), `History Risk Class` |
| `gitlens_insight_commit_messages` | `Commit SHA` | `Author`, `Commit Date`, `Files Changed`, `Lines Changed`, `Conventional Type`, `Bugfix`, `Has Issue Key`, `Issue Keys`, `Subject Length`, `Short Subject`, `Has Message Body`, `Co-Authors`, `Big Bang Commit`, `Automated Author`, `Issue Type`, `Fix Source` (ticket or message): the hygiene of each message |
| `gitlens_insight_commit_risk` | `Commit SHA` | `Author`, `Commit Date`, `Commit Risk Score` (0 to 10, a heuristic, not validated), `Big Bang Commit`, `Late Night`, `Touches Top Churn Size Class`, `No Issue Key`, `Author New To Module` |
| `gitlens_insight_features` | `Issue Key` | `Commits`, `Authors`, `Classes`, `Packages`, `First Commit Date`, `Last Commit Date`, `Issue Key Kind` (pull request, ticket or unknown), `Bugfix Commits`, `Commits From Message`, `Commits From Merge`, `Issue Type`: one row per issue key |
| `gitlens_insight_feature_classes` | `Issue Key`, `Class` | `Package`, `Commits`: the join table from ticket to class |
| `gitlens_insight_feature_commits` | `Issue Key`, `Commit SHA` | `Key Source` (message or merge): the join table from ticket to commit |
| `gitlens_insight_commit_classes` | `Commit SHA`, `File Path` | `Class`: the join table from commit to class |
| `gitlens_insight_authors` | `Author` | `First Commit Date`, `Last Commit Date`, `Commits`, `Classes`, `Automated Author` |
| `gitlens_insight_author_graph` | `Author A`, `Author B` | `Shared Files`, `Co-Authored Commits`, `Coordination Gap Ratio` |
| `gitlens_insight_cross_owner_changes` | `Author`, `File Owner` | `Commits On Owned Files`: commits on files of other main authors |
| `gitlens_insight_late_night_commits` | `Author` | `Commits`, `Late-Night Commits`, `Late-Night Commit Ratio`, `Weekend Commits` (author-local time) |
| `gitlens_metrics_legend` | `File`, `Column` | `Type`, `Unit`, `Description`: what every column of the tables of the run and every summary field means, always written |
| `gitlens_offboarding` (written by `offboard` into `csv/`) | `Class` | `File Path`, `Authors Before`, `Authors After`, `Left Without Author` |

## Keys

- The class key `Class` is the fully qualified name from the `package` declaration and the file name. A file without a JVM class (SQL, YAML, scripts) uses its `File Path` instead. See [Scope](../scope.md#which-files-count).
- A pair, as in Change Coupling, is written with the smaller key as `Source` and the other as `Target`.
- Rows are sorted by their key.

## Notes on single tables

- **`classes` and `packages`** have a row for every class and package of the analysed commit, also those without a commit in the read period. Their values are then 0 or empty.
- **`change_coupling_classes`** lists pairs from `changeCoupling.minSharedCommits` shared commits and `changeCoupling.minCouplingDegree`. The type is `INTRA_PACKAGE` (two classes of one package), `CROSS_PACKAGE` (classes of two packages) or `CROSS_TECH` (a file without a JVM class on either side). The table of packages has only `CROSS_PACKAGE`.
- **`insight_ownership_doa`** has a row for every file, with `Class` or, for a file without a JVM class, `File Path` as key. For a file without history in the read period `DoA Author Count` is 0, `DoA Main Author Inactive` and `Single Author File` are `false`, and the other columns of the ownership are empty.
- **`insight_truck_factor`** has a row with scope `PROJECT` and one per package with a commit in the read period (scope `PACKAGE`).
- **`insight_commit_messages`** and **`insight_commit_risk`** have a row per commit of the read period after the filters. Messages are not written; only what a pattern found in them.
- **`insight_features`** has one row per issue key; **`insight_feature_classes`** is the join table from ticket to class, **`insight_feature_commits`** the one from ticket to commit. **`insight_commit_classes`** has a row for every commit after the filters, with or without a key, and every class of the analysed commit it changed, along the renames: the rows of a class are its `Commits`. A table with more rows than a sheet of Excel holds (1,048,575) is cut in the workbook, with a warning; CSV and JSON have every row.
- **`insight_authors`** and the three author tables show people as the report was written: pseudonyms unless `--anonymize off`.
- **`gitlens_offboarding`** is written by `gitlens offboard -o` into `csv/`, not by an analysis. See [Check, diff and offboard](tools.md).
