#!/usr/bin/env python3
"""量 1.21.1 的 AT 承载面：395 条规则里，成员名翻不翻得到 intermediary，翻不过去的按三档归类。

名字这一跳走两张表：`srg -> intermediary`（Forge joined.tsrg + Fabric intermediary）
与 `mojmap -> intermediary`（官方 client.txt + intermediary）。**先判名字，再谈字节**——
反过来的话「我们表里缺这一行」会表现成「模组要的成员不存在」，账就记到模组头上了。

三档原因，**没有「其它」**：

* `our-table-missing`：这个类/成员在我们的任何一张表里都没有对应行；
* `upstream-table-missing`：名字在 mojmap 侧存在，但 intermediary 没给这个成员起名（`class_xxx` 里没有它）；
* `ambiguous-name`：同一个类里同名的候选多于一条，按名字定不了。

用法：
    at-surface.py --at <accesstransformer.cfg> [--at ...] \
        --srg-intermediary <srg-intermediary-*.tiny> \
        --mojmap-intermediary <mojmap-intermediary-*.tiny>
"""

from __future__ import annotations

import argparse
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

RULE = re.compile(r"^(public|public-f|protected|protected-f|private|private-f|default)\s+(\S+)(?:\s+(\S+))?")
MEMBER_DESCRIPTOR = re.compile(r"^(\S+)\(([^)]*)\)(\S+)$")


def load_tiny(path: Path):
    """-> (类映射 第一列->最后列, {(第一列类, 名字, 描述符): 最后列名}, {(类, 名字): [描述符…]})"""
    classes: dict[str, str] = {}
    members: dict[tuple[str, str, str], str] = {}
    by_class_name: dict[tuple[str, str], list[str]] = defaultdict(list)
    current = None
    for raw in path.read_text(encoding="utf-8", errors="replace").splitlines():
        if raw.startswith("tiny"):
            continue
        if raw.startswith("c\t"):
            parts = raw.split("\t")
            classes[parts[1]] = parts[-1]
            current = parts[1]
            continue
        if raw.startswith(("\tm", "\tf")) and current is not None:
            parts = raw.split("\t")
            descriptor, name, target = parts[2], parts[3], parts[-1]
            members[(current, name, descriptor)] = target
            by_class_name[(current, name)].append(descriptor)
    return classes, members, by_class_name


def descriptor_of(text: str | None) -> str | None:
    if not text:
        return None
    match = MEMBER_DESCRIPTOR.match(text)
    if match:
        return "(" + match.group(2) + ")" + match.group(3)
    return text if text.startswith(("(", "L", "[", "I", "J", "Z", "B", "C", "S", "F", "D", "V")) else None


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--at", action="append", required=True, type=Path)
    parser.add_argument("--mojmap-srg", required=True, type=Path)
    parser.add_argument("--srg-intermediary", required=True, type=Path)
    parser.add_argument("--mojmap-intermediary", required=True, type=Path)
    args = parser.parse_args(argv)

    # AT 里写的是「官方类名 + SRG 成员名」，所以第一跳是 mojmap→srg（拿描述符与 srg 类名），
    # 第二跳是 srg→intermediary。两跳都用同一个 load_tiny，键各自是表的第一列。
    mojmap_srg_classes, mojmap_srg_members, mojmap_srg_by_name = load_tiny(args.mojmap_srg)
    srg_classes, srg_members, srg_by_name = load_tiny(args.srg_intermediary)
    moj_classes, moj_members, moj_by_name = load_tiny(args.mojmap_intermediary)
    mojmap_srg_by_line = {}
    for (owner, name, descriptor), srg_name in mojmap_srg_members.items():
        mojmap_srg_by_line[(owner, srg_name, descriptor)] = name

    total = class_rules = member_rules = resolved = 0
    srg_named = srg_named_resolved = 0
    reasons = Counter()
    examples: dict[str, list[str]] = defaultdict(list)
    for path in args.at:
        for raw in path.read_text(encoding="utf-8", errors="replace").splitlines():
            line = raw.split("#", 1)[0].strip()
            if not line:
                continue
            match = RULE.match(line)
            if not match:
                reasons["malformed"] += 1
                total += 1
                continue
            total += 1
            dotted, member = match.group(2), match.group(3)
            owner = dotted.replace(".", "/")
            if member is None:
                class_rules += 1
                if owner in srg_classes or owner in moj_classes:
                    resolved += 1
                else:
                    reasons["our-table-missing"] += 1
                    examples["our-table-missing"].append(line)
                continue
            member_rules += 1
            descriptor = descriptor_of(member)
            name = member.split("(", 1)[0] if "(" in member else member
            is_srg_named = bool(re.fullmatch(r"(?:[fm]_\d+_|func_\d+_[a-zA-Z]|field_\d+_[a-zA-Z])", name))
            if is_srg_named:
                srg_named += 1
            if name in ("<init>", "<clinit>"):
                # 构造器与静态初始化块不参与重命名：AT 写的是它，intermediary 里也还是这个名字。
                # 我们的解析器本来就把它当 identity（见 docs/at-patch-surface-1.21.1.md 第 2 条），
                # 这里自己再判一次就会把「能承载」记成「表缺行」。
                resolved += 1
                continue

            # 第一跳：官方类名 + AT 里的名字 → mojmap→srg 表里的那一行（拿到描述符与 srg 类名）。
            candidates = [key for key in mojmap_srg_by_line
                          if key[0] == owner and key[1] == name]
            if not candidates:
                # 也可能 AT 直接写 mojmap 名（未混淆类）：那就走 mojmap→intermediary。
                direct = moj_by_name.get((owner, name), [])
                if len(direct) == 1 and (owner, name, direct[0]) in moj_members:
                    resolved += 1
                    if is_srg_named:
                        srg_named_resolved += 1
                    continue
                reasons["our-table-missing"] += 1
                examples["our-table-missing"].append(line)
                continue
            if len({key[2] for key in candidates}) > 1 and descriptor is not None:
                narrowed = [key for key in candidates if key[2] == descriptor]
                if len(narrowed) == 1:
                    candidates = narrowed
            if len(candidates) > 1:
                reasons["ambiguous-name"] += 1
                examples["ambiguous-name"].append(line)
                continue
            first = candidates[0]
            srg_class = mojmap_srg_classes.get(owner)
            if srg_class is None:
                reasons["our-table-missing"] += 1
                examples["our-table-missing"].append(line)
                continue
            # AT 的字段行常常不写描述符，所以先按（类、名字、描述符）精确找，找不到再按（类、名字）找：
            # 名字在 srg→intermediary 里出现过，就算翻得到——描述符只是用来在同名重载里选，不是存在性判据。
            if (srg_class, first[1], first[2]) in srg_members or any(
                    member[0] == srg_class and member[1] == first[1] for member in srg_members):
                resolved += 1
                if is_srg_named:
                    srg_named_resolved += 1
                continue
            # 第二跳没有：Fabric intermediary 没给这个成员起名（它是未登记成员，不是我们表缺行）。
            reasons["upstream-table-missing"] += 1
            examples["upstream-table-missing"].append(line)

    print("AT_TOTAL " + str(total))
    print("AT_CLASS_RULES " + str(class_rules))
    print("AT_MEMBER_RULES " + str(member_rules))
    print("AT_RESOLVED " + str(resolved))
    print("AT_SRG_NAMED " + str(srg_named))
    print("AT_SRG_NAMED_RESOLVED " + str(srg_named_resolved))
    for reason, count in sorted(reasons.items()):
        print("AT_REASON " + reason + "=" + str(count))
        for sample in examples.get(reason, [])[:5]:
            print("AT_EXAMPLE " + reason + " :: " + sample)
    return 0


if __name__ == "__main__":
    sys.exit(main())
