#!/usr/bin/env python3
"""check_canonical_patches.py — 复核 `rules/canonical-patches.tsv` 的每条证据行与建表判据。

三层检查：
1. **结构**：列齐、列数对、功能 id 形态、至少一个别名、别名三列同有同无（`-` 表示缺）、
   同一 (MC 版本, 原版坐标) 只属于一个功能 id（`CANONICAL_PATCH_CONFLICT`）。
2. **证据可复算**：每一条别名引用的 `patches/...:行号` 在对应上游树里真实存在，那一行是新增行（`+`），
   且包含该别名的方法名或本行 `hook_signature` 里的标识符。
3. **与补丁成员表对齐**：`rules/canonical-patch-members.tsv` 里的每个 canonical id 必须是本表的 function id；
   `src/main/resources/patched-members/` 的表里非 `member.*` 的 canonical_patch_id 必须都能在本表查到。

用法（路径按本机现状给默认值）：

    python tools/canonical-patches/check_canonical_patches.py \\
        --tsv rules/canonical-patches.tsv \\
        --forge-1201 ~/.capy/work/src-read/MinecraftForge-1.20.x \\
        --neoforge-1201 ~/.capy/work/neoforge-src/NeoForge-1.20.1 \\
        --neoforge-1211 ~/.capy/work/neoforge-src/NeoForge-1.21.1
"""

from __future__ import annotations

import argparse
import os
import re
import sys

COLUMNS = [
    "function_id", "mc_version", "target_class", "target_member", "target_descriptor", "position",
    "hook_signature", "forge_alias", "forge_mod_param", "forge_evidence",
    "neoforge_alias", "neoforge_mod_param", "neoforge_evidence", "summary",
]
ABSENT = "-"
FUNCTION_ID = re.compile(r"^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$")
MC_VERSION = re.compile(r"^\d+\.\d+(\.\d+)?$")
CLASS_NAME = re.compile(r"^[A-Za-z_$][\w$]*(\.[A-Za-z_$][\w$]*)+$")
POSITION = re.compile(r"^[A-Z][A-Z0-9_]*$")
IDENT = re.compile(r"[A-Za-z_$][A-Za-z0-9_$]{3,}")


def read_rows(path: str):
    rows = []
    header = None
    with open(path, "r", encoding="utf-8") as handle:
        for line_no, raw in enumerate(handle, start=1):
            line = raw.rstrip("\n").rstrip("\r")
            if not line.strip() or line.startswith("#"):
                continue
            cells = line.split("\t")
            if header is None:
                header = cells
                continue
            rows.append((line_no, cells))
    if header != COLUMNS:
        raise SystemExit(f"表头与 COLUMNS 不一致：{header}")
    return rows


def alias_tokens(hook: str, hook_signature: str):
    tokens = set()
    if "#" in hook:
        method = hook.split("#", 1)[1].split("(", 1)[0]
        if method and method != "<init>":
            tokens.add(method)
    for token in IDENT.findall(hook_signature):
        tokens.add(token)
    return tokens


def check_alignment(args, function_ids, problems):
    mapped_members = 0
    if os.path.isfile(args.members_map):
        with open(args.members_map, "r", encoding="utf-8") as handle:
            for line_no, raw in enumerate(handle, start=1):
                line = raw.rstrip("\n")
                if not line.strip() or line.startswith("#") or line.startswith("canonical_patch_id\t"):
                    continue
                cells = line.split("\t")
                if len(cells) < 4:
                    problems.append(f"{args.members_map}:{line_no}: 应有 4 列")
                    continue
                if cells[0] not in function_ids:
                    problems.append(f"{args.members_map}:{line_no}: canonical id 不在规范补丁表里：{cells[0]}")
    manifest = os.path.join(args.patched_members_dir, "manifest.properties")
    if os.path.isfile(manifest):
        props = {}
        with open(manifest, "r", encoding="utf-8") as handle:
            for raw in handle:
                if "=" in raw and not raw.startswith("#"):
                    k, v = raw.rstrip("\n").split("=", 1)
                    props[k] = v
        for key, value in props.items():
            if not key.startswith("table.") or not key.endswith(".file"):
                continue
            table = os.path.join(args.patched_members_dir, value)
            if not os.path.isfile(table):
                problems.append(f"manifest 指向不存在的表：{value}")
                continue
            with open(table, "r", encoding="utf-8") as handle:
                for line_no, raw in enumerate(handle, start=1):
                    line = raw.rstrip("\n")
                    if not line.strip() or line.startswith("#"):
                        continue
                    cells = line.split("\t")
                    if len(cells) < 17:
                        continue
                    cid = cells[16]
                    if cid.startswith("member."):
                        continue
                    mapped_members += 1
                    if cid not in function_ids:
                        problems.append(f"{value}:{line_no}: canonical_patch_id 不在规范补丁表里：{cid}")
    return mapped_members


def main() -> int:
    home = os.path.expanduser("~")
    parser = argparse.ArgumentParser()
    parser.add_argument("--tsv", default=os.path.join("rules", "canonical-patches.tsv"))
    parser.add_argument("--members-map", default=os.path.join("rules", "canonical-patch-members.tsv"))
    parser.add_argument("--patched-members-dir", default=os.path.join("src", "main", "resources", "patched-members"))
    parser.add_argument("--forge-1201", default=os.path.join(home, ".capy/work/src-read/MinecraftForge-1.20.x"))
    parser.add_argument("--neoforge-1201", default=os.path.join(home, ".capy/work/neoforge-src/NeoForge-1.20.1"))
    parser.add_argument("--neoforge-1211", default=os.path.join(home, ".capy/work/neoforge-src/NeoForge-1.21.1"))
    args = parser.parse_args()

    roots = {
        "forge": {"1.20.1": args.forge_1201},
        "neoforge": {"1.20.1": args.neoforge_1201, "1.21.1": args.neoforge_1211},
    }

    problems = []
    rows = read_rows(args.tsv)
    site_owner = {}
    functions = set()
    evidence_checked = 0

    for line_no, cells in rows:
        where = f"{args.tsv}:{line_no}"
        if len(cells) != len(COLUMNS):
            problems.append(f"{where}: {len(cells)} 列，应为 {len(COLUMNS)} 列")
            continue
        row = dict(zip(COLUMNS, cells))
        fid = row["function_id"]
        functions.add(fid)
        if not FUNCTION_ID.match(fid):
            problems.append(f"{where}: function_id 形态不合法 {fid!r}")
        if not MC_VERSION.match(row["mc_version"]):
            problems.append(f"{where}: mc_version 形态不合法 {row['mc_version']!r}")
        if not CLASS_NAME.match(row["target_class"]):
            problems.append(f"{where}: target_class 形态不合法 {row['target_class']!r}")
        if not POSITION.match(row["position"]):
            problems.append(f"{where}: position 形态不合法 {row['position']!r}")
        if row["position"] == "CLASS_DECL" and row["target_member"] != ABSENT:
            problems.append(f"{where}: CLASS_DECL 行的 target_member 必须是 -")
        if not row["hook_signature"].strip() or not row["summary"].strip():
            problems.append(f"{where}: hook_signature / summary 不能为空")

        site = "|".join([row["mc_version"], row["target_class"], row["target_member"],
                         row["target_descriptor"], row["position"]])
        owner = site_owner.setdefault(site, fid)
        if owner != fid:
            problems.append(f"{where}: CANONICAL_PATCH_CONFLICT {site} 已归 {owner}，又归 {fid}")

        for prefix in ("forge", "neoforge"):
            hook, mod_param, evidence = row[f"{prefix}_alias"], row[f"{prefix}_mod_param"], row[f"{prefix}_evidence"]
            if hook == ABSENT:
                if mod_param != ABSENT or evidence != ABSENT:
                    problems.append(f"{where}: {prefix} 别名是 -，但模组侧参数/证据不是 -")
                continue
            if mod_param == ABSENT or evidence == ABSENT:
                problems.append(f"{where}: {prefix} 别名半填（{hook!r}）")
                continue
            root = roots[prefix].get(row["mc_version"])
            if root is None:
                problems.append(f"{where}: 本脚本没有 {prefix}@{row['mc_version']} 的上游树，无法复核证据")
                continue
            rel, sep, line_text = evidence.rpartition(":")
            if not sep or not line_text.isdigit():
                problems.append(f"{where}: 证据形态应为 patches/...:行号，实际 {evidence!r}")
                continue
            patch_file = os.path.join(root, rel)
            if not os.path.isfile(patch_file):
                problems.append(f"{where}: 上游补丁文件不存在 {patch_file}")
                continue
            with open(patch_file, "r", encoding="utf-8", errors="replace") as handle:
                lines = handle.read().splitlines()
            index = int(line_text) - 1
            if index < 0 or index >= len(lines):
                problems.append(f"{where}: 证据行号越界 {evidence}")
                continue
            cited = lines[index]
            if not cited.startswith("+"):
                problems.append(f"{where}: 证据行不是新增行（{rel}:{line_text}）：{cited!r}")
                continue
            if not any(token in cited for token in alias_tokens(hook, row["hook_signature"])):
                problems.append(f"{where}: 证据行里找不到钩子方法名/签名标识符（{rel}:{line_text}）：{cited!r}")
                continue
            evidence_checked += 1

    mapped_members = check_alignment(args, functions, problems)

    if problems:
        for problem in problems:
            print("FAIL", problem)
        print(f"FAILED rows={len(rows)} functions={len(functions)} evidence_checked={evidence_checked} problems={len(problems)}")
        return 1
    print(f"OK rows={len(rows)} functions={len(functions)} conflicts=0 evidence={evidence_checked}/{evidence_checked} "
          f"patched_members_aligned={mapped_members}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
