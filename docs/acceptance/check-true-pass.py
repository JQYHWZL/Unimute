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
    "STATE_NOT_PASS": "本件的 state= 不是 PASS（LOADED_WITH_GAPS/REFUSED 都不算）",
    "MODS_EMPTY": "mods= 为空（空跑不算）",
    "NO_GAPS_LINE": "没有 `artifact … file=<件>` 行（精确匹配文件名 token）",
    "GAPS_POSITIVE": "制品行 gaps>0 或 gaps 字段缺失",
    "ARTIFACT_REFUSED_POSITIVE": "制品行 refused>0 或 refused 字段缺失",
    "SURFACE_SKIPPED": "制品行 surface 不是 evaluated（含 surface=skipped 或字段缺失）",
    "MOD_GAPS_POSITIVE": "逐模组行 gaps>0 或 gaps 字段缺失",
    "DEBT_PRESENT": "存在归本件（单件模式即任意 DEBT；组模式按模组= 归属）的 DEBT 行",
    "MOD_ROW_MISSING": "PASS 行 mods= 里的模组缺少对应的 `mod <id>` 明细行",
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

    pass_line = next((l for l in lines if l.startswith("PASS " + artifact + " ")), "")
    state_line = ""
    if not pass_line:
        for l in lines:
            if l.startswith("verdict artifact=") and ("artifact=" + artifact + " ") in l:
                state_line = l
                pass_line = l
                break
    if state_line:
        st = re.search(r" state=([A-Z_]+)", state_line)
        chk("STATE_NOT_PASS", bool(st) and st.group(1) == "PASS",
            f"state={st.group(1) if st else '?'}（新行形：只有 state=PASS 才是判决通过）")
    chk("NO_PASS_LINE", bool(pass_line),
        f"需要精确 `PASS {artifact} …` 或 `verdict artifact={artifact} … state=PASS`，不拿别件顶替")
    mods = []
    m = re.search(r" mods=([^ ]*)", pass_line)
    if m:
        mods = [x for x in m.group(1).split(",") if x]
    chk("MODS_EMPTY", bool(mods), f"mods={mods}")

    artifact_line = ""
    for l in lines:
        if not l.startswith("artifact "):
            continue
        fm = re.search(r"(?:^|\s)file=([^\s]+)", l)
        if fm and (fm.group(1) == artifact or fm.group(1).endswith("/" + artifact)):
            artifact_line = l
            break
    chk("NO_GAPS_LINE", bool(artifact_line), f"没有精确 file={artifact} 的制品行")
    gaps = None
    m = re.search(r"(?:^|\s)gaps=(\d+)", artifact_line)
    if m:
        gaps = int(m.group(1))
    chk("GAPS_POSITIVE", gaps == 0, f"gaps={gaps}")
    refused_count = None
    rm = re.search(r"(?:^|\s)refused=(\d+)", artifact_line)
    if rm:
        refused_count = int(rm.group(1))
    chk("ARTIFACT_REFUSED_POSITIVE", refused_count == 0, f"refused={refused_count}")
    surface = None
    sm = re.search(r"(?:^|\s)surface=([A-Za-z_]+)", artifact_line)
    if sm:
        surface = sm.group(1)
    chk("SURFACE_SKIPPED", surface == "evaluated", f"surface={surface}")

    missing_mods, bad_mods = [], []
    for mid in mods:
        row = next((l for l in lines if l.startswith("mod " + mid + " ")), "")
        if not row:
            missing_mods.append(mid)
            continue
        mg = re.search(r"(?:^|\s)gaps=(\d+)", row)
        if not mg or mg.group(1) != "0":
            bad_mods.append(f"{mid}:{row[:80]}")
    chk("MOD_ROW_MISSING", not missing_mods, ",".join(missing_mods))
    chk("MOD_GAPS_POSITIVE", not bad_mods, ";".join(bad_mods))

    debt_lines = [l for l in lines if l.startswith("DEBT ")]
    if mode == "single":
        own_debt = debt_lines
    else:
        own_debt = []
        for line in debt_lines:
            owners = re.findall(r"(?:模组|mod)[=:]([^\s,，]+)", line)
            if any(mid in owners for mid in mods):
                own_debt.append(line)
    chk("DEBT_PRESENT", not own_debt, own_debt[0][:120] if own_debt else "0")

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
    for mid in mods:
        for pattern in (
            r"^executed {id}@", r"^registered .*@{id}", r"^subscribed .*@{id}",
            r"^clientHook .*@{id}", r"^APPLIED .*{id}", r"^LOCATED .*{id}",
            r"^.*\bmodId={id}(?:\s|$)",
        ):
            regex = re.compile(pattern.format(id=re.escape(mid)))
            hit = next((l for l in lines if regex.match(l)), None)
            if hit:
                evidence = hit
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
    expect("refused-nonzero", GOOD.replace("refused=0", "refused=4"), "ARTIFACT_REFUSED_POSITIVE")
    expect("surface-skipped", GOOD.replace("surface=evaluated", "surface=skipped"), "SURFACE_SKIPPED")
    expect("surface-field-missing", GOOD.replace(" surface=evaluated", ""), "SURFACE_SKIPPED")
    expect("mod-row-missing", "\n".join(l for l in GOOD.splitlines() if not l.startswith("mod a ")), "MOD_ROW_MISSING")
    expect("other-artifact-pass", GOOD.replace("PASS a.jar ", "PASS b.jar "), "NO_PASS_LINE")
    expect("file-substring-not-enough", GOOD.replace("file=a.jar", "file=xa.jar"), "NO_GAPS_LINE")
    expect("debt-present", GOOD + "DEBT 放弃：MIXIN 模组=a detail=x\n", "DEBT_PRESENT")
    other_group_debt = GOOD + "DEBT 放弃：MIXIN 模组=other detail=x\n"
    import io as _io
    from contextlib import redirect_stdout as _redirect
    buf = _io.StringIO()
    with _redirect(buf):
        other_rc = run(other_group_debt, 0, "group")
    if other_rc != 0:
        print("SELFTEST_FAIL other-mod-debt-group（别件 DEBT 不应在组模式算到本件头上）")
        failed = 1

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

    # 新一代行形（2026-12-23 产品在装载完成点补的 `verdict artifact=… state=`）：
    NEW_OK = """verdict artifact=a.jar mods=a units=1 state=PASS
artifact mod=a gaps=0 refused=0 surface=evaluated file=a.jar attrib=none attrib_disagreements=0
mod a gaps=0
verdict FULLY_EFFECTIVE gaps=0 injection-refused=0 plan-debts=0
executed a@main com.example.A#onInitialize()V
"""
    if run(NEW_OK) != 0:
        print("SELFTEST_FAIL new-format-pass")
        failed = 1
    expect("new-format-with-gaps", NEW_OK.replace("state=PASS", "state=LOADED_WITH_GAPS"), "STATE_NOT_PASS")

    if failed == 0:
        print("SELFTEST_OK 18 反例/正例夹具 + 1 组归属正例 + 2 表检查 + 2 新行形夹具")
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
