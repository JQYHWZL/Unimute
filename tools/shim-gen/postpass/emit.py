"""Render declarations for types the generator did not produce.

Used by the UNIM-404 postpass for its shells (A1/A2), records (A4), missing
plan classes (B3), and enum constant fill (A3). The output is deliberately
marked as written by the postpass rather than by tools/shim-gen, so the gate's
generator-specific checks do not conflate it with generator output.
"""

from __future__ import annotations

import upindex

PRIMITIVES = {"V": "void", "Z": "boolean", "B": "byte", "C": "char", "S": "short",
              "I": "int", "J": "long", "F": "float", "D": "double"}


def java_internal(internal, table):
    return table.translate(internal)


def java_type(descriptor, table):
    dims = ""
    i = 0
    while i < len(descriptor) and descriptor[i] == "[":
        dims += "[]"
        i += 1
    ch = descriptor[i]
    if ch == "L":
        end = descriptor.index(";", i)
        internal = table.translate(descriptor[i + 1:end])
        return internal.replace("/", ".").replace("$", ".") + dims
    return PRIMITIVES.get(ch, "void") + dims


def param_types(descriptor):
    out = []
    i = descriptor.index("(") + 1
    end = descriptor.index(")")
    while i < end:
        start = i
        while descriptor[i] == "[":
            i += 1
        if descriptor[i] == "L":
            i = descriptor.index(";", i) + 1
        else:
            i += 1
        out.append(descriptor[start:i])
    return out


def return_type(descriptor):
    return descriptor[descriptor.index(")") + 1:]


def default_literal(descriptor, table):
    dims = 0
    i = 0
    while descriptor[i] == "[":
        dims += 1
        i += 1
    ch = descriptor[i]
    if dims:
        return "null"
    return {"Z": "false", "B": "0", "C": "0", "S": "0", "I": "0", "J": "0L",
            "F": "0.0f", "D": "0.0d"}.get(ch, "null")


def escape(text):
    return text.replace("\\", "\\\\").replace('"', '\\"')


def visibility(access):
    if access & upindex.ACC_PUBLIC:
        return "public"
    if access & upindex.ACC_PROTECTED:
        return "protected"
    if access & upindex.ACC_PRIVATE:
        return "private"
    return "public"


def nested_modifier(info, is_nested):
    if not is_nested:
        return "public"
    entry = info.inner.get(info.name)
    if entry is not None:
        acc = entry[0]
        if acc & upindex.ACC_PRIVATE:
            return "private"
        if acc & upindex.ACC_PROTECTED:
            return "protected"
        if acc & upindex.ACC_PUBLIC:
            return "public"
        return "public"
    acc = info.access
    if acc & upindex.ACC_PRIVATE:
        return "private"
    if acc & upindex.ACC_PROTECTED:
        return "protected"
    return "public"


def header(info, table, is_nested=False, indent=""):
    name = info.name.rsplit("/", 1)[-1].rsplit("$", 1)[-1]
    vis = nested_modifier(info, is_nested)
    static = "static " if is_nested and not info.is_interface and not info.is_enum and not info.is_record else ""
    if info.is_annotation:
        return "%s%s @interface %s {" % (indent, vis, name)
    parents_impl = [java_type("L" + p + ";", table) for p in info.interfaces]
    if info.is_interface:
        ext = " extends " + ", ".join(parents_impl) if parents_impl else ""
        return "%s%s interface %s%s {" % (indent, vis, name, ext)
    if info.is_enum:
        impl = " implements " + ", ".join(parents_impl) if parents_impl else ""
        return "%s%s enum %s%s {" % (indent, vis, name, impl)
    if info.is_record:
        comps = info.record_components or []
        comp_text = ", ".join("%s %s" % (java_type(desc, table), cname) for cname, desc in comps)
        impl = " implements " + ", ".join(parents_impl) if parents_impl else ""
        return "%s%s record %s(%s)%s {" % (indent, vis, name, comp_text, impl)
    mods = [vis]
    if static.strip():
        mods.append("static")
    if info.is_abstract:
        mods.append("abstract")
    elif info.is_final:
        mods.append("final")
    ext = ""
    if info.super_name and info.super_name != "java/lang/Object":
        ext = " extends " + java_type("L" + info.super_name + ";", table)
    impl = " implements " + ", ".join(parents_impl) if parents_impl else ""
    return "%s%s class %s%s%s {" % (indent, " ".join(mods), name, ext, impl)


def field_lines(info, table, indent):
    out = []
    for field in info.fields:
        if field.access & upindex.ACC_SYNTHETIC:
            continue
        if field.name == "$VALUES":
            continue
        if field.access & upindex.ACC_ENUM:
            continue
        if not (field.access & (upindex.ACC_PUBLIC | upindex.ACC_PROTECTED)):
            continue
        vis = visibility(field.access)
        mods = [vis]
        if field.access & upindex.ACC_STATIC:
            mods.append("static")
        if field.access & upindex.ACC_FINAL:
            mods.append("final")
        decl = "%s%s %s %s" % (indent, " ".join(mods), java_type(field.descriptor, table), field.name)
        if field.access & upindex.ACC_FINAL:
            decl += " = " + default_literal(field.descriptor, table)
        out.append(decl + ";")
    return out


def method_lines(info, table, indent, owner_label):
    out = []
    is_interface = info.is_interface
    for method in info.methods:
        if method.name in ("<init>", "<clinit>"):
            continue
        if method.name.startswith("lambda$") or method.name.startswith("access$"):
            continue
        if method.access & (upindex.ACC_SYNTHETIC | upindex.ACC_BRIDGE):
            continue
        if not (method.access & (upindex.ACC_PUBLIC | upindex.ACC_PROTECTED)):
            continue
        if info.is_enum and (method.access & upindex.ACC_ABSTRACT):
            # enum constants cannot have bodies for abstract members; keep a concrete stub
            abstract = False
        else:
            abstract = bool(method.access & upindex.ACC_ABSTRACT)
        vis = "public" if is_interface else visibility(method.access)
        mods = [vis]
        if method.access & upindex.ACC_STATIC:
            mods.append("static")
        if abstract and not is_interface:
            mods.append("abstract")
        ret = java_type(return_type(method.descriptor), table)
        params = []
        for index, desc in enumerate(param_types(method.descriptor)):
            params.append("%s a%d" % (java_type(desc, table), index))
        name = method.name
        sig = "%s%s %s %s(%s)" % (indent, " ".join(mods), ret, name, ", ".join(params))
        if abstract or is_interface:
            out.append(sig + ";")
        else:
            body = "throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + \" 本成员由 postpass 生成、语义未实现 %s#%s%s\");" % (
                owner_label, name, escape(method.descriptor))
            out.append(sig + " {")
            out.append(indent + "    " + body)
            out.append(indent + "}")
    return out


def ctor_lines(info, table, indent, owner_label, super_args="()", split_super=False):
    out = []
    simple = info.name.rsplit("/", 1)[-1].rsplit("$", 1)[-1]
    for method in info.methods:
        if method.name != "<init>":
            continue
        if method.access & upindex.ACC_SYNTHETIC:
            continue
        params = []
        for index, desc in enumerate(param_types(method.descriptor)):
            params.append("%s a%d" % (java_type(desc, table), index))
        vis = "public"
        body = "throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + \" 本成员由 postpass 生成、语义未实现 %s#<init>%s\");" % (
            owner_label, escape(method.descriptor))
        out.append("%s%s %s(%s) {" % (indent, vis, simple, ", ".join(params)))
        if split_super:
            args_text = super_args.strip()
            if args_text.startswith("(") and args_text.endswith(")"):
                out.append("%s    super" % indent)
                out.append("%s    %s;" % (indent, args_text))
            else:
                out.append("%s    super%s;" % (indent, super_args))
        else:
            out.append("%s    super%s;" % (indent, super_args))
        out.append("%s    %s" % (indent, body))
        out.append("%s}" % indent)
    if not out and not info.is_interface and not info.is_annotation and not info.is_record and not info.is_enum:
        out.append("%sprotected %s() {" % (indent, simple))
        out.append("%s    super();" % indent)
        out.append("%s}" % indent)
    return out


def enum_constant_names(info):
    names = []
    for field in info.fields:
        if not (field.access & upindex.ACC_ENUM):
            continue
        if field.name == "$VALUES":
            continue
        names.append(field.name)
    return names


def enum_ctor_defaults(info, table):
    ctors = [m for m in info.methods if m.name == "<init>"]
    arities = []
    for ctor in ctors:
        ps = param_types(ctor.descriptor)
        arities.append(ps)
    if not arities:
        return []
    if any(len(p) == 0 for p in arities):
        return []
    chosen = min(arities, key=len)
    return [default_literal(p, table) for p in chosen]


def render_full(info, table, resolve_parent=None):
    """Top-level declaration with members; used for missing plan classes (B3/A4)."""
    lines = [header(info, table, False, "")]
    if info.is_annotation:
        lines.append("}")
        return "\n".join(lines)
    if info.is_record:
        for method in info.methods:
            if method.name == "<init>" or method.name.startswith("lambda$"):
                continue
            if method.access & (upindex.ACC_SYNTHETIC | upindex.ACC_BRIDGE):
                continue
            if not (method.access & (upindex.ACC_PUBLIC | upindex.ACC_PROTECTED)):
                continue
            if method.name in {c for c, _ in (info.record_components or [])}:
                continue
            ret = java_type(return_type(method.descriptor), table)
            params = ", ".join("%s a%d" % (java_type(desc, table), i)
                               for i, desc in enumerate(param_types(method.descriptor)))
            mods = [visibility(method.access)]
            if method.access & upindex.ACC_STATIC:
                mods.append("static")
            simple = info.name.rsplit("/", 1)[-1].rsplit("$", 1)[-1]
            body = 'throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 postpass 生成、语义未实现 %s#%s%s");' % (
                info.name, method.name, escape(method.descriptor))
            lines.append("    %s %s %s(%s) {" % (" ".join(mods), ret, method.name, params))
            lines.append("        " + body)
            lines.append("    }")
        lines.append("}")
        return "\n".join(lines)
    if info.is_enum:
        names = enum_constant_names(info)
        args = enum_ctor_defaults(info, table)
        arg_text = "(" + ", ".join(args) + ")" if args else ""
        for idx, name in enumerate(names):
            sep = ";" if idx == len(names) - 1 else ","
            lines.append("    " + name + arg_text + sep)
        if not names:
            lines.append("    ;")
        lines.append("    private %s() { }" % info.name.rsplit("/", 1)[-1].rsplit("$", 1)[-1])
        lines.extend(method_lines(info, table, "    ", info.name))
        lines.append("}")
        return "\n".join(lines)
    if info.is_interface:
        lines.extend(method_lines(info, table, "    ", info.name))
        lines.append("}")
        return "\n".join(lines)
    lines.extend(field_lines(info, table, "    "))
    lines.extend(method_lines(info, table, "    ", info.name))
    # super args: simplest legal choice for stub constructors
    super_args = "()"
    if resolve_parent is not None:
        parent_info = resolve_parent(info.super_name)
        if parent_info is not None:
            parent_ctors = parent_info.ctors()
            if parent_ctors and not any(len(param_types(m.descriptor)) == 0 for m in parent_ctors):
                chosen = min(parent_ctors, key=lambda m: len(param_types(m.descriptor)))
                ps = param_types(chosen.descriptor)
                super_args = "(" + ", ".join(default_literal(p, table) for p in ps) + ")"
    lines.extend(ctor_lines(info, table, "    ", info.name, super_args))
    lines.append("}")
    return "\n".join(lines)


def header_shell(info, table, indent):
    name = info.name.rsplit("/", 1)[-1].rsplit("$", 1)[-1]
    vis = nested_modifier(info, True)
    if info.is_annotation:
        return "%s%s @interface %s {" % (indent, vis, name)
    if info.is_interface:
        return "%s%s interface %s {" % (indent, vis, name)
    if info.is_enum:
        return "%s%s enum %s {" % (indent, vis, name)
    if info.is_record:
        comps = info.record_components or []
        comp_text = ", ".join("%s %s" % (java_type(desc, table), cname) for cname, desc in comps)
        return "%s%s record %s(%s) {" % (indent, vis, name, comp_text)
    static = "static " if True else ""
    return "%s%s %sclass %s {" % (indent, vis, static, name)


def render_nested_shell(info, table, indent):
    """Nested declaration used by the A2/A1/A4 fixed-point shell pass."""
    lines = [header_shell(info, table, indent)]
    if info.is_enum:
        names = enum_constant_names(info)
        args = enum_ctor_defaults(info, table)
        arg_text = "(" + ", ".join(args) + ")" if args else ""
        for idx, name in enumerate(names):
            sep = ";" if idx == len(names) - 1 else ","
            lines.append(indent + "    " + name + arg_text + sep)
        if not names:
            lines.append(indent + "    ;")
        lines.append(indent + "    private %s() {" % info.name.rsplit("/", 1)[-1].rsplit("$", 1)[-1])
        lines.append(indent + "    }")
    elif info.is_record:
        pass
    elif info.is_annotation or info.is_interface:
        pass
    else:
        lines.extend(ctor_lines(info, table, indent + "    ", info.name, "()", split_super=True))
    lines.append(indent + "}")
    return "\n".join(lines)


def web_safe_header(comment):
    return "// postpass UNIM-404: %s\n" % comment
