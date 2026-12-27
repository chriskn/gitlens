---
title: "Quality gates"
description: "The checks that every commit of GitLens has to pass: detekt, the coverage gates, the architecture test and the smoke test."
---

# Quality gates

`./gradlew clean check` runs all of them except the build of the documentation. It takes a few minutes. Run it before every commit.

| Gate | What it requires |
|---|---|
| **Tests** | the whole suite passes |
| **detekt** | `maxIssues: 0`. The formatting rules correct the code locally; run `./gradlew detekt` and commit what it changed. Never format by hand or with a script. In CI the correction is off, so a formatting error fails the build |
| **Coverage, global** | at least 95.6 % of the instructions, 86.8 % of the branches and 98.3 % of the lines are covered by the tests |
| **Coverage, per package** | at least 80 % of the instructions of every package; the root package (`Main.kt`) is left out |
| **Architecture test** | the layers, no cycles, the library boundaries, the steps, one place for numbers and time, no calculation in the export |
| **Pages of the report** | the type check and the tests of `report-ui/` pass; in CI every page opens in a browser without an error, a warning or a request outside its folder |
| **Smoke test** | the fat JAR starts as a process, writes its files and exits with 0 |
| **Documentation** | `mkdocs build --strict` passes, `DocsColumnsTest` finds every column in the table of the documentation and no internal name in a page |

## The rules for the gates

- **Coverage is only raised.** The gates are the measured values, floored to one decimal. When coverage improves, raise the gates in `build.gradle.kts`; never lower them to let a commit pass.
- **A new package is checked at once.** The rule per package covers every package, also a new one.
- **Suppressions have a reason.** A `@Suppress` stays next to a comment that says why. A suppression that a refactoring makes unnecessary is removed.
- **Mutation tests are not part of the build.**

## Continuous integration

The workflows run the same Gradle tasks as the check before a commit.

| Workflow | Job | What it runs |
|---|---|---|
| CI | `detekt` | `./gradlew detekt` |
| CI | `test` | `./gradlew check -x detekt`: tests, coverage gates, architecture test and smoke test |
| CI | `report-ui` | `./gradlew reportUiCheck`: the pages of the HTML report in a browser |
| CI | `ci` | passes if `detekt`, `test` and `report-ui` passed; the one required check |
| Docs | `build` | `mkdocs build --strict`; on `main` the site is then published |
| Pull request | `title`, `dependency-review` | the [title of the pull request](contributing.md#pull-requests), new dependencies |
| Release | `release` | on a tag `v<version>` on `main`: `./gradlew check`, the fat JAR, its checksum, the build provenance and the GitHub release with the notes from the changelog |

## The hook

`config/pre-commit` runs detekt only, which takes about 15 seconds. Install it by copying it to `.git/hooks/pre-commit`. The tests run by hand with `clean check` before the commit and in CI.

## Reading a failure

- A **detekt** finding names the file, the line and the rule. Run `./gradlew detekt` once: it corrects what it can, and what remains is a finding to fix.
- A **coverage** failure names the counter and the value. `build/reports/jacoco` shows which lines the tests miss.
- An **architecture** failure names the class that uses a layer it may not use.
- A **documentation** failure names the page and the word, or the column that is missing from the table.
