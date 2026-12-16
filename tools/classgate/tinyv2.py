#!/usr/bin/env python3
"""Tiny v2 / v1 映射表读取：只要一条事实——**两个命名空间之间的类名对应关系**。

为什么只取 `c` 行：这一层判的是「类在不在」，成员级的对应关系由 `dev/unimute/host` 的投影器与
`ModByteResidueGate` 负责，重复一套成员判据只会得到第二套答案。

`identity` 这一档必须显式表达：表里没有这一行**不一定是缺席**——`com/mojang/blaze3d/**` 这类
在 intermediary 侧名字不变的类本来就没有行。所以读取器给出的是「表里有没有这一行」，
「这一行意味着什么」由调用方按包前缀判，两件事不许在读取器里合成一个布尔。
"""

from __future__ import annotations


class MappingError(Exception):
    """表读不动 / 表头不认识。调用方必须中止，不许当成「没有映射」。"""


class TinyTable:
    def __init__(self, namespaces: list[str], path: str) -> None:
        self.namespaces = namespaces
        self.path = path
        self.class_map: dict[str, str] = {}     # from -> to（只装两边名字不同的行）
        self.source_names: set[str] = set()     # 表里出现过的**全部**源名（含 identity 行）
        self.rows = 0
        self.identity_rows = 0

    def map_class(self, internal: str) -> str | None:
        """返回目标名；表里没有这一行时返回 None（**不是**「返回原名」）。"""
        return self.class_map.get(internal)


def load(path: str, source_namespace: str, target_namespace: str) -> TinyTable:
    with open(path, "r", encoding="utf-8") as handle:
        first = handle.readline().rstrip("\n")
        if first.startswith("tiny\t2"):
            return _load_v2(path, first, source_namespace, target_namespace, handle)
        if first.startswith("v1\t"):
            return _load_v1(path, first, source_namespace, target_namespace, handle)
    raise MappingError("%s: 表头既不是 tiny 2 也不是 v1（第一行=%r）" % (path, first[:60]))


def _load_v2(path: str, header: str, source: str, target: str, handle) -> TinyTable:
    namespaces = header.split("\t")[3:]
    if source not in namespaces or target not in namespaces:
        raise MappingError("%s: 表头命名空间 %s 里没有 %s→%s" % (path, namespaces, source, target))
    from_index = 1 + namespaces.index(source)   # 第 0 列是 `c`
    to_index = 1 + namespaces.index(target)
    table = TinyTable(namespaces, path)
    for line in handle:
        if not line.startswith("c\t"):
            continue
        cells = line.rstrip("\n").split("\t")
        if len(cells) <= max(from_index, to_index):
            continue
        table.rows += 1
        origin, mapped = cells[from_index], cells[to_index]
        table.source_names.add(origin)
        if origin == mapped:
            table.identity_rows += 1
            continue
        table.class_map[origin] = mapped
    if table.rows == 0:
        raise MappingError("%s: 一行 `c` 都没有（喂错表了？）" % path)
    return table


def _load_v1(path: str, header: str, source: str, target: str, handle) -> TinyTable:
    namespaces = header.split("\t")[1:]
    if source not in namespaces or target not in namespaces:
        raise MappingError("%s: 表头命名空间 %s 里没有 %s→%s" % (path, namespaces, source, target))
    from_index = namespaces.index(source)
    to_index = namespaces.index(target)
    table = TinyTable(namespaces, path)
    for line in handle:
        cells = line.rstrip("\n").split("\t")
        if cells[0] != "CLASS":
            continue
        # CLASS <name...>：名字列从第 1 列开始，顺序与表头一致
        origin, mapped = cells[1 + from_index], cells[1 + to_index]
        table.rows += 1
        table.source_names.add(origin)
        if origin == mapped:
            table.identity_rows += 1
            continue
        table.class_map[origin] = mapped
    if table.rows == 0:
        raise MappingError("%s: 一行 CLASS 都没有（喂错表了？）" % path)
    return table
