#!/usr/bin/env python3
"""把多次矩阵 run 的结论合并成一份，并显式记录覆盖关系与同源来源。

规则：
- 只有**同一构建指纹**（ci_head_sha、entry_jar_sha256、manifest_sha256、mc_version、seed、mods_per_group）
  都非空且完全一致时才允许合并；不同 commit / 不同 seed 的组绝不能拼成一份“50×20”。
- 同一组有多份时保留 matrix_run_id（没有时退回 ci_run_id）较大的一份；同 id 按来源路径稳定排序。
  被覆盖项写入 superseded.json。
- 每组胜出的 provenance 会嵌进组 JSON 的 `provenance` 字段；合并目录根写一份汇总 `provenance.json`
  （`merged: true`），供合并后 `--gate` 和报表核对来源链。

目录约定：`--from` 下每个 run 产物目录含 `<组号>.json` + `provenance.json`（层级不限）。
"""
import argparse
import json
import os
import re
import shutil
import sys

GROUP_FILE = re.compile(r"^\d+\.json$")
COMPAT_KEYS = ("ci_head_sha", "entry_jar_sha256", "manifest_sha256", "mc_version", "seed", "mods_per_group")


def read_provenance(directory):
    path = os.path.join(directory, "provenance.json")
    if not os.path.isfile(path):
        return None
    try:
        with open(path, "r", encoding="utf-8") as handle:
            data = json.load(handle)
        return data if isinstance(data, dict) else None
    except (OSError, json.JSONDecodeError):
        return None


def run_id_of(provenance):
    """排序键优先 matrix_run_id（矩阵自身的 run），兼容旧产物回退 ci_run_id；都无则 0。"""
    provenance = provenance or {}
    for key in ("matrix_run_id", "ci_run_id"):
        value = provenance.get(key)
        if value not in (None, ""):
            digits = re.sub(r"\D", "", str(value))
            if digits:
                return int(digits)
    return 0


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--from", dest="source", required=True)
    parser.add_argument("--out", required=True)
    args = parser.parse_args()

    if not os.path.isdir(args.source):
        print(f"MATRIX_MERGE_FAILED kind=no-source dir={args.source}", file=sys.stderr)
        return 3

    def run_root_of(path):
        current = os.path.dirname(os.path.abspath(path))
        source_abs = os.path.abspath(args.source)
        while True:
            if os.path.isfile(os.path.join(current, "provenance.json")):
                return current
            if current == source_abs or current == os.path.dirname(current):
                return os.path.dirname(os.path.abspath(path))
            current = os.path.dirname(current)

    # 先全部读入并校验 provenance，校验不过前不写任何输出文件，避免留下“半份合并结果”。
    raw_candidates = {}
    provenances = {}
    for root, _, files in os.walk(args.source):
        for name in files:
            if not GROUP_FILE.match(name):
                continue
            full = os.path.join(root, name)
            run_root = run_root_of(full)
            group = int(name.split(".")[0])
            raw_candidates.setdefault(group, []).append((run_root, full))
            if run_root not in provenances:
                provenances[run_root] = read_provenance(run_root)

    if not raw_candidates:
        print(f"MATRIX_MERGE_FAILED kind=no-group-files dir={args.source}", file=sys.stderr)
        return 3

    fingerprints = set()
    for run_root, prov in sorted(provenances.items()):
        if prov is None:
            print(f"MATRIX_MERGE_FAILED kind=provenance-unreadable dir={run_root}", file=sys.stderr)
            return 4
        missing = [key for key in COMPAT_KEYS if prov.get(key) in (None, "")]
        if missing:
            print(f"MATRIX_MERGE_FAILED kind=provenance-incomplete dir={run_root} missing={','.join(missing)}",
                  file=sys.stderr)
            return 4
        fingerprints.add(tuple(str(prov.get(key)) for key in COMPAT_KEYS))
    if len(fingerprints) != 1:
        print(f"MATRIX_MERGE_FAILED kind=mixed-build-provenance distinct_fingerprints={len(fingerprints)}",
              file=sys.stderr)
        for run_root, prov in sorted(provenances.items()):
            summary = ", ".join(f"{key}={prov.get(key)}" for key in COMPAT_KEYS)
            print(f"  SOURCE dir={os.path.basename(run_root)} {summary}", file=sys.stderr)
        return 5

    os.makedirs(args.out, exist_ok=True)
    superseded = []
    source_run_ids = set()
    for group in sorted(raw_candidates):
        options = []
        for run_root, full in raw_candidates[group]:
            prov = provenances[run_root]
            options.append((run_id_of(prov), run_root, os.path.dirname(full), full, prov))
        options.sort(key=lambda item: (item[0], item[1], item[3]))
        run_id, run_root, source_dir, full, prov = options[-1]
        record_path = os.path.join(source_dir, f"{group}.json")
        with open(full, "r", encoding="utf-8") as handle:
            record = json.load(handle)
        record["provenance"] = prov
        with open(os.path.join(args.out, f"{group}.json"), "w", encoding="utf-8") as handle:
            json.dump(record, handle, ensure_ascii=False, indent=2)
        if prov.get("matrix_run_id"):
            source_run_ids.add(str(prov["matrix_run_id"]))
        elif prov.get("ci_run_id"):
            source_run_ids.add(str(prov["ci_run_id"]))

        logs_src = os.path.join(source_dir, "logs")
        if os.path.isdir(logs_src):
            logs_dst = os.path.join(args.out, "logs")
            os.makedirs(logs_dst, exist_ok=True)
            for log_name in os.listdir(logs_src):
                src_log = os.path.join(logs_src, log_name)
                if os.path.isfile(src_log):
                    shutil.copyfile(src_log, os.path.join(logs_dst, log_name))
        for older_run, _, _, _, _ in options[:-1]:
            superseded.append({"group": group, "kept_run": run_id, "superseded_run": older_run})
        print(f"MATRIX_MERGE group={group} kept_run={run_id} candidates={len(options)}")

    root_prov = dict(next(iter(provenances.values())))
    root_prov["merged"] = True
    root_prov["source_run_ids"] = sorted(source_run_ids, key=lambda s: (len(s), s))
    with open(os.path.join(args.out, "provenance.json"), "w", encoding="utf-8") as handle:
        json.dump(root_prov, handle, ensure_ascii=False, indent=2)
    with open(os.path.join(args.out, "superseded.json"), "w", encoding="utf-8") as handle:
        json.dump({"superseded": superseded}, handle, ensure_ascii=False, indent=2)
    print(f"MATRIX_MERGE_DONE groups={len(raw_candidates)} superseded={len(superseded)} out={args.out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
