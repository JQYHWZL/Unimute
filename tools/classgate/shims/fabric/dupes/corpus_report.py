#!/usr/bin/env python3
"""45 件真实语料里「加载时必然撞到的同名副本」清单（宿主侧等价副本合并的验收底稿）。

判据复用 `dupclass.py`（同一份归一化：去调试信息与栈映射帧、常量池按内容、跳转按指令序号），
本脚本只多做两件事：
1. 把每个类归到**谁的事**上：`net/minecraft/**` 不归我们；第三方内嵌库不在合并范围；
   `net/fabricmc/**`、`net/minecraftforge/**`、`org/spongepowered/**`、`cpw/mods/**`、
   `com/electronwill/**` 是宿主面（我们或我们提供的垫片）——**只有这一类才需要宿主处理**。
2. 产出一句话结论：几组、其中几组要问玩家、几组只加载一份。

用法：
    python tools/classgate/shims/fabric/dupes/corpus_report.py --corpus <目录> --out handoffs/corpus-duplicate-classes.tsv
"""

from __future__ import annotations

import argparse
import io
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import dupclass  # noqa: E402

HOST_FACE = ("net/fabricmc/", "net/minecraftforge/", "net/neoforged/", "org/spongepowered/",
             "cpw/mods/", "com/electronwill/", "org/apache/logging/")


def origin_of(name: str) -> str:
    if name.startswith("net/minecraft/") or name.startswith("com/mojang/"):
        return "not-ours-minecraft"
    for prefix in HOST_FACE:
        if name.startswith(prefix):
            return "host-face"
    return "third-party-or-mod"


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="语料内同名副本清单")
    parser.add_argument("--corpus", required=True)
    parser.add_argument("--out", required=True)
    parser.add_argument("--name", default="")
    args = parser.parse_args(argv)

    artifacts = sorted(os.path.join(args.corpus, entry) for entry in os.listdir(args.corpus)
                       if entry.endswith(".jar"))
    if args.name:
        wanted = {line.strip() for line in io.open(args.name, encoding="utf-8") if line.strip()}
        artifacts = [path for path in artifacts if os.path.basename(path) in wanted]

    by_class: dict[str, list[tuple[str, str]]] = {}
    unverified: dict[str, str] = {}
    for path in artifacts:
        for source, entry, data in dupclass.iter_entries(path):
            try:
                name, print_ = dupclass.fingerprint(data)
            except Exception as error:  # 解析不了就记，不猜
                unverified[entry] = "%s: %s" % (source, error)
                continue
            by_class.setdefault(name, []).append((source, print_))

    rows = []
    counts: dict[tuple[str, str], int] = {}
    for name in sorted(by_class):
        copies = by_class[name]
        if len(copies) < 2:
            continue
        fingerprints = {print_ for _source, print_ in copies}
        verdict = "SAME_CODE" if len(fingerprints) == 1 else "DIFF_CODE"
        origin = origin_of(name)
        counts[(origin, verdict)] = counts.get((origin, verdict), 0) + 1
        rows.append((name, verdict, origin, len(copies), len(fingerprints),
                     ";".join(sorted({source for source, _ in copies})),
                     ";".join(sorted({print_[:12] for _source, print_ in copies}))))

    with io.open(args.out, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("# 45 件真实语料里的同名多份副本（生成方 tools/classgate/shims/fabric/dupes/corpus_report.py）\n")
        handle.write("# 判据与 dupclass.py 同一份：归一化（去调试信息与栈映射帧、常量池按内容、跳转按指令序号）\n")
        handle.write("# origin: host-face（需要宿主处理）| not-ours-minecraft | third-party-or-mod\n")
        handle.write("# 只列 ≥2 份副本的类；UNVERIFIED 记 %d 个（不进本表）\n" % len(unverified))
        handle.write("class\tverdict\torigin\tcopies\tdistinct_fingerprints\tsources\tfingerprints\n")
        for row in rows:
            handle.write("\t".join(str(x) for x in row) + "\n")

    host_same = counts.get(("host-face", "SAME_CODE"), 0)
    host_diff = counts.get(("host-face", "DIFF_CODE"), 0)
    other_same = sum(count for (origin, verdict), count in counts.items()
                     if origin != "host-face" and verdict == "SAME_CODE")
    other_diff = sum(count for (origin, verdict), count in counts.items()
                     if origin != "host-face" and verdict == "DIFF_CODE")
    print("CORPUS artifacts=%d classes=%d groups=%d unverified=%d"
          % (len(artifacts), len(by_class), len(rows), len(unverified)))
    print("  host-face      SAME=%d DIFF=%d" % (host_same, host_diff))
    print("  其它（MC / 第三方 / 模组自己） SAME=%d DIFF=%d" % (other_same, other_diff))
    print("只需加载一份 %d 组；要问玩家 %d 组（host-face 内）；另外 %d 组不在合并范围"
          % (host_same, host_diff, other_same + other_diff))
    for row in rows:
        if row[2] == "host-face" and row[1] == "DIFF_CODE":
            print("   CONFLICT", row[0], "sources:", row[5])
    print("WROTE %s" % args.out)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
