"""Self-contained upstream index for the UNIM-404 postpass.

Reads upstream jars from the repo manifest plus the vanilla jar / compile libs.
No dependency on `tools/shim-gen` or the gate tool: this module has its own
class-file reader (constant pool + fields + methods + InnerClasses + Record).
Pure standard library, no JVM.
"""

from __future__ import annotations

import hashlib
import os
import struct
import io
import zipfile

ACC_PUBLIC = 0x0001
ACC_PRIVATE = 0x0002
ACC_PROTECTED = 0x0004
ACC_STATIC = 0x0008
ACC_FINAL = 0x0010
ACC_SYNTHETIC = 0x1000
ACC_BRIDGE = 0x0040
ACC_INTERFACE = 0x0200
ACC_ABSTRACT = 0x0400
ACC_ANNOTATION = 0x2000
ACC_ENUM = 0x4000


class Field:
    __slots__ = ("name", "descriptor", "access")

    def __init__(self, name, descriptor, access):
        self.name = name
        self.descriptor = descriptor
        self.access = access


class Method:
    __slots__ = ("name", "descriptor", "access")

    def __init__(self, name, descriptor, access):
        self.name = name
        self.descriptor = descriptor
        self.access = access


class CInfo:
    __slots__ = ("name", "access", "super_name", "interfaces", "fields", "methods",
                 "inner", "record_components", "source", "jar_label")

    def __init__(self, name, access, super_name, interfaces, fields, methods, inner,
                 record_components, source, jar_label):
        self.name = name
        self.access = access
        self.super_name = super_name
        self.interfaces = interfaces
        self.fields = fields
        self.methods = methods
        self.inner = inner                  # {inner_name: (access, simple_name, outer_name)}
        self.record_components = record_components  # [(name, descriptor)]
        self.source = source                # coordinate label
        self.jar_label = jar_label

    @property
    def is_interface(self):
        return bool(self.access & ACC_INTERFACE)

    @property
    def is_annotation(self):
        return bool(self.access & ACC_ANNOTATION)

    @property
    def is_enum(self):
        return bool(self.access & ACC_ENUM)

    @property
    def is_abstract(self):
        return bool(self.access & ACC_ABSTRACT)

    @property
    def is_final(self):
        return bool(self.access & ACC_FINAL)

    @property
    def is_public(self):
        return bool(self.access & ACC_PUBLIC)

    @property
    def is_record(self):
        return self.record_components is not None

    def methods_named(self, name):
        return [m for m in self.methods if m.name == name]

    def ctors(self):
        return [m for m in self.methods if m.name == "<init>"]


class _Reader:
    def __init__(self, data):
        self.data = data
        self.pos = 0

    def u1(self):
        value = self.data[self.pos]
        self.pos += 1
        return value

    def u2(self):
        value = struct.unpack_from(">H", self.data, self.pos)[0]
        self.pos += 2
        return value

    def u4(self):
        value = struct.unpack_from(">I", self.data, self.pos)[0]
        self.pos += 4
        return value

    def take(self, size):
        chunk = self.data[self.pos:self.pos + size]
        self.pos += size
        return chunk


def _parse(data):
    r = _Reader(data)
    if r.u4() != 0xCAFEBABE:
        raise ValueError("not a class file")
    r.u2()
    r.u2()
    count = r.u2()
    utf8 = {}
    classes = {}
    i = 1
    while i < count:
        tag = r.u1()
        if tag == 1:
            length = r.u2()
            utf8[i] = r.take(length).decode("utf-8", "replace")
        elif tag in (3, 4):
            r.take(4)
        elif tag in (5, 6):
            r.take(8)
            i += 1
        elif tag == 7:
            classes[i] = r.u2()
        elif tag == 8:
            r.u2()
        elif tag in (9, 10, 11, 12, 17, 18):
            r.take(4)
        elif tag == 15:
            r.take(3)
        elif tag == 16:
            r.take(2)
        elif tag in (19, 20):
            r.take(2)
        else:
            raise ValueError("bad cp tag %d" % tag)
        i += 1

    def cls_name(index):
        name_index = classes.get(index)
        return utf8.get(name_index) if name_index is not None else None

    access = r.u2()
    name = cls_name(r.u2())
    super_name = cls_name(r.u2())
    interfaces = [cls_name(r.u2()) for _ in range(r.u2())]
    interfaces = [x for x in interfaces if x]

    fields = []
    for _ in range(r.u2()):
        f_access = r.u2()
        f_name = utf8.get(r.u2(), "")
        f_desc = utf8.get(r.u2(), "")
        for _attr in range(r.u2()):
            r.u2()
            r.take(r.u4())
        fields.append(Field(f_name, f_desc, f_access))

    methods = []
    for _ in range(r.u2()):
        m_access = r.u2()
        m_name = utf8.get(r.u2(), "")
        m_desc = utf8.get(r.u2(), "")
        for _attr in range(r.u2()):
            r.u2()
            r.take(r.u4())
        methods.append(Method(m_name, m_desc, m_access))

    inner = {}
    record_components = None
    for _ in range(r.u2()):
        attr_name = utf8.get(r.u2(), "")
        attr_len = r.u4()
        chunk = r.take(attr_len)
        if attr_name == "InnerClasses":
            ar = _Reader(chunk)
            for _n in range(ar.u2()):
                inner_idx = ar.u2()
                outer_idx = ar.u2()
                inner_name_idx = ar.u2()
                inner_flags = ar.u2()
                iname = cls_name(inner_idx)
                if not iname:
                    continue
                outer = cls_name(outer_idx) if outer_idx else None
                simple = utf8.get(inner_name_idx, "") if inner_name_idx else ""
                inner[iname] = (inner_flags, simple, outer)
        elif attr_name == "Record":
            ar = _Reader(chunk)
            comps = []
            for _n in range(ar.u2()):
                c_name = utf8.get(ar.u2(), "")
                c_desc = utf8.get(ar.u2(), "")
                for _a in range(ar.u2()):
                    ar.u2()
                    ar.take(ar.u4())
                comps.append((c_name, c_desc))
            record_components = comps

    return (name, access, super_name, interfaces, fields, methods, inner,
            record_components)


def parse_class(data, source="", jar_label=""):
    parsed = _parse(data)
    return CInfo(*parsed, source, jar_label)


def read_manifest_rows(path):
    rows = []
    if not path or not os.path.exists(path):
        return rows
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            line = line.rstrip("\n")
            if not line or line.startswith("#"):
                continue
            parts = line.split("\t")
            if len(parts) < 2:
                continue
            if parts[0] == "coordinate":
                continue
            coordinate = parts[0]
            rel = parts[1]
            sha = parts[2] if len(parts) > 2 else ""
            rows.append((coordinate, rel, sha))
    return rows


def sha256_of(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


class MappingTable:
    def __init__(self, path):
        self.classes = {}
        if path and os.path.exists(path):
            with open(path, encoding="utf-8") as handle:
                for line in handle:
                    if line.startswith("c\t"):
                        parts = line.rstrip("\n").split("\t")
                        if len(parts) >= 3:
                            self.classes[parts[1]] = parts[2]

    def translate(self, internal):
        if not internal:
            return internal
        if internal in self.classes:
            return self.classes[internal]
        if "$" in internal:
            head, tail = internal.split("$", 1)
            if head in self.classes:
                return self.classes[head] + "$" + tail
        return internal

    def descriptor(self, desc):
        out = []
        i = 0
        while i < len(desc):
            ch = desc[i]
            if ch == "L":
                end = desc.index(";", i)
                out.append("L" + self.translate(desc[i + 1:end]) + ";")
                i = end + 1
            else:
                out.append(ch)
                i += 1
        return "".join(out)


class UpstreamIndex:
    def __init__(self):
        self.upstream = {}
        self.mc = {}
        self.lib_names = set()
        self.jar_sha = {}
        self.missing = []

    def _iter_classes(self, source, depth=0, label=""):
        try:
            jar = zipfile.ZipFile(source)
        except (OSError, zipfile.BadZipFile):
            return
        with jar:
            for entry in jar.namelist():
                if entry.endswith(".class"):
                    if entry.endswith("module-info.class") or entry.startswith("META-INF/"):
                        continue
                    try:
                        yield entry[:-6], jar.read(entry), label
                    except (KeyError, zipfile.BadZipFile, OSError):
                        continue
                elif entry.endswith(".jar") and "/jars/" in entry and depth < 2:
                    try:
                        blob = jar.read(entry)
                    except (KeyError, zipfile.BadZipFile, OSError):
                        continue
                    nested = label + "!/" + os.path.basename(entry)
                    yield from self._iter_classes(io.BytesIO(blob), depth + 1, nested)

    def _add_jar(self, path, coordinate, target):
        if not os.path.exists(path):
            self.missing.append((coordinate, path))
            return
        if coordinate:
            try:
                self.jar_sha[coordinate] = sha256_of(path)
            except OSError:
                pass
        label = os.path.basename(path)
        for name, data, src_label in self._iter_classes(path, 0, label):
            if name in target:
                continue
            try:
                target[name] = parse_class(data, coordinate or path, src_label)
            except Exception:
                continue

    def add_jar_set(self, rows, roots):
        for coordinate, rel, _sha in rows:
            found = None
            for root in roots:
                cand = os.path.join(root, rel)
                if os.path.exists(cand):
                    found = cand
                    break
                flat = os.path.join(root, os.path.basename(rel))
                if os.path.exists(flat):
                    found = flat
                    break
            if found is None:
                self.missing.append((coordinate, rel))
                continue
            self._add_jar(found, coordinate, self.upstream)

    def add_mc_jar(self, path):
        if path and os.path.exists(path):
            self._add_jar(path, "minecraft-1.20.1-intermediary", self.mc)

    def add_lib_names(self, libs_dir):
        if not libs_dir or not os.path.isdir(libs_dir):
            return
        for name in sorted(os.listdir(libs_dir)):
            if not name.endswith(".jar"):
                continue
            path = os.path.join(libs_dir, name)
            try:
                with zipfile.ZipFile(path) as jar:
                    for entry in jar.namelist():
                        if entry.endswith(".class") and not entry.startswith("META-INF/"):
                            self.lib_names.add(entry[:-6])
            except (OSError, zipfile.BadZipFile):
                continue

    def lookup(self, internal):
        return self.upstream.get(internal)
