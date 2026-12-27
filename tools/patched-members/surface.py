#!/usr/bin/env python3
"""Diff vanilla client vs loader-patched client: classes and members.

Companion to `gen.py` (patched-members index) and to ForgePatchSurfaceMain:
produces the same three-state patch surface as
`libs/forge-47.4.28-surface-42b42b9a.tsv` but from two mojmap-named client
jars, projecting class names and descriptors to intermediary with the
official->mojmap->intermediary tiny table.

Rows:
  CLASS_ADDED / CLASS_REMOVED / CLASS_ACCESS_CHANGED
  MEMBER_ADDED / MEMBER_REMOVED / MEMBER_ACCESS_CHANGED

A patched jar holds both patched vanilla classes and the loader's own classes
(net/minecraftforge/**, net/neoforged/**). The latter are not patch surface and
are counted in surface.forge.own.classes, never as CLASS_ADDED.

Read-only for its inputs; writes only --out and --sidecar.
"""
import argparse
import hashlib
import os
import re
import struct
import zipfile

CLASS_NAME_RE = re.compile(r"L([^;]+);")


def parse_class(data):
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
        else:
            raise ValueError("bad constant pool tag %d" % tag)
        idx += 1
    access = struct.unpack_from(">H", data, i)[0]
    i += 2
    i += 4  # this_class, super_class
    ic = struct.unpack_from(">H", data, i)[0]
    i += 2 + 2 * ic
    out = {}
    for kind in ("fields", "methods"):
        c = struct.unpack_from(">H", data, i)[0]
        i += 2
        arr = []
        for _ in range(c):
            acc, ni, di, ac = struct.unpack_from(">HHHH", data, i)
            i += 8
            arr.append((acc, cp[ni], cp[di]))
            for _ in range(ac):
                al = struct.unpack_from(">I", data, i + 2)[0]
                i += 6 + al
        out[kind] = arr
    return access, out


def read_tiny(path, from_ns="mojmap", to_ns="intermediary"):
    """tiny v2 table: class map plus (class, desc, name) member map from_ns -> to_ns.

    Descriptors are written in the first namespace, so they are remapped into
    from_ns before indexing the member map (same rule as gen.py).
    """
    with open(path, "r", encoding="utf-8") as fh:
        head = fh.readline().rstrip("\n").split("\t")
        if head[0] != "tiny" or head[1] != "2":
            raise ValueError("not a tiny v2 table: " + path)
        namespaces = head[3:]
        fi = namespaces.index(from_ns)
        ti = namespaces.index(to_ns)
        first = 0
        cmap = {}
        first_to_from = {}
        entries = []
        current = None
        for line in fh:
            if not line.strip():
                continue
            cells = line.rstrip("\n").split("\t")
            while cells and cells[0] == "":
                cells = cells[1:]
            if not cells:
                continue
            if cells[0] == "c":
                row = cells[1:]
                current = row if len(row) > max(fi, ti) else None
                if current is not None:
                    cmap[row[fi]] = row[ti]
                    first_to_from[row[first]] = row[fi]
            elif cells[0] in ("m", "f") and current is not None:
                entries.append((current[fi], cells[1], cells[2:]))
    member_map = {}
    for cls_from, desc, names in entries:
        if len(names) <= max(fi, ti):
            continue
        desc_from = remap_descriptor(desc, first_to_from) if first != fi else desc
        member_map[(cls_from, desc_from, names[fi])] = names[ti]
    return cmap, member_map


def unique_name_fallback(member_map):
    """Global name fallback: only names that map to exactly one target name."""
    out = {}
    ambiguous = set()
    for (_cls, _desc, src), dst in member_map.items():
        prev = out.get(src)
        if prev is None:
            out[src] = dst
        elif prev != dst:
            ambiguous.add(src)
    for src in ambiguous:
        out.pop(src, None)
    return out


def remap_descriptor(desc, cmap):
    return CLASS_NAME_RE.sub(lambda m: "L" + cmap.get(m.group(1), m.group(1)) + ";", desc)


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def read_jar(path):
    out = {}
    with zipfile.ZipFile(path) as z:
        for name in z.namelist():
            if not name.endswith(".class"):
                continue
            out[name[:-6]] = parse_class(z.read(name))
    return out


def access_text(acc):
    names = []
    for bit, label in (
        (0x0001, "public"), (0x0004, "protected"), (0x0002, "private"),
        (0x0008, "static"), (0x0010, "final"), (0x0040, "bridge"),
        (0x0080, "varargs"), (0x0100, "native"), (0x0200, "interface"),
        (0x0400, "abstract"), (0x0800, "strict"), (0x1000, "synthetic"),
    ):
        if acc & bit:
            names.append(label)
    return " ".join(names) if names else "package"


def family_of(cls):
    parts = cls.split("/")
    if cls.startswith("net/minecraft/"):
        return "/".join(parts[:3])
    if cls.startswith(("net/minecraftforge/", "net/neoforged/")):
        return "/".join(parts[:2])
    if cls.startswith("com/mojang/"):
        return "/".join(parts[:3])
    return "/".join(parts[:2])


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--vanilla", required=True, help="vanilla client jar (mojmap namespace)")
    ap.add_argument("--patched", required=True, help="loader-patched client jar (mojmap namespace)")
    ap.add_argument("--mapping", required=True, help="official->mojmap->intermediary tiny v2")
    ap.add_argument("--mc-version", required=True)
    ap.add_argument("--loader", required=True)
    ap.add_argument("--loader-version", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--sidecar", default=None)
    ap.add_argument("--srg-named", action="store_true",
                    help="jars name vanilla members in SRG (m_/f_); patch-added members keep plain names")
    ap.add_argument("--mojmap-srg", default=None,
                    help="mojmap->srg tiny v2 table (required with --srg-named)")
    args = ap.parse_args()

    cmap, member_map = read_tiny(args.mapping)
    name_fallback = unique_name_fallback(member_map)

    srg_reverse = {}
    srg_name_to_mojmap = {}
    if args.srg_named:
        if not args.mojmap_srg:
            raise SystemExit("--srg-named requires --mojmap-srg")
        _srg_cmap, srg_map = read_tiny(args.mojmap_srg, "mojmap", "srg")
        srg_ambiguous = set()
        for (cls, desc, name_moj), name_srg in srg_map.items():
            srg_reverse[(cls, desc, name_srg)] = name_moj
            prev = srg_name_to_mojmap.get(name_srg)
            if prev is None:
                srg_name_to_mojmap[name_srg] = name_moj
            elif prev != name_moj and name_srg not in ("<init>", "<clinit>"):
                srg_ambiguous.add(name_srg)
        for name in srg_ambiguous:
            srg_name_to_mojmap.pop(name, None)

    def member_name(cls_moj, desc_moj, name_raw):
        if args.srg_named and not re.match(r"^[mf]_\d+_$", name_raw):
            mapped = member_map.get((cls_moj, desc_moj, name_raw))
            return mapped if mapped is not None else name_raw
        name_moj = name_raw
        if args.srg_named:
            name_moj = srg_reverse.get((cls_moj, desc_moj, name_raw)) or srg_name_to_mojmap.get(name_raw, name_raw)
        mapped = member_map.get((cls_moj, desc_moj, name_moj))
        if mapped is not None:
            return mapped
        return name_fallback.get(name_moj, name_moj)

    vanilla = read_jar(args.vanilla)
    patched = read_jar(args.patched)

    rows = []
    skipped = []
    forge_own = []
    counts = {
        "class_added": 0, "class_removed": 0, "class_access": 0,
        "member_added": 0, "member_removed": 0, "member_access": 0,
        "member_compared": 0,
    }

    for cls in sorted(patched):
        p_access, p_members = patched[cls]
        if cls not in vanilla:
            if cls.startswith(("net/minecraftforge/", "net/neoforged/")):
                forge_own.append(cls)
                continue
            if cls not in cmap:
                skipped.append(cls)
                continue
            out_cls = cmap[cls]
            rows.append(("CLASS_ADDED", out_cls, "", "", "class added by loader", "", str(p_access)))
            counts["class_added"] += 1
            continue
        v_access, v_members = vanilla[cls]
        out_cls = cmap.get(cls, cls)
        if v_access != p_access:
            rows.append((
                "CLASS_ACCESS_CHANGED", out_cls, "", "",
                "access: %s -> %s" % (access_text(v_access), access_text(p_access)),
                str(v_access), str(p_access),
            ))
            counts["class_access"] += 1
        for kind, key_kind in (("fields", "field"), ("methods", "method")):
            v_map = {}
            for acc, name, desc in v_members[kind]:
                v_map[(name, desc)] = acc
            p_map = {}
            for acc, name, desc in p_members[kind]:
                p_map[(name, desc)] = acc
            for key, p_acc in sorted(p_map.items()):
                name, desc = key
                out_name = member_name(cls, desc, name)
                out_desc = remap_descriptor(desc, cmap)
                counts["member_compared"] += 1
                if key not in v_map:
                    rows.append((
                        "MEMBER_ADDED", out_cls, out_name, out_desc,
                        "added-by-patch: absent from vanilla %s (%s)" % (args.mc_version, key_kind),
                        "", str(p_acc),
                    ))
                    counts["member_added"] += 1
                elif v_map[key] != p_acc:
                    rows.append((
                        "MEMBER_ACCESS_CHANGED", out_cls, out_name, out_desc,
                        "access: %s -> %s" % (access_text(v_map[key]), access_text(p_acc)),
                        str(v_map[key]), str(p_acc),
                    ))
                    counts["member_access"] += 1
            for key, v_acc in sorted(v_map.items()):
                if key not in p_map:
                    name, desc = key
                    rows.append((
                        "MEMBER_REMOVED", out_cls, member_name(cls, desc, name), remap_descriptor(desc, cmap),
                        "absent from patched client", str(v_acc), "",
                    ))
                    counts["member_removed"] += 1

    for cls in sorted(vanilla):
        if cls not in patched:
            out_cls = cmap.get(cls, cls)
            rows.append(("CLASS_REMOVED", out_cls, "", "", "absent from patched client", "", ""))
            counts["class_removed"] += 1

    rows.sort()
    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    with open(args.out, "w", encoding="utf-8", newline="\n") as fh:
        fh.write("# %s patch surface: vanilla vs patched (%s %s)\n" % (args.loader, args.mc_version, args.loader_version))
        fh.write("# columns: kind\tclass\tmember\tdescriptor\tnote\tvanillaAccess\tpatchedAccess\n")
        for r in rows:
            fh.write("\t".join(r) + "\n")
    out_sha = sha256_file(args.out)

    sidecar = args.sidecar or (os.path.splitext(args.out)[0] + ".properties")
    with open(sidecar, "w", encoding="utf-8", newline="\n") as fh:
        fh.write("surface=" + os.path.basename(args.out) + "\n")
        fh.write("surface.sha256=" + out_sha + "\n")
        fh.write("format=tsv\n")
        fh.write("columns=kind,class,member,descriptor,note,vanillaAccess,patchedAccess\n")
        fh.write("namespace=intermediary\n")
        fh.write("source.vanilla.path=" + os.path.abspath(args.vanilla) + "\n")
        fh.write("source.vanilla.sha256=" + sha256_file(args.vanilla) + "\n")
        fh.write("source.vanilla.classes=" + str(len(vanilla)) + "\n")
        fh.write("source.patched.path=" + os.path.abspath(args.patched) + "\n")
        fh.write("source.patched.sha256=" + sha256_file(args.patched) + "\n")
        fh.write("source.patched.classes=" + str(len(patched)) + "\n")
        fh.write("source.mappings.path=" + os.path.abspath(args.mapping) + "\n")
        fh.write("source.mappings.sha256=" + sha256_file(args.mapping) + "\n")
        if args.mojmap_srg:
            fh.write("source.mojmap.srg.sha256=" + sha256_file(args.mojmap_srg) + "\n")
        fh.write("generator=tools/patched-members/surface.py\n")
        fh.write("surface.classes.added=%d\n" % counts["class_added"])
        fh.write("surface.classes.removed=%d\n" % counts["class_removed"])
        fh.write("surface.classes.access.changed=%d\n" % counts["class_access"])
        fh.write("surface.members.added=%d\n" % counts["member_added"])
        fh.write("surface.members.removed=%d\n" % counts["member_removed"])
        fh.write("surface.members.access.changed=%d\n" % counts["member_access"])
        fh.write("surface.members.compared=%d\n" % counts["member_compared"])
        fh.write("surface.rows=%d\n" % len(rows))
        fh.write("surface.forge.own.classes=%d\n" % len(forge_own))
        fh.write("surface.skipped=%d\n" % len(skipped))
        if skipped:
            fh.write("skipped.classes=" + ",".join(skipped[:20]) + "\n")
    print("rows=%d %s" % (len(rows), counts))
    print("out=" + args.out + " sha256=" + out_sha)


if __name__ == "__main__":
    main()
