#!/usr/bin/env python3
"""类文件读取器：只做「谁引用了谁」和「谁声明了什么」这两件事。

为什么不用现成的库：本仓库的规矩是判据要能被复算，而判据的第一步是**看见字节**。
这份读取器是纯标准库、无依赖、确定性输出（同名只留第一次出现的位置），
所以任何人拿同一只 jar 跑一遍都能对上号。

覆盖面（与 `dev/unimute/host/ModByteResidueGate` 的扫描位置对齐，一条不多一条不少）：

* 常量池里的 `CONSTANT_Class`；
* 常量池里的 `NameAndType` / `MethodType` 描述符（字段类型、方法参数与返回值）；
* 类签名、字段签名、方法签名（泛型元数据里的类名，含 `Outer<TT;>.Inner` 的内外两层）；
* 类/字段/方法的运行时可见与不可见注解（注解类型本身与注解里的类常量）；
* 方法 `throws` 列表。

**字符串常量不算类型引用**（与上游同一口径）：`LDC "net.minecraft..."` 是值，把它当引用会把
每一个用反射字符串或配置键的正常模组都判成缺类。
"""

from __future__ import annotations

import re

MAGIC = 0xCAFEBABE

# 常量池 tag（JVM 规范表 4.4-A；tag 2 不存在，13/14 也空着）
UTF8, INTEGER, FLOAT, LONG, DOUBLE = 1, 3, 4, 5, 6
CLASS, STRING, FIELDREF, METHODREF = 7, 8, 9, 10
INTERFACEMETHODREF, NAMEANDTYPE = 11, 12
METHODHANDLE, METHODTYPE, DYNAMIC, INVOKEDYNAMIC = 15, 16, 17, 18
MODULE, PACKAGE = 19, 20

DESC_CLASS = re.compile(r"L([A-Za-z0-9_$/]+)(?:<|;)")
SIG_CLASS = re.compile(r"L([A-Za-z0-9_$/]+)")


class ClassFileError(Exception):
    """字节读不动。调用方必须把它报成「读不出」，不许当成「没有引用」。"""


class Member:
    __slots__ = ("name", "descriptor", "access")

    def __init__(self, name: str, descriptor: str, access: int) -> None:
        self.name = name
        self.descriptor = descriptor
        self.access = access

    def __repr__(self) -> str:  # pragma: no cover - 只为调试
        return "Member(%s%s,0x%x)" % (self.name, self.descriptor, self.access)


class ClassInfo:
    """一只类文件的静态事实。"""

    __slots__ = ("name", "super_name", "interfaces", "access", "major",
                 "methods", "fields", "refs", "declared_targets")

    def __init__(self) -> None:
        self.name = ""
        self.super_name = None
        self.interfaces: list[str] = []
        self.access = 0
        self.major = 0
        self.methods: list[Member] = []
        self.fields: list[Member] = []
        # 内部名 -> {"where": 第一处出现的位置, "count": 出现次数}
        self.refs: dict[str, dict] = {}
        # `@Mixin(targets = {...})` 里写下的目标：**字符串里的类名**，常量池里看不到。
        # 它也是「制品声明自己要碰哪个类」，只是形式是字符串而不是描述符。
        self.declared_targets: list[tuple[str, str]] = []   # (内部名, where)

    def add_ref(self, internal: str, where: str) -> None:
        if not internal:
            return
        entry = self.refs.get(internal)
        if entry is None:
            self.refs[internal] = {"where": where, "count": 1}
        else:
            entry["count"] += 1

    # 便捷判定：静态/私有方法不参与「覆写」判定
    def concrete_methods(self) -> dict[tuple[str, str], Member]:
        found = {}
        for member in self.methods:
            if member.access & 0x0008 or member.access & 0x0002:  # ACC_STATIC | ACC_PRIVATE
                continue
            found[(member.name, member.descriptor)] = member
        return found


def normalise_class_name(raw: str) -> str:
    """常量池 `Class` 项可能是数组：`[[Lfoo/Bar;` 取元素类型；基本类型数组返回空串。"""
    name = raw
    while name.startswith("["):
        name = name[1:]
    if name.startswith("L") and name.endswith(";"):
        name = name[1:-1]
    if len(name) == 1 and name not in ("",):
        return ""  # [B / [I 这类基本类型数组，不是类引用
    return name


def descriptor_classes(descriptor: str) -> list[str]:
    """从一个描述符里取类名（`(Lfoo/Bar;I)Lbaz/Qux;` → foo/Bar, baz/Qux）。"""
    return DESC_CLASS.findall(descriptor)


def signature_classes(signature: str) -> list[str]:
    """从签名里取类名，按 JVM 签名文法逐字符走，不用正则。

    <p>为什么不用正则：`TT;TC;TSELF;` 这样的类型变量名里带 `L`，正则会把 `TSELF;` 里的 `LF` 抓成
    一个叫 `F` 的类（实测在 1.21.1 的 cloth-config 上出现，报表里就多出 `F` 与 `F$ListLabelWidget`
    这种不存在的名字）。文法里 `L` 只有在前一个字符是分隔符时才开始一个类类型。

    `LOuter<TT;>.Inner;` 给出 `Outer` 与 `Outer$Inner` 两个名字，与映射表的类名拼接规则一致：
    只取短名会把内外两层的判据混在一起。
    """
    names: list[str] = []
    current = None
    stack: list = []
    index = 0
    length = len(signature)
    starts = "<;:([>+-*"
    while index < length:
        char = signature[index]
        if char == "L" and (index == 0 or signature[index - 1] in starts):
            end = index + 1
            while end < length and signature[end] not in "<;.":
                end += 1
            current = signature[index + 1:end]
            names.append(current)
            index = end
        elif char == ".":
            end = index + 1
            while end < length and signature[end] not in "<;.":
                end += 1
            if current:
                current = current + "$" + signature[index + 1:end]
                names.append(current)
            index = end
        elif char == "<":
            stack.append(current)
            current = None
            index += 1
        elif char == ">":
            current = stack.pop() if stack else None
            index += 1
        elif char == ";":
            current = None
            index += 1
        else:
            index += 1
    return names


class _Reader:
    def __init__(self, data: bytes) -> None:
        self.data = data
        self.pos = 0

    def u1(self) -> int:
        value = self.data[self.pos]
        self.pos += 1
        return value

    def u2(self) -> int:
        value = int.from_bytes(self.data[self.pos:self.pos + 2], "big")
        self.pos += 2
        return value

    def u4(self) -> int:
        value = int.from_bytes(self.data[self.pos:self.pos + 4], "big")
        self.pos += 4
        return value

    def skip(self, count: int) -> None:
        self.pos += count

    def bytes(self, count: int) -> bytes:
        value = self.data[self.pos:self.pos + count]
        self.pos += count
        return value


def parse(data: bytes) -> ClassInfo:
    """读一只类文件。只读一次，全部事实进返回值。"""
    if len(data) < 10 or int.from_bytes(data[0:4], "big") != MAGIC:
        raise ClassFileError("不是 class 文件（magic 不对）")
    reader = _Reader(data)
    reader.u4()  # magic
    reader.u2()  # minor
    info = ClassInfo()
    info.major = reader.u2()

    pool_size = reader.u2()
    pool: list = [None] * pool_size
    utf8: list[str] = [""] * pool_size
    index = 1
    while index < pool_size:
        tag = reader.u1()
        if tag == UTF8:
            length = reader.u2()
            utf8[index] = reader.bytes(length).decode("utf-8", "replace")
            pool[index] = (UTF8, utf8[index])
        elif tag == INTEGER or tag == FLOAT:
            reader.skip(4)
            pool[index] = (tag,)
        elif tag == LONG or tag == DOUBLE:
            reader.skip(8)
            pool[index] = (tag,)
            index += 1
        elif tag in (CLASS, STRING, METHODTYPE, MODULE, PACKAGE):
            value = reader.u2()
            pool[index] = (tag, value)
        elif tag in (FIELDREF, METHODREF, INTERFACEMETHODREF, NAMEANDTYPE,
                     DYNAMIC, INVOKEDYNAMIC):
            first = reader.u2()
            second = reader.u2()
            pool[index] = (tag, first, second)
        elif tag == METHODHANDLE:
            kind = reader.u1()
            reference = reader.u2()
            pool[index] = (tag, kind, reference)
        else:
            raise ClassFileError("常量池 tag=%d（池内 #%d）不认识，偏移 %d" % (tag, index, reader.pos))
        index += 1

    info.access = reader.u2()
    this_index = reader.u2()
    super_index = reader.u2()
    info.name = _class_name(pool, utf8, this_index)
    if super_index:
        info.super_name = _class_name(pool, utf8, super_index)
    for _ in range(reader.u2()):
        info.interfaces.append(_class_name(pool, utf8, reader.u2()))

    # 常量池里的类型引用先扫一遍：覆盖指令 owner、`new`、`checkcast`、类常量、抛出类型等
    for index in range(1, pool_size):
        entry = pool[index]
        if entry is None:
            continue
        if entry[0] == CLASS:
            info.add_ref(normalise_class_name(utf8[entry[1]]), "常量池 Class #%d" % index)
        elif entry[0] == NAMEANDTYPE:
            for name in descriptor_classes(utf8[entry[1]]):
                info.add_ref(name, "常量池 NameAndType #%d 的描述符" % index)
        elif entry[0] == METHODTYPE:
            for name in descriptor_classes(utf8[entry[1]]):
                info.add_ref(name, "常量池 MethodType #%d 的描述符" % index)

    info.fields = _read_members(reader, pool, utf8, info, "字段")
    info.methods = _read_members(reader, pool, utf8, info, "方法")
    _read_attributes(reader, pool, utf8, info, "类")
    return info


def _class_name(pool, utf8, index: int) -> str:
    entry = pool[index]
    if entry is None or entry[0] != CLASS:
        raise ClassFileError("常量池 #%d 不是 Class 项" % index)
    return utf8[entry[1]]


def _read_members(reader: _Reader, pool, utf8, info: ClassInfo, kind: str) -> list[Member]:
    members: list[Member] = []
    for _ in range(reader.u2()):
        access = reader.u2()
        name = utf8[_checked(reader.u2(), utf8, "成员名")]
        descriptor = utf8[_checked(reader.u2(), utf8, "成员描述符")]
        members.append(Member(name, descriptor, access))
        for name_ref in descriptor_classes(descriptor):
            info.add_ref(name_ref, "%s %s%s 的描述符" % (kind, name, descriptor))
        _read_attributes(reader, pool, utf8, info, "%s %s%s" % (kind, name, descriptor))
    return members


def _checked(index: int, utf8, what: str) -> int:
    if index >= len(utf8):
        raise ClassFileError("%s 的常量池下标 %d 越界" % (what, index))
    return index


def _read_attributes(reader: _Reader, pool, utf8, info: ClassInfo, where: str) -> None:
    for _ in range(reader.u2()):
        name = utf8[reader.u2()]
        length = reader.u4()
        end = reader.pos + length
        if end > len(reader.data):
            raise ClassFileError("%s 的属性 %s 长度越界" % (where, name))
        if name == "Signature":
            index = reader.u2()
            for ref in signature_classes(utf8[index]):
                info.add_ref(ref, "%s 的签名" % where)
        elif name in ("RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations"):
            _read_annotations(reader, utf8, info, "%s 的注解" % where)
        elif name in ("RuntimeVisibleParameterAnnotations", "RuntimeInvisibleParameterAnnotations"):
            for _ in range(reader.u1()):
                _read_annotations(reader, utf8, info, "%s 的参数注解" % where)
        elif name == "Exceptions":
            for _ in range(reader.u2()):
                info.add_ref(_class_name(pool, utf8, reader.u2()), "%s 的 throws" % where)
        reader.pos = end  # 未识别的属性整段跳过（其内部类型引用已由常量池覆盖）


def _read_annotations(reader: _Reader, utf8, info: ClassInfo, where: str) -> None:
    for _ in range(reader.u2()):
        _read_annotation(reader, utf8, info, where)


def _read_annotation(reader: _Reader, utf8, info: ClassInfo, where: str) -> None:
    type_descriptor = utf8[reader.u2()]
    classes = descriptor_classes(type_descriptor)
    short = classes[0] if classes else ""
    for ref in classes:
        info.add_ref(ref, "%s（@%s）" % (where, ref.rsplit("/", 1)[-1]))
    for _ in range(reader.u2()):
        element = utf8[reader.u2()]  # 元素名，不是类型
        _read_element_value(reader, utf8, info, where, short, element)


def _read_element_value(reader: _Reader, utf8, info: ClassInfo, where: str,
                        annotation: str = "", element: str = "") -> None:
    tag = chr(reader.u1())
    if tag in "BCDFIJZ":
        reader.skip(2)
    elif tag == "s":
        # 字符串常量一般是「值」不是类型（本工具不把 LDC 字符串当引用）。
        # 唯一的例外是 `@Mixin(targets = "…")`：那句话就是制品声明自己要碰哪个类，
        # 而它只以字符串形式存在，常量池里没有对应的 Class 项。
        value = utf8[reader.u2()]
        if element == "targets" and annotation.endswith("/Mixin"):
            _add_mixin_target(info, value, where)
    elif tag == "e":
        utf8[reader.u2()]
        utf8[reader.u2()]
    elif tag == "c":
        for ref in descriptor_classes(utf8[reader.u2()]):
            info.add_ref(ref, "%s 的类常量值" % where)
    elif tag == "@":
        _read_annotation(reader, utf8, info, where)
    elif tag == "[":
        for _ in range(reader.u2()):
            _read_element_value(reader, utf8, info, where, annotation, element)
    else:
        raise ClassFileError("注解元素 tag=%r 不认识（%s）" % (tag, where))


def _add_mixin_target(info: ClassInfo, raw: str, where: str) -> None:
    """`@Mixin(targets="a.b.C")` 与 `@Mixin(targets="a/b/C")` 两种写法都收。"""
    name = raw.strip()
    if not name or name.startswith("["):
        return
    if "." in name:
        name = name.replace(".", "/")
    info.declared_targets.append((name, where))
