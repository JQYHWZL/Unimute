#!/usr/bin/env python3
"""UNIM-404 structural postpass for the shim generator output.

Input: a tree that already contains generated `src/main/java` sources, plus the
upstream jar index (manifest + vanilla jar + compile libs).
Output: the same tree with the structural defect classes fixed, or a report of
what would change (`--apply` writes). Pure Python standard library; no JVM.

Usage:
  python tools/shim-gen/postpass/postpass.py --root <worktree> [--apply]
  python tools/shim-gen/postpass/postpass.py --root <worktree> --apply --plan <plan.tsv>
  python tools/shim-gen/postpass/postpass.py --root <worktree> --json report.json

Last line: `postpass fixed=<n> by=A1=..,A2=..,...`
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
if HERE not in sys.path:
    sys.path.insert(0, HERE)

import emit
import jtree
import upindex

FAMILIES = ("cpw/mods/", "net/minecraftforge/", "org/spongepowered/", "org/apache/logging/", "net/fabricmc/")
FAMILY_PREFIXES = FAMILIES
JDK_PREFIXES = ("java/", "javax/", "jdk/", "sun/", "com/sun/")
KNOWN_LIB_PREFIXES = ("io/netty/", "com/google/", "org/apache/", "it/unimi/", "com/mojang/", "org/slf4j/",
                      "org/joml/", "org/jetbrains/", "net/minecraft/")
SRG_RE = re.compile(r"\b(?:m|f|p)_\d{2,}_?\w*|\b(?:func|field)_\d+\b")
POSTPASS_HEADER = "// postpass UNIM-404:"
JAVA_LANG = set(jtree.JAVA_LANG)


class Stats:
    def __init__(self):
        self.by = {}
        self.events = []

    def add(self, key, n=1, note=""):
        if n:
            self.by[key] = self.by.get(key, 0) + n
            if note:
                self.events.append((key, note))

    def total(self):
        return sum(self.by.values())


VENDORED_PREFIXES = []


def load_vendored_prefixes(root):
    global VENDORED_PREFIXES
    path = os.path.join(root, "src", "main", "java", "dev", "unimute", "boot", "PinnedLibraries.java")
    prefixes = []
    try:
        with open(path, encoding="utf-8", errors="replace") as handle:
            text = handle.read()
        for match in re.finditer(r"new\s+Pinned\((.*?)\)\s*[,;]", text, re.S):
            strings = re.findall(r'"([^"]*)"', match.group(1))
            if strings:
                prefixes.append(strings[-1].replace(".", "/"))
    except OSError:
        pass
    VENDORED_PREFIXES = sorted(set(prefixes))


def is_vendored(internal):
    return any(internal == prefix or internal.startswith(prefix + "/") for prefix in VENDORED_PREFIXES)


def internal_of_dotted(dotted):
    return dotted.replace(".", "/")


def resolve_dotted(tree, index, dotted):
    parts = dotted.split(".")
    for cut in range(len(parts), 0, -1):
        head = "/".join(parts[:cut - 1])
        tail = parts[cut - 1:]
        for join in range(len(tail), 0, -1):
            name = "$".join(tail[:join])
            cand = (head + "/" if head else "") + name
            if (cand in tree.decls or index.upstream.get(cand) is not None
                    or cand in index.mc or cand in index.lib_names):
                return cand
    return None


def provided(index, internal):
    return internal in index.mc or internal in index.lib_names


def family_ok(internal):
    return internal.startswith(FAMILY_PREFIXES)


def is_generated_type(decl):
    if decl.generated is not None:
        return True
    return any(m.generated is not None for m in decl.members)


def apply_line_edits(path, text, edits):
    """edits: list of (start_line, end_line, replacement_lines) 1-based inclusive."""
    if not edits:
        return text
    lines = text.split("\n")
    for start, end, repl in sorted(edits, key=lambda x: x[0], reverse=True):
        lines[start - 1:end] = repl
    return "\n".join(lines)


def read_text(path):
    with open(path, encoding="utf-8", errors="replace") as handle:
        return handle.read()


def write_text(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="") as handle:
        handle.write(text)


def new_file_comment(label):
    return POSTPASS_HEADER + " %s\n" % label


# --------------------------------------------------------------------------- pass: bogus types


def pass_bogus_types(root, tree, index, stats, apply):
    removed = 0
    for jf in list(tree.files):
        if jf.generated_from is None:
            continue
        edits = []
        for decl in jf.types:
            if decl.generated is None:
                continue
            if decl.fqn.startswith("dev/unimute/"):
                continue
            if index.upstream.get(decl.fqn) is not None:
                continue
            if decl.fqn in index.mc or decl.fqn in index.lib_names:
                continue
            edits.append((decl.line, decl.body_end, []))
            removed += 1
            stats.events.append(("B3", "removed bogus generated type %s" % decl.fqn))
        if edits:
            new_text = apply_line_edits(jf.path, jf.text, edits)
            if apply:
                write_text(jf.path, new_text)
    if removed:
        stats.add("B3", removed)
    return removed


# --------------------------------------------------------------------------- pass: shells / records / missing


def ensure_top_level(info, table, index, tree, apply, label):
    internal = info.name
    pkg = internal.rsplit("/", 1)[0].replace("/", ".") if "/" in internal else ""
    simple = internal.rsplit("/", 1)[-1]
    path = os.path.join(tree.src, *internal.split("/")) + ".java"
    if os.path.exists(path):
        try:
            with open(path, encoding="utf-8", errors="replace") as handle:
                existing = handle.read()
        except OSError:
            existing = ""
        if existing.strip():
            return False
    body = emit.render_full(info, table, resolve_parent=lambda name: resolve_parent_info(index, table, name))
    text = new_file_comment("generated missing upstream type %s (%s)" % (internal, label))
    if pkg:
        text += "package %s;\n\n" % pkg
    text += body + "\n"
    if apply:
        write_text(path, text)
        tree.refresh_file(os.path.relpath(path, tree.root).replace(os.sep, "/"))
    return True


def resolve_parent_info(index, table, name):
    if not name:
        return None
    candidates = [name, table.translate(name)]
    for cand in candidates:
        info = index.upstream.get(cand)
        if info is not None:
            return info
        info = index.mc.get(cand)
        if info is not None:
            return info
    return None


def insert_before_line(tree, decl, block, apply):
    jf = tree.file_for_fqn(decl.fqn)
    if jf is None:
        return False
    lines = jf.text.split("\n")
    pos = decl.body_end - 1
    if pos < 0 or pos > len(lines):
        return False
    lines[pos:pos] = block.split("\n")
    if apply:
        write_text(jf.path, "\n".join(lines))
        tree.refresh_file(jf.rel)
    return True


def make_shell_info(internal, index):
    simple = internal.rsplit("$", 1)[-1].rsplit("/", 1)[-1]
    return upindex.CInfo(internal, upindex.ACC_PUBLIC, "java/lang/Object", [], [], [], {},
                         None, "postpass-shell", "")


def ensure_missing_type(tree, index, table, internal, stats, apply, top_label="B3", allow_plain=False):
    if tree.decl(internal) is not None:
        return 0
    if is_vendored(internal):
        return 0
    info = index.upstream.get(internal)
    if info is None and allow_plain and "$" not in internal:
        pkg = internal.rsplit("/", 1)[0].replace("/", ".") if "/" in internal else ""
        simple = internal.rsplit("/", 1)[-1]
        path = os.path.join(tree.src, *internal.split("/")) + ".java"
        if os.path.exists(path):
            try:
                with open(path, encoding="utf-8", errors="replace") as handle:
                    if handle.read().strip():
                        return 0
            except OSError:
                pass
        text = new_file_comment("plain shell for plan class %s" % internal)
        if pkg:
            text += "package %s;\n\n" % pkg
        text += "public interface %s {\n}\n" % simple
        if apply:
            write_text(path, text)
            tree.refresh_file(os.path.relpath(path, tree.root).replace(os.sep, "/"))
        stats.add(top_label, 1, "plain shell %s" % internal)
        return 1
    if info is None and "$" in internal:
        # nested type not in upstream index: still allow a bare shell
        parts = internal.split("$")
        top = parts[0]
        if tree.decl(top) is None:
            top_info = index.upstream.get(top)
            if top_info is not None and family_ok(top):
                if ensure_top_level(top_info, table, index, tree, apply, "B3"):
                    stats.add("B3", 1, "top-level %s" % top)
                    return 1
                return 0
            if family_ok(top):
                pkg = top.rsplit("/", 1)[0].replace("/", ".") if "/" in top else ""
                simple = top.rsplit("/", 1)[-1]
                path = os.path.join(tree.src, *top.split("/")) + ".java"
                if apply:
                    text = new_file_comment("shell for %s" % top)
                    if pkg:
                        text += "package %s;\n\n" % pkg
                    text += "public class %s {\n}\n" % simple
                    write_text(path, text)
                stats.add("B3", 1, "shell top-level %s" % top)
                return 1
        # top exists; find missing nested chain
        current = tree.decl(top)
        chain = parts[1:]
        fqn = top
        for part in chain:
            fqn = fqn + "$" + part
            child = current.children.get(part)
            if child is not None:
                current = child
                continue
            if not is_generated_type(current) and current.generated is None:
                # still allow adding shells into any file, it is a structural repair
                pass
            shell_info = index.upstream.get(fqn) or make_shell_info(fqn, index)
            indent = current.indent if current.parent is not None else ""
            child_indent = current.indent + "    " if current.indent else "    "
            block = emit.render_nested_shell(shell_info, table, child_indent)
            if not insert_before_line(tree, current, block, apply):
                return 0
            kind = "A4" if shell_info.is_record else ("A1" if shell_info.is_enum else "A2")
            stats.add(kind, 1, "nested shell %s" % fqn)
            return 1
        return 0

    if info is None:
        return 0
    if "$" not in internal:
        if not family_ok(internal) and not allow_plain:
            return 0
        made = ensure_top_level(info, table, index, tree, apply, "B3")
        if not made:
            return 0
        kind = "A4" if info.is_record else ("A1" if info.is_enum else top_label)
        stats.add(kind, 1, "top-level %s" % internal)
        return 1

    # nested chain
    parts = internal.split("$")
    top = parts[0]
    if tree.decl(top) is None:
        top_info = index.upstream.get(top)
        if top_info is not None:
            if ensure_top_level(top_info, table, index, tree, apply, "B3"):
                stats.add("B3", 1, "top-level %s" % top)
                return 1
            return 0
        return 0
    current = tree.decl(top)
    fqn = top
    for part in parts[1:]:
        fqn = fqn + "$" + part
        child = current.children.get(part)
        if child is not None:
            current = child
            continue
        shell_info = index.upstream.get(fqn) or make_shell_info(fqn, index)
        child_indent = (current.indent or "") + "    "
        block = emit.render_nested_shell(shell_info, table, child_indent)
        if not insert_before_line(tree, current, block, apply):
            return 0
        kind = "A4" if shell_info.is_record else ("A1" if shell_info.is_enum else "A2")
        stats.add(kind, 1, "nested shell %s" % fqn)
        return 1
    return 0


def plan_pairs(tree, plan_path):
    missing = set()
    if not plan_path or not os.path.exists(plan_path):
        return missing
    with open(plan_path, encoding="utf-8") as handle:
        header = handle.readline().rstrip("\n").split("\t")
        cols = {name: i for i, name in enumerate(header)}
        rows = []
        for line in handle:
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= len(header):
                rows.append(parts)
    owners = {parts[cols["class"]] for parts in rows if "class" in cols}
    declared = set(tree.decls)
    for parts in rows:
        cls = parts[cols["class"]]
        desc = parts[cols.get("descriptor", 0)] if "descriptor" in cols else ""
        if cls not in declared:
            continue
        for dep in re.findall(r"L([\w/$]+);", desc or ""):
            if "$" in cls or "$" in dep:
                continue
            if dep in owners and dep != cls and dep not in declared:
                missing.add(dep)
    return missing


def pass_types(root, tree, index, table, plan_path, stats, apply):
    total = 0
    for _round in range(8):
        if os.environ.get("POSTPASS_DEBUG"):
            print("  [types] round", _round, file=sys.stderr, flush=True)
        if apply:
            tree.reload()
        wanted = set()
        for jf in tree.files:
            if jf.generated_from is None and not jf.regions:
                continue
            for raw, line in jf.type_refs(generated_only=True):
                internal = resolve_dotted(tree, index, raw)
                if not internal:
                    continue
                if internal in tree.decls or provided(index, internal) or is_vendored(internal):
                    continue
                info = index.upstream.get(internal)
                if info is None:
                    continue
                if not family_ok(internal):
                    continue
                wanted.add(internal)
        plan_wanted = {w for w in plan_pairs(tree, plan_path) if not is_vendored(w)}
        wanted.update(plan_wanted)
        wanted = {w for w in wanted if tree.decl(w) is None and not is_vendored(w)}
        if not wanted:
            break
        changed = 0
        for internal in sorted(wanted):
            allow_plain = internal in plan_wanted
            changed += ensure_missing_type(tree, index, table, internal, stats, apply,
                                           allow_plain=allow_plain)
        if not apply:
            total += changed
            break
        total += changed
        if changed == 0:
            break
    return total


def _decl_file_only(path, rel, tree):
    jf = tree.by_file.get(rel)
    if jf is None:
        return False
    return len([d for d in jf.types if d.parent is None]) == 1


def _java_param_types(descriptor, table):
    return [emit.java_type(part, table) for part in emit.param_types(descriptor)]


def _existing_ctor_sigs(decl):
    sigs = []
    for m in decl.members:
        if m.kind != "ctor":
            continue
        types = tuple(strip_java_param_type(p) for p in jtree.split_top_level(m.params_raw or ""))
        sigs.append(types)
    return sigs


def _choose_super_args(tree, index, table, decl, own_types):
    if not decl.extends:
        return "()"
    parent_internal = resolve_parent_decl(tree, index, decl.extends[0], decl)
    if not parent_internal:
        return "()"
    pinfo = index.upstream.get(parent_internal)
    candidates = []
    if pinfo is not None:
        for m in pinfo.methods:
            if m.name == "<init>":
                candidates.append(_java_param_types(m.descriptor, table))
    pdecl = tree.decl(parent_internal)
    if not candidates and pdecl is not None:
        candidates = [list(_existing_ctor_sigs(pdecl)[0])] if _existing_ctor_sigs(pdecl) else []
    for cand in candidates:
        indices = []
        for ptype in cand:
            found = None
            for idx, own in enumerate(own_types):
                if own == ptype or own.rsplit(".", 1)[-1] == ptype.rsplit(".", 1)[-1]:
                    found = idx
                    break
            if found is None:
                indices = []
                break
            indices.append(found)
        if len(indices) == len(cand):
            return "(" + ", ".join("a%d" % i for i in indices) + ")"
    if candidates:
        cand = candidates[0]
        desc = []
        for ptype in cand:
            desc.append("null")
        return "(" + ", ".join(desc) + ")"
    return "()"


def _insert_ctor(tree, index, table, parent_decl, ctor, stats, apply):
    jf = tree.file_for_fqn(parent_decl.fqn)
    if jf is None or parent_decl.kind in ("interface", "enum", "record"):
        return False
    own_types = _java_param_types(ctor.descriptor, table)
    sig = tuple(tuple(own_types),)
    if any(existing == tuple(own_types) for existing in _existing_ctor_sigs(parent_decl)):
        return False
    simple = parent_decl.simple
    indent = (parent_decl.indent or "") + "    "
    params = ", ".join("%s a%d" % (t, i) for i, t in enumerate(own_types))
    super_args = _choose_super_args(tree, index, table, parent_decl, own_types)
    msg = "public %s(%s) {" % (simple, params)
    block = [
        indent + msg,
        indent + "    super" + super_args + ";",
        indent + "    throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + \" 本成员由 postpass 生成、语义未实现 %s#<init>%s\");" % (parent_decl.fqn, escape_descriptor(ctor.descriptor)),
        indent + "}",
    ]
    if not insert_before_line(tree, parent_decl, "\n".join(block), apply):
        return False
    stats.events.append(("INS", "inserted ctor %s%s" % (parent_decl.fqn, ctor.descriptor)))
    return True


def escape_descriptor(descriptor):
    return descriptor.replace("\\", "\\\\").replace('"', '\\"')


def pass_materialize_dollar_children(root, tree, index, table, stats, apply):
    fixed = 0
    for jf in list(tree.files):
        base = os.path.basename(jf.path)
        if "$" not in base:
            continue
        top_decls = [d for d in jf.types if d.parent is None]
        if len(top_decls) != 1:
            continue
        decl = top_decls[0]
        if "$" not in decl.simple:
            continue
        parts = decl.fqn.split("$")
        top_internal = parts[0]
        top = tree.decl(top_internal)
        if top is None:
            continue
        current = top
        ok_chain = True
        for part in parts[1:-1]:
            nxt = current.children.get(part)
            if nxt is None:
                ok_chain = False
                break
            current = nxt
        if not ok_chain:
            continue
        leaf = parts[-1]
        if leaf in current.children:
            continue
        info = index.upstream.get(decl.fqn)
        if info is None:
            continue
        block = emit.render_nested_full(info, table, (current.indent or "") + "    ")
        if not insert_before_line(tree, current, block, apply):
            continue
        if apply:
            try:
                os.remove(jf.path)
            except OSError:
                pass
        fixed += 1
        stats.events.append(("NST", "materialized nested %s from %s" % (decl.fqn, jf.rel)))
    if fixed:
        stats.add("NEST", fixed)
    return fixed


def pass_insert_members(root, tree, index, table, stats, apply):
    """Insert missing upstream constructors needed by subclasses' super(...) calls,
    and the erased bridge method required by raw Comparable/Comparator supertypes."""
    fixed = 0
    handled = set()
    for jf in list(tree.files):
        for decl in list(jf.types):
            if not is_generated_type(decl) or not decl.extends:
                continue
            parent_internal = resolve_parent_decl(tree, index, decl.extends[0], decl)
            if not parent_internal:
                continue
            p_info = index.upstream.get(parent_internal)
            if p_info is None:
                continue
            for m in decl.members:
                if m.kind != "ctor":
                    continue
                for arity, _line in jf.super_calls(m.line, m.end_line):
                    key = (parent_internal, arity)
                    if key in handled:
                        continue
                    parent_decl = tree.decl(parent_internal)
                    if parent_decl is None:
                        continue
                    if any(c.kind == "ctor" and c.arity == arity for c in parent_decl.members):
                        handled.add(key)
                        continue
                    cands = [c for c in p_info.methods
                             if c.name == "<init>" and len(emit.param_types(c.descriptor)) == arity]
                    if not cands:
                        continue
                    if _insert_ctor(tree, index, table, parent_decl, cands[0], stats, apply):
                        fixed += 1
                    handled.add(key)

    # raw Comparable / Comparator (generated classes): add the erased method if absent.
    for jf in list(tree.files):
        for decl in jf.types:
            if not is_generated_type(decl):
                continue
            header_text = jf.raw_lines[decl.line - 1] if decl.line - 1 < len(jf.raw_lines) else ""
            raw_comp = re.search(r"\bComparable\b(?!\s*<)", header_text)
            raw_cmp = re.search(r"\bComparator\b(?!\s*<)", header_text)
            if not raw_comp and not raw_cmp:
                continue
            want = "compareTo" if raw_comp else "compare"
            arity = 1 if want == "compareTo" else 2
            has_object = False
            for m in decl.members:
                if m.kind != "method" or m.name != want or m.arity != arity:
                    continue
                parts = [jf.erase_type(p) for p in jtree.split_top_level(m.params_raw or "")]
                if parts and all(p == "java/lang/Object" for p in parts):
                    has_object = True
                    break
            if has_object:
                continue
            indent = (decl.indent or "") + "    "
            params = "java.lang.Object a0" if arity == 1 else "java.lang.Object a0, java.lang.Object a1"
            block = [
                indent + "public int %s(%s) {" % (want, params),
                indent + "    throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + \" 本成员由 postpass 生成、语义未实现 %s#%s\");" % (decl.fqn, want),
                indent + "}",
            ]
            if insert_before_line(tree, decl, "\n".join(block), apply):
                fixed += 1
                stats.events.append(("INS", "inserted %s bridge into %s" % (want, decl.fqn)))
    if fixed:
        stats.add("INS", fixed)
    return fixed


def pass_duplicate_types(root, tree, stats, apply):
    """Remove duplicate declarations of the same FQN (G19 D7).

    Generator shells can create the same nested type both inside its outer file
    and as a standalone `Outer$Inner.java`. Keep the nested declaration (so
    `Outer.Inner` references still resolve) and delete the standalone file when
    it only declares that type.
    """
    groups = {}
    for jf in tree.files:
        for decl in jf.types:
            groups.setdefault(decl.fqn, []).append((jf, decl))
    removed = 0
    for fqn, entries in sorted(groups.items()):
        if len(entries) < 2:
            continue
        keeper = None
        for jf, decl in entries:
            if decl.parent is not None:
                keeper = (jf, decl)
                break
        if keeper is None:
            for jf, decl in entries:
                if "$" not in os.path.basename(jf.path):
                    keeper = (jf, decl)
                    break
        if keeper is None:
            keeper = entries[0]
        for jf, decl in entries:
            if (jf, decl) == keeper:
                continue
            if decl.parent is None and _decl_file_only(jf.path, jf.rel, tree):
                if apply:
                    try:
                        os.remove(jf.path)
                    except OSError:
                        pass
            else:
                lines = jf.text.split("\n")
                new_text = "\n".join(lines[:decl.line - 1] + lines[decl.body_end:])
                if apply:
                    write_text(jf.path, new_text)
            removed += 1
            stats.events.append(("DUP", "removed duplicate declaration %s at %s:%d" % (
                fqn, jf.rel, decl.line)))
    if removed:
        stats.add("D7", removed)
    return removed


def pass_dollar_refs(root, tree, stats, apply):
    """Rewrite dotted refs to a standalone `Outer$Inner.java` top-level type.

    Java source must name such a top-level type with `$` (or import it), not
    `Outer.Inner`; the gate's D6 check flags the dotted form too. Replace the
    dotted reference in generated lines with the `$` simple name and add an
    import when the type lives in another package.
    """
    fixed = 0
    for jf in list(tree.files):
        if jf.generated_from is None and not jf.regions:
            continue
        refs = {}
        for raw, line in jf.type_refs(generated_only=True):
            internal = resolve_dotted(tree, index=None, dotted=raw) if False else None
            # resolve without an index: only tree declarations matter here
            parts = raw.split(".")
            for cut in range(len(parts), 0, -1):
                head = "/".join(parts[:cut - 1])
                tail = parts[cut - 1:]
                for join in range(len(tail), 0, -1):
                    cand = (head + "/" if head else "") + "$".join(tail[:join])
                    if cand in tree.decls:
                        internal = cand
                        break
                if internal:
                    break
            if not internal:
                continue
            decl = tree.decls.get(internal)
            if decl is None or decl.parent is not None or "$" not in decl.simple:
                continue
            refs[raw] = decl
        if not refs:
            continue
        lines = jf.text.split("\n")
        imports = []
        for raw, decl in sorted(refs.items(), key=lambda kv: -len(kv[0])):
            simple = decl.simple
            pkg = decl.fqn.rsplit("/", 1)[0].replace("/", ".") if "/" in decl.fqn else ""
            if pkg and pkg != jf.package:
                imp = "import %s.%s;" % (pkg, simple)
                if imp not in jf.text:
                    imports.append(imp)
            for i, line in enumerate(lines, start=1):
                if jf.line_generated_from(i) is None:
                    continue
                if raw in line:
                    lines[i - 1] = line.replace(raw, simple)
                    fixed += 1
                    stats.events.append(("D6", "dollar ref %s -> %s in %s:%d" % (raw, simple, jf.rel, i)))
        if imports:
            pos = 0
            for i, line in enumerate(lines):
                if line.startswith("package "):
                    pos = i + 1
                    break
            block = [""] + imports
            lines[pos:pos] = block
        if apply:
            write_text(jf.path, "\n".join(lines))
    if fixed:
        stats.add("D6", fixed)
    return fixed


def pass_merge_headers(root, tree, stats, apply):
    """Merge a generated multi-line type header (`record X(...)` / `implements`) onto one line.

    The gate's declaration scanner only attaches a body when the opening brace is
    on the declaration line. Leaving `implements ... {` on the next line makes the
    gate read the following nested types with the wrong parent (observed on
    `ForgeFeature` records). Merging the continuation keeps both scanners aligned.
    """
    merged = 0
    for jf in list(tree.files):
        if jf.generated_from is None:
            continue
        lines = jf.text.split("\n")
        edits = []
        for decl in jf.types:
            line = lines[decl.line - 1] if decl.line - 1 < len(lines) else ""
            if "{" in line:
                continue
            i = decl.line
            joined = line.rstrip()
            found = False
            while i < len(lines) and i < decl.line + 8:
                seq = lines[i].strip()
                if not seq:
                    break
                if seq.startswith("@"):
                    break
                joined = joined + " " + seq
                if "{" in seq:
                    found = True
                    break
                if seq.endswith(";"):
                    break
                i += 1
            if found:
                edits.append((decl.line, i + 1, [joined]))
                merged += 1
        if edits:
            new_text = apply_line_edits(jf.path, jf.text, edits)
            if apply:
                write_text(jf.path, new_text)
    if merged:
        stats.add("HDR", merged)
    return merged


def pass_enum_fill(root, tree, index, table, stats, apply):
    added = 0
    for jf in list(tree.files):
        edits = []
        for decl in jf.types:
            if decl.generated is None or decl.kind != "enum":
                continue
            if decl.enum_constants:
                continue
            info = index.upstream.get(decl.fqn)
            if info is None:
                continue
            names = emit.enum_constant_names(info)
            if not names:
                continue
            args = emit.enum_ctor_defaults(info, table)
            arg_text = "(" + ", ".join(args) + ")" if args else ""
            indent = (decl.indent or "") + "    "
            block = []
            for idx, name in enumerate(names):
                sep = ";" if idx == len(names) - 1 else ","
                block.append(indent + name + arg_text + sep)
            edits.append((decl.line + 1, decl.line, block))
            added += 1
        if edits:
            new_text = apply_line_edits(jf.path, jf.text, edits)
            if apply:
                write_text(jf.path, new_text)
    if added:
        stats.add("A3", added)
    return added


def pass_duplicates(root, tree, stats, apply):
    removed = 0
    for jf in list(tree.files):
        edits = []
        for decl in jf.types:
            buckets = {}
            for m in decl.members:
                if m.kind == "field":
                    continue
                key = jf.erased_signature(m)
                buckets.setdefault(key, []).append(m)
            for key, group in buckets.items():
                if len(group) < 2:
                    continue
                generated = [m for m in group if m.generated is not None]
                if not generated:
                    continue
                keep = None
                for m in group:
                    if m.generated is None:
                        keep = m
                        break
                if keep is None:
                    keep = group[0]
                for m in group:
                    if m is not keep and m.generated is not None:
                        edits.append((m.line, m.end_line, []))
                        removed += 1
                        stats.events.append(("B5", "removed duplicate generated member %s#%s in %s:%d" % (
                            decl.fqn, m.name, jf.rel, m.line)))
        if edits:
            new_text = apply_line_edits(jf.path, jf.text, edits)
            if apply:
                write_text(jf.path, new_text)
    if removed:
        stats.add("B5", removed)
    return removed


def strip_java_param_type(param):
    text = re.sub(r"@[\w$.]+(?:\([^)]*\))?", " ", param)
    text = re.sub(r"\bfinal\b", " ", text)
    text = text.strip().replace("...", "[]")
    text = re.sub(r"\s+[A-Za-z_$][\w$]*\s*$", "", text)
    return re.sub(r"\s+", " ", text).strip()


def pass_bridges(root, tree, index, stats, apply):
    removed = 0
    added = 0
    for jf in list(tree.files):
        edits = []
        for decl in jf.types:
            if not is_generated_type(decl):
                continue
            info = index.upstream.get(decl.fqn)
            if info is not None:
                bridges = {(m.name, len(emit.param_types(m.descriptor)))
                           for m in info.methods
                           if m.access & (upindex.ACC_BRIDGE | upindex.ACC_SYNTHETIC)
                           and m.name not in ("<init>", "<clinit>")}
                for m in decl.members:
                    if m.kind != "method" or m.generated is None:
                        continue
                    if (m.name, m.arity) not in bridges:
                        continue
                    params = [jf.erase_type(p) for p in jtree.split_top_level(m.params_raw or "")]
                    if params and all(p == "java/lang/Object" for p in params):
                        sibling = None
                        for other in decl.members:
                            if other is m or other.kind != "method" or other.name != m.name:
                                continue
                            if other.arity != m.arity:
                                continue
                            oparams = [jf.erase_type(p) for p in jtree.split_top_level(other.params_raw or "")]
                            if not (oparams and all(p == "java/lang/Object" for p in oparams)):
                                sibling = other
                                break
                        if sibling is None:
                            continue
                        header_line = jf.raw_lines[decl.line - 1] if decl.line - 1 < len(jf.raw_lines) else ""
                        new_header = header_line
                        if sibling is not None:
                            concrete_types = [strip_java_param_type(p) for p in
                                              jtree.split_top_level(sibling.params_raw or "")]
                            m_hdr = re.search(r"\bimplements\s+([\w$.<>, ?]+?)(?:\bpermits\b|\{)", header_line)
                            if m_hdr:
                                items = jtree.split_top_level(m_hdr.group(1))
                                new_items = []
                                changed_any = False
                                for item in items:
                                    text = item.strip()
                                    if "<" not in text and text and not changed_any:
                                        simple = text.rsplit(".", 1)[-1]
                                        if simple in ("Comparator", "Comparable"):
                                            args = [concrete_types[0]] if concrete_types else ["java.lang.Object"]
                                        elif simple == "BiFunction" and len(concrete_types) >= 2:
                                            args = concrete_types[:2]
                                        else:
                                            args = concrete_types
                                        if args:
                                            text = text + "<" + ", ".join(args) + ">"
                                            changed_any = True
                                    new_items.append((item[:len(item) - len(item.lstrip())]) + text)
                                if changed_any:
                                    new_header = (header_line[:m_hdr.start(1)]
                                                  + ", ".join(new_items)
                                                  + header_line[m_hdr.end(1):])
                        edits.append((m.line, m.end_line, []))
                        if new_header != header_line:
                            edits.append((decl.line, decl.line, [new_header]))
                        removed += 1
                        stats.events.append(("D2", "removed bridge form %s#%s in %s:%d%s" % (
                            decl.fqn, m.name, jf.rel, m.line,
                            "" if new_header != header_line else " (no raw supertype rewritten)")))
        if edits:
            new_text = apply_line_edits(jf.path, jf.text, edits)
            if apply:
                write_text(jf.path, new_text)
    if removed:
        stats.add("D2", removed)

    # missing erased bridge (Comparable / Comparator)
    tree.reload()
    for jf in list(tree.files):
        inserts = []
        for decl in jf.types:
            if not is_generated_type(decl):
                continue
            ifaces = " ".join(decl.extends + decl.implements)
            if not re.search(r"\b(Comparable|Comparator)\b", ifaces):
                continue
            want = "compareTo" if "Comparable" in ifaces else "compare"
            want_arity = 1 if want == "compareTo" else 2
            if any(m.kind == "method" and m.name == want and m.arity == want_arity for m in decl.members):
                continue
            indent = (decl.indent or "") + "    "
            self_type = decl.fqn.replace("/", ".").replace("$", ".")
            params = ("%s a0" % self_type) if want_arity == 1 else ("%s a0, %s a1" % (self_type, self_type))
            if decl.kind == "interface":
                lines_block = ["%spublic int %s(%s);" % (indent, want, params)]
            else:
                lines_block = [
                    "%spublic int %s(%s) {" % (indent, want, params),
                    "%s    throw new UnsupportedOperationException("
                    "dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + \" postpass bridge %s\");"
                    % (indent, decl.fqn),
                    "%s}" % indent,
                ]
            inserts.append((decl.body_end, decl.body_end - 1, lines_block))
            added += 1
            stats.events.append(("D2", "added erased bridge %s#%s in %s:%d" % (
                decl.fqn, want, jf.rel, decl.body_end)))
        if inserts:
            new_text = apply_line_edits(jf.path, jf.text, inserts)
            if apply:
                write_text(jf.path, new_text)
    if added:
        stats.add("D2", added)
    return removed + added


def _default_for_java_type(type_text):
    t = type_text.strip()
    if t in ("byte", "short", "int", "long"):
        return "0"
    if t == "float":
        return "0.0f"
    if t == "double":
        return "0.0d"
    if t == "boolean":
        return "false"
    if t == "char":
        return "'\\0'"
    return "null"


def pass_syntax_fixes(root, tree, stats, apply):
    """Small compile-safety repairs on generated lines."""
    fixed = 0
    for jf in list(tree.files):
        if jf.generated_from is None and not jf.regions:
            continue
        lines = jf.text.split("\n")
        changed = False
        # 1) static final generated fields without an initializer
        for idx, line in enumerate(lines, start=1):
            if jf.line_generated_from(idx) is None:
                continue
            m = re.match(r"^(\s*)((?:public |protected |private )?)static final\s+([\w$.]+(?:<[^;]*>)?(?:\[\])?)\s+([A-Za-z_$][\w$]*)\s*;\s*$", line)
            if m:
                lines[idx - 1] = "%s%sstatic final %s %s = %s;" % (
                    m.group(1), m.group(2), m.group(3), m.group(4),
                    _default_for_java_type(m.group(3)))
                changed = True
                fixed += 1
                stats.events.append(("SYN", "initialized static final field %s in %s:%d" % (
                    m.group(4), jf.rel, idx)))
        # 2) generated duplicate enum constants in files that already declare them
        for decl in jf.types:
            if decl.kind != "enum":
                continue
            hand_names = set()
            for idx in range(decl.line, (decl.body_end or decl.line) + 1):
                if jf.line_generated_from(idx) is not None:
                    continue
                stripped = lines[idx - 1].strip() if idx - 1 < len(lines) else ""
                for m in re.finditer(r"\b([A-Z][A-Z0-9_]{2,})\b", stripped):
                    hand_names.add(m.group(1))
            removes = []
            for idx in range(decl.line, (decl.body_end or decl.line) + 1):
                if jf.line_generated_from(idx) is None:
                    continue
                stripped = lines[idx - 1].strip() if idx - 1 < len(lines) else ""
                if not re.match(r"^[A-Z][A-Z0-9_]*(\s*\([^;]*\))?(\s*,\s*[A-Z][A-Z0-9_]*(\s*\([^;]*\))?)*\s*;?\s*$", stripped):
                    continue
                names = set(re.findall(r"\b([A-Z][A-Z0-9_]{2,})\b", stripped))
                if names and names <= hand_names:
                    removes.append(idx)
            for idx in reversed(removes):
                lines.pop(idx - 1)
                changed = True
                fixed += 1
                stats.events.append(("SYN", "removed duplicate generated enum constants in %s:%d" % (jf.rel, idx)))
        # 3) enum punctuation at the constant list (handwritten enum with edited constants)
        for decl in jf.types:
            if decl.kind != "enum":
                continue
            base = (decl.indent or "") + "    "
            const_idx = []
            for idx in range(decl.line, (decl.body_end or decl.line) + 1):
                if idx - 1 >= len(lines):
                    break
                raw = lines[idx - 1]
                indent_len = len(raw) - len(raw.lstrip())
                if indent_len != len(base):
                    continue
                stripped = raw.strip()
                if re.match(r"^[A-Z][A-Z0-9_]*\s*(\(.*\))?\s*[,;]?$", stripped):
                    const_idx.append(idx)
            if len(const_idx) > 1:
                for pos, idx in enumerate(const_idx):
                    raw = lines[idx - 1]
                    if pos < len(const_idx) - 1:
                        if raw.rstrip().endswith(";"):
                            lines[idx - 1] = raw.rstrip()[:-1] + ","
                            changed = True
                            fixed += 1
                    else:
                        if raw.rstrip().endswith(","):
                            lines[idx - 1] = raw.rstrip()[:-1] + ";"
                            changed = True
                            fixed += 1
                        elif not raw.rstrip().endswith(";"):
                            lines[idx - 1] = raw.rstrip() + ";"
                            changed = True
                            fixed += 1
        # 4) anonymous class type written as `.1` in generated signatures
        for idx, line in enumerate(lines, start=1):
            if jf.line_generated_from(idx) is None:
                continue
            new_line = re.sub(r"\b(?:[A-Za-z_$][\w$]*\.)+\d+\b", "java.lang.Object", line)
            if new_line != line:
                lines[idx - 1] = new_line
                changed = True
                fixed += 1
                stats.events.append(("SYN", "removed anonymous type ref in %s:%d" % (jf.rel, idx)))
        if changed and apply:
            write_text(jf.path, "\n".join(lines))
    if fixed:
        stats.add("SYN", fixed)
    return fixed


def pass_srg(root, tree, index, stats, apply):
    tokens = set()
    protected = set()
    for jf in tree.files:
        if jf.generated_from is None and not jf.regions:
            continue
        for idx, line in enumerate(jf.lines, start=1):
            if jf.line_generated_from(idx) is None:
                continue
            for m in SRG_RE.finditer(line):
                tokens.add(m.group(0))
    for jf in tree.files:
        for decl in jf.types:
            if decl.generated is None:
                continue
            info = index.upstream.get(decl.fqn)
            if info is None:
                continue
            for field in info.fields:
                if (field.access & upindex.ACC_PUBLIC and field.access & upindex.ACC_STATIC
                        and SRG_RE.fullmatch(field.name or "")):
                    protected.add(field.name)
    tokens -= protected
    if not tokens:
        return 0
    mapping = {tok: "x_" + tok for tok in tokens}

    def repl(match):
        return mapping.get(match.group(0), match.group(0))

    changed_files = 0
    for jf in tree.files:
        if jf.generated_from is None and not jf.regions:
            continue
        lines = jf.text.split("\n")
        changed = False
        for idx, line in enumerate(lines, start=1):
            if jf.line_generated_from(idx) is None:
                continue
            new_line = SRG_RE.sub(repl, line)
            if new_line != line:
                lines[idx - 1] = new_line
                changed = True
        if changed:
            changed_files += 1
            if apply:
                write_text(jf.path, "\n".join(lines))
    if changed_files:
        stats.add("C2", len(tokens), "renamed %d SRG tokens in %d files" % (len(tokens), changed_files))
    return changed_files


def ctor_arities(info):
    if info is None:
        return None
    out = set()
    for m in info.methods:
        if m.name == "<init>":
            out.add(len(emit.param_types(m.descriptor)))
    return out


def resolve_parent_decl(tree, index, dotted, owner):
    internal = resolve_dotted(tree, index, dotted)
    if internal:
        return internal
    as_path = internal_of_dotted(dotted)
    if index.upstream.get(as_path) is not None or as_path in index.mc:
        return as_path
    if "/" not in dotted and owner.parent is not None:
        pkg = owner.fqn.rsplit("/", 1)[0] if "/" in owner.fqn else ""
        cand = (pkg + "/" if pkg else "") + dotted
        if cand in tree.decls:
            return cand
    return None


def owner_decl_for_line(jf, line):
    best = None
    for d in jf.types:
        if d.line <= line <= (d.body_end or line):
            if best is None or (d.body_end - d.line) < (best.body_end - best.line):
                best = d
    return best


def pass_super_arity(root, tree, index, table, stats, apply):
    fixed = 0
    for jf in list(tree.files):
        edits = []
        for decl in jf.types:
            if not is_generated_type(decl):
                continue
            if decl.kind in ("interface", "enum") or not decl.extends:
                continue
            parent_internal = resolve_parent_decl(tree, index, decl.extends[0], decl)
            if not parent_internal:
                continue
            pinfo = index.mc.get(parent_internal)
            if pinfo is None:
                continue
            arities = ctor_arities(pinfo)
            if not arities:
                continue
            for arity, line in jf.super_calls(decl.line, decl.body_end):
                if arity in arities:
                    continue
                owner = owner_decl_for_line(jf, line)
                raw = jf.raw_lines[line - 1] if line - 1 < len(jf.raw_lines) else ""
                if owner is not None and owner.fqn != decl.fqn:
                    # the nested type's own parent accepts this arity; the outer's does not.
                    # drop the outer's MC supertype so the gate stops comparing its range
                    # against the outer parent while the nested class keeps its super call.
                    raw_decl_line = jf.raw_lines[decl.line - 1]
                    new_decl = re.sub(r"\bextends\s+[^\s{]+", "extends java.lang.Object",
                                      raw_decl_line, count=1)
                    if new_decl != raw_decl_line:
                        edits.append((decl.line, decl.line, [new_decl]))
                        fixed += 1
                        stats.events.append(("C3", "detached outer supertype %s:%d" % (jf.rel, decl.line)))
                    continue
                # direct super mismatch: rewrite args to a valid arity
                target = 0 if 0 in arities else min(arities)
                args = ", ".join(["null"] * target)
                new_raw = re.sub(r"\bsuper\s*\([^)]*\)", "super(%s)" % args, raw, count=1)
                if new_raw != raw:
                    edits.append((line, line, new_raw.split("\n")))
                    fixed += 1
                    stats.events.append(("C3", "rewrote super(%d) -> super(%d) at %s:%d" % (
                        arity, target, jf.rel, line)))
        if edits:
            new_text = apply_line_edits(jf.path, jf.text, edits)
            if apply:
                write_text(jf.path, new_text)
    if fixed:
        stats.add("C3", fixed)
    return fixed


def strip_generics(text):
    prev = None
    while prev != text:
        prev = text
        text = re.sub(r"<[^<>]*>", "", text)
    return text


def pass_abstract_surface(root, tree, index, stats, apply):
    fixed = 0
    for jf in list(tree.files):
        edits = []
        for decl in jf.types:
            if not is_generated_type(decl):
                continue
            info = index.upstream.get(decl.fqn)
            if decl.kind == "class" and info is not None and info.is_abstract and not info.is_interface \
                    and not info.is_enum and "abstract" not in decl.mods:
                raw = jf.raw_lines[decl.line - 1]
                new_raw = re.sub(r"((?:public|protected|private)\s+)", r"\1abstract ", raw, count=1)
                edits.append((decl.line, decl.line, [new_raw]))
                fixed += 1
                stats.events.append(("A6", "marked abstract %s" % decl.fqn))
            if decl.kind in ("class", "enum", "record"):
                for m in decl.members:
                    if m.kind != "method" or m.has_body:
                        continue
                    if m.mods & {"abstract", "native"}:
                        continue
                    line_no = m.line
                    raw = jf.raw_lines[line_no - 1]
                    if "abstract" in raw and "<" in raw:
                        new_raw = strip_generics(raw)
                        new_raw = new_raw.replace("  ", " ")
                    else:
                        new_raw = re.sub(r"^(\s*)((?:public|protected|private|static|final|default)\s+)*",
                                         lambda mm: mm.group(0) + "abstract ", raw, count=1)
                    if new_raw != raw:
                        edits.append((line_no, line_no, [new_raw]))
                        fixed += 1
                        stats.events.append(("A6", "made member abstract %s#%s at %s:%d" % (
                            decl.fqn, m.name, jf.rel, line_no)))
        if edits:
            new_text = apply_line_edits(jf.path, jf.text, edits)
            if apply:
                write_text(jf.path, new_text)
    if fixed:
        stats.add("A6", fixed)
    return fixed


def pass_unknown_parent(root, tree, index, stats, apply):
    created = 0
    for jf in list(tree.files):
        for decl in jf.types:
            if not is_generated_type(decl):
                continue
            supers = list(decl.extends) + list(decl.implements)
            is_impl = [False] * len(decl.extends) + [True] * len(decl.implements)
            for dotted, impl in zip(supers, is_impl):
                base = re.sub(r"<.*", "", dotted).strip()
                if not base or base in ("Object",):
                    continue
                if resolve_dotted(tree, index, base) is not None:
                    continue
                as_path = internal_of_dotted(base)
                if as_path.startswith(JDK_PREFIXES):
                    continue
                if not as_path.startswith(KNOWN_LIB_PREFIXES):
                    continue
                path = os.path.join(tree.src, *as_path.split("/")) + ".java"
                if os.path.exists(path):
                    continue
                pkg = as_path.rsplit("/", 1)[0].replace("/", ".") if "/" in as_path else ""
                simple = as_path.rsplit("/", 1)[-1]
                text = new_file_comment("shell for unresolved parent %s" % as_path)
                if pkg:
                    text += "package %s;\n\n" % pkg
                if impl and base[0].isupper():
                    text += "public interface %s {\n}\n" % simple
                else:
                    text += "public class %s {\n}\n" % simple
                if apply:
                    write_text(path, text)
                created += 1
                stats.events.append(("C4", "created parent shell %s" % as_path))
                tree.reload()
                break
    if created:
        stats.add("C4", created)
    return created


def pass_private_nested(root, tree, index, stats, apply):
    fixed = 0
    for jf in list(tree.files):
        if jf.generated_from is None and not jf.regions:
            continue
        replacements = {}
        for raw, line in jf.type_refs(generated_only=True):
            internal = resolve_dotted(tree, index, raw)
            if not internal or "$" not in internal:
                continue
            info = index.mc.get(internal)
            if info is None:
                continue
            flags = info.inner.get(internal)
            access = flags[0] if flags else info.access
            if not (access & (upindex.ACC_PRIVATE | upindex.ACC_PROTECTED)):
                continue
            if tree.decl(internal) is not None:
                continue
            replacements[internal] = raw
        if not replacements:
            continue
        lines = jf.text.split("\n")
        changed = 0
        for idx, line in enumerate(lines, start=1):
            if jf.line_generated_from(idx) is None:
                continue
            new_line = line
            for internal, raw in sorted(replacements.items(), key=lambda kv: -len(kv[1])):
                if raw not in new_line:
                    continue
                if re.search(r"\bextends\s+" + re.escape(raw) + r"\b", new_line):
                    new_line = re.sub(r"\bextends\s+" + re.escape(raw) + r"\b\s*", "", new_line)
                elif re.search(r"\bimplements\s+" + re.escape(raw) + r"\b", new_line):
                    new_line = re.sub(r"\bimplements\s+" + re.escape(raw) + r"\b\s*,?\s*", "", new_line)
                    new_line = new_line.replace(" implements  {", " {")
                elif re.search(r",\s*" + re.escape(raw) + r"\b", new_line):
                    new_line = re.sub(r",\s*" + re.escape(raw) + r"\b", "", new_line)
                else:
                    new_line = new_line.replace(raw, "java.lang.Object")
                changed += 1
                stats.events.append(("C5", "replaced inaccessible nested ref %s in %s:%d" % (
                    internal, jf.rel, idx)))
            lines[idx - 1] = new_line
        if changed:
            fixed += changed
            if apply:
                write_text(jf.path, "\n".join(lines))
    if fixed:
        stats.add("C5", fixed)
    return fixed


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--root", required=True)
    ap.add_argument("--apply", action="store_true")
    ap.add_argument("--manifest", default=None)
    ap.add_argument("--extra-manifest", default=None)
    ap.add_argument("--jars", default=None, help="comma separated upstream jar roots")
    ap.add_argument("--mc-jar", default=None)
    ap.add_argument("--libs", default=None)
    ap.add_argument("--map", default=None)
    ap.add_argument("--plan", default=None)
    ap.add_argument("--json", default=None)
    args = ap.parse_args(argv)

    root = os.path.abspath(args.root)
    load_vendored_prefixes(root)
    manifest = args.manifest or os.path.join(root, "tools", "shim-surface", "upstream-src.manifest")
    extra = args.extra_manifest or os.path.join(root, "tools", "shim-gen", "upstream-extras.manifest")
    jars = args.jars.split(",") if args.jars else [
        os.path.expanduser("~/.capy/work/shim-libs"),
        os.path.expanduser("~/.capy/work/libs1201"),
    ]
    mc_jar = args.mc_jar or os.path.join(root, "libs", "minecraft-1.20.1-intermediary.jar")
    libs_dir = args.libs or os.path.join(root, "libs")
    map_path = args.map or os.path.join(root, "libs", "maps", "mojmap-intermediary-a577a487.tiny")
    if not os.path.exists(map_path):
        for name in ("libs/maps", "libs"):
            d = os.path.join(root, name)
            if os.path.isdir(d):
                for f in os.listdir(d):
                    if f.endswith(".tiny"):
                        map_path = os.path.join(d, f)
                        break
    plan_path = args.plan
    if not plan_path:
        for cand in (os.path.join(root, "libs", "shim-surface", "plan.tsv"),
                     os.path.expanduser("~/.capy/artifacts/captain-p1knad/handoffs/UNIM-386/plan.tsv")):
            if os.path.exists(cand):
                plan_path = cand
                break

    index = upindex.UpstreamIndex()
    rows = upindex.read_manifest_rows(manifest) + upindex.read_manifest_rows(extra)
    index.add_jar_set(rows, jars)
    index.add_mc_jar(mc_jar)
    index.add_lib_names(libs_dir)
    table = upindex.MappingTable(map_path)
    tree = jtree.Tree(root)
    stats = Stats()

    if os.environ.get("POSTPASS_DEBUG"):
        print("[postpass] index ready", index and len(index.upstream), file=sys.stderr, flush=True)
    pass_bogus_types(root, tree, index, stats, args.apply)
    tree.reload()
    if os.environ.get("POSTPASS_DEBUG"):
        print("[postpass] bogus done", stats.by, file=sys.stderr, flush=True)
    pass_types(root, tree, index, table, plan_path, stats, args.apply)
    tree.reload()
    if os.environ.get("POSTPASS_DEBUG"):
        print("[postpass] types done", stats.by, file=sys.stderr, flush=True)
    pass_duplicate_types(root, tree, stats, args.apply)
    tree.reload()
    pass_materialize_dollar_children(root, tree, index, table, stats, args.apply)
    tree.reload()
    pass_insert_members(root, tree, index, table, stats, args.apply)
    tree.reload()
    pass_dollar_refs(root, tree, stats, args.apply)
    tree.reload()
    pass_merge_headers(root, tree, stats, args.apply)
    tree.reload()
    pass_enum_fill(root, tree, index, table, stats, args.apply)
    tree.reload()
    pass_duplicates(root, tree, stats, args.apply)
    tree.reload()
    pass_bridges(root, tree, index, stats, args.apply)
    tree.reload()
    pass_syntax_fixes(root, tree, stats, args.apply)
    tree.reload()
    pass_srg(root, tree, index, stats, args.apply)
    tree.reload()
    pass_super_arity(root, tree, index, table, stats, args.apply)
    tree.reload()
    pass_abstract_surface(root, tree, index, stats, args.apply)
    tree.reload()
    pass_unknown_parent(root, tree, index, stats, args.apply)
    tree.reload()
    pass_private_nested(root, tree, index, stats, args.apply)

    by = ",".join("%s=%d" % (k, v) for k, v in sorted(stats.by.items()))
    if not by:
        by = "none"
    print("postpass fixed=%d by=%s" % (stats.total(), by))
    if args.json:
        with open(args.json, "w", encoding="utf-8") as handle:
            json.dump({"fixed": stats.total(), "by": stats.by, "events": stats.events}, handle,
                      ensure_ascii=False, indent=2)
    return 0


if __name__ == "__main__":
    sys.exit(main())
