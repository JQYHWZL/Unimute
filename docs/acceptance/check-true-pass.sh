#!/usr/bin/env bash
# 薄包装：真正的判据实现在 check-true-pass.py（一次进程读完日志；这台设备上每起一个进程约 0.5 秒，
# 十几个 grep 拼出来的判据会把 45 件跑到分钟级）。参数与 Python 版一致。
set -uo pipefail
exec python "$(cd "$(dirname "$0")" && pwd)/check-true-pass.py" "$@"
