# Changelog

All notable changes of GitLens. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), the versions follow
[Semantic Versioning](https://semver.org/). The columns and file names of the output are a contract (`schema_version` in every JSON file and in
`gitlens_summary.json`); a change of a column name or order raises the schema version and is listed here.

## [Unreleased]

## [0.5.0] - 2026-12-27

### Added

- **New HTML report:** `-f html` writes nine pages that open without a server: Summary, Risks, Metrics, Coupling, Ownership with a simulation of leaving, Authors, Commits, Work Items and Legend.
- `insight_features` has `Issue Key Kind` (pull request, ticket or unknown), `Bugfix Commits`, `Commits From Message` and `Commits From Merge`.
- New table `insight_feature_commits`: the trace from an issue key to its commits.
- New table `insight_commit_classes`: the trace from a commit to the classes it changed.
- `Lines of Code` in `classes`; `Lines of Code`, `Days Since Last Change` and `Bugfix Commit Ratio` in `packages`.
- `Automated Author` in `insight_commit_messages` and `insight_authors` marks bots, found by the new `insights.automationPatterns`.
- The summary says how the repository works: commits of the main branch by merge, squash and direct, commits with a ticket, a pull request or any key, commits by bots.
- `links` in the configuration takes addresses for commits and issue keys, for the HTML report.
- `insights.issueTypes` reads the types of the tickets from a CSV export: the ticket then decides what a fix is, the message only without a known ticket. New: `Issue Type` and `Fix Source` in `insight_commit_messages`, `Issue Type` in `insight_features`, four fields in the summary.
- The limits of `check` are in the configuration (section `check`). The run writes them into the summary, `check` and the HTML report use them, an option of `check` wins.

### Removed

- **`insight_history_risk_score`** with `History Risk Score` and `History Risk Class`: a study on eight repositories found that the score does not predict later fixes. Use `Churn Size Score`. A configuration that still names it works, with a warning.
- The rule `history-risk-refactor-ratio` of `check` with `--warn-refactor-ratio` and `--fail-refactor-ratio`, and the REFACTOR count of `diff`.

### Changed

- **Schema version 3:** `check`, `diff` and `offboard` refuse reports of version 2, so run the analysis again.
- `diff` lists the classes whose main author became inactive or active again under names of their own.
- The HTML report is a folder (about 15 MB) instead of one file, and the JAR is about 4 MB larger.
- `git blame` runs two to four times as fast on large repositories: a run on Beam with `--blame` takes about 5 minutes instead of more than 11. A run without it takes 23 seconds instead of 34.
- A commit that names a ticket also belongs to the pull request that brought it in, so `insight_features` lists more keys and some have more commits.
- A table with more rows than a sheet of Excel holds is cut in the workbook, with a warning.
- The `.gitattributes` of the analysed commit count, no longer those of the working tree or the user (Git 2.41 or newer).
- `--branch` takes a branch before a tag of the same name.
- `insight_truck_factor` has no longer a row without a name for files that are no class.
- `check` shows shares with one decimal; `scan` writes its warning to stderr; an empty list of formats is refused.
- `Commits With Pull Request` no longer depends on `insights.issueKeyPatterns`.

### Fixed

- Stacked pull requests keep their own commits, also when the dates of the merges are out of order.
- Change Coupling leaves out a mass commit whose files were moved into the selected paths later.
- The cache is not reused after a list of patterns was corrected, after `git replace` or with changed attributes, and a damaged file no longer ends the run.
- `--blame` works with `submodule.recurse=true` and counts the lines of the file, not of a text conversion.
- Runs that start together share a new salt; a salt file that cannot be read gives a message.
- `Author New To Module` takes the older of two commits with the same author date as the earlier one.
- `--until` after the last commit no longer drops commits of a clock that was ahead.
- Commits without a valid date, bare repositories without the branch of `HEAD` and paths that are not UTF-8 are read; SHA-256 repositories are refused with a message.
- Kotlin files with comments or raw strings in a file annotation get their package; a character class in a path pattern no longer matches a slash.
- The file of issue types is read with commas or line breaks in the names of other columns.
- Values exactly at `minIssueKeyShare` or `majorCutoff` and exact halves of `Fractal Value` are judged and rounded right; `Blame Lines` is empty for a file without a commit that counts.
- The HTML report tells two files with one class name apart on every page and in every link.
- A page of the report names the insights that a run left out instead of showing zeros.
- `diff` counts every file when two modules have one class name, and lists a file without a class as resolved too.
- `offboard` says when people share a name, when a person is the author of no file and when the output cannot be written.
- `check` refuses a limit that is no share from 0 to 1.
- `suggest-mailmap` joins a person with several names and addresses completely and writes UTF-8 into a file.
- The workbook keeps names such as `_x0041_`, its summary has numbers, and the limits name `changeCoupling.maxPairs`.
- `links.issueKeys` patterns are applied by the run, so every Java pattern gives its address in the report.

## [0.4.0] - 2026-12-27

### Breaking changes

- **Schema version 2:** `check`, `diff` and `offboard` refuse reports of version 1.
- **Labels instead of ids:** CSV, Excel and HTML headers are labels (`lines_churned` is `Lines Churned`), JSON keys are their camel-case form (`linesChurned`). A JSON table lists its columns with `key`, `label` and `type`; all columns are in [Files and columns](https://chriskn.github.io/gitlens/reports/files/). Names that changed their wording:

  | 0.3.1 | 0.4.0 |
  |---|---|
  | `class_fqn`, `package_name`, `repo_path` | Class, Package, File Path |
  | `commit_count_total`, `distinct_authors_total` | Commits, Authors |
  | `main_author`, `ownership_ratio` | Main Author By Commits, Main Author Commit Ratio |
  | `risk_score` | Commit Risk Score |
  | `loc`, `stable` | Lines of Code, Stable Class |
  | `window_start_date`, `window_end_date` | Read Period Start, Read Period End |

- **Removed columns:** `commit_count_window` and `distinct_authors_window`, which always equalled the totals.
- **Output folders:** CSV and JSON files are in `csv/` and `json/` (the summary too), the HTML report is `html/index.html`.
- **`History Risk Score`** is turned: 10 is now the highest risk, the classes stay the same. The limits are `refactorAbove` and `superviseAbove`; the old keys are still read.
- **Configuration and options:** durations take `d`, `w`, `m`, `y` (no longer `t` and `j`), the format `excel` is now `xlsx`, `insights.featureTags` is removed (it had no effect).
- **Author time:** late night, weekend and the dates of the people follow the author's local time, not the committer's.
- **Java 25** or newer is required.

### Changed

- A commit without a ticket key takes the keys of the merge that brought it in; new summary field `Commits Keyed By Merge`.
- A person is known by the lower-case e-mail address (or the name) in every table.
- The weight `invTruckFactor` is called `invDoaAuthorCount`; the old key is still read.
- Descriptions of the values name no limits; the limits of the run are in the HTML overview and the workbook.
- The tool is written GitLens, the JAR is `gitlens-<version>.jar`, dependencies are up to date.

### Fixed

Numbers can differ from 0.3.1 where one of these applied.

- **File history:** renames across branches, into the included paths or with unusual paths, and files added or deleted on several branches keep their history.
- **`--until`:** files, history and `Git Commit SHA` belong to one commit; commits of open branches no longer count.
- **Squash commits** titled `Merge pull request` count; the default `filters.ignoreCommitMessages` no longer holds that pattern. A `gitlens.yml` that lists it still drops them.
- **`No Issue Key`** also looks at the merge of a commit and is empty where fewer than half of the commits have a key (`insights.commitRisk.minIssueKeyShare`). `Commit Risk Score` is lower there.
- **`--since`** no longer loses commits at the start of the period when a commit on top of them has an older date (a rebase, a clock that is behind); the same holds for the lines that `--blame` counts.
- **Git settings of the user** no longer change the result (rename limit, mailmap, blame ignore file, language).
- **Dates:** early `--since` values, clock skew, odd time zone offsets, the late-night window and the bugfix storm window.
- **Caches:** blame results and shallow clones are read again when the history changed.
- **Blame and ownership:** the first commit, bare repositories, a sub-directory as input and two files with the same class name.
- **History risk:** `Blame Minor Contributors` and `Fractal Value` are empty, not 0, where they are not defined. The scores stay the same.
- **Crashes replaced by messages:** bad path patterns or durations, output that cannot be written, very long cell values, control characters in merge messages.
- **Subcommands:** tables of an earlier run are deleted; `suggest-mailmap` and `offboard` handle names and salt files correctly.
- **Smaller fixes:** no Java warnings on stderr, no `Salt ID` with `role-only`, Kotlin file annotations, a byte order mark in `gitlens.yml`, texts of legend, help and report.

## [0.3.1] - 2026-12-02

- Legend texts corrected against the primary papers; no other output changed.

## [0.3.0] - 2026-12-01

- **Added:** the metrics legend (`gitlens_metrics_legend`), which describes every column and summary field.
- **Changed:** the run is a typed pipeline with one registry of values; the output is otherwise unchanged.

## [0.2.0] - 2026-11-27

First release; it replaces the unreleased prototype.

- History from `git log`, blobs from JGit, `.mailmap`, snapshot cache, `--since`, `--until`, `--branch`.
- Class, package and Change Coupling tables and a summary as CSV, JSON, Excel and HTML.
- Insights, among them churn size, commit risk, features, authors and, with `--blame`, ownership and the Truck Factor.
- Pseudonyms for all names and addresses by default.
- Subcommands `check`, `diff`, `offboard`, `scan` and `suggest-mailmap`; configuration with `gitlens.yml`.
