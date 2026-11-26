"""Phase-8 runner: one fresh JVM per run; wall time, in-process time, peak heap from the GC log.
Usage: run.py <repo-name> <repo-path> <mode> [repeats] [-Xmx...]"""
import os
import re
import subprocess
import sys
import time
from pathlib import Path

HERE = Path(__file__).parent
JAR = "C:/workspace/gitlens/build/libs/gitlens-0.1.0-SNAPSHOT-all.jar"


def peak_heap_mb(log: Path) -> float:
    peak = 0.0
    for line in log.read_text(encoding="utf-8", errors="replace").splitlines():
        m = re.search(r"(\d+)([MGK])->(\d+)([MGK])\((\d+)([MGK])\)", line)
        if not m:
            continue
        def mb(v, u):
            return float(v) * {"K": 1 / 1024, "M": 1, "G": 1024}[u]
        peak = max(peak, mb(m[1], m[2]))
    return peak


def main():
    name, repo, mode = sys.argv[1:4]
    repeats = int(sys.argv[4]) if len(sys.argv) > 4 else 3
    extra = sys.argv[5:]
    out = HERE / "results.csv"
    if not out.exists():
        out.write_text("repo,mode,run,xmx,wall_s,inproc_ms,peak_heap_mb,commits,changes,added,deleted,renames,binaries,extra\n", encoding="utf-8")
    for i in range(1, repeats + 1):
        gc = HERE / f"gc-{name}-{mode}-{i}.log"
        cmd = ["java", *extra, f"-Xlog:gc:file={gc}", "-cp", f"{HERE};{JAR}", "Bench", mode, repo]
        t0 = time.perf_counter()
        limit = float(os.environ.get("BENCH_TIMEOUT", "0")) or None
        try:
            p = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=limit)
        except subprocess.TimeoutExpired:
            print(f"TIMEOUT {name} {mode} run {i}: killed after {limit:.0f}s")
            continue
        wall = time.perf_counter() - t0
        res = next((l for l in p.stdout.splitlines() if l.startswith("RESULT")), None)
        if p.returncode != 0 or not res:
            print(f"FAILED {name} {mode} run {i}: exit {p.returncode}\n{p.stderr[-1500:]}\n{p.stdout[-500:]}")
            continue
        kv = dict(x.split("=") for x in res.split()[1:])
        peak = peak_heap_mb(gc)
        xmx = next((e for e in extra if e.startswith("-Xmx")), "default")
        row = [name, mode, str(i), xmx, f"{wall:.1f}", kv["ms"], f"{peak:.0f}", kv["commits"], kv["changes"], kv["added"], kv["deleted"], kv["renames"], kv["binaries"], kv["extra"]]
        with out.open("a", encoding="utf-8") as f:
            f.write(",".join(row) + "\n")
        print(f"{name} {mode} run {i}: wall {wall:.1f}s inproc {kv['ms']}ms peakHeap {peak:.0f}MB commits {kv['commits']} changes {kv['changes']} +{kv['added']} -{kv['deleted']} ren {kv['renames']} bin {kv['binaries']} extra {kv['extra']}")


main()
