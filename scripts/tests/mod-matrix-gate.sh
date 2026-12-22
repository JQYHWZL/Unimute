#!/usr/bin/env bash
# 矩阵 20×50 发布闸门、judge、merge 正反例夹具包装（供 ci.yml shell-tests 调用）。
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
python3 "$HERE/mod-matrix_gate_test.py"
