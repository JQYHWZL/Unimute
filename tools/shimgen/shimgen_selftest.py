#!/usr/bin/env python3
"""反证：`shimgen` 读不到 git 时必须停，不许当成「没有这个 ref / 没有这个分支」。

样本是一个**不是 git 仓库**的临时目录，把 `shimgen.REPO` 指过去，三个读取点各问一次。
修前它们都静默返回空值：空集合会让生成器给已存在的类再造一份桩，空表会让 `also_refs`
悄悄少几个 ref，空串会让「排除当前分支」失效——三种失误都不报错、都产出看起来正常的文件。

    python tools/shimgen/shimgen_selftest.py      # 退出码 0 = 通过
"""
from __future__ import annotations

import os
import shutil
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.dont_write_bytecode = True
import shimgen  # noqa: E402


def expect_git_unavailable(label: str, action, failures: list[str]) -> None:
    try:
        value = action()
    except shimgen.GitUnavailable as exc:
        if "失败" not in str(exc):
            failures.append("%s 的异常消息没说清是哪条命令失败：%r" % (label, str(exc)))
        return
    except Exception as exc:  # 别的异常也算红：判据必须是那一个可识别的失败
        failures.append("%s 抛的是 %s，不是 GitUnavailable：%r" % (label, type(exc).__name__, exc))
        return
    failures.append("%s 没有抛：读不到 git 却返回了 %r（空值会被当成「不存在」）" % (label, value))


def main() -> int:
    root = tempfile.mkdtemp(prefix="shimgen-selftest-")
    failures: list[str] = []
    original = shimgen.REPO
    try:
        shimgen.REPO = root  # 一个不是 git 仓库的目录
        expect_git_unavailable("current_branch()", shimgen.current_branch, failures)
        expect_git_unavailable("discover_refs()", lambda: shimgen.discover_refs("refs/remotes/origin/unim117/"),
                               failures)
        expect_git_unavailable("repo_classes()", lambda: shimgen.repo_classes(["origin/main"]), failures)
    finally:
        shimgen.REPO = original
        shutil.rmtree(root, ignore_errors=True)

    if failures:
        print("反证失败（%d 条）：" % len(failures))
        for failure in failures:
            print("  - " + failure)
        return 1
    print("shimgen 反证通过：三个 git 读取点在读不到时都停下")
    return 0


if __name__ == "__main__":
    sys.exit(main())
