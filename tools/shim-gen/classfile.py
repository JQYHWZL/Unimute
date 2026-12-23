"""最小 Java 类文件解析器：只读，够 shim-gen 用（常量池 / 成员 / Code / Signature / ConstantValue）。

为什么不用 javap：生成器要能在没有 JVM 的窗口里跑（项目规则：构建与 JVM 只在统一窗口里起），
而且生成结果必须**确定性**——同一份字节两次解析得到的模型逐字节相同。
javap 的输出格式随 JDK 版本变，字节不会。
"""

from __future__ import annotations

import io
import struct
from dataclasses import dataclass, field

ACC_PUBLIC = 0x0001
ACC_PRIVATE = 0x0002
ACC_PROTECTED = 0x0004
ACC_STATIC = 0x0008
ACC_FINAL = 0x0010
ACC_SUPER = 0x0020
ACC_SYNCHRONIZED = 0x0020
ACC_VOLATILE = 0x0040
ACC_BRIDGE = 0x0040
ACC_TRANSIENT = 0x0080
ACC_VARARGS = 0x0080
ACC_NATIVE = 0x0100
ACC_INTERFACE = 0x0200
ACC_ABSTRACT = 0x0400
ACC_STRICT = 0x0800
ACC_SYNTHETIC = 0x1000
ACC_ANNOTATION = 0x2000
ACC_ENUM = 0x4000
ACC_MODULE = 0x8000


@dataclass
class Member:
    access: int
    name: str
    descriptor: str
    signature: str | None = None
    code: bytes | None = None
    exceptions: tuple[str, ...] = ()
    has_constant: bool = False
    constant: object = None
    annotation_default: object = None
    census: "Census | None" = None      # 从索引缓存读回来时只带「码体特征」，不带原始字节

    @property
    def synthetic(self) -> bool:
        return bool(self.access & (ACC_SYNTHETIC | ACC_BRIDGE))

    @property
    def static(self) -> bool:
        return bool(self.access & ACC_STATIC)

    @property
    def is_abstract(self) -> bool:
        return bool(self.access & ACC_ABSTRACT)

    @property
    def visible(self) -> bool:
        return bool(self.access & (ACC_PUBLIC | ACC_PROTECTED))


@dataclass
class ClassModel:
    name: str
    super_name: str | None
    interfaces: list[str]
    access: int
    signature: str | None
    fields: list[Member] = field(default_factory=list)
    methods: list[Member] = field(default_factory=list)
    inner_classes: dict[str, int] = field(default_factory=dict)
    enclosing_method: str | None = None

    @property
    def is_interface(self) -> bool:
        return bool(self.access & ACC_INTERFACE)

    @property
    def is_annotation(self) -> bool:
        return bool(self.access & ACC_ANNOTATION)

    @property
    def is_enum(self) -> bool:
        return bool(self.access & ACC_ENUM)

    @property
    def is_abstract(self) -> bool:
        return bool(self.access & ACC_ABSTRACT)

    @property
    def is_public(self) -> bool:
        return bool(self.access & ACC_PUBLIC)


# --------------------------------------------------------------------------- 指令长度表
# 每个 opcode 的定长操作数（字节数）；变长三条（tableswitch / lookupswitch / wide）单独处理。
_FIXED = [0] * 256
for _op in range(0x00, 0x10):
    _FIXED[_op] = 0
_FIXED[0x10] = 1
_FIXED[0x11] = 2
_FIXED[0x12] = 1
_FIXED[0x13] = 2
_FIXED[0x14] = 2
for _op in range(0x15, 0x1A):
    _FIXED[_op] = 1
for _op in range(0x1A, 0x36):
    _FIXED[_op] = 0
for _op in range(0x36, 0x3B):
    _FIXED[_op] = 1
for _op in range(0x3B, 0x84):
    _FIXED[_op] = 0
_FIXED[0x84] = 2
for _op in range(0x85, 0x99):
    _FIXED[_op] = 0
for _op in range(0x99, 0xA9):
    _FIXED[_op] = 2
_FIXED[0xA9] = 1
for _op in range(0xAC, 0xB2):
    _FIXED[_op] = 0
for _op in range(0xB2, 0xB9):
    _FIXED[_op] = 2
_FIXED[0xB9] = 4
_FIXED[0xBA] = 4
_FIXED[0xBB] = 2
_FIXED[0xBC] = 1
_FIXED[0xBD] = 2
_FIXED[0xBE] = 0
_FIXED[0xBF] = 0
_FIXED[0xC0] = 2
_FIXED[0xC1] = 2
_FIXED[0xC2] = 0
_FIXED[0xC3] = 0
_FIXED[0xC5] = 3
_FIXED[0xC6] = 2
_FIXED[0xC7] = 2
_FIXED[0xC8] = 4
_FIXED[0xC9] = 4
_FIXED[0xCA] = 0


@dataclass
class Census:
    instructions: int = 0
    invokes: int = 0
    field_accesses: int = 0
    branches: int = 0
    allocations: int = 0
    throws_explicitly: bool = False
    malformed: bool = False


def census(code: bytes) -> Census:
    """走一遍字节码，数出「有没有真语义」用得上的几类指令。"""
    out = Census()
    i = 0
    n = len(code)
    while i < n:
        op = code[i]
        out.instructions += 1
        if 0xB6 <= op <= 0xBA:
            out.invokes += 1
        elif 0xB2 <= op <= 0xB5:
            out.field_accesses += 1
        elif 0x99 <= op <= 0xA8 or op in (0xAA, 0xAB, 0xC6, 0xC7):
            out.branches += 1
        elif op in (0xBB, 0xBC, 0xBD, 0xC5):
            out.allocations += 1
        elif op == 0xBF:
            out.throws_explicitly = True
        if op == 0xAA:  # tableswitch
            pad = (4 - ((i + 1) % 4)) % 4
            base = i + 1 + pad
            if base + 12 > n:
                out.malformed = True
                break
            low, high = struct.unpack_from(">ii", code, base + 4)
            i = base + 12 + 4 * (high - low + 1)
            continue
        if op == 0xAB:  # lookupswitch
            pad = (4 - ((i + 1) % 4)) % 4
            base = i + 1 + pad
            if base + 8 > n:
                out.malformed = True
                break
            pairs = struct.unpack_from(">i", code, base + 4)[0]
            if pairs < 0:
                out.malformed = True
                break
            i = base + 8 + 8 * pairs
            continue
        if op == 0xC4:  # wide
            if i + 1 >= n:
                out.malformed = True
                break
            i += 6 if code[i + 1] == 0x84 else 4
            continue
        step = _FIXED[op]
        if step == 0 and op not in (0x00,):
            # 0xCB..0xFF 未定义；遇到就停，判为畸形而不是猜。
            if op > 0xCA:
                out.malformed = True
                break
        i += 1 + step
    if i != n:
        out.malformed = True
    return out


class _Reader:
    def __init__(self, data: bytes):
        self.stream = io.BytesIO(data)

    def u1(self) -> int:
        return struct.unpack(">B", self.stream.read(1))[0]

    def u2(self) -> int:
        return struct.unpack(">H", self.stream.read(2))[0]

    def u4(self) -> int:
        return struct.unpack(">I", self.stream.read(4))[0]

    def take(self, size: int) -> bytes:
        return self.stream.read(size)


def element_value(reader: "_Reader", utf8, values, class_refs, tag_of):
    """注解元素的默认值（`AnnotationDefault` 属性里那一个 `element_value`）。

    为什么必须读它：注解元素没有 `default` 的时候，**每一处使用该注解的地方都编不过**
    （javac 原话「对于元素 X 缺少默认值」）。上游 mixin 的 `@Inject`/`@Mixin` 全靠默认值，
    少一个就整仓红。
    """
    tag = chr(reader.u1())
    if tag in "BCDFIJSZs":
        index = reader.u2()
        kind = tag_of.get(index)
        if tag == "s":
            raw = values.get(index)
            if isinstance(raw, tuple):
                return ("string", utf8[raw[1]])
            return None
        if kind == 8:
            return ("string", utf8[values[index][1]])
        if kind in (3, 4, 5, 6):
            return ("const", tag, values[index])
        return None
    if tag == "e":
        type_name = utf8[class_refs[reader.u2()]]
        return ("enum", type_name, utf8[reader.u2()])
    if tag == "c":
        return ("class", utf8[reader.u2()])
    if tag == "@":
        reader.u2()          # 嵌套注解：类型下标
        pairs = reader.u2()
        for _ in range(pairs):
            reader.u2()
            element_value(reader, utf8, values, class_refs, tag_of)
        return None          # 嵌套注解默认值不渲染（宁可不生成这个类，也不写半个）
    if tag == "[":
        count = reader.u2()
        items = [element_value(reader, utf8, values, class_refs, tag_of) for _ in range(count)]
        if any(item is None for item in items):
            return None
        return ("array", items)
    return None


def parse(data: bytes) -> ClassModel:
    reader = _Reader(data)
    if reader.u4() != 0xCAFEBABE:
        raise ValueError("不是 class 文件")
    reader.u2()  # minor
    reader.u2()  # major
    count = reader.u2()
    utf8: dict[int, str] = {}
    class_refs: dict[int, int] = {}
    values: dict[int, object] = {}
    tag_of: dict[int, int] = {}
    index = 1
    while index < count:
        tag = reader.u1()
        tag_of[index] = tag
        if tag == 1:
            length = reader.u2()
            utf8[index] = reader.take(length).decode("utf-8", "replace")
        elif tag == 7:
            class_refs[index] = reader.u2()
        elif tag == 8:
            values[index] = ("string", reader.u2())
        elif tag in (3, 4):  # Integer / Float
            raw = reader.u4()
            values[index] = struct.unpack(">i", struct.pack(">I", raw))[0] if tag == 3 else \
                struct.unpack(">f", struct.pack(">I", raw))[0]
        elif tag in (5, 6):  # Long / Double 占两个 slot —— 少算一次整张表就错位
            raw = reader.take(8)
            values[index] = struct.unpack(">q", raw)[0] if tag == 5 else struct.unpack(">d", raw)[0]
            index += 1
        elif tag in (9, 10, 11, 12, 17, 18):
            reader.take(4)
        elif tag == 15:
            reader.take(3)
        elif tag in (16, 19, 20):
            reader.take(2)
        else:
            raise ValueError("未知常量池 tag %d" % tag)
        index += 1

    def class_name(at: int) -> str | None:
        if at == 0:
            return None
        return utf8[class_refs[at]]

    class_access = reader.u2()
    this_name = class_name(reader.u2())
    super_index = reader.u2()
    super_name = class_name(super_index)
    interfaces = [class_name(reader.u2()) for _ in range(reader.u2())]

    def attributes() -> dict[str, bytes]:
        out: dict[str, bytes] = {}
        for _ in range(reader.u2()):
            name = utf8[reader.u2()]
            length = reader.u4()
            out[name] = reader.take(length)
        return out

    def signature_of(attrs: dict[str, bytes]) -> str | None:
        raw = attrs.get("Signature")
        return None if not raw else utf8[struct.unpack(">H", raw)[0]]

    def constant_of(attrs: dict[str, bytes]):
        raw = attrs.get("ConstantValue")
        if not raw:
            return False, None
        at = struct.unpack(">H", raw)[0]
        kind = tag_of.get(at)
        if kind == 8:
            return True, ("string", utf8[values[at][1]])
        if kind in (3, 4, 5, 6):
            return True, values[at]
        return True, None

    def member_list() -> list[Member]:
        out = []
        for _ in range(reader.u2()):
            access = reader.u2()
            name = utf8[reader.u2()]
            descriptor = utf8[reader.u2()]
            attrs = attributes()
            raw_code = attrs.get("Code")
            code = None
            if raw_code is not None and len(raw_code) >= 8:
                length = struct.unpack(">I", raw_code[4:8])[0]
                code = raw_code[8:8 + length]
            has_constant, constant = constant_of(attrs)
            default = None
            if "AnnotationDefault" in attrs:
                reader_default = _Reader(attrs["AnnotationDefault"])
                default = element_value(reader_default, utf8, values, class_refs, tag_of)
                if default is None:
                    default = ("unrenderable",)
            exceptions: tuple[str, ...] = ()
            raw = attrs.get("Exceptions")
            if raw:
                table = _Reader(raw)
                exceptions = tuple(class_name(table.u2()) for _ in range(table.u2()))
            out.append(Member(access=access, name=name, descriptor=descriptor,
                              signature=signature_of(attrs), code=code,
                              exceptions=exceptions, has_constant=has_constant, constant=constant,
                              annotation_default=default))
        return out

    fields = member_list()
    methods = member_list()
    attrs = attributes()

    inner: dict[str, int] = {}
    raw = attrs.get("InnerClasses")
    if raw:
        table = _Reader(raw)
        for _ in range(table.u2()):
            inner_at, _outer, _simple, flags = table.u2(), table.u2(), table.u2(), table.u2()
            if inner_at:
                inner[class_name(inner_at)] = flags

    enclosing = None
    raw = attrs.get("EnclosingMethod")
    if raw:
        enclosing = class_name(struct.unpack(">H", raw[:2])[0])

    return ClassModel(name=this_name, super_name=super_name, interfaces=interfaces,
                      access=class_access, signature=signature_of(attrs),
                      fields=fields, methods=methods, inner_classes=inner,
                      enclosing_method=enclosing)
