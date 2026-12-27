---
title: "CLI reference"
description: "Every option and subcommand of GitLens, the duration format and the exit codes."
---

# CLI reference

```
gitlens [options]                       analyse a repository
gitlens scan | suggest-mailmap          look at the history without a report
gitlens check | diff | offboard         work on a report of an earlier run
```

`gitlens --help` and `gitlens <command> --help` print the same texts as this page.

## Analysis

| Option | Meaning | Default |
|---|---|---|
| `-i`, `--input` | the Git repository | required |
| `-o`, `--output` | the directory for the result files, created if missing | required |
| `-c`, `--config` | the [configuration file](configuration.md) | `<input>/gitlens.yml` if present |
| `-s`, `--since` | start of the read period, a duration or a date | full history |
| `--until` | end of the read period, a duration or a date | the tip of the branch |
| `-b`, `--branch` | branch, tag or commit to analyse; a branch goes before a tag of the same name (`refs/tags/<name>` names the tag) | `HEAD` |
| `-f`, `--formats` | comma-separated list of `csv`, `json`, `xlsx`, `html` | `csv,json` |
| `--insights <list or none>` | the insights that replace the standard set | the standard set |
| `--blame` | adds the insights that need `git blame` (`ownership_doa`, `history_risk_score`) | off |
| `--anonymize <pseudonymize\|role-only\|off>` | what happens to names and addresses, see [Privacy](privacy.md) | `pseudonymize` |
| `--anon-salt <file>` | the file with the salt for pseudonyms | `~/.gitlens/salt` |
| `--write-mapping` | writes `gitlens_anon_mapping.csv` (pseudonym to person) into the output directory | off |
| `--no-cache` | uses and writes no cache | off |
| `--bugfix-pattern <regex>` | replaces `filters.bugfixPatterns` for this run, repeatable | |
| `--issue-key-pattern <regex>` | replaces `insights.issueKeyPatterns` for this run, repeatable | |
| `-V`, `--version` | prints the version | |

The command line overrides the configuration file, and the file overrides the defaults.

### Formats and folders

Every format writes into a folder of its name inside the output directory: `csv/`, `json/`, `html/`. The summary `json/gitlens_summary.json` is always written. The workbook `gitlens_report.xlsx` and the pseudonym mapping `gitlens_anon_mapping.csv` lie in the output directory itself, so a format folder that you pass on never holds a mapping. See [Reports](reports/index.md).

### Durations and dates

A directory inside the repository can be given as `--input`; the whole repository is analysed, and `gitlens.yml` is still looked for in the given directory.

A duration is a whole number and a unit: `d` (days), `w` (weeks of seven days), `m` (calendar months) or `y` (years): `90d`, `20w`, `6m`, `2y`. There are no combinations and no spaces, and a duration is at most 1000 years. The units `t` and `j` of version 0.3 are an error; write `d` and `y`. `--since` and `--until` also take an ISO date such as `2025-01-01`.

A duration is counted back from the date of the tip of the branch. When the day does not exist in the target month, the last day of that month counts: 31 March minus `1m` is the 28th or 29th of February.

## Subcommands

| Command | What it does |
|---|---|
| `scan -i repo` | prints commits, authors, files and the time range without running the analysis. It shows the authors as they appear in the repository, not as pseudonyms. Options: `-b`, `-s`, `--until` |
| `suggest-mailmap -i repo` | prints `.mailmap` lines for people who appear under several names or addresses. The output has real names and addresses, to be reviewed and added by hand. Redirected into a file it is UTF-8; `>` of Windows PowerShell 5.1 writes UTF-16, which Git cannot read, so use `cmd` or Git Bash there. Option: `-b` |
| `check -i report` | applies limits to a report, see below |
| `diff report-a report-b` | compares two reports: new and resolved risk classes, Truck Factor and the biggest gainers of churn |
| `offboard -i report --remove <person>` | files that are left without an author and the new Truck Factor if the person leaves. The person is a name or a pseudonym from the report, or an e-mail address together with `--anon-salt`. Repeat `--remove` or separate with commas. `-o` writes the affected files to `csv/gitlens_offboarding.csv` |

`check`, `diff` and `offboard` read the `json/` folder of an earlier run and need no repository. `offboard` and the ownership rules of `check` need a report from a run with `--blame`. More in [Check, diff and offboard](reports/tools.md).

### Limits of `check`

The limits come from the configuration of the run, section [`check`](configuration.md#check). An option replaces one of them.

| Option | Meaning | Default of the configuration |
|---|---|---|
| `--min-truck-factor` | fail below this Truck Factor | 2 |
| `--warn-inactive-ratio`, `--fail-inactive-ratio` | warn or fail above this share of files whose main author is inactive | 0.15, 0.30 |
| `--warn-refactor-ratio`, `--fail-refactor-ratio` | warn or fail above this share of classes in the class REFACTOR (deprecated) | none, the rule is off |
| `--warn-single-author-ratio` | warn above this share of files with one author | 0.20 |
| `--strict` | treats warnings like failures | off |

Rules that need ownership data are skipped and named when the report has none.

## Exit codes

| Code | Meaning |
|---|---|
| 0 | success; for `check`: no failure |
| 1 | technical or configuration error; for `check`: a limit is violated; for `offboard`: an unknown author or a report without ownership data |
| 2 | invalid command line; for `check`, `diff` and `offboard`: the report cannot be read |

Messages go to stderr. A successful run writes nothing there except warnings such as a shallow clone.
