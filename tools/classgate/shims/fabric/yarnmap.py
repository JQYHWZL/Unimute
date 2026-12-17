#!/usr/bin/env python3
"""yarn(named) → intermediary 的**只读查表**脚本：给类名/成员名，出 intermediary 名。

## 为什么需要它

上游 Fabric 源码用的是 **yarn** 名（`net.minecraft.util.math.Direction`），我们垫片树编译用的是
**intermediary**（`class_2350`）。仓库原有映射只有 `mojmap→intermediary`，**没有 yarn**。
手译 44 个 Indigo 类、上千行，凭记忆查表必错，而错的形态是「编译过、运行期 `NoSuchMethodError`」——最难查。

判据来源（可复算）：yarn 的 `mappings/mappings.tiny`，首行原文是

    tiny	2	0	intermediary	named

即 **named ↔ intermediary 直接成对**，类与成员（含描述符）都在同一张表里，不需要官方名中转。

## 用法（只读，不写仓库任何文件）

    # 自证：三条已知对子必须全部命中，否则不许用它出结论
    python tools/classgate/shims/fabric/yarnmap.py --yarn <yarn-<ver>-v2.jar> --selfcheck

    # 类名：yarn 内部名 → intermediary 内部名
    python tools/classgate/shims/fabric/yarnmap.py --yarn <jar> --class net/minecraft/util/math/Direction

    # 成员：给 yarn 的 (owner, 名字, yarn 描述符)，出 (intermediary 名字, intermediary 描述符)
    python tools/classgate/shims/fabric/yarnmap.py --yarn <jar> \
        --member net/minecraft/util/math/Direction getOpposite '()Lnet/minecraft/util/math/Direction;'

    # 把一段源码里的 yarn 类名批量列出来（给手译做清单，不改文件）
    python tools/classgate/shims/fabric/yarnmap.py --yarn <jar> --scan <某个 .java>
"""

from __future__ import annotations

import argparse
import io
import os
import re
import sys
import zipfile

ENTRY = "mappings/mappings.tiny"
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.abspath(os.path.join(HERE, "..", "..")))

# 自证用的三条已知对子（本仓库里已有独立证据的类）：
#   Direction        → class_2350：`libs/shim-upstream-surface-*.tsv.gz` 里
#                      `QuadView#cullFace ()Lnet/minecraft/class_2350;` 与上游 `Direction` 同位置
#   BlockPos         → class_2338：同上，`BlockRenderInfo` 一类以它为参数
#   BlockState       → class_2680：同上
SELFCHECK_MEMBERS = [
    # 三条成员对子：查出来的 intermediary 名 + 描述符必须能在宿主 jar 里找到同名字+同描述符
    ("net/minecraft/util/math/Direction", "getOpposite", "()Lnet/minecraft/util/math/Direction;"),
    ("net/minecraft/util/math/Direction", "getAxis", "()Lnet/minecraft/util/math/Direction$Axis;"),
    ("net/minecraft/util/math/BlockPos", "offset", "(Lnet/minecraft/util/math/Direction;)Lnet/minecraft/util/math/BlockPos;"),
]

SELFCHECK_CLASSES = [
    ("net/minecraft/util/math/Direction", "net/minecraft/class_2350"),
    ("net/minecraft/util/math/BlockPos", "net/minecraft/class_2338"),
    ("net/minecraft/block/BlockState", "net/minecraft/class_2680"),
]


class Mappings:
    def __init__(self) -> None:
        self.classes: dict[str, str] = {}                 # yarn 内部名 → intermediary
        self.members: dict[tuple[str, str, str], tuple[str, str]] = {}   # (yarn owner, 名, yarn desc) → (名, intermediary desc)
        self.from_ns = ""
        self.to_ns = ""

    # ---- 描述符改名：把 yarn 描述符里的每个 L…; 换成 intermediary ----
    def remap_descriptor(self, descriptor: str) -> str:
        def swap(match: re.Match) -> str:
            name = match.group(1)
            return "L" + self.classes.get(name, name) + ";"

        return re.sub(r"L([A-Za-z0-9_/$]+);", swap, descriptor)


def load(jar_path: str) -> Mappings:
    mappings = Mappings()
    with zipfile.ZipFile(jar_path) as archive:
        text = archive.read(ENTRY).decode("utf-8")

    lines = text.split("\n")
    header = lines[0].split("\t")
    if header[0] != "tiny":
        raise SystemExit("不是 tiny v2 表：首行是 %r" % (lines[0][:60],))
    namespaces = header[3:]
    if "named" not in namespaces or "intermediary" not in namespaces:
        raise SystemExit("表里没有 named/intermediary 两栏：%r" % (namespaces,))
    named_at = namespaces.index("named")
    inter_at = namespaces.index("intermediary")
    mappings.from_ns, mappings.to_ns = "named", "intermediary"

    current_yarn_owner = None
    for line in lines[1:]:
        if not line or line.startswith("c\t"):
            if line.startswith("c\t"):
                parts = line.split("\t")
                columns = parts[1:]
                if len(columns) <= max(named_at, inter_at):
                    current_yarn_owner = None
                    continue
                yarn_name, inter_name = columns[named_at], columns[inter_at]
                if yarn_name and inter_name:
                    mappings.classes[yarn_name] = inter_name
                current_yarn_owner = yarn_name or None
            continue
        if line.startswith("\t") and current_yarn_owner:
            parts = line[1:].split("\t")
            kind = parts[0]
            if kind not in ("m", "f"):
                continue
            # 行格式：<kind>	<desc>	<ns0>	<ns1>…；parts[0]=kind, parts[1]=desc，之后按命名空间顺序
            if len(parts) <= 2 + max(named_at, inter_at):
                continue
            descriptor = parts[1]
            yarn_member, inter_member = parts[2 + named_at], parts[2 + inter_at]
            if yarn_member and inter_member:
                # **描述符按第一栏（intermediary）写**——tiny v2 的约定，所以这里存的就是它
                mappings.members[(current_yarn_owner, yarn_member, descriptor)] = (inter_member, descriptor)
    return mappings


def host_declares(host_jar: str, inter_owner: str, member: str, descriptor: str) -> bool:
    """宿主 jar 里 inter_owner 是否声明了 (member, descriptor)：成员对子的独立核对。"""
    import classfile

    with zipfile.ZipFile(host_jar) as archive:
        entry = inter_owner + ".class"
        if entry not in archive.namelist():
            return False
        info = classfile.parse(archive.read(entry))
    for each in list(info.methods) + list(info.fields):
        if each.name == member and each.descriptor == descriptor:
            return True
    return False


def selfcheck(mappings: Mappings, host_jar: str) -> int:
    bad = 0
    for yarn_name, expected in SELFCHECK_CLASSES:
        got = mappings.classes.get(yarn_name)
        ok = got == expected
        print("SELFCHECK class %-40s -> %-22s expected=%-22s %s"
              % (yarn_name, got, expected, "OK" if ok else "MISMATCH"))
        bad += 0 if ok else 1
    for owner, name, descriptor in SELFCHECK_MEMBERS:
        descriptor_inter = mappings.remap_descriptor(descriptor)
        hit = mappings.members.get((owner, name, descriptor_inter))
        ok = hit is not None and (host_jar == "" or host_declares(
            host_jar, mappings.classes[owner], hit[0], hit[1]))
        print("SELFCHECK member %-42s %s -> %-14s %s" % (
            owner + "#" + name, "查表" + ("+" + "宿主核对" if host_jar else ""),
            hit[0] if hit else "<未取到>", "OK" if ok else "MISMATCH"))
        bad += 0 if ok else 1
    print("SELFCHECK summary classes=%d members=%d failed=%d" % (len(mappings.classes), len(mappings.members), bad))
    return 0 if bad == 0 else 1


def scan_file(mappings: Mappings, path: str) -> int:
    text = io.open(path, encoding="utf-8").read()
    found = sorted({name for name in re.findall(r"net\.minecraft\.[A-Za-z0-9_.]+", text)})
    for dotted in found:
        internal = dotted.replace(".", "/")
        print("%-60s %s" % (dotted, mappings.classes.get(internal, "<未取到>")))
    return 0


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="yarn → intermediary 只读查表")
    parser.add_argument("--yarn", required=True, help="yarn-<ver>-v2.jar（内含 mappings/mappings.tiny）")
    parser.add_argument("--class", dest="klass", default="")
    parser.add_argument("--member", nargs=3, metavar=("OWNER", "NAME", "DESCRIPTOR"), default=None)
    parser.add_argument("--scan", default="")
    parser.add_argument("--selfcheck", action="store_true")
    parser.add_argument("--host", default="", help="自证用：宿主 intermediary jar（成员对子要能在它里面找到）")
    args = parser.parse_args(argv)

    if not os.path.isfile(args.yarn):
        print("输入不可用：%s 不是文件——不许在输入不齐时给结论" % args.yarn, file=sys.stderr)
        return 3
    mappings = load(args.yarn)

    if args.selfcheck:
        return selfcheck(mappings, args.host)
    if args.klass:
        # 嵌套类：表里内部名是 `Outer$Inner`，源码写的是 `Outer.Inner`。
        # 从最右侧开始把连续的点逐个换成 $（原始名先试，逐层外扩），命中即止。
        pieces = args.klass.split(".")
        candidates = []
        for cut in range(len(pieces), 0, -1):
            candidates.append(".".join(pieces[:cut]) + ("$" + "$".join(pieces[cut:]) if cut < len(pieces) else ""))
        seen = set()
        for candidate in candidates:
            internal = candidate.replace(".", "/")
            if internal in seen:
                continue
            seen.add(internal)
            if internal in mappings.classes:
                print(mappings.classes[internal])
                return 0
        print("<未取到>")
        return 1
    if args.member:
        owner, name, descriptor = args.member
        owner_internal = owner.replace(".", "/")
        # 调用方给的是 yarn 描述符；表里的描述符按第一栏（intermediary）写，所以先换再用
        descriptor_inter = mappings.remap_descriptor(descriptor)
        hit = mappings.members.get((owner_internal, name, descriptor_inter))
        if hit is None:
            # 这张表只列**该类自己声明**的成员；继承来的成员必须换到声明类去查（例如 BlockPos#getX 声明在 Vec3i）
            print("<未取到>（本表只列该类自己声明的成员；若为继承成员，请改查声明类）")
            return 1
        member, stored_descriptor = hit
        print("%s\t%s" % (member, stored_descriptor))
        return 0
    if args.scan:
        return scan_file(mappings, args.scan)
    parser.print_help()
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
