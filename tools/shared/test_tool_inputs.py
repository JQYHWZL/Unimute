#!/usr/bin/env python3
"""`tools/**` 的外部输入判据：**没有命令行、没有环境变量，就必须带码失败**。

为什么每一条都单独点名一个工具
------------------------------
这批工具此前各把自己那几件输入写成 argparse 的 `default=`：开发机盘符下的 `meta/libraries`、
`~/.capy/work/libs1201/...`、`~/.capy/work/dist-out/<sha>/...`。默认值只要还在，缺输入就
**不痛**：工具静默拿一台机器上的旧件继续算，产出「这件制品什么都不引用」——那与「我们漏看了」
在报表上长得一样。所以每改一处，就在这里加一条：不给输入时必须退出 2 且点名 `INPUT_MISSING`。

判据不跑真实计算：每个工具在**解析输入**这一步就失败，所以这些用例在任何机器上都安全、秒级完成。

用法：python3 tools/shared/test_tool_inputs.py
"""

from __future__ import annotations

import os
import pathlib
import subprocess
import sys
import tempfile

REPO = pathlib.Path(__file__).resolve().parents[2]
TIMEOUT = 120

CASES: list[tuple[str, list[str], str]] = []
"""（名字, 命令行, 拒绝行里必须出现的输入名/变量名）"""


def case(name: str, argv: list[str], expect: str) -> None:
    CASES.append((name, argv, expect))


case("refmatrix/corpus",
     ["tools/refmatrix/refmatrix.py", "--repo", "."],
     "UNIMUTE_REFS_CORPUS")
case("batchload/corpus",
     ["tools/batchload/batchload.py", "--group", "A", "--repo", "."],
     "UNIMUTE_BATCH_CORPUS")
case("shim-surface/libraries",
     ["tools/shim-surface/shim-surface.py", "--repo", "."],
     "UNIMUTE_MC_LIBRARIES")
for script, extra in (("dep_audit", ["SomeClass"]), ("semantic_drift", []),
                      ("dump_upstream", ["SomeClass"]),
                      # census 的用法闸（不给 --out 就拒）排在输入解析之前，所以这里必须先给 --out，
                      # 否则拿到的会是 CENSUS_OUT_REQUIRED 而不是我们要钉的 INPUT_MISSING。
                      ("forge_patch_census", ["--out", "<tmp-out.tsv>"])):
    # 四支 classgate 垫片工具此前都把上游 Forge jar 默认成 ~/.capy/work/libs1201/…：
    # 不给 --upstream 时就必须带码失败，且**在调用 javap 之前**失败（所以这些用例不会起任何 Java）。
    case(f"classgate-forge/{script}",
         [f"tools/classgate/shims/forge/{script}.py", *extra],
         "UNIMUTE_FORGE_UPSTREAM")

case("refmatrix/shim-jar",
     # 语料存在、但产物 jar 不在：必须在**用它之前**就带码失败（不是读到一半炸）
     ["tools/refmatrix/refmatrix.py", "--repo", ".", "--corpus", "<empty-corpus>"],
     "加载器成品 jar")


def clean_env(extra_absent: tuple[str, ...]) -> dict:
    """把这一族环境变量全部摘掉：本机导出了的话，「缺输入」就测不到。"""
    env = dict(os.environ)
    for name in ("UNIMUTE_MC_LIBRARIES", "UNIMUTE_REFS_CORPUS", "UNIMUTE_LOADER_JAR",
                 "UNIMUTE_MC_CORPUS_1_20_1", "UNIMUTE_FORGE_UPSTREAM", "UNIMUTE_JAVA",
                 *extra_absent):
        env.pop(name, None)
    return env


def empty_corpus() -> str:
    """四个分组目录都在、但一件制品都没有：语料这一档就算给了。
    
    空语料不是「缺输入」——工具扫出 0 件是真事实。这里只借用它把「下一件输入缺失」这一步推到台前。
    """
    root = pathlib.Path(tempfile.mkdtemp(prefix="unimute-corpus-empty-"))
    for group in ("create", "maid", "overall", "render"):
        (root / group).mkdir(parents=True, exist_ok=True)
    return str(root)


def run(argv: list[str], absent: tuple[str, ...] = ()) -> subprocess.CompletedProcess:
    argv = [arg.replace("<empty-corpus>", empty_corpus())
               .replace("<tmp-out.tsv>", str(pathlib.Path(tempfile.mkdtemp(prefix="unimute-census-out-")) / "out.tsv"))
            for arg in argv]
    return subprocess.run([sys.executable, *argv], cwd=str(REPO), env=clean_env(absent),
                          capture_output=True, text=True, timeout=TIMEOUT)


def main() -> int:
    problems: list[str] = []
    for name, argv, expect in CASES:
        result = run(argv)
        output = (result.stdout or "") + (result.stderr or "")
        if result.returncode != 2:
            problems.append(f"{name}: 缺输入时退出码应为 2，实测 {result.returncode}；输出 {output[-400:]}")
            continue
        if "INPUT_MISSING" not in output:
            problems.append(f"{name}: 拒绝行没有 INPUT_MISSING；输出 {output[-400:]}")
        if expect not in output:
            problems.append(f"{name}: 拒绝行没点名 {expect}；输出 {output[-400:]}")

    for problem in problems:
        print("TOOL_INPUTS_FAILED " + problem)
    if problems:
        print(f"TOOL_INPUTS_FAILED n={len(problems)}")
        return 1
    print(f"TOOL_INPUTS ok cases={len(CASES)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
