---
title: "Model"
description: "The data types of GitLens, the registry of values and how a table is defined once for all formats."
---

# Model

## Data

The `model` package holds data and nothing else: `HistoryCommit`, `FileChange`, `Identity`, `SourceFile`, the facts (`FileFacts`, `PackageFacts`, `CommitFact` for one commit, `CommitFacts` for all of them, `AuthorFacts`), the limits and outcomes of `check`, the rows of every table, `Summary`, `AnalysisResult` and the models of a run (the read period, the cached history, the filter result, the source set, the warnings). `GitTime` is the one type for a time from Git.

`AnalysisResult` is sealed. A `Success` holds the summary, the rows of the tables and the insights that ran; a `Failure` holds a message and an exit code.

## The registry

The enumeration `Metric` has one entry for every value that a report writes, with:

| Field | Meaning |
|---|---|
| `id` | the internal name, used by the registry, `--insights` and the tests |
| `label` | the header in CSV, Excel and HTML; the JSON key is its camel-case form (`key`) |
| `shortLabel` | an optional shorter header for a narrow column |
| `type`, `unit` | the type (text, integer, decimal, enum, boolean) and the unit (count, lines, days, ratio, score, none) |
| `level`, `category` | the object that the value describes and its group |
| `description` | what the value measures, its formula, its unit and its source |

Two entries may have the same `id` when the same name means something else in another table; each has its own label and description. The constructor has no default for the description, and an entry with an empty one cannot exist. The rules for descriptions are enforced by `MetricRegistryTest`: no entry starts with its own label or names a file, an option, an internal id or a fixed limit, and labels and JSON keys are unique within a table.

## Tables

A table is a `TableDef`: a file name, its columns in order, and a row order. A `Column` is a metric together with the function that reads its value from a row; its name and type come from the registry.

```kotlin
int(Metric.COMMIT_COUNT_TOTAL) { it.commitCountTotal }
```

CSV, JSON, Excel and HTML are written from the same `TableDef`, so a column exists once. The legend is built from the columns of the tables that were written and from the summary fields. `RunLimits` reads the configuration of the run and lists the limits that a reader needs next to the summary.

## Numbers

`MetricText` is the one rule: three decimals, rounded half up, a dot as the separator, an error for a value that is not finite. It has a variant for a spreadsheet cell (`rounded`), for JSON (`jsonDecimal`) and for messages to people (`percent`, whole percent). The schema version is a constant in the table writers.
