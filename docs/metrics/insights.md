---
title: "Insights"
description: "The insights of GitLens one by one: what each table holds, how its values are computed and which parts are heuristics."
---

# Insights

An insight is an analysis on top of the class and package tables. The standard set runs by default; `--blame` adds the two insights that need `git blame`, and `--insights` or `insights.enabled` chooses the set. Each insight writes one or more files `gitlens_insight_<name>`; see [Reports](../reports/index.md#which-tables-exist).

| Insight | Standard | Key | Question |
|---|---|---|---|
| [churn_size](#churn-size) | yes | class | Which classes change often, are large and changed recently? |
| [repeat_offenders](#repeat-offenders) | yes | class | Which classes were fixed again and again? |
| [bugfix_storms](#bugfix-storms) | yes | class | Which classes had bursts of fixes? |
| [ownership_doa](#ownership-and-truck-factor) | `--blame` | class | Who knows a file, and how many people can leave? |
| [history_risk_score](#history-risk) | `--blame` | class | Where does the history of a class look risky? |
| [commit_messages](#commit-messages) | yes | commit | How good are the messages? |
| [commit_risk](#commit-risk) | yes | commit | Which commits look risky? |
| [features](#features) | yes | ticket | What belongs to a ticket? |
| [authors](#authors) | yes | author | Who was active when, and on how much? |
| [author_graphs](#author-graphs) | yes | author | Who works on the same files? |

## Churn size

`gitlens_insight_churn_size`: one row per class with its size and a score.

- `Lines of Code` is the number of lines of the file at the analysed commit as an editor counts them, blank lines and comments included. It is read from the Git object, so the insight needs no blame.
- `Mean Days Between Changes` is the days between the first and the last commit divided by the number of gaps (commits minus one). It is empty below two commits. `Stable Class` is true when it is at least `insights.stableMeanPeriod`.
- `Churn Size Score` is `Commits x ln(1 + Lines of Code) x 2^(-d / h)`, with `d` the `Days Since Last Change` and `h` the half-life `insights.churnSize.halfLife`. A class that was last changed one half-life ago counts half. "Churn" here means the change frequency, the number of commits, as Tornhill uses it, not `Lines Churned`.
- `Churn Size Rank` is 1 for the highest score, ties by class.
- `Avg Commit Risk Score` and `Max Commit Risk Score` aggregate the [commit risk](#commit-risk) of the commits that touched the class.

It is **not a hotspot** in the sense of Tornhill, change frequency times complexity, because it has no complexity. The hotspot comes from the [join with jarlens](../jarlens.md). The half-life is an own choice.

## Repeat offenders

`gitlens_insight_repeat_offenders` lists the classes with at least `insights.repeatOffenders.minCommits` commits and at least one fix. `Repeat Offender Rank` orders them by `Bugfix Commits`, then `Bugfix Commit Ratio`, both descending, then class: 1 is the worst. The minimum is an own choice. What counts as a fix is one rule, see [Fixes](classes.md#fixes).

## Bugfix storms

`gitlens_insight_bugfix_storms` lists the classes that had a storm: at least `insights.bugfixStorm.minFixes` fix commits within `insights.bugfixStorm.window`, counted in UTC calendar dates from the first fix of the storm. A storm starts at a fix and takes every fix up to the end of the window. Storms do not overlap: the next one starts at a fix after the last fix of the previous one. `Bugfix Storms` is their number, `First Storm Start` the date of the first fix of the first storm and `Last Storm End` the date of the last fix of the last storm. `Bugfix Commits` counts all fixes of the class. Both parameters are own choices without a source.

## Ownership and Truck Factor

The insight `ownership_doa` needs `--blame` and writes two tables.

**Degree of authorship.** `DoA Main Author Value` is the degree of authorship (DoA) of the main author, `DoA = 3.293 + 1.098 FA + 0.164 DL - 0.321 ln(1 + AC)`. The formula and its weights are those of Avelino et al. (2016), who took the weights from Fritz et al. (2010), a regression on developers' ratings of their own knowledge on other systems.

- `FA` is 1 for the author of the first change in the read period, which is the creator of the file when the whole history is read.
- `DL` is the number of commits of the author to the file, `AC` the number of commits of all others.

**Authors of a file.** `DoA Authors` lists the people whose DoA is at least 3.293 and above 0.75 of the highest DoA of the file, and `DoA Author Count` counts them. Avelino et al. tuned both values by hand on 120 files and compared them with `git blame`; they call authorship "not a strict notion". `DoA Main Author` is the person with the highest DoA.

**Other columns.**

- `DoA Main Author Inactive` is true when that person wrote no commit anywhere in the repository within `insights.mainAuthorInactivePeriod` before the end of the read period (by author date). It is not the "orphan" of Avelino, where all authors are gone.
- `Single Author File` is true when exactly one person changed the file in the read period.
- `Blame Minor Contributors` counts the people with less than `insights.ownership.majorCutoff` of the lines that survive in the analysed commit (by `git blame`). Bird et al. (2011) count commits per binary over the whole history, so the two can differ.
- `Blame Lines` is the number of lines attributed by blame within the read period.

**Truck Factor.** `gitlens_insight_truck_factor` has a row for the project (`PROJECT`) and one for every package with a commit in the read period (`PACKAGE`). Files without a class have no package and count for the project only. The Truck Factor is the number of people who must leave before fewer than `insights.truckFactor.coverage` of the files still have an author: the algorithm of Avelino et al. removes the person with the most files, again and again, and counts the removals. `Files` counts the files of the scope, `Authors` the people who are authors of at least one.

## History risk

!!! warning "Deprecated"

    This insight will be removed in a later version. It does not find the classes that need fixes; use [`Churn Size Score`](#churn-size) for that.

A study took eight open source repositories (Beam, Checkstyle, detekt, Dubbo, JUnit, Kafka, Ktor, OkHttp) as they were 1, 3 and 5 years ago and counted the fixes of each class in the following 12 months; 22 of the 24 cases had at least 30 fixes.

| Value | Rank correlation with later fixes | Later fixes in the top 20 % of the classes |
|---|---|---|
| `History Risk Score` | 0.15 | 37 % |
| `Lines of Code` | 0.32 | 50 % |
| `Churn Size Score` | 0.30 | 47 % |
| `Bugfix Commits` | 0.26 | 44 % |
| `Commits` | 0.24 | 43 % |

Few authors by DoA and an inactive main author went with fewer later fixes, not more. The best other weights reached 0.25 on repositories they were not chosen on, by using `Blame Minor Contributors` alone. Fixes were recognised by the message of their commit. The study did not test whether the score finds lost knowledge.


`gitlens_insight_history_risk_score` combines five signals of the history of a class:

- `Relative Churn`: `Lines Churned` divided by `Lines of Code` (by 1 for an empty file). It is inspired by the relative churn of Nagappan and Ball (2005), who divide churned lines and deleted lines separately; this column merges the two numerators and claims none of the results of the paper.
- `Blame Minor Contributors`, the inverse of `DoA Author Count` (`1 / max(1, count)`), `Fractal Value` and `DoA Main Author Inactive`.

A value that is not defined counts as 0 in the score and stays empty in its column: `Blame Minor Contributors` of a file that was not blamed and `Fractal Value` of a class without a commit.

Each signal becomes a Z-score over all classes of the run, the Z-scores are summed with the weights `insights.historyRisk.weights`, and the sum is scaled between the best and the worst class of the run to `History Risk Score`, 0 to 10, **10 is the highest risk**. The score is therefore relative: it ranks the classes of one run and cannot be compared between repositories or between runs. A run with one class gives 0.

`History Risk Class` is REFACTOR above `insights.historyRisk.refactorAbove`, SUPERVISE above `superviseAbove`, otherwise OK. The weights and the two limits are own choices. The name is deliberate: CodeScene uses "Code Health" for a measure of the source code, and this score says nothing about the code.

## Commit messages

`gitlens_insight_commit_messages`: one row per commit with the facts that the messages give, never the text.

- `Conventional Type` is the Conventional Commits type of the subject (`fix`, `feat` and so on) when it is one of `insights.conventionalCommits.types`, in lower case.
- `Bugfix`, `Has Issue Key`, `Issue Keys` (upper case, separated by `;`), `Subject Length`, `Short Subject` (below `insights.commitMessages.shortMessageLength`), `Has Message Body`, `Co-Authors` (the number of persons that `Co-Authored-By` trailers name) and `Big Bang Commit`.
- `Files Changed` and `Lines Changed` after the path filter.

## Commit risk

`gitlens_insight_commit_risk` rates each commit by flags and sums the weights of the flags that apply. **It is a heuristic and not validated.** The weights are own choices (`insights.commitRisk.weights`), and with the defaults the sum is 0 to 10 (0 to 8.5 where `No Issue Key` is empty).

| Flag | Is true when | Basis |
|---|---|---|
| `Big Bang Commit` | the commit changes more files or lines than `insights.bigBang` allows | Size and spread of a change are risk factors in the models of Kamei et al. (2013); but Hindle et al. (2008) find that large commits are mostly restructurings, so a big commit is not a risky one by itself |
| `Late Night` | the commit was written within `insights.lateNightHours` in the local time of the author | Eyolfson et al. (2011) found commits between midnight and 4 AM buggier in two projects, a correlation and no proof of cause |
| `Touches Top Churn Size Class` | the commit changes one of the 50 classes with the highest `Churn Size Score` | own choice |
| `No Issue Key` | neither the commit nor the merge that brought it in names an issue key. Empty, and without weight, when fewer than `insights.commitRisk.minIssueKeyShare` of the commits have a key: where nobody uses keys, a missing one says nothing | no source found; own choice, the share too |
| `Author New To Module` | the author wrote no earlier commit (by author date) in the read period in a directory that the commit touches; of two commits with the same author date the older one in the history counts as earlier | own heuristic, after the experience measures of Mockus and Weiss (2000) |

A module here is a directory. `Big Bang Commit` follows `insights.bigBang`, not `filters.maxFilesPerCommit`.

## Features

`gitlens_insight_features` has a row per key, `gitlens_insight_feature_classes` a row per key and class, `gitlens_insight_feature_commits` a row per key and commit. `gitlens_insight_commit_classes` continues the trace from every commit to the classes it changed. A **feature** is the set of commits with the same key, nothing more: a ticket is not a business feature, and one feature can be several tickets. The insight serves two uses: to find the commits that belong together, and to find ticket numbers and other story or backlog identifiers.

**Where a key comes from**

- **The message of the commit.** The keys come from `insights.issueKeyPatterns` applied to the message. With a capture group, group 1 is the key, so a pattern such as `\[(STORY-\d+)\]` or `(?i)\b(checkout)\b` makes any identifier or topic a key; keys are written in upper case, so `proj-1` and `PROJ-1` are one. `#12` and `GH-12` are two keys.
- **The merge that brought the commit in.** A commit takes from its merge the keys of every kind that its own message does not name: a commit `PROJ-1 ...` that arrived with pull request `#12` belongs to both. The keys of a merge come from its message with the same patterns, for example `Merge branch 'feature/PROJ-123'` or `Merge pull request #12 from org/login`. This works even when the commits themselves say nothing, and `filters.ignoreCommitMessages` does not hide the message of a merge for this purpose. The commits of one pull request are one feature through its number.

`Key Source` in `feature_commits`, and `Commits From Message` and `Commits From Merge` per key, say which way it was. The summary counts the commits that have a key only through their merge (`Commits Keyed By Merge`), so you can see how much of the result rests on it.

**What a key stands for** (`Issue Key Kind`)

| Kind | When |
|---|---|
| `PULL_REQUEST` | the number closes the subject of a commit, as in `Add login (#12)`, or stands in `Merge pull request #12`, anywhere in the read period |
| `TICKET` | the key is more than a number: `PROJ-12`, or whatever your own pattern finds |
| `UNKNOWN` | any other `#12` or `GH-12`: GitHub counts issues and pull requests together, and the message does not say which it is |

**Which commits a merge brought in.** The mainline is the chain of first parents from the analysed commit. A merge takes the commits that are reachable from its second and further parents and are not on the mainline. For a branch merged into a branch the inner merge takes only what it added: commits that the outer branch had before belong to the outer merge. The order follows the history and not the dates of the merges. A merge of the mainline into a branch takes nothing. A merge without a key takes nothing. Squash and rebase workflows leave no merge commit, so their commits have a feature only through a key in the message.

**Limits**

- A commit with several keys counts for each, a commit without any key belongs to no feature.
- `filters.maxFilesPerCommit` does not apply: a ticket can touch many files.
- The read period applies. A ticket whose commits lie partly before `--since` appears with fewer commits.
- A long-lived branch that is merged with a key in its message gives all its commits that key.
- The default pattern `[A-Z][A-Z0-9]+-\d+` also matches `UTF-8` or `SHA-256`. Narrow it to the prefixes of your project.
- `Has Issue Key` and `Issue Keys` describe the message and ignore the merge; `No Issue Key` looks at both.

## Authors

`gitlens_insight_authors` has a row per person: the date of the first and of the last commit (by author date) in the read period, the commits and the classes they changed. People are shown as pseudonyms unless `--anonymize off`.

## Author graphs

The insight `author_graphs` writes three tables.

- **`insight_author_graph`:** an edge between two people with `Shared Files` (the files both changed, the "communication" of Code Maat), `Co-Authored Commits` (commits of one of them that name the other in a `Co-Authored-By` trailer) and `Coordination Gap Ratio`, `Shared Files` divided by `Co-Authored Commits` (by 1 when there are none). Only edges with enough shared files and a high enough ratio are listed.
- **`insight_cross_owner_changes`:** commits of an author on files whose main author by commits is someone else (`File Owner`). The owner is the commit-based main author, so the table needs no blame.
- **`insight_late_night_commits`:** per person the commits, the `Late-Night Commits` and their share, and the `Weekend Commits` on a Saturday or Sunday, all in the local time of the author.

The ratio of the graph is an approximation. Cataldo et al. (2008) define congruence as the share of coordination needs that actual communication met; two people who changed the same files show a possible need to coordinate, and a co-author trailer is a weak sign of coordination that happened. The table is no measure of communication.
