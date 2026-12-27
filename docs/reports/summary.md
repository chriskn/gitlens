---
title: "Summary"
description: "The fields of json/gitlens_summary.json: which commit was analysed, which period was read, what was filtered and with which settings."
---

# Summary

`json/gitlens_summary.json` is written by every run. It says what the tables are about, so that nobody reads a count as a lifetime value when it is a count of one year. The workbook shows the same fields in its first sheet, the HTML report in its overview.

The fields in file order, each with its label and its key in JSON:

| Label | Key | What it is |
|---|---|---|
| `Schema Version` | `schemaVersion` | the version of the output contract, 3 |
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
| `Bugfix Commits Matched` | `bugfixCommitsMatched` | the commits that are fixes, by the type of their ticket or by a bugfix pattern |
| `Commits With Issue Key Ratio` | `commitsWithIssueKeyRatio` | the share of commits that name an issue key, `null` without commits |
| `Commits Keyed By Merge` | `commitsKeyedByMerge` | the commits that name no issue key themselves and take the key of the merge that brought them in; see [Features](../metrics/insights.md#features) |
| `Commits With Ticket` | `commitsWithTicket` | the commits with at least one ticket, from their message or their merge; the kinds are explained under [Features](../metrics/insights.md#features) |
| `Commits With Pull Request` | `commitsWithPullRequest` | the commits that belong to a pull request |
| `Commits With Any Key` | `commitsWithAnyKey` | the commits with a key of any kind |
| `Commits By Automated Authors` | `commitsByAutomatedAuthors` | the commits written by a bot, see `insights.automationPatterns` in [Configuration](../configuration.md) |
| `Main Branch Commits` | `mainBranchCommits` | the commits of the read period on the main branch (the chain of first parents), merges included, before the filters |
| `Main Branch Merge Commits` | `mainBranchMergeCommits` | of these the merge commits |
| `Main Branch Squash Commits` | `mainBranchSquashCommits` | of these the commits whose subject ends with `(#12)`: squash merges |
| `Main Branch Direct Commits` | `mainBranchDirectCommits` | of these the rest. A rebase merge counts here, because it leaves no trace |
| `Commits With Issue Type` | `commitsWithIssueType` | the commits with a ticket whose type is known from `insights.issueTypes.file`; `null` without a file |
| `Bugfix Commits By Ticket` | `bugfixCommitsByTicket` | the commits that are fixes because of the type of their ticket; `null` without a file |
| `Issue Types In File` | `issueTypesInFile` | the tickets in the file; `null` without a file |
| `Issue Types Not In History` | `issueTypesNotInHistory` | of these the tickets that no commit names; `null` without a file |
| `Insights Run` | `insightsRun` | the names of the insights that ran |
| `Anonymization Mode` | `anonymizationMode` | `pseudonymize`, `role-only` or `off` |
| `Salt ID` | `saltId` | the first 8 hex digits of the SHA-256 of the salt; equal ids mean equal pseudonyms. `null` without pseudonyms |
| `Config Hash` | `configHash` | a hash of the resolved configuration and of the content of the file of issue types |
| `Config` | `config` | the resolved configuration of the run as a JSON object |

The description of each field is in the [legend](legend.md), which lists the summary fields next to the columns.

## Reading a summary

- **Is the period what you meant?** `Read Period Start` and `Read Period End` bound every count. Two reports are only comparable when their periods are; `gitlens diff` says so when the starts differ.
- **How much was dropped?** `Commits Filtered Out` against `Total Commits Scanned` shows whether the filters changed the picture.
- **How does the repository work?** `Main Branch Merge Commits`, `Main Branch Squash Commits` and `Main Branch Direct Commits` show the style. With squash merges one commit stands for a whole pull request, so counts of commits are lower and `Big Bang Commit` is more frequent than in a repository that merges.
- **Same settings?** Two reports with the same `Config Hash` used the same settings. `Config` holds them, so the limits behind a value such as `Stable Class` can be read from the report itself.
- **Same people?** With pseudonyms, two reports with the same `Salt ID` name the same person with the same pseudonym.
