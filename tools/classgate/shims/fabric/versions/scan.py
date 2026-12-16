#!/usr/bin/env python3
"""按「上游工件版本」扫 fabric 版垫片面的上游事实（纯标准库，无第三方依赖）。

## 为什么轴是「工件版本」而不是「MC 版本」

第一版按 MC 版本线扫，暴露了一个事实：**fabric-loader 的类面与 MC 版本无关**。同一只
`fabric-loader-0.20.1.jar` 被 meta 报为 1.14.4 ~ 1.21.5 全部可用的最新 loader，所以按 MC 线取
「meta 第一条」会把 11 条线取成同一只 jar（`sha256=d0c5a082…`、770 个类）——那种表看起来有 14 行，
其实只有一个面。**把同一份数据摆成 14 份，是最贵的假证据。**

真正按 MC 线变的是两件事，本脚本把两件都记下来：
1. **该 MC 线支持多少只 loader、最新兼容的是哪只**（`mc-lines.tsv`）；
2. **类面随工件版本怎么变**（`coverage/<工件>-<版本>.tsv` 与 `cross-loader-version.tsv`）。

「period-correct」的 loader（某条 MC 线当年配套的那一版）需要发布日期，`meta` 不给，
所以我们**不猜**：只把两条身份线钉死（1.20.1→0.15.11 = `contracts/version-identity.json`；
1.21.1→0.16.14 = `tools/classgate/upstream/manifest.tsv`），其余线只报「最新兼容」。

**Fabric API 是另一只工件**：`net/fabricmc/fabric/**` 在 `net.fabricmc:fabric-api` 里，
不在 fabric-loader 里。把两者混成一张面会把 83 个 fabric-api 类误判成「我们编的类」
（第一版 `check-tree.py` 就这么误报了一次，见 `README.md` 里的记录）。

判据来源（每一格可复算）：
* loader 工件：`https://maven.fabricmc.net/net/fabricmc/fabric-loader/<ver>/fabric-loader-<ver>.jar`；
* Fabric API 工件：`https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/<ver>/fabric-api-<ver>.jar`；
* 每条 MC 线的可用版本：`https://meta.fabricmc.net/v2/versions/loader/<mc>`；
* 类与成员：`tools/classgate/classfile.py`（本仓库自己的读取器，只读 import）。

用法：
    python tools/classgate/shims/fabric/versions/scan.py
    python tools/classgate/shims/fabric/versions/scan.py --only-loader 0.15.11,0.16.14
    python tools/classgate/shims/fabric/versions/scan.py --jar 0.15.11=/path/to/fabric-loader-0.15.11.jar
    python tools/classgate/shims/fabric/versions/scan.py --fabric-api 0.92.2+1.20.1
"""

from __future__ import annotations

import argparse
import hashlib
import io
import json
import os
import sys
import urllib.error
import urllib.request
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
CLASSGATE = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
sys.path.insert(0, CLASSGATE)

import classfile  # noqa: E402  (路径要先进 sys.path)

MAVEN = "https://maven.fabricmc.net/net/fabricmc/fabric-loader"
FAPI = "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api"
META = "https://meta.fabricmc.net/v2/versions/loader"
PREFIX = "net/fabricmc/"
VISIBILITY = 0x0001 | 0x0004  # ACC_PUBLIC | ACC_PROTECTED

# 身份线：MC 版本 → (钉住的 loader 版本, 依据)
PINNED = {
    "1.20.1": ("0.15.11", "contracts/version-identity.json 的 fabricloader 身份"),
    "1.21.1": ("0.16.14", "tools/classgate/upstream/manifest.tsv 的 fabric-loader-0.16.14 行"),
}

DEFAULT_LOADERS = ["0.15.11", "0.16.14", "0.20.1"]

# 我们的身份表说 Fabric API 在 1.20.1 上是 0.92.2+1.20.1（contracts/version-identity.json）。
DEFAULT_FABRIC_API = "0.92.2+1.20.1"

MC_LINES = [
    "1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2",
    "1.19.4", "1.20.1", "1.20.4", "1.20.6", "1.21.1", "1.21.4", "1.21.5",
]


def fetch(url: str, timeout: int = 120) -> bytes:
    request = urllib.request.Request(url, headers={"User-Agent": "unimute-classgate-scanner"})
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return response.read()


def _cached(url: str, path: str) -> str:
    if os.path.exists(path) and os.path.getsize(path) > 0:
        return path
    os.makedirs(os.path.dirname(path), exist_ok=True)
    data = fetch(url)
    with open(path, "wb") as handle:
        handle.write(data)
    return path


def loader_jar(loader_version: str, cache: str) -> str:
    return _cached("%s/%s/fabric-loader-%s.jar" % (MAVEN, loader_version, loader_version),
                   os.path.join(cache, "fabric-loader-%s.jar" % loader_version))


def fabric_api_jar(api_version: str, cache: str) -> str:
    return _cached("%s/%s/fabric-api-%s.jar" % (FAPI, api_version, api_version),
                   os.path.join(cache, "fabric-api-%s.jar" % api_version.replace("+", "_")))


def surface(jar_path: str) -> tuple[list[str], dict[str, list[tuple[str, str, str, int]]], str, int, int]:
    """读一只 jar，返回 (类名升序表, 每类的成员行, sha256, 成员行总数, 下潜的嵌套 jar 数)。

    Fabric API 是**打包了嵌套 jar 的容器**（`META-INF/jars/*.jar`），顶层一个类都没有；只读顶层会把
    「1293 个类」读成「0 个」——那是最容易骗过自己的那种空结果。所以顶层为空时下潜一层嵌套 jar
    （JiJ 在 Fabric 生态合法且常见），并把「下潜了几只」一起返回，让读者看得见这份面从哪儿来。
    """
    with open(jar_path, "rb") as handle:
        digest = hashlib.sha256(handle.read()).hexdigest()

    classes: list[str] = []
    members: dict[str, list[tuple[str, str, str, int]]] = {}
    total_members = 0
    nested_scanned = 0

    def read_from(archive: zipfile.ZipFile) -> int:
        nonlocal total_members
        added = 0
        for entry in sorted(archive.namelist()):
            if not entry.endswith(".class") or not entry.startswith(PREFIX):
                continue
            info = classfile.parse(archive.read(entry))
            if not info.name.startswith(PREFIX):
                continue
            classes.append(info.name)
            rows: list[tuple[str, str, str, int]] = []
            for field in info.fields:
                if field.access & VISIBILITY:
                    rows.append(("F", field.name, field.descriptor, field.access))
            for method in info.methods:
                if method.access & VISIBILITY:
                    rows.append(("M", method.name, method.descriptor, method.access))
            rows.sort(key=lambda row: (row[0], row[1], row[2]))
            members[info.name] = rows
            total_members += len(rows)
            added += 1
        return added

    with zipfile.ZipFile(jar_path) as archive:
        read_from(archive)
        if not classes:
            for name in archive.namelist():
                if not (name.startswith("META-INF/jars/") and name.endswith(".jar")):
                    continue
                with zipfile.ZipFile(io.BytesIO(archive.read(name))) as inner:
                    read_from(inner)
                nested_scanned += 1

    classes.sort()
    return classes, members, digest, total_members, nested_scanned


def write_coverage(artifact: str, artifact_version: str, classes: list[str],
                   members: dict[str, list[tuple[str, str, str, int]]]) -> str:
    directory = os.path.join(HERE, "coverage")
    os.makedirs(directory, exist_ok=True)
    path = os.path.join(directory, "%s-%s.tsv" % (artifact, artifact_version.replace("+", "_")))
    with open(path, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("# %s %s 的上游面，生成方 tools/classgate/shims/fabric/versions/scan.py\n"
                     % (artifact, artifact_version))
        handle.write("# columns: kind\tclass\tmember.kind\tmember\tdescriptor\taccess\n")
        for name in classes:
            handle.write("CLASS\t%s\t\t\t\t0\n" % name)
            for kind, member, descriptor, access in members[name]:
                handle.write("MEMBER\t%s\t%s\t%s\t%s\t%d\n" % (name, kind, member, descriptor, access))
    return path


def mc_line(mc: str) -> dict:
    """一条 MC 线的可用 loader 版本（meta 原文），取不到就把原因写清楚。"""
    try:
        rows = json.loads(fetch("%s/%s" % (META, mc)).decode("utf-8"))
    except urllib.error.HTTPError as error:
        return {"mc": mc, "supported": "NO", "count": "0", "newest": "",
                "note": "meta 返回 HTTP %d：该 MC 版本没有 fabric-loader 支持（fabric-loader 从 1.14 起才有）"
                        % error.code}
    except urllib.error.URLError as error:
        return {"mc": mc, "supported": "UNFETCHED", "count": "", "newest": "",
                "note": "meta 取不到：%s" % error}
    versions = []
    for row in rows:
        version = (row.get("loader") or {}).get("version")
        if version:
            versions.append(version)
    if not versions:
        return {"mc": mc, "supported": "UNKNOWN", "count": "", "newest": "",
                "note": "meta 响应里没有 loader.version 字段（%d 行）" % len(rows)}
    pinned = PINNED.get(mc)
    if pinned:
        note = "钉住 %s（依据：%s），meta 最新可用 %s" % (pinned[0], pinned[1], versions[0])
    else:
        note = ("meta 最新可用 %s；period-correct 版本需要发布日期，meta 不给，未取" % versions[0])
    return {"mc": mc, "supported": "YES", "count": str(len(versions)), "newest": versions[0],
            "note": note}


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="扫 fabric 垫片面的上游事实（按工件版本）")
    parser.add_argument("--only-loader", default="", help="只扫这些 loader 版本（逗号分隔）")
    parser.add_argument("--cache", default=os.path.join(os.path.expanduser("~"), ".capy", "work",
                                                        "fabric-version-scan", "cache"),
                        help="jar 缓存目录（不写进仓库）")
    parser.add_argument("--jar", default=[], action="append",
                        help="直接指定 <loader 版本>=<jar 路径>，跳过下载（可重复）")
    parser.add_argument("--only-mc", default="", help="只查这些 MC 线（逗号分隔）")
    parser.add_argument("--fabric-api", default=[], action="append",
                        help="顺带扫 Fabric API 工件（net/fabricmc/fabric/** 在它里面），形如 <版本> 或 <版本>=<jar>")
    args = parser.parse_args(argv)

    loaders = [item.strip() for item in args.only_loader.split(",") if item.strip()] or DEFAULT_LOADERS
    local: dict[str, str] = {}
    for item in args.jar:
        version, _, path = item.partition("=")
        if not version or not path:
            print("--jar 需要 <loader 版本>=<路径>（收到 %r）" % item, file=sys.stderr)
            return 2
        local[version.strip()] = path

    surfaces: dict[str, dict[str, list[tuple[str, str, str, int]]]] = {}
    loader_rows: list[dict] = []

    for version in loaders:
        try:
            jar_path = local.get(version) or loader_jar(version, args.cache)
            classes, members, digest, total_members, _nested = surface(jar_path)
        except (urllib.error.URLError, zipfile.BadZipFile, OSError) as error:
            print("LOADER_SURFACE_FAILED loader=%s reason=%s" % (version, error), file=sys.stderr)
            loader_rows.append({"loader": version, "sha256": "", "classes": "", "members": "",
                                "source": "failed"})
            continue
        write_coverage("fabric-loader", version, classes, members)
        surfaces[version] = members
        loader_rows.append({"loader": version, "sha256": digest, "classes": str(len(classes)),
                            "members": str(total_members),
                            "source": "local-jar" if version in local else "maven"})
        print("LOADER_SURFACE ok loader=%s classes=%d members=%d sha256=%s"
              % (version, len(classes), total_members, digest))

    with open(os.path.join(HERE, "loader-surfaces.tsv"), "w", encoding="utf-8", newline="\n") as handle:
        handle.write("# fabric-loader 工件面（类面与 MC 版本无关：同一只 jar 被多条 MC 线共用）\n")
        handle.write("# 生成方：tools/classgate/shims/fabric/versions/scan.py\n")
        handle.write("loader_version\tjar_url\tsha256\tclasses\tpublic_members\tsource\n")
        for row in loader_rows:
            url = "" if row["source"] == "local-jar" else "%s/%s/fabric-loader-%s.jar" % (
                MAVEN, row["loader"], row["loader"])
            handle.write("%s\t%s\t%s\t%s\t%s\t%s\n" % (
                row["loader"], url, row["sha256"], row["classes"], row["members"], row["source"]))

    api_rows: list[dict] = []
    for item in args.fabric_api:
        api_version, _, path = item.partition("=")
        api_version = api_version.strip() or DEFAULT_FABRIC_API
        try:
            jar_path = path.strip() or fabric_api_jar(api_version, args.cache)
            classes, members, digest, total_members, nested = surface(jar_path)
        except (urllib.error.URLError, zipfile.BadZipFile, OSError) as error:
            print("FABRIC_API_FAILED version=%s reason=%s" % (api_version, error), file=sys.stderr)
            api_rows.append({"version": api_version, "sha256": "", "classes": "", "members": "",
                             "nested": ""})
            continue
        write_coverage("fabric-api", api_version, classes, members)
        api_rows.append({"version": api_version, "sha256": digest, "classes": str(len(classes)),
                         "members": str(total_members), "nested": str(nested)})
        print("FABRIC_API_SURFACE ok version=%s classes=%d members=%d nested_jars=%d sha256=%s"
              % (api_version, len(classes), total_members, nested, digest))

    with open(os.path.join(HERE, "fabric-api-surfaces.tsv"), "w", encoding="utf-8", newline="\n") as handle:
        handle.write("# Fabric API 工件面（net/fabricmc/fabric/** 在这里，不在 fabric-loader 里）\n")
        handle.write("api_version\tjar_url\tsha256\tclasses\tpublic_members\tnested_jars\n")
        for row in api_rows:
            handle.write("%s\t%s\t%s\t%s\t%s\t%s\n" % (
                row["version"], "%s/%s/fabric-api-%s.jar" % (FAPI, row["version"], row["version"]),
                row["sha256"], row["classes"], row["members"], row["nested"]))

    mc_lines = [item.strip() for item in args.only_mc.split(",") if item.strip()] or MC_LINES
    line_rows = [mc_line(mc) for mc in mc_lines]
    with open(os.path.join(HERE, "mc-lines.tsv"), "w", encoding="utf-8", newline="\n") as handle:
        handle.write("# MC 版本线 → 该线可用的 fabric-loader 数量与最新兼容版本；period-correct 未取（无发布日期）\n")
        handle.write("mc_version\tfabric_loader_supported\tavailable_versions\tnewest_compatible\tnote\n")
        for row in line_rows:
            handle.write("%s\t%s\t%s\t%s\t%s\n" % (
                row["mc"], row["supported"], row["count"], row["newest"], row["note"]))
            print("MC_LINE mc=%s supported=%s available=%s newest=%s"
                  % (row["mc"], row["supported"], row["count"] or "-", row["newest"] or "-"))

    ok = [row["loader"] for row in loader_rows if row["classes"]]
    union: dict[str, set[str]] = {}
    for version in ok:
        for name in surfaces[version]:
            union.setdefault(name, set()).add(version)

    baseline_key = "0.15.11" if "0.15.11" in ok else (ok[0] if ok else "")
    baseline = surfaces.get(baseline_key, {})
    changed = 0
    with open(os.path.join(HERE, "cross-loader-version.tsv"), "w", encoding="utf-8", newline="\n") as handle:
        handle.write("# 跨 loader 工件差异；成员面 = 该工件 coverage 里该类的 MEMBER 行集合\n")
        handle.write("# member_diff_in = 成员面与基准工件不同的工件版本（基准不在该列里）\n")
        handle.write("class\tpresent_in\tabsent_in\tmember_diff_in\n")
        for name in sorted(union):
            present = [version for version in ok if name in surfaces[version]]
            absent = [version for version in ok if name not in surfaces[version]]
            differing = [version for version in present
                         if version != baseline_key and name in baseline
                         and sorted(surfaces[version][name]) != sorted(baseline[name])]
            if differing:
                changed += 1
            handle.write("%s\t%s\t%s\t%s\n" % (
                name, ",".join(present), ",".join(absent), ",".join(differing)))

    partial = [name for name in union if len(union[name]) != len(ok)]
    print("CROSS_LOADER baseline=%s classes=%d not_in_every_loader=%d member_surface_differs=%d"
          % (baseline_key, len(union), len(partial), changed))
    return 0 if len(ok) == len(loaders) else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
