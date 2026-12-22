#!/usr/bin/env python3
"""矩阵发布闸门、judge 与 merge 的正反例测试。每条用例独立目录，失败即抛异常退出 1。"""
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SUMMARY = ROOT / "scripts/mod-matrix-summary.py"
MERGE = ROOT / "scripts/mod-matrix-merge.py"
JUDGE = ROOT / "scripts/mod-matrix-judge.py"
sys.path.insert(0, str(ROOT / "scripts"))

# 用 importlib 载入带连字符文件名的模块，直接测纯函数。
import importlib.util

spec = importlib.util.spec_from_file_location("matrix_summary", SUMMARY)
summary = importlib.util.module_from_spec(spec)
spec.loader.exec_module(summary)

CASES = 0


def run(cmd):
    return subprocess.run([sys.executable] + [str(c) for c in cmd], text=True,
                          stdout=subprocess.PIPE, stderr=subprocess.PIPE)


def expect(cond, label, detail=""):
    global CASES
    if not cond:
        raise AssertionError(f"{label} failed: {detail}")
    CASES += 1
    print(f"PASS {label}")


def make_prov(head="a" * 40, run_id="9001"):
    return {
        "ci_head_sha": head,
        "ci_run_id": "7001",
        "matrix_run_id": run_id,
        "entry_jar_sha256": "b" * 64,
        "loader_dist_sha256": "c" * 64,
        "manifest_sha256": "d" * 64,
        "seed": "20261218",
        "mc_version": "1.20.1",
        "mods_per_group": "20",
    }


def make_record(group, per_group=20, prov=None):
    mods = [{"filename": f"g{group:02d}-mod{i:02d}.jar", "state": "ok"} for i in range(per_group)]
    art_files = [{"file": m["filename"], "gaps": 0, "verdict": "FULLY_EFFECTIVE"} for m in mods]
    return {
        "group": group,
        "verdict": "RAN_HANDOVER",
        "stage": "RUN",
        "mc_version": "1.20.1",
        "seed": "20261218",
        "injection": {"applied": 20, "located": 20, "refused": 0, "classes": 300},
        "mods": mods,
        "artifacts": [{"name": f"mod{i}", "gaps": 0, "verdict": "FULLY_EFFECTIVE"} for i in range(per_group)],
        "artifact_files": art_files,
        "_provenance": prov or make_prov(),
    }


def write_batch(dir_path, groups):
    Path(dir_path).mkdir(parents=True, exist_ok=True)
    prov = make_prov()
    Path(dir_path, "provenance.json").write_text(json.dumps(prov), encoding="utf-8")
    for g in groups:
        rec = make_record(g)
        rec.pop("_provenance", None)
        Path(dir_path, f"{g}.json").write_text(json.dumps(rec), encoding="utf-8")


with tempfile.TemporaryDirectory(prefix="matrix-gate-test-") as tmp:
    # 1. 组级回退不能变成 PASS(clean)，且 records 里只给 1 组时 assert-only 必须红。
    fallback_record = make_record(0)
    fallback_record["artifact_files"] = []
    rows = summary.artifact_rows([fallback_record], 20)
    buckets = [summary.artifact_bucket({0: fallback_record}, r) for r in rows]
    expect("PASS(clean)" not in buckets and buckets == ["DID_NOT_RUN"] * 20,
           "group-fallback-never-clean-pass", str(buckets))

    one_dir = Path(tmp, "one-group")
    write_batch(one_dir, [0])
    r = run([SUMMARY, "--dir", one_dir, "--out", Path(tmp, "one.md"), "--assert-only", "--expect", 50])
    expect(r.returncode == 4 and "expected_groups=50" in r.stdout,
           "assert-only-one-group-fails-50-expect", r.stdout + r.stderr)

    # 2. 正常 --assert-only 只对组集合 + 每 jar 一条证据负责；--gate 额外要求逐件干净与注入零拒绝。
    small_dir = Path(tmp, "two-group-good")
    write_batch(small_dir, [0, 1])
    r = run([SUMMARY, "--dir", small_dir, "--out", Path(tmp, "small.md"), "--assert-only",
             "--expect-groups", "0-1", "--per-group", 20])
    expect(r.returncode == 0, "assert-only-two-expected-groups-passes", r.stdout + r.stderr)

    # 3. 50×20 真 --gate 正例（走 CLI 与 provenance 读取全链路），随后逐个注入反例。
    full_dir = Path(tmp, "full-good")
    write_batch(full_dir, list(range(50)))
    common_gate = [SUMMARY, "--dir", full_dir, "--out", Path(tmp, "full.md"),
                   "--gate", "--expect", 50, "--per-group", 20, "--expect-groups", "0-49",
                   "--head", "a" * 40, "--seed", "20261218"]
    r = run(common_gate)
    expect(r.returncode == 0 and "clean_files=1000/1000" in r.stdout and "ok=1" in r.stdout,
           "release-gate-1000-clean-passes", r.stdout + r.stderr)

    # 组内换一个本组不存在的文件（原逻辑只按条数+桶和会把结果凑平，逐文件集合比对应抓住）。
    g0_path = full_dir / "0.json"
    orig0 = json.loads(g0_path.read_text())
    mutated = json.loads(json.dumps(orig0))
    mutated["artifact_files"][0]["file"] = "some-other-jar-not-in-mods.jar"
    g0_path.write_text(json.dumps(mutated))
    r = run(common_gate)
    expect(r.returncode == 6 and "PER_FILE_EVIDENCE_SET_MISMATCH" in r.stdout,
           "gate-rejects-wrong-jar-per-file-evidence", r.stdout)
    g0_path.write_text(json.dumps(orig0))

    # 残留一条 injection refused（其他记录全好）必须失败。
    g1_path = full_dir / "1.json"
    orig1 = json.loads(g1_path.read_text())
    mutated = json.loads(json.dumps(orig1))
    mutated["injection"]["refused"] = 1
    g1_path.write_text(json.dumps(mutated))
    r = run(common_gate)
    expect(r.returncode == 6 and "INJECTION_REFUSED_NOT_ZERO(1)" in r.stdout,
           "gate-rejects-any-injection-refused", r.stdout)
    g1_path.write_text(json.dumps(orig1))

    # 单件 gaps=1 而组级 FULLY_EFFECTIVE 也必须失败。
    g2_path = full_dir / "2.json"
    orig2 = json.loads(g2_path.read_text())
    mutated = json.loads(json.dumps(orig2))
    mutated["artifact_files"][3]["gaps"] = 1
    mutated["artifact_files"][3]["verdict"] = "PARTIALLY_EFFECTIVE"
    g2_path.write_text(json.dumps(mutated))
    r = run(common_gate)
    expect(r.returncode == 6 and "FILE_NOT_CLEAN" in r.stdout,
           "gate-rejects-file-with-gap", r.stdout)
    g2_path.write_text(json.dumps(orig2))

    # 缺组即使“已给组数×20”件数不小也必须失败。
    missing_dir = Path(tmp, "missing-groups")
    write_batch(missing_dir, list(range(25)))
    r = run([SUMMARY, "--dir", missing_dir, "--out", Path(tmp, "miss.md"),
             "--gate", "--expect", 50, "--per-group", 20, "--expect-groups", "0-49"])
    expect(r.returncode == 6 and "GROUP_SET_MISMATCH" in r.stdout,
           "gate-rejects-missing-half-groups", r.stdout)

    # provenance 缺字段（如 entry_jar_sha256 为空）必须失败。
    prov_broken_dir = Path(tmp, "prov-broken")
    write_batch(prov_broken_dir, [0])
    bad_prov = make_prov()
    bad_prov["entry_jar_sha256"] = ""
    Path(prov_broken_dir, "provenance.json").write_text(json.dumps(bad_prov))
    r = run([SUMMARY, "--dir", prov_broken_dir, "--out", Path(tmp, "pb.md"),
             "--gate", "--expect", 1, "--per-group", 20, "--expect-groups", "0"])
    expect(r.returncode == 6 and "PROVENANCE_MISSING(entry_jar_sha256)" in r.stdout,
           "gate-rejects-incomplete-provenance", r.stdout)

    # 4. merge：同源不同 matrix_run_id 可取较新者并保留来源；跨构建必须拒绝且不落半成品。
    m_in = Path(tmp, "merge-in")
    for idx, (run_id, mark, sha) in enumerate([("101", "old", "a" * 40), ("102", "new", "a" * 40)]):
        d = m_in / f"run-{run_id}"
        d.mkdir(parents=True)
        prov = make_prov(head=sha, run_id=run_id)
        Path(d, "provenance.json").write_text(json.dumps(prov))
        rec = {"group": 0, "verdict": "RAN_HANDOVER", "mark": mark, "mods": [], "injection": {"refused": 0}}
        Path(d, "0.json").write_text(json.dumps(rec))
    m_out = Path(tmp, "merge-out")
    r = run([MERGE, "--from", m_in, "--out", m_out])
    merged_rec = json.loads((m_out / "0.json").read_text()) if (m_out / "0.json").exists() else {}
    expect(r.returncode == 0 and merged_rec.get("mark") == "new"
           and merged_rec.get("provenance", {}).get("matrix_run_id") == "102"
           and json.loads((m_out / "provenance.json").read_text()).get("merged") is True,
           "merge-keeps-newer-matrix-run-and-provenance", r.stdout + r.stderr)

    bad_in = Path(tmp, "merge-mixed")
    for run_id, sha in [("201", "a" * 40), ("202", "e" * 40)]:
        d = bad_in / run_id
        d.mkdir(parents=True)
        Path(d, "provenance.json").write_text(json.dumps(make_prov(head=sha, run_id=run_id)))
        Path(d, "0.json").write_text(json.dumps({"group": 0, "verdict": "RAN_HANDOVER"}))
    bad_out = Path(tmp, "merge-mixed-out")
    r = run([MERGE, "--from", bad_in, "--out", bad_out])
    expect(r.returncode == 5 and not (bad_out / "0.json").exists(),
           "merge-rejects-cross-build-composition-before-writing", r.stdout + r.stderr)

    # 5. judge：matrix-artifact 行进入 artifact_files；多条 injection 行取最后一条（收尾快照）。
    log_path = Path(tmp, "judge.log")
    log_path.write_text(
        "matrix-artifact file=alpha-1.0.jar gaps=0 verdict=FULLY_EFFECTIVE\n"
        "injection applied=1 located=1 refused=0 classes=2\n"
        "injection applied=9 located=9 refused=3 classes=88\n",
        encoding="utf-8")
    judge_out = Path(tmp, "judge.json")
    r = run([JUDGE, "--log", log_path, "--out", judge_out, "--group", 0, "--seed", "20261218"])
    judged = json.loads(judge_out.read_text()) if judge_out.exists() else {}
    expect(r.returncode == 0
           and judged.get("artifact_files") == [{"file": "alpha-1.0.jar", "gaps": 0, "verdict": "FULLY_EFFECTIVE"}]
           and judged.get("injection", {}).get("refused") == 3,
           "judge-parses-matrix-artifact-and-last-injection-line", r.stdout + r.stderr + json.dumps(judged))

print(f"MATRIX_GATE_TEST_OK cases={CASES} failed=0")
