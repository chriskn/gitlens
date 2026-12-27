---
title: "Architecture"
description: "How GitLens is built: a typed pipeline from the Git history to the tables, with a registry of values and writers that only read."
---

# Architecture

GitLens reads the history of a repository and writes tables. The run is a **typed pipeline**: a sequence of steps, each of which reads results of earlier steps and produces one result under its own key. The pipeline checks the order before it runs.

```
Window -> History -> Filter -> Index -> Metrics -> Blame -> Insights -> Summary -> Writers
```

Four ideas hold the design together.

1. **Typed steps.** A step names the results it needs and the result it makes. The runner lets a step read only what it names, and the constructor of the pipeline checks the order before anything runs. See [Pipeline](pipeline.md).
2. **Compute once.** Every value of the history is computed once per run in a set of facts (`FileFacts`, `PackageFacts`, `CommitFact`, `AuthorFacts`, `CommitFacts`). Metrics and insights read the facts and never recompute them. This is why a count of commits is the same number in every table.
3. **One registry.** Name, label, type, unit, level, category and description of every value live in one enumeration, `Metric`. Tables, summary and legend read it. See [Model](model.md).
4. **Writers only write.** CSV, JSON, Excel and HTML read the rows and the registry. They calculate, aggregate and judge nothing, so all formats show the same values. A page of the HTML report shows, filters and sorts; the one value it computes is the simulation of leaving, which needs the choice of the reader and shares its test cases with `offboard`.

## Layers

The packages form layers, and a test (ArchUnit) fails the build when a layer uses one above it or when two packages depend on each other. See [Packages and layers](layers.md).

## Where things are

| Package | What it holds |
|---|---|
| `cli` | the commands, `AnalysisRunner` which builds the pipeline, the tools on reports (`check`, `diff`, `offboard`) |
| `pipeline` | `Step`, `ResultKey`, `Pipeline`, `PipelineRunner` and the keys of the model types |
| `config` | the settings, their loading and validation, durations, the keys of older versions |
| `reader` | `git log`, the history builder, the snapshot cache, blobs, blame and its cache |
| `anonymizer` | the pseudonyms |
| `filter` | the filters for commits and paths |
| `index` | the index of the source files and their class keys |
| `analyzer` | the facts, the metrics, the coupling, the blame keys, the insights and the summary |
| `model` | the data: commits, rows of the tables, the summary, the registry `Metric`, the time type |
| `export/table` | the tables, the writers for the four formats and the one rule for numbers |

## Errors

The result of a run is a sealed type, `Success` or `Failure`. An empty read period and a failing `git` end as a `Failure` with exit code 1; an invalid configuration ends before any output, also with exit code 1. A file that cannot be read is left out with a warning. See the [exit codes](../cli.md#exit-codes).
