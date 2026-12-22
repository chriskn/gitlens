---
title: "Packages and layers"
description: "The layers of gitlens, which layer may use which, and the rules that a test enforces."
---

# Packages and layers

The packages below `com.github.chriskn.gitlens` are layers. A layer may use only the layers listed for it; `ArchitectureTest` fails the build for any other use.

```
Root -> Cli -> Index -> Reader, Filter, Analyzer, Export, Anonymizer, Pipeline -> Config, Model
```

| Layer | May use |
|---|---|
| Root (`Main`, `GitlensCommand`) | Cli, Config, Model |
| Cli | every other layer |
| Index | Config, Pipeline, Reader, Filter, Model |
| Reader | Config, Pipeline, Anonymizer, Model |
| Filter | Config, Pipeline, Model |
| Analyzer | Config, Pipeline, Index, Model |
| Export | Model |
| Anonymizer | Config, Model |
| Pipeline | Config, Model |
| Config, Model | nothing |

Export uses only the model. That is what keeps a writer from calculating: it has nothing to calculate with except the rows it is given.

## Other rules that the build checks

- **No cycles** between packages, neither between layers nor between any two packages at any depth.
- **Libraries have one home.** JGit only in `reader`, kaml only in `config`, POI only in the Excel writer, kotlinx.html only in the HTML writer, Clikt only in `cli` and the root.
- **Steps** live in `reader`, `filter`, `index` and `analyzer`, and a step uses no other step.
- **Compute once.** Only the facts builder and the facts step use the file history and its touches, and `distinctBy` appears only in the facts builder.
- **One rule for numbers.** A number is formatted only in `MetricText`: three decimals, half up, an error for a value that is not finite.
- **One place for time.** A time from Git is a `GitTime` with an instant and an offset. A commit has two: the committer time decides the read period, the ages and the order, the author time decides the time of day, the weekend and the dates of the people. Every UTC date and every start of a UTC day comes from the time file of the model; no other file names the UTC zone.
- **The export computes no metric.** A scan of the sources finds no sum, mean, maximum or grouping in the export, except two `maxOf` of the layout of the workbook.
