#!/usr/bin/env python3
"""名称口径校验（P-08 / P-11）：源码里引用的名字是否「在对应版本的视图里真的存在且口径正确」。

两类判据，不合并：

1. `intermediary-absent` / `intermediary-version-mismatch`
   —— 源码引用的 `class_NNNN`（含 `class_A.class_B` / `class_A$class_B` / import 进来的裸 `class_B`）
      在目标版本视图 jar 里没有这个条目。miss 且另一版本有 → `intermediary-version-mismatch`
      （版本口径串了），两版都没有 → `intermediary-absent`。
2. `bare-mojmap` / `mojmap-fqn`
   —— 源码裸写 mojmap 简单名（`LayeredDraw.Layer`、`PlayerSkin`、`DeltaTracker`）或 mojmap 全名
      （`net.minecraft.client.gui.LayeredDraw`）。这类错误在编译期「看起来像缺类」，实际是映射口径错误：
      本仓编译视图是 intermediary（`class_NNNN`），mojmap 名在任何视图下都不该出现在源码里。

判据只用仓内派生元数据 + 视图 jar（或由同一 jar 生成的 symtab）+ 源码文本；不起 JVM、不跑 gradle。

用法：

    python tools/check/name_flavor_check.py --root . --fail-on intermediary-absent,intermediary-version-mismatch,mojmap-fqn
    python tools/check/name_flavor_check.py --root . --fail-on all --out build/name-flavor.tsv
    python tools/check/name_flavor_check.py --root . --version-map 'src/main/java/net/neoforged/=1.21.1' --version-map '*=1.20.1'
    python tools/check/name_flavor_check.py --self-test

末尾固定一行：

    NAME_FLAVOR_CHECK files=<n> refs=<n> findings=<n> intermediary-absent=<a> intermediary-version-mismatch=<b> mojmap-fqn=<c> bare-mojmap=<d>

`--fail-on` 默认 `intermediary-absent,intermediary-version-mismatch,mojmap-fqn`（这几类今天为 0）；
`bare-mojmap` 今天还有存量（P-08 清单），要看住它就把 `bare-mojmap` 加进 `--fail-on` 或传 `all`。
退出码：0 = 无命中；1 = `--fail-on` 里有命中；2 = 输入坏了；3 = 自检失败。
"""

from __future__ import annotations

import argparse
import gzip
import hashlib
import json
import os
import re
import sys
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MANIFEST = ROOT / "libs" / "name-purpose" / "manifest.json"
LINEAGE = ROOT / "src" / "main" / "resources" / "symtab" / "lineage.json"

DEFAULT_VIEW_JARS = {
    "1.20.1": "libs/minecraft-1.20.1-intermediary.jar",
    "1.21.1": "build/mc-views/minecraft-1.21.1-intermediary.jar",
}

KINDS = (
    "intermediary-absent",
    "intermediary-version-mismatch",
    "mojmap-fqn",
    "bare-mojmap",
)
DEFAULT_FAIL_ON = "intermediary-absent,intermediary-version-mismatch,mojmap-fqn"

TOKEN = re.compile(r"[A-Za-z_$][A-Za-z0-9_$]*")
TYPE_DECL = re.compile(r"\b(?:class|interface|enum|record|@interface)\s+([A-Za-z_$][A-Za-z0-9_$]*)")
PACKAGE_DECL = re.compile(r"\bpackage\s+([A-Za-z0-9_.]+)\s*;")
IMPORT_DECL = re.compile(r"\bimport\s+(static\s+)?([A-Za-z0-9_.$]+(?:\.\*)?)\s*;")
INTERMEDIARY = re.compile(r"\bclass_\d+(?:[$.]class_\d+)*")
MOJMAP_FQN = re.compile(r"\b((?:net\.minecraft|com\.mojang\.blaze3d|com\.mojang\.math)\.[A-Za-z0-9_.$]+)")


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


_STRIP = re.compile(
    r'"""[\s\S]*?"""'
    r'|"(?:\\.|[^"\\\n])*"'
    r"|\'(?:\\.|[^\'\\\n])*\'"
    r"|//[^\n]*"
    r"|/\*[\s\S]*?\*/",
    re.S)


def _blank(match: re.Match) -> str:
    return re.sub(r"[^\n]", " ", match.group(0))


def strip_java(source: str) -> str:
    """把注释与字符串/字符字面量换成空格，保留长度与换行（行号不乱）。"""
    return _STRIP.sub(_blank, source)


_TOP_DECL = re.compile(
    r"^(?:(?:public|protected|private|abstract|final|static|strictfp|sealed|non-sealed)\s+)*"
    r"(?:class|interface|enum|record|@interface)\s+([A-Za-z_$][A-Za-z0-9_$]*)",
    re.M)


def top_level_types(text: str) -> set[str]:
    """只取 package 层（行首、无缩进）的类型声明名。"""
    return set(_TOP_DECL.findall(text))


class View:
    def __init__(self, version: str, kind: str, path: Path):
        self.version = version
        self.kind = kind
        self.path = path
        if kind == "view-jar":
            with zipfile.ZipFile(path) as archive:
                self.entries = set(archive.namelist())
        else:
            with gzip.open(path, "rt", encoding="utf-8") as handle:
                self.entries = {
                    line.rstrip("\n").split("\t")[1]
                    for line in handle
                    if line.startswith("C\t")
                }

    def has(self, binary: str) -> bool:
        if self.kind == "view-jar":
            return binary + ".class" in self.entries
        return binary in self.entries


class Library:
    """读 name-purpose 的 index 表，给裸 mojmap 名提供「是不是 MC 类 + 建议 intermediary 名」。"""

    def __init__(self, root: Path):
        manifest_path = root / "libs" / "name-purpose" / "manifest.json"
        self.manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        self.dir = manifest_path.parent
        self.by_version: dict[str, dict[str, list[dict]]] = {}
        self.canonical_by_version: dict[str, dict[str, dict]] = {}
        for version, entry in self.manifest["versions"].items():
            table = entry["indexTable"]
            raw = gzip.decompress((self.dir / table["file"]).read_bytes())
            if sha256(raw) != table["sha256"]:
                raise SystemExit(
                    f"NAME_FLAVOR_FAILED kind=index-fingerprint-mismatch version={version} file={table['file']}")
            simples: dict[str, list[dict]] = {}
            canonicals: dict[str, dict] = {}
            for line in raw.decode("utf-8").splitlines():
                if not line or line.startswith("#"):
                    continue
                canonical, mojmap, intermediary, official, outer, exists = line.split("\t")
                record = {
                    "canonical": canonical,
                    "mojmap": mojmap,
                    "intermediary": intermediary,
                    "official": official,
                    "outerChain": outer,
                    "exists": exists == "true",
                }
                canonicals[canonical] = record
                identity = record["mojmap"] == record["intermediary"]
                if "." not in canonical and not identity:
                    simples.setdefault(canonical, []).append(record)
            self.by_version[version] = simples
            self.canonical_by_version[version] = canonicals
        self.unique_names: set[str] = set()
        for simple, records in (
                item for version_simples in self.by_version.values() for item in version_simples.items()):
            if len(records) == 1:
                self.unique_names.add(simple)

    def resolve_simple(self, simple: str, version: str) -> dict | None:
        """在某个版本里，简单名唯一对应一个类时给出记录；有歧义/没有就 None。"""
        records = self.by_version.get(version, {}).get(simple, [])
        if len(records) != 1:
            return None
        return records[0]

    def any_version_unique(self, simple: str, versions: list[str]) -> bool:
        return any(self.resolve_simple(simple, version) is not None for version in versions)

    def canonical(self, canonical: str, version: str) -> dict | None:
        return self.canonical_by_version.get(version, {}).get(canonical)

    def mojmap_paths(self, versions: list[str]) -> dict[str, tuple[str, str]]:
        """mojmap 点分全名 → (version, intermediary)；只收 unique 的。"""
        out: dict[str, tuple[str, str]] = {}
        for version in versions:
            for record in self.canonical_by_version.get(version, {}).values():
                if record["mojmap"] == record["intermediary"]:
                    continue
                dotted = record["mojmap"].replace("/", ".").replace("$", ".")
                out.setdefault(dotted, (version, record["intermediary"]))
        return out


def load_views(root: Path, overrides: dict[str, Path]) -> dict[str, View]:
    lineage = json.loads((root / "src" / "main" / "resources" / "symtab" / "lineage.json").read_text(encoding="utf-8"))
    views: dict[str, View] = {}
    for version, default_rel in DEFAULT_VIEW_JARS.items():
        if version in overrides:
            path = overrides[version]
            if not path.is_file():
                raise SystemExit(f"NAME_FLAVOR_FAILED kind=no-view-jar version={version} path={path}")
            views[version] = View(version, "view-jar", path)
            continue
        jar = root / default_rel
        if jar.is_file():
            views[version] = View(version, "view-jar", jar)
            continue
        symtab = root / "src" / "main" / "resources" / "symtab" / lineage["tables"][version]
        if symtab.is_file():
            views[version] = View(version, "symtab", symtab)
            continue
        raise SystemExit(
            f"NAME_FLAVOR_FAILED kind=no-existence-source version={version} tried={jar} and {symtab}")
    return views


def version_for(rel_path: str, rules: list[tuple[str, str]], versions: list[str]) -> str:
    for prefix, version in sorted(rules, key=lambda item: -len(item[0])):
        if prefix == "*" or rel_path.startswith(prefix):
            if version not in versions:
                raise SystemExit(f"NAME_FLAVOR_FAILED kind=unknown-version value={version}")
            return version
    raise SystemExit(f"NAME_FLAVOR_FAILED kind=no-version-for path={rel_path}")


def collect_sources(root: Path, src: Path) -> list[Path]:
    found = []
    for base, _dirs, files in os.walk(src):
        for name in files:
            if name.endswith(".java"):
                found.append(Path(base) / name)
    return sorted(found)


def scan_file(path: Path, rel_path: str, target: str, views: dict[str, View],
              library: Library, versions: list[str], dir_decls: dict[str, set[str]],
              package_types: dict[str, set[str]], nested_names: dict[str, set[str]],
              texts: dict[Path, tuple[str, str]]) -> tuple[list[dict], int]:
    original, text = texts[path]
    lines = original.splitlines()
    findings: list[dict] = []
    refs = 0

    def line_of(offset: int) -> int:
        return text.count("\n", 0, offset) + 1

    def snippet(line_no: int) -> str:
        return lines[line_no - 1].strip()[:160] if 0 < line_no <= len(lines) else ""

    # --- imports ---
    imported_simple: dict[str, str] = {}
    imported_names: set[str] = set()
    wildcard_packages: set[str] = set()
    for match in IMPORT_DECL.finditer(text):
        target_name = match.group(2)
        if match.group(1):
            # static import：最后一个成员名，不当类型名
            imported_names.add(target_name.split(".")[-1])
            continue
        if target_name.endswith(".*"):
            wildcard_packages.add(target_name[:-2])
            continue
        last = target_name.split(".")[-1]
        imported_names.add(last)
        if target_name.startswith("net.minecraft.class_"):
            chain = target_name[len("net.minecraft."):]
            imported_simple[last] = "net/minecraft/" + chain.replace(".", "$")

    # --- intermediary references ---
    for match in INTERMEDIARY.finditer(text):
        token = match.group(0)
        refs += 1
        if "." in token or "$" in token:
            binary = "net/minecraft/" + token.replace(".", "$")
        elif token in imported_simple:
            binary = imported_simple[token]
        else:
            binary = "net/minecraft/" + token
        if views[target].has(binary):
            continue
        line_no = line_of(match.start())
        other_versions = [v for v in versions if v != target and views[v].has(binary)]
        if other_versions:
            kind = "intermediary-version-mismatch"
            detail = f"binary={binary} absent-in={target} present-in={','.join(other_versions)}"
        else:
            kind = "intermediary-absent"
            detail = f"binary={binary} absent-in={target}"
        findings.append({
            "kind": kind, "file": rel_path, "line": line_no, "symbol": token,
            "targetVersion": target, "detail": detail, "suggestion": "-",
            "source": snippet(line_no),
        })

    # --- mojmap FQN ---
    dotted_index = library.mojmap_paths(versions)
    for match in MOJMAP_FQN.finditer(text):
        fqn = match.group(1)
        if fqn not in dotted_index:
            continue
        line_no = line_of(match.start())
        found_version, intermediary = dotted_index[fqn]
        refs += 1
        findings.append({
            "kind": "mojmap-fqn", "file": rel_path, "line": line_no, "symbol": fqn,
            "targetVersion": target,
            "detail": f"mojmap-fqn present-in={found_version} intermediary={intermediary}",
            "suggestion": intermediary if views[target].has(intermediary) else "-",
            "source": snippet(line_no),
        })

    # --- bare mojmap simple names ---
    local_decls = set(TYPE_DECL.findall(text))
    package_decls = dir_decls.get(str(path.parent), set())
    wildcard_types: set[str] = set()
    for pkg in wildcard_packages:
        wildcard_types |= package_types.get(pkg, set())
    excluded = local_decls | package_decls | imported_names | wildcard_types
    excluded |= {"String", "Object", "Integer", "Boolean", "Long", "Double", "Float",
                 "Short", "Byte", "Character", "Class", "Enum", "Record", "Math", "System"}
    inherited = set(imported_names) | (local_decls - {""})
    head = re.search(r"\b(?:class|interface|enum|record)\s+[A-Za-z_$][A-Za-z0-9_$]*[^{]*", text)
    if head:
        for type_name in re.findall(r"[A-Za-z_$][A-Za-z0-9_$.]*", head.group(0)):
            inherited.add(type_name.split(".")[-1])
    for outer in inherited:
        excluded |= nested_names.get(outer, set())
    jdk_wildcard = any(pkg.split(".")[0] in ("java", "javax") for pkg in wildcard_packages)
    if jdk_wildcard:
        excluded |= {"Path", "Files", "Stream", "Options", "Target"}
    for match in TOKEN.finditer(text):
        token = match.group(0)
        if token not in library.unique_names or token in excluded:
            continue
        start = match.start()
        if start > 0 and text[start - 1] in ".$":
            continue
        refs += 1
        line_no = line_of(start)
        record = library.resolve_simple(token, target)
        suggestion = record["intermediary"] if record else "-"
        target_exists = bool(record and views[target].has(record["intermediary"]))
        rest = text[match.end():]
        nested = re.match(r"\.([A-Z][A-Za-z0-9_$]*)", rest)
        canonical = token
        if nested:
            candidate = token + "." + nested.group(1)
            nested_record = library.canonical(candidate, target) or library.canonical(candidate, "1.21.1")
            if nested_record is not None:
                canonical = candidate
                suggestion = nested_record["intermediary"]
                target_exists = views[target].has(suggestion)
        mojmap_fqn = record["mojmap"] if record else "-"
        detail = (
            f"mojmap={mojmap_fqn} canonical={canonical} targetMapping={suggestion} "
            f"targetExists={'true' if target_exists else 'false'}"
        )
        if suggestion != "-" and not target_exists:
            suggestion += "(absent-in-target)"
        findings.append({
            "kind": "bare-mojmap", "file": rel_path, "line": line_no, "symbol": token,
            "targetVersion": target, "detail": detail,
            "suggestion": suggestion, "source": snippet(line_no),
        })
    return findings, refs


def run_scan(root: Path, src: Path, views: dict[str, View], library: Library,
             version_rules: list[tuple[str, str]]) -> tuple[list[dict], int, int]:
    versions = sorted(views)
    sources = collect_sources(root, src)
    if not sources:
        raise SystemExit(f"NAME_FLAVOR_FAILED kind=no-sources src={src}")
    texts: dict[Path, tuple[str, str]] = {}
    package_types: dict[str, set[str]] = {}
    dir_decls: dict[str, set[str]] = {}
    nested_names: dict[str, set[str]] = {}
    for path in sources:
        original = path.read_text(encoding="utf-8", errors="replace")
        text = strip_java(original)
        texts[path] = (original, text)
        top = top_level_types(text)
        all_types = set(TYPE_DECL.findall(text))
        for outer in top:
            nested_names.setdefault(outer, set()).update(all_types - top)
        pkg = PACKAGE_DECL.search(text)
        if pkg:
            package_types.setdefault(pkg.group(1), set()).update(top)
        dir_decls.setdefault(str(path.parent), set()).update(top)
    findings: list[dict] = []
    refs = 0
    for path in sources:
        rel_path = str(path.relative_to(root)).replace("\\", "/")
        target = version_for(rel_path, version_rules, versions)
        file_findings, file_refs = scan_file(
            path, rel_path, target, views, library, versions, dir_decls, package_types,
            nested_names, texts)
        findings.extend(file_findings)
        refs += file_refs
    findings.sort(key=lambda f: (f["file"], f["line"], f["kind"], f["symbol"]))
    return findings, refs, len(sources)


def self_test() -> int:
    """正反例：该拒的拒、该放的放。只用仓内表与 1.20.1 视图，不起 JVM。"""
    root = ROOT
    library = Library(root)
    views = load_views(root, {})
    good = """package dev.unimute.test;
import com.google.common.base.Preconditions;
import net.minecraft.class_2556.class_7602;
public class Good {
    private final class_7602 chord;
    public Good(class_7602 chord) { this.chord = chord; Preconditions.checkNotNull(chord); }
    public void ok(net.minecraft.class_437 screen, class_329 gui) {}
}
"""
    bad_intermediary = """package dev.unimute.test;
public class BadInter {
    public void bad(net.minecraft.class_9080 layered) {}
}
"""
    bad_absent = """package dev.unimute.test;
public class BadAbsent {
    public void bad(net.minecraft.class_99999 gone) {}
}
"""
    bad_bare = """package dev.unimute.test;
public class BadBare {
    public void bad(PlayerSkin.Model model, LayeredDraw.Layer layer) {}
}
"""
    bad_fqn = """package dev.unimute.test;
public class BadFqn {
    public void bad(net.minecraft.client.gui.LayeredDraw.Layer layer) {}
}
"""
    local_collision = """package dev.unimute.test;
public class LocalCollision {
    public static class PlayerSkin {}
    private PlayerSkin mine;
}
"""
    with tempfile.TemporaryDirectory(prefix="unimute-name-flavor-") as tmp:
        src = Path(tmp) / "src"
        src.mkdir()
        files = {
            "Good.java": good,
            "BadInter.java": bad_intermediary,
            "BadAbsent.java": bad_absent,
            "BadBare.java": bad_bare,
            "BadFqn.java": bad_fqn,
            "LocalCollision.java": local_collision,
        }
        for name, content in files.items():
            (src / name).write_text(content, encoding="utf-8")
        findings, _refs, _count = run_scan(Path(tmp), src, views, library, [("*", "1.20.1")])
    kinds = {(f["file"].split("/")[-1], f["kind"], f["symbol"]) for f in findings}
    expected = {
        ("BadInter.java", "intermediary-version-mismatch", "class_9080"),
        ("BadAbsent.java", "intermediary-absent", "class_99999"),
        ("BadBare.java", "bare-mojmap", "PlayerSkin"),
        ("BadBare.java", "bare-mojmap", "LayeredDraw"),
        ("BadFqn.java", "mojmap-fqn", "net.minecraft.client.gui.LayeredDraw.Layer"),
    }
    problems = []
    for item in sorted(expected - kinds):
        problems.append(f"missing={item}")
    for item in sorted(kinds - expected):
        if item[0] == "Good.java":
            problems.append(f"false-positive={item}")
        if item[1] == "bare-mojmap" and item[0] == "LocalCollision.java":
            problems.append(f"false-positive={item}")
    if problems:
        for problem in problems:
            print("NAME_FLAVOR_SELFTEST FAIL " + problem)
        return 3
    print(f"NAME_FLAVOR_SELFTEST OK cases=5 findings={len(findings)}")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="名称口径校验：intermediary 存在性 + 裸 mojmap 名")
    parser.add_argument("--root", default=str(ROOT), help="仓库根（默认本脚本上两级目录）")
    parser.add_argument("--src", default=None, help="要扫的源码目录（默认 <root>/src/main/java）")
    parser.add_argument("--view-jar", action="append", default=[], help="版本=视图 jar 路径（可重复）")
    parser.add_argument("--version-map", action="append", default=[],
                        help="路径前缀=MC 版本（可重复，默认 *=1.20.1；例：net/neoforged/=1.21.1）")
    parser.add_argument("--fail-on", default=DEFAULT_FAIL_ON,
                        help=f"命中哪些类别就退出 1（逗号分隔，all / none；默认 {DEFAULT_FAIL_ON}）")
    parser.add_argument("--out", default="-", help="TSV 输出路径（- = stdout）")
    parser.add_argument("--self-test", action="store_true", help="跑判据正反例")
    args = parser.parse_args()

    if args.self_test:
        return self_test()

    root = Path(args.root).resolve()
    src = Path(args.src).resolve() if args.src else root / "src" / "main" / "java"
    if not src.is_dir():
        print(f"NAME_FLAVOR_FAILED kind=no-src src={src}", file=sys.stderr)
        return 2

    overrides: dict[str, Path] = {}
    for item in args.view_jar:
        version, _, path = item.partition("=")
        if not version or not path:
            print(f"NAME_FLAVOR_FAILED kind=bad-view-jar value={item!r}", file=sys.stderr)
            return 2
        overrides[version] = Path(path).resolve()

    version_rules: list[tuple[str, str]] = []
    for item in args.version_map:
        prefix, _, version = item.partition("=")
        if not prefix or not version:
            print(f"NAME_FLAVOR_FAILED kind=bad-version-map value={item!r}", file=sys.stderr)
            return 2
        version_rules.append((prefix.replace("\\", "/"), version))
    if not version_rules:
        version_rules = [("*", "1.20.1")]

    views = load_views(root, overrides)
    library = Library(root)
    findings, refs, files = run_scan(root, src, views, library, version_rules)

    header = "kind\tfile\tline\tsymbol\ttargetVersion\tdetail\tsuggestion\tsource\n"
    body = "".join(
        "\t".join(str(field) for field in (
            f["kind"], f["file"], f["line"], f["symbol"], f["targetVersion"],
            f["detail"], f["suggestion"], f["source"])) + "\n"
        for f in findings
    )
    if args.out == "-":
        sys.stdout.write(header + body)
    else:
        Path(args.out).parent.mkdir(parents=True, exist_ok=True)
        Path(args.out).write_text(header + body, encoding="utf-8")

    counts = {kind: sum(1 for f in findings if f["kind"] == kind) for kind in KINDS}
    print(
        f"NAME_FLAVOR_CHECK files={files} refs={refs} findings={len(findings)} "
        f"intermediary-absent={counts['intermediary-absent']} "
        f"intermediary-version-mismatch={counts['intermediary-version-mismatch']} "
        f"mojmap-fqn={counts['mojmap-fqn']} bare-mojmap={counts['bare-mojmap']}",
        file=sys.stderr)

    if args.fail_on.strip() in ("", "none"):
        return 0
    fail_on = set(KINDS) if args.fail_on.strip() == "all" else {
        item.strip() for item in args.fail_on.split(",") if item.strip()
    }
    unknown = fail_on - set(KINDS)
    if unknown:
        print(f"NAME_FLAVOR_FAILED kind=unknown-fail-on value={','.join(sorted(unknown))}", file=sys.stderr)
        return 2
    return 1 if any(counts[kind] > 0 for kind in fail_on) else 0


if __name__ == "__main__":
    sys.exit(main())
