#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从上游源码补丁树抽「声明级」新增成员（不是字节码差集）。

**口径先说清**：`tools/patched-members/gen.py` 的 patched-members 表是
「打完补丁的客户端字节码 − 原版客户端字节码」的差集，输入必须是 patched client jar。
这份脚本只看 `patches/minecraft/**.java.patch` 里 `+` 行的声明文本，产出的是**声明级近似**：
它能回答「补丁往这个类里加了哪些 public/protected 成员」，但
  * 不含编译器合成物（lambda 体、桥方法、匿名类）；
  * 不判「这个声明是否真的改变了字节码」（比如补丁里删掉又加回来）；
  * 描述符来自源码文本的 Java 类型表（泛型按擦除、简单名按 1.20.1 类名索引消歧），
    解析不出来的行记 `unresolved`，不猜。
所以它是补丁面的**下界估计**，不能冒充字节码表。

用法：
    python tools/patched-members/from_patches.py \\
        --patches ~/.capy/work/neoforge-src/NeoForge-1.20.1/patches \\
        --mapping libs/maps/mojmap-intermediary-a577a487.tiny \\
        --mc-version 1.20.1 --loader neoforge --loader-version 1.20.1-47.1.x \\
        --out libs/patched-members/neoforge-1.20.1-from-patches.tsv
"""
import argparse
import collections
import hashlib
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
PRIM = {"byte": "B", "short": "S", "int": "I", "long": "J", "float": "F", "double": "D",
        "boolean": "Z", "char": "C", "void": "V"}
JAVA_COMMON = {
    "String": "java/lang/String", "Object": "java/lang/Object", "Integer": "java/lang/Integer",
    "Long": "java/lang/Long", "Boolean": "java/lang/Boolean", "Float": "java/lang/Float",
    "Double": "java/lang/Double", "Short": "java/lang/Short", "Byte": "java/lang/Byte",
    "Character": "java/lang/Character", "Void": "java/lang/Void", "Number": "java/lang/Number",
    "CharSequence": "java/lang/CharSequence", "Class": "java/lang/Class",
    "Throwable": "java/lang/Throwable", "Exception": "java/lang/Exception",
    "RuntimeException": "java/lang/RuntimeException", "Runnable": "java/lang/Runnable",
    "Comparable": "java/lang/Comparable", "Iterable": "java/lang/Iterable",
    "StringBuilder": "java/lang/StringBuilder", "List": "java/util/List",
    "Map": "java/util/Map", "Set": "java/util/Set", "Collection": "java/util/Collection",
    "Optional": "java/util/Optional", "Iterator": "java/util/Iterator",
    "ArrayList": "java/util/ArrayList", "HashMap": "java/util/HashMap",
    "HashSet": "java/util/HashSet", "Consumer": "java/util/function/Consumer",
    "Function": "java/util/function/Function", "Supplier": "java/util/function/Supplier",
    "Predicate": "java/util/function/Predicate", "BiFunction": "java/util/function/BiFunction",
    "BiConsumer": "java/util/function/BiConsumer",
    "ByteBuffer": "java/nio/ByteBuffer", "IntBuffer": "java/nio/IntBuffer",
    "FloatBuffer": "java/nio/FloatBuffer", "CharBuffer": "java/nio/CharBuffer",
    "Path": "java/nio/file/Path", "InputStream": "java/io/InputStream",
    "OutputStream": "java/io/OutputStream", "File": "java/io/File",
    "UUID": "java/util/UUID", "Random": "java/util/Random",
    "ImmutableMap": "com/google/common/collect/ImmutableMap",
    "ImmutableList": "com/google/common/collect/ImmutableList",
    "ImmutableSet": "com/google/common/collect/ImmutableSet",
    "Matrix3f": "org/joml/Matrix3f", "Matrix4f": "org/joml/Matrix4f",
    "Vector3f": "org/joml/Vector3f", "Vector4f": "org/joml/Vector4f",
    "Quaternionf": "org/joml/Quaternionf",
    "JsonObject": "com/google/gson/JsonObject", "JsonElement": "com/google/gson/JsonElement",
    "JsonArray": "com/google/gson/JsonArray",
    "InputConstants": "com/mojang/blaze3d/platform/InputConstants",
    "Vec3": "net/minecraft/world/phys/Vec3",
}

MODIFIERS = ("public", "protected", "private", "static", "final", "abstract", "default",
             "synchronized", "native", "strictfp", "transient", "volatile")
STATEMENT_KEYWORDS = ("if", "for", "while", "switch", "catch", "do", "else", "return", "throw",
                      "new", "case", "default_", "try", "finally", "synchronized_", "assert",
                      "break", "continue", "super", "this", "yield", "instanceof", "import",
                      "package", "class", "interface", "enum", "record")

METHOD_RE = re.compile(
    r"^(?P<mods>(?:(?:%s)\s+)*)"
    r"(?:<[^<>]+>\s*)?"
    r"(?P<ret>[A-Za-z_$][\w$.]*(?:\s*<[^;{}]*>)?(?:\s*\[\s*\])*)\s+"
    r"(?P<name>[A-Za-z_$][\w$]*)\s*\((?P<params>[^;{}]*)\)\s*"
    r"(?:throws\s+[\w$., ]+)?\s*(?:\{.*|;.*)?\s*$" % "|".join(MODIFIERS))
CTOR_RE = re.compile(
    r"^(?P<mods>(?:(?:%s)\s+)*)(?P<name>[A-Za-z_$][\w$]*)\s*\((?P<params>[^;{}]*)\)\s*"
    r"(?:throws\s+[\w$., ]+)?\s*(?:\{.*|;.*)?\s*$" % "|".join(MODIFIERS))
FIELD_RE = re.compile(
    r"^(?P<mods>(?:(?:public|protected|private|static|final|transient|volatile)\s+)+)"
    r"(?P<type>[A-Za-z_$][\w$.]*(?:\s*<[^;{}]*>)?(?:\s*\[\s*\])*)\s+"
    r"(?P<name>[A-Za-z_$][\w$]*)\s*(?:=[^;]*)?;\s*$")
TYPE_CLASS_RE = re.compile(
    r"^(?:(?:public|protected|private|static|final|abstract|sealed|non-sealed)\s+)*"
    r"(?:class|interface|enum|record|@interface)\s+\w+")


def read_tiny_class_map(path):
    """tiny v2 → {mojmap 类名: intermediary 类名}（第一/第二命名空间按表头取）。"""
    out = {}
    with open(path, "r", encoding="utf-8") as f:
        head = f.readline().rstrip("\n").split("\t")
        namespaces = head[3:]
        if "mojmap" in namespaces and "intermediary" in namespaces:
            ni, ti = namespaces.index("mojmap"), namespaces.index("intermediary")
        else:
            # 老版本线（<1.17）的表是 mcp/srg 类名，命名空间不叫 mojmap：按「第一列 → 最后一列」取。
            ni, ti = 0, len(namespaces) - 1
        for line in f:
            cells = line.rstrip("\n").split("\t")
            while cells and cells[0] == "":
                cells = cells[1:]
            if not cells or cells[0] != "c":
                continue
            vals = cells[1:]
            if len(vals) > max(ni, ti):
                out[vals[ni]] = vals[ti]
    return out


class Types:
    def __init__(self, moj_to_inter):
        self.moj_to_inter = moj_to_inter
        self.simple = collections.defaultdict(set)
        for full in moj_to_inter:
            top = full.split("$")[0]
            self.simple[top.rsplit("/", 1)[-1]].add(full)

    def resolve(self, name):
        """Java 源码里的一个类型名 → 内部名（intermediary）；解析不出返回 None。"""
        name = name.strip()
        if not name:
            return None
        if name in PRIM:
            return name
        if name in JAVA_COMMON:
            return JAVA_COMMON[name]
        if "." in name:
            # 全限定名：先查 MC mojmap，再查常用 Java 类嵌套，最后按「加载器/库自己的类」原样收
            if name in self.moj_to_inter:
                return self.moj_to_inter[name]
            head, tail = name.split(".", 1)
            if head in JAVA_COMMON and tail.isidentifier():
                return JAVA_COMMON[head] + "$" + tail
            cand = name.replace(".", "/")
            if cand in self.moj_to_inter:
                return self.moj_to_inter[cand]
            if name.startswith(("net.minecraftforge.", "net.neoforged.")):
                return cand
            if "." in name and name.split(".")[0] in ("java", "javax", "com", "org", "io", "it"):
                return cand
            return None
        if name in self.moj_to_inter:
            return self.moj_to_inter[name]
        cands = self.simple.get(name)
        if cands and len(cands) == 1:
            return self.moj_to_inter[next(iter(cands))]
        return None

    def descriptor(self, type_text):
        """`List<Foo>[]` 这类类型文本 → (描述符, 是否解析成功)。"""
        t = type_text.strip()
        if not t:
            return None, False
        if t.startswith("?"):
            return "Ljava/lang/Object;", True
        # 去掉泛型实参（擦除）
        t = re.sub(r"\s*<.*>\s*$", "", t)
        dims = 0
        while t.endswith("]") or t.endswith("..."):
            if t.endswith("..."):
                dims += 1
                t = t[:-3].strip()
            else:
                dims += 1
                t = t[:t.rfind("[")].strip()
        if t in PRIM:
            return ("[" * dims) + PRIM[t], True
        inner = self.resolve(t)
        if inner is None:
            return None, False
        return ("[" * dims) + "L" + inner + ";", True


def strip_noise(line):
    """去掉字符串/字符字面量、行尾注释，便于数括号。"""
    line = re.sub(r"//.*$", "", line)
    line = re.sub(r'"(?:\\.|[^"\\])*"', '""', line)
    line = re.sub(r"'(?:\\.|[^'\\])*'", "''", line)
    return line


def parse_params(params, types):
    params = params.strip()
    if not params:
        return [], True
    parts = []
    depth = 0
    cur = ""
    for ch in params:
        if ch == "<":
            depth += 1
        elif ch == ">":
            depth -= 1
        if ch == "," and depth == 0:
            parts.append(cur)
            cur = ""
        else:
            cur += ch
    parts.append(cur)
    out = []
    for p in parts:
        p = p.strip()
        if not p:
            continue
        # 去掉注解与 final / 形参名
        p = re.sub(r"@\w+(\([^)]*\))?\s*", "", p).strip()
        p = re.sub(r"^final\s+", "", p)
        if "..." in p:
            p = p.replace(" ", "")
            typ = p[:p.index("...") + 3]
        else:
            tokens = p.rsplit(None, 1)
            if len(tokens) != 2:
                return [], False
            typ = tokens[0]
        desc, ok = types.descriptor(typ)
        if not ok:
            return [], False
        out.append(desc)
    return out, True


def scan_patch(path, rel, types, rows, stats):
    owner_mojmap = rel[:-len(".java.patch")] if rel.endswith(".java.patch") else rel
    if owner_mojmap.startswith("minecraft/"):
        owner_mojmap = owner_mojmap[len("minecraft/"):]
    simple = owner_mojmap.rsplit("/", 1)[-1]
    owner_inter = types.moj_to_inter.get(owner_mojmap)
    with open(path, "r", encoding="utf-8", errors="replace") as f:
        lines = f.read().splitlines()

    depth = None
    new_line = 0
    pending = None
    pending_line = 0
    for lineno, raw in enumerate(lines, start=1):
        if raw.startswith("@@"):
            depth = 0
            m = re.search(r"\+(\d+)", raw)
            new_line = int(m.group(1)) if m else 0
            continue
        if depth is None:
            continue
        if raw.startswith("\\"):
            continue
        if raw.startswith("-"):
            continue
        added = raw.startswith("+")
        text = raw[1:] if raw[:1] in "+ " else raw
        stripped = text.strip()

        if pending is not None:
            if added:
                pending = pending + " " + stripped
                joined = pending.strip()
                if joined.count("(") > 0 and joined.count("(") == joined.count(")"):
                    stripped = joined
                    pending = None
                elif joined.endswith(";") and "(" not in joined:
                    stripped = joined
                    pending = None
                else:
                    stripped = ""
            else:
                pending = None
                stripped = ""

        if added and depth == 0 and stripped and not stripped.startswith(("*", "/*", "//", "@")):
            if (stripped.count("(") > stripped.count(")") and not stripped.endswith(";")
                    and ("public" in stripped or "private" in stripped or "protected" in stripped)
                    and pending is None and "=" not in stripped):
                pending = stripped
                stripped = ""
            elif TYPE_CLASS_RE.match(stripped):
                stats["type_decls"] += 1
            elif CTOR_RE.match(stripped) and CTOR_RE.match(stripped).group("name") == simple:
                m = CTOR_RE.match(stripped)
                params, ok = parse_params(m.group("params"), types)
                if ok:
                    desc = "(" + "".join(params) + ")V"
                    rows.append((owner_mojmap, owner_inter, "<init>", desc, m.group("mods").strip(),
                                 "method", rel, lineno))
                else:
                    stats["unresolved"] += 1
            elif METHOD_RE.match(stripped):
                m = METHOD_RE.match(stripped)
                first = stripped.split(None, 1)[0]
                if first in STATEMENT_KEYWORDS:
                    pass
                else:
                    params, ok = parse_params(m.group("params"), types)
                    ret, rok = types.descriptor(m.group("ret"))
                    if ok and rok:
                        desc = "(" + "".join(params) + ")" + ret
                        rows.append((owner_mojmap, owner_inter, m.group("name"), desc,
                                     m.group("mods").strip(), "method", rel, lineno))
                    else:
                        stats["unresolved"] += 1
            elif FIELD_RE.match(stripped):
                m = FIELD_RE.match(stripped)
                desc, ok = types.descriptor(m.group("type"))
                if ok:
                    rows.append((owner_mojmap, owner_inter, m.group("name"), desc,
                                 m.group("mods").strip(), "field", rel, lineno))
                else:
                    stats["unresolved"] += 1
        elif added and stripped and depth >= 1:
            if (METHOD_RE.match(stripped) or FIELD_RE.match(stripped)) and not stripped.startswith(
                    ("if", "for", "while", "return", "throw", "new", "else")):
                stats["nested_or_body"] += 1

        code = strip_noise(text)
        depth += code.count("{") - code.count("}")
        new_line += 1


def visibility(mods):
    m = mods.split()
    if "public" in m:
        return "public"
    if "protected" in m:
        return "protected"
    if "private" in m:
        return "private"
    return "package"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--patches", required=True)
    ap.add_argument("--mapping", default=os.path.join(ROOT, "libs", "maps", "mojmap-intermediary-a577a487.tiny"))
    ap.add_argument("--mc-version", required=True)
    ap.add_argument("--loader", required=True)
    ap.add_argument("--loader-version", required=True)
    ap.add_argument("--out", required=True)
    args = ap.parse_args()

    moj_to_inter = read_tiny_class_map(args.mapping)
    types = Types(moj_to_inter)
    rows = []
    stats = collections.Counter()
    files = 0
    for d, _, fs in os.walk(os.path.join(args.patches, "minecraft")):
        for fn in sorted(fs):
            if not fn.endswith(".java.patch"):
                continue
            full = os.path.join(d, fn)
            rel = "minecraft/" + os.path.relpath(full, os.path.join(args.patches, "minecraft")).replace(os.sep, "/")
            files += 1
            scan_patch(full, rel, types, rows, stats)

    rows.sort()
    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    with open(args.out, "w", encoding="utf-8", newline="\n") as f:
        f.write("# unimute patched-members-from-patches v1（声明级近似，不是字节码差集）\n")
        f.write("# columns: mc_version\\tloader\\tloader_version\\towner\\towner_mojmap\\tname\\tdescriptor\\tmods\\tvisibility\\tkind\\tpatch_file\\tpatch_line\n")
        for owner_mojmap, owner_inter, name, desc, mods, kind, rel, lineno in rows:
            f.write("\t".join([args.mc_version, args.loader, args.loader_version,
                               owner_inter or "-", owner_mojmap, name, desc, mods,
                               visibility(mods), kind, rel, str(lineno)]) + "\n")

    print("patches=%d files=%d declarations=%d unresolved=%d nested_or_body=%d type_decls=%d"
          % (files, files, len(rows), stats["unresolved"], stats["nested_or_body"], stats["type_decls"]))
    print("owner resolved: %d / %d" % (sum(1 for r in rows if r[1]), len(rows)))
    print("wrote " + args.out)


if __name__ == "__main__":
    main()
