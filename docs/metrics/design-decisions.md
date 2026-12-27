---
title: "Design decisions"
description: "Which values of GitLens follow a source, which are own choices, and where GitLens deliberately differs from the literature or from other tools."
---

# Design decisions

Every value of a report is either defined by a source, defined by GitLens, or a mix. This page says which, so that nobody takes an own choice for a result of research.

## Follows a source

| Value | Source |
|---|---|
| `Fractal Value` | D'Ambros, Lanza and Gall (2005): `1 - sum(p²)` of the commit shares of the authors |
| `Main Author Commit Ratio` | Bird et al. (2011): ownership as the share of the contributor with the most commits |
| `Coupling Degree` | Code Maat: shared revisions divided by the average of the revisions of the two elements |
| `Jaccard Index` | the Jaccard coefficient of two sets of commits |
| `DoA Main Author Value`, `DoA Authors` | Avelino et al. (2016), with the weights of Fritz et al. (2010) |
| `Truck Factor` | the greedy algorithm of Avelino et al. (2016) |
| `Days Since Last Change` | the "code age" of CodeScene |
| `Late Night` | Eyolfson et al. (2011) as the reason for the window, not as a claim of GitLens |

## Own choices

These have no source. Most are configurable, and the limits of a run are in its report. The top 50, the module as a directory and the limits of the author graph are fixed in the code.

- the **weights** of `Commit Risk Score`;
- the **half-life** of `Churn Size Score` (180 days) and its form, `Commits x ln(1 + Lines of Code)` with an exponential decay;
- the **size of a storm** (3 fixes in 30 days) and the **minimum of commits** of a repeat offender (3);
- the **limits for Change Coupling** (3 shared commits, a degree of 0.3, commits of at most 30 files) and the **limits for the author graph**;
- the **active author period** (2 months), the **inactivity period** of a main author (12 months) and the **stable period** (90 days of mean gap);
- the **top 50 classes** that make a commit touch a churn size class, and the **definition of a module** as a directory;
- the default **late-night hours** (0 to 4), taken from the finding of Eyolfson et al. but a window of GitLens.

## Where GitLens differs on purpose

- **`Majority Author Count` is not a Truck Factor.** It is the smallest group with more than half of the commits. It is a plain, documented measure and no Truck Factor, because the Truck Factor of Avelino et al. is computed over files with a degree of authorship. GitLens writes the real Truck Factor in the ownership insight and keeps the two names apart.
- **`Lines Churned` is not Nagappan and Ball's churn.** They count added plus changed lines as churn and deleted lines separately. `Git numstat` counts a changed line as added and as deleted, and GitLens adds the two.
- **Bugfix by ticket or by pattern.** Śliwerski et al. (2005) link bug reports to changes. With a file of [issue types](../configuration.md) the ticket decides what a fix is; without a known ticket GitLens matches patterns on the message. It counts fixes, not verified defects, and the patterns are neutral on purpose.
- **Minor contributors by blame.** Bird et al. count commits per binary over the whole history. `Blame Minor Contributors` counts the lines that survive in the analysed commit.
- **No hotspot, no code health.** `Churn Size Score` has no complexity, so it is not a hotspot of Tornhill, and GitLens has nothing like CodeScene's code health, which measures the source. The hotspot is a join with the complexity of jarlens.
- **Late night in author time.** Eyolfson et al. use the local time of the committer; GitLens uses the local time of the author as the commit records it, like Code Maat. The committer date still decides the read period.
- **Commits, not releases.** Gall et al. measure change coupling over releases; GitLens counts commits.
- **Co-authors are weak evidence.** `Coordination Gap Ratio` approximates the socio-technical congruence of Cataldo et al. with files changed against co-authored commits. It is no measure of communication.

## Heuristics

`Commit Risk Score` is a heuristic whose weights nobody validated. Use it to decide where to look first, not to rate people or code.

Versions before 0.5 had a second one, `History Risk Score`, for the classes. It was removed after a test on eight open source repositories, each as it was 1, 3 and 5 years ago: the score predicted the fixes of the next 12 months worse (rank correlation 0.15) than `Lines of Code` (0.32) and `Churn Size Score` (0.30), and other weights did not change that.
