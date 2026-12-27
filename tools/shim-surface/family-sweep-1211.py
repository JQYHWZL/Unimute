#!/usr/bin/env python3
"""Family sweep for the 1.21.1 target line: upstream 1.21.1 public API surface vs our shim surface.

Same columns and counting rules as `family-sweep.py` (1.20.1):

  family  class  kind  member  descriptor  status  source_jar  source_sha256

Differences from the 1.20.1 sweep, all forced by the 1.21.1 inputs:
  * class projection uses the 1.21.1 `official -> mojmap -> intermediary` table
    (`libs/version-tables/1.21.1/maps/official-mojmap-intermediary-33d365d0.tiny`);
  * Forge 52.1.20 jars are mojmap-named (members are NOT SRG names any more), so only
    class-name projection is applied;
  * `net/neoforged/` has no reachable upstream jar on this machine (maven.neoforged.net is
    unreachable), so it is swept at class level from the pinned upstream source tree
    (`~/.capy/work/neoforge-src/NeoForge-1.21.1/src/main/java`) and recorded with
    `# source_based` in the header — never silently reported as zero;
  * our side is the compiled 1.20.1-line shim classes (shared shim families) — the 1.21.1-only
    `net/neoforged/**` line cannot be compiled locally without gradle, so its class-level
    rows come from source as well.

Usage:
  python tools/shim-surface/family-sweep-1211.py --classes-from <ours classes> \
      --out libs/shim-surface/family-sweep-1.21.1.tsv [--family net/minecraftforge/]
"""
import argparse
import collections
import hashlib
import io
import os
import re
import sys
import types
import zipfile
from pathlib import Path

ACC_PUBLIC = 0x0001
ACC_BRIDGE = 0x0040
ACC_SYNTHETIC = 0x1000

MAP_1211 = "libs/version-tables/1.21.1/maps/official-mojmap-intermediary-33d365d0.tiny"
UPSTREAM_NF = os.path.expanduser("~/.capy/work/neoforge-src/NeoForge-1.21.1/src/main/java")
WORK = os.path.expanduser("~/.capy/work")
LIBS = "D:/Minecraft/meta/libraries"

FORGE_JARS = [
    ("net.minecraftforge:forge:1.21.1-52.1.20:universal",
     LIBS + "/net/minecraftforge/forge/1.21.1-52.1.20/forge-1.21.1-52.1.20-universal.jar"),
    ("net.minecraftforge:forge:1.21.1-52.1.20:client",
     LIBS + "/net/minecraftforge/forge/1.21.1-52.1.20/forge-1.21.1-52.1.20-client.jar"),
    ("net.minecraftforge:forge:1.21.1-52.1.20:shim",
     LIBS + "/net/minecraftforge/forge/1.21.1-52.1.20/forge-1.21.1-52.1.20-shim.jar"),
    ("net.minecraftforge:fmlcore:1.21.1-52.1.20",
     LIBS + "/net/minecraftforge/fmlcore/1.21.1-52.1.20/fmlcore-1.21.1-52.1.20.jar"),
    ("net.minecraftforge:fmlloader:1.21.1-52.1.20",
     LIBS + "/net/minecraftforge/fmlloader/1.21.1-52.1.20/fmlloader-1.21.1-52.1.20.jar"),
    ("net.minecraftforge:fmlearlydisplay:1.21.1-52.1.20",
     LIBS + "/net/minecraftforge/fmlearlydisplay/1.21.1-52.1.20/fmlearlydisplay-1.21.1-52.1.20.jar"),
    ("net.minecraftforge:javafmllanguage:1.21.1-52.1.20",
     LIBS + "/net/minecraftforge/javafmllanguage/1.21.1-52.1.20/javafmllanguage-1.21.1-52.1.20.jar"),
    ("net.minecraftforge:lowcodelanguage:1.21.1-52.1.20",
     LIBS + "/net/minecraftforge/lowcodelanguage/1.21.1-52.1.20/lowcodelanguage-1.21.1-52.1.20.jar"),
    ("net.minecraftforge:mclanguage:1.21.1-52.1.20",
     LIBS + "/net/minecraftforge/mclanguage/1.21.1-52.1.20/mclanguage-1.21.1-52.1.20.jar"),
    ("net.minecraftforge:JarJarSelector:0.3.26",
     LIBS + "/net/minecraftforge/JarJarSelector/0.3.26/JarJarSelector-0.3.26.jar"),
    ("net.minecraftforge:JarJarMetadata:0.3.26",
     LIBS + "/net/minecraftforge/JarJarMetadata/0.3.26/JarJarMetadata-0.3.26.jar"),
    ("net.minecraftforge:JarJarFileSystems:0.3.26",
     LIBS + "/net/minecraftforge/JarJarFileSystems/0.3.26/JarJarFileSystems-0.3.26.jar"),
    ("net.minecraftforge:securemodules:2.2.24",
     LIBS + "/net/minecraftforge/securemodules/2.2.24/securemodules-2.2.24.jar"),
    ("net.minecraftforge:unsafe:0.9.2",
     LIBS + "/net/minecraftforge/unsafe/0.9.2/unsafe-0.9.2.jar"),
    ("net.minecraftforge:bootstrap:2.1.8",
     LIBS + "/net/minecraftforge/bootstrap/2.1.8/bootstrap-2.1.8.jar"),
    ("net.minecraftforge:bootstrap-api:2.1.8",
     LIBS + "/net/minecraftforge/bootstrap-api/2.1.8/bootstrap-api-2.1.8.jar"),
    ("net.minecraftforge:accesstransformers:8.2.2",
     LIBS + "/net/minecraftforge/accesstransformers/8.2.2/accesstransformers-8.2.2.jar"),
    ("net.minecraftforge:eventbus:6.2.33",
     LIBS + "/net/minecraftforge/eventbus/6.2.33/eventbus-6.2.33.jar"),
    ("net.minecraftforge:forgespi:7.1.5",
     LIBS + "/net/minecraftforge/forgespi/7.1.5/forgespi-7.1.5.jar"),
    ("net.minecraftforge:coremods:5.2.6",
     LIBS + "/net/minecraftforge/coremods/5.2.6/coremods-5.2.6.jar"),
    ("net.minecraftforge:coremods-api:5.3.1",
     LIBS + "/net/minecraftforge/coremods-api/5.3.1/coremods-api-5.3.1.jar"),
    ("net.minecraftforge:mergetool-api:1.0",
     LIBS + "/net/minecraftforge/mergetool-api/1.0/mergetool-api-1.0.jar"),
    ("net.minecraftforge:ForgeAutoRenamingTool:1.0.6",
     LIBS + "/net/minecraftforge/ForgeAutoRenamingTool/1.0.6/ForgeAutoRenamingTool-1.0.6.jar"),
    ("net.minecraftforge:binarypatcher:1.2.0",
     LIBS + "/net/minecraftforge/binarypatcher/1.2.0/binarypatcher-1.2.0.jar"),
    ("net.minecraftforge:installertools:1.4.3",
     LIBS + "/net/minecraftforge/installertools/1.4.3/installertools-1.4.3.jar"),
    ("net.minecraftforge:srgutils:0.5.10",
     LIBS + "/net/minecraftforge/srgutils/0.5.10/srgutils-0.5.10.jar"),
]

FAMILY_JARS = {
    "net/fabricmc/": [
        ("net.fabricmc:fabric-loader:0.20.1",
         LIBS + "/net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar"),
        ("net.fabricmc:fabric-api:0.102.0+1.21.1",
         WORK + "/access-wiring/gh/caches/modules-2/files-2.1/net.fabricmc.fabric-api/fabric-api/"
         "0.102.0+1.21.1/669a75bcbba10bc3fa15f31733587cefb8779064/fabric-api-0.102.0+1.21.1.jar"),
    ],
    "net/minecraftforge/": FORGE_JARS,
    "net/neoforged/": [],
    "org/spongepowered/": [
        ("org.spongepowered:mixin:0.8.7",
         LIBS + "/org/spongepowered/mixin/0.8.7/mixin-0.8.7.jar"),
    ],
    "cpw/mods/": [
        ("net.minecraftforge:modlauncher:10.2.4",
         LIBS + "/net/minecraftforge/modlauncher/10.2.4/modlauncher-10.2.4.jar"),
        ("net.minecraftforge:bootstrap:2.1.8",
         LIBS + "/net/minecraftforge/bootstrap/2.1.8/bootstrap-2.1.8.jar"),
        ("net.minecraftforge:bootstrap-api:2.1.8",
         LIBS + "/net/minecraftforge/bootstrap-api/2.1.8/bootstrap-api-2.1.8.jar"),
        ("net.minecraftforge:securemodules:2.2.24",
         LIBS + "/net/minecraftforge/securemodules/2.2.24/securemodules-2.2.24.jar"),
    ],
    "org/apache/logging/": [
        ("org.apache.logging.log4j:log4j-api:2.22.1",
         LIBS + "/org/apache/logging/log4j/log4j-api/2.22.1/log4j-api-2.22.1.jar"),
        ("org.apache.logging.log4j:log4j-core:2.22.1",
         LIBS + "/org/apache/logging/log4j/log4j-core/2.22.1/log4j-core-2.22.1.jar"),
        ("org.apache.logging.log4j:log4j-slf4j2-impl:2.22.1",
         LIBS + "/org/apache/logging/log4j/log4j-slf4j2-impl/2.22.1/log4j-slf4j2-impl-2.22.1.jar"),
    ],
    "com/llamalad7/": [
        ("io.github.llamalad7:mixinextras-forge:0.5.4",
         LIBS + "/io/github/llamalad7/mixinextras-forge/0.5.4/mixinextras-forge-0.5.4.jar"),
        ("mixinextras-common:0.4.1", "libs/mixinextras-common-0.4.1.jar"),
    ],
    "org/apache/maven/": [
        ("org.apache.maven:maven-artifact:3.8.5", WORK + "/shim-libs/org/apache/maven/maven-artifact/3.8.5/maven-artifact-3.8.5.jar"),
    ],
    "org/apache/tools/": [
        ("org.apache.ant:ant:1.10.13", WORK + "/shim-libs/org/apache/ant/ant/1.10.13/ant-1.10.13.jar"),
    ],
    "com/electronwill/": [
        ("com.electronwill.night-config:core:3.6.4", WORK + "/shim-libs/com/electronwill/night-config/core/3.6.4/core-3.6.4.jar"),
        ("com.electronwill.night-config:toml:3.6.4", WORK + "/shim-libs/com/electronwill/night-config/toml/3.6.4/toml-3.6.4.jar"),
    ],
    "net/minecraft/launchwrapper/": [
        ("net.minecraft:launchwrapper:1.12", WORK + "/shim-libs/net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar"),
    ],
    "com/lmax/disruptor/": [
        ("com.lmax:disruptor:3.4.4", WORK + "/shim-libs/com/lmax/disruptor/3.4.4/disruptor-3.4.4.jar"),
    ],
    "javax/jms/": [
        ("org.apache.geronimo.specs:geronimo-jms_1.1_spec:1.1.1",
         WORK + "/shim-libs/org/apache/geronimo/specs/geronimo-jms_1.1_spec/1.1.1/geronimo-jms_1.1_spec-1.1.1.jar"),
    ],
    "javax/mail/": [
        ("javax.mail:javax.mail-api:1.6.2",
         WORK + "/shim-libs/javax/mail/javax.mail-api/1.6.2/javax.mail-api-1.6.2.jar"),
    ],
    "org/apache/commons/csv/": [
        ("org.apache.commons:commons-csv:1.10.0",
         WORK + "/shim-libs/org/apache/commons/commons-csv/1.10.0/commons-csv-1.10.0.jar"),
    ],
}

MOJMAP_PREFIXES = ("net.minecraftforge:",)


def sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def load_helper(repo):
    source = (repo / "tools" / "shim-surface" / "shim-surface.py").read_text(encoding="utf-8")
    marker = chr(10) + "try:" + chr(10) + "    main(sys.argv)"
    source = source.split(marker)[0]
    module = types.ModuleType("shim_surface")
    module.__file__ = str(repo / "tools" / "shim-surface" / "shim-surface.py")
    exec(compile(source, module.__file__, "exec"), module.__dict__)
    return module


def read_mojmap_map(path):
    """official -> mojmap -> intermediary tiny v2: return {mojmap_internal: intermediary_internal}."""
    out = {}
    with open(path, "r", encoding="utf-8") as handle:
        for line in handle:
            if not line.startswith("c\t"):
                continue
            names = line.strip().split("\t")[1:]
            if len(names) >= 3:
                out[names[1]] = names[2]
    return out


def class_name_of(internal, class_map):
    return class_map.get(internal, internal)


class UpstreamClass:
    __slots__ = ("members", "jar", "sha")

    def __init__(self, jar, sha):
        self.members = {}
        self.jar = jar
        self.sha = sha


def scan_upstream(prefix, jars, helper, class_map):
    classes = {}
    for coordinate, path, sha in jars:
        project = coordinate.startswith(MOJMAP_PREFIXES)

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
                    record.members[(kind, member, descriptor_i)] = flags

        with zipfile.ZipFile(path) as archive:
            absorb(archive)
            if prefix == "net/fabricmc/":
                for entry in archive.namelist():
                    if entry.startswith("META-INF/jars/") and entry.endswith(".jar"):
                        with zipfile.ZipFile(io.BytesIO(archive.read(entry))) as inner:
                            absorb(inner)
    return classes


def scan_ours(prefix, classes_dir, helper):
    classes = {}
    root = Path(classes_dir)
    for path in sorted(root.rglob("*.class")):
        internal = path.relative_to(root).as_posix()[:-6]
        if not internal.startswith(prefix) or internal.endswith("module-info"):
            continue
        owner, _access, _super, _interfaces, members = helper.read_class(path.read_bytes())
        classes[owner] = members
    return classes


def is_public(flags):
    return bool(flags & ACC_PUBLIC) and not (flags & (ACC_SYNTHETIC | ACC_BRIDGE))


def sweep_family(prefix, jars, ours_dir, helper, class_map):
    upstream = scan_upstream(prefix, jars, helper, class_map)
    ours = scan_ours(prefix, ours_dir, helper)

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
        "unresolved_upstream_members": 0,
        "jars": len(jars),
    }
    for cls in sorted(upstream):
        up = upstream[cls]
        up_public = {key: flags for key, flags in up.members.items() if is_public(flags)}
        summary["upstream_public_members"] += len(up_public)
        if cls in ours:
            summary["our_same_name_classes"] += 1
            mine = {key: flags for key, flags in ours[cls].items() if is_public(flags)}
            summary["our_public_members_same_name"] += len(mine)
            for (kind, member, descriptor), _flags in sorted(up_public.items()):
                status = "present" if (kind, member, descriptor) in mine else "missing"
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
    return summary, rows


def source_classes(root):
    """Class-level extraction from a Java source tree (ours and upstream NeoForge)."""
    classes = set()
    decl_re = re.compile(r"\b(class|interface|enum|record|@interface)\s+([A-Za-z_][A-Za-z0-9_]*)|[{}]")
    for dirpath, _dirs, files in os.walk(root):
        for name in files:
            if not name.endswith(".java"):
                continue
            if name in ("package-info.java", "module-info.java"):
                continue
            path = os.path.join(dirpath, name)
            outer = os.path.relpath(path, root).replace(os.sep, "/")[:-5]
            classes.add(outer)
            try:
                text = open(path, "r", encoding="utf-8", errors="replace").read()
            except OSError:
                continue
            text = re.sub(r"//[^\n]*", "", text)
            text = re.sub(r"/\*.*?\*/", "", text, flags=re.S)
            text = re.sub(r'"(?:\\.|[^"\\])*"', '""', text)
            text = re.sub(r"'(?:\\.|[^'\\])*'", "''", text)
            stack = []
            pending = None
            for match in decl_re.finditer(text):
                if match.group(2):
                    pending = match.group(2)
                elif match.group(0) == "{":
                    if pending:
                        full = (stack[-1] + "$" + pending) if stack and stack[-1] else outer
                        classes.add(full)
                        stack.append(full)
                        pending = None
                    else:
                        stack.append(None)
                else:
                    if stack:
                        stack.pop()
    return classes


def sweep_neoforged_source(repo, summary_defaults):
    up_root = UPSTREAM_NF
    if not os.path.isdir(up_root):
        return None, [
            "# jar_missing net/neoforged/ upstream NeoForge 1.21.1 jar unavailable and source tree missing"
        ]
    up = source_classes(up_root)
    ours = {c for c in source_classes(str(repo / "src" / "main" / "java"))
            if c.startswith("net/neoforged/")}
    rows = []
    summary = dict(summary_defaults)
    summary.update({
        "family": "net/neoforged/",
        "upstream_classes": len(up),
        "upstream_public_members": 0,
        "our_same_name_classes": len(up & ours),
        "our_public_members_same_name": 0,
        "missing_members": 0,
        "extra_members": 0,
        "absent_classes": len(up - ours),
        "own_classes": len(ours - up),
        "unresolved_upstream_members": 0,
        "jars": 0,
    })
    for cls in sorted(up):
        status = "present" if cls in ours else "absent-class"
        rows.append(("net/neoforged/", cls, "C", "", "", status,
                     "NeoForge-1.21.1-src", "source"))
    for cls in sorted(ours - up):
        rows.append(("net/neoforged/", cls, "C", "", "", "own-class", "-", "-"))
    lines = [
        "# source_based net/neoforged/ upstream=" + up_root +
        " (no reachable 1.21.1 NeoForge jar; class-level rows only)",
    ]
    return summary, rows, lines


def main(argv):
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", default=".")
    parser.add_argument("--classes-from", required=True)
    parser.add_argument("--out", default="")
    parser.add_argument("--family", default="")
    args = parser.parse_args(argv)

    repo = Path(args.repo).resolve()
    helper = load_helper(repo)
    class_map = read_mojmap_map(repo / MAP_1211)

    all_rows = []
    summaries = []
    jar_lines = []
    for prefix, jar_specs in FAMILY_JARS.items():
        if args.family and prefix != args.family:
            continue
        if prefix == "net/neoforged/":
            base = {
                "family": prefix, "upstream_classes": 0, "upstream_public_members": 0,
                "our_same_name_classes": 0, "our_public_members_same_name": 0,
                "missing_members": 0, "extra_members": 0, "absent_classes": 0,
                "own_classes": 0, "unresolved_upstream_members": 0, "jars": 0,
            }
            result = sweep_neoforged_source(repo, base)
            if result[0] is None:
                summary = base
                rows = []
                lines = result[1]
            else:
                summary, rows, lines = result
            summary["jars_missing"] = 0
            summaries.append(summary)
            all_rows.extend(rows)
            jar_lines.extend(lines)
            continue

        jars = []
        missing = 0
        for coordinate, path in jar_specs:
            actual_path = Path(path)
            if not actual_path.is_absolute():
                actual_path = repo / actual_path
            if not actual_path.exists():
                missing += 1
                jar_lines.append("# jar_missing %s %s %s" % (prefix, coordinate, actual_path))
                continue
            jars.append((coordinate, str(actual_path), sha256(str(actual_path))))
        summary, rows = sweep_family(prefix, jars, args.classes_from, helper, class_map)
        summary["jars_missing"] = missing
        summaries.append(summary)
        all_rows.extend(rows)

    header = [
        "# family sweep: 1.21.1 upstream public surface vs our (1.20.1-line) shim classes",
        "# columns: family\tclass\tkind\tmember\tdescriptor\tstatus\tsource_jar\tsource_sha256",
    ]
    header += jar_lines
    header += ["# " + "\t".join([
        "family", "upstream_classes", "upstream_public_members", "our_same_name_classes",
        "our_public_members_same_name", "missing_members", "extra_members", "absent_classes",
        "own_classes", "unresolved_upstream_members", "jars", "jars_missing"])]
    for s in summaries:
        header.append("# " + "\t".join(str(s[k]) for k in [
            "family", "upstream_classes", "upstream_public_members", "our_same_name_classes",
            "our_public_members_same_name", "missing_members", "extra_members", "absent_classes",
            "own_classes", "unresolved_upstream_members", "jars", "jars_missing"]))

    body = ["\t".join(str(c) for c in row) for row in all_rows]
    text = "\n".join(header + body) + "\n"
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
