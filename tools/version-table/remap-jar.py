#!/usr/bin/env python3
"""把客户端 jar 的**类名**从一列命名空间改写到另一列（只改类名，成员名原样）。

用途：老版本线要打注入点面 / 事件面时，工具读的是「intermediary 命名的客户端 jar」，
而 Mojang 只发混淆名客户端 jar。Fabric 的 `mappings.tiny` 给出了 `official → intermediary`
的类表，本脚本按它重写每个 class 文件的常量池 UTF8 条目（类名与描述符里的类名）与 zip 条目名。

只改 `L<name>;` 里的类名与「整条等于类名」的 UTF8：成员名不动（工具只拿它读行号表 / 类层级）。

用法：
    python tools/version-table/remap-jar.py --jar client.jar \\
        --mapping mappings.tiny --out client-intermediary.jar
"""

from __future__ import annotations

import argparse
import re
import struct
import zipfile
from pathlib import Path

DESC_CLASS = re.compile(r"L([^;<>]+);")


def read_class_map(path: Path) -> dict[str, str]:
    mapping: dict[str, str] = {}
    head = path.read_text(encoding="utf-8", errors="replace").splitlines()
    for line in head:
        if line.startswith("c\t"):
            parts = line.split("\t")
            if len(parts) >= 3 and parts[2]:
                mapping[parts[1]] = parts[2]
    return mapping


def rewrite_utf8(value: str, classmap: dict[str, str]) -> str:
    if value in classmap:
        return classmap[value]
    if "L" not in value:
        return value
    return DESC_CLASS.sub(lambda m: "L" + classmap.get(m.group(1), m.group(1)) + ";", value)


def remap_class(data: bytes, classmap: dict[str, str]) -> bytes:
    if data[:4] != b"\xca\xfe\xba\xbe":
        raise ValueError("not a class file")
    i = 8
    count = struct.unpack_from(">H", data, i)[0]
    i += 2
    out = [data[:i]]
    index = 1
    while index < count:
        tag = data[i]
        if tag == 1:
            length = struct.unpack_from(">H", data, i + 1)[0]
            raw = data[i + 3:i + 3 + length]
            text = raw.decode("utf-8", "replace")
            new_text = rewrite_utf8(text, classmap)
            encoded = new_text.encode("utf-8")
            out.append(b"\x01" + struct.pack(">H", len(encoded)) + encoded)
            i += 3 + length
        elif tag in (3, 4):
            out.append(data[i:i + 5])
            i += 5
        elif tag in (5, 6):
            out.append(data[i:i + 9])
            i += 9
            index += 1
        elif tag in (7, 8, 16, 19, 20):
            out.append(data[i:i + 3])
            i += 3
        elif tag in (9, 10, 11, 12, 17, 18):
            out.append(data[i:i + 5])
            i += 5
        elif tag == 15:
            out.append(data[i:i + 4])
            i += 4
        else:
            raise ValueError("bad constant pool tag %d" % tag)
        index += 1
    out.append(data[i:])
    return b"".join(out)


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", required=True, type=Path)
    parser.add_argument("--mapping", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args(argv)
    classmap = read_class_map(args.mapping)
    renamed = 0
    total = 0
    with zipfile.ZipFile(args.jar) as source, zipfile.ZipFile(args.out, "w", zipfile.ZIP_DEFLATED) as target:
        for info in source.infolist():
            data = source.read(info.filename)
            name = info.filename
            if name.endswith(".class"):
                total += 1
                base = name[:-len(".class")]
                new_base = classmap.get(base, base)
                if new_base != base:
                    renamed += 1
                target.writestr(new_base + ".class", remap_class(data, classmap))
            else:
                target.writestr(name, data)
    print("remap-jar: classes=%d renamed=%d out=%s" % (total, renamed, args.out))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
