#!/usr/bin/env python3
"""垫片树（`src/main/java`）的静态清点：**我们提供了哪些类**，以及**这些类自己又引用了谁**。

为什么清点源码而不是编好的 `build/classes`：

* 本仓库有「本机不许跑 gradle」的停跑令，构建只认 CI；让闸门依赖 `build/classes` 等于让它在
  开发机上永远跑不起来（而闸门跑不起来就等于没有）。
* 源码里能看见 `import`，这是编好的字节里已经消失的一层：编译产物只留描述符，而
  「这个垫片文件到底打算实现上游的哪个类型」在 import 里最清楚。

清点的粒度是**类级**：`Outer$Inner` 记成 `pkg.Outer$Inner`，与 JVM 的二进制名一致。
成员级不在这里做——那一层已经有 `tools/shim-surface`（唯一基准产出方），重复实现会得到
第二套判据，而这正是本仓库反复吃亏的地方。
"""

from __future__ import annotations

import os
import re

TYPE_DECL = re.compile(r"(?:^|[\s;{}])(?:@\s*)?(class|interface|enum|record)\s+([A-Za-z_$][A-Za-z0-9_$]*)")
PACKAGE_DECL = re.compile(r"^\s*package\s+([A-Za-z0-9_.$]+)\s*;", re.MULTILINE)
IMPORT_DECL = re.compile(r"^\s*import\s+(static\s+)?([A-Za-z0-9_.$*]+)\s*;", re.MULTILINE)
QUALIFIED = re.compile(r"\b[a-z][A-Za-z0-9_$]*(?:\.[a-z][A-Za-z0-9_$]*)*\.[A-Z][A-Za-z0-9_$]*(?:\.[A-Z][A-Za-z0-9_$]*)?")


class ShimSource:
    """一个 .java 文件的事实。"""

    __slots__ = ("path", "package", "classes", "imports", "qualified")

    def __init__(self, path: str) -> None:
        self.path = path
        self.package = ""
        self.classes: list[str] = []       # 点分二进制名，含嵌套
        self.imports: list[str] = []       # 点分名（通配符 import 记成 `pkg.*`）
        self.qualified: list[str] = []     # 正文里出现过的全限定名


class ShimTree:
    """整棵树：提供了哪些类 + 每个类引用了哪些外部名字。"""

    def __init__(self) -> None:
        self.provided: dict[str, str] = {}          # 点分二进制名 -> 相对路径
        self.references: dict[str, dict[str, set[str]]] = {}  # 点分名 -> {来源文件: {证据种类}}
        self.files: list[ShimSource] = []
        self.parse_notes: list[str] = []

    def has(self, dotted: str) -> bool:
        return dotted in self.provided

    def internal_names(self) -> set[str]:
        return {name.replace(".", "/") for name in self.provided}


def scan(root: str, packages: tuple[str, ...]) -> ShimTree:
    """扫 `root` 下所有 .java。`packages` 是垫片包前缀（点分），用来筛「外部引用」。

    `packages` 之外的引用（`java.util.List`、`com.google.gson.*`）不收集：
    它们要么是 JDK，要么是随包库，归 `classgate` 的另外两档判，不在这里判第二遍。
    """
    tree = ShimTree()
    for dirpath, _dirnames, filenames in os.walk(root):
        for filename in sorted(filenames):
            if not filename.endswith(".java"):
                continue
            full = os.path.join(dirpath, filename)
            source = _parse_file(full, packages, tree)
            tree.files.append(source)
            for name in source.classes:
                tree.provided.setdefault(name, os.path.relpath(full, root))
            # 证据种类要**并存**：同一行 `import a.b.C;` 既是 import、也会被「全限定写法」的
            # 正则再抓一次；早先按「后写覆盖」记账，import 证据被覆盖成「全限定写法」，
            # 于是垫片断链判据（只看 import）永远不会响——自检的反方向用例抓到的就是这个。
            for name in source.imports:
                if _in_packages(name, packages) and not name.endswith(".*"):
                    tree.references.setdefault(name, {}).setdefault(
                        os.path.relpath(full, root), set()).add("import")
            for name in source.qualified:
                if _in_packages(name, packages):
                    tree.references.setdefault(name, {}).setdefault(
                        os.path.relpath(full, root), set()).add("全限定写法")
    return tree


def _parse_file(path: str, packages: tuple[str, ...], tree: ShimTree) -> ShimSource:
    with open(path, "r", encoding="utf-8", errors="replace") as handle:
        text = handle.read()
    source = ShimSource(path)
    stripped = _strip(text)  # 去注释与字符串：类声明与 import 都在裸文本上找

    package_match = PACKAGE_DECL.search(stripped)
    source.package = package_match.group(1) if package_match else ""
    prefix = source.package + "." if source.package else ""

    for match in IMPORT_DECL.finditer(stripped):
        source.imports.append(match.group(2))

    # 类声明按花括号深度还原嵌套名。深度用裸文本数：注释与字符串已经没了，
    # 剩下的花括号只有代码结构，不会把 `"{"` 算进去。
    stack: list[tuple[int, str]] = []
    depth = 0
    position = 0
    for match in TYPE_DECL.finditer(stripped):
        while position < match.start():
            char = stripped[position]
            if char == "{":
                depth += 1
            elif char == "}":
                depth -= 1
                while stack and stack[-1][0] >= depth:
                    stack.pop()
            position += 1
        while stack and stack[-1][0] >= depth:
            stack.pop()
        name = match.group(2)
        stack.append((depth, name))
        binary = "$".join(item[1] for item in stack)
        source.classes.append(prefix + binary)
        tree.parse_notes.append("%s: %s" % (os.path.relpath(path), binary))

    for match in QUALIFIED.finditer(stripped):
        candidate = match.group(0)
        source.qualified.append(candidate)
    return source


def _in_packages(dotted: str, packages: tuple[str, ...]) -> bool:
    return any(dotted == prefix or dotted.startswith(prefix + ".") for prefix in packages)


def _strip(text: str) -> str:
    """去注释与字符串字面量，保留换行与偏移之外的一切结构。"""
    out: list[str] = []
    index = 0
    length = len(text)
    while index < length:
        char = text[index]
        nxt = text[index + 1] if index + 1 < length else ""
        if char == "/" and nxt == "/":
            while index < length and text[index] != "\n":
                index += 1
        elif char == "/" and nxt == "*":
            index += 2
            while index + 1 < length and not (text[index] == "*" and text[index + 1] == "/"):
                index += 1
            index += 2
        elif char == '"':
            if text[max(0, index - 2):index] == '"""':
                pass
            index += 1
            while index < length:
                if text[index] == "\\":
                    index += 2
                    continue
                if text[index] == '"':
                    index += 1
                    break
                index += 1
            out.append('""')
        elif char == "'":
            index += 1
            while index < length:
                if text[index] == "\\":
                    index += 2
                    continue
                if text[index] == "'":
                    index += 1
                    break
                index += 1
            out.append("' '")
        else:
            out.append(char)
            index += 1
    return "".join(out)
