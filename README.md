# gitlens

CLI for analyzing the Git history of a locally checked-out branch.
Produces human-readable (HTML + CSV) and machine-readable (JSON) reports
focused on collaboration, ownership and change metrics — a sister tool to
[jarlens](https://github.com/) (static JVM bytecode analysis).

**Status:** Planning complete, implementation starting Phase 0.

## Documentation

- [`PLAN.md`](PLAN.md) — authoritative implementation plan (phases, feature inventory, config schema, risks).
- [`STATE.md`](STATE.md) — session-level state snapshot and current decisions.
- [`research/LITERATURE.md`](research/LITERATURE.md) — academic and tooling background that informed the plan.
- [`requirements.txt`](requirements.txt) — original user requirements (German).

## Core decisions (quick reference)

- Stack: Kotlin 2.x + JGit + shadowJar + Clikt, JDK/JRE 21.
- Scope: one local repo, checked-out branch. Multi-repo / branch-diff are post-PoC.
- Terminology: **Truck Factor** (not Bus), **Change Coupling** (not Co-Change / Logical Coupling).
- Ownership = Blame-lines AND DoA (Avelino). Both reported.
- Minor-contributor count as headline metric (Bird 2011).
- Churn absolute AND relative (Nagappan 2005).
- Change Coupling with default filters (merges out, big-bang commits out) + output cap.
- Rename tracking + `.mailmap` are mandatory, not optional.
- Code Health as weighted z-score (calibrated in Phase 6).
- Report language: English.
