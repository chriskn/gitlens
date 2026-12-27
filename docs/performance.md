---
title: "Performance"
description: "How long a GitLens run takes on large repositories, what dominates the time and how the caches and options change it."
---

# Performance

GitLens reads the history with parallel `git log` processes and reads file contents with JGit. The standard path, with the standard insights, no blame and no cache, takes seconds to a minute on large repositories. `--blame` is what makes it long.

## Measurements

On a laptop with a Core Ultra 7 165U, the standard path, cold:

| Repository | Commits (without merges) | Time |
|---|---|---|
| Checkstyle | 18,018 | 11 s (with a warm cache about 4 s) |
| Apache Beam | 36,826 | 37 s (with a warm cache about 8 s) |

`--blame` adds `git blame` for every text file: a first run then takes a little more than 1 minute on Checkstyle and about 5 minutes on Beam. Later runs blame only the files that changed (a cache per file), so Checkstyle needs about 5 seconds again. Your numbers depend on the disk, the number of cores and the size of the files.

## What costs time

- **The history.** One `git log` process reads a part of the commits; `analysis.readProcesses` sets the number of processes (default: the number of cores, at most 8).
- **Blame.** One `git blame` per file. From 200 files on GitLens runs it in a temporary repository that borrows the objects of yours and has an index of the changed paths (a commit-graph), which makes it two to four times as fast with the same lines. The folder is deleted afterwards. A clone with replaced commits, a partial clone and one with `blame.ignoreRevsFile` are blamed directly. It is the slowest part, and only the insights `ownership_doa` and `history_risk_score` need it. A shorter read period (`-s`) shortens blame as well.
- **Renames.** Git detects renames per commit, up to a limit of 7000 files per commit.

## Caches

Two caches live in `~/.gitlens/cache`, outside the repository and outside the output:

- The **snapshot cache** keeps what was read from the history, before the filters. A run with the same key reuses it. The key holds everything that changes the read history: the path of the repository, the analysed commit, the read period, the path filters, blame on or off, the patterns, the mailmap, the anonymization mode and salt, the version of GitLens, the version of Git, the depth of a shallow clone, replaced commits (`git replace`) and the attributes of the clone. A run with a `--since` is not derived from a full snapshot, because the rename chain ends at the start of the period and the result would depend on the state of the cache.
- The **blame cache** keeps the blame per file, so later runs blame only the files that changed: a file is blamed again when its content or the commits that touch it differ.

`--no-cache` uses and writes neither. In a run with pseudonyms the caches hold no names. A corrupt cache file is replaced and the run goes on; the unfinished file of a run that was killed is removed after a day.

GitLens never writes into your repository.
