#!/usr/bin/env python3
"""upstream_surface — 从**加载器自己**的清点上游 API 面，判我们缺了哪些类。

为什么要有它（方向问题）：

`classgate.py` 从**制品**往下看：42 件 1.20.1 模组引用了什么，谁引用了不存在的类。
这条路的问题不是判据错，是**取样**错：制品集合决定结论集合。某一族类没被这 42 件
碰过，它就永远不出现在报表里——哪怕三个加载器都公开承诺它存在。Fabric Loader、
NeoForge 的 loader 包正是这样漏掉的（旧表面表里根本没有 `net.fabricmc:fabric-loader`
与任何 `net.neoforged:*`）。

本工具把方向反过来：**上游是全集，制品只是权重**。

1. 上游从哪来：`upstream/manifest.tsv` 逐行声明一个权威来源（maven 制品或 git 源码树），
   jar 走 zip 中央目录、源码树走 `git ls-tree`。每条都带版本与哈希，可复算。
2. 每个上游类归一份责任（`upstream/responsibility-rules.tsv`，数据不是代码）：
   `api` / `spi` / `mc-extension` 是**必须由我们提供**；
   `impl` / `devtool` / `mod-provided` / `external` 不是加载器的债，缺了不判红。
3. 判缺席的阶梯（顺序即结论）：
   SHIM（垫片树有）→ HOST（宿主 jar 有）→ INTENTIONAL（前缀被有意剔除）
   → DECLARED_GAP（缺口表记过）→ ABSENT（新的、没人认领的）。
4. 制品语料只做**权重**：某个缺席类被 N 件制品引用，就排在前面。不参与"存在与否"。

用法：
    python3 classgate/upstream_surface.py --fetch \
        --manifest classgate/upstream/manifest.tsv \
        --rules classgate/upstream/responsibility-rules.tsv \
        --cache .cache/upstream \
        --shims unimute-src/src/main/java \
        --host unimute-src/libs/minecraft-1.20.1-intermediary.jar \
        --gaps unimute-src/libs/shim-surface/shim-surface-gaps.tsv \
        --weights reports/1201-42件/verdicts.tsv.gz \
        --out reports/upstream

退出码：0 全清 / 2 有必须提供的类缺席 / 3 基线对不上（输入变了，不许拿旧基线判涨跌）。
"""

from __future__ import annotations

import argparse
import collections
import json
import os
import re
import subprocess
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import javasource  # noqa: E402

# 判红的三类责任：这些类模组在运行期会真的 new / implements / extends，缺了就是 NoClassDefFoundError
MUST_PROVIDE = ("api", "spi", "mc-extension")

# 编译器生成的匿名/局部内部类（`Foo$1`、`Foo$2`）与 `package-info`：
# 模组代码**无法按名字引用**它们（`$1` 只在外部类的字节码里出现），判它们缺席是纯噪声。
# 同理，我们的垫片只要提供了外部类，就不需要再造一个 `$1`。
SYNTHETIC = re.compile(r"\$\d+$")

# 源码树里什么算"要发布的类"：只看主源集，测试/构建脚本不算
# 多模块仓库（FancyModLoader 是 loader/src/main/java/…）与单模块（NeoForge 是 src/main/java/…）都要认，
# 所以判"是不是主源集"用**段匹配**而不是前缀匹配。
SRC_ONLY_MARKER = "/src/main/java/"
SRC_ONLY_ROOT = "src/main/java/"
SRC_SKIP_DIRS = ("src/test", "tests/", "testframework/", "buildSrc/", "src/main/resources/")


# ---------------------------------------------------------------- 读取输入

def load_rules(path: str) -> list[tuple[str, str, str]]:
    """责任规则：前缀 → 责任，first-match-wins。返回 [(前缀, 责任, 说明)]，长前缀优先。"""
    rules: list[tuple[str, str, str]] = []
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#") or not line.strip():
                continue
            cells = line.rstrip("\n").split("\t")
            if len(cells) < 2:
                continue
            rules.append((cells[0].rstrip("/"), cells[1], cells[2] if len(cells) > 2 else ""))
    # 长前缀优先：`net/neoforged/fml/loading` 必须先于 `net/neoforged/fml` 命中
    rules.sort(key=lambda r: -len(r[0]))
    return rules


def responsibility_of(cls: str, rules: list[tuple[str, str, str]]) -> str:
    for prefix, duty, _note in rules:
        if cls == prefix or cls.startswith(prefix + "/"):
            return duty
    return "unknown"


def load_manifest(path: str) -> list[dict]:
    rows: list[dict] = []
    with open(path, encoding="utf-8") as handle:
        header = None
        for line in handle:
            if line.startswith("#") or not line.strip():
                continue
            cells = line.rstrip("\n").split("\t")
            if header is None:
                header = cells
                continue
            rows.append(dict(zip(header, cells)))
    return rows


def load_unsupported_prefixes(shim_root: str) -> list[str]:
    """从 HostClassLoader 读有意剔除的前缀，避免把设计决策写成缺陷。"""
    path = os.path.join(shim_root, "dev", "unimute", "host", "HostClassLoader.java")
    out: list[str] = []
    try:
        text = open(path, encoding="utf-8").read()
    except OSError:
        return out
    marker = "UNSUPPORTED_SHIM_PREFIXES"
    idx = text.find(marker)
    if idx < 0:
        return out
    tail = text[idx:]
    start, depth = tail.find("List.of("), 0
    if start < 0:
        return out
    end = tail.find(");", start)
    for token in tail[start:end].split('"'):
        if "/" in token and "List.of" not in token:
            out.append(token)
    return out


def load_gaps(path: str) -> dict[str, str]:
    """类 → disposition（缺口表是成员级，取该类的第一条处置即可）。"""
    out: dict[str, str] = {}
    if not os.path.exists(path):
        return out
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#"):
                continue
            cells = line.rstrip("\n").split("\t")
            if len(cells) < 9:
                continue
            cls, disposition = cells[1], cells[8] or "(未处置)"
            out.setdefault(cls, disposition)
    return out


def load_weights(path: str | None) -> dict[str, int]:
    """类 → 被多少件制品引用（只做优先级权重，不参与存在性）。"""
    if not path or not os.path.exists(path):
        return {}
    opener = __import__("gzip").open if path.endswith(".gz") else open
    seen: dict[str, set[str]] = collections.defaultdict(set)
    with opener(path, "rt", encoding="utf-8") as handle:
        header = None
        for line in handle:
            cells = line.rstrip("\n").split("\t")
            if header is None:
                header = cells
                continue
            if len(cells) < 3:
                continue
            seen[cells[1]].add(cells[2])
    return {cls: len(items) for cls, items in seen.items()}


# ---------------------------------------------------------------- 枚举上游

def artifact_path(row: dict, cache: str) -> str:
    """source_id → cache 里的实体路径（jar 补 .jar，git 补 .git）。"""
    suffix = ".git" if row["kind"] == "git" else ".jar"
    return os.path.join(cache, row["source_id"] + suffix)


def classes_from_jar(path: str) -> set[str]:
    out: set[str] = set()
    with zipfile.ZipFile(path) as jar:
        for name in jar.namelist():
            if not name.endswith(".class"):
                continue
            if name.startswith("META-INF/") or name == "module-info.class":  # module-info / 多版本副本
                continue
            out.add(name[:-6])
    return out


def classes_from_git(repo_dir: str, roots: str) -> set[str]:
    names = subprocess.run(
        ["git", "-C", repo_dir, "ls-tree", "-r", "--name-only", "HEAD"],
        check=True, capture_output=True, text=True).stdout.splitlines()
    wanted = tuple(r for r in roots.split(",") if r)
    out: set[str] = set()
    for name in names:
        if not name.endswith(".java"):
            continue
        if any(name.startswith(skip) for skip in SRC_SKIP_DIRS):
            continue
        if not (name.startswith(SRC_ONLY_ROOT) or SRC_ONLY_MARKER in name):
            continue
        src = name.split(SRC_ONLY_MARKER if SRC_ONLY_MARKER in name else SRC_ONLY_ROOT, 1)[1][:-5]
        if wanted and not any(src.startswith(r) for r in wanted):
            continue
        out.add(src)
    return out


def fetch(rows: list[dict], cache: str) -> None:
    """按 manifest 把上游原样抓到 cache（jar 下载 / git 浅克隆）。已在则跳过。"""
    os.makedirs(cache, exist_ok=True)
    for row in rows:
        kind, ref = row["kind"], row["ref"]
        target = artifact_path(row, cache)
        if os.path.exists(target):
            continue
        if kind == "jar":
            subprocess.run(["curl", "-sSL", "--max-time", "180", "-o", target, ref], check=True)
        elif kind == "git":
            repo, branch = ref.split("#", 1)
            subprocess.run(["git", "clone", "-q", "--depth", "1", "--filter", "blob:none",
                            "--no-checkout", "--branch", branch, repo, target], check=True)
    return None


def digests(rows: list[dict], cache: str) -> dict[str, str]:
    import hashlib
    out: dict[str, str] = {}
    for row in rows:
        path = artifact_path(row, cache)
        if row["kind"] == "jar" and os.path.exists(path):
            out[row["source_id"]] = hashlib.sha256(open(path, "rb").read()).hexdigest()
        elif row["kind"] == "git" and os.path.exists(path):
            head = subprocess.run(["git", "-C", path, "rev-parse", "HEAD"],
                                  capture_output=True, text=True).stdout.strip()
            out[row["source_id"]] = head
    return out


# ---------------------------------------------------------------- 主流程

def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="加载器优先的上游 API 面覆盖判定")
    parser.add_argument("--manifest", required=True)
    parser.add_argument("--rules", required=True)
    parser.add_argument("--cache", required=True)
    parser.add_argument("--shims", required=True)
    parser.add_argument("--host", required=True)
    parser.add_argument("--gaps", default="")
    parser.add_argument("--weights", default="")
    parser.add_argument("--host-mc", default="1.20.1", help="宿主 jar 对应的 MC 版本；surface 版本不同则不判缺席")
    parser.add_argument("--out", required=True)
    parser.add_argument("--baseline", default="")
    parser.add_argument("--fetch", action="store_true")
    parser.add_argument("--only", default="", help="只跑某个 surface_id")
    parser.add_argument("--allow-absent", action="store_true")
    parser.add_argument("--write-baseline", default="", help="把本次结果写成基线（含上游哈希）")
    args = parser.parse_args(argv)

    rows = load_manifest(args.manifest)
    if args.only:
        rows = [r for r in rows if r["surface_id"] == args.only]
    if args.fetch:
        fetch(rows, args.cache)

    rules = load_rules(args.rules)
    gaps = load_gaps(args.gaps)
    weights = load_weights(args.weights)
    unsupported = load_unsupported_prefixes(args.shims)
    host = classes_from_jar(args.host)
    tree = javasource.scan(args.shims, packages=())
    provided = tree.internal_names()

    # 按 surface 归并：一个 surface 可以由多份来源拼成（例如 NeoForge = FML + 本体）
    surfaces: dict[str, dict] = collections.OrderedDict()
    for row in rows:
        sid = row["surface_id"]
        surf = surfaces.setdefault(sid, {
            "loader": row["loader"], "mc": row["mc"], "sources": [], "classes": {},
        })
        path = artifact_path(row, args.cache)
        if row["kind"] == "jar":
            got = classes_from_jar(path)
        else:
            got = classes_from_git(path, row.get("roots", ""))
        surf["sources"].append({"id": row["source_id"], "kind": row["kind"],
                                "ref": row["ref"], "classes": len(got)})
        for cls in got:
            # 同一个类若被多份来源提供，保留先出现的来源（manifest 顺序即优先级）
            surf["classes"].setdefault(cls, row["source_id"])

    os.makedirs(args.out, exist_ok=True)
    report = {"surfaces": {}, "inputs": {
        "manifest": os.path.basename(args.manifest),
        "rules": os.path.basename(args.rules),
        "host": os.path.basename(args.host),
        "digests": digests(rows, args.cache),
    }}
    total_absent_must = 0

    for sid, surf in surfaces.items():
        buckets: dict[str, list[dict]] = collections.defaultdict(list)
        rows_out: list[dict] = []
        same_version = surf["mc"] == args.host_mc
        for cls in sorted(surf["classes"]):
            duty = responsibility_of(cls, rules)
            if SYNTHETIC.search(cls) or cls.endswith("/package-info"):
                # 不是"缺"，是"不该出现在清单里"
                status, evidence = "SKIP_SYNTHETIC", "编译器生成/包声明，模组无法按名引用"
            elif cls in provided:
                status, evidence = "SHIM", "src/main/java 有该类的源码"
            elif cls in host:
                status, evidence = "HOST", "宿主 jar 自带"
            elif any(cls == p.rstrip("/") or cls.startswith(p) for p in unsupported):
                status, evidence = "INTENTIONAL", "HostClassLoader.UNSUPPORTED_SHIM_PREFIXES"
            elif cls in gaps:
                status, evidence = "DECLARED_GAP", "缺口表 disposition=" + gaps[cls]
            elif not same_version:
                # 宿主是 %s，拿它判 %s 的类不存在没有意义：先记"该版本未建档"
                status, evidence = "OTHER_VERSION", "该 surface 是 %s 线，宿主是 %s，不判" % (surf["mc"], args.host_mc)
            else:
                status, evidence = "ABSENT", "垫片树/宿主/缺口表都没有"
            row = {"class": cls, "duty": duty, "status": status,
                   "used_by": weights.get(cls, 0), "source": surf["classes"][cls],
                   "evidence": evidence}
            rows_out.append(row)
            buckets[status].append(row)

        must_absent = [r for r in buckets["ABSENT"] if r["duty"] in MUST_PROVIDE]
        total_absent_must += len(must_absent)
        summary = {
            "loader": surf["loader"], "mc": surf["mc"], "sources": surf["sources"],
            "total": len(rows_out),
            "status": {k: len(v) for k, v in sorted(buckets.items())},
            "duty": dict(collections.Counter(r["duty"] for r in rows_out)),
            "must_absent": len(must_absent),
            "same_version": same_version,
            "legacy_absent": len([r for r in buckets["ABSENT"] if r["duty"] == "legacy"]),
            "other_version": len(buckets["OTHER_VERSION"]),
            "synthetic_skipped": len(buckets["SKIP_SYNTHETIC"]),
            "top_absent": [{"class": r["class"], "duty": r["duty"], "used_by": r["used_by"]}
                           for r in sorted(must_absent, key=lambda r: (-r["used_by"], r["class"]))[:12]],
            "must_absent_by_duty": dict(collections.Counter(r["duty"] for r in must_absent)),
            "must_absent_classes": [r["class"] for r in must_absent],
        }
        report["surfaces"][sid] = summary

        with open(os.path.join(args.out, sid + ".tsv"), "w", encoding="utf-8") as handle:
            handle.write("class\tduty\tstatus\tused_by\tsource\tevidence\n")
            for row in rows_out:
                handle.write("\t".join(str(row[k]) for k in
                                       ("class", "duty", "status", "used_by", "source", "evidence")) + "\n")

    # 跨版本差异：同一 loader 的 1.21.1 面减去 1.20.1 面 = 升版本要新增的类
    by_loader: dict[str, list[str]] = collections.defaultdict(list)
    for sid, surf in surfaces.items():
        by_loader[surf["loader"]].append(sid)
    report["diffs"] = {}
    for loader, sids in by_loader.items():
        if len(sids) < 2:
            continue
        sids = sorted(sids, key=lambda x: surfaces[x]["mc"])
        old, new = sids[0], sids[-1]
        added = sorted(set(surfaces[new]["classes"]) - set(surfaces[old]["classes"]))
        rows_added = [{"class": c, "duty": responsibility_of(c, rules),
                       "shim": c in provided, "used_by": weights.get(c, 0)}
                      for c in added if not SYNTHETIC.search(c) and not c.endswith("/package-info")]
        must = [r for r in rows_added if r["duty"] in MUST_PROVIDE]
        report["diffs"][loader] = {
            "from": old, "to": new, "added": len(rows_added),
            "added_must": len(must),
            "added_by_duty": dict(collections.Counter(r["duty"] for r in rows_added)),
            "shimmed": len([r for r in rows_added if r["shim"]]),
            "sample": [r["class"] for r in must[:20]],
        }
        with open(os.path.join(args.out, "added-%s-%s.tsv" % (loader, surfaces[new]["mc"])),
                  "w", encoding="utf-8") as handle:
            handle.write("class\tduty\tshim\tused_by\n")
            for row in rows_added:
                handle.write("%s\t%s\t%s\t%d\n" % (row["class"], row["duty"],
                                                      "yes" if row["shim"] else "no", row["used_by"]))

    if args.write_baseline:
        json.dump(report, open(args.write_baseline, "w", encoding="utf-8"), ensure_ascii=False, indent=2)
        print("已写基线：" + args.write_baseline)

    # 基线棘轮：只拦"新增的缺席"，存量冻结
    if args.baseline and os.path.exists(args.baseline):
        base = json.load(open(args.baseline, encoding="utf-8"))
        if base.get("inputs", {}).get("digests") != report["inputs"]["digests"]:
            print("基线绑定的上游哈希与本次不一致：输入变了，不许拿旧基线判涨跌（退出码 3）",
                  file=sys.stderr)
            return 3
        grew = []
        for sid, surf in report["surfaces"].items():
            old = set(base["surfaces"].get(sid, {}).get("must_absent_classes", []))
            new = set(surf["must_absent_classes"]) - old
            if new:
                grew.append((sid, sorted(new)))
        if grew:
            print("出现基线里没有的缺席类：" + json.dumps(dict(grew), ensure_ascii=False), file=sys.stderr)
            total_absent_must += 1

    json.dump(report, open(os.path.join(args.out, "upstream-coverage.json"), "w", encoding="utf-8"),
              ensure_ascii=False, indent=2)
    open(os.path.join(args.out, "upstream-coverage.md"), "w", encoding="utf-8").write(render(report))

    print("surface".ljust(20), "total".rjust(6), "SHIM".rjust(6), "HOST".rjust(6),
          "GAP".rjust(5), "ABSENT".rjust(7), "必须提供却缺席".rjust(8))
    for sid, surf in report["surfaces"].items():
        st = surf["status"]
        print(sid.ljust(20), str(surf["total"]).rjust(6), str(st.get("SHIM", 0)).rjust(6),
              str(st.get("HOST", 0)).rjust(6), str(st.get("DECLARED_GAP", 0)).rjust(5),
              str(st.get("ABSENT", 0)).rjust(7), str(surf["must_absent"]).rjust(8))

    if args.allow_absent:
        return 0
    return 2 if total_absent_must else 0


def render(report: dict) -> str:
    lines = ["# 加载器优先的上游 API 面覆盖", "",
             "上游是全集，制品只是权重。判红的三类责任：`api` / `spi` / `mc-extension`。", ""]
    lines.append("| surface | 加载器 | MC | 上游类 | 垫片有 | 宿主有 | 缺口表记过 | 必须提供却缺席 |")
    lines.append("| --- | --- | --- | ---: | ---: | ---: | ---: | ---: |")
    for sid, surf in report["surfaces"].items():
        st = surf["status"]
        lines.append("| `{}` | {} | {} | {} | {} | {} | {} | **{}** |".format(
            sid, surf["loader"], surf["mc"], surf["total"], st.get("SHIM", 0), st.get("HOST", 0),
            st.get("DECLARED_GAP", 0), surf["must_absent"]))
    lines.append("")
    lines.append("## 每个 surface 的缺席责任分布")
    lines.append("")
    for sid, surf in report["surfaces"].items():
        if not surf["must_absent_by_duty"]:
            continue
        parts = "、".join(f"{k} {v}" for k, v in sorted(surf["must_absent_by_duty"].items(),
                                                        key=lambda x: -x[1]))
        lines.append(f"- `{sid}`：{parts}")
    lines.append("")
    lines.append("## 跨版本（升版本要补哪些类）")
    lines.append("")
    for loader, diff in report.get("diffs", {}).items():
        parts = "、".join(f"{k} {v}" for k, v in sorted(diff["added_by_duty"].items(), key=lambda x: -x[1]))
        lines.append(f"- `{loader}`：{diff['from']} → {diff['to']} 新增 {diff['added']} 类"
                     f"（必须提供 {diff['added_must']}，其中已有垫片 {diff['shimmed']}）；分布：{parts}")
    lines.append("")
    lines.append("## 上游来源（可复算）")
    lines.append("")
    lines.append("| source | 类型 | 类数 | 引用 |")
    lines.append("| --- | --- | ---: | --- |")
    for sid, surf in report["surfaces"].items():
        for src in surf["sources"]:
            lines.append("| `{}` | {} | {} | `{}` |".format(src["id"], src["kind"], src["classes"], src["ref"]))
    return "\n".join(lines) + "\n"


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
