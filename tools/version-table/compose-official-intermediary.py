#!/usr/bin/env python3
"""把两份官方数据接成一张 `official -> mojmap -> intermediary` 的三列 tiny v2 表。

为什么需要三列：客户端 jar 里按 **official**（混淆名）取字节，模组侧按 mojmap / intermediary 要字节。
只给两列表（mojmap -> intermediary）时，宿主索引生成器拿它去查混淆名会**一条都命中不了**——
1.21.1 那次实测就是这个形态：`mapped.classes=2 / mapped.members=0 / ratio=0.0000`，
而产物的抬头仍然写着「有来源、有 sha」，看起来像证据。

输入（两份都是官方数据，本脚本只做连接，不新造事实）：

* `--proguard`：Mojang `client-mappings-<version>.txt`（mojmap ← official）
* `--mojmap-intermediary`：`mojmap-intermediary-*.tiny`（类行 + m/f 行）

连接键：类 = proguard 左列；成员 = (mojmap 类, mojmap 成员名, mojmap 描述符)。
行里第一列是 **official 描述符**（tiny 只认第一个命名空间的描述符），所以描述符要按类表翻回 official。

产物旁边写一份 `.properties` 自述（类/成员行数、缺 intermediary 的行数、字节数、sha256），
自述与文件对不上就整次失败——「这只表是哪两份输入接出来的」必须能从文件本身读出来。
"""

from __future__ import annotations

import argparse
import hashlib
import sys
from pathlib import Path

GENERATOR = "tools/version-table/compose-official-intermediary.py"


def parse_proguard(path: Path):
    """(classes: official->mojmap, members: official class -> list of (kind, official name, mojmap desc, mojmap name))。"""
    official_to_mojmap: dict[str, str] = {}
    members: dict[str, list[tuple[str, str, str, str]]] = {}
    current: str | None = None
    for raw in path.read_text(encoding="utf-8", errors="replace").splitlines():
        if not raw or raw.startswith("#"):
            continue
        if not raw.startswith((" ", "\t")):
            head = raw.rstrip(":")
            if " -> " not in head:
                current = None
                continue
            mojmap, _, official = head.partition(" -> ")
            official_to_mojmap[official] = mojmap.replace(".", "/")
            current = official
            members.setdefault(current, [])
            continue
        if current is None:
            continue
        body = raw.strip()
        if " -> " not in body:
            continue
        left, _, obf = body.partition(" -> ")
        if left[0].isdigit() and ":" in left:
            signature = left.split(":", 2)[2]
            return_type, _, rest = signature.partition(" ")
            name, _, args = rest.partition("(")
            inner = args[:-1] if args.endswith(")") else args
            parameters = "".join(to_descriptor(parameter.strip())
                                 for parameter in inner.split(",") if parameter.strip())
            descriptor = "(" + parameters + ")" + to_descriptor(return_type.strip())
            members[current].append(("m", obf.strip(), descriptor, name.strip()))
        else:
            field_type, _, name = left.rpartition(" ")
            members[current].append(("f", obf.strip(), to_descriptor(field_type.strip()), name.strip()))
    return official_to_mojmap, members


def to_descriptor(type_name: str) -> str:
    primitives = {
        "void": "V", "boolean": "Z", "byte": "B", "char": "C", "short": "S",
        "int": "I", "long": "J", "float": "F", "double": "D",
    }
    if type_name in primitives:
        return primitives[type_name]
    if type_name.endswith("[]"):
        return "[" + to_descriptor(type_name[:-2])
    return "L" + type_name.replace(".", "/") + ";"


def parse_mojmap_intermediary(path: Path):
    """(class map mojmap->intermediary, member index (mojmap class, mojmap name, mojmap desc) -> intermediary name)。"""
    classes: dict[str, str] = {}
    members: dict[tuple[str, str, str], str] = {}
    current: str | None = None
    for raw in path.read_text(encoding="utf-8", errors="replace").splitlines():
        if raw.startswith("tiny"):
            continue
        if raw.startswith("c\t"):
            parts = raw.split("\t")
            mojmap, intermediary = parts[-2], parts[-1]
            classes[mojmap] = intermediary
            current = mojmap
            continue
        if raw.startswith(("\tm", "\tf")):
            parts = raw.split("\t")
            descriptor, mojmap_name, intermediary_name = parts[-3], parts[-2], parts[-1]
            if current is not None:
                members[(current, mojmap_name, descriptor)] = intermediary_name
    return classes, members


def convert_descriptor(mojmap_descriptor: str, mojmap_to_official: dict[str, str]) -> str:
    out = []
    index = 0
    while index < len(mojmap_descriptor):
        char = mojmap_descriptor[index]
        if char == "L":
            end = mojmap_descriptor.index(";", index)
            name = mojmap_descriptor[index + 1:end]
            out.append("L" + mojmap_to_official.get(name, name) + ";")
            index = end + 1
            continue
        out.append(char)
        index += 1
    return "".join(out)


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--proguard", required=True, type=Path)
    parser.add_argument("--mojmap-intermediary", required=True, type=Path)
    parser.add_argument("--version", required=True)
    parser.add_argument("--out-dir", default="build/maps", type=Path)
    args = parser.parse_args(argv)

    official_to_mojmap, proguard_members = parse_proguard(args.proguard)
    mojmap_to_intermediary, member_index = parse_mojmap_intermediary(args.mojmap_intermediary)
    mojmap_to_official = {mojmap: official for official, mojmap in official_to_mojmap.items()}

    lines = ["tiny\t2\t0\tofficial\tmojmap\tintermediary"]
    classes_written = 0
    classes_absent = 0
    methods = 0
    fields = 0
    members_absent = 0
    for official, mojmap in sorted(official_to_mojmap.items()):
        intermediary = mojmap_to_intermediary.get(mojmap)
        if intermediary is None:
            classes_absent += 1
            continue
        lines.append("c\t" + official + "\t" + mojmap + "\t" + intermediary)
        classes_written += 1
        for kind, official_name, mojmap_descriptor, mojmap_name in sorted(
                proguard_members[official], key=lambda row: (row[3], row[2])):
            intermediary_name = member_index.get((mojmap, mojmap_name, mojmap_descriptor))
            if intermediary_name is None:
                members_absent += 1
                continue
            descriptor = convert_descriptor(mojmap_descriptor, mojmap_to_official)
            lines.append("\t" + kind + "\t" + descriptor + "\t" + official_name
                         + "\t" + mojmap_name + "\t" + intermediary_name)
            if kind == "m":
                methods += 1
            else:
                fields += 1

    payload = ("\n".join(lines) + "\n").encode("utf-8")
    digest = hashlib.sha256(payload).hexdigest()
    args.out_dir.mkdir(parents=True, exist_ok=True)
    table = args.out_dir / ("official-mojmap-intermediary-" + digest[:8] + ".tiny")
    table.write_bytes(payload)
    properties = table.with_suffix(".properties")
    properties.write_text("\n".join([
        "# official -> mojmap -> intermediary（" + args.version + " 客户端）：三列，成员行也在里面。",
        "format=tiny-2",
        "from=official",
        "middle=mojmap",
        "to=intermediary",
        "version=" + args.version,
        "source.proguard=" + args.proguard.name,
        "source.proguard.sha256=" + hashlib.sha256(args.proguard.read_bytes()).hexdigest(),
        "source.mojmap-intermediary=" + args.mojmap_intermediary.name,
        "source.mojmap-intermediary.sha256="
        + hashlib.sha256(args.mojmap_intermediary.read_bytes()).hexdigest(),
        "composed.classes=" + str(classes_written),
        "composed.classes.intermediary.absent=" + str(classes_absent),
        "composed.methods=" + str(methods),
        "composed.fields=" + str(fields),
        "composed.members.intermediary.absent=" + str(members_absent),
        "composed.sha256=" + digest,
        "composed.bytes=" + str(len(payload)),
        "generator=" + GENERATOR,
        "generator.sha256=" + hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),
        "",
    ]), encoding="utf-8", newline="\n")
    print("wrote " + str(table))
    print("composed.classes=" + str(classes_written) + " methods=" + str(methods)
          + " fields=" + str(fields) + " absent(members)=" + str(members_absent)
          + " sha256=" + digest)
    return 0


if __name__ == "__main__":
    sys.exit(main())
