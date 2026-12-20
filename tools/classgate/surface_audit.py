#!/usr/bin/env python3
"""surface_audit — 三家加载器的「API 面 / 便利功能」覆盖审计。

和 `classgate.py` 的分工：
* `classgate` 从**制品**往下看（谁引用了什么，链接期会不会炸）；
* `surface_audit` 从**上游表面**往下看（上游 API 有哪些，我们提供了多少，缺的属于谁的责任）。

三份输入，各回答一件事：
1. `libs/shim-upstream-surface-*.tsv.gz`：上游表面清单（CLASS / MEMBER 两级，带 source.jar）——
   **这是"三个加载器所有 API"的可计算形态**。没有它，覆盖率就只能靠感觉。
2. `src/main/java/**`：我们的垫片树提供了哪些类（`javasource` 还原嵌套二进制名）。
3. `libs/shim-surface/shim-surface-gaps.tsv`：成员级的处置账（fill / deferred / absent-class / declared-gap…）。

三条输出：
* 按 source.jar 的类级覆盖；
* **按责任拆开**的覆盖（这一条比总覆盖率重要一万倍：`fabric-api` 是模组，`ForgeAutoRenamingTool` 是工具链，
  它们的"缺"不是加载器的债；把三类混在一个百分比里，报表就只能得出错的结论）；
* 便利功能锚点表（`features.tsv`）的逐行判定。

用法：
    python3 classgate/surface_audit.py \
        --surface unimute-src/libs/shim-upstream-surface-fe28d5b9.tsv.gz \
        --shims unimute-src/src/main/java \
        --gaps unimute-src/libs/shim-surface/shim-surface-gaps.tsv \
        --features classgate/features.tsv \
        --out reports/surface
"""

from __future__ import annotations

import argparse
import collections
import gzip
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import javasource  # noqa: E402

# 责任划分：**先按 jar 定责任，再谈覆盖率**。
# 顺序有意义：同一个 jar 里既有 loader API 也有工具类时，按类再细分（见 classify_responsibility）。
JAR_RESPONSIBILITY = {
    "net.fabricmc:fabric-api:0.92.2+1.20.1": "mixed",
    "net.minecraftforge:forge:1.20.1-47.4.28:universal": "loader-api",
    "org.spongepowered:mixin:0.8.5": "mixed",
    "net.minecraftforge:fmlloader:1.20.1-47.4.28": "loader-api",
    "cpw.mods:modlauncher:10.0.9": "launcher",
    "net.minecraftforge:fmlcore:1.20.1-47.4.28": "loader-api",
    "net.minecraftforge:forgespi:7.0.1": "loader-api",
    "net.minecraftforge:eventbus:6.2.33": "loader-api",
    "cpw.mods:securejarhandler:2.1.10": "launcher",
    "net.minecraftforge:accesstransformers:8.0.4": "loader-api",
    "net.minecraftforge:JarJarFileSystems:0.3.19": "launcher",
    "net.minecraftforge:JarJarMetadata:0.3.19": "launcher",
    "net.minecraftforge:JarJarSelector:0.3.19": "launcher",
    "net.minecraftforge:coremods:5.2.4": "loader-api",
    "net.minecraftforge:javafmllanguage:1.20.1-47.4.28": "loader-api",
    "net.minecraftforge:lowcodelanguage:1.20.1-47.4.28": "loader-api",
    "net.minecraftforge:mclanguage:1.20.1-47.4.28": "loader-api",
    "net.minecraftforge:fmlearlydisplay:1.20.1-47.4.28": "loader-api",
    "cpw.mods:bootstraplauncher:1.1.2": "launcher",
    "com.electronwill.night-config:core:3.6.4": "external",
    "com.electronwill.night-config:toml:3.6.4": "external",
}

# 模组/工具链的类前缀：这些"缺"不是加载器的债
MOD_PROVIDED_PREFIXES = ("net/fabricmc/fabric/",)
DEVTOOL_PREFIXES = (
    "org/spongepowered/tools/",          # @Mixin 注解处理器
    "net/minecraftforge/ForgeAutoRenamingTool/", "net/minecraftforge/installertools/",
    "net/minecraftforge/srgutils/", "net/minecraftforge/binarypatcher/",
    "net/minecraftforge/jarsplitter/", "net/minecraftforge/mergetool/",
    "net/minecraftforge/unsafe/",
)


def classify_responsibility(jar: str, cls: str) -> str:
    if cls.startswith(MOD_PROVIDED_PREFIXES):
        return "mod-provided"          # Fabric API 本体：应当作为模组被装进来
    if cls.startswith(DEVTOOL_PREFIXES):
        return "devtool"               # 注解处理器 / 重映射工具：不进运行期
    return JAR_RESPONSIBILITY.get(jar, "loader-api" if "fabricmc" in jar else "loader-api")


def load_surface(path: str) -> tuple[dict[str, set[str]], dict[str, int], set[str]]:
    """返回 (jar -> 类集合, jar -> 成员行数, 全部上游类)。"""
    classes: dict[str, set[str]] = collections.defaultdict(set)
    members: dict[str, int] = collections.Counter()
    opener = gzip.open if path.endswith(".gz") else open
    with opener(path, "rt", encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#"):
                continue
            cells = line.rstrip("\n").split("\t")
            if cells[0] == "CLASS":
                classes[cells[9]].add(cells[1])
            elif cells[0] == "MEMBER":
                members[cells[9]] += 1
    everything = {name for names in classes.values() for name in names}
    return dict(classes), dict(members), everything


def load_gaps(path: str) -> dict[str, collections.Counter]:
    """族 -> disposition 计数（族从类前缀取）。"""
    families = {
        "net/fabricmc": "fabric", "net/minecraftforge": "forge", "net/neoforged": "neoforge",
        "org/spongepowered": "mixin", "cpw/mods": "cpw", "org/apache/logging": "log4j",
        "com/electronwill": "nightconfig",
    }
    out: dict[str, collections.Counter] = collections.defaultdict(collections.Counter)
    if not os.path.exists(path):
        return out
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#"):
                continue
            cells = line.rstrip("\n").split("\t")
            if len(cells) < 9:
                continue
            family = "other"
            for prefix, name in families.items():
                if cells[1].startswith(prefix):
                    family = name
                    break
            out[family][cells[8] or "(未处置)"] += 1
    return dict(out)


def load_features(path: str) -> list[dict]:
    rows: list[dict] = []
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#") or not line.strip():
                continue
            cells = line.rstrip("\n").split("\t")
            if len(cells) < 5:
                raise SystemExit("%s: 行字段不足 5 列：%r" % (path, cells[:3]))
            rows.append({
                "loader": cells[0], "feature": cells[1],
                "anchors": [item for item in cells[2].split(";") if item],
                "category": cells[3], "note": cells[4],
            })
    return rows


def judge_feature(row: dict, provided: set[str], upstream: set[str]) -> dict:
    have, missing, unknown = [], [], []
    for anchor in row["anchors"]:
        internal = anchor.replace(".", "/")
        if internal in provided:
            have.append(anchor)
        elif internal in upstream:
            missing.append(anchor)       # 上游确认存在，我们没提供 → 真缺口
        else:
            unknown.append(anchor)       # 上游表里也没有 → 证据不足
    if not missing and not unknown:
        status = "齐全"
    elif have and (missing or unknown):
        status = "部分"
    elif not have:
        status = "缺失" if missing else "未证"
    else:
        status = "部分"
    if row["category"] == "mod-provided":
        status = "不归加载器" if status != "齐全" else "齐全（多余）"
    elif row["category"] == "devtool" and missing:
        status = "不归运行期" if not have else "部分（运行期无关）"
    return {**row, "status": status, "have": have, "missing": missing, "unknown": unknown,
            "covered": len(have), "total": len(row["anchors"])}


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="三家加载器 API 面覆盖审计")
    parser.add_argument("--surface", required=True)
    parser.add_argument("--shims", required=True)
    parser.add_argument("--gaps", required=True)
    parser.add_argument("--features", default=os.path.join(HERE, "features.tsv"))
    parser.add_argument("--out", required=True)
    args = parser.parse_args(argv)

    for path in (args.surface, args.shims, args.gaps, args.features):
        if not os.path.exists(path):
            print("surface_audit: 输入不可用：%s" % path, file=sys.stderr)
            return 3

    tree = javasource.scan(args.shims, ("net.fabricmc", "net.minecraftforge", "org.spongepowered",
                                        "net.neoforged", "org.apache.logging", "cpw.mods",
                                        "com.electronwill"))
    provided = {name.replace(".", "/") for name in tree.provided}
    classes, members, upstream = load_surface(args.surface)
    gaps = load_gaps(args.gaps)
    features = [judge_feature(row, provided, upstream) for row in load_features(args.features)]

    # 按责任汇总
    buckets: dict[str, dict[str, int]] = collections.defaultdict(lambda: {"classes": 0, "have": 0, "members": 0})
    per_jar: list[dict] = []
    for jar, names in sorted(classes.items(), key=lambda item: -len(item[1])):
        have = [name for name in names if name in provided]
        per_jar.append({"jar": jar, "classes": len(names), "have": len(have),
                        "missing": len(names) - len(have), "members": members.get(jar, 0)})
        for name in names:
            responsibility = classify_responsibility(jar, name)
            buckets[responsibility]["classes"] += 1
            if name in provided:
                buckets[responsibility]["have"] += 1
        buckets[classify_responsibility(jar, next(iter(names)))]["members"] += members.get(jar, 0)

    loader_families = {
        "fabric": ("net/fabricmc", 0), "forge": ("net/minecraftforge", 0),
        "neoforge": ("net/neoforged", 0), "mixin": ("org/spongepowered", 0),
    }
    for family, (prefix, _) in loader_families.items():
        loader_families[family] = (prefix, sum(1 for name in provided if name.startswith(prefix)))

    report = {
        "format": "surface-audit-v1",
        "shim.classes": len(provided),
        "upstream.classes": len(upstream),
        "per_jar": per_jar,
        "responsibility": {key: dict(value) for key, value in buckets.items()},
        "gaps": {key: dict(value) for key, value in gaps.items()},
        "features": features,
        "shim.classes.by.loader": {key: value[1] for key, value in loader_families.items()},
    }

    os.makedirs(args.out, exist_ok=True)
    with open(os.path.join(args.out, "surface-audit.json"), "w", encoding="utf-8") as handle:
        json.dump(report, handle, ensure_ascii=False, indent=2)
        handle.write("\n")
    markdown = render(report)
    with open(os.path.join(args.out, "surface-audit.md"), "w", encoding="utf-8") as handle:
        handle.write(markdown + "\n")

    print("surface_audit shim.classes=%d upstream.classes=%d" % (len(provided), len(upstream)))
    for key, value in sorted(buckets.items()):
        total = value["classes"]
        print("surface_audit %-12s classes=%4d have=%4d (%.0f%%)"
              % (key, total, value["have"], 100.0 * value["have"] / total if total else 0))
    counts = collections.Counter(row["status"] for row in features)
    print("surface_audit features=%d %s" % (len(features), dict(counts)))
    print("surface_audit wrote %s" % os.path.join(args.out, "surface-audit.md"))
    return 0 if not any(row["status"] in ("缺失", "部分") and row["category"] == "loader-api"
                        for row in features) else 1


def render(report: dict) -> str:
    lines = ["# 三家加载器 API 面 / 便利功能覆盖审计", "",
             "垫片树提供类 **%d**，上游表面清单 **%d** 类。" % (report["shim.classes"], report["upstream.classes"]),
             "", "## 一、按责任拆开的覆盖（比总覆盖率有用）", "",
             "| 责任 | 上游类数 | 我们有 | 覆盖 | 成员行 |", "| --- | ---: | ---: | ---: | ---: |"]
    labels = {"loader-api": "加载器必须提供", "launcher": "启动链/launch plugin",
              "mod-provided": "由模组提供（不该我们管）", "devtool": "编译期/工具链（不进运行期）",
              "external": "外部依赖（构建声明）"}
    for key, value in sorted(report["responsibility"].items()):
        total, have = value["classes"], value["have"]
        lines.append("| %s | %d | %d | %.0f%% | %d |"
                     % (labels.get(key, key), total, have, 100.0 * have / total if total else 0,
                        value["members"]))
    lines += ["", "## 二、按上游 jar 的类级覆盖", "",
              "| source.jar | 类 | 有 | 缺 | 成员行 |", "| --- | ---: | ---: | ---: | ---: |"]
    for row in report["per_jar"]:
        lines.append("| `%s` | %d | %d | %d | %d |"
                     % (row["jar"], row["classes"], row["have"], row["missing"], row["members"]))
    lines += ["", "## 三、成员级处置账（`libs/shim-surface/shim-surface-gaps.tsv`）", "",
              "| 族 | " + " | ".join(sorted({k for v in report["gaps"].values() for k in v})) + " |",
              "| --- |" + " ---: |" * len({k for v in report["gaps"].values() for k in v})]
    columns = sorted({k for v in report["gaps"].values() for k in v})
    for family, value in sorted(report["gaps"].items()):
        lines.append("| %s | %s |" % (family, " | ".join(str(value.get(col, 0)) for col in columns)))
    lines += ["", "## 四、便利功能锚点", "", "| 加载器 | 功能 | 判定 | 锚点（有/总） | 缺的类 |",
              "| --- | --- | --- | --- | --- |"]
    for row in report["features"]:
        missing = "、".join("`%s`" % name for name in (row["missing"] + row["unknown"])[:3]) or "—"
        lines.append("| %s | %s | **%s** | %d/%d | %s |"
                     % (row["loader"], row["feature"], row["status"], row["covered"], row["total"], missing))
    return "\n".join(lines)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
