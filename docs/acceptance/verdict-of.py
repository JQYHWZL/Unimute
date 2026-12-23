#!/usr/bin/env python
# 从一份 `LoaderMain --run` 日志里取「判决」，兼容两代行形（2026-12-23 实测两代并存）：
#
#   A 代（旧）：首行 `PASS <jar> mods=…` / `REFUSED <jar> …`，逐条 `refusal …`
#   B 代（新）：<run5> 之后产品在装载完成点补了一行
#               `verdict artifact=<jar> mods=… units=N state=PASS|LOADED_WITH_GAPS|REFUSED`
#               并把终态行扩成 `verdict FULLY_EFFECTIVE gaps=0 injection-refused=N plan-debts=M`
#
# 打印一行：`verdict=<PASS|LOADED_WITH_GAPS|REFUSED|NOT_RUN> source=<A|B> gaps=<n|-> state-line=<原文>`
# 退出码 0 = 有判决；1 = 没有判决行（记「没跑起来」，不是「被拒绝」）。
#
# 用法：python docs/acceptance/verdict-of.py <log> [<jar 名>]
import re
import sys


def read(path):
    raw = open(path, "rb").read()
    for enc in ("utf-8", "gbk", "latin-1"):
        try:
            return raw.decode(enc)
        except UnicodeDecodeError:
            continue
    return raw.decode("utf-8", "replace")


def main():
    if len(sys.argv) < 2:
        print("usage: verdict-of.py <log> [<jar>]", file=sys.stderr)
        return 2
    log = sys.argv[1]
    jar = sys.argv[2] if len(sys.argv) > 2 else ""
    text = read(log)
    lines = text.splitlines()

    # B 代：`verdict artifact=<jar> … state=<STATE>`
    state_line = ""
    for l in lines:
        if not l.startswith("verdict artifact="):
            continue
        if jar and ("artifact=" + jar + " ") not in l:
            continue
        state_line = l
        break
    if not state_line:
        for l in lines:
            if l.startswith("verdict artifact="):
                state_line = l
                break

    gaps = "-"
    for l in lines:
        if l.startswith("artifact ") and (not jar or ("file=" + jar) in l):
            m = re.search(r"gaps=(\d+)", l)
            if m:
                gaps = m.group(1)
            break

    if state_line:
        m = re.search(r" state=([A-Z_]+)", state_line)
        state = m.group(1) if m else "UNKNOWN"
        print(f"verdict={state} source=B gaps={gaps} state-line={state_line}")
        return 0

    # A 代：首行 PASS / REFUSED
    for l in lines:
        if l.startswith("PASS ") and (not jar or l.startswith("PASS " + jar + " ")):
            print(f"verdict=PASS source=A gaps={gaps} state-line={l}")
            return 0
    for l in lines:
        if l.startswith("REFUSED "):
            print(f"verdict=REFUSED source=A gaps={gaps} state-line={l}")
            return 0
    if any(l == "REFUSED" for l in lines):
        print(f"verdict=REFUSED source=A gaps={gaps} state-line=REFUSED")
        return 0
    print(f"verdict=NOT_RUN source=- gaps={gaps} state-line=<none>")
    return 1


if __name__ == "__main__":
    sys.exit(main())
