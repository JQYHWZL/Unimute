#!/usr/bin/env python3
"""dump_upstream — 把指定类的**上游成员面**打出来，并把类型/成员名换成宿主命名空间。

**这不是代码生成器**（Captain 2026-12-16 明令：不许另写一份生成逻辑）。它只做一件事：
把一个类的签名从上游 jar 里读出来，翻译成**我们宿主认识的命名空间**，供人照着手写垫片。
每个类仍然要人写 javadoc、人决定哪些成员实现哪些抛异常。

为什么需要它：forge universal jar 是「mojmap 类名 + SRG 成员名」的混血（见
`handoff-generator-defects.md`），所以类型要走 `mojmap→intermediary`、成员名要走 `srg→intermediary`，
两跳。`javap` 只给上游原名，不做这一步。

用法：
    python tools/classgate/shims/forge/dump_upstream.py \
        net.minecraftforge.common.util.TriPredicate net.minecraftforge.event.entity.EntityEvent$EntityConstructing

产物：stdout（按类分段，可直接贴在编辑窗口旁边照写）。
"""

from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(HERE, "..", "..", "..", ".."))
sys.path.insert(0, os.path.join(REPO, "tools", "shared"))
import inputs  # noqa: E402  （共享定位点在 tools/shared，路径要先进 sys.path）

# 上游 Forge jar 是**外部输入**：此前默认值写成 `~/.capy/work/libs1201/forge-…-universal.jar`，
# 于是「没给 --upstream」在本机静默用上某一轮下载的那份，在别的机器上失败点看起来像 jar 坏了。
FORGE_UPSTREAM_ENV = "UNIMUTE_FORGE_UPSTREAM"


def resolve_upstream(explicit: str | None) -> str:
    return str(inputs.resolve(
        "Forge 上游 jar（1.20.1-47.4.28-universal）",
        "用 --jar 指过去，或导出 " + FORGE_UPSTREAM_ENV + "=<jar>",
        explicit=explicit, env=FORGE_UPSTREAM_ENV, repo_root=REPO, kind="file"))


NEWLINE = "\n"
TAB = "\t"


def read_tiny(path: str) -> tuple[dict[str, str], dict[str, str]]:
    """直接读 tiny v2：类级 `c` 行与成员级 `m` 行各一张表。

    不用 `tinyv2.TinyTable`：它只装类级（`class_map`），成员级读不出来，而这一族制品偏偏是
    「mojmap 类名 + SRG 成员名」的混血，成员名必须单独走一张表。
    """
    classes: dict[str, str] = {}
    members: dict[str, str] = {}
    with open(path, encoding="utf-8") as handle:
        header = handle.readline().rstrip(NEWLINE).split(TAB)
        if header[0] != "tiny":
            raise SystemExit("%s 不是 tiny 表: %r" % (path, header))
        ns_count = len(header) - 3          # `tiny<TAB>2<TAB>0<TAB>ns0<TAB>ns1…`
        source_index = 1                     # 类行：c<TAB>名字0<TAB>名字1…
        target_index = ns_count
        for line in handle:
            line = line.rstrip(NEWLINE)
            cells = line.split(TAB)
            if cells[0] == "c" and len(cells) > target_index:
                classes[cells[source_index]] = cells[target_index]
            elif line.startswith(TAB + "m" + TAB) and len(cells) > 3 + ns_count - 1:
                # 成员行以缩进开头：split 后 cells[0] 是空串，所以只能按「以制表符+m+制表符开头」判
                members[cells[3]] = cells[3 + ns_count - 1]
    return classes, members


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("classes", nargs="+")
    parser.add_argument("--jar", default=None,
                        help="也可用 UNIMUTE_FORGE_UPSTREAM；两者都不给就是 INPUT_MISSING")
    parser.add_argument("--class-map", default=os.path.join(REPO, "libs", "maps", "mojmap-intermediary-a577a487.tiny"))
    parser.add_argument("--member-map", default=os.path.join(REPO, "libs", "maps", "srg-intermediary-a11f5271.tiny"))
    args = parser.parse_args()
    args.jar = resolve_upstream(args.jar)

    class_map, _ = read_tiny(args.class_map)
    _, member_map = read_tiny(args.member_map)
    print("# class_map=%d member_map=%d" % (len(class_map), len(member_map)))

    def class_sub(match: "re.Match[str]") -> str:
        name = match.group(0)
        return class_map.get(name, name)

    def dotted_sub(match: "re.Match[str]") -> str:
        name = match.group(0)
        mapped = class_map.get(name.replace(".", "/"))
        return mapped.replace("/", ".") if mapped else name

    def member_sub(match: "re.Match[str]") -> str:
        name = match.group(0)
        return member_map.get(name, name)

    def translate(text: str) -> str:
        text = re.sub(r"net/minecraft/[A-Za-z0-9_/$]+", class_sub, text)
        text = re.sub(r"net\.minecraft\.[A-Za-z0-9_$.]+", dotted_sub, text)
        text = re.sub(r"\bm_\d+_\b", member_sub, text)
        return text

    for cls in args.classes:
        result = subprocess.run(
            ["javap", "-p", "-s", "-constants", "-cp", args.jar, cls],
            capture_output=True, text=True, encoding="utf-8", errors="replace")
        print("=" * 100)
        print("### " + cls)
        if result.returncode != 0:
            print("!! javap 失败: " + (result.stderr or "").strip())
            continue
        for line in result.stdout.splitlines():
            print(translate(line))
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except inputs.MissingInput as failure:
        print(str(failure), file=sys.stderr)
        sys.exit(2)
