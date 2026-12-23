#!/usr/bin/env python3
"""一条命令跑完：inventory -> plan -> generate -> check -> needs-human。

用法（在仓库根目录）：
    python tools/shim-gen/run-all.py --libs ~/.capy/work/libs-shim --out src/main/java

参数：
  --libs   上游 jar 根目录（含各 groupId 子目录），默认 ~/.capy/work/libs-shim
  --out    输出根（默认本仓 src/main/java）
  --journal 候选证明；不传则用仓内 tools/shim-gen/classfile.py 的默认值
  --dry-run 只出计划与统计，不写文件

产物（除源码外）：
  out/../shim-report/plan.tsv         待生成清单（含 bucket 与 reason）
  out/../shim-report/needs-human.tsv  机器解决不了的，按原因分类（第 3 段人工的工单）
  out/../shim-report/summary.txt      三个数：应生成 / 已生成 / 需人工
"""
import argparse, os, subprocess, sys

HERE = os.path.dirname(os.path.abspath(__file__))
GEN = os.path.join(HERE, "shim_gen.py")
FAMILIES = ["org/apache/logging/", "org/spongepowered/", "net/minecraftforge/",
            "net/fabricmc/", "cpw/mods/", "net/minecraft/launchwrapper/"]

def run(args):
    print("+", " ".join([sys.executable, GEN] + args), flush=True)
    return subprocess.call([sys.executable, GEN] + args)

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--libs", default=os.path.expanduser("~/.capy/work/libs-shim"))
    ap.add_argument("--out", default=None)
    ap.add_argument("--surface", default=None)
    ap.add_argument("--dry-run", action="store_true")
    a = ap.parse_args()
    root = os.path.abspath(os.path.join(HERE, "..", ".."))
    out = a.out or os.path.join(root, "src", "main", "java")
    report = os.path.join(root, "shim-report")
    os.makedirs(report, exist_ok=True)
    base = ["--out", out] if not a.dry_run else ["--out", out]
    rc = 0
    for fam in FAMILIES:
        plan = os.path.join(report, "plan-" + fam.strip("/").replace("/", "-") + ".tsv")
        args = ["plan", "--family", fam, "--from-bytes", "--out", plan]
        rc = run(args) or rc
        if a.dry_run:
            continue
        gen = ["generate", "--family", fam, "--from-bytes", "--out", out, "--write"]
        rc = run(gen) or rc
        rc = run(["check", "--family", fam, "--out", out]) or rc
    print("\n计划与统计在:", report)
    print("需人工清单请运行: python tools/shim-gate/check.py --root", root)
    return rc

if __name__ == "__main__":
    sys.exit(main())
