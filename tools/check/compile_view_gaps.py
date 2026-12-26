#!/usr/bin/env python3
"""扫「源码引用了编译视图里不存在的名字」，输出一张可读清单。

这个工具回答一个问题：**这份源码在给定的编译视图下，缺哪些名字？**

它不编译、不产出 class，只把 `javac` 的诊断按「缺什么」聚合。之所以要单独做这件事，
是因为缺名字的错误**混在几百条里就没人看了**：`net/neoforged/**` 那 285 个文件在本仓的
1.20.1 视图下有 95 条错误，逐条读会以为是 95 个 bug，聚合之后才看得出其实是
「9 个名字不存在」——修法完全不同（前者是补 9 个类，后者是补 95 处调用）。

## 两档判据，不合并

- `type-absent`：`compiler.err.doesnt.exist` —— 这个名字整个不存在（包或类）。
  源头通常是「源码是给另一个 MC 版本写的」，或者 `import` 写错。
- `member-absent`：`compiler.err.cant.resolve*` —— 类找到了，成员或嵌套类没有。
  源头是 API 漂移（同一个类在两个版本里成员不同）。

两档的修法不同：前者要补类/换版本视图，后者要改调用或补垫片成员。合并成一个「缺 104 处」
的数字，等于把两种活计混成一个待办，谁接谁踩空。

## 用法

    # 只看 net/neoforged 这一棵子树
    python3 tools/check/compile_view_gaps.py \\
        --src src/main/java/net/neoforged \\
        --view build/at-view/minecraft-1.20.1-intermediary-forge-widened.jar \\
        --out build/compile-view-gaps.tsv

    # 当闸用：有任何缺失就以 1 退出
    python3 tools/check/compile_view_gaps.py --src src/main/java/net/neoforged \\
        --view build/at-view/minecraft-1.20.1-intermediary-forge-widened.jar --fail-on-gaps

## 为什么用 `-XDrawDiagnostics`

人类可读的那份诊断（`error: cannot find symbol` + 三行上下文）是给人看的，
机器解析它要处理换行与缩进。`-XDrawDiagnostics` 每行一条、字段用 `:` 与 `,` 分隔，
解析不会因为 javac 换个措辞就崩。
"""

from __future__ import annotations

import argparse
import collections
import os
import re
import subprocess
import sys

# `EntityRenderersEvent.java:47:37: compiler.err.doesnt.exist: PlayerSkin`
_DOESNT_EXIST = re.compile(r"^(?P<file>[^:]+):(?P<line>\d+):\d+:\s+compiler\.err\.doesnt\.exist:\s*(?P<name>.+)$")
# `X.java:94:44: compiler.err.cant.resolve.location: kindname.class, Type, , , (compiler.misc.location: ...)`
_CANT_RESOLVE = re.compile(
    r"^(?P<file>[^:]+):(?P<line>\d+):\d+:\s+compiler\.err\.cant\.resolve[\w.]*:\s*"
    r"(?P<kind>kindname\.[a-z]+),\s*(?P<name>[^,]*),"
)
# cant.resolve 那一条后面还挂着 `(compiler.misc.location: kindname.class, Xxx, null)` 或
# `(compiler.misc.location: kindname.package, org.joml, null)`。**这两种要分开**：
#   location 是 package ⇒ 顶层类/包不存在（版本没这个名字）
#   location 是 class   ⇒ 类在，成员或嵌套类不在（API 漂移）
# 第一版把两者都算成 member-absent，于是 `Matrix4f`（joml 的顶层类）被报成「joml 缺成员」——
# 那条错分类会让接手的人去查 joml 版本，而真正的问题是 classpath 里没这个 jar。
_LOCATION = re.compile(r"compiler\.misc\.location:\s*kindname\.(?P<scope>[a-z]+)")
# `compiler.err.does.not.override.abstract` 这类不属本工具判据，但要计数，免得「0 缺失」被误读成全绿。
_OTHER_ERR = re.compile(r"^(?P<file>[^:]+):(?P<line>\d+):\d+:\s+compiler\.err\.")


def java_sources(root: str) -> list[str]:
    """递归收集 `.java`；root 本身是文件时只返回它。"""
    if os.path.isfile(root):
        return [root]
    found: list[str] = []
    for base, _dirs, files in os.walk(root):
        for name in files:
            if name.endswith(".java"):
                found.append(os.path.join(base, name))
    return sorted(found)


def run_javac(sources: list[str], view: list[str], extra_cp: list[str], sourcepath: list[str]) -> str:
    """跑 javac，返回 stderr。用参数文件传源码清单（命令行长度有上限）。"""
    import tempfile

    classpath = os.pathsep.join(view + extra_cp)
    # `-d` 必须是**真实目录**：`/dev/null` 会被 javac 判成 `file.not.directory`，
    # 于是它一条源码都不编、只吐那一行错。第一版就是这么踩的——`missing-names=0` 看起来像全绿，
    # 实际是「javac 根本没干活」。所以下面把 `-d` 指到一个临时目录，并在自证行里报源码条数。
    out_dir = tempfile.mkdtemp(prefix="unimute-gaps-")
    cmd = [
        "javac",
        "-XDrawDiagnostics",
        # **必须放大错误上限**：javac 默认 `-Xmaxerrs 100`，超过就停下并只报 100 条。
        # 本仓 `net/neoforged/**` 起步就是 100 条，于是「100」这个数看起来像精确值，其实是上限——
        # 之前所有「100 个错误」的说法都建立在被截断的数据上。放大之后才知道真实的规模。
        "-Xmaxerrs", "100000",
        "-proc:none",
        "-nowarn",
        "-encoding", "UTF-8",
        "-d", out_dir,
        "-cp", classpath,
        "-sourcepath", os.pathsep.join(sourcepath),
    ]
    if len(sources) > 60:
        # 参数文件：每行一个路径，避免 ARG_MAX。
        with tempfile.NamedTemporaryFile("w", suffix=".txt", delete=False, encoding="utf-8") as handle:
            handle.write("\n".join(sources))
            argfile = handle.name
        try:
            cmd.append("@" + argfile)
            done = subprocess.run(cmd, capture_output=True, text=True, check=False)
        finally:
            os.unlink(argfile)
    else:
        done = subprocess.run(cmd + sources, capture_output=True, text=True, check=False)
    return done.stderr


def parse(stderr: str) -> tuple[dict[tuple[str, str], list[tuple[str, int]]], int]:
    """→ {(kind, name): [(file, line), ...]}, 其它错误条数。"""
    gaps: dict[tuple[str, str], list[tuple[str, int]]] = collections.defaultdict(list)
    other = 0
    for raw in stderr.splitlines():
        line = raw.strip()
        match = _DOESNT_EXIST.match(line)
        if match:
            gaps[("type-absent", match.group("name").strip())].append(
                (os.path.basename(match.group("file")), int(match.group("line"))))
            continue
        match = _CANT_RESOLVE.match(line)
        if match:
            name = match.group("name").strip()
            # 空名字是 javac 在某些形态下吐的占位，留着会变成一行「缺 ''」的噪音。
            if name:
                location = _LOCATION.search(line)
                # 找不到 location 字段时按「成员缺失」记：那种形态 javac 一定是在一个已知类里找东西。
                kind = "type-absent" if (location and location.group("scope") == "package") else "member-absent"
                gaps[(kind, name)].append(
                    (os.path.basename(match.group("file")), int(match.group("line"))))
            continue
        if _OTHER_ERR.match(line):
            other += 1
    return gaps, other


def main() -> int:
    parser = argparse.ArgumentParser(description="扫源码引用的名字在编译视图里缺哪些")
    parser.add_argument("--src", required=True, help="源码根（目录或单个文件）")
    parser.add_argument("--view", required=True, nargs="+", help="编译视图 jar（可多个）")
    parser.add_argument("--cp", nargs="*", default=[], help="额外 classpath（jar 或目录）")
    parser.add_argument("--sourcepath", nargs="*", default=None, help="默认取 --src 的父级链")
    parser.add_argument("--out", default="-", help="输出 TSV 路径，默认 stdout")
    parser.add_argument("--fail-on-gaps", action="store_true",
                        help="有任何缺失就退出 1（当闸用）")
    args = parser.parse_args()

    sources = java_sources(args.src)
    if not sources:
        print(f"COMPILE_VIEW_GAPS failed kind=no-sources src={args.src}", file=sys.stderr)
        return 2

    sourcepath = args.sourcepath or ["src/main/java"]
    stderr = run_javac(sources, args.view, args.cp, sourcepath)
    gaps, other = parse(stderr)

    lines = ["kind\tmissing\toccurrences\tfirst_file\tfirst_line"]
    for (kind, name), places in sorted(gaps.items(), key=lambda item: (-len(item[1]), item[1][0][0])):
        first_file, first_line = places[0]
        lines.append(f"{kind}\t{name}\t{len(places)}\t{first_file}\t{first_line}")

    text = "\n".join(lines) + "\n"
    if args.out == "-":
        sys.stdout.write(text)
    else:
        os.makedirs(os.path.dirname(args.out) or ".", exist_ok=True)
        with open(args.out, "w", encoding="utf-8") as handle:
            handle.write(text)

    # 自证行：三个数分开报，这样「0 缺失」不会被「解析失败」冒充。
    # 一条诊断都没解析出来时（javac 崩了、视图路径写错），`gaps=0` 必须配 `other-errors` 一起看。
    print(f"COMPILE_VIEW_GAPS sources={len(sources)} missing-names={len(gaps)} "
          f"occurrences={sum(len(v) for v in gaps.values())} other-errors={other} "
          f"type-absent={sum(1 for (kind, _name) in gaps if kind == 'type-absent')} "
          f"member-absent={sum(1 for (kind, _name) in gaps if kind == 'member-absent')}", file=sys.stderr)

    if args.fail_on_gaps and gaps:
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())