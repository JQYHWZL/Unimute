#!/usr/bin/env python3
"""合成某一版的三张 tiny v2 映射表（`mojmap→intermediary` / `mojmap→srg` / `srg→intermediary`）。

与 Java 入口 `MojmapIntermediaryTableMain` / `MojmapSrgTableMain` / `SrgIntermediaryTableMain`
同口径（它们读的也是这三份上游输入），但只用标准库、不需要 JDK：老版本线补映射时不必为了
生成数据去起构建。

三张表各自的输入与 join 键：

* `mojmap→intermediary`：`--proguard`（官方映射，obf→mojmap） + `--intermediary-tiny`
  （Fabric `mappings/mappings.tiny`，official→intermediary）。join 在**官方混淆名**上做一次，
  成员行的描述符按 proguard 类表翻成 mojmap 写法。
* `mojmap→srg`：`--proguard` + `--srg-tsrg`（MCP `config/joined.tsrg`，tsrg2，obf→srg）。
  方法按 `(owner, name, obf 描述符)` 精确匹配；字段按 `owner|name` 匹配（tsrg 不带字段描述符）。
* `srg→intermediary`：`--srg-tsrg` + `--intermediary-tiny`。join 规则是
  「同一个 obf 名在两侧都唯一才收」；方法另用描述符做键。成员行描述符是 **srg** 那一份。

每张产物旁边写一份 `.properties` 自述（输入 sha256、行数、跳过计数），文件名按内容 sha8 寻址。
不写本机绝对路径。

用法：
    python tools/version-table/compose-version-maps.py --version 1.19.2 \\
        --proguard <client-mappings.txt> --intermediary-tiny <mappings.tiny> \\
        --srg-tsrg <joined.tsrg> --out-dir libs/version-tables/1.19.2/maps
"""

from __future__ import annotations

import argparse
import hashlib
import re
from pathlib import Path

TINY_HEADER = "tiny\t2\t0\t"
DESC_CLASS = re.compile(r"L([^;<>]+);")


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: Path) -> str:
    return sha256_bytes(path.read_bytes())


def remap_desc(desc: str, classmap: dict[str, str]) -> str:
    return DESC_CLASS.sub(lambda m: "L" + classmap.get(m.group(1), m.group(1)) + ";", desc)


def translate_descriptor(desc: str, obf_to_srg: dict[str, str]):
    """obf 描述符 → srg 描述符；有任何一个类名在 srg 类表里查不到就返回 None（不猜）。"""
    missing = []

    def repl(match):
        name = match.group(1)
        target = obf_to_srg.get(name)
        if target is None:
            missing.append(name)
            return match.group(0)
        return "L" + target + ";"

    out = DESC_CLASS.sub(repl, desc)
    return None if missing else out


# ---------------------------------------------------------------- input parsers


def read_proguard(path: Path):
    """Mojang 官方 ProGuard 映射。返回 (classmap, methodmap, fieldmap)，键都在混淆命名空间。"""
    primitives = {"void": "V", "boolean": "Z", "byte": "B", "short": "S", "char": "C",
                  "int": "I", "long": "J", "float": "F", "double": "D"}
    line_numbers = re.compile(r"^\d+:\d+:")
    named_to_obf: dict[str, str] = {}
    blocks = []
    current = None
    for raw in path.read_text(encoding="utf-8", errors="replace").splitlines():
        line = raw.rstrip("\n")
        if not line.strip() or line.startswith("#"):
            continue
        if not line[:1].isspace():
            left, arrow, right = line.partition(" -> ")
            if not arrow:
                raise SystemExit("%s: 类行没有「->」：%r" % (path, line))
            named, obf = left.strip(), right.strip().rstrip(":")
            named_to_obf[named] = obf.replace(".", "/")
            current = []
            blocks.append((named, current))
            continue
        if current is None:
            raise SystemExit("%s: 成员行出现在任何类行之前：%r" % (path, line))
        current.append(line.strip())

    def descriptor_of(java_type: str) -> str:
        dimensions = 0
        while java_type.endswith("[]"):
            java_type = java_type[:-2]
            dimensions += 1
        primitive = primitives.get(java_type)
        if primitive is not None:
            base = primitive
        else:
            base = "L" + named_to_obf.get(java_type, java_type.replace(".", "/")) + ";"
        return "[" * dimensions + base

    classmap: dict[str, str] = {}
    methodmap: dict[tuple[str, str, str], str] = {}
    fieldmap: dict[tuple[str, str, str], str] = {}
    for named, members in blocks:
        obf_owner = named_to_obf[named]
        classmap[obf_owner] = named.replace(".", "/")
        for member in members:
            body = line_numbers.sub("", member)
            left, arrow, obf_name = body.partition(" -> ")
            if not arrow:
                continue
            obf_name = obf_name.strip()
            if not obf_name:
                continue
            if "(" in left:
                head, _, params = left.partition("(")
                arguments = params.rsplit(")", 1)[0]
                pieces = head.rsplit(" ", 1)
                if len(pieces) != 2:
                    raise SystemExit("%s: 方法行少了名字：%r" % (path, body))
                return_type = pieces[0].strip()
                named_name = pieces[1].strip()
                arg_types = [piece.strip() for piece in arguments.split(",") if piece.strip()]
                descriptor = "(" + "".join(descriptor_of(arg) for arg in arg_types) + ")" + descriptor_of(return_type)
                methodmap[(obf_owner, obf_name, descriptor)] = named_name
            else:
                field_type, _, named_name = left.rpartition(" ")
                if not field_type.strip():
                    raise SystemExit("%s: 字段行少了类型：%r" % (path, body))
                fieldmap[(obf_owner, obf_name, descriptor_of(field_type.strip()))] = named_name.strip()
    return classmap, methodmap, fieldmap


def read_tiny_v2(path: Path):
    """Fabric intermediary 的 tiny v2。返回 (classmap, methodmap, fieldmap)。"""
    classmap: dict[str, str] = {}
    methodmap: dict[tuple[str, str, str], str] = {}
    fieldmap: dict[tuple[str, str, str], str] = {}
    head = None
    current = None
    with path.open("r", encoding="utf-8") as handle:
        for raw in handle:
            line = raw.rstrip("\n")
            if not line:
                continue
            if head is None:
                head = line.split("\t")
                if head[:2] != ["tiny", "2"]:
                    raise SystemExit("%s: 不是 tiny v2（头行 %r）" % (path, head))
                continue
            if line.startswith("#"):
                continue
            indent = len(line) - len(line.lstrip("\t"))
            parts = line.lstrip("\t").split("\t")
            if indent == 0:
                if parts[0] == "c":
                    current = parts[1]
                    classmap[parts[1]] = parts[2] if len(parts) > 2 and parts[2] else parts[1]
            else:
                if current is None or len(parts) < 4:
                    continue
                target = parts[3] if len(parts) > 3 and parts[3] else None
                if target is None:
                    continue
                if parts[0] == "m":
                    methodmap[(current, parts[2], parts[1])] = target
                elif parts[0] == "f":
                    fieldmap[(current, parts[2], parts[1])] = target
    if head is None:
        raise SystemExit("%s: 空文件" % path)
    return classmap, methodmap, fieldmap


def read_tsrg2(path: Path):
    """MCP joined.tsrg（tsrg2 或 tsrg1）。返回 (classmap, methodmap, fieldmap)。

    classmap: obf → 目标类名；methodmap: (obf owner, obf name, obf desc) → 目标名；
    fieldmap: (obf owner, obf name, '') → 目标名（tsrg 不带字段描述符）。

    tsrg1（1.16.5 及更早的 `joined.tsrg`：无头行、类行 `obf 目标`、成员行 `名 描述符 srg名` /
    `名 srg名`）与 tsrg2（头 `tsrg2 obf srg id` + 行尾 id 列）同形于「第二列是不是以 `(` 开头」这条判据；
    两者只差一个头行与行尾多出来的一列静态 id。
    """
    classmap: dict[str, str] = {}
    methodmap: dict[tuple[str, str, str], str] = {}
    fieldmap: dict[tuple[str, str, str], str] = {}
    owner = None
    lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    if not lines:
        raise SystemExit("%s: 空文件" % path)
    is_tsrg2 = lines[0].startswith("tsrg2")
    for line in (lines[1:] if is_tsrg2 else lines):
        if not line.strip():
            continue
        if line.startswith("\t\t"):
            continue
        if not line.startswith("\t"):
            cells = line.strip().split()
            owner = cells[0]
            if len(cells) >= 2:
                classmap[owner] = cells[1]
            continue
        cells = line.strip().split()
        if owner is None:
            raise SystemExit("%s: 成员行出现在任何类行之前：%r" % (path, line))
        if len(cells) >= 2 and cells[1].startswith("("):
            if len(cells) < 3:
                raise SystemExit("%s: 方法行缺映射名：%r" % (path, line))
            methodmap[(owner, cells[0], cells[1])] = cells[2]
        elif len(cells) >= 2:
            fieldmap[(owner, cells[0], "")] = cells[1]
        else:
            raise SystemExit("%s: 成员行不成立：%r" % (path, line))
    if not classmap:
        raise SystemExit("%s: 没有任何类行" % path)
    return classmap, methodmap, fieldmap


# ---------------------------------------------------------------- compositions


def compose_mojmap_intermediary(proguard: Path, intermediary: Path, out_dir: Path) -> dict:
    proj_class, proj_method, proj_field = read_proguard(proguard)
    inter_class, inter_method, inter_field = read_tiny_v2(intermediary)

    classes: dict[str, str] = {}
    identity_classes: set[str] = set()
    table_key_by_official: dict[str, str] = {}
    for official in sorted(inter_class):
        mojmap_name = proj_class.get(official, official)
        inter_name = inter_class[official]
        if mojmap_name == inter_name:
            identity_classes.add(mojmap_name)
        classes[mojmap_name] = inter_name
        table_key_by_official[official] = mojmap_name

    members: dict[str, set[str]] = {}
    mapped = 0
    unmapped = 0
    owner_unknown = 0
    for (owner, name, desc), inter_name in sorted(inter_method.items()):
        key = table_key_by_official.get(owner)
        if key is None:
            owner_unknown += 1
            continue
        mojmap_name = proj_method.get((owner, name, desc))
        if mojmap_name is None:
            unmapped += 1
            continue
        mapped += 1
        members.setdefault(key, set()).add("m\t" + remap_desc(desc, proj_class) + "\t" + mojmap_name + "\t" + inter_name)
    for (owner, name, desc), inter_name in sorted(inter_field.items()):
        key = table_key_by_official.get(owner)
        if key is None:
            owner_unknown += 1
            continue
        mojmap_name = proj_field.get((owner, name, desc))
        if mojmap_name is None:
            unmapped += 1
            continue
        mapped += 1
        members.setdefault(key, set()).add("f\t" + remap_desc(desc, proj_class) + "\t" + mojmap_name + "\t" + inter_name)

    text = [TINY_HEADER + "mojmap\tintermediary"]
    for mojmap_name in sorted(classes):
        text.append("c\t" + mojmap_name + "\t" + classes[mojmap_name])
        for line in sorted(members.get(mojmap_name, ())):
            text.append("\t" + line)
    payload = ("\n".join(text) + "\n").encode("utf-8")
    digest = sha256_bytes(payload)
    name = "mojmap-intermediary-" + digest[:8] + ".tiny"
    out_dir.mkdir(parents=True, exist_ok=True)
    (out_dir / name).write_bytes(payload)
    member_lines = sum(len(v) for v in members.values())
    props = [
        "table=" + name,
        "table.sha256=" + digest,
        "format=tiny-v2",
        "direction=mojmap->intermediary",
        "namespaces=mojmap,intermediary",
        "member.descriptor.namespace=mojmap",
        "member.columns=mojmap-desc+mojmap-name+intermediary-name",
        "source.mojmap.name=" + proguard.name,
        "source.mojmap.sha256=" + sha256_file(proguard),
        "source.mojmap.classes=" + str(len(proj_class)),
        "source.intermediary.name=" + intermediary.name,
        "source.intermediary.sha256=" + sha256_file(intermediary),
        "source.intermediary.classes=" + str(len(inter_class)),
        "generator=tools/version-table/compose-version-maps.py",
        "table.classes=" + str(len(classes)),
        "table.classes.renamed=" + str(len(classes) - len(identity_classes)),
        "table.classes.identity=" + str(len(identity_classes)),
        "table.members.identity.classes=" + str(sum(len(members.get(n, ())) for n in identity_classes)),
        "identity.classes.names=" + ",".join(sorted(identity_classes)),
        "table.members=" + str(member_lines),
        "members.mapped=" + str(mapped),
        "members.without.mojmap.name=" + str(unmapped),
        "members.owner.not.in.table=" + str(owner_unknown),
    ]
    (out_dir / name.replace(".tiny", ".properties")).write_text("\n".join(props) + "\n", encoding="utf-8")
    return {"table": name, "classes": len(classes), "members": member_lines,
            "identity": len(identity_classes), "unmapped": unmapped, "owner_unknown": owner_unknown}


def compose_mojmap_srg(proguard: Path, tsrg: Path, out_dir: Path) -> dict:
    proj_class, proj_method, proj_field = read_proguard(proguard)
    srg_class, srg_method, srg_field = read_tsrg2(tsrg)
    # 字段在 tsrg 里不带描述符：按 owner|name 查
    srg_field_by_name = {(owner, name): target for (owner, name, _), target in srg_field.items()}

    classes: dict[str, str] = {}
    identity_classes = 0
    members: dict[str, set[str]] = {}
    cls_without_mojmap = 0
    for obf in sorted(srg_class):
        if obf not in proj_class:
            cls_without_mojmap += 1
            continue
        mojmap_name = proj_class.get(obf, obf)
        srg_name = srg_class[obf]
        if mojmap_name == srg_name:
            identity_classes += 1
        classes[mojmap_name] = srg_name

    members_without_srg = 0
    owner_unknown = 0
    joined = 0
    for (owner, name, desc), mojmap_name in sorted(proj_method.items()):
        mojmap_owner = proj_class.get(owner, owner)
        if mojmap_owner not in classes:
            owner_unknown += 1
            continue
        srg_name = srg_method.get((owner, name, desc))
        if srg_name is None:
            members_without_srg += 1
            continue
        joined += 1
        members.setdefault(mojmap_owner, set()).add(
            "m\t" + remap_desc(desc, proj_class) + "\t" + mojmap_name + "\t" + srg_name)
    for (owner, name, desc), mojmap_name in sorted(proj_field.items()):
        mojmap_owner = proj_class.get(owner, owner)
        if mojmap_owner not in classes:
            owner_unknown += 1
            continue
        srg_name = srg_field_by_name.get((owner, name))
        if srg_name is None:
            members_without_srg += 1
            continue
        joined += 1
        members.setdefault(mojmap_owner, set()).add(
            "f\t" + remap_desc(desc, proj_class) + "\t" + mojmap_name + "\t" + srg_name)

    text = [TINY_HEADER + "mojmap\tsrg"]
    for mojmap_name in sorted(classes):
        text.append("c\t" + mojmap_name + "\t" + classes[mojmap_name])
        for line in sorted(members.get(mojmap_name, ())):
            text.append("\t" + line)
    payload = ("\n".join(text) + "\n").encode("utf-8")
    digest = sha256_bytes(payload)
    name = "mojmap-srg-" + digest[:8] + ".tiny"
    out_dir.mkdir(parents=True, exist_ok=True)
    (out_dir / name).write_bytes(payload)
    method_lines = sum(1 for v in members.values() for x in v if x.startswith("m\t"))
    field_lines = sum(1 for v in members.values() for x in v if x.startswith("f\t"))
    props = [
        "table=" + name,
        "table.sha256=" + digest,
        "format=tiny-v2",
        "direction=mojmap->srg",
        "namespaces=mojmap,srg",
        "member.descriptor.namespace=mojmap",
        "member.columns=mojmap-desc+mojmap-name+srg-name",
        "source.mojmap.name=" + proguard.name,
        "source.mojmap.sha256=" + sha256_file(proguard),
        "source.mojmap.classes=" + str(len(proj_class)),
        "source.srg.name=" + tsrg.name,
        "source.srg.sha256=" + sha256_file(tsrg),
        "source.srg.classes=" + str(len(srg_class)),
        "generator=tools/version-table/compose-version-maps.py",
        "table.classes=" + str(len(classes)),
        "table.classes.identity=" + str(identity_classes),
        "table.fields=" + str(field_lines),
        "table.methods=" + str(method_lines),
        "members.joined=" + str(joined),
        "members.without.srg.name=" + str(members_without_srg),
        "members.owner.not.in.table=" + str(owner_unknown),
        "classes.without.mojmap.name=" + str(cls_without_mojmap),
    ]
    (out_dir / name.replace(".tiny", ".properties")).write_text("\n".join(props) + "\n", encoding="utf-8")
    return {"table": name, "classes": len(classes), "fields": field_lines, "methods": method_lines,
            "joined": joined, "without_srg": members_without_srg}


def compose_srg_intermediary(tsrg: Path, intermediary: Path, out_dir: Path) -> dict:
    inter_class: dict[str, str] = {}
    inter_fields: dict[str, dict[str, set[str]]] = {}
    inter_methods: dict[str, dict[str, set[str]]] = {}
    current = None
    for raw in intermediary.read_text(encoding="utf-8").splitlines():
        if raw.startswith("tiny\t"):
            continue
        if raw.startswith("c\t"):
            cells = raw.split("\t")
            current = cells[1]
            inter_class[cells[1]] = cells[2]
            continue
        if not raw.startswith("\t"):
            raise SystemExit("%s: intermediary 表里出现既不是头行、也不是 c 行、也不是成员行的内容：%r"
                             % (intermediary, raw))
        if current is None:
            raise SystemExit("%s: 成员行出现在任何 c 行之前" % intermediary)
        cells = raw.split("\t")
        if len(cells) < 5:
            raise SystemExit("%s: 成员行字段不足：%r" % (intermediary, raw))
        is_field = cells[1] == "f"
        key = cells[3] if is_field else cells[3] + "\t" + cells[2]
        bucket = inter_fields if is_field else inter_methods
        value = cells[2] + "\t" + cells[4] if is_field else cells[4]
        bucket.setdefault(current, {}).setdefault(key, set()).add(value)

    srg_class: dict[str, str] = {}
    srg_fields: dict[str, dict[str, set[str]]] = {}
    srg_methods: dict[str, dict[str, set[str]]] = {}
    owner = None
    lines = tsrg.read_text(encoding="utf-8", errors="replace").splitlines()
    if not lines:
        raise SystemExit("%s: 空文件" % tsrg)
    is_tsrg2 = lines[0].startswith("tsrg2")
    for raw in (lines[1:] if is_tsrg2 else lines):
        if not raw.strip():
            continue
        if raw.startswith("\t\t"):
            continue
        cells = raw.strip().split()
        if raw.startswith("\t"):
            if owner is None:
                raise SystemExit("%s: tsrg 成员行出现在任何类行之前：%r" % (tsrg, raw))
            if is_tsrg2:
                if len(cells) < 3:
                    continue
                srg_name = cells[-2]
                if len(cells) == 3:
                    srg_fields.setdefault(owner, {}).setdefault(cells[0], set()).add(srg_name)
                else:
                    srg_methods.setdefault(owner, {}).setdefault(cells[0] + "\t" + cells[1], set()).add(srg_name)
            else:
                if len(cells) >= 3 and cells[1].startswith("("):
                    srg_methods.setdefault(owner, {}).setdefault(cells[0] + "\t" + cells[1], set()).add(cells[2])
                elif len(cells) >= 2:
                    srg_fields.setdefault(owner, {}).setdefault(cells[0], set()).add(cells[1])
            continue
        owner = cells[0]
        if len(cells) >= 2:
            srg_class[owner] = cells[1]

    class_pairs: dict[str, str] = {}
    for obf, target in srg_class.items():
        inter = inter_class.get(obf)
        if inter is not None:
            class_pairs[target] = inter

    members: dict[str, dict[str, tuple]] = {}
    counts = {"fields": 0, "methods": 0, "desc_untranslated": 0, "ambiguous": 0,
              "classes_no_intermediary": 0, "no_intermediary_name": 0}

    for tag, srg_side, inter_side, is_field in (("f", srg_fields, inter_fields, True),
                                                ("m", srg_methods, inter_methods, False)):
        for obf_owner, entries in srg_side.items():
            srg_owner = srg_class.get(obf_owner)
            if srg_owner is None:
                counts["classes_no_intermediary"] += 1
                continue
            candidates = inter_side.get(obf_owner, {})
            for key, srg_names in entries.items():
                targets = candidates.get(key, set())
                if not targets:
                    counts["no_intermediary_name"] += len(srg_names)
                    continue
                if len(srg_names) != 1 or len(targets) != 1:
                    counts["ambiguous"] += len(srg_names)
                    continue
                if is_field:
                    obf_descriptor, inter_name = next(iter(targets)).split("\t", 1)
                else:
                    obf_descriptor = key.split("\t", 1)[1]
                    inter_name = next(iter(targets))
                srg_descriptor = translate_descriptor(obf_descriptor, srg_class)
                if srg_descriptor is None:
                    counts["desc_untranslated"] += 1
                    continue
                srg_name = next(iter(srg_names))
                line_key = tag + "\t" + srg_descriptor + "\t" + srg_name
                members.setdefault(srg_owner, {})[line_key] = (tag, srg_descriptor, srg_name, inter_name)
                counts["fields" if is_field else "methods"] += 1

    text = [TINY_HEADER + "srg\tintermediary"]
    for srg_owner in sorted(class_pairs):
        text.append("c\t" + srg_owner + "\t" + class_pairs[srg_owner])
        for line_key in sorted(members.get(srg_owner, {})):
            tag, descriptor, srg_name, inter_name = members[srg_owner][line_key]
            text.append("\t" + tag + "\t" + descriptor + "\t" + srg_name + "\t" + inter_name)
    payload = ("\n".join(text) + "\n").encode("utf-8")
    digest = sha256_bytes(payload)
    name = "srg-intermediary-" + digest[:8] + ".tiny"
    out_dir.mkdir(parents=True, exist_ok=True)
    (out_dir / name).write_bytes(payload)
    props = [
        "table=" + name,
        "table.sha256=" + digest,
        "format=tiny-v2",
        "source.srg.name=" + tsrg.name,
        "source.srg.sha256=" + sha256_file(tsrg),
        "source.intermediary.name=" + intermediary.name,
        "source.intermediary.sha256=" + sha256_file(intermediary),
        "generator=tools/version-table/compose-version-maps.py",
        "join.rule=obf-name-and-descriptor-unique-on-both-sides",
        "namespaces=srg,intermediary",
        "member.descriptor.namespace=srg",
        "member.columns=srg-desc+srg-name+intermediary-name",
        "table.classes=" + str(len(class_pairs)),
        "table.fields=" + str(counts["fields"]),
        "table.methods=" + str(counts["methods"]),
        "skipped.member.no.intermediary.name=" + str(counts["no_intermediary_name"]),
        "skipped.member.ambiguous=" + str(counts["ambiguous"]),
        "skipped.classes.no.intermediary=" + str(counts["classes_no_intermediary"]),
        "skipped.descriptor.srg-untranslated=" + str(counts["desc_untranslated"]),
    ]
    (out_dir / name.replace(".tiny", ".properties")).write_text("\n".join(props) + "\n", encoding="utf-8")
    return {"table": name, "classes": len(class_pairs), "fields": counts["fields"],
            "methods": counts["methods"], "ambiguous": counts["ambiguous"]}


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--version", required=True)
    parser.add_argument("--proguard", required=True, type=Path)
    parser.add_argument("--intermediary-tiny", required=True, type=Path)
    parser.add_argument("--srg-tsrg", required=True, type=Path)
    parser.add_argument("--out-dir", required=True, type=Path)
    args = parser.parse_args(argv)
    print(args.version, compose_mojmap_intermediary(args.proguard, args.intermediary_tiny, args.out_dir))
    print(args.version, compose_mojmap_srg(args.proguard, args.srg_tsrg, args.out_dir))
    print(args.version, compose_srg_intermediary(args.srg_tsrg, args.intermediary_tiny, args.out_dir))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
