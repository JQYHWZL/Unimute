#!/usr/bin/env python3
"""javasig —— 把 JVM 的 `Signature` 属性串翻成 Java 源码里的泛型写法。

为什么要它：`make_shims` 只按**擦除后的描述符**渲染，擦除会把
`interface IGeometryLoader<T extends IUnbakedGeometry<T>>` 写成裸 `IGeometryLoader`，
于是实现类里的协变返回（`ObjModel read(...)`）在源码层变成「未覆盖抽象方法 / 返回类型不兼容」。
泛型的边界与类型实参只存在 `Signature` 属性里，翻不出来就只能丢——丢了就编不过。

只做生成器用到的那几种形态：类型变量（含多重上界）、类类型（含嵌套 `Outer.Inner` 与类型实参）、
数组、通配符 `?`/`? extends`/`? super`。例外（`throws` 里的 `^`）直接忽略——桩不写 throws。
翻不动就抛 `SignatureError`，由调用方**退回描述符形态并记数**，不静默产出半截泛型。
"""

from __future__ import annotations

_PRIMITIVE = {
    "B": "byte", "C": "char", "D": "double", "F": "float", "I": "int",
    "J": "long", "S": "short", "Z": "boolean", "V": "void",
}


class SignatureError(Exception):
    """签名串不是本模块认得的形态。调用方必须退回描述符，不许当成「没有泛型」。"""


def _name(internal: str, map_class) -> str:
    mapped = map_class(internal)
    return mapped.replace("/", ".").replace("$", ".")


def _type(s: str, i: int, map_class) -> tuple[str, int]:
    if i >= len(s):
        raise SignatureError("签名串在 %d 处结束" % i)
    c = s[i]
    if c == "[":
        inner, i = _type(s, i + 1, map_class)
        return inner + "[]", i
    if c in _PRIMITIVE:
        return _PRIMITIVE[c], i + 1
    if c == "T":
        end = s.find(";", i)
        if end < 0:
            raise SignatureError("类型变量没有结尾: %r" % s[i:])
        return s[i + 1:end], end + 1
    if c == "L":
        return _class_type(s, i, map_class)
    raise SignatureError("不认得的类型首字符 %r（在 %d）" % (c, i))


def _class_type(s: str, i: int, map_class) -> tuple[str, int]:
    if s[i] != "L":
        raise SignatureError("类类型必须以 L 开头")
    i += 1
    segments: list[tuple[str, list[str] | None]] = []
    while True:
        start = i
        while i < len(s) and s[i] not in "<.;":
            i += 1
        if i >= len(s):
            raise SignatureError("类类型没有结尾: %r" % s)
        name = s[start:i]
        args = None
        if s[i] == "<":
            args, i = _type_args(s, i, map_class)
        segments.append((name, args))
        if s[i] == ".":
            i += 1
            continue
        if s[i] == ";":
            i += 1
            break
        raise SignatureError("类类型里的意外字符 %r（在 %d）" % (s[i], i))
    head, head_args = segments[0]
    out = _name(head, map_class)
    if head_args is not None:
        out += "<" + ", ".join(head_args) + ">"
    for name, args in segments[1:]:
        out += "." + name.replace("$", ".")
        if args is not None:
            out += "<" + ", ".join(args) + ">"
    return out, i


def _type_args(s: str, i: int, map_class) -> tuple[list[str], int]:
    if s[i] != "<":
        raise SignatureError("类型实参必须以 < 开头")
    i += 1
    args: list[str] = []
    while True:
        if i >= len(s):
            raise SignatureError("类型实参没有结尾")
        c = s[i]
        if c == ">":
            return args, i + 1
        if c == "*":
            args.append("?")
            i += 1
            continue
        if c in "+-":
            inner, i = _type(s, i + 1, map_class)
            args.append(("? extends " if c == "+" else "? super ") + inner)
            continue
        inner, i = _type(s, i, map_class)
        args.append(inner)


def _type_vars(s: str, i: int, map_class) -> tuple[str, int]:
    if s[i] != "<":
        raise SignatureError("类型形参必须以 < 开头")
    i += 1
    parts: list[str] = []
    while True:
        if i >= len(s):
            raise SignatureError("类型形参没有结尾")
        if s[i] == ">":
            return "<" + ", ".join(parts) + ">", i + 1
        colon = s.find(":", i)
        if colon < 0:
            raise SignatureError("类型形参缺冒号")
        name = s[i:colon]
        i = colon + 1
        bounds: list[str] = []
        if i < len(s) and s[i] != ":":
            bound, i = _type(s, i, map_class)
            bounds.append(bound)
        while i < len(s) and s[i] == ":":
            bound, i = _type(s, i + 1, map_class)
            bounds.append(bound)
        parts.append(name + (" extends " + " & ".join(bounds) if bounds else ""))


def parse_class(sig: str, map_class) -> tuple[str | None, str, list[str]]:
    """类签名 → (类型形参源码或 None, 父类源码, [接口源码])。"""
    i = 0
    type_params = None
    if sig.startswith("<"):
        type_params, i = _type_vars(sig, 0, map_class)
    if i >= len(sig) or sig[i] != "L":
        raise SignatureError("父类不是类类型: %r" % sig[i:i + 20])
    superclass, i = _class_type(sig, i, map_class)
    interfaces: list[str] = []
    while i < len(sig):
        iface, i = _class_type(sig, i, map_class)
        interfaces.append(iface)
    return type_params, superclass, interfaces


def parse_method(sig: str, map_class) -> tuple[str | None, list[str], str]:
    """方法签名 → (类型形参源码或 None, [参数类型源码], 返回类型源码)。"""
    i = 0
    type_params = None
    if sig.startswith("<"):
        type_params, i = _type_vars(sig, 0, map_class)
    if i >= len(sig) or sig[i] != "(":
        raise SignatureError("方法签名缺 ( : %r" % sig[i:i + 20])
    i += 1
    params: list[str] = []
    while True:
        if i >= len(sig):
            raise SignatureError("方法签名的参数表没有结尾")
        if sig[i] == ")":
            i += 1
            break
        param, i = _type(sig, i, map_class)
        params.append(param)
    ret, i = _type(sig, i, map_class)
    return type_params, params, ret
