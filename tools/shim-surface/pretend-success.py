#!/usr/bin/env python3
"""pretend-success：盘「垫片方法体只有一条 return 默认值」的候选（问题表 P3）。

为什么需要它，而不是再加一条 `hidden_audit.py` 的形态：`shape2`（`stub-return` /
`stub-empty-collection`）判的是**我们自己的源码形态**，三条判据把它和垫片面挡开了——
`@Override` 直接跳过、`Optional` 返回值直接跳过（见 `hidden_audit.shape2`），而垫片里
「返回假值假装成功」恰恰九成带 `@Override`。另一方面，`stub-return` 只看我们的方法体，
**没有任何上游证据**：`ChunkRenderTypeSet.None#contains` 返回 `false` 与
`FarmlandWaterManager#hasBlockWaterTicket` 返回 `false` 在源码上是同一条命中，
前者是上游语义、后者是没实现。所以这一栏必须两样都有：

1. 我们的方法体：**整段方法体只有一条 `return <默认值>;`**（`null` / `false` / `true` /
   `0` / `-1` / `""` / `Optional.empty()` / `List.of()` / `Map.of()` / `Set.of()` /
   `Collections.empty*()`）。方法体里有第二句（日志、判断、记账）就不算——那已经有形了。
2. 上游的方法体：从上游 jar 里读同名同参数个数的 `Code` 属性，判它是
   `constant`（整段只有压常量 + 返回）还是 `computed`（有调用/字段/新建/分支/数组/算术）。
   `computed` 而我们是常量，才是「假装成功」的**证据**；上游自己也是常量，那是语义常量，
   记 `SEMANTIC-CONSTANT`，不进候选。

判据不够就先说不够：上游类里找不到这个方法记 `NOT-UPSTREAM`；同名同参数个数在上游有两条
以上且形态不同记 `AMBIGUOUS`；类文件读不动记 `UNREADABLE`。这三种都**不猜**，也不并进
「不是缺陷」——读不出不等于没有（项目口径）。

引用面（`--refs`，默认 `~/.capy/work/corpus-scan`）决定派活顺序：被 1.20.1 语料引用的
`REAL-RISK` 排在没被引用的 `CANDIDATE` 前面。**不设「必须为 0」的闸门**——那会逼人往垫片里
塞假实现来凑绿，正是这一栏要防的事。

人工裁定写在 marks 表（`--marks`，`class<TAB>member<TAB>disposition<TAB>reason`），
重新生成时叠加；marks 里指向的候选消失时打 `unused mark` 出来，不静默保留。

用法：
    python tools/shim-surface/pretend-success.py --repo . \\
        --upstream-root D:/Minecraft/meta/libraries \\
        --out libs/shim-surface/pretend-success-candidates.tsv
    python tools/shim-surface/pretend-success.py --self-test
"""

from __future__ import annotations

import argparse
import collections
import hashlib
import os
import struct
import sys
import tempfile
import zipfile
from pathlib import Path

TOOL_VERSION = "1.0.0"

JUDGEMENTS = [
    "ours-body-is-single-default-return",
    "upstream-code-computed-vs-constant",
    "corpus-refs-owner",
]

DEFAULT_REFS = Path.home() / ".capy" / "work" / "corpus-scan"
MANIFEST = Path("tools/shim-surface/upstream-src.manifest")

# ---------------------------------------------------------------------------
# 我们的源码：复用审计器的 Java 解析器（同一个分词/作用域实现，避免两份判据分叉）
# ---------------------------------------------------------------------------


def audit_module():
    """解析器取自本脚本所在的仓库（不是被扫描的那棵树）：夹具树里没有 tools/audit。"""
    here = Path(__file__).resolve().parent.parent / "audit"
    sys.path.insert(0, str(here))
    import hidden_audit  # noqa: PLC0415  （路径先插进 sys.path，再导入）
    return hidden_audit


# ---------------------------------------------------------------------------
# 上游 jar：只读一个方法「是不是整段常量」，所以要解 Code 属性里的字节码
# ---------------------------------------------------------------------------

CP_SIZES = {
    7: 2, 9: 4, 10: 4, 11: 4, 8: 2, 3: 4, 4: 4, 5: 8, 6: 8,
    12: 4, 1: -1, 15: 3, 16: 2, 17: 4, 18: 4, 19: 2, 20: 2,
}

# 指令长度表：0 表示变长，需要专门解。
OP_LEN = [1] * 256
for _op in range(0x10, 0x15):
    OP_LEN[_op] = 0
OP_LEN[0x10] = 2   # bipush
OP_LEN[0x11] = 3   # sipush
OP_LEN[0x12] = 2   # ldc
OP_LEN[0x13] = 3   # ldc_w
OP_LEN[0x14] = 3   # ldc2_w
for _op in range(0x15, 0x1A):   # load 带局部变量下标
    OP_LEN[_op] = 2
for _op in range(0x36, 0x3B):   # store 带局部变量下标
    OP_LEN[_op] = 2
OP_LEN[0x84] = 3   # iinc
for _op in range(0x99, 0xA9):   # if*/goto/jsr
    OP_LEN[_op] = 3
OP_LEN[0xA9] = 2   # ret
OP_LEN[0xAA] = 0   # tableswitch
OP_LEN[0xAB] = 0   # lookupswitch
for _op in range(0xB2, 0xB9):   # getstatic..invokestatic
    OP_LEN[_op] = 3
OP_LEN[0xB9] = 5   # invokeinterface
OP_LEN[0xBA] = 5   # invokedynamic
OP_LEN[0xBB] = 3   # new
OP_LEN[0xBC] = 2   # newarray
OP_LEN[0xBD] = 3   # anewarray
OP_LEN[0xC0] = 3   # checkcast
OP_LEN[0xC1] = 3   # instanceof
OP_LEN[0xC4] = 0   # wide
OP_LEN[0xC5] = 4   # multianewarray
OP_LEN[0xC6] = 3   # ifnull
OP_LEN[0xC7] = 3   # ifnonnull
OP_LEN[0xC8] = 5   # goto_w
OP_LEN[0xC9] = 5   # jsr_w

RETURN_OPS = {0xAC, 0xAD, 0xAE, 0xAF, 0xB0, 0xB1}
PUSH_CONST_OPS = set(range(0x00, 0x15)) - {0x10, 0x11, 0x12, 0x13, 0x14}
PUSH_CONST_OPS |= {0x10, 0x11, 0x12, 0x13, 0x14}
HARMLESS_OPS = PUSH_CONST_OPS | RETURN_OPS | {0x57, 0x58, 0x59, 0x00}  # pop/pop2/dup/nop
# 这些才是「上游真的算了一件事」：调用、字段、新建、类型判定、分支、数组、算术/转换、抛、同步。
WORK_OPS = (
    set(range(0x2E, 0x36)) | set(range(0x4F, 0x57)) | set(range(0x60, 0x84))
    | {0x85, 0x86, 0x87, 0x88, 0x89, 0x8A, 0x8B, 0x8C, 0x8D, 0x8E, 0x8F, 0x90, 0x91, 0x92, 0x93}
    | set(range(0x94, 0x99)) | set(range(0x99, 0xAC)) | {0xAA, 0xAB}
    | set(range(0xB2, 0xBB)) | {0xBB, 0xBC, 0xBD, 0xBF, 0xC2, 0xC3, 0xC5, 0xC6, 0xC7, 0xC8, 0xC9}
)


class ClassReadError(Exception):
    """类文件读不动。调用方必须记 `UNREADABLE`，不许当成「上游没有这个方法」。"""


class _Reader:
    __slots__ = ("data", "pos")

    def __init__(self, data: bytes) -> None:
        self.data = data
        self.pos = 0

    def take(self, count: int) -> bytes:
        end = self.pos + count
        if end > len(self.data):
            raise ClassReadError("类文件在偏移 %d 处提前结束（要 %d 字节）" % (self.pos, count))
        out = self.data[self.pos:end]
        self.pos = end
        return out

    def u1(self) -> int:
        return self.take(1)[0]

    def u2(self) -> int:
        return struct.unpack(">H", self.take(2))[0]

    def u4(self) -> int:
        return struct.unpack(">I", self.take(4))[0]


def _read_pool(reader: _Reader) -> dict:
    count = reader.u2()
    pool: dict = {}
    index = 1
    while index < count:
        tag = reader.u1()
        if tag not in CP_SIZES:
            raise ClassReadError("常量池第 %d 项 tag=%d 不认识" % (index, tag))
        if tag == 1:
            length = reader.u2()
            pool[index] = reader.take(length).decode("utf-8", "replace")
        else:
            size = CP_SIZES[tag]
            if size < 0:
                raise ClassReadError("常量池第 %d 项 tag=%d 没有长度" % (index, tag))
            reader.take(size)
        index += 2 if tag in (5, 6) else 1
    return pool


def _skip_attributes(reader: _Reader) -> None:
    for _ in range(reader.u2()):
        reader.u2()
        reader.take(reader.u4())


def _decode_code(code: bytes) -> tuple[list[int], bool]:
    """返回 (opcode 列表, 是否完整解码)。解不开时第二项为 False——调用方据此记 UNREADABLE。"""
    ops: list[int] = []
    i = 0
    n = len(code)
    while i < n:
        op = code[i]
        ops.append(op)
        if op in (0xAA, 0xAB):
            pad = (4 - (i + 1) % 4) % 4
            base = i + 1 + pad
            if base + 8 > n:
                return ops, False
            if op == 0xAA:
                low, high = struct.unpack(">ii", code[base + 4:base + 12])
                count = high - low + 1
                size = 12 + 4 * count
            else:
                count = struct.unpack(">i", code[base + 4:base + 8])[0]
                size = 8 + 8 * count
            i = base + size
        elif op == 0xC4:   # wide
            if i + 1 >= n:
                return ops, False
            i += 6 if code[i + 1] == 0x84 else 4
        else:
            length = OP_LEN[op]
            i += length
        if i > n:
            return ops, False
    return ops, i == n


def read_class_methods(data: bytes) -> dict:
    """{ (name, descriptor): "constant"|"computed" }。构造器/<clinit> 不记。"""
    reader = _Reader(data)
    if reader.u4() != 0xCAFEBABE:
        raise ClassReadError("不是 class 文件（magic 对不上）")
    reader.u2()
    reader.u2()
    pool = _read_pool(reader)
    reader.u2()          # access
    reader.u2()          # this
    reader.u2()          # super
    for _ in range(reader.u2()):
        reader.u2()      # interfaces
    for _ in range(reader.u2()):   # fields
        reader.u2()
        reader.u2()
        reader.u2()
        _skip_attributes(reader)
    out: dict = {}
    for _ in range(reader.u2()):   # methods
        access = reader.u2()
        name = pool.get(reader.u2())
        descriptor = pool.get(reader.u2())
        code = None
        for _ in range(reader.u2()):
            attr_name = pool.get(reader.u2())
            body = reader.take(reader.u4())
            if attr_name == "Code":
                inner = _Reader(body)
                inner.u2()
                inner.u2()
                code = inner.take(inner.u4())
        if not isinstance(name, str) or not isinstance(descriptor, str):
            raise ClassReadError("方法名/描述符指向的不是 UTF8 常量")
        if name in ("<init>", "<clinit>"):
            continue
        if access & 0x0100 or access & 0x0400:   # native / abstract：没有 Code
            out[(name, descriptor)] = "constant"   # 上游声明无实现：由实现方给值，不是常量语义
            continue
        if code is None:
            raise ClassReadError("方法 %s%s 没有 Code 属性" % (name, descriptor))
        ops, complete = _decode_code(code)
        if not complete:
            raise ClassReadError("方法 %s%s 的字节码解不开" % (name, descriptor))
        work = any(op in WORK_OPS for op in ops)
        returns = sum(1 for op in ops if op in RETURN_OPS)
        constant = (not work) and returns == 1 and all(op in HARMLESS_OPS for op in ops)
        out[(name, descriptor)] = "constant" if constant else "computed"
    _skip_attributes(reader)
    return out


def load_upstream(repo: Path, root: Path | None) -> tuple[dict, list[str], str]:
    """{ 内部名: { (name, desc): shape } } + 缺失清单 + 输入摘要。

    「缺件」与「读取失败」都要回到调用方：上游 jar 少一件，`absent` 就不再是证据，
    只能说「在这几件里没找到」。查不到不等于不存在。
    """
    classes: dict = {}
    missing: list[str] = []
    manifest = repo / MANIFEST
    if not manifest.is_file():
        return classes, ["manifest.absent"], "no-manifest"
    digest = hashlib.sha256()
    rows = 0
    for line in manifest.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#") or line.startswith("coordinate"):
            continue
        parts = line.split("\t")
        if len(parts) < 4:
            continue
        coordinate, relative = parts[0], parts[1]
        candidates = []
        if root is not None:
            candidates.append(root / relative)
        candidates.append(Path.home() / ".capy" / "work" / relative)
        jar = next((p for p in candidates if p.is_file()), None)
        if jar is None:
            missing.append(coordinate)
            continue
        rows += 1
        digest.update(jar.name.encode("utf-8"))
        digest.update(str(jar.stat().st_size).encode("ascii"))
        try:
            with zipfile.ZipFile(jar) as archive:
                for entry in archive.namelist():
                    if not entry.endswith(".class") or entry.startswith("META-INF/"):
                        continue
                    if entry.endswith("module-info.class"):
                        continue
                    internal = entry[:-6]
                    try:
                        classes[internal] = read_class_methods(archive.read(entry))
                    except ClassReadError:
                        classes[internal] = None   # 记「读不动」，不记「没有」
        except (zipfile.BadZipFile, OSError):
            missing.append(coordinate + "（jar 打不开）")
    return classes, missing, "%d jars sha256=%s" % (rows, digest.hexdigest()[:16])


# ---------------------------------------------------------------------------
# 语料引用面：被真实制品调过的成员优先派活
# ---------------------------------------------------------------------------


SURFACE = Path("libs")


def load_surface(repo: Path) -> dict:
    """上游成员面基线（`libs/shim-upstream-surface-<sha8>.tsv.gz`）：类名或 upstream 类名 → 成员集。

    为什么要它：上游 jar 缺件时 `Code` 读不到，只剩「没找到」——而「没找到」既可能是上游没有，
    也可能是我们没取到。这份基线是 jar 在场时生成、带 sha 登记过的成员声明，能回答前半句：
    成员在上游面里，只是这次取不到字节码。
    """
    import glob
    import gzip

    candidates = sorted(glob.glob(str(repo / SURFACE / "shim-upstream-surface-*.tsv.gz")))
    if not candidates:
        return {}, set(), []
    surface: dict = collections.defaultdict(set)
    sources: set = set()
    with gzip.open(candidates[-1], "rt", encoding="utf-8") as fh:
        for line in fh:
            if line.startswith("#"):
                continue
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 8:
                continue
            if len(parts) >= 10 and parts[0] in ("CLASS", "MEMBER"):
                sources.add(parts[9])
            if parts[0] == "CLASS":
                surface.setdefault(parts[1], set())
                surface.setdefault(parts[6], set())
            elif parts[0] == "MEMBER" and parts[2] == "M":
                size = _arity_of(parts[4])
                surface[parts[1]].add((parts[3], parts[7], size))
                surface[parts[6]].add((parts[3], parts[7], size))
    # 基线自己是「按清单生成」的：清单里有、基线里没有的 jar，它的类不可能出现在 surface 里。
    # 少算这一格，就会把「这份基线根本没收录那一件」读成「上游没有这个类」。
    have = {":".join(src.split(":")[:2]) for src in sources}
    incomplete = []
    manifest = repo / MANIFEST
    if manifest.is_file():
        for line in manifest.read_text(encoding="utf-8").splitlines():
            if not line.strip() or line.startswith("#") or line.startswith("coordinate"):
                continue
            coordinate = line.split("\t")[0]
            if ":".join(coordinate.split(":")[:2]) not in have:
                incomplete.append(coordinate)
    return surface, sources, incomplete


def load_refs(directory: Path) -> tuple[dict, str]:
    counts: dict = collections.Counter()
    if not directory.is_dir():
        return counts, "refs.absent"
    digest = hashlib.sha256()
    artifacts = 0
    for path in sorted(directory.glob("refs.*.tsv")):
        if path.name == "refs.tsv" or path.name.startswith(("refs.nm", "refs.norm")):
            continue
        artifacts += 1
        digest.update(path.name.encode("utf-8"))
        digest.update(path.read_bytes())
        seen = set()
        for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
            parts = line.split("\t")
            if len(parts) < 4:
                continue
            key = (parts[0], parts[1], parts[2])
            if key not in seen:
                seen.add(key)
                counts[key] += 1
    return counts, "%d artifacts digest=%s" % (artifacts, digest.hexdigest()[:16])


# ---------------------------------------------------------------------------
# 扫描
# ---------------------------------------------------------------------------


def internal_name(unit, fqn: str) -> str:
    """源码里的 FQN → 类文件内部名（嵌套类用 `$`，这是两套拼法的唯一区别）。"""
    package = unit.package or ""
    if package and fqn.startswith(package + "."):
        nested = fqn[len(package) + 1:].split(".")
        return "/".join(package.split(".")) + "/" + "$".join(nested)
    return "/".join(fqn.split("."))


def java_source_units(repo: Path):
    base = repo / "src" / "main" / "java"
    for path in sorted(base.rglob("*.java")):
        yield path, path.relative_to(repo).as_posix()


def flatten(value) -> str:
    if isinstance(value, str):
        return value
    if isinstance(value, dict):
        return " ".join("%s=%s" % (k, flatten(v)) for k, v in value.items())
    if isinstance(value, (list, tuple)):
        return ",".join(flatten(v) for v in value)
    return str(value)


def marks_path_rows(path: Path | None) -> dict:
    marks: dict = {}
    if path is None or not path.is_file():
        return marks
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        parts = line.split("\t")
        if len(parts) < 4:
            continue
        marks[(parts[0].strip(), parts[1].strip())] = (parts[2].strip(), parts[3].strip())
    return marks


def scan(repo: Path, upstream_root: Path | None, refs_dir: Path | None, marks: dict):
    hidden = audit_module()
    upstream_classes, upstream_missing, upstream_desc = load_upstream(repo, upstream_root)
    surface, _surface_sources, surface_baseline_gaps = load_surface(repo)
    # 判 own-type 时只认「jar 物理缺件」：基线没收录（如 log4j 在场却没进基线）说明不了上游没有，
    # 那种类要么字节码能读到（走 absent）、要么根本不在 jar 里（才轮得到 own-type）。
    surface_gaps = [coord for coord in upstream_missing if "（" not in coord]
    refs, refs_desc = load_refs(refs_dir) if refs_dir is not None else ({}, "refs.off")
    rows = []
    for path, rel in java_source_units(repo):
        if not hidden.is_shim(rel):
            continue
        unit = hidden.parse_unit(str(path), rel, False)
        for member in unit.members:
            if member.kind != "method" or member.body_start < 0:
                continue
            if member.name in ("<init>", "<clinit>") or member.returns_void:
                continue
            if hidden.visibility(member) not in ("public", "protected"):
                continue
            body = single_default_return(hidden, unit, member)
            if body is None:
                continue
            key_class = member.owner
            key_member = "%s#%s" % (member.owner.split(".")[-1], member.name)
            simple_owner = member.owner.split(".")[-1]
            refs_hit = sum(
                count for (owner, kind, name), count in refs.items()
                if kind == "M" and name == member.name
                and owner.replace(".", "/").split("/")[-1] == simple_owner
            )
            matched = match_upstream(upstream_classes, internal_name(unit, member.owner),
                                     member.name, member.arity, complete=not upstream_missing,
                                     surface=surface, surface_gaps=surface_gaps)
            row = {
                "class": key_class,
                "member": key_member,
                "arity": member.arity,
                "our.body": body,
                "our.line": member.line,
                "override": "@Override" in (member.annotations or ()),
                "refs": refs_hit,
                "upstream": matched["shape"],
                "upstream.match": matched["match"],
                "upstream.body": matched["detail"],
            }
            row["bucket"] = bucket_of(row)
            mark = marks.pop((key_class, key_member), None)
            row["disposition"], row["reason"] = mark if mark else ("unreviewed", "")
            rows.append(row)
    rows.sort(key=lambda r: (BUCKET_ORDER.index(r["bucket"]), -r["refs"], r["class"], r["member"]))
    return rows, {
        "upstream": upstream_desc,
        "upstream.missing": upstream_missing,
        "refs": refs_desc,
        "surface.baseline_gaps": surface_baseline_gaps,
        "unused_marks": sorted(marks),
        "tool": "pretend-success.py %s" % TOOL_VERSION,
        "judgements": JUDGEMENTS,
    }


BUCKET_ORDER = ["REAL-RISK", "CANDIDATE", "NOT-UPSTREAM", "OWN-TYPE", "SEMANTIC-CONSTANT", "UNVERIFIED"]


def bucket_of(row: dict) -> str:
    shape = row["upstream"]
    if shape == "computed":
        return "REAL-RISK" if row["refs"] > 0 else "CANDIDATE"
    if shape == "constant":
        return "SEMANTIC-CONSTANT"
    if shape == "absent":
        return "NOT-UPSTREAM"
    if shape == "own-type":
        return "OWN-TYPE"
    return "UNVERIFIED"


def match_upstream(classes: dict, internal: str, name: str, arity: int,
                   complete: bool, surface: dict | None = None,
                   surface_gaps: list | None = None) -> dict:
    """上游同名同参数个数的方法形态。多义、缺类、读不动、上游不全都不猜。"""
    surface = surface or {}
    gaps = surface_gaps or []
    if not classes:
        return _surface_only(surface, internal, name, arity, "no-upstream-input", gaps)
    if internal not in classes:
        return _surface_only(surface, internal, name, arity,
                             "class-absent-with-missing-jars" if not complete
                             else "class-not-in-upstream", gaps)
    methods = classes[internal]
    if methods is None:
        return {"shape": "unreadable", "match": "class-error", "detail": ""}
    hits = [(desc, shape) for (mname, desc), shape in methods.items()
            if mname == name and _arity_of(desc) == arity]
    if not hits:
        by_name = [(desc, shape) for (mname, desc), shape in methods.items() if mname == name]
        if by_name:
            return {"shape": "ambiguous", "match": "name-only",
                    "detail": "上游同名 %d 条、参数个数都对不上" % len(by_name)}
        # 这个类的字节码已经读到了，但可能是**另一套命名空间**：forge 的 universal jar 里是
        # `m_81377_`，我们源码里写的是 intermediary 的 `method_9211`。面基线两套都登记过，
        # 拿它把两种拼写对上，才不会把「拼写不同」读成「上游没有这个方法」。
        pair = _surface_pair(surface, internal, name, arity)
        if pair is not None:
            counterpart = pair[1] if pair[0] == name else pair[0]
            if counterpart and counterpart != name and any(
                    mname == counterpart and _arity_of(desc) == arity
                    for (mname, desc) in methods):
                return {"shape": "unverified", "match": "namespace-mismatch",
                        "detail": "上游面登记 %s↔%s，jar 里是 %s：两套拼写要先映射才能比字节码"
                                  % (pair[0], pair[1], counterpart)}
        # 类字节码在手、成员不在里面、也不是拼写问题：就是上游没有这个方法。
        return {"shape": "absent", "match": "member-not-in-upstream-bytecode",
                "detail": "上游这个类的字节码已读到，里面没有同名同参数个数的成员"}
    shapes = {shape for _desc, shape in hits}
    if len(shapes) > 1:
        return {"shape": "ambiguous", "match": "name+arity",
                "detail": "上游 %d 条同名同参数个数、形态不一（%s）"
                          % (len(hits), ",".join(sorted(shapes)))}
    return {"shape": shapes.pop(), "match": "name+arity",
            "detail": "%d 条同名同参数个数：%s" % (len(hits), hits[0][0])}


# 基线缺件时，只有它自己那一族的包会受影响：fabric-loader 不可能提供 net/minecraftforge/** 的类。
# 清单里每一件上游 jar 的包前缀都写在这里；没列到的坐标按「不影响符号归属」处理（不会因此判成 own-type）。
FAMILY_PREFIXES = {
    "net.fabricmc:fabric-loader": ("net/fabricmc/loader/",),
    "net.fabricmc:fabric-api": ("net/fabricmc/fabric/", "net/fabricmc/api/"),
    "org.apache.ant:ant": ("org/apache/tools/", "org/apache/ant/"),
    "org.apache.maven:maven-artifact": ("org/apache/maven/",),
    "org.apache.logging.log4j:log4j-api": ("org/apache/logging/",),
    "org.apache.logging.log4j:log4j-core": ("org/apache/logging/",),
    "org.spongepowered:mixin": ("org/spongepowered/",),
    "net.minecraftforge:forge": ("net/minecraftforge/", "net/neoforged/"),
    "net.minecraftforge:fmlloader": ("net/minecraftforge/fml/",),
    "net.minecraftforge:fmlcore": ("net/minecraftforge/fml/",),
    "net.minecraftforge:fmlearlydisplay": ("net/minecraftforge/fml/earlydisplay/",),
    "net.minecraftforge:eventbus": ("net/minecraftforge/eventbus/",),
    "net.minecraftforge:forgespi": ("net/minecraftforge/forgespi/", "net/minecraftforge/api/"),
    "net.minecraftforge:accesstransformers": ("net/minecraftforge/accesstransformers/",),
    "net.minecraftforge:coremods": ("net/minecraftforge/coremods/",),
    "net.minecraftforge:srgutils": ("net/minecraftforge/srgutils/",),
    "net.minecraftforge:installertools": ("net/minecraftforge/installertools/",),
    "net.minecraftforge:jarsplitter": ("net/minecraftforge/jarsplitter/",),
    "net.minecraftforge:ForgeAutoRenamingTool": ("net/minecraftforge/fart/",),
    "net.minecraftforge:javafmllanguage": ("net/minecraftforge/fml/javafml/",),
    "net.minecraftforge:lowcodelanguage": ("net/minecraftforge/fml/lowcode/",),
    "net.minecraftforge:mclanguage": ("net/minecraftforge/fml/mclanguage/",),
    "net.minecraftforge:unsafe": ("net/minecraftforge/unsafe/",),
    "net.minecraftforge:JarJarSelector": ("net/minecraftforge/jarjar/",),
    "net.minecraftforge:JarJarMetadata": ("net/minecraftforge/jarjar/",),
    "net.minecraftforge:JarJarFileSystems": ("net/minecraftforge/jarjar/",),
    "net.minecraftforge:binarypatcher": ("net/minecraftforge/binpatches/",),
    "net.minecraftforge:mergetool": ("net/minecraftforge/mergetool/",),
    "com.electronwill.night-config:core": ("com/electronwill/",),
    "com.electronwill.night-config:toml": ("com/electronwill/",),
    "cpw.mods:securejarhandler": ("cpw/mods/",),
    "cpw.mods:modlauncher": ("cpw/mods/",),
    "cpw.mods:bootstraplauncher": ("cpw/mods/",),
}


def _surface_pair(surface: dict, internal: str, name: str, arity: int):
    """在面基线里按名字或 upstream 名找这个成员，返回 (member, member.upstream)。"""
    for (member, upstream, size) in surface.get(internal) or ():
        if size == arity and name in (member, upstream):
            return member, upstream
    return None


def _surface_only(surface: dict, internal: str, name: str, arity: int, why: str,
                  gaps: list | None = None) -> dict:
    """字节码取不到时，用上游成员面基线回答「上游到底有没有这个类/成员」。"""
    if not surface:
        return {"shape": "unverified", "match": "no-upstream-surface", "detail": why}
    declared = surface.get(internal)
    if declared is None:
        # 缺件只影响它自己那一族的包：fabric-loader 不可能提供 net/minecraftforge/** 的类。
        for gap in gaps or ():
            prefixes = FAMILY_PREFIXES.get(":".join(gap.split(":")[:2]), ())
            if any(internal.startswith(prefix) for prefix in prefixes):
                return {"shape": "unverified", "match": "class-not-in-surface-with-missing-jars",
                        "detail": "基线缺 %s，这个类可能就在那一件里" % gap}
        return {"shape": "own-type", "match": "class-not-in-upstream-surface",
                "detail": "上游成员面基线里没有这个类，且它不在任何缺件 jar 的包下：按我方自有类型处理"}
    hit = next(((member, upstream) for (member, upstream, size) in declared
                if name in (member, upstream) and size == arity), None)
    if hit is not None:
        return {"shape": "unverified", "match": "declared-upstream-no-bytecode",
                "detail": "上游面登记过 %s/%s，这次取不到它的字节码（%s）" % (hit[0], hit[1], why)}
    return {"shape": "absent", "match": "member-not-in-upstream-surface",
            "detail": "上游面里这个类没有同名同参数个数的成员（%s）" % why}


def _arity_of(descriptor: str) -> int:
    if not descriptor.startswith("("):
        return -1
    inner = descriptor[1:descriptor.index(")")] if ")" in descriptor else ""
    count = 0
    i = 0
    while i < len(inner):
        if inner[i] == "[":
            i += 1
            continue
        if inner[i] == "L":
            i = inner.index(";", i) + 1
            count += 1
            continue
        i += 1
        count += 1
    return count


DEFAULT_BODY_EXPRESSIONS = {
    "null", "false", "true", "0", "0L", "0.0", "0.0f", "-1", '""', "''",
    "List.of()", "Map.of()", "Set.of()", "Optional.empty()",
    "Collections.emptyList()", "Collections.emptyMap()", "Collections.emptySet()",
    "new ArrayList<>()", "new LinkedList<>()", "new HashMap<>()",
    "new LinkedHashMap<>()", "new HashSet<>()", "new LinkedHashSet<>()",
}


def single_default_return(hidden, unit, member) -> str | None:
    """方法体（剥注释后）只有一条 `return <默认值>;` 时返回那个默认值的原文。"""
    rets = hidden.top_level_returns(unit, member)
    if len(rets) != 1:
        return None
    _line, start, end, sole = rets[0]
    if not sole:
        return None
    expr = "".join(tok.text for tok in unit.toks[start:end])
    normalized = expr.replace(" ", "")
    factory = hidden.empty_factory(unit.toks, start, end)
    if normalized not in DEFAULT_BODY_EXPRESSIONS and factory is None:
        return None
    # 方法体里除这一条 return 之外不许有第二句（有判断/日志/记账就不算「只有一条 return」）。
    body_tokens = [tok.text for tok in unit.toks[member.body_start + 1:member.body_end]
                   if tok.text not in ("{", "}")]
    statement = ["return"] + [tok.text for tok in unit.toks[start:end]] + [";"]
    if body_tokens != statement:
        return None
    return expr


def render(rows: list[dict], meta: dict) -> str:
    lines = [
        "# pretend-success candidate table; produced by tools/shim-surface/pretend-success.py %s" % TOOL_VERSION,
        "# judgements: %s" % ",".join(JUDGEMENTS),
        "# inputs: upstream=%s | refs=%s" % (meta["upstream"], meta["refs"]),
        "# columns: bucket\tclass\tmember\tour.body\tour.line\toverride\trefs\tupstream\t"
        "upstream.match\tupstream.body\tdisposition\treason",
        "# bucket: REAL-RISK(上游算过、语料调用过) | CANDIDATE(上游算过、语料没调用) |"
        " NOT-UPSTREAM(上游面里没有这个方法) | OWN-TYPE(上游面里没有这个类：我方自有类型) |"
        " SEMANTIC-CONSTANT(上游自己也是常量) | UNVERIFIED(成员已登记但字节码取不到/同名多义)",
    ]
    if meta["upstream.missing"]:
        lines.append("# upstream jars absent: " + ", ".join(meta["upstream.missing"]))
    if meta.get("surface.baseline_gaps"):
        lines.append("# upstream surface baseline did not record (only informational): "
                     + ", ".join(meta["surface.baseline_gaps"]))
    for row in rows:
        lines.append("\t".join(str(row[key]) for key in (
            "bucket", "class", "member", "our.body", "our.line", "override", "refs",
            "upstream", "upstream.match", "upstream.body", "disposition", "reason")))
    for class_name, member in meta["unused_marks"]:
        lines.append("# unused mark: %s\t%s（该候选已不存在，裁掉这条 marks 行）" % (class_name, member))
    return "\n".join(lines) + "\n"


# ---------------------------------------------------------------------------
# 自测：夹具必须能红
# ---------------------------------------------------------------------------


def _mini_class(methods: list[tuple[str, str, bytes]]) -> bytes:
    """造一只最小 class 文件（只为验字节码解码器：不做 verify）。"""
    pool: list[tuple[int, bytes]] = []

    def utf8(text: str) -> int:
        raw = text.encode("utf-8")
        pool.append((1, struct.pack(">H", len(raw)) + raw))
        return len(pool)

    def klass(name_index: int) -> int:
        pool.append((7, struct.pack(">H", name_index)))
        return len(pool)

    this_name = utf8("fx/Up")
    this_class = klass(this_name)
    super_name = utf8("java/lang/Object")
    super_class = klass(super_name)
    code_name = utf8("Code")
    entries = []
    for name, descriptor, code in methods:
        n = utf8(name)
        d = utf8(descriptor)
        entries.append((0x0001, n, d, code))
    body = struct.pack(">HHH", 0x0021, this_class, super_class)
    body += struct.pack(">H", 0)
    body += struct.pack(">H", 0)
    body += struct.pack(">H", len(entries))
    for _access, name_index, descriptor_index, code in entries:
        body += struct.pack(">HHH", 0x0001, name_index, descriptor_index)
        code_attr = struct.pack(">HHI", 1, len(code), len(code)) + code + struct.pack(">HH", 0, 0)
        body += struct.pack(">H", 1) + struct.pack(">HI", code_name, len(code_attr)) + code_attr
    body += struct.pack(">H", 0)
    head = struct.pack(">IHH", 0xCAFEBABE, 0, 52) + struct.pack(">H", len(pool) + 1)
    blob = head
    for tag, payload in pool:
        blob += struct.pack(">B", tag) + payload
    return blob + body


def self_test() -> int:
    failures: list[str] = []

    def check(name: str, ok: bool, detail: str = "") -> None:
        if not ok:
            failures.append("%s %s" % (name, detail))
        print(("  ok   " if ok else "  FAIL ") + name + ("" if ok else "  " + detail))

    # 1) 真 jar 上的解码器：guava 的工厂方法必须判 computed（防「自己写的类自己读」的假绿）
    guava = DEFAULT_GUAVA()
    if guava is not None:
        with zipfile.ZipFile(guava) as archive:
            table = read_class_methods(archive.read("com/google/common/collect/ImmutableList.class"))
        shapes = [shape for (name, _desc), shape in table.items() if name == "of"]
        check("real-jar: ImmutableList#of 判 computed", bool(shapes) and all(s == "computed" for s in shapes), str(shapes))
    else:
        check("real-jar: guava 不在本机，跳过", True, "（只是跳过，不当成通过）")

    # 2) 合成 class：常量法与算术法必须分开
    blob = _mini_class([
        ("constFalse", "()Z", bytes([0x03, 0xAC])),          # iconst_0; ireturn
        ("computedAdd", "(II)I", bytes([0x1A, 0x1B, 0x60, 0xAC])),  # iload_0; iload_1; iadd; ireturn
        ("constString", "()Ljava/lang/String;", bytes([0x12, 0x02, 0xB0])),  # ldc #2; areturn
    ])
    table = read_class_methods(blob)
    check("synthetic: constFalse=constant", table.get(("constFalse", "()Z")) == "constant", str(table))
    check("synthetic: computedAdd=computed", table.get(("computedAdd", "(II)I")) == "computed", str(table))

    # 2b) own-type / unverified / not-upstream 的分界：三条反向夹具（直接判 match_upstream）
    fake_classes = {("net/minecraftforge/fx/Live"): {("present", "()Z"): "constant"}}
    r1 = match_upstream(fake_classes, "net/minecraftforge/fx/Live", "missing", 0,
                        complete=False, surface={"net/minecraftforge/fx/Live": set()})
    check("class-readable+member-missing -> absent（不许回退缺件）",
          r1["shape"] == "absent", str(r1))
    r2 = match_upstream({}, "net/fabricmc/loader/api/Foo", "bar", 0, complete=False,
                        surface={"net/minecraftforge/fx/Other": set()},
                        surface_gaps=["net.fabricmc:fabric-loader:0.15.11"])
    check("class-missing+该族缺件 -> unverified",
          r2["shape"] == "unverified" and r2["match"] == "class-not-in-surface-with-missing-jars",
          str(r2))
    r3 = match_upstream({}, "net/minecraftforge/fx/Ours", "bar", 0, complete=False,
                        surface={"net/minecraftforge/fx/Other": set()},
                        surface_gaps=["net.fabricmc:fabric-loader:0.15.11"])
    check("class-missing+该族在基线里 -> own-type", r3["shape"] == "own-type", str(r3))
    r4 = match_upstream({("net/minecraftforge/fx/Live"): {("m_81377_", "()Z"): "computed"}},
                        "net/minecraftforge/fx/Live", "method_9211", 0, complete=True,
                        surface={"net/minecraftforge/fx/Live": {("method_9211", "m_81377_", 0)}})
    check("两套拼写不算「上游没有」 -> namespace-mismatch",
          r4["shape"] == "unverified" and r4["match"] == "namespace-mismatch", str(r4))

    # 2c) 不变量：清单里每个 group:artifact 都要有包前缀（否则缺件时它的类会被判成我方自有类型）
    manifest = Path(__file__).resolve().parent.parent.parent / MANIFEST
    if manifest.is_file():
        coords = set()
        for line in manifest.read_text(encoding="utf-8").splitlines():
            if not line.strip() or line.startswith("#") or line.startswith("coordinate"):
                continue
            coord = ":".join(line.split("\t")[0].split(":")[:2])
            coords.add(coord)
        missing_family = sorted(c for c in coords if c not in FAMILY_PREFIXES)
        check("manifest 每一族都有前缀映射", not missing_family, str(missing_family))
    else:
        check("manifest 不在本机（跳过族前缀不变量）", True, str(manifest))

    # 3) 端到端夹具：@Override 的假值要抓、有第二句的不抓、marks 要盖住 disposition
    tmp = Path(tempfile.mkdtemp(prefix="pretend-success-selftest-"))
    shim = tmp / "src" / "main" / "java" / "net" / "minecraftforge" / "fx"
    shim.mkdir(parents=True)
    (shim / "Shim.java").write_text(
        "package net.minecraftforge.fx;\n"
        "import java.util.List;\n"
        "public class Shim {\n"
        "  @Override public boolean isClient() { return false; }\n"
        "  public int size() { return 0; }\n"
        "  public List<String> names() { return List.of(); }\n"
        "  public String version() { return \"\"; }\n"
        "  public boolean hasLedger() { ledger.add(\"x\"); return false; }\n"
        "  public boolean throwsOut() { throw new UnsupportedOperationException(); }\n"
        "  private boolean hidden() { return false; }\n"
        "  void ledgerCall() { }\n"
        "  java.util.List<String> ledger = new java.util.ArrayList<>();\n"
        "}\n", encoding="utf-8")
    plain = tmp / "src" / "main" / "java" / "dev" / "unimute"
    plain.mkdir(parents=True)
    (plain / "NotShim.java").write_text(
        "package dev.unimute;\npublic class NotShim { public boolean ok() { return false; } }\n",
        encoding="utf-8")
    marks_file = tmp / "marks.tsv"
    marks_file.write_text(
        "net.minecraftforge.fx.Shim\tShim#version\tsemantic-constant\t上游 getVersion 也返回常量字段，这条不是桩\n",
        encoding="utf-8")
    marks = marks_path_rows(marks_file)
    rows, meta = scan(tmp, None, None, marks)
    by_member = {row["member"]: row for row in rows}
    check("e2e: @Override 假值被抓", "Shim#isClient" in by_member)
    check("e2e: return 0 被抓", "Shim#size" in by_member)
    check("e2e: 空集合被抓", "Shim#names" in by_member, str(sorted(by_member)))
    check("e2e: 有第二句的不抓", "Shim#hasLedger" not in by_member)
    check("e2e: 抛未实现的不抓（那是 P2）", "Shim#throwsOut" not in by_member)
    check("e2e: 非 public 不抓", "Shim#hidden" not in by_member)
    check("e2e: 非垫片包不抓", not any("NotShim" in row["member"] for row in rows))
    check("e2e: marks 覆盖 disposition",
          by_member.get("Shim#version", {}).get("disposition") == "semantic-constant",
          str(by_member.get("Shim#version")))
    check("e2e: 没有上游 jar 时落 UNVERIFIED（不猜）",
          all(row["bucket"] == "UNVERIFIED" for row in rows),
          str({row["bucket"] for row in rows}))
    check("e2e: 全部 marks 都被消费", meta["unused_marks"] == [], str(meta["unused_marks"]))
    stale = marks_path_rows(marks_file)
    stale[("net.minecraftforge.fx.Shim", "Shim#gone")] = ("deferred", "x")
    rows2, meta2 = scan(tmp, None, None, stale)
    check("e2e: 指向消失候选的 marks 记 unused",
          (("net.minecraftforge.fx.Shim", "Shim#gone") in meta2["unused_marks"]),
          str(meta2["unused_marks"]))

    print("[OK] 自测通过" if not failures else "[FAIL] 自测失败 %d 项" % len(failures))
    return 0 if not failures else 1


def DEFAULT_GUAVA() -> Path | None:
    candidate = Path(__file__).resolve().parent.parent.parent / "libs" / "guava-31.1-jre.jar"
    return candidate if candidate.is_file() else None


# ---------------------------------------------------------------------------


def main(argv=None) -> int:
    for stream in (sys.stdout, sys.stderr):
        if hasattr(stream, "reconfigure"):
            stream.reconfigure(encoding="utf-8", errors="replace")
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", default=".")
    parser.add_argument("--upstream-root", default=None)
    parser.add_argument("--refs", default=str(DEFAULT_REFS))
    parser.add_argument("--marks", default="libs/shim-surface/pretend-success-marks.tsv")
    parser.add_argument("--out", default=None)
    parser.add_argument("--self-test", action="store_true")
    parser.add_argument("--fail-on-real-risk", action="store_true")
    args = parser.parse_args(argv)
    if args.self_test:
        return self_test()

    repo = Path(args.repo).resolve()
    upstream_root = Path(args.upstream_root) if args.upstream_root else None
    marks = marks_path_rows(Path(args.marks))
    refs_dir = Path(os.path.expanduser(args.refs))
    if not refs_dir.is_dir():
        print("WARN --refs 指向的目录不存在：%s（引用面为 absent，REAL-RISK 无法判定）" % refs_dir)
    rows, meta = scan(repo, upstream_root, refs_dir, marks)
    text = render(rows, meta)
    if args.out:
        out = repo / args.out
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(text, encoding="utf-8")
    else:
        sys.stdout.write(text)

    counts = collections.Counter(row["bucket"] for row in rows)
    print("pretend-success candidates=%d real-risk=%d candidate=%d not-upstream=%d "
          "own-type=%d semantic-constant=%d unverified=%d"
          % (len(rows), counts["REAL-RISK"], counts["CANDIDATE"], counts["NOT-UPSTREAM"],
             counts["OWN-TYPE"], counts["SEMANTIC-CONSTANT"], counts["UNVERIFIED"]))
    reasons = collections.Counter(row["upstream.match"] for row in rows
                                  if row["bucket"] in ("UNVERIFIED", "OWN-TYPE"))
    if reasons:
        print("unresolved by reason: " + ", ".join("%s=%d" % kv for kv in sorted(reasons.items())))
    if meta["upstream.missing"]:
        print("upstream jars absent: " + ", ".join(meta["upstream.missing"]))
    for unused in meta["unused_marks"]:
        print("unused mark: %s\t%s" % unused)
    if args.fail_on_real_risk and counts["REAL-RISK"]:
        return 6
    return 0


if __name__ == "__main__":
    sys.exit(main())
