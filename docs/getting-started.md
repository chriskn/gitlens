---
title: "Getting started"
description: "Requirements, the first run of GitLens and a first look at the tables it writes."
---

# Getting started

## Requirements

- JDK or JRE 25 and `git` 2.31 or newer on the `PATH`. The history comes from parallel `git log` processes, blobs are read with JGit.
- A local clone with the branch you want to analyse checked out or reachable. A shallow clone works but gives a warning, because the history is cut.

## Get the JAR

Download `gitlens-<version>.jar` from the releases of the repository, or build it:

```
./gradlew shadowJar
```

The fat JAR is `build/libs/gitlens-<version>.jar`. To build a release, check out its tag first.

## First run

```
java -jar gitlens-<version>.jar -i path/to/repo -o out
```

The repository is only read. The run writes into `out`:

```
out/
  json/gitlens_summary.json
  csv/gitlens_classes.csv
  csv/gitlens_packages.csv
  csv/gitlens_change_coupling_classes.csv
  csv/gitlens_change_coupling_packages.csv
  csv/gitlens_insight_*.csv
  csv/gitlens_metrics_legend.csv
  json/gitlens_*.json
```

The summary says which commit was analysed, which period was read and which insights ran. Names and e-mail addresses are replaced by pseudonyms unless you pass `--anonymize off`; see [Privacy](privacy.md).

## More of the history, more formats

```
java -jar gitlens-<version>.jar -i repo -o out -s 12m -f csv,json,xlsx,html --blame
```

- `-s 12m` reads the last twelve months before the analysed commit. Without it the whole history is read.
- `-f` adds a workbook (`out/gitlens_report.xlsx`) and an [HTML report](reports/html.md) of nine pages (open `out/html/index.html`).
- `--blame` adds the ownership and history risk insights. They need `git blame` and take longer; see [Performance](performance.md).

## A first look at a table

Every table is a plain CSV with a header of labels:

```sql
SELECT "Class", "Commits", "Lines Churned", "Authors"
FROM read_csv_auto('out/csv/gitlens_classes.csv')
ORDER BY "Lines Churned" DESC LIMIT 10;
```

That runs in DuckDB, a spreadsheet opens the same file. [Files and columns](reports/files.md) lists every file and column; the legend `gitlens_metrics_legend` in the output says the same for the run you made.

## Check a report later

`check`, `diff` and `offboard` work on the `json/` folder of an earlier run and need no repository:

```
java -jar gitlens-<version>.jar check -i out
java -jar gitlens-<version>.jar diff out-old out
```

See [Check, diff and offboard](reports/tools.md).
