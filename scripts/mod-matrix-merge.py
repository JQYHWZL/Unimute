#!/usr/bin/env python3
"""把多次 run 的结论合并成一份，并**显式记下谁被谁覆盖**。

为什么需要它：补跑是常态（某一组挂了、某一批要重跑）。而补跑会产出同名 `<组号>.json`，
`actions/download-artifact --merge-multiple` 把它们放进同一目录后是**静默覆盖**——
表上「四桶相加 == 总件数」照样成立，含义却变了（组 7 用的是补跑那份，`provenance` 里的 ci_run
却是首跑）。这份脚本把覆盖变成一条可以核对的记录：同一组保留 **ci_run 更大**的那份，
被替换的写进 `superseded.json`，报表把它单列一节。

用法：
  python scripts/mod-matrix-merge.py --from collected --out matrix
目录约定：`--from` 下每个子目录是一次 run 的产物（`<组号>.json` + `logs/` + `provenance.json`）。
"""
import argparse
import json
import os
import re
import shutil
import sys

GROUP_FILE = re.compile(r"^\d+\.json$")


def run_id_of(directory):
    """这次 run 的 id：优先取 provenance.json 里的 ci_run_id，取不到就记 0（排序时最旧）。"""
    path = os.path.join(directory, "provenance.json")
    if os.path.isfile(path):
        try:
            with open(path, "r", encoding="utf-8") as handle:
                value = json.load(handle).get("ci_run_id") or ""
            digits = re.sub(r"\D", "", str(value))
            return int(digits) if digits else 0
        except (OSError, json.JSONDecodeError):
            return 0
    return 0


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--from", dest="source", required=True)
    parser.add_argument("--out", required=True)
    args = parser.parse_args()

    if not os.path.isdir(args.source):
        print(f"MATRIX_MERGE_FAILED kind=no-source dir={args.source}", file=sys.stderr)
        return 3
    os.makedirs(args.out, exist_ok=True)

    # 每组的候选：(run_id, 文件所在目录, 文件名)。
    # 递归找 `<组号>.json`，并把「最近一个含 provenance.json 的祖先目录」当作这次 run 的根——
    # `gh run download -p 'mod-matrix-*' -D X` 会把每个 artifact 解成 `X/<artifact>/<文件>`，
    # 层级不固定，所以不按固定深度取。
    def run_root_of(path):
        current = os.path.dirname(os.path.abspath(path))
        while current and current != os.path.dirname(current):
            if os.path.isfile(os.path.join(current, "provenance.json")):
                return current
            current = os.path.dirname(current)
        return os.path.dirname(os.path.abspath(path))

    candidates = {}
    for root, _, files in os.walk(args.source):
        for name in files:
            if not GROUP_FILE.match(name):
                continue
            full = os.path.join(root, name)
            run_root = run_root_of(full)
            group = int(name.split(".")[0])
            candidates.setdefault(group, []).append((run_id_of(run_root), root, name))
    if not candidates:
        print(f"MATRIX_MERGE_FAILED kind=no-group-files dir={args.source}", file=sys.stderr)
        return 3

    superseded = []
    for group in sorted(candidates):
        options = sorted(candidates[group], key=lambda item: item[0])
        run_id, source_dir, name = options[-1]
        shutil.copyfile(os.path.join(source_dir, name), os.path.join(args.out, name))
        logs_src = os.path.join(source_dir, "logs")
        if os.path.isdir(logs_src):
            logs_dst = os.path.join(args.out, "logs")
            os.makedirs(logs_dst, exist_ok=True)
            for log_name in os.listdir(logs_src):
                shutil.copyfile(os.path.join(logs_src, log_name), os.path.join(logs_dst, log_name))
        for older_run, _, _ in options[:-1]:
            superseded.append({"group": group, "kept_run": run_id, "superseded_run": older_run})
        print(f"MATRIX_MERGE group={group} kept_run={run_id} candidates={len(options)}")

    with open(os.path.join(args.out, "superseded.json"), "w", encoding="utf-8") as handle:
        json.dump({"superseded": superseded}, handle, ensure_ascii=False, indent=2)
    print(f"MATRIX_MERGE_DONE groups={len(candidates)} superseded={len(superseded)} out={args.out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
