#!/usr/bin/env python3
"""同 fully-qualified 类名的多份副本：**等价判据**下的三档判定。

为什么要有它：iris / oculus 会把自己用到的 fabric-api 模块（`fabric/api/event/*`、`fabric/impl/base/*`、
`fabric/mixin/client/keybinding/*`）打进制品里。于是同一个类名在不同制品里各有一份——**现在没有任何判据，
两份不同的副本谁胜出是随机的**。仓库的规矩是：代码一样 → 只加载一份 + API 双持；代码不一样 → 真冲突，交给玩家选。

## 等价判据（这就是「一样」的定义）

两份字节**不逐字节比**，而是比归一化后的结构：
* 丢掉 `LineNumberTable`、`LocalVariableTable`、`SourceFile`、`SourceDebugExtension`、`Deprecated` 一类调试/元信息；
* 丢掉栈映射帧（`StackMapTable`）——它的偏移随重编号变化，是**推导结果**不是语义；
* 常量池**按内容**归一化（不按索引顺序），指令里的 `#3` 一律换成它指向的东西的内容；
* 分支目标写成「第几条指令」而不是字节偏移；`tableswitch`/`lookupswitch` 的跳转表按键排序后再写。
其余全部保留：类/字段/方法的 access、名字、描述符、签名、注解、异常表类型、每条指令的 opcode 与操作数。

## 三档

| 档 | 含义 | 处置 |
| --- | --- | --- |
| `ONLY_ONE` | 只有一份 | 无需处理 |
| `SAME_CODE` | 多份，归一化后指纹相同 | 只加载一份 + API 双持 |
| `DIFF_CODE` | 多份，指纹不同 | 真冲突：带两个来源，交给玩家选 |
| `UNVERIFIED` | 组的任一份解析不出（未知 opcode / 未知属性 / 读不开） | **不给数**，先查解析器 |

用法：
    python tools/classgate/shims/fabric/dupes/dupclass.py --artifact <jar> [--artifact <jar> …] --out <tsv>
"""

from __future__ import annotations

import argparse
import hashlib
import io
import json
import os
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
CLASSGATE = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
sys.path.insert(0, CLASSGATE)

import classfile  # noqa: E402

# 操作数长度表（JVM 规范第 6 章）。variable 用负数标记：-2 = tableswitch，-4 = lookupswitch，-5 = wide
LENGTHS = {}


def _fill(start: int, end: int, length: int) -> None:
    for opcode in range(start, end + 1):
        LENGTHS[opcode] = length


_fill(0x00, 0x0F, 1)
_fill(0x10, 0x10, 2)
_fill(0x11, 0x11, 3)
_fill(0x12, 0x12, 2)
_fill(0x13, 0x14, 3)
_fill(0x15, 0x19, 2)
_fill(0x1A, 0x35, 1)
_fill(0x36, 0x3A, 2)
_fill(0x3B, 0x83, 1)
_fill(0x84, 0x84, 3)
_fill(0x85, 0x98, 1)
_fill(0x99, 0xA8, 3)
_fill(0xA9, 0xA9, 2)
_fill(0xAA, 0xAA, -2)
_fill(0xAB, 0xAB, -4)
_fill(0xAC, 0xB1, 1)
_fill(0xB2, 0xB8, 3)
_fill(0xB9, 0xBA, 5)
_fill(0xBB, 0xBB, 3)
_fill(0xBC, 0xBC, 2)
_fill(0xBD, 0xBD, 3)
_fill(0xBE, 0xBF, 1)
_fill(0xC0, 0xC1, 3)
_fill(0xC2, 0xC3, 1)
_fill(0xC4, 0xC4, -5)
_fill(0xC5, 0xC5, 4)
_fill(0xC6, 0xC7, 3)
_fill(0xC8, 0xC9, 5)
_fill(0xCA, 0xCA, 1)
_fill(0xFE, 0xFF, 1)

CP_UTF8, CP_INT, CP_FLOAT, CP_LONG, CP_DOUBLE = 1, 3, 4, 5, 6
CP_CLASS, CP_STRING, CP_FIELDREF, CP_METHODREF, CP_IFACEREF, CP_NAMEANDTYPE = 7, 8, 9, 10, 11, 12
CP_METHODHANDLE, CP_METHODTYPE, CP_DYNAMIC, CP_INVOKEDYNAMIC, CP_MODULE, CP_PACKAGE = 15, 16, 17, 18, 19, 20

SKIP_ATTRIBUTES = {"LineNumberTable", "LocalVariableTable", "LocalVariableTypeTable", "SourceFile",
                   "SourceDebugExtension", "Deprecated", "StackMapTable", "Synthetic", "MethodParameters"}


class Unparsed(Exception):
    """解析不了就抛，由调用方记 UNVERIFIED——**绝不猜一个指纹出来**。"""


class Reader:
    def __init__(self, data: bytes) -> None:
        self.data = data
        self.pos = 0

    def u1(self) -> int:
        value = self.data[self.pos]
        self.pos += 1
        return value

    def u2(self) -> int:
        value = (self.data[self.pos] << 8) | self.data[self.pos + 1]
        self.pos += 2
        return value

    def u4(self) -> int:
        value = int.from_bytes(self.data[self.pos:self.pos + 4], "big")
        self.pos += 4
        return value

    def take(self, count: int) -> bytes:
        value = self.data[self.pos:self.pos + count]
        if len(value) != count:
            raise Unparsed("数据在偏移 %d 处提前结束" % self.pos)
        self.pos += count
        return value

    def skip(self, count: int) -> None:
        self.take(count)


def parse_pool(reader: Reader) -> list:
    count = reader.u2()
    pool: list = [None] * count
    index = 1
    while index < count:
        tag = reader.u1()
        if tag == CP_UTF8:
            pool[index] = ("utf8", reader.take(reader.u2()).decode("utf-8", "replace"))
        elif tag == CP_INT:
            pool[index] = ("int", reader.u4())
        elif tag == CP_FLOAT:
            pool[index] = ("float", reader.u4())
        elif tag == CP_LONG:
            pool[index] = ("long", (reader.u4(), reader.u4()))
            index += 1
        elif tag == CP_DOUBLE:
            pool[index] = ("double", (reader.u4(), reader.u4()))
            index += 1
        elif tag in (CP_CLASS, CP_STRING, CP_METHODTYPE, CP_MODULE, CP_PACKAGE):
            pool[index] = (tag, reader.u2())
        elif tag in (CP_FIELDREF, CP_METHODREF, CP_IFACEREF, CP_NAMEANDTYPE, CP_DYNAMIC, CP_INVOKEDYNAMIC):
            pool[index] = (tag, reader.u2(), reader.u2())
        elif tag == CP_METHODHANDLE:
            pool[index] = (tag, reader.u1(), reader.u2())
        else:
            raise Unparsed("未知常量池 tag %d（索引 %d）" % (tag, index))
        index += 1
    return pool


def canon_pool_entry(pool: list, index: int, depth: int = 0) -> object:
    if depth > 8:
        raise Unparsed("常量池引用嵌套过深（可能是环）")
    entry = pool[index]
    if entry is None:
        raise Unparsed("常量池索引 %d 是空的" % index)
    tag = entry[0]
    if tag == "utf8":
        return ("utf8", entry[1])
    if tag in ("int", "float", "long", "double"):
        return entry
    if tag in (CP_CLASS, CP_STRING, CP_METHODTYPE, CP_MODULE, CP_PACKAGE):
        return ("tag%d" % tag, canon_pool_entry(pool, entry[1], depth + 1))
    if tag in (CP_FIELDREF, CP_METHODREF, CP_IFACEREF, CP_NAMEANDTYPE):
        return ("tag%d" % tag,
                canon_pool_entry(pool, entry[1], depth + 1),
                canon_pool_entry(pool, entry[2], depth + 1))
    if tag in (CP_DYNAMIC, CP_INVOKEDYNAMIC):
        return ("tag%d" % tag, entry[1], canon_pool_entry(pool, entry[2], depth + 1))
    if tag == CP_METHODHANDLE:
        return ("tag%d" % tag, entry[1], canon_pool_entry(pool, entry[2], depth + 1))
    raise Unparsed("未知常量池 tag %r" % (tag,))


def decode_code(pool: list, code: bytes) -> list[tuple]:
    """把指令流归一化成 [(opcode, 操作数…)]；跳转目标写成「第几条指令」。"""
    starts: list[int] = []
    offset = 0
    while offset < len(code):
        starts.append(offset)
        opcode = code[offset]
        if opcode not in LENGTHS:
            raise Unparsed("未知 opcode 0x%02x（偏移 %d）" % (opcode, offset))
        length = LENGTHS[opcode]
        if length > 0:
            offset += length
        elif length == -2:
            pad = (4 - (offset + 1) % 4) % 4
            base = offset + 1 + pad
            low = int.from_bytes(code[base + 4:base + 8], "big", signed=True)
            high = int.from_bytes(code[base + 8:base + 12], "big", signed=True)
            offset = base + 12 + 4 * (high - low + 1)
        elif length == -4:
            pad = (4 - (offset + 1) % 4) % 4
            base = offset + 1 + pad
            pairs = int.from_bytes(code[base + 4:base + 8], "big", signed=True)
            offset = base + 8 + 8 * pairs
        elif length == -5:
            offset += 6 if code[offset + 1] == 0x84 else 4
        if offset > len(code):
            raise Unparsed("指令流越界（偏移 %d）" % offset)

    position = {start: order for order, start in enumerate(starts)}
    instructions: list[tuple] = []
    order = 0
    while order < len(starts):
        offset = starts[order]
        opcode = code[offset]
        length = LENGTHS[opcode]
        if length > 0:
            operands = code[offset + 1:offset + length]
            if 0x99 <= opcode <= 0xA8 or opcode in (0xC6, 0xC7):
                delta = int.from_bytes(operands, "big", signed=True)
                target = offset + delta
                if target not in position:
                    raise Unparsed("分支目标 %d 不在指令边界上" % target)
                instructions.append((opcode, ("goto", position[target])))
            elif opcode in (0xC8, 0xC9):
                delta = int.from_bytes(operands, "big", signed=True)
                target = offset + delta
                if target not in position:
                    raise Unparsed("宽分支目标 %d 不在指令边界上" % target)
                instructions.append((opcode, ("goto", position[target])))
            elif opcode in (0xB9, 0xBA, 0xC5):
                # invokeinterface / invokedynamic / multianewarray 的操作数是「u2 常量池索引 + 别的字节」，
                # 整段按大端读会得到一个天文数字索引（第一版就这么把 1549 个类判成解析失败）
                index = int.from_bytes(operands[:2], "big")
                instructions.append((opcode, canon_pool_entry(pool, index), tuple(operands[2:])))
            elif 0xB2 <= opcode <= 0xB8 or opcode in (0x12, 0x13, 0x14, 0xBB, 0xBD, 0xC0, 0xC1):
                index = int.from_bytes(operands, "big")
                instructions.append((opcode, canon_pool_entry(pool, index)))
            else:
                instructions.append((opcode, tuple(operands)))
        elif length == -2:
            pad = (4 - (offset + 1) % 4) % 4
            base = offset + 1 + pad
            default = int.from_bytes(code[base:base + 4], "big", signed=True)
            low = int.from_bytes(code[base + 4:base + 8], "big", signed=True)
            high = int.from_bytes(code[base + 8:base + 12], "big", signed=True)
            table = []
            cursor = base + 12
            for key in range(low, high + 1):
                delta = int.from_bytes(code[cursor:cursor + 4], "big", signed=True)
                cursor += 4
                target = offset + delta
                if target not in position:
                    raise Unparsed("switch 目标 %d 不在指令边界上" % target)
                table.append((key, position[target]))
            default_target = offset + default
            if default_target not in position:
                raise Unparsed("switch default 目标不在指令边界上")
            instructions.append((opcode, ("tables", position[default_target], tuple(table))))
        elif length == -4:
            pad = (4 - (offset + 1) % 4) % 4
            base = offset + 1 + pad
            default = int.from_bytes(code[base:base + 4], "big", signed=True)
            pairs = int.from_bytes(code[base + 4:base + 8], "big", signed=True)
            table = []
            cursor = base + 8
            for _ in range(pairs):
                key = int.from_bytes(code[cursor:cursor + 4], "big", signed=True)
                delta = int.from_bytes(code[cursor + 4:cursor + 8], "big", signed=True)
                cursor += 8
                target = offset + delta
                if target not in position:
                    raise Unparsed("lookupswitch 目标 %d 不在指令边界上" % target)
                table.append((key, position[target]))
            default_target = offset + default
            if default_target not in position:
                raise Unparsed("lookupswitch default 目标不在指令边界上")
            instructions.append((opcode, ("lookup", position[default_target], tuple(sorted(table)))))
        elif length == -5:
            opcode2 = code[offset + 1]
            if opcode2 == 0x84:
                instructions.append((opcode, (opcode2, code[offset + 2], code[offset + 3], code[offset + 4],
                                              code[offset + 5], code[offset + 6])))
            else:
                instructions.append((opcode, (opcode2, int.from_bytes(code[offset + 2:offset + 4], "big"))))
        order += 1
    return instructions


def read_attributes(reader: Reader, pool: list) -> dict:
    attributes: dict = {}
    for _ in range(reader.u2()):
        name = canon_pool_entry(pool, reader.u2())
        length = reader.u4()
        payload = reader.take(length)
        key = name[1] if name[0] == "utf8" else str(name)
        if key in SKIP_ATTRIBUTES:
            continue
        attributes.setdefault(key, []).append(payload.hex())
    return attributes


def read_member(reader: Reader, pool: list) -> dict:
    access = reader.u2()
    name = canon_pool_entry(pool, reader.u2())
    descriptor = canon_pool_entry(pool, reader.u2())
    member = {"access": access, "name": name, "descriptor": descriptor, "code": None, "signature": None}
    for _ in range(reader.u2()):
        attribute_name = canon_pool_entry(pool, reader.u2())
        length = reader.u4()
        payload = reader.take(length)
        key = attribute_name[1] if attribute_name[0] == "utf8" else str(attribute_name)
        if key == "Code":
            sub = Reader(payload)
            sub.u2()
            sub.u2()
            code_length = sub.u4()
            code = sub.take(code_length)
            exception_table = []
            for _ in range(sub.u2()):
                start, end, handler, catch_type = sub.u2(), sub.u2(), sub.u2(), sub.u2()
                # catch_type == 0 是 `finally`（catch any）——JVM 规范里的合法写法，
                # 不是缺失。按 0 去查常量池会抛「索引 0 是空的」（第一版把 55 个类判成解析失败）
                exception_table.append((start, end, handler,
                                        None if catch_type == 0 else canon_pool_entry(pool, catch_type)))
            sub.skip(0)
            instructions = decode_code(pool, code)
            member["code"] = {"instructions": instructions,
                              "exceptions": tuple(exception_table)}
        elif key == "Signature":
            member["signature"] = payload.hex()
        elif key in SKIP_ATTRIBUTES:
            continue
        else:
            member.setdefault("attributes", {})[key] = payload.hex()
    return member


def class_name_of(pool: list, index: int) -> str:
    """CONSTANT_Class → 它的名字。别把 `('tag7', ('utf8', …))` 当成类名写进报表——第一版就那样。"""
    entry = pool[index]
    if entry is None:
        raise Unparsed("类名常量池索引 %d 是空的" % index)
    if entry[0] == CP_CLASS:
        name = pool[entry[1]]
        if name is None or name[0] != "utf8":
            raise Unparsed("CONSTANT_Class 指向的不是 Utf8（tag=%r）" % (name[0] if name else None,))
        return name[1]
    if entry[0] == "utf8":
        return entry[1]
    raise Unparsed("这个索引不是 CONSTANT_Class（tag=%r）" % (entry[0],))


def fingerprint(data: bytes) -> tuple[str, str]:
    """返回 (类名, 规范化指纹)。解析不了抛 Unparsed。"""
    reader = Reader(data)
    if reader.u4() != 0xCAFEBABE:
        raise Unparsed("不是 class 文件（magic 不对）")
    reader.u2()
    reader.u2()
    pool = parse_pool(reader)
    access = reader.u2()
    name = class_name_of(pool, reader.u2())
    super_name = class_name_of(pool, reader.u2())
    interfaces = [class_name_of(pool, reader.u2()) for _ in range(reader.u2())]
    fields = [read_member(reader, pool) for _ in range(reader.u2())]
    methods = [read_member(reader, pool) for _ in range(reader.u2())]
    attributes = read_attributes(reader, pool)
    canonical = {
        "access": access,
        "name": name,
        "super": super_name,
        "interfaces": sorted(interfaces),
        "fields": sorted((json.dumps(f, sort_keys=True, default=str) for f in fields)),
        "methods": sorted((json.dumps(m, sort_keys=True, default=str) for m in methods)),
        "attributes": {k: sorted(v) for k, v in sorted(attributes.items())},
    }
    text = json.dumps(canonical, sort_keys=True, default=str)
    return name, hashlib.sha256(text.encode("utf-8")).hexdigest()


def iter_entries(path: str):
    """产出 (来源标签, 内部名, 字节)；嵌套 jar 下潜一层（Fabric 生态常态）。"""
    with zipfile.ZipFile(path) as outer:
        for entry in sorted(outer.namelist()):
            if entry.endswith(".class"):
                yield (os.path.basename(path), entry, outer.read(entry))
        for name in sorted(outer.namelist()):
            if name.startswith("META-INF/jars/") and name.endswith(".jar"):
                with zipfile.ZipFile(io.BytesIO(outer.read(name))) as inner:
                    for entry in sorted(inner.namelist()):
                        if entry.endswith(".class"):
                            yield ("%s!/%s" % (os.path.basename(path), os.path.basename(name)), entry,
                                   inner.read(entry))


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="同名多份副本的等价判定")
    parser.add_argument("--artifact", action="append", default=[])
    parser.add_argument("--out", required=True)
    args = parser.parse_args(argv)

    by_class: dict[str, list[tuple[str, str]]] = {}
    unverified: dict[str, list[str]] = {}
    for path in args.artifact:
        for source, entry, data in iter_entries(path):
            try:
                name, print_ = fingerprint(data)
            except (Unparsed, IndexError) as error:
                unverified.setdefault(entry, []).append("%s: %s" % (source, error))
                continue
            by_class.setdefault(name, []).append((source, print_))

    rows = []
    counts = {"SAME_CODE": 0, "DIFF_CODE": 0, "ONLY_ONE": 0, "UNVERIFIED": 0}
    for name in sorted(by_class):
        copies = by_class[name]
        fingerprints = {print_ for _source, print_ in copies}
        if name in unverified or name.replace("/", ".") + ".class" in unverified:
            verdict = "UNVERIFIED"
        elif len(copies) == 1:
            verdict = "ONLY_ONE"
        elif len(fingerprints) == 1:
            verdict = "SAME_CODE"
        else:
            verdict = "DIFF_CODE"
        counts[verdict] += 1
        if verdict == "ONLY_ONE":
            continue
        rows.append((name, verdict, len(copies), len(fingerprints),
                     ";".join(sorted({source for source, _ in copies})),
                     ";".join(sorted({print_[:12] for _source, print_ in copies}))))

    for entry, reasons in sorted(unverified.items()):
        counts["UNVERIFIED"] += 1
        rows.append((entry, "UNVERIFIED", len(reasons), 0, ";".join(r.split(":")[0] for r in reasons),
                     ";".join(r[:80] for r in reasons)))

    with io.open(args.out, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("# 同名多份副本的等价判定（生成方 tools/classgate/shims/fabric/dupes/dupclass.py）\n")
        handle.write("# 判据：归一化（去调试信息/栈映射帧、常量池按内容、跳转按指令序号）后的 sha256\n")
        handle.write("class\tverdict\tcopies\tdistinct_fingerprints\tsources\tfingerprints\n")
        for row in rows:
            handle.write("\t".join(str(x) for x in row) + "\n")

    print("ARTIFACTS=%d classes=%d" % (len(args.artifact), len(by_class)))
    for verdict in ("SAME_CODE", "DIFF_CODE", "ONLY_ONE", "UNVERIFIED"):
        print("  %-12s %d" % (verdict, counts[verdict]))
    for row in rows:
        if row[1] == "DIFF_CODE":
            print("   DIFF", row[0], "sources:", row[4])
    print("WROTE %s" % args.out)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
