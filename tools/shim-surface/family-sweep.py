#!/usr/bin/env python3
"""Family sweep: upstream public API surface vs our shim surface, per package family.

Unlike `shim-surface.py` (member diff of the *gap queue*), this script answers one question per
package family: **how much of the upstream public surface is missing from our shim tree**, counting
classes, public members, missing members and extra members.

Upstream is read from the pinned jars in `D:/Minecraft/meta/libraries` and `~/.capy/work` (the
manifest `tools/shim-surface/upstream-src.manifest` names the coordinate, relative path and
sha256). Our side is the compiled `src/main/java` classes (`--classes-from`), so descriptors are
exact: `shim-surface.py`'s class reader + mapping projection are reused (the same mojmap/SRG ->
intermediary tables in `libs/maps`).

Output TSV columns (one row per class/member fact):
  family  class  kind  member  descriptor  status  source_jar  source_sha256

status values:
  present        upstream public member also declared (public) in our same-name class
  missing        upstream public member absent from our same-name class
  extra          our public member not present in the upstream class public surface
  absent-class   upstream class we do not provide at all
  own-class      our class with no upstream counterpart under this family

Usage:
  python tools/shim-surface/family-sweep.py --repo . --classes-from <compiled main classes> \
      --libraries D:/Minecraft/meta/libraries --out libs/shim-surface/family-sweep-YYYYMMDD.tsv
  python tools/shim-surface/family-sweep.py ... --family net/fabricmc/        # one family, to stdout
"""
import argparse
import hashlib
import struct
import types
import io
import re
import sys
import zipfile
from collections import defaultdict
from pathlib import Path

ACC_PUBLIC = 0x0001
ACC_BRIDGE = 0x0040
ACC_SYNTHETIC = 0x1000

MOJMAP_INTERMEDIARY = "libs/maps/mojmap-intermediary-a577a487.tiny"
SRG_INTERMEDIARY = "libs/maps/srg-intermediary-a11f5271.tiny"

# family prefix -> pinned jar coordinates (manifest coordinates, plus extras that are present on disk)
FAMILY_JARS = {
    "net/fabricmc/": ["net.fabricmc:fabric-api:0.92.2+1.20.1", "net.fabricmc:fabric-loader:0.15.11"],
    "net/minecraftforge/": "ALL:net.minecraftforge:",
    "net/neoforged/": [],
    "org/spongepowered/": ["org.spongepowered:mixin:0.8.5"],
    "cpw/mods/": "ALL:cpw.mods:",
    "org/apache/logging/": [
        "org.apache.logging.log4j:log4j-api:2.22.1",
        "org.apache.logging.log4j:log4j-core:2.22.1",
        "org.apache.logging.log4j:log4j-slf4j2-impl:2.22.1",
    ],
    "com/llamalad7/": ["io.github.llamalad7:mixinextras-forge:0.5.4", "mixinextras-common:0.4.1"],
    "org/apache/maven/": ["org.apache.maven:maven-artifact:3.8.5"],
    "org/apache/tools/": ["org.apache.ant:ant:1.10.13"],
    "com/electronwill/": ["com.electronwill.night-config:core:3.6.4", "com.electronwill.night-config:toml:3.6.4"],
    "net/minecraft/launchwrapper/": ["net.minecraft:launchwrapper:1.12"],
    "com/lmax/disruptor/": ["com.lmax:disruptor:3.4.4"],
    # JMS 1.1 纯接口面：Oracle `javax.jms:jms:1.1` 在公共仓只发 POM 不发 JAR；
    # Apache Geronimo 的 `geronimo-jms_1.1_spec` 提供完整 `javax/jms/**` JMS 1.1 接口字节码。
    "javax/jms/": ["org.apache.geronimo.specs:geronimo-jms_1.1_spec:1.1.1"],
    # 官方纯 API 包；其 `javax/mail/**` 140 个类的 public 成员面与 `com.sun.mail:javax.mail:1.6.2` 完全一致（0 差异）。
    "javax/mail/": ["javax.mail:javax.mail-api:1.6.2"],
    # 1.10.0 为 Java 8 兼容线稳定版（单版本字节码，无 META-INF/versions 多版本类）。
    "org/apache/commons/csv/": ["org.apache.commons:commons-csv:1.10.0"],
}

# coordinates that are not in upstream-src.manifest
EXTRA_JARS = {
    "org.apache.logging.log4j:log4j-slf4j2-impl:2.22.1": (
        "org/apache/logging/log4j/log4j-slf4j2-impl/2.22.1/log4j-slf4j2-impl-2.22.1.jar", ""),
    "io.github.llamalad7:mixinextras-forge:0.5.4": (
        "io/github/llamalad7/mixinextras-forge/0.5.4/mixinextras-forge-0.5.4.jar", ""),
    "mixinextras-common:0.4.1": ("libs/mixinextras-common-0.4.1.jar", ""),
    # 以下 5 个坐标同步列在 tools/shim-gen/upstream-extras.manifest，可经 fetch_upstreams.py / fetch-upstream.py 拉取。
    "net.minecraft:launchwrapper:1.12": (
        "net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar",
        "57f402b626d16cc2705bf2a37add7adbb074f0ca3b3102fa6e23aa303dae682f"),
    "com.lmax:disruptor:3.4.4": (
        "com/lmax/disruptor/3.4.4/disruptor-3.4.4.jar",
        "1524ed31f13bcabee1b6146e67be30c6317cb94fcd0c7c2f7c7a1f3e82087c51"),
    "org.apache.geronimo.specs:geronimo-jms_1.1_spec:1.1.1": (
        "org/apache/geronimo/specs/geronimo-jms_1.1_spec/1.1.1/geronimo-jms_1.1_spec-1.1.1.jar",
        "18d9ff7b9066aa99cf89843f5055d2fe58b1abe4346ee9df0daf4ac18ca232d7"),
    "javax.mail:javax.mail-api:1.6.2": (
        "javax/mail/javax.mail-api/1.6.2/javax.mail-api-1.6.2.jar",
        "17489addfc8d7b43afc7775072a56bbaadf32cfb1e9d39fb4b7ece890d6698f1"),
    "org.apache.commons:commons-csv:1.10.0": (
        "org/apache/commons/commons-csv/1.10.0/commons-csv-1.10.0.jar",
        "2d06e6a07a636baf777ad8e659256f2119109dde23551c9b80c5422d424b808c"),
}


def sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def load_helper(repo):
    """Load only the definitions of shim-surface.py (its tail calls main(sys.argv) on import)."""
    source = (repo / "tools" / "shim-surface" / "shim-surface.py").read_text(encoding="utf-8")
    marker = chr(10) + "try:" + chr(10) + "    main(sys.argv)"
    source = source.split(marker)[0]
    module = types.ModuleType("shim_surface")
    module.__file__ = str(repo / "tools" / "shim-surface" / "shim-surface.py")
    exec(compile(source, module.__file__, "exec"), module.__dict__)
    return module


def read_manifest(repo):
    path = repo / "tools" / "shim-surface" / "upstream-src.manifest"
    out = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#") or line.startswith("coordinate"):
            continue
        coordinate, relative, sha, _classes = line.split("	")[:4]
        out[coordinate] = (relative, sha)
    return out


def resolve_jar(coordinate, repo, libraries, work):
    relative, expected_sha = EXTRA_JARS.get(coordinate, read_manifest(repo).get(coordinate, ("", "")))
    base = Path(relative).name
    candidates = []
    if relative and not relative.startswith("libs/"):
        candidates += [libraries / relative, work / "upstream-src" / relative, work / "aw-verify" / "jars" / base]
        # 兜底候选（追加在既有候选之后，不改变已命中机器的优先级）：
        #   work/shim-libs：shim-gen 默认根（fetch_upstreams.py 默认即 ~/.capy/work/shim-libs）；
        #   repo/upstream-src：官方 scripts/fetch-upstream-src.sh --into upstream-src 的仓库内落盘目录。
        candidates += [work / "shim-libs" / relative, repo / "upstream-src" / relative]
    if relative.startswith("libs/"):
        candidates.append(repo / relative)
    found = next((c for c in candidates if c.exists()), None)
    if found is None:
        return None, relative, expected_sha
    actual = sha256(found)
    return found, actual, expected_sha


def family_jars(spec, manifest):
    if isinstance(spec, str) and spec.startswith("ALL:"):
        prefix = spec[4:]
        return sorted(c for c in manifest if c.startswith(prefix))
    return list(spec)


class UpstreamClass:
    __slots__ = ("members", "jar", "sha")

    def __init__(self, jar, sha):
        self.members = {}
        self.jar = jar
        self.sha = sha


def scan_upstream(prefix, jars, helper, class_map, srg_methods, srg_fields):
    classes = {}
    unresolved = []
    for coordinate, path, sha in jars:
        project = coordinate.startswith("net.minecraftforge")

        def absorb(archive):
            for entry in archive.namelist():
                if not (entry.endswith(".class") and not entry.startswith("META-INF/")
                        and not entry.endswith("module-info.class")):
                    continue
                internal = entry[:-6]
                if not internal.startswith(prefix):
                    continue
                owner, _access, _super, _interfaces, members = helper.read_class(archive.read(entry))
                owner_i = class_map.get(owner, owner) if project else owner
                record = classes.setdefault(owner_i, UpstreamClass(coordinate, sha))
                for (kind, member, descriptor), flags in members.items():
                    descriptor_i = helper.project_descriptor(descriptor, class_map) if project else descriptor
                    member_i = member
                    if project and re.fullmatch(r"[mf]_\d+_", member):
                        mapped = None
                        if kind == "M":
                            key = (owner, member, descriptor)
                            if key in srg_methods:
                                mapped = srg_methods[key]
                        elif kind == "F":
                            key = (owner, member, descriptor)
                            if key in srg_fields:
                                mapped = srg_fields[key]
                        if mapped is None:
                            table = srg_methods if kind == "M" else srg_fields
                            by_desc = {m for (o, n, d), m in table.items() if n == member and d == descriptor}
                            by_name = {m for (o, n, d), m in table.items() if n == member}
                            if len(by_desc) == 1:
                                mapped = next(iter(by_desc))
                            elif len(by_name) == 1:
                                mapped = next(iter(by_name))
                        if mapped is None:
                            unresolved.append((owner_i, kind, member, descriptor))
                            continue
                        member_i = mapped
                    record.members[(kind, member_i, descriptor_i)] = flags
                # keep the first jar that supplied the class as its provenance
        with zipfile.ZipFile(path) as archive:
            absorb(archive)
            if prefix == "net/fabricmc/":
                for entry in archive.namelist():
                    if entry.startswith("META-INF/jars/") and entry.endswith(".jar"):
                        with zipfile.ZipFile(io.BytesIO(archive.read(entry))) as inner:
                            absorb(inner)
    return classes, unresolved


def scan_ours(prefix, classes_dir, helper):
    classes, bridges = {}, {}
    root = Path(classes_dir)
    for path in sorted(root.rglob("*.class")):
        internal = path.relative_to(root).as_posix()[:-6]
        if not internal.startswith(prefix) or internal.endswith("module-info"):
            continue
        data = path.read_bytes()
        owner, _access, _super, _interfaces, members = helper.read_class(data)
        classes[owner] = members
        bridges[owner] = read_ours_bridge_members(data, helper)
    return classes, bridges


def read_ours_bridge_members(data, helper):
    """Like helper.read_class, but keeps public bridge methods (javac 为协变返回自动生成的那条)。"""
    pos, utf8, classes = helper._constant_pool(data)
    (access, this_class, super_class, interface_count) = struct.unpack_from(">HHHH", data, pos)
    pos += 8 + 2 * interface_count
    def skip_attributes(at):
        (count,) = struct.unpack_from(">H", data, at)
        at += 2
        for _ in range(count):
            (length,) = struct.unpack_from(">I", data, at + 2)
            at += 6 + length
        return at
    (field_count,) = struct.unpack_from(">H", data, pos)
    pos += 2
    for _ in range(field_count):
        pos = skip_attributes(pos + 6)
    (method_count,) = struct.unpack_from(">H", data, pos)
    pos += 2
    out = {}
    for _ in range(method_count):
        (flags, name_index, descriptor_index) = struct.unpack_from(">HHH", data, pos)
        pos += 6
        name = utf8[name_index]
        if (flags & ACC_PUBLIC) and (flags & ACC_BRIDGE):
            out[("M", name, utf8[descriptor_index])] = flags
        pos = skip_attributes(pos)
    return out


def is_public(flags):
    return bool(flags & ACC_PUBLIC) and not (flags & (ACC_SYNTHETIC | ACC_BRIDGE))


def sweep_family(prefix, jars, ours_dir, helper, class_map, srg_methods, srg_fields, unresolved_jar):
    upstream, unresolved = scan_upstream(prefix, jars, helper, class_map, srg_methods, srg_fields)
    ours, bridges = scan_ours(prefix, ours_dir, helper)

    rows = []
    summary = {
        "family": prefix,
        "upstream_classes": len(upstream),
        "upstream_public_members": 0,
        "our_same_name_classes": 0,
        "our_public_members_same_name": 0,
        "missing_members": 0,
        "extra_members": 0,
        "absent_classes": 0,
        "own_classes": 0,
        "unresolved_upstream_members": len(unresolved),
        "jars": len(jars),
    }
    for cls in sorted(upstream):
        up = upstream[cls]
        up_public = {key: flags for key, flags in up.members.items() if is_public(flags)}
        summary["upstream_public_members"] += len(up_public)
        if cls in ours:
            summary["our_same_name_classes"] += 1
            mine = {key: flags for key, flags in ours[cls].items() if is_public(flags)}
            # 我们的 public bridge 方法（协变返回类型由 javac 自动生成）在字节码里是可调用的真实方法，
            # 上游同名描述符若由 bridge 提供，应算 present（extra 仍只数非 bridge 的声明）。
            mine_bridge = set(bridges.get(cls, {}))
            summary["our_public_members_same_name"] += len(mine)
            for (kind, member, descriptor), _flags in sorted(up_public.items()):
                key = (kind, member, descriptor)
                status = "present" if key in mine or key in mine_bridge else "missing"
                if status == "missing":
                    summary["missing_members"] += 1
                rows.append((prefix, cls, kind, member, descriptor, status, up.jar, up.sha))
            for (kind, member, descriptor) in sorted(set(mine) - set(up_public)):
                summary["extra_members"] += 1
                rows.append((prefix, cls, kind, member, descriptor, "extra", "-", "-"))
        else:
            summary["absent_classes"] += 1
            rows.append((prefix, cls, "C", "", "", "absent-class", up.jar, up.sha))
            for (kind, member, descriptor), _flags in sorted(up_public.items()):
                summary["missing_members"] += 1
                rows.append((prefix, cls, kind, member, descriptor, "missing", up.jar, up.sha))

    for cls in sorted(set(ours) - set(upstream)):
        summary["own_classes"] += 1
        mine = {key: flags for key, flags in ours[cls].items() if is_public(flags)}
        rows.append((prefix, cls, "C", "", "", "own-class", "-", "-"))
        for (kind, member, descriptor) in sorted(mine):
            summary["extra_members"] += 1
            rows.append((prefix, cls, kind, member, descriptor, "extra", "-", "-"))

    unresolved_jar.extend(unresolved)
    return summary, rows


def main(argv):
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", required=True)
    parser.add_argument("--classes-from", required=True)
    parser.add_argument("--libraries", default="D:/Minecraft/meta/libraries")
    parser.add_argument("--work", default=str(Path.home() / ".capy" / "work"))
    parser.add_argument("--out", default="")
    parser.add_argument("--family", default="")
    args = parser.parse_args(argv)

    repo = Path(args.repo)
    libraries = Path(args.libraries)
    work = Path(args.work)
    helper = load_helper(repo)

    class_map = helper.read_tiny(repo / MOJMAP_INTERMEDIARY)[0]
    srg_raw = helper.read_tiny(repo / SRG_INTERMEDIARY)
    srg_methods = {(owner, name, desc): mapped for (owner, name, desc), mapped in srg_raw[1].items()}
    srg_fields = {(owner, name, desc): mapped for (owner, desc, name), mapped in srg_raw[2].items()}
    manifest = read_manifest(repo)

    all_rows = []
    summaries = []
    unresolved_all = []
    jar_lines = []
    missing_jars = []
    for prefix, spec in FAMILY_JARS.items():
        if args.family and prefix != args.family:
            continue
        coordinates = family_jars(spec, manifest)
        jars = []
        for coordinate in coordinates:
            path, actual, expected = resolve_jar(coordinate, repo, libraries, work)
            if path is None:
                missing_jars.append(coordinate)
                jar_lines.append("# jar_missing %s %s" % (prefix, coordinate))
                continue
            if expected and actual != expected:
                jar_lines.append("# sha_mismatch %s %s actual=%s expected=%s" % (prefix, coordinate, actual, expected))
            jars.append((coordinate, path, actual))
        summary, rows = sweep_family(prefix, jars, args.classes_from, helper, class_map,
                                     srg_methods, srg_fields, unresolved_all)
        summary["jars_missing"] = len(coordinates) - len(jars)
        summaries.append(summary)
        all_rows.extend(rows)

    header = [
        "# family sweep: upstream public surface vs our shim surface (src/main/java compiled classes)",
        "# columns: family\	class\	kind\	member\	descriptor\	status\	source_jar\	source_sha256",
    ]
    header += jar_lines
    header += ["# " + "\	".join([
        "family", "upstream_classes", "upstream_public_members", "our_same_name_classes",
        "our_public_members_same_name", "missing_members", "extra_members", "absent_classes",
        "own_classes", "unresolved_upstream_members", "jars", "jars_missing"])]
    for s in summaries:
        header.append("# " + "\	".join(str(s[k]) for k in [
            "family", "upstream_classes", "upstream_public_members", "our_same_name_classes",
            "our_public_members_same_name", "missing_members", "extra_members", "absent_classes",
            "own_classes", "unresolved_upstream_members", "jars", "jars_missing"]))

    body = [chr(9).join(row) for row in all_rows]
    text = chr(10).join(header + body) + chr(10)
    if args.out:
        Path(args.out).write_text(text, encoding="utf-8")
    for s in summaries:
        print("%-26s classes=%5d up_members=%6d same_name=%4d our_members=%6d missing=%6d extra=%5d "
              "absent_cls=%5d own_cls=%4d unresolved=%4d jars=%2d missing_jars=%d" % (
                  s["family"], s["upstream_classes"], s["upstream_public_members"],
                  s["our_same_name_classes"], s["our_public_members_same_name"],
                  s["missing_members"], s["extra_members"], s["absent_classes"], s["own_classes"],
                  s["unresolved_upstream_members"], s["jars"], s["jars_missing"]))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
