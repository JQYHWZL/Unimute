#!/usr/bin/env python3
"""derive_at_extra — 算出「上游 AT 有、我们资产里没有（或更弱）」的那几条。

## 为什么按 (owner, member) 比对而不是按行文本

上游与我们的写法有合法差异：`public` / `public-f` 的前缀、注释、行序。按文本 diff 会把这些
全部报成「我们缺」，而真正缺的是**同一个目标上我们给不出同样宽的档位**。所以键取
`(类名, 成员名)`，值取档位；只有「我们这条不存在」或「我们的档位更窄」才进产物。

## 档位强弱

类/成员可见性按 `private < default < protected < public` 排序；`public-f` / `protected+f` 这类
后缀是 final 的**方向**（`-` 摘掉、`+` 要求保留），不参与可见性强弱，但参与判等：
`public` 与 `public-f` 是两条不同要求（后者还要摘 final）。

## 产物

一份只含差集行的 `.cfg`（下游按需应用；没有需求时一条都不应用），表头写明上游与本地资产各自的
sha256 与条数——产物要能自证是哪两份输入算出来的。

用法：

    python tools/upstream-patches/derive_at_extra.py \\
        --upstream <上游仓库>/src/main/resources/META-INF/accesstransformer.cfg \\
        --ours src/main/resources/dev/unimute/host/at/forge-47.4.28.cfg \\
        --out src/main/resources/dev/unimute/host/at/upstream-only-47.4.28.cfg
"""

from __future__ import annotations

import argparse
import hashlib
import io
import os
import sys

NL = "\n"
VISIBILITY = {"private": 0, "default": 1, "protected": 2, "public": 3}


def parse(path: str) -> list[dict]:
    rows: list[dict] = []
    with io.open(path, encoding="utf-8", errors="replace") as handle:
        for number, line in enumerate(handle, start=1):
            text = line.split("#")[0].strip()
            if not text:
                continue
            cells = text.split()
            if len(cells) < 2:
                continue
            access = cells[0]
            final = "+" if "+f" in access else ("-" if "-f" in access else "")
            base = access.split("+")[0].split("-")[0]
            if base not in VISIBILITY:
                base = "default"
            owner = cells[1]
            member = cells[2] if len(cells) >= 3 else ""
            descriptor = cells[3] if len(cells) >= 4 else ""
            rows.append(
                {
                    "line": number,
                    "raw": text,
                    "access": access,
                    "visibility": VISIBILITY[base],
                    "final": final,
                    "owner": owner,
                    "member": member,
                    "key": (owner, member, descriptor),
                }
            )
    return rows


def weaker(upstream: dict, ours: dict) -> bool:
    """上游这条比我们这条更强（需要它）时返回 True。"""
    if upstream["visibility"] > ours["visibility"]:
        return True
    # 上游要摘 final 而我们这条没有这个要求：模组拿到的仍是 final 类/方法。
    if upstream["final"] == "-" and ours["final"] != "-":
        return True
    return False


def sha256(path: str) -> str:
    with io.open(path, "rb") as handle:
        return hashlib.sha256(handle.read()).hexdigest()


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--upstream", required=True)
    parser.add_argument("--ours", required=True)
    parser.add_argument("--out", required=True)
    options = parser.parse_args(argv)

    upstream = parse(os.path.expanduser(options.upstream))
    ours = parse(os.path.expanduser(options.ours))
    by_key: dict[tuple, dict] = {}
    for row in ours:
        by_key.setdefault(row["key"], row)

    extra: list[dict] = []
    for row in upstream:
        present = by_key.get(row["key"])
        if present is None or weaker(row, present):
            extra.append(row)

    lines = [
        "# 上游 AT 比我们资产多出来（或更弱）的那几条——**按需应用**的数据。",
        "#",
        "# 生成：tools/upstream-patches/derive_at_extra.py，勿手改。",
        "# upstream: %s sha256=%s rules=%d" % (options.upstream, sha256(options.upstream), len(upstream)),
        "# ours:     %s sha256=%s rules=%d" % (options.ours, sha256(options.ours), len(ours)),
        "# 判据：键 = (类名, 成员名, 描述符)；只有「我们这条不存在」或「我们的档位更窄」才进本文件。",
        "# 应用时机：host/UpstreamWidening —— 装配期按模组字节码里的引用判需求，没需求一条都不应用。",
        "# entries=%d" % len(extra),
        "",
    ]
    lines.extend(row["raw"] for row in extra)
    text = NL.join(lines) + NL
    os.makedirs(os.path.dirname(os.path.expanduser(options.out)), exist_ok=True)
    with io.open(os.path.expanduser(options.out), "w", encoding="utf-8", newline="") as handle:
        handle.write(text)
    print("WROTE entries=%d upstream=%d ours=%d" % (len(extra), len(upstream), len(ours)))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
