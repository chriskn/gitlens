---
title: "Undefined values"
description: "When a cell of a GitLens report is empty or null, and why."
---

# Undefined values

A value that cannot be defined is **empty** in CSV, `null` in JSON and an empty cell in Excel and HTML. It is never written as 0, because 0 would say something that is not true.

| Value | Empty when |
|---|---|
| `Bugfix Commit Ratio` | the file or the package has no commit in the read period |
| `Days Since First Commit`, `Days Since Last Change` | the file or the package has no commit in the read period |
| `Main Author By Commits`, `Main Author Commit Ratio`, `Majority Author Count`, `Active Authors Ratio`, `Fractal Value` | the file has no commit in the read period, so it has no author |
| `Mean Days Between Changes` | the class has fewer than two commits, so there is no gap |
| `Stable Class` | is `false`, not empty, below two commits |
| `Avg Commit Risk Score`, `Max Commit Risk Score` | the insight `commit_risk` did not run, or no commit touched the class |
| `No Issue Key` | fewer than `insights.commitRisk.minIssueKeyShare` of the commits have an issue key, of their own or of their merge |
| `Blame Minor Contributors`, `Blame Lines` | the file was not blamed, for example a binary file |
| `Commits With Issue Key Ratio` (summary) | no commit remains after the filters |
| `Issue Type` | no ticket of the commit, or not this key, is in the file of issue types |
| `Fix Source` | the commit is no fix |
| `Commits With Issue Type`, `Bugfix Commits By Ticket`, `Issue Types In File`, `Issue Types Not In History` (summary) | the run had no file of issue types |
| `Read Period Start` (summary) | the whole history was read |
| `Salt ID` (summary) | the run had no pseudonyms |

A **class without a commit in the read period** is still a row of `gitlens_classes`: its counts are 0 and the values above are empty. A file that exists at the analysed commit but was not changed in the read period is typical for a short `--since`.

## What an empty value is not

- An empty `Main Author By Commits` is not "unknown author". It means there is no commit to look at.
- A `Fractal Value` of 0 is not empty. It means one author.
- A table that is **missing** is not a table of empty values. A table is missing when its insight did not run; see [Reports](../reports/index.md#which-tables-exist).
