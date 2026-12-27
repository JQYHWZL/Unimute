#!/usr/bin/env python3
"""列出「链里落不下、需要人签字」的跨版本改名候选（只列候选，不生成映射）。

背景：`chain-to-official.py` 只用结构证据（同名 / 挪包唯一 / 成员形状完全一致）把旧类对上目标类；
像 `net/minecraft/resources/ResourceLocation → net/minecraft/resources/Identifier` 这种纯改名没有结构证据，
按规矩不入表。这份清单把这类旧类及其**候选目标**（按成员简单名重合度打分）列出来，等签字。

不写入任何映射表；输出只是一张供人审阅的 TSV，列：旧版本、旧类、旧成员数、候选新类、候选成员数、
重合成员名数、重合度、备注。`--check` 核内容指纹。

    python tools/version-table/renames-needing-signature.py \\
        --old libs/version-tables/1.21.1-mojmap-058c9c6a.tsv.gz \\
        --old libs/version-tables/1.20.1-mojmap-fc1c18e0.tsv.gz \\
        --new libs/version-tables/26.3-snapshot-2-mojmap-43673019.tsv.gz \\
        --out libs/version-tables/1.26.1/identity/renames-needing-signature.tsv
"""

from __future__ import annotations

import argparse
import collections
import gzip
import hashlib
import sys
from pathlib import Path

HEADER = "source_version\told_class\told_members\tcandidate_class\tcandidate_members\tshared_names\tscore\tnote"
THRESHOLD = 0.5
TOP = 3


def load(path: Path):
    classes: dict[str, str] = {}
    members: dict[str, list[tuple[str, str]]] = collections.defaultdict(list)
    with gzip.open(path, "rt", encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#"):
                continue
            cells = line.rstrip("\n").split("\t")
            if len(cells) < 8:
                continue
            if cells[0] == "CLASS":
                classes[cells[1]] = cells[7]
            elif cells[0] in ("METHOD", "FIELD"):
                members[cells[1]].append((cells[0], cells[2]))
    return classes, members


def is_game(name: str) -> bool:
    return name.startswith("net/minecraft/") or name.startswith("com/mojang/")


def signature(members):
    return collections.Counter(members)


def score(old, new):
    if not old or not new:
        return 0.0, 0
    shared = sum(min(old[k], new[k]) for k in old.keys() & new.keys())
    return shared / max(sum(old.values()), sum(new.values())), shared


def main(argv=None) -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--old", action="append", required=True, type=Path)
    parser.add_argument("--new", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args(argv)

    new_classes, new_members = load(args.new)
    new_full = {n for n in new_classes if is_game(n) and new_classes[n] == "full"}
    rows = []
    for old_path in args.old:
        version = old_path.name.split("-mojmap-", 1)[0]
        old_classes, old_members = load(old_path)
        old_full = {n for n in old_classes if is_game(n) and old_classes[n] == "full"}
        added = [n for n in sorted(new_full) if n not in old_classes]
        added_sig = {n: signature(new_members.get(n, [])) for n in added}
        for old_name in sorted(old_full):
            if old_name in new_classes:
                continue
            old_sig = signature(old_members.get(old_name, []))
            scored = []
            for cand in added:
                value, shared = score(old_sig, added_sig[cand])
                if value > 0:
                    scored.append((value, shared, cand))
            scored.sort(key=lambda item: (-item[0], -item[1], item[2]))
            for value, shared, cand in scored[:TOP]:
                if value < THRESHOLD:
                    continue
                rows.append("\t".join([
                    version,
                    old_name,
                    str(sum(old_sig.values())),
                    cand,
                    str(sum(added_sig[cand].values())),
                    str(shared),
                    "%.3f" % value,
                    "candidate-only:needs-human-signature",
                ]))
    text = HEADER + "\n" + "\n".join(rows) + "\n"
    if args.check:
        if not args.out.is_file():
            print("SIGNATURE_LIST_MISSING " + str(args.out), file=sys.stderr)
            return 3
        if args.out.read_text(encoding="utf-8") != text:
            print("SIGNATURE_LIST_STALE 重算结果与落盘不同：" + str(args.out), file=sys.stderr)
            return 3
        print("SIGNATURE_LIST_OK rows=%d sha256=%s" % (len(rows), hashlib.sha256(text.encode()).hexdigest()))
        return 0
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(text, encoding="utf-8")
    print("SIGNATURE_LIST_WRITTEN rows=%d sha256=%s" % (len(rows), hashlib.sha256(text.encode()).hexdigest()))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
