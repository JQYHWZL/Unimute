#!/usr/bin/env python3
"""老版本线的注入点面：只从 Forge 的源码补丁树抽（没有 patched client jar 也能做）。

与 `extract.py` 的 NeoForge 分支同一口径：补丁里新增的装载器钩子调用通过原版类的
LineNumberTable 归到所属方法上；没有字节偏移，因为没打字节差集。逐行带 loader /
mc_version / loader_version 与可复算的补丁证据（`patch:<相对路径>:<行号>`）。

输入：
  --patches              Forge 源码树的 `patches/` 目录
  --vanilla-jar          intermediary 命名的原版客户端 jar（用 tools/version-table/remap-jar.py 生成）
  --mojmap-srg / --srg-intermediary / --mojmap-intermediary   该版本的三张 tiny 映射表
  --loader-universal     Forge universal jar（用来查插入调用 owner 的描述符）
"""

from __future__ import annotations

import argparse
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import extract


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--patches", required=True)
    parser.add_argument("--vanilla-jar", required=True)
    parser.add_argument("--mojmap-srg", required=True)
    parser.add_argument("--srg-intermediary", required=True)
    parser.add_argument("--mojmap-intermediary", required=True)
    parser.add_argument("--loader-universal", required=True)
    parser.add_argument("--loader", default="forge")
    parser.add_argument("--mc-version", required=True)
    parser.add_argument("--loader-version", required=True)
    parser.add_argument("--prefix-subdir", default="minecraft")
    parser.add_argument("--out", required=True)
    args = parser.parse_args(argv)

    mappings = extract.Mappings(args.mojmap_srg, args.srg_intermediary, args.mojmap_intermediary)
    index = extract.LoaderIndex()
    extract.build_loader_index_from_jar(args.loader_universal, index)
    rows, unresolved = extract.source_patch_rows(
        args.patches, args.vanilla_jar, mappings, args.loader, args.mc_version,
        args.loader_version, index, prefix_subdir=args.prefix_subdir)
    rows.sort(key=lambda r: (r["target_class"], r["target_method"], r["target_descriptor"],
                             r["patch_evidence"], r["inserted_name"]))
    out_dir = os.path.dirname(args.out)
    if out_dir:
        os.makedirs(out_dir, exist_ok=True)
    extract.write_tsv(args.out, rows)
    extract.write_props(args.out[:-4] + ".properties", {
        "format": "injection-point-surface v1",
        "loader": args.loader,
        "mc.version": args.mc_version,
        "loader.version": args.loader_version,
        "rows": len(rows),
        "source.vanilla.path": os.path.basename(args.vanilla_jar),
        "source.vanilla.sha256": extract.sha256_file(args.vanilla_jar),
        "source.patches.path": os.path.basename(os.path.normpath(args.patches)),
        "source.patches.sha256": "",
        "source.loader.jar": os.path.basename(args.loader_universal),
        "source.loader.jar.sha256": extract.sha256_file(args.loader_universal),
        "generator": "tools/injection-point-surface/extract-from-patches.py",
        "generator.sha256": extract.sha256_file(os.path.abspath(__file__)),
        "columns": ",".join(extract.COLUMNS),
        "unresolved.calls": len(unresolved),
        "loader_hook.rows": len(rows),
        "byte.offset": "absent (source-patch attribution, no patched client jar)",
    })
    with open(args.out[:-4] + ".unresolved.tsv", "w", encoding="utf-8", newline="\n") as handle:
        handle.write("patch_evidence\tinserted_owner\tinserted_name\tstatus\n")
        for rel, line_no, owner, name, status in unresolved:
            handle.write(f"{rel}:{line_no}\t{owner}\t{name}\t{status}\n")
    print("rows", len(rows), "unresolved", len(unresolved))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
