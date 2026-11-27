"""Join test of Phase 11 (PLAN-PRD section 4 and 11): how many classes of a jarlens report get a row in gitlens_classes.csv.

Usage:
    python join_check.py <jarlens classes.csv> <gitlens_classes.csv> --own-prefix com.puppycrawl. [--unmatched out.csv]

The denominator is the set of jarlens classes that the project owns (package starts with --own-prefix, nested classes folded
into their outer class). Libraries inside a fat JAR have no source in the repository and are not counted. A class is found
in one of two ways, as PRD 4.1 says: by class_fqn (the part before '$'), or, as fallback, by package and source file name
(jarlens column 'Source File'). Classes that are not found are listed with a likely cause. The exit code is 1 below the target.
Standard library only.
"""
import argparse
import csv
import sys
from collections import Counter

TARGET = 0.95


def read(path):
    with open(path, encoding="utf-8", newline="") as f:
        return list(csv.DictReader(f))


def outer(name):
    return name.split("$", 1)[0]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("jarlens")
    ap.add_argument("gitlens")
    ap.add_argument("--own-prefix", required=True, help="package prefix of the project, for example com.puppycrawl.")
    ap.add_argument("--unmatched", help="write the classes that were not found to this CSV file")
    ap.add_argument("--top", type=int, default=0, help="also list the N joined classes with the most commits times WMC")
    ap.add_argument("--generated-hint", default="grammar,generated", help="comma separated words in a package that mark generated code")
    args = ap.parse_args()

    jar_rows = [r for r in read(args.jarlens) if r["Class"].startswith(args.own_prefix)]
    git_rows = read(args.gitlens)
    by_fqn = {r["class_fqn"]: r for r in git_rows}
    by_file = {}
    for r in git_rows:
        by_file.setdefault((r["package_name"], r["repo_path"].rsplit("/", 1)[-1]), r)
    has_source_file = bool(jar_rows) and "Source File" in jar_rows[0]

    # one entry per outer class; the first nested row supplies the source file of the outer class if the outer row is missing
    classes = {}
    for r in jar_rows:
        key = outer(r["Class"])
        entry = classes.setdefault(key, {"package": r["Package"], "source": ""})
        if "$" not in r["Class"] or not entry["source"]:
            entry["source"] = r.get("Source File", "") or entry["source"]

    hints = [h for h in args.generated_hint.split(",") if h]
    found_fqn = found_file = 0
    unmatched = []
    for name, e in sorted(classes.items()):
        if name in by_fqn:
            found_fqn += 1
        elif has_source_file and (e["package"], e["source"]) in by_file:
            found_file += 1
        else:
            cause = "generated code (package)" if any(h in e["package"] for h in hints) else "no source with this name in the repository"
            if name.endswith("Kt"):
                cause = "Kotlin file class (Kt), needs the Source File fallback"
            unmatched.append((name, e["package"], e["source"], cause))

    total = len(classes)
    found = found_fqn + found_file
    generated = sum(1 for u in unmatched if u[3].startswith("generated"))
    rate = found / total if total else 0.0
    rate_without_generated = found / (total - generated) if total - generated else 0.0
    print(f"jarlens classes of the project (nested folded): {total}")
    print(f"  found by class_fqn:                {found_fqn}")
    print(f"  found by package + source file:    {found_file}")
    print(f"  not found:                         {len(unmatched)} (of which generated: {generated})")
    print(f"hit rate:                            {rate:.1%}")
    print(f"hit rate without generated classes:  {rate_without_generated:.1%}   (target {TARGET:.0%})")
    causes = Counter(u[3] for u in unmatched)
    for cause, n in causes.most_common():
        print(f"    {n:4d}  {cause}")
    for u in unmatched[:12]:
        print(f"    - {u[0]}  [{u[2]}]  {u[3]}")
    if args.top:
        wmc = {}
        for r in read(args.jarlens):
            if "$" not in r["Class"] and r["Class"] in by_fqn:
                wmc[r["Class"]] = float(r.get("WMC") or 0)
        ranked = sorted(wmc, key=lambda c: -int(by_fqn[c]["commit_count_total"]) * wmc[c])[: args.top]
        print(f"top {args.top} by commits x WMC (change frequency x complexity, the hotspot idea of Tornhill):")
        for c in ranked:
            print(f"    {c.rsplit('.', 1)[-1]:42s} commits {by_fqn[c]['commit_count_total']:>4s}  WMC {wmc[c]:>5.0f}  main author {by_fqn[c]['main_author']}")
    if args.unmatched:
        with open(args.unmatched, "w", encoding="utf-8", newline="") as f:
            w = csv.writer(f)
            w.writerow(["class", "package", "source_file", "cause"])
            w.writerows(unmatched)
    return 0 if rate_without_generated >= TARGET else 1


if __name__ == "__main__":
    sys.exit(main())
