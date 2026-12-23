# Changelog

All notable changes of GitLens. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), the versions follow
[Semantic Versioning](https://semver.org/). The columns and file names of the output are a contract (`schema_version` in every JSON file and in
`gitlens_summary.json`); a change of a column name or order raises the schema version and is listed here.

## [Unreleased]

### Fixed

- **Native access warning:** every run printed four `WARNING: A restricted method ...` lines to stderr (JNA, loaded by the terminal library of the command line). The manifest of the fat JAR now carries `Enable-Native-Access: ALL-UNNAMED`; stderr stays empty on a successful run.
- **Unusual paths:** a renamed file whose path contains braces, and a path with a tab, a line break, a backslash, the arrow ` => ` or a character outside the Basic Multilingual Plane (an emoji) are read as they are. The history is read with `git log -z --raw --numstat`, which writes every path verbatim and unquoted; before, such a path got a wrong name and a renamed one lost its history.
- **Rename chain across branches:** a file renamed on a branch keeps its history when the old path is changed or deleted by a commit on another branch after the rename. Before, that change started a second, unrelated file, so the renamed file showed too few commits and authors.
- **Clock skew:** a commit whose date is later than the end of the read period (the clock of its committer was ahead) no longer gives negative `days_since_first_commit` and `days_since_last_change` (they stop at 0, and so does the age in `churn_size_score`), counts as active in `active_authors_ratio`, and no longer makes the creator of a file the author of the oldest date: the creator for the DoA is the author of the first change in the history of the file.
- **Odd time zone offsets:** a commit with a time zone offset beyond ±18:00 (Git accepts it, Java does not) stopped the run with a stack trace. Its local time is now taken as UTC and one warning gives the number of such commits. The snapshot cache has a new format; old cache files are read again.
- **Late-night window:** `insights.lateNightHours` accepts a start of 0 to 23 and an end of 1 to 24 and rejects `0-24` (the whole day) and `24-0`, as its message already said. Before, both were accepted: `0-24` counted every commit as late night and `24-0` none.
- **Git configuration of the user:** `diff.renameLimit` (renames were lost above a low limit) and `mailmap.file` or `mailmap.blob` (other identities than the `.mailmap` of the repository) no longer change the result; the history is read with a rename limit of 7000 (the default of git is 1000, so a commit that moves more than about a thousand files now keeps its renames) and without these two files. If git still gives up the exhaustive rename detection for a commit, the run says so. The git version is part of the cache key, and the snapshot cache has a new format; old cache files are read again.
- **One key for a person:** with `--anonymize off` the class table, the DoA, the Truck Factor, `new_to_module` and `scan` counted a person by name and e-mail address, while `authors`, `late_night_commits`, `author_graph` and `cross_owner_changes` counted by name; the pseudonyms already used the lower-case e-mail address. Now every table uses the lower-case e-mail address, or the name if there is none, and shows the most frequent name of that key. One person with a second spelling of the name is one person; two people with the same name and different addresses are two rows. Co-authors follow the same key: `co_author_count` counts persons, so two `Co-Authored-By` trailers with one address are one co-author. `--anonymize pseudonymize` and `role-only` are unchanged.
- **Bugfix storm window:** `insights.bugfixStorm.window` is counted in UTC calendar dates from the date of the first fix of a storm, as every other period is. Before it was the only value counted in seconds, and a month was the length of the month before the end of the read period, so the same two fixes could be a storm or not depending on `--until`. A storm that ends exactly on the last day of the window is now found.
- **Blame cache:** a file is blamed again when any commit that touches it or its content changed. Before, the key was the newest of these commits, so a merge that brought in an older change left the cached blame.
- **Shallow clone:** the caches know how deep a shallow clone is. After `git fetch --deepen` or `--unshallow` the history is read and blamed again; before, the cut history was reported further.
- **Early dates:** `--since 1970-01-01`, or a duration that reaches back before it such as `60y`, read no commit at all, because git takes a small number for something else than a time. Dates are now passed in a form that git reads back exactly.
- **First commit:** with a `--since` before the first commit the lines of that commit were missing in the blame, and with `log.showRoot=false` in the configuration of the user it had no files.
- **Git configuration of the user, blame and bare repositories:** a `blame.ignoreRevsFile` changed who wrote a line, or left every file without blame values when the named file was missing. The `.mailmap` of a bare repository was ignored. Git is now started in English, so that its warnings are recognised.
- **Cut histories:** a file lost its earlier history when a second branch added it as well, when a branch deleted it and the merge kept it, or when it was renamed in a commit that `ignoreCommitMessages` drops. It showed too few commits and authors, sometimes none. The numbers of such files differ from 0.3.1.
- **Moves into the included paths:** a file that was renamed into the paths of the analysis lost the history it had outside of them. It now keeps those commits and lines, also the ones from an excluded folder.
- **`--until` (changes the output of such runs):** the files, the history and `Git Commit SHA` now belong to one commit, the last one of the first-parent line up to that day, and only commits reachable from it are read. Before, the files could come from a branch that was still open then, the summary named the tip of the branch, and commits of open branches counted. A period without a commit of the branch ends with exit code 1.
- **Two files with one class name:** in a repository with several modules the Truck Factor counted such files as one, the history risk took the ownership of the other file, the top 50 of the commit risk and `Classes` of an author mixed them up, and `offboard` showed one of the two.
- **Input below the top of the repository:** with a directory inside the repository as `-i` there were no blame values, and a salt file elsewhere in the repository was accepted.
- **Tables of an earlier run:** `check`, `diff` and `offboard` judged tables that an earlier run had left in the output folder, for example blame tables after a run without `--blame`. A run now deletes the GitLens tables and reports that it does not write itself.
- **Bad path patterns and durations:** an unclosed bracket or a reversed range in a path pattern, and a duration beyond the calendar, ended with a stack trace. They are now messages that name the key or the option; a duration is at most 1000 years.
- **Output that cannot be written:** for example a workbook that is open in Excel ended the run with a stack trace; it is now a message that names the file, with exit code 1.
- **Very long texts and the workbook:** a value above 32,767 characters, for example thousands of ticket keys in one commit, stopped the run. The cell is now cut and ends with `...`.
- **Control characters in a merge message:** the character U+0001 in the message of a merge stopped the run.
- **`suggest-mailmap` and `offboard`:** `suggest-mailmap` never named two names under one address. `offboard` created a salt file when the given one did not exist, and did not find a name with a comma or a semicolon.
- **Kotlin file annotations and byte order mark:** a file with `@file:[...]` got the package `(default)`, and a `gitlens.yml` with a byte order mark was refused.
- **Limits of this run:** the limit of a big-bang commit was missing when only `commit_messages` ran, the late-night hours when only `author_graphs` ran, and the ownership limits when only the history risk ran.
- **`role-only`:** it created a salt and reported a `Salt ID`, although its pseudonyms do not depend on one; two reports with the same id named different people. `Salt ID` is now `null`.
- **Texts of the legend, the help and the HTML report:** two words were cut in the legend (`Sorensen-Dice`, `half-life`), the HTML report said `window` for the read period, the legend described its `Column` wrongly, the range of `Commit Risk Score` holds for the default weights only, and one thing has one term now (`issue key`, `bugfix`).

### Changed

- **`insights.historyRisk.weights.invDoaAuthorCount`:** the new name of `invTruckFactor`, because the weight is applied to the number of DoA authors of a file and not to the Truck Factor. The old key is still read and reported on stderr; a file with both stops the run. `config` and `Config Hash` differ.
- **Name:** the tool is written GitLens in its texts: the HTML report, the author of the comments in the workbook, the legend, messages and the documentation. The command, the JAR, the files and the configuration keep the lower-case `gitlens`.
- **Durations in English units (breaking):** a duration is written with `d` (days), `w` (weeks), `m` (months) and `y` (years). The units `t` and `j` of 0.3 are no longer accepted; a file with `90t` or `2j` stops the run with a message that names the key. Write `90d` and `2y`. The `config` echo and the `config_hash` of a default run differ from 0.3.1 because the default `90t` is now `90d`.
- **Output folders per format (breaking):** every format writes into a folder of its name. `check`, `diff` and `offboard` read `json/` and refuse a directory of 0.3.x with a message.

  | Output | 0.3.1 | now |
  |---|---|---|
  | CSV tables | `gitlens_<table>.csv` | `csv/gitlens_<table>.csv` |
  | JSON tables | `gitlens_<table>.json` | `json/gitlens_<table>.json` |
  | summary | `gitlens_summary.json` | `json/gitlens_summary.json` (also without `-f json`) |
  | HTML report | `gitlens_report.html` | `html/index.html` |
  | `offboard -o` | `gitlens_offboarding.csv` | `csv/gitlens_offboarding.csv` |
  | workbook, pseudonym mapping | `gitlens_report.xlsx`, `gitlens_anon_mapping.csv` | unchanged |
- **Format `xlsx`:** `--formats` takes `xlsx` for the workbook. The older name `excel` is no longer accepted (breaking).
- **Features from merges:** a commit without a ticket key of its own takes the keys of the merge that brought it in. The keys of a merge come from its message with `insights.issueKeyPatterns` (`Merge branch 'feature/PROJ-123'`, `Merge pull request #12 from org/login`), also when merges and their messages are filtered out of the counts. The commits of one pull request are one feature through its number. A commit with a key of its own keeps it, and `Has Issue Key`, `Issue Keys` and `No Issue Key` still describe the message only. The summary has a new field `Commits Keyed By Merge`, and the snapshot cache has a new format. The run reads the parents of every commit and the merge messages: about 2 seconds more on Checkstyle (18,786 commits).
- **`insights.featureTags` removed (breaking):** the key was read and checked but no table used it. A file that still holds it stops the run with the unknown key error. A pattern in `insights.issueKeyPatterns` with a capture group names any identifier of a story, a backlog item or a topic.
- **Labels instead of ids (breaking):** every value has a label, which is the header of the column in CSV, Excel and HTML (`class_fqn` is `Class`, `lines_churned` is `Lines Churned`). The key in JSON is the label in camel case (`linesChurned`), in the summary too (`gitCommitSha`, `readPeriodStart`). A JSON table lists its columns with `key`, `label` and `type` and starts with `schemaVersion`. The legend has the columns `File`, `Column`, `Type`, `Unit` and `Description`. Every header cell of the workbook has a comment with the description, and the HTML report shows it as tooltip and writes the short label (`Churn`, `Days Idle`, `LOC`) in a number column. A label that was an id of another meaning got a more exact name: `main_author` is `Main Author By Commits`, `ownership_ratio` is `Main Author Commit Ratio`, `risk_score` is `Commit Risk Score`, `window_start_date` is `Read Period Start`. The join with jarlens is `g."Class" = split_part(j."Class", '$', 1)`.
  | Name in 0.3.1 | Header in CSV, Excel and HTML | Key in JSON |
  |---|---|---|
  | `class_fqn` | Class | `class` |
  | `package_name` | Package | `package` |
  | `repo_path` | File Path | `filePath` |
  | `commit_count_total` | Commits | `commits` |
  | `lines_added` | Lines Added | `linesAdded` |
  | `lines_deleted` | Lines Deleted | `linesDeleted` |
  | `lines_churned` | Lines Churned | `linesChurned` |
  | `bugfix_commit_count` | Bugfix Commits | `bugfixCommits` |
  | `bugfix_ratio` | Bugfix Commit Ratio | `bugfixCommitRatio` |
  | `days_since_first_commit` | Days Since First Commit | `daysSinceFirstCommit` |
  | `days_since_last_change` | Days Since Last Change | `daysSinceLastChange` |
  | `distinct_authors_total` | Authors | `authors` |
  | `main_author` | Main Author By Commits | `mainAuthorByCommits` |
  | `ownership_ratio` | Main Author Commit Ratio | `mainAuthorCommitRatio` |
  | `class_majority_authors` | Majority Author Count | `majorityAuthorCount` |
  | `active_authors_ratio` | Active Authors Ratio | `activeAuthorsRatio` |
  | `fractal_value` | Fractal Value | `fractalValue` |
  | `class_count` | Classes | `classes` |
  | `package_commit_count` | Commits | `commits` |
  | `package_churn_lines` | Lines Churned | `linesChurned` |
  | `package_bugfix_commits` | Bugfix Commits | `bugfixCommits` |
  | `package_distinct_authors` | Authors | `authors` |
  | `package_majority_authors` | Majority Author Count | `majorityAuthorCount` |
  | `co_changed_packages_count` | Co-Changed Packages | `coChangedPackages` |
  | `source_id` | Source | `source` |
  | `target_id` | Target | `target` |
  | `shared_commits` | Shared Commits | `sharedCommits` |
  | `source_commits` | Commits Of Source | `commitsOfSource` |
  | `target_commits` | Commits Of Target | `commitsOfTarget` |
  | `coupling_degree` | Coupling Degree | `couplingDegree` |
  | `jaccard_index` | Jaccard Index | `jaccardIndex` |
  | `coupling_type` | Coupling Type | `couplingType` |
  | `loc` | Lines of Code | `linesOfCode` |
  | `mean_days_between_changes` | Mean Days Between Changes | `meanDaysBetweenChanges` |
  | `stable` | Stable Class | `stableClass` |
  | `churn_size_score` | Churn Size Score | `churnSizeScore` |
  | `churn_size_rank` | Churn Size Rank | `churnSizeRank` |
  | `avg_risk_score` | Avg Commit Risk Score | `avgCommitRiskScore` |
  | `max_risk_score` | Max Commit Risk Score | `maxCommitRiskScore` |
  | `repeat_offender_rank` | Repeat Offender Rank | `repeatOffenderRank` |
  | `storm_count` | Bugfix Storms | `bugfixStorms` |
  | `first_storm_start` | First Storm Start | `firstStormStart` |
  | `last_storm_end` | Last Storm End | `lastStormEnd` |
  | `doa_main_author` | DoA Main Author | `doaMainAuthor` |
  | `doa_main_value` | DoA Main Author Value | `doaMainAuthorValue` |
  | `doa_author_count` | DoA Author Count | `doaAuthorCount` |
  | `doa_authors` | DoA Authors | `doaAuthors` |
  | `main_author_inactive` | DoA Main Author Inactive | `doaMainAuthorInactive` |
  | `single_author_file` | Single Author File | `singleAuthorFile` |
  | `minor_contributors_blame` | Blame Minor Contributors | `blameMinorContributors` |
  | `blame_lines` | Blame Lines | `blameLines` |
  | `scope` | Scope | `scope` |
  | `name` | Scope Name | `scopeName` |
  | `file_count` | Files | `files` |
  | `truck_factor` | Truck Factor | `truckFactor` |
  | `author_count` | Authors | `authors` |
  | `authors_before` | Authors Before | `authorsBefore` |
  | `authors_after` | Authors After | `authorsAfter` |
  | `left_without_author` | Left Without Author | `leftWithoutAuthor` |
  | `rel_churn` | Relative Churn | `relativeChurn` |
  | `history_risk_score` | History Risk Score | `historyRiskScore` |
  | `history_risk_class` | History Risk Class | `historyRiskClass` |
  | `commit_sha` | Commit SHA | `commitSha` |
  | `author` | Author | `author` |
  | `commit_date` | Commit Date | `commitDate` |
  | `files_changed` | Files Changed | `filesChanged` |
  | `lines_changed` | Lines Changed | `linesChanged` |
  | `conventional_type` | Conventional Type | `conventionalType` |
  | `bugfix` | Bugfix | `bugfix` |
  | `has_issue_key` | Has Issue Key | `hasIssueKey` |
  | `issue_keys` | Issue Keys | `issueKeys` |
  | `subject_length` | Subject Length | `subjectLength` |
  | `short_message` | Short Subject | `shortSubject` |
  | `has_body` | Has Message Body | `hasMessageBody` |
  | `co_author_count` | Co-Authors | `coAuthors` |
  | `big_bang` | Big Bang Commit | `bigBangCommit` |
  | `risk_score` | Commit Risk Score | `commitRiskScore` |
  | `late_night` | Late Night | `lateNight` |
  | `churn_size_touch` | Touches Top Churn Size Class | `touchesTopChurnSizeClass` |
  | `no_issue_key` | No Issue Key | `noIssueKey` |
  | `new_to_module` | Author New To Module | `authorNewToModule` |
  | `issue_key` | Issue Key | `issueKey` |
  | `commit_count` | Commits | `commits` |
  | `package_count` | Packages | `packages` |
  | `first_commit_date` | First Commit Date | `firstCommitDate` |
  | `last_commit_date` | Last Commit Date | `lastCommitDate` |
  | `author_a` | Author A | `authorA` |
  | `author_b` | Author B | `authorB` |
  | `shared_files` | Shared Files | `sharedFiles` |
  | `co_commits` | Co-Authored Commits | `coAuthoredCommits` |
  | `coordination_gap_ratio` | Coordination Gap Ratio | `coordinationGapRatio` |
  | `owner` | File Owner | `fileOwner` |
  | `commit_count (cross_owner_changes)` | Commits On Owned Files | `commitsOnOwnedFiles` |
  | `late_night_commits` | Late-Night Commits | `lateNightCommits` |
  | `late_night_ratio` | Late-Night Commit Ratio | `lateNightCommitRatio` |
  | `weekend_commits` | Weekend Commits | `weekendCommits` |
  | `legend: table` | File | `file` |
  | `legend: column` | Column | `column` |
  | `legend: type` | Type | `type` |
  | `legend: unit` | Unit | `unit` |
  | `legend: description` | Description | `description` |
  | `schema_version` | Schema Version | `schemaVersion` |
  | `tool_version` | Tool Version | `toolVersion` |
  | `git_commit_sha` | Git Commit SHA | `gitCommitSha` |
  | `branch` | Branch | `branch` |
  | `analysis_timestamp` | Analysis Timestamp | `analysisTimestamp` |
  | `window_start_date` | Read Period Start | `readPeriodStart` |
  | `window_end_date` | Read Period End | `readPeriodEnd` |
  | `total_commits_scanned` | Total Commits Scanned | `totalCommitsScanned` |
  | `commits_filtered_out` | Commits Filtered Out | `commitsFilteredOut` |
  | `commits_filtered_out_by_reason` | Commits Filtered Out By Reason | `commitsFilteredOutByReason` |
  | `merges` | Merges | `merges` |
  | `ignored_messages` | Ignored Messages | `ignoredMessages` |
  | `coupling_commits_excluded` | Coupling Commits Excluded | `couplingCommitsExcluded` |
  | `bugfix_pattern_count` | Bugfix Pattern Count | `bugfixPatternCount` |
  | `bugfix_commits_matched` | Bugfix Commits Matched | `bugfixCommitsMatched` |
  | `commits_with_issue_key_ratio` | Commits With Issue Key Ratio | `commitsWithIssueKeyRatio` |
  | `insights_run` | Insights Run | `insightsRun` |
  | `anonymization_mode` | Anonymization Mode | `anonymizationMode` |
  | `salt_id` | Salt ID | `saltId` |
  | `config_hash` | Config Hash | `configHash` |
  | `config` | Config | `config` |
- **Descriptions without limits:** a description names no file, option, id or fixed limit and refers to other values by their labels. The limits of the run (the stable period, the half-life, the storm size, the limits of the history risk and others) are listed in the HTML overview and below the summary in the workbook.
- **Class table without the window columns (breaking):** `commit_count_window` and `distinct_authors_window` are removed. They always equalled `commit_count_total` and `distinct_authors_total`, because only the read period is analysed. The class table has 17 columns.
- **History risk counts from calm to critical (breaking):** `History Risk Score` is 10 minus its value in 0.3.1, so 10 is the highest risk as in `Commit Risk Score`. `History Risk Class` is REFACTOR above `refactorAbove` (7.0) and SUPERVISE above `superviseAbove` (4.0), the same classes as before. The keys `refactorBelow` and `superviseBelow` are still read, turned (`10 - x`) and reported as a warning; a file with the old and the new key of one limit stops the run.
- **Schema version 2 (breaking):** `schemaVersion` is 2 in every JSON file. `check`, `diff` and `offboard` refuse a report of version 1 and ask for a new run.
- **Author time for people (breaking):** late night and weekend (`late_night`, `late_night_commits`, `weekend_commits`) follow the author's local time and offset, not the committer's, and so do the dates of the people: `first_commit_date` and `last_commit_date` in `authors`, `active_authors_ratio`, `main_author_inactive` and the order behind `new_to_module`, as in Code Maat. The read period, `since` and `until`, `window_end_date`, the ages, the order of the history and the bugfix storm stay on the committer date. The snapshot cache has a new format; old cache files are read again.
- **Build:** the fat JAR is named `gitlens-<version>.jar` (it was `gitlens-<version>-all.jar`). Dependencies: Gradle 9.9.4, Kotlin 2.5.0, Shadow 9.6.1, Clikt 5.2.1, kotlinx-serialization 1.13.0, kaml 0.104.0, Apache POI 6.0.1, kotlinx-html 0.12.0, JGit 8.0.0, SLF4J 2.0.20, JUnit 6.1.3, AssertJ 3.27.7. Java 25 or newer is required (JGit 8 is built for it). The output is unchanged.

## [0.3.1] - 2026-12-02

Corrects the texts of the legend after a review against the primary papers. Only `gitlens_metrics_legend` and the places that show it (the HTML report and the workbook) change; every other file is
equal to 0.3.0; `schema_version` stays 1.

### Changed

- **Legend texts:** no internal decision numbers, the package coupling table has its own
  descriptions (its `coupling_type` is always `CROSS_PACKAGE`), `unit` no longer lists the unused `text`, the direction of `risk_score` (higher is riskier) and of `history_risk_score` (10 is calm) is stated,
  `rel_churn` no longer claims to be the measure of Nagappan and Ball (it merges two of their numerators), the origin of the DoA weights (Fritz et al. 2010), `FA` as the first author of the read period,
  `coupling_degree` as a ratio where Code Maat reports whole percent, non-overlapping bug-fix storms, `stable` below two commits, `loc` counting every line, the committer time behind `late_night`
  and `commit_date`, and what `coordination_gap_ratio` does not measure.

## [0.3.0] - 2026-12-01

Architecture release. The output is the same as in 0.2.0 except for one new file; `schema_version` stays 1. Compared byte for byte with the 0.2.0 jar on GitLens,
Checkstyle and Apache Beam (default run, `--blame`, subsets of the insights), the only differences are the legend and the places that list it.

### Added

- **Metrics legend:** `gitlens_metrics_legend` (CSV, JSON, a sheet in the workbook, a section in the HTML report) says what every column of the written tables and every
  field of the summary means: table, column, type, unit and description (the measure, its formula or definition, its unit and its source). It is always written.
- **A registry of the values** (`model/Metric.kt`): name, type, unit, level, category and a description for every column and summary field. The tables, the summary
  tests and the legend read it; the column table of the README is checked against it.

### Changed

- **Inside only, no change in the output:** the run is a typed pipeline of steps (window, history, filter, index, facts, metrics, blame, insights, summary) instead of one long
  method; everything that follows from the history of a file is computed once (`FileFacts`); numbers are formatted in one place (`MetricText`). `check` still writes shares as whole percent.
- The README column table names every column and every summary field.
- Architecture tests: layers (with the new `pipeline` layer), no package cycles, where each library may be used, and source scans for duplicate removal, number formatting and
  computing in the export.

## [0.2.0] - 2026-11-27

First release. It replaces the prototype (version 0.1.0-SNAPSHOT, never released) with a typed pipeline.
`schema_version` is 1.

### Added

- **Reader:** the history comes from parallel `git log` processes (git 2.31 or newer), blobs from JGit. `.mailmap` is applied, merges and ignored commit messages are
  counted in the summary, a snapshot cache in `~/.gitlens/cache` is reused only for exactly the same key. `--since`, `--until` and `--branch` select the read period.
- **Privacy:** every name and e-mail address becomes a pseudonym (`pseudonymize`, a salt in `~/.gitlens/salt`), or a role number (`role-only`), or stays (`off`);
  commit messages are dropped after the patterns were applied; `--write-mapping` writes the mapping on request. A leak test covers every output format.
- **Tables** (CSV and JSON): `gitlens_classes` (19 columns), `gitlens_packages`, `gitlens_change_coupling_classes` and `gitlens_change_coupling_packages`, plus `gitlens_summary.json`.
  Files follow the rename chain, a class key is the fully qualified name or, without a JVM class, the path.
- **Formats:** Excel (`gitlens_report.xlsx`, a sheet per table) and a self-contained HTML report; all four formats show the same values.
- **Insights:** `churn_size`, `repeat_offenders`, `bugfix_storms`, `commit_messages`, `commit_risk`, `features` with the join table `feature_classes`, `authors` and
  `author_graphs` (three files) run by default; `ownership_doa` with the Truck Factor of the project and of every package (Avelino et al.) and `history_risk_score` (beta) run with `--blame`.
- **Blame:** native `git blame --incremental`, parallel, for all text files that pass the path filters, with a cache per file (key: path and the last commit that touches it).
- **Subcommands:** `check` (limits on a report, exit code 1 on violation), `diff` (two reports), `offboard` (what if authors leave), `scan` and `suggest-mailmap`.
  `check`, `diff` and `offboard` read the JSON files of an earlier run and need no repository.
- **Configuration:** `gitlens.yml` with `gitlens.yml.example` (every key and its default, kept equal to the defaults in the jar by a test); durations as `90t`, `20w`, `6m`, `2j`.
- **Join with jarlens** 0.14.0 on `class_fqn` or on package and `Source File`: 100 % of the classes with source on Checkstyle 14.4.0 and on GitLens itself (Kotlin).
  Run jarlens with `--merge-nested` (see the README).

### Changed

Names follow the literature where one exists. They differ from the prototype:

- `age_days` is `days_since_first_commit`; the hotspot insight is `churn_size` (a hotspot needs jarlens complexity); `orphan` is `main_author_inactive`;
  `knowledge_island` is `single_author_file`; `social_gravity` is `coordination_gap_ratio`; `churn_matrix` is `cross_owner_changes`; `night` commits (UTC) are
  `late_night_commits` in the committer's local time; `code_health` is `history_risk_score`.
- The terms are Truck Factor and Change Coupling.
- Tests are excluded from the analysis by default (`analysis.excludePaths`).
- `coupling_degree` is `shared / average(source_commits, target_commits)` (Code Maat); the DoA and the Truck Factor follow Avelino et al. exactly.

### Removed

- The prototype pipeline: the `analyze` command, `app-data.json`, the old exporters and analyzers, `ConfigLoader` and the Jackson dependency. SOC (Sum of Coupling) is not computed.

### Performance

Standard path, cold, on a Core Ultra 7 165U: Checkstyle 11 s, Apache Beam 37 s. With `--blame` Checkstyle needs 122 s the first time and 5 s with the blame cache, Beam about 12 minutes the first time.
