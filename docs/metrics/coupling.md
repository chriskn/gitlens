---
title: "Change Coupling"
description: "Which files change together: the pairs, the degree, the Jaccard index and the limit for large commits."
---

# Change Coupling

Change Coupling is the relation between two files that were often changed in the same commit. It is a relation of the history, not of the code: two classes can be coupled without one calling the other, and a SQL file can be coupled to the class that reads it. The term follows D'Ambros, Lanza and Robbes (2009); others call it logical coupling (Gall et al., 1998) or temporal coupling.

Two tables hold it: `gitlens_change_coupling_classes` for pairs of files and `gitlens_change_coupling_packages` for pairs of packages. A pair is written once, with the smaller key as `Source`.

## Values

| Label | Definition |
|---|---|
| `Shared Commits` | the commits that changed both elements |
| `Commits Of Source`, `Commits Of Target` | the commits of each element, counted in the same set of commits as `Shared Commits`. For a package: commits that changed any of its files |
| `Coupling Degree` | `Shared Commits` divided by the average of `Commits Of Source` and `Commits Of Target`, 0 to 1 |
| `Jaccard Index` | `Shared Commits` divided by the commits of either element, `Commits Of Source + Commits Of Target - Shared Commits`, 0 to 1 |
| `Coupling Type` | where the pair lies, see below |

`Coupling Degree` is the degree of Code Maat, which writes it as a whole percent from 0 to 100. GitLens writes the ratio. It equals the Sørensen-Dice coefficient. `Jaccard Index` is the standard Jaccard coefficient of the two sets of commits.

## Which pairs are listed

- Only commits that change at most `filters.maxFilesPerCommit` files (30) count. The files are counted after the path filter, together with the files that were moved into the selected paths later. A mass refactoring or a reformatting touches thousands of files that do not belong together. Code Maat (`--max-changeset-size`, 30 by default) and Zimmermann et al. (2005) leave out large change sets as well. The commits that were left out are counted in the summary (`Coupling Commits Excluded`); every other table counts them.
- A pair is listed from `changeCoupling.minSharedCommits` shared commits (3) and a `Coupling Degree` of `changeCoupling.minCouplingDegree` (0.3). `changeCoupling.maxPairs` can cap the list; it then keeps the pairs with the highest degree, and among equal degrees the most shared commits.
- Merge commits and ignored commits are not counted, as everywhere.

## Coupling type

| Type | Meaning |
|---|---|
| `INTRA_PACKAGE` | two classes of one package |
| `CROSS_PACKAGE` | classes of two packages |
| `CROSS_TECH` | a file without a JVM class on either side: a SQL file, a configuration, a script |

The table of packages has only `CROSS_PACKAGE`: a pair of packages is two packages. Files without a JVM class appear in the table of classes with their path as key, and nowhere else in the coupling.

## What it tells and what it does not

A high degree between two classes that sit in different packages shows a dependency that the package structure does not show. A pair with few shared commits and a high degree is often two files of a young feature. Neither says that the coupling is bad. GitLens counts commits, not releases as Gall et al. do, and not the size of a change.
