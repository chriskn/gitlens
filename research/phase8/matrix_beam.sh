#!/bin/bash
# Phase 8 matrix on apache/beam (49,197 commits, 36,826 without merges). Sequential on purpose.
cd "$(dirname "$0")"
PY=/c/Python314/python.exe
R="C:/workspace/examples/beam"
$PY run.py beam "$R" jgit 2
$PY run.py beam "$R" gitlog 3
$PY run.py beam "$R" gitlog-drain 3
$PY run.py beam-norename "$R" gitlog 2 "-Dgitlog.args=--no-renames --histogram"
for t in 4 8 14; do
  $PY run.py beam-t$t "$R" gitlog-par 3 -Dthreads=$t
done
for t in 8 14; do
  $PY run.py beam-t$t "$R" jgit-par 3 -Dthreads=$t
done
$PY run.py beam "$R" loc 3
echo MATRIX-DONE
