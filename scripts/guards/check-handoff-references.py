#!/usr/bin/env python3
"""交接材料引用闸：反引号里写的 `handoffs/xxx.yyy` 必须真的存在。

背景（2026-12-20，UNIM-285）：把交接材料搬出源码树之后做了一次全仓扫描——154 个
`handoffs/<名字>.<扩展>` 引用点里 33 个找不到对应文件。其中 13 条是**真引用**（剩下的
是夹具里的合成名字与生成器的 `--out` 缺省）。这类错误最难发现，因为**它不报错**：
`staticCheck` 扫的是代码形态，`ContractIntegrityTest` 比的是哈希，谁都不看
「javadoc 里那个文件名还在不在」。产品 javadoc 指向一份不存在的证据，读起来和指向一份
存在的证据一模一样。

判据（只认反引号内，两个方向都做）：

1. 受跟踪文本文件里，**反引号跨度**（`` `…` ``）或 **`{@code …}`**（javadoc 的反引号）中出现的
   `handoffs/<名字>.<md|tsv|txt|list>` 必须在受跟踪文件里存在；
2. `scripts/guards/handoff-reference-debt.tsv` 登记的名字豁免（**债**，不是通过）：每条要写
   归属层与理由，且**必须仍然被引用**——债还了（文件收回来了）或引用没了，那一行就是过期账，
   同样红。这样这份清单只会变短，不会变成免死金牌。
3. 只看**仓内活文件**：`scripts/tests/**` 与 `scripts/guards/tests/**` 下的夹具整目录跳过
   （夹具的职责就是造出不存在的名字去证明闸会拦，扫描自己的夹具等于让闸自己判自己）。
   反引号外的写法一律不管：生成器的 `--out` 缺省、`printf >` 写出的名字都不算引用。
   这条边界是刻意的——把写路径当引用会让闸天天红在假阳性上。

用法：
    python3 scripts/guards/check-handoff-references.py            # 判当前树
    python3 scripts/guards/check-handoff-references.py --root DIR # 判别的树（夹具用）

退出码：0 全过；1 有断引用/过期债；2 用法错或环境不对。
"""

from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys

# 前面不许紧贴字母/数字/下划线/点/横线/斜杠：否则存档路径 handoffs-archive/handoffs/<名字>
# 会被当成仓内引用，一段说明文字把一条真引用判红。
TOKEN = re.compile(r"(?<![A-Za-z0-9_./-])handoffs/[A-Za-z0-9_.-]+\.(?:md|tsv|txt|list)")
BACKTICK = re.compile(r"`([^`\n]+)`")
JAVADOC = re.compile(r"\{@code\s+([^}]+)\}")

# 夹具目录整目录跳过：它们的工作就是造不存在的名字（见模块头第 3 条）。
FIXTURE_PREFIXES = ("scripts/tests/", "scripts/guards/tests/")

TEXT_SUFFIXES = (
    ".java", ".md", ".sh", ".py", ".yml", ".yaml", ".json", ".ts", ".js",
    ".properties", ".gradle", ".txt", ".kt", ".toml", ".xml", ".cfg",
)

DEBT_RELATIVE = os.path.join("scripts", "guards", "handoff-reference-debt.tsv")


def tracked_files(root: str) -> list[str]:
    """受跟踪文件清单：git 仓按索引取，否则退回遍历（夹具会造一个纯目录）。"""
    try:
        top = subprocess.run(
            ["git", "-C", root, "rev-parse", "--show-toplevel"],
            capture_output=True, text=True, check=True,
        ).stdout.strip()
    except (subprocess.CalledProcessError, FileNotFoundError):
        top = ""
    if top and os.path.realpath(top) == os.path.realpath(root):
        out = subprocess.run(
            ["git", "-C", root, "ls-files", "-z"],
            capture_output=True, check=True,
        ).stdout.decode("utf-8", "replace")
        return [p for p in out.split("\0") if p]
    found = []
    for base, dirs, names in os.walk(root):
        dirs[:] = [d for d in dirs if d not in (".git", "build", ".gradle")]
        for name in names:
            found.append(os.path.relpath(os.path.join(base, name), root).replace(os.sep, "/"))
    return sorted(found)


def spans(line: str):
    """一行里所有反引号跨度：markdown ``` `…` ``` 与 javadoc `{@code …}`。"""
    for match in BACKTICK.finditer(line):
        yield match.group(1)
    for match in JAVADOC.finditer(line):
        yield match.group(1)


def read_debt(root: str) -> tuple[dict[str, tuple[str, str]], list[str]]:
    """返回 (名字 -> (归属层, 理由), 形态错的行)。文件不存在就是空债。"""
    path = os.path.join(root, DEBT_RELATIVE)
    debt: dict[str, tuple[str, str]] = {}
    bad: list[str] = []
    if not os.path.exists(path):
        return debt, bad
    with open(path, encoding="utf-8") as handle:
        for number, raw in enumerate(handle, 1):
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            parts = line.split("\t")
            if len(parts) < 3 or not parts[0].strip() or not parts[1].strip():
                bad.append("%s:%d（期望 名字<TAB>归属层<TAB>理由）" % (DEBT_RELATIVE, number))
                continue
            debt[parts[0].strip()] = (parts[1].strip(), "\t".join(parts[2:]).strip())
    return debt, bad


def main() -> int:
    parser = argparse.ArgumentParser(add_help=True)
    parser.add_argument("--root", default="")
    args = parser.parse_args()

    root = args.root or os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    root = os.path.abspath(root)
    if not os.path.isdir(root):
        print("根目录不存在: %s" % root, file=sys.stderr)
        return 2

    files = tracked_files(root)
    tracked = set(files)
    debt, bad_rows = read_debt(root)

    references: dict[str, list[str]] = {}
    for relative in files:
        if not relative.endswith(TEXT_SUFFIXES):
            continue
        if relative.startswith(FIXTURE_PREFIXES):
            continue
        absolute = os.path.join(root, relative)
        try:
            with open(absolute, encoding="utf-8", errors="replace") as handle:
                text = handle.read()
        except OSError:
            continue
        if "handoffs/" not in text:
            continue
        for number, line in enumerate(text.splitlines(), 1):
            for span in spans(line):
                for token in TOKEN.findall(span):
                    references.setdefault(token, []).append("%s:%d" % (relative, number))

    failed = 0
    for broken in bad_rows:
        print("HANDOFF_REFS FAIL kind=debt-bad-row path=%s" % broken)
        failed += 1

    for token in sorted(references):
        if token in tracked:
            continue
        where = references[token]
        if token in debt:
            owner, reason = debt[token]
            print("HANDOFF_REFS DEBT name=%s owner=%s refs=%d first=%s why=%s"
                  % (token, owner, len(where), where[0], reason[:80]))
            continue
        print("HANDOFF_REFS FAIL kind=missing path=%s referrer=%s" % (token, where[0]))
        failed += 1

    for token in sorted(debt):
        if token in tracked:
            print("HANDOFF_REFS FAIL kind=debt-resolved path=%s" % token)
            failed += 1
        elif token not in references:
            print("HANDOFF_REFS FAIL kind=debt-stale path=%s detail=没有任何地方再引用它，删掉这行" % token)
            failed += 1

    if failed:
        print("HANDOFF_REFS failed=%d refs=%d debt=%d" % (failed, len(references), len(debt)))
        return 1

    print("HANDOFF_REFS ok refs=%d files=%d debt=%d"
          % (len(references), len(files), len(debt)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
