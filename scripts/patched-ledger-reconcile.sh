#!/usr/bin/env bash
# 补丁后目标台账的对账：183 侧（`scripts/at-patched-ledger.sh` 出的 `patched-ledger.tsv`）
# 对 197 侧（`scripts/patched-member-claim.sh` 出的 `claim.tsv`）。**条数相等是硬判据**。
#
# 为什么必须能重跑且给差异清单：两侧数字不等时，只报「不等」等于让人回去读两份表；
# 报表上会变成「既不算缺口也不算被认领」的目标凭空消失。这里直接把两侧的
# `kind + subject` 集合做对称差，谁多谁少逐条打出来。
#
# 用法：
#   bash scripts/patched-ledger-reconcile.sh \
#       [--ours libs/version-tables/patched-member/patched-ledger-1.21.1.tsv] \
#       [--theirs build/at-patched-ledger/claim.tsv] [--limit 20]
#
# 退出码：0 两侧相等（或只给了 `--ours`，此时只报「我方条数」，`theirs=ABSENT`）；
#         4 两侧不等（判据分叉，不自行调数）；2 用法错；3 文件读不到。
set -uo pipefail

OURS="libs/version-tables/patched-member/patched-ledger-1.21.1.tsv"
THEIRS=""
LIMIT=20

while [ $# -gt 0 ]; do
  case "$1" in
    --ours) OURS=${2:-}; shift 2 ;;
    --theirs) THEIRS=${2:-}; shift 2 ;;
    --limit) LIMIT=${2:-}; shift 2 ;;
    -h|--help) echo "用法: patched-ledger-reconcile.sh [--ours <tsv>] [--theirs <tsv>] [--limit N]" >&2; exit 2 ;;
    *) echo "不认识的参数: $1" >&2; exit 2 ;;
  esac
done

[ -f "$OURS" ] || { echo "PATCHED_LEDGER_RECONCILE_FAILED kind=ours-absent file=$OURS" >&2; exit 3; }
if [ -n "$THEIRS" ] && [ ! -f "$THEIRS" ]; then
  echo "PATCHED_LEDGER_RECONCILE_FAILED kind=theirs-absent file=$THEIRS" >&2
  exit 3
fi

python - "$OURS" "$THEIRS" "$LIMIT" <<'PY'
import sys
from pathlib import Path

ours_path, theirs_path, limit = sys.argv[1], sys.argv[2], int(sys.argv[3])


def keys(path):
    """按 `kind + subject` 取键；表头如果有 `kind`/`subject` 两列就按名字定位，否则按前两列。"""
    rows = Path(path).read_text(encoding="utf-8").splitlines()
    if not rows:
        return []
    header = rows[0].split("\t")
    if "kind" in header and "subject" in header:
        kind_at, subject_at = header.index("kind"), header.index("subject")
        body = rows[1:]
    else:
        kind_at, subject_at = 0, 1
        body = rows
    keys = []
    for row in body:
        cells = row.split("\t")
        if len(cells) <= max(kind_at, subject_at):
            continue
        keys.append((cells[kind_at].strip(), cells[subject_at].strip()))
    return keys


ours = keys(ours_path)
print("PATCHED_LEDGER_COUNT ours=%d kinds=%s" % (
    len(ours),
    ",".join("%s=%d" % (kind, sum(1 for k, _ in ours if k == kind)) for kind in sorted({k for k, _ in ours}))))

if not theirs_path:
    print("PATCHED_LEDGER_COUNT theirs=ABSENT reason=197-claim-ledger-not-provided")
    sys.exit(0)

theirs = keys(theirs_path)
print("PATCHED_LEDGER_COUNT theirs=%d" % len(theirs))
ours_set, theirs_set = set(ours), set(theirs)
only_ours, only_theirs = sorted(ours_set - theirs_set), sorted(theirs_set - ours_set)
print("PATCHED_LEDGER_DIFF only_ours=%d only_theirs=%d equal=%s"
      % (len(only_ours), len(only_theirs), "yes" if not only_ours and not only_theirs else "no"))
for kind, subject in only_ours[:limit]:
    print("PATCHED_LEDGER_ONLY_OURS %s %s" % (kind, subject))
for kind, subject in only_theirs[:limit]:
    print("PATCHED_LEDGER_ONLY_THEIRS %s %s" % (kind, subject))
if only_ours or only_theirs:
    sys.exit(4)
PY
