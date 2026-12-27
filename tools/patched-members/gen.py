#!/usr/bin/env python3
"""Derive the patch-member table mechanically from upstream inputs.

Inputs:
  * patched client jar (Forge/NeoForge patched client),
  * vanilla intermediary jar (same Minecraft version),
  * a tiny v2 mapping table (mojmap -> intermediary, or official -> mojmap -> intermediary),
  * optionally a mojmap -> srg tiny table (1.20.1 patched jars name vanilla members in SRG),
  * the upstream `patches/` directory (for the source patch file + line).

Every row is a member that exists in the patched client but not in vanilla, is public or
protected, and was therefore added by a loader patch. The table is content-addressed by the
upstream inputs recorded in the sidecar next to the TSV (`--out`).

The script is read-only for its inputs and writes only `--out` (optional `--sidecar`).
"""
import argparse
import hashlib
import json
import os
import re
import struct
import sys
import zipfile

ACC_PUBLIC = 0x0001
ACC_PROTECTED = 0x0004
ACC_STATIC = 0x0008
ACC_FINAL = 0x0010
ACC_SYNTHETIC = 0x1000
ACC_BRIDGE = 0x0040
ACC_ABSTRACT = 0x0400
ACC_INTERFACE = 0x0200


# --------------------------------------------------------------------------- class files

def parse_class(data):
    i = 0
    magic, _minor, _major, cp_count = struct.unpack_from(">IHHH", data, i)
    if magic != 0xCAFEBABE:
        raise ValueError("not a class file")
    i += 10
    cp = [None] * cp_count
    idx = 1
    while idx < cp_count:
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
            v = struct.unpack_from(">H", data, i)[0]
            i += 2
            cp[idx] = ("u2", v) if tag == 7 else None
        elif tag in (9, 10, 11, 12, 17, 18):
            i += 4
        elif tag == 15:
            i += 3
        else:
            raise ValueError("bad constant pool tag %d" % tag)
        idx += 1

    def utf(n):
        e = cp[n]
        if isinstance(e, tuple):
            return cp[e[1]]
        return e

    def cls_value(class_entry):
        return utf(class_entry[1]) if isinstance(class_entry, tuple) else utf(class_entry)

    access = struct.unpack_from(">H", data, i)[0]
    i += 2
    this_idx = struct.unpack_from(">H", data, i)[0]
    i += 2
    super_idx = struct.unpack_from(">H", data, i)[0]
    i += 2
    if_count = struct.unpack_from(">H", data, i)[0]
    i += 2
    interfaces = []
    for _ in range(if_count):
        interfaces.append(cls_value(cp[struct.unpack_from(">H", data, i)[0]]))
        i += 2

    def members(i):
        count = struct.unpack_from(">H", data, i)[0]
        i += 2
        out = []
        for _ in range(count):
            acc, name_i, desc_i, attr_count = struct.unpack_from(">HHHH", data, i)
            i += 8
            out.append((acc, utf(name_i), utf(desc_i)))
            for _a in range(attr_count):
                alen = struct.unpack_from(">I", data, i + 2)[0]
                i += 6 + alen
        return out, i

    fields, i = members(i)
    methods, i = members(i)
    return {
        "access": access,
        "name": cls_value(cp[this_idx]),
        "super": cls_value(cp[super_idx]) if super_idx else None,
        "interfaces": interfaces,
        "fields": fields,
        "methods": methods,
    }


CLASS_NAME_RE = re.compile(r"L([^;]+);")


def remap_descriptor(desc, class_map):
    return CLASS_NAME_RE.sub(lambda m: "L" + class_map.get(m.group(1), m.group(1)) + ";", desc)


# --------------------------------------------------------------------------- tiny v2

def read_tiny(path):
    """Read a tiny v2 mapping table into class maps and member-name rows."""
    rows = []
    with open(path, "r", encoding="utf-8") as fh:
        head = fh.readline().rstrip("\n")
        parts = head.split("\t")
        if parts[0] != "tiny" or parts[1] != "2":
            raise ValueError("not a tiny v2 table: " + path)
        namespaces = parts[3:]
        current_class = None
        for line in fh:
            line = line.rstrip("\n")
            if not line:
                continue
            cells = line.split("\t")
            while cells and cells[0] == "":
                cells = cells[1:]
            if not cells:
                continue
            if cells[0] == "c":
                current_class = cells[1:]
                rows.append(("c", tuple(current_class), "", ()))
            elif cells[0] in ("m", "f") and current_class is not None:
                kind = cells[0]
                desc = cells[1]
                name_cells = cells[2:]
                rows.append((kind, tuple(current_class), desc, tuple(name_cells)))
    return namespaces, rows


def build_mapping(path, from_ns="mojmap", to_ns="intermediary"):
    """Return (class_map from_ns->to_ns, member_map[(class_from, desc_from, name_from)] -> name_to)."""
    namespaces, rows = read_tiny(path)
    if from_ns not in namespaces or to_ns not in namespaces:
        raise ValueError("table %s has namespaces %s, needs %s and %s" % (path, namespaces, from_ns, to_ns))
    fi = namespaces.index(from_ns)
    ti = namespaces.index(to_ns)
    first_ns = namespaces[0]
    # descriptors in tiny v2 are always written in the first namespace
    desc_in_first = first_ns != from_ns
    first_to_from = {}
    class_map = {}
    for kind, classes, _desc, _names in rows:
        if kind != "c":
            continue
        first_to_from[classes[0]] = classes[fi]
        class_map[classes[fi]] = classes[ti]

    member_map = {}
    for kind, classes, desc, names in rows:
        if kind not in ("m", "f"):
            continue
        if len(names) <= max(fi, ti):
            continue
        cls_from = classes[fi]
        desc_from = remap_descriptor(desc, first_to_from) if desc_in_first else desc
        member_map[(cls_from, desc_from, names[fi])] = names[ti]
    return class_map, member_map


# --------------------------------------------------------------------------- inputs

def read_jar_classes(path):
    out = {}
    with zipfile.ZipFile(path) as z:
        for name in z.namelist():
            if not name.endswith(".class"):
                continue
            out[name[:-6]] = parse_class(z.read(name))
    return out


# --------------------------------------------------------------------------- patches

def scan_patches(patches_root):
    """class internal name -> list of (relative patch file, 1-based line number, text)."""
    index = {}
    for root, _dirs, files in os.walk(patches_root):
        for fn in files:
            if not fn.endswith(".patch"):
                continue
            full = os.path.join(root, fn)
            rel = os.path.relpath(full, patches_root).replace(os.sep, "/")
            cls = None
            if rel.startswith("minecraft/") and rel.endswith(".java.patch"):
                cls = rel[len("minecraft/"):-len(".java.patch")]
            if cls is None:
                continue
            lines = []
            with open(full, "r", encoding="utf-8", errors="replace") as fh:
                for lineno, line in enumerate(fh, 1):
                    if line.startswith("+"):
                        lines.append((lineno, line.rstrip("\n")))
            index[cls] = (rel, lines)
    return index


def find_patch_line(index, owner_mojmap, name, kind):
    entry = index.get(owner_mojmap)
    if not entry:
        return "", ""
    rel, lines = entry
    simple = owner_mojmap.rsplit("/", 1)[-1]
    if name == "<init>":
        needle = re.compile(r"\b" + re.escape(simple) + r"\s*\(")
    elif kind == "field":
        needle = re.compile(r"\b" + re.escape(name) + r"\s*(=|;)")
    else:
        needle = re.compile(r"\b" + re.escape(name) + r"\s*\(")
    for lineno, line in lines:
        # skip pure comment lines and method-body calls by requiring the line to look like a declaration
        body = line[1:].strip()
        if body.startswith("//") or body.startswith("*") or body.startswith("/*"):
            continue
        if needle.search(body):
            return rel, str(lineno)
    return rel, ""


# --------------------------------------------------------------------------- main

def visibility(acc):
    if acc & ACC_PUBLIC:
        return "public"
    if acc & ACC_PROTECTED:
        return "protected"
    if acc & 0x0002:
        return "private"
    return "package"


def load_canonical_members(patch_table, members_table):
    ids = set()
    if patch_table:
        with open(patch_table, "r", encoding="utf-8") as fh:
            for line in fh:
                if line.startswith("#") or line.startswith("function_id\t"):
                    continue
                cells = line.rstrip("\n").split("\t")
                if cells and cells[0]:
                    ids.add(cells[0])
    rules = []
    if members_table:
        with open(members_table, "r", encoding="utf-8") as fh:
            for line in fh:
                if line.startswith("#") or line.startswith("canonical_patch_id\t"):
                    continue
                cells = line.rstrip("\n").split("\t")
                if len(cells) < 4:
                    continue
                cid, ver, prefix, name = cells[0], cells[1], cells[2], cells[3]
                if ids and cid not in ids:
                    raise SystemExit(f"canonical id {cid} not in {patch_table}")
                rules.append((ver, name, prefix, cid))
    return rules


def canonical_id_for(rules, mc_version, owner_mojmap, name_mojmap):
    best = None
    for ver, name, prefix, cid in rules:
        if ver == mc_version and name == name_mojmap and owner_mojmap.startswith(prefix):
            if best is None or len(prefix) > len(best[0]):
                best = (prefix, cid)
    return best[1] if best else None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--patched-client", required=True)
    ap.add_argument("--vanilla-intermediary", default=None)
    ap.add_argument("--vanilla-mojmap", default=None,
                    help="optional vanilla client jar in mojmap namespace; when given the diff is exact in mojmap space")
    ap.add_argument("--vanilla-srg", default=None,
                    help="optional vanilla client jar in the same srg-named namespace as the patched jar; "
                         "used to tell vanilla members from patch-added overloads that keep an srg name")
    ap.add_argument("--mapping", required=True, help="tiny v2 mapping table containing mojmap + intermediary")
    ap.add_argument("--mojmap-srg", default=None, help="optional mojmap->srg tiny table (for SRG-named patched jars)")
    ap.add_argument("--patches", default=None, help="upstream patches/ directory")
    ap.add_argument("--patches-rev", default="-")
    ap.add_argument("--mc-version", required=True)
    ap.add_argument("--loader", required=True)
    ap.add_argument("--loader-version", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--sidecar", default=None)
    ap.add_argument("--srg-named", action="store_true",
                    help="patched jar names vanilla members in SRG (m_/f_); patch-added members use plain names")
    ap.add_argument("--upstream-catalog", default=None,
                    help="optional rules/upstream-patches.tsv for the upstream_patch_id column")
    ap.add_argument("--canonical-patches", default=None,
                    help="optional rules/canonical-patches.tsv: every mapped canonical id must exist there")
    ap.add_argument("--canonical-members", default=None,
                    help="optional rules/canonical-patch-members.tsv: canonical id mapping rules")
    args = ap.parse_args()

    canonical_rules = load_canonical_members(args.canonical_patches, args.canonical_members)

    catalog_by_evidence = {}
    catalog_by_coord = {}
    if args.upstream_catalog:
        with open(args.upstream_catalog, "r", encoding="utf-8") as fh:
            for line in fh:
                if line.startswith("#") or line.startswith("id\t"):
                    continue
                c = line.rstrip("\n").split("\t")
                if len(c) < 8:
                    continue
                if c[3] != "member":
                    continue
                catalog_by_evidence[c[4]] = c[0]
                name = c[2].split("(")[0].strip()
                catalog_by_coord[(c[1], name)] = c[0]

    class_map, member_map = build_mapping(args.mapping)
    # Overriding methods are often declared without a row of their own in the mapping tables (the SRG /
    # intermediary id is shared by every override).  Fall back to the globally unique name mapping when the
    # exact (class, descriptor, name) row is missing.
    int_names = {}
    ambiguous_int = set()
    for (_cls, _desc, name_moj), name_int in member_map.items():
        prev = int_names.get(name_moj)
        if prev is None:
            int_names[name_moj] = name_int
        elif prev != name_int:
            ambiguous_int.add(name_moj)
    for name in ambiguous_int:
        int_names.pop(name, None)

    srg_reverse = {}
    srg_name_to_mojmap = {}
    srg_ambiguous = set()
    if args.mojmap_srg:
        _srg_class_map, srg_map = build_mapping(args.mojmap_srg, "mojmap", "srg")
        # member_map for mojmap->srg is keyed (cls, desc, mojmap_name) -> srg_name
        for (cls, desc, name_moj), name_srg in srg_map.items():
            srg_reverse[(cls, desc, name_srg)] = name_moj
            prev = srg_name_to_mojmap.get(name_srg)
            if prev is None:
                srg_name_to_mojmap[name_srg] = name_moj
            elif prev != name_moj and name_srg not in ("<init>", "<clinit>"):
                srg_ambiguous.add(name_srg)
        for name in srg_ambiguous:
            srg_name_to_mojmap.pop(name, None)

    vanilla_members = {}
    if args.vanilla_intermediary:
        for cls, facts in read_jar_classes(args.vanilla_intermediary).items():
            methods = set()
            fields = set()
            for acc, name, desc in facts["methods"]:
                methods.add(name + desc)
            for acc, name, desc in facts["fields"]:
                fields.add(name + ":" + desc)
            vanilla_members[cls] = (methods, fields)
    vanilla_mojmap = {}
    if args.vanilla_mojmap:
        for cls, facts in read_jar_classes(args.vanilla_mojmap).items():
            methods = set()
            fields = set()
            for acc, name, desc in facts["methods"]:
                methods.add(name + desc)
            for acc, name, desc in facts["fields"]:
                fields.add(name + ":" + desc)
            vanilla_mojmap[cls] = (methods, fields)
    vanilla_srg = {}
    if args.vanilla_srg:
        for cls, facts in read_jar_classes(args.vanilla_srg).items():
            methods = set()
            fields = set()
            for acc, name, desc in facts["methods"]:
                methods.add(name + desc)
            for acc, name, desc in facts["fields"]:
                fields.add(name + ":" + desc)
            vanilla_srg[cls] = (methods, fields)
    if not vanilla_members and not vanilla_mojmap:
        raise SystemExit("need --vanilla-intermediary or --vanilla-mojmap")

    patch_index = scan_patches(args.patches) if args.patches else {}
    patched_sha = hashlib.sha256(open(args.patched_client, "rb").read()).hexdigest()
    vanilla_sha = (hashlib.sha256(open(args.vanilla_intermediary, "rb").read()).hexdigest()
                   if args.vanilla_intermediary else None)
    vanilla_mojmap_sha = (hashlib.sha256(open(args.vanilla_mojmap, "rb").read()).hexdigest()
                          if args.vanilla_mojmap else None)
    map_sha = hashlib.sha256(open(args.mapping, "rb").read()).hexdigest()

    rows = []
    skipped_no_class = 0
    skipped_new_class = 0
    checked = 0
    for cls_moj, facts in read_jar_classes(args.patched_client).items():
        cls_int = class_map.get(cls_moj, cls_moj)
        if cls_int is None:
            skipped_no_class += 1
            continue
        if vanilla_mojmap:
            if cls_moj not in vanilla_mojmap:
                skipped_new_class += 1
                continue
            v_methods, v_fields = vanilla_mojmap[cls_moj]
        else:
            if cls_int not in vanilla_members:
                skipped_new_class += 1
                continue
            v_methods, v_fields = vanilla_members[cls_int]
        for kind, member_list, v_set in (
            ("method", facts["methods"], v_methods),
            ("field", facts["fields"], v_fields),
        ):
            raw_vanilla = vanilla_srg.get(cls_moj, (set(), set()))[0 if kind == "method" else 1] if vanilla_srg else None
            for acc, name, desc in member_list:
                checked += 1
                # Public/protected additions are the mod-facing surface; private additions are kept
                # as well because @Accessor/@Invoker mixins legitimately target them (e.g.
                # Item#renderProperties, FenceGateBlock#openSound).  The access column tells them apart.
                if args.srg_named and raw_vanilla is None and re.match(r"^[mf]_\d+_$", name):
                    # Vanilla members carry their SRG id (m_/f_); without the vanilla srg jar we
                    # can only assume they are never loader additions.
                    continue
                if raw_vanilla is not None:
                    raw_key = (name + desc) if kind == "method" else (name + ":" + desc)
                    if raw_key in raw_vanilla:
                        continue
                if srg_reverse:
                    name_moj = srg_reverse.get((cls_moj, desc, name))
                    if name_moj is None:
                        name_moj = srg_name_to_mojmap.get(name, name)
                else:
                    name_moj = name
                name_int = member_map.get((cls_moj, desc, name_moj))
                desc_int = remap_descriptor(desc, class_map)
                if vanilla_mojmap:
                    moj_key = (name + desc) if kind == "method" else (name + ":" + desc)
                    if moj_key in v_set:
                        continue
                    if name_int is None:
                        name_int = int_names.get(name_moj, name_moj)
                else:
                    if name_int is None:
                        fallback = int_names.get(name_moj)
                        if args.srg_named and re.match(r"^[mf]_\d+_$", name):
                            # The bytecode keeps the SRG name; project it to intermediary even when the
                            # patch added a new descriptor overload under that same name.
                            name_int = fallback if fallback is not None else name_moj
                        else:
                            fallback_key = (
                                (fallback + desc_int) if kind == "method" else (fallback + ":" + desc_int)
                            ) if fallback is not None else None
                            # The global fallback name is for overrides whose mapping row lives on a
                            # supertype.  A patch-added overload with the same name as a vanilla member
                            # keeps its own (unmapped) name, so only accept the fallback when it points
                            # at a vanilla member with this exact descriptor.
                            name_int = fallback if fallback_key in v_set else name_moj
                    key = (name_int + desc_int) if kind == "method" else (name_int + ":" + desc_int)
                    if key in v_set:
                        continue
                patch_file, patch_line = find_patch_line(patch_index, cls_moj, name_moj, kind)
                dotted_owner = cls_moj.replace("/", ".")
                upstream_id = "-"
                if patch_file and patch_line:
                    upstream_id = catalog_by_evidence.get(patch_file + ":" + patch_line, "-")
                if upstream_id == "-" and catalog_by_coord:
                    upstream_id = catalog_by_coord.get((dotted_owner, name_moj), "-")
                rows.append({
                    "mc_version": args.mc_version,
                    "loader": args.loader,
                    "loader_version": args.loader_version,
                    "owner": cls_int,
                    "name": name_int,
                    "descriptor": desc_int,
                    "access": str(acc),
                    "visibility": visibility(acc),
                    "kind": kind,
                    "patch_file": patch_file or "-",
                    "patch_line": patch_line or "-",
                    "owner_mojmap": cls_moj,
                    "descriptor_mojmap": desc,
                    "source_patched_sha256": patched_sha,
                    "patches_rev": args.patches_rev,
                    "upstream_patch_id": upstream_id,
                    "canonical_patch_id": canonical_id_for(
                        canonical_rules, args.mc_version, cls_moj.replace("/", "."), name_moj
                    ) or ("member." + name_int),
                })

    # Stable, deterministic order; deduplicate the exact same coordinate in this table.
    rows.sort(key=lambda r: (r["owner"], r["name"], r["descriptor"], r["kind"]))
    seen = set()
    unique = []
    dupes = 0
    for r in rows:
        key = (r["mc_version"], r["loader"], r["loader_version"], r["owner"], r["name"], r["descriptor"], r["kind"])
        if key in seen:
            dupes += 1
            continue
        seen.add(key)
        unique.append(r)

    columns = [
        "mc_version", "loader", "loader_version", "owner", "name", "descriptor", "access",
        "visibility", "kind", "patch_file", "patch_line", "owner_mojmap", "descriptor_mojmap",
        "source_patched_sha256", "patches_rev", "upstream_patch_id", "canonical_patch_id",
    ]
    body = "\n".join("\t".join(r[c] for c in columns) for r in unique) + ("\n" if unique else "")
    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    with open(args.out, "w", encoding="utf-8", newline="\n") as fh:
        fh.write("# unimute patched-members v1\n")
        fh.write("# columns: " + "\t".join(columns) + "\n")
        fh.write(body)
    body_sha = hashlib.sha256(open(args.out, "rb").read()).hexdigest()

    sidecar = args.sidecar
    if sidecar is None:
        root, _ext = os.path.splitext(args.out)
        sidecar = root + ".properties"
    stats = {
        "rows": len(unique),
        "duplicates.dropped": dupes,
        "checked.members": checked,
        "skipped.class.not.mapped": skipped_no_class,
        "skipped.class.not.vanilla": skipped_new_class,
        "with.patch.source": sum(1 for r in unique if r["patch_file"] != "-"),
        "without.patch.source": sum(1 for r in unique if r["patch_file"] == "-"),
    }
    with open(sidecar, "w", encoding="utf-8", newline="\n") as fh:
        fh.write("format=unimute-patched-members/1\n")
        fh.write("table=" + os.path.basename(args.out) + "\n")
        fh.write("table.sha256=" + body_sha + "\n")
        fh.write("mc_version=" + args.mc_version + "\n")
        fh.write("loader=" + args.loader + "\n")
        fh.write("loader_version=" + args.loader_version + "\n")
        fh.write("source.patched.jar.sha256=" + patched_sha + "\n")
        if vanilla_sha:
            fh.write("source.vanilla.intermediary.sha256=" + vanilla_sha + "\n")
        if vanilla_mojmap_sha:
            fh.write("source.vanilla.mojmap.sha256=" + vanilla_mojmap_sha + "\n")
        fh.write("source.mapping.sha256=" + map_sha + "\n")
        fh.write("source.patches.rev=" + args.patches_rev + "\n")
        if args.patches:
            fh.write("source.patches.dir=" + os.path.basename(os.path.normpath(args.patches)) + "\n")
        if args.upstream_catalog:
            fh.write("source.upstream.catalog.sha256="
                     + hashlib.sha256(open(args.upstream_catalog, "rb").read()).hexdigest() + "\n")
        fh.write("generator=tools/patched-members/gen.py\n")
        fh.write("columns=" + ",".join(columns) + "\n")
        for k, v in stats.items():
            fh.write(k + "=" + str(v) + "\n")
    print(json.dumps(stats, ensure_ascii=False))
    print("out=" + args.out + " sha256=" + body_sha)


if __name__ == "__main__":
    main()
