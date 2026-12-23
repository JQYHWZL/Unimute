#!/usr/bin/env python3
"""拒绝码 → 谁的账：**唯一**判据（读 `rules/code-owners.tsv`，不在代码里写第二份）。

为什么抽出来
------------
「这个码算谁的」此前写在三处：`scripts/mod-matrix-summary.py` 的 `LOADER_DEBT_CODES` + 两套前缀、
`scripts/lib/judge-classify.sh` 的 `case "$code"`、`tools/audit/corpus_analyze.py` 的 `NATURE`。
三处一旦分叉，同一批日志在两份报表里给出相互矛盾的归属，而读表的人只看见两个数。
现在表是声明式数据（每一行带 provenance），三处都从它读。

结局
----
`owner_of(code)` 返回 `OURS` / `MOD_DEFECT` / `MOD_CONFLICT` / `MOD_DEPENDENCY` / `ENV` / `None`。
**返回 None 表示表里没有这个码**——调用方必须自己决定怎么算「未分类」，这里不猜
（把「未分类」折成「我方债」会把「不知道」写成「是我们的错」，折成「模组缺陷」则是相反的谎）。

用法（脚本内）：
    sys.path.insert(0, os.path.join(repo, "scripts", "lib"))
    import attribution
    attribution.owner_of("SHIM_MEMBER_UNIMPLEMENTED")   # -> "OURS"

命令行（给 shell 与人工核对用）：
    python3 scripts/lib/attribution.py SHIM_MEMBER_UNIMPLEMENTED
    python3 scripts/lib/attribution.py --self-test
"""

from __future__ import annotations

import pathlib
import sys

REPO = pathlib.Path(__file__).resolve().parents[2]
TABLE = REPO / "rules" / "code-owners.tsv"

OWNERS = ("OURS", "MOD_DEFECT", "MOD_CONFLICT", "MOD_DEPENDENCY", "ENV")
VERDICTS = ("REFUSED_OURS", "REFUSED_MOD_DEFECT", "REFUSED_MOD_CONFLICT",
            "REFUSED_MOD_DEPENDENCY", "REFUSED_ENV")


def _rows():
    """[(match, owner, verdict, provenance)]；头部注释与空行跳过，列数不对直接炸（表坏了要立刻看见）。"""
    rows = []
    with TABLE.open(encoding="utf-8") as handle:
        for number, line in enumerate(handle, 1):
            line = line.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            cells = line.split("\t")
            if number == 1 or cells[0] == "match":
                continue  # 表头
            if len(cells) != 4:
                raise SystemExit(f"CODE_OWNERS_BROKEN line={number} cells={len(cells)}（应为 4 列）")
            match, owner, verdict, provenance = cells
            if owner not in OWNERS:
                raise SystemExit(f"CODE_OWNERS_BROKEN line={number} owner={owner!r} 不在 {OWNERS}")
            if verdict not in VERDICTS:
                raise SystemExit(f"CODE_OWNERS_BROKEN line={number} verdict={verdict!r} 不在 {VERDICTS}")
            if not provenance.strip():
                raise SystemExit(f"CODE_OWNERS_BROKEN line={number} provenance 为空（每行都要写清从哪儿抄来的）")
            rows.append((match, owner, verdict, provenance))
    if not rows:
        raise SystemExit("CODE_OWNERS_BROKEN 表里一行规则都没有")
    return rows


_ROWS = None


def rows():
    global _ROWS
    if _ROWS is None:
        _ROWS = _rows()
    return _ROWS


def owner_of(code: str | None):
    """码 → owner；表里没有返回 None（调用方自己决定「未分类」怎么算）。"""
    if not code:
        return None
    for match, owner, _verdict, _provenance in rows():
        if match.startswith("prefix:"):
            if code.startswith(match[len("prefix:"):]):
                return owner
        elif code == match:
            return owner
    return None


def verdict_of(code: str | None):
    """码 → 判定面词（`REFUSED_*`）；表里没有返回 None。"""
    if not code:
        return None
    for match, _owner, verdict, _provenance in rows():
        if match.startswith("prefix:"):
            if code.startswith(match[len("prefix:"):]):
                return verdict
        elif code == match:
            return verdict
    return None


def _self_test() -> int:
    problems = []
    table = rows()
    if len(table) < 20:
        problems.append(f"表只有 {len(table)} 行：迁移不完整（原清单 19 条 OURS + 依赖/冲突家族）")
    for code, want in (("INTERNAL_DEFECT", "OURS"),
                       ("SHIM_MEMBER_UNIMPLEMENTED", "OURS"),
                       ("DEPENDENCY_MISSING", "MOD_DEPENDENCY"),
                       ("MOD_VERSION_UNSATISFIED", "MOD_DEPENDENCY"),
                       ("DEPENDENCY_CYCLE", "MOD_DEPENDENCY"),
                       ("MOD_ID_DUPLICATE", "MOD_CONFLICT"),
                       ("UNKNOWN_SHAPE_XYZ", None)):
        got = owner_of(code)
        if got != want:
            problems.append(f"{code}: want={want!r} got={got!r}")
    for problem in problems:
        print("CODE_OWNERS_SELFTEST_FAILED " + problem)
    if problems:
        return 1
    print(f"CODE_OWNERS ok rows={len(table)}")
    return 0


if __name__ == "__main__":
    if "--self-test" in sys.argv[1:]:
        sys.exit(_self_test())
    codes = [arg for arg in sys.argv[1:] if not arg.startswith("--")]
    if not codes:
        print("用法：python3 scripts/lib/attribution.py <码>… | --self-test", file=sys.stderr)
        sys.exit(2)
    for code in codes:
        print(f"{code}\t{owner_of(code)}\t{verdict_of(code)}")
