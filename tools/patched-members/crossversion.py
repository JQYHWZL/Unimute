#!/usr/bin/env python3
"""Cross-version mapping for patch-added members (e.g. 1.20.1 forge -> 1.21.1 forge).

Matches in mojmap coordinates (owner + name + descriptor), strictly:
  1. exact (owner, name, descriptor, kind) in the target patch table     -> CARRY
  2. exact in target vanilla (vanilla absorbed the patch member)        -> NOW_VANILLA
  3. same owner + name, one target descriptor                           -> SEMI_INCREMENT
  4. same name + descriptor moved to another owner (unique)             -> INCREMENT
  5. otherwise                                                          -> UNMAPPABLE (no guessing when ambiguous)

Rows carry both sides' row numbers in the source TSVs and the patched-jar sha256, so every mapping
can be replayed from upstream bytes. `--check` re-generates and compares with an existing file.
"""
import argparse
import hashlib
import os
import struct
import sys
import zipfile

# Reuse the class-file reader and patched-members TSV column order.
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen  # noqa: E402

COLUMNS = gen.__dict__.get("COLUMNS", None)


def read_tsv(path):
    rows = []
    columns = None
    with open(path, "r", encoding="utf-8") as fh:
        for lineno, line in enumerate(fh, 1):
            if line.startswith("# columns:"):
                columns = line.split(":", 1)[1].strip().split("\t")
                continue
            if line.startswith("#") or not line.strip():
                continue
            cells = line.rstrip("\n").split("\t")
            row = dict(zip(columns, cells))
            row["_row"] = lineno
            rows.append(row)
    if columns is None:
        raise SystemExit("missing '# columns:' header in " + path)
    return columns, rows


def vanilla_members(jar):
    out = {}
    for cls, facts in gen.read_jar_classes(jar).items():
        methods = {n + d for _a, n, d in facts["methods"]}
        fields = {n + ":" + d for _a, n, d in facts["fields"]}
        out[cls] = (methods, fields)
    return out


def key(row):
    return (row["owner_mojmap"], row["name"], row["descriptor_mojmap"], row["kind"])


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--source", required=True)
    ap.add_argument("--target", required=True)
    ap.add_argument("--target-vanilla", required=True, help="vanilla client jar in mojmap namespace for target version")
    ap.add_argument("--out", required=True)
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()

    _sc, source_rows = read_tsv(args.source)
    _tc, target_rows = read_tsv(args.target)
    vanilla = vanilla_members(args.target_vanilla)

    target_exact = {}
    target_by_owner_name = {}
    target_by_name_desc = {}
    for row in target_rows:
        target_exact.setdefault(key(row), row)
        target_by_owner_name.setdefault((row["owner_mojmap"], row["name"], row["kind"]), []).append(row)
        target_by_name_desc.setdefault((row["name"], row["descriptor_mojmap"], row["kind"]), []).append(row)

    out_rows = []
    for row in source_rows:
        tier = "UNMAPPABLE"
        target = None
        target_row_no = "-"
        reason = ""
        t = target_exact.get(key(row))
        if t is not None:
            tier, target = "CARRY", t
        else:
            vm, vf = vanilla.get(row["owner_mojmap"], (set(), set()))
            vkey = (row["name"] + row["descriptor_mojmap"]) if row["kind"] == "method" else (row["name"] + ":" + row["descriptor_mojmap"])
            if vkey in (vm if row["kind"] == "method" else vf):
                tier = "NOW_VANILLA"
                reason = "target vanilla declares the same owner+name+descriptor"
            else:
                candidates = target_by_owner_name.get((row["owner_mojmap"], row["name"], row["kind"]), [])
                if len(candidates) == 1:
                    tier, target = "SEMI_INCREMENT", candidates[0]
                elif len(candidates) > 1:
                    tier, reason = "AMBIGUOUS", "multiple target descriptors for same owner+name"
                else:
                    candidates = target_by_name_desc.get((row["name"], row["descriptor_mojmap"], row["kind"]), [])
                    if len(candidates) == 1:
                        tier, target = "INCREMENT", candidates[0]
                    elif len(candidates) > 1:
                        tier, reason = "AMBIGUOUS", "multiple target owners for same name+descriptor"
                    else:
                        tier, reason = "UNMAPPABLE", "no target patch row or vanilla member"
        if target is not None:
            target_row_no = target["_row"]
        out_rows.append({
            "source_mc_version": row["mc_version"],
            "source_loader": row["loader"],
            "source_loader_version": row["loader_version"],
            "source_owner_mojmap": row["owner_mojmap"],
            "source_name": row["name"],
            "source_descriptor_mojmap": row["descriptor_mojmap"],
            "kind": row["kind"],
            "source_canonical_patch_id": row["canonical_patch_id"],
            "tier": tier,
            "target_mc_version": target["mc_version"] if target is not None else "-",
            "target_loader": target["loader"] if target is not None else "-",
            "target_loader_version": target["loader_version"] if target is not None else "-",
            "target_owner_mojmap": target["owner_mojmap"] if target is not None else "-",
            "target_name": target["name"] if target is not None else "-",
            "target_descriptor_mojmap": target["descriptor_mojmap"] if target is not None else "-",
            "target_canonical_patch_id": target["canonical_patch_id"] if target is not None else "-",
            "source_row": str(row["_row"]),
            "target_row": str(target_row_no),
            "source_patched_sha256": row["source_patched_sha256"],
            "target_patched_sha256": target["source_patched_sha256"] if target is not None else "-",
            "source_patch": (row["patch_file"] + ":" + row["patch_line"]) if row["patch_file"] != "-" else "-",
            "reason": reason or "-",
        })

    out_rows.sort(key=lambda r: (r["source_owner_mojmap"], r["source_name"], r["source_descriptor_mojmap"], r["kind"]))
    columns = [
        "source_mc_version", "source_loader", "source_loader_version", "source_owner_mojmap", "source_name",
        "source_descriptor_mojmap", "kind", "source_canonical_patch_id", "tier", "target_mc_version",
        "target_loader", "target_loader_version", "target_owner_mojmap", "target_name", "target_descriptor_mojmap",
        "target_canonical_patch_id", "source_row", "target_row", "source_patched_sha256",
        "target_patched_sha256", "source_patch", "reason",
    ]
    body = "\n".join("\t".join(r[c] for c in columns) for r in out_rows) + "\n"
    text = (
        "# unimute patched-members cross-version v1\n"
        "# columns: " + "\t".join(columns) + "\n"
        + body
    )
    if args.check:
        current = open(args.out, "r", encoding="utf-8").read() if os.path.isfile(args.out) else ""
        if current != text:
            print("MISMATCH " + args.out)
            raise SystemExit(1)
        print("OK " + args.out)
        return
    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    with open(args.out, "w", encoding="utf-8", newline="\n") as fh:
        fh.write(text)
    tiers = {}
    for r in out_rows:
        tiers[r["tier"]] = tiers.get(r["tier"], 0) + 1
    print("rows=" + str(len(out_rows)) + " tiers=" + str(tiers) + " sha256="
          + hashlib.sha256(text.encode("utf-8")).hexdigest())


if __name__ == "__main__":
    main()
