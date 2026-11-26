#!/bin/bash
# Phase 8 matrix on Checkstyle. Sequential on purpose (no interference between runs).
cd "$(dirname "$0")"
PY=/c/Python314/python.exe
R="C:/workspace/examples/checkstyle"
$PY run.py checkstyle "$R" jgit 3
$PY run.py checkstyle "$R" gitlog 3
$PY run.py checkstyle "$R" gitlog-drain 3
$PY run.py checkstyle-norename "$R" gitlog 2 "-Dgitlog.args=--no-renames --histogram"
$PY run.py checkstyle-norename "$R" gitlog-drain 2 "-Dgitlog.args=--no-renames --histogram"
for t in 4 8 14; do
  $PY run.py checkstyle-t$t "$R" gitlog-par 3 -Dthreads=$t
done
for t in 4 8 14; do
  $PY run.py checkstyle-t$t "$R" jgit-par 3 -Dthreads=$t
done
$PY run.py checkstyle "$R" loc 3
echo MATRIX-DONE
