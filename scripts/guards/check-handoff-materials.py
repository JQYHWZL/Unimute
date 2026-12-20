#!/usr/bin/env python3
"""交接材料闸：`handoffs/` 与 `reports/` 这两个目录本身不许进仓。

判据（三条，缺一条这个闸就只是个建议）：

  1. **目录禁令**：`handoffs/` 与 `reports/` 下不许有任何受跟踪文件。不是「新名字要登记」，
     是这两个目录本身不该存在——登记册时代已经证明：只要目录还在，下一个 `handoffs/test-<sha>.md`
     就会有人放进来，而「登记一行谁在用」只能延缓，不能阻止。
  2. **写不进去**：工作树里这两个目录若还存在（哪怕未跟踪），也一律红——否则下一次 `git add -A`
     就把它们带进来了。
  3. **引用禁令**：任何受跟踪文件里都不许出现仓库相对路径式的 `handoffs/<名字>.<扩展>` 引用。
     文件搬走了、javadoc 还指着旧路径，读起来和指向一份存在的证据一模一样，而没有任何工具会喊。

为什么这三条要一起：前两条管「东西搬出去」，第三条管「引用跟着搬」，只做前两条的结果是
一份指向虚空的产品 javadoc——那比留着一份过期材料更难查（材料至少还能读）。

## 唯一的两处例外，都写在代码里、都带理由

- `PENDING_CONTRACT`：`contracts/compat.json` 的 `tsvColumns` 条目按**路径 + 字节**算 sha256
  （`CompatContract#digest`），而它的源是一份 Markdown；那份文档正文里还引着同族的表。整族搬走
  必须连 `sha256` 一起重算，那是冻结线的活（`./gradlew freezeContract`），不归这个闸。它们出现在
  输出里就是提醒「这一族还欠一次重算」，重算完删掉这一段。
- `SKIP_*`：`contracts/**` 与 `records/**` 是**逐字节冻结的历史记录**（冻结链条目用前一条的哈希串起来），
  里面写着当年 `handoffs/` 下某个文件名，那是在记录历史，不是指向今天；改它就是改历史。
  `DecisionRecordValidator` 是同一条规则的校验器（它按前缀判断证据锚点），随记录一起不动。

用法：
    python3 scripts/guards/check-handoff-materials.py             # 判当前树
    python3 scripts/guards/check-handoff-materials.py --root DIR  # 判别的树（夹具用）

退出码：0 全过；1 有违规；2 用法错或环境不对。
"""

from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys

BANNED_DIRS = ("handoffs", "reports")

# 契约哈希源的整族（见模块注释第一处例外）。重算之后这一段就该删掉。
PENDING_CONTRACT = (
    "handoffs/refmatrix-report.md",
    "handoffs/refmatrix.tsv",
    "handoffs/refmatrix-verdict.tsv",
    "handoffs/refmatrix-meta.txt",
    "handoffs/batch-Bprime.list",
    "handoffs/batchload-B-dedup.txt",
)

# 闸自身与它的夹具要能写出「这个目录不该存在」；CI 里那一步的注释是闸的调用点。
ALLOWED_REFERRERS = {
    "scripts/guards/check-handoff-materials.py",
    "scripts/tests/handoff-materials-gate.sh",
    ".github/workflows/ci.yml",
}

# 契约哈希源那一族的说明书：里面写的三张表就是 PENDING_CONTRACT 里的表，
# 它们与那份报告同批搬走（`tools/refmatrix/README.md` 的路径随同一次重算改）。
PENDING_REFERRERS = {
    "tools/refmatrix/README.md",
}

# 逐字节冻结的历史记录与它的校验器（见模块注释第二处例外）。
SKIP_PREFIXES = ("contracts/", "records/")
SKIP_FILES = {
    "src/main/java/dev/unimute/decision/DecisionRecordValidator.java",
}

# 与旧引用闸同一条判据：前面紧贴字母/数字/下划线/点/横线/斜杠就不算（存档路径
# `~/.capy/drive/.../handoffs-archive/` 后面接的是相对名，绝对路径里的 `/handoffs/` 也不是仓库引用）。
TOKEN = re.compile(r"(?<![A-Za-z0-9_./-])handoffs/[A-Za-z0-9_.-]+\.(?:md|tsv|txt|list)")


def tracked_files(root: str) -> list[str]:
    top = subprocess.run(["git", "-C", root, "rev-parse", "--show-toplevel"],
                         capture_output=True, text=True)
    if top.returncode == 0 and os.path.realpath(top.stdout.strip()) == os.path.realpath(root):
        listed = subprocess.run(["git", "-C", root, "ls-files"],
                                capture_output=True, text=True, check=True).stdout
        return [line for line in listed.split("\n") if line]
    found: list[str] = []
    for directory, subdirs, names in os.walk(root):
        subdirs[:] = [d for d in subdirs if d != ".git"]
        for name in names:
            found.append(os.path.relpath(os.path.join(directory, name), root).replace(os.sep, "/"))
    return sorted(found)


def untracked_leftovers(root: str) -> list[str]:
    """工作树里这两个目录若还存在，列出来（受跟踪的不重复报，上面已经报过）。"""
    leftovers: list[str] = []
    for banned in BANNED_DIRS:
        directory = os.path.join(root, banned)
        if not os.path.isdir(directory):
            continue
        for current, _subdirs, names in os.walk(directory):
            for name in names:
                leftovers.append(os.path.relpath(os.path.join(current, name), root).replace(os.sep, "/"))
    return sorted(leftovers)


def read_text(path: str) -> str:
    try:
        with open(path, "rb") as handle:
            raw = handle.read()
    except OSError:
        return ""
    if b"\x00" in raw[:8192]:
        return ""
    return raw.decode("utf-8", errors="replace")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", default=None, help="判这棵树（夹具用），缺省是仓根")
    args = parser.parse_args()

    root = os.path.abspath(args.root) if args.root else os.path.abspath(
        os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
    if not os.path.isdir(root):
        print("根目录不存在: %s" % root, file=sys.stderr)
        return 2

    files = tracked_files(root)
    failed = 0
    pending = 0

    def fail(kind: str, detail: str) -> None:
        nonlocal failed
        print("HANDOFF_MATERIALS FAIL kind=%s %s" % (kind, detail))
        failed += 1

    tracked = set(files)

    # 判据 1：目录禁令
    for path in files:
        if not path.startswith(tuple(d + "/" for d in BANNED_DIRS)):
            continue
        if path in PENDING_CONTRACT:
            print("HANDOFF_MATERIALS PENDING path=%s why=契约哈希源整族，随下一次 freezeContract 搬走并重算 sha256" % path)
            pending += 1
            continue
        fail("forbidden-dir", "path=%s detail=%s/ 不许有任何文件；材料放本地存档，表放 libs/，文档放 docs/" % (path, path.split("/")[0]))

    # 判据 2：目录还在（未跟踪的也算）
    for path in untracked_leftovers(root):
        if path in tracked:
            continue
        fail("leftover", "path=%s detail=目录还在，下一次 git add -A 会把它带进来" % path)

    # 判据 3：引用禁令
    scanned = 0
    for path in files:
        if (path in ALLOWED_REFERRERS or path in PENDING_CONTRACT
                or path in PENDING_REFERRERS or path in SKIP_FILES):
            continue
        if path.startswith(SKIP_PREFIXES):
            continue
        text = read_text(os.path.join(root, path))
        if "handoffs/" not in text:
            continue
        scanned += 1
        for number, line in enumerate(text.splitlines(), 1):
            for token in TOKEN.findall(line):
                fail("stale-reference", "path=%s:%d token=%s detail=仓库里不许再引用 handoffs/ 下的文件；"
                                        "表搬 libs/、文档搬 docs/、一次性材料进存档后把指向也改掉" % (path, number, token))

    if failed:
        print("HANDOFF_MATERIALS failed=%d pending=%d files=%d" % (failed, pending, len(files)))
        return 1

    print("HANDOFF_MATERIALS ok pending=%d files=%d banned=handoffs/,reports/ refs=0"
          % (pending, len(files)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
