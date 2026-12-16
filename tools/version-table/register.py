#!/usr/bin/env python3
"""把一张已生成的表登记进 `libs/version-tables/manifest.json`，其余条目一个字节都不动。

为什么需要它：`manifest-from-properties.py` 会**重建**整个 manifest，而它要求每一张登记过的表
都能在目录里找到字节——本仓库有 52 张表只登记、字节不入库（`.gitignore:25` 排除了 `*.tsv.gz`），
所以那条路在这里走不通。这个脚本只做三件事：校验这一张、替换（或插入）这一条、原样保留别的。

拒绝（任一命中都不写文件）：
1. 表文件的 sha256 与自述不符 —— 拿着过期/被换掉的表在作答；
2. 自述缺复算链路 —— 输入字节 sha、生成工具与参数、四个计数与自洽等式（缺一样就不是可复算的基准）；
3. 版本不在 manifest 的 lineage 里 —— 顺序没有来源；要加版本得显式给 `--append-lineage`；
4. 同 (版本, 命名空间) 已有不同 sha 的条目而没给 `--replace-sha <旧 sha 前 8 位>` —— 换基准必须留字据。

用法：

    python tools/version-table/register.py \\
        --properties <含有 .properties 的目录> \\
        --manifest libs/version-tables/manifest.json \\
        --tables-dir libs/version-tables [--replace-sha fbf042a3] [--append-lineage]
"""

from __future__ import annotations

import argparse
import gzip
import hashlib
import json
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent

# 复算链路：这三组键缺一组，这一行就不是「可复算的基准」，而是一句「我生成过」。
REQUIRED_SOURCE_KEYS = ("client.jar.sha256", "generator.args", "counts.selfcheck",
                        "classes.mapped", "classes.identity", "members.mapped", "members.identity")


def fail(message: str) -> "None":
    print("register: " + message, file=sys.stderr)
    raise SystemExit(1)


def decompress(raw: bytes) -> bytes:
    return gzip.decompress(raw) if raw[:2] == bytes((0x1F, 0x8B)) else raw


def load_table_entry(properties_path: Path, tables_dir: Path) -> dict:
    if properties_path.is_dir():
        candidates = sorted(properties_path.glob("*.properties"))
        if len(candidates) != 1:
            fail(str(properties_path) + " 里有 %d 份 .properties，请直接指定要登记的那一份"
                 % len(candidates))
        properties_path = candidates[0]
    sys.path.insert(0, str(HERE))
    import importlib.util

    spec = importlib.util.spec_from_file_location("mf", HERE / "manifest-from-properties.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    entry = module.read_properties_table(properties_path)

    source = entry["source"]
    missing = [key for key in REQUIRED_SOURCE_KEYS if not source.get(key)]
    if missing:
        fail(str(properties_path) + " 缺复算链路：" + ", ".join(missing))

    table_path = tables_dir / entry["path"]
    if not table_path.is_file():
        fail(str(table_path) + " 不存在：没有字节就不许登记（自述里的 sha256 无法复核）")
    actual = hashlib.sha256(decompress(table_path.read_bytes())).hexdigest()
    if actual != entry["sha256"]:
        fail(str(table_path) + " 的 sha256 = " + actual + "，自述写的是 " + entry["sha256"])
    return entry


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--properties", required=True, type=Path)
    parser.add_argument("--manifest", required=True, type=Path)
    parser.add_argument("--tables-dir", required=True, type=Path)
    parser.add_argument("--replace-sha", default=None,
                        help="替换一条同键但不同 sha 的旧登记时，必须给出旧 sha 的前 8 位")
    parser.add_argument("--append-lineage", action="store_true",
                        help="版本不在 lineage 里时把它追加到末尾（顺序由调用方声明，不从版本号推）")
    args = parser.parse_args(argv)

    entry = load_table_entry(args.properties, args.tables_dir)
    document = json.loads(args.manifest.read_text(encoding="utf-8"))
    if document.get("formatVersion") != 1:
        fail(str(args.manifest) + " 的 formatVersion 不是 1")

    lineage = list(document.get("lineage", []))
    tables = list(document.get("tables", []))
    key = (entry["version"], entry["namespace"])

    if entry["version"] not in lineage:
        if not args.append_lineage:
            fail(entry["version"] + " 不在 lineage 里：版本顺序没有来源，要加请显式给 --append-lineage")
        lineage.append(entry["version"])

    replaced = None
    for index, existing in enumerate(tables):
        if (existing["version"], existing["namespace"]) != key:
            continue
        replaced = existing
        if existing["sha256"] != entry["sha256"]:
            if args.replace_sha is None:
                fail("%s/%s 已登记为 sha256 %s，新表是 %s —— 换基准必须给 --replace-sha %s"
                     % (key[0], key[1], existing["sha256"][:8], entry["sha256"][:8],
                        existing["sha256"][:8]))
            if not existing["sha256"].startswith(args.replace_sha):
                fail("--replace-sha " + args.replace_sha + " 与已登记的 " + existing["sha256"][:8] + " 不符")
        tables[index] = entry
        break
    else:
        tables.append(entry)

    document["lineage"] = lineage
    document["tables"] = tables
    args.manifest.write_text(
        json.dumps(document, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")

    action = "replaced" if replaced else "added"
    print("register: %s %s/%s rows=%d classes=%d members=%d sha256=%s"
          % (action, entry["version"], entry["namespace"], entry["rows"], entry["classes"],
             entry["members"], entry["sha256"][:12]))
    if replaced:
        print("register: previous sha256=%s" % replaced["sha256"][:12])
    print("register: lineage=%d tables=%d aliases=%s"
          % (len(lineage), len(tables), json.dumps(document.get("aliases", {}), ensure_ascii=False)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
