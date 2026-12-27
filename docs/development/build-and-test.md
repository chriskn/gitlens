---
title: "Build and test"
description: "How to build GitLens, run its tests, the test repositories and the optional tests against large repositories."
---

# Build and test

## Build

You need JDK 25 and `git` 2.31 or newer. The Gradle wrapper is in the repository.

```
./gradlew shadowJar        # build/libs/gitlens-<version>.jar, the fat JAR
./gradlew test             # the unit and integration tests
./gradlew detekt           # static analysis, corrects the formatting
./gradlew clean check      # everything a commit needs, see Quality gates
```

detekt 1.23 does not run when Gradle itself runs on JDK 25. For `detekt` and `check`, let `JAVA_HOME` point to JDK 21; the code is still compiled and tested with JDK 25, which Gradle finds among the installed JDKs or downloads.

To build a release, check out its tag first. The project is Kotlin with Clikt (command line), kaml (YAML), kotlinx.serialization (JSON), JGit (blobs and blame) and Apache POI (Excel). The pages of the HTML report are in `report-ui/`: TypeScript and Vue, AG Grid, ECharts and Cytoscape, built with Vite. Tests use JUnit 5, AssertJ and ArchUnit; there is no mocking library.

## Tests

The tests use **real Git repositories**. `fixtures/TestRepo.kt` creates a repository in a temporary directory with commits that a test describes: author, committer, dates, files, renames, merges. The property `gitlens.home` points at a temporary directory, so a test never touches the real `~/.gitlens`. A test that does not give a committer gets one equal to the author; the tests for the [time model](../architecture/layers.md) give both.

| Level | What it proves | Where |
|---|---|---|
| reader | log parsing, renames, binary files, files that are not UTF-8, a shallow clone, blame, the caches | `reader/` |
| filter, index, config, anonymizer | each class and its edge cases | `filter/`, `index/`, `config/`, `anonymizer/` |
| metrics and insights | the values on small repositories, worked out by hand: classes, packages, coupling, ownership, the insights | `analyzer/` |
| golden files | `gitlens_classes.csv` and `gitlens_packages.csv` of the test repository "shop", byte for byte | `ClassTableTest`, `resources/golden/` |
| command line | options, exit codes, the files of a run, the folders | `CommandLineTest`, `InsightsCliTest`, `ReadingPipelineTest` |
| tools on reports | `check`, `diff`, `offboard`, `scan`, `suggest-mailmap` | `cli/` |
| export | the tables, the four formats (`FormatEquivalenceTest` compares the cells of all four), number formatting, the registry | `export/table/` |
| legend and documentation | `LegendTest` (every column and every summary field has a line), `DocsColumnsTest` (the column table of the documentation against the registry, and no internal names in the pages) | root |
| pipeline and facts | the order of steps, a missing input, a failing step, the facts against values by hand, a cache hit and a cache miss give the same output | `pipeline/`, `analyzer/`, root |
| architecture | the layers, cycles, the steps, the library boundaries, the one place for numbers and time | `ArchitectureTest` |
| HTML report | the data files against the JSON files, the legend, the trace, the simulation of leaving against the cases of `offboard`; every page and the ways of a reader in a browser | `report-ui/test/`, `report-ui/scripts/` |
| smoke test | the fat JAR as a process: start, files, exit code | `src/smokeTest` |

## The pages of the HTML report

```
./gradlew reportUiBuild    # the pages, part of every JAR
./gradlew reportUiSample   # two reports of a small repository in report-ui/sample/
./gradlew reportUiTest     # type check and unit tests on them, part of check
./gradlew reportUiCheck    # opens every page in a browser
```

Gradle downloads Node, a local one is not needed. The first build needs the network for Node and the packages. `reportUiCheck` needs Chrome or Chromium (`npx playwright-core install chromium` in `report-ui/`) and is not part of `check`; CI runs it.

## Tests against large repositories

Two tests are off by default because they need a large clone:

```
./gradlew test -Dgitlens.equivalence=true \
  -Dgitlens.equivalence.checkstyle=<path> -Dgitlens.equivalence.beam=<path> \
  --tests "*EquivalenceTest*"
```

They check the reader against a real repository, which takes about half a minute. A missing path skips the test. `-Dgitlens.blame.bench=<repo>` runs a measurement of blame.

## Comparing two builds

A change that must not change the output (a refactoring) is proved by comparing the output of the old and the new build: build the old commit in a second worktree, keep its JAR outside the repository, run both JARs on the same input with every format and with `--blame`, and compare every file byte by byte, the console output and the exit code. Zero differences. Run it on GitLens itself; before a release also on a large repository.

## The documentation

```
pip install -r requirements-docs.txt
cp CHANGELOG.md docs/changelog.md
mkdocs build --strict
mkdocs serve
```

`docs/changelog.md` is generated from `CHANGELOG.md` and not committed.
