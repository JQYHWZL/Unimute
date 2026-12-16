#!/usr/bin/env python3
"""Indigo 族的级联闭包清单（补 `AbstractBlockRenderContext` 之前必须先看的东西）。

**为什么先出清单再动代码**：`net/fabricmc/fabric/impl/client/indigo/**` 是 Fabric API 的渲染实现内部，
`AbstractBlockRenderContext` 一补就要连带 `aocalc`、`mesh`、`render` 三族；而「连带多少」不是感觉，
是可以从**真实 jar 的引用图**上数出来的。这份清单就是那个数。

判据来源（都可复算）：
* `net.fabricmc:fabric-api:0.92.2+1.20.1`（与 `libs/shim-upstream-surface-*.properties` 同一个工件，
  类在嵌套 jar 里，外层 sha256 `4500f844…`）——引用图与成员面都取自它；
* 真实制品 `iris-1.7.6+mc1.20.1.jar`、`oculus-mc1.20.1-1.8.0.jar`（modrinth CDN，见 `scripts/corpus-1201.tsv`）——
  「谁在踩这个类」取自它们；
* 我们的垫片树 `src/main/java`——「已经有什么」取自它。

用法：
    python tools/classgate/shims/fabric/indigo/closure.py \
        --fabric-api <fabric-api jar> --referrer <iris jar> --referrer <oculus jar> \
        --root net/fabricmc/fabric/impl/client/indigo/renderer/render/AbstractBlockRenderContext

输出：`closure.tsv`（一行为一个类）+ `DECISION.md`（人读的结论与代价）。
"""

from __future__ import annotations

import argparse
import io
import os
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
CLASSGATE = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
REPO = os.path.abspath(os.path.join(HERE, "..", "..", "..", "..", ".."))
sys.path.insert(0, CLASSGATE)

import classfile  # noqa: E402

PREFIX = "net/fabricmc/"


def iter_classes(path: str):
    """逐类产出 (内部名, ClassInfo)。Fabric API 的类在 `META-INF/jars/*.jar` 里，要下潜一层。"""
    with zipfile.ZipFile(path) as outer:
        names = outer.namelist()
        sources = []
        if any(name.endswith(".class") for name in names):
            sources.append(outer)
        for name in names:
            if name.startswith("META-INF/jars/") and name.endswith(".jar"):
                sources.append(zipfile.ZipFile(io.BytesIO(outer.read(name))))
        for archive in sources:
            for entry in sorted(archive.namelist()):
                if not entry.endswith(".class"):
                    continue
                yield classfile.parse(archive.read(entry))


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="Indigo 族级联闭包清单")
    parser.add_argument("--fabric-api", required=True)
    parser.add_argument("--referrer", action="append", default=[])
    parser.add_argument("--root", action="append", default=[])
    parser.add_argument("--out", default=HERE)
    args = parser.parse_args(argv)

    index = {}
    for info in iter_classes(args.fabric_api):
        index[info.name] = info
    print("INDEX classes=%d" % len(index))

    # 真实制品引用了哪些 fabric 类、各几次。
    #
    # **两种引用分开数**：常量池里的类常量是「链接期就需要这个类型」（缺了即 NoClassDefFoundError）；
    # `@Mixin(targets = "net/fabricmc/…")` 里的类名是**字符串**，只在注入期被解析，缺了是「目标类不存在」
    # 而不是链接失败。混成一个数会让结论差一个数量级——oculus 就是只有后者、没有前者。
    referrer_hits: dict[str, dict[str, int]] = {}
    referrer_targets: dict[str, dict[str, int]] = {}
    for path in args.referrer:
        artifact = os.path.basename(path)
        hits: dict[str, int] = {}
        targets: dict[str, int] = {}
        for info in iter_classes(path):
            for target, ref in info.refs.items():
                if target.startswith(PREFIX):
                    hits[target] = hits.get(target, 0) + int(ref.get("count", 1))
            for internal, _where in info.declared_targets:
                if internal.startswith(PREFIX):
                    targets[internal] = targets.get(internal, 0) + 1
        referrer_hits[artifact] = hits
        referrer_targets[artifact] = targets
        print("REFERRER %s class-constants=%d mixin-targets=%d" % (artifact, len(hits), len(targets)))

    roots = args.root or sorted({t for hits in list(referrer_hits.values()) + list(referrer_targets.values())
                                 for t in hits})
    if not roots:
        print("没有 root：既没给 --root，也没有制品引用 net/fabricmc/**", file=sys.stderr)
        return 2

    # 闭包：沿 fabric 内部的引用扩
    depth: dict[str, int] = {}
    queue = [(root, 0) for root in roots]
    while queue:
        name, level = queue.pop(0)
        if name in depth:
            continue
        depth[name] = level
        info = index.get(name)
        if info is None:
            continue
        for target in info.refs:
            if target.startswith(PREFIX) and target not in depth:
                queue.append((target, level + 1))

    def in_tree(name: str) -> bool:
        return os.path.isfile(os.path.join(REPO, "src", "main", "java", name.split("$")[0] + ".java"))

    rows = []
    for name in sorted(depth, key=lambda n: (depth[n], n)):
        info = index.get(name)
        members = 0
        if info is not None:
            members = sum(1 for m in info.methods if m.access & (0x1 | 0x4)) + \
                      sum(1 for f in info.fields if f.access & (0x1 | 0x4))
        parts = ["%s:const=%d" % (artifact, hits[name]) for artifact, hits in referrer_hits.items() if name in hits]
        parts += ["%s:mixin=%d" % (artifact, hits[name]) for artifact, hits in referrer_targets.items() if name in hits]
        refs_by = ", ".join(parts)
        rows.append((name, depth[name], members, "YES" if in_tree(name) else "NO",
                     "YES" if info is not None else "NO", refs_by))

    out = os.path.join(args.out, "closure.tsv")
    with io.open(out, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("# Indigo 族级联闭包（生成方 tools/classgate/shims/fabric/indigo/closure.py）\n")
        handle.write("# depth = 从 root 出发沿 net/fabricmc/** 内部引用走了几跳\n")
        handle.write("class\tdepth\tpublic_members\tin_shim_tree\tin_fabric_api\treferenced_by\n")
        for name, level, members, tree, api, refs_by in rows:
            handle.write("%s\t%d\t%d\t%s\t%s\t%s\n" % (name, level, members, tree, api, refs_by))

    missing = [row for row in rows if row[3] == "NO"]
    direct = [row for row in rows if row[1] == 0]
    print("CLOSURE classes=%d missing_from_tree=%d direct_roots=%d max_depth=%d"
          % (len(rows), len(missing), len(direct), max((row[1] for row in rows), default=0)))
    for name, level, members, tree, api, refs_by in rows[:10]:
        print("  d=%d members=%d tree=%s %s" % (level, members, tree, name))
    print("WROTE %s" % out)
    return 0 if rows else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
