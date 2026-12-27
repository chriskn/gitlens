---
title: "Reports"
description: "The files GitLens writes, in which folder, and when each of them exists."
---

# Reports

A run writes tables about classes, packages, change coupling and the insights, a summary of the run and a legend. Every table is the same in every format: the same columns in the same order with the same values.

## The output folder

```
out/
  json/
    gitlens_summary.json            always
    gitlens_<table>.json            with -f json (the default)
  csv/
    gitlens_<table>.csv             with -f csv (the default)
    gitlens_offboarding.csv         written by gitlens offboard -o
  html/
    index.html                      with -f html: the first of nine pages
    assets/, data/                  their scripts, styles and data
  gitlens_report.xlsx               with -f xlsx
  gitlens_anon_mapping.csv          with --write-mapping
```

- The **summary** is always written, also when you ask for `csv` only. `check`, `diff` and `offboard` read the `json/` folder, so a report that is to be checked later needs `-f json`, which is part of the default.
- A run deletes the tables and reports of an earlier run that it does not write itself, for example the blame tables after a run without `--blame`. It deletes by the exact names of GitLens only; the file of `offboard`, the mapping and files of your own stay.
- The **workbook** and the **pseudonym mapping** lie in the output folder itself. The mapping holds real names, so it never sits in a folder that you pass on.
- A table that an insight would write is missing when the insight did not run. The summary lists the insights that ran (`Insights Run`).

## Which tables exist

| Table | Written when |
|---|---|
| `classes`, `packages`, `change_coupling_classes`, `change_coupling_packages` | always |
| `insight_churn_size`, `insight_repeat_offenders`, `insight_bugfix_storms` | the insights `churn_size`, `repeat_offenders` and `bugfix_storms` run (default) |
| `insight_commit_messages`, `insight_commit_risk` | the insights `commit_messages` and `commit_risk` run (default) |
| `insight_features`, `insight_feature_classes`, `insight_feature_commits`, `insight_commit_classes` | the insight `features` runs (default) |
| `insight_authors` | the insight `authors` runs (default) |
| `insight_author_graph`, `insight_cross_owner_changes`, `insight_late_night_commits` | the insight `author_graphs` runs (default) |
| `insight_ownership_doa`, `insight_truck_factor` | `--blame` |
| `insight_history_risk_score` | `--blame` |
| `metrics_legend` | always |

[Files and columns](files.md) lists the columns of every table. [Formats](formats.md) says how the formats differ. The [summary](summary.md) and the [legend](legend.md) have their own pages.

## Names and values

- A column is named by its **label**: `Lines Churned`. It is the header in CSV, Excel and HTML. In JSON the key is the label in camel case: `linesChurned`.
- Every row has a **key**: the class (`Class`), the package (`Package`) or a pair. Keys are chosen so that the tables join with each other and with the tables of [jarlens](../jarlens.md).
- Rows are sorted by their key, so two runs on the same input give the same files. The only value that differs between two such runs is `Analysis Timestamp`; the workbook also holds the time it was made.
- A value that cannot be defined is empty (CSV), `null` (JSON) or an empty cell (Excel). See [Undefined values](../metrics/undefined-values.md).

## Schema version

`Schema Version` is in the summary and in every JSON file (`schemaVersion`). It is 2. A change of a file name, a column name or the order of columns raises it, and the [changelog](https://github.com/chriskn/gitlens/blob/main/CHANGELOG.md) lists the change. `check`, `diff` and `offboard` refuse a report of another version and ask for a new run.
