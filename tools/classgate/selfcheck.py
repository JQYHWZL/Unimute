#!/usr/bin/env python3
"""判据自检：两条方向各一组用例，**不做「跑一遍看看数字」那种自证**。

正方向（该抓的真抓到）：
| 用例 | 期望分档 |
| --- | --- |
| 引用一个存在的垫片类 | OK_SHIM |
| 引用垫片包里不存在的类 | SHIM_CLASS_ABSENT |
| 引用一个辅助类（另一件制品提供） | OK_SIBLING |
| 引用一个 mojmap 名、表里有行、目标 jar 里有 | OK_XVER |
| 引用一个 mojmap 名、表里没有行、目标 jar 里也没有 | XVER_CLASS_ABSENT |
| 引用一个 JDK 类 | OK_JDK |
| 引用一个上游随包库的类，但库里没给 | LIB_ABSENT |
| 引用自己命名空间里没打进来的类 | SELF_SCOPE_ABSENT |
| 垫片树自己的 import 指向不存在的类 | SHIM_SELF_ABSENT |

反方向（**真正要紧的那一向**）：一件只引用 JDK 与自己类的制品必须**一条发现都没有**、退出码 0。
只做正方向的判据，从来没在「误杀」上响过；而误杀会让闸门被关掉，那等于没有闸门。

用法：
    python3 tools/classgate/selfcheck.py --host libs/minecraft-1.20.1-intermediary.jar \
        --mappings libs/maps/mojmap-intermediary-a577a487.tiny --shims src/main/java
"""

from __future__ import annotations

import argparse
import json
import os
import subprocess
import sys
import tempfile
import zipfile

import classwriter

HERE = os.path.dirname(os.path.abspath(__file__))

CASES = {
    # 类名 -> 期望分档
    "net/minecraftforge/eventbus/api/Event": "OK_SHIM",
    "net/minecraftforge/eventbus/api/NoSuchEvent": "SHIM_CLASS_ABSENT",
    "helper/Provided": "OK_SIBLING",
    "net/minecraft/server/MinecraftServer": "OK_HOST",
    "com/mojang/blaze3d/vertex/PoseStack": "OK_XVER",
    "net/minecraft/world/level/NoSuchThing": "XVER_CLASS_ABSENT",
    "java/util/List": "OK_JDK",
    "com/electronwill/nightconfig/core/Config": "OK_EXTERNAL",
    "org/apache/commons/lang3/StringUtils": "LIB_ABSENT",
    "demo/probe/mod/MissingOwnClass": "SELF_SCOPE_ABSENT",
}


def write_jar(path: str, classes: dict[str, bytes]) -> None:
    with zipfile.ZipFile(path, "w") as jar:
        for name, data in classes.items():
            jar.writestr(name.replace(".", "/") + ".class", data)


def build_inputs(workdir: str) -> tuple[str, str, str]:
    main = {}
    refs = list(CASES)
    for index in range(4):   # 让 `demo/probe/mod/` 成为一个「成片的自有包」（判据要求 ≥3 个类）
        main["demo.probe.mod.Own%d" % index] = classwriter.build("demo/probe/mod/Own%d" % index)
    main["demo.probe.mod.Probe"] = classwriter.build("demo/probe/mod/Probe", class_refs=refs,
                                                     descriptor_refs=["net/minecraft/world/level/NoSuchThing"])
    write_jar(os.path.join(workdir, "probe.jar"), main)

    write_jar(os.path.join(workdir, "helper.jar"),
              {"helper.Provided": classwriter.build("helper/Provided")})

    shimtree = os.path.join(workdir, "shims")
    os.makedirs(os.path.join(shimtree, "net/minecraftforge/fake"), exist_ok=True)
    with open(os.path.join(shimtree, "net/minecraftforge/fake/Broken.java"), "w", encoding="utf-8") as handle:
        # 跨包 import：同包引用 Java 里不用 import，写出来也不是「链接期需要」的证据
        handle.write("package net.minecraftforge.fake;\n"
                     "import net.minecraftforge.other.Gone;\n"
                     "public class Broken { }\n")
    return (os.path.join(workdir, "probe.jar"), os.path.join(workdir, "helper.jar"), shimtree)


def run_gate(args: list[str]) -> tuple[int, dict]:
    out = tempfile.mkdtemp(prefix="classgate-selfcheck-")
    verdicts_tsv = os.path.join(out, "verdicts.tsv")
    command = ([sys.executable, os.path.join(HERE, "classgate.py")] + args
               + ["--emit-verdicts", verdicts_tsv, "--out", out])
    result = subprocess.run(command, capture_output=True, text=True)
    report_path = os.path.join(out, "classgate-report.json")
    if not os.path.isfile(report_path):
        print(result.stdout)
        print(result.stderr, file=sys.stderr)
        raise SystemExit("自检失败：闸门没有产出报表（退出码 %d）" % result.returncode)
    with open(report_path, "r", encoding="utf-8") as handle:
        report = json.load(handle)
    report["_verdicts"] = {}
    with open(verdicts_tsv, "r", encoding="utf-8") as handle:
        next(handle)
        for line in handle:
            code, name, artifact, detail = line.rstrip("\n").split("\t")
            report["_verdicts"].setdefault(name, {})[artifact] = code
    return result.returncode, report


def bucket_of(report: dict, name: str) -> str:
    """全表里查这条引用的分档（OK_* 不在「发现」里，只能从全表看）。"""
    codes = set(report["_verdicts"].get(name, {}).values())
    if not codes:
        return "<无记录>"
    if len(codes) > 1:
        return "多个分档：%s" % ",".join(sorted(codes))
    return codes.pop().split("|")[0]


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="classgate 判据自检")
    parser.add_argument("--host", required=True)
    parser.add_argument("--mappings", required=True)
    parser.add_argument("--shims", required=True, help="真实垫片树（正方向里要判 OK_SHIM）")
    args = parser.parse_args(argv)

    workdir = tempfile.mkdtemp(prefix="classgate-fixtures-")
    probe, helper, broken_shims = build_inputs(workdir)
    base = ["--host", args.host, "--mappings", args.mappings, "--namespace", "mojmap"]

    failures: list[str] = []

    # 正方向：每一条用例的分档必须**逐字相等**
    code, report = run_gate(base + ["--artifact", probe, "--artifact", helper, "--shims", args.shims])
    for name, expected in CASES.items():
        actual = bucket_of(report, name)
        if actual != expected:
            failures.append("%s 期望 %s，实得 %s" % (name, expected, actual))
    if code == 0:
        failures.append("正方向里有发现，闸门却返回 0（应返回 1）")

    # 垫片树断链：换成一棵故意断链的树，闭包判据必须响
    code, report = run_gate(base + ["--artifact", probe, "--shims", broken_shims])
    if bucket_of(report, "net/minecraftforge/other/Gone") != "SHIM_SELF_ABSENT":
        failures.append("垫片树断链没有被判成 SHIM_SELF_ABSENT")

    # 反方向：只引用 JDK 与自己类的制品必须零发现
    clean = os.path.join(workdir, "clean.jar")
    write_jar(clean, {
        "demo/clean/proj/Ok0": classwriter.build("demo/clean/proj/Ok0", class_refs=["java/util/List"]),
        "demo/clean/proj/Ok1": classwriter.build("demo/clean/proj/Ok1", class_refs=["demo/clean/proj/Ok0"]),
    })
    empty_shims = os.path.join(workdir, "empty-shims")
    os.makedirs(empty_shims, exist_ok=True)
    code, report = run_gate(base + ["--artifact", clean, "--shims", empty_shims])
    # 只看这件制品自己的发现：垫片树断链与制品无关，不许算在它头上
    leftover = {}
    for code_, entries in report["buckets"].items():
        mine = [entry for entry in entries if os.path.basename(clean) in entry["artifacts"]]
        if mine:
            leftover[code_] = mine
    if leftover:
        failures.append("干净制品被判出发现：%s" % json.dumps(leftover, ensure_ascii=False)[:300])
    if code != 0:
        failures.append("干净制品的退出码是 %d（应为 0）" % code)

    if failures:
        print("selfcheck FAIL")
        for failure in failures:
            print("  - " + failure)
        return 1
    print("selfcheck PASS 用例=%d（正方向 %d + 断链 1 + 反方向 1）"
          % (len(CASES) + 2, len(CASES)))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
