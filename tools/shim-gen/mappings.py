"""mojmap → intermediary 的**类名**翻译。

为什么只需类名：生成物里出现的 MC 类型全都来自上游 forge jar 的 mojmap 名字
（`net/minecraft/client/gui/screens/Screen`），而我们的编译面与运行面是 intermediary
（`net.minecraft.class_437`，见仓里既有垫片）。成员名不需要翻译——那一侧是 Forge 自己的 API 名。
"""

from __future__ import annotations

import hashlib
import os

REPO = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
DEFAULT = os.path.join(REPO, "libs", "maps", "mojmap-intermediary-a577a487.tiny")


def sha256_of(path: str) -> str:
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


class Table:
    def __init__(self, path: str = DEFAULT) -> None:
        self.path = path
        self.sha256 = sha256_of(path)
        self.classes: dict[str, str] = {}
        with open(path, encoding="utf-8") as handle:
            for line in handle:
                if not line.startswith("c\t"):
                    continue
                parts = line.rstrip("\n").split("\t")
                if len(parts) >= 3:
                    self.classes[parts[1]] = parts[2]

    def translate(self, internal: str) -> str:
        """单个内部名：命中就换成 intermediary，未命中原样返回（不是 MC 类型的一律不在表里）。"""
        return self.classes.get(internal, internal)

    def descriptor(self, descriptor: str) -> str:
        out = []
        i = 0
        while i < len(descriptor):
            if descriptor[i] == "L":
                end = descriptor.index(";", i)
                out.append("L" + self.translate(descriptor[i + 1:end]) + ";")
                i = end + 1
            else:
                out.append(descriptor[i])
                i += 1
        return "".join(out)


_TABLE: Table | None = None


def table() -> Table:
    global _TABLE
    if _TABLE is None:
        _TABLE = Table()
    return _TABLE
