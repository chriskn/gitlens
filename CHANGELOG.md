# Changelog

All notable changes of gitlens. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), the versions follow
[Semantic Versioning](https://semver.org/). The columns and file names of the output are a contract (`schema_version` in every JSON file and in
`gitlens_summary.json`); a change of a column name or order raises the schema version and is listed here.

## [Unreleased]

Open points, none of them blocks a release (details at the end of Phase 15 in [`PLAN-PRD.md`](PLAN-PRD.md)):
calibration of `history_risk_score` (Checkstyle shows almost everything as OK), thresholds of `author_graph` (11,793 edges on Checkstyle),
`diff` for changed classes only, a finer `CROSS_TECH` for files of one technology, a Git SHA line in the jarlens summary, and a shared backward
walk for blame if very large repositories stay too slow.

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

### Changed

- **Durations in English units:** a duration is written with `d` (days), `w`, `m` and `y` (years). `t` and `j` are still accepted and are written as `d` and `y` when the settings are loaded, so `90t` and `90d` give the same `config` echo and the same `config_hash`. The echo and the hash of a default run differ from 0.3.1 once, because the default `90t` is now `90d`.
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

Architecture release (phase 16). The output is the same as in 0.2.0 except for one new file; `schema_version` stays 1. Compared byte for byte with the 0.2.0 jar on gitlens,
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
  computing in the export. The rules and what holds them are in `.planning/codebase/CONVENTIONS.md`.

## [0.2.0] - 2026-11-27

First release. It replaces the prototype (version 0.1.0-SNAPSHOT, never released) with the pipeline of `PLAN-PRD.md`, phases 8 to 15.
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
- **Join with jarlens** 0.14.0 on `class_fqn` or on package and `Source File`: 100 % of the classes with source on Checkstyle 14.4.0 and on gitlens itself (Kotlin).
  Run jarlens with `--merge-nested` (see the README).

### Changed

Names follow the literature where one exists (`research/METRICS-VERIFICATION.md`). They differ from the prototype:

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
