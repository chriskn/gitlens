---
title: "GitLens"
description: "GitLens reads the Git history of a local repository and reports how often, by whom and together with what every file, class and package changed."
---

# GitLens

GitLens reads the history of a local Git repository and writes tables about it: per file, class and package how often and by whom it changed, which files change together, who owns them, and where the history looks risky. It runs from the command line, only reads the repository, and writes CSV, JSON, Excel and HTML.

!!! warning
    GitLens is 100 % LLM generated and was reviewed and tested from a product owner perspective. It was checked for correctness and performance on multiple repositories. There is no guarantee of any kind.

## What it answers

- **Where does the code change most**, and how recently? Commits, lines churned, age and idle time per class and package.
- **Who knows this code?** Main author by commits, degree of authorship from `git blame`, the Truck Factor of the project and of every package, files whose main author has left.
- **What changes together?** Change Coupling between classes and between packages, including files that are not JVM classes.
- **Where do fixes cluster?** Bugfix commits per class, repeat offenders and bursts of fixes.
- **How risky does a commit or a class look?** Heuristics for commits and for the history of a class, always named as heuristics and never as a verdict.
- **What belongs to a ticket?** Commits, authors and classes per ticket key.

## What it is not

GitLens measures the history, not the code. It reads no source for complexity, runs no tests and counts no defects. A bugfix is a commit whose message matches a pattern. Its keys for classes and packages are chosen so that its tables join with the output of [jarlens](https://github.com/chriskn/jarlens), which analyses the bytecode of the same code; nothing in GitLens needs jarlens. See [Join with jarlens](jarlens.md).

## Where to go

| If you want to | Read |
|---|---|
| run it for the first time | [Getting started](getting-started.md) |
| know which commits and files are read | [Scope](scope.md) |
| find an option | [CLI reference](cli.md) and [Configuration](configuration.md) |
| understand a file or a column | [Reports](reports/index.md) |
| understand a value, its formula and its source | [Metrics](metrics/index.md) |
| know what happens to names and e-mail addresses | [Privacy](privacy.md) |
| change GitLens | [Architecture](architecture/index.md) and [Development](development/contributing.md) |
