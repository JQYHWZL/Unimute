#!/usr/bin/env python3
"""「按用途查名字」小库的生成器：`libs/name-purpose/**` + `docs/name-purpose-crosswalk.md`。

输入都是仓里已有的派生数据（**不读、不写 Mojang 原始映射表**）：

- `libs/maps/official-mojmap-intermediary-*.tiny`（1.20.1）
- `libs/version-tables/1.21.1/maps/official-mojmap-intermediary-*.tiny`（1.21.1）
- `src/main/resources/symtab/*.symtab.gz` 与 `libs/minecraft-1.20.1-intermediary.jar`（存在性）
- `libs/name-purpose/taxonomy.json`（用途分类表，手写）

产出（全部按未压缩内容的 sha256 前 12 位命名）：

- `<version>-purpose-<sha12>.tsv.gz`：键 `(version, purpose, canonical)` 的对照行
- `<version>-index-<sha12>.tsv.gz`：该版本全部类的 canonical → 三种命名层（给校验器提建议用）
- `manifest.json`：文件清单、sha256、存在性来源
- `docs/name-purpose-crosswalk.md`：可读对照表（生成物，别手改）

存在性口径（默认固定，不随本地未入库构建产物漂移）：未显式传 `--view-jar` 时，若默认 `viewJar` 是仓库内固定
入库文件（如 `libs/minecraft-1.20.1-intermediary.jar`）则用该 jar 条目；若默认 `viewJar` 位于未入库的 `build/`
构建产物目录（如 1.21.1）则固定回退到已入库的 symtab（`C` 行），不因本机是否跑过 `build1211View` 而切换口径。
只有显式传 `--view-jar <版本>=<jar路径>` 才覆盖默认来源，并在 manifest 里写清来源。
（修复前 `default_jar.is_file()` 会探测未入库的 `build/mc-views/minecraft-1.21.1-intermediary.jar`：干净 CI 无此文件
走 symtab 能过 `--check`，本机跑过 `build1211View` 后存在该文件就切 view-jar，`--check` 必报缺文件/多余文件。）

退出码：0 = 已写出（或 `--check` 一致）；1 = `--check` 发现不符；2 = 输入坏了。
"""

from __future__ import annotations

import argparse
import gzip
import hashlib
import json
import re
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT_DIR = ROOT / "libs" / "name-purpose"
TAXONOMY = OUT_DIR / "taxonomy.json"
MANIFEST = OUT_DIR / "manifest.json"
DOCS = ROOT / "docs" / "name-purpose-crosswalk.md"
LINEAGE = ROOT / "src" / "main" / "resources" / "symtab" / "lineage.json"

VERSIONS = {
    "1.20.1": {
        "tiny": "libs/maps/official-mojmap-intermediary-d725f882.tiny",
        "viewJar": "libs/minecraft-1.20.1-intermediary.jar",
    },
    "1.21.1": {
        "tiny": "libs/version-tables/1.21.1/maps/official-mojmap-intermediary-33d365d0.tiny",
        "viewJar": "build/mc-views/minecraft-1.21.1-intermediary.jar",
    },
}

PURPOSE_HEADER = (
    "# name-purpose v1\n"
    "# columns: version\tpurpose\tcanonical\tmojmap\tintermediary\tofficial\touterChain\tshimPrefixes\texistsInViewJar\tmapped\n"
    "# canonical 是 mod/上游写法里的简单名（嵌套类用 `.`）；mojmap/intermediary/official 是斜杠全名；`-` 表示该版本无此映射。\n"
    "# existsInViewJar 为对应版本视图 jar（或由同一 jar 生成的 symtab）里是否存在该 intermediary 条目；来源见 manifest.json。\n"
)
INDEX_HEADER = (
    "# name-index v1\n"
    "# columns: canonical\tmojmap\tintermediary\tofficial\touterChain\texistsInViewJar\n"
)


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: Path) -> str:
    return sha256_bytes(path.read_bytes())


def rel(path: Path) -> str:
    p = path.resolve()
    try:
        return str(p.relative_to(ROOT)).replace("\\", "/")
    except ValueError:
        # --out 指向仓库外目录时，给绝对路径而不是让 relative_to 抛 ValueError
        return p.as_posix()


def load_taxonomy() -> list[dict]:
    if not TAXONOMY.is_file():
        raise SystemExit(f"NAME_PURPOSE_FAILED kind=no-taxonomy path={TAXONOMY}")
    data = json.loads(TAXONOMY.read_text(encoding="utf-8"))
    if data.get("formatVersion") != 1:
        raise SystemExit(f"NAME_PURPOSE_FAILED kind=bad-taxonomy-version value={data.get('formatVersion')!r}")
    purposes = data.get("purposes")
    if not isinstance(purposes, list) or not purposes:
        raise SystemExit("NAME_PURPOSE_FAILED kind=empty-taxonomy")
    seen = set()
    for entry in purposes:
        pid = entry.get("id")
        if not pid or pid in seen:
            raise SystemExit(f"NAME_PURPOSE_FAILED kind=bad-purpose-id value={pid!r}")
        seen.add(pid)
        if not entry.get("shimPrefixes"):
            raise SystemExit(f"NAME_PURPOSE_FAILED kind=no-shim-prefix purpose={pid}")
        signals = entry.get("signals")
        if not isinstance(signals, list) or not signals:
            raise SystemExit(f"NAME_PURPOSE_FAILED kind=no-signals purpose={pid}")
        for signal in signals:
            if signal.get("kind") != "mojmap-regex":
                raise SystemExit(
                    f"NAME_PURPOSE_FAILED kind=unknown-signal purpose={pid} signal={signal!r}")
            try:
                re.compile(signal["value"])
            except re.error as exc:
                raise SystemExit(
                    f"NAME_PURPOSE_FAILED kind=bad-regex purpose={pid} value={signal['value']!r} err={exc}")
    return purposes


def read_tiny(path: Path) -> list[dict]:
    """读三列 tiny v2 的类行；命名空间按表头认，不按位置猜。"""
    if not path.is_file():
        raise SystemExit(f"NAME_PURPOSE_FAILED kind=no-tiny path={path}")
    lines = path.read_text(encoding="utf-8").splitlines()
    if not lines or not lines[0].startswith("tiny\t2"):
        raise SystemExit(f"NAME_PURPOSE_FAILED kind=not-tiny-v2 path={path} head={lines[:1]!r}")
    header = lines[0].split("\t")
    namespaces = header[3:]
    for needed in ("mojmap", "intermediary"):
        if needed not in namespaces:
            raise SystemExit(f"NAME_PURPOSE_FAILED kind=missing-namespace ns={needed} have={namespaces}")
    rows = []
    for line in lines[1:]:
        if not line.startswith("c\t"):
            continue
        cols = line.split("\t")[1:]
        if len(cols) < len(namespaces):
            raise SystemExit(f"NAME_PURPOSE_FAILED kind=short-class-row line={line!r}")
        mapping = {ns: cols[i] for i, ns in enumerate(namespaces)}
        if mapping["mojmap"].endswith("/package-info"):
            continue
        rows.append({
            "mojmap": mapping["mojmap"],
            "intermediary": mapping["intermediary"],
            "official": mapping.get("official", "-"),
        })
    if not rows:
        raise SystemExit(f"NAME_PURPOSE_FAILED kind=empty-tiny path={path}")
    return rows


class Existence:
    """存在性来源：视图 jar（条目）或 symtab（由同一 jar 生成）。"""

    def __init__(self, path: Path, kind: str):
        self.path = path
        self.kind = kind
        if kind == "view-jar":
            with zipfile.ZipFile(path) as archive:
                self.entries = set(archive.namelist())
        elif kind == "symtab":
            with gzip.open(path, "rt", encoding="utf-8") as handle:
                self.entries = {
                    line.rstrip("\n").split("\t")[1]
                    for line in handle
                    if line.startswith("C\t")
                }
        else:
            raise SystemExit(f"NAME_PURPOSE_FAILED kind=unknown-existence kind={kind}")

    def has(self, intermediary: str) -> bool:
        if self.kind == "view-jar":
            return intermediary + ".class" in self.entries
        return intermediary in self.entries


def symtab_for(version: str) -> Path:
    lineage = json.loads(LINEAGE.read_text(encoding="utf-8"))
    table = lineage["tables"][version]
    return ROOT / "src" / "main" / "resources" / "symtab" / table


def existence_for(version: str, view_jars: dict[str, Path]) -> Existence:
    spec = VERSIONS[version]
    jar = view_jars.get(version)
    if jar is None:
        # 只把「仓库内固定入库的 jar」当默认来源；build/ 下未入库产物绝不因本地存在与否切换口径
        default_jar = ROOT / spec["viewJar"]
        tracked_in_libs = not spec["viewJar"].replace("\\", "/").startswith("build/")
        jar = default_jar if (tracked_in_libs and default_jar.is_file()) else None
    if jar is not None:
        if not jar.is_file():
            raise SystemExit(f"NAME_PURPOSE_FAILED kind=no-view-jar version={version} path={jar}")
        return Existence(jar, "view-jar")
    symtab = symtab_for(version)
    if not symtab.is_file():
        raise SystemExit(f"NAME_PURPOSE_FAILED kind=no-existence-source version={version}")
    return Existence(symtab, "symtab")


def canonical_of(mojmap: str) -> str:
    return mojmap.rsplit("/", 1)[-1].replace("$", ".")


def outer_chain_of(mojmap: str, by_mojmap: dict[str, dict]) -> str:
    if "$" not in mojmap:
        return "-"
    outer_mojmap = mojmap.rsplit("$", 1)[0]
    record = by_mojmap.get(outer_mojmap)
    if record is None:
        return "-"
    return record["intermediary"]


def build_version(version: str, taxonomy: list[dict], existence: Existence, view_jars: dict[str, Path]) -> dict:
    spec = VERSIONS[version]
    tiny_path = ROOT / spec["tiny"]
    raw = read_tiny(tiny_path)
    by_mojmap = {row["mojmap"]: row for row in raw}
    compiled = []
    for purpose in taxonomy:
        patterns = [re.compile(sig["value"]) for sig in purpose["signals"]]
        for row in raw:
            if any(pattern.search(row["mojmap"]) for pattern in patterns):
                compiled.append((purpose, row))
    records = []
    for row in raw:
        canonical = canonical_of(row["mojmap"])
        purposes = sorted({
            purpose["id"]
            for purpose, matched in compiled
            if matched is row
        })
        records.append({
            "canonical": canonical,
            "mojmap": row["mojmap"],
            "intermediary": row["intermediary"],
            "official": row["official"],
            "outerChain": outer_chain_of(row["mojmap"], by_mojmap),
            "purposes": purposes,
            "exists": existence.has(row["intermediary"]),
        })
    # 冲突检测：同一 (purpose, canonical) 落到两个不同类上，键就不是唯一的——不能悄悄留下。
    seen: dict[tuple[str, str], str] = {}
    for rec in records:
        for pid in rec["purposes"]:
            key = (pid, rec["canonical"])
            if key in seen and seen[key] != rec["mojmap"]:
                raise SystemExit(
                    "NAME_PURPOSE_FAILED kind=canonical-collision "
                    f"version={version} purpose={pid} canonical={rec['canonical']} "
                    f"a={seen[key]} b={rec['mojmap']}")
            seen[key] = rec["mojmap"]
    return {
        "version": version,
        "tinyPath": tiny_path,
        "records": records,
    }


def write_tsv(rows: list[list[str]], header: str) -> tuple[str, bytes]:
    body = "\n".join("\t".join(row) for row in rows) + "\n"
    text = header + body
    raw = text.encode("utf-8")
    sha12 = sha256_bytes(raw)[:12]
    return sha12, raw


def gz(raw: bytes) -> bytes:
    return gzip.compress(raw, mtime=0)


def render_purpose_rows(version: str, versions: dict[str, dict], taxonomy: list[dict]) -> list[list[str]]:
    purpose_prefix = {p["id"]: ",".join(p["shimPrefixes"]) for p in taxonomy}
    # 跨版本 canonical 并集：某版本没有这个类时也落一行（mapped=no、existsInViewJar=false），
    # 这样「这个类在这个版本里根本不存在」与「名字写错了」能分开查。
    union: set[tuple[str, str]] = set()
    for data in versions.values():
        for rec in data["records"]:
            for pid in rec["purposes"]:
                union.add((pid, rec["canonical"]))
    records = versions[version]["records"]
    lookup = {(pid, rec["canonical"]): rec for rec in records for pid in rec["purposes"]}
    out = []
    for pid, canonical in sorted(union):
        rec = lookup.get((pid, canonical))
        if rec is None:
            out.append([version, pid, canonical, "-", "-", "-", "-", purpose_prefix[pid], "false", "no"])
        else:
            out.append([
                version, pid, canonical, rec["mojmap"], rec["intermediary"], rec["official"],
                rec["outerChain"], purpose_prefix[pid], "true" if rec["exists"] else "false", "yes",
            ])
    return out


def render_index_rows(version: str, versions: dict[str, dict]) -> list[list[str]]:
    out = []
    for rec in sorted(versions[version]["records"], key=lambda r: (r["canonical"], r["mojmap"])):
        out.append([
            rec["canonical"], rec["mojmap"], rec["intermediary"], rec["official"],
            rec["outerChain"], "true" if rec["exists"] else "false",
        ])
    return out


def build_artifacts(taxonomy: list[dict], view_jars: dict[str, Path]) -> dict:
    versions = {}
    existence_meta = {}
    for version in VERSIONS:
        existence = existence_for(version, view_jars)
        versions[version] = build_version(version, taxonomy, existence, view_jars)
        versions[version]["existence"] = existence
        info = {
            "kind": existence.kind,
            "path": rel(existence.path),
            "sha256": sha256_file(existence.path),
        }
        if existence.kind == "view-jar":
            info["source"] = "视图 jar 的 zip 条目（<intermediary>.class）"
        else:
            info["source"] = "仓里由同一视图 jar 生成的 symtab（C 行）"
        existence_meta[version] = info

    files: dict[str, bytes] = {}
    manifest_versions = {}
    for version, data in versions.items():
        purpose_rows = render_purpose_rows(version, versions, taxonomy)
        sha12, raw = write_tsv(purpose_rows, PURPOSE_HEADER)
        purpose_name = f"{version}-purpose-{sha12}.tsv.gz"
        files[purpose_name] = gz(raw)

        index_rows = render_index_rows(version, versions)
        isha12, iraw = write_tsv(index_rows, INDEX_HEADER)
        index_name = f"{version}-index-{isha12}.tsv.gz"
        files[index_name] = gz(iraw)

        manifest_versions[version] = {
            "tiny": {"path": rel(data["tinyPath"]), "sha256": sha256_file(data["tinyPath"])},
            "existence": existence_meta[version],
            "purposeTable": {
                "file": purpose_name,
                "sha256": sha256_bytes(raw),
                "rows": len(purpose_rows),
            },
            "indexTable": {
                "file": index_name,
                "sha256": sha256_bytes(iraw),
                "rows": len(index_rows),
            },
        }

    docs_text = render_docs(taxonomy, versions, manifest_versions, existence_meta)

    manifest = {
        "format": "name-purpose/1",
        "note": "「按用途查名字」小库的总清单。行文件按**未压缩内容**的 sha256 前 12 位命名，读前核对；"
                "存在性来源逐版本写在这里（视图 jar 条目 / symtab），两者不是一回事。"
                "这是按用途筛过的派生元数据，不是 Mojang 原始映射表。",
        "generator": "tools/name-purpose/gen_name_purpose.py",
        "taxonomy": {"file": "taxonomy.json", "sha256": sha256_file(TAXONOMY)},
        "versions": manifest_versions,
    }
    manifest_bytes = (json.dumps(manifest, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    files["manifest.json"] = manifest_bytes
    return {
        "files": files,
        "docs": docs_text.encode("utf-8"),
        "manifest": manifest,
    }


def render_docs(taxonomy: list[dict], versions: dict[str, dict], manifest_versions: dict,
                existence_meta: dict) -> str:
    lines = [
        "# 按用途查名字对照表（name-purpose）",
        "",
        "> 生成物：`python tools/name-purpose/gen_name_purpose.py`。别手改本文件；改 `libs/name-purpose/taxonomy.json` 后重跑。",
        "",
        "键是 `(mc 版本, 用途类别, 规范名)`，值是 `{mojmap 名, intermediary 名, 内部名（official）, 内嵌类外层链, 适用垫片前缀, 视图存在性}`。",
        "`—` 表示该版本没有这个类的映射（不是名字写错）；`视图存在` 是「对应版本视图 jar 里有没有这个条目」的答案。",
        "",
        "## 怎么查",
        "",
        "```bash",
        "python tools/name-purpose/name_lookup.py --version 1.21.1 --purpose gui-layer --canonical LayeredDraw.Layer",
        "python tools/name-purpose/name_lookup.py --version 1.20.1 --purpose gui-layer --canonical LayeredDraw.Layer --json",
        "```",
        "",
        "## 存在性来源（逐版本，不能混）",
        "",
        "| 版本 | 来源类型 | 文件 |",
        "| --- | --- | --- |",
    ]
    for version in VERSIONS:
        info = existence_meta[version]
        lines.append(f"| {version} | `{info['kind']}` | `{info['path']}` |")
    lines.append("")

    canonical_order = []
    for purpose in taxonomy:
        lines.append(f"## {purpose['id']}（{purpose['zh']}）")
        lines.append("")
        lines.append(purpose["definition"])
        lines.append("")
        lines.append("适用垫片前缀：" + "、".join(f"`{p}`" for p in purpose["shimPrefixes"]))
        lines.append("")
        lines.append("| 规范名 | MC 版本 | mojmap | intermediary | 内部名 | 外层链 | 视图存在 |")
        lines.append("| --- | --- | --- | --- | --- | --- | --- |")
        rows = []
        for version, data in versions.items():
            for rec in data["records"]:
                if purpose["id"] in rec["purposes"]:
                    rows.append((rec["canonical"], version, rec))
        # 缺映射的规范名（另一版本有）
        present = {(r[0], r[1]) for r in rows}
        for canonical in sorted({canonical for canonical, _, _ in rows}):
            for version in VERSIONS:
                if (canonical, version) not in present:
                    rows.append((canonical, version, None))
        rows.sort(key=lambda item: (item[0], item[1]))
        for canonical, version, rec in rows:
            if rec is None:
                lines.append(
                    f"| `{canonical}` | {version} | — | — | — | — | 否 |")
            else:
                exists = "是" if rec["exists"] else "否"
                lines.append(
                    f"| `{canonical}` | {version} | `{rec['mojmap']}` | `{rec['intermediary']}` | "
                    f"`{rec['official']}` | `{rec['outerChain']}` | {exists} |")
        lines.append("")
    return "\n".join(lines) + "\n"


def main() -> int:
    parser = argparse.ArgumentParser(description="按用途查名字小库的生成器")
    parser.add_argument("--view-jar", action="append", default=[],
                        help="版本=路径（可重复）；默认按 VERSIONS 的路径找，没有就退回 symtab")
    parser.add_argument("--out", default=str(OUT_DIR), help="输出目录（默认 libs/name-purpose）")
    parser.add_argument("--check", action="store_true", help="只核对仓里生成物是否与重算结果一致")
    args = parser.parse_args()

    view_jars: dict[str, Path] = {}
    for item in args.view_jar:
        version, _, path = item.partition("=")
        if not version or not path:
            raise SystemExit(f"NAME_PURPOSE_FAILED kind=bad-view-jar value={item!r}")
        view_jars[version] = Path(path).resolve()

    taxonomy = load_taxonomy()
    artifacts = build_artifacts(taxonomy, view_jars)
    out_dir = Path(args.out).resolve()
    manifest_path = out_dir / "manifest.json"
    # 自定义 --out 时把文档也写进该目录，避免「试生成到临时目录」意外覆写仓库 docs/name-purpose-crosswalk.md
    docs_path = DOCS if out_dir == OUT_DIR.resolve() else (out_dir / DOCS.name)

    if args.check:
        problems = []
        if not manifest_path.is_file():
            problems.append(f"缺 manifest: {rel(manifest_path)}")
        if out_dir.is_dir():
            committed_files = sorted(p.name for p in out_dir.iterdir()
                                     if p.is_file() and p.name != "taxonomy.json")
            for name, data in artifacts["files"].items():
                path = out_dir / name
                if not path.is_file():
                    problems.append(f"缺文件: {rel(path)}")
                    continue
                committed = path.read_bytes()
                # `.gz` 的压缩字节随 zlib 版本变化（本地 Windows vs CI Linux 会不同），
                # 内容寻址与核对都以**解压后的内容**为准，不拿压缩字节互比。
                if name.endswith(".gz"):
                    try:
                        committed = gzip.decompress(committed)
                        data = gzip.decompress(data)
                    except OSError as exc:
                        problems.append(f"解压失败: {rel(path)} ({exc})")
                        continue
                if committed != data:
                    problems.append(f"内容不符: {rel(path)}")
            for name in committed_files:
                if name not in artifacts["files"] and name not in ("taxonomy.json", docs_path.name):
                    problems.append(f"多余文件: {rel(out_dir)}/{name}")
        if not docs_path.is_file():
            problems.append(f"缺文档: {rel(docs_path)}")
        elif docs_path.read_bytes() != artifacts["docs"]:
            problems.append(f"内容不符: {rel(docs_path)}")
        if problems:
            for problem in problems:
                print("NAME_PURPOSE_CHECK FAIL " + problem)
            return 1
        table_rows = {v: artifacts["manifest"]["versions"][v]["purposeTable"]["rows"] for v in VERSIONS}
        print(f"NAME_PURPOSE_CHECK OK versions={','.join(VERSIONS)} "
              f"purpose-rows={table_rows} taxonomy={rel(TAXONOMY)}")
        return 0

    out_dir.mkdir(parents=True, exist_ok=True)
    for name, data in artifacts["files"].items():
        (out_dir / name).write_bytes(data)
    docs_path.parent.mkdir(parents=True, exist_ok=True)
    docs_path.write_bytes(artifacts["docs"])
    summary = {v: artifacts["manifest"]["versions"][v]["purposeTable"]["rows"] for v in VERSIONS}
    index_rows = {v: artifacts["manifest"]["versions"][v]["indexTable"]["rows"] for v in VERSIONS}
    print(f"NAME_PURPOSE_OK written={len(artifacts['files'])} purpose-rows={summary} index-rows={index_rows} "
          f"docs={rel(docs_path)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
