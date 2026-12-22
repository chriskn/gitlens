---
title: "Summary"
description: "The fields of json/gitlens_summary.json: which commit was analysed, which period was read, what was filtered and with which settings."
---

# Summary

`json/gitlens_summary.json` is written by every run. It says what the tables are about, so that nobody reads a count as a lifetime value when it is a count of one year. The workbook shows the same fields in its first sheet, the HTML report in its overview.

The fields in file order, each with its label and its key in JSON:

| Label | Key | What it is |
|---|---|---|
| `Schema Version` | `schemaVersion` | the version of the output contract, 2 |
| `Tool Version` | `toolVersion` | the version of GitLens that wrote the report |
| `Git Commit SHA` | `gitCommitSha` | the full SHA of the analysed commit, the one whose files the report describes (with `--until` not the tip of the branch) |
| `Branch` | `branch` | the reference that was analysed, as given |
| `Analysis Timestamp` | `analysisTimestamp` | the UTC time of the run, whole seconds |
| `Read Period Start` | `readPeriodStart` | the first day of the read period (UTC), `null` when the whole history was read |
| `Read Period End` | `readPeriodEnd` | the last day of the read period (UTC); the day that all counts of days refer to |
| `Total Commits Scanned` | `totalCommitsScanned` | the commits read in the period, before the filters |
| `Commits Filtered Out` | `commitsFilteredOut` | the commits that the filters dropped |
| `Commits Filtered Out By Reason` | `commitsFilteredOutByReason` | an object with `merges` and `ignoredMessages` |
| `Coupling Commits Excluded` | `couplingCommitsExcluded` | the commits with more files than the limit for Change Coupling; every other table counts them |
| `Bugfix Pattern Count` | `bugfixPatternCount` | the number of bugfix patterns of the run |
| `Bugfix Commits Matched` | `bugfixCommitsMatched` | the commits that a bugfix pattern matched |
| `Commits With Issue Key Ratio` | `commitsWithIssueKeyRatio` | the share of commits that name a ticket key, `null` without commits |
| `Commits Keyed By Merge` | `commitsKeyedByMerge` | the commits that name no ticket key themselves and take the key of the merge that brought them in; see [Features](../metrics/insights.md#features) |
| `Insights Run` | `insightsRun` | the names of the insights that ran |
| `Anonymization Mode` | `anonymizationMode` | `pseudonymize`, `role-only` or `off` |
| `Salt ID` | `saltId` | the first 8 hex digits of the SHA-256 of the salt; equal ids mean equal pseudonyms. `null` without pseudonyms |
| `Config Hash` | `configHash` | a hash of the resolved configuration |
| `Config` | `config` | the resolved configuration of the run as a JSON object |

The description of each field is in the [legend](legend.md), which lists the summary fields next to the columns.

## Reading a summary

- **Is the period what you meant?** `Read Period Start` and `Read Period End` bound every count. Two reports are only comparable when their periods are; `gitlens diff` says so when the starts differ.
- **How much was dropped?** `Commits Filtered Out` against `Total Commits Scanned` shows whether the filters changed the picture.
- **Same settings?** Two reports with the same `Config Hash` used the same settings. `Config` holds them, so the limits behind a class such as REFACTOR can be read from the report itself.
- **Same people?** With pseudonyms, two reports with the same `Salt ID` name the same person with the same pseudonym.
