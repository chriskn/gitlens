---
title: "Scope"
description: "Which commits, files and people GitLens reads, how a class is identified and which time every value is counted in."
---

# Scope

This page says what goes into the tables and what does not. The values themselves are on the [metrics pages](metrics/index.md).

## The analysed commit and the read period

GitLens analyses one commit: the tip of `--branch` (`HEAD` by default). The files that exist at that commit are the files of the report; the history of a file is its history up to that commit.

The **read period** is the part of the history that is counted.

- The analysed commit is the one whose files the report describes: the tip of the branch, or with `--until` the last commit of its first-parent line up to that day. Only commits reachable from it are read, so a branch that was still open then does not count.
- Without `--since` the whole history of the analysed commit is read.
- `--since` and `--until` take a duration or a date. A duration (`90d`, `20w`, `6m`, `2y`) is counted back from the date of the tip of the branch, not from the clock, so a run can be repeated. A date is a UTC day: a `--since` date counts from 00:00 UTC, an `--until` date up to and including 23:59:59 UTC.
- When the first-parent line has no commit up to `--until`, the run ends with exit code 1.
- The summary names the period (`Read Period Start`, `Read Period End`). Every count and every age is relative to it: with a start of the read period, `Commits` means commits since that day, without it commits since the file was created.

A rename chain ends at the start of the read period. A file that was renamed before `--since` has its earlier history under the old path, and that part is not assigned to it.

## Which commits count

- Merge commits are dropped by default (`filters.ignoreMergeCommits`). Their messages are still read for issue keys, and the commits of a merged branch take the keys of their merge that they do not name themselves; see [Features](metrics/insights.md#features).
- Commits whose message matches `filters.ignoreCommitMessages` are dropped. By default these are the release commits of the Maven release plugin. A squash commit titled `Merge pull request` counts: it is not a merge and holds the work. A dropped commit counts neither as a commit nor as a bugfix.
- The summary counts what was read and what was dropped, and why (`Total Commits Scanned`, `Commits Filtered Out`, `Commits Filtered Out By Reason`).
- Commits that change more files than `filters.maxFilesPerCommit` stay in every class and package value. They are left out of [Change Coupling](metrics/coupling.md) only, because a mass refactoring says nothing about files that belong together. The files are counted after the path filter; a file that was moved into the selected paths later counts too. Their number is `Coupling Commits Excluded`.

## Which files count

- `analysis.includePaths` and `analysis.excludePaths` select files by glob. By default tests, generated sources and build output (`build`, `target`, `node_modules`) are excluded.
- A file is a **class** when it is a Java or Kotlin source file. The class key is the fully qualified name from the `package` declaration plus the file name, for example `shop.model.Item`. The package comes from the declaration, not from the directory; a file without a declaration is in `(default)`.
- Nested classes belong to the class of their file; there is one row per file, not per nested class.
- Files that are not JVM classes (SQL, YAML, XML, scripts) have no class key. They use their path as key and appear only in the [Change Coupling](metrics/coupling.md) of classes (type `CROSS_TECH`) and in the ownership table.
- A Kotlin file whose class is not named like the file (`FileNameKt`, or several classes in one file) is one row named after the file. See [Join with jarlens](jarlens.md) for how such a row is joined.

`Class` is the package and the file name, so it can occur twice, for example in two modules of a repository. Each file is counted by itself, also in the Truck Factor and in `Classes` of an author or a feature. `File Path` tells the rows apart where a table has it. Change Coupling joins the files of one `Class`, and `gitlens diff` compares classes by `Class`. In Change Coupling a class of the default package and a file in the root without an extension are one element when both have the same name (`tool.java` and `tool`).

## Renames

The history of a file follows its renames inside the read period. A path that is added again after a deletion is a new file. An add on a second branch of a file that exists, and a deletion that a merge did not keep, do not cut the history; both adds count, with their lines, as Git reports them. The commits are followed in one line, ordered by date. When two branches add, rename or delete the same path before they are merged, the dates of the commits can decide where the history of the file starts. A rename in a commit that `filters.ignoreCommitMessages` drops is followed, the commit itself does not count. A rename from a path that the path filter excludes is followed too: the file keeps the commits and lines of its time there, for example after a move from a test folder into the main sources. GitLens reads the history with a rename limit of 7000 for every commit (the default of Git is 1000), so a commit that moves more than about a thousand files keeps its renames. If Git still gives up the exhaustive detection for a commit, the run says so. Settings of the user such as `diff.renameLimit`, `mailmap.file` or `log.showRoot` do not change the result. `git blame` does not read the global configuration of the user (with Git 2.31 it still does, because that needs Git 2.32) and clears a `blame.ignoreRevsFile` of the repository. If the repository names a file there that is missing, there are no blame values and the run says so.

The `.gitattributes` files of the analysed commit say which files are binary, for the whole history; those of the working tree and of the user do not count. This needs Git 2.41 or newer, an older Git reads the working tree. The attributes in `.git/info/attributes` of the clone count too.

## Unusual repositories

- A commit without a valid committer date counts as made in 1970, one without a valid author date takes the committer date. The run says how many there are.
- A path that is not UTF-8 is written with replacement characters, and its file has no blame values.
- Repositories with SHA-256 commit ids are refused.

## People

- A person is the lower-case e-mail address, or the name when there is none. One person who wrote under two spellings of the name is one person; two people with the same name and different addresses are two. The name that is shown is the most frequent one of that key.
- The `.mailmap` file of the repository is applied, in a bare repository the one of its `HEAD`. `gitlens suggest-mailmap` prints lines for people who appear under several names or addresses; you review them and add them yourself.
- Unless you pass `--anonymize off`, names and addresses are replaced by pseudonyms before anything is counted; see [Privacy](privacy.md).

## Which time

- The **committer date** decides the read period, the end of the read period, the ages, the order of the history and the bugfix storms. Rebase and cherry-pick set a new committer date, so old work can look young.
- The **author date** decides the time of day (late night), the weekend and the dates of the people: the first and last commit of an author, the active authors and the order behind `Author New To Module`.
- Days are UTC calendar days: an age is the difference of two UTC dates. Late night and weekend use the local time of the author as the commit records it.

## What is not read

- Source code: GitLens reads blobs only to count lines and to find the package and the class name, and `git blame` for the ownership insights. It does not parse code.
- Commit messages are read for patterns (bugfix, issue keys, Conventional Commits type) and then dropped; no message text is written to a report.
- Anything outside the analysed branch: a commit that is not reachable from the analysed commit is not read.
