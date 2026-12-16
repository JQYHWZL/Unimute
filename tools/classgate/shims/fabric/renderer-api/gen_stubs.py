#!/usr/bin/env python3
"""从**上游面基准**生成 `api/renderer/**` 的垫片骨架（声明齐全、成员带码抛），再由人补 MC-free 的实现。

为什么用基准表而不是手抄签名：`libs/shim-upstream-surface-<sha8>.tsv.gz` 是从真实 fabric-api jar 里读出来的
公开/受保护成员表（intermediary 名），手抄签名一次笔误就是一个运行期 `NoSuchMethodError`，而它发生在
我们看不到的模组里。生成器只做「形状」，语义由人补——**生成物必须逐类复核后才进仓库**。

用法：
    python tools/classgate/shims/fabric/renderer-api/gen_stubs.py \
        --surface libs/shim-upstream-surface-fe28d5b9.tsv.gz \
        --prefix net/fabricmc/fabric/api/renderer/ --out <目录>
"""

from __future__ import annotations

import argparse
import gzip
import io
import os
import re
import sys

JAVA_KEYWORDS = {"default", "class", "interface", "enum", "record", "package", "import", "return", "new"}

# 类型描述符 → Java 源码类型的反投影（只覆盖这份面里出现的）
PRIMITIVES = {"V": "void", "Z": "boolean", "B": "byte", "C": "char", "S": "short",
              "I": "int", "J": "long", "F": "float", "D": "double"}


def descriptor_to_java(descriptor: str) -> list[str]:
    """返回参数类型列表；`V` 结尾时返回空列表。"""
    types: list[str] = []
    index = 0
    while index < len(descriptor):
        char = descriptor[index]
        if char == "(":
            index += 1
            continue
        if char == ")":
            index += 1
            continue
        if char == "V":
            index += 1
            continue
        array = 0
        while char == "[":
            array += 1
            index += 1
            char = descriptor[index]
        if char == "L":
            end = descriptor.index(";", index)
            name = descriptor[index + 1:end]
            index = end + 1
            java = name.replace("/", ".")
        else:
            java = PRIMITIVES[char]
            index += 1
        types.append(java + "[]" * array)
    return types


def split_return(descriptor: str) -> str:
    return descriptor[descriptor.rindex(")") + 1:]


def simple(java_type: str) -> str:
    return java_type.rsplit(".", 1)[-1].replace("$", ".")


def load_surface(path: str, prefix: str):
    classes: dict[str, dict] = {}
    opener = gzip.open if path.endswith(".gz") else open
    with opener(path, "rt", encoding="utf-8") as handle:
        for line in handle:
            if not line.strip() or line.startswith("#"):
                continue
            parts = line.rstrip("\n").split("\t")
            if parts[0] == "CLASS" and parts[1].startswith(prefix):
                classes.setdefault(parts[1], {"members": [], "access": int(parts[5] or 0)})
            elif parts[0] == "MEMBER" and parts[1].startswith(prefix):
                classes.setdefault(parts[1], {"members": [], "access": 0})["members"].append(
                    (parts[2], parts[3], parts[4], int(parts[5] or 0)))
    return classes


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="生成 fabric api/renderer 垫片骨架")
    parser.add_argument("--surface", required=True)
    parser.add_argument("--prefix", default="net/fabricmc/fabric/api/renderer/")
    parser.add_argument("--out", required=True)
    parser.add_argument("--only", default="", help="只生成这些类（逗号分隔的简单名）")
    args = parser.parse_args(argv)

    classes = load_surface(args.surface, args.prefix)
    wanted = [name for name in classes if "$" not in name]
    if args.only:
        keep = {item.strip() for item in args.only.split(",") if item.strip()}
        wanted = [name for name in wanted if name.rsplit("/", 1)[-1] in keep]
    print("classes=%d (nested skipped)" % len(wanted))
    for name in sorted(wanted):
        rows = classes[name]["members"]
        print("  ", name, "members=", len(rows), "abstract=",
              sum(1 for kind, member, descriptor, access in rows if kind == "M" and access & 0x0400))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
