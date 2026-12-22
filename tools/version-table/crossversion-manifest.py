#!/usr/bin/env python3
"""跨版本映射数据的总清单：`libs/version-tables/crossversion/manifest.json`。

为什么要有它
============
这个目录里放的是**判据的输入**：决策表（`taxonomy.json`）与按用途分类的映射行（`purpose-maps-*.tsv.gz`）。
输入一旦被换掉而没人知道，得到的结论会集体指向模组，而模组是对的——本仓在 `libs/maps` 上已经吃过这一课：
表在仓里、读侧在仓里、中间那一步不在，于是一张被换掉的表让整批成员投影落在另一个命名空间上，谁都不报错。

所以清单只做一件事：**把每一份字节的指纹记下来**，读的一方（`dev.unimute.preflight.host.PurposeMaps`）
读前核对，不符即拒（`XV_TABLE_FINGERPRINT_MISMATCH`），缺条目即拒（`XV_TABLE_REJECTED`）。

口径（与 `libs/maps`、`libs/version-tables` 同一套）
==================================================
- `sha256` 是**未压缩内容**的指纹：`.tsv.gz` 也按解压后那份内容算，内容寻址讲的是内容，不是压缩产物。
- `bytes` 同样是未压缩字节数。
- 文件名带 `<sha8>`（内容指纹前 8 位）的表，`sha256` 必须与文件名一致——不一致就说明这份文件被改过名或被换过。

用法
====
    python tools/version-table/crossversion-manifest.py            # 重算并写回
    python tools/version-table/crossversion-manifest.py --check    # 只核对（过期即非零退出）
    python tools/version-table/crossversion-manifest.py --dry-run  # 打印，不写

刻意不做的事
============
- 不生成数据本身（决策表是手写的，映射行由 `purpose-maps.py` 生成）：这里只做索引。
- 不写本机绝对路径：清单要能随仓发布。
"""

from __future__ import annotations

import argparse
import gzip
import hashlib
import json
import os
import re
import sys
from pathlib import Path

FORMAT_VERSION = 1
MANIFEST = "manifest.json"
DATA_DIR = "libs/version-tables/crossversion"
TABLE_SUFFIXES = (".tsv", ".tsv.gz")


def content_of(path: Path) -> bytes:
    """未压缩内容：`.gz` 解压后再算指纹（与 libs/maps、libs/version-tables 同一口径）。"""
    raw = path.read_bytes()
    return gzip.decompress(raw) if path.name.endswith(".gz") else raw


def first_sentence(note: str) -> str:
    text = (note or "").strip()
    if not text:
        return ""
    for mark in ("。", "；", "\n"):
        index = text.find(mark)
        if index > 0:
            return text[: index + (1 if mark == "。" else 0)].strip()
    return text[:160]


def data_lines(content: bytes) -> int:
    return sum(1 for line in content.decode("utf-8").splitlines() if line.strip() and not line.startswith("#"))


def build(root: Path) -> dict:
    directory = root / DATA_DIR
    if not directory.is_dir():
        raise SystemExit(f"数据目录不在：{directory}")

    documents: list[dict] = []
    tables: list[dict] = []
    for path in sorted(directory.iterdir()):
        if not path.is_file() or path.name == MANIFEST:
            continue
        if path.name.endswith(".properties"):
            continue  # 自述随表走，由 tables 的 properties 一栏索引，不单列
        content = content_of(path)
        digest = hashlib.sha256(content).hexdigest()
        if path.suffix in (".tsv",) or path.name.endswith(".tsv.gz"):
            entry = {
                "file": path.name,
                "sha256": digest,
                "bytes": len(content),
                "rows": data_lines(content),
            }
            properties = path.with_name(path.name[: -len(".tsv.gz" if path.name.endswith(".tsv.gz") else ".tsv")] + ".properties")
            if properties.is_file():
                properties_content = properties.read_bytes()
                entry["properties"] = properties.name
                entry["properties.sha256"] = hashlib.sha256(properties_content).hexdigest()
                meta = read_properties(properties_content)
                entry["versions"] = meta.get("versions", "")
                entry["namespaces"] = meta.get("namespaces", "")
                entry["generator"] = meta.get("generator", "")
                entry["rows.mapped"] = meta.get("rows.mapped", "")
                entry["source.tables"] = meta.get("source.tables", "")
            tables.append(entry)
            continue
        document = json.loads(content.decode("utf-8"))
        what = first_sentence(document.get("note", "") if isinstance(document, dict) else "")
        if not what:
            raise SystemExit(f"{path.name} 没有 note：清单要给读的人一句「这是什么」，否则他得去读全文")
        documents.append({"file": path.name, "sha256": digest, "bytes": len(content), "what": what})

    for entry in tables + documents:
        match = re.search(r"-([0-9a-f]{8})\.", entry["file"])
        if match and entry["sha256"][:8] != match.group(1):
            raise SystemExit(
                f"{entry['file']} 的文件名指纹（{match.group(1)}）与内容指纹（{entry['sha256'][:8]}）不一致："
                "内容寻址在这里说的是内容，不是文件名"
            )

    return {
        "formatVersion": FORMAT_VERSION,
        "note": (
            "跨版本映射数据的总清单：每个文件的 sha256 都是**未压缩内容**的指纹，读前核对；"
            "不符按 XV_TABLE_FINGERPRINT_MISMATCH 拒，缺条目按 XV_TABLE_REJECTED 拒。"
            "documents 是手写的数据（决策表），tables 是生成器产出的映射行（自述在各自的 .properties 里）。"
            "本文件由 tools/version-table/crossversion-manifest.py 生成，不许手写。"
        ),
        "generator": "tools/version-table/crossversion-manifest.py",
        "documents": documents,
        "tables": tables,
    }


def read_properties(content: bytes) -> dict[str, str]:
    values: dict[str, str] = {}
    for line in content.decode("utf-8").splitlines():
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        key, _, value = line.partition("=")
        values[key.strip()] = value.strip()
    return values


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="跨版本映射数据的总清单")
    parser.add_argument("--check", action="store_true", help="只核对，过期即非零退出")
    parser.add_argument("--dry-run", action="store_true", help="打印，不写")
    args = parser.parse_args(argv)

    root = Path(os.environ.get("UNIMUTE_REPO_ROOT", ".")).resolve()
    if not (root / "contracts").is_dir():
        print(f"找不到仓库根（{root}）：用 UNIMUTE_REPO_ROOT 指定", file=sys.stderr)
        return 1

    manifest = build(root)
    text = json.dumps(manifest, ensure_ascii=False, indent=2) + "\n"
    target = root / DATA_DIR / MANIFEST
    if args.dry_run:
        print(text)
        return 0
    if args.check:
        current = target.read_text(encoding="utf-8") if target.is_file() else ""
        if current != text:
            print("清单过期：重跑 python tools/version-table/crossversion-manifest.py", file=sys.stderr)
            return 1
        print(f"manifest ok documents={len(manifest['documents'])} tables={len(manifest['tables'])}")
        return 0
    target.write_text(text, encoding="utf-8", newline="\n")
    print(f"manifest={target.relative_to(root).as_posix()}")
    print(f"documents={len(manifest['documents'])} tables={len(manifest['tables'])}")
    for entry in manifest["documents"] + manifest["tables"]:
        print(f"  {entry['file']} sha256={entry['sha256'][:12]} bytes={entry['bytes']}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
