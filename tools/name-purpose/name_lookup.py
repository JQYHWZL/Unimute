#!/usr/bin/env python3
"""按用途查名字的小库：键 `(mc 版本, 用途类别, 规范名)` → 三种命名层 + 外层链 + 垫片前缀 + 视图存在性。

读 `libs/name-purpose/manifest.json` 与它登记的表（按**未压缩内容**的 sha256 核对；不符就拒，不用过期表）。
这是纯查询库：不碰源码、不起 JVM、不读 Mojang 原始映射表。

Python 侧用法：

    from name_lookup import lookup
    row = lookup("1.21.1", "gui-layer", "LayeredDraw.Layer")
    row["intermediary"]      # net/minecraft/class_9080$class_9081
    row = lookup("1.20.1", "gui-layer", "LayeredDraw.Layer")
    row["existsInViewJar"]   # False（1.20.1 没有这个类）

命令行：

    python tools/name-purpose/name_lookup.py --version 1.21.1 --purpose gui-layer --canonical LayeredDraw.Layer
    python tools/name-purpose/name_lookup.py --version 1.20.1 --purpose player-skin --canonical PlayerSkin --json
    python tools/name-purpose/name_lookup.py --version 1.21.1 --purpose gui-layer --canonical LayeredDraw.Layer --flavor intermediary
    python tools/name-purpose/name_lookup.py --list-purposes

退出码：0 = 查到了；1 = 没有这一行；2 = 参数/输入坏了。
"""

from __future__ import annotations

import argparse
import gzip
import hashlib
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DATA_DIR = ROOT / "libs" / "name-purpose"
MANIFEST = DATA_DIR / "manifest.json"

FLAVORS = ("mojmap", "intermediary", "official", "canonical")
COLUMNS = (
    "version", "purpose", "canonical", "mojmap", "intermediary", "official",
    "outerChain", "shimPrefixes", "existsInViewJar", "mapped",
)


def _sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


class Library:
    def __init__(self, data_dir: Path = DATA_DIR):
        self.data_dir = data_dir
        manifest_path = data_dir / "manifest.json"
        if not manifest_path.is_file():
            raise SystemExit(f"NAME_LOOKUP_FAILED kind=no-manifest path={manifest_path}")
        self.manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        if self.manifest.get("format") != "name-purpose/1":
            raise SystemExit(
                f"NAME_LOOKUP_FAILED kind=bad-manifest-format value={self.manifest.get('format')!r}")
        self._tables: dict[str, dict[tuple[str, str], dict]] = {}
        self._by_canonical: dict[str, dict[str, list[dict]]] = {}

    def versions(self) -> list[str]:
        return sorted(self.manifest["versions"])

    def load(self, version: str) -> dict[tuple[str, str], dict]:
        if version in self._tables:
            return self._tables[version]
        entry = self.manifest["versions"].get(version)
        if entry is None:
            raise KeyError(f"未知 MC 版本：{version}（有：{', '.join(self.versions())}）")
        table = entry["purposeTable"]
        path = self.data_dir / table["file"]
        if not path.is_file():
            raise SystemExit(f"NAME_LOOKUP_FAILED kind=no-table version={version} path={path}")
        raw = gzip.decompress(path.read_bytes())
        actual = _sha256(raw)
        if actual != table["sha256"]:
            raise SystemExit(
                f"NAME_LOOKUP_FAILED kind=fingerprint-mismatch version={version} "
                f"want={table['sha256']} got={actual}")
        rows: dict[tuple[str, str], dict] = {}
        for line in raw.decode("utf-8").splitlines():
            if not line or line.startswith("#"):
                continue
            parts = line.split("\t")
            if len(parts) != len(COLUMNS):
                raise SystemExit(
                    f"NAME_LOOKUP_FAILED kind=bad-row version={version} columns={len(parts)} line={line!r}")
            row = dict(zip(COLUMNS, parts))
            row["shimPrefixes"] = [p for p in row["shimPrefixes"].split(",") if p]
            row["existsInViewJar"] = row["existsInViewJar"] == "true"
            row["mapped"] = row["mapped"] == "yes"
            row["lookupVersion"] = version
            rows[(row["purpose"], row["canonical"])] = row
        self._tables[version] = rows
        by_canonical: dict[str, list[dict]] = {}
        for row in rows.values():
            by_canonical.setdefault(row["canonical"], []).append(row)
        self._by_canonical[version] = by_canonical
        return rows

    def purposes(self, version: str) -> list[str]:
        return sorted({purpose for purpose, _ in self.load(version)})

    def canonical_names(self, version: str, purpose: str | None = None) -> list[str]:
        rows = self.load(version)
        if purpose is None:
            return sorted({canonical for _, canonical in rows})
        return sorted(canonical for p, canonical in rows if p == purpose)

    def lookup(self, mc: str, purpose: str, canonical: str,
               preferred_flavor: str | None = None) -> dict:
        if preferred_flavor is not None and preferred_flavor not in FLAVORS:
            raise ValueError(f"preferred_flavor 必须是 {FLAVORS} 之一，收到 {preferred_flavor!r}")
        rows = self.load(mc)
        row = rows.get((purpose, canonical))
        if row is None:
            hint = ""
            known = [p for p, c in rows if c == canonical]
            if known:
                hint = f"（这个规范名在别的用途类别里有：{', '.join(sorted(known))}）"
            raise KeyError(f"没有这一行：version={mc} purpose={purpose} canonical={canonical}{hint}")
        result = dict(row)
        result["absentInVersion"] = not result["mapped"]
        if preferred_flavor is not None:
            value = result[preferred_flavor]
            if value == "-":
                raise ValueError(
                    f"version={mc} 没有 {canonical} 的 {preferred_flavor} 名字"
                    f"（purpose={purpose}；该版本不存在这个类）")
            result["preferredFlavor"] = preferred_flavor
            result["preferredName"] = value
        return result


_DEFAULT: Library | None = None


def _library() -> Library:
    global _DEFAULT
    if _DEFAULT is None:
        _DEFAULT = Library()
    return _DEFAULT


def lookup(mc: str, purpose: str, canonical: str, preferred_flavor: str | None = None) -> dict:
    return _library().lookup(mc, purpose, canonical, preferred_flavor)


def main() -> int:
    parser = argparse.ArgumentParser(description="按用途查名字（name-purpose 小库）")
    parser.add_argument("--version", "-v", help="MC 版本，例如 1.20.1 / 1.21.1")
    parser.add_argument("--purpose", "-p", help="用途类别，例如 gui-layer / player-skin / registry")
    parser.add_argument("--canonical", "-c", help="规范名，例如 LayeredDraw.Layer")
    parser.add_argument("--flavor", choices=FLAVORS, help="想直接取哪一层的名字")
    parser.add_argument("--json", action="store_true", help="按 JSON 打印整行")
    parser.add_argument("--list-purposes", action="store_true", help="列出某个版本的用途类别")
    parser.add_argument("--list-canonical", action="store_true", help="列出某个版本/用途下的规范名")
    args = parser.parse_args()

    library = _library()
    if args.list_purposes:
        if not args.version:
            print("可用版本：" + ", ".join(library.versions()))
            return 0
        for purpose in library.purposes(args.version):
            print(purpose)
        return 0
    if args.list_canonical:
        if not args.version:
            print("需要 --version", file=sys.stderr)
            return 2
        for canonical in library.canonical_names(args.version, args.purpose):
            print(canonical)
        return 0

    if not (args.version and args.purpose and args.canonical):
        parser.print_usage(sys.stderr)
        print("需要 --version、--purpose、--canonical", file=sys.stderr)
        return 2
    try:
        row = library.lookup(args.version, args.purpose, args.canonical, args.flavor)
    except KeyError as exc:
        print(f"NAME_LOOKUP_FAILED {exc}", file=sys.stderr)
        return 1
    except ValueError as exc:
        print(f"NAME_LOOKUP_FAILED {exc}", file=sys.stderr)
        return 1
    if args.json:
        print(json.dumps(row, ensure_ascii=False, indent=2))
        return 0
    if args.flavor:
        print(row["preferredName"])
        return 0
    print(f"version={row['version']} purpose={row['purpose']} canonical={row['canonical']}")
    print(f"mojmap={row['mojmap']}")
    print(f"intermediary={row['intermediary']}")
    print(f"official={row['official']}")
    print(f"outerChain={row['outerChain']}")
    print(f"shimPrefixes={','.join(row['shimPrefixes'])}")
    print(f"existsInViewJar={'true' if row['existsInViewJar'] else 'false'}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
