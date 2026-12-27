---
title: "Check, diff and offboard"
description: "GitLens check, diff and offboard work on the JSON files of an earlier run: limits for a build, the change between two reports and the cost of a person leaving."
---

# Check, diff and offboard

The three commands read the `json/` folder of a report that an earlier run wrote. They need no repository and no `git`, and they never write into the report. A report of another schema version, a folder without a summary and a folder without the JSON tables are refused with a message and exit code 2.

## check

```
gitlens check -i out
```

`check` compares numbers of the report with limits and says which rule failed. Use it as a step of a build, or to see whether a repository is within what you accept.

The limits are those of the run, see [Configuration](../configuration.md#check), so `check` and the Summary of the HTML report give the same result. These are the defaults:

| Rule | Looks at | Warns above | Fails |
|---|---|---|---|
| `truck-factor-min` | the Truck Factor of the project | | below 2 |
| `inactive-main-author-ratio` | the share of files whose DoA main author is inactive | 15 % | above 30 % |
| `single-author-file-ratio` | the share of files that one author changed | 20 % | |
| `history-risk-refactor-ratio` | the share of classes in the class REFACTOR; deprecated, off without a limit of your own | | |

An option of `check` replaces a limit of the run, see the [CLI reference](../cli.md#limits-of-check). A report of version 0.4 holds no limits and is judged by the defaults. A share is a number from 0 to 1 (`0.2` for 20 %). `--strict` makes a warning fail as well.

```
FAIL  [truck-factor-min]  Truck Factor is too low  (actual=1, limit=>= 2)
WARN  [single-author-file-ratio]  More than 20.0% of the files were changed by one author only  (actual=100.0%, limit=<= 20.0%)
1 failure(s), 1 warning(s).
```

All rules need a report from a run with `--blame`. When the report has no ownership or history risk table, the rules are skipped, and the output names them (`(needs a run with --blame)`). A skipped rule is no failure. Exit code 0 means no failure (and, with `--strict`, no warning), 1 a violated limit, 2 an unreadable report.

## diff

```
gitlens diff out-old out-new
```

`diff` compares two reports, `A` the older and `B` the newer, and prints:

- **Summary:** the number of classes, the Truck Factor of the project and the number of REFACTOR classes in each report, with the change.
- **New risk classes:** classes that are REFACTOR in `B` and were not in `A` or did not exist, and classes whose main author is inactive in `B` and was not in `A`.
- **Resolved risk classes:** the opposite.
- **Biggest churn gainers:** the ten classes whose `Lines Churned` rose most.

Classes are compared by name. The files of one `Class` (two modules can have one) are one class here: their `Lines Churned` are added up, and the class is REFACTOR when one of them is. The numbers of the summary count every file. A file without a class takes part with its path in the comparison of the main authors.

A list of more than 20 classes shows 20 and says how many more there are. The output starts with notes when the comparison is not like for like: the two reports start their read period on different days, or one of them has no history risk or ownership table, so that part is left out.

Compare reports of the same read period and the same settings, ideally the same `--since`. A diff of a full history against a report of the last year says little.

## offboard

```
gitlens offboard -i out --remove author-1a2b3c4d
gitlens offboard -i out --remove "Ann Smith,Bob Jones" -o out-offboard
```

`offboard` simulates that people leave. It works on the authors by degree of authorship (the `DoA Authors` of every file) and needs a report from a run with `--blame`. It prints how many files had an author among the removed people, how many files are **left without an author**, and the Truck Factor before and after, computed again with the same procedure and the coverage of the report. It lists the first 20 files.

- `--remove` takes a name or a pseudonym that is in the report, repeated or separated by commas; a value that is a name of the report is taken whole, also with a comma or a semicolon in it. An unknown name stops the run (exit code 1), and so does a person who is the author of no file. With `--anonymize off` two people of one name count as one; when that changes the Truck Factor, a note gives the one of the report.
- With pseudonyms, an **e-mail address** can be given as well, together with `--anon-salt <file>` of the run: GitLens computes the pseudonym and checks that the report has a file for it. A salt file that does not exist is an error; `offboard` creates none. The salt must belong to the report (`Salt ID`).
- `-o <dir>` writes the affected files to `csv/gitlens_offboarding.csv` there, with `Class`, `File Path`, `Authors Before`, `Authors After` and `Left Without Author`.
