# gitlens

gitlens reads the history of a local Git repository and reports, per file, class and package, how often and by whom it
changed, which files change together, who owns them and how risky the history looks. It is a standalone tool. Its
class and package keys are chosen so that the tables join with the output of
[jarlens](https://github.com/) (static JVM bytecode analysis), but nothing in gitlens needs jarlens.

Status: version 0.3.1 (tag `v0.3.1`, see [`CHANGELOG.md`](CHANGELOG.md)). The plan is [`PLAN-PRD.md`](PLAN-PRD.md), the requirements are
[`Anforderungsdokument Gitlens.md`](Anforderungsdokument%20Gitlens.md).

## Requirements and build

- JDK or JRE 25 and `git` 2.31 or newer on the `PATH` (the history comes from parallel `git log` processes, JGit reads blobs).
- `./gradlew shadowJar` builds `build/libs/gitlens-0.3.1.jar`. `./gradlew test` runs the tests. To build a release, check out its tag (`git checkout v0.3.1`).

## Quick start

```
java -jar gitlens-0.3.1.jar -i path/to/repo -o out
```

This writes `json/gitlens_summary.json`, the four tables and the standard insights as CSV (`out/csv/`) and JSON (`out/json/`). The repository
is only read. Names and e-mail addresses are replaced by pseudonyms unless you pass `--anonymize off` (see Privacy).

```
java -jar gitlens-0.3.1.jar -i repo -o out -s 12m -f csv,json,xlsx,html --blame     # last 12 months, all formats, with blame
java -jar gitlens-0.3.1.jar check -i out                                              # limits on an earlier report
java -jar gitlens-0.3.1.jar diff out-old out-new
java -jar gitlens-0.3.1.jar offboard -i out --remove author-1a2b3c4d
```

## Command line

| Option | Meaning | Default |
|---|---|---|
| `-i`, `--input` | the Git repository | required |
| `-o`, `--output` | the directory for the result files | required |
| `-c`, `--config` | configuration file | `<input>/gitlens.yml` if present |
| `-s`, `--since` | start of the read period, a duration or a date | full history |
| `--until` | end of the read period | the analysed commit |
| `-b`, `--branch` | branch, tag or commit | `HEAD` |
| `-f`, `--formats` | `csv`, `json`, `xlsx`, `html` | `csv,json` |
| `--insights <list or none>` | replaces the standard set of insights | standard set |
| `--blame` | adds `ownership_doa` and `history_risk_score` (they need `git blame`) | off |
| `--anonymize <pseudonymize\|role-only\|off>` | see Privacy | `pseudonymize` |
| `--anon-salt <file>` | the salt for pseudonyms | `~/.gitlens/salt` |
| `--write-mapping` | writes `gitlens_anon_mapping.csv` (pseudonym to person) | off |
| `--no-cache` | does not use or write the caches | off |
| `--bugfix-pattern <regex>` | replaces `filters.bugfixPatterns`, repeatable | |
| `--issue-key-pattern <regex>` | replaces `insights.issueKeyPatterns`, repeatable | |

A duration is a whole number plus `d` (days), `w` (weeks), `m` (calendar months) or `y` (years): `90d`, `20w`, `6m`, `2y`. `t` and `j` are accepted as older spellings of `d` and `y`.
`--since` and `--until` also take an ISO date. Dates are UTC days; the committer date decides the read period, `window_end_date` and the ages, the author date decides the time of day, the weekend and the dates of the people.

Exit codes: 0 success, 1 technical or configuration error, 2 invalid command line.

### Subcommands

| Command | What it does |
|---|---|
| `scan -i repo` | prints commits, authors, files and the time range without running analyzers (real names, no pseudonyms) |
| `suggest-mailmap -i repo` | prints `.mailmap` lines for people who appear under several names or addresses (real names) |
| `check -i out` | applies limits to a report: Truck Factor, share of inactive main authors, single-author files, REFACTOR classes. Exit 0 no failure, 1 limit violated, 2 report unreadable. `--strict` fails on warnings. Rules that need `--blame` data are skipped and named |
| `diff a b` | compares two report directories: new and resolved risk classes, Truck Factor, biggest churn gainers |
| `offboard -i out --remove <person>` | files left without an author and the new Truck Factor if the person leaves. The person is a name or pseudonym from the report, or an e-mail address with `--anon-salt` |

`check`, `diff` and `offboard` read the `json/` folder of an earlier run (`-f json`, which is in the default) and need no repository.
`offboard` and the ownership rules of `check` need a report from a run with `--blame`.

## Configuration

`gitlens.yml` overrides the defaults; the command line overrides the file. [`gitlens.yml.example`](gitlens.yml.example) lists every
key with its default (a test keeps it equal to the defaults inside the jar). A list in the file replaces the list of the
defaults completely. Unknown keys and wrong types are errors. The groups:

- `analysis`: `branch`, `since`, `until`, `includePaths`, `excludePaths` (tests, `generated`, `build`, `target`, `node_modules` are excluded by default), `activeAuthorPeriod`, `readProcesses`.
- `filters`: `ignoreMergeCommits`, `maxFilesPerCommit` (only for Change Coupling), `ignoreCommitMessages`, `bugfixPatterns`.
- `changeCoupling`: `minSharedCommits`, `minCouplingDegree`, `maxPairs`.
- `insights`: which insights run, ticket key patterns, Conventional Commit types, feature tags, big-bang limits, ownership and Truck Factor settings, windows and weights of the heuristics.
- `anonymize`: `mode`, `saltFile`.

## Output files

Every format writes into a folder of its name inside the output directory. Every table is written as `csv/gitlens_<name>.csv` (UTF-8 without BOM, comma, dot as decimal separator, three decimals, rows sorted by the
key) and as `json/gitlens_<name>.json` (`schema_version`, `table`, `columns`, `rows`). `-f xlsx` writes `gitlens_report.xlsx` with a sheet per
table, `-f html` writes the self-contained `html/index.html`. The summary `json/gitlens_summary.json` is always written; `--write-mapping` writes `gitlens_anon_mapping.csv` into the output directory itself, so that a format folder that is passed on never holds real names. All formats show the same values.

| File | Key | Columns |
|---|---|---|
| `json/gitlens_summary.json` | | `schema_version`, `tool_version`, `git_commit_sha`, `branch`, `analysis_timestamp`, `window_start_date`, `window_end_date`, `total_commits_scanned`, `commits_filtered_out`, `commits_filtered_out_by_reason` (`merges`, `ignored_messages`), `coupling_commits_excluded`, `bugfix_pattern_count`, `bugfix_commits_matched`, `commits_with_issue_key_ratio`, `insights_run`, `anonymization_mode`, `salt_id`, `config_hash` and the resolved `config` |
| `gitlens_classes` | `class_fqn` | `package_name`, `repo_path`, `commit_count_total`, `commit_count_window`, `lines_added`, `lines_deleted`, `lines_churned`, `bugfix_commit_count`, `bugfix_ratio`, `days_since_first_commit`, `days_since_last_change`, `distinct_authors_total`, `distinct_authors_window`, `main_author`, `ownership_ratio`, `class_majority_authors`, `active_authors_ratio`, `fractal_value` |
| `gitlens_packages` | `package_name` | `class_count`, `package_commit_count`, `package_churn_lines`, `package_bugfix_commits`, `package_distinct_authors`, `package_majority_authors`, `co_changed_packages_count` |
| `gitlens_change_coupling_classes`, `..._packages` | `source_id`, `target_id` | `shared_commits`, `source_commits`, `target_commits`, `coupling_degree` (`shared / average(source, target)`), `jaccard_index`, `coupling_type` (`INTRA_PACKAGE`, `CROSS_PACKAGE`, `CROSS_TECH`) |
| `gitlens_insight_churn_size` | `class_fqn` | `package_name`, `loc`, `commit_count_total`, `days_since_last_change`, `mean_days_between_changes`, `stable`, `churn_size_score`, `churn_size_rank`, `avg_risk_score`, `max_risk_score` |
| `gitlens_insight_repeat_offenders` | `class_fqn` | `package_name`, `commit_count_total`, `bugfix_commit_count`, `bugfix_ratio`, `repeat_offender_rank`: classes with many fixes |
| `gitlens_insight_bugfix_storms` | `class_fqn` | `package_name`, `storm_count`, `bugfix_commit_count`, `first_storm_start`, `last_storm_end`: classes with bursts of fixes |
| `gitlens_insight_ownership_doa` (`--blame`) | `class_fqn` or `repo_path` | `package_name`, `repo_path`, `doa_main_author`, `doa_main_value`, `doa_author_count`, `doa_authors`, `main_author_inactive`, `single_author_file`, `minor_contributors_blame`, `blame_lines` |
| `gitlens_insight_truck_factor` (`--blame`) | `scope`, `name` | `file_count`, `truck_factor`, `author_count` for the project and every package |
| `gitlens_insight_history_risk_score` (`--blame`, beta) | `class_fqn` | `package_name`, `rel_churn`, `minor_contributors_blame`, `doa_author_count`, `fractal_value`, `main_author_inactive`, `history_risk_score` (0 to 10, 10 is calm), `history_risk_class` |
| `gitlens_insight_commit_messages` | `commit_sha` | `author`, `commit_date`, `files_changed`, `lines_changed`, `conventional_type`, `bugfix`, `has_issue_key`, `issue_keys`, `subject_length`, `short_message`, `has_body`, `co_author_count`, `big_bang`: the hygiene of each message |
| `gitlens_insight_commit_risk` | `commit_sha` | `author`, `commit_date`, `risk_score` (0 to 10, a heuristic, not validated), `big_bang`, `late_night`, `churn_size_touch`, `no_issue_key`, `new_to_module` |
| `gitlens_insight_features` | `issue_key` | `commit_count`, `author_count`, `class_count`, `package_count`, `first_commit_date`, `last_commit_date`: one row per ticket |
| `gitlens_insight_feature_classes` | `issue_key`, `class_fqn` | `package_name`, `commit_count`: the join table from ticket to class |
| `gitlens_insight_authors` | `author` | `first_commit_date`, `last_commit_date`, `commit_count`, `class_count` |
| `gitlens_insight_author_graph` | `author_a`, `author_b` | `shared_files`, `co_commits`, `coordination_gap_ratio` |
| `gitlens_insight_cross_owner_changes` | `author`, `owner` | `commit_count`: commits on files of other main authors |
| `gitlens_insight_late_night_commits` | `author` | `commit_count`, `late_night_commits`, `late_night_ratio`, `weekend_commits` (author-local time) |
| `gitlens_metrics_legend` | `table`, `column` | `type`, `unit`, `description`: what every column of the tables of the run and every summary field means, always written |
| `gitlens_offboarding` (written by `offboard` into `csv/`) | `class_fqn` | `repo_path`, `authors_before`, `authors_after`, `left_without_author` |

The class key is the fully qualified class name from the `package` declaration and the file name; a file without a JVM class (SQL, YAML, scripts)
uses its `repo_path`. Nested classes are folded into their top-level class. The definitions, formulas and sources are in
[`PLAN-PRD.md`](PLAN-PRD.md) (sections 2.7 and 6) and [`research/METRICS-VERIFICATION.md`](research/METRICS-VERIFICATION.md).

## Join with jarlens (DuckDB)

jarlens writes `Class`, `Package` and, since 0.14.0, `Source File` to `classes.csv`. Run jarlens with `--merge-nested`: gitlens counts a top-level class together with everything nested
in its file, so the jarlens values should cover the same code. Without the option the complexity of a class whose logic sits in nested classes (a sealed interface with data classes, a Kotlin `Companion`) is
counted too low; on gitlens itself 40 of 159 classes get a different `WMC` (for example `AnalysisResult` 0 against 47, `GitCli` 43 against 67). The hit rate of the join is the same. Join on the class name; the cut of the nested-class
suffix is only needed for a report without the option:

```sql
SELECT j."Class", j."WMC", g.commit_count_total, g.lines_churned,
       g.commit_count_total * j."WMC" AS hotspot
FROM read_csv_auto('jarlens/classes.csv') j
JOIN read_csv_auto('gitlens/csv/gitlens_classes.csv') g ON g.class_fqn = split_part(j."Class", '$', 1)
WHERE j."Class" NOT LIKE '%$%'
ORDER BY hotspot DESC LIMIT 20;
```

For Kotlin files whose class is named `FileNameKt`, or several classes in one file, join on package and file name instead (checked on gitlens itself: 41 of 159 classes match by name, 118 only this way, none are missing). A row of `gitlens_classes` belongs to a **file**, so all classes of a file share its values:

```sql
JOIN read_csv_auto('gitlens/csv/gitlens_classes.csv') g
  ON g.package_name = j."Package" AND regexp_extract(g.repo_path, '[^/]+$') = j."Source File"
```

The two reports must come from the same state of the code: analyse the tag of the JAR (`-b <tag>`). `research/phase11/join_check.py` measures how many
classes of a jarlens report find a row; on Checkstyle 14.4.0 it is 100 % of the classes with source (the generated ANTLR classes have none).

## Privacy

By default every name and e-mail address becomes a pseudonym `author-xxxxxxxx` (HMAC with a salt that is created once in `~/.gitlens/salt`, never in the
repository or the output); commit messages are dropped after the patterns were applied. The same salt gives the same pseudonyms in every
run, file and insight. `role-only` numbers the authors by first appearance, `off` keeps real names. The caches live in `~/.gitlens/cache` and hold no names
in a pseudonymized run. A test searches every output format, the console, the salt and the cache for names and commit text. `scan` and `suggest-mailmap` print real names on purpose.

## How long it takes

On a laptop with a Core Ultra 7 165U, standard path (standard insights, no blame, no cache), cold:

| Repository | Commits (without merges) | Time |
|---|---|---|
| Checkstyle | 18.018 | 11 s (with a warm cache about 4 s) |
| Apache Beam | 36.826 | 37 s (with a warm cache about 8 s) |

`--blame` adds `git blame` per text file: Checkstyle about 2 minutes, Beam about 12 minutes the first time; later runs blame only files that changed
(a cache per file), Checkstyle then needs about 5 s. `-s` shortens blame as well. `git commit-graph write --reachable --changed-paths` speeds `git blame` up
but writes into the repository, so gitlens does not do it for you.

## Names

The names follow the literature where one exists ([`research/METRICS-VERIFICATION.md`](research/METRICS-VERIFICATION.md)). They differ from the early prototype:

| Prototype | Now |
|---|---|
| `age_days` | `days_since_first_commit` |
| hotspot | `churn_size` (a hotspot needs jarlens complexity, see the join) |
| orphan | `main_author_inactive` |
| knowledge island | `single_author_file` |
| social gravity | `coordination_gap_ratio` |
| churn matrix | `cross_owner_changes` |
| night commits (UTC) | `late_night_commits` (author-local time) |
| Code Health | `history_risk_score` (CodeScene uses "Code Health" for a source-code measure) |
| bus factor | Truck Factor |
| co-change, logical coupling | Change Coupling |

SOC (Sum of Coupling) is not computed.

## Development

- Tests: JUnit 5 with AssertJ. Opt-in acceptance tests: `./gradlew test -Dgitlens.equivalence=true` (reader on Checkstyle and Beam, needs both repositories next to the project) and
  `./gradlew test -Dgitlens.blame.bench=<repo> --tests "*BlameBenchTest*"` (blame measurement).
- Layers (checked by `ArchitectureTest`, which also forbids package cycles and fixes where each library may be used): `pipeline`, `reader`, `filter`, `index`, `analyzer`, `export`, `anonymizer`, `config`, `model`, `cli`; see PLAN-PRD section 3 and [`.planning/codebase/ARCHITECTURE.md`](.planning/codebase/ARCHITECTURE.md). Every column has an entry with a description in `model/Metric.kt`; `gitlens_metrics_legend` shows them in each report.
- Releases: the version is `version` in `build.gradle.kts` and is shown by `--version`. A release is a commit that sets the version, moves the entries of
  `[Unreleased]` in [`CHANGELOG.md`](CHANGELOG.md) under the new version and passes `./gradlew clean test` in a fresh checkout, tagged with an annotated tag (`git tag -a v0.3.0 -m "..."`).
  Changes of a column name or order raise `schema_version` and are listed as such.
- Other documents: [`CHANGELOG.md`](CHANGELOG.md) (what changed in which version), [`.planning/STATE.md`](.planning/STATE.md) (current state), [`.planning/codebase/CONVENTIONS.md`](.planning/codebase/CONVENTIONS.md) (rules and what holds them), [`PLAN.md`](PLAN.md) (prototype plan, kept as history), [`research/`](research/) (literature, metric verification, measurements).
