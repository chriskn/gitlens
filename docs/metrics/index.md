---
title: "Metrics"
description: "How the values of GitLens are defined and grouped, and how to read a description."
---

# Metrics

Every value GitLens writes has one entry in a registry: a label, a type, a unit, a description and the object it describes. The tables, the summary and the [legend](../reports/legend.md) all read that entry, so a name and a description mean the same thing in CSV, JSON, Excel and HTML. These pages explain what the descriptions only state: how a value is computed, where its definition comes from, when it is empty and which choices are GitLens' own.

## Groups

| Page | Covers |
|---|---|
| [Classes and packages](classes.md) | change, fixes, authors and ownership by commits of a class and of a package |
| [Change Coupling](coupling.md) | which files change together, between classes and between packages |
| [Insights](insights.md) | churn size, repeat offenders, bugfix storms, ownership and Truck Factor, history risk, commit messages, commit risk, features, authors and the author graphs |
| [Undefined values](undefined-values.md) | when a cell is empty and why |
| [Design decisions](design-decisions.md) | what is an own choice, what follows a source, and where GitLens deliberately differs |

## Reading a description

- A **description** says what the value measures, its formula or definition, its unit and, where there is one, its source: a paper or "own choice". A description names no file, option or fixed limit; the limits of a run are in the report ([Formats](../reports/formats.md)).
- A **unit** is one of `count`, `lines`, `days`, `ratio` (a quotient), `score` or `none` (keys, names, flags, enumerations).
- A **ratio** is a decimal with three decimals, never a percentage. It lies between 0 and 1, except `Relative Churn` and `Coordination Gap Ratio`, which can exceed 1.
- A value is **relative to the read period** unless it says otherwise; see [Scope](../scope.md#the-analysed-commit-and-the-read-period).
- A **heuristic** is called one. `Commit Risk Score` and `History Risk Score` combine signals with weights that are own choices; they decide nothing. `History Risk Score` was put to the test and is [deprecated](insights.md#history-risk).
- The same label in two tables can mean two things (`Commits` of a class and of a ticket). The legend gives each table its own text.

## What GitLens does not measure

- **Quality of the code.** `History Risk Score` is not a code health score. It says nothing about the code itself, only about its history.
- **Defects.** A bugfix is a commit whose ticket is a bug or, without a known ticket, whose message matches a pattern; see [Fixes](classes.md#fixes). Neither proves a defect.
- **Hotspots in the sense of change frequency times complexity.** GitLens has no complexity. Join the tables with [jarlens](../jarlens.md) to get one.
- **Communication between people.** The author graph shows files that two people both changed and commits that name a co-author, not what they said to each other.
