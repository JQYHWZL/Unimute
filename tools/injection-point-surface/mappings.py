import re


def parse_tiny(path):
    ns = None
    cur = None
    out = []
    for raw in open(path, 'r', encoding='utf-8'):
        line = raw.rstrip('\n')
        if not line or line.startswith('#'):
            continue
        parts = line.split('\t')
        if line.startswith('tiny\t'):
            ns = parts[3:]
            continue
        if line.startswith('c\t'):
            cur = {'class': parts[1:], 'members': []}
            out.append(cur)
        elif line.startswith('\t') and cur is not None:
            p = line.lstrip('\t').split('\t')
            if p[0] in ('m', 'f', 'p'):
                cur['members'].append((p[0], p[1], p[2:]))
    return ns or [], out


def map_desc(desc, class_map):
    return re.sub(r'L([^;]+);', lambda m: 'L' + class_map.get(m.group(1), m.group(1)) + ';', desc)


class Mappings:
    """Canonical projection: mojmap/SRG class+member+desc -> intermediary.

    Built from the direct mojmap-intermediary table (so member rows never depend
    on the SRG intermediary table having the same inheritance shape), plus the
    mojmap-srg table to accept SRG-named members from the patched client jar.
    """

    def __init__(self, mojmap_srg=None, srg_inter=None, mojmap_inter=None):
        if mojmap_inter is None:
            raise ValueError('mojmap_inter mapping table is required')
        ns_mi, rows_mi = parse_tiny(mojmap_inter)
        ns_ms, rows_ms = parse_tiny(mojmap_srg) if mojmap_srg else ([], [])
        mi_moj = ns_mi.index('mojmap') if 'mojmap' in ns_mi else 0
        mi_int = ns_mi.index('intermediary') if 'intermediary' in ns_mi else 1
        self.class_m2i = {}
        self.class_i2m = {}
        for row in rows_mi:
            mclass = row['class'][mi_moj]
            iclass = row['class'][mi_int]
            self.class_m2i[mclass] = iclass
            self.class_i2m[iclass] = mclass
        self.mojmap_method_to_int = {}
        self.int_method_to_mojmap = {}
        for row in rows_mi:
            mclass = row['class'][mi_moj]
            iclass = row['class'][mi_int]
            for kind, desc, names in row['members']:
                if kind != 'm' or len(names) < 2:
                    continue
                mname, iname = names[mi_moj], names[mi_int]
                inter_desc = map_desc(desc, self.class_m2i)
                self.mojmap_method_to_int[(mclass, mname, desc)] = (iclass, iname, inter_desc)
                self.int_method_to_mojmap[(iclass, iname, inter_desc)] = (mclass, mname, desc)

        self.srg_method_to_int = {}
        if rows_ms:
            ms_moj = ns_ms.index('mojmap') if 'mojmap' in ns_ms else 0
            ms_srg = ns_ms.index('srg') if 'srg' in ns_ms else 1
            for row in rows_ms:
                c = row['class']
                mclass = c[ms_moj]
                for kind, desc, names in row['members']:
                    if kind != 'm' or len(names) < 2:
                        continue
                    mname, sname = names[ms_moj], names[ms_srg]
                    hit = self.mojmap_method_to_int.get((mclass, mname, desc))
                    if hit is not None:
                        self.srg_method_to_int[(mclass, sname, desc)] = hit
        self.srg_by_class = {}
        for (mclass, sname, desc), hit in self.srg_method_to_int.items():
            self.srg_by_class.setdefault(mclass, {}).setdefault(sname, []).append(hit)
        # unique inherited-name fallbacks (used only when the declaring class has no row)
        self.srg_global = {}
        self.moj_global = {}
        for (mclass, sname, desc), hit in self.srg_method_to_int.items():
            self.srg_global.setdefault((sname, desc), set()).add(hit[1])
        for (mclass, mname, desc), hit in self.mojmap_method_to_int.items():
            self.moj_global.setdefault((mname, desc), set()).add(hit[1])
        self.srg_global = {k: next(iter(v)) for k, v in self.srg_global.items() if len(v) == 1}
        self.moj_global = {k: next(iter(v)) for k, v in self.moj_global.items() if len(v) == 1}

    def class_moj_to_int(self, c):
        return self.class_m2i.get(c, c)

    def class_int_to_moj(self, c):
        return self.class_i2m.get(c, c)

    def method_to_int(self, owner, name, desc, name_ns='mojmap'):
        if owner in self.class_m2i:
            tbl = self.mojmap_method_to_int if name_ns == 'mojmap' else self.srg_method_to_int
            hit = tbl.get((owner, name, desc))
            if hit:
                return hit
            g = self.moj_global if name_ns == 'mojmap' else self.srg_global
            gname = g.get((name, desc))
            if gname:
                return (self.class_m2i[owner], gname, map_desc(desc, self.class_m2i))
            return (self.class_m2i[owner], name, map_desc(desc, self.class_m2i))
        return (owner, name, map_desc(desc, self.class_m2i))
