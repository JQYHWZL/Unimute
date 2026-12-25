"""Build the injection-point surface for one (loader, mc_version) pair.

An injection point is a call instruction that the loader's source patch inserts
into an existing vanilla method.  For Forge we diff the patched client jar
against the vanilla intermediary jar (exact bytecode offsets).  For NeoForge we
parse its patches/*.patch tree and attribute every added loader hook call to the
enclosing vanilla method through the vanilla LineNumberTable; the byte offset is
left empty because the NeoForge patched client jar is not part of the inputs.

Rows are emitted per loader (never merged).  Every row carries loader,
mc_version, loader_version, and a reproducible source evidence string.
"""
import argparse
import difflib
import hashlib
import os
import re
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import classfile
from mappings import Mappings, map_desc

COLUMNS = [
    'row_id', 'loader', 'mc_version', 'loader_version',
    'target_class', 'target_class_official', 'target_method', 'target_method_official',
    'target_descriptor', 'position', 'anchor', 'anchor_ordinal', 'byte_offset',
    'inserted_owner', 'inserted_name', 'inserted_descriptor',
    'inserted_owner_canonical', 'inserted_name_canonical', 'inserted_descriptor_canonical',
    'hook_family', 'patch_evidence', 'source_evidence', 'canonical_patch',
]


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


CANONICAL_ALIASES = [
    # (function_id, target_class_official, target_method_official,
    #  inserted_owner_canonical, inserted_name_canonical)
    ('block.break.hook', 'net/minecraft/server/level/ServerPlayerGameMode', 'destroyBlock',
     'net/minecraftforge/common/ForgeHooks', 'onBlockBreakEvent'),
    ('block.break.hook', 'net/minecraft/server/level/ServerPlayerGameMode', 'destroyBlock',
     'net/neoforged/neoforge/common/CommonHooks', 'fireBlockBreak'),
    ('living.damage.hook', 'net/minecraft/world/entity/LivingEntity', 'actuallyHurt',
     'net/minecraftforge/common/ForgeHooks', 'onLivingHurt'),
    ('living.damage.hook', 'net/minecraft/world/entity/LivingEntity', 'actuallyHurt',
     'net/neoforged/neoforge/common/CommonHooks', 'onLivingDamagePre'),
    ('entity.capability.attach', 'net/minecraft/world/entity/Entity', '<init>',
     'net/minecraftforge/common/capabilities/CapabilityProvider', 'gatherCapabilities'),
    ('entity.capability.attach', 'net/minecraft/world/entity/Entity', 'getCapability',
     'net/neoforged/neoforge/capabilities/EntityCapability', 'getCapability'),
]


def canonical_patch_for(row):
    for function_id, cls, method, owner, name in CANONICAL_ALIASES:
        if (row['target_class_official'] == cls and row['target_method_official'] == method
                and row['inserted_owner_canonical'] == owner
                and row['inserted_name_canonical'] == name):
            return function_id
    return ''


def row_id(row):
    key = '|'.join(str(row.get(c, '')) for c in [
        'loader', 'mc_version', 'loader_version', 'target_class', 'target_method',
        'target_descriptor', 'position', 'anchor', 'anchor_ordinal', 'byte_offset',
        'inserted_owner', 'inserted_name', 'inserted_descriptor', 'patch_evidence'])
    return 'IP-' + hashlib.sha1(key.encode('utf-8')).hexdigest()[:16]


def method_start_index(vanilla_jar, inter_class, mappings, vanilla_names='intermediary'):
    """[(start_line, inter_name, inter_desc, mojmap_name)] sorted by start_line."""
    read_name = inter_class
    if vanilla_names == 'mojmap':
        read_name = mappings.class_int_to_moj(inter_class)
    try:
        data = zipfile.ZipFile(vanilla_jar).read(read_name + '.class')
    except KeyError:
        return []
    c = classfile.CF(data)
    out = []
    for m in c.invokes():
        if not m['lines']:
            continue
        start = min(line for _, line in m['lines'])
        if vanilla_names == 'mojmap':
            hit = mappings.mojmap_method_to_int.get((read_name, m['name'], m['desc']))
            if hit is None:
                continue
            iname, idesc = hit[1], hit[2]
            moj = mappings.int_method_to_mojmap.get((inter_class, iname, idesc))
            out.append((start, iname, idesc, moj[1] if moj else m['name']))
        else:
            moj = mappings.int_method_to_mojmap.get((inter_class, m['name'], m['desc']))
            out.append((start, m['name'], m['desc'], moj[1] if moj else m['name']))
    out.sort(key=lambda x: x[0])
    return out


def method_at(starts, line):
    best = None
    for entry in starts:
        if entry[0] <= line:
            best = entry
        else:
            break
    return best


HUNK_RE = re.compile(r'^@@ -(\d+)(?:,(\d+))? \+(\d+|_)(?:,(\d+))? @@')
METHOD_DECL_RE = re.compile(
    r'^\s*(?:(?:public|protected|private|static|final|abstract|synchronized|native|default)\s+)*'
    r'[A-Za-z0-9_<>\[\],.?$]+\s+([A-Za-z_$][\w$]*)\s*\([^;]*\)\s*(?:throws [\w., ]+)?\{?\s*$')
CALL_RE = re.compile(
    r'(?:new\s+)?((?:[A-Za-z_]\w*\.)*[A-Z]\w*)\s*\.\s*([A-Za-z_$][\w$]*)\s*\(')
CTOR_RE = re.compile(r'new\s+((?:[A-Za-z_]\w*\.)*[A-Z]\w*)\s*\(')
LOADER_PREFIXES = ('net/minecraftforge/', 'net/neoforged/')


def parse_patch(path):
    """Yield hunks: dict(old_start, lines=[(tag, text, patch_line_no, old_line, indent)])."""
    with open(path, encoding='utf-8', errors='replace') as f:
        raw = f.read().splitlines()
    i = 0
    while i < len(raw):
        m = HUNK_RE.match(raw[i])
        if not m:
            i += 1
            continue
        old_line = int(m.group(1))
        patch_start = i + 2  # 1-based line number of the hunk body first line
        body = []
        i += 1
        while i < len(raw) and not raw[i].startswith('@@'):
            line = raw[i]
            if line.startswith('diff ') or line.startswith('--- ') or line.startswith('+++ '):
                break
            tag = line[:1] if line[:1] in ('+', '-', ' ') else ' '
            text = line[1:] if line[:1] in ('+', '-', ' ') else line
            indent = len(text) - len(text.lstrip(' '))
            cur_old = old_line
            if tag in (' ', '-'):
                old_line += 1
            body.append((tag, text, i + 1, cur_old, indent))
            i += 1
        yield {'old_start': int(m.group(1)), 'lines': body, 'patch_start': patch_start}


def scan_patch_added_calls(patch_path):
    """Return added loader hook calls attributed to a vanilla method via patch context.

    Each item: (patch_line_no, old_line, indent, owner_fqcn_dots, method_name,
                call_text, is_ctor, enclosing_method_name_or_None)
    """
    out = []
    current_method = None
    current_method_old = None
    for hunk in parse_patch(patch_path):
        in_added_method = False
        for tag, text, patch_line_no, old_line, indent in hunk['lines']:
            decl = METHOD_DECL_RE.match(text)
            if decl and indent <= 4 and '=' not in text.split('(')[0]:
                if tag == '+':
                    in_added_method = True
                else:
                    current_method = decl.group(1)
                    current_method_old = old_line
                continue
            if tag != '+':
                if tag == ' ' and indent <= 3:
                    in_added_method = False
                continue
            if in_added_method:
                continue
            if indent < 5:
                continue
            for m in CTOR_RE.finditer(text):
                owner = m.group(1)
                if owner.startswith('String') or owner.startswith('List'):
                    continue
                out.append((patch_line_no, old_line, indent, owner, '<init>', m.group(0), True,
                            current_method, current_method_old))
            for m in CALL_RE.finditer(text):
                owner, name = m.group(1), m.group(2)
                out.append((patch_line_no, old_line, indent, owner, name, m.group(0), False,
                            current_method, current_method_old))
    return out


class LoaderIndex:
    """Loader API owner -> method name -> [descriptors]."""

    def __init__(self):
        self.methods = {}       # owner_internal -> {name: set(desc)}
        self.simple = {}        # simple class name -> set(owner_internal)

    def add_class(self, owner, methods):
        self.methods.setdefault(owner, {})
        simple = owner.rsplit('/', 1)[-1]
        self.simple.setdefault(simple, set()).add(owner)
        for name, desc in methods:
            self.methods[owner].setdefault(name, set()).add(desc)

    def resolve_owner(self, dotted):
        raw = dotted.replace('.', '/')
        if raw in self.methods or raw.startswith(LOADER_PREFIXES):
            return raw
        # unqualified simple class name (imported upstream)
        simple = raw.rsplit('/', 1)[-1]
        cands = [c for c in self.simple.get(simple, ()) if c.startswith(LOADER_PREFIXES)]
        if len(cands) == 1:
            return cands[0]
        return None

    def descriptor(self, owner, name, arity):
        cands = self.methods.get(owner, {}).get(name)
        if not cands:
            return None, 'missing'
        if len(cands) == 1:
            return next(iter(cands)), 'unique'
        by_arity = [d for d in cands if descriptor_arity(d) == arity]
        if len(by_arity) == 1:
            return by_arity[0], 'arity'
        return None, 'ambiguous' if by_arity else 'arity-mismatch'


def descriptor_arity(desc):
    inner = desc[1:desc.index(')')]
    cnt = 0
    i = 0
    while i < len(inner):
        ch = inner[i]
        if ch == '[':
            i += 1
            continue
        if ch in ('L',):
            j = inner.index(';', i)
            i = j + 1
        else:
            i += 1
        cnt += 1
    return cnt


def call_arity(text, start):
    """Count top-level commas in the call's argument list starting at '('."""
    i = start
    if i >= len(text) or text[i] != '(':
        return None
    depth = 0
    n = 1
    in_str = None
    while i < len(text):
        ch = text[i]
        if in_str:
            if ch == '\\':
                i += 2
                continue
            if ch == in_str:
                in_str = None
        elif ch in ('"', "'"):
            in_str = ch
        elif ch in '([{':
            depth += 1
        elif ch in ')]}':
            depth -= 1
            if depth == 0:
                return 0 if text[start + 1:i].strip() == '' else n
        elif ch == ',' and depth == 1:
            n += 1
        i += 1
    return None


def build_loader_index_from_jar(jar_path, idx=None):
    idx = idx or LoaderIndex()
    z = zipfile.ZipFile(jar_path)
    for n in z.namelist():
        if not n.endswith('.class'):
            continue
        owner = n[:-6]
        if not owner.startswith(LOADER_PREFIXES):
            continue
        c = classfile.CF(z.read(n))
        methods = []
        for m in c.methods:
            methods.append((m['name'], m['desc']))
        idx.add_class(owner, methods)
    return idx


JAVA_PRIMITIVES = {
    'void': 'V', 'boolean': 'Z', 'byte': 'B', 'char': 'C', 'short': 'S',
    'int': 'I', 'long': 'J', 'float': 'F', 'double': 'D',
}


def strip_generics(text):
    out = []
    depth = 0
    for ch in text:
        if ch == '<':
            depth += 1
        elif ch == '>':
            depth -= 1
        elif depth == 0:
            out.append(ch)
    return ''.join(out)


def split_top_level(text, sep=','):
    parts = []
    depth = 0
    cur = []
    for ch in text:
        if ch in '(<[{':
            depth += 1
        elif ch in ')>]}':
            depth -= 1
        if ch == sep and depth == 0:
            parts.append(''.join(cur))
            cur = []
        else:
            cur.append(ch)
    if ''.join(cur).strip():
        parts.append(''.join(cur))
    return parts


def source_type_code(raw_type, pkg, imports, known):
    t = raw_type.strip()
    t = re.sub(r'@\w+(?:\([^)]*\))?\s*', '', t)
    t = re.sub(r'\bfinal\b\s*', '', t).strip()
    t = strip_generics(t).strip()
    if not t:
        return None
    dims = 0
    while t.endswith('[]'):
        dims += 1
        t = t[:-2].strip()
    if t.endswith('...'):
        dims += 1
        t = t[:-3].strip()
    if t in JAVA_PRIMITIVES:
        base = JAVA_PRIMITIVES[t]
    else:
        if t in imports:
            fq = imports[t]
        elif '.' in t:
            head, _, tail = t.rpartition('.')
            if head in imports:
                fq = imports[head] + '$' + tail
            elif head.replace('.', '/') in known or head in known:
                fq = head + '$' + tail
            else:
                fq = t
        else:
            cand = pkg + '.' + t
            if cand in known or cand.replace('.', '/') in known:
                fq = cand
            else:
                hits = [c for c in known if c.rsplit('.', 1)[-1] == t]
                if len(hits) == 1:
                    fq = hits[0]
                else:
                    return None
        base = 'L' + fq.replace('.', '/') + ';'
    return '[' * dims + base


def parse_java_methods(text, pkg, imports, known, owner):
    decl_re = re.compile(
        r'(?m)^\s*(?:@\w+(?:\([^)]*\))?\s*)*'
        r'(?:(?:public|protected|private|static|final|abstract|synchronized|default|native)\s+)*'
        r'([\w.$<>\[\], ?]+?)\s+([A-Za-z_$][\w$]*)\s*\(([^;{}()]*)\)\s*(?:throws [\w., ]+)?\s*[;{]')
    methods = []
    for mm in decl_re.finditer(text):
        ret_raw, name, params_raw = mm.group(1).strip(), mm.group(2), mm.group(3).strip()
        if name in ('if', 'for', 'while', 'switch', 'catch', 'return', 'new', 'throw'):
            continue
        if '=' in ret_raw or ';' in ret_raw or '(' in ret_raw:
            continue
        ret = source_type_code(ret_raw, pkg, imports, known)
        if ret is None:
            continue
        ptypes = []
        ok = True
        for p in split_top_level(params_raw) if params_raw else []:
            p = p.strip()
            if not p:
                continue
            p = re.sub(r'@\w+(?:\([^)]*\))?\s*', '', p).strip()
            p = re.sub(r'\bfinal\b\s*', '', p).strip()
            # strip parameter name: last token if it is an identifier not part of type
            tokens = p.split()
            if len(tokens) >= 2:
                p = ' '.join(tokens[:-1]).strip()
            code = source_type_code(p, pkg, imports, known)
            if code is None:
                ok = False
                break
            ptypes.append(code)
        if ok:
            methods.append((name, '(' + ''.join(ptypes) + ')' + ret))
    return methods


def build_source_index(src_root):
    idx = LoaderIndex()
    java_files = []
    for root, _, files in os.walk(src_root):
        for f in files:
            if f.endswith('.java'):
                java_files.append(os.path.join(root, f))
    known = set()
    meta = {}
    for path in java_files:
        text = open(path, encoding='utf-8', errors='replace').read()
        pm = re.search(r'^\s*package\s+([\w.]+)\s*;', text, re.M)
        if not pm:
            continue
        pkg = pm.group(1)
        fq = pkg + '.' + os.path.basename(path)[:-5]
        known.add(fq)
        meta[path] = (text, pkg, fq)
    for path, (text, pkg, fq) in meta.items():
        owner = fq.replace('.', '/')
        if not owner.startswith(LOADER_PREFIXES):
            continue
        imports = {}
        for im in re.finditer(r'^\s*import\s+(?:static\s+)?([\w.]+)(\.\*)?\s*;', text, re.M):
            full = im.group(1)
            if not im.group(2):
                imports[full.rsplit('.', 1)[-1]] = full
        methods = parse_java_methods(text, pkg, imports, known, owner)
        idx.add_class(owner, methods)
        idx.simple.setdefault(os.path.basename(path)[:-5], set()).add(owner)
    return idx


def member_candidates(mappings, class_moj, name):
    cands = mappings.srg_by_class.get(class_moj, {}).get(name, [])
    if not cands:
        cands = mappings.moj_by_class.get(class_moj, {}).get(name, [])
    return cands


def calibrate_offset(patch_path, class_moj, mappings, starts):
    """Find the decompiler line-number shift between this patch and the vanilla jar."""
    diffs = {}
    for hunk in parse_patch(patch_path):
        for tag, text, _plno, old_line, indent in hunk['lines']:
            if tag == '+':
                continue
            decl = METHOD_DECL_RE.match(text)
            if not decl or indent > 4:
                continue
            name = decl.group(1)
            cands = member_candidates(mappings, class_moj, name)
            if len(cands) != 1:
                continue
            hit = cands[0]
            for st in starts:
                if st[1] == hit[1] and st[2] == hit[2]:
                    diffs[st[0] - old_line] = diffs.get(st[0] - old_line, 0) + 1
                    break
    if not diffs:
        return None
    return max(diffs.items(), key=lambda kv: kv[1])[0]


def source_patch_rows(patches_dir, vanilla_jar, mappings, loader, mc_version, loader_version,
                      loader_index, prefix_subdir='minecraft', vanilla_names='intermediary'):
    rows = []
    unresolved = []
    starts_cache = {}
    for root, _, files in os.walk(patches_dir):
        for f in sorted(files):
            if not f.endswith('.java.patch'):
                continue
            path = os.path.join(root, f)
            rel = os.path.relpath(path, patches_dir).replace('\\', '/')
            if rel.startswith(prefix_subdir + '/'):
                class_rel = rel[len(prefix_subdir) + 1:-len('.java.patch')]
            else:
                class_rel = rel[:-len('.java.patch')]
            class_moj = class_rel
            inter_class = mappings.class_moj_to_int(class_moj)
            if inter_class not in starts_cache:
                starts_cache[inter_class] = method_start_index(vanilla_jar, inter_class, mappings, vanilla_names)
            starts = starts_cache[inter_class]
            offset = calibrate_offset(path, class_moj, mappings, starts) if starts else None
            added = scan_patch_added_calls(path)
            for (patch_line_no, old_line, indent, owner_raw, name, call_text, is_ctor,
                 enclosing, enclosing_old) in added:
                owner = loader_index.resolve_owner(owner_raw)
                if owner is None or not owner.startswith(LOADER_PREFIXES):
                    continue
                target = None
                if enclosing is not None:
                    cands = member_candidates(mappings, class_moj, enclosing)
                    if len(cands) == 1:
                        target = cands[0]
                calibrated_line = old_line + offset if offset is not None else old_line
                if target is None:
                    ctx = method_at(starts, calibrated_line)
                    if ctx is not None:
                        target = (inter_class, ctx[1], ctx[2])
                if target is None:
                    unresolved.append((rel, patch_line_no, owner, name,
                                       'unknown-enclosing-method ' + str(enclosing)))
                    continue
                inter_class_t, inter_name, inter_desc = target
                moj = mappings.int_method_to_mojmap.get((inter_class_t, inter_name, inter_desc))
                moj_name = moj[1] if moj else (enclosing if enclosing else inter_name)
                m = re.search(r'\(', call_text)
                arity = call_arity(call_text, m.start()) if m else None
                desc, status = loader_index.descriptor(owner, name, arity)
                if desc is None or desc == '?':
                    unresolved.append((rel, patch_line_no, owner, name, status))
                    continue
                start_line = next((st[0] for st in starts if st[1] == inter_name and st[2] == inter_desc),
                                  None)
                if enclosing_old is not None and old_line <= enclosing_old + 2:
                    pos = 'HEAD'
                elif start_line is not None and calibrated_line <= start_line + 2:
                    pos = 'HEAD'
                else:
                    pos = 'BODY_LINE'
                row = {
                    'loader': loader, 'mc_version': mc_version, 'loader_version': loader_version,
                    'target_class': inter_class_t, 'target_class_official': class_moj,
                    'target_method': inter_name, 'target_method_official': moj_name,
                    'target_descriptor': inter_desc,
                    'position': pos, 'anchor': '', 'anchor_ordinal': -1, 'byte_offset': '',
                    'inserted_owner': owner_raw.replace('.', '/'),
                    'inserted_name': name,
                    'inserted_descriptor': desc,
                    'inserted_owner_canonical': owner,
                    'inserted_name_canonical': name,
                    'inserted_descriptor_canonical': map_desc(desc, mappings.class_m2i),
                    'hook_family': 'loader-hook',
                    'patch_evidence': f'{rel}:{patch_line_no}',
                    'source_evidence': f'patch:{rel}:{patch_line_no}',
                    'canonical_patch': '',
                }
                row['canonical_patch'] = canonical_patch_for(row)
                row['row_id'] = row_id(row)
                rows.append(row)
    return rows, unresolved


def canon_call(owner, name, desc, mapping, side, parents=None):
    if side in ('patched', 'vanilla_mojmap'):
        if owner in mapping.class_m2i:
            cur = owner
            seen = set()
            tbl = mapping.srg_method_to_int if side == 'patched' else mapping.mojmap_method_to_int
            while cur and cur not in seen:
                hit = tbl.get((cur, name, desc))
                if hit is None:
                    hit = mapping.mojmap_method_to_int.get((cur, name, desc))
                if hit is not None:
                    return hit
                seen.add(cur)
                cur = (parents or {}).get(cur)
            return (mapping.class_m2i[owner], name, map_desc(desc, mapping.class_m2i))
        return (owner, name, map_desc(desc, mapping.class_m2i))
    return (owner, name, desc)


def load_jar_classes(jar_path, mapping, side):
    z = zipfile.ZipFile(jar_path)
    out = {}
    for n in z.namelist():
        if not n.endswith('.class'):
            continue
        raw = n[:-6]
        c = classfile.CF(z.read(n))
        key = raw if side == 'vanilla_inter' else mapping.class_moj_to_int(raw)
        out[key] = (raw, c)
    return out


def extract_method_calls(c, mapping, side, parents=None):
    methods = {}
    cname = c.utf(c.this)
    if side in ('patched', 'vanilla_mojmap') and cname in mapping.class_m2i:
        tbl = mapping.srg_method_to_int if side == 'patched' else mapping.mojmap_method_to_int
        for m in c.invokes():
            hit = tbl.get((cname, m['name'], m['desc']))
            if hit is None:
                hit = mapping.mojmap_method_to_int.get((cname, m['name'], m['desc']))
            if hit is None:
                continue
            calls = []
            for (off, op, owner, n2, d2) in m['invokes']:
                co, cn, cd = canon_call(owner, n2, d2, mapping, side, parents)
                calls.append({'offset': off, 'key': (co, cn, cd), 'raw': (owner, n2, d2)})
            methods[(hit[1], hit[2])] = {'raw_name': m['name'], 'raw_desc': m['desc'], 'calls': calls}
    else:
        for m in c.invokes():
            calls = []
            for (off, op, owner, n2, d2) in m['invokes']:
                co, cn, cd = canon_call(owner, n2, d2, mapping, side, parents)
                calls.append({'offset': off, 'key': (co, cn, cd), 'raw': (owner, n2, d2)})
            methods[(m['name'], m['desc'])] = {'raw_name': m['name'], 'raw_desc': m['desc'], 'calls': calls}
    return methods


def diff_calls(van, pat):
    vs = [c['key'] for c in van]
    sm = difflib.SequenceMatcher(None, vs, [c['key'] for c in pat], autojunk=False)
    matched_p = set()
    opcodes = sm.get_opcodes()
    for tag, i1, i2, j1, j2 in opcodes:
        if tag == 'equal':
            for k in range(i2 - i1):
                matched_p.add(j1 + k)
    out = []
    for j, call in enumerate(pat):
        if j in matched_p:
            continue
        prev = next((p for p in range(j - 1, -1, -1) if p in matched_p), None)
        nxt = next((p for p in range(j + 1, len(pat)) if p in matched_p), None)
        def anchor_info(pidx):
            key = pat[pidx]['key']
            van_idx = None
            for tag, i1, i2, j1, j2 in opcodes:
                if tag == 'equal' and j1 <= pidx < j2:
                    van_idx = i1 + (pidx - j1)
                    break
            ordinal = 0
            if van_idx is not None:
                ordinal = sum(1 for k in vs[:van_idx + 1] if k == key) - 1
            return key, ordinal
        if prev is not None:
            anchor, ordinal = anchor_info(prev)
            pos = 'AFTER_INVOKE'
        elif nxt is not None:
            anchor, ordinal = anchor_info(nxt)
            pos = 'BEFORE_INVOKE'
        else:
            anchor, ordinal = None, -1
            pos = 'HEAD'
        out.append({'call': call, 'pat_index': j, 'position': pos,
                    'anchor': anchor, 'anchor_ordinal': ordinal})
    return out


def forge_bytecode_rows(vanilla_jar, patched_jar, mappings, patches_dir, loader, mc_version,
                        loader_version, patched_sha, vanilla_names='intermediary'):
    van = load_jar_classes(vanilla_jar, mappings if vanilla_names == 'mojmap' else None,
                           'vanilla_mojmap' if vanilla_names == 'mojmap' else 'vanilla_inter')
    pat = load_jar_classes(patched_jar, mappings, 'patched')
    parents = {}
    van_parents = {}
    for ikey, (praw, pc) in pat.items():
        par = pc.utf(pc.super) if pc.super else None
        if par:
            parents[praw] = par
    if vanilla_names == 'mojmap':
        for ikey, (vraw, vc) in van.items():
            par = vc.utf(vc.super) if vc.super else None
            if par:
                van_parents[vraw] = par
    # patch evidence index: class mojmap -> added patch lines with each method name
    patch_index = {}
    if patches_dir and os.path.isdir(patches_dir):
        for root, _, files in os.walk(patches_dir):
            for f in files:
                if not f.endswith('.java.patch'):
                    continue
                path = os.path.join(root, f)
                rel = os.path.relpath(path, patches_dir).replace('\\', '/')
                if rel.startswith('minecraft/'):
                    class_key = rel[len('minecraft/'):-len('.java.patch')]
                else:
                    class_key = rel[:-len('.java.patch')]
                for hunk in parse_patch(path):
                    for tag, text, plno, old_line, indent in hunk['lines']:
                        if tag == '+':
                            for m in re.finditer(r'([A-Za-z_$][\w$]*)\s*\(', text):
                                patch_index.setdefault(class_key, {}).setdefault(m.group(1), []).append((rel, plno))
    rows = []
    stats = {'classes_common': 0, 'methods_common': 0, 'insertions': 0}
    for ikey, (praw, pc) in pat.items():
        if ikey not in van:
            continue
        vraw, vc = van[ikey]
        if vanilla_names == 'mojmap':
            vm = extract_method_calls(vc, mappings, 'vanilla_mojmap', van_parents)
        else:
            vm = extract_method_calls(vc, None, 'vanilla', None)
        pm = extract_method_calls(pc, mappings, 'patched', parents)
        stats['classes_common'] += 1
        for mkey, pdata in pm.items():
            if mkey not in vm:
                continue
            stats['methods_common'] += 1
            diffs = diff_calls(vm[mkey]['calls'], pdata['calls'])
            moj = mappings.int_method_to_mojmap.get((ikey, mkey[0], mkey[1]))
            target_method_official = moj[1] if moj else pdata['raw_name']
            for d in diffs:
                call = d['call']
                owner_c = call['key'][0]
                fam = 'loader-hook' if owner_c.startswith(LOADER_PREFIXES) else (
                    'vanilla' if owner_c.startswith(('net/minecraft/', 'com/mojang/')) else 'other')
                # patch evidence: same class file + inserted method simple name
                pe = '-'
                simple_name = call['raw'][1]
                cands = patch_index.get(praw, {}).get(simple_name, [])
                if len(cands) == 1:
                    pe = f'{cands[0][0]}:{cands[0][1]}'
                elif len(cands) > 1:
                    # restrict by target source line range if possible
                    starts = method_start_index(vanilla_jar, ikey, mappings)
                    pe = f'{cands[0][0]}:{cands[0][1]}' if len({c[0] for c in cands}) == 1 else '-'
                anchor = d['anchor']
                row = {
                    'loader': loader, 'mc_version': mc_version, 'loader_version': loader_version,
                    'target_class': ikey, 'target_class_official': praw,
                    'target_method': mkey[0], 'target_method_official': target_method_official,
                    'target_descriptor': mkey[1],
                    'position': d['position'],
                    'anchor': '' if anchor is None else f'{anchor[0]}#{anchor[1]}{anchor[2]}',
                    'anchor_ordinal': d['anchor_ordinal'],
                    'byte_offset': call['offset'],
                    'inserted_owner': call['raw'][0], 'inserted_name': call['raw'][1],
                    'inserted_descriptor': call['raw'][2],
                    'inserted_owner_canonical': call['key'][0],
                    'inserted_name_canonical': call['key'][1],
                    'inserted_descriptor_canonical': call['key'][2],
                    'hook_family': fam,
                    'patch_evidence': pe,
                    'source_evidence': f'byte-diff:{patched_sha}:{praw}#{pdata["raw_name"]}{pdata["raw_desc"]}@{call["offset"]}',
                    'canonical_patch': '',
                }
                row['canonical_patch'] = canonical_patch_for(row)
                row['row_id'] = row_id(row)
                rows.append(row)
                stats['insertions'] += 1
    return rows, stats


def write_tsv(path, rows):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    seen = {}
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\t'.join(COLUMNS) + '\n')
        for r in rows:
            rid = str(r.get('row_id', ''))
            seen[rid] = seen.get(rid, 0) + 1
            if seen[rid] > 1:
                r = dict(r)
                r['row_id'] = f'{rid}#{seen[rid]}'
            f.write('\t'.join(str(r.get(c, '')).replace('\t', ' ').replace('\n', ' ') for c in COLUMNS) + '\n')


def write_props(path, props):
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        for k in sorted(props):
            f.write(f'{k}={props[k]}\n')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--repo', default=os.getcwd())
    ap.add_argument('--forge-vanilla-jar', default=None)
    ap.add_argument('--forge-patched-jar', default=None)
    ap.add_argument('--forge-patches', default=None)
    ap.add_argument('--neoforge-patcher-jar', default=None,
                    help='optional universal jar used as the NeoForge descriptor index')
    ap.add_argument('--neoforge-patches', default=None)
    ap.add_argument('--neoforge-src', default=None)
    ap.add_argument('--neoforge-rev', default='')
    ap.add_argument('--out-dir', default='libs/injection-point-surface')
    ap.add_argument('--only', default='both')
    args = ap.parse_args()
    repo = os.path.abspath(args.repo)
    forge_vanilla = args.forge_vanilla_jar or os.path.join(repo, 'libs', 'minecraft-1.20.1-intermediary.jar')
    forge_patched = args.forge_patched_jar or r'C:/Users/Administrator/.capy/work/client-libs-flat/forge-1.20.1-47.4.28-client.jar'
    forge_patches = args.forge_patches or r'C:/Users/Administrator/.capy/work/src-read/MinecraftForge-1.20.x/patches'
    nf_patches = args.neoforge_patches or r'C:/Users/Administrator/.capy/work/neoforge-src/NeoForge-1.20.1/patches'
    nf_src = args.neoforge_src or r'C:/Users/Administrator/.capy/work/neoforge-src/NeoForge-1.20.1/src/main/java'
    maps_dir = os.path.join(repo, 'libs', 'maps')
    mappings = Mappings(os.path.join(maps_dir, 'mojmap-srg-780bea7c.tiny'),
                        os.path.join(maps_dir, 'srg-intermediary-a11f5271.tiny'),
                        os.path.join(maps_dir, 'mojmap-intermediary-a577a487.tiny'))
    out_dir = os.path.join(repo, args.out_dir)

    if args.only in ('both', 'forge'):
        fsha = sha256_file(forge_patched)
        rows, stats = forge_bytecode_rows(forge_vanilla, forge_patched, mappings, forge_patches,
                                          'forge', '1.20.1', '47.4.28', fsha[:8])
        rows.sort(key=lambda r: (r['target_class'], r['target_method'], r['target_descriptor'],
                                 int(r['byte_offset']), r['inserted_name'], r['inserted_owner']))
        out = os.path.join(out_dir, 'forge', '1.20.1.tsv')
        write_tsv(out, rows)
        props = {
            'format': 'injection-point-surface v1',
            'loader': 'forge', 'mc.version': '1.20.1', 'loader.version': '47.4.28',
            'rows': len(rows),
            'source.vanilla.path': os.path.relpath(forge_vanilla, repo).replace('\\', '/'),
            'source.vanilla.sha256': sha256_file(forge_vanilla),
            'source.patched.path': os.path.relpath(forge_patched, repo).replace('\\', '/') if forge_patched.startswith(repo) else forge_patched.replace('\\', '/'),
            'source.patched.sha256': fsha,
            'source.patches.path': forge_patches.replace('\\', '/'),
            'generator': 'tools/injection-point-surface/extract.py',
            'generator.sha256': sha256_file(os.path.abspath(__file__)),
            'columns': ','.join(COLUMNS),
            'stats.classes.common': stats['classes_common'],
            'stats.methods.common': stats['methods_common'],
            'stats.insertions': stats['insertions'],
            'loader_hook.rows': sum(1 for r in rows if r['hook_family'] == 'loader-hook'),
            'patch.evidence.rows': sum(1 for r in rows if r['patch_evidence'] != '-'),
        }
        write_props(out[:-4] + '.properties', props)
        print('forge rows', len(rows), stats)

    if args.only in ('both', 'neoforge'):
        idx = LoaderIndex()
        # build from Forge universal + FML jars if present near client jar
        uni = os.path.join(os.path.dirname(forge_patched), 'forge-1.20.1-47.4.28-universal.jar')
        extra_jars = [uni]
        for name, version in [('fmlcore', '1.20.1-47.4.28'), ('fmlloader', '1.20.1-47.4.28')]:
            cand = os.path.join('D:/Minecraft/meta/libraries/net/minecraftforge', name, version,
                                f'{name}-{version}.jar')
            if os.path.exists(cand):
                extra_jars.append(cand)
        for jar in extra_jars:
            if os.path.exists(jar):
                build_loader_index_from_jar(jar, idx)
        rows, unresolved = source_patch_rows(nf_patches, forge_vanilla, mappings,
                                             'neoforge', '1.20.1', args.neoforge_rev or 'a3317fc07a2b',
                                             idx)
        rows.sort(key=lambda r: (r['target_class'], r['target_method'], r['target_descriptor'],
                                 r['patch_evidence'], r['inserted_name']))
        out = os.path.join(out_dir, 'neoforge', '1.20.1.tsv')
        write_tsv(out, rows)
        props = {
            'format': 'injection-point-surface v1',
            'loader': 'neoforge', 'mc.version': '1.20.1',
            'loader.version': args.neoforge_rev or 'a3317fc07a2b',
            'rows': len(rows),
            'source.vanilla.path': os.path.relpath(forge_vanilla, repo).replace('\\', '/'),
            'source.vanilla.sha256': sha256_file(forge_vanilla),
            'source.patches.path': nf_patches.replace('\\', '/'),
            'source.patches.sha256': '',
            'generator': 'tools/injection-point-surface/extract.py',
            'generator.sha256': sha256_file(os.path.abspath(__file__)),
            'columns': ','.join(COLUMNS),
            'unresolved.calls': len(unresolved),
            'loader_hook.rows': len(rows),
        }
        write_props(out[:-4] + '.properties', props)
        unres_path = out[:-4] + '.unresolved.tsv'
        with open(unres_path, 'w', encoding='utf-8', newline='\n') as f:
            f.write('patch_evidence\tinserted_owner\tinserted_name\tstatus\n')
            for (rel, plno, owner, name, status) in unresolved:
                f.write(f'{rel}:{plno}\t{owner}\t{name}\t{status}\n')
        print('neoforge rows', len(rows), 'unresolved', len(unresolved))
        for u in unresolved[:20]:
            print('  UNRESOLVED', u)

    if args.only in ('1211', 'all'):
        maps1211 = Mappings(
            os.path.join(repo, 'libs', 'version-tables', '1.21.1', 'maps', 'mojmap-srg-4273cfaa.tiny'),
            os.path.join(repo, 'libs', 'version-tables', '1.21.1', 'maps', 'srg-intermediary-a4bc5988.tiny'))
        v1211 = r'C:/Users/Administrator/.capy/work/client-libs-flat/client-1.21.1-official.jar'
        p1211 = r'C:/Users/Administrator/.capy/work/client-libs-flat/forge-1.21.1-52.1.20-client.jar'
        pt1211 = r'C:/Users/Administrator/.capy/work/neoforge-src/MinecraftForge-1.21.1/patches'
        nf1211 = r'C:/Users/Administrator/.capy/work/neoforge-src/NeoForge-1.21.1/patches'
        nfsrc1211 = r'C:/Users/Administrator/.capy/work/neoforge-src/NeoForge-1.21.1/src/main/java'

        fsha = sha256_file(p1211)
        rows, stats = forge_bytecode_rows(v1211, p1211, maps1211, pt1211,
                                          'forge', '1.21.1', '52.1.20', fsha[:8], vanilla_names='mojmap')
        rows.sort(key=lambda r: (r['target_class'], r['target_method'], r['target_descriptor'],
                                 int(r['byte_offset']), r['inserted_name'], r['inserted_owner']))
        out = os.path.join(out_dir, 'forge', '1.21.1.tsv')
        write_tsv(out, rows)
        write_props(out[:-4] + '.properties', {
            'format': 'injection-point-surface v1',
            'loader': 'forge', 'mc.version': '1.21.1', 'loader.version': '52.1.20',
            'rows': len(rows),
            'source.vanilla.path': v1211.replace('\\', '/'),
            'source.vanilla.sha256': sha256_file(v1211),
            'source.patched.path': p1211.replace('\\', '/'),
            'source.patched.sha256': fsha,
            'source.patches.path': pt1211.replace('\\', '/'),
            'generator': 'tools/injection-point-surface/extract.py',
            'generator.sha256': sha256_file(os.path.abspath(__file__)),
            'columns': ','.join(COLUMNS),
            'stats.classes.common': stats['classes_common'],
            'stats.methods.common': stats['methods_common'],
            'stats.insertions': stats['insertions'],
            'loader_hook.rows': sum(1 for r in rows if r['hook_family'] == 'loader-hook'),
            'patch.evidence.rows': sum(1 for r in rows if r['patch_evidence'] != '-'),
        })
        print('forge 1.21.1 rows', len(rows), stats)

        idx1211 = build_source_index(nfsrc1211)
        uni1211 = r'C:/Users/Administrator/.capy/work/client-libs-flat/forge-1.21.1-52.1.20-universal.jar'
        if os.path.exists(uni1211):
            build_loader_index_from_jar(uni1211, idx1211)
        rows, unresolved = source_patch_rows(nf1211, v1211, maps1211,
                                             'neoforge', '1.21.1', '2ffbdab6d4ef', idx1211,
                                             vanilla_names='mojmap')
        rows.sort(key=lambda r: (r['target_class'], r['target_method'], r['target_descriptor'],
                                 r['patch_evidence'], r['inserted_name']))
        out = os.path.join(out_dir, 'neoforge', '1.21.1.tsv')
        write_tsv(out, rows)
        write_props(out[:-4] + '.properties', {
            'format': 'injection-point-surface v1',
            'loader': 'neoforge', 'mc.version': '1.21.1', 'loader.version': '2ffbdab6d4ef',
            'rows': len(rows),
            'source.vanilla.path': v1211.replace('\\', '/'),
            'source.vanilla.sha256': sha256_file(v1211),
            'source.patches.path': nf1211.replace('\\', '/'),
            'generator': 'tools/injection-point-surface/extract.py',
            'generator.sha256': sha256_file(os.path.abspath(__file__)),
            'columns': ','.join(COLUMNS),
            'unresolved.calls': len(unresolved),
            'loader_hook.rows': len(rows),
        })
        with open(out[:-4] + '.unresolved.tsv', 'w', encoding='utf-8', newline='\n') as f:
            f.write('patch_evidence\tinserted_owner\tinserted_name\tstatus\n')
            for (rel, plno, owner, name, status) in unresolved:
                f.write(f'{rel}:{plno}\t{owner}\t{name}\t{status}\n')
        print('neoforge 1.21.1 rows', len(rows), 'unresolved', len(unresolved))


if __name__ == '__main__':
    main()
