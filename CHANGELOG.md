# Changelog

All notable changes of gitlens. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), the versions follow
[Semantic Versioning](https://semver.org/). The columns and file names of the output are a contract (`schema_version` in every JSON file and in
`gitlens_summary.json`); a change of a column name or order raises the schema version and is listed here.

## [Unreleased]

Open points, none of them blocks 0.2.0 (details at the end of Phase 15 in [`PLAN-PRD.md`](PLAN-PRD.md)):
calibration of `history_risk_score` (Checkstyle shows almost everything as OK), thresholds of `author_graph` (11,793 edges on Checkstyle),
`diff` for changed classes only, a finer `CROSS_TECH` for files of one technology, a Git SHA line in the jarlens summary, and a shared backward
walk for blame if very large repositories stay too slow.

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
