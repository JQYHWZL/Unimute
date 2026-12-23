#!/usr/bin/env python
# 逐件建档：45 件各一行「阻断点 + 归口线」，供垫片补完后立刻复跑对差。
# 只读日志，不起 JVM。归口线是**一张写死的映射表**（码 → 线），判据仍是日志本身。
#
# 用法：
#   python docs/acceptance/blockers.py --runs <run45 目录> --manifest scripts/corpus-1201.tsv \
#          --out <blockers-45.tsv>
# 输出列：artifact / state / exit / gaps / surface / first_code / codes / blocker / owner / log
import argparse
import os
import re
import sys

# 码 → 归口线。**新码不在表里就落「未归口」**，不许猜——猜错的归口比没归口更贵。
OWNER = {
    "MIXIN_TARGET_MEMBER_UNRESOLVED": "T-01 SRG成员名链",
    "MIXIN_INJECTOR_UNSUPPORTED": "T-02 MixinExtras",
    "MIXIN_PLUGIN_UNSUPPORTED": "T-03 config plugin",
    "MIXIN_REQUIRE_COUNT_UNSUPPORTED": "T-04 require=N",
    "MIXIN_TARGET_WILDCARD_UNSUPPORTED": "T-05 targets通配/命名空间",
    "MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN": "T-05 targets通配/命名空间",
    "MIXIN_REQUIRED_TARGET_UNRESOLVED": "T-06 可选目标归因",
    "MIXIN_TARGET_HOST_SHAPE_ABSENT": "T-06 可选目标归因",
    "MIXIN_TARGET_MEMBER_NOT_PROVEN": "T-06 可选目标归因",
    "MIXIN_TARGET_MEMBER_AMBIGUOUS": "T-06 可选目标归因",
    "MIXIN_TARGET_CLASS_UNRESOLVED": "T-06 可选目标归因",
    "ENTRYPOINT_SLOT_UNKNOWN": "T-07 第三方入口点槽",
    "METADATA_KEY_UNSUPPORTED": "T-08 配置键",
    "UI_LAUNCH_CHOICE_UNAVAILABLE": "T-11 无头裁决",
    "MIXIN_CONFIG_PARENT_UNSUPPORTED": "T-12 config parent",
    "LANGUAGE_ADAPTER_UNSUPPORTED": "T-13 语言适配器",
    "UNMAPPED_ANNOTATION": "T-02 MixinExtras",
    "MOD_ID_DUPLICATE": "跑批（量法）",
    "DEPENDENCY_MISSING": "素材（语料缺件）",
    "DEPENDENCY_UNRESOLVABLE": "判据（依赖解析）",
    "MOD_METADATA_MISSING": "判据（元数据）",
    "MOD_METADATA_MISSING_FIELD": "判据（元数据）",
    "MOD_METADATA_DESCRIPTOR_SUPERSEDED": "判据（元数据）",
    "TARGET_VERSION_MISMATCH": "判据（目标版本）",
    "CAPABILITY_DATA_NOT_PERSISTED": "T-14 能力数据落盘",
    "EVENT_UNMAPPED": "T-15 事件表未映射",
    "MOD_SHIM_MEMBER_ABSENT": "T-16 垫片成员缺失",
}


def read(path):
    raw = open(path, "rb").read()
    for enc in ("utf-8", "gbk", "latin-1"):
        try:
            return raw.decode(enc)
        except UnicodeDecodeError:
            continue
    return raw.decode("utf-8", "replace")


def state_of(text, jar):
    for l in text.splitlines():
        if l.startswith("verdict artifact=") and ("artifact=" + jar + " ") in l:
            m = re.search(r" state=([A-Z_]+)", l)
            return m.group(1) if m else "UNKNOWN"
    return ""


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--runs", required=True)
    ap.add_argument("--manifest", required=True)
    ap.add_argument("--out", required=True)
    a = ap.parse_args()

    runs = a.runs
    order = []
    with open(a.manifest, encoding="utf-8") as f:
        for line in f:
            p = line.rstrip("\n").split("\t")
            if len(p) >= 2 and p[0] != "group":
                order.append(p[1])

    exits = {}
    rt = os.path.join(runs, "runs.tsv")
    if os.path.isfile(rt):
        for line in open(rt, encoding="utf-8"):
            p = line.rstrip("\n").split("\t")
            if len(p) >= 6 and p[0] != "label":
                exits[p[0] + ".jar"] = p[2]

    rows = []
    for jar in order:
        label = jar[:-4] if jar.endswith(".jar") else jar
        log = os.path.join(runs, "logs", label + ".stdout")
        if not os.path.isfile(log):
            rows.append((jar, "LOG_MISSING", "", "", "", "", "", "日志缺失（没跑到）", "本线程（补跑）", log))
            continue
        text = read(log)
        state = state_of(text, jar)
        gaps = surface = ""
        for l in text.splitlines():
            if l.startswith("artifact ") and ("file=" + jar) in l:
                g = re.search(r" gaps=(\d+)", l)
                s = re.search(r" surface=([A-Za-z_]+)", l)
                gaps = g.group(1) if g else ""
                surface = s.group(1) if s else ""
                break
        codes = []
        for l in text.splitlines():
            m = re.match(r"^refusal (\w+)/(\w+)", l)
            if m:
                codes.append(m.group(2))
                continue
            m = re.search(r"^DEBT [^：]*：([A-Z_]+)", l)
            if m:
                codes.append(m.group(1))
        # 去重保序
        seen = set()
        uniq = []
        for c in codes:
            if c not in seen:
                seen.add(c)
                uniq.append(c)
        first = uniq[0] if uniq else ""
        owner = OWNER.get(first, "未归口" if first else "—（无阻断码）")
        if first in ("", None) and state == "PASS" and gaps == "0":
            owner = "—（已真通过）"
        if not first and state == "LOADED_WITH_GAPS":
            owner = "T-09 两本账（终态说零缺口、逐件说缺）"
        blocker = f"{first}" if first else (f"state={state} gaps={gaps}" if state else "无判决行")
        rows.append((jar, state or "-", exits.get(jar, ""), gaps or "-", surface or "-",
                     first or "-", ",".join(uniq[:6]) or "-", blocker, owner, log))

    with open(a.out, "w", encoding="utf-8", newline="\n") as f:
        f.write("artifact\tstate\texit\tgaps\tsurface\tfirst_code\tcodes\tblocker\towner\tlog\n")
        for r in rows:
            f.write("\t".join(str(x) for x in r) + "\n")
    print(f"blockers artifacts={len(rows)} out={a.out}")
    by = {}
    for r in rows:
        by[r[8]] = by.get(r[8], 0) + 1
    for k, v in sorted(by.items(), key=lambda kv: -kv[1]):
        print(f"  {v:3d}  {k}")


if __name__ == "__main__":
    main()
