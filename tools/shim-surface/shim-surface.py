#!/usr/bin/env python3
"""Shim surface baseline generator.

Reads the pinned 1.20.1-47.4.28 library profile, indexes every class under the upstream package
prefixes we shim, projects mojmap/SRG names onto the intermediary namespace with our own mapping
tables (`libs/maps/**`), and writes

  libs/shim-upstream-surface-<sha8>.tsv(.properties)   upstream member-set baseline
  libs/shim-surface/shim-surface-gaps.tsv             difference table (the fill work queue)

Determinism: rows are sorted, the output carries no timestamps and no absolute paths.

Usage:
  python tools/shim-surface/shim-surface.py --repo <repo root> [--libraries <library root>]
  python tools/shim-surface/shim-surface.py --repo <root> --classes-from <dir> [--refs <corpus-scan dir>]

`--classes-from` reads *our* compiled shim classes. It accepts either a classes root or a downloaded
CI artifact root (it descends into `build/classes/java/main`) — **no local gradle run is needed or
wanted**: this device must not build (16 GB, shared build lock, and the stop-build order), so the
authoritative class set is the one CI already produced. Download it with

  gh run download <run-id> -R gongchanwangzilin/Unimute -n "unimute-build-<sha>" -D <dir>

and pass `--classes-from <dir>`. `--classes` is the same thing under its old name.

`--libraries` has **no machine default**: give it, or set `UNIMUTE_MC_LIBRARIES`, or generate
`build/mojang-inputs/libraries` with `scripts/fetch-mojang-inputs.sh`; missing input is `INPUT_MISSING`
(exit 2). Every jar is looked up by its profile-relative path, so any checkout with the same layout works.
"""
import gzip
import hashlib
import io
import json
import re
import struct
import sys
import zipfile
from collections import Counter, defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "shared"))
import inputs  # noqa: E402  （共享定位点在 tools/shared，路径要先进 sys.path）

ACC_PUBLIC = 0x0001
ACC_PROTECTED = 0x0004
ACC_STATIC = 0x0008
ACC_FINAL = 0x0010
ACC_INTERFACE = 0x0200
ACC_ABSTRACT = 0x0400
ACC_BRIDGE = 0x0040
ACC_SYNTHETIC = 0x1000

# 垫片面 = 这些包前缀。**每个前缀由哪份上游 jar 供面，逐件写死在 `tools/shim-surface/upstream-src.manifest`
# 里（坐标 + 路径 + sha256 + classes）**，脚本只按清单取，不猜：
#
#   net/minecraftforge/** , cpw/mods/**  ← forge-1.20.1-47.4.28-universal.jar 一族
#                                           sha256 9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97
#   net/fabricmc/fabric/**               ← fabric-api-0.92.2+1.20.1.jar
#                                           sha256 4500f844c45573d039d68d3963c9885aa9de7712670216e0ad3e5df16c6770fc
#   net/fabricmc/loader/**, .../api/**, .../accesswidener/**  ← fabric-loader-0.15.11.jar
#                                           sha256 f58fca271b5b48dd4f8faad792b09002439e8444d50af670b8493de3b2d85f08
#                                           （2026-12-21 补：此前 `net/fabricmc/` 只取 fabric-api，我们 40 个
#                                           loader 垫片类一条都没进过闸门）
#   org/spongepowered/**                 ← mixin-0.8.5.jar
#                                           sha256 ca15a907e4d1f6b38cefed51d7df96a83347dcfb0bc8ced53111519e991d887d
#   org/apache/logging/**                ← log4j-api-2.19.0.jar  sha256 5ccb24ad9f92e768d0bc456d3061a737951262df803e004d2cad096b75a88d60
#                                        ← log4j-core-2.19.0.jar sha256 b4a1796fab7bfc36df015c1b4052459147997e8d215a7199d71d05f9e747e4f4
#                                           （2026-12-21 补：39 个垫片类此前完全在闸门外）
#   org/apache/maven/**                  ← maven-artifact-3.8.5.jar
#                                           sha256 91172bc294d6eab02fc9f45f4ea01fd0e418962d128cf489abea7b6957d988ee
#   org/apache/tools/**                  ← ant-1.10.13.jar
#                                           sha256 befbfc79e744e9892cfa7db96df3b6e82dc17d2571af42aa427976fc22299838
#   com/electronwill/**                  ← night-config core/toml 3.6.4（清单里两行）
#
# 加前缀的判据只有一个：**我们 `src/main/java/` 下真有一个该前缀的垫片类**。没有垫片的包不进面，
# 否则表里会堆出没人认领的行。
PREFIXES = (
    "net/minecraftforge/",
    "net/fabricmc/",
    "org/spongepowered/",
    "org/apache/logging/",
    "org/apache/maven/",
    "org/apache/tools/",
    "com/electronwill/",
    "cpw/mods/",
)
# 「我们自己这一侧」的前缀集必须与闸门 `ShimSurfaceBaseline.PREFIXES` 逐条一致：闸门拿它去读我们的类，
# 两边各写一份就会一边把 `org/apache/logging/**` 当「我们有」、一边当「ABSENT_CLASS」——
# 2026-12-25 实测 1060 条 log4j 类整批对不上，就是这条分叉造成的。上游面那一侧照旧用 PREFIXES（面更全）。
OUR_PREFIXES = (
    "net/minecraftforge/",
    "net/fabricmc/",
    "org/spongepowered/",
    "com/electronwill/",
    "cpw/mods/",
)
PROFILE = "libs/version-json/1.20.1-47.4.28.json"
MOJMAP_INTERMEDIARY = "libs/maps/mojmap-intermediary-a577a487.tiny"
SRG_INTERMEDIARY = "libs/maps/srg-intermediary-a11f5271.tiny"
FABRIC_API = "upstream-src/fabric-api/fabric-api-0.92.2+1.20.1.jar"


def _constant_pool(data):
    pos = 8
    (count,) = struct.unpack_from(">H", data, pos)
    pos += 2
    utf8, classes = {}, {}
    index = 1
    while index < count:
        tag = data[pos]
        pos += 1
        if tag == 1:
            (length,) = struct.unpack_from(">H", data, pos)
            pos += 2
            utf8[index] = data[pos:pos + length].decode("utf-8", "replace")
            pos += length
        elif tag == 7:
            (name_index,) = struct.unpack_from(">H", data, pos)
            pos += 2
            classes[index] = name_index
        elif tag == 8:
            pos += 2
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            pos += 4
        elif tag in (5, 6):
            pos += 8
            index += 1
        elif tag in (16, 19, 20):
            pos += 2
        elif tag == 15:
            pos += 3
        else:
            raise ValueError("unknown constant pool tag %d" % tag)
        index += 1
    return pos, utf8, classes


def read_class(data):
    """Class shape + members.

    Returns ``(internal name, class access, super name, [interfaces], {(kind, name, descriptor): access})``
    with synthetic members dropped. The super/interfaces are needed by the class-shape dimension: a shim
    that declares the right members but the wrong ``extends``/``implements`` still fails at link time
    (``VerifyError`` on ``extends``, a lost ``catch`` on an exception superclass, ``instanceof`` falling
    through on a missing interface), and no member-level comparison can see that.
    """
    pos, utf8, classes = _constant_pool(data)
    (access, this_class, super_class, interface_count) = struct.unpack_from(">HHHH", data, pos)
    pos += 8
    interfaces = []
    for _ in range(interface_count):
        (index,) = struct.unpack_from(">H", data, pos)
        pos += 2
        interfaces.append(utf8[classes[index]])
    super_name = utf8[classes[super_class]] if super_class else ""

    def skip_attributes(at):
        (count,) = struct.unpack_from(">H", data, at)
        at += 2
        for _ in range(count):
            (length,) = struct.unpack_from(">I", data, at + 2)
            at += 6 + length
        return at

    members = {}
    (field_count,) = struct.unpack_from(">H", data, pos)
    pos += 2
    for _ in range(field_count):
        (flags, name_index, descriptor_index) = struct.unpack_from(">HHH", data, pos)
        pos += 6
        if not flags & ACC_SYNTHETIC:
            members[("F", utf8[name_index], utf8[descriptor_index])] = flags
        pos = skip_attributes(pos)
    (method_count,) = struct.unpack_from(">H", data, pos)
    pos += 2
    for _ in range(method_count):
        (flags, name_index, descriptor_index) = struct.unpack_from(">HHH", data, pos)
        pos += 6
        name = utf8[name_index]
        if not flags & (ACC_SYNTHETIC | ACC_BRIDGE) and name != "<clinit>":
            members[("M", name, utf8[descriptor_index])] = flags
        pos = skip_attributes(pos)
    return utf8[classes[this_class]], access, super_name, interfaces, members


def read_tiny(path):
    lines = Path(path).read_text(encoding="utf-8").splitlines()
    header = lines[0].split("\t")
    if header[0] != "tiny" or header[1] != "2":
        raise SystemExit("not a tiny v2 table: %s" % path)
    classes, methods, fields = {}, {}, {}
    owner = None
    for line in lines[1:]:
        if not line.strip():
            continue
        parts = (line[1:] if line.startswith("\t") else line).split("\t")
        if parts[0] == "c":
            owner = parts[1]
            classes[parts[1]] = parts[2]
        elif parts[0] == "m":
            methods[(owner, parts[2], parts[1])] = parts[3]
        elif parts[0] == "f":
            fields[(owner, parts[2], parts[1])] = parts[3]
        elif parts[0] != "p":
            raise SystemExit("unknown tiny row type %s in %s" % (parts[0], path))
    return classes, methods, fields


def project_descriptor(descriptor, class_map):
    out, index = [], 0
    while index < len(descriptor):
        char = descriptor[index]
        if char == "L":
            end = descriptor.index(";", index)
            name = descriptor[index + 1:end]
            out.append("L" + class_map.get(name, name) + ";")
            index = end + 1
        else:
            out.append(char)
            index += 1
    return "".join(out)


def render_type(descriptor):
    depth = 0
    while descriptor[0] == "[":
        depth += 1
        descriptor = descriptor[1:]
    if descriptor[0] == "L":
        text = descriptor[1:-1]
    else:
        text = {"V": "void", "Z": "boolean", "B": "byte", "C": "char", "S": "short",
                "I": "int", "J": "long", "F": "float", "D": "double"}[descriptor]
    return text + "[]" * depth


def render_declaration(kind, name, descriptor, flags):
    """Readable upstream declaration line, types in the intermediary namespace."""
    modifiers = ["public" if flags & ACC_PUBLIC else "protected"]
    for bit, label in ((ACC_STATIC, "static"), (ACC_FINAL, "final"), (ACC_ABSTRACT, "abstract")):
        if flags & bit:
            modifiers.append(label)
    if kind == "F":
        return "%s %s %s" % (" ".join(modifiers), render_type(descriptor), name)
    arguments = descriptor[1:descriptor.index(")")]
    result = descriptor[descriptor.index(")") + 1:]
    return "%s %s %s(%s)" % (" ".join(modifiers), render_type(result), name,
                             ",".join(render_type(arg) for arg in split_types(arguments)))


def split_types(text):
    parts, index = [], 0
    while index < len(text):
        start = index
        while text[index] == "[":
            index += 1
        if text[index] == "L":
            index = text.index(";", index) + 1
        else:
            index += 1
        parts.append(text[start:index])
    return parts


def read_marks(path):
    """Hand-maintained decisions (deferred/declared-gap/keep) applied on top of the generated table.

    Keeping them in a separate file is what makes the table regenerable: without it, a regeneration
    would wipe every human decision and the table would silently become "everything is fill" again.
    """
    if not path.exists():
        return {}, []
    marks, rules = {}, []
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        parts = line.split("	")
        if parts[0] == "RULE":
            if len(parts) != 8:
                raise SystemExit("RULE 行必须是 8 列（RULE/类前缀/处置/码/owner/判据/理由/guard）: %s" % line)
            _, prefix, disposition, code, thread, criterion, reason, guard = parts
            rules.append({"prefix": prefix, "disposition": disposition, "code": code, "owner": thread,
                          "criterion": criterion, "reason": reason, "guard": guard})
            continue
        if len(parts) != 8:
            raise SystemExit("marks 行必须是 8 列（class/member/descriptor/disposition/code/owner/判据/理由）: %s" % line)
        owner, member, descriptor, disposition, code, thread, criterion, reason = parts
        marks[(owner, member, descriptor)] = {"disposition": disposition, "code": code,
                                              "owner": thread, "criterion": criterion, "reason": reason}
    return marks, rules


DEFAULT_REFS = Path.home() / ".capy" / "work" / "corpus-scan"


REFERENCE_SOURCES = ("owner", "descriptor", "hierarchy")

DESCRIPTOR_KINDS = {"method-param", "method-return", "field-type"}

HIERARCHY_KINDS = {"super", "interface"}


def read_reference_surface(directory):
    """Reference surface: what the corpus actually links against, from three sources.

    The first version only matched (owner, member, descriptor) rows of `refs.*.tsv`, i.e. static owner
    references. That silently recorded 0 for every type that appears **only inside a signature** —
    `PlayMessages$SpawnEntity` was one: create's `PackageEntity#spawn` takes it as a parameter, so the
    class is genuinely needed while its own members are never referenced directly.

    So three sources are computed, and the strongest one wins per class:
      1. `owner`      — a member of the class is referenced (getstatic/new/checkcast/invoke*);
      2. `descriptor` — the class appears in a referenced member's descriptor (param/return/field type);
      3. `hierarchy`  — the class appears as a super class or interface of a mod class.
    """
    if not directory.is_dir():
        return {}, {}, "refs.refs=absent"
    member_refs = {}
    class_refs = {source: {} for source in REFERENCE_SOURCES}
    artifacts = 0
    digest = hashlib.sha256()
    for path in sorted(directory.glob("refs.*.tsv")):
        if path.name in ("refs.tsv",) or path.name.startswith("refs.nm") or path.name.startswith("refs.norm"):
            continue
        artifacts += 1
        digest.update(path.name.encode("utf-8"))
        digest.update(path.read_bytes())
        seen = set()
        for line in path.read_text(encoding="utf-8").splitlines():
            if not line.strip():
                continue
            parts = line.split("\t")
            if len(parts) < 4:
                continue
            key = (parts[0], parts[1], parts[2])
            if key not in seen:
                seen.add(key)
                member_refs[key] = member_refs.get(key, 0) + 1
    for path in sorted(directory.glob("classrefs.*.tsv")):
        if path.name.startswith("classrefs.raw"):
            continue
        digest.update(path.name.encode("utf-8"))
        digest.update(path.read_bytes())
        seen = set()
        for line in path.read_text(encoding="utf-8").splitlines():
            if not line.strip():
                continue
            parts = line.split("\t")
            if len(parts) != 3:
                continue
            owner, kind, artifact = parts
            if kind in DESCRIPTOR_KINDS:
                source = "descriptor"
            elif kind in HIERARCHY_KINDS:
                source = "hierarchy"
            else:
                source = "owner"
            key = (owner, artifact)
            if key in seen:
                continue
            seen.add(key)
            class_refs[source][owner] = class_refs[source].get(owner, 0) + 1
    return {"members": member_refs, "classes": class_refs}, artifacts, \
        "%d artifacts digest=%s" % (artifacts, digest.hexdigest()[:16])


def sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for block in iter(lambda: handle.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


MANIFEST = Path("tools/shim-surface/upstream-src.manifest")


def read_manifest(repo):
    """上游输入的**唯一清单**（坐标 + 相对路径 + sha256 + classes + source + url）。

    有它就不用再去 profile 里猜「哪条该有 jar」：清单本身就是契约。
    返回 None 表示这份仓里没有清单（旧行为：只按 profile 的 downloads.artifact 取）。
    """
    path = repo / MANIFEST
    if not path.is_file():
        return None
    rows = []
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#") or line.startswith("coordinate"):
            continue
        parts = line.split("	")
        if len(parts) < 4:
            continue
        rows.append((parts[0], parts[1], parts[2], int(parts[3])))
    return rows


def collect_upstream(repo, libraries, class_map, srg_methods, srg_fields):
    by_descriptor, by_name = defaultdict(set), defaultdict(set)
    for (_owner, name, descriptor), mapped in srg_methods.items():
        by_descriptor[(name, descriptor)].add(mapped)
        by_name[name].add(mapped)

    jars = []
    missing = []
    manifest = read_manifest(repo)
    if manifest is not None:
        # 清单优先：它把「该有哪些 jar」写死了，缺一件就是缺一件（记进 missing，不静默跳过）。
        for coordinate, relative, _sha, _classes in manifest:
            path = libraries / relative
            if path.exists():
                jars.append((coordinate, relative, path, coordinate.startswith("net.minecraftforge")))
            else:
                missing.append(coordinate)
    else:
        profile = json.loads((repo / PROFILE).read_text(encoding="utf-8"))
        for library in profile["libraries"]:
            artifact = library.get("downloads", {}).get("artifact") or {}
            if "path" not in artifact:
                continue
            path = libraries / artifact["path"]
            if path.exists():
                jars.append((library["name"], artifact["path"], path,
                             library["name"].startswith("net.minecraftforge")))
        fabric_api = Path.home() / ".capy" / "work" / FABRIC_API
        if fabric_api.exists():
            jars.append(("net.fabricmc:fabric-api:0.92.2+1.20.1", FABRIC_API, fabric_api, False))

    classes, source, original, member_original, unresolved = {}, {}, {}, {}, []
    shapes = {}
    for name, relative, path, project in jars:
        found = {}

        def scan(archive, allow_nested):
            for entry in archive.namelist():
                if entry.endswith(".class") and not entry.startswith("META-INF/") \
                        and not entry.endswith("module-info.class"):
                    internal = entry[:-6]
                    if internal.startswith(PREFIXES):
                        found[internal] = read_class(archive.read(entry))
                elif allow_nested and entry.startswith("META-INF/jars/") and entry.endswith(".jar"):
                    with zipfile.ZipFile(io.BytesIO(archive.read(entry))) as inner:
                        scan(inner, False)

        with zipfile.ZipFile(path) as archive:
            scan(archive, "fabric-api" in name)
        for owner, access, super_name, interfaces, members in found.values():
            owner_i = class_map.get(owner, owner) if project else owner
            project_name = (lambda name: class_map.get(name, name)) if project else (lambda name: name)
            shapes[owner_i] = {
                "access": access,
                "super": project_name(super_name) if super_name else "",
                "interfaces": sorted(project_name(name) for name in interfaces),
                "source": name,
            }
            projected = {}
            for (kind, member, descriptor), flags in members.items():
                descriptor_i = project_descriptor(descriptor, class_map) if project else descriptor
                if project and re.fullmatch(r"[mf]_\d+_", member):
                    if kind == "M" and (owner, member, descriptor) in srg_methods:
                        member_i = srg_methods[(owner, member, descriptor)]
                    elif kind == "F" and (owner, member) in srg_fields:
                        member_i = srg_fields[(owner, member)]
                    elif kind == "M" and len(by_descriptor[(member, descriptor)]) == 1:
                        member_i = next(iter(by_descriptor[(member, descriptor)]))
                    elif kind == "M" and len(by_name[member]) == 1:
                        member_i = next(iter(by_name[member]))
                    else:
                        unresolved.append((owner, kind, member, descriptor))
                        continue
                else:
                    member_i = member
                projected[(kind, member_i, descriptor_i)] = flags
                member_original[(owner_i, kind, member_i, descriptor_i)] = (member, descriptor)
            classes[owner_i] = projected
            source[owner_i] = name
            original[owner_i] = owner
    return classes, source, original, member_original, unresolved, jars, missing, shapes


def main(argv):
    repo = Path(argv[argv.index("--repo") + 1])
    # 库树是**外部输入**：此前没有 `--libraries` 时回落到 `D:/Minecraft/meta/libraries`，
    # 于是「上游输入在哪」变成「这台机器上碰巧有一棵」，别的机器上失败点看起来像上游件坏了。
    libraries = inputs.resolve(
        "1.20.1 库树根（上游 jar 按 profile 相对路径在这棵树里找）",
        "用 --libraries 指过去，或导出 UNIMUTE_MC_LIBRARIES=<库树根>；"
        "或用 scripts/fetch-mojang-inputs.sh 生成 build/mojang-inputs/libraries",
        explicit=argv[argv.index("--libraries") + 1] if "--libraries" in argv else None,
        env="UNIMUTE_MC_LIBRARIES", repo_local="build/mojang-inputs/libraries", repo_root=repo)
    # 输出根：默认写仓库 libs/（基线维护者的动作）；--out-dir 让「只想看数」的跑不碰仓库。
    out_root = Path(argv[argv.index("--out-dir") + 1]) if "--out-dir" in argv else repo / "libs"
    (out_root / "shim-surface").mkdir(parents=True, exist_ok=True)

    class_map, _methods, _fields = read_tiny(repo / MOJMAP_INTERMEDIARY)
    _c, srg_methods, srg_fields = read_tiny(repo / SRG_INTERMEDIARY)
    (upstream, source, upstream_owner, member_original, unresolved, jars, missing,
     upstream_shapes) = collect_upstream(repo, libraries, class_map, srg_methods, srg_fields)
    if missing:
        print("MISSING_UPSTREAM_JARS n=%d" % len(missing))
        for coordinate in missing:
            print("  missing-upstream jar=%s" % coordinate)
    manifest_path = repo / MANIFEST
    manifest_sha = sha256(manifest_path) if manifest_path.is_file() else "none"
    incomplete = ("上游输入缺 %d 件：%s" % (len(missing), ", ".join(missing))) if missing else ""
    if unresolved:
        print("unresolved SRG member names: %d (not compared, listed below)" % len(unresolved))
        for row in sorted(unresolved)[:20]:
            print("  ", row)

    rows = ["# upstream shim surface baseline; generated by tools/shim-surface/shim-surface.py",
            "# columns: kind\tclass\tmember.kind\tmember\tdescriptor\taccess\tupstream.class"
            "\tmember.upstream\tdescriptor.upstream\tsource.jar",
            "# class/member/descriptor are intermediary; *.upstream are the mojmap/SRG spellings the jar ships",
            "# access is asm opcodes in decimal; only public/protected members are listed"]
    for owner in sorted(upstream):
        upstream_class = upstream_owner[owner]
        rows.append("CLASS\t%s\t\t\t\t0\t%s\t\t\t%s" % (owner, upstream_class, source[owner]))
        for (kind, member, descriptor), flags in sorted(upstream[owner].items()):
            if flags & (ACC_PUBLIC | ACC_PROTECTED):
                member_up, descriptor_up = member_original[(owner, kind, member, descriptor)]
                rows.append("MEMBER\t%s\t%s\t%s\t%s\t%d\t%s\t%s\t%s\t%s"
                            % (owner, kind, member, descriptor, flags, upstream_class,
                               member_up, descriptor_up, source[owner]))
    body = "\n".join(rows) + "\n"
    digest = hashlib.sha256(body.encode("utf-8")).hexdigest()
    stem = "shim-upstream-surface-%s" % digest[:8]
    (out_root / (stem + ".tsv.gz")).write_bytes(gzip.compress(body.encode("utf-8"), mtime=0))

    properties = [
        "# provenance of the shim surface baseline; every consumer checks these numbers",
        "surface=%s.tsv.gz" % stem,
        "surface.sha256=%s" % digest,
        "format=tsv.gz",
        "surface.bytes=%d" % len(body.encode("utf-8")),
        "columns=kind,class,member.kind,member,descriptor,access,upstream.class,member.upstream,"
        "descriptor.upstream,source.jar",
        "access.encoding=asm-opcodes-decimal",
        "members.visibility=public,protected",
        "synthetic.members=excluded",
        "generator=tools/shim-surface/shim-surface.py",
        "generator.sha256=%s" % sha256(Path(__file__)),
        "namespace=intermediary",
        "profile=%s" % PROFILE,
        "profile.sha256=%s" % sha256(repo / PROFILE),
        "mappings.class=%s" % Path(MOJMAP_INTERMEDIARY).name,
        "mappings.class.sha256=%s" % sha256(repo / MOJMAP_INTERMEDIARY),
        "mappings.member=%s" % Path(SRG_INTERMEDIARY).name,
        "mappings.member.sha256=%s" % sha256(repo / SRG_INTERMEDIARY),
        "upstream_manifest=%s" % manifest_sha,
        "missing-jar=%d" % len(missing),
    ]
    for coordinate in missing:
        properties.append("missing.jar.%s=%s" % (coordinate, "清单里有、库根下不存在（上游输入缺件）"))
    for name, relative, path, _project in jars:
        members = sum(1 for owner in upstream if source[owner] == name)
        if members:
            properties.append("jar.%s=%s sha256=%s classes=%d" % (name, relative, sha256(path), members))
    properties.append("classes=%d" % len(upstream))
    properties.append("members=%d" % sum(1 for owner in upstream for (kind, member, descriptor), flags
                                         in upstream[owner].items() if flags & (ACC_PUBLIC | ACC_PROTECTED)))
    properties.append("srg.unresolved=%d" % len(unresolved))
    (out_root / (stem + ".properties")).write_text("\n".join(properties) + "\n", encoding="utf-8", newline="\n")

    print("baseline: %s  classes=%d members=%d"
          % (stem, len(upstream), int(properties[-2].split("=")[1])))

    flag = "--classes-from" if "--classes-from" in argv else ("--classes" if "--classes" in argv else None)
    if flag is None:
        return
    classes_dir = Path(argv[argv.index(flag) + 1])
    artifact_root = classes_dir / "build" / "classes" / "java" / "main"
    if artifact_root.is_dir():
        classes_dir = artifact_root
    ours, our_shapes = {}, {}
    for path in sorted(classes_dir.rglob("*.class")):
        internal = path.relative_to(classes_dir).as_posix()[:-6]
        if not internal.startswith(OUR_PREFIXES):
            continue
        name, access, super_name, interfaces, members = read_class(path.read_bytes())
        ours[name] = members
        our_shapes[name] = {"access": access, "super": super_name, "interfaces": sorted(interfaces)}

    def visible(members):
        return {key for key, flags in members.items() if flags & (ACC_PUBLIC | ACC_PROTECTED)}

    refs, _artifacts, refs_source = read_reference_surface(
        Path(argv[argv.index("--refs") + 1]) if "--refs" in argv else DEFAULT_REFS)
    marks, rules = read_marks(repo / "libs" / "shim-surface" / "shim-surface-marks.tsv")
    unjudged = []

    tree_sha = argv[argv.index("--tree-sha") + 1] if "--tree-sha" in argv else "unknown"
    main_sha = argv[argv.index("--main-sha") + 1] if "--main-sha" in argv else "unknown"
    header = [
        "# shim surface gap table; regenerated by tools/shim-surface/shim-surface.py --classes <dir>",
        "# generated from tree %s (main %s): a conclusion without these two shas cannot be re-evaluated"
        % (tree_sha, main_sha),
        "# columns: kind\tclass\tclass.upstream\tmember\tdescriptor\tupstream_decl\trefs\trefs_source\t"
        "disposition\tcode\towner\tcriterion\treason",
        "# disposition: fill (open work queue, ratcheted) | deferred (owner thread) | declared-gap (code+reason)"
        " | keep (extra member we need) | absent-class (upstream type we do not provide)"
        " | own-class (our own class, not an upstream type)",
        "# refs: artifacts in the 1.20.1 corpus that reach this member (" + refs_source + ")",
        "# refs_source: owner (a member is referenced) | descriptor (the type appears in a referenced"
        " signature) | hierarchy (super/interface) | - (no evidence)",
        "# every fill/deferred row must carry owner + criterion + reason; owner=unassigned is counted in the report",
        "# member/descriptor are intermediary; class.upstream/member.upstream are the spellings the jar ships",
    ]
    header = [line.replace("TAB", "\t") for line in header]
    table = list(header)
    counts = Counter()
    marks_used = []
    missing_rows, extra_rows = [], []

    def refs_of(owner, kind, member, descriptor):
        """(count, source) for a member: member-level hit first, then descriptor, then hierarchy."""
        upstream_owner_name = upstream_owner.get(owner, owner)
        upstream_name = member_original.get((owner, kind, member, descriptor), (member, descriptor))
        for key in ((owner, member, descriptor), (upstream_owner_name, upstream_name[0], upstream_name[1])):
            hit = refs["members"].get(key, 0)
            if hit:
                return hit, "owner"
        for source in ("descriptor", "hierarchy"):
            for name in (owner, upstream_owner_name):
                hit = refs["classes"][source].get(name, 0)
                if hit:
                    return hit, source
        return 0, "-"

    def row(kind, owner, upstream_class, member, descriptor, declaration, disposition, code, reason,
            criterion=""):
        """One table row. Exact marks win, then guarded RULEs, then the caller's defaults.

        A RULE whose disposition is ``fill`` does not change the disposition: it only assigns the
        owner/criterion/reason, which is how the per-package dispatch is expressed without rewriting
        1600 lines by hand.
        """
        count, count_source = refs_of(owner, "M", member, descriptor) if kind == "MEMBER" else (0, "-")
        chosen = marks.get((owner, member, descriptor))
        if chosen is None:
            for rule in rules:
                guards = [g for g in rule["guard"].split(",") if g]
                if not owner.startswith(rule["prefix"]):
                    continue
                # 守卫必须先说清它管哪一栏的行：没有 kind 守卫的规则不许落到类行上，
                # 否则「按包派 owner」会把 absent-class 的类行也改成 deferred（真踩过）。
                is_member_row = kind == "MEMBER"
                if "member" in guards and not is_member_row:
                    continue
                if "missing" in guards and (not is_member_row or declaration == ""):
                    continue
                if "extra" in guards and (not is_member_row or declaration != ""):
                    continue
                if "refs=0" in guards and count != 0:
                    continue
                chosen = rule
                break
        if chosen is not None:
            marks_used.append((owner, member, descriptor))
            if chosen["disposition"] == "fill":
                disposition = "fill" if disposition == "fill" else disposition
                code = code
            else:
                disposition = chosen["disposition"]
                code = chosen["code"] if chosen["code"] and chosen["code"] != "-" else code
            owner_thread = chosen["owner"]
            criterion = chosen["criterion"] or criterion
            reason = chosen["reason"] or reason
            return "	".join([kind, owner, upstream_class, member, descriptor, declaration, str(count),
                              count_source, disposition, code, owner_thread, criterion, reason])
        return "	".join([kind, owner, upstream_class, member, descriptor, declaration, str(count),
                          count_source, disposition, code, "unassigned", criterion,
                          reason or "未分派：等主导者按 libs/shim-surface/shim-surface-priority.tsv 的顺序派活"])

    for name in sorted(ours):
        mem = ours[name]
        upstream_class = upstream_owner.get(name, "")
        if name not in upstream:
            if missing:
                # 输入不全时，「我们自己的类」与「基线没给这个类」必须区分得开：
                # 四个处置状态只有 absent-class / own-class / declared-gap / deferred / fill 这一组（闸门只认这些）；
                # 「上游输入不全、先不判」记 deferred + marks=UPSTREAM_INPUT_INCOMPLETE，并把缺的坐标列全。
                # 类级行的处置词只有 absent-class / own-class / declared-gap（闸门钉死的），没有「先不判」这一档。
                # 所以输入不全时**不往表里写这一行**——写任何一档都是在替它下结论。
                # 但也不能静默：记进 unjudged 清单，末尾单独打出来，谁读表谁看得见「这一类没判」。
                unjudged.append((name, incomplete))
                counts["undetermined"] += 1
            else:
                table.append(row("CLASS", name, "", "", "", "", "own-class", "CLASS_NOT_UPSTREAM",
                                 "上游基线的 jar 里没有这个类：要么是我们自己的实现助手，要么基线的 jar 不全",
                                 "无需动作：自有类；若它其实是上游类型，先补基线 jar"))
                counts["own-class"] += 1
            continue
        up = upstream[name]
        uvis, ovis = visible(up), visible(mem)
        for key in sorted(uvis - ovis):
            kind, member, descriptor = key
            missing_rows.append(row("MEMBER", name, upstream_class, member, descriptor,
                                    render_declaration(kind, member, descriptor, up[key]),
                                    "fill", "SHIM_MEMBER_ABSENT", "",
                                    "补上这条成员（或按码登记不做）之后删掉本行"))
            table.append(missing_rows[-1])
            counts["missing"] += 1
        for key in sorted(ovis - uvis):
            kind, member, descriptor = key
            siblings = [k for k in up if k[1] == member]
            if siblings:
                extra_rows.append(row("MEMBER", name, upstream_class, member, descriptor, "", "fill",
                                      "SHIM_MEMBER_EXTRA",
                                      "与上游同名但描述符不同（上游 %s）：修上游那条签名时把这条一起改掉，"
                                      "两个形制并存时模组的调用会落在没有的那一条上" % siblings[0][2],
                                      "改签名（不是新开一条）：与上游那条二选一"))
            elif member == "<init>":
                extra_rows.append(row("MEMBER", name, upstream_class, member, descriptor, "", "intentional",
                                      "SHIM_MEMBER_INTENTIONAL",
                                      "上游该类没有这个构造器；我们的实现/工具类需要它，模组按上游形制链接，不会 new 到这条",
                                      "无需动作：保留并写清理由（见 libs/shim-surface/shim-surface-extra.tsv）"))
            else:
                extra_rows.append(row("MEMBER", name, upstream_class, member, descriptor, "", "intentional",
                                      "SHIM_MEMBER_INTENTIONAL",
                                      "上游没有这个成员；我们把内部状态暴露成访问器供自己的实现读，"
                                      "模组按上游形制链接，不会调用到它",
                                      "无需动作：保留并写清理由（见 libs/shim-surface/shim-surface-extra.tsv）"))
            table.append(extra_rows[-1])
            counts["extra"] += 1
    for name in sorted(upstream):
        if name in ours:
            continue
        table.append(row("CLASS", name, upstream_owner[name], "", "", "", "absent-class",
                         "SHIM_CLASS_NOT_PROVIDED",
                         "上游有该类型、我们没有：模组链接到它会 NoClassDefFoundError",
                         "下一轮「按包补垫片类」单独处理，本表只登记"))
        counts["absent-class"] += 1
    (out_root / "shim-surface" / "shim-surface-gaps.tsv").write_text(
        chr(10).join(table) + chr(10), encoding="utf-8", newline=chr(10))

    # ---------------------------------------------------------------- 类形状这一维
    #
    # 成员面比不出这一维：`extends`/`implements`/`final`/`abstract` 位错了，成员一条不缺也会在链接期炸
    # （模组 `extends` 我们的 final 类 → VerifyError；上游异常父类不同 → 模组 `catch` 抓不到；
    # 上游接口没声明 → 模组 `instanceof`/强转落空）。所以单独出一张表。
    #
    # 为什么不并进 `shim-surface-gaps.tsv`：那张表的读口
    # （`src/test/java/dev/unimute/host/ShimSurfaceGapTable.java`）只认 kind=MEMBER/CLASS，且类级行必须
    # 对得上 absent-class/own-class 差异；多一个 kind 会被它判成「过期行」。并表要读口一起改。
    shape_rows = []
    shape_counts = Counter()
    for name in sorted(set(upstream_shapes) & set(our_shapes)):
        up, mine = upstream_shapes[name], our_shapes[name]
        upstream_class = upstream_owner.get(name, name)
        class_refs = 0
        for candidate in (name, upstream_class):
            for source_kind in REFERENCE_SOURCES:
                class_refs = max(class_refs, refs["classes"][source_kind].get(candidate, 0))

        def add(aspect, ours_text, upstream_text, disposition, code, reason):
            shape_rows.append(chr(9).join([
                "CLASS-SHAPE", name, upstream_class, aspect, ours_text, upstream_text,
                str(class_refs), "owner" if class_refs else "-", disposition, code,
                "unassigned", "与上游声明对齐后删掉本行", reason]))
            shape_counts[disposition] += 1

        up_interface = bool(up["access"] & ACC_INTERFACE)
        our_interface = bool(mine["access"] & ACC_INTERFACE)
        if up_interface != our_interface:
            add("interface", "interface" if our_interface else "class",
                "interface" if up_interface else "class", "fill", "SHIM_CLASS_SHAPE_KIND",
                "上游是接口/类，我们写反了：模组的 implements/extends 与强转全落空")
        if up["access"] & ACC_FINAL and not mine["access"] & ACC_FINAL:
            add("final", "not final", "final", "intentional", "SHIM_CLASS_SHAPE_LOOSER",
                "上游 final、我们不是：更宽，模组不会因此失败，只记录形态差异")
        if not up["access"] & ACC_FINAL and mine["access"] & ACC_FINAL:
            add("final", "final", "not final", "fill", "SHIM_CLASS_SHAPE_STRICTER",
                "我们 final、上游不是：模组 `extends` 这个类会 VerifyError")
        if up["access"] & ACC_ABSTRACT and not mine["access"] & ACC_ABSTRACT and not up_interface:
            add("abstract", "not abstract", "abstract", "intentional", "SHIM_CLASS_SHAPE_LOOSER",
                "上游 abstract、我们具体：更宽，模组 new 到的是我们的实现而不是编译失败")
        if not up["access"] & ACC_ABSTRACT and mine["access"] & ACC_ABSTRACT and not our_interface:
            add("abstract", "abstract", "not abstract", "fill", "SHIM_CLASS_SHAPE_STRICTER",
                "我们 abstract、上游不是：模组 new 这个类会 InstantiationError")
        if up["super"] and up["super"] != mine["super"]:
            add("super", mine["super"].replace("/", ".") or "-", up["super"].replace("/", "."),
                "fill", "SHIM_CLASS_SUPER_DIFFERS",
                "父类与上游不同：模组按上游父类型 catch/判型会落空，父类自带的方法在我们这里也不存在")
        upstream_interfaces = set(up["interfaces"])
        our_interfaces = set(mine["interfaces"])
        for interface in sorted(upstream_interfaces - our_interfaces):
            add("implements", "not implemented", interface.replace("/", "."), "fill",
                "SHIM_CLASS_INTERFACE_ABSENT",
                "上游该接口我们没声明：模组 instanceof/强转会落空，按接口注册的实现也拿不到")
        for interface in sorted(our_interfaces - upstream_interfaces):
            add("implements+", interface.replace("/", "."), "not implemented", "intentional",
                "SHIM_CLASS_INTERFACE_EXTRA",
                "我们多声明的接口：更宽，模组不会因此失败，只记录形态差异")
    shape_table = [
        "# class-shape gap table; produced by tools/shim-surface/shim-surface.py --classes <dir>",
        "# 为什么单独一张表：成员面比不出 extends/implements/final/abstract，而这一维错了会在链接期炸",
        "# (VerifyError / InstantiationError / catch 落空 / instanceof 落空)。并进 shim-surface-gaps.tsv",
        "# 需要读口 ShimSurfaceGapTable 认识新的 kind，本表先独立产出（见 docs/gaps/INDEX.md）。",
        "# columns: kind" + chr(9) + "class" + chr(9) + "class.upstream" + chr(9) + "aspect" + chr(9)
        + "ours" + chr(9) + "upstream" + chr(9) + "refs" + chr(9) + "refs_source" + chr(9)
        + "disposition" + chr(9) + "code" + chr(9) + "owner" + chr(9) + "criterion" + chr(9) + "reason",
        "# disposition: fill (工作队列：我们比上游严 / 上游接口缺 / 父类不同) | intentional (我们更宽，仅记录)",
        "# refs: 45 件 1.20.1 语料里出现过这个类的制品数（owner/descriptor/hierarchy 取最强一档）",
    ] + shape_rows
    (out_root / "shim-surface" / "shim-surface-shapes.tsv").write_text(
        chr(10).join(shape_table) + chr(10), encoding="utf-8", newline=chr(10))

    lines = [line.split("\t") for line in table if line and not line.startswith("#")]
    missing = [line.split(chr(9)) for line in missing_rows]
    extra = [line.split(chr(9)) for line in extra_rows]
    open_missing = [r for r in missing if r[8] == "fill"]
    open_extra = [r for r in extra if r[8] == "fill"]
    referenced = [r for r in missing if int(r[6]) > 0]
    unassigned = [r for r in missing + extra if r[8] == "fill" and r[10] == "unassigned"]

    baseline_lines = [
        "# ratchet baseline for the shim surface gate (libs/shim-surface/shim-surface-gaps.tsv)",
        "# generated from tree %s (main %s): a conclusion without these two shas cannot be re-evaluated"
        % (tree_sha, main_sha),
        "# the gate only blocks growth: above these numbers is a new gap, below them is a stale baseline"
        " the gate names out loud",
        "# update this file in the same commit that changes the table",
        "missing.total=%d" % len(missing),
        "missing.open=%d" % len(open_missing),
        "extra.total=%d" % len(extra),
        "extra.open=%d" % len(open_extra),
        "",
        "# per-owner missing counts: aggregate numbers say a gap closed, these say which owner closed it",
        "# owner.missing.total.<thread> counts every missing row of that owner, open only the fill ones",
    ]
    owner_total = Counter(r[10] for r in missing)
    owner_open = Counter(r[10] for r in open_missing)
    for owner in sorted(owner_total):
        baseline_lines.append("owner.missing.total.%s=%d" % (owner, owner_total[owner]))
        baseline_lines.append("owner.missing.open.%s=%d" % (owner, owner_open[owner]))
    (out_root / "shim-surface" / "shim-surface-fill-baseline.txt").write_text(
        "\n".join(baseline_lines) + "\n", encoding="utf-8", newline="\n")

    extra_table = ["# extra surface members: we expose them, upstream does not (assembled by package)",
                   "# columns: package	class	class.upstream	member	descriptor	refs	disposition"
                   "	code	owner	criterion	reason"]
    by_package = Counter()
    # 先按引用面降序：被语料引用过的那几条会真的炸，零引用的跟着包走
    for entry in sorted(extra, key=lambda r: (-int(r[6]), r[8], r[1], r[3], r[4])):
        parts = entry[1].split("/")
        package = "/".join(parts[:-1])
        by_package[package] += 1
        extra_table.append("\t".join([package, entry[1], entry[2], entry[3], entry[4],
                                      entry[6], entry[9], entry[10], entry[7]]))
    (out_root / "shim-surface" / "shim-surface-extra.tsv").write_text(
        "\n".join(extra_table) + "\n", encoding="utf-8", newline="\n")

    package_gaps = Counter()
    package_refs = Counter()
    for entry in missing:
        parts = entry[1].split("/")
        package = "/".join(parts[:3]) if len(parts) > 3 else entry[1]
        package_gaps[package] += 1
        package_refs[package] += int(entry[6])
    priority = ["# dispatch order: reference surface x gap count, not package size",
                "# columns: rank\tpackage\tgaps\treferences\tgaps.times.references"]
    ranked = sorted(package_gaps, key=lambda pkg: (-(package_refs[pkg] * package_gaps[pkg]),
                                                   -package_refs[pkg], -package_gaps[pkg], pkg))
    for index, pkg in enumerate(ranked, start=1):
        priority.append("%d\t%s\t%d\t%d\t%d" % (index, pkg, package_gaps[pkg], package_refs[pkg],
                                                package_gaps[pkg] * package_refs[pkg]))
    top_members = sorted(missing, key=lambda r: (-int(r[6]), r[1], r[3], r[4]))[:20]
    conflicts = [r for r in extra if r[8] == "fill"]
    priority.append("# signature conflicts (same name, different descriptor): fix by reference surface first,"
                    " never keep two shapes")
    priority.append("# columns: rank	class	member	descriptor	refs	owner")
    for index, entry in enumerate(sorted(conflicts, key=lambda r: (-int(r[6]), r[1], r[3])), start=1):
        priority.append("%d	%s	%s	%s	%s	%s" % (index, entry[1], entry[3], entry[4], entry[6], entry[9]))
    priority.append("# top 20 individual members by reference count (the next parallel batch)")
    priority.append("# columns: rank\tclass\tclass.upstream\tmember\tdescriptor\trefs\trefs_source")
    for index, entry in enumerate(top_members, start=1):
        priority.append("%d\t%s\t%s\t%s\t%s\t%s\t%s"
                        % (index, entry[1], entry[2], entry[3], entry[4], entry[6], entry[7]))
    (out_root / "shim-surface" / "shim-surface-priority.tsv").write_text(
        "\n".join(priority) + "\n", encoding="utf-8", newline="\n")

    # unjudged 清单（输入不全、上游有没有判不了的「我们的类」）：一行一个内部名、排序、无则空文件。
    # 闸门读同一份做豁免；只在 upstream 缺 jar（provenance missing-jar>0）时才允许非空——完整输入下它必须是空的。
    unjudged_names = sorted({name for name, _ in unjudged})
    (out_root / "shim-surface" / "unjudged-classes.txt").write_text(
        ("\n".join(unjudged_names) + "\n") if unjudged_names else "", encoding="utf-8", newline="\n")
    assert len(unjudged_names) == len(unjudged), (
        "unjudged 清单去重后条数与 unjudged 不一致：%d vs %d" % (len(unjudged_names), len(unjudged)))

    print("gap table: missing=%d (open %d) extra=%d (open %d) absent-class=%d own-class=%d "
          "undetermined=%d marks=%d unjudged_classes=%d"
          % (len(missing), len(open_missing), len(extra), len(open_extra),
             counts["absent-class"], counts["own-class"], counts["undetermined"], len(marks), len(unjudged)))
    if missing:
        print("SHIM_UPSTREAM_INCOMPLETE missing-jar=%d（own-class 已全部降级为 undetermined；先补上游输入）"
              % len(missing))
    print("shim.surface missing=%d referenced=%d extra=%d gaps=%d unassigned=%d"
          % (len(missing), len(referenced), len(extra), len(open_missing), len(unassigned)))
    print("reference surface: %s" % refs_source)
    print("refs by source: %s" % {src: sum(1 for r in missing if r[7] == src) for src in REFERENCE_SOURCES})
    print("rules applied: %d / %d" % (len(marks_used), len(marks) + len(rules)))
    print("unassigned open rows: %d" % len(unassigned))
    print("shim.surface.shape=%d open=%d looser=%d table=%s"
          % (len(shape_rows), shape_counts.get("fill", 0), shape_counts.get("intentional", 0),
             "shim-surface-shapes.tsv"))
    unused = sorted(set(marks) - set(marks_used))
    if unused:
        print("unused marks (the difference they name no longer exists — delete them): %d" % len(unused))
        for entry in unused[:20]:
            print("  ", entry)


try:
    main(sys.argv)
except inputs.MissingInput as failure:
    print(str(failure), file=sys.stderr)
    sys.exit(2)
