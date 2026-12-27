#!/usr/bin/env python3
"""把「旧版本的混淆名 / 上游加载器名」接到「去混淆版本的官方名」上，产出一张可复算的 tiny v2 对照表。

背景（26.x 起没有 intermediary）：

* `26.1` 起客户端 jar 不再混淆，版本表命名空间就是 `mojmap`（官方名），上游也不再有
  `client_mappings`；所以 26.x **没有** `mojmap -> intermediary` 这种同版本表可用。
* 但模组 jar 里的名字仍然可能是旧版本的：Fabric 制品的 `intermediary`（`class_xxxx`）、
  Forge/NeoForge 制品的 `srg`（`m_/f_` 数字名）以及更老的 `official`（混淆名）。
* 这条链是一段**跨版本**链路：

      旧命名空间（intermediary / srg / official）
        → 旧版本 mojmap            （旧版本自己的映射表，随仓）
        → 目标去混淆版本 mojmap    （两张版本表之间的符号对上：同名 / 挪包 / 成员形状）

本脚本只做「连接」：不新造事实，每一条都来自两份输入文件里的现成行，并写清证据档位。
目标侧匹配不到的类/成员**不进表**（绝不猜一个名字出来）。

产物（写到 `--out-dir`，按内容寻址 `<source>-mojmap-<sha8>.tiny`）：

| 文件 | 源命名空间 | 目标 |
| --- | --- | --- |
| `intermediary-mojmap-*.tiny` | `intermediary`（Fabric 1.21.1） | 26.x 官方名 |
| `srg-mojmap-*.tiny` | `srg`（Forge/NeoForge 1.21.1） | 26.x 官方名 |
| `official-mojmap-*.tiny` | `official`（1.21.1 混淆名） | 26.x 官方名 |

每个产物的成员行与类行都保留**源命名空间里的描述符**：模组 jar 编译时用的就是那一版描述符。

用法（本脚本只读本地文件，不联网）：

    python tools/version-table/chain-to-official.py \\
        --old-mojmap libs/version-tables/1.21.1-mojmap-058c9c6a.tsv.gz \\
        --new-mojmap libs/version-tables/26.3-snapshot-2-mojmap-43673019.tsv.gz \\
        --old-pairs libs/version-tables/1.21.1/maps/official-mojmap-intermediary-33d365d0.tiny \\
        --old-srg libs/version-tables/1.21.1/maps/mojmap-srg-4273cfaa.tiny \\
        --out-dir libs/version-tables/1.26.1/maps

`--check` 不写盘：重算三张表并核对目录里已登记文件的 sha256 与 manifest 是否一致。
"""

from __future__ import annotations

import argparse
import collections
import gzip
import hashlib
import json
import re
import sys
import tempfile
from pathlib import Path

GENERATOR = "tools/version-table/chain-to-official.py"
DESC_CLASS = re.compile(r"L([^;<>]+);")
TARGET_NAMESPACE = "mojmap"


def fail(message: str) -> None:
    print("CHAIN_REFUSED " + message, file=sys.stderr)
    raise SystemExit(3)


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: Path) -> str:
    return sha256_bytes(path.read_bytes())


def sha256_content(path: Path) -> str:
    """version-table 的 manifest.sha256 是**解压后**内容的指纹；这里按同一口径算一份。"""
    if path.name.endswith(".gz"):
        with gzip.open(path, "rb") as handle:
            return sha256_bytes(handle.read())
    return sha256_file(path)


def load_version_table(path: Path):
    """读 version-table v1（tsv.gz）：返回 (classes, members)。

    classes[name] = {"super", "interfaces", "access", "coverage"}
    members[name] = [(kind, name, descriptor, access, coverage), ...]（该名字段自己声明的）
    """
    classes: dict[str, dict[str, str]] = {}
    members: dict[str, list[tuple[str, str, str, str, str]]] = collections.defaultdict(list)
    with gzip.open(path, "rt", encoding="utf-8") as handle:
        header = handle.readline().rstrip("\n")
        if header != "# version-table v1":
            fail("不是 version-table v1 表：%s 首行=%r" % (path, header))
        for line in handle:
            cells = line.rstrip("\n").split("\t")
            if len(cells) < 8:
                fail("表行不成形（期望 8 列）：%s %r" % (path, line[:120]))
            kind, owner = cells[0], cells[1]
            if kind == "CLASS":
                classes[owner] = {
                    "super": cells[4],
                    "interfaces": cells[5],
                    "access": cells[6],
                    "coverage": cells[7],
                }
            elif kind == "METHOD" or kind == "FIELD":
                members[owner].append((kind, cells[2], cells[3], cells[6], cells[7]))
            else:
                fail("未知行类型 %r：%s" % (kind, path))
    return classes, members


def simple_name(internal: str) -> str:
    return internal.rsplit("/", 1)[-1]


def is_game_class(name: str) -> bool:
    return name.startswith("net/minecraft/") or name.startswith("com/mojang/")


def surface_key(members: list[tuple[str, str, str, str, str]]) -> str:
    counts = collections.Counter((kind, desc) for kind, _name, desc, _access, _cov in members)
    return "".join("%dx%s %s\n" % (count, kind, desc) for (kind, desc), count in sorted(counts.items()))


def remap_descriptor(desc: str, class_map: dict[str, str]) -> str:
    return DESC_CLASS.sub(lambda m: "L" + class_map.get(m.group(1), m.group(1)) + ";", desc)


def build_class_map(old_classes, old_members, new_classes, new_members):
    """旧 mojmap 类名 → 新 mojmap 类名。三档证据（与 `preflight/version/Renames` 同口径）。"""
    old_names = {n for n in old_classes if is_game_class(n) and old_classes[n]["coverage"] == "full"}
    new_names = {n for n in new_classes if is_game_class(n) and new_classes[n]["coverage"] == "full"}
    added = {n for n in new_names if n not in old_classes}

    by_simple: dict[str, list[str]] = collections.defaultdict(list)
    by_surface: dict[str, list[str]] = collections.defaultdict(list)
    for name in sorted(added):
        by_simple[simple_name(name)].append(name)
        if len(new_members.get(name, [])) >= 4:
            by_surface[surface_key(new_members[name])].append(name)

    class_map: dict[str, str] = {}
    evidence = collections.Counter()
    detail: dict[str, str] = {}
    for old_name in sorted(old_names):
        if old_name in new_classes:
            class_map[old_name] = old_name
            evidence["identity"] += 1
            continue
        simple_candidates = by_simple.get(simple_name(old_name), [])
        if len(simple_candidates) == 1:
            class_map[old_name] = simple_candidates[0]
            evidence["moved_simple_name"] += 1
            continue
        old_surface = old_members.get(old_name, [])
        if len(old_surface) >= 4:
            surface_candidates = by_surface.get(surface_key(old_surface), [])
            if len(surface_candidates) == 1:
                class_map[old_name] = surface_candidates[0]
                evidence["same_member_surface"] += 1
                continue
            if len(surface_candidates) > 1:
                detail[old_name] = "ambiguous-surface:" + "|".join(surface_candidates)
                evidence["ambiguous"] += 1
                continue
        if len(simple_candidates) > 1:
            detail[old_name] = "ambiguous-simple:" + "|".join(simple_candidates)
            evidence["ambiguous"] += 1
            continue
        evidence["absent"] += 1
    return class_map, evidence, detail


def build_member_map(old_classes, old_members, new_members, class_map):
    """(旧 owner, kind, 旧名, 旧描述符) → 新名。描述符先按类映射统一到新版本再比。"""
    member_map: dict[tuple[str, str, str, str], str] = {}
    evidence = collections.Counter()
    ambiguous: list[str] = []
    for old_owner in sorted(class_map):
        new_owner = class_map[old_owner]
        old_list = old_members.get(old_owner, [])
        if not old_list:
            continue
        new_list = new_members.get(new_owner, [])
        by_desc: dict[tuple[str, str], list[str]] = collections.defaultdict(list)
        for kind, name, desc, _access, _cov in new_list:
            by_desc[(kind, desc)].append(name)
        for kind, name, desc, _access, _cov in old_list:
            remapped = remap_descriptor(desc, class_map)
            candidates = by_desc.get((kind, remapped), [])
            if name in candidates:
                member_map[(old_owner, kind, name, desc)] = name
                evidence["identity"] += 1
                continue
            unique = sorted(set(candidates))
            if len(unique) == 1:
                member_map[(old_owner, kind, name, desc)] = unique[0]
                evidence["renamed_by_descriptor"] += 1
            elif len(unique) > 1:
                ambiguous.append("%s#%s%s -> %s" % (old_owner, name, desc, "|".join(unique)))
                evidence["ambiguous"] += 1
            else:
                evidence["absent"] += 1
    return member_map, evidence, ambiguous


def read_tiny(path: Path):
    """读 tiny v2：返回 (namespaces, [(kind, values, members)]，成员挂在前一条类行下)。"""
    lines = path.read_text(encoding="utf-8").splitlines()
    if not lines:
        fail("tiny 表是空的：%s" % path)
    header = lines[0].split("\t")
    if len(header) < 5 or header[0] != "tiny" or header[1] != "2":
        fail("不是 tiny v2 表头：%s 首行=%r" % (path, lines[0][:120]))
    namespaces = header[3:]
    classes = []  # (class_row_values, members[(kind, values)])
    current = None
    for line in lines[1:]:
        # tiny v2 的成员行以制表符缩进（第一个单元格是空串）
        if line.startswith("\t"):
            line = line[1:]
        cells = line.split("\t")
        if cells[0] == "c":
            current = (cells[1:], [])
            classes.append(current)
        elif cells[0] in ("m", "f"):
            if current is None:
                fail("成员行出现在类行之前：%s %r" % (path, line[:120]))
            if len(cells) - 2 != len(namespaces):
                fail("成员行列数与表头命名空间数不一致：%s %r" % (path, line[:120]))
            # cells[1] 是描述符（第一个命名空间写法），cells[2:] 才是各命名空间的名字
            current[1].append((cells[0], cells[1], cells[2:]))
        else:
            fail("tiny 表里有未知行类型 %r：%s" % (cells[0], path))
    return namespaces, classes


def build_chain_table(source: str, rows: list[tuple[str, str, list[tuple[str, str, str]]]]):
    """把 (sourceClass, targetClass, [(kind, descSource, sourceMember, targetMember)]) 写成 tiny v2 文本。"""
    ordered = sorted(rows, key=lambda row: row[0])
    lines = ["tiny\t2\t0\t%s\t%s" % (source, TARGET_NAMESPACE)]
    for source_class, target_class, members in ordered:
        if source_class == target_class and not members:
            continue
        lines.append("c\t%s\t%s" % (source_class, target_class))
        seen = set()
        for kind, desc, source_name, target_name in sorted(members):
            key = (kind, desc, source_name)
            if key in seen:
                fail("同一源成员出现两行：%s %s %s%s" % (source_class, kind, source_name, desc))
            seen.add(key)
            cell = "m" if kind == "METHOD" else "f"
            lines.append("\t%s\t%s\t%s\t%s" % (cell, desc, source_name, target_name))
    return ("\n".join(lines) + "\n").encode("utf-8")


def main(argv=None) -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--old-mojmap", required=True, type=Path)
    parser.add_argument("--new-mojmap", required=True, type=Path)
    parser.add_argument("--old-pairs", required=True, type=Path, help="三列 official/mojmap/intermediary tiny")
    parser.add_argument("--old-srg", required=True, type=Path, help="两列 mojmap/srg tiny")
    parser.add_argument("--out-dir", required=True, type=Path)
    parser.add_argument("--source-version", default="",
                        help="旧版本键（如 1.21.1 / 1.20.1）；缺省从 --old-mojmap 文件名前缀取")
    parser.add_argument("--check", action="store_true", help="只重算并核对目录里已登记的产物")
    args = parser.parse_args(argv)
    source_version = args.source_version.strip()
    if not source_version:
        source_version = args.old_mojmap.name.split("-", 1)[0]
    if not source_version:
        fail("无法从 --old-mojmap 文件名取旧版本键，请给 --source-version")

    old_classes, old_members = load_version_table(args.old_mojmap)
    new_classes, new_members = load_version_table(args.new_mojmap)
    target_version = args.new_mojmap.name.split("-mojmap-", 1)[0]

    class_map, class_evidence, class_unmapped = build_class_map(
        old_classes, old_members, new_classes, new_members
    )
    member_map, member_evidence, member_ambiguous = build_member_map(
        old_classes, old_members, new_members, class_map
    )

    pair_namespaces, pair_classes = read_tiny(args.old_pairs)
    if pair_namespaces != ["official", "mojmap", "intermediary"]:
        fail("三列表的命名空间不是 official/mojmap/intermediary：%s -> %r" % (args.old_pairs, pair_namespaces))
    srg_namespaces, srg_classes = read_tiny(args.old_srg)
    if srg_namespaces != ["mojmap", "srg"]:
        fail("SRG 表的命名空间不是 mojmap/srg：%s -> %r" % (args.old_srg, srg_namespaces))

    official_to_mojmap = {}
    official_to_intermediary = {}
    for values, _members in pair_classes:
        official, mojmap, intermediary = values
        official_to_mojmap[official] = mojmap
        official_to_intermediary[official] = intermediary

    # 每张产物：source class -> (target class, [member rows])
    tables = {
        "intermediary": {},
        "official": {},
        "srg": {},
    }
    role_evidence = {"intermediary": collections.Counter(), "official": collections.Counter(),
                     "srg": collections.Counter()}

    def member_target(old_owner: str, kind: str, name: str, desc: str):
        return member_map.get((old_owner, kind, name, desc))

    for values, member_rows in pair_classes:
        official, mojmap, intermediary = values
        if mojmap not in class_map:
            role_evidence["intermediary"]["class_unmapped"] += 1
            role_evidence["official"]["class_unmapped"] += 1
            continue
        target_class = class_map[mojmap]
        for source, mapping in (("intermediary", intermediary), ("official", official)):
            entry = tables[source].setdefault(mapping, (target_class, []))
            if entry[1]:
                pass
        # 类行：同一个源类名若已出现，必须是同一个目标（否则表本身有歧义，拒绝）
        for source, source_class in (("intermediary", intermediary), ("official", official)):
            previous = tables[source].get(source_class)
            if previous is not None and previous[0] != target_class:
                fail("%s 源类 %s 同时指向 %s 与 %s：旧表有歧义"
                     % (source, source_class, previous[0], target_class))
            tables[source][source_class] = (target_class, previous[1] if previous else [])
            role_evidence[source]["class_rows"] += 1

        for kind_cell, official_desc, names in member_rows:
            official_name, mojmap_name, intermediary_name = names
            kind = "METHOD" if kind_cell == "m" else "FIELD"
            mojmap_desc = remap_descriptor(official_desc, official_to_mojmap)
            target_name = member_target(mojmap, kind, mojmap_name, mojmap_desc)
            if target_name is None:
                role_evidence["intermediary"]["member_unmapped"] += 1
                role_evidence["official"]["member_unmapped"] += 1
                continue
            intermediary_desc = remap_descriptor(official_desc, official_to_intermediary)
            tables["intermediary"][intermediary][1].append(
                (kind, intermediary_desc, intermediary_name, target_name))
            tables["official"][official][1].append(
                (kind, official_desc, official_name, target_name))
            role_evidence["intermediary"]["member_rows"] += 1
            role_evidence["official"]["member_rows"] += 1

    for values, member_rows in srg_classes:
        mojmap, srg = values
        if mojmap not in class_map:
            role_evidence["srg"]["class_unmapped"] += 1
            continue
        target_class = class_map[mojmap]
        previous = tables["srg"].get(srg)
        if previous is not None and previous[0] != target_class:
            fail("srg 源类 %s 同时指向 %s 与 %s：旧表有歧义" % (srg, previous[0], target_class))
        tables["srg"][srg] = (target_class, previous[1] if previous else [])
        role_evidence["srg"]["class_rows"] += 1
        for kind_cell, mojmap_desc, names in member_rows:
            mojmap_name, srg_name = names
            kind = "METHOD" if kind_cell == "m" else "FIELD"
            target_name = member_target(mojmap, kind, mojmap_name, mojmap_desc)
            if target_name is None:
                role_evidence["srg"]["member_unmapped"] += 1
                continue
            tables["srg"][srg][1].append((kind, mojmap_desc, srg_name, target_name))
            role_evidence["srg"]["member_rows"] += 1

    produced = {}
    for source in ("intermediary", "srg", "official"):
        rows = [(source_class, target, members) for source_class, (target, members) in tables[source].items()]
        text = build_chain_table(source, rows)
        produced[source] = text

    if args.check:
        manifest_path = args.out_dir / "manifest.json"
        if not manifest_path.is_file():
            fail("核对模式下读不到 %s" % manifest_path)
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        entries = {(entry.get("sourceVersion", ""), entry["from"]): entry
                   for entry in manifest.get("tables", [])}
        problems = []
        for source, data in produced.items():
            entry = entries.get((source_version, source))
            if entry is None:
                problems.append("manifest 缺 %s/%s 条目" % (source_version, source))
                continue
            actual = sha256_bytes(data)
            if actual != entry.get("sha256"):
                problems.append("%s: 重算 sha256=%s 与 manifest=%s 不一致" % (source, actual, entry.get("sha256")))
                continue
            file = args.out_dir / entry["file"]
            if not file.is_file():
                problems.append("%s: 缺文件 %s" % (source, file))
            elif sha256_file(file) != actual:
                problems.append("%s: %s 的字节与重算结果不一致" % (source, file))
        if problems:
            fail("；".join(problems))
        print("CHAIN_CHECK_OK tables=%d" % len(produced))
        return 0

    args.out_dir.mkdir(parents=True, exist_ok=True)
    manifest_tables = []
    for source in ("intermediary", "srg", "official"):
        data = produced[source]
        content_sha = sha256_bytes(data)
        name = "%s-%s-mojmap-%s.tiny" % (source_version, source, content_sha[:8])
        target_path = args.out_dir / name
        target_path.write_bytes(data)
        props = [
            "table=" + name,
            "table.sha256=" + content_sha,
            "format=tiny-v2",
            "from=" + source,
            "to=" + TARGET_NAMESPACE,
            "source.version=" + source_version,
            "target.version=" + target_version,
            "source.mojmap.table=" + args.old_mojmap.name,
            "source.mojmap.table.content.sha256=" + sha256_content(args.old_mojmap),
            "source.mojmap.table.file.sha256=" + sha256_file(args.old_mojmap),
            "target.mojmap.table=" + args.new_mojmap.name,
            "target.mojmap.table.content.sha256=" + sha256_content(args.new_mojmap),
            "target.mojmap.table.file.sha256=" + sha256_file(args.new_mojmap),
            "source.namespaced.table=" + (
                args.old_pairs.name if source != "srg" else args.old_srg.name),
            "source.namespaced.table.sha256=" + sha256_file(
                args.old_pairs if source != "srg" else args.old_srg),
            "rows.classes=" + str(role_evidence[source]["class_rows"]),
            "rows.members=" + str(role_evidence[source]["member_rows"]),
            "unmapped.classes=" + str(role_evidence[source]["class_unmapped"]),
            "unmapped.members=" + str(role_evidence[source]["member_unmapped"]),
            "evidence.classes.identity=" + str(class_evidence["identity"]),
            "evidence.classes.moved_simple_name=" + str(class_evidence["moved_simple_name"]),
            "evidence.classes.same_member_surface=" + str(class_evidence["same_member_surface"]),
            "evidence.classes.ambiguous=" + str(class_evidence["ambiguous"]),
            "evidence.classes.absent=" + str(class_evidence["absent"]),
            "evidence.members.identity=" + str(member_evidence["identity"]),
            "evidence.members.renamed_by_descriptor=" + str(member_evidence["renamed_by_descriptor"]),
            "evidence.members.ambiguous=" + str(member_evidence["ambiguous"]),
            "evidence.members.absent=" + str(member_evidence["absent"]),
            "generator=" + GENERATOR,
            "generator.sha256=" + sha256_file(Path(__file__)),
        ]
        (args.out_dir / (name[:-5] + ".properties")).write_text(
            "\n".join(props) + "\n", encoding="utf-8"
        )
        manifest_tables.append({
            "file": name,
            "sha256": content_sha,
            "properties": name[:-5] + ".properties",
            "version": "26.3-snapshot-2",
            "sourceVersion": source_version,
            "namespaces": [source, TARGET_NAMESPACE],
            "from": source,
            "to": TARGET_NAMESPACE,
            "rows": {
                "classes": role_evidence[source]["class_rows"],
                "members": role_evidence[source]["member_rows"],
            },
            "source": {
                "oldMojmapTable": args.old_mojmap.name,
                "oldMojmapTableSha256": sha256_content(args.old_mojmap),
                "newMojmapTable": args.new_mojmap.name,
                "newMojmapTableSha256": sha256_content(args.new_mojmap),
                "oldNamespacedTable": (args.old_pairs if source != "srg" else args.old_srg).name,
                "oldNamespacedTableSha256": sha256_file(
                    args.old_pairs if source != "srg" else args.old_srg),
                "generator": GENERATOR,
            },
        })

    manifest_path = args.out_dir / "manifest.json"
    existing = []
    if manifest_path.is_file():
        try:
            prior = json.loads(manifest_path.read_text(encoding="utf-8"))
            existing = prior.get("tables", [])
        except ValueError as broken:
            fail("已有 manifest.json 读不出来（%s）：不覆盖它，先修好" % broken)
    merged = {(entry.get("sourceVersion", ""), entry["from"]): entry for entry in existing}
    for entry in manifest_tables:
        merged[(source_version, entry["from"])] = entry
    ordered = [merged[key] for key in sorted(merged)]
    manifest = {
        "formatVersion": 1,
        "note": "1.26.1 分区（26.x 去混淆线）的跨版本映射链：旧命名空间 → 26.x 官方名（mojmap）。"
                "26.x 起没有 intermediary，上游也不再发布 client_mappings：每张表由旧版本自己的映射表"
                "（official/mojmap/intermediary 与 mojmap/srg）接上两张 mojmap 符号表的跨版本对上得到。"
                "同一张 manifest 可登记多个旧版本（sourceVersion）的链；按 (sourceVersion, from) 唯一。"
                "目标匹配不到的行不进表，不猜名字。重算：tools/version-table/chain-to-official.py。",
        "tables": ordered,
    }
    manifest_path.write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print("CHAIN_WRITTEN tables=%d evidence.classes=%s evidence.members=%s"
          % (len(produced), dict(class_evidence), dict(member_evidence)))
    if class_unmapped:
        print("unmapped.example " + "; ".join(
            "%s=%s" % (name, detail) for name, detail in list(class_unmapped.items())[:5]))
    if member_ambiguous:
        print("ambiguous.example " + "; ".join(member_ambiguous[:5]))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
