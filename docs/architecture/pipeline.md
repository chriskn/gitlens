---
title: "Pipeline"
description: "The stages of a GitLens run, the steps in each and what each step reads and produces."
---

# Pipeline

`AnalysisRunner` builds the stages, `PipelineRunner` runs their steps in order. A step is a class with a name, the keys of the results it needs (`needs`) and the key of the result it produces. The constructor of `Pipeline` checks that every step finds its inputs before it, and the runner lets a step read only the results that it names.

| Stage | Steps (package) | Result |
|---|---|---|
| Window | `ResolveWindowStep` (`reader`) | the analysed commit and the read period |
| History | `LoadHistoryStep` (`reader`) | the history after reading, features of the messages, the mailmap and the pseudonyms |
| Filter | `FilterCommitsStep` (`filter`) | the commits that remain and the counts of what was dropped |
| Index | `IndexSourcesStep` (`index`) | the source files of the analysed commit with their class keys |
| Metrics | `FactsStep`, `ClassRowsStep`, `CouplingStep`, `PackageRowsStep` (`analyzer`) | the facts, the rows of classes, the Change Coupling, the rows of packages |
| Blame | `TextFilesStep` (`index`), `BlameKeysStep`, `BlameByAuthorStep` (`analyzer`), `BlameStep` (`reader`) | only with `ownership_doa` or `history_risk_score`: the text files, a cache key per file, the blame, the lines per author |
| Insights | `InsightSteps.of(enabled)` (`analyzer`) | one step per enabled insight and a step that collects them; an insight that is not enabled has no step |
| Summary | `SummaryStep` (`analyzer`) | the summary |

Reading, mailmap and pseudonyms are one step, `LoadHistoryStep`, because the snapshot cache stores the history after exactly these. The blame stage has four steps because no layer may see the reader and the analyzer at the same time.

## Rules for steps

- A step lives in `reader`, `filter`, `index` or `analyzer`, and uses no other step.
- The key of a model type is in `pipeline/Keys.kt`, the key of an analyzer type in the analyzer (`MetricsStage`, `InsightStage`, `SummaryStage`), never in a step class.
- Warnings travel through a collector that is an input of the run.

## Facts

`FactsStep` builds, from the filtered commits, the touches of every file along its renames (`FileHistory`) and from them once the `Facts`:

- `FileFacts` per file: distinct commits, dates, lines, bugfixes and their ratio, the days since the first and the last change, the statistics of the authors and the commits for Change Coupling;
- `PackageFacts`: the union of the commits of its files, not the sum of the classes;
- `CommitFact` per commit: lines, the marks (bugfix, big bang, late night, weekend, key) and the classes it changed;
- `AuthorFacts` per author: the commits, the first and the last date;
- `CommitFacts`: the counters over all commits.

Only `FactsBuilder` and `FactsStep` use `FileHistory` and the touches, and only `FactsBuilder` removes duplicate commits. Every metric and every insight reads the facts.

## After the pipeline

`AnalysisRunner.write` takes the result and writes the formats that were asked for; see [Reports](../reports/index.md). The commands `check`, `diff` and `offboard` do not run the pipeline. They read the JSON files of an earlier run through `ReportReader`; `scan` and `suggest-mailmap` read the history only.
