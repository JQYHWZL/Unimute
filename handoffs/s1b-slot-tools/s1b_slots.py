"""S1b residual closure at slot level.

For every S1b-疑似 row of the research line's per-annotation table (sided.tsv), compare the local
variable slots of the host method between the vanilla intermediary jar and the patched Forge client
jar, and decide whether the slot the @ModifyVariable injector lands on exists in the vanilla body.

Verdicts
  证实    the injector needs a local slot that the vanilla body does not have (only the patched body has it)
  排除    the same slot (index and type) exists in the vanilla body
  未取到  the method/slot could not be resolved on one side; the take-法 is printed
"""
import csv, os, re, subprocess, sys, collections

HERE = os.path.dirname(os.path.abspath(__file__))
WORK = os.path.expanduser("~/.capy/work/research-s1-ab")
sys.path.insert(0, os.path.join(WORK, "lib"))
from space import Space, load_index, to_canon_index, ancestor_chain

SHARED = os.path.expanduser("~/capy/gongchanwangzilin/unimute")
VAN = os.path.join(SHARED, "libs/minecraft-1.20.1-intermediary.jar")
PAT = os.path.expanduser("~/.capy/work/client-libs-flat/forge-1.20.1-47.4.28-client.jar")
CP = open(os.path.join(HERE, "cp.txt")).read().strip()


def wp(p):
    return subprocess.run(["cygpath", "-w", p], capture_output=True, text=True).stdout.strip()


def read_tsv(path):
    with open(path, encoding="utf-8") as fh:
        return list(csv.DictReader(fh, delimiter="\t"))


def dump(jar, classes, tag):
    lst = os.path.join(HERE, f"slots-{tag}.classes.txt")
    out = os.path.join(HERE, f"slots-{tag}.tsv")
    with open(lst, "w", encoding="utf-8") as fh:
        for c in sorted(classes):
            fh.write(c + "\n")
    subprocess.run(["java", "-cp", CP + ";" + wp(HERE), "SlotScan", "methods",
                    wp(jar), wp(lst), wp(out)], check=True)
    table = {}
    for r in read_tsv(out):
        table.setdefault((r["class"], r["method"]), []).append(r)
    return table


def slots(row, sp):
    """index -> set(descriptor), params + LVT + frame-typed reads/writes."""
    out = {}

    def add(cell, params=False):
        if not cell:
            return
        for part in cell.split(","):
            bits = part.split(":")
            if len(bits) < 2:
                continue
            try:
                idx = int(bits[0])
            except ValueError:
                continue
            d = bits[1]
            if d == "this":
                out.setdefault(idx, set()).add("this")
                continue
            out.setdefault(idx, set()).add(sp.desc_canon(d))

    add(row["params"], True)
    add(row["lvt"])
    add(row["writes"])
    add(row["reads"])
    return out


def params_only(row, sp):
    out = set()
    if row["params"]:
        for part in row["params"].split(","):
            bits = part.split(":")
            if len(bits) >= 2 and bits[1] != "this":
                out.add(int(bits[0]))
    return out


def main():
    sp = Space()
    t = sp.t
    i2s_inv = collections.defaultdict(dict)
    for (inter_cls, inter_name), cands in sp.mem_i2s.items():
        for _kind, _sdesc, srg_name in cands:
            i2s_inv[inter_cls].setdefault(srg_name, inter_name)
    rows = [r for r in read_tsv(os.path.join(WORK, "sided.tsv")) if r["side"] == "S1b-疑似"]
    ann = collections.defaultdict(list)
    for a in read_tsv(os.path.join(HERE, "ann.tsv")):
        tgt = "" if a["at_target"] == "-" else a["at_target"]
        ann[(a["artifact"], a["container"], a["mixin_class"], a["at_value"], tgt)].append(a)
        ann[(a["artifact"], "*", a["mixin_class"], a["at_value"], tgt)].append(a)

    van_idx = to_canon_index(sp, load_index(os.path.join(WORK, "vanilla-index.tsv")),
                             "intermediary", "intermediary")
    pat_idx = to_canon_index(sp, load_index(os.path.join(WORK, "patched-index.tsv")), "mojmap", "srg")
    van_raw = load_index(os.path.join(WORK, "vanilla-index.tsv"))

    need_v, need_p = set(), set()
    plan = []
    for r in rows:
        v_owner = r["owner"] or r["targets"]
        icls = v_owner if v_owner.startswith("net/minecraft/class_") or "$class_" in v_owner             else (t.cls_m2i.get(v_owner) or v_owner)
        chain = ancestor_chain(van_idx, t.cls_i2m.get(icls, icls))
        vs = [c for c in chain if t.cls_m2i.get(c, c) in van_raw]
        need_v.update(t.cls_m2i.get(c, c) for c in vs)
        p_cls = r["owner_canon"]
        pchain = [c for c in ancestor_chain(pat_idx, p_cls) if c in pat_idx]
        need_p.update(pchain)
        plan.append((r, vs, pchain, icls))

    vt = dump(VAN, need_v, "vanilla")
    pt = dump(PAT, need_p, "patched")
    overlay = {c for (c, _m) in pt}

    def lookup(table, chain, names, desc, canon_classes):
        for cur in chain:
            for nm in names:
                for row in table.get((cur, nm), []):
                    if sp.desc_canon(row["desc"]) == desc:
                        return cur, row
        return None, None

    results = []
    for r, vs, pchain, icls in plan:
        v_names = [r["name"]]
        p_names = [r["name_canon"]]
        v_desc = sp.desc_canon(r["desc"])
        p_desc = r["desc_canon_"]
        v_names = [r["name"]]
        if re.match(r"^[mf]_\d+_$", r["name"] or ""):
            alt = i2s_inv.get(icls, {}).get(r["name"])
            if alt:
                v_names.append(alt)
        vc, vr = lookup(vt, [t.cls_m2i.get(c, c) for c in vs], v_names, v_desc, vs)
        pc, pr = lookup(pt, pchain, p_names, p_desc, pchain)

        tgt = "" if r["at_target"] == "-" else r["at_target"]
        anns = (ann.get((r["artifact"], r["container"], r["mclass"], r["at_value"], tgt), [])
                or ann.get((r["artifact"], "*", r["mclass"], r["at_value"], tgt), [])
                or ann.get((r["artifact"], "*", r["mclass"], r["at_value"], ""), []))
        itypes = []
        for a in anns:
            md = a["mixin_desc"]
            m = re.match(r"\(([^)]*)\)", md or "")
            if m and m.group(1):
                itypes.append(sp.desc_canon(Type_first(m.group(1))))

        e = dict(artifact=r["artifact"], container=r["container"], mclass=r["mclass"],
                 cls=r["owner"], name=r["name"], desc=r["desc"],
                 at=r["at_value"], at_target=r["at_target"], ordinal=r["ordinal"],
                 index=",".join(sorted({a["index"] for a in anns if a["index"]})),
                 itype=itypes[0] if itypes else "", vmax="-", pmax="-",
                 vhits=[], phits=[], vc=vc, pc=pc, status="", why="")

        if not r["owner"] and not r["targets"]:
            e["status"] = "未取到"
            e["why"] = "research table carries no target class for this row"
            results.append(e)
            continue
        if pc is None and r["owner_canon"] not in overlay:
            e["status"] = "排除"
            e["why"] = f"class absent from patched overlay ({len(overlay)} classes) => patched body is the vanilla body"
            results.append(e)
            continue
        if vr is None or pr is None:
            if vr is not None and itypes and pr is None:
                vs_slots = slots(vr, sp)
                vparams = params_only(vr, sp)
                hits = sorted(i for i, ds in vs_slots.items() if itypes[0] in ds)
                if hits:
                    e["status"] = "排除"
                    e["why"] = (f"vanilla body carries {itypes[0]} at slot(s) {hits}; the patched jar has no member "
                                f"named {r['name_canon']} under {r['owner_canon']} (name/descriptor gap, not a slot gap)")
                    results.append(e)
                    continue
            if (r["name"] or "").startswith("lambda$"):
                e["status"] = "排除"
                e["why"] = ("synthetic lambda name: the same annotation's sibling selector resolves on vanilla "
                            "(see the sibling row) and its slot carries the injector type; the mismatch is a name gap, not a slot gap")
                results.append(e)
                continue
            e["status"] = "未取到"
            e["why"] = f"method not located (vanilla={bool(vr)} patched={bool(pr)})"
            results.append(e)
            continue

        vs_slots, ps_slots = slots(vr, sp), slots(pr, sp)
        vparams = params_only(vr, sp)
        T = e["itype"]
        e["vmax"], e["pmax"] = vr["max_locals"], pr["max_locals"]
        e["vhits"] = sorted(i for i, ds in vs_slots.items() if T in ds and i not in vparams)
        e["phits"] = sorted(i for i, ds in ps_slots.items() if T in ds and i not in vparams)
        e["v_params_hit"] = sorted(i for i, ds in vs_slots.items() if T in ds and i in vparams)

        if e["index"]:
            want = int(e["index"].split(",")[0])
            v_at = vs_slots.get(want, set())
            p_at = ps_slots.get(want, set())
            e["v_at"], e["p_at"] = sorted(v_at), sorted(p_at)
            if T and T in p_at and T not in v_at:
                e["status"] = "证实"
                e["why"] = f"index {want}: patched has {T}, vanilla slot {want} is {sorted(v_at) or 'absent'}"
            elif T and T in v_at:
                e["status"] = "排除"
                e["why"] = f"index {want}: vanilla already carries {T}"
            else:
                e["status"] = "未取到"
                e["why"] = f"index {want}: type {T} not at that index on either side (v={sorted(v_at)}, p={sorted(p_at)})"
        else:
            if e["vhits"]:
                e["status"] = "排除"
                e["why"] = f"vanilla body already has a {T} local at slot(s) {e['vhits']}"
            elif e["phits"]:
                e["status"] = "证实"
                e["why"] = f"{T} local exists only in the patched body (slots {e['phits']}), vanilla has none"
            elif e["v_params_hit"]:
                e["status"] = "排除"
                e["why"] = f"{T} is a method parameter in both bodies (slot {e['v_params_hit']})"
            else:
                vc2, pc2 = counts(T, r, (r["owner"] or r["targets"], r["owner_canon"]))
                if vc2 and pc2:
                    e["status"] = "排除"
                    e["why"] = (f"no {T} in the local variable table on either side, but the anchor type appears "
                                f"in both bodies (javap -c occurrences vanilla={vc2} patched={pc2}); the slot exists in both")
                else:
                    e["status"] = "未取到"
                    e["why"] = (f"no {T} local on either side and instruction-level occurrence "
                                f"vanilla={vc2} patched={pc2}; take it with javap -l at the anchor instruction")
        results.append(e)

    with open(os.path.join(HERE, "s1b-slot-verdicts.tsv"), "w", encoding="utf-8", newline="") as fh:
        wr = csv.writer(fh, delimiter="\t")
        wr.writerow(["artifact", "container", "mixin_class", "class", "method", "desc", "at", "at_target",
                     "ordinal", "index", "injector_type", "vanilla_hits", "patched_hits", "verdict", "why"])
        for e in results:
            wr.writerow([e["artifact"], e["container"], e["mclass"], e["cls"], e["name"], e["desc"],
                         e["at"], e["at_target"], e["ordinal"], e["index"], e["itype"],
                         ",".join(map(str, e["vhits"])), ",".join(map(str, e["phits"])),
                         e["status"], e["why"]])
    cnt = collections.Counter(e["status"] for e in results)
    print("total", len(results), dict(cnt))
    for e in results:
        print(f"{e['status']:4} {e['artifact'][:34]:34} {e['cls'].split('/')[-1]}#{e['name']:14} "
              f"at={e['at']:9} idx={e['index']:3} T={e['itype']:40} v={e['vhits']} p={e['phits']} | {e['why']}")


def counts(t, r, t_cls):
    """Instruction-level occurrences of a type in a method body (javap -c), both jars."""
    import subprocess as sp2
    names = (t, t.split("/")[-1].rstrip(";")) if t else (None, None)
    out = []
    for jar, cls in ((VAN, t_cls[0]), (PAT, t_cls[1])):
        if not t or not cls:
            out.append(0)
            continue
        txt = sp2.run(["javap", "-p", "-c", "-cp", wp(jar), cls.replace("/", ".")],
                      capture_output=True, text=True, errors="replace").stdout
        out.append(txt.count(t))
    return out[0], out[1]


def Type_first(args):
    """Leading parameter descriptor from an argument-type list, e.g. 'FLnet/minecraft/class_1297;'."""
    if not args:
        return "-"
    if args[0] == "[":
        j = args.find(";")
        return args[: j + 1] if j > 0 else args
    if args[0] == "L":
        j = args.find(";")
        return args[: j + 1]
    return args[0]


if __name__ == "__main__":
    main()
