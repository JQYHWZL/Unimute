#!/usr/bin/env bash
# 架构总图的三条判据（任一不满足即非零退出，接进批次 CI）。
#
# 为什么要有它：架构图最容易腐化的方式是「写的时候对、改代码后没人回看」——类名被改掉、层清单少一条、
# 四种图例被换成同一种形状，读图的人仍然会信。三条把它们变成会红的判据：
#   ① 每个证据里的类名都必须在仓里 `git grep` 得到（图里的方框是真实存在的类）；
#   ② MD 的层清单与 JSON 的层 id 集合、条目数一致（两份文件不许各说一套）；
#   ③ 四张图里四种形状（圆 / 矩形 / 菱形 / 圆角矩形）各至少出现一次（图例不许退化成一种）。
#
# 用法：bash scripts/arch-map-check.sh [仓库根]
set -uo pipefail

ROOT=${1:-.}
MD="$ROOT/docs/architecture-map.md"
JSON="$ROOT/docs/architecture-map.json"

[ -f "$MD" ] || { echo "ARCH_MAP_FAILED missing=$MD" >&2; exit 2; }
[ -f "$JSON" ] || { echo "ARCH_MAP_FAILED missing=$JSON" >&2; exit 2; }

python - "$ROOT" "$MD" "$JSON" <<'PY'
import json
import re
import subprocess
import sys
from pathlib import Path

sys.stdout.reconfigure(newline="\n")
root, md_path, json_path = sys.argv[1], sys.argv[2], sys.argv[3]
doc = json.loads(Path(json_path).read_text(encoding="utf-8"))
text = Path(md_path).read_text(encoding="utf-8")
problems = []

for element in doc["elements"]:
    if not element.get("partitions"):
        problems.append("no-partitions=" + element["id"])
    evidence = element["evidence"]
    if ".java" not in evidence:
        continue
    name = Path(evidence.split(":")[0]).stem
    found = subprocess.run(
        ["git", "-C", root, "grep", "-qE",
         r"(class|record|interface|enum)[[:space:]]+" + re.escape(name) + r"([^A-Za-z0-9_]|$)",
         "--", "src/main/java"],
        capture_output=True)
    if found.returncode != 0:
        problems.append("class-not-found=" + name)

declared = {layer: 0 for layer in doc["layers"]}
for element in doc["elements"]:
    declared[element["layer"]] = declared.get(element["layer"], 0) + 1
documented = {layer: int(count)
              for layer, count in re.findall(r"^\|\s*([a-z0-9.\-]+)\s*\|\s*(\d+)\s*\|\s*$", text, re.M)}
if documented != declared:
    problems.append("layers-md-vs-json documented=%s declared=%s" % (documented, declared))

diagrams = "\n".join(re.findall(r"```mermaid\n(.*?)```", text, re.S))
shapes = {
    "circle": re.compile(r"\(\("),
    "rect": re.compile(r"\[[^\]]+\]"),
    "diamond": re.compile(r"\{[^}]+\}"),
    "stadium": re.compile(r"\([^)]+\)"),
}
missing = [name for name, pattern in shapes.items() if not pattern.search(diagrams)]
if missing:
    problems.append("shapes-missing=" + ",".join(missing))

if problems:
    for problem in problems:
        print("ARCH_MAP_FAILED " + problem)
    sys.exit(1)
print("ARCH_MAP OK elements=%d layers=%d" % (len(doc["elements"]), len(declared)))
PY
