#!/usr/bin/env python3
"""符号表 spec 的输入路径判据：**只许环境变量 token，或仓库相对路径**。

为什么要有这条用例
------------------
`specs/*.json` 曾把生成符号表要用的 jar/映射表写成 `D:/Minecraft/meta/...` 与
`C:/Users/Administrator/.capy/work/...`。生成器照读，于是「重新生成一份符号表」这件事在任何
别的机器上都做不到，而失败点落在「源 jar 不存在」——读起来像那份 jar 坏了，不像 spec 里藏了
一台机器的目录。更糟的是它把「这份输入是怎么来的」与「这台机器的布局」绑在一起，谁搬目录谁踩。

现在的判据（两条，都机判）：
  1. `source.path` / `remap.table.path` / `reference.path` 里出现盘符、`/Users/`、`/home/`
     或 `.capy` 一律红；
  2. 非仓库相对的路径必须是 `${变量名}` 形式，且生成器在变量缺失时**带码失败**（不是回落）。

用法：`python3 tools/symtab/test_specs.py`（退出码 0 = 通过）
"""

from __future__ import annotations

import json
import os
import pathlib
import re
import sys

HERE = pathlib.Path(__file__).resolve().parent
SPECDIR = HERE / "specs"

sys.path.insert(0, str(HERE))
import gen_symtab  # noqa: E402  (路径要先进 sys.path)

# 本机目录特征。与 scripts/guards/check-no-hardcoded-paths.py 同一口径，只是这里的范围是 spec。 
DEV_PATH = re.compile(r"(?<![A-Za-z0-9_)\]])[A-Za-z]:[\\/]|/Users/|/home/|\.capy")
TOKEN = re.compile(r"^\$\{[A-Za-z_][A-Za-z0-9_]*\}$")

# 里哪些键是「输入位置」。新增一类输入要一起加进来，否则它会静默绕过判据。
PATH_KEYS = (("source", "path"), ("table", "path"), ("reference", "path"))


def spec_paths(spec: dict) -> list[tuple[str, str]]:
    """(在哪一格, 值) —— 把「路径」从嵌套结构里取出来，判据只认这一个出口。"""
    found = []
    for parent, key in PATH_KEYS:
        holder = spec.get(parent)
        if isinstance(holder, dict) and key in holder:
            found.append((f"{parent}.{key}", holder[key]))
        remap = spec.get("remap")
        if isinstance(remap, dict) and parent in remap:
            holder = remap[parent]
            if isinstance(holder, dict) and key in holder:
                found.append((f"remap.{parent}.{key}", holder[key]))
    return found


def check_specs() -> list[str]:
    problems = []
    for spec_file in sorted(SPECDIR.glob("*.json")):
        spec = json.loads(spec_file.read_text(encoding="utf-8"))
        cells = spec_paths(spec)
        if not cells:
            problems.append(f"{spec_file.name}: 一个输入路径都没读到——判据的取法写错了吗")
            continue
        for where, value in cells:
            if not isinstance(value, str):
                problems.append(f"{spec_file.name}: {where} 不是字符串")
                continue
            if DEV_PATH.search(value):
                problems.append(f"{spec_file.name}: {where} 写死了本机路径：{value}")
            elif not TOKEN.match(value) and not value.startswith("libs/"):
                problems.append(
                    f"{spec_file.name}: {where} 既不是 ${{变量}} 也不是仓库相对路径：{value}")
    return problems


def check_token_failure() -> list[str]:
    problems = []
    name = "UNIMUTE_SYMTAB_TEST_TOKEN_ABSENT"
    os.environ.pop(name, None)
    try:
        gen_symtab.expand_env_tokens("${" + name + "}", "spec.source.path")
    except gen_symtab.SymtabError as failure:
        message = str(failure)
        if name not in message:
            problems.append(f"缺变量时的拒绝行没点名变量：{message}")
    else:
        problems.append("变量缺失时 expand_env_tokens 没有失败——那就是一个静默的默认值")

    os.environ[name] = "/tmp/some-jar.jar"
    try:
        got = gen_symtab.expand_env_tokens("${" + name + "}", "spec.source.path")
        if got != "/tmp/some-jar.jar":
            problems.append(f"变量设了却没展开：{got!r}")
    finally:
        os.environ.pop(name, None)
    return problems


def main() -> int:
    problems = check_specs() + check_token_failure()
    for problem in problems:
        print("SYMTAB_SPEC_FAILED " + problem)
    if problems:
        print(f"SYMTAB_SPEC_FAILED n={len(problems)}")
        return 1
    print("SYMTAB_SPEC ok")
    return 0


if __name__ == "__main__":
    sys.exit(main())
