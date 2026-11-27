# gitlens

CLI for analyzing the Git history of a locally checked-out branch.
Produces human-readable (HTML + CSV) and machine-readable (JSON) reports
focused on collaboration, ownership and change metrics — a sister tool to
[jarlens](https://github.com/) (static JVM bytecode analysis).

**Status:** PoC (phases 0 to 7b) done. The production plan is `PLAN-PRD.md` (phases 8 to 15); phases 8 (measurement, reader decision), 9 (contract and skeleton), 10 (reader, filters, pseudonymization, cache) 11 (class and package tables, join test against jarlens) and 12 (change coupling) are done, phase 14 (exports and insights) is next. PRD version 1.1 and the plan are aligned (decisions D1 to D34 in the plan, section 9; none open; the 20-second runtime figure is a rough guideline, not a requirement). Phase 8 is measured and decided: history comes from parallel `git log` processes, JGit is used for blobs and blame only; data in `research/phase8/`.

## Documentation

- [`PLAN-PRD.md`](PLAN-PRD.md) — current implementation plan (PoC learnings within the PRD frame); supersedes `PLAN.md` where they differ.
- [`Anforderungsdokument Gitlens.md`](Anforderungsdokument%20Gitlens.md) — PRD (CLI, files, columns, join keys).
- [`PLAN.md`](PLAN.md) — PoC plan (phases, feature inventory, config schema, risks); kept as history.
- [`STATE.md`](STATE.md) — session-level state snapshot and current decisions.
- [`research/LITERATURE.md`](research/LITERATURE.md) — academic and tooling background that informed the plan.
- [`research/METRICS-VERIFICATION.md`](research/METRICS-VERIFICATION.md) — every metric name and definition checked against the literature (what was read in full, what only from search results), PoC deviations and the name decisions.
- [`requirements.txt`](requirements.txt) — original user requirements (German).

## Core decisions (quick reference)

- Stack: Kotlin 2.x + JGit + shadowJar + Clikt, JDK/JRE 21.
- Scope: one local repo, checked-out branch. Multi-repo / branch-diff are post-PoC.
- Terminology: **Truck Factor** (not Bus), **Change Coupling** (not Co-Change / Logical Coupling).
- Ownership = Blame-lines AND DoA (Avelino). Both reported.
- Minor-contributor count as headline metric (Bird 2011); the blame-based variant is named `minor_contributors_blame` because Bird counts commits.
- Insight names: `main_author_inactive` (was orphan), `single_author_file` (was knowledge island), `coordination_gap_ratio` (was social gravity), `cross_owner_changes` (was churn matrix), `late_night_commits` in committer-local time (was night, UTC); SOC is dropped.
- Churn absolute AND relative (Nagappan 2005).
- Change Coupling with default filters (merges out, big-bang commits out) + output cap.
- Rename tracking + `.mailmap` are mandatory, not optional.
- Time range: `--since` / `--until` cut the history while reading (as in the PoC). `*_total` values are relative to the range that was read; without `--since` the full history is read (no default). The summary reports the resolved range (`window_start_date` is empty without `--since`).
- History risk score (formerly "Code Health", renamed because CodeScene uses that name for a source-code quality measure) as weighted z-score (calibrated in Phase 6).
- Names follow the literature where one exists, see [`research/METRICS-VERIFICATION.md`](research/METRICS-VERIFICATION.md); `age_days` is `days_since_first_commit`, the hotspot insight is `churn_size` (a hotspot needs jarlens complexity), `active_authors_ratio` uses `analysis.activeAuthorPeriod` (a duration, default `2m`). Every duration setting, including `--since`, uses one format: a whole number plus `t` (days), `w` (weeks), `m` (calendar months) or `j` (years), for example `90t`, `20w`, `6m`, `2j`.
- Report language: English.
