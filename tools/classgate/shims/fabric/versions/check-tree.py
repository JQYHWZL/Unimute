#!/usr/bin/env python3
"""类级对照：我们的 `net/fabricmc/**` 垫片树 vs 两只上游工件的上游面（纯标准库）。

只判**类级**（在不在）。成员级不在这里判——`tools/shim-surface` 是成员级的唯一基准产出方，
再写一份成员判据就会得到第二套答案，那是本仓库反复吃亏的形态。

**两只工件，不许混成一张面**（第一版把它们混了，结果 83 个 fabric-api 类被报成「我们编的类」）：
* `net/fabricmc/loader/**`、`net/fabricmc/api/**` → `net.fabricmc:fabric-loader`（`coverage/fabric-loader-*.tsv`）；
* `net/fabricmc/fabric/**` → `net.fabricmc:fabric-api`（`coverage/fabric-api-*.tsv`，类在嵌套 jar 里）。

输出 `tree-vs-upstream.tsv`：每行一个类，列
    class  artifact  in_<工件版本>…  shim  verdict
verdict 只有四值：
    shimmed-in-all-artifacts   我们垫了，上游该工件的每个版本线都有
    shimmed-in-some-artifacts  我们垫了，上游只有部分版本有（跨线合并的候选，要单独看）
    shimmed-not-upstream       我们垫了，上游任何工件/版本都没有（可疑：抄错包名或编造的类）
    upstream-not-shimmed       上游有、我们没有（补类清单）

用法：
    python tools/classgate/shims/fabric/versions/check-tree.py
"""

from __future__ import annotations

import argparse
import glob
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(HERE, "..", "..", "..", "..", ".."))

TYPE_DECL = re.compile(r"\b(?:class|interface|enum|record|@interface)\s+([A-Za-z_$][A-Za-z0-9_$]*)")


def upstream_classes(path: str) -> set[str]:
    found: set[str] = set()
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            if not line.strip() or line.startswith("#"):
                continue
            parts = line.rstrip("\n").split("\t")
            if parts[0] == "CLASS" and len(parts) > 1:
                found.add(parts[1])
    return found


def shim_files(root: str, prefix: str) -> set[str]:
    """我们声明了哪些顶层类（内部名）。

    **不解析源码里的嵌套声明**：那一层用正则猜会把 `Outer$A$B` 串错（第一版就这么把
    `LanguageAdapter$MissingSuperclassBehavior$Options` 报成了「我们编的类」）。
    嵌套类是否存在，由「上游 coverage 里的名字，其顶层文件在我们树里」来判——那是精确的。
    """
    base = os.path.join(root, *prefix.split("/"))
    found: set[str] = set()
    for path in glob.glob(os.path.join(base, "**", "*.java"), recursive=True):
        relative = os.path.relpath(path, root).replace(os.sep, "/")
        found.add(relative[:-len(".java")])
    return found


def _nested(path: str) -> list[str]:
    """文件里声明的嵌套类型名（一层深度按声明顺序累加路径；够用即可，判错的代价由 coverage 兜）。"""
    nested: list[str] = []
    depth = 0
    pending: str | None = None
    stack: list[str] = []
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            stripped = line.strip()
            if stripped.startswith(("//", "*", "/*")):
                continue
            match = TYPE_DECL.search(stripped)
            if match and depth >= 1:
                pending = match.group(1)
            for char in stripped:
                if char == "{":
                    if pending is not None:
                        stack.append(pending)
                        nested.append("$".join(stack))
                        pending = None
                    depth += 1
                elif char == "}":
                    depth -= 1
                    if stack and depth < len(stack):
                        stack.pop()
    return nested


def artifact_of(name: str) -> str:
    return "fabric-api" if name.startswith("net/fabricmc/fabric/") else "fabric-loader"


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="垫片树 vs 上游工件的类级对照")
    parser.add_argument("--root", default=os.path.join(REPO, "src", "main", "java"))
    parser.add_argument("--prefix", default="net/fabricmc")
    parser.add_argument("--out", default=os.path.join(HERE, "tree-vs-upstream.tsv"))
    args = parser.parse_args(argv)

    coverage: dict[str, dict[str, set[str]]] = {"fabric-loader": {}, "fabric-api": {}}
    for path in sorted(glob.glob(os.path.join(HERE, "coverage", "*.tsv"))):
        base = os.path.basename(path)[:-len(".tsv")]
        artifact = "fabric-api" if base.startswith("fabric-api-") else "fabric-loader"
        version = base[len(artifact) + 1:]
        coverage[artifact][version] = upstream_classes(path)
    if not any(coverage.values()):
        print("没有 coverage/*.tsv：先跑 scan.py", file=sys.stderr)
        return 2

    mine = shim_files(args.root, args.prefix)

    def shimmed(name: str) -> bool:
        return name.split("$")[0] in mine
    rows = []
    for artifact, versions in coverage.items():
        ordered = sorted(versions)
        universe = set(mine) | {name for names in versions.values() for name in names}
        for name in sorted(n for n in universe if artifact_of(n) == artifact):
            present = {version: (name in versions[version]) for version in ordered}
            ours = shimmed(name)
            if ours and ordered and all(present.values()):
                verdict = "shimmed-in-all-artifacts"
            elif ours and any(present.values()):
                verdict = "shimmed-in-some-artifacts"
            elif ours:
                verdict = "shimmed-not-upstream"
            else:
                verdict = "upstream-not-shimmed"
            rows.append((artifact, name, ordered, present, ours, verdict))

    with open(args.out, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("# 类级对照：垫片树 vs 上游工件面（生成方 check-tree.py）\n")
        handle.write("artifact\tclass\tversions\tshim\tverdict\n")
        for artifact, name, ordered, present, ours, verdict in rows:
            handle.write("%s\t%s\t%s\t%s\t%s\n" % (
                artifact, name,
                ",".join("%s=%s" % (version, "YES" if present[version] else "NO") for version in ordered),
                "YES" if ours else "NO", verdict))

    print("TREE_VS_UPSTREAM root=%s prefix=%s artifacts=%s" % (
        args.root, args.prefix, ", ".join("%s(%d versions)" % (a, len(v)) for a, v in coverage.items() if v)))
    for verdict in ("shimmed-in-all-artifacts", "shimmed-in-some-artifacts",
                    "shimmed-not-upstream", "upstream-not-shimmed"):
        for artifact in ("fabric-loader", "fabric-api"):
            count = sum(1 for row in rows if row[0] == artifact and row[5] == verdict)
            if count or verdict.startswith("shimmed"):
                print("  %-26s %-13s %d" % (verdict, artifact, count))
    # 我们声明了、但上游任何工件都没有这个顶层类的：只有顶层类才判（嵌套名不在此列）
    covered_tops = {name.split("$")[0] for names in coverage.values() for vers in names.values()
                    for name in vers}
    unclaimed = sorted(name for name in mine if name not in covered_tops)
    for name in unclaimed:
        rows.append((artifact_of(name), name, [], {}, True, "shimmed-not-upstream"))
    suspect = unclaimed
    if suspect:
        print("SUSPECT_NOT_UPSTREAM %d: %s" % (len(suspect), ",".join(suspect[:10])))
    print("WROTE %s" % args.out)
    return 0 if not suspect else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
