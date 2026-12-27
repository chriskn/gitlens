---
title: "Configuration"
description: "Every key of gitlens.yml with its meaning and default, and the rules for how the file, the defaults and the command line combine."
---

# Configuration

GitLens needs no configuration file. A file `gitlens.yml` changes the defaults for a project; `-c <file>` names another file, and without it `<input>/gitlens.yml` is used when it exists. [`gitlens.yml.example`](https://github.com/chriskn/gitlens/blob/main/gitlens.yml.example) lists every key with its default, and a test keeps it equal to the defaults inside the JAR.

## How the sources combine

1. The defaults inside the JAR.
2. `gitlens.yml`, key by key: a map is merged, a scalar replaces the default, and **a list replaces the default list completely**. To add one pattern to the bundled ones, write all of them.
3. The command line: `--since`, `--until`, `--branch`, `--insights`, `--blame`, `--anonymize`, `--anon-salt`, `--bugfix-pattern` and `--issue-key-pattern` override the file for one run.

Unknown keys, wrong types, invalid regular expressions and values out of range stop the run with exit code 1. The message names the key, for a list the position, and the value. There is no silent fall back to the defaults. The resolved configuration of a run is part of the [summary](reports/summary.md) (`Config`), and `Config Hash` shows whether two reports used the same settings.

A **duration** is a whole number and `d`, `w`, `m` or `y` (`90d`, `6m`); see [CLI reference](cli.md#durations-and-dates). A **pattern** is a Java regular expression applied with `find` to the whole commit message, subject and body; write `(?i)` for a case-insensitive match.

## analysis

| Key | Default | Meaning |
|---|---|---|
| `branch` | `HEAD` | branch, tag or commit to analyse |
| `since` | none | start of the read period, a duration or an ISO date; empty reads the full history |
| `until` | none | end of the read period; empty means up to the analysed commit |
| `includePaths` | `[]` | globs of the files to read; empty reads all |
| `excludePaths` | tests (`**/src/*[Tt]est*/**`), `**/generated/**`, `**/build/**`, `**/target/**`, `**/node_modules/**` | globs of files to leave out |
| `activeAuthorPeriod` | `2m` | an author is active when they wrote a commit anywhere in the repository within this period before the end of the read period |
| `readProcesses` | none | number of parallel `git log` processes; empty means the number of cores, at most 8 |

## filters

| Key | Default | Meaning |
|---|---|---|
| `ignoreMergeCommits` | `true` | drops merge commits |
| `maxFilesPerCommit` | `30` | commits with more files are left out of Change Coupling only; the files are counted after the path filter |
| `ignoreCommitMessages` | `^\[maven-release-plugin\]` | patterns of commits that are dropped before anything else is counted. Merges need no pattern, `ignoreMergeCommits` drops them |
| `bugfixPatterns` | `(?i)\bfix(es\|ed)?\b`, `(?i)\bbug\b`, `(?i)\bhotfix\b` | a commit is a bugfix when one pattern matches and no ticket with a known type says otherwise, see [Types of tickets](#types-of-tickets) |

The patterns are neutral on purpose. Put the keys and words of your project into your own file. GitLens counts commits whose message looks like a fix; it does not verify defects.

## changeCoupling

| Key | Default | Meaning |
|---|---|---|
| `minSharedCommits` | `3` | a pair is listed from this number of shared commits |
| `minCouplingDegree` | `0.3` | and from this degree, 0 to 1 |
| `maxPairs` | none | keeps this number of pairs with the highest degree, then the most shared commits; empty keeps all |

## insights

| Key | Default | Meaning |
|---|---|---|
| `enabled` | `churn_size`, `repeat_offenders`, `bugfix_storms`, `commit_risk`, `commit_messages`, `features`, `authors`, `author_graphs` | the insights that run. `ownership_doa` and `history_risk_score` are added by `--blame`; `--insights` replaces the list |
| `issueKeyPatterns` | `[A-Z][A-Z0-9]+-\d+`, `#\d+`, `GH-\d+` | patterns of issue keys. With a capture group, group 1 is the key, otherwise the whole match; keys are written in upper case. The patterns are applied to the message of a commit and to the message of a merge, see [Features](metrics/insights.md#features) |
| `automationPatterns` | `(?i)\[bot\]`, `(?i)\bdependabot\b`, `(?i)\brenovate\b`, `(?i)\bgithub-actions\b` | an author whose name or e-mail address matches is a bot (`Automated Author`); the commits still count everywhere. The patterns are applied before the pseudonyms |
| `issueTypes.file` | none | a CSV file with the types of the tickets, see [Types of tickets](#types-of-tickets). A relative path starts at the working directory, `~/` is your home |
| `issueTypes.keyColumn`, `issueTypes.typeColumn` | `Issue key`, `Issue Type` | the headers of the two columns; an export in another language has other names |
| `issueTypes.bugTypes` | `Bug` | the types that make a commit a fix, upper and lower case alike |
| `conventionalCommits.types` | `feat`, `fix`, `docs`, `style`, `refactor`, `test`, `chore`, `build`, `ci`, `perf`, `revert` | the types that count as a Conventional Commits type |
| `bigBang.maxFiles`, `bigBang.maxLines` | `20`, `1000` | a commit is a big bang above one of the two |
| `commitMessages.shortMessageLength` | `10` | a subject shorter than this is short |
| `ownership.majorCutoff` | `0.05` | an author with a smaller share of the blamed lines is a minor contributor |
| `truckFactor.coverage` | `0.5` | the share of files that must keep an author for the Truck Factor |
| `mainAuthorInactivePeriod` | `12m` | the main author is inactive after this period without a commit |
| `stableMeanPeriod` | `90d` | a class is stable from this mean number of days between changes |
| `churnSize.halfLife` | `180d` | the half-life of the recency weight of `Churn Size Score` |
| `lateNightHours` | `0-4` | the hours in the local time of the author that count as late night, `<from>` 0 to 23 and `<to>` 1 to 24, `<to>` excluded |
| `repeatOffenders.minCommits` | `3` | a class needs this many commits to be listed |
| `bugfixStorm.minFixes`, `bugfixStorm.window` | `3`, `30d` | a storm is this many fixes within the window |
| `commitRisk.minIssueKeyShare` | `0.5` | the share of commits with an issue key (of their own or of their merge) from which a missing key counts, `0` to `1`; below it `No Issue Key` is empty |
| `commitRisk.weights` | `bigBang` 3.0, `lateNight` 2.0, `churnSizeTouch` 2.0, `noIssueKey` 1.5, `newToModule` 1.5 | what each flag adds to `Commit Risk Score` |
| `historyRisk.weights` | `relChurn` 0.3, `minorCount` 0.3, `invDoaAuthorCount` 0.2, `fractalValue` 0.1, `mainAuthorInactive` 0.1 | deprecated, see [History risk](metrics/insights.md#history-risk): the weights of the Z-scores in `History Risk Score` |
| `historyRisk.refactorAbove`, `historyRisk.superviseAbove` | `7.0`, `4.0` | deprecated: a class above the first limit is REFACTOR, above the second SUPERVISE, otherwise OK; `0` to `10`, the first larger than the second |

### Types of tickets

A pattern on the message guesses what a fix is. A tracker knows it: export the tickets as CSV with their key and type, and name the file.

```yaml
insights:
  issueTypes:
    file: jira.csv
    bugTypes: [Bug, Defect]
```

Then **the ticket decides**: a commit is a fix when one of its tickets has a type of `bugTypes`. Only when no ticket of the commit has a known type do the `bugfixPatterns` decide. Every number about fixes follows this rule, and `Fix Source` says for each commit which way it was.

- The file is UTF-8 with a header, separated by comma or semicolon. Fields may be quoted and hold line breaks, as an export of Jira does. Only the two columns are read; titles and names are neither kept nor written.
- A file that is missing or lacks a column, or a key with two types, ends the run with exit code 1. A file of which no key occurs in the history is a warning.
- Reports with and without a file, or with another file, are not comparable in their fixes. `Config Hash` changes with the content of the file.

The weights and limits of the heuristics are own choices, not results of a study. [Design decisions](metrics/design-decisions.md) says which. The limits that a run applied are listed in its HTML report and in the summary sheet of the workbook.

## check

The limits of [`gitlens check`](reports/tools.md#check) and of the checks on the Summary of the HTML report. The run writes them into its summary, and `check` reads them from there; an option of `check` replaces one of them.

| Key | Default | Meaning |
|---|---|---|
| `minTruckFactor` | `2` | the check fails below this Truck Factor of the project; `0` never fails |
| `inactiveRatio.warn`, `inactiveRatio.fail` | `0.15`, `0.3` | share of files whose main author is inactive |
| `singleAuthorRatio.warn` | `0.2` | share of files that one author changed |
| `refactorRatio.warn`, `refactorRatio.fail` | none | deprecated: share of classes in the class REFACTOR |

A share is a number from 0 to 1, and `warn` is not above `fail`. An empty value (`null`) is no limit; a rule without a limit is off and appears neither in `check` nor in the report. The defaults are own choices, not results of a study.

```yaml
check:
  minTruckFactor: 3
  inactiveRatio:
    warn: 0.2
    fail: null
```

## links

Addresses that the HTML report puts behind a commit and an issue key. Nothing is taken from the remote of the repository; without an address the value is plain text.

| Key | Default | Meaning |
|---|---|---|
| `commit` | none | the address of a commit, with `{sha}` for the full SHA: `https://github.com/owner/repo/commit/{sha}` |
| `issueKeys` | `[]` | a list of `pattern` and `url`. The first pattern that matches a key gives its address, with `{key}` for the key or `{number}` for its digits |

```yaml
links:
  commit: https://github.com/owner/repo/commit/{sha}
  issueKeys:
    - pattern: '^SHOP-\d+$'
      url: 'https://tracker.example.org/browse/{key}'
    - pattern: '^#\d+$'
      url: 'https://github.com/owner/repo/issues/{number}'
```

An address has to start with `http://` or `https://` and hold its placeholder and no other, and the pattern has to be a valid regular expression; anything else ends the run with exit code 1. The addresses are part of `Config` in the summary.

## anonymize

| Key | Default | Meaning |
|---|---|---|
| `mode` | `pseudonymize` | `pseudonymize`, `role-only` or `off`, see [Privacy](privacy.md) |
| `saltFile` | `~/.gitlens/salt` | the file with the salt for pseudonyms; created once when it is missing |

## Keys of an older version

`insights.historyRisk.weights.invTruckFactor` of version 0.3 is still read as `invDoaAuthorCount`, with a warning; a file with both stops the run. `insights.historyRisk.refactorBelow` and `superviseBelow` of version 0.3 are still read. They are turned (`10 - x`, because the history risk now counts from calm to critical), and one warning per key names the new key. A file that holds the old and the new key of one limit stops the run. The older duration units `t` and `j` are not: `90t` is an error that names the key, write `90d`.
