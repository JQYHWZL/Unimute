#!/usr/bin/env python3
"""forge 1.21.1 族缺口生成器（第二轮）：按最新 sweep 复算，补上剩余 absent 类与 missing 成员。

与上一轮 `forge_1211_gen.py` 的区别：
  * 输入读最新复算的 sweep（`--tsv`），不再被 deferred 子族过滤挡住；
  * 类级阻断只按真正声明不了的（super/interface 不在 1.20.1 编译视图里、final 父类、
    无可用父构造器、匿名类名等）判定；一个成员引用不到类型，只跳过该成员，不整类作废；
  * 同名不同参的重载（合法重载）不再被粗暴挡掉，只有「同名+同参数」的擦除冲突才跳过；
  * 修复嵌套类递归漏掉孙类的问题（由 children 映射统一驱动）。

用法（在仓库根）：
  FORGE_WORK=~/.capy/work/unim452/forge FORGE_OURS=<ours-full> \
    python tools/shim-gen/1211/forge_1211_gen2.py --tsv <sweep.tsv> --write --report <report.tsv>
"""
from __future__ import annotations

import argparse
import collections
import os
import pickle
import re
import sys

REPO = os.environ.get("FORGE_REPO") or os.path.abspath(
    os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", ".."))
WORK = os.environ.get("FORGE_WORK") or os.path.expanduser("~/.capy/work/unim452/forge")
OURS_DIR = os.environ.get("FORGE_OURS") or os.path.expanduser(
    "~/.capy/work/family-sweep-1211/ours-full")
JAVA_ROOT = os.path.join(REPO, "src", "main", "java")
CP_TXT = os.path.join(WORK, "cp.txt")
UP_PKL = os.path.join(WORK, "upstream.pkl")

os.environ.setdefault("FORGE_REPO", REPO)
os.environ.setdefault("FORGE_WORK", WORK)
os.environ.setdefault("FORGE_OURS", OURS_DIR)
sys.path.insert(0, os.path.join(REPO, "tools", "shim-gen"))
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import classfile  # noqa: E402
import forge_1211_gen as G  # noqa: E402

JDK_PREFIXES = ("java/", "javax/", "jdk/", "sun/", "com/sun/", "org/w3c/", "org/xml/", "org/ietf/")

PRIMITIVES = G.PRIMITIVES
REFUSAL_CODE = G.REFUSAL_CODE


class SonUpstream(G.Upstream):
    """上游模型：super/interface 也要按 1.21.1 映射投影到 intermediary。"""

    def __init__(self):
        super().__init__()
        for name, (model, coord) in list(self.models.items()):
            model._proj_name = name  # type: ignore[attr-defined]
        self.by_name = self.models


def load_rows(tsv):
    rows = []
    with open(tsv, encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#") or not line.startswith("net/minecraftforge/"):
                continue
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 6 and parts[5] in ("missing", "absent-class"):
                rows.append(parts[:6])
    return rows


def load_known_classes():
    known = set()
    paths = [p for p in open(CP_TXT, encoding="utf-8").read().strip().split(";") if p]
    for path in paths:
        try:
            if path.endswith(".jar"):
                import zipfile
                with zipfile.ZipFile(path) as z:
                    known |= {n[:-6] for n in z.namelist() if n.endswith(".class")}
            else:
                for dp, _dn, fn in os.walk(path):
                    for f in fn:
                        if f.endswith(".class"):
                            known.add(os.path.relpath(os.path.join(dp, f), path)
                                      .replace(os.sep, "/")[:-6])
        except (OSError, Exception):
            pass
    return known


def load_ours():
    ours = set()
    for dp, _dn, fn in os.walk(OURS_DIR):
        for f in fn:
            if f.endswith(".class"):
                ours.add(os.path.relpath(os.path.join(dp, f), OURS_DIR)
                         .replace(os.sep, "/")[:-6])
    return ours


def load_ours_models():
    pkl = os.path.join(WORK, "ours-models.pkl")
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
    return out


def desc_refs(desc):
    return re.findall(r"L([A-Za-z0-9_/$]+);", desc)


def valid_ident(name):
    return bool(re.match(r"^[A-Za-z_][A-Za-z0-9_]*$", name))


def valid_class_chain(c):
    short = c.rsplit("/", 1)[-1]
    return all(valid_ident(s) for s in short.split("$"))


def is_anon_class(c):
    short = c.rsplit("/", 1)[-1]
    return bool(re.search(r"\$[0-9]", short)) or "$$Lambda" in short or short in ("package-info",)


def looks_anon(c):
    short = c.rsplit("/", 1)[-1]
    return bool(re.search(r"\$[0-9]", short)) or "$$Lambda" in short or "$1" in short


_JAR_FIRST = None


def jar_models_first(up_cache={}):
    """Class index over the compile classpath, earlier entry wins (compile-view first)."""
    global _JAR_FIRST
    if _JAR_FIRST is None:
        _JAR_FIRST = {}
        paths = [p for p in open(CP_TXT, encoding="utf-8").read().strip().split(";") if p]
        for path in paths:
            try:
                import zipfile
                with zipfile.ZipFile(path) as z:
                    for n in z.namelist():
                        if n.endswith(".class"):
                            _JAR_FIRST.setdefault(n[:-6], (path, n))
            except (OSError, Exception):
                continue
    return _JAR_FIRST


def model_of2(name, up):
    import zipfile
    ours_path = os.path.join(OURS_DIR, name + ".class")
    if os.path.exists(ours_path):
        try:
            return classfile.parse(open(ours_path, "rb").read())
        except Exception:
            pass
    if name in up.models:
        return up.models[name][0]
    if name in jar_models_first():
        path, entry = jar_models_first()[name]
        try:
            with zipfile.ZipFile(path) as z:
                return classfile.parse(z.read(entry))
        except Exception:
            return None
    return None


def main(argv=None):
    G.model_of = model_of2
    G.jar_models = jar_models_first
    ap = argparse.ArgumentParser()
    ap.add_argument("--tsv", required=True)
    ap.add_argument("--write", action="store_true")
    ap.add_argument("--report", required=True)
    args = ap.parse_args(argv)

    rows = load_rows(args.tsv)
    absent_all = sorted({r[1] for r in rows if r[2] == "C"})
    known = load_known_classes()
    ours = load_ours()
    ours_models = load_ours_models()
    up = SonUpstream()
    cmap = G.CMAP

    def proj(name):
        return cmap.get(name, name)

    def resolvable(t):
        return (t in known or t in ours or t.startswith(JDK_PREFIXES))

    report = []   # (kind, owner, member, desc, reason)

    # ---------------- class-level blocking
    blocked = {}   # class -> reason
    candidates = set()
    for c in absent_all:
        short = c.rsplit("/", 1)[-1]
        if short == "package-info":
            blocked[c] = "package-info (not a class)"
            continue
        if looks_anon(c):
            blocked[c] = "anonymous/synthetic class name"
            continue
        if not valid_class_chain(c):
            blocked[c] = "invalid identifier in class name"
            continue
        if c in ours:
            continue
        if c not in up.models:
            blocked[c] = "no upstream class model"
            continue
        candidates.add(c)

    # iterate closure
    changed = True
    while changed:
        changed = False
        for c in sorted(candidates):
            if c in blocked:
                continue
            model = up.models[c][0]
            bad = None
            sup = proj(model.super_name) if model.super_name else None
            if sup and sup not in ("java/lang/Object", "java/lang/Record"):
                if not (resolvable(sup) or (sup in candidates and sup not in blocked)):
                    bad = "new-mc-type: " + sup if sup.startswith("net/minecraft/") else "unresolvable super: " + sup
            if bad is None:
                for i in model.interfaces:
                    ip = proj(i)
                    if not (resolvable(ip) or (ip in candidates and ip not in blocked)):
                        bad = ("new-mc-type: " + ip if ip.startswith("net/minecraft/")
                               else "unresolvable interface: " + ip)
                        break
            if bad is None and sup and sup not in ("java/lang/Object", "java/lang/Record",
                                                   "java/lang/Enum") \
                    and not sup.startswith(JDK_PREFIXES):
                sm = G.model_of(sup, up)
                if sm is None:
                    bad = "superclass model unavailable: " + sup
                elif sm.access & classfile.ACC_FINAL:
                    bad = "superclass is final: " + sup
                elif not sm.is_interface and not any(
                        m.name == "<init>" and not (m.access & classfile.ACC_PRIVATE)
                        for m in sm.methods):
                    bad = "no accessible superclass ctor: " + sup
            if bad is None and "$" in c:
                outer = c.rsplit("$", 1)[0]
                if outer not in ours and outer not in candidates:
                    bad = "outer class absent: " + outer
                elif outer in blocked:
                    bad = "outer class blocked: " + outer
            if bad is not None:
                blocked[c] = bad
                changed = True

    # candidates that were declared fine but whose outer is blocked were caught above.
    ok_candidates = candidates - set(blocked)
    for c in sorted(blocked):
        report.append(("C", c, "", "", blocked[c]))

    # ---------------- per-row plan
    def is_resolvable_type(t):
        return resolvable(t) or (t in ok_candidates)

    # classes that are candidates render their own members (filter bad descriptors)
    # existing classes get insertions
    rows_by_owner = collections.defaultdict(list)
    for r in rows:
        rows_by_owner[r[1]].append(r)

    render_rows = []          # filtered rows passed to render_new_class
    row_blocked = {}

    for owner, rs in rows_by_owner.items():
        if owner in blocked:
            continue
        if owner in ok_candidates:
            for r in rs:
                if r[2] not in ("M", "F"):
                    continue
                bad = next((t for t in desc_refs(r[4]) if not is_resolvable_type(t)), None)
                if bad is not None:
                    row_blocked[(owner, r[2], r[3], r[4])] = (
                        "new-mc-type: " + bad if bad.startswith("net/minecraft/")
                        else "unresolvable type: " + bad)
                else:
                    render_rows.append(r)
        elif owner in ours:
            pass  # handled below
        else:
            for r in rs:
                row_blocked[(owner, r[2], r[3], r[4])] = "owner class not present"

    for k, why in row_blocked.items():
        report.append((k[1], k[0], k[2], k[3], why))

    # ---------------- render new classes
    children = collections.defaultdict(list)
    for c in ok_candidates:
        if "$" in c:
            children[c.rsplit("$", 1)[0]].append(c)
    for v in children.values():
        v.sort()

    gen = G
    orig_render = gen.render_new_class

    def render(c, plan, up_, nested_children, text_style, indent=""):
        kids = sorted(children.get(c, []))
        return orig_render(c, plan, up_, kids, text_style, indent)

    gen.render_new_class = render

    class P:
        pass

    plan_obj = P()
    plan_obj.rows = render_rows

    files_text = {}

    def read_file(rel):
        if rel in files_text:
            return files_text[rel]
        full = os.path.join(JAVA_ROOT, rel)
        text = open(full, encoding="utf-8").read() if os.path.exists(full) else ""
        files_text[rel] = text
        return text

    def insert_block(rel, path_tuple, block_lines):
        text = read_file(rel)
        types = gen.scan_types(text)
        span = types.get(path_tuple)
        if span is None or span[1] is None:
            return False
        open_pos, close_pos = span
        line_start = text.rfind("\n", 0, close_pos) + 1
        close_indent = text[line_start:close_pos]
        if close_indent.strip():
            close_indent = ""
        block = "\n".join(block_lines) + "\n"
        files_text[rel] = text[:close_pos] + block + close_indent + text[close_pos:]
        return True

    # top-level absent classes -> new files
    roots = sorted(c for c in ok_candidates if "$" not in c)
    for root in roots:
        if root in ours:
            continue
        lines = gen.render_new_class(root, plan_obj, up, sorted(children.get(root, [])), None)
        pkg = root.rsplit("/", 1)[0].replace("/", ".")
        header = ["// generated by tools/shim-gen/1211/forge_1211_gen2.py; 不要手改"]
        files_text[root + ".java"] = "\n".join(header + ["package " + pkg + ";", ""] + lines) + "\n"

    # nested candidates under existing roots -> insert into existing class body
    for c in sorted(ok_candidates):
        if "$" not in c:
            continue
        root = c.split("$")[0]
        if root not in ours:
            continue
        if c in files_text:
            continue
        parts = c.split("$")
        anc = None
        for i in range(len(parts) - 1, 0, -1):
            cand = "$".join(parts[:i])
            if cand in ours:
                anc = cand
                break
        if anc is None:
            report.append(("C", c, "", "", "no existing ancestor class body"))
            continue
        lines = gen.render_new_class(c, plan_obj, up, sorted(children.get(c, [])), None, "")
        rel = root + ".java"
        ok = insert_block(rel, tuple(anc.rsplit("/", 1)[-1].split("$")), lines)
        if not ok:
            report.append(("C", c, "", "", "source class body not found for insertion"))

    # ---------------- existing-class member additions
    for owner, rs in rows_by_owner.items():
        if owner in blocked or owner in ok_candidates or owner not in ours:
            continue
        root = owner.split("$")[0]
        rel = root + ".java"
        if not os.path.exists(os.path.join(JAVA_ROOT, rel)):
            for r in rs:
                report.append((r[2], owner, r[3], r[4], "source file absent"))
            continue
        text = read_file(rel)
        types = gen.scan_types(text)
        path_tuple = tuple(owner.rsplit("/", 1)[-1].split("$"))
        span = types.get(path_tuple)
        if span is None or span[1] is None:
            for r in rs:
                report.append((r[2], owner, r[3], r[4], "source class body not found"))
            continue
        our_model = ours_models.get(owner)
        if our_model is None:
            for r in rs:
                report.append((r[2], owner, r[3], r[4], "compiled model missing"))
            continue
        is_interface = our_model.is_interface
        is_annotation = our_model.is_annotation
        is_enum = our_model.is_enum
        existing_method_sigs = {(m.name, tuple(gen.descriptor_params(m.descriptor)))
                                for m in our_model.methods}
        existing_field_names = {f.name for f in our_model.fields}
        # also content clash: exact same name+desc (synthetic/bridge/private) -> convert? skip
        existing_exact = {(m.name, m.descriptor) for m in our_model.methods}
        existing_exact_fields = {(f.name, f.descriptor) for f in our_model.fields}

        simple = owner.rsplit("/", 1)[-1].rsplit("$", 1)[-1]
        open_pos, close_pos = span
        line_start = text.rfind("\n", 0, close_pos) + 1
        close_indent = text[line_start:close_pos]
        if close_indent.strip():
            close_indent = ""
        inner = close_indent + "    "
        lines = []
        added_ctor = False
        for r in rs:
            _fam, _cls, kind, name, desc, _st = r
            if kind == "C":
                continue
            bad = next((t for t in desc_refs(desc) if not is_resolvable_type(t)), None)
            if bad is not None:
                report.append((kind, owner, name, desc,
                               "new-mc-type: " + bad if bad.startswith("net/minecraft/")
                               else "unresolvable type: " + bad))
                continue
            if kind == "M":
                sig = (name, tuple(gen.descriptor_params(desc)))
                if name == "<init>":
                    if sig in existing_method_sigs:
                        report.append((kind, owner, name, desc, "ctor arity/params conflict"))
                        continue
                    added_ctor = True
                else:
                    if sig in existing_method_sigs:
                        report.append((kind, owner, name, desc,
                                       "return-type-conflict / existing same-params member"))
                        continue
                    if (name, desc) in existing_exact:
                        report.append((kind, owner, name, desc, "existing exact member (non-public)"))
                        continue
            else:
                if name in existing_field_names:
                    report.append((kind, owner, name, desc, "field name conflict"))
                    continue
            mem = up.member(owner, kind, name, desc)
            if kind == "M" and name == "<init>":
                if is_enum:
                    report.append((kind, owner, name, desc, "enum ctor"))
                    continue
                sup_name = proj(our_model.super_name) if our_model.super_name else "java/lang/Object"
                sup_args = gen.super_args(sup_name, up) or []
                params = gen.descriptor_params(desc)
                args_src = ", ".join("%s a%d" % (gen.type_of(t), i) for i, t in enumerate(params))
                msg = "本成员由 shim-gen 生成、语义未实现 %s#<init>%s" % (gen.java_name(owner), desc)
                lines.append(inner + "public " + simple + "(" + args_src + ") {")
                if sup_args:
                    lines.append(inner + "    super(" + ", ".join(sup_args) + ");")
                lines.append('%s    throw new UnsupportedOperationException(%s + " %s");' % (
                    inner, REFUSAL_CODE, gen.escape(msg)))
                lines.append(inner + "}")
                existing_method_sigs.add(sig)
                continue
            if kind == "M" and is_interface and name in ("equals", "hashCode", "toString"):
                pass
            fl = gen.gen_member_lines(owner, kind, name, desc, mem, inner,
                                      is_interface, is_annotation, is_enum)
            if fl:
                lines.extend(fl)
                if kind == "M":
                    existing_method_sigs.add((name, tuple(gen.descriptor_params(desc))))
                else:
                    existing_field_names.add(name)
        if added_ctor:
            lines.append(inner + "public " + simple + "() {")
            lines.append(inner + "}")
        if lines:
            marker = inner + "// region forge1211gen2 " + owner
            block_lines = [marker] + lines + [inner + "// endregion forge1211gen2"]
            insert_block(rel, path_tuple, block_lines)

    print("absent rows=%d blocked classes=%d candidate classes=%d ok=%d"
          % (len(absent_all), len(blocked), len(candidates), len(ok_candidates)))
    print("row blocked=%d  files touched=%d" % (len(report), len(files_text)))

    if args.write:
        for rel, text in files_text.items():
            full = os.path.join(JAVA_ROOT, rel)
            os.makedirs(os.path.dirname(full), exist_ok=True)
            with open(full, "w", encoding="utf-8", newline="\n") as fh:
                fh.write(text)
        print("wrote %d files" % len(files_text))

    with open(args.report, "w", encoding="utf-8") as fh:
        fh.write("kind\towner\tmember\tdescriptor\treason\n")
        for item in report:
            fh.write("\t".join(item) + "\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
