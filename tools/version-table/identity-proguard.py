#!/usr/bin/env python3
"""为**去混淆版本**（26.1+，jar 自带官方名）生成一份 identity 的 ProGuard 映射文本。

26.x 没有 `client_mappings`（`source.mappings.format=identity`），但 `HostIndexJarMain mojmap` 这条入口
仍要求一个 ProGuard 文本。identity 文本让每个类都有一行 `A.B.C -> A.B.C:`，映射后的名字与输入逐字相同，
不是把别的版本的映射假借过来。来源只有该版本的 mojmap 符号表（`name` 列）——不联网、不造名字。

    python tools/version-table/identity-proguard.py \
        --table libs/version-tables/26.3-snapshot-2-mojmap-43673019.tsv.gz \
        --out libs/version-tables/1.26.1/identity/26.3-snapshot-2-identity.proguard.txt
"""

from __future__ import annotations

import argparse
import gzip
import hashlib
from pathlib import Path


def main(argv=None) -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--table", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args(argv)
    lines = []
    with gzip.open(args.table, "rt", encoding="utf-8") as handle:
        handle.readline()
        for line in handle:
            cells = line.rstrip("\n").split("\t")
            if cells[0] != "CLASS":
                continue
            name = cells[1]
            if not (name.startswith("net/minecraft/") or name.startswith("com/mojang/")):
                continue
            dotted = name.replace("/", ".")
            lines.append("%s -> %s:" % (dotted, dotted))
    text = "\n".join(sorted(set(lines))) + "\n"
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(text, encoding="utf-8", newline="\n")
    print("IDENTITY_PROGUARD_WRITTEN classes=%d sha256=%s"
          % (len(lines), hashlib.sha256(text.encode("utf-8")).hexdigest()))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
