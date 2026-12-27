---
title: "Classes and packages"
description: "How the values of the class and package tables are computed: change, fixes, authors, ownership by commits and the package values."
---

# Classes and packages

`gitlens_classes` has a row per class (a source file), `gitlens_packages` a row per package. Every count is over the [read period](../scope.md#the-analysed-commit-and-the-read-period) and follows the renames of the file inside it.

## Change

| Label | Definition |
|---|---|
| `Commits` | the distinct commits that touched the file |
| `Lines Added`, `Lines Deleted` | the lines added and deleted over those commits, as Git counts them (`numstat`) |
| `Lines Churned` | `Lines Added` plus `Lines Deleted`. A changed line counts on both sides |
| `Days Since First Commit` | days from the first commit of the file in the read period to the end of the read period |
| `Days Since Last Change` | days from the last commit of the file to the end of the read period |
| `Lines of Code` | the lines of the file at the analysed commit as an editor counts them, blank lines and comments included |

- **Churn.** Studies often define code churn as the sum of added and deleted lines. Nagappan and Ball (2005) count added **plus changed** lines as "churned" and deleted lines separately. `Lines Churned` is not their measure.
- **Age.** `Days Since Last Change` is the "code age" of CodeScene: a high value means rarely changed code, stable or dormant. `Days Since First Commit` is *not* the age of the file when a start of the read period is set: it is the time since the first commit **in the period**.
- **Days** are differences of UTC calendar days. A commit that is dated after the end of the read period (a clock that ran ahead) gives 0, never a negative number.

## Fixes

| Label | Definition |
|---|---|
| `Bugfix Commits` | the commits of the file that are fixes, see below |
| `Bugfix Commit Ratio` | `Bugfix Commits` divided by `Commits`, 0 to 1 |

**One rule says what a fix is:** the type of the ticket decides, and only when no ticket of the commit has a known type does the message.

- **By the message** (always): a pattern matches (`filters.bugfixPatterns`). This is a heuristic. A pattern that is too wide counts commits that are no fix, and a project that does not write "fix" in its messages gets no fixes at all. Set the patterns of your project.
- **By the ticket** (with a file of issue types): one of the tickets of the commit is a bug. Śliwerski, Zimmermann and Zeller (2005) link bug reports of a bug database to changes through bug numbers in the message; this is the same link with an export of your tracker. The type is the opinion of whoever reported the ticket.

`Fix Source` in `gitlens_insight_commit_messages` says for every commit which of the two it was. See [Configuration](../configuration.md#types-of-tickets).

## Authors

| Label | Definition |
|---|---|
| `Authors` | the distinct people who committed to the file, after the mailmap |
| `Main Author By Commits` | the person with the highest share of the commits of the file, ties by name |
| `Main Author Commit Ratio` | that share, 0 to 1 |
| `Majority Author Count` | the smallest number of people whose commits together are more than half of the commits of the file, taking the most active first |
| `Active Authors Ratio` | the share of the authors of the file who wrote a commit anywhere in the repository within the active author period before the end of the read period |
| `Fractal Value` | `1 - sum(p²)`, with `p` the share of the commits that each author made |

- **Ownership by commits.** `Main Author Commit Ratio` is the ownership of Bird et al. (2011): the share of the commits of the contributor with the most commits. It is not ownership by blame or by degree of authorship (see [Insights](insights.md#ownership-and-truck-factor)).
- **`Majority Author Count` is not a Truck Factor.** The Truck Factor of Avelino et al. is a different procedure on a different quantity. See [Design decisions](design-decisions.md).
- **Fractal Value** follows D'Ambros, Lanza and Gall (2005), who call the same quantity fragmentation of the development effort. 0 means one author, a value near 1 many authors; it never reaches 1. It counts commits, not lines.
- **Active authors.** An author counts as active when they committed anywhere in the repository recently, not only in this file. This is why the value is not always 1: the authors of a file are authors of the read period, the activity is checked against the end of it.

## Packages

A package is the package of the `package` declaration; its row is the sum or union over its classes.

| Label | Definition |
|---|---|
| `Classes` | the number of source files of the package at the analysed commit |
| `Commits` | the distinct commits that changed at least one file of the package. A commit that changes five classes counts once |
| `Lines Churned` | the sum of `Lines Churned` over its classes |
| `Bugfix Commits` | the distinct bugfix commits that changed a file of the package |
| `Authors` | the distinct people behind those commits |
| `Majority Author Count` | as for a class, over the commits of the package |
| `Co-Changed Packages` | the number of other packages that reach the limits of [Change Coupling](coupling.md) together with this package |
| `Lines of Code` | the sum of `Lines of Code` over its classes |
| `Days Since Last Change` | days from the last commit of any of its classes to the end of the read period |
| `Bugfix Commit Ratio` | `Bugfix Commits` divided by `Commits`, 0 to 1 |

Apart from `Lines Churned` and `Lines of Code`, a package value is not the sum of its class values: a commit that touches several classes of a package counts once, and a person is one person.
