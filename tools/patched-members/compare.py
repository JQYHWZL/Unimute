#!/usr/bin/env python3
"""Compare an upstream patch-surface table against our patched-members index.

Rows in the surface table are already projected to intermediary; our index is
keyed by (owner, name, descriptor) in the same namespace. `MEMBER_ADDED` rows
that do not appear in the index are the gap rows; every other kind is counted
per class family.

Writes:
  --gaps-out      gap rows (one per missing upstream added member)
  --families-out  per-family counts (upstream rows by kind, indexed, missing)

Read-only for inputs.
"""
import argparse
import collections
import os


def read_rows(path):
    rows = []
    header = None
    with open(path, "r", encoding="utf-8") as fh:
        for line in fh:
            if line.startswith("# columns:"):
                header = line[len("# columns:"):].strip().split("\t")
                continue
            if line.startswith("#") or not line.strip():
                continue
            cells = line.rstrip("\n").split("\t")
            if header is None:
                header = ["kind", "class", "member", "descriptor", "note", "vanillaAccess", "patchedAccess"]
            if cells[0] == header[0]:
                continue
            rows.append({header[i]: (cells[i] if i < len(cells) else "") for i in range(len(header))})
    return rows


def family_of(mojmap_or_int):
    cls = mojmap_or_int
    parts = cls.split("/")
    if cls.startswith("net/minecraft/"):
        return "/".join(parts[:3])
    if cls.startswith(("net/minecraftforge/", "net/neoforged/")):
        return "/".join(parts[:2])
    if cls.startswith("com/mojang/"):
        return "/".join(parts[:3])
    return "/".join(parts[:2])


def int_to_mojmap(mapping_path):
    out = {}
    with open(mapping_path, "r", encoding="utf-8") as fh:
        head = fh.readline().rstrip("\n").split("\t")
        ns = head[3:]
        fi = ns.index("mojmap")
        ti = ns.index("intermediary")
        for line in fh:
            if not line.startswith("c\t"):
                continue
            cells = line.rstrip("\n").split("\t")[1:]
            if len(cells) > max(fi, ti):
                out[cells[ti]] = cells[fi]
    return out


def write_tsv(path, columns, rows):
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as fh:
        fh.write("\t".join(columns) + "\n")
        for r in rows:
            fh.write("\t".join(str(r.get(c, "")) for c in columns) + "\n")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--surface", required=True)
    ap.add_argument("--index", required=True)
    ap.add_argument("--mapping", required=True, help="official->mojmap->intermediary tiny v2")
    ap.add_argument("--mc-version", required=True)
    ap.add_argument("--loader", required=True)
    ap.add_argument("--gaps-out", required=True)
    ap.add_argument("--families-out", required=True)
    args = ap.parse_args()

    surf = read_rows(args.surface)
    int2moj = int_to_mojmap(args.mapping)

    ours = set()
    ours_fam = collections.Counter()
    for row in read_rows(args.index):
        ours.add((row["owner"], row["name"], row["descriptor"]))
        ours_fam[family_of(int2moj.get(row["owner"], row["owner"]))] += 1

    agg = collections.defaultdict(lambda: collections.Counter())
    gaps = []
    for r in surf:
        cls = r["class"]
        moj = int2moj.get(cls, cls)
        fam = family_of(moj)
        c = agg[fam]
        c["rows"] += 1
        c[r["kind"]] += 1
        if r["kind"] == "MEMBER_ADDED":
            if (cls, r["member"], r["descriptor"]) not in ours:
                c["missing_added"] += 1
                gaps.append({
                    "mc_version": args.mc_version, "loader": args.loader, "family": fam,
                    "class": cls, "class_mojmap": moj,
                    "member": r["member"], "descriptor": r["descriptor"],
                    "kind": "MEMBER_ADDED",
                })

    fam_rows = []
    for fam in sorted(set(list(agg) + list(ours_fam))):
        c = agg[fam]
        fam_rows.append({
            "mc_version": args.mc_version, "loader": args.loader, "family": fam,
            "upstream_rows": c["rows"],
            "upstream_added_members": c["MEMBER_ADDED"],
            "upstream_access_changed_members": c["MEMBER_ACCESS_CHANGED"],
            "upstream_removed_members": c["MEMBER_REMOVED"],
            "upstream_class_access_changed": c["CLASS_ACCESS_CHANGED"],
            "indexed_rows": ours_fam[fam],
            "covered_added": c["MEMBER_ADDED"] - c["missing_added"],
            "missing_added": c["missing_added"],
        })
    write_tsv(args.gaps_out, [
        "mc_version", "loader", "family", "class", "class_mojmap", "member", "descriptor", "kind",
    ], gaps)
    write_tsv(args.families_out, [
        "mc_version", "loader", "family", "upstream_rows", "upstream_added_members",
        "upstream_access_changed_members", "upstream_removed_members",
        "upstream_class_access_changed", "indexed_rows", "covered_added", "missing_added",
    ], fam_rows)
    added = sum(c["MEMBER_ADDED"] for c in agg.values())
    print("families=%d added=%d missing=%d" % (len(fam_rows), added, len(gaps)))


if __name__ == "__main__":
    main()
