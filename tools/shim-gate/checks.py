"""20 条守门检查（G01–G20），一一对应 `generator-defects-1223.md` 的缺陷类。

每条检查只回答一件事：**这棵树里现在还有没有这一档缺陷**，命中就给坐标。
思路统一：先用「上游字节」建立事实（类是否存在、抽象/枚举/record、成员表、父类构造器面、嵌套 access），
再用「树里声明了什么」对照。查不到 → 记 `unverified`，不记「没有缺陷」，也不记「命中」。

判据不许放宽：任何一条 fired>0 就是 FAIL。B1（452 条）按固定前缀硬比成员条数，不按百分比。
"""

from __future__ import annotations

import json
import os
import re
import zipfile

import javasrc
import uindex

FAMILIES = {
    "net/minecraftforge": "net/minecraftforge",
    "org/spongepowered": "org/spongepowered",
    "cpw/mods": "cpw/mods",
    "net/fabricmc": "net/fabricmc",
    "org/apache/logging": "org/apache/logging",
    "com/electronwill": "com/electronwill",
    "org/apache/maven": "org/apache/maven",
    "org/apache/tools": "org/apache/tools",
}
JDK_PREFIXES = ("java/", "javax/", "jdk/", "sun/", "com/sun/")
KNOWN_LIB_PREFIXES = ("io/netty/", "com/google/", "org/apache/", "it/unimi/", "com/mojang/", "org/slf4j/",
                      "org/joml/", "org/jetbrains/", "net/minecraft/")
SRG_RE = re.compile(r"\b(?:m|f|p)_\d{2,}_?\w*|\b(?:func|field)_\d+\b")
DESC_TYPE_RE = re.compile(r"L([\w/$]+);")
JAVA_LANG = {"String", "Object", "Integer", "Long", "Boolean", "Byte", "Short", "Character", "Double",
             "Float", "Class", "Throwable", "Exception", "RuntimeException", "IllegalStateException",
             "IllegalArgumentException", "UnsupportedOperationException", "Void", "Number", "CharSequence",
             "Iterable", "Comparable", "Runnable", "Thread", "Error", "Enum", "Record"}


class Hit:
    __slots__ = ("coord", "detail")

    def __init__(self, coord, detail):
        self.coord = coord
        self.detail = detail


class Result:
    def __init__(self, id_, defect, title):
        self.id = id_
        self.defect = defect
        self.title = title
        self.hits: list[Hit] = []
        self.unverified = 0
        self.note = ""
        self.info = ""

    @property
    def fired(self):
        return len(self.hits)

    def add(self, coord, detail):
        self.hits.append(Hit(coord, detail))

    def skip(self, n=1):
        self.unverified += n


class Context:
    def __init__(self, root, tree, index, surface_path=None, plan_path=None, max_coords=5):
        self.root = root
        self.tree = tree
        self.index = index
        self.surface_path = surface_path
        self.plan_path = plan_path
        self.max_coords = max_coords
        self._plan = None
        self._surface = None
        self.extends_cache = {}

    # ---- 输入 ----
    def plan(self):
        if self._plan is None:
            rows = []
            if self.plan_path and os.path.exists(self.plan_path):
                with open(self.plan_path, encoding="utf-8") as handle:
                    header = handle.readline().rstrip("\n").split("\t")
                    idx = {name: i for i, name in enumerate(header)}
                    for line in handle:
                        parts = line.rstrip("\n").split("\t")
                        if len(parts) < len(header):
                            continue
                        rows.append({name: parts[i] for name, i in idx.items()})
            self._plan = rows
        return self._plan

    def surface(self):
        if self._surface is None:
            rows = []
            if self.surface_path and os.path.exists(self.surface_path):
                with open(self.surface_path, encoding="utf-8") as handle:
                    header = handle.readline().rstrip("\n").split("\t")
                    idx = {name: i for i, name in enumerate(header)}
                    for line in handle:
                        parts = line.rstrip("\n").split("\t")
                        if len(parts) < len(header):
                            continue
                        rows.append({name: parts[i] for name, i in idx.items()})
            self._surface = rows
        return self._surface

    # ---- 树 ----
    def generated_line(self, jf, line_no):
        return jf.line_generated_from(line_no)

    def generated_types(self):
        out = []
        for jf in self.tree.files:
            for t in jf.types:
                if t.generated_from or any(m.generated_from for m in t.members):
                    out.append(t)
        return out

    def resolve(self, dotted):
        parts = dotted.split(".")
        for cut in range(len(parts), 0, -1):
            head = "/".join(parts[:cut - 1])
            tail = parts[cut - 1:]
            for join in range(len(tail), 0, -1):
                name = "$".join(tail[:join])
                cand = (head + "/" if head else "") + name
                if (cand in self.tree.decls or self.index.lookup(cand) is not None
                        or cand in self.index.lib_names):
                    return cand
        return None

    def super_calls_in(self, decl):
        jf = None
        for f in self.tree.files:
            if f.rel == decl.file:
                jf = f
                break
        if jf is None:
            return []
        end = decl.end_line or decl.line
        calls = [c for c in jf.super_calls() if decl.line <= c[1] <= end]
        return calls

    def parent_internal(self, dotted, owner=None):
        internal = self.resolve(dotted)
        if internal:
            return internal
        as_path = dotted.replace(".", "/")
        if owner is not None and "/" not in dotted:
            pkg = owner.fqn.rsplit("/", 1)[0] if "/" in owner.fqn else ""
            cand = (pkg + "/" if pkg else "") + dotted
            if cand in self.tree.decls or self.index.lookup(cand) is not None:
                return cand
        if self.index.lookup(as_path) is not None or as_path in self.tree.decls:
            return as_path
        return None

    def provided_elsewhere(self, internal):
        """这个类型是否由编译面/运行面本身提供（原版 jar、libs）——那种不需要我们声明。"""
        return internal in self.index.mc or internal in self.index.lib_names

    def coord(self, decl, extra=""):
        return f"{decl.file}:{decl.line}{(' ' + extra) if extra else ''}"


def public_methods(info):
    out = []
    for name, desc, access in info.methods:
        if not (access & uindex.ACC_PUBLIC):
            continue
        if access & (uindex.ACC_BRIDGE | uindex.ACC_SYNTHETIC):
            continue
        if name in ("<clinit>",):
            continue
        out.append((name, desc))
    return out


def desc_arity(desc):
    m = re.match(r"\(([^)]*)\)", desc or "")
    if not m:
        return None
    params = m.group(1)
    count, i = 0, 0
    while i < len(params):
        ch = params[i]
        if ch == "[":
            i += 1
            continue
        if ch == "L":
            j = params.find(";", i)
            if j < 0:
                return None
            count += 1
            i = j + 1
            continue
        count += 1
        i += 1
    return count


def generated_refs(ctx):
    """所有出现在生成行里的点号类型引用：[(raw, file:line)]"""
    out = []
    for jf in ctx.tree.files:
        if jf.generated_from is None and not jf.regions:
            continue
        for raw, line in jf.type_refs():
            if ctx.generated_line(jf, line) is None:
                continue
            out.append((raw, f"{jf.rel}:{line}"))
    return out


def gen_lines(ctx):
    for jf in ctx.tree.files:
        if jf.generated_from is None and not jf.regions:
            continue
        for idx, line in enumerate(jf.lines, start=1):
            if ctx.generated_line(jf, idx) is not None:
                yield jf, idx, line


# ---------------------------------------------------------------- G01
def g01_nested_enums(ctx):
    r = Result("G01", "A1", "嵌套枚举整类缺失（引用得到、树里没有）")
    expected = {}
    for raw, coord in generated_refs(ctx):
        internal = ctx.resolve(raw)
        if not internal or "$" not in internal:
            continue
        if ctx.provided_elsewhere(internal):
            continue
        info = ctx.index.upstream.get(internal)
        if info is None or not info.is_enum:
            continue
        expected.setdefault(internal, coord)
    for row in ctx.plan():
        cls = row.get("class", "")
        if not cls.startswith(tuple(f + "/" for f in FAMILIES)):
            continue
        info = ctx.index.upstream.get(cls)
        if info is not None and info.is_enum and "$" in cls and row.get("bucket", "").startswith("GENERABLE"):
            expected.setdefault(cls, "plan.tsv")
    for internal, coord in sorted(expected.items()):
        if ctx.tree.decl(internal) is None:
            r.add(coord, f"{internal.replace('/', '.').replace('$', '.')} 是上游嵌套枚举，树里没有声明")
    return r


# ---------------------------------------------------------------- G02
def g02_nested_types(ctx):
    r = Result("G02", "A2", "嵌套类型（$）被引用但没声明")
    expected = {}
    for raw, coord in generated_refs(ctx):
        internal = ctx.resolve(raw)
        if not internal or "$" not in internal:
            continue
        if ctx.provided_elsewhere(internal):
            continue
        info = ctx.index.upstream.get(internal)
        if info is None or info.is_enum:
            continue
        expected.setdefault(internal, coord)
    for internal, coord in sorted(expected.items()):
        if ctx.tree.decl(internal) is None:
            r.add(coord, f"{internal} 被引用，但树里既没有嵌套声明也没有壳")
    return r


# ---------------------------------------------------------------- G03
def g03_enum_bodies(ctx):
    r = Result("G03", "A3", "枚举类体残缺（没有常量 / 常量漏了实参）")
    for t in ctx.tree.files and ctx.generated_types():
        if t.kind != "enum":
            continue
        if not t.enum_constants:
            r.add(ctx.coord(t), f"{t.simple} 生成为空枚举，上游有常量")
            continue
        ctors = {c.arity for c in t.ctors()}
        needs_args = any(a > 0 for a in ctors) and 0 not in ctors
        if needs_args:
            for name, a in t.enum_constants:
                if a == 0:
                    r.add(ctx.coord(t, f"#{name}"), f"常量 {name} 没带构造实参，而本枚举构造器形参 {sorted(ctors)}")
    return r


# ---------------------------------------------------------------- G04
def g04_records(ctx):
    r = Result("G04", "A4", "record 未按 record 声明")
    expected = {}
    for raw, coord in generated_refs(ctx):
        internal = ctx.resolve(raw)
        if not internal:
            continue
        if ctx.provided_elsewhere(internal):
            continue
        info = ctx.index.upstream.get(internal)
        if info is not None and info.is_record:
            expected.setdefault(internal, coord)
    for row in ctx.plan():
        cls = row.get("class", "")
        if not cls.startswith(tuple(f + "/" for f in FAMILIES)):
            continue
        info = ctx.index.upstream.get(cls)
        if info is not None and info.is_record and row.get("bucket", "").startswith("GENERABLE"):
            expected.setdefault(cls, "plan.tsv")
    for internal, coord in sorted(expected.items()):
        decl = ctx.tree.decl(internal)
        if decl is None:
            r.add(coord, f"{internal} 是上游 record，树里没有声明")
        elif decl.kind != "record":
            r.add(ctx.coord(decl), f"{internal} 上游是 record，生成成了 {decl.kind}")
    return r


# ---------------------------------------------------------------- G05
def g05_static_fields(ctx):
    r = Result("G05", "A5", "公开静态字段没写（无 ConstantValue 的可变静态字段）")
    for t in ctx.generated_types():
        info = ctx.index.upstream.get(t.fqn)
        if info is None or info.is_enum:
            continue
        declared = {m.name for m in t.fields()}
        for name, desc, access, has_const in info.fields:
            if not (access & uindex.ACC_PUBLIC and access & uindex.ACC_STATIC):
                continue
            if access & uindex.ACC_SYNTHETIC or has_const:
                continue
            if name in ("$VALUES",):
                continue
            if name not in declared:
                r.add(ctx.coord(t, f"#{name}"), f"上游 public static {name} {desc}，树里没有这个字段")
    return r


# ---------------------------------------------------------------- G06
def g06_abstract_surface(ctx):
    r = Result("G06", "A6", "抽象面丢了（类该 abstract 没 abstract / 无体方法缺 abstract）")
    for t in ctx.generated_types():
        if t.kind == "class":
            info = ctx.index.upstream.get(t.fqn)
            if info is not None and info.is_abstract and not info.is_interface and not info.is_enum:
                if "abstract" not in t.mods:
                    r.add(ctx.coord(t), f"{t.simple} 上游是 abstract class，生成成了非 abstract")
            if "abstract" not in t.mods:
                abstract_methods = [m for m in info.methods if (m[2] & uindex.ACC_ABSTRACT)] if info else []
                declared = {m.name for m in t.methods()}
                for name, desc, access in abstract_methods:
                    if access & (uindex.ACC_BRIDGE | uindex.ACC_SYNTHETIC):
                        continue
                    if name not in declared:
                        r.add(ctx.coord(t, f"#{name}"), f"父/自家抽象方法 {name}{desc} 没落地，而类是具体的")
                        break
        if t.kind in ("class", "enum", "record"):
            for m in t.methods():
                if m.has_body:
                    continue
                if {"abstract", "native"} & m.mods:
                    continue
                r.add(ctx.coord(t, f"#{m.name}"), f"{m.name} 无方法体也没 abstract（javac 会拒）")
    return r


# ---------------------------------------------------------------- G07
def g07_b1_prefix(ctx):
    r = Result("G07", "B1", "固定前缀成员回归（net/fabricmc/fabric/api/networking/v1 全部公开方法）")
    expect_path = getattr(ctx, "expect_b1", None) or os.path.join(
        os.path.dirname(os.path.abspath(__file__)), "expect", "b1-fabric-api.json")
    if not os.path.exists(expect_path):
        r.skip(1)
        r.note = "缺 `expect/b1-fabric-api.json`（用 `make_expect.py` 从上游字节生成并钉 sha256）"
        return r
    with open(expect_path, encoding="utf-8") as handle:
        expect = json.load(handle)
    manifest_sha = ctx.index.upstream_sha.get(expect.get("coordinate", ""), "")
    if manifest_sha and expect.get("jar_sha256") and manifest_sha != expect["jar_sha256"]:
        r.add("expect/b1-fabric-api.json", "期望表钉的 jar sha256 与清单不符（期望表过期，必须重出）")
        return r
    for cls, members in sorted(expect["classes"].items()):
        decl = ctx.tree.decl(cls)
        if decl is None:
            for name, desc in members:
                r.add(f"{cls}#{name}", f"整类缺失（期望方法 {name}{desc}）")
            continue
        have = {(m.name, m.arity) for m in decl.methods()}
        for name, desc in members:
            a = desc_arity(desc)
            if a is None:
                continue
            if (name, a) not in have and not any(n == name for n, _a in have) is False:
                pass
            if (name, a) not in have:
                r.add(f"{decl.file}:{decl.line} #{name}", f"{cls} 缺 {name}{desc}（形参 {a}）")
    return r


# ---------------------------------------------------------------- G08
def g08_ctor_surface(ctx):
    r = Result("G08", "B2", "父类构造器面（本仓父类）与 super(...) 对不上 / JDK 父类被误判跳过")
    for t in ctx.generated_types():
        if t.kind in ("interface", "enum"):
            continue
        parents = [p for p in t.extends if p not in ("Object",)]
        if not parents:
            continue
        internal = ctx.parent_internal(parents[0], t) or ""
        parent = ctx.tree.decl(internal)
        upstream = ctx.index.upstream.get(internal)
        if parent is not None and parent.kind == "interface":
            continue
        if parent is not None:
            if parent.ctors():
                arities = {c.arity for c in parent.ctors()}
            elif upstream is not None and upstream.ctors():
                arities = {desc_arity(d) for _n, d in upstream.ctors()} - {None}
                if 0 not in arities:
                    r.add(ctx.coord(parent), f"{parent.simple} 生成物里没写构造器，而上游有 {sorted(arities)} 参构造器（子类 super 无处可落）")
            else:
                arities = {0}
        elif upstream is not None:
            arities = {desc_arity(d) for _n, d in upstream.ctors()} - {None} or {0}
        else:
            r.skip(1)
            continue
        calls = ctx.super_calls_in(t)
        if calls:
            for a, line in calls:
                if arities and a not in arities:
                    r.add(f"{t.file}:{line}", f"super({a} 参) 在父类 {parents[0]} 上没有对应构造器（有 {sorted(arities)}）")
        elif 0 not in arities:
            r.add(ctx.coord(t), f"没有显式 super(...)，父类 {parents[0]} 又没有无参构造器（有 {sorted(arities)}）")

    # B2 后半：父类是 JDK 类型的上游类，不许被「无无参构造器」判据误判跳过
    plan_classes = {row.get("class", "") for row in ctx.plan() if row.get("bucket", "").startswith("GENERABLE")}
    for cls in sorted(plan_classes):
        info = ctx.index.upstream.get(cls)
        if info is None or not info.super_name or "$" in cls:
            continue
        if info.super_name in ("java/lang/Object", "java/lang/Record"):
            continue
        if not info.super_name.startswith(("java/", "javax/")):
            continue
        if ctx.tree.decl(cls) is None:
            r.add(cls, f"父类是 {info.super_name}，计划里可生成，但树里被跳过（这就是「判据过窄」那一档）")
    return r


# ---------------------------------------------------------------- G09
def g09_known_judgement(ctx):
    r = Result("G09", "B3", "类型存在性判错（凭空造类型 / 非法类名）")
    for jf in ctx.tree.generated_files:
        for t in jf.types:
            if t.generated_from is None:
                continue
            if not re.match(r"^[A-Za-z_$][\w$]*$", t.simple):
                r.add(f"{jf.rel}:{t.line}", f"非法类型名 {t.simple!r}")
            if t.fqn.startswith(("dev/unimute/",)):
                continue
            if ctx.index.lookup(t.fqn) is None and t.fqn not in ctx.tree.decls:
                continue
            if ctx.index.lookup(t.fqn) is None:
                r.add(f"{jf.rel}:{t.line}", f"{t.fqn} 上游没有这个类型（凭空生成）")

    # B3/B4 后半：互相引用的计划类型必须两边都在（单遍「依赖先就绪」会判死成对的类）
    rows = ctx.plan()
    if not rows:
        r.skip(1)
        return r
    owners = {row.get("class", "") for row in rows}
    declared = set(ctx.tree.decls)
    pairs = set()
    for row in rows:
        cls = row.get("class", "")
        if cls not in declared:
            continue
        for dep in DESC_TYPE_RE.findall(row.get("descriptor", "") or ""):
            if "$" in cls or "$" in dep:
                continue
            if dep in owners and dep != cls and dep not in declared:
                pairs.add((cls, dep))
    for cls, dep in sorted(pairs):
        r.add(dep, f"{dep} 与 {cls} 互相引用（两者都在计划里），但 {dep} 没生成——单遍排序把它判死了")
    return r


# ---------------------------------------------------------------- G10
def g10_false_needs_human(ctx):
    r = Result("G10", "B4", "假 NEEDS_HUMAN（说类型解析不到，实际查得到）")
    rows = ctx.plan()
    if not rows:
        r.skip(1)
        r.note = "没有 plan.tsv"
        return r
    excuse = ("类型解析不到", "父类型解析不到", "复核阶段类型不存在", "types-unresolved", "unknown-type")
    for row in rows:
        if row.get("bucket") != "NEEDS_HUMAN":
            continue
        reason = row.get("reason", "")
        if not any(word in reason for word in excuse):
            continue
        types = DESC_TYPE_RE.findall(row.get("descriptor", "") or "")
        if not types:
            continue
        unresolved = [t for t in types if ctx.index.lookup(t) is None and ctx.tree.decl(t) is None
                      and not t.startswith(JDK_PREFIXES)]
        if not unresolved:
            r.add(f"{row.get('class')}#{row.get('member')}", f"以「{reason[:28]}」记人工，但 {', '.join(types)} 都查得到")
    return r


# ---------------------------------------------------------------- G11
ERASE_INNER = re.compile(r"<[^<>]*>")
ANN_RE = re.compile(r"@[\w$.]+(?:\([^)]*\))?")
PARAM_NAME_RE = re.compile(r"\s+[A-Za-z_$][\w$]*\s*$")


def erase_type(jf, text):
    """把一个形参类型擦成「可比较的类型名」：去注解、去泛型、数组留后缀、简单名按 import 还原成全名。

    擦除口径与 javac 一致的地方：泛型实参一律不进签名（`List` 与 `List<Pair<..>>` 同签名、
    `class_485` 与 `class_485<?>` 同签名），数组维度保留，varargs 等价于一维数组。
    """
    t = ANN_RE.sub(" ", text)
    t = re.sub(r"final", " ", t)
    t = PARAM_NAME_RE.sub("", t).strip()
    t = t.replace("...", "[]")
    prev = None
    while prev != t:
        prev = t
        t = ERASE_INNER.sub("", t)
    t = re.sub(r"\s+", "", t)
    suffix = ""
    while t.endswith("[]"):
        suffix += "[]"
        t = t[:-2]
    if not t:
        return "?"
    if "." in t:
        return t.replace(".", "/") + suffix
    if t in jf.imports:
        return jf.imports[t].replace(".", "/") + suffix
    if t in JAVA_LANG or (jf.wildcard_imports and f"java.lang.{t}"):
        return "java/lang/" + t + suffix
    local = None
    for decl in jf.types:
        if decl.simple == t:
            local = decl.fqn
            break
    if local:
        return local + suffix
    if jf._package:
        return jf._package.replace(".", "/") + "/" + t + suffix
    return t + suffix


def erased_signature(jf, member):
    params = [erase_type(jf, p) for p in javasrc.split_top_level(member.params_raw or "")]
    name = "<init>" if member.kind == "ctor" else member.name
    return name, tuple(p for p in params if p and p != "?")


def g11_duplicate_signatures(ctx):
    r = Result("G11", "B5", "擦除后同签名重复声明（生成/追加 vs 同文件既有成员，构造器单独一档）")
    for jf in ctx.tree.files:
        for t in jf.types:
            buckets = {}
            for m in t.members:
                if m.is_field:
                    continue
                key = erased_signature(jf, m)
                buckets.setdefault(key, []).append(m)
            for key, group in buckets.items():
                if len(group) < 2:
                    continue
                if not any(m.generated_from is not None for m in group):
                    continue
                kill = "ctor" if key[0] == "<init>" else "method"
                first = group[0]
                for m in group:
                    if m.generated_from is None:
                        continue
                    others = [x for x in group if x is not m]
                    o = others[0]
                    desc = "(" + ",".join(key[1]) + ")"
                    r.add(f"{jf.rel}:{m.line}",
                          f"{kill} owner={t.fqn} member={key[0]} desc={desc} 与 {jf.rel}:{o.line}"
                          f"（{'手写' if o.generated_from is None else '生成'}）重复")
    return r


# ---------------------------------------------------------------- G12
def g12_surface_coverage(ctx):
    r = Result("G12", "B6", "整表面覆盖（族 × 计划成员：生成到位没有）")
    rows = ctx.plan()
    if not rows:
        r.skip(1)
        r.note = "没有 plan.tsv"
        return r
    fam_total, fam_have = {}, {}
    for row in rows:
        bucket = row.get("bucket", "")
        if not bucket.startswith("GENERABLE"):
            continue
        cls = row.get("class", "")
        fam = cls.split("/")[0] + "/" + (cls.split("/")[1] if "/" in cls else "")
        fam_total[fam] = fam_total.get(fam, 0) + 1
        decl = ctx.tree.decl(cls)
        if decl is None:
            continue
        name = row.get("member", "")
        a = desc_arity(row.get("descriptor", ""))
        members = decl.ctors() if name == "<init>" else decl.methods()
        if any(m.name == name and (a is None or m.arity == a) for m in members):
            fam_have[fam] = fam_have.get(fam, 0) + 1
    for fam, total in sorted(fam_total.items()):
        have = fam_have.get(fam, 0)
        if have < total:
            r.add(fam, f"计划可生成 {total} 条，树里有 {have} 条（{have * 100 // max(total, 1)}%）")
    return r


# ---------------------------------------------------------------- G13
def g13_prefix_coverage(ctx):
    r = Result("G13", "C1", "前缀覆盖（四个族各出 ≥1 类 / 清单供面）")
    families = {"net/minecraftforge": 0, "org/spongepowered": 0, "cpw/mods": 0,
                "net/fabricmc": 0, "org/apache/logging": 0}
    for jf in ctx.tree.generated_files:
        for fam in families:
            if f"/{fam}/" in jf.rel:
                families[fam] += 1
    for fam, count in families.items():
        if count == 0:
            r.add(f"src/main/java/{fam}", "这个族一个生成物都没有（整族被判 not-a-shim-prefix 或没跑）")
    for fam in ("net/minecraftforge", "org/spongepowered", "net/fabricmc", "org/apache/logging"):
        if not any(name.startswith(fam + "/") for name in ctx.index.upstream):
            r.add("tools/shim-surface/upstream-src.manifest", f"清单里没有 `{fam}` 的 jar")
    return r


# ---------------------------------------------------------------- G14
def g14_srg_names(ctx):
    r = Result("G14", "C2", "生成物里出现 SRG/混淆成员名")
    for jf, idx, line in gen_lines(ctx):
        for m in SRG_RE.finditer(line):
            r.add(f"{jf.rel}:{idx}", f"成员名形如 SRG：{m.group(0)}")
    return r


# ---------------------------------------------------------------- G15
def g15_mc_parent_ctors(ctx):
    r = Result("G15", "C3", "原版父类的构造器面没核（super 形参对不上 class_*）")
    if not ctx.index.mc:
        r.skip(1)
        r.note = "原版 jar 没读到"
        return r
    for t in ctx.generated_types():
        if t.kind in ("interface", "enum") or not t.extends:
            continue
        parent_name = t.extends[0]
        internal = ctx.parent_internal(parent_name, t) or ""
        info = ctx.index.mc.get(internal)
        if info is None:
            continue
        arities = {desc_arity(d) for _n, d in info.ctors()}
        calls = ctx.super_calls_in(t)
        if not arities:
            r.skip(1)
            continue
        if calls:
            for a, line in calls:
                if a not in arities:
                    r.add(f"{t.file}:{line}", f"super({a} 参)：原版父类 {internal} 的构造器形参是 {sorted(x for x in arities if x is not None)}")
        elif 0 not in arities:
            r.add(ctx.coord(t), f"隐式 super()，原版父类 {internal} 没有无参构造器")
    return r


# ---------------------------------------------------------------- G16
def g16_unknown_parent(ctx):
    r = Result("G16", "C4", "父类型不在任何索引里（判「一定在」但编译面没有）")
    for t in ctx.generated_types():
        for dotted in list(t.extends) + list(t.implements):
            base = re.sub(r"<.*", "", dotted).strip()
            if not base or base in ("Object",):
                continue
            internal = ctx.resolve(base)
            if internal is not None:
                continue
            as_path = base.replace(".", "/")
            if as_path.startswith(JDK_PREFIXES):
                continue
            if as_path.startswith(KNOWN_LIB_PREFIXES):
                r.add(ctx.coord(t), f"父/接口 {base} 不在上游索引、原版 jar、编译面 libs 与树里任何一处")
    return r


# ---------------------------------------------------------------- G17
def g17_private_nested(ctx):
    r = Result("G17", "C5", "引用私有嵌套类型（外层可写、内层不可访问）")
    if not ctx.index.mc:
        r.skip(1)
        return r
    seen = set()
    for raw, coord in generated_refs(ctx):
        internal = ctx.resolve(raw)
        if not internal or "$" not in internal:
            continue
        info = ctx.index.mc.get(internal)
        if info is None:
            continue
        flags = info.inner.get(internal)
        access = flags[0] if flags else info.access
        if not (access & (uindex.ACC_PRIVATE | uindex.ACC_PROTECTED)):
            continue
        if ctx.tree.decl(internal) is not None:
            continue
        if internal in seen:
            continue
        seen.add(internal)
        r.add(coord, f"{internal} 在原版 jar 里是 {'private' if access & uindex.ACC_PRIVATE else 'protected'} 嵌套类型，树里没有声明")
    return r


# ---------------------------------------------------------------- G18
def g18_inputs(ctx):
    r = Result("G18", "C7", "输入缺件被静默跳过（族为 0 行 / jar 缺席 / 前缀无面表）")
    for coordinate, note in ctx.index.missing:
        r.add(coordinate, note)
    present = {}
    for name in ctx.index.upstream:
        for fam in FAMILIES:
            if name.startswith(fam + "/"):
                present[fam] = present.get(fam, 0) + 1
    for fam in FAMILIES:
        if fam in ("org/apache/maven", "org/apache/tools"):
            continue
        if present.get(fam, 0) == 0:
            r.add(fam, "上游索引里这个族 0 个类（面表/清单缺件）")
    if ctx.index.upstream and not any(n.startswith("net/fabricmc/loader/") for n in ctx.index.upstream):
        r.add("net/fabricmc/loader", "fabric-loader 一类都没进索引")
    if ctx.plan():
        classes = [row.get("class", "") for row in ctx.plan()]
        for fam in ("net/fabricmc/fabric", "net/minecraftforge", "org/spongepowered"):
            if not any(cls.startswith(fam + "/") for cls in classes):
                r.add(fam, "plan 对这个前缀 0 行（缺族静默）")
    return r


# ---------------------------------------------------------------- G19
def g19_render_shapes(ctx):
    r = Result("G19", "D2", "渲染形态（$ 换成 . / 重复类 / 桥方法 / 擦除桥缺失）")
    # D7 重复声明
    seen = {}
    for jf in ctx.tree.files:
        for t in jf.types:
            if t.fqn in seen and seen[t.fqn] != f"{jf.rel}:{t.line}":
                r.add(f"{jf.rel}:{t.line}", f"重复声明 {t.fqn}（另一处 {seen[t.fqn]}）")
            else:
                seen[t.fqn] = f"{jf.rel}:{t.line}"

    # D6 `Outer.Inner` 指向的是顶层 `Outer$Inner` 文件
    for raw, coord in generated_refs(ctx):
        parts = raw.split(".")
        if len(parts) < 2:
            continue
        internal = ctx.resolve(raw)
        if not internal or "$" not in internal:
            continue
        decl = ctx.tree.decl(internal)
        if decl is None:
            continue
        if "$" in decl.simple:
            r.add(coord, f"{raw} 写成了点号，但树里是顶层 {decl.simple}（javac 解析不到）")

    # D3 把桥/合成方法当可生成
    for t in ctx.generated_types():
        info = ctx.index.upstream.get(t.fqn)
        if info is None:
            continue
        bridges = {(n, desc_arity(d)) for n, d, a in info.methods if a & (uindex.ACC_BRIDGE | uindex.ACC_SYNTHETIC)}
        jf_of_t = next((f for f in ctx.tree.files if f.rel == t.file), None)
        for m in t.methods():
            if m.generated_from is None:
                continue
            if (m.name, m.arity) not in bridges:
                continue
            params = [erase_type(jf_of_t, prm) for prm in javasrc.split_top_level(m.params_raw or "")] if jf_of_t else []
            if params and all(prm == "java/lang/Object" for prm in params):
                r.add(f"{t.file}:{m.line}",
                      f"{t.simple}#{m.name}({', '.join(['Object'] * len(params))}) 是上游 bridge/synthetic 的擦除形态，"
                      f"javac 自己会生成，写出来会与泛型签名冲突")

    # D2 泛型擦除后的桥
    for t in ctx.generated_types():
        ifaces = " ".join(t.implements + t.extends)
        if not re.search(r"\b(Comparable|Comparator)\b", ifaces):
            continue
        methods = t.methods()
        want = "compareTo" if "Comparable" in ifaces else "compare"
        if not any(m.name == want and m.arity == (1 if want == "compareTo" else 2) for m in methods):
            r.add(ctx.coord(t), f"实现 {want} 的面但没写擦除后的桥")
    return r


# ---------------------------------------------------------------- G20
def g20_provenance(ctx):
    r = Result("G20", "E1", "生成物自证与工具面（头里的 jar sha256 对不上 / 有弃权 / 工具靠 exclude 藏着）")
    header_re = re.compile(r"(?P<coord>\S+)\s+sha256=(?P<sha>[0-9a-f]{64})")
    for jf in ctx.tree.generated_files:
        m = header_re.search(jf.generated_from or "")
        if not m:
            r.add(f"{jf.rel}:1", f"生成头里没有「坐标 + 64 位 sha256」：{jf.generated_from!r}")
            continue
        coord, sha = m.group("coord"), m.group("sha")
        expected = ctx.index.upstream_sha.get(coord)
        if expected is None:
            r.add(f"{jf.rel}:1", f"头里的坐标 {coord} 不在上游清单里")
        elif expected != sha:
            r.add(f"{jf.rel}:1", f"头里 sha256={sha[:12]} 与清单 {expected[:12]} 不符")
        actual = ctx.index.jar_sha.get(coord)
        if actual and actual != sha:
            r.add(f"{jf.rel}:1", f"头里 sha256={sha[:12]} 与本机实测 jar {actual[:12]} 不符")
    for jf, idx, line in gen_lines(ctx):
        if "@ExplicitAbstain" in line:
            r.add(f"{jf.rel}:{idx}", "生成行里出现 @ExplicitAbstain")
    # E1：四个子命令都在
    tool_text = ""
    tool_name = "shim_gen.py"
    tool_path = os.path.join(ctx.root, "tools", "shim-gen", tool_name)
    if os.path.exists(tool_path):
        with open(tool_path, encoding="utf-8", errors="replace") as handle:
            tool_text = handle.read()
    if tool_text:
        for verb in ("generate", "check", "inventory", "selftest"):
            if verb not in tool_text:
                r.add(f"tools/shim-gen/{tool_name}", f"没有 `{verb}` 子命令")
    else:
        r.skip(1)

    # E2：仓里只有一份生成器
    legacy = os.path.join(ctx.root, "tools", "shimgen", "shimgen.py")
    canonical = os.path.join(ctx.root, "tools", "shim-gen", "shim_gen.py")
    if os.path.exists(legacy) and os.path.exists(canonical):
        r.add("tools/shimgen/shimgen.py", "仓里有两份生成器（旧 tools/shimgen 与 tools/shim-gen 并存）")

    exclude = os.path.join(ctx.root, ".git", "info", "exclude")
    if os.path.exists(exclude):
        with open(exclude, encoding="utf-8", errors="replace") as handle:
            body = handle.read()
        if "shim-gen" in body:
            r.add(".git/info/exclude", "生成器仍被本地 exclude 藏着（不在主干上一次装好）")
    else:
        r.skip(1)
    return r


# ---------------------------------------------------------------- G22
VERSION_JAR_HINTS = (
    ("1.20.1", ("libs/minecraft-1.20.1-intermediary.jar",
                "~/.capy/work/clibs2/intermediary-1.20.1.jar")),
    ("1.21.1", ("libs/minecraft-1.21.1-intermediary.jar",
                "~/.capy/work/clibs2/intermediary-1.21.1.jar",
                "~/.capy/work/client-libs-flat/intermediary-1.21.1.jar")),
)
CROSS_VERSION_NAMES = ("mapping-cross-version.tsv",)


def _find_table(ctx, names):
    candidates = []
    plan_dir = os.path.dirname(ctx.plan_path) if getattr(ctx, "plan_path", None) else ""
    for name in names:
        if plan_dir:
            candidates.append(os.path.join(plan_dir, name))
        candidates += [
            os.path.join(ctx.root, name),
            os.path.join(ctx.root, "libs", "version-tables", name),
            os.path.join(ctx.root, "libs", "shim-surface", name),
            os.path.join(ctx.root, "docs", name),
            os.path.expanduser(f"~/.capy/artifacts/captain-p1knad/handoffs/xversion/{name}"),
            os.path.expanduser(f"~/.capy/artifacts/captain-p1knad/handoffs/UNIM-383/{name}"),
            os.path.expanduser(f"~/.capy/artifacts/captain-p1knad/handoffs/UNIM-384/{name}"),
            os.path.expanduser(f"~/.capy/artifacts/captain-p1knad/handoffs/UNIM-386/{name}"),
            os.path.expanduser(f"~/.capy/artifacts/captain-p1knad/handoffs/UNIM-400/{name}"),
            os.path.expanduser(f"~/.capy/artifacts/captain-p1knad/handoffs/UNIM-399/{name}"),
        ]
    return _first(candidates)


def _first(paths):
    for path in paths:
        if os.path.exists(path):
            return path
    return None


def _rows(path):
    with open(path, encoding="utf-8") as handle:
        header = handle.readline().rstrip("\n").split("\t")
        rows = []
        for line in handle:
            parts = line.rstrip("\n").split("\t")
            if len(parts) < len(header):
                parts += [""] * (len(header) - len(parts))
            rows.append(dict(zip(header, parts)))
    return rows


def _version_index(path):
    index = uindex.Index()
    for name, blob, _label in uindex.iter_jar_classes(path):
        info = uindex.parse_class(blob, "mc")
        if info is not None:
            index.mc[info.name] = info
    return index


def g22_cross_version(ctx):
    r = Result("G22", "X1", "跨版本映射自证（声明可复用的成员必须在每个声明版本的上游字节里一致）")
    table = _find_table(ctx, CROSS_VERSION_NAMES)
    if table is None:
        r.skip(1)
        r.note = "`mapping-cross-version.tsv` 还没交付（表一出现这条检查就生效）"
        return r
    rows = _rows(table)
    version_cols = [c for c in (rows[0].keys() if rows else []) if re.match(r"^\d+\.\d+", c)]
    if not version_cols:
        r.skip(1)
        r.note = f"{table} 没有版本列（列：{list(rows[0].keys()) if rows else []}）"
        return r
    indexes, missing = dict(getattr(ctx, "version_indexes", None) or {}), []
    for version in version_cols:
        if version in indexes:
            continue
        hints = dict(VERSION_JAR_HINTS).get(version, ())
        path = _first([os.path.expanduser(h) for h in hints])
        if path:
            indexes[version] = _version_index(path)
        else:
            missing.append(version)
    if not indexes:
        r.skip(1)
        r.note = "本机没有这些版本的上游字节，无法核对：" + ", ".join(missing)
        return r
    for row in rows:
        cls = row.get("class") or row.get("owner") or ""
        member = row.get("member") or ""
        desc = row.get("descriptor") or ""
        for version, index in indexes.items():
            flag = (row.get(version) or "").strip().lower()
            if flag in ("", "0", "no", "n", "-", "否"):
                continue
            info = index.mc.get(cls)
            if info is None:
                r.add(f"{cls}#{member}", f"{version}：类在上游字节里不存在（表说可复用）")
                continue
            found = [d for n, d, _a in info.methods if n == member] + \
                    ["" for n, _d, _a, _c in info.fields if n == member]
            if not found:
                r.add(f"{cls}#{member}", f"{version}：成员不存在（表说可复用）")
            elif desc and desc not in found and member not in [n for n, _d, _a, _c in info.fields]:
                r.add(f"{cls}#{member}{desc}", f"{version}：描述符不一致（该版有 {', '.join(found)}）")
    if missing:
        r.unverified += len(missing)
        r.note = (r.note + "; " if r.note else "") + "这些版本没有字节，未核：" + ", ".join(missing)
    return r


# ---------------------------------------------------------------- G23
def g23_single_source(ctx):
    r = Result("G23", "X2", "单源表自证（声明只由一份上游供面的成员，字节里确实只在一份里）")
    table = _find_table(ctx, ("shim-single-source.tsv",))
    if table is None:
        r.skip(1)
        r.note = "`shim-single-source.tsv` 还没交付（表一出现这条检查就生效）"
        return r
    rows = _rows(table)
    for row in rows:
        cls = row.get("class") or row.get("owner") or ""
        member = row.get("member") or ""
        coord = row.get("coordinate") or row.get("source") or ""
        holders = [name for name, info in ctx.index.upstream.items()
                   if name == cls and any(n == member for n, _d, _a in info.methods)]
        if not holders:
            r.add(f"{cls}#{member}", "表里声明的类/成员在上游索引里不存在")
            continue
        sources = {ctx.index.sources.get(name) for name in holders}
        if len(sources) > 1:
            r.add(f"{cls}#{member}", f"实际有 {len(sources)} 份上游供面：{', '.join(sorted(x for x in sources if x))}")
        elif coord and sources and coord not in sources:
            r.add(f"{cls}#{member}", f"表说来自 {coord}，字节里来自 {sources.pop()}")
    return r


# ---------------------------------------------------------------- G24
def g24_needs_human_log(ctx):
    r = Result("G24", "X3", "needs-human 逐行有跳过原因（生成器日志里必须找得到那行）")
    log_path = getattr(ctx, "gen_log", None)
    table = _find_table(ctx, ("needs-human.tsv",))
    if table is None:
        r.skip(1)
        r.note = "没有 needs-human.tsv"
        return r
    rows = _rows(table)
    if not log_path or not os.path.exists(log_path):
        r.skip(1)
        r.note = f"没给生成器日志（--gen-log），{len(rows)} 行未核"
        return r
    with open(log_path, encoding="utf-8", errors="replace") as handle:
        log = handle.read()
    for row in rows:
        cls, member = row.get("class", ""), row.get("member", "")
        reason = row.get("reason", "").split(":")[0]
        key = f"{cls}#{member}"
        if key not in log and f"{cls}" not in log:
            r.add(key, f"日志里没有这一行的跳过原因（表里写的是 {reason}）")
        elif reason and reason not in log:
            r.add(key, f"日志里没有原因 `{reason}`")
    return r


# ---------------------------------------------------------------- G25
def g25_ledger_balance(ctx):
    r = Result("G25", "X4", "账本对平（needs-human + 自动生成 + 明确排除 == 面上的行）")
    plan = ctx.plan()
    if not plan:
        r.skip(1)
        r.note = "没有 plan.tsv"
        return r
    buckets = {}
    for row in plan:
        buckets[row.get("bucket", "?")] = buckets.get(row.get("bucket", "?"), 0) + 1
    base = os.path.dirname(ctx.plan_path) if ctx.plan_path else ""
    nh_path = _first([os.path.join(base, "needs-human.tsv")])
    if not nh_path:
        r.skip(1)
        r.note = "缺 needs-human.tsv，三数无法对平"
        return r
    nh = len(_rows(nh_path))

    # 自动生成的行 = 计划里「可生成」的行中，成员真的在树里的那些（逐行核，不用汇总表自述）
    delivered = 0
    for row in plan:
        if not row.get("bucket", "").startswith("GENERABLE"):
            continue
        decl = ctx.tree.decl(row.get("class", ""))
        if decl is None:
            continue
        name = row.get("member", "")
        a = desc_arity(row.get("descriptor", ""))
        pool = decl.ctors() if name == "<init>" else decl.methods()
        if any(m.name == name and (a is None or m.arity == a) for m in pool):
            delivered += 1

    total = sum(buckets.values())
    not_declarable = buckets.get("NOT_DECLARABLE", 0)
    not_public = buckets.get("NOT_PUBLIC_SURFACE", 0)
    excluded = buckets.get("EXCLUDED_SUPPLIED_BY_LIBRARY", 0)
    needs_human_bucket = buckets.get("NEEDS_HUMAN", 0)
    generable = buckets.get("GENERABLE_SIGNATURE", 0) + buckets.get("GENERABLE_WITH_STUB", 0)
    residual = total - (delivered + nh + not_declarable + not_public + excluded)
    r.note = (f"面 {total} = 生成 {delivered} + 人工 {nh} + 不可声明 {not_declarable} + 非公开 {not_public} "
              f"+ 真库 {excluded}；可生成桶 {generable}；残差 {residual}")
    if residual:
        r.add("ledger", f"三数对不平：残差 {residual}（面 {total}，生成 {delivered}，人工 {nh}，"
                        f"排除 {not_declarable + not_public + excluded}）")
    if delivered < generable:
        r.add("ledger", f"可生成 {generable} 条，真落地 {delivered} 条（漏 {generable - delivered}）")
    if nh != needs_human_bucket:
        r.add("needs-human.tsv", f"表里 {nh} 行，计划里 NEEDS_HUMAN {needs_human_bucket} 行（两份不同批次）")
    return r


# ---------------------------------------------------------------- G26
INTERFACE_TABLE = "src/main/resources/dev/unimute/host/forge-interface-injection.tsv"
INTERFACE_PROV = "src/main/resources/dev/unimute/host/forge-interface-injection.properties"


def _interface_rows(ctx):
    path = os.path.join(ctx.root, INTERFACE_TABLE)
    if not os.path.exists(path):
        return None
    rows = []
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            if not line.strip() or line.startswith("#"):
                continue
            parts = line.rstrip("\n").split("\t")
            if parts[0].lower().startswith(("vanilla", "class")):
                continue
            parts += [""] * (5 - len(parts))
            rows.append({"vanilla": parts[0], "inter": parts[1], "added": parts[2],
                         "super": parts[3], "note": parts[4]})
    return rows


def g26_interface_seam(ctx):
    r = Result("G26", "B7", "接口注入面（表里点名要补的接口/超类，垫片与目标都得在，且有人在消费）")
    rows = _interface_rows(ctx)
    if rows is None:
        r.skip(1)
        r.note = f"没有 `{INTERFACE_TABLE}`（接缝表未产出）"
        return r
    prov = os.path.join(ctx.root, INTERFACE_PROV)
    if not os.path.exists(prov):
        r.add(INTERFACE_PROV, "缺 provenance properties（表的身份只有内容，缺指纹就无法自证）")
    for row in rows:
        target = row["inter"] or row["vanilla"].replace(".", "/")
        if target and ctx.index.mc and target not in ctx.index.mc:
            r.add(f"{INTERFACE_TABLE}:{row['inter'] or row['vanilla']}",
                  f"表要补的原版类 {target} 不在原版 jar 里（目标都取不到字节）")
        for iface in [x.strip() for x in re.split(r"[,;]", row["added"]) if x.strip()]:
            internal = iface.replace(".", "/")
            if internal.startswith(JDK_PREFIXES):
                continue
            decl = ctx.tree.decl(internal)
            if decl is None:
                r.add(f"{INTERFACE_TABLE}:{iface}", f"表要把 {iface} 加到 {row['inter'] or row['vanilla']} 上，"
                                                    f"但我们的树里没有这个接口——垫片在、接缝断")
            elif decl.kind not in ("interface", "@interface"):
                r.add(f"{INTERFACE_TABLE}:{iface}", f"{iface} 在树里是 {decl.kind}，不是接口")
        sup = re.split(r"\s{2,}|\(", row["super"].strip())[0].strip()
        if sup and ctx.tree.decl(sup.replace(".", "/")) is None and ctx.index.upstream.get(sup.replace(".", "/")) is None:
            r.add(f"{INTERFACE_TABLE}:{sup}", f"表要把超类换成 {sup}，但树与上游索引里都没有它")
    # 表必须有消费点（产品里谁读它）
    consumer = False
    for dirpath, _dirs, files in os.walk(os.path.join(ctx.root, "src", "main", "java")):
        for fn in files:
            if not fn.endswith(".java") or fn == "InterfaceInjection.java":
                continue
            try:
                with open(os.path.join(dirpath, fn), encoding="utf-8", errors="replace") as handle:
                    body = handle.read()
            except OSError:
                continue
            if "InterfaceInjection" in body:
                consumer = True
                break
        if consumer:
            break
    if not consumer:
        r.add(INTERFACE_TABLE, "除 InterfaceInjection 自己，产品里没有任何地方调它（表在、接缝断）")
    return r


# ---------------------------------------------------------------- G27
MIXIN_RULES = (
    # (规则名, 上游语义, 违反形态的正则)
    ("R1 require 缺省 0", "不写 require 的注入点零命中不报错",
     r"defaultRequire(?:Value)?\s*=\s*[1-9]|require\s*(?:==|=)\s*1\s*;?\s*//\s*缺省"),
    ("R2 ordinal 缺省 -1 即全匹配", "未写 ordinal 时全部匹配，不是取第一条",
     r"ordinal\s*(?:==|=)\s*0\s*;?\s*//\s*缺省|getOrDefault\(\s*0\s*\)\s*//\s*ordinal"),
    ("R3 required=false 只管目标类缺席", "required=false 不折成「零匹配不报错」",
     r"required\s*\?\s*0\s*:|required\s*&&\s*count\s*==\s*0"),
    ("R4 @Slice 必须落在单条指令", "@Slice 的 from/to 两侧各解析到具体一条指令",
     r"slice\s*\?\s*wholeMethod"),
)


def _corpus_stats(ctx):
    if getattr(ctx, "corpus_stats", None):
        return ctx.corpus_stats
    dirs = [os.path.expanduser(p) for p in ("~/.capy/work/corpus1223", "~/.capy/work/run45-final",
                                            "~/.capy/work/corpus1201")]
    markers = {"require": b"require", "ordinal": b"ordinal", "slice": b"Slice", "at": b"Lorg/spongepowered/asm/mixin/injection/At;"}
    hits = {k: 0 for k in markers}
    seen_any = False
    for directory in dirs:
        if not os.path.isdir(directory):
            continue
        for dirpath, _d, files in os.walk(directory):
            for fn in files:
                if not fn.endswith(".jar"):
                    continue
                seen_any = True
                path = os.path.join(dirpath, fn)
                try:
                    with zipfile.ZipFile(path) as zf:
                        for info in zf.infolist():
                            if not info.filename.endswith(".class"):
                                continue
                            blob = zf.read(info.filename)
                            for key, mark in markers.items():
                                if mark in blob:
                                    hits[key] += 1
                except (zipfile.BadZipFile, OSError):
                    continue
    return dict(hits, _corpus=seen_any)


def g27_mixin_semantics(ctx):
    r = Result("G27", "B8", "注入点判据与 Mixin 语义一致（require 缺省 0 / ordinal 缺省全匹配 / required 只管缺席 / @Slice 单条）")
    src = os.path.join(ctx.root, "src", "main", "java", "dev", "unimute", "inject")
    text = ""
    for dirpath, _d, files in os.walk(src):
        for fn in files:
            if fn.endswith(".java"):
                with open(os.path.join(dirpath, fn), encoding="utf-8", errors="replace") as handle:
                    text += handle.read()
    if not text:
        r.skip(1)
        r.note = "读不到 dev/unimute/inject/**"
        return r
    stats = _corpus_stats(ctx)
    corpus_ok = all(stats.get(k, 0) > 0 for k in ("require", "ordinal", "slice", "at"))
    r.note = ("真实语料命中：" + "，".join(f"{k}={v}" for k, v in stats.items() if k != "_corpus"))
    code_text = javasrc.strip_code(text)
    for name, semantics, bad in MIXIN_RULES:
        m = re.search(bad, code_text)
        if m:
            r.add("dev/unimute/inject", f"{name}：代码里出现与上游语义相反的写法 `{m.group(0)[:60]}`（{semantics}）")
    if not corpus_ok:
        r.skip(1)
        r.note += "；语料缺项，判据未经真实配置覆盖（只核了代码形态）"
    return r


# ---------------------------------------------------------------- G28
def g28_artifact_requirements(ctx):
    """真实模件「要不要」这一栏：只报读数，不进 verdict（它衡量的是垫片够不够用，不是生成物有没有病）。"""
    r = Result("G28", "X5", "真实模件外部依据（45 件要求里 MISSING_SHIM / MISMATCH 各多少）")
    table = _find_table(ctx, ("artifact-requirements.tsv",))
    if table is None:
        r.skip(1)
        r.note = "`artifact-requirements.tsv` 还没交付（UNIM-399 产出后这一栏自动生效）"
        r.info = "artifacts=? MISSING_SHIM=? MISMATCH=?（缺表）"
        return r
    rows = _rows(table)
    verdict_col = None
    for cand in ("verdict", "判决", "result", "decision"):
        if rows and cand in rows[0]:
            verdict_col = cand
            break
    if verdict_col is None:
        r.skip(1)
        r.note = f"{table} 没有判决列（列：{list(rows[0].keys()) if rows else []}）"
        return r
    counts = {}
    for row in rows:
        value = (row.get(verdict_col) or "?").strip()
        counts[value] = counts.get(value, 0) + 1
    r.note = "；".join(f"{k}={v}" for k, v in sorted(counts.items()))
    r.info = (f"artifacts={len(rows)} MISSING_SHIM={counts.get('MISSING_SHIM', 0)} "
              f"MISMATCH={counts.get('MISMATCH', 0)} UNRESOLVED_HOST={counts.get('UNRESOLVED_HOST', 0)} "
              f"OK={counts.get('OK', 0)}")
    return r


# ---------------------------------------------------------------- G21
def g21_idempotency(ctx):
    r = Result("G21", "B5'", "幂等性：同一输入连续两次生成，第二次必须 0 新增 / 0 改 / 0 删")
    idem = getattr(ctx, "idempotency", None)
    if not idem:
        r.skip(1)
        r.note = "未启用（跑 `--idempotency` 才做；它是唯一会起生成器自身的检查）"
        return r
    if idem.get("error"):
        r.add("generate", f"幂等性测量失败：{idem['error']}")
        return r
    second = idem["second"]
    if second["added"] or second["changed"] or second["deleted"]:
        for path in second["added"][:20]:
            r.add(path, "第二次生成又新增了文件")
        for path in second["changed"][:20]:
            r.add(path, "第二次生成内容又变了")
        for path in second["deleted"][:20]:
            r.add(path, "第二次生成删了文件")
    r.note = (f"第一次：新增 {len(idem['first']['added'])} / 改 {len(idem['first']['changed'])} / "
              f"删 {len(idem['first']['deleted'])}；第二次：新增 {len(second['added'])} / 改 {len(second['changed'])} / "
              f"删 {len(second['deleted'])}；共 {idem['files']} 个文件")
    return r


CHECKS = [g01_nested_enums, g02_nested_types, g03_enum_bodies, g04_records, g05_static_fields,
          g06_abstract_surface, g07_b1_prefix, g08_ctor_surface, g09_known_judgement, g10_false_needs_human,
          g11_duplicate_signatures, g12_surface_coverage, g13_prefix_coverage, g14_srg_names, g15_mc_parent_ctors,
          g16_unknown_parent, g17_private_nested, g18_inputs, g19_render_shapes, g20_provenance,
          g21_idempotency, g26_interface_seam, g27_mixin_semantics,
          g22_cross_version, g23_single_source, g24_needs_human_log,
          g25_ledger_balance, g28_artifact_requirements]


def run_all(ctx):
    results = []
    for fn in sorted(CHECKS, key=lambda f: f.__name__[1:3]):
        try:
            results.append(fn(ctx))
        except Exception as exc:  # 闸门自身崩了要看得见，不许静默当 0
            res = Result(fn.__name__[:3].upper(), "?", f"检查自身异常：{exc}")
            res.add("gate", f"{type(exc).__name__}: {exc}")
            results.append(res)
    return results