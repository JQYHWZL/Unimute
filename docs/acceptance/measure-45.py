#!/usr/bin/env python
# 把一批 `--run` 日志一次算成：逐件判决（复用 check-true-pass.py 的判据）+ 根因码计数 + 汇总。
# 纯 Python，不起任何 JVM —— 统一构建窗口里只需要：跑 run-45.sh 出日志，再跑这一条。
#
# 用法：
#   python docs/acceptance/measure-45.py --spec spec.tsv --manifest scripts/corpus-1201.tsv \
#          [--out docs/acceptance/summary-45.tsv] [--causes docs/acceptance/causes.tsv]
#
# spec.tsv：每行 `<组>\t<件名>\t<日志路径>`（run-45.sh 的产物按组放，日志就在 <out>/logs/<label>.stdout）。
import argparse
import importlib.util
import io
import os
import re
import sys
from contextlib import redirect_stdout

HERE = os.path.dirname(os.path.abspath(__file__))
spec_mod = importlib.util.spec_from_file_location("ctp", os.path.join(HERE, "check-true-pass.py"))
ctp = importlib.util.module_from_spec(spec_mod)
spec_mod.loader.exec_module(ctp)


def read(path):
    return ctp.read_text(path)


def causes_of(text, mods, artifact):
    """按件归因的根因码：只数与本件 modId / 制品名绑定的行。"""
    out = {}
    for line in text.splitlines():
        if line.startswith("DEBT "):
            m = re.search(r"：([A-Z_]+) 模组=([a-z0-9_-]+)", line)
            if m and m.group(2) in mods:
                out[m.group(1)] = out.get(m.group(1), 0) + 1
        elif line.startswith("refusal "):
            m = re.search(r"refusal (\w+)/(\w+)", line)
            if not m:
                continue
            subj = re.search(r"subject=([^ ]+)", line)
            if (subj and any(subj.group(1).startswith(mi) or mi in subj.group(1) for mi in mods)) \
                    or artifact in line:
                key = m.group(1) + "/" + m.group(2)
                out[key] = out.get(key, 0) + 1
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--spec", required=True)
    ap.add_argument("--manifest", required=True)
    ap.add_argument("--out", default=os.path.join(HERE, "summary-45.tsv"))
    ap.add_argument("--causes", default=os.path.join(HERE, "causes.tsv"))
    ap.add_argument("--mode", default="group", choices=["single", "group"],
                    help="single = 逐件独立集合（每件一个 JVM）；group = 整组一次装")
    a = ap.parse_args()

    rows, causing = [], {}
    for line in open(a.spec, encoding="utf-8"):
        line = line.rstrip("\n")
        if not line or line.startswith("#"):
            continue
        group, artifact, log = line.split("\t")
        if not os.path.isfile(log):
            rows.append((group, artifact, "LOG_MISSING", "", "", 0))
            continue
        buf = io.StringIO()
        with redirect_stdout(buf):
            rc = ctp.check_log(log, None, 0, artifact, a.mode)
        first = buf.getvalue().splitlines()[0]
        verdict = "TRUE_PASS" if rc == 0 else "NOT_TRUE_PASS"
        reasons = ""
        m = re.search(r"reasons=(.*)$", first)
        if m:
            reasons = m.group(1)
        text = read(log)
        mods = []
        for l in text.splitlines():
            if l.startswith("PASS " + artifact + " ") or (
                    l.startswith("verdict artifact=") and ("artifact=" + artifact + " ") in l):
                mm = re.search(r" mods=([^ ]*)", l)
                if mm:
                    mods = [x for x in mm.group(1).split(",") if x]
                break
        cs = causes_of(text, mods, artifact)
        for code, n in cs.items():
            causing.setdefault(code, {"artifacts": set(), "count": 0})
            causing[code]["artifacts"].add(artifact)
            causing[code]["count"] += n
        gaps = ""
        for l in text.splitlines():
            if l.startswith("artifact ") and ("file=" + artifact) in l:
                g = re.search(r"gaps=(\d+)", l)
                gaps = g.group(1) if g else ""
                break
        rows.append((group, artifact, verdict, reasons, gaps, sum(cs.values())))

    with open(a.out, "w", encoding="utf-8", newline="\n") as f:
        f.write("group\tartifact\tverdict\treasons\tgaps\tcause_lines\n")
        for r in rows:
            f.write("\t".join(str(x) for x in r) + "\n")

    with open(a.causes, "w", encoding="utf-8", newline="\n") as f:
        f.write("code\tartifacts\tlines\tartifact_names\n")
        for code, v in sorted(causing.items(), key=lambda kv: -kv[1]["count"]):
            f.write(f"{code}\t{len(v['artifacts'])}\t{v['count']}\t{','.join(sorted(v['artifacts']))}\n")

    tp = sum(1 for r in rows if r[2] == "TRUE_PASS")
    print(f"MEASURE artifacts={len(rows)} true_pass={tp} not_pass={len(rows) - tp}")
    for r in rows:
        if r[2] == "TRUE_PASS":
            print("TP " + r[1])
    print("causes:", len(causing), "codes ->", a.causes)


if __name__ == "__main__":
    main()
