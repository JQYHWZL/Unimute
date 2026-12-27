#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Surface family sweep: per (mc_version, loader) x class-family counts for
patch surface, injection-point surface, event surface and registry surface.

Read-only for repo sources. Writes TSVs under
`libs/surface-family-sweep-<YYYYMMDD>/` (date defaults to the current local
date; pass `--date` to reproduce a previous sweep).

Run:
    python tools/surface-family-sweep/sweep.py
    python tools/surface-family-sweep/sweep.py --date 20261226
"""
import argparse
import collections
import gzip
import hashlib
import os
import re
import struct
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

FORGE_UNIVERSAL = (
    r"D:/Minecraft/meta/libraries/net/minecraftforge/forge/1.20.1-47.4.28/"
    r"forge-1.20.1-47.4.28-universal.jar"
)
NEOFORGE_TREES = {
    "1.20.1": os.path.expanduser(
        "~/.capy/work/neoforge-src/NeoForge-1.20.1/patches/minecraft"
    ),
    "1.21.1": os.path.expanduser(
        "~/.capy/work/neoforge-src/NeoForge-1.21.1/patches"
    ),
}
FORGE_EVENT_WORK = os.path.expanduser("~/.capy/work/forge-event-classes.txt")

HEADER_KEYS = "kind,class,member,descriptor,note,vanillaAccess,patchedAccess"


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def rel(path):
    try:
        return os.path.relpath(path, ROOT).replace(os.sep, "/")
    except ValueError:
        return path


def read_tsv_rows(path):
    """Read a TSV with optional '# columns: ...' comment header; returns list of dicts."""
    with open(path, "r", encoding="utf-8", errors="replace") as f:
        lines = f.read().splitlines()
    header = None
    for line in lines:
        if line.startswith("# columns:"):
            header = line[len("# columns:"):].strip().split("\t")
            break
    if header is None:
        # first non-comment line is the header
        for line in lines:
            if line.strip() and not line.startswith("#"):
                header = line.split("\t")
                break
    out = []
    for line in lines:
        if not line.strip() or line.startswith("#"):
            continue
        cells = line.split("\t")
        if header and cells[0] == header[0]:
            continue
        row = {header[i]: (cells[i] if i < len(cells) else "") for i in range(len(header))}
        out.append(row)
    return out


def mapping_inverse(path):
    """tiny v2 class map -> {intermediary: mojmap}."""
    inv = {}
    with open(path, "r", encoding="utf-8", errors="replace") as f:
        for line in f:
            cells = line.rstrip("\n").split("\t")
            if not cells or cells[0] != "c":
                continue
            if len(cells) == 3:  # mojmap intermediary
                inv[cells[2]] = cells[1]
            elif len(cells) >= 4:  # official mojmap intermediary
                inv[cells[3]] = cells[2]
    return inv


def fam_of(mojmap):
    parts = mojmap.split("/")
    if mojmap.startswith("net/minecraft/"):
        return "/".join(parts[:3])
    if mojmap.startswith("net/minecraftforge/"):
        return "net/minecraftforge"
    if mojmap.startswith("com/mojang/"):
        return "/".join(parts[:3])
    if mojmap.startswith(("com/", "org/", "io/", "it/")):
        return "/".join(parts[:2])
    return parts[0]


def event_family(cls):
    parts = cls.split("/")
    if len(parts) <= 4:
        return "/".join(parts[:-1])
    return "/".join(parts[:4])


def registry_family(cls):
    parts = cls.split("/")
    base = ["net", "minecraftforge", "registries"]
    if len(parts) > 4:
        return "/".join(parts[:4])
    return "/".join(base)


def load_symtab(path):
    classes, methods, fields = set(), set(), set()
    with gzip.open(path, "rt", encoding="utf-8") as f:
        for line in f:
            if line.startswith("C\t"):
                classes.add(line[2:].rstrip("\n"))
            elif line.startswith("M\t"):
                p = line.rstrip("\n").split("\t")
                if len(p) >= 4:
                    methods.add((p[1], p[2] + p[3]))
            elif line.startswith("F\t"):
                p = line.rstrip("\n").split("\t")
                if len(p) >= 4:
                    fields.add((p[1], p[2] + ":" + p[3]))
    return classes, methods, fields


def source_classes():
    """All classes carried by src/main/java, including nested types ($ names)."""
    classes = set()
    base = os.path.join(ROOT, "src", "main", "java")
    decl_re = re.compile(r"\b(?:class|interface|enum|record)\s+([A-Za-z_][A-Za-z0-9_]*)|\{|\}")
    for d, _, files in os.walk(base):
        for fn in files:
            if not fn.endswith(".java"):
                continue
            path = os.path.join(d, fn)
            outer = os.path.relpath(path, base).replace(os.sep, "/")[:-5]
            classes.add(outer)
            with open(path, "r", encoding="utf-8", errors="replace") as f:
                text = f.read()
            text = re.sub(r"//[^\n]*", "", text)
            text = re.sub(r"/\*.*?\*/", "", text, flags=re.S)
            text = re.sub(r'"(?:\\.|[^"\\])*"', '""', text)
            stack = []
            pending = None
            for m in decl_re.finditer(text):
                tok = m.group(0)
                if m.group(1):
                    pending = m.group(1)
                elif tok == "{":
                    if pending:
                        full = (stack[-1] + "$" + pending) if stack and stack[-1] else outer
                        classes.add(full)
                        stack.append(full)
                        pending = None
                    else:
                        stack.append(None)
                else:
                    if stack:
                        stack.pop()
    return classes


def parse_class_members(data):
    """Return list of (access, name, descriptor) field entries of a class file."""
    i = 8
    cnt = struct.unpack_from(">H", data, i)[0]
    i += 2
    cp = [None] * cnt
    idx = 1
    while idx < cnt:
        tag = data[i]
        i += 1
        if tag == 1:
            ln = struct.unpack_from(">H", data, i)[0]
            i += 2
            cp[idx] = data[i:i + ln].decode("utf-8", "replace")
            i += ln
        elif tag in (3, 4):
            i += 4
        elif tag in (5, 6):
            i += 8
            idx += 1
        elif tag in (7, 8, 16, 19, 20):
            i += 2
        elif tag in (9, 10, 11, 12, 17, 18):
            i += 4
        elif tag == 15:
            i += 3
        idx += 1
    i += 6
    ic = struct.unpack_from(">H", data, i)[0]
    i += 2 + 2 * ic
    fc = struct.unpack_from(">H", data, i)[0]
    i += 2
    out = []
    for _ in range(fc):
        acc, ni, di, ac = struct.unpack_from(">HHHH", data, i)
        i += 8
        out.append((acc, cp[ni], cp[di]))
        for _ in range(ac):
            al = struct.unpack_from(">I", data, i + 2)[0]
            i += 6 + al
    return out


def write_tsv(path, columns, rows):
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write("\t".join(columns) + "\n")
        for r in rows:
            f.write("\t".join(str(r.get(c, "")) for c in columns) + "\n")


def ensure_snapshot(path, fallback, header_comment):
    if os.path.exists(path):
        return
    if not os.path.exists(fallback):
        return
    with open(fallback, "r", encoding="utf-8", errors="replace") as f:
        body = [l.strip() for l in f if l.strip()]
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write("# " + header_comment + "\n")
        for b in body:
            f.write(b.replace(".", "/") + "\n")


def read_snapshot_classes(path):
    out = []
    if not os.path.exists(path):
        return out
    with open(path, "r", encoding="utf-8", errors="replace") as f:
        for line in f:
            line = line.strip()
            if line and not line.startswith("#"):
                out.append(line)
    return out


def list_jar_classes(jar, prefix=None):
    z = zipfile.ZipFile(jar)
    return sorted(
        n[:-6] for n in z.namelist()
        if n.endswith(".class") and (prefix is None or n.startswith(prefix))
    )


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--date", default=None)
    args = ap.parse_args()
    if args.date is None:
        import datetime
        args.date = datetime.date.today().strftime("%Y%m%d")
    out_dir = os.path.join(ROOT, "libs", "surface-family-sweep-" + args.date)
    os.makedirs(out_dir, exist_ok=True)

    sources = []
    def add_source(sid, path, role):
        if os.path.exists(path):
            sources.append({
                "source_id": sid, "path": rel(path) if path.startswith(ROOT) else path,
                "sha256": sha256_file(path), "role": role,
            })

    add_source("forge-patch-surface-1.20.1", os.path.join(ROOT, "libs", "forge-47.4.28-surface-42b42b9a.tsv"), "upstream patch diff")
    add_source("forge-patch-surface-1.21.1", os.path.join(ROOT, "libs", "patched-members", "forge-1.21.1-52.1.20-surface-ef929657.tsv"), "upstream patch diff")
    add_source("neoforge-patch-surface-1.20.1", os.path.join(ROOT, "libs", "patched-members", "neoforge-1.20.1-47.1.106-surface-88cb71f1.tsv"), "upstream patch diff")
    add_source("forge-patched-members-1.20.1", os.path.join(ROOT, "src", "main", "resources", "patched-members", "forge-1.20.1-682dbcd6.tsv"), "our patched-member index")
    add_source("forge-patched-members-1.21.1", os.path.join(ROOT, "src", "main", "resources", "patched-members", "forge-1.21.1-8217c03a.tsv"), "our patched-member index")
    add_source("neoforge-patched-members-1.20.1", os.path.join(ROOT, "src", "main", "resources", "patched-members", "neoforge-1.20.1-7616e425.tsv"), "our patched-member index")
    for ver in ["1.20.1", "1.21.1"]:
        for loader in ["forge", "neoforge"]:
            add_source("inject-%s-%s" % (loader, ver), os.path.join(ROOT, "libs", "injection-point-surface", loader, ver + ".tsv"), "upstream injection-point surface")
    add_source("symtab-1.20.1", os.path.join(ROOT, "src", "main", "resources", "symtab", "1.20.1--31a1386b84da.symtab.gz"), "our host symbol index")
    add_source("symtab-1.21.1", os.path.join(ROOT, "src", "main", "resources", "symtab", "1.21.1--f6b6e5bb0de8.symtab.gz"), "our host symbol index")
    add_source("forge-universal-1.20.1", FORGE_UNIVERSAL, "upstream Forge API jar")
    add_source("mojmap-intermediary-1.20.1", os.path.join(ROOT, "libs", "maps", "mojmap-intermediary-a577a487.tiny"), "class-name projection")
    add_source("official-mojmap-intermediary-1.21.1", os.path.join(ROOT, "libs", "version-tables", "1.21.1", "maps", "official-mojmap-intermediary-33d365d0.tiny"), "class-name projection")

    maps = {
        "1.20.1": mapping_inverse(os.path.join(ROOT, "libs", "maps", "mojmap-intermediary-a577a487.tiny")),
        "1.21.1": mapping_inverse(os.path.join(ROOT, "libs", "version-tables", "1.21.1", "maps", "official-mojmap-intermediary-33d365d0.tiny")),
    }
    symtabs = {}
    for ver, fname in [("1.20.1", "1.20.1--31a1386b84da.symtab.gz"), ("1.21.1", "1.21.1--f6b6e5bb0de8.symtab.gz")]:
        symtabs[ver] = load_symtab(os.path.join(ROOT, "src", "main", "resources", "symtab", fname))
    src_classes = source_classes()

    # ---------------------------------------------------------------- patch surface
    patch_rows = []
    patch_missing = []

    # Upstream diff tables (member-diff measure) vs our patched-members tables.
    surfaces = {
        ("forge", "1.20.1"): os.path.join(ROOT, "libs", "forge-47.4.28-surface-42b42b9a.tsv"),
        ("forge", "1.21.1"): os.path.join(ROOT, "libs", "patched-members", "forge-1.21.1-52.1.20-surface-ef929657.tsv"),
        ("neoforge", "1.20.1"): os.path.join(ROOT, "libs", "patched-members", "neoforge-1.20.1-47.1.106-surface-88cb71f1.tsv"),
    }
    indexes = {
        ("forge", "1.20.1"): os.path.join(ROOT, "src", "main", "resources", "patched-members", "forge-1.20.1-682dbcd6.tsv"),
        ("forge", "1.21.1"): os.path.join(ROOT, "src", "main", "resources", "patched-members", "forge-1.21.1-8217c03a.tsv"),
        ("neoforge", "1.20.1"): os.path.join(ROOT, "src", "main", "resources", "patched-members", "neoforge-1.20.1-7616e425.tsv"),
    }
    for (loader, ver), surf_path in surfaces.items():
        if not os.path.exists(surf_path) or not os.path.exists(indexes[(loader, ver)]):
            continue
        surf = read_tsv_rows(surf_path)
        ours_rows = read_tsv_rows(indexes[(loader, ver)])
        ours_keys = set()
        ours_fam = collections.Counter()
        for r in ours_rows:
            ours_keys.add((r["owner"], r["name"], r["descriptor"]))
            ours_fam[fam_of(r["owner_mojmap"])] += 1
        agg = collections.defaultdict(lambda: collections.Counter())
        for r in surf:
            mj = maps[ver].get(r["class"], r["class"])
            fam = fam_of(mj)
            agg[fam][r["kind"]] += 1
            agg[fam]["rows"] += 1
            if r["kind"] == "MEMBER_ADDED":
                if (r["class"], r["member"], r["descriptor"]) not in ours_keys:
                    agg[fam]["missing_added"] += 1
                    patch_missing.append({
                        "mc_version": ver, "loader": loader, "family": fam,
                        "class": r["class"], "class_mojmap": mj,
                        "member": r["member"], "descriptor": r["descriptor"],
                        "kind": "MEMBER_ADDED",
                    })
        for fam in sorted(set(list(agg.keys()) + list(ours_fam.keys()))):
            c = agg[fam]
            patch_rows.append({
                "mc_version": ver, "loader": loader, "family": fam,
                "upstream_measure": "member-diff",
                "upstream_rows": c["rows"],
                "upstream_added_members": c["MEMBER_ADDED"],
                "upstream_access_changed_members": c["MEMBER_ACCESS_CHANGED"],
                "upstream_class_access_changed": c["CLASS_ACCESS_CHANGED"],
                "upstream_unresolved": c["MEMBER_UNRESOLVED"],
                "indexed_rows": ours_fam[fam],
                "covered_rows": c["MEMBER_ADDED"] - c["missing_added"],
                "missing_rows": c["missing_added"],
                "note": "missing = MEMBER_ADDED rows absent from our patched-members table (owner+name+descriptor)",
            })

    # NeoForge 1.21.1: only the source patch tree exists (no patched client jar, no
    # patched-members table) -> count upstream patch files per family; indexed = 0.
    for ver, tree in NEOFORGE_TREES.items():
        if ("neoforge", ver) in surfaces:
            continue
        fams = collections.Counter()
        if os.path.isdir(tree):
            for d, _, files in os.walk(tree):
                for fn in files:
                    if fn.endswith(".patch"):
                        p = os.path.relpath(os.path.join(d, fn), tree).replace(os.sep, "/")
                        # path is <mojmap package>/<Class>.java.patch
                        cls = p[:-len(".java.patch")] if p.endswith(".java.patch") else p
                        fams[fam_of(cls)] += 1
        for fam in sorted(fams):
            patch_rows.append({
                "mc_version": ver, "loader": "neoforge", "family": fam,
                "upstream_measure": "patch-files",
                "upstream_rows": fams[fam],
                "upstream_added_members": "",
                "upstream_access_changed_members": "",
                "upstream_class_access_changed": "",
                "upstream_unresolved": "",
                "indexed_rows": 0,
                "covered_rows": 0,
                "missing_rows": fams[fam],
                "note": "no patched client jar / no patched-members table; upstream measured by patch files",
            })
        if not fams:
            patch_rows.append({
                "mc_version": ver, "loader": "neoforge", "family": "-",
                "upstream_measure": "patch-files", "upstream_rows": 0,
                "upstream_added_members": "", "upstream_access_changed_members": "",
                "upstream_class_access_changed": "", "upstream_unresolved": "",
                "indexed_rows": 0, "covered_rows": 0, "missing_rows": 0,
                "note": "source patch tree absent at " + tree,
            })

    write_tsv(os.path.join(out_dir, "patch-surface-families.tsv"), [
        "mc_version", "loader", "family", "upstream_measure", "upstream_rows",
        "upstream_added_members", "upstream_access_changed_members",
        "upstream_class_access_changed", "upstream_unresolved", "indexed_rows",
        "covered_rows", "missing_rows", "note",
    ], patch_rows)
    write_tsv(os.path.join(out_dir, "patch-missing-members.tsv"), [
        "mc_version", "loader", "family", "class", "class_mojmap", "member", "descriptor", "kind",
    ], patch_missing)

    # ------------------------------------------------------- injection-point surface
    inj_rows = []
    for ver in ["1.20.1", "1.21.1"]:
        sym_cls, sym_meth, _ = symtabs[ver]
        available = sym_cls | src_classes
        for loader in ["forge", "neoforge"]:
            path = os.path.join(ROOT, "libs", "injection-point-surface", loader, ver + ".tsv")
            if not os.path.exists(path):
                continue
            agg = collections.defaultdict(lambda: collections.Counter())
            miss_owner = collections.defaultdict(collections.Counter)
            for r in read_tsv_rows(path):
                fam = fam_of(r["target_class_official"])
                c = agg[fam]
                c["rows"] += 1
                tc, tm, td = r["target_class"], r["target_method"], r["target_descriptor"]
                target_ok = tc in sym_cls and (tc, tm + td) in sym_meth
                if target_ok:
                    c["target_ok"] += 1
                owner = r["inserted_owner_canonical"]
                if owner == "<dyn>" or owner.startswith(("java/", "javax/", "jdk/", "sun/", "com/", "org/", "io/", "it/",
                                                          "net/minecraft/")):
                    # JDK / preloaded library / 原版类型，不是加载器垫片面。
                    # 原版 owner 用 mojmap 名残留（匿名内部类 canonical 化不到 intermediary 名）时
                    # 不能进「垫片缺类」：原版类由索引 jar 提供，不是我们能补的类。
                    hook_ok = True
                else:
                    hook_ok = owner in available
                if hook_ok:
                    c["hook_ok"] += 1
                else:
                    c["hook_missing"] += 1
                    miss_owner[fam][owner] += 1
                if target_ok and hook_ok:
                    c["covered"] += 1
            for fam in sorted(agg):
                c = agg[fam]
                inj_rows.append({
                    "mc_version": ver, "loader": loader, "family": fam,
                    "upstream_rows": c["rows"],
                    "target_in_index": c["target_ok"],
                    "missing_target": c["rows"] - c["target_ok"],
                    "hook_owner_in_index": c["hook_ok"],
                    "missing_hook": c["hook_missing"],
                    "fully_covered_rows": c["covered"],
                    "missing_rows": c["rows"] - c["covered"],
                    "missing_hook_owners": ";".join(
                        "%s(%d)" % (k, v) for k, v in miss_owner[fam].most_common(5)
                    ),
                })
    write_tsv(os.path.join(out_dir, "injection-point-families.tsv"), [
        "mc_version", "loader", "family", "upstream_rows", "target_in_index",
        "missing_target", "hook_owner_in_index", "missing_hook",
        "fully_covered_rows", "missing_rows", "missing_hook_owners",
    ], inj_rows)

    # --------------------------------------------------------- event surface (Forge 1.20.1)
    events_snapshot = os.path.join(out_dir, "upstream-events-1.20.1-forge.tsv")
    ensure_snapshot(events_snapshot, FORGE_EVENT_WORK,
                    "forged event class list extracted from " + FORGE_UNIVERSAL)
    upstream_events = read_snapshot_classes(events_snapshot)

    anchors_path = os.path.join(ROOT, "src", "main", "resources", "event-anchors", "event-anchors.tsv")
    anchor_counts = collections.Counter()
    if os.path.exists(anchors_path):
        for r in read_tsv_rows(anchors_path):
            anchor_counts[r["event"]] += 1

    upstream_set = set(upstream_events)
    ev_fam = collections.defaultdict(lambda: collections.Counter())
    ev_missing = []
    for cls in upstream_events:
        fam = event_family(cls)
        c = ev_fam[fam]
        c["upstream"] += 1
        if cls in src_classes:
            c["shim"] += 1
        else:
            c["missing"] += 1
            ev_missing.append({
                "mc_version": "1.20.1", "loader": "forge", "family": fam,
                "class": cls, "anchored": "yes" if anchor_counts.get(cls) else "no",
            })
        if anchor_counts.get(cls):
            c["anchored"] += 1

    ev_rows = []
    for fam in sorted(ev_fam):
        c = ev_fam[fam]
        ev_rows.append({
            "mc_version": "1.20.1", "loader": "forge", "family": fam,
            "upstream_classes": c["upstream"],
            "shim_classes": c["shim"],
            "missing_classes": c["missing"],
            "anchored_upstream_classes": c["anchored"],
        })
    write_tsv(os.path.join(out_dir, "event-families.tsv"), [
        "mc_version", "loader", "family", "upstream_classes", "shim_classes",
        "missing_classes", "anchored_upstream_classes",
    ], ev_rows)
    write_tsv(os.path.join(out_dir, "event-missing-classes.tsv"), [
        "mc_version", "loader", "family", "class", "anchored",
    ], ev_missing)

    our_events = sorted(
        c for c in src_classes
        if c.startswith("net/minecraftforge/") and ("/event/" in c or c.endswith("Event"))
    )
    our_ev_rows = [{
        "family": event_family(c),
        "class": c,
        "matched_upstream": "yes" if c in upstream_set else "no",
        "anchor_rows": anchor_counts.get(c, 0),
    } for c in our_events]
    write_tsv(os.path.join(out_dir, "our-event-classes.tsv"), [
        "family", "class", "matched_upstream", "anchor_rows",
    ], our_ev_rows)

    # ------------------------------------------------------- registry surface (Forge 1.20.1)
    reg_snapshot = os.path.join(out_dir, "upstream-registries-1.20.1-forge.tsv")
    if not os.path.exists(reg_snapshot) and os.path.exists(FORGE_UNIVERSAL):
        classes = list_jar_classes(FORGE_UNIVERSAL, "net/minecraftforge/registries/")
        with open(reg_snapshot, "w", encoding="utf-8", newline="\n") as f:
            f.write("# Forge registry classes extracted from " + FORGE_UNIVERSAL + "\n")
            for c in classes:
                f.write(c + "\n")
    upstream_reg = read_snapshot_classes(reg_snapshot)

    reg_fam = collections.defaultdict(lambda: collections.Counter())
    reg_missing = []
    for cls in upstream_reg:
        fam = registry_family(cls)
        c = reg_fam[fam]
        c["upstream"] += 1
        if cls in src_classes:
            c["shim"] += 1
        else:
            c["missing"] += 1
            reg_missing.append({
                "mc_version": "1.20.1", "loader": "forge", "family": fam, "class": cls,
            })
    write_tsv(os.path.join(out_dir, "registry-families.tsv"), [
        "mc_version", "loader", "family", "upstream_classes", "shim_classes", "missing_classes",
    ], [{
        "mc_version": "1.20.1", "loader": "forge", "family": fam,
        "upstream_classes": reg_fam[fam]["upstream"],
        "shim_classes": reg_fam[fam]["shim"],
        "missing_classes": reg_fam[fam]["missing"],
    } for fam in sorted(reg_fam)])
    write_tsv(os.path.join(out_dir, "registry-missing-classes.tsv"), [
        "mc_version", "loader", "family", "class",
    ], reg_missing)

    # ForgeRegistries / ForgeRegistries$Keys public static fields
    field_rows = []
    if os.path.exists(FORGE_UNIVERSAL):
        z = zipfile.ZipFile(FORGE_UNIVERSAL)
        for cls, simple in [("net/minecraftforge/registries/ForgeRegistries", "ForgeRegistries"),
                            ("net/minecraftforge/registries/ForgeRegistries$Keys", "Keys")]:
            up_fields = [n for a, n, d in parse_class_members(z.read(cls + ".class")) if a & 1]
            java_file = os.path.join(ROOT, "src", "main", "java", "net", "minecraftforge", "registries", "ForgeRegistries.java")
            text = open(java_file, "r", encoding="utf-8").read()
            # scope to Keys class when needed
            if simple == "Keys":
                idx = text.find("class Keys")
                scope = text[idx:] if idx >= 0 else ""
            else:
                idx = text.find("class Keys")
                scope = text[:idx] if idx >= 0 else text
            our_fields = set(re.findall(r"public\s+static\s+final\s+[^\n=]+\s+([A-Z][A-Z0-9_]*)\s*=", scope))
            for f in up_fields:
                field_rows.append({
                    "class": cls.replace("/", "."),
                    "field": f,
                    "present": "yes" if f in our_fields else "no",
                })
    write_tsv(os.path.join(out_dir, "forge-registries-fields.tsv"), [
        "class", "field", "present",
    ], field_rows)

    # ------------------------------------------------------------- our registry entrypoints
    entry_rows = []
    reg_shim_dir = os.path.join(ROOT, "src", "main", "java", "net", "minecraftforge", "registries")
    for d, _, files in os.walk(reg_shim_dir):
        for fn in files:
            if fn.endswith(".java"):
                p = os.path.relpath(os.path.join(d, fn), os.path.join(ROOT, "src", "main", "java")).replace(os.sep, "/")[:-5]
                entry_rows.append({"kind": "shim", "class": p, "family": registry_family(p)})
    host_dir = os.path.join(ROOT, "src", "main", "java", "dev", "unimute", "host")
    for fn in sorted(os.listdir(host_dir)):
        if fn.endswith(".java") and "Regist" in fn:
            entry_rows.append({"kind": "host", "class": "dev/unimute/host/" + fn[:-5], "family": "dev/unimute/host"})
    write_tsv(os.path.join(out_dir, "our-registry-entrypoints.tsv"), [
        "kind", "class", "family",
    ], entry_rows)

    # ------------------------------------------------------------------------ sources
    write_tsv(os.path.join(out_dir, "sources.tsv"), [
        "source_id", "path", "sha256", "role",
    ], sources)

    print("wrote sweep to", rel(out_dir))
    print("patch rows", len(patch_rows), "missing members", len(patch_missing))
    print("injection rows", len(inj_rows))
    print("event families", len(ev_rows), "missing classes", len(ev_missing))
    print("registry missing", len(reg_missing), "field rows", len(field_rows))


if __name__ == "__main__":
    main()
