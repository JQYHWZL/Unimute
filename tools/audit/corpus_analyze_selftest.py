#!/usr/bin/env python3
"""反证：`corpus_analyze.py` 必须把「我们没读到 jar」与「这个制品没有 modid」分在两栏。

样本全部在临时目录里现造，跑完删掉：
- 一件**坏 jar**（文本文件冒充 .jar）：`zipfile` 打不开 —— 此前它被读成 `ids=[]`，
  与「读到了、里面没有 modid」一模一样，于是归因会指向制品；
- 一件**正常 jar**（带 `fabric.mod.json`）：id 必须读出来；
- 一件**描述符在但坏掉**（`fabric.mod.json` 不是 json）：既不是「没有 id」也不是「jar 读不出」，要单独标。

判据是报表里的文本，不是内部函数：脚本跑出来的 `.tsv` 与 stdout 里必须有那两处提示。
用 `python tools/audit/corpus_analyze_selftest.py` 跑；退出码 0 = 通过。
"""
from __future__ import annotations

import json
import os
import shutil
import subprocess
import sys
import tempfile
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
TOOL = os.path.join(HERE, "corpus_analyze.py")


def make_jar(path: str, descriptor: dict | None, raw_descriptor: str | None) -> None:
    with zipfile.ZipFile(path, "w") as archive:
        if descriptor is not None:
            archive.writestr("fabric.mod.json", json.dumps(descriptor))
        if raw_descriptor is not None:
            archive.writestr("fabric.mod.json", raw_descriptor)


def main() -> int:
    root = tempfile.mkdtemp(prefix="corpus-analyze-selftest-")
    failures: list[str] = []
    try:
        out = os.path.join(root, "out")
        raw = os.path.join(root, "raw")
        jars = os.path.join(root, "jars")
        for directory in (out, raw, jars):
            os.makedirs(directory, exist_ok=True)

        good = os.path.join(jars, "good.jar")
        make_jar(good, {"id": "goodmod", "version": "1.0"}, None)
        broken = os.path.join(jars, "broken.jar")
        with open(broken, "w", encoding="utf-8") as handle:
            handle.write("这不是一个 jar")
        bad_descriptor = os.path.join(jars, "baddesc.jar")
        make_jar(bad_descriptor, None, "{ 这不是 json")

        with open(os.path.join(out, "artifacts.tsv"), "w", encoding="utf-8") as handle:
            handle.write("group\tname\tpath\tpresent\tloaders\tdesc\n")
            handle.write("A\tgoodmod.jar\t%s\t1\tfabric\tok\n" % good)
            handle.write("A\tbroken.jar\t%s\t1\tfabric\t坏 jar\n" % broken)
            handle.write("A\tbaddesc.jar\t%s\t1\tfabric\t坏描述符\n" % bad_descriptor)

        # 三件都给一份「跑了、PASS」的日志：这样 status 不会因为缺日志而变，判据只看 ids 那一栏。
        for tag in ("goodmod.jar", "broken.jar", "baddesc.jar"):
            with open(os.path.join(raw, tag + ".txt"), "w", encoding="utf-8") as handle:
                handle.write("PASS set=1 artifacts=3\nEXIT=0\n")

        completed = subprocess.run(
            [sys.executable, TOOL, out, raw, "selftest", "each", "3", "0"],
            capture_output=True, text=True, encoding="utf-8", errors="replace")
        if completed.returncode != 0:
            failures.append("分析器退出码非 0：%s\n%s" % (completed.returncode, completed.stderr))

        report_path = os.path.join(out, "corpus-selftest-each.tsv")
        if not os.path.exists(report_path):
            failures.append("没有生成报表：%s" % report_path)
            report = ""
        else:
            with open(report_path, encoding="utf-8") as handle:
                report = handle.read()

        rows = {}
        for line in report.splitlines():
            if line.startswith("#") or not line.strip():
                continue
            cells = line.split("\t")
            rows[cells[1]] = cells
        if "goodmod.jar" not in rows:
            failures.append("报表里没有正常那件：%s" % list(rows))
        else:
            if rows["goodmod.jar"][9] != "goodmod":
                failures.append("正常 jar 的 id 读错了：ids=%r" % rows["goodmod.jar"][9])

        if "broken.jar" not in rows:
            failures.append("报表里没有坏 jar 那件")
        else:
            note = rows["broken.jar"][-1]
            if "ids 未取到" not in note:
                failures.append("坏 jar 的备注里没有「ids 未取到」——它又被读成「没有 modid」了：note=%r" % note)
            if rows["broken.jar"][9]:
                failures.append("坏 jar 的 ids 栏必须是空的（不许编一个 id）：%r" % rows["broken.jar"][9])

        if "baddesc.jar" not in rows:
            failures.append("报表里没有坏描述符那件")
        else:
            note = rows["baddesc.jar"][-1]
            if "ids 未取到" not in note:
                failures.append("坏描述符的备注里没有「ids 未取到」：note=%r" % note)

        if "ids 未取到 2 件" not in completed.stdout:
            failures.append("stdout 没有单独计数那两件：\n%s" % completed.stdout)
        if "不是「制品没有 modid」" not in completed.stdout:
            failures.append("stdout 没有把那两件事分开说：\n%s" % completed.stdout)
    finally:
        shutil.rmtree(root, ignore_errors=True)

    if failures:
        print("反证失败（%d 条）：" % len(failures))
        for failure in failures:
            print("  - " + failure)
        return 1
    print("corpus_analyze 反证通过：坏 jar / 坏描述符 / 正常 jar 三栏分开")
    return 0


if __name__ == "__main__":
    sys.exit(main())
