#!/usr/bin/env python3
"""从一份既有报表合成基线（v2：keys + 输入身份）。

为什么需要它：基线不许手写。手写的基线只有一个后果——没人知道它对应哪次运行、哪份宿主、哪份表，
于是"涨了 3 条"这句判断永远无法重新评估。仓库自己的缺口表就写着这条规矩
（`libs/shim-surface/shim-surface-gaps.tsv` 表头：没有两个 sha 的结论不可重新评估）。

用法（在一份已经跑好的报表上合成基线，不需要重新扫 42 件制品）：

    python3 tools/classgate/make_baseline.py \
        --report reports/1201-42件/classgate-report.json \
        --host libs/minecraft-1.20.1-intermediary.jar \
        --mappings libs/maps/mojmap-intermediary-a577a487.tiny \
        --shims src/main/java \
        --out tools/classgate/baseline-1201-42.json

键格式与 `classgate.py` 的棘轮一致：`CODE<TAB>类名`，只收 error 级（warn 级要拦涨就加 `--strict`）。
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import javasource  # noqa: E402

ERROR_CODES = {
    "SHIM_CLASS_ABSENT", "SHIM_SELF_ABSENT", "XVER_CLASS_ABSENT", "XVER_TARGET_ABSENT",
    "LINKAGE_ABSTRACT_UNIMPLEMENTED",
}
WARN_CODES = {"LIB_ABSENT", "SELF_SCOPE_ABSENT", "XVER_UNCOVERED", "UNKNOWN"}


def sha16(path: str) -> str:
    with open(path, "rb") as handle:
        return hashlib.sha256(handle.read()).hexdigest()[:16]


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="从报表合成 classgate 基线")
    parser.add_argument("--report", required=True)
    parser.add_argument("--host", required=True)
    parser.add_argument("--mappings", required=True)
    parser.add_argument("--shims", required=True)
    parser.add_argument("--out", required=True)
    parser.add_argument("--strict", action="store_true", help="warn 级也进基线")
    args = parser.parse_args(argv)

    for path in (args.report, args.host, args.mappings, args.shims):
        if not os.path.exists(path):
            print("make_baseline: 输入不可用：%s" % path, file=sys.stderr)
            return 3

    with open(args.report, encoding="utf-8") as handle:
        report = json.load(handle)

    wanted = ERROR_CODES | (WARN_CODES if args.strict else set())
    keys: set[str] = set()
    for code, entries in report.get("buckets", {}).items():
        if code not in wanted:
            continue
        for entry in entries:
            keys.add(code + "\t" + entry["name"])

    tree = hashlib.sha256()
    shim_tree = javasource.scan(args.shims, ("net.fabricmc", "net.minecraftforge", "org.spongepowered",
                                             "net.neoforged", "org.apache.logging", "cpw.mods",
                                             "com.electronwill"))
    for name, path in sorted(shim_tree.provided.items()):
        tree.update(("%s\t%s\n" % (name, path)).encode("utf-8"))

    baseline = {
        "format": "classgate-baseline-v2",
        "keys": sorted(keys),
        "inputs": {
            "host": sha16(args.host),
            "mappings": hashlib.sha256(open(args.mappings, "rb").read()).hexdigest(),
            "shim.tree": tree.hexdigest(),
            "artifacts": {item["path"]: item["sha256"] for item in report.get("artifacts", [])},
        },
    }
    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    with open(args.out, "w", encoding="utf-8") as handle:
        json.dump(baseline, handle, ensure_ascii=False, indent=2)
        handle.write("\n")
    print("make_baseline keys=%d artifacts=%d -> %s"
          % (len(keys), len(baseline["inputs"]["artifacts"]), args.out))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
