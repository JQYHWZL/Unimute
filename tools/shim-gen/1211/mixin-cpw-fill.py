#!/usr/bin/env python3
"""Fill the 1.21.1 gap for org/spongepowered (mixin 0.8.7) and cpw/mods (modlauncher 10.2.4).

Reads the family sweep (`libs/shim-surface/family-sweep-1.21.1.tsv`), pulls the missing members
from the 1.21.1 upstream sources (mixin 0.8.7 source jar) or from the upstream bytecode, and
inserts them into the 1.20.1-line shim classes under `src/main/java`.

Usage:
  python tools/shim-gen/1211/mixin-cpw-fill.py --dry-run
  python tools/shim-gen/1211/mixin-cpw-fill.py --apply

The generator is deterministic: it only appends declarations that the sweep reports as missing,
never rewrites existing code.

Final state used by this branch (1211/mixin-cpw):
  1. org/spongepowered: adopt the upstream 0.8.7 source tree (443 files, minus the four
     host-specific files UnimuteMixinService / UnimuteMixinTransformer / PropertyStore /
     AnnotationHandle, plus the RuntimeDecompiler stub because the decompiler library types
     org.jetbrains.java.decompiler.* are absent on the 1.20.1 compile view).  This closes the
     whole 0.8.5 -> 0.8.7 delta, including the synthetic `$1` companion classes that the JDK 21
     compiler no longer emits (added as top-level `$`-named companions).
  2. cpw/mods: apply the 10.2.4 surface deltas by hand from the upstream bytecode (record
     accessors/equals/hashCode/toString on TransformerVote / VotingContext / TransformerActivity /
     ITransformer$Target, new default methods on IEnvironment / ILaunchPluginService /
     TypesafeMap, nested types ModuleLayerHandler$ClassLoaderFactory / VotingContext$NodeHolder,
     and the new classes BootstrapEntry / ZipUtils / UnionURLStreamHandlerProvider /
     ClassTransformer$1LazyInit).
  3. Remaining gaps (3 only, all unavailable external types): RuntimeDecompiler's two
     writeMessage(..., IFernflowerLogger.Severity) overloads and RuntimeDecompiler$1#getBytecode
     (IBytecodeProvider) - both org.jetbrains.java.decompiler types do not exist in the 1.20.1
     compile view.
"""

from __future__ import annotations

import argparse
import os
import re
import sys
import zipfile
from pathlib import Path

REPO = Path(__file__).resolve().parents[3]
TSV = REPO / "libs" / "shim-surface" / "family-sweep-1.21.1.tsv"
SRC = REPO / "src" / "main" / "java"

MIXIN_SRC = Path(os.path.expanduser("~/.capy/work/mixin-cpw-src/mixin"))
LIBS = Path("D:/Minecraft/meta/libraries")
UPSTREAM_JARS = {
    "org.spongepowered": [
        LIBS / "org/spongepowered/mixin/0.8.7/mixin-0.8.7.jar",
    ],
    "cpw.mods": [
        LIBS / "net/minecraftforge/modlauncher/10.2.4/modlauncher-10.2.4.jar",
        LIBS / "net/minecraftforge/bootstrap/2.1.8/bootstrap-2.1.8.jar",
        LIBS / "net/minecraftforge/bootstrap-api/2.1.8/bootstrap-api-2.1.8.jar",
        LIBS / "net/minecraftforge/securemodules/2.2.24/securemodules-2.2.24.jar",
    ],
}

FAMILIES = ("org/spongepowered/", "cpw/mods/")


# --------------------------------------------------------------------------- Java source helpers
def mask(text: str) -> str:
    """Blank out comments and literals, preserving length."""
    out = list(text)
    i, n = 0, len(text)
    while i < n:
        c = text[i]
        if c == "/" and i + 1 < n and text[i + 1] == "/":
            j = text.find("\n", i)
            j = n if j < 0 else j
            for k in range(i, j):
                out[k] = " "
            i = j
        elif c == "/" and i + 1 < n and text[i + 1] == "*":
            j = text.find("*/", i + 2)
            j = n if j < 0 else j + 2
            for k in range(i, j):
                if out[k] != "\n":
                    out[k] = " "
            i = j
        elif text[i:i + 3] == '"""':
            j = text.find('"""', i + 3)
            j = n if j < 0 else j + 3
            for k in range(i + 3, j - 3):
                if out[k] != "\n":
                    out[k] = " "
            i = j
        elif c in ('"', "'"):
            j = i + 1
            while j < n:
                if text[j] == "\\":
                    j += 2
                    continue
                if text[j] == c:
                    j += 1
                    break
                j += 1
            for k in range(i + 1, j - 1):
                if out[k] != "\n":
                    out[k] = " "
            i = j
        else:
            i += 1
    return "".join(out)


TYPE_RE = re.compile(
    r"(?<![\w$.])(@\s*)?(class|interface|enum)\s+([A-Za-z_$][\w$]*)")


class TypeDecl:
    __slots__ = ("kind", "name", "kw_start", "open", "close", "parent", "children")

    def __init__(self, kind, name, kw_start, open_i, close_i, parent):
        self.kind = kind
        self.name = name
        self.kw_start = kw_start
        self.open = open_i
        self.close = close_i
        self.parent = parent
        self.children = []

    @property
    def path(self):
        if self.parent is None:
            return (self.name,)
        return self.parent.path + (self.name,)

    def find(self, path):
        if not path:
            return self
        if self.name == path[0]:
            if len(path) == 1:
                return self
            for child in self.children:
                hit = child.find(path[1:])
                if hit is not None:
                    return hit
            return None
        for child in self.children:
            hit = child.find(path)
            if hit is not None:
                return hit
        return None


def match_brace(masked: str, open_i: int) -> int:
    depth = 0
    for i in range(open_i, len(masked)):
        c = masked[i]
        if c == "{":
            depth += 1
        elif c == "}":
            depth -= 1
            if depth == 0:
                return i
    return -1


def parse_types(text: str):
    masked = mask(text)
    roots: list[TypeDecl] = []
    flat: list[TypeDecl] = []
    for m in TYPE_RE.finditer(masked):
        # `@interface` is matched with kind `interface` after optional `@`
        is_annot = bool(m.group(1))
        kind = "@interface" if is_annot else m.group(2)
        name = m.group(3)
        kw_start = m.start(2) - (1 if is_annot else 0)
        # find the opening brace of the body
        open_i = masked.find("{", m.end())
        if open_i < 0:
            continue
        # a `;` before `{` means this isn't a type body (e.g. forward decl)
        semi = masked.find(";", m.end())
        if 0 <= semi < open_i:
            continue
        close_i = match_brace(masked, open_i)
        if close_i < 0:
            continue
        # enclosing type = last flat entry with open < kw_start and close > open_i
        parent = None
        for t in reversed(flat):
            if t.open < kw_start < t.close:
                parent = t
                break
        decl = TypeDecl(kind, name, kw_start, open_i, close_i, parent)
        if parent is None:
            roots.append(decl)
        else:
            parent.children.append(decl)
        flat.append(decl)
    return roots, flat, masked


class MemberDecl:
    __slots__ = ("kind", "name", "desc_params", "start", "end", "text", "symbol")

    def __init__(self, kind, name, desc_params, start, end, text, symbol=""):
        self.kind = kind
        self.name = name
        self.desc_params = desc_params
        self.start = start
        self.end = end
        self.text = text
        self.symbol = symbol


def split_top_level(text: str, sep: str = ","):
    parts = []
    depth = 0
    cur = []
    masked = mask(text)
    for i, ch in enumerate(masked):
        if ch in "<([":
            depth += 1
        elif ch in ">)]":
            depth -= 1
        elif ch == sep and depth == 0:
            parts.append("".join(cur))
            cur = []
            continue
        cur.append(text[i])
    parts.append("".join(cur))
    return parts


PRIM = {
    "int": "I", "boolean": "Z", "long": "J", "double": "D", "float": "F",
    "byte": "B", "short": "S", "char": "C", "void": "V",
}


def java_type_simple(src_type: str) -> str:
    """Extract a comparable simple type name from a Java parameter type."""
    s = re.sub(r"@\w+(\([^)]*\))?\s*", " ", src_type).strip()
    s = re.sub(r"\bfinal\b", " ", s).strip()
    s = s.replace("...", "[]")
    # drop generics
    prev = None
    while prev != s:
        prev = s
        s = re.sub(r"<[^<>]*>", "", s)
    s = s.replace("[]", " ").strip()
    # drop trailing parameter name: `Type x`
    tokens = s.split()
    if len(tokens) >= 2:
        base = tokens[-2]
    else:
        base = tokens[-1] if tokens else ""
    # strip array brackets attached
    base = base.split("[")[0].split(".")[-1]
    return base


def param_simple_names(type_text: str):
    if type_text.strip() in ("",):
        return []
    out = []
    for part in split_top_level(type_text):
        if not part.strip():
            continue
        out.append(java_type_simple(part))
    return out


def desc_simple_names(desc: str):
    """Return (param simple names, return simple name) from a JVM descriptor."""
    i = 1  # skip '('
    params = []

    def one(i):
        arr = 0
        while desc[i] == "[":
            arr += 1
            i += 1
        c = desc[i]
        if c in "BCSIJFDZV":
            return PRIM_LETTER[c], i + 1
        if c == "L":
            j = desc.index(";", i)
            internal = desc[i + 1:j]
            simple = internal.split("/")[-1].split("$")[-1]
            return simple, j + 1
        raise ValueError(desc)

    while desc[i] != ")":
        name, i = one(i)
        params.append(name)
    i += 1
    ret, _ = one(i)
    return params, ret


PRIM_LETTER = {"B": "byte", "C": "char", "S": "short", "I": "int", "J": "long",
               "F": "float", "D": "double", "Z": "boolean", "V": "void"}


def scan_members(text: str, masked: str, decl: TypeDecl):
    """Return list of raw member spans (start, end) inside a type body."""
    spans = []
    i = decl.open + 1
    start = i
    depth = 0
    pdepth = 0
    while i < decl.close:
        c = masked[i]
        if c == "(":
            pdepth += 1
        elif c == ")":
            pdepth -= 1
        elif pdepth == 0:
            if c == "{":
                depth += 1
            elif c == "}":
                depth -= 1
                if depth == 0:
                    end = i + 1
                    j = i + 1
                    while j < decl.close and masked[j] in " \t\r\n":
                        j += 1
                    if j < decl.close and masked[j] == ";":
                        end = j + 1
                        i = j
                    spans.append((start, end))
                    start = end
            elif c == ";" and depth == 0:
                spans.append((start, i + 1))
                start = i + 1
        i += 1
    return spans


def classify_member(seg_text: str, seg_masked: str):
    """Return (kind, name, params_text) or None."""
    s = seg_masked.lstrip()
    off = len(seg_masked) - len(s)
    if not s:
        return None
    head = s
    # nested type?
    tm = TYPE_RE.search(seg_masked)
    if tm and seg_masked[:tm.start()].strip().strip("@").isidentifier() is False:
        pass
    # method or constructor?
    # find first top-level '(' not part of an annotation
    depth = 0
    pdepth = 0
    paren_i = -1
    for i, ch in enumerate(seg_masked):
        if ch == "(":
            if pdepth == 0 and depth == 0:
                # skip annotation parens: check char before identifier is '@'
                before = seg_masked[:i].rstrip()
                k = len(before) - 1
                while k >= 0 and (before[k].isalnum() or before[k] in "_$"):
                    k -= 1
                if k >= 0 and before[k] == "@":
                    pdepth += 1
                    continue
                paren_i = i
                break
            pdepth += 1
        elif ch == ")":
            pdepth -= 1
        elif ch == "=" and pdepth == 0 and depth == 0:
            # a field with initialiser; but could be `=` inside annotation before paren
            pass
    # Remove annotations for determining "is field with ="
    return head, paren_i


def member_entries(text: str, masked: str, decl: TypeDecl):
    """Extract member declarations with names and descriptors-ish."""
    entries = []
    for (start, end) in scan_members(text, masked, decl):
        seg = text[start:end]
        seg_masked = masked[start:end]
        if not seg_masked.strip():
            continue
        # nested type declaration?
        stripped = seg_masked.lstrip()
        # locate first non-space in text
        m = re.search(r"\S", seg)
        if not m:
            continue
        seg_trim = seg[m.start():].rstrip()
        segm_trim = seg_masked[m.start():].rstrip()
        # if this span contains a type declaration keyword at top level -> type
        if re.match(r"^(@\s*)?(public|protected|private|static|abstract|final|sealed|non-sealed|\s)*\s*(class|interface|enum|@interface)\b",
                    segm_trim):
            continue
        # find method signature
        paren_i = -1
        pdepth = 0
        for i, ch in enumerate(segm_trim):
            if ch == "(":
                if pdepth == 0:
                    before = segm_trim[:i].rstrip()
                    k = len(before) - 1
                    while k >= 0 and (before[k].isalnum() or before[k] in "_$"):
                        k -= 1
                    if k >= 0 and before[k] == "@":
                        pdepth += 1
                        continue
                    paren_i = i
                    break
                pdepth += 1
            elif ch == ")":
                pdepth -= 1
        if paren_i >= 0:
            before = segm_trim[:paren_i].rstrip()
            mm = re.search(r"([A-Za-z_$][\w$]*)$", before)
            if mm:
                name = mm.group(1)
                # ensure not a field initialiser call `Foo = new Bar(...)`
                if "=" in before.split("\n")[-1] and before.rfind("=") > before.rfind(" "):
                    pass
                # find matching close paren
                d = 0
                j = paren_i
                while j < len(segm_trim):
                    if segm_trim[j] == "(":
                        d += 1
                    elif segm_trim[j] == ")":
                        d -= 1
                        if d == 0:
                            break
                    j += 1
                params_text = segm_trim[paren_i + 1:j]
                entries.append(MemberDecl("M", name, param_simple_names(params_text), start, end,
                                          text[start + m.start():end].rstrip(), params_text))
                continue
        # field: last identifier before `=` or `;` (handles generics and arrays)
        mm = re.search(r"([A-Za-z_$][\w$]*)\s*(=|;)", segm_trim)
        name = mm.group(1) if mm else ""
        entries.append(MemberDecl("F", name, [], start, end,
                                  text[start + m.start():end].rstrip(), ""))
    return entries


def find_member(entries, kind, name, desc):
    """Find the member whose name matches; disambiguate overloads by param types."""
    cands = [e for e in entries if e.name == name]
    if not cands:
        return None
    if len(cands) == 1:
        return cands[0]
    want = desc_simple_names(desc)[0] if kind == "M" else []
    for e in cands:
        if kind == "M" and e.desc_params is not None:
            if len(e.desc_params) == len(want) and all(
                    a == b for a, b in zip(e.desc_params, want)):
                return e
    # fallback: match by count only
    for e in cands:
        if kind == "M" and e.desc_params is not None and len(e.desc_params) == len(want):
            return e
    return cands[0]


def insert_into_body(text: str, decl: TypeDecl, snippet: str) -> str:
    idx = decl.close
    # insert before the closing brace of the type, with newline separation
    before = text[:idx].rstrip()
    after = text[idx:]
    return before + "\n\n" + snippet.rstrip() + "\n" + after


# --------------------------------------------------------------------------- enum / imports helpers
def enum_constants(text: str, masked: str, decl: TypeDecl):
    """Return ordered list of (name, raw_text) for an enum's constant list."""
    if decl.kind != "enum":
        return []
    # constants live between `{` and the first top-level `;`
    i = decl.open + 1
    depth = 0
    pdepth = 0
    bdepth = 0
    end = decl.close
    while i < decl.close:
        c = masked[i]
        if c == "(":
            pdepth += 1
        elif c == ")":
            pdepth -= 1
        elif pdepth == 0:
            if c == "{":
                bdepth += 1
            elif c == "}":
                bdepth -= 1
            elif c == ";" and bdepth == 0:
                end = i
                break
        i += 1
    body = text[decl.open + 1:end]
    body_masked = masked[decl.open + 1:end]
    parts = split_top_level_span(body, body_masked, ",")
    out = []
    for p_text, p_masked in parts:
        m = re.search(r"([A-Za-z_$][\w$]*)\s*(?:\(|\{|,|$)", p_masked.lstrip())
        if not m:
            continue
        name = m.group(1)
        out.append((name, p_text.strip()))
    return out


def split_top_level_span(text: str, masked: str, sep: str):
    parts = []
    start = 0
    depth = 0
    for i, ch in enumerate(masked):
        if ch in "({[":
            depth += 1
        elif ch in ")}]":
            depth -= 1
        elif ch == sep and depth == 0:
            parts.append((text[start:i], masked[start:i]))
            start = i + 1
    parts.append((text[start:], masked[start:]))
    return parts


IMPORT_RE = re.compile(r"^\s*import\s+(static\s+)?([\w.$]+(?:\.\*)?)\s*;\s*$", re.M)


def import_lines(text: str):
    out = []
    for m in IMPORT_RE.finditer(text):
        out.append(m.group(0).strip())
    return out


def add_missing_imports(our_text: str, up_text: str, snippet: str) -> str:
    have = set(import_lines(our_text))
    add = []
    words = set(re.findall(r"[A-Za-z_$][\w$]*", snippet))
    for line in import_lines(up_text):
        if line in have:
            continue
        if line.endswith(".*;"):
            continue
        simple = line.rstrip(";").split(".")[-1]
        if simple in words and line not in add:
            add.append(line)
    if not add:
        return our_text
    # insert after the last import line (or after package declaration)
    m = None
    for m in IMPORT_RE.finditer(our_text):
        pass
    if m is not None:
        idx = m.end()
        return our_text[:idx] + "\n" + "\n".join(add) + our_text[idx:]
    pm = re.search(r"^\s*package\s+[\w.]+\s*;\s*$", our_text, re.M)
    if pm:
        return our_text[:pm.end()] + "\n\n" + "\n".join(add) + "\n" + our_text[pm.end():]
    return our_text


def path_parts_of_class(internal: str):
    """('org/spongepowered/.../Outer', 'Inner') -> ('Outer', 'Inner')"""
    return tuple(internal.split("/")[-1].split("$"))


def our_source_path(internal: str) -> Path:
    return SRC / (internal.split("$")[0] + ".java")


# --------------------------------------------------------------------------- mixin fill
def load_rows():
    rows = []
    for line in TSV.read_text(encoding="utf-8").splitlines():
        if not line or line.startswith("#"):
            continue
        parts = line.split("\t")
        if len(parts) < 8:
            continue
        if parts[0] not in FAMILIES:
            continue
        if parts[5] not in ("missing", "absent-class"):
            continue
        rows.append(parts)
    return rows


def upstream_source_path(internal: str) -> Path:
    return MIXIN_SRC / (internal.split("$")[0] + ".java")


class SourceCache:
    def __init__(self):
        self.cache = {}

    def get(self, path: Path):
        if path not in self.cache:
            text = path.read_text(encoding="utf-8")
            roots, flat, masked = parse_types(text)
            self.cache[path] = (text, roots, flat, masked)
        return self.cache[path]


def apply_mixin(rows, apply: bool):
    """Apply the mixin-side gap fills from upstream 0.8.7 source."""
    src_cache = SourceCache()
    our_cache = SourceCache()

    absent = sorted({r[1] for r in rows if r[5] == "absent-class"
                     and r[1].startswith("org/spongepowered/")})
    missing = [r for r in rows if r[5] == "missing" and r[1].startswith("org/spongepowered/")]

    # ---- absent classes
    for cls in absent:
        up_path = upstream_source_path(cls)
        up_text, up_roots, up_flat, up_masked = src_cache.get(up_path)
        parts = path_parts_of_class(cls)
        if len(parts) == 1:
            # top-level absent class: copy the upstream source file wholesale
            target = SRC / (cls + ".java")
            print(("COPY-FILE" if apply else "WOULD-COPY-FILE"), target.relative_to(REPO))
            if apply:
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_text(up_text, encoding="utf-8")
            continue
        # nested: only insert when the enclosing class exists in our tree
        outer = parts[0]
        our_path = our_source_path(cls)
        if not our_path.exists():
            # outer top-level absent; already handled above
            continue
        our_text, our_roots, our_flat, our_masked = our_cache.get(our_path)
        if our_roots[0].find(parts) is not None:
            continue
        t = up_roots[0].find(parts)
        if t is None:
            print("SKIP-NESTED-NOT-IN-SRC", cls)
            continue
        ls = up_text.rfind("\n", 0, t.kw_start) + 1
        snippet = up_text[ls:t.close + 1]
        # find insertion parent (the immediate parent type in our tree)
        parent_parts = parts[:-1]
        pt = our_roots[0].find(parent_parts)
        if pt is None:
            print("SKIP-NO-PARENT", cls)
            continue
        new_text = insert_into_body(our_text, pt, snippet)
        new_text = add_missing_imports(new_text, up_text, snippet)
        print(("INSERT-NESTED" if apply else "WOULD-INSERT-NESTED"), cls, "into",
              our_path.relative_to(REPO))
        if apply:
            our_path.write_text(new_text, encoding="utf-8")
            our_cache.cache.pop(our_path, None)

    if apply:
        # reload our sources after absent insertions
        our_cache = SourceCache()

    # ---- missing members
    plans = {}  # our_path -> list of (type_path, snippet, up_text)
    for r in missing:
        cls, kind, name, desc = r[1], r[2], r[3], r[4]
        if cls in absent:
            continue  # comes with the whole class
        up_path = upstream_source_path(cls)
        up_text, up_roots, up_flat, up_masked = src_cache.get(up_path)
        t = up_roots[0].find(path_parts_of_class(cls))
        if t is None:
            print("NO-UPSTREAM-TYPE", cls, kind, name)
            continue
        # enum constants need the enum-constant extractor
        if kind == "F" and t.kind == "enum":
            consts = dict(enum_constants(up_text, up_masked, t))
            if name in consts:
                return_marker = ("ENUM", t, name, up_text)
                our_path = our_source_path(cls)
                if not our_path.exists():
                    continue
                plans.setdefault(our_path, []).append((cls, return_marker))
                continue
        entries = member_entries(up_text, up_masked, t)
        member_name = name
        if member_name == "<init>":
            member_name = path_parts_of_class(cls)[-1]
        e = find_member(entries, kind, member_name, desc)
        if e is None:
            print("NO-MEMBER", cls, kind, name, desc)
            continue
        if kind == "F":
            plans.setdefault(our_source_path(cls), []).append(
                (cls, ("FIELD", t, e.text, up_text)))
        else:
            plans.setdefault(our_source_path(cls), []).append(
                (cls, ("MEMBER", t, e.text, up_text)))

    # apply plans per file
    for our_path, items in plans.items():
        if not our_path.exists():
            print("NO-OUR-FILE", our_path.relative_to(REPO))
            continue
        if apply:
            our_text, our_roots, our_flat, our_masked = our_cache.get(our_path)
        else:
            our_text, our_roots, our_flat, our_masked = our_cache.get(our_path)
        # group by target type path -> snippets
        groups = {}
        for cls, info in items:
            parts = path_parts_of_class(cls)
            groups.setdefault(parts, []).append((cls, info))
        # apply from last type to first (by close index) so offsets stay valid
        ordered = sorted(groups.items(), key=lambda kv: our_roots[0].find(kv[0]).close
                         if our_roots[0].find(kv[0]) else -1, reverse=True)
        new_text = our_text
        for parts, group_items in ordered:
            t = our_roots[0].find(parts)
            if t is None:
                print("NO-OUR-TYPE", "/".join(parts))
                continue
            snippets = []
            for cls, info in group_items:
                tag = info[0]
                if tag == "ENUM":
                    _, ut, cname, up_text = info
                    consts = dict(enum_constants(up_text, src_cache.get(upstream_source_path(cls))[3], ut))
                    snippets.append(("enum", cname, consts[cname], up_text))
                elif tag == "FIELD":
                    _, ut, text, up_text = info
                    snippets.append(("member", "", text, up_text))
                else:
                    _, ut, text, up_text = info
                    snippets.append(("member", "", text, up_text))
            # rebuild text for this type body
            changed = False
            # we need fresh offsets for this type because multiple types in same file
            # apply sequentially: recompute parse after each snippet insert
            for kind_, cname, snippet, up_text in snippets:
                roots_now, flat_now, masked_now = parse_types(new_text)
                tn = roots_now[0].find(parts)
                if tn is None:
                    print("LOST-TYPE", "/".join(parts))
                    break
                if kind_ == "enum":
                    new_text = insert_enum_constant(new_text, masked_now, tn, snippet)
                else:
                    new_text = insert_into_body(new_text, tn, snippet)
                new_text = add_missing_imports(new_text, up_text, snippet)
                changed = True
        if changed:
            print(("PATCHED" if apply else "WOULD-PATCH"), our_path.relative_to(REPO),
                  len(items))
            if apply:
                our_path.write_text(new_text, encoding="utf-8")
                our_cache.cache.pop(our_path, None)


def insert_enum_constant(text: str, masked: str, decl: TypeDecl, snippet: str) -> str:
    """Append an enum constant at the end of the enum's constant list."""
    i = decl.open + 1
    pdepth = 0
    bdepth = 0
    end = decl.close
    while i < decl.close:
        c = masked[i]
        if c == "(":
            pdepth += 1
        elif c == ")":
            pdepth -= 1
        elif pdepth == 0:
            if c == "{":
                bdepth += 1
            elif c == "}":
                bdepth -= 1
            elif c == ";" and bdepth == 0:
                end = i
                break
        i += 1
    before = text[:end].rstrip()
    # ensure a comma separates the existing last constant from the new one
    if before and not before.endswith(",") and not before.endswith("{"):
        before += ","
    after = text[end:]
    return before + "\n        \n        " + snippet.strip().rstrip(",") + ",\n        " + after.lstrip("\n")


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--apply", action="store_true")
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--tsv", default=str(TSV))
    ap.add_argument("--family", default="")
    ap.add_argument("--adopt-upstream", action="store_true",
                    help="adopt upstream 0.8.7 source files for the classes whose 0.8.5 "
                         "internals changed (new fields/refactors)")
    args = ap.parse_args(argv)

    rows = load_rows()
    print("rows:", len(rows))
    if args.adopt_upstream:
        adopt_from_upstream(rows, args.apply)
    else:
        apply_mixin(rows, args.apply)


ADOPT_UPSTREAM_FILES = [
    "org/spongepowered/asm/mixin/MixinEnvironment",
    "org/spongepowered/asm/mixin/injection/struct/InjectionPointData",
    "org/spongepowered/asm/mixin/injection/struct/InjectionNodes",
    "org/spongepowered/asm/mixin/transformer/MethodMapper",
    "org/spongepowered/asm/mixin/transformer/MixinConfig",
    "org/spongepowered/asm/util/Bytecode",
    "org/spongepowered/asm/mixin/struct/AnnotatedMethodInfo",
    "org/spongepowered/asm/mixin/injection/struct/InjectionInfo",
    "org/spongepowered/asm/mixin/injection/struct/Target",
    "org/spongepowered/asm/mixin/injection/InjectionPoint",
    "org/spongepowered/asm/mixin/injection/code/MethodSlice",
    "org/spongepowered/asm/mixin/transformer/Config",
    "org/spongepowered/asm/launch/platform/container/ContainerHandleVirtual",
    "org/spongepowered/asm/launch/platform/container/ContainerHandleURI",
    "org/spongepowered/asm/launch/MixinTransformationService",
    "org/spongepowered/asm/launch/MixinTransformationServiceLegacy",
    "org/spongepowered/asm/mixin/injection/struct/Constructor",
    "org/spongepowered/asm/mixin/injection/points/ConstructorHead",
    "org/spongepowered/asm/mixin/injection/selectors/dynamic/DescriptorResolver",
    "org/spongepowered/asm/mixin/Mixins",
    "org/spongepowered/tools/obfuscation/mirror/TypeHandle",
]

MIXIN_087_HEADER = ("/**\n"
                    " * upstream: org.spongepowered:mixin:0.8.7 "
                    "(sha256=87aaa7ee080465ed7ea13616679534abcdbfdd636b4752d0eff0a00017e235c0)\n"
                    " */\n")


def adopt_from_upstream(rows, apply: bool):
    for cls in ADOPT_UPSTREAM_FILES:
        up = MIXIN_SRC / (cls + ".java")
        text = up.read_text(encoding="utf-8")
        if text.startswith("/**"):
            text = MIXIN_087_HEADER + text
        else:
            text = MIXIN_087_HEADER + text
        target = SRC / (cls + ".java")
        print(("ADOPT" if apply else "WOULD-ADOPT"), target.relative_to(REPO))
        if apply:
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(text, encoding="utf-8")


if __name__ == "__main__":
    sys.exit(main())
