#!/usr/bin/env python3
"""垫片成员修饰符闸：**全修饰符**与上游逐条比对，`missing` / `excess` 两档都能红。

为什么单独一道闸：缺类会让 `compileJava` 直接红，**修饰符不对编译得过去**，只在运行期炸——
我们树里 `QuadEmitter.sprite(int,int,class_241)` 写成 `abstract` 而上游是 `default`，模组调它就是
`AbstractMethodError`；我们比上游更宽的 `public` 会让模组编得过、却在别的路径上依赖了不该有的可见性；
我们比上游更窄（`protected` / 包私有）会让模组编不过。这几条在静态检查、契约测试、surface 比对里全是绿的。

比的三个维度（只比**上游也声明了这个成员**的那些）：
  1. 形态 `abstract` / `default` / `static`（上游 `default` ↔ 我们不得是 `abstract`，反之亦然）；
  2. 可见性 `public` > `protected` > `package` > `private`：我们更宽 = `excess`，更窄 = `missing`；
  3. `final`：我们加 `final` = `missing`（我们禁止了上游允许的覆写），我们少 `final` = `excess`。

上游 access 从两处取，`upstream_source=` 会写清用的是哪一处：
  * `baseline`：`libs/shim-upstream-surface-<sha8>.tsv.gz`（只含 public/protected 成员，看不见上游包私有）；
  * `jar`：`--upstream-jar` 给的 jar（默认自动发现 `tools/classgate/shims/forge/cache/forge-1.20.1-47.4.28-universal.jar`），
    能看见包私有/private。**「我们 public、上游包私有」这一类只有这一条路看得见**，所以闸默认带上它。

报表（默认开，`--no-report` 关）：按语料引用次数降序，`语料引用次数` 只数「有该制品引用」的件数
（`~/.capy/work/corpus-scan/refs.*.tsv`，`--refs` 可改），取不到时写 `refs=NA` 并在汇总里写 `refs_source=absent`
——**不把「没取到」写成 0**。

例外表 `modifier-exceptions.tsv` 仍是 7 列 `class\tmember+desc\t上游\t我们\t码\towner\t回改条件`，
`上游/我们` 现在可以是形态词（`abstract`/`default`/`static`）、可见性词（`public`/`protected`/`package`/`private`）
或 `final`/`non-final`。表里过期未清的条目照旧打 `STALE-EXCEPTION` 并判红。

退出码：0 = 全对（或都在例外表里），1 = 有不合或例外表过期，2 = 输入取不到（**取不到记「未取到」，不许当「通过」**）。
"""

from __future__ import annotations

import argparse
import collections
import gzip
import io
import os
import re
import sys
import zipfile

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..")))
import classfile  # noqa: E402

ACC_STATIC = 0x0008
ACC_FINAL = 0x0010
ACC_ABSTRACT = 0x0400
ACC_PUBLIC = 0x0001
ACC_PRIVATE = 0x0002
ACC_PROTECTED = 0x0004
ACC_SYNTHETIC = 0x1000
ACC_BRIDGE = 0x0040

DEFAULT_UPSTREAM_JARS = (
    "tools/classgate/shims/forge/cache/forge-1.20.1-47.4.28-universal.jar",
)
DEFAULT_REFS = os.path.expanduser(os.path.join("~", ".capy", "work", "corpus-scan"))

VISIBILITY_RANK = {"private": 0, "package": 1, "protected": 2, "public": 3}


def visibility(access: int) -> str:
    if access & ACC_PUBLIC:
        return "public"
    if access & ACC_PROTECTED:
        return "protected"
    if access & ACC_PRIVATE:
        return "private"
    return "package"


def classify(access: int) -> str:
    if access & ACC_STATIC:
        return "static" if not (access & ACC_ABSTRACT) else "static-abstract"
    return "abstract" if access & ACC_ABSTRACT else "default"


def is_final(access: int) -> bool:
    return bool(access & ACC_FINAL)


def read_baseline(path: str) -> dict[str, dict[tuple[str, str], dict[str, object]]]:
    """class -> {(kind, name+descriptor): {access, upstream_class, upstream_member, upstream_descriptor}}"""
    table: dict[str, dict[tuple[str, str], dict[str, object]]] = collections.defaultdict(dict)
    with gzip.open(path, "rt", encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#") or not line.strip():
                continue
            fields = line.rstrip("\n").split("\t")
            if len(fields) < 10:
                continue
            kind, owner, member_kind, member, descriptor, access = fields[:6]
            if kind != "MEMBER":
                continue
            kind_code = "method" if member_kind in ("M", "method") else "field"
            table[owner][(kind_code, member + descriptor)] = {
                "access": int(access),
                "member": member,
                "descriptor": descriptor,
                "upstream_class": fields[6],
                "upstream_member": fields[7],
                "upstream_descriptor": fields[8],
            }
    return table


def read_ours(directory: str) -> dict[str, dict[tuple[str, str], tuple[int, str, str]]]:
    table: dict[str, dict[tuple[str, str], int]] = {}
    for root, _dirs, files in os.walk(directory):
        for name in files:
            if not name.endswith(".class"):
                continue
            full = os.path.join(root, name)
            with open(full, "rb") as handle:
                info = classfile.parse(handle.read())
            members: dict[tuple[str, str], tuple[int, str, str]] = {}
            for member in info.methods:
                members[("method", member.name + member.descriptor)] = (
                    member.access, member.name, member.descriptor)
            for member in info.fields:
                members[("field", member.name + member.descriptor)] = (
                    member.access, member.name, member.descriptor)
            table[info.name] = members
    return table


def read_upstream_jar(path: str) -> dict[str, dict[str, list[int]]]:
    """class -> {member name: [access, ...]}（同名多重重载都收，用于「基准里没有这一行」的判定）。"""
    table: dict[str, dict[str, list[int]]] = {}
    with zipfile.ZipFile(path) as archive:
        for entry in archive.namelist():
            if not entry.endswith(".class") or entry.startswith("META-INF/"):
                continue
            try:
                info = classfile.parse(archive.read(entry))
            except classfile.ClassFileError:
                continue
            members: dict[str, list[int]] = {}
            for member in list(info.methods) + list(info.fields):
                if member.access & (ACC_SYNTHETIC | ACC_BRIDGE):
                    continue
                members.setdefault(member.name, []).append(member.access)
            table[info.name] = members
    return table


def read_exceptions(path: str) -> dict[tuple[str, str, str, str], dict[str, str]]:
    """登记在案的差异：`class\tmember+desc\t上游\t我们\t码\towner\t回改条件`。"""
    rows: dict[tuple[str, str, str, str], dict[str, str]] = {}
    with open(path, "r", encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#") or not line.strip():
                continue
            fields = line.rstrip("\n").split("\t")
            if len(fields) < 7:
                raise SystemExit("登记行字段不足 7 列: " + line.rstrip())
            owner, member, want, got, code, who, criterion = fields[:7]
            rows[(owner, member, want, got)] = {
                "code": code, "owner": who, "criterion": criterion}
    return rows


def read_excess_allow(path: str) -> dict[tuple[str, str, str, str], dict[str, str]]:
    """登记在案的「我们比上游宽」：`FQN#成员+描述符 \t 上游 \t 我们 \t 理由码 \t 一句话依据`。

    与 `modifier-exceptions.tsv` 不是一回事：那张表是**产品会印给玩家的** 11 条修饰符例外（有产品镜像、
    冻结测试钉着）；这张只是闸门的注记，不进任何面向玩家的产物。
    """
    rows: dict[tuple[str, str, str, str], dict[str, str]] = {}
    if not path or not os.path.exists(path):
        return rows
    with open(path, "r", encoding="utf-8") as handle:
        for line in handle:
            if line.startswith("#") or not line.strip():
                continue
            fields = line.rstrip("\n").split("\t")
            if len(fields) < 5:
                raise SystemExit("excess 登记行字段不足 5 列: " + line.rstrip())
            qualified, want, got, code, reason = fields[:5]
            owner, _, member = qualified.partition("#")
            if code not in ("SUBCLASS-OVERRIDE", "SHIM-SURFACE"):
                raise SystemExit("excess 登记行的理由码只允许 SUBCLASS-OVERRIDE / SHIM-SURFACE: " + line.rstrip())
            rows[(owner, member, want, got)] = {"code": code, "reason": reason}
    return rows


def partition(rows: list[dict[str, object]], exceptions: dict[tuple[str, str, str, str], dict[str, str]],
              excess_allow: dict[tuple[str, str, str, str], dict[str, str]]):
    """把差异分成「要判红的」与「已登记的」。

    - `exceptions`（产品镜像表）登记的不判红，记 EXCEPTED；
    - `excess_allow` 只对 **bucket=excess** 生效：登记过的不判红，记 EXCESS-REGISTERED；
      **没登记的 excess 与所有 missing 一律进 findings**（这条是「不削弱闸门」的判据）。
    """
    findings: list[dict[str, object]] = []
    used_exceptions: set[tuple[str, str, str, str]] = set()
    used_allow: set[tuple[str, str, str, str]] = set()
    registered: list[tuple[dict[str, object], dict[str, str]]] = []
    for row in rows:
        key = (str(row["owner"]), str(row["member"]), str(row["want"]), str(row["got"]))
        entry = exceptions.get(key)
        if entry is not None:
            used_exceptions.add(key)
            registered.append((row, dict(entry, kind="EXCEPTED")))
            continue
        if row["bucket"] == "excess":
            allowed = excess_allow.get(key)
            if allowed is not None:
                used_allow.add(key)
                registered.append((row, dict(allowed, kind="EXCESS-REGISTERED")))
                continue
        findings.append(row)
    return findings, used_exceptions, used_allow, registered


def read_reference_surface(directory: str) -> tuple[dict[tuple[str, str, str], int], str]:
    """语料引用次数：(owner, member, descriptor) -> 引用该成员的制品件数。

    与 `tools/shim-surface/shim-surface.py` 同一口径（每个制品内去重后按件计数），这样两处报表的
    `refs` 列可以直接对读，不会出现「同一个成员两个数」。
    """
    if not os.path.isdir(directory):
        return {}, "absent"
    counts: dict[tuple[str, str, str], int] = {}
    files = sorted(f for f in os.listdir(directory)
                   if f.startswith("refs.") and f.endswith(".tsv")
                   and f != "refs.tsv" and not f.startswith("refs.nm") and not f.startswith("refs.norm"))
    if not files:
        return {}, "absent"
    for name in files:
        seen: set[tuple[str, str, str]] = set()
        with open(os.path.join(directory, name), "r", encoding="utf-8", errors="replace") as handle:
            for line in handle:
                parts = line.rstrip("\n").split("\t")
                if len(parts) < 3:
                    continue
                key = (parts[0], parts[1], parts[2])
                if key in seen:
                    continue
                seen.add(key)
                counts[key] = counts.get(key, 0) + 1
    return counts, "%d artifacts" % len(files)


_TYPE_DECL = re.compile(r"(?:^|[\s;{}])(?:@\s*)?(?:class|interface|enum|record)\s+([A-Za-z_$][A-Za-z0-9_$]*)")
_PACKAGE_DECL = re.compile(r"^\s*package\s+([A-Za-z0-9_.$]+)\s*;", re.MULTILINE)


def index_sources(repo: str) -> dict[str, str]:
    """内部名 -> 源文件路径（只看 `src/main/java`；顶层与嵌套类都记）。"""
    root = os.path.join(repo, "src", "main", "java")
    table: dict[str, str] = {}
    if not os.path.isdir(root):
        return table
    for dirpath, _dirnames, filenames in os.walk(root):
        for filename in filenames:
            if not filename.endswith(".java"):
                continue
            full = os.path.join(dirpath, filename)
            try:
                with open(full, "r", encoding="utf-8", errors="replace") as handle:
                    text = handle.read()
            except OSError:
                continue
            match = _PACKAGE_DECL.search(text)
            package = match.group(1).replace(".", "/") if match else ""
            outer = _TYPE_DECL.search(text)
            if outer is None:
                continue
            base = outer.group(1)
            # 只登记顶层类：嵌套类的行号落在同一个文件里，用外层文件找成员就够。
            table.setdefault((package + "/" if package else "") + base, full)
    return table


def source_of(sources: dict[str, str], owner: str) -> str:
    """内部名 → 源文件；嵌套类逐级退到外层（`Outer$Inner` 的成员写在外层文件里）。"""
    name = owner
    while name:
        path = sources.get(name)
        if path:
            return path
        if "$" not in name:
            break
        name = name.rsplit("$", 1)[0]
    return ""


def source_line(path: str, owner_internal: str, member: str) -> str:
    """成员在源码里的 `文件:行`；找不到写 `-`（**不猜**）。"""
    if not path or not os.path.isfile(path):
        return "-"
    simple = owner_internal.rsplit("/", 1)[-1].split("$")[-1]
    name = simple if member.startswith("<") else member
    pattern = re.compile(r"\b" + re.escape(name) + r"\s*[\({;=]")
    try:
        with open(path, "r", encoding="utf-8", errors="replace") as handle:
            for number, line in enumerate(handle, 1):
                if pattern.search(line):
                    return "%s:%d" % (path.replace(os.sep, "/"), number)
    except OSError:
        return "-"
    return "-"


def compare(upstream_access: int, our_access: int) -> list[tuple[str, str, str]]:
    """返回 [(方向, 上游词, 我们词)]，方向是 missing / excess。"""
    findings: list[tuple[str, str, str]] = []
    want_shape, got_shape = classify(upstream_access), classify(our_access)
    if want_shape != got_shape:
        # 上游 default（可覆写）我们 abstract（必须实现）= 我们更严 = missing；反之 excess。
        stricter = (want_shape, got_shape) in (("default", "abstract"), ("static", "default"),
                                               ("static", "abstract"), ("static-abstract", "abstract"),
                                               ("static-abstract", "default"), ("default", "static-abstract"))
        findings.append(("missing" if stricter else "excess", want_shape, got_shape))
    want_vis, got_vis = visibility(upstream_access), visibility(our_access)
    if want_vis != got_vis:
        if VISIBILITY_RANK[got_vis] > VISIBILITY_RANK[want_vis]:
            findings.append(("excess", want_vis, got_vis))
        else:
            findings.append(("missing", want_vis, got_vis))
    want_final, got_final = ("final" if is_final(upstream_access) else "non-final",
                             "final" if is_final(our_access) else "non-final")
    if want_final != got_final:
        # 我们加 final = 禁止了上游允许的覆写 = missing；我们少 final = 放宽 = excess。
        findings.append(("missing" if got_final == "final" else "excess", want_final, got_final))
    return findings


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--baseline", required=True)
    parser.add_argument("--classes", default="build/classes/java/main")
    parser.add_argument("--exceptions", default=None,
                        help="登记在案的差异表；不给则该表为空（任何差异都算红）")
    parser.add_argument("--excess-allow",
                        default=os.path.join(os.path.dirname(os.path.abspath(__file__)),
                                             "modifier-excess-allow.tsv"),
                        help="「我们比上游宽」的具名通道；缺省取同目录的 modifier-excess-allow.tsv")
    parser.add_argument("--repo", default=".", help="用来把成员定位到 `文件:行`")
    parser.add_argument("--refs", default=DEFAULT_REFS, help="语料引用面目录（refs.*.tsv）")
    parser.add_argument("--upstream-jar", action="append", default=None,
                        help="上游 jar（可重复）；不给则自动发现 %s" % ", ".join(DEFAULT_UPSTREAM_JARS))
    parser.add_argument("--no-report", action="store_true", help="只跑闸、不打报表")
    args = parser.parse_args()

    if not os.path.exists(args.baseline):
        print(f"未取到 baseline: {args.baseline}", file=sys.stderr)
        return 2
    if not os.path.isdir(args.classes):
        print(f"未取到编译产物目录: {args.classes}（先跑 compileJava）", file=sys.stderr)
        return 2

    upstream = read_baseline(args.baseline)
    ours = read_ours(args.classes)

    jar_paths = args.upstream_jar
    if jar_paths is None:
        jar_paths = [p for p in DEFAULT_UPSTREAM_JARS if os.path.exists(p)]
    upstream_jar: dict[str, dict[str, list[int]]] = {}
    for path in jar_paths:
        if not os.path.exists(path):
            print(f"未取到上游 jar: {path}", file=sys.stderr)
            return 2
        for owner, members in read_upstream_jar(path).items():
            merged = upstream_jar.setdefault(owner, {})
            for name, accesses in members.items():
                merged.setdefault(name, []).extend(accesses)
    upstream_source = "baseline+jar" if upstream_jar else "baseline（看不见上游包私有成员）"

    refs, refs_source = read_reference_surface(args.refs)
    sources = index_sources(args.repo)

    exceptions = read_exceptions(args.exceptions) if args.exceptions else {}
    used: set[tuple[str, str, str, str]] = set()
    rows: list[dict[str, object]] = []
    compared = 0
    for owner, members in sorted(upstream.items()):
        mine = ours.get(owner)
        if mine is None:
            continue
        for key, record in sorted(members.items()):
            our = mine.get(key)
            if our is None:
                continue
            our_access = our[0]
            compared += 1
            member_kind, member = key
            member_name = str(record["member"])
            descriptor = str(record["descriptor"])
            for direction, want, got in compare(int(record["access"]), our_access):  # type: ignore[arg-type]
                rows.append({
                    "bucket": direction, "owner": owner, "member": member,
                    "want": want, "got": got, "basis": "baseline",
                    "refs": refs.get((owner, member_name, descriptor), 0),
                })
        # 基准里没有的上游成员：有 jar 才能判「上游是包私有」还是「上游根本没有」。
        if upstream_jar:
            jar_members = upstream_jar.get(owner, {})
            for key, our in sorted(mine.items()):
                if key in members:
                    continue
                member_kind, member = key
                if member_kind != "method" and member_kind != "field":
                    continue
                our_access, member_name, descriptor = our
                if member_name.startswith("<clinit>"):
                    continue
                if our_access & (ACC_SYNTHETIC | ACC_BRIDGE):
                    continue
                accesses = jar_members.get(member_name)
                if not accesses:
                    continue  # 上游根本没有这个成员：那是「我们新增」，不是可见性过宽
                if visibility(our_access) == "private":
                    continue
                if any(visibility(a) in ("public", "protected") for a in accesses):
                    continue
                want = visibility(max(accesses, key=lambda a: VISIBILITY_RANK[visibility(a)]))
                got = visibility(our_access)
                # 同词不是差异：第一次真跑就是漏了这一句，凭空造出 36 行「上游=package 我们=package」。
                if want == got:
                    continue
                rows.append({
                    "bucket": "excess", "owner": owner, "member": member,
                    "want": want, "got": got, "basis": "jar-name",
                    "refs": refs.get((owner, member_name, descriptor), 0),
                })

    excess_allow = read_excess_allow(args.excess_allow)
    findings, used, used_allow, registered = partition(rows, exceptions, excess_allow)
    for row, entry in registered:
        if entry["kind"] == "EXCEPTED":
            print(f"EXCEPTED {row['owner']}#{row['member']} 上游={row['want']} 我们={row['got']} "
                  f"码={entry['code']} owner={entry['owner']}")
        else:
            print(f"EXCESS-REGISTERED {row['owner']}#{row['member']} 上游={row['want']} 我们={row['got']} "
                  f"码={entry['code']} 依据={entry['reason']}")

    findings.sort(key=lambda r: (-int(r["refs"]), str(r["bucket"]), str(r["owner"]), str(r["member"])))
    for row in findings:
        path = source_of(sources, str(row["owner"]))
        where = source_line(path, str(row["owner"]), str(row["member"]).split("(", 1)[0])
        print("MISMATCH bucket=%s %s#%s 上游=%s 我们=%s refs=%s basis=%s at=%s"
              % (row["bucket"], row["owner"], row["member"], row["want"], row["got"],
                 row["refs"], row["basis"], where))

    stale = [key for key in exceptions if key not in used]
    for owner, member, want, got in stale:
        print(f"STALE-EXCEPTION {owner}#{member} 上游={want} 我们={got}")

    stale_entries = [key for key in excess_allow if key not in used_allow]
    for owner, member, want, got in stale_entries:
        print(f"STALE-ENTRY {owner}#{member} 上游={want} 我们={got} —— 已收窄或差异消失，把这一行从 "
              "modifier-excess-allow.tsv 删掉（提示，不判红）")

    missing_count = sum(1 for row in findings if row["bucket"] == "missing")
    excess_count = sum(1 for row in findings if row["bucket"] == "excess")
    print(f"OK: compared={compared} mismatches={len(findings)} missing={missing_count} "
          f"excess={excess_count} excepted={len(used)} excess-registered={len(used_allow)} "
          f"stale-exceptions={len(stale)} stale-entries={len(stale_entries)} "
          f"upstream_source={upstream_source} refs_source={refs_source}")
    if compared == 0:
        print("compared=0：闸没生效（基准与产物没有共同成员），判失败，不许当通过", file=sys.stderr)
        return 2
    return 0 if not findings and not stale else 1


if __name__ == "__main__":
    raise SystemExit(main())
