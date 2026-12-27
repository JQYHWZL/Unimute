#!/usr/bin/env python3
"""net/fabricmc 1.21.1 垫片生成器（fabric-loader 0.20.1 + fabric-api 0.102.0+1.21.1）。

按上游 1.21.1 字节生成签名保真的垫片：
  * 上游 jar 的内嵌命名空间是 1.21.1 intermediary；先反查
    `official-mojmap-intermediary-33d365d0.tiny` 得 mojmap 名，再用 1.20.1
    `mojmap-intermediary-a577a487.tiny` 投到 1.20.1 intermediary（本仓编译视图）。
    1.21.1 新增/改名的 MC 类型（1.20.1 映射里没有）无法声明，跳过并进报告。
  * 新增类整文件生成；已有类只追加缺的 public 成员（不覆盖手写实现）。
  * 方法体统一 `UnsupportedOperationException(HostFailure.SHIM_MEMBER_UNIMPLEMENTED + ...)`；
    接口抽象方法只声明；接口 default/static 方法抛桩；枚举常量保真。
"""

from __future__ import annotations

import argparse
import collections
import hashlib
import io
import os
import pathlib
import re
import sys
import zipfile

REPO = pathlib.Path(__file__).resolve().parents[3]
sys.path.insert(0, str(REPO / "tools" / "shim-gen"))
import classfile  # noqa: E402

ACC_PUBLIC = classfile.ACC_PUBLIC
ACC_PROTECTED = classfile.ACC_PROTECTED
ACC_STATIC = classfile.ACC_STATIC
ACC_FINAL = classfile.ACC_FINAL
ACC_INTERFACE = classfile.ACC_INTERFACE
ACC_ABSTRACT = classfile.ACC_ABSTRACT
ACC_ANNOTATION = classfile.ACC_ANNOTATION
ACC_ENUM = classfile.ACC_ENUM
ACC_SYNTHETIC = classfile.ACC_SYNTHETIC
ACC_BRIDGE = classfile.ACC_BRIDGE
ACC_RECORD = 0x10000

PREFIX = "net/fabricmc/"
REFUSAL = "dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED"
TEXT = "本成员由 1.21.1 shim-gen 生成、语义未实现"

PRIMITIVES = {"B": "byte", "C": "char", "D": "double", "F": "float", "I": "int",
              "J": "long", "S": "short", "Z": "boolean", "V": "void"}
AVAILABLE_CLASSES = set()
CLASS_LOCATIONS = {}
_LIB_MODELS = {}


def register_jar(jar):
    jar = str(jar)
    prefix = "classes/" if jar.endswith(".jmod") else ""
    try:
        with zipfile.ZipFile(jar) as z:
            for n in z.namelist():
                if not n.endswith(".class") or n.startswith("META-INF/"):
                    continue
                rel = n[len(prefix):] if prefix and n.startswith(prefix) else (n if not prefix else None)
                if rel is None:
                    continue
                name = rel[:-6]
                AVAILABLE_CLASSES.add(name)
                CLASS_LOCATIONS.setdefault(name, (jar, n))
    except (OSError, zipfile.BadZipFile):
        return


def library_model(internal):
    if internal in _LIB_MODELS:
        return _LIB_MODELS[internal]
    loc = CLASS_LOCATIONS.get(internal)
    model = None
    if loc is not None:
        try:
            with zipfile.ZipFile(loc[0]) as z:
                model = classfile.parse(z.read(loc[1]))
        except (OSError, KeyError, Exception):
            model = None
    _LIB_MODELS[internal] = model
    return model

WORK = os.path.expanduser("~/.capy/work")
LIBS = "D:/Minecraft/meta/libraries"

_API_CACHE = (WORK + "/access-wiring/gh/caches/modules-2/files-2.1/net.fabricmc.fabric-api/fabric-api/"
                     "0.102.0+1.21.1/669a75bcbba10bc3fa15f31733587cefb8779064/fabric-api-0.102.0+1.21.1.jar")
_API_PRIVATE = WORK + "/family-sweep-1211/fabricmc/jar/fabric-api-0.102.0+1.21.1.jar"
JARS = [
    ("net.fabricmc:fabric-loader:0.20.1",
     LIBS + "/net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar"),
    ("net.fabricmc:fabric-api:0.102.0+1.21.1",
     _API_CACHE if os.path.exists(_API_CACHE) else _API_PRIVATE),
]

MAP_1211 = "libs/version-tables/1.21.1/maps/official-mojmap-intermediary-33d365d0.tiny"
MAP_1201 = "libs/maps/mojmap-intermediary-a577a487.tiny"
VIEW_1201 = os.path.expanduser("~/.capy/work/family-sweep-1211/compile-view-widened.jar")


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def load_maps(repo: pathlib.Path):
    inter_to_moj = {}
    for line in open(repo / MAP_1211, encoding="utf-8"):
        if line.startswith("c\t"):
            p = line.rstrip("\n").split("\t")[1:]
            if len(p) >= 3:
                inter_to_moj[p[2]] = p[1]
    moj_to_inter = {}
    for line in open(repo / MAP_1201, encoding="utf-8"):
        if line.startswith("c\t"):
            p = line.rstrip("\n").split("\t")[1:]
            if len(p) >= 2:
                moj_to_inter[p[0]] = p[1]
    return inter_to_moj, moj_to_inter


def load_view_classes():
    try:
        with zipfile.ZipFile(VIEW_1201) as z:
            return {n[:-6] for n in z.namelist() if n.endswith(".class")}
    except OSError:
        return set()


def load_available_classes(repo):
    for c in load_view_classes():
        AVAILABLE_CLASSES.add(c)
    jars = list(repo.glob("libs/*.jar"))
    aw = pathlib.Path(os.path.expanduser("~/.capy/work/aw-verify/jars"))
    if aw.exists():
        jars += sorted(aw.glob("*.jar"))
    jmods = pathlib.Path("C:/unimute-tools/jdk21/current/jmods")
    if jmods.exists():
        jars += sorted(jmods.glob("*.jmod"))
    for jar in jars:
        register_jar(jar)
    return AVAILABLE_CLASSES


class Mapping:
    def __init__(self, inter_to_moj, moj_to_inter, view_classes):
        self.inter_to_moj = inter_to_moj
        self.moj_to_inter = moj_to_inter
        self.view_classes = view_classes
        self._view_models = {}
        self._inaccessible = set()

    def _view_model(self, internal):
        if internal in self._view_models:
            return self._view_models[internal]
        model = None
        try:
            with zipfile.ZipFile(VIEW_1201) as z:
                model = classfile.parse(z.read(internal + ".class"))
        except (KeyError, OSError, Exception):
            model = None
        self._view_models[internal] = model
        return model

    def _mc_accessible(self, internal):
        if "$" not in internal:
            return True
        if internal in self._inaccessible:
            return False
        outer = internal.rsplit("$", 1)[0]
        model = self._view_model(outer)
        if model is not None:
            flags = model.inner_classes.get(internal)
            if flags is not None and (flags & classfile.ACC_PRIVATE):
                self._inaccessible.add(internal)
                return False
        return True

    def cls(self, internal: str):
        """returns ('OK', name) | ('UNMAPPED', detail) | ('LIB', name)"""
        if internal in self.inter_to_moj:
            moj = self.inter_to_moj[internal]
            out = self.moj_to_inter.get(moj)
            if out is None or (self.view_classes and out not in self.view_classes):
                return ("UNMAPPED", moj)
            if not self._mc_accessible(out):
                return ("UNMAPPED", out)
            return ("OK", out)
        if internal.startswith("net/fabricmc/"):
            return ("OK", internal)
        if internal.startswith("net/minecraft/") or internal.startswith("com/mojang/blaze3d/"):
            return ("UNMAPPED", internal)
        return ("LIB", internal)

    def desc(self, descriptor: str):
        out = []
        i = 0
        while i < len(descriptor):
            c = descriptor[i]
            if c == "L":
                j = descriptor.index(";", i)
                st, v = self.cls(descriptor[i + 1:j])
                if st == "UNMAPPED":
                    return None
                out.append("L" + v + ";")
                i = j + 1
            else:
                out.append(c)
                i += 1
        return "".join(out)


def parse_descriptor_params(desc: str):
    assert desc.startswith("(")
    end = desc.index(")")
    i = 1
    parts = []
    while i < end:
        start = i
        while desc[i] == "[":
            i += 1
        if desc[i] == "L":
            i = desc.index(";", i) + 1
        else:
            i += 1
        parts.append(desc[start:i])
    return parts, desc[end + 1:]


def java_name(internal: str) -> str:
    pkg, _, rest = internal.rpartition("/")
    parts = rest.split("$")
    if all(part and re.match(r"^[A-Za-z_][A-Za-z0-9_]*$", part) for part in parts):
        name = ".".join(parts)
    else:
        name = rest
    return (pkg.replace("/", ".") + "." if pkg else "") + name


def simple_name(internal: str) -> str:
    return internal.rsplit("/", 1)[-1].rsplit("$", 1)[-1]


def path_of(internal: str) -> pathlib.Path:
    return REPO / "src" / "main" / "java" / (internal + ".java")


def escape_string(text: str) -> str:
    return (text.replace("\\", "\\\\").replace('"', '\\"')
            .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t"))


# --------------------------------------------------------------------------- 上游
class Up:
    def __init__(self, model, coord, sha):
        self.model = model
        self.coord = coord
        self.sha = sha


def scan_upstream():
    up = {}
    for coord, path in JARS:
        if not os.path.exists(path):
            raise SystemExit("missing upstream jar: " + path)
        sha = sha256_file(path)
        with zipfile.ZipFile(path) as z:
            absorb(z, coord, sha, up)
            for entry in z.namelist():
                if entry.startswith("META-INF/jars/") and entry.endswith(".jar"):
                    with zipfile.ZipFile(io.BytesIO(z.read(entry))) as inner:
                        absorb(inner, coord + " (" + entry.rsplit("/", 1)[-1] + ")", sha, up)
    return up


def absorb(z, coord, sha, up):
    for entry in z.namelist():
        if not (entry.endswith(".class") and not entry.startswith("META-INF/")):
            continue
        internal = entry[:-6]
        if not internal.startswith(PREFIX) or internal.endswith("module-info"):
            continue
        if internal in up:
            continue
        model = classfile.parse(z.read(entry))
        up[internal] = Up(model, coord, sha)


def public_members(model):
    out = {}
    for f in model.fields:
        if f.name == "<clinit>" or f.synthetic or not (f.access & ACC_PUBLIC):
            continue
        out[("F", f.name, f.descriptor)] = f
    for m in model.methods:
        if m.name == "<clinit>" or m.synthetic or not (m.access & ACC_PUBLIC):
            continue
        out[("M", m.name, m.descriptor)] = m
    return out


def read_ours(ours_dir: pathlib.Path):
    ours = {}
    for p in ours_dir.rglob("*.class"):
        pos = p.as_posix()
        if "/ours/" in pos:
            rel = pos.split("/ours/", 1)[1][:-6]
        else:
            continue
        if not rel.startswith(PREFIX) or rel.endswith("module-info"):
            continue
        ours[rel] = classfile.parse(p.read_bytes())
    return ours


# --------------------------------------------------------------------------- 映射 helper
def subtypes_ok(model, mapping):
    if model.super_name and model.super_name != "java/lang/Object" and model.super_name != "java/lang/Record":
        st, v = mapping.cls(model.super_name)
        if st == "UNMAPPED":
            return False, "super " + v
    for it in model.interfaces:
        st, v = mapping.cls(it)
        if st == "UNMAPPED":
            return False, "implements " + v
    return True, ""


def nested_flags(up, internal):
    outer = top_outer(internal)
    if outer == internal:
        return None
    model = up[outer].model if outer in up else None
    if model is None:
        return None
    return model.inner_classes.get(internal)


def top_outer(internal):
    # top-level class is the part before the first $
    return internal.split("$", 1)[0]


def is_static_nested(up, internal):
    flags = nested_flags(up, internal)
    if flags is None:
        return True
    return bool(flags & ACC_STATIC)


# --------------------------------------------------------------------------- 渲染
class Renderer:
    def __init__(self, up, ours, mapping):
        self.up = up
        self.ours = ours
        self.mapping = mapping
        self.blocked = set()
        self.skipped = []
        self.force_abstract = set()
        self.skip_methods = {}
        self.stub_methods = {}
        self.extra_skipped = []
        self.existing_models = {}
        self.generated = []

    def model_of_mapped(self, cur):
        if cur in self.ours:
            return self.ours[cur], False
        if cur in self.up:
            return self.up[cur].model, True
        vm = self.view_model(cur)
        if vm is not None:
            return vm, False
        return library_model(cur), False

    def type_subtype(self, sub, sup):
        if sub == sup:
            return True
        if sub.startswith("L") and sup.startswith("L"):
            x, y = sub[1:-1], sup[1:-1]
            if x == y:
                return True
            seen = set()
            queue = [x]
            while queue:
                cur = queue.pop(0)
                if cur in seen:
                    continue
                seen.add(cur)
                if cur == y:
                    return True
                am, is_up = self.model_of_mapped(cur)
                if am is None:
                    continue
                for p in ([am.super_name] if am.super_name else []) + list(am.interfaces):
                    if not p:
                        continue
                    if is_up:
                        st, v = self.mapping.cls(p)
                        if st == "UNMAPPED":
                            continue
                        p = v
                    queue.append(p)
            return False
        if sub.startswith("[") and sup.startswith("["):
            return self.type_subtype(sub[1:], sup[1:])
        return False

    def ret_subtype(self, sub_desc, sup_desc):
        return self.type_subtype(sub_desc.split(")", 1)[1], sup_desc.split(")", 1)[1])

    def prepare_new_class(self, internal, model):
        if internal in self.skip_methods:
            return
        self.skip_methods[internal] = set()
        self.stub_methods[internal] = set()
        if model.is_interface or model.is_annotation or model.is_enum:
            return
        resolved = {}
        queue = []
        for p in [model.super_name] + list(model.interfaces):
            if not p:
                continue
            st, v = self.mapping.cls(p)
            if st != "UNMAPPED":
                queue.append(v)
        seen = set()
        while queue:
            cur = queue.pop(0)
            if cur in seen:
                continue
            seen.add(cur)
            am, is_up = self.model_of_mapped(cur)
            if am is None:
                continue
            for m in am.methods:
                if m.name in ("<init>", "<clinit>") or (m.access & ACC_STATIC):
                    continue
                d = self.mapping.desc(m.descriptor) if is_up else m.descriptor
                if d is None or ")" not in d:
                    continue
                er = m.name + d[:d.index(")") + 1]
                resolved.setdefault((m.name, er), []).append((d, bool(m.access & ACC_ABSTRACT)))
            for p2 in ([am.super_name] if am.super_name else []) + list(am.interfaces):
                if not p2:
                    continue
                if is_up:
                    st, v = self.mapping.cls(p2)
                else:
                    st, v = "OK", p2
                if st != "UNMAPPED":
                    queue.append(v)
        skip = set()
        own = {}
        for m in model.methods:
            if m.name in ("<init>", "<clinit>") or m.synthetic or (m.access & ACC_STATIC):
                continue
            if not (m.access & ACC_PUBLIC):
                continue
            d = self.mapping.desc(m.descriptor)
            if d is None or ")" not in d:
                continue
            er = m.name + d[:d.index(")") + 1]
            own.setdefault((m.name, er), set()).add(d)
            for adesc, aabs in resolved.get((m.name, er), []):
                if adesc != d and not self.ret_subtype(d, adesc):
                    skip.add(("M", m.name, m.descriptor))
                    self.extra_skipped.append((internal, "M", m.name, m.descriptor,
                                               "return-type-override-conflict"))
                    break
        own_after = {}
        skipped_keys = skip
        for m in model.methods:
            if m.name in ("<init>", "<clinit>") or m.synthetic or (m.access & ACC_STATIC):
                continue
            if not (m.access & ACC_PUBLIC):
                continue
            if ("M", m.name, m.descriptor) in skipped_keys:
                continue
            d = self.mapping.desc(m.descriptor)
            if d is None or ")" not in d:
                continue
            er = m.name + d[:d.index(")") + 1]
            own_after.setdefault((m.name, er), set()).add(d)
        stubs = set()
        for (name, er), entries in resolved.items():
            if own_after.get((name, er)):
                continue
            if any(not aabs for _adesc, aabs in entries):
                continue
            cands = [adesc for adesc, aabs in entries if aabs]
            if not cands:
                continue
            best = cands[0]
            for cand in cands[1:]:
                if self.ret_subtype(cand, best):
                    best = cand
            if name in ("getClass", "notify", "notifyAll"):
                continue
            stubs.add((name, best))
        self.skip_methods[internal] = skip
        self.stub_methods[internal] = stubs

    def render_mapped_stub(self, internal, name, desc, indent):
        parts, ret = parse_descriptor_params(desc)
        ret_t = "void" if ret == "V" else self.type_of_target(ret)
        params = [self.type_of_target(p) for p in parts]
        args = ", ".join("%s a%d" % (p, i) for i, p in enumerate(params))
        msg = "%s %s#%s%s" % (TEXT, java_name(internal), name, desc)
        return ["public %s %s(%s) {\n" % (ret_t, name, args),
                indent + "    throw new UnsupportedOperationException(" + REFUSAL + " + \" " + escape_string(msg) + "\");\n",
                indent + "}\n"]

    def type_of(self, desc: str):
        dims = ""
        i = 0
        while desc[i] == "[":
            dims += "[]"
            i += 1
        if desc[i] == "L":
            j = desc.index(";", i)
            st, v = self.mapping.cls(desc[i + 1:j])
            if st == "UNMAPPED":
                return None
            return java_name(v) + dims
        return PRIMITIVES[desc[i]] + dims

    def params(self, desc):
        parts = []
        for p in parse_descriptor_params(desc)[0]:
            t = self.type_of(p)
            if t is None:
                return None
            parts.append(t)
        return parts

    def type_of_target(self, desc):
        dims = ""
        i = 0
        while desc[i] == "[":
            dims += "[]"
            i += 1
        if desc[i] == "L":
            return java_name(desc[i + 1:desc.index(";", i)]) + dims
        return PRIMITIVES[desc[i]] + dims

    def return_type(self, desc):
        return self.type_of(desc[desc.index(")") + 1:])

    def constant_literal(self, member):
        if not member.has_constant:
            return None
        value = member.constant
        kind = member.descriptor
        if kind == "Ljava/lang/String;":
            if isinstance(value, tuple):
                value = value[1]
            return None if value is None else '"%s"' % escape_string(str(value))
        if kind == "Z":
            return None if value is None else ("true" if value else "false")
        if kind == "C":
            return None if value is None else "'%s'" % escape_string(chr(int(value)))
        if kind in ("B", "S", "I"):
            return None if value is None else str(int(value))
        if kind == "J":
            return None if value is None else "%dL" % int(value)
        if kind == "F":
            return None if value is None else "%sf" % repr(float(value))
        if kind == "D":
            return None if value is None else repr(float(value))
        return None

    # ------------------------------------------------------------- 成员
    def field_line(self, owner, member, inside_interface):
        t = self.type_of(member.descriptor)
        if t is None:
            return None
        vis = "" if inside_interface else "public "
        is_static = bool(member.access & ACC_STATIC)
        is_final = bool(member.access & ACC_FINAL)
        if not is_static:
            return "%spublic %s %s;\n" % ("", t, member.name)
        if is_final:
            lit = self.constant_literal(member)
            if lit is not None:
                return "%spublic static final %s %s = %s;\n" % ("", t, member.name, lit)
            return ("%spublic static final %s %s = dev.unimute.host.ShimSurface.unsupported(\"%s#%s\");\n"
                    % ("", t, member.name, owner, member.name))
        return "%spublic static %s %s;\n" % ("", t, member.name)

    def method_lines(self, owner, model, member, indent, existing=False):
        name = member.name
        desc = member.descriptor
        ret = self.return_type(desc)
        params = self.params(desc)
        if ret is None or params is None:
            return None
        in_interface = model.is_interface and not model.is_annotation
        in_annotation = model.is_annotation
        is_enum = model.is_enum
        if name == "<clinit>":
            return None
        if name == "<init>":
            if in_interface or in_annotation or is_enum:
                return None
            return self.ctor_lines(owner, model, member, params, indent, existing=existing)
        args = ", ".join("%s a%d" % (p, i) for i, p in enumerate(params))
        static = "static " if (member.access & ACC_STATIC) else ""
        if in_annotation:
            default = self.annotation_default(member)
            tail = " default " + default if default is not None else ""
            return ["public %s %s(%s)%s;\n" % (ret, name, args, tail)]
        if in_interface:
            if member.code is None:
                if existing:
                    msg = "%s %s#%s%s" % (TEXT, java_name(owner), name, desc)
                    return ["default %s %s(%s) {\n" % (ret, name, args),
                            indent + "    throw new UnsupportedOperationException(" + REFUSAL + " + \" " + escape_string(msg) + "\");\n",
                            indent + "}\n"]
                return ["%s %s(%s);\n" % (ret, name, args)]
            kw = "public static " if (member.access & ACC_STATIC) else "default "
            msg = "%s %s#%s%s" % (TEXT, java_name(owner), name, desc)
            return ["%s%s %s(%s) {\n" % (kw, ret, name, args),
                    indent + "    throw new UnsupportedOperationException(" + REFUSAL + " + \" " + escape_string(msg) + "\");\n",
                    indent + "}\n"]
        if member.code is None and not is_enum:
            if existing:
                msg = "%s %s#%s%s" % (TEXT, java_name(owner), name, desc)
                return ["public %s %s(%s) {\n" % (ret, name, args),
                        indent + "    throw new UnsupportedOperationException(" + REFUSAL + " + \" " + escape_string(msg) + "\");\n",
                        indent + "}\n"]
            return ["public %s%s %s(%s);\n" % ("abstract " if (member.access & ACC_ABSTRACT) else "", ret, name, args)]
        if member.code is None and is_enum:
            # 枚举里的抽象方法改成实抛体，避免常量必须逐个带类体
            msg = "%s %s#%s%s" % (TEXT, java_name(owner), name, desc)
            return ["public %s %s(%s) {\n" % (ret, name, args),
                    indent + "    throw new UnsupportedOperationException(" + REFUSAL + " + \" " + escape_string(msg) + "\");\n",
                    indent + "}\n"]
        msg = "%s %s#%s%s" % (TEXT, java_name(owner), name, desc)
        return ["public %s%s %s(%s) {\n" % (static, ret, name, args),
                indent + "    throw new UnsupportedOperationException(" + REFUSAL + " + \" " + escape_string(msg) + "\");\n",
                indent + "}\n"]

    def ctor_lines(self, owner, model, member, params, indent, existing=False):
        name = owner.rsplit("/", 1)[-1] if simple_name(owner)[:1].isdigit() else simple_name(owner)
        args = ", ".join("%s a%d" % (p, i) for i, p in enumerate(params))
        # 非静态内部类构造器在字节码里多一个 outer 参数，源码里是隐式的
        if "$" in owner and not is_static_nested(self.up, owner):
            # drop outer param
            desc = member.descriptor
            parts, ret = parse_descriptor_params(desc)
            parts = parts[1:]
            params2 = [self.type_of(p) for p in parts]
            if any(p is None for p in params2):
                return None
            args = ", ".join("%s a%d" % (p, i) for i, p in enumerate(params2))
        sup = self.super_call_args_existing(owner, model) if existing else self.super_call_args(model)
        if sup is None:
            return None
        msg = "%s %s#<init>%s" % (TEXT, java_name(owner), member.descriptor)
        return ["public %s(%s) {\n" % (name, args),
                indent + "    super(%s);\n" % ", ".join(sup),
                indent + "    throw new UnsupportedOperationException(" + REFUSAL + " + \" " + escape_string(msg) + "\");\n",
                indent + "}\n"]

    def super_call_args(self, model):
        parent = model.super_name
        if not parent or parent == "java/lang/Object" or parent == "java/lang/Record":
            return []
        if model.is_interface or model.is_enum or model.is_annotation:
            return []
        st, mapped = self.mapping.cls(parent)
        if st == "UNMAPPED":
            return None
        return self._super_args_for_target(mapped, st)

    def super_call_args_existing(self, owner, model):
        ours_model = self.ours.get(owner)
        if ours_model is None:
            return self.super_call_args(model)
        parent = ours_model.super_name
        if not parent or parent in ("java/lang/Object", "java/lang/Record"):
            return []
        if ours_model.is_interface or ours_model.is_enum or ours_model.is_annotation:
            return []
        return self._super_args_for_target(parent, "OK" if parent.startswith(("net/fabricmc/", "net/minecraft/")) else "LIB")

    def _super_args_for_target(self, mapped, st):
        if mapped.startswith(PREFIX):
            if mapped in self.ours:
                pm, is_up = self.ours[mapped], False
            elif mapped in self.up:
                pm, is_up = self.up[mapped].model, True
            else:
                pm, is_up = None, False
            if pm is None:
                return []
        elif st == "LIB":
            pm, is_up = library_model(mapped), False
            if pm is None or pm.is_interface:
                return []
        else:
            if self.is_enum_type(mapped):
                return []   # 匿名枚举常量类：源码里不能继承枚举，按无父类声明
            if mapped in self.up:
                pm, is_up = self.up[mapped].model, True
            elif mapped in self.ours:
                pm, is_up = self.ours[mapped], False
            else:
                pm, is_up = self.view_model(mapped), False
        if pm is None:
            return []
        ctors = [m for m in pm.methods if m.name == "<init>"
                 and (m.access & (ACC_PUBLIC | ACC_PROTECTED))]
        if not ctors:
            return []
        ctors.sort(key=lambda m: (m.descriptor != "()V", m.descriptor))
        parts, _ = parse_descriptor_params(ctors[0].descriptor)
        out = []
        for p in parts:
            t = self.type_of(p) if is_up else self.type_of_target(p)
            if t is None:
                return None
            if p.startswith("L") or p.startswith("["):
                out.append("(%s) null" % t)
            elif t == "boolean":
                out.append("false")
            elif t == "char":
                out.append("'\\0'")
            elif t in ("float", "double"):
                out.append("0.0")
            else:
                out.append("0")
        return out

    def view_model(self, mapped):
        try:
            with zipfile.ZipFile(VIEW_1201) as z:
                return classfile.parse(z.read(mapped + ".class"))
        except (KeyError, OSError):
            return None

    def is_enum_type(self, internal):
        model = self.up[internal].model if internal in self.up else self.ours.get(internal) or self.view_model(internal)
        return model is not None and model.is_enum

    def annotation_default(self, member):
        # 大多数注解元素没有默认值；有也不影响签名档，直接省略
        return None

    # ------------------------------------------------------------- 类声明
    def modifiers(self, model, nested_flags, is_nested):
        mods = []
        if is_nested:
            vis = "public"
            if nested_flags is not None:
                if nested_flags & ACC_PUBLIC:
                    vis = "public"
                elif nested_flags & ACC_PROTECTED:
                    vis = "protected"
                elif nested_flags & classfile.ACC_PRIVATE:
                    vis = "private"
                else:
                    vis = ""
            mods.append(vis)
            if nested_flags is None or (nested_flags & ACC_STATIC):
                if not model.is_interface and not model.is_annotation and not model.is_enum:
                    mods.append("static")
        else:
            mods.append("public" if model.access & ACC_PUBLIC else "")
        return [m for m in mods if m]

    def declaration(self, internal, model, is_nested, indent, emit_name=None):
        name = emit_name if emit_name is not None else simple_name(internal)
        flags = nested_flags(self.up, internal) if is_nested else None
        mods = self.modifiers(model, flags, is_nested)
        decl_mods = "".join(m + " " for m in mods)
        anon_enum = emit_name is not None and name[-1:].isdigit() and model.is_enum
        if model.is_annotation:
            head = indent + decl_mods + "@interface " + name
        elif model.is_interface:
            head = indent + decl_mods + "interface " + name
        elif model.is_enum and not anon_enum:
            head = indent + decl_mods + "enum " + name
        else:
            if model.is_abstract or internal in self.force_abstract:
                decl_mods = decl_mods.replace("final ", "")
                decl_mods += "abstract "
            elif model.access & ACC_FINAL:
                decl_mods += "final "
            head = indent + decl_mods + "class " + name
        parents = []
        for it in model.interfaces:
            st, v = self.mapping.cls(it)
            if st == "UNMAPPED":
                continue
            if st == "LIB" and not v.startswith(("java/", "javax/")) and v not in AVAILABLE_CLASSES:
                continue
            parents.append(java_name(v))
        if model.is_interface:
            if parents:
                head += " extends " + ", ".join(parents)
        elif model.is_enum and not anon_enum:
            if parents:
                head += " implements " + ", ".join(parents)
        else:
            parent = model.super_name
            if parent and parent not in ("java/lang/Object", "java/lang/Record"):
                st, v = self.mapping.cls(parent)
                if st != "UNMAPPED" and not (st == "LIB" and not v.startswith(("java/", "javax/")) and v not in AVAILABLE_CLASSES):
                    if v != "java/lang/Object" and not self.is_enum_type(v):
                        head += " extends " + java_name(v)
            if parents:
                head += " implements " + ", ".join(parents)
        return head + " {\n"

    def render_class_body(self, internal, model, indent, missing_keys):
        """render members for a class; missing_keys=None means all public members (new class)."""
        parts = []
        is_iface = model.is_interface or model.is_annotation
        emitted_ctor = False
        public = public_members(model)
        anon_enum = simple_name(internal)[:1].isdigit() and model.is_enum
        if model.is_enum and not anon_enum and missing_keys is None:
            consts = [f.name for f in model.fields if (f.access & ACC_ENUM) and not f.synthetic]
            parts.append(indent + "    " + ", ".join(consts) + ";\n")
            parts.append(indent + "    private %s() {\n%s    }\n" % (simple_name(internal), indent))
        skips = self.skip_methods.get(internal, set())
        existing = missing_keys is not None
        drop_keys = set()
        groups = {}
        for key, member in public.items():
            kind, name, desc = key
            if kind != "M" or name == "<init>":
                continue
            if name in ("getClass", "notify", "notifyAll"):
                drop_keys.add(key)
                self.extra_skipped.append((internal, "M", name, desc, "object-final-method"))
                continue
            if ("M", name, desc) in skips:
                drop_keys.add(key)
                continue
            td = self.mapping.desc(desc)
            if td is None or ")" not in td:
                continue
            er = name + td[:td.index(")") + 1]
            groups.setdefault(er, []).append((key, td))
        for er, cands in groups.items():
            if len(cands) <= 1:
                continue
            best = cands[0]
            for cand in cands[1:]:
                if self.ret_subtype(cand[1], best[1]):
                    best = cand
            for cand in cands:
                if cand[0] != best[0]:
                    drop_keys.add(cand[0])
                    self.extra_skipped.append((internal, "M", cand[0][1], cand[0][2], "duplicate-erasure"))
        for key, member in sorted(public.items(), key=lambda kv: (kv[0][0], kv[0][1], kv[0][2])):
            kind, name, desc = key
            if key in drop_keys:
                continue
            if kind == "M" and ("M", name, desc) in skips:
                continue
            if missing_keys is not None and key not in missing_keys:
                continue
            if model.is_enum and kind == "F" and (member.access & ACC_ENUM):
                continue
            if anon_enum and kind == "M" and name == "<init>":
                continue
            if model.is_enum and kind == "M" and name in ("values", "valueOf"):
                continue
            if kind == "F":
                tdesc = self.mapping.desc(desc)
                if tdesc is None:
                    continue
                line = self.field_line(internal, member, is_iface)
                if line:
                    parts.append(indent + "    " + line)
            else:
                tdesc = self.mapping.desc(desc)
                if tdesc is None:
                    continue
                lines = self.method_lines(internal, model, member, indent + "    ", existing=existing)
                if lines:
                    if name == "<init>":
                        emitted_ctor = True
                    parts.append(indent + "    " + lines[0])
                    for ln in lines[1:]:
                        parts.append(ln)
        if missing_keys is None:
            for (sname, sdesc) in sorted(self.stub_methods.get(internal, set())):
                lines = self.render_mapped_stub(internal, sname, sdesc, indent + "    ")
                parts.append(indent + "    " + lines[0])
                for ln in lines[1:]:
                    parts.append(ln)
        if missing_keys is None and not model.is_interface and not model.is_annotation and not model.is_enum:
            if not emitted_ctor:
                sup = self.super_call_args(model)
                if sup:
                    cname = internal.rsplit("/", 1)[-1] if simple_name(internal)[:1].isdigit() else simple_name(internal)
                    msg = "%s %s#<init>()V" % (TEXT, java_name(internal))
                    parts.append(indent + "    %s() {\n" % cname)
                    parts.append(indent + "        super(%s);\n" % ", ".join(sup))
                    parts.append(indent + "        throw new UnsupportedOperationException(" + REFUSAL + " + \" " + escape_string(msg) + "\");\n")
                    parts.append(indent + "    }\n")
        return "".join(parts)

    def render_new_class_hierarchy(self, top, members_to_emit, indent=""):
        """top is an absent top-level class; emit top + absent nested descendants."""
        if top not in self.up:
            return None
        result = []
        self.prepare_new_class(top, self.up[top].model)
        result.append(self.declaration(top, self.up[top].model, False, indent))
        if result[-1] is None:
            return None
        result.append(self.render_class_body(top, self.up[top].model, indent, None))
        # nested children sorted
        for internal in sorted(c for c in self.up if c.startswith(top + "$")):
            # only direct children of top at this level; deeper handled recursively
            parent_rel = internal[len(top) + 1:]
            if "$" in parent_rel:
                continue
            if internal in self.blocked:
                continue
            if simple_name(internal)[:1].isdigit():
                continue
            self.prepare_new_class(internal, self.up[internal].model)
            decl = self.declaration(internal, self.up[internal].model, True, indent + "    ")
            if decl is None:
                continue
            result.append(decl)
            result.append(self.render_class_body(internal, self.up[internal].model, indent + "    ", None))
            result.append(self.render_children(internal, members_to_emit, indent + "    "))
            result.append(indent + "    }\n")
        result.append(indent + "}\n")
        return "".join(result)

    def render_children(self, parent, members_to_emit, indent):
        out = []
        for internal in sorted(c for c in self.up if c.startswith(parent + "$")):
            rel = internal[len(parent) + 1:]
            if "$" in rel:
                continue
            if internal in self.blocked:
                continue
            if simple_name(internal)[:1].isdigit():
                continue
            self.prepare_new_class(internal, self.up[internal].model)
            decl = self.declaration(internal, self.up[internal].model, True, indent + "    ")
            if decl is None:
                continue
            out.append(decl)
            out.append(self.render_class_body(internal, self.up[internal].model, indent + "    ", None))
            out.append(self.render_children(internal, members_to_emit, indent + "    "))
            out.append(indent + "    }\n")
        return "".join(out)


# --------------------------------------------------------------------------- 源码定位与插入
def class_body_span(text: str, path_names: list[str]):
    n = len(text)
    i = 0
    stack = []          # (decl_name|None, open_index)
    pending = None
    while i < n:
        c = text[i]
        if c == "/" and i + 1 < n and text[i + 1] == "/":
            j = text.find("\n", i)
            i = n if j < 0 else j + 1
            continue
        if c == "/" and i + 1 < n and text[i + 1] == "*":
            j = text.find("*/", i + 2)
            i = n if j < 0 else j + 2
            continue
        if c in ('"', "'"):
            q = c
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == q:
                    i += 1
                    break
                i += 1
            continue
        if c.isalpha() or c == "_":
            j = i + 1
            while j < n and (text[j].isalnum() or text[j] == "_" or text[j] == "$"):
                j += 1
            word = text[i:j]
            if word in ("class", "interface", "enum"):
                pending = word
            elif pending in ("class", "interface", "enum") and word not in ("extends", "implements", "permits"):
                pending = (pending, word)
            i = j
            continue
        if c == "{":
            name = pending[1] if isinstance(pending, tuple) else None
            pending = None
            stack.append((name, i))
        elif c == "}":
            if stack:
                name, op = stack.pop()
                if name is not None:
                    chain = [x[0] for x in stack if x[0] is not None] + [name]
                    if chain == path_names:
                        return op, i
        elif c == ";":
            pending = None
        i += 1
    raise ValueError("class body not found: %r" % path_names)


def class_body_end(text: str, nested_path: list[str]) -> int:
    if not nested_path:
        return text.rfind("}")
    return class_body_span(text, nested_path)[1]


def find_enum_semicolon(text: str, open_idx: int, close_idx: int) -> int:
    i = open_idx + 1
    depth_brace = 0
    depth_paren = 0
    while i < close_idx:
        c = text[i]
        if c == "/" and i + 1 < len(text) and text[i + 1] == "/":
            j = text.find("\n", i)
            i = len(text) if j < 0 else j + 1
            continue
        if c == "/" and i + 1 < len(text) and text[i + 1] == "*":
            j = text.find("*/", i + 2)
            i = len(text) if j < 0 else j + 2
            continue
        if c in ('"', "'"):
            q = c
            i += 1
            while i < len(text):
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == q:
                    i += 1
                    break
                i += 1
            continue
        if c == "{":
            depth_brace += 1
        elif c == "}":
            depth_brace -= 1
        elif c == "(":
            depth_paren += 1
        elif c == ")":
            depth_paren -= 1
        elif c == ";" and depth_brace == 0 and depth_paren == 0:
            return i
        i += 1
    return -1


def insert_enum_constants(path: pathlib.Path, internal: str, top: str, names: list[str]):
    text = path.read_text(encoding="utf-8")
    rel = internal[len(top):].lstrip("$")
    if rel:
        path_names = [simple_name(top)] + rel.split("$")
    else:
        path_names = [simple_name(top)]
    op, cl = class_body_span(text, path_names)
    semi = find_enum_semicolon(text, op, cl)
    if semi < 0:
        return
    before = text[op + 1:semi].rstrip()
    sep = "" if before.endswith(",") or not before.strip() else ", "
    addition = sep + ", ".join(names)
    text = text[:semi] + addition + text[semi:]
    path.write_text(text, encoding="utf-8")


def insert_at_class_end(path: pathlib.Path, nested_internal: str, top_internal: str, snippet: str):
    text = path.read_text(encoding="utf-8")
    rel = nested_internal[len(top_internal):].lstrip("$")
    if not rel:
        idx = text.rfind("}")
    else:
        nested_path = [simple_name(top_internal)] + rel.split("$")
        idx = class_body_end(text, nested_path)
    if idx < 0:
        raise ValueError("no insertion point")
    # determine indentation: spaces before idx line
    line_start = text.rfind("\n", 0, idx) + 1
    indent_str = text[line_start:idx]
    new_text = text[:idx] + snippet + text[idx:]
    path.write_text(new_text, encoding="utf-8")


# --------------------------------------------------------------------------- main
def main(argv):
    global REPO
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", default=str(REPO))
    ap.add_argument("--ours", required=True)
    ap.add_argument("--write", action="store_true")
    ap.add_argument("--report", default="")
    args = ap.parse_args(argv)

    REPO = pathlib.Path(args.repo).resolve()

    inter_to_moj, moj_to_inter = load_maps(REPO)
    mapping = Mapping(inter_to_moj, moj_to_inter, load_view_classes())
    up = scan_upstream()
    ours = read_ours(pathlib.Path(args.ours))

    # existing public members (translated descriptors)
    our_members = {}
    our_field_names = {}
    our_method_erasure = {}
    for c, model in ours.items():
        s = collections.defaultdict(set)
        fnames = set()
        eras = set()
        for kind, name, desc in public_members(model):
            s[kind].add((name, desc))
        for f in model.fields:
            fnames.add(f.name)
        for mm in model.methods:
            eras.add((mm.name, mm.descriptor.split(")", 1)[0] + ")"))
        our_members[c] = s
        our_field_names[c] = fnames
        our_method_erasure[c] = eras

    missing = collections.defaultdict(dict)  # class -> {key: member}
    missing_all = collections.defaultdict(dict)
    skipped_entries = []  # (class, kind, member, desc, reason)
    absent = set(c for c in up if c not in ours)
    blocked_classes = {}
    emitted_classes = set(ours) | set(c for c in absent if c not in blocked_classes)
    available_classes = load_available_classes(REPO)
    global AVAILABLE_CLASSES
    AVAILABLE_CLASSES = available_classes

    def dangling_ref(td):
        i = 0
        while i < len(td):
            if td[i] == "L":
                j = td.index(";", i)
                nm = td[i + 1:j]
                if nm.startswith(PREFIX):
                    if nm not in emitted_classes:
                        return nm
                elif not nm.startswith(("java/", "javax/")) and nm not in available_classes:
                    return nm
                i = j + 1
            else:
                i += 1
        return None

    for c in sorted(up):
        model = up[c].model
        if c in blocked_classes:
            for key, member in sorted(public_members(model).items()):
                kind, name, desc = key
                skipped_entries.append((c, kind, name, desc, "class-blocked:" + blocked_classes[c]))
            continue
        for key, member in sorted(public_members(model).items()):
            kind, name, desc = key
            td = mapping.desc(desc)
            if td is None:
                skipped_entries.append((c, kind, name, desc, "new-mc-type"))
                continue
            if c in our_members and (name, td) in our_members[c][kind]:
                continue
            bad = dangling_ref(td)
            if bad is not None:
                skipped_entries.append((c, kind, name, desc, "dangling-ref:" + bad))
                continue
            if c in our_field_names and kind == "F" and name in our_field_names[c]:
                skipped_entries.append((c, kind, name, desc, "field-name-conflict"))
                continue
            if c in our_method_erasure and kind == "M":
                era = (name, td.split(")", 1)[0] + ")")
                if era in our_method_erasure[c]:
                    skipped_entries.append((c, kind, name, desc, "return-type-overload-conflict"))
                    continue
            if kind == "F" and model.is_enum and (member.access & ACC_ENUM):
                # enum constants don't need separate declaration; they are covered by the enum declaration
                pass
            missing[c][key] = member
            missing_all[c][key] = member

    # enum constants missing from existing enum classes → insert into enum constant list
    enum_constants_todo = {}
    for c in list(missing):
        if c in absent:
            continue
        names = []
        for key in list(missing[c]):
            kind, name, desc = key
            member = missing[c][key]
            if up[c].model.is_enum and kind == "F" and (member.access & ACC_ENUM):
                names.append(name)
                del missing[c][key]
        if names:
            enum_constants_todo[c] = sorted(set(names))

    # grouped generation
    renders = []
    for c in sorted(enum_constants_todo):
        renders.append(("enum-constants:" + c, (c, enum_constants_todo[c])))

    # 0) package-info classes: emit a minimal annotated package-info.java so javac produces package-info.class
    for c in sorted(x for x in absent if x.endswith("/package-info")):
        pkg = c.rsplit("/", 1)[0].replace("/", ".")
        src = up[c]
        header = ("// generated for 1.21.1 by tools/shim-gen/1211/fabricmc_1211.py from %s sha256=%s；不要手改，改请改生成器\n"
                  % (src.coord, src.sha))
        renders.append((c, header + "@Deprecated\npackage %s;\n" % pkg))

    # 1) new top-level classes (top absent)
    tops_absent = sorted(c for c in absent if "$" not in c and c not in blocked_classes
                         and not c.endswith("/package-info"))
    for top in tops_absent:
        if top not in up:
            continue
        # check if top declaration blocked
        if top in blocked_classes:
            continue
        r = Renderer(up, ours, mapping)
        r.blocked = set(blocked_classes)
        r.existing_models = ours
        members_to_emit = {k: dict(v) for k, v in missing.items() if k == top or k.startswith(top + "$")}
        # emit all missing (for new class, that's all public members)
        body = r.render_new_class_hierarchy(top, members_to_emit)
        if body is None:
            continue
        pkg = top.rsplit("/", 1)[0].replace("/", ".")
        src = up[top]
        header = ("// generated for 1.21.1 by tools/shim-gen/1211/fabricmc_1211.py from %s sha256=%s；不要手改，改请改生成器\n"
                  % (src.coord, src.sha))
        doc = (
            "/**\n"
            " * 上游 %s（sha256=%s）里的类型，按上游 1.21.1 字节投影到 1.20.1 intermediary 生成。\n"
            " *\n"
            " * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}\n"
            " * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。\n"
            " */\n"
        ) % (src.coord, src.sha)
        text = header + "package %s;\n\n" % pkg + doc + body
        renders.append((top, text))

    # 1b) anonymous / numeric nested classes → standalone top-level file with binary name
    for c in sorted(absent):
        if c in blocked_classes:
            continue
        if not simple_name(c)[:1].isdigit():
            continue
        r = Renderer(up, ours, mapping)
        r.blocked = set(blocked_classes)
        r.existing_models = ours
        r.prepare_new_class(c, up[c].model)
        emit_name = c.rsplit("/", 1)[-1]
        decl = r.declaration(c, up[c].model, False, "", emit_name=emit_name)
        if decl is None:
            continue
        body = (decl + r.render_class_body(c, up[c].model, "", None)
                + r.render_children(c, missing, "") + "}\n")
        pkg = c.rsplit("/", 1)[0].replace("/", ".")
        src = up[c]
        header = ("// generated for 1.21.1 by tools/shim-gen/1211/fabricmc_1211.py from %s sha256=%s；不要手改，改请改生成器\n"
                  % (src.coord, src.sha))
        doc = (
            "/**\n"
            " * 上游 %s（sha256=%s）里的匿名/数字嵌套类型，按上游 1.21.1 字节投影到 1.20.1 intermediary。\n"
            " */\n"
        ) % (src.coord, src.sha)
        text = header + "package %s;\n\n" % pkg + doc + body
        renders.append((c, text))

    # 2) nested-only absent classes (top exists) → append to existing top file
    for c in sorted(absent):
        if "$" not in c or c in blocked_classes:
            continue
        if simple_name(c)[:1].isdigit():
            continue
        top = top_outer(c)
        if top in absent:
            continue
        if top not in up:
            continue
        # c must be appended into existing file; ensure all its nested descendants also
        # We'll only append at the top-most missing ancestor.
        # Check if parent (up to first missing) is also absent → skip (handled when processing parent)
        chain = []
        cur = c
        base = c
        while "$" in cur:
            parent = cur.rsplit("$", 1)[0]
            if parent in absent and parent not in blocked_classes:
                base = parent
                break
            cur = parent
        if base != c:
            continue
        r = Renderer(up, ours, mapping)
        r.blocked = set(blocked_classes)
        r.existing_models = ours
        r.prepare_new_class(c, up[c].model)
        decl = r.declaration(c, up[c].model, True, "")
        if decl is None:
            continue
        parts = [decl, r.render_class_body(c, up[c].model, "", None)]
        parts.append(r.render_children(c, missing, ""))
        parts.append("}\n")
        snippet = "".join(parts)
        # indent to 4 spaces
        snippet = "\n".join(("    " + ln if ln.strip() else ln) for ln in snippet.splitlines()) + "\n"
        # find insertion: if c is nested inside existing outer, insert into class body
        renders.append(("append-class:" + c, (c, snippet)))

    # 3) existing classes missing members
    for c in sorted(missing):
        if c in absent:
            continue
        if not missing[c]:
            continue
        # only emit members that are missing for existing class
        r = Renderer(up, ours, mapping)
        r.blocked = set(blocked_classes)
        r.existing_models = ours
        body = r.render_class_body(c, up[c].model, "", set(missing[c].keys()))
        if not body.strip():
            continue
        snippet = "\n".join(("    " + ln if ln.strip() else ln) for ln in body.splitlines()) + "\n"
        renders.append(("append-members:" + c, (c, snippet)))

    # write / report
    written = []
    if args.write:
        for item in renders:
            label, payload = item
            if label.startswith("append-class:"):
                c, snippet = payload
                parent = c.rsplit("$", 1)[0]
                p = path_of(top_outer(c))
                if not p.exists():
                    print("SKIP no source file", c)
                    continue
                insert_at_class_end(p, parent, top_outer(c), snippet)
                written.append(p)
            elif label.startswith("enum-constants:"):
                c, names = payload
                p = path_of(top_outer(c))
                if not p.exists():
                    continue
                insert_enum_constants(p, c, top_outer(c), names)
                written.append(p)
            elif label.startswith("append-members:"):
                c, snippet = payload
                p = path_of(top_outer(c))
                if not p.exists():
                    print("SKIP no source file", c)
                    continue
                insert_at_class_end(p, c, top_outer(c), snippet)
                written.append(p)
            else:
                p = path_of(label)
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text(payload, encoding="utf-8")
                written.append(p)

    print("upstream=%d ours=%d absent=%d missing_classes=%d missing_members=%d skipped=%d written=%d" % (
        len(up), len(ours), len(absent), len(absent) - len(blocked_classes), sum(len(v) for v in missing.values()),
        len(skipped_entries), len(written)))
    if args.report:
        with open(args.report, "w", encoding="utf-8") as f:
            f.write("class\tkind\tmember\tdescriptor\treason\n")
            for row in skipped_entries:
                f.write("\t".join(row) + "\n")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
