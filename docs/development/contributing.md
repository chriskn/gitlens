---
title: "Contributing"
description: "Where to put a change in GitLens, how to name things, and which documentation a change must update."
---

# Contributing

Read [Architecture](../architecture/index.md) and [Quality gates](quality-gates.md) first. Run `./gradlew clean check` before every commit.

## Where to put things

- **A column or a table:** first an entry in `Metric` (label, short label if it is long, type, unit, level, category, description), then the column in `Tables.kt` and the field in the row type under `model`. Append a column; never insert one. The legend follows by itself. Update the table on [Files and columns](../reports/files.md); `DocsColumnsTest` fails until you do.
- **An insight:** a class in `analyzer`, a step in `InsightSteps` (with its key in `InsightStage` and its entry in the collecting step), a row class in `model`, a table in `Tables` and in `Tables.all`, entries in `Metric`, the name in `KNOWN_INSIGHTS` and the keys in the configuration.
- **A value from the history:** in `FileFacts`, `PackageFacts`, `CommitFact` or `AuthorFacts`, built in `FactsBuilder` and `CommitFactsBuilder`, never computed again in an insight. This holds for a count and for what follows from it: a ratio, a number of days, a flag of a commit. Outside `FactsBuilder.kt` no `distinctBy` may stand, and `ArchitectureTest` names the values that only the builders may derive.
- **A column in a second table:** from the same field. `ComputedOnceTest` compares every column that stands in several tables, `DescriptionTest` computes values again by the words of their description; a new column with a formula gets its line there.
- **A rule of `check`:** in `CheckRules`; the command only reads the report and prints the outcome.
- **A step:** in `reader`, `filter`, `index` or `analyzer`. Its keys go to `pipeline/Keys.kt` or the stage object of the analyzer, never into the step class.
- **An option or a configuration key:** in `Settings` and `SettingsLoader`; an invalid value ends the run with exit code 1. `default-gitlens.yml` and `gitlens.yml.example` change together, and `ExampleConfigTest` checks that they are equal.
- **A page of the HTML report:** in `report-ui/src/pages`. It computes no metric: a new value is a column or a field of the summary first. A new table needs its name in `report-ui/src/data/tables.ts` and in `scripts/pageData.ts`.
- **A number in a report:** through `MetricText`. No `String.format` and no `DecimalFormat` for a value of a report.
- **A time from Git:** a `GitTime`. Every UTC date comes from the time file of the model.
- **A limit of a run that a reader needs:** in `RunLimits`, not in a description.

## Naming

- Files are PascalCase `.kt`, named after their main class. Functions and variables are camelCase, a function starts with a verb, constants are UPPER_SNAKE_CASE.
- Labels are in Title Case, a count is named by the noun (`Commits`, `Classes`), the same meaning has the same label in every table, and the JSON key is the camel-case form. A label that could be mistaken for another value says what it refers to (`Main Author By Commits` against `DoA Main Author`).
- Files of the output are `gitlens_<name>`, written in snake case.
- Tests are JUnit 5 with AssertJ, named after what they prove, one class per class, in the mirrored package.

## Commits

- One concern per commit. A **refactoring** changes no output; refactoring and feature are never in one commit. The proof is a comparison of the output of two builds, not a look at the code.
- The output contract, the file names, the column names and their order and the schema version, changes only on purpose, and then in a commit of its own that names the change and updates the changelog.
- The commit message is `type(scope): subject`, with `!` after the scope for a change that breaks a reader of the output.
- A defect that you find on the way is a commit of its own.

## Pull requests

`main` is protected: it changes only through a pull request, the check `ci` has to pass, and the pull request is squash-merged.

- The **title** becomes the commit message on `main`, so it is a conventional commit: `type: subject` or `type(scope): subject`, with the types `feat`, `fix`, `refactor`, `perf`, `test`, `docs`, `build`, `ci`, `chore` and `revert`. A workflow checks it.
- A pull request that adds a dependency with a known vulnerability of high severity fails.
- The jobs of the workflows are listed under [Quality gates](quality-gates.md#continuous-integration).

## Documentation

A fact has one place; other pages link to it. A change updates the pages in this table in the same commit.

| A change to | Updates |
|---|---|
| a column, a table, a label or a description | the registry, [Files and columns](../reports/files.md), the changelog; [Summary](../reports/summary.md) for a summary field |
| an insight or the formula of a value | [Insights](../metrics/insights.md) or [Classes and packages](../metrics/classes.md), [Design decisions](../metrics/design-decisions.md) if it is an own choice |
| Change Coupling | [Change Coupling](../metrics/coupling.md) |
| when a value is empty | [Undefined values](../metrics/undefined-values.md) |
| an option or a subcommand | [CLI reference](../cli.md), the `--help` text, the README |
| a configuration key or its default | [Configuration](../configuration.md), `default-gitlens.yml`, `gitlens.yml.example` |
| what is read: a filter, a time, a key, the mailmap | [Scope](../scope.md) |
| names, pseudonyms, the salt, the caches | [Privacy](../privacy.md) |
| a page of the HTML report | [HTML report](../reports/html.md) |
| the formats or the folders | [Formats](../reports/formats.md), [Reports](../reports/index.md) |
| `check`, `diff` or `offboard` | [Check, diff and offboard](../reports/tools.md) |
| a measurement of time | [Performance](../performance.md) |
| the join with jarlens | [Join with jarlens](../jarlens.md) |
| a source or a related tool | [Sources and related work](../sources.md) |
| a layer, a step or a rule of the build | [Architecture](../architecture/index.md), [Quality gates](quality-gates.md) |

Build the site with `mkdocs build --strict`; a broken link or a page that is not in the navigation fails it.
