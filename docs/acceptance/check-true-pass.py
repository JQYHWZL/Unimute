#!/usr/bin/env python
# 「真通过」的机检器（判据唯一实现）。判据正文见 docs/acceptance-definition.md。
#
# 为什么是 Python 而不是一堆 grep：这台设备上每起一个 MSYS 进程约 0.5–1 秒，一条判据十几个 grep
# 会让 45 件跑到分钟级；一次进程读完日志，才是能天天跑的东西。
#
# 用法：
#   python docs/acceptance/check-true-pass.py --log <stdout> [--stderr <f>] --exit <code>
#          --artifact <jar> [--mode single|group]
#   python docs/acceptance/check-true-pass.py --table <tsv> --manifest <corpus.tsv>
#   python docs/acceptance/check-true-pass.py --self-test
# 退出码：0 通过 / 1 不通过 / 2 用法错。
import argparse
import re
import sys
import tempfile
import os

REASONS = {
    "CRASH": "stdout/stderr 出现 Exception in thread \"main\"",
    "ASSEMBLE_ONLY": "只跑到 --assemble-only 的停点",
    "NO_PASS_LINE": "没有本件的 PASS 行",
    "MODS_EMPTY": "mods= 为空（空跑不算）",
    "NO_GAPS_LINE": "没有 `artifact … file=<件>` 行",
    "GAPS_POSITIVE": "制品行 gaps>0",
    "MOD_GAPS_POSITIVE": "逐模组行 gaps>0",
    "INJECTION_REFUSED": "单件模式下注入面有拒绝",
    "REFUSED_THIS_ARTIFACT": "本件被拒绝",
    "NO_EVIDENCE": "没有本件 modId 的执行/注册/订阅/注入证据行",
    "NO_LOAD_VERDICT": "没有 verdict 行（装载面没跑到）",
    "EXIT_NONZERO": "退出码非 0",
    "DID_NOT_RUN_TAG": "退出码非 0 且无判决行：记「没跑起来」",
}


def read_text(path):
    raw = open(path, "rb").read()
    for enc in ("utf-8", "gbk", "latin-1"):
        try:
            return raw.decode(enc)
        except UnicodeDecodeError:
            continue
    return raw.decode("utf-8", "replace")


def check_log(log, errlog, rc, artifact, mode):
    text = read_text(log)
    if errlog and os.path.isfile(errlog):
        text += "\n" + read_text(errlog)
    lines = text.splitlines()
    fails, details = [], []

    def chk(reason, ok, detail=""):
        if not ok:
            fails.append(reason)
            details.append(f"{reason}: {detail or REASONS[reason]}")

    chk("CRASH", not any(l.startswith('Exception in thread "main"') for l in lines))
    chk("ASSEMBLE_ONLY", not any(l.startswith("assemble-only reached=") for l in lines))

    pass_line = ""
    for l in lines:
        if l.startswith("PASS " + artifact + " "):
            pass_line = l
            break
    if not pass_line:
        for l in lines:
            if l.startswith("PASS "):
                pass_line = l
                break
    chk("NO_PASS_LINE", bool(pass_line))
    mods = []
    m = re.search(r" mods=([^ ]*)", pass_line)
    if m:
        mods = [x for x in m.group(1).split(",") if x]
    chk("MODS_EMPTY", bool(mods), f"mods={mods}")

    artifact_line = ""
    for l in lines:
        if l.startswith("artifact ") and ("file=" + artifact) in l:
            artifact_line = l
            break
    chk("NO_GAPS_LINE", bool(artifact_line))
    gaps = None
    m = re.search(r"gaps=(\d+)", artifact_line)
    if m:
        gaps = int(m.group(1))
    chk("GAPS_POSITIVE", gaps == 0, f"gaps={gaps}")

    for mid in mods:
        for l in lines:
            if l.startswith("mod " + mid + " "):
                mg = re.search(r"gaps=(\d+)", l)
                chk("MOD_GAPS_POSITIVE", bool(mg) and mg.group(1) == "0", f"mod {mid}: {l[:120]}")
                break

    if mode == "single":
        inj = next((l for l in lines if l.startswith("injection applied=")), "")
        if inj:
            mi = re.search(r"refused=(\d+)", inj)
            chk("INJECTION_REFUSED", not mi or mi.group(1) == "0", inj)

    refused = next((l for l in lines if l.startswith("REFUSED " + artifact + " ")), "")
    chk("REFUSED_THIS_ARTIFACT", not refused, refused[:160])
    if mode == "single" and not refused:
        chk("REFUSED_THIS_ARTIFACT", not any(l.startswith("refusal ") for l in lines))

    evidence = ""
    pats = [re.compile(p) for p in (
        r"^executed {id}@", r"^registered .*@{id}", r"^subscribed .*@{id}",
        r"^clientHook .*@{id}", r"^APPLIED .*{id}", r"^LOCATED .*{id}")]
    for mid in mods:
        for l in lines:
            if any(p.pattern.format(id=re.escape(mid)) and p.match(l) for p in
                   [re.compile(x.format(id=re.escape(mid))) for x in
                    (r"^executed {id}@", r"^registered .*@{id}", r"^subscribed .*@{id}",
                     r"^clientHook .*@{id}", r"^APPLIED .*{id}", r"^LOCATED .*{id}")]):
                evidence = l
                break
        if evidence:
            break
    chk("NO_EVIDENCE", bool(evidence), f"modIds={mods}")

    verdict = next((l for l in lines if l.startswith("verdict FULLY_EFFECTIVE")
                    or l.startswith("verdict PARTIALLY_EFFECTIVE")), "")
    chk("NO_LOAD_VERDICT", bool(verdict))

    chk("EXIT_NONZERO", rc == 0, f"exit={rc}")
    if not pass_line and rc != 0:
        fails.append("DID_NOT_RUN_TAG")
        details.append("DID_NOT_RUN_TAG: exit=%s 且无 PASS 行 —— 记「没跑起来」，不是「被拒绝」" % rc)

    if not fails:
        print(f"TRUE_PASS artifact={artifact} mods={','.join(mods)} gaps=0")
        print(f"check evidence={evidence}")
        return 0
    print(f"NOT_TRUE_PASS artifact={artifact} reasons={','.join(fails)}")
    for d in details:
        print("check " + d)
    return 1


def check_table(table, manifest):
    want = []
    with open(manifest, encoding="utf-8") as f:
        for line in f:
            p = line.rstrip("\n").split("\t")
            if len(p) < 2 or p[0] in ("group", "artifact"):
                continue
            want.append(p[1])
    have = []
    with open(table, encoding="utf-8") as f:
        for line in f:
            if not line.strip() or line.startswith("#"):
                continue
            first = line.split("\t")[0]
            if first in ("artifact", "group", "件名"):
                continue
            have.append(first)
    print(f"TABLE rows={len(have)} manifest={len(want)}")
    dup = sorted({x for x in have if have.count(x) > 1})
    missing = sorted(set(want) - set(have))
    extra = sorted(set(have) - set(want))
    if dup or missing or extra or len(have) != len(want):
        if dup:
            print("TABLE_FAIL duplicate: " + ",".join(dup))
        if missing:
            print("TABLE_FAIL missing: " + ",".join(missing))
        if extra:
            print("TABLE_FAIL extra: " + ",".join(extra))
        return 1
    print(f"TABLE_OK rows={len(have)}")
    return 0


GOOD = """PASS a.jar mods=a units=1
artifact mod=a gaps=0 refused=0 surface=evaluated file=a.jar attrib=none attrib_disagreements=0
mod a [完全生效] registeredMixins=3 carriedMixins=3 gaps=0
verdict FULLY_EFFECTIVE gaps=0
executed a@main com.example.A#onInitialize()V
"""


def self_test():
    tmp = tempfile.mkdtemp()
    failed = 0

    def run(text, rc=0, mode="single", artifact="a.jar", name="t"):
        p = os.path.join(tmp, name + ".log")
        open(p, "w", encoding="utf-8").write(text)
        return check_log(p, None, rc, artifact, mode)

    def expect(name, text, needle, rc=0, mode="single"):
        nonlocal failed
        import io
        from contextlib import redirect_stdout
        buf = io.StringIO()
        with redirect_stdout(buf):
            run(text, rc, mode)
        if needle not in buf.getvalue():
            print(f"SELFTEST_FAIL {name}（期望 {needle}，实际：{buf.getvalue().strip().splitlines()[0]}）")
            failed = 1

    if run(GOOD) != 0:
        print("SELFTEST_FAIL positive")
        failed = 1
    expect("gaps>0", GOOD.replace("gaps=0 refused", "gaps=3 refused").replace("gaps=0\n", "gaps=3\n"), "GAPS_POSITIVE")
    expect("mod-gaps", GOOD.replace("gaps=0\nverdict", "gaps=5\nverdict"), "MOD_GAPS_POSITIVE")
    expect("assemble-only", "PASS a.jar mods=a units=1\nassemble-only reached=injection\n", "ASSEMBLE_ONLY")
    expect("mods-empty", GOOD.replace("mods=a units", "mods= units"), "MODS_EMPTY")
    expect("crash", GOOD + 'Exception in thread "main" java.lang.NullPointerException\n', "CRASH")
    expect("no-evidence", GOOD.replace("executed a@main com.example.A#onInitialize()V\n", ""), "NO_EVIDENCE")
    expect("injection-refused", GOOD.replace("mod a [完全生效]", "injection applied=0 located=0 refused=56 classes=30\nmod a"), "INJECTION_REFUSED")
    expect("partial", GOOD.replace("mod a [完全生效] registeredMixins=3 carriedMixins=3 gaps=0", "mod a [加载器能力缺口] gaps=2").replace("verdict FULLY_EFFECTIVE", "verdict PARTIALLY_EFFECTIVE"), "MOD_GAPS_POSITIVE")
    expect("blank", "", "NOT_TRUE_PASS", rc=1)
    expect("refused", "REFUSED a.jar code=X\nrefusal MOD_DEFECT/X clause=CLS-006 subject=a\n", "REFUSED_THIS_ARTIFACT", rc=1)

    man = os.path.join(tmp, "manifest.tsv")
    open(man, "w", encoding="utf-8").write("group\tfile\na\ta.jar\nb\tb.jar\n")
    t1 = os.path.join(tmp, "t1.tsv")
    open(t1, "w", encoding="utf-8").write("a.jar\tTRUE_PASS\n")
    import io
    from contextlib import redirect_stdout
    buf = io.StringIO()
    with redirect_stdout(buf):
        rc = check_table(t1, man)
    if rc == 0:
        print("SELFTEST_FAIL table-missing")
        failed = 1
    t2 = os.path.join(tmp, "t2.tsv")
    open(t2, "w", encoding="utf-8").write("a.jar\tTRUE_PASS\nb.jar\tNOT_TRUE_PASS\n")
    buf = io.StringIO()
    with redirect_stdout(buf):
        rc = check_table(t2, man)
    if rc != 0:
        print("SELFTEST_FAIL table-complete")
        failed = 1

    if failed == 0:
        print("SELFTEST_OK 10 反例/正例夹具 + 2 表检查")
    return 1 if failed else 0


def main():
    ap = argparse.ArgumentParser(add_help=True)
    ap.add_argument("--log")
    ap.add_argument("--stderr")
    ap.add_argument("--exit", dest="exit_code", type=int)
    ap.add_argument("--artifact")
    ap.add_argument("--mode", default="single", choices=["single", "group"])
    ap.add_argument("--table")
    ap.add_argument("--manifest")
    ap.add_argument("--self-test", action="store_true")
    a = ap.parse_args()
    if a.self_test:
        return self_test()
    if a.table:
        if not a.manifest:
            return 2
        return check_table(a.table, a.manifest)
    if not (a.log and a.artifact and a.exit_code is not None):
        return 2
    return check_log(a.log, a.stderr, a.exit_code, a.artifact, a.mode)


if __name__ == "__main__":
    sys.exit(main())
