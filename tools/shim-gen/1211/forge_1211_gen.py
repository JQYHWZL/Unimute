#!/usr/bin/env python3
"""forge 1.21.1 族缺口生成器：读 family-sweep-1.21.1.tsv 的 missing 行，生成/补全垫片。

输入：
  * `libs/shim-surface/family-sweep-1.21.1.tsv` 里 family=net/minecraftforge/ 且
    status in {missing, absent-class} 的行；deferred 子族（DataGen/srgutils/fart/
    installertools/jarjar/earlydisplay/binarypatcher/coremod 非 api/ForgeLoadingOverlay）跳过。
  * 上游 26 只 1.21.1 forge 族 jar（与 tools/shim-surface/family-sweep-1211.py 的 FORGE_JARS 同表）。
  * 我们自己的编译产物（1.20.1 加宽视图下 javac 直编的 classes 目录，环境变量 FORGE_OURS /
    --classes-from 指定）；它决定「类/成员是不是已经存在」。
  * 编译 classpath 列表（`--cp`，每行一个 jar/目录，分号分隔）用于解析外部类型。

输出：`--write` 时直接写入 `src/main/java`（新文件或往已有类体里插入 `// region forge1211gen`
区段）；默认演练只打印统计。无法在 1.20.1 编译视图里声明的条目（1.21.1 新增 MC 类型、匿名类名、
与既有 1.20.1 面签名漂移冲突等）写进 `--report` 的 reasons 列，逐条可查。

口径与既有 shim-gen 一致：方法体抛
`UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " ...")`，
签名保真、语义拒绝；类型名一律用 1.20.1 intermediary（P-08）。
"""
from __future__ import annotations

import argparse
import collections
import os
import pickle
import re
import sys
import zipfile

REPO = os.environ.get("FORGE_REPO") or os.path.abspath(
    os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", ".."))
sys.path.insert(0, os.path.join(REPO, "tools", "shim-gen"))
import classfile  # noqa: E402

WORK = os.environ.get("FORGE_WORK") or os.path.expanduser("~/.capy/work/forge-1211")
TSV = os.path.join(REPO, "libs", "shim-surface", "family-sweep-1.21.1.tsv")
VIEW_JAR = os.path.join(os.path.expanduser("~/.capy/work/family-sweep-1211"), "compile-view-widened.jar")
CP_TXT = os.path.join(WORK, "cp.txt")
OURS_DIR = os.environ.get("FORGE_OURS") or os.path.join(WORK, "classes")
UP_PKL = os.path.join(WORK, "upstream.pkl")
JAVA_ROOT = os.path.join(REPO, "src", "main", "java")

PRIMITIVES = {"B": "byte", "C": "char", "D": "double", "F": "float", "I": "int",
              "J": "long", "S": "short", "Z": "boolean", "V": "void"}
REFUSAL_CODE = "dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED"

DEFERRED_PREFIXES = (
    "net/minecraftforge/client/model/generators/",
    "net/minecraftforge/srgutils/",
    "net/minecraftforge/fart/",
    "net/minecraftforge/installertools/",
    "net/minecraftforge/jarjar/",
    "net/minecraftforge/fml/earlydisplay/",
    "net/minecraftforge/binarypatcher/",
)
DEFERRED_EXACT = {"net/minecraftforge/client/loading/ForgeLoadingOverlay"}


def is_deferred(c):
    if c in DEFERRED_EXACT:
        return True
    if c.startswith("net/minecraftforge/coremod/") and not c.startswith("net/minecraftforge/coremod/api/"):
        return True
    return c.startswith(DEFERRED_PREFIXES)


def read_map(p):
    out = {}
    for line in open(p, encoding="utf-8"):
        if not line.startswith("c\t"):
            continue
        names = line.rstrip("\n").split("\t")[1:]
        if len(names) >= 3:
            out[names[1]] = names[2]
    return out


CMAP = read_map(os.path.join(REPO, "libs", "version-tables", "1.21.1", "maps",
                             "official-mojmap-intermediary-33d365d0.tiny"))


def proj(name):
    return CMAP.get(name, name)


def proj_desc(descriptor):
    def repl(m):
        return "L" + proj(m.group(1)) + ";"
    return re.sub(r"L([A-Za-z0-9_/$]+);", repl, descriptor)


def java_name(internal):
    return internal.replace("/", ".").replace("$", ".")


def type_of(descriptor):
    dims = ""
    i = 0
    while descriptor[i] == "[":
        dims += "[]"
        i += 1
    if descriptor[i] == "L":
        return java_name(descriptor[i + 1:descriptor.index(";", i)]) + dims
    return PRIMITIVES[descriptor[i]] + dims


def descriptor_params(descriptor):
    out = []
    i = 1
    while descriptor[i] != ")":
        start = i
        while descriptor[i] == "[":
            i += 1
        if descriptor[i] == "L":
            i = descriptor.index(";", i) + 1
        else:
            i += 1
        out.append(descriptor[start:i])
    return out


def descriptor_refs(descriptor):
    return re.findall(r"L([A-Za-z0-9_/$]+);", descriptor)


def escape(text):
    return (text.replace("\\", "\\\\").replace('"', '\\"')
            .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t"))


JDK_PREFIXES = ("java/", "javax/", "jdk/", "sun/", "com/sun/", "org/w3c/", "org/xml/", "org/ietf/")


def load_known_classes():
    known = set()
    paths = []
    if os.path.exists(CP_TXT):
        paths += [p for p in open(CP_TXT, encoding="utf-8").read().strip().split(";") if p]
    for path in paths:
        try:
            with zipfile.ZipFile(path) as z:
                known |= {n[:-6] for n in z.namelist() if n.endswith(".class")}
        except (OSError, zipfile.BadZipFile):
            pass
    return known


def load_ours():
    ours = set()
    for dp, _dn, fn in os.walk(OURS_DIR):
        for f in fn:
            if f.endswith(".class"):
                ours.add(os.path.relpath(os.path.join(dp, f), OURS_DIR).replace(os.sep, "/")[:-6])
    return ours


def ensure_upstream_pkl():
    if os.path.exists(UP_PKL):
        return
    import importlib.util
    spec = importlib.util.spec_from_file_location(
        "family_sweep_1211", os.path.join(REPO, "tools", "shim-surface", "family-sweep-1211.py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    models = {}
    for coordinate, path in module.FORGE_JARS:
        if not os.path.exists(path):
            continue
        with zipfile.ZipFile(path) as archive:
            for entry in archive.namelist():
                if not entry.endswith(".class") or entry.startswith("META-INF/") \
                        or entry.endswith("module-info.class"):
                    continue
                internal = entry[:-6]
                if not internal.startswith("net/minecraftforge/"):
                    continue
                try:
                    model = classfile.parse(archive.read(entry))
                except Exception:
                    continue
                models[CMAP.get(internal, internal)] = (model, coordinate)
    os.makedirs(os.path.dirname(UP_PKL), exist_ok=True)
    pickle.dump(models, open(UP_PKL, "wb"))


class Upstream:
    def __init__(self):
        ensure_upstream_pkl()
        self.models = pickle.load(open(UP_PKL, "rb"))

    def model(self, owner):
        hit = self.models.get(owner)
        return hit[0] if hit else None

    def member(self, owner, kind, name, descriptor):
        model = self.model(owner)
        if model is None:
            return None
        seq = model.methods if kind == "M" else model.fields
        for item in seq:
            if item.name == name and proj_desc(item.descriptor) == descriptor:
                return item
        return None


# --------------------------------------------------------------------- source scanning
COMMENT_RE = re.compile(r'//[^\n]*|/\*.*?\*/|"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|""".*?"""',
                        re.S)


def mask(text):
    def repl(m):
        return "".join("\n" if ch == "\n" else " " for ch in m.group(0))
    return COMMENT_RE.sub(repl, text)


TYPE_DECL_RE = re.compile(r'(?:\b(?:class|interface|enum|record)\s+([A-Za-z_$][A-Za-z0-9_$]*))|(?:\B@\s*interface\s+([A-Za-z_$][A-Za-z0-9_$]*))')


def scan_types(text):
    """Return {path_tuple: (body_open, body_close)} for type declarations in a Java source."""
    masked = mask(text)
    found = {}
    stack = []       # list of (path or None, open_pos)
    pending = None
    pos = 0
    n = len(masked)
    decl_iter = list(TYPE_DECL_RE.finditer(masked))
    di = 0
    while pos < n:
        if di < len(decl_iter) and decl_iter[di].start() == pos:
            m = decl_iter[di]
            pending = m.group(1) or m.group(2)
            pos = m.end()
            di += 1
            continue
        ch = masked[pos]
        if di < len(decl_iter) and decl_iter[di].start() < pos:
            di += 1
            continue
        if ch == "{":
            if pending is not None:
                parent = next((p for p, _ in reversed(stack) if p is not None), ())
                path = parent + (pending,)
                found[path] = [pos, None]
                stack.append((path, pos))
                pending = None
            else:
                stack.append((None, pos))
        elif ch == "}":
            if stack:
                p, _open = stack.pop()
                if p is not None:
                    found[p][1] = pos
        pos += 1
    return {k: tuple(v) for k, v in found.items()}


def find_class_body(text, internal):
    """Locate the body of a class given its internal name (Outer$Inner)."""
    parts = internal.rsplit("/", 1)
    pkg = parts[0] if len(parts) == 2 else ""
    simple = parts[-1]
    # split by $ but keep array of path components (skip numeric anonymous)
    chain = tuple(simple.split("$"))
    types = scan_types(text)
    if chain in types:
        return types[chain]
    # fall back: match by suffix if file has odd nesting
    for path, span in types.items():
        if path and path[-1] == chain[-1] and span[1] is not None:
            return span
    return None


# --------------------------------------------------------------------- rendering
def default_value(descriptor):
    t = descriptor.lstrip("[")
    if t in ("B", "C", "S", "I", "J", "F", "D"):
        return "0"
    if t == "Z":
        return "false"
    return "null"


def render_method(owner, simple, member, descriptor, indent, is_interface):
    name = member if member else ""
    return_type = type_of(descriptor[descriptor.index(")") + 1:])
    params = descriptor_params(descriptor)
    args = ", ".join("%s a%d" % (type_of(t), i) for i, t in enumerate(params))
    static = ""
    body = True
    prefix = ""
    if is_interface:
        if member and member.startswith("static"):
            pass
    return return_type, params, args


def gen_member_lines(owner, kind, name, descriptor, upstream_member, indent, is_interface,
                     is_annotation, is_enum):
    """Render one member declaration (list of lines)."""
    out = []
    if kind == "F":
        t = type_of(descriptor)
        access = upstream_member.access if upstream_member else classfile.ACC_PUBLIC
        mods = []
        if is_interface or is_annotation:
            mods = ["public", "static", "final"]
        else:
            mods = ["public"]
            if access & classfile.ACC_STATIC:
                mods.append("static")
            if access & classfile.ACC_FINAL:
                mods.append("final")
        # constant init
        init = None
        if upstream_member is not None and upstream_member.has_constant:
            val = upstream_member.constant
            if isinstance(val, tuple):
                val = val[1]
            if descriptor == "Ljava/lang/String;" and val is not None:
                init = '"%s"' % escape(str(val))
            elif descriptor in ("B", "S", "I") and val is not None:
                init = str(int(val))
            elif descriptor == "J" and val is not None:
                init = "%dL" % int(val)
            elif descriptor == "Z" and val is not None:
                init = "true" if val else "false"
            elif descriptor == "C" and val is not None:
                init = "'\\u%04x'" % int(val)
            elif descriptor == "F" and val is not None:
                init = "%rf" % float(val)
            elif descriptor == "D" and val is not None:
                init = repr(float(val))
        if init is None:
            if "final" in mods:
                init = "null" if descriptor.startswith(("L", "[")) else "0"
                if descriptor == "Z":
                    init = "false"
        decl = "%s%s %s %s" % (indent, " ".join(mods), t, name)
        if init is not None:
            decl += " = %s" % init
        out.append(decl + ";")
        return out
    # method
    if name == "<init>":
        params = descriptor_params(descriptor)
        args = ", ".join("%s a%d" % (type_of(t), i) for i, t in enumerate(params))
        # constructors: don't render here (handled by class generator for new classes)
        return None
    return_type = type_of(descriptor[descriptor.index(")") + 1:])
    params = descriptor_params(descriptor)
    args = ", ".join("%s a%d" % (type_of(t), i) for i, t in enumerate(params))
    access = upstream_member.access if upstream_member else classfile.ACC_PUBLIC
    static = "static " if (access & classfile.ACC_STATIC) and not is_interface else ""
    if is_interface and (access & classfile.ACC_STATIC):
        static = "static "
    message = "本成员由 shim-gen 生成、语义未实现 %s#%s%s" % (java_name(owner), name, descriptor)
    mods = []
    if not is_interface and not is_annotation:
        mods.append("public")
    if static:
        mods.append("static")
    elif is_interface and not is_annotation:
        mods.append("default")
    head = "%s%s%s %s(%s)" % (indent, " ".join(m + " " for m in mods), return_type, name, args)
    if is_annotation:
        out.append(head + ";")
        return out
    out.append(head + " {")
    out.append('%s    throw new UnsupportedOperationException(%s + " %s");' % (
        indent, REFUSAL_CODE, escape(message)))
    out.append(indent + "}")
    return out


def main():
    print("REPO=", REPO)


if __name__ == "__main__":
    main()


# --------------------------------------------------------------------- planning
class Plan:
    def __init__(self):
        self.rows = []
        self.absent = set()
        self.blocked = {}
        self.blocked_rows = []
        self.new_classes = []
        self.existing_rows = collections.defaultdict(list)


def load_rows():
    rows = []
    with open(TSV, encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#") or not line.startswith("net/minecraftforge/"):
                continue
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 8 and parts[5] in ("missing", "absent-class"):
                rows.append(parts[:8])
    return rows


def valid_ident(name):
    return bool(re.match(r"^[A-Za-z_$][A-Za-z0-9_$]*$", name)) and "$" not in name


def valid_class_name(c):
    segs = c.rsplit("/", 1)[-1].split("$")
    return all(valid_ident(s) for s in segs)


OURS_PKL = os.path.expanduser("~/.capy/work/forge-1211/ours.pkl")


def load_ours_models():
    if os.path.exists(OURS_PKL):
        return pickle.load(open(OURS_PKL, "rb"))
    out = {}
    for dp, _dn, fn in os.walk(OURS_DIR):
        for f in fn:
            if not f.endswith(".class"):
                continue
            p = os.path.join(dp, f)
            name = os.path.relpath(p, OURS_DIR).replace(os.sep, "/")[:-6]
            try:
                out[name] = classfile.parse(open(p, "rb").read())
            except Exception:
                pass
    pickle.dump(out, open(OURS_PKL, "wb"))
    return out


def build_plan(up, ours, known_ext):
    rows = load_rows()
    plan = Plan()
    plan.rows = rows
    members = collections.defaultdict(list)   # owner -> rows
    absent = set()
    ours_models = load_ours_models()
    for r in rows:
        if is_deferred(r[1]):
            continue
        om = ours_models.get(r[1])
        if r[2] == "C":
            if om is not None:
                continue
            absent.add(r[1])
            continue
        if om is not None:
            if r[2] == "M":
                present = any(m.name == r[3] and m.descriptor == r[4]
                              and (m.access & classfile.ACC_PUBLIC)
                              and not (m.access & (classfile.ACC_SYNTHETIC | classfile.ACC_BRIDGE))
                              for m in om.methods)
            else:
                present = any(f.name == r[3] and f.descriptor == r[4]
                              and (f.access & classfile.ACC_PUBLIC)
                              and not (f.access & (classfile.ACC_SYNTHETIC | classfile.ACC_BRIDGE))
                              for f in om.fields)
            if present:
                continue
        members[r[1]].append(r)
    plan.absent = absent
    candidates = set(absent)
    blocked = {}

    def refs_of_class(c):
        refs = set()
        model = up.model(c)
        if model is not None:
            if model.super_name and model.super_name != "java/lang/Object":
                refs.add(proj(model.super_name))
            refs.update(proj(i) for i in model.interfaces)
        for r in members.get(c, []):
            refs.update(descriptor_refs(r[4]))
        return refs

    def is_known(t):
        return t in known_ext or t in ours or t.startswith(JDK_PREFIXES)

    manual_skip_classes = {
        "net/minecraftforge/client/ForgeRenderTypes$CustomizableTextureState",
    }
    for c in manual_skip_classes & candidates:
        blocked[c] = "manual: protected nested supertype / version drift"
    changed = True
    while changed:
        changed = False
        for c in sorted(candidates - set(blocked)):
            segs = c.rsplit("/", 1)[-1].split("$")
            if not all(valid_ident(s) for s in segs):
                blocked[c] = "anonymous/synthetic class name"
                changed = True
                continue
            outer = c.rsplit("$", 1)[0] if "$" in c else None
            if outer and outer not in ours and outer not in candidates:
                blocked[c] = "outer class absent or deferred: " + outer
                changed = True
                continue
            if outer and outer in blocked:
                blocked[c] = "outer class blocked: " + outer
                changed = True
                continue
            model = up.model(c)
            if model is None:
                blocked[c] = "no upstream class model (parse error)"
                changed = True
                continue
            bad = None
            for t in sorted(refs_of_class(c)):
                if is_known(t) or (t in candidates and t not in blocked):
                    continue
                bad = t
                break
            if bad is not None:
                blocked[c] = "unresolvable type: " + bad
                changed = True
            if bad is None and model is not None:
                sup = proj(model.super_name) if model.super_name else None
                if sup and sup not in ("java/lang/Object", "java/lang/Record"):
                    sm = model_of(sup, up)
                    if sm is None:
                        blocked[c] = "superclass model unavailable: " + sup
                        changed = True
                    elif sm.access & classfile.ACC_FINAL:
                        blocked[c] = "superclass is final: " + sup
                        changed = True
                    elif not any(m.name == "<init>" and (m.access & (classfile.ACC_PUBLIC | classfile.ACC_PROTECTED))
                                 for m in sm.methods):
                        blocked[c] = "no accessible superclass ctor: " + sup
                        changed = True
    plan.blocked = blocked

    # existing-class member rows
    for owner, rs in members.items():
        if owner in absent:
            continue
        if owner.rsplit("$", 1)[-1].isdigit():
            for r in rs:
                plan.blocked_rows.append((r, "anonymous owner class"))
            continue
        ok = []
        for r in rs:
            bad = next((t for t in descriptor_refs(r[4])
                        if not (is_known(t) or (t in candidates and t not in blocked))), None)
            if bad is not None:
                plan.blocked_rows.append((r, "unresolvable type: " + bad))
                continue
            if r[3] == "<init>" and owner not in ours:
                pass
            ok.append(r)
        plan.existing_rows[owner] = ok
    return plan


# --------------------------------------------------------------------- super constructor resolution
_JAR_INDEX = None


def jar_models():
    global _JAR_INDEX
    if _JAR_INDEX is None:
        _JAR_INDEX = {}
        paths = [p for p in open(CP_TXT, encoding="utf-8").read().strip().split(";") if p]
        for path in paths:
            try:
                z = zipfile.ZipFile(path)
            except (OSError, zipfile.BadZipFile):
                continue
            for n in z.namelist():
                if n.endswith(".class"):
                    _JAR_INDEX[n[:-6]] = (path, n)
    return _JAR_INDEX


def model_of(name, up):
    ours_path = os.path.join(OURS_DIR, name + ".class")
    if os.path.exists(ours_path):
        try:
            return classfile.parse(open(ours_path, "rb").read())
        except Exception:
            pass
    if name in up.models:
        return up.models[name][0]
    if name in jar_models():
        path, entry = jar_models()[name]
        try:
            with zipfile.ZipFile(path) as z:
                return classfile.parse(z.read(entry))
        except Exception:
            return None
    ours_path = os.path.join(OURS_DIR, name + ".class")
    if os.path.exists(ours_path):
        try:
            return classfile.parse(open(ours_path, "rb").read())
        except Exception:
            return None
    return None


GEN_CELL_CTORS = {}


def super_args(name, up, cache={}):
    """Return list of default-arg source strings to call an accessible super ctor, or None."""
    if name in ("java/lang/Object", "java/lang/Enum", "java/lang/Record"):
        return []
    if name in GEN_CELL_CTORS:
        rows = GEN_CELL_CTORS[name]
        if not rows:
            return []
        descs = sorted(rows, key=lambda d: len(descriptor_params(d)))
        return [default_value(p) for p in descriptor_params(descs[0])]
    if name in cache:
        return cache[name]
    model = model_of(name, up)
    if model is None:
        cache[name] = None
        return None
    if model.is_interface:
        cache[name] = []
        return []
    ctors = [m for m in model.methods if m.name == "<init>"
             and not (m.access & classfile.ACC_PRIVATE)]
    public_ctors = [m for m in ctors if (m.access & (classfile.ACC_PUBLIC | classfile.ACC_PROTECTED))]
    if public_ctors:
        ctors = public_ctors
    ctors.sort(key=lambda m: len(descriptor_params(m.descriptor)))
    result = None
    for ctor in ctors:
        params = descriptor_params(ctor.descriptor)
        result = [default_value(p) for p in params]
        break
    cache[name] = result
    return result


def ctor_source_params(descriptor):
    """Source parameter list for a constructor descriptor (enum: drop leading String,int)."""
    return descriptor_params(descriptor)


def inherited_abstract_stubs(c, model, up, have_pairs, indent):
    """Generate stubs for abstract methods inherited from our superclasses."""
    out = []
    cur = proj(model.super_name) if model.super_name else None
    depth = 0
    while cur and cur not in ("java/lang/Object", "java/lang/Record") and depth < 20:
        cm = model_of(cur, up)
        if cm is None:
            break
        for m in cm.methods:
            if m.name == "<init>" or not (m.access & classfile.ACC_ABSTRACT):
                continue
            desc = proj_desc(m.descriptor)
            key = (m.name, desc)
            if key in have_pairs or any(k[0] == m.name for k in have_pairs):
                continue
            have_pairs.add(key)
            ret = type_of(desc[desc.index(")") + 1:])
            params = descriptor_params(desc)
            args = ", ".join("%s a%d" % (type_of(t), i) for i, t in enumerate(params))
            msg = "本成员由 shim-gen 生成、语义未实现 %s#%s%s" % (java_name(c), m.name, m.descriptor)
            out.append(indent + "public " + ret + " " + m.name + "(" + args + ") {")
            out.append('%s    throw new UnsupportedOperationException(%s + " %s");' % (
                indent, REFUSAL_CODE, escape(msg)))
            out.append(indent + "}")
        nxt = cm.super_name
        cur = proj(nxt) if nxt else None
        depth += 1
    return out


def render_new_class(c, plan, up, nested_children, text_style, indent=""):
    """Render a complete class declaration for an absent class (with nested children)."""
    model = up.model(c)
    simple = c.rsplit("/", 1)[-1].rsplit("$", 1)[-1]
    lines = []
    notes = []
    kind = "class"
    if model is not None and model.is_interface:
        kind = "interface"
    if model is not None and model.is_annotation:
        kind = "@interface"
    is_enum = bool(model is not None and model.is_enum)
    is_interface = bool(model is not None and (model.is_interface or model.is_annotation))
    is_annotation = bool(model is not None and model.is_annotation)
    if is_enum:
        kind = "enum"

    header = indent + "public "
    if model is not None and model.is_abstract and kind == "class":
        header += "abstract "
    header += kind + " " + simple
    if not is_interface and not is_enum and model is not None:
        sup = model.super_name
        sup_p = proj(sup) if sup else None
        if sup_p and sup_p not in ("java/lang/Object", "java/lang/Record"):
            args = super_args(sup_p, up)
            if args is None:
                notes.append("super ctor unresolved: " + sup_p)
            header += " extends " + java_name(sup_p)
        ifaces = [proj(i) for i in model.interfaces]
        if ifaces:
            header += " implements " + ", ".join(java_name(i) for i in ifaces)
    elif is_interface and model is not None and not is_annotation:
        ifaces = [proj(i) for i in model.interfaces]
        if ifaces:
            header += " extends " + ", ".join(java_name(i) for i in ifaces)

    if is_enum:
        return render_enum_class(c, plan, up, kind, header, nested_children, indent)

    lines.append(header + " {")
    inner = indent + "    "
    rows = [r for r in plan.rows if r[1] == c and r[2] in ("M", "F")
            and not skip_row(c, r[3])]
    # fields first, then methods
    fields = [r for r in rows if r[2] == "F"]
    methods = [r for r in rows if r[2] == "M"]
    for r in fields:
        mem = up.member(c, "F", r[3], r[4])
        fl = gen_member_lines(c, "F", r[3], r[4], mem, inner, is_interface, is_annotation, is_enum)
        if fl:
            lines.extend(fl)
    has_ctor = False
    for r in methods:
        mem = up.member(c, "M", r[3], r[4])
        if r[3] == "<init>":
            has_ctor = True
            cl = render_constructor(c, simple, r[4], mem, model, up, inner, indent)
            if cl:
                lines.extend(cl)
            continue
        ml = gen_member_lines(c, "M", r[3], r[4], mem, inner, is_interface, is_annotation, is_enum)
        if ml:
            lines.extend(ml)
    if not has_ctor and not is_interface and not is_enum and model is not None:
        sup = model.super_name
        sup_p = proj(sup) if sup else "java/lang/Object"
        if sup_p not in ("java/lang/Object", "java/lang/Record"):
            args = super_args(sup_p, up) or []
            lines.append(inner + "public " + simple + "() {")
            if args:
                lines.append(inner + "    super(" + ", ".join(args) + ");")
            lines.append(inner + "}")
    if not is_interface and not is_enum and kind == "class" and model is not None:
        have = {(r[3], r[4]) for r in methods}
        stubs = inherited_abstract_stubs(c, model, up, have, inner)
        lines.extend(stubs)
    for child in nested_children:
        lines.extend(render_new_class(child, plan, up, [], None, inner))
    lines.append(indent + "}")
    return lines


def render_constructor(c, simple, descriptor, mem, model, up, inner, indent):
    params = descriptor_params(descriptor)
    args = ", ".join("%s a%d" % (type_of(t), i) for i, t in enumerate(params))
    sup = model.super_name if model else "java/lang/Object"
    sup_p = proj(sup) if sup else "java/lang/Object"
    sup_args = super_args(sup_p, up)
    if sup_args is None:
        sup_args = []
    msg = "本成员由 shim-gen 生成、语义未实现 %s#<init>%s" % (java_name(c), descriptor)
    body = indent + "public " + simple + "(" + args + ") {"
    lines = [body]
    if sup_args:
        lines.append("%s    super(%s);" % (indent, ", ".join(sup_args)))
    lines.append('%s    throw new UnsupportedOperationException(%s + " %s");' % (
        indent, REFUSAL_CODE, escape(msg)))
    lines.append(indent + "}")
    return lines


def render_enum_class(c, plan, up, kind, header, nested_children, indent):
    lines = []
    inner = indent + "    "
    model = up.model(c)
    simple = c.rsplit("/", 1)[-1].rsplit("$", 1)[-1]
    consts = [f.name for f in model.fields if f.access & classfile.ACC_ENUM]
    ctors = [m for m in model.methods if m.name == "<init>"]
    # pick no-arg source ctor (upstream descriptor (String,int)V)
    noarg = [m for m in ctors if len(descriptor_params(m.descriptor)) <= 2]
    lines.append(header + " {")
    if consts:
        lines.append(inner + ", ".join(consts) + ";")
    # extra no-arg ctor body empty so constants don't crash
    if noarg:
        up_noarg = noarg[0]
        lines.append(inner + "private %s() { }" % simple)
    else:
        lines.append(inner + "private %s() { }" % simple)
    for m in ctors:
        params = descriptor_params(m.descriptor)[2:]
        if not params:
            continue
        args = ", ".join("%s a%d" % (type_of(t), i) for i, t in enumerate(params))
        msg = "本成员由 shim-gen 生成、语义未实现 %s#<init>%s" % (java_name(c), m.descriptor)
        lines.append(inner + "private %s(%s) {" % (simple, args))
        lines.append('%s    throw new UnsupportedOperationException(%s + " %s");' % (
            inner, REFUSAL_CODE, escape(msg)))
        lines.append(inner + "}")
    rows = [r for r in plan.rows if r[1] == c and r[2] in ("M", "F")
            and not skip_row(c, r[3])]
    for r in rows:
        if r[2] == "F":
            mem = up.member(c, "F", r[3], r[4])
            if mem is not None and (mem.access & classfile.ACC_ENUM):
                continue
            fl = gen_member_lines(c, "F", r[3], r[4], mem, inner, False, False, True)
            if fl:
                lines.extend(fl)
        else:
            if r[3] in ("<init>", "values", "valueOf"):
                continue
            mem = up.member(c, "M", r[3], r[4])
            ml = gen_member_lines(c, "M", r[3], r[4], mem, inner, False, False, True)
            if ml:
                lines.extend(ml)
    for child in nested_children:
        lines.extend(render_new_class(child, plan, up, [], None, inner))
    lines.append(indent + "}")
    return lines


# --------------------------------------------------------------------- driver
def main(argv=None):
    parser = argparse.ArgumentParser()
    parser.add_argument("--write", action="store_true")
    parser.add_argument("--report", default=os.path.expanduser("~/.capy/work/forge-1211/plan-report.tsv"))
    parser.add_argument("--limit", type=int, default=0)
    args = parser.parse_args(argv)

    up = Upstream()
    known_ext = load_known_classes()
    ours = load_ours()
    plan = build_plan(up, ours, known_ext)

    CTOR_ROWS = collections.defaultdict(list)
    for r in plan.rows:
        if r[2] == "M" and r[3] == "<init>" and r[1] not in plan.blocked:
            CTOR_ROWS[r[1]].append(r[4])
    GEN_CELL_CTORS.update(CTOR_ROWS)
    for c in plan.absent:
        if c not in plan.blocked:
            GEN_CELL_CTORS.setdefault(c, [])
    candidates = sorted(set(plan.absent) - set(plan.blocked))

    def exists_in_source(c):
        root = c.split("$")[0]
        full = os.path.join(JAVA_ROOT, root + ".java")
        if not os.path.exists(full):
            return False
        text = open(full, encoding="utf-8").read()
        span = find_class_body(text, c)
        return span is not None and span[1] is not None

    moved = [c for c in candidates if exists_in_source(c)]
    for c in moved:
        candidates.remove(c)
        rows_c = [r for r in plan.rows if r[1] == c and r[2] in ("M", "F")]
        plan.existing_rows[c] = rows_c
    print("absent=%d blocked=%d candidates=%d moved-to-source=%d"
          % (len(plan.absent), len(plan.blocked), len(candidates), len(moved)))
    existing_rows = sum(len(v) for v in plan.existing_rows.values())
    print("existing rows ok=%d blocked=%d" % (existing_rows, len(plan.blocked_rows)))

    # nested map
    children = collections.defaultdict(list)
    for c in candidates:
        if "$" in c:
            children[c.rsplit("$", 1)[0]].append(c)

    files_text = {}   # relpath -> text

    def get_text(rel):
        if rel in files_text:
            return files_text[rel]
        full = os.path.join(JAVA_ROOT, rel)
        text = open(full, encoding="utf-8").read() if os.path.exists(full) else ""
        files_text[rel] = text
        return text

    def rel_for(root):
        return root + ".java"

    def insert_block(rel, path_tuple, block_lines):
        text = get_text(rel)
        span = None
        types = scan_types(text)
        if path_tuple in types and types[path_tuple][1] is not None:
            span = types[path_tuple]
        if span is None:
            return False
        open_pos, close_pos = span
        line_start = text.rfind("\n", 0, close_pos) + 1
        close_indent = text[line_start:close_pos]
        if close_indent.strip():
            close_indent = ""
            line_start = close_pos
        indent = close_indent + "    "
        block = "\n".join(block_lines) + "\n"
        new_text = text[:close_pos] + block + close_indent + text[close_pos:]
        files_text[rel] = new_text
        return True

    # --- existing class member additions
    unused = collections.defaultdict(list)
    for owner, rows in plan.existing_rows.items():
        if not rows:
            continue
        root = owner.split("$")[0]
        rel = rel_for(root)
        if not os.path.exists(os.path.join(JAVA_ROOT, rel)):
            unused[owner] = rows
            continue
        path_tuple = tuple(owner.rsplit("/", 1)[-1].split("$"))
        text = get_text(rel)
        types = scan_types(text)
        if path_tuple not in types or types[path_tuple][1] is None:
            unused[owner] = rows
            continue
        # is the class annotated (interface/annotation) from our compiled class
        our_model = None
        cm = os.path.join(OURS_DIR, owner + ".class")
        if os.path.exists(cm):
            our_model = classfile.parse(open(cm, "rb").read())
        ref_model = our_model if our_model is not None else up.model(owner)
        is_interface = bool(ref_model and ref_model.is_interface)
        is_annotation = bool(ref_model and ref_model.is_annotation)
        is_enum = bool(ref_model and ref_model.is_enum)
        # record?
        simple = owner.rsplit("/", 1)[-1].rsplit("$", 1)[-1]
        is_record = bool(re.search(r"\brecord\s+%s\b" % re.escape(simple), text))
        span = types[path_tuple]
        open_pos, close_pos = span
        body_text = text[open_pos:close_pos]
        clash_names = set()
        clash_sigs = set()
        if ref_model is not None:
            for mm in ref_model.methods:
                clash_sigs.add((mm.name, tuple(descriptor_params(mm.descriptor))))
            for ff in ref_model.fields:
                clash_names.add(ff.name)
        else:
            for nm in re.findall(r"\b([A-Za-z_$][A-Za-z0-9_$]*)\s*\(", body_text):
                clash_names.add(nm)
            for nm in re.findall(r"\b([A-Za-z_$][A-Za-z0-9_$]*)\s*[=;]", body_text):
                clash_names.add(nm)
        line_start = text.rfind("\n", 0, close_pos) + 1
        close_indent = text[line_start:close_pos]
        if close_indent.strip():
            close_indent = ""
        inner = close_indent + "    "
        lines = []
        added_ctor = False
        for r in rows:
            kind, name, desc = r[2], r[3], r[4]
            if (owner, name) in MANUAL_SKIP_ROWS or (
                    name == "getMinecraftPaths"
                    and owner.startswith(("net/minecraftforge/fml/loading/targets/ForgeDevLaunchHandler",
                                          "net/minecraftforge/fml/loading/targets/ForgeProdLaunchHandler",
                                          "net/minecraftforge/fml/loading/targets/ForgeUserdevLaunchHandler"))):
                unused[owner].append(r)
                continue
            mem = up.member(owner, kind, name, desc)
            if kind == "M":
                sig = (name, tuple(descriptor_params(desc)))
                if sig in clash_sigs:
                    unused[owner].append(r)
                    continue
                if name == "<init>":
                    if is_enum:
                        unused[owner].append(r)
                        continue
                    n_params = len(descriptor_params(desc))
                    if ref_model is not None and "$" in owner and not (ref_model.access & classfile.ACC_STATIC):
                        pass
                    ctor_hits = re.findall(r"\b" + re.escape(simple) + r"\s*\(([^)]*)\)", body_text)
                    clash = False
                    for hit in ctor_hits:
                        ctor_args = [x for x in hit.split(",") if x.strip()]
                        if len(ctor_args) == n_params:
                            clash = True
                            break
                    if clash:
                        unused[owner].append(r)
                        continue
                if is_enum and name in ("values", "valueOf", "equals", "hashCode"):
                    unused[owner].append(r)
                    continue
                if re.search(r"\b" + re.escape(name) + r"\s*\(", body_text):
                    unused[owner].append(r)
                    continue
            if kind == "F":
                if re.search(r"\b" + re.escape(name) + r"\b", body_text):
                    unused[owner].append(r)
                    continue
            if kind == "M" and name == "<init>":
                our_super = ref_model.super_name if ref_model else "java/lang/Object"
                our_super = proj(our_super) if our_super else "java/lang/Object"
                sup_args = super_args(our_super, up) or []
                params = descriptor_params(desc)
                args_src = ", ".join("%s a%d" % (type_of(t), i) for i, t in enumerate(params))
                msg = "本成员由 shim-gen 生成、语义未实现 %s#<init>%s" % (java_name(owner), desc)
                lines.append(inner + "public " + simple + "(" + args_src + ") {")
                if sup_args:
                    lines.append(inner + "    super(" + ", ".join(sup_args) + ");")
                lines.append('%s    throw new UnsupportedOperationException(%s + " %s");' % (
                    inner, REFUSAL_CODE, escape(msg)))
                lines.append(inner + "}")
                added_ctor = True
                continue
            if kind == "F" and is_record and not (mem and mem.access & classfile.ACC_STATIC):
                unused[owner].append(r)
                continue
            fl = gen_member_lines(owner, kind, name, desc, mem, inner, is_interface, is_annotation, is_enum)
            if fl:
                lines.extend(fl)
        if added_ctor and not re.search(r"\b" + re.escape(simple) + r"\s*\(", body_text):
            lines.append(inner + "public " + simple + "() {")
            lines.append(inner + "}")
        if lines:
            marker = "// region forge1211gen " + owner
            endmark = "// endregion forge1211gen"
            block = [indent_line(inner, marker)] + lines + [inner + endmark]
            ok = insert_block(rel, path_tuple, block)
            if not ok:
                unused[owner] = rows

    # --- new classes
    roots = sorted(c for c in candidates if "$" not in c)
    for root in roots:
        rel = rel_for(root)
        if root in ours:
            continue  # shouldn't happen (present class)
        lines = render_new_class(root, plan, up, sorted(children.get(root, [])), None)
        header = ["// generated by tools/shim-gen/1211/forge_1211_gen.py from family-sweep-1.21.1.tsv; 不要手改"]
        pkg = root.rsplit("/", 1)[0].replace("/", ".")
        text = "\n".join(header + ["package " + pkg + ";", ""] + lines) + "\n"
        files_text[rel] = text

    # nested absent classes whose root exists in ours, or whose parent absent class is inside an existing
    def place_nested(classname):
        rel = rel_for(classname.split("$")[0])
        path_tuple = tuple(classname.rsplit("/", 1)[-1].split("$"))
        kids = sorted(children.get(classname, []))
        lines = render_new_class(classname, plan, up, kids, None, "")
        insert_block(rel, path_tuple[: -1], lines) if False else None

    # for nested absent classes under existing roots (not covered above)
    for c in sorted(candidates):
        if "$" not in c:
            continue
        root = c.split("$")[0]
        if root in ours:
            # find the deepest existing ancestor whose body we can insert into
            parts = c.split("$")
            anc = None
            for i in range(len(parts) - 1, 0, -1):
                cand = "$".join(parts[:i])
                if cand in ours:
                    anc = cand
                    break
            if anc is None:
                continue
            # if there is an intermediate absent class, it will be rendered by the loop below
            parent = c.rsplit("$", 1)[0]
            if parent != anc and parent in candidates:
                continue
            get_text(rel_for(root))
            lines = render_new_class(c, plan, up, sorted(children.get(c, [])), None, "")
            insert_block(rel_for(root), tuple(anc.rsplit("/", 1)[-1].split("$")), lines)

    # nested absent classes under absent roots are rendered recursively by render_new_class
    print("files to write: %d" % len(files_text))
    if args.write:
        for rel, text in files_text.items():
            full = os.path.join(JAVA_ROOT, rel)
            os.makedirs(os.path.dirname(full), exist_ok=True)
            with open(full, "w", encoding="utf-8", newline="\n") as fh:
                fh.write(text)
        print("wrote %d files" % len(files_text))
    # report
    with open(args.report, "w", encoding="utf-8") as fh:
        fh.write("kind\towner\tmember\tdescriptor\treason\n")
        for c, why in sorted(plan.blocked.items()):
            fh.write("C\t%s\t\t\t%s\n" % (c, why))
        for r, why in plan.blocked_rows:
            fh.write("%s\t%s\t%s\t%s\t%s\n" % (r[2], r[1], r[3], r[4], why))
        for owner, rows in unused.items():
            for r in rows:
                fh.write("%s\t%s\t%s\t%s\t%s\n" % (r[2], r[1], r[3], r[4], "source class body not found / record field"))
    return 0


def skip_row(owner, name):
    if (owner, name) in MANUAL_SKIP_ROWS:
        return True
    if name == "getMinecraftPaths" and owner.startswith(
            ("net/minecraftforge/fml/loading/targets/ForgeDevLaunchHandler",
             "net/minecraftforge/fml/loading/targets/ForgeProdLaunchHandler",
             "net/minecraftforge/fml/loading/targets/ForgeUserdevLaunchHandler")):
        return True
    return False


MANUAL_SKIP_ROWS = {
    ("net/minecraftforge/fml/loading/targets/ForgeUserdevLaunchHandler", "getMinecraftPaths"),
    ("net/minecraftforge/fml/loading/targets/ForgeDevLaunchHandler", "getMinecraftPaths"),
    ("net/minecraftforge/fml/loading/targets/ForgeProdLaunchHandler", "getMinecraftPaths"),
    ("net/minecraftforge/network/ServerStatusPing$ChannelData", "<init>"),
    ("net/minecraftforge/network/ServerStatusPing$ChannelData", "version"),
}


def indent_line(indent, text):
    return indent + text


if __name__ == "__main__":
    sys.exit(main())
