#!/usr/bin/env python3
"""随机模组矩阵：把一次沙箱启动的日志判成一条结论（matrix/<group>.json）。

四档结局（判据写在下面，不靠 `scripts/sandbox-run.sh` 那一档的措辞去猜）：

  RAN_HANDOVER  进世界了：`handover=` 出现（引导链把界面交出去了）、单轮 atlas ≥ 12、
                且出生区进度单调不减并有进展（新世界），或既有世界的进档痕迹 > 0。
                **三件同时成立才算进**——只有 atlas 说明渲染管线起来了，只有 spawn 说明在生成，
                没有 handover 说明引导链还攥着界面。
  REFUSED       带码拒绝：`UNIMUTE_LAUNCH_REFUSED code=<码>`。码原样抄进报告，不改写、不归桶。
  CRASHED       崩了：`Exception in thread "main"` / `#@!@# Game crashed!` / `CHILD_CRASH`
                / 原版崩溃报告。首帧第一行与第一处 `at mod:` 一起记。
  UNVERIFIED    **未取到**：没跑起来（无任何进度/atlas 行）、超时、取件失败、制品缺失。
                它既不算通过也不算失败，单独一栏。

归因（「哪一件先炸」）：先看第一处 `at mod:<id>//` 帧的 mod id，按取件报告里的 id→制品映射；
没有 mod 帧时，用首个 `at <类>` 帧的包前缀去匹配制品自带的包前缀。两条都不成就写 null——
**不猜**，宁可为空也不把别人的账记到某一件头上。
"""
import argparse
import json
import re
import sys

ATLAS_RE = re.compile(r"minecraft:textures/atlas/.*-atlas")
RELOAD_RE = re.compile(r"Reloading ResourceManager")
SPAWN_RE = re.compile(r"Preparing spawn area: (\d+)%")
WORLD_ENTER_RE = re.compile(r"Loaded \d+ advancements|logged in with entity id|Saving worlds")
HANDOVER_RE = re.compile(r"UNIMUTE_PROGRESS .*handover=([a-zA-Z-]+)")
REFUSAL_RE = re.compile(r"UNIMUTE_LAUNCH_REFUSED code=([A-Z0-9_]+)")
INJECTION_RE = re.compile(r"injection applied=(\d+) located=(\d+) refused=(\d+) classes=(\d+)")
AT_MOD_RE = re.compile(r"\bat mod:([A-Za-z0-9_.\-]+)//")
# 每件一行：`artifact-summary mod=<名字> gaps=<n> verdict=<VERDICT>`（`HostLauncher#reportAbandoned` 产出）。
# 这是**判定面**（加载器对每件的判决），与组级运行结论是两条轴，两列分别落表，不许互相代替。
# 机器逐外层文件证据（HostLauncher#reportMatrixArtifacts 产出）：严格一行一 jar。
MATRIX_ARTIFACT_LINE_RE = re.compile(
    r"^matrix-artifact file=(?P<file>.*?) gaps=(?P<gaps>\d+) verdict=(?P<verdict>[A-Z_]+)\s*$")
# 前缀是 `artifact-summary` 而不是 `artifact`：后者是 `LoaderMain` 的报告面逐件行
# （`ArtifactOutcome`），字段集不同、另有消费方（`docs/acceptance/check-true-pass.py`）。
# 三条行形态写死在 `docs/loader-cli-contract.md` §3.1.1，本文件按前缀各认一条。
#
# **这一条正则同时被 Java 读**（`ArtifactLinePrefixTest#theMatrixJudgeReadsTheNewSummaryPrefix`
# 把它从本文件里取出来 `Pattern.compile` 一次，用来验「消费者认的是新前缀」）。所以它必须是
# 两种方言都认的写法：具名组 `(?P<name>…)` 是 Python 方言，Java 只认 `(?<name>…)`，
# 反过来 Python 又不认后者——ci run 51088096705 的红就是这里（`PatternSyntaxException:
# Unknown inline modifier near index 24`）。**用具名组以外的东西都行，具名组两边不通用**：
# 定死成三个普通捕获组，按出现次序取；`scripts/tests/judge-artifact-regex-portable.sh` 会拦下
# 有人改回任一家的具名写法。
ARTIFACT_LINE_RE = re.compile(r"^artifact-summary mod=(.+?) gaps=(\d+) verdict=([A-Z_]+)")
# 冲突的最小见证：`mod-id-scope-duplicate id=… sources=a.jar#…,b.jar#…`（仲裁）
# 与 `模组 X 声明 BREAKS Y`（依赖冲突）——两处都点名了「哪两件」，此前没进结论。
DUP_WITNESS_RE = re.compile(r"mod-id-scope-duplicate id=(?P<id>\S+) sources=(?P<sources>[^\s]+)")
BREAKS_WITNESS_RE = re.compile(r"模组 (?P<mod>\S+) 声明 BREAKS (?P<target>[^，,\s]+)")
FRAME_RE = re.compile(r"^\s+at ([\w$.]+)")
EXCEPTION_RE = re.compile(r"^(?:Exception in thread \"main\"\s+)?([\w$.]+(?:Exception|Error|Throwable))(?::\s*(.*))?$")


def read_lines(path):
    with open(path, "r", encoding="utf-8", errors="replace") as handle:
        return handle.read().splitlines()


def atlas_cycle_max(lines):
    """单轮 atlas 条数：按 `Reloading ResourceManager` 切轮次，取最大的一轮。"""
    best = 0
    current = 0
    total = 0
    for line in lines:
        if RELOAD_RE.search(line):
            best = max(best, current)
            current = 0
        elif ATLAS_RE.search(line):
            current += 1
            total += 1
    best = max(best, current)
    return best, total


def judge(log_path, elapsed, exit_code, fetch_report):
    lines = read_lines(log_path)
    atlas_cycle, atlas_total = atlas_cycle_max(lines)

    spawn = [int(match.group(1)) for match in (SPAWN_RE.search(line) for line in lines) if match]
    spawn_monotonic = all(b >= a for a, b in zip(spawn, spawn[1:])) if len(spawn) >= 2 else False
    spawn_last = spawn[-1] if spawn else None
    world_enter = sum(1 for line in lines if WORLD_ENTER_RE.search(line))

    handover = None
    for line in lines:
        found = HANDOVER_RE.search(line)
        if found:
            handover = found.group(1)

    refusal = None
    for line in lines:
        found = REFUSAL_RE.search(line)
        if found:
            refusal = found.group(1)
            break

    main_exception = None
    first_frame_line = None
    for index, line in enumerate(lines):
        if 'Exception in thread "main"' in line:
            main_exception = line.strip()
            for follow in lines[index + 1:index + 6]:
                if follow.strip().startswith("at "):
                    first_frame_line = follow.strip()
                    break
            break
    game_crash_lines = [line for line in lines if "#@!@# Game crashed!" in line
                        or re.search(r"crash-reports/crash-\d{4}-\d{2}-", line)
                        or "CHILD_CRASH" in line]
    crash = main_exception is not None or bool(game_crash_lines)

    # 逐件行（判定面）：一组 20 行；整批被拒时 20 行全同，所以它只回答「加载器怎么判这一件」，
    # 不回答「这 20 件一起有没有进世界」——后者是组级 verdict。
    artifacts = []
    artifact_files = []
    for line in lines:
        file_found = MATRIX_ARTIFACT_LINE_RE.match(line)
        if file_found:
            artifact_files.append({
                "file": file_found.group("file"),
                "gaps": int(file_found.group("gaps")),
                "verdict": file_found.group("verdict"),
            })
        found = ARTIFACT_LINE_RE.match(line)
        if found:
            # 位置取组：这条正则不许用具名组（Java 侧要读它，见上面那段注释），次序即字段次序。
            artifacts.append({
                "name": found.group(1),
                "gaps": int(found.group(2)),
                "verdict": found.group(3),
            })

    # 阶段：把「走到哪一步」与「结局」分开——停在装配阶段的组与跑进世界的组，同一判决码含义完全不同。
    if handover is not None or atlas_total > 0:
        stage = "RUN"
    elif any(INJECTION_RE.search(line) for line in lines):
        stage = "INJECTION"
    elif artifacts or artifact_files:
        stage = "ASSEMBLY"
    else:
        stage = "STARTUP"

    considered = 0 if main_exception else 0
    at_mod_frames = []
    for line in lines:
        found = AT_MOD_RE.search(line)
        if found:
            at_mod_frames.append((found.group(1), line.strip()))
    if not at_mod_frames:
        # 有的栈不带 `mod:` 前缀（原版崩溃报告形态）：退一步数 `at <类>` 帧里落在模组包下的那些。
        considered = sum(1 for line in lines if FRAME_RE.match(line))

    injection = {"applied": None, "located": None, "refused": None, "classes": None}
    for line in lines:
        found = INJECTION_RE.search(line)
        if found:
            # 同一次启动可能先印早期快照、后印落地/收尾快照：取最后一条，与 release-gate-check.sh 的 tail -1 一致。
            injection = {
                "applied": int(found.group(1)),
                "located": int(found.group(2)),
                "refused": int(found.group(3)),
                "classes": int(found.group(4)),
            }

    mods = fetch_report.get("mods", []) if fetch_report else []
    by_mod_id = {}
    for mod in mods:
        for mod_id in mod.get("mod_ids") or []:
            by_mod_id.setdefault(mod_id, mod["filename"])

    culprit = None
    first_at_mod = at_mod_frames[0][1] if at_mod_frames else None
    if at_mod_frames:
        mod_id, frame = at_mod_frames[0]
        culprit = {"artifact": by_mod_id.get(mod_id), "mod_id": mod_id, "frame": frame, "how": "at-mod-frame"}
    elif crash:
        for line in lines:
            found = FRAME_RE.match(line)
            if not found:
                continue
            class_name = found.group(1)
            package = "/".join(class_name.split(".")[:-1][:2])
            hits = [mod for mod in mods if package in (mod.get("packages") or [])]
            if len(hits) == 1:
                culprit = {"artifact": hits[0]["filename"], "mod_id": (hits[0].get("mod_ids") or [None])[0],
                           "frame": line.strip(), "how": "package-prefix"}
                break

    # 冲突类：把两件一起记进 culprit（`如何` 标明来源），这是 m AtTarget 那类之外唯一能指到制品的形态。
    if culprit is None and refusal in ("DEPENDENCY_CONFLICT", "MOD_ID_DUPLICATE", "MOD_ID_DECLARED_TWICE"):
        witness = None
        for line in lines:
            dup = DUP_WITNESS_RE.search(line)
            if dup:
                witness = {"mod_ids": [dup.group("id")], "artifacts": [part.split("#")[0] for part in dup.group("sources").split(",")], "how": "id-duplicate-witness"}
                break
            breaks = BREAKS_WITNESS_RE.search(line)
            if breaks:
                witness = {"mod_ids": [breaks.group("mod"), breaks.group("target")], "artifacts": [], "how": "dependency-breaks-witness"}
                break
        if witness is not None:
            culprit = witness

    first_frame_code = None
    first_line = None
    if main_exception:
        first_line = main_exception
        after_thread = main_exception.split('"main"', 1)[-1].strip().lstrip(":").strip()
        found = EXCEPTION_RE.match(after_thread)
        first_frame_code = found.group(1) if found else (after_thread.split(":")[0].strip() or None)
    elif game_crash_lines:
        first_line = game_crash_lines[0].strip()
        first_frame_code = "GameCrashed" if "#@!@# Game crashed!" in game_crash_lines[0] else "CrashReport"
    elif refusal:
        first_line = next((line.strip() for line in lines if "UNIMUTE_LAUNCH_REFUSED" in line), None)
        first_frame_code = refusal

    run_evidence = sum(1 for line in lines if "UNIMUTE_" in line or ATLAS_RE.search(line))
    handover_ok = handover is not None
    world_ok = (spawn_monotonic and (spawn_last or 0) >= 97) or world_enter > 0

    fetch_failed = fetch_report.get("failed") if fetch_report else None
    if fetch_failed:
        verdict, detail = "UNVERIFIED", f"fetch-incomplete({len(fetch_failed)} 件没取到)"
    elif refusal:
        verdict, detail = "REFUSED", f"code={refusal}"
    elif crash:
        verdict, detail = "CRASHED", "main" if main_exception else "game"
    elif atlas_cycle >= 12 and world_ok and handover_ok:
        verdict, detail = "RAN_HANDOVER", f"handover={handover}"
    elif run_evidence == 0:
        verdict, detail = "UNVERIFIED", "no-run(一条进度/atlas 行都没有)"
    elif exit_code == 4:
        verdict, detail = "UNVERIFIED", "timed-out(到点被杀，只证明它还活着)"
    else:
        missing = []
        if atlas_cycle < 12:
            missing.append(f"atlas={atlas_cycle}<12")
        if not world_ok:
            missing.append("spawn/进档证据不足")
        if not handover_ok:
            missing.append("没有 handover 行")
        verdict, detail = "UNVERIFIED", "ran-without-handover-evidence(" + "、".join(missing) + ")"

    return {
        "verdict": verdict,
        "outcome_detail": detail,
        "first_frame": first_line,
        "first_frame_code": first_frame_code,
        "refusal_code": refusal,
        "main_exception": main_exception,
        "first_at_frame": first_frame_line,
        "injection": injection,
        "atlas_cycle_max": atlas_cycle,
        "atlas_total": atlas_total,
        "spawn": {
            "samples": spawn,
            "sample_count": len(spawn),
            "monotonic": spawn_monotonic,
            "last": spawn_last,
            "world_enter_lines": world_enter,
        },
        "handover": handover,
        "at_mod_frames": len(at_mod_frames),
        "first_at_mod": first_at_mod,
        "frame_lines_considered": considered,
        "culprit": culprit,
        "stage": stage,
        "artifacts": artifacts,
        "artifact_files": artifact_files,
        "elapsed_seconds": elapsed,
        "exit_code": exit_code,
        "run_evidence_lines": run_evidence,
    }


def culprit_label(culprit):
    """一行里怎么印「哪一件先炸」：单件给制品名，冲突见证给两件（或两个 mod id）。"""
    if not culprit:
        return "none"
    if culprit.get("artifact"):
        return culprit["artifact"]
    if culprit.get("artifacts"):
        return "+".join(culprit["artifacts"])
    return "+".join(culprit.get("mod_ids") or []) or "unknown"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--log", required=True)
    parser.add_argument("--out", required=True)
    parser.add_argument("--group", type=int, required=True)
    parser.add_argument("--seed", required=True)
    parser.add_argument("--elapsed", type=int, default=None)
    parser.add_argument("--exit-code", type=int, default=None)
    parser.add_argument("--fetch-report", default=None)
    parser.add_argument("--head", default=None)
    parser.add_argument("--mc-version", default=None)
    parser.add_argument("--artifact", default=None, help="被测产物的自证行（run id / artifact id / sha256）")
    parser.add_argument("--reason", default=None, help="外部原因直接判 UNVERIFIED（例如制品下载失败）")
    args = parser.parse_args()

    fetch_report = None
    if args.fetch_report:
        try:
            with open(args.fetch_report, "r", encoding="utf-8") as handle:
                fetch_report = json.load(handle)
        except OSError:
            fetch_report = None

    if args.reason:
        result = {
            "verdict": "UNVERIFIED",
            "outcome_detail": args.reason,
            "first_frame": None,
            "first_frame_code": None,
            "refusal_code": None,
            "injection": {"applied": None, "located": None, "refused": None, "classes": None},
            "atlas_cycle_max": 0,
            "atlas_total": 0,
            "spawn": {"samples": [], "sample_count": 0, "monotonic": False, "last": None, "world_enter_lines": 0},
            "handover": None,
            "at_mod_frames": 0,
            "first_at_mod": None,
            "culprit": None,
            "elapsed_seconds": args.elapsed,
            "exit_code": args.exit_code,
            "run_evidence_lines": 0,
            "artifact_files": [],
        }
    else:
        result = judge(args.log, args.elapsed, args.exit_code, fetch_report)

    result["group"] = args.group
    result["seed"] = args.seed
    result["head"] = args.head
    result["mc_version"] = args.mc_version
    result["artifact"] = args.artifact
    result["log"] = args.log
    result["mods"] = [
        {
            "filename": mod["filename"],
            "sha256": mod["sha256"],
            "state": mod["state"],
            "mod_ids": mod.get("mod_ids") or [],
        }
        for mod in (fetch_report.get("mods", []) if fetch_report else [])
    ]

    with open(args.out, "w", encoding="utf-8") as handle:
        json.dump(result, handle, ensure_ascii=False, indent=2)

    print(f"MATRIX_RESULT group={args.group} verdict={result['verdict']} detail={result['outcome_detail']!r} "
          f"first_frame_code={result['first_frame_code']} atlas={result['atlas_cycle_max']} "
          f"spawn_last={result['spawn']['last']} at_mod={result['at_mod_frames']} "
          f"culprit={culprit_label(result['culprit'])} "
          f"elapsed={result['elapsed_seconds']}s out={args.out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
