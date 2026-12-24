"""把「上游有、我们没有」的成员分档，并给出每个类怎么落盘的计划。

三档（简报要求）：
  GENERABLE_SIGNATURE   —— 上游**没有方法体**（接口方法 / abstract 方法）：只声明，不写假实现。
  GENERABLE_WITH_STUB   —— 上游**有方法体**（default 方法、具体方法、构造器），但我们不执行它的语义：
                            生成带码拒绝体（`HostFailure.SHIM_MEMBER_UNIMPLEMENTED`），绝不返回假值。
  NEEDS_HUMAN           —— 需要真语义或前提不成立（枚举常量、上游热路径上的实现体、父类型解析不到……）。

第四类不是档，是**排除**：`EXCLUDED_SUPPLIED_BY_LIBRARY` —— 这个族运行期由真库随入口 jar 发，
再在 `src/main/java` 下写一份就是同一个 FQN 两份定义。把它算进三档，等于把「不该做的」报成「能机器做的」。
"""

from __future__ import annotations

import collections
import os
import re
import zipfile
from dataclasses import dataclass, field

import classfile
import mappings
import upstreams

GENERABLE_SIGNATURE = "GENERABLE_SIGNATURE"
GENERABLE_WITH_STUB = "GENERABLE_WITH_STUB"
NEEDS_HUMAN = "NEEDS_HUMAN"
NOT_DECLARABLE = "NOT_DECLARABLE"
NOT_PUBLIC_SURFACE = "NOT_PUBLIC_SURFACE"
EXCLUDED = "EXCLUDED_SUPPLIED_BY_LIBRARY"

# 运行期由真库提供的上游族：不生成（依据写在值里，报告里照抄这一列）。
SUPPLIED_BY_LIBRARY = {
    "com/electronwill/":
        "night-config core+toml 在 build.gradle 是 implementation（随入口 jar 发，运行期由它提供真语义）",
}

# 编译期就有的类型前缀：生成物签名里出现它们，不需要我们再造一份。
KNOWN_PREFIXES = (
    "java/", "javax/", "jdk/", "sun/", "com/sun/",
    "com/mojang/", "com/google/", "com/fasterxml/", "it/unimi/",
    "org/slf4j/", "org/objectweb/asm/", "org/jetbrains/", "org/jline/",
    "org/apache/commons/", "org/apache/maven/", "org/apache/tools/",
    "io/netty/", "org/lwjgl/", "org/joml/",
)


@dataclass(frozen=True)
class Row:
    owner: str
    name: str
    descriptor: str
    access: int
    priority: str
    surface: str = "YES"     # 上游面表的 `public_surface` 列（YES/NO）
    label: str = "public"    # 上游面表的 `access_label` 列（public/protected/package）


@dataclass
class Verdict:
    row: Row
    bucket: str
    reason: str


@dataclass(frozen=True)
class Emission:
    name: str
    descriptor: str
    access: int
    from_row: bool
    kind: str = "member"     # member / inherited / constant / field


@dataclass
class ClassPlan:
    owner: str
    mode: str                 # new / append
    model: classfile.ClassModel
    source: upstreams.Source
    jar_label: str
    members: list[Emission] = field(default_factory=list)
    fields: list[Emission] = field(default_factory=list)
    children: list["ClassPlan"] = field(default_factory=list)

    @property
    def simple(self) -> str:
        return self.owner.rsplit("$", 1)[-1]


def column_map(header: list[str]) -> dict[str, int]:
    """按**列名**定位，不按列位置。

    上游面表由 UNIM-345 维护：2026-12-23 03:55 是 6 列，04:31 变成 10 列（加了 access_label /
    public_surface / in_gap_table / gap_disposition）。按位置读不会报错，只会读出 0 行——
    实测已经发生过一次，所以这里改成按名字找，缺必需列直接停。
    """
    wanted = {
        "owner": ("class",),
        "name": ("member",),
        "descriptor": ("descriptor",),
        "access": ("upstream_access", "access"),
        "priority": ("priority",),
        "have": ("we_have_or_parent",),
        "surface": ("public_surface",),
        "label": ("access_label",),
    }
    out: dict[str, int] = {}
    for key, candidates in wanted.items():
        for candidate in candidates:
            if candidate in header:
                out[key] = header.index(candidate)
                break
    for required in ("owner", "name", "descriptor", "priority", "have"):
        if required not in out:
            raise SystemExit("上游面表缺列 %s（表头：%s）" % (required, ",".join(header)))
    return out


def read_rows(path: str) -> tuple[list[str], list[Row]]:
    """读上游面表，只留 `we_have_or_parent == '-'`（上游有、我们没有）的行。"""
    rows: list[Row] = []
    with open(path, encoding="utf-8") as handle:
        header = handle.readline().rstrip("\n").split("\t")
        positions = column_map(header)
        for line in handle:
            parts = line.rstrip("\n").split("\t")
            if len(parts) < len(header) or parts[positions["have"]] != "-":
                continue
            rows.append(Row(
                owner=parts[positions["owner"]],
                name=parts[positions["name"]],
                descriptor=parts[positions["descriptor"]],
                access=int(parts[positions["access"]] or 0) if "access" in positions else 0,
                priority=parts[positions["priority"]],
                surface=parts[positions["surface"]] if "surface" in positions else "YES",
                label=parts[positions["label"]] if "label" in positions else "public"))
    return header, rows


def body_kind(code: bytes | None, cached=None) -> str:
    """'empty' / 'accessor' / 'real' —— 判「这段字节里有没有真语义」。不认识的形态一律记 real（不猜）。

    `cached` 是索引缓存里的码体特征（从 TSV 读回来时没有原始字节，只有这七个数）。
    """
    if code is None and cached is None:
        return "empty"
    census = cached if cached is not None else classfile.census(code)
    if census.malformed:
        return "real"
    if census.instructions <= 2 and not census.invokes and not census.allocations and not census.branches:
        return "empty"
    if (not census.branches and not census.allocations and not census.throws_explicitly
            and census.invokes <= 1 and census.field_accesses <= 2 and census.instructions <= 6):
        return "accessor"
    return "real"


# `Object` 的公开方法里唯一会被上游「重新声明一遍」的就是这三件套（record/生成代码里很常见）。
# 其余（`getClass`/`wait`/`notify`）是 final 或框架方法，上游不可能覆盖。
OBJECT_METHODS = {
    ("equals", "(Ljava/lang/Object;)Z"),
    ("hashCode", "()I"),
    ("toString", "()Ljava/lang/String;"),
    ("clone", "()Ljava/lang/Object;"),
    ("finalize", "()V"),
}


SRG_NAME = re.compile(r"^[mf]_\d+_$")


def enum_has_abstract_body(model: classfile.ClassModel) -> bool:
    """枚举里带抽象方法（每个常量自带实现体）。这类我们**不生成**：不写半个枚举。"""
    return any(item.is_abstract for item in model.methods if item.name not in ("<clinit>", "<init>"))


def annotation_default_missing(model: classfile.ClassModel) -> str | None:
    """注解类型里有没有「取不到默认值」的元素。

    注解元素**必须**带默认值才能让我们这样声明：没有默认值时，每一处 `@Ann(...)` 都编不过
    （javac 原话「对于元素 X 缺少默认值」）。所以这一类整类不生成，把元素名报出来交人工。
    """
    if not model.is_annotation:
        return None
    for member in model.methods:
        if member.name in ("<clinit>", "<init>") or not member.visible:
            continue
        if member.annotation_default is None or (
                isinstance(member.annotation_default, tuple) and member.annotation_default[0] == "unrenderable"):
            return member.name
    return None


def anonymous_or_synthetic(model: classfile.ClassModel) -> bool:
    """匿名类与编译器合成的类。上游内部名是 `Outer$1`，落到源码里 `class 1` 不是合法标识符。

    判据三条任一成立即算：名字的最后一段是纯数字（匿名类）、有 `EnclosingMethod` 属性（本地/匿名类）、
    类级 `ACC_SYNTHETIC`。这类类永远不生成——它的成员也不可能被源码引用到。
    """
    name = model.name
    if model.enclosing_method is not None:
        return True
    if model.access & classfile.ACC_SYNTHETIC:
        return True
    if "$" in name and name.rsplit("$", 1)[-1].isdigit():
        return True
    return False


def valid_class_name(model: classfile.ClassModel) -> bool:
    simple = model.name.rsplit("/", 1)[-1].rsplit("$", 1)[-1]
    return simple.isidentifier()


def object_inherited(name: str, descriptor: str) -> bool:
    return (name, descriptor) in OBJECT_METHODS


def outer_of(internal: str) -> str:
    return internal.split("$", 1)[0]


def ancestors(internal: str) -> list[str]:
    """`A$B$C` → [A, A$B, A$B$C]：自己被屏蔽时，子孙也不能生成（它们得写在外层类体里）。"""
    parts = internal.split("$")
    return ["$".join(parts[:index + 1]) for index in range(len(parts))]


_PRIMITIVES = {"B": "byte", "C": "char", "D": "double", "F": "float", "I": "int",
               "J": "long", "S": "short", "Z": "boolean"}


def descriptor_params(descriptor: str) -> list[str]:
    """方法描述符 → 形参的描述符片段列表（引用类型保留 `L...;`，数组保留 `[`）。"""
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


def default_argument(descriptor: str) -> str:
    """父类构造器形参的默认实参：引用与数组给 null，基本类型给 0。只用于「紧接着就抛」的那一句。"""
    if descriptor.startswith("L") or descriptor.startswith("["):
        return "null"
    kind = descriptor[0]
    if kind == "Z":
        return "false"
    if kind == "J":
        return "0L"
    if kind == "F":
        return "0.0f"
    if kind == "D":
        return "0.0d"
    return "0"


_COMMENTS = re.compile(r"/\*.*?\*/|//[^\n]*", re.S)
ABSTRACT_METHOD = re.compile(r"\babstract\s+[\w.<>\[\], ?]+\s+\w+\s*\(")


def strip_comments(text: str) -> str:
    return _COMMENTS.sub(" ", text)


def type_kind(text: str, simple: str) -> str:
    """源码里这个简单名是哪种类型声明：interface / class / enum / annotation / unknown。"""
    body = strip_comments(text)
    for pattern, kind in ((r"\binterface\s+%s\b", "interface"),
                          (r"@interface\s+%s\b", "annotation"),
                          (r"\benum\s+%s\b", "enum"),
                          (r"\bclass\s+%s\b", "class")):
        if re.search(pattern % re.escape(simple), body):
            return kind
    return "unknown"


class Context:
    def __init__(self, index: upstreams.Index, own: dict[str, str], mc: set[str],
                 table: mappings.Table, repo: str = upstreams.REPO) -> None:
        self.index = index
        self.own = own
        self.mc = mc
        self.compile_view = upstreams.compile_view(repo)
        self.lib_jars = upstreams.LibJars(repo)
        self.mappings = table
        self.repo = repo
        self.generated: set[str] = set()     # 本次会出现在编译面上的类型（含嵌套）
        self.dropped: dict[str, str] = {}
        self._mc_cache: dict[str, classfile.ClassModel | None] = {}
        self._translate_cache: dict[str, str] = {}
        self._resolves_cache: dict[tuple[str, str], bool] = {}
        self._file_cache: dict[str, str] = {}
        self._blocker_cache: dict[str, str | None] = {}
        self._required_cache: dict[str, list[tuple[str, str]]] = {}
        self._super_args_cache: dict[str, list[str] | None] = {}
        self._super_params_cache: dict[str, list[str]] = {}
        self._tree_ctors: dict[str, set[int] | None] = {}
        self.platform = upstreams.PlatformIndex()
        self.by_outer: dict[str, list[str]] = collections.defaultdict(list)
        self.children_of: dict[str, list[str]] = collections.defaultdict(list)
        for name in index.models:
            self.by_outer[outer_of(name)].append(name)
            if "$" in name:
                self.children_of[name.rsplit("$", 1)[0]].append(name)

    # ---------------------------------------------------------------- 类型解析
    def translate(self, internal: str) -> str:
        cached = self._translate_cache.get(internal)
        if cached is None:
            cached = self.mappings.translate(internal)
            self._translate_cache[internal] = cached
        return cached

    def model_of(self, internal: str) -> classfile.ClassModel | None:
        """成员面取自：上游索引 → **原版 intermediary jar** → JDK（jmod）。

        这三处的差别只在「谁能被生成」，成员面是同一件事。加原版 jar 这一档是为了 C3：
        垫片的父类与接口大量是 `net/minecraft/class_…`，读不到就会把「父类只有 1 参构造器」
        当成「有无参构造器」而写出编不过的 `super()`，`_required_abstract` 也漏掉原版抽象方法。
        """
        model = self.index.models.get(internal)
        if model is not None:
            return model
        if internal in self.mc:
            model = self._mc_model(internal)
            if model is not None:
                return model
        lib_model = self.lib_jars.model(internal)
        if lib_model is not None:
            return lib_model
        return self.platform.model(internal)

    def resolves(self, internal: str, referrer: str) -> bool:
        key = (internal, referrer)
        cached = self._resolves_cache.get(key)
        if cached is not None:
            return cached
        answer = self._resolves_uncached(internal, referrer)
        self._resolves_cache[key] = answer
        return answer

    def _resolves_uncached(self, internal: str, referrer: str) -> bool:
        name = internal
        if name.startswith("["):
            return True
        name = self.translate(name)
        if name in self.own or name in self.mc or name in self.generated or name in self.compile_view:
            return True
        # 顺序有意：库前缀先判。asm / log4j 这些类既在编译面又在我们的上游索引里，
        # 先判索引会把「编译面本来就有」的库类型误判成解析不到（实测 222 条就这样被错降级）。
        if any(name.startswith(prefix) for prefix in KNOWN_PREFIXES):
            return True
        if name in self.index.models:
            # 只认「本次真的会写出来」的类与「我们已有的类」。**不许**用「外层类在生成」推断
            # 「嵌套类也存在」——追加模式下我们只补几条成员，不会把外层类里所有嵌套类都写出来，
            # 那个推断放出了 `ClassInfo$Field` / `$SearchType` / `$Traversal` 一整批「找不到符号」。
            return name in self.generated or name in self.own
        return False

    def inaccessible(self, internal: str, referrer: str) -> str | None:
        """引用的类型在别的包里、且不是 public：源码里写出来编不过。"""
        name = self.translate(internal)
        model = self.index.models.get(name)
        if model is None:
            return None
        if model.is_public:
            return None
        if name.rsplit("/", 1)[0] == referrer.rsplit("/", 1)[0]:
            return None
        return name

    @staticmethod
    def descriptor_refs(descriptor: str) -> set[str]:
        out = set()
        i = 0
        while i < len(descriptor):
            if descriptor[i] == "L":
                end = descriptor.index(";", i)
                out.add(descriptor[i + 1:end])
                i = end + 1
            else:
                i += 1
        return out

    def member_refs(self, member: classfile.Member) -> set[str]:
        return self.descriptor_refs(member.descriptor) | set(member.exceptions)

    # ---------------------------------------------------------------- 前提
    def super_ctor_param_types(self, model: classfile.ClassModel) -> list[str]:
        cached = self._super_params_cache.get(model.name)
        if cached is not None:
            return cached
        answer = self._super_ctor_param_types_uncached(model)
        self._super_params_cache[model.name] = answer
        return answer

    def _super_ctor_param_types_uncached(self, model: classfile.ClassModel) -> list[str]:
        """我们**要调**的那个父类构造器，它的形参类型（内部名）。空列表 = 调无参 super()。

        `super(...)` 是写死在生成物里的：其中任何一个形参类型在编译面上不存在，这个类就编不过
        （真实事故：`ClassInfo$Member$Type` 这个我们生成不出来的枚举被 `Field`/`Method` 的
        `super(...)` 引用）。所以「父类构造器形参是否可写」是**整类**能不能生成的判据，不是成员级的。
        """
        parent = model.super_name
        if parent is None or model.is_interface or model.is_enum:
            return []
        translated = self.translate(parent)
        if translated == "java/lang/Object":
            return []
        candidate = self.model_of(translated)
        if candidate is None or candidate.is_interface:
            return []
        ctors = [m for m in candidate.methods
                 if m.name == "<init>" and not (m.access & classfile.ACC_PRIVATE)]
        if not ctors:
            return []
        ctors.sort(key=lambda m: (m.descriptor != "()V", m.descriptor))
        out = []
        for part in descriptor_params(ctors[0].descriptor):
            if part.startswith("L"):
                out.append(part[1:-1])
            elif part.startswith("["):
                inner = part.lstrip("[")
                if inner.startswith("L"):
                    out.append(inner[1:-1])
        return out

    def super_arguments(self, model: classfile.ClassModel) -> list[str] | None:
        cached = self._super_args_cache.get(model.name)
        if cached is not None or model.name in self._super_args_cache:
            return cached
        answer = self._super_arguments_uncached(model)
        self._super_args_cache[model.name] = answer
        return answer

    def _super_arguments_uncached(self, model: classfile.ClassModel) -> list[str] | None:
        """生成物的构造器要调 `super(...)`：返回按父类某个可见构造器逐个参数给的**默认实参**。

        为什么允许给默认实参、而不是一律要求无参构造器：这一句 super 之后紧接着就抛带码拒绝，
        传进去的值不会活到任何语义里；而「父类没有无参构造器」在上游是常态（实测约 2300 行），
        按无参构造器判可生成性会把它们整批白扔给人工。
        返回 None 表示父类连一个非 private 构造器都读不到——那时不猜，交人工。
        """
        parent = model.super_name
        if parent is None or parent == "java/lang/Object" or model.is_interface or model.is_enum:
            return []
        translated = self.translate(parent)
        tree = self._tree_ctor_arities(translated)
        if tree is not None and 0 in tree:
            # 父类在**我们树里**（手写或本批生成）且声明了无参构造器：就叫它。
            # 上游那个带参构造器我们没实现，照上游写 `super(a,b,c)` 落不到我们的父类上
            # （G 报的 B2 首条：`TransformingThrowablePatternConverter` super 3 参、父类只有 `()`）。
            return []
        candidate = self.model_of(translated)
        if candidate is None:
            if translated in self.own:
                return self._own_super_arguments(translated)
            if translated in self.mc:
                return self._mc_super_arguments(translated)
            # 外部库类型（asm / guava / netty…）我们读不到它的构造器：**不猜**。
            # 猜成「有无参构造器」写出来的 `super()` 会与真实签名对不上
            # （真实事故：`ClassSignature.SignatureParser extends SignatureVisitor`）。
            return None
        if candidate.is_interface:
            return []
        ctors = [m for m in candidate.methods
                 if m.name == "<init>" and not (m.access & classfile.ACC_PRIVATE)]
        if not ctors:
            return None
        ctors.sort(key=lambda m: (m.descriptor != "()V", m.descriptor))
        if tree and not any(len(descriptor_params(m.descriptor)) in tree for m in ctors):
            # 父类在树里的构造器面与上游对不上（手写父类只声明了别的参数个数）：
            # 按**树里真有的**那个构造器写 `super(...)`，而不是照上游写一个落不下去的 6 参调用
            # （G 的 B2：`UnicodeGlyphButton` super 6 参，手写父类 `ExtendedButton` 只有 1 参）。
            arity = min(tree)
            return [default_argument("Ljava/lang/Object;") for _ in range(arity)]
        return [default_argument(part) for part in descriptor_params(ctors[0].descriptor)]

    def _tree_ctor_arities(self, internal: str) -> set[int] | None:
        """我们树里的这个类**声明了**哪些参数个数的构造器；树里没有这个文件返回 None。"""
        cached = self._tree_ctors.get(internal)
        if cached is not None or internal in self._tree_ctors:
            return cached
        rel = self.own.get(internal)
        path = os.path.join(self.repo, "src", "main", "java", (rel or internal) + ".java")
        if not os.path.exists(path):
            # 嵌套类没有自己的文件：去**外层**文件里找它的构造器声明
            # （`Profiler$Section` 的构造器面在 `Profiler.java` 里）。
            outer = self.own.get(internal.rsplit("$", 1)[0]) if "$" in internal else None
            alt = os.path.join(self.repo, "src", "main", "java", outer + ".java") if outer else None
            if alt and os.path.exists(alt):
                path = alt
            else:
                self._tree_ctors[internal] = None
                return None
        simple = internal.rsplit("/", 1)[-1].rsplit("$", 1)[-1]
        out: set[int] = set()
        try:
            text = self._read_file(path)
        except OSError:
            self._tree_ctors[internal] = None
            return None
        for match in re.finditer(r"\b%s\s*\(([^)]*)\)\s*(?:throws [\w.,\s]+)?\{" % re.escape(simple), text):
            params = [item for item in match.group(1).split(",") if item.strip()]
            out.add(len(params))
        self._tree_ctors[internal] = out
        return out

    def _own_super_arguments(self, internal: str) -> list[str] | None:
        path = os.path.join(self.repo, "src", "main", "java", self.own[internal] + ".java")
        try:
            with open(path, encoding="utf-8", errors="replace") as handle:
                text = handle.read()
        except OSError:
            return None
        simple = internal.rsplit("/", 1)[-1].rsplit("$", 1)[-1]
        if re.search(r"\b%s\s*\(\s*\)" % re.escape(simple), text):
            return []
        return None

    def _mc_super_arguments(self, internal: str) -> list[str]:
        model = self._mc_model(internal)
        if model is None:
            return []
        ctors = [m for m in model.methods
                 if m.name == "<init>" and not (m.access & classfile.ACC_PRIVATE)]
        if not ctors:
            return []
        ctors.sort(key=lambda m: (m.descriptor != "()V", m.descriptor))
        if tree and not any(len(descriptor_params(m.descriptor)) in tree for m in ctors):
            # 父类在树里的构造器面与上游对不上（手写父类只声明了别的参数个数）：
            # 按**树里真有的**那个构造器写 `super(...)`，而不是照上游写一个落不下去的 6 参调用
            # （G 的 B2：`UnicodeGlyphButton` super 6 参，手写父类 `ExtendedButton` 只有 1 参）。
            arity = min(tree)
            return [default_argument("Ljava/lang/Object;") for _ in range(arity)]
        return [default_argument(part) for part in descriptor_params(ctors[0].descriptor)]

    def _mc_model(self, internal: str) -> classfile.ClassModel | None:
        if internal in self._mc_cache:
            return self._mc_cache[internal]
        model = None
        jar = os.path.join(self.repo, "libs", "minecraft-1.20.1-intermediary.jar")
        try:
            with zipfile.ZipFile(jar) as handle:
                model = classfile.parse(handle.read(internal + ".class"))
        except Exception:
            model = None
        self._mc_cache[internal] = model
        return model

    def _read_file(self, path: str) -> str:
        cached = self._file_cache.get(path)
        if cached is None:
            with open(path, encoding="utf-8", errors="replace") as handle:
                cached = handle.read()
            self._file_cache[path] = cached
        return cached

    def handwritten_blocker(self, model: classfile.ClassModel) -> str | None:
        cached = self._blocker_cache.get(model.name)
        if cached is not None or model.name in self._blocker_cache:
            return cached
        answer = self._handwritten_blocker_uncached(model)
        self._blocker_cache[model.name] = answer
        return answer

    def _handwritten_blocker_uncached(self, model: classfile.ClassModel) -> str | None:
        """父类型是我们手写的**接口**或**带 abstract 方法**的类：成员面读不到，不猜它要求什么。"""
        parents = ([model.super_name] if model.super_name else []) + list(model.interfaces)
        for parent in parents:
            translated = self.translate(parent)
            if translated not in self.own:
                continue
            # 父类型既在手写实现里、又在上游索引里：成员面**读得到**，走 `_required_abstract`
            # 把父类型要求的 abstract 方法补成桩，不必扔给人工。
            if translated in self.index.models:
                continue
            path = os.path.join(self.repo, "src", "main", "java", self.own[translated] + ".java")
            try:
                text = self._read_file(path)
            except OSError:
                return translated
            simple = translated.rsplit("/", 1)[-1].rsplit("$", 1)[-1]
            kind = type_kind(text, simple)
            if kind == "interface":
                return translated
            if kind == "class" and ABSTRACT_METHOD.search(strip_comments(text)):
                return translated
        return None

    # ---------------------------------------------------------------- 主体
    def plan(self, rows: list[Row]) -> tuple[list[Verdict], dict[str, ClassPlan]]:
        by_owner: dict[str, list[Row]] = collections.OrderedDict()
        for row in rows:
            by_owner.setdefault(row.owner, []).append(row)

        excluded: dict[str, str] = {}
        for owner in list(by_owner):
            for prefix, reason in SUPPLIED_BY_LIBRARY.items():
                if owner.startswith(prefix):
                    excluded[owner] = reason

        # 第一遍：成员级分档（不看类型解析）
        tentative: dict[Row, tuple[str, str]] = {}
        for row in rows:
            if row.owner in excluded:
                tentative[row] = (EXCLUDED, "supplied-by-library:" + excluded[row.owner])
                continue
            # 上游面表的 `public_surface=NO` / `access_label=package`：包内可见的成员不是垫片公开面。
            # 这一档既不是「能机器补」也不是「人工要写」——是我们**不该**声明（声明了就是多出来的公开成员，
            # 缺口表的 EXTRA 栏会把它记成新缺口）。所以它进 NEEDS_HUMAN 的账，但原因写清「不是人工活」。
            if row.surface.upper() == "NO" or row.label == "package":
                tentative[row] = (NOT_PUBLIC_SURFACE, "not-public-surface:" + row.label)
                continue
            model = self.index.models.get(row.owner)
            if model is None:
                tentative[row] = (NEEDS_HUMAN, "upstream-bytes-absent")
                continue
            member = self._find(model, row.name, row.descriptor)
            if member is None:
                tentative[row] = (NEEDS_HUMAN, "member-not-in-model")
                continue
            tentative[row] = self._bucket(model, member, row.priority)

        # 第二遍：类型解析的定点（成员级：只降级引用了编译面上不存在类型的那几条）
        self._prune(tentative)

        # 第三遍：落盘计划
        verdicts: list[Verdict] = []
        plans: dict[str, ClassPlan] = {}
        for row in rows:
            bucket, reason = tentative[row]
            owner_outer = outer_of(row.owner)
            if bucket in (GENERABLE_SIGNATURE, GENERABLE_WITH_STUB):
                if any(name not in self.index.models for name in ancestors(row.owner)):
                    # 祖先链上有一环不在上游字节里（例如外层类是我们自己的）：这类行按「字节缺失」交人工，
                    # 不再让 `_ensure_plan` 顺着链子去取一个不存在的模型。
                    bucket, reason = NEEDS_HUMAN, "upstream-bytes-absent"
                    verdicts.append(Verdict(row, bucket, reason))
                    continue
                plan = self._ensure_plan(plans, row.owner)
                plan.members.append(Emission(row.name, row.descriptor, row.access, True))
            verdicts.append(Verdict(row, bucket, reason))

        # 枚举的价值在常量本身：一个枚举可能三条成员全是「不可声明」，但**类**仍要生成（常量就是它的语义面）。
        for owner in by_owner:
            model = self.index.models.get(owner)
            if model is None or not model.is_enum or owner in self.own:
                continue
            if any(owner.startswith(prefix) for prefix in SUPPLIED_BY_LIBRARY):
                continue
            if any(name not in self.index.models for name in ancestors(owner)):
                continue
            if any(name in self.dropped for name in ancestors(owner)):
                continue
            if not self.enum_constants(model) or enum_has_abstract_body(model):
                continue
            self._ensure_plan(plans, owner)
        for plan in plans.values():
            self._finish(plan)
        self._post_check(plans, verdicts)
        plans = {owner: plan for owner, plan in plans.items()
                 if plan.members or plan.fields or plan.children}
        return verdicts, plans

    def _post_check(self, plans: dict[str, ClassPlan], verdicts: list[Verdict]) -> None:
        """生成面上会被 javac 直接拒绝的两种形态，改判人工并点出原因：

        * 同一个（名字+形参）出现两次（只是返回类型不同）——源码里写不出第二条；
        * 盖掉父链上的 final 方法。
        留到编译窗口才发现的话，一批文件会一起红，而红在哪一条说不清。
        """
        index_by_row = {(verdict.row.owner, verdict.row.name, verdict.row.descriptor): verdict
                        for verdict in verdicts}
        for plan in plans.values():
            self._post_check_one(plan, index_by_row)

    def _post_check_one(self, plan: ClassPlan, index_by_row: dict) -> None:
        finals = self.final_methods(plan.model)
        # D2：泛型接口擦除后的桥（`accept(Object)` 与 `accept(String[])` 同在某类里）——
        # 同名同参数个数、且其中一条形参全是 Object/无类型信息的那条是 javac 自己会生成的桥，
        # 我们写出来就与泛型签名冲突。只保留更具体的那条。
        groups: dict[tuple[str, int], list[Emission]] = collections.defaultdict(list)
        for item in plan.members:
            if item.name == "<init>":
                continue
            groups[(item.name, len(descriptor_params(item.descriptor)))].append(item)
        bridges: set[tuple[str, str]] = set()
        for (name, _arity), items in groups.items():
            if len(items) < 2:
                continue
            erased_sets = [(em, tuple(descriptor_params(em.descriptor))) for em in items]
            generic = [em for em, params in erased_sets
                       if all(part in ("Ljava/lang/Object;",) for part in params) and params]
            specific = [em for em, params in erased_sets if (em, params) not in
                        [(g, tuple(descriptor_params(g.descriptor))) for g in generic]]
            if generic and specific:
                for em in generic:
                    bridges.add((em.name, em.descriptor))
        kept: list[Emission] = []
        seen: set[tuple[str, tuple[str, ...]]] = set()
        for emission in plan.members:
            key = (emission.name, tuple(descriptor_params(emission.descriptor)))
            reason = None
            if (emission.name, emission.descriptor) in bridges:
                reason = "not-declarable:generic-bridge"
            elif key in seen:
                reason = "duplicate-erasure"
            elif key in finals:
                reason = "override-final:" + finals[key]
            if reason:
                verdict = index_by_row.get((plan.owner, emission.name, emission.descriptor))
                if verdict is not None:
                    verdict.bucket = NEEDS_HUMAN
                    verdict.reason = reason
            else:
                seen.add(key)
                kept.append(emission)
        plan.members = kept
        for child in plan.children:
            self._post_check_one(child, index_by_row)

    def final_methods(self, model: classfile.ClassModel) -> dict[tuple[str, tuple[str, ...]], str]:
        out: dict[tuple[str, tuple[str, ...]], str] = {}
        queue = [model.super_name] + list(model.interfaces)
        seen = set()
        while queue:
            current = queue.pop()
            if not current:
                continue
            current = self.translate(current)
            if current in seen:
                continue
            seen.add(current)
            parent = self.model_of(current)
            if parent is None:
                continue
            for item in parent.methods:
                if item.access & classfile.ACC_FINAL:
                    out.setdefault((item.name, tuple(descriptor_params(item.descriptor))), current)
            if parent.super_name:
                queue.append(parent.super_name)
            queue.extend(parent.interfaces)
        return out

    def _class_refs(self, name: str) -> set[str]:
        """类的「类级」引用：父类与接口。成员信号的引用由成员级判定负责。"""
        model = self.index.models.get(name)
        if model is None:
            return set()
        refs = set(model.interfaces)
        if model.super_name:
            refs.add(model.super_name)
        return {self.translate(ref) for ref in refs}

    def _prune(self, tentative: dict) -> None:
        """类型解析的定点，**成员级**粒度。

        为什么不是按类降级：一个类里只要有一个成员的签名引用了编译面上不存在的类型
        （例如 log4j 异步 appender 的 `com/lmax/disruptor`），按类降级会把同类的几十条
        能生成的成员一起扔给人工——实测那样多扔了 4000 多条。这里只降级那几条，并点名类型。
        """
        blocked: dict[str, str] = {}
        for _ in range(8):
            emitting = {row.owner for row, (bucket, _reason) in tentative.items()
                        if bucket in (GENERABLE_SIGNATURE, GENERABLE_WITH_STUB)}
            self._expand_nested({outer_of(owner) for owner in emitting}, emitting)
            changed = False
            for name in sorted(self.generated):
                if name in blocked or name not in self.index.models:
                    continue      # 祖先链里可能有「我们已有、上游索引里没有」的类：不参与类级判定
                bad = sorted(ref for ref in self._class_refs(name) if not self.resolves(ref, name))
                hidden = sorted(ref for ref in self._class_refs(name) if self.inaccessible(ref, name))
                if bad:
                    blocked[name] = "class-super-unresolved:" + ",".join(bad[:3])
                    changed = True
                elif hidden:
                    blocked[name] = "class-super-inaccessible:" + ",".join(hidden[:3])
                    changed = True
                elif (name not in self.own and self.super_arguments(self.index.models[name]) is None):
                    blocked[name] = "super-ctor-unknown:" + self.translate(
                        self.index.models[name].super_name or "")
                    changed = True
                elif (lambda bad: bad)(
                        [item for item in (self.translate(ref) for ref in
                                           self.super_ctor_param_types(self.index.models[name]))
                         if not self.resolves(item, name)]):
                    missing = [item for item in (self.translate(ref) for ref in
                                                 self.super_ctor_param_types(self.index.models[name]))
                               if not self.resolves(item, name)]
                    blocked[name] = "super-ctor-param:" + missing[0]
                    changed = True
                elif annotation_default_missing(self.index.models[name]):
                    blocked[name] = "annotation-default-missing:" + (
                        annotation_default_missing(self.index.models[name]) or "")
                    changed = True
                elif not valid_class_name(self.index.models[name]):
                    # 名字都不是合法标识符（匿名类/怪名）：写出去就是 `class 1` 这种编不过的源。
                    blocked[name] = "invalid-class-name"
                    changed = True
                elif (self.index.models[name].super_name
                      and self.translate(self.index.models[name].super_name) == "java/lang/Record"):
                    blocked[name] = "record-type"
                    changed = True
                elif name not in self.own and self.super_arguments(self.index.models[name]) is None:
                    blocked[name] = "super-constructor-absent:" + self.translate(
                        self.index.models[name].super_name or "")
                    changed = True
                elif name not in self.own:
                    handwritten = self.handwritten_blocker(self.index.models[name])
                    if handwritten:
                        blocked[name] = "handwritten-abstract-supertype:" + handwritten
                        changed = True
            for row, (bucket, _reason) in list(tentative.items()):
                if bucket not in (GENERABLE_SIGNATURE, GENERABLE_WITH_STUB):
                    continue
                blocked_ancestor = next((name for name in ancestors(row.owner) if name in blocked), None)
                if blocked_ancestor:
                    tentative[row] = (NEEDS_HUMAN, blocked[blocked_ancestor])
                    changed = True
                    continue
                member = self._find(self.index.models[row.owner], row.name, row.descriptor)
                if member is None:
                    continue
                refs = {self.translate(ref) for ref in self.member_refs(member)}
                bad = sorted(ref for ref in refs if not self.resolves(ref, row.owner))
                if bad:
                    if member.name == "<init>":
                        # **构造器不许被剔**：手写调用方是按上游签名写 `new X(...)` 的，
                        # 少一条构造器就等于「参数面被改了」，调用点集体编不过
                        # （真实事故：`ClassInfo.Method` / `ClassSignature.SignatureVisitor`）。
                        # 参数类型解析不到就整类不生成。
                        blocked[row.owner] = "ctor-unresolvable:" + ",".join(bad[:3])
                        tentative[row] = (NEEDS_HUMAN, blocked[row.owner])
                    else:
                        tentative[row] = (NEEDS_HUMAN, "member-type-unresolved:" + ",".join(bad[:3]))
                    changed = True
                    continue
                hidden = sorted(ref for ref in refs if self.inaccessible(ref, row.owner))
                if hidden:
                    tentative[row] = (NEEDS_HUMAN, "member-type-inaccessible:" + ",".join(hidden[:3]))
                    changed = True
            self.generated -= set(blocked)
            if not changed:
                break
        self.dropped = blocked

    def _expand_nested(self, candidates: set[str], emitting: set[str] | None = None) -> None:
        """`generated` = 本次**真的会写出来**的类。

        为什么不再是「外层有候选就把它的嵌套类全算进来」：一个嵌套类只要没有任何行是可生成的，
        它就不会出现在生成文件里（生成器不会写空壳）；此时成员的签名若引用它，源码里就是
        「找不到符号」（真实编译错误：`ClassInfo$Field` / `$SearchType` / `$Traversal`）。
        现在只把「自己会写出来」的类与它们的祖先链算作可见。
        """
        generated = set(candidates)
        for owner in (emitting or set()):
            for name in ancestors(owner):
                if name in candidates or outer_of(name) in candidates:
                    generated.add(name)
        self.generated = generated

    def _ensure_plan(self, plans: dict[str, ClassPlan], owner: str) -> ClassPlan:
        outer = outer_of(owner)
        if outer not in plans:
            model = self.index.models[outer]
            plans[outer] = ClassPlan(owner=outer, mode="append" if outer in self.own else "new",
                                     model=model, source=self.index.sources[outer],
                                     jar_label=self.index.jar_of[outer])
        plan = plans[outer]
        if owner == outer:
            return plan
        rest = owner[len(outer) + 1:].split("$")
        prefix = outer
        node = plan
        for part in rest:
            prefix = prefix + "$" + part
            found = next((child for child in node.children if child.owner == prefix), None)
            if found is None:
                model = self.index.models[prefix]
                found = ClassPlan(owner=prefix, mode=node.mode, model=model,
                                  source=self.index.sources[prefix],
                                  jar_label=self.index.jar_of[prefix])
                node.children.append(found)
            node = found
        return node

    def _find(self, model: classfile.ClassModel, name: str, descriptor: str) -> classfile.Member | None:
        for item in list(model.methods) + list(model.fields):
            if item.name == name and item.descriptor == descriptor:
                return item
        return None

    def _bucket(self, model: classfile.ClassModel, member: classfile.Member,
                priority: str) -> tuple[str, str]:
        if anonymous_or_synthetic(model):
            return NOT_DECLARABLE, "not-declarable:anonymous-class"
        if SRG_NAME.match(member.name):
            # C2：forge 一族里 `m_288197_` / `f_12345_` 是**原版成员在 SRG 名空间下的名字**。
            # 照抄它写进我们（intermediary 名空间）的垫片，就是给自己长出一个莫须有的成员；
            # 真正该补的那条「覆盖声明」由 `_required_abstract()` 从原版字节按 intermediary 名补。
            return NOT_DECLARABLE, "srg-name"
        if model.is_enum:
            # 枚举常量本身要真初始化状态（常量名 + 顺序 + 构造实参），但我们**能**生成它们：
            # 常量名与顺序从 `ACC_ENUM` 的静态字段取；构造实参不还原，改由我们自己声明一个无参私有构造器
            # （见 render/classify 的说明）。带抽象方法（常量各自实现体）的枚举整类不生成。
            if enum_has_abstract_body(model):
                return NOT_DECLARABLE, "enum-constant-body"
            if member.name == "<init>":
                return NOT_DECLARABLE, "enum-constructor"
            if (member.name == "values" and member.descriptor == "()[L%s;" % model.name) or                     (member.name == "valueOf" and member.descriptor == "(Ljava/lang/String;)L%s;" % model.name):
                return NOT_DECLARABLE, "enum-implicit-member"
            if member.synthetic:
                return NOT_DECLARABLE, "not-declarable:synthetic"
        if member.synthetic:
            # 编译器生成的桥/转发成员：源码里写不出第二条同（名字+形参）的方法，
            # 而它要负的那部分由「父类型要求的 abstract 签名」在生成时补齐。
            return NOT_DECLARABLE, "not-declarable:synthetic"
        if member.name == "<clinit>":
            return NOT_DECLARABLE, "not-declarable:static-initializer"
        if object_inherited(member.name, member.descriptor):
            # 从 `Object` 继承来的三件套：上游类里写一遍只是它的实现选择，我们的垫片再写一遍
            # 就是「比上游多一条公开成员」（缺口表的 EXTRA 栏），而模组不会为它们建入口。
            return NOT_DECLARABLE, "not-declarable:object-inherited"
        if member.name == "<init>":
            if self.super_arguments(model) is None:
                return NEEDS_HUMAN, "super-constructor-absent"
            # G08：构造器不按「P0 有实现体」判人工——异常类那种 `super(msg)` 的构造器被误判成
            # 「构造器要初始化状态」整类跳过（`UnregisteredPermissionException extends RuntimeException` 一批）。
            # 构造器本身是拒绝桩，语义由我们的桩承担。
            return GENERABLE_WITH_STUB, "constructor-stub"
        if member.code is None:
            return GENERABLE_SIGNATURE, "upstream-declaration-only"
        if priority == "P0" and body_kind(member.code, member.census) == "real":
            return NEEDS_HUMAN, "upstream-hot-path-body"
        return GENERABLE_WITH_STUB, "upstream-body-replaced-by-refusal"

    # ---------------------------------------------------------------- 补齐面
    def _finish(self, plan: ClassPlan) -> None:
        plan.members.sort(key=lambda item: (item.name, item.descriptor))
        plan.fields = self._fields(plan.model)
        fresh = plan.owner not in self.own
        if fresh and not plan.model.is_interface and not plan.model.is_annotation:
            # **给生成物补上游构造器面**：子类按上游签名写 `super(a,b,c)`，父类若只声明了无参壳，
            # 那一条 `super` 就落不下去（G 的 B2：185 条 / 75 个父类，头部 AbstractAppender×16…）。
            have = {item.descriptor for item in plan.members if item.name == "<init>"}
            for item in plan.model.methods:
                if item.name != "<init>" or item.synthetic or not item.visible:
                    continue
                if item.descriptor in have:
                    continue
                plan.members.append(Emission(item.name, item.descriptor, item.access, False,
                                             "upstream-ctor"))
                have.add(item.descriptor)
        if fresh and not plan.model.is_interface and not plan.model.is_enum:
            # 一条构造器都没写出来时，Java 会塞一个隐式无参构造器 —— 而它要 `super()`。
            # 父类若没有可见的无参构造器，那个隐式构造器就编不过（javac：无法将构造器应用到给定类型）。
            # 真实事故：`ClassInfo.InterfaceMethod extends ClassInfo.Method` 这种上游只有带参构造器的类。
            if not any(item.name == "<init>" for item in plan.members) and self.super_arguments(plan.model) != []:
                plan.members.append(Emission("<init>", "()V", classfile.ACC_PUBLIC, False, "inherited-ctor"))
        if fresh and not plan.model.is_interface and not plan.model.is_abstract and not plan.model.is_enum:
            emitted = {(item.name, tuple(descriptor_params(item.descriptor))): item
                       for item in plan.members}
            for name, descriptor in self._required_abstract(plan.model):
                key = (name, tuple(descriptor_params(descriptor)))
                present = emitted.get(key)
                if present is not None and self.covers(present.descriptor, descriptor):
                    continue
                if present is not None:
                    continue        # 返回类型不是协变关系：这一条不补，交给 verify 拦
                plan.members.append(Emission(name, descriptor, classfile.ACC_PUBLIC, False, "inherited"))
                emitted[key] = plan.members[-1]
            plan.members.sort(key=lambda item: (item.name, item.descriptor))
        for child in plan.children:
            self._finish(child)
        plan.children = [child for child in plan.children
                         if child.members or child.fields or child.children]

    @staticmethod
    def enum_constants(model: classfile.ClassModel) -> list[Emission]:
        """枚举常量：`ACC_ENUM` 的静态字段，按类文件里的声明顺序（顺序就是 `ordinal()`）。"""
        out = []
        for item in model.fields:
            if not (item.access & classfile.ACC_ENUM) or not item.static:
                continue
            if item.name.startswith("$"):
                continue
            out.append(Emission(item.name, item.descriptor, item.access, False, "enum-constant"))
        return out

    def _fields(self, model: classfile.ClassModel) -> list[Emission]:
        """字段：常量取上游 ConstantValue 原文；实例字段只声明；需要 `<clinit>` 计算的静态字段不写。"""
        out = []
        for item in model.fields:
            if item.synthetic or not item.visible:
                continue
            if item.name == "$VALUES":
                continue
            if model.is_enum and item.access & classfile.ACC_ENUM:
                continue        # 枚举常量由 `enum_constants()` 走常量列表，不能再当静态字段写一遍
            if item.has_constant and item.static:
                out.append(Emission(item.name, item.descriptor, item.access, False, "constant"))
            elif not item.static:
                out.append(Emission(item.name, item.descriptor, item.access, False, "field"))
            else:
                # A5：没有 `ConstantValue` 的公开静态字段（`NodeSorting.ENABLE_CYCLE_WARNING` 这类）。
                # 不写就是「缺成员」，模组一读就 NoSuchFieldError；写出来是**未初始化**的默认值，
                # 这一点在类的 javadoc 里写明「静态状态未初始化」——症状从「链接失败」降级为「读到默认值」。
                out.append(Emission(item.name, item.descriptor, item.access, False, "static-field"))
        out.sort(key=lambda entry: entry.name)
        if model.is_enum:
            return self.enum_constants(model) + out
        return out

    def covers(self, candidate: str, required: str) -> bool:
        """候选方法的返回类型是不是 required 的协变类型（`String get()` 覆盖 `Object get()`）。"""
        got = candidate[candidate.index(")") + 1:]
        want = required[required.index(")") + 1:]
        if got == want:
            return True
        if got.startswith("L") and want.startswith("L"):
            return self.is_subtype(got[1:-1], want[1:-1])
        if got == "V" or want == "V":
            return False
        if got.startswith("[") and want.startswith("["):
            return True
        return False

    def is_subtype(self, candidate: str, required: str) -> bool:
        if candidate == required or required == "java/lang/Object":
            return True
        queue = [candidate]
        seen = set()
        while queue:
            current = queue.pop()
            if current in seen:
                continue
            seen.add(current)
            model = self.model_of(current)
            if model is None:
                return True         # 读不到就按「可能成立」放行，宁可放过也不误判
            if model.super_name:
                if model.super_name == required:
                    return True
                queue.append(model.super_name)
            for parent in model.interfaces:
                if parent == required:
                    return True
                queue.append(parent)
        return False

    def _required_abstract(self, model: classfile.ClassModel) -> list[tuple[str, str]]:
        cached = self._required_cache.get(model.name)
        if cached is not None:
            return cached
        answer = self._required_abstract_uncached(model)
        self._required_cache[model.name] = answer
        return answer

    def _required_abstract_uncached(self, model: classfile.ClassModel) -> list[tuple[str, str]]:
        """父类型链上**真需要本类实现**的 abstract 方法（擦除后的名字+描述符）。

        判据是「链上有一处 abstract 声明，且链上没有一处具体实现」——只看 abstract 会把
        「接口声明 abstract、父类给了 final 实现」这种常态误当成缺口，实测把两个族一起卡死。
        只看上游字节，不看我们的源码。
        """
        required: dict[tuple[str, str], None] = {}
        concrete: set[tuple[str, tuple[str, ...]]] = set()
        queue = [model.super_name] + list(model.interfaces)
        visited = set()
        while queue:
            current = queue.pop()
            if not current:
                continue
            current = self.translate(current)
            if current in visited:
                continue
            visited.add(current)
            parent = self.model_of(current)
            if parent is None:
                continue
            for member in parent.methods:
                # 合成的**桥**也算具体实现：`java.lang.Enum` 的 `compareTo(Object)` 就是桥
                # （真实现是 `compareTo(E)`），整条跳过它会把「枚举已实现 compareTo」判成缺口，
                # 于是每个枚举类都被 class-incomplete 剔掉、一个都生成不出来（G09 27 条的真因）。
                if member.synthetic and member.is_abstract:
                    continue
                if member.is_abstract:
                    if member.visible:
                        required.setdefault((member.name, member.descriptor), None)
                else:
                    concrete.add((member.name, tuple(descriptor_params(member.descriptor))))
            if parent.super_name:
                queue.append(parent.super_name)
            queue.extend(parent.interfaces)
        out = []
        for name, descriptor in required:
            if (name, tuple(descriptor_params(descriptor))) in concrete:
                continue
            out.append((name, descriptor))
        return out


def summarise(verdicts: list[Verdict]) -> dict[str, object]:
    buckets = collections.Counter(verdict.bucket for verdict in verdicts)
    by_priority: dict[str, collections.Counter] = collections.defaultdict(collections.Counter)
    reasons: collections.Counter = collections.Counter()
    for verdict in verdicts:
        by_priority[verdict.bucket][verdict.row.priority] += 1
        if verdict.bucket in (NEEDS_HUMAN, NOT_DECLARABLE, NOT_PUBLIC_SURFACE):
            reasons[verdict.reason.split(":", 1)[0]] += 1
    return {
        "total": len(verdicts),
        "buckets": dict(buckets),
        "by_priority": {key: dict(value) for key, value in by_priority.items()},
        "human_reasons": dict(reasons.most_common()),
    }
