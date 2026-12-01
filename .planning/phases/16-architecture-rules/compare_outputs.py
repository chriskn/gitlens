"""Zero-change comparison of two gitlens jars (plan 16-01, step 0). Standard library only.

Usage (run with python -I):
    compare_outputs.py BASELINE_JAR CANDIDATE_JAR WORKDIR REPO [REPO ...] [--java-opts "-Xmx1200m"]
    compare_outputs.py --selftest BASELINE_JAR WORKDIR REPO

Every repository is analysed with both jars, with and without --blame and with insight subsets, with --formats csv,json,excel,html and --no-cache.
Compared: the set of files, every file byte for byte (xlsx per XML part), stdout, stderr and the exit code.
Also compared: --help, --version, a missing repository, an empty read period (--since in the future), no arguments.
Masked: analysis_timestamp (summary.json, HTML, Excel), tool_version, the Generated line of the HTML report,
docProps/core.xml dates and the output path in stdout/stderr.
Exit code 0 = zero differences. A run in which both jars fail counts as void, not as equal.
"""
import hashlib
import re
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

FORMATS = "csv,json,excel,html"
VARIANTS = [[], ["--blame"], ["--insights", "history_risk_score", "--blame"], ["--insights", "churn_size,commit_risk"], ["--insights", "author_graphs,features"], ["--insights", "none"]]
TIMESTAMP = re.compile(rb"\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z")
TOOL_VERSION = re.compile(rb"(tool_version(?:\"\: \"|</th><td>|,))\d+\.\d+\.\d+")
GENERATED = re.compile(rb"Generated[^<\n]*")
CORE_DATES = re.compile(rb"(<dcterms:(?:created|modified)[^>]*>)[^<]*(</)")


def run(jar, repo, out_dir, variant, java_opts):
    if out_dir.exists():
        shutil.rmtree(out_dir)
    out_dir.mkdir(parents=True)
    cmd = ["java", *java_opts, "-jar", str(jar), "-i", str(repo), "-o", str(out_dir), "-f", FORMATS, "--no-cache", *variant]
    proc = subprocess.run(cmd, capture_output=True)
    return proc.returncode, mask_output(proc.stdout, out_dir, jar), mask_output(proc.stderr, out_dir, jar)


def mask_output(data, out_dir, jar):
    for form in (str(out_dir), out_dir.as_posix(), str(out_dir.resolve())):
        data = data.replace(form.encode(), b"<OUT>")
    for form in (str(jar), Path(jar).as_posix()):
        data = data.replace(form.encode(), b"<JAR>")
    return data


def masked(name, data):
    if name.endswith(".html"):
        data = GENERATED.sub(b"Generated<MASKED>", data)
    data = TIMESTAMP.sub(b"<TS>", data)
    return TOOL_VERSION.sub(rb"\1<VERSION>", data)


def xlsx_parts(path):
    parts = {}
    with zipfile.ZipFile(path) as z:
        for info in z.infolist():
            data = z.read(info.filename)
            if info.filename == "docProps/core.xml":
                data = CORE_DATES.sub(rb"\1<MASKED>\2", data)
            elif info.filename.startswith("xl/") and info.filename.endswith(".xml"):
                data = masked("part.xml", data)
            parts[info.filename] = data
    return parts


def files_of(root):
    return {p.relative_to(root).as_posix(): p for p in sorted(root.rglob("*")) if p.is_file()}


def diff_dirs(a, b):
    diffs = []
    fa, fb = files_of(a), files_of(b)
    for name in sorted(set(fa) | set(fb)):
        if name not in fa or name not in fb:
            diffs.append(f"file only in {'baseline' if name in fa else 'candidate'}: {name}")
            continue
        if name.endswith(".xlsx"):
            pa, pb = xlsx_parts(fa[name]), xlsx_parts(fb[name])
            for part in sorted(set(pa) | set(pb)):
                if pa.get(part) != pb.get(part):
                    diffs.append(f"{name}!{part} differs")
        elif masked(name, fa[name].read_bytes()) != masked(name, fb[name].read_bytes()):
            diffs.append(f"{name} differs")
    return diffs


def compare(baseline, candidate, work, repos, java_opts):
    total = 0
    for repo in repos:
        for variant in VARIANTS:
            label = f"{Path(repo).name} {' '.join(variant) or 'default'}"
            tag = hashlib.md5(label.encode()).hexdigest()[:8]
            ra = run(baseline, repo, work / f"a-{tag}", variant, java_opts)
            rb = run(candidate, repo, work / f"b-{tag}", variant, java_opts)
            diffs = []
            if ra[0] != rb[0]:
                diffs.append(f"exit code {ra[0]} against {rb[0]}")
            if ra[1] != rb[1]:
                diffs.append("stdout differs")
            if ra[2] != rb[2]:
                diffs.append("stderr differs")
            diffs += diff_dirs(work / f"a-{tag}", work / f"b-{tag}")
            if ra[0] == 0 and not files_of(work / f"a-{tag}"):
                diffs.append("no files written: the comparison is void")
            if ra[0] != 0 and rb[0] != 0:
                diffs.append("both jars failed: the comparison is void")
            print(f"{'OK  ' if not diffs else 'DIFF'} {label} (exit {ra[0]}, {len(files_of(work / f'a-{tag}'))} files)")
            for d in diffs:
                print(f"       {d}")
            total += len(diffs)
    return total


def error_cases(baseline, candidate, work, repo):
    total = 0
    cases = [
        ["--help"], ["--version"], [], ["-i", str(work / "does-not-exist"), "-o", str(work / "err-out")],
        ["-i", str(repo), "-o", str(work / "err-out"), "--since", "2099-01-01", "--no-cache"],
    ]
    for args in cases:
        out = []
        for jar in (baseline, candidate):
            p = subprocess.run(["java", "-jar", str(jar), *args], capture_output=True)
            hide = lambda b: b.replace(str(jar).encode(), b"<JAR>").replace(jar.as_posix().encode(), b"<JAR>")
            out.append((p.returncode, masked("e.txt", hide(p.stdout)), masked("e.txt", hide(p.stderr))))
        same = out[0] == out[1]
        print(f"{'OK  ' if same else 'DIFF'} args {args or '(none)'} (exit {out[0][0]})")
        total += 0 if same else 1
    return total


def selftest(baseline, work, repo):
    work.mkdir(parents=True, exist_ok=True)
    print("self test 1: the same jar twice gives zero differences")
    if compare(baseline, baseline, work, [repo], []) != 0:
        print("SELFTEST FAILED: identical jars differ")
        return 1
    print("self test 2: one changed value gives exactly that difference")
    a, b = work / "st-a", work / "st-b"
    run(baseline, repo, a, [], [])
    shutil.copytree(a, b, dirs_exist_ok=True)
    target = b / "gitlens_classes.csv"
    data = target.read_bytes()
    target.write_bytes(data.replace(b"1", b"2", 1) if b"1" in data else data + b"x")
    diffs = diff_dirs(a, b)
    if diffs != ["gitlens_classes.csv differs"]:
        print(f"SELFTEST FAILED: {diffs}")
        return 1
    print("self test 3: a run in which both jars fail is void")
    if compare(baseline, baseline, work, [work / "does-not-exist"], []) == 0:
        print("SELFTEST FAILED: a failing run counted as equal")
        return 1
    print("self tests passed")
    return 0


def main(argv):
    java_opts = []
    if "--java-opts" in argv:
        i = argv.index("--java-opts")
        java_opts = argv[i + 1].split()
        del argv[i:i + 2]
    if argv and argv[0] == "--selftest":
        return selftest(Path(argv[1]), Path(argv[2]), Path(argv[3]))
    baseline, candidate, work = Path(argv[0]), Path(argv[1]), Path(argv[2])
    repos = [Path(p) for p in argv[3:]]
    work.mkdir(parents=True, exist_ok=True)
    total = compare(baseline, candidate, work, repos, java_opts) + error_cases(baseline, candidate, work, repos[0])
    print(f"{total} differences")
    return 0 if total == 0 else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
