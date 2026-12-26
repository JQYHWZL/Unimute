#!/usr/bin/env python3
"""接口签名债检查与 abstract 接口方法签名补齐（JVMS §5.4.3.4 / §6.5.invokeinterface 判据）。

为什么这是「编译不报错、加载模组也不报错，跑起来才炸」的隐蔽问题：
模组按上游 jar 编译时，接口 `I` 有方法 `m`。模组类 `M implements I` 自己写了 `m` 的实现。
在我方加载器里，我方接口 `I` 若连 `m` 的方法声明都没有：
  - 类加载期 JVM 不检查 `M` 是否实现了 `I` 的全部方法 → **类加载通过**；
  - 一旦任何代码通过**接口类型引用**执行 `i.m(...)`（字节码 `invokeinterface I.m`），JVM 第一步是在
    被引用的接口 `I`（及其父接口闭包，含 `java/lang/Object` public 方法兜底）里解析 `m` 的符号引用——
    找不到声明时直接抛 **`NoSuchMethodError`**，**根本走不到 `M` 里明明已经写好的 `m` 方法体**。

为什么补齐「上游 abstract 实例方法签名」不是空壳：
Java 接口的 abstract 方法声明本来就只有签名、没有方法体（契约由模组实现方实现）。把上游有、我方接口
闭包里没有的 `abstract` 方法签名补回接口，恢复的是接口契约本身，没有任何 `return null/false/0` 假实现。
上游的 **`default`** 方法与 **`static`** 方法**不在自动补齐范围**（default 需要真实默认行为，只补 abstract
签名会在模组未覆写时引发 `AbstractMethodError`；static 必须有方法体），它们单独写进报告清单交专项处理。

## 自动补齐（`--write`）的 5 条安全护栏
1. 只写**非冻结**文件（合并 `contracts/frozen-files.json` 内所有列表字段），冻结文件里的缺口只报告不改；
2. 只写**顶层接口**源文件（`src/main/java/<internal>.java` 直接对应且 `internal` 不含 `$`）；
3. 只补上游 **`abstract` 非 static 实例方法**，类型全部用全限定名（含 `net.minecraft.class_xxx` intermediary），
   参数用 `p0, p1...`，不新增 import、不改 package、不改现有任何方法体；
4. 签名里引用的每个类必须在视图 jar / 我方 classes / `libs/*.jar` / JDK 中存在且为 `public`（同包除外），否则跳过单列；
5. 源码里若已有「同名且参数个数相同但描述符不同」的方法声明（可能触发 javac `name clash`），保守跳过单列。

## 用法

    # 只检查报告（输出 TSV + stdout 汇总，不改任何文件）
    python3 tools/shim-surface/interface-signature-debt.py --repo . \
        --libraries ~/.capy/work/shim-libs \
        --our-classes build/classes/java/main --our-classes build/classes/java/neoforge1211 \
        --out build/interface-signature-debt.tsv

    # 自动补齐非冻结顶层接口的 abstract 签名（建议先 git 提交或备份，本仓库工作流用 git diff 审查）
    python3 tools/shim-surface/interface-signature-debt.py --repo . \
        --libraries ~/.capy/work/shim-libs \
        --our-classes build/classes/java/main --our-classes build/classes/java/neoforge1211 \
        --write --out build/interface-signature-debt.tsv

    python3 tools/shim-surface/interface-signature-debt.py --self-test
"""

from __future__ import annotations

import argparse
import collections
import importlib.util
import io
import json
import re
import struct
import sys
import zipfile
from pathlib import Path

ACC_PUBLIC = 0x0001
ACC_PRIVATE = 0x0002
ACC_STATIC = 0x0008
ACC_INTERFACE = 0x0200
ACC_ABSTRACT = 0x0400
ACC_SYNTHETIC = 0x1000
ACC_BRIDGE = 0x0040

REPO_DEFAULT = Path(__file__).resolve().parents[2]


def load_family_sweep(repo: Path):
    spec = importlib.util.spec_from_file_location("family_sweep", repo / "tools/shim-surface/family-sweep.py")
    assert spec and spec.loader
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


# java/lang/Object 的 public 实例方法兜底（JVMS §5.4.3.4：接口方法解析包含 Object 的 public 实例方法）
OBJECT_PUBLIC_METHODS = {
    ("toString", "()Ljava/lang/String;"),
    ("hashCode", "()I"),
    ("equals", "(Ljava/lang/Object;)Z"),
    ("getClass", "()Ljava/lang/Class;"),
    ("notify", "()V"),
    ("notifyAll", "()V"),
    ("wait", "()V"),
    ("wait", "(J)V"),
    ("wait", "(JI)V"),
}


def interface_method_closure(owner: str, all_classes: dict, _seen: set[str] | None = None) -> dict[tuple[str, str], tuple[int, str]]:
    """返回沿父接口闭包收集到的 {(name, desc): (modifier_flags, declaring_owner)}。只放非 static、非 private 方法。
    接口的 private 方法不能被外部用 invokeinterface Owner.m 调用（如上游 Forge 的 private self()），不属于模组可见签名债。"""
    seen = _seen if _seen is not None else set()
    if owner in seen:
        return {}
    seen.add(owner)
    info = all_classes.get(owner)
    if info is None:
        return {}
    _access, _super, interfaces, members = info
    out: dict[tuple[str, str], tuple[int, str]] = {}
    for (kind, name, desc), flags in members.items():
        if kind != "M" or name.startswith("<") or (flags & (ACC_PRIVATE | ACC_STATIC | ACC_SYNTHETIC | ACC_BRIDGE)):
            continue
        out[(name, desc)] = (flags, owner)
    # 父接口往递归：子接口自身声明优先
    for parent in interfaces:
        for k, v in interface_method_closure(parent, all_classes, seen).items():
            out.setdefault(k, v)
    return out


def effective_interface_methods(owner: str, all_classes: dict) -> dict[tuple[str, str], tuple[int, str]]:
    """上游对外可被 `invokeinterface Owner.m` 解析到的全部非 static 方法（含父接口继承），外加 Object 兜底。"""
    result = dict(interface_method_closure(owner, all_classes))
    for k in OBJECT_PUBLIC_METHODS:
        result.setdefault(k, (ACC_PUBLIC, "java/lang/Object"))
    return result


def type_internal_names(descriptor: str) -> list[str]:
    return re.findall(r"L([^;]+);", descriptor)


def java_type_from_descriptor(desc: str, pos: int) -> tuple[str, int]:
    tag = desc[pos]
    prim = {
        "V": "void", "Z": "boolean", "B": "byte", "C": "char", "S": "short",
        "I": "int", "J": "long", "F": "float", "D": "double",
    }
    if tag in prim:
        return prim[tag], pos + 1
    if tag == "L":
        end = desc.index(";", pos)
        # Java 源码声明中嵌套类分隔符是 "."（规范名），不是字节码二进制名里的 "$"：直接写 "$" 会导致 javac 报找不到符号
        name = desc[pos + 1:end].replace("/", ".").replace("$", ".")
        return name, end + 1
    if tag == "[":
        elem, nxt = java_type_from_descriptor(desc, pos + 1)
        return elem + "[]", nxt
    raise ValueError(f"bad descriptor at {pos}: {desc!r}")


def method_decl_java(name: str, desc: str) -> str:
    close = desc.index(")")
    params_desc = desc[1:close]
    ret_desc = desc[close + 1:]
    ret_java, _ = java_type_from_descriptor(ret_desc, 0)
    params: list[str] = []
    pos = 0
    while pos < len(params_desc):
        jt, nxt = java_type_from_descriptor(params_desc, pos)
        params.append(f"{jt} p{len(params)}")
        pos = nxt
    return f"{ret_java} {name}({', '.join(params)});"


def collect_ours(classes_dirs: list[Path], helper) -> dict[str, tuple[int, str, list[str], dict]]:
    out: dict[str, tuple[int, str, list[str], dict]] = {}
    for d in classes_dirs:
        if not d.is_dir():
            continue
        for p in sorted(d.rglob("*.class")):
            internal_rel = p.relative_to(d).as_posix()[:-6]
            if internal_rel == "module-info" or internal_rel.endswith("package-info"):
                continue
            try:
                owner, access, super_name, interfaces, members = helper.read_class(p.read_bytes())
            except Exception:
                continue
            out[owner] = (access, super_name, interfaces, members)
    return out


def collect_upstream(repo: Path, libraries: Path, helper, fs) -> tuple[dict, dict, list[str]]:
    """收集上游接口（含 super/interfaces 闭包信息与映射后的成员），返回 (classes_map, meta, missing_jar_notes)。"""
    moj_tiny = repo / fs.MOJMAP_INTERMEDIARY
    srg_tiny = repo / fs.SRG_INTERMEDIARY
    class_map = helper.read_tiny(moj_tiny)[0]
    srg_raw = helper.read_tiny(srg_tiny)
    srg_methods = {(o, n, d): m for (o, n, d), m in srg_raw[1].items()}
    manifest = fs.read_manifest(repo)

    all_classes: dict = {}
    meta: dict[str, tuple[str, str]] = {}
    notes: list[str] = []

    targets = {
        "net/fabricmc/": fs.FAMILY_JARS["net/fabricmc/"],
        "net/minecraftforge/": fs.FAMILY_JARS["net/minecraftforge/"],
        "org/spongepowered/": fs.FAMILY_JARS["org/spongepowered/"],
    }

    for prefix, spec in targets.items():
        coordinates = fs.family_jars(spec, manifest)
        for coordinate in coordinates:
            # resolve_jar 在 relative 非 libs/ 开头时检查 libraries / relative
            path, actual_sha, expected_sha = fs.resolve_jar(coordinate, repo, libraries, Path.home() / ".capy" / "work")
            if path is None or not Path(path).is_file():
                # 兜底：在 libraries（maven 布局）下直接找同名 jar
                base = Path(manifest.get(coordinate, ("", ""))[0]).name
                cand = list(libraries.rglob(base)) if base else []
                path = cand[0] if cand else None
                actual_sha = fs.sha256(path) if path else ""
            if path is None or not Path(path).is_file():
                notes.append(f"jars_missing {coordinate}")
                continue
            if expected_sha and actual_sha != expected_sha:
                notes.append(f"sha_mismatch {coordinate} actual={actual_sha}")
            project = coordinate.startswith("net.minecraftforge")

            def absorb(zf: zipfile.ZipFile) -> None:
                for entry in zf.namelist():
                    if not (entry.endswith(".class") and not entry.startswith("META-INF/") and not entry.endswith("module-info.class")):
                        continue
                    internal = entry[:-6]
                    if not internal.startswith(prefix):
                        continue
                    try:
                        owner, access, super_name, interfaces, members = helper.read_class(zf.read(entry))
                    except Exception:
                        continue
                    owner_i = class_map.get(owner, owner) if project else owner
                    super_i = class_map.get(super_name, super_name) if (project and super_name) else super_name
                    interfaces_i = [(class_map.get(x, x) if project else x) for x in interfaces]
                    rec = all_classes.get(owner_i)
                    if rec is None:
                        all_classes[owner_i] = (access, super_i, interfaces_i, {})
                        meta[owner_i] = (coordinate, actual_sha)
                        rec_members = all_classes[owner_i][3]
                    else:
                        rec_members = rec[3]
                    for (kind, member, descriptor), flags in members.items():
                        if kind != "M":
                            continue
                        descriptor_i = helper.project_descriptor(descriptor, class_map) if project else descriptor
                        member_i = member
                        if project and re.fullmatch(r"m_\d+_", member):
                            mapped = srg_methods.get((owner, member, descriptor))
                            if mapped is None:
                                by_desc = {m for (o, n, d), m in srg_methods.items() if n == member and d == descriptor}
                                by_name = {m for (o, n, d), m in srg_methods.items() if n == member}
                                if len(by_desc) == 1:
                                    mapped = next(iter(by_desc))
                                elif len(by_name) == 1:
                                    mapped = next(iter(by_name))
                            if mapped is None:
                                continue
                            member_i = mapped
                        rec_members.setdefault(("M", member_i, descriptor_i), flags)

            with zipfile.ZipFile(path) as zf:
                absorb(zf)
                if prefix == "net/fabricmc/":
                    for entry in zf.namelist():
                        if entry.startswith("META-INF/jars/") and entry.endswith(".jar"):
                            with zipfile.ZipFile(io.BytesIO(zf.read(entry))) as inner:
                                absorb(inner)

    return all_classes, meta, notes


def frozen_file_set(repo: Path) -> set[str]:
    p = repo / "contracts/frozen-files.json"
    if not p.is_file():
        return set()
    data = json.loads(p.read_text(encoding="utf-8"))
    frozen: set[str] = set()
    for v in data.values():
        if isinstance(v, list) and v and isinstance(v[0], str):
            frozen.update(v)
    return frozen


def build_type_visibility(repo: Path, classes_dirs: list[Path], view_jars: list[Path], helper) -> dict[str, int]:
    """类型 internal name -> access flags（供存在性 + public 可见性预检）。"""
    vis: dict[str, int] = {}
    for d in classes_dirs:
        if not d.is_dir():
            continue
        for p in d.rglob("*.class"):
            rel = p.relative_to(d).as_posix()
            if "$" in rel:
                # 只读需要的嵌套类太慢，全读一遍 build/classes 几千个文件约 1~2 秒可接受
                pass
            try:
                owner, access, _s, _i, _m = helper.read_class(p.read_bytes())
                vis[owner] = access
            except Exception:
                pass
    for jar in view_jars:
        if not jar.is_file():
            continue
        with zipfile.ZipFile(jar) as zf:
            for entry in zf.namelist():
                if entry.endswith(".class") and not entry.startswith("META-INF/"):
                    internal = entry[:-6]
                    if internal in vis:
                        continue
                    try:
                        owner, access, _s, _i, _m = helper.read_class(zf.read(entry))
                        vis[owner] = access
                    except Exception:
                        pass
    return vis


def top_level_declared_methods(source: str) -> set[tuple[str, int]]:
    """粗略提取源码里已有的 `(方法名, 参数个数)`，用于保守规避同名同参数个数 name-clash。"""
    clean = re.sub(r"//.*?$|/\*.*?\*/", "", source, flags=re.S | re.M)
    out: set[tuple[str, int]] = set()
    for m in re.finditer(r"\b([A-Za-z_$][\w$]*)\s*\(([^;{}()]*(?:\([^)]*\)[^;{}()]*)*)\)\s*(?:throws[^{;]+)?[;{]", clean):
        name, args = m.group(1), m.group(2).strip()
        if name in ("if", "for", "while", "switch", "catch", "new", "return"):
            continue
        arity = 0 if not args else len(args.split(","))
        out.add((name, arity))
    return out


def run_analysis(repo: Path, libraries: Path, classes_dirs: list[Path]) -> tuple[list[dict], list[str]]:
    fs = load_family_sweep(repo)
    helper = fs.load_helper(repo)
    upstream, meta, notes = collect_upstream(repo, libraries, helper, fs)
    ours = collect_ours(classes_dirs, helper)

    # 合并上游与我方，供双方父接口闭包递归查询（上游父接口我方没写时也能查到上游的继承方法声明）
    merged = dict(upstream)
    for k, v in ours.items():
        merged[k] = v  # 我方类定义优先（我方接口继承闭包按我方实际写的父接口算）

    rows: list[dict] = []
    for owner, (u_acc, _u_super, _u_ifaces, u_members) in sorted(upstream.items()):
        if not (u_acc & ACC_INTERFACE) or not (u_acc & ACC_PUBLIC):
            continue
        fam = next((p for p in ("net/fabricmc/", "net/minecraftforge/", "org/spongepowered/") if owner.startswith(p)), "other")
        if fam == "other":
            continue
        if owner not in ours:
            # 我方整个接口缺失（或被 shim-gen 静默删除）：单独列 interface-class-absent，不用类级 absent-class 混淆
            coord, sha = meta.get(owner, ("", ""))
            src_rel = f"src/main/java/{owner.split('$')[0]}.java"
            src_p = repo / src_rel
            gen_flag = "true" if (src_p.is_file() and "generated by tools/shim-gen" in src_p.read_text(encoding="utf-8", errors="replace")[:600]) else "false"
            rows.append({
                "family": fam,
                "class": owner,
                "category": "interface-class-absent",
                "name": "",
                "descriptor": "",
                "declared_in": owner,
                "java_decl": "",
                "source_jar": coord,
                "source_sha256": sha,
                "is_shim_gen_file": gen_flag,
            })
            continue
        o_acc, _o_super, _o_ifaces, _o_members = ours[owner]
        if not (o_acc & ACC_INTERFACE):
            continue  # 我方同名却是 class（例如 Record/异常类），交由普通类成员债处理

        # 上游有效方法集必须按纯上游继承图计算；我方闭包才按我方继承链（我方优先 merged）计算
        up_effective = effective_interface_methods(owner, upstream)
        my_closure = interface_method_closure(owner, merged)
        my_effective = dict(my_closure)
        for k in OBJECT_PUBLIC_METHODS:
            my_effective.setdefault(k, (ACC_PUBLIC, "java/lang/Object"))

        coord, sha = meta.get(owner, ("", ""))
        src_rel = f"src/main/java/{owner.split('$')[0]}.java"
        src_p = repo / src_rel
        gen_flag = "true" if (src_p.is_file() and "generated by tools/shim-gen" in src_p.read_text(encoding="utf-8", errors="replace")[:600]) else "false"
        for (name, desc), (u_flags, u_decl_owner) in sorted(up_effective.items()):
            if (name, desc) in my_effective:
                continue
            if u_decl_owner == "java/lang/Object":
                continue
            if u_flags & ACC_STATIC:
                cat = "static-missing"
            elif u_flags & ACC_ABSTRACT:
                cat = "abstract-missing"
            else:
                cat = "default-missing"
            rows.append({
                "family": fam,
                "class": owner,
                "category": cat,
                "name": name,
                "descriptor": desc,
                "declared_in": u_decl_owner,
                "java_decl": method_decl_java(name, desc),
                "source_jar": coord,
                "source_sha256": sha,
                "is_shim_gen_file": gen_flag,
            })
    return rows, notes


def apply_backfill(repo: Path, rows: list[dict], classes_dirs: list[Path], view_jars: list[Path]) -> dict:
    helper = load_family_sweep(repo).load_helper(repo)
    frozen = frozen_file_set(repo)
    vis = build_type_visibility(repo, classes_dirs, view_jars, helper)

    by_class: dict[str, list[dict]] = collections.defaultdict(list)
    for r in rows:
        if r["category"] == "abstract-missing":
            by_class[r["class"]].append(r)

    stats = collections.Counter()
    skipped_rows: list[dict] = []
    applied_rows: list[dict] = []

    for owner, mrows in sorted(by_class.items()):
        rel_file = f"src/main/java/{owner}.java"
        src_path = repo / rel_file
        if "$" in owner or not src_path.is_file():
            stats["skip_not_top_level_source"] += len(mrows)
            for r in mrows:
                skipped_rows.append({**r, "skip_reason": "not-top-level-source"})
            continue
        if rel_file in frozen:
            stats["skip_frozen"] += len(mrows)
            for r in mrows:
                skipped_rows.append({**r, "skip_reason": "frozen-file"})
            continue

        text = src_path.read_text(encoding="utf-8")
        # 确认源码声明的就是接口
        clean_head = re.sub(r"//.*?$|/\*.*?\*/", "", text[:6000], flags=re.S | re.M)
        if not re.search(r"\binterface\s+" + re.escape(owner.rsplit("/", 1)[-1]) + r"\b", clean_head):
            stats["skip_not_interface_keyword"] += len(mrows)
            for r in mrows:
                skipped_rows.append({**r, "skip_reason": "interface-keyword-not-matched"})
            continue

        existing_name_arity = top_level_declared_methods(text)
        pkg_decl = owner.rsplit("/", 1)[0].replace("/", ".") if "/" in owner else ""
        ok_for_class: list[tuple[dict, str]] = []
        used_sigs = set()

        for r in sorted(mrows, key=lambda x: (x["name"], x["descriptor"])):
            desc = r["descriptor"]
            arity = desc[1:desc.index(")")].count("L") + sum(1 for c in re.sub(r"L[^;]+;", "O", desc[1:desc.index(")")]) if c in "ZBCSIJFD")
            # 上面 arity 计算简化重算：直接解析参数个数
            close = desc.index(")")
            p = 1
            arity = 0
            while p < close:
                while desc[p] == "[":
                    p += 1
                if desc[p] == "L":
                    p = desc.index(";", p) + 1
                else:
                    p += 1
                arity += 1

            key_sig = (r["name"], desc)
            if key_sig in used_sigs:
                continue
            if (r["name"], arity) in existing_name_arity and key_sig not in [(r["name"], r["descriptor"])]:
                # 已有同名同参数个数方法（可能不同 desc）——保守跳过防 name-clash
                stats["skip_overload_clash_risk"] += 1
                skipped_rows.append({**r, "skip_reason": "same-name-arity-already-present"})
                continue

            # 类型存在性与可见性预检
            unresolved_type = None
            for t in type_internal_names(desc):
                t_acc = vis.get(t)
                t_pkg = t.rsplit("/", 1)[0].replace("/", ".") if "/" in t else ""
                if t_acc is None:
                    unresolved_type = f"type-not-found:{t}"
                    break
                if not (t_acc & ACC_PUBLIC) and t_pkg != pkg_decl:
                    unresolved_type = f"type-not-public:{t}"
                    break
            if unresolved_type:
                stats["skip_type_unresolved"] += 1
                skipped_rows.append({**r, "skip_reason": unresolved_type})
                continue

            decl = r["java_decl"]
            ok_for_class.append((r, decl))
            used_sigs.add(key_sig)

        if not ok_for_class:
            continue

        # 定位最后一个非空白字符的右花括号（类/接口收尾括号）
        last_brace = text.rstrip().rfind("}")
        if last_brace < 0:
            continue
        lines_block = ["", "    // --- upstream abstract interface signatures (interface-signature-debt.py) ---"]
        for r, decl in ok_for_class:
            lines_block.append(f"    // upstream-abstract from {r['declared_in']}: {r['source_jar']}")
            lines_block.append(f"    {decl}")
        lines_block.append("")
        insert_text = "\n".join(lines_block)
        new_text = text[:last_brace] + insert_text + text[last_brace:]
        src_path.write_text(new_text, encoding="utf-8")
        stats["applied_members"] += len(ok_for_class)
        stats["applied_files"] += 1
        for r, _decl in ok_for_class:
            applied_rows.append({**r, "file": rel_file})

    return {"stats": dict(stats), "skipped": skipped_rows, "applied": applied_rows}


def write_tsv(path: Path, header: list[str], rows: list[dict]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    lines = ["\t".join(header)]
    for r in rows:
        lines.append("\t".join(str(r.get(k, "")).replace("\t", " ").replace("\n", " ") for k in header))
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def self_test() -> int:
    assert method_decl_java("m", "(Lnet/minecraftforge/common/extensions/IForgeHolderSet$SerializationType;)V").startswith("void m(net.minecraftforge.common.extensions.IForgeHolderSet.SerializationType p0)"), "nested type must use dot separator"
    # 1. 闭包解析：子接口没写、父接口有声明 → 不算缺；Object.toString 不算缺
    all_c = {
        "p/Parent": (ACC_PUBLIC | ACC_INTERFACE, "java/lang/Object", [], {
            ("M", "foo", "(I)V"): ACC_PUBLIC | ACC_ABSTRACT,
            ("M", "bar", "()V"): ACC_PUBLIC,  # default（无 ACC_ABSTRACT）
            ("M", "self", "()Lp/Parent;"): ACC_PRIVATE,  # Java 9+ 接口 private 方法：外部 invokeinterface 不可见，不算缺
        }),
        "p/Child": (ACC_PUBLIC | ACC_INTERFACE, "java/lang/Object", ["p/Parent"], {
            ("M", "baz", "()V"): ACC_PUBLIC | ACC_ABSTRACT,
        }),
    }
    eff = effective_interface_methods("p/Child", all_c)
    assert ("foo", "(I)V") in eff and ("bar", "()V") in eff and ("baz", "()V") in eff
    assert ("toString", "()Ljava/lang/String;") in eff
    assert ("self", "()Lp/Parent;") not in eff  # ACC_PRIVATE 不得归入 default-missing
    my_closure = interface_method_closure("p/Child", {**all_c, "p/Parent": (ACC_PUBLIC | ACC_INTERFACE, "java/lang/Object", [], {})})
    assert ("foo", "(I)V") not in my_closure  # 父接口没声明时闭包里没有

    # 2. 描述符转 Java 声明（含数组、intermediary 类名、嵌套 `$`）
    d1 = method_decl_java("apply", "(Lnet/minecraft/class_1792;[I[Lnet/minecraft/class_3542$class_7292;)Lnet/minecraft/class_2960;")
    # 源码规范名用 "." 分隔嵌套类（描述符的 "$" 是 binary name 分隔符）
    assert d1 == "net.minecraft.class_2960 apply(net.minecraft.class_1792 p0, int[] p1, net.minecraft.class_3542.class_7292[] p2);", d1

    # 3. 我方有声明但闭包含父接口 → 不误报
    assert ("foo", "(I)V") in interface_method_closure("p/Child", all_c)
    print("SELF_TEST_OK: interface closure / Object fallback / abstract-default distinction / private-exclusion / descriptor-to-java all passed")
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--repo", default=str(REPO_DEFAULT))
    ap.add_argument("--libraries", default=str(Path.home() / ".capy/work/shim-libs"))
    ap.add_argument("--our-classes", action="append", default=[], help="编译产物 classes 目录，可多次")
    ap.add_argument("--view-jar", action="append", default=[], help="用于类型存在性预检的额外视图 jar，可多次")
    ap.add_argument("--write", action="store_true", help="把 abstract-missing 写入非冻结顶层接口源文件（默认只报告）")
    ap.add_argument("--out", default="", help="输出 TSV 路径")
    ap.add_argument("--self-test", action="store_true")
    args = ap.parse_args(argv)

    if args.self_test:
        return self_test()

    repo = Path(args.repo).resolve()
    classes_dirs = [Path(p).resolve() for p in (args.our_classes or [
        repo / "build/classes/java/main",
        repo / "build/classes/java/neoforge1211",
    ])]
    rows, notes = run_analysis(repo, Path(args.libraries).resolve(), classes_dirs)

    counter = collections.Counter(r["category"] for r in rows)
    fam_counter = collections.Counter((r["family"], r["category"]) for r in rows)

    result: dict = {"stats": {}}
    if args.write:
        view_jars = [repo / "build/at-view/minecraft-1.20.1-intermediary-forge-widened.jar",
                     repo / "build/mc-views/minecraft-1.21.1-intermediary.jar",
                     repo / "libs/minecraft-1.20.1-intermediary.jar"]
        view_jars.extend(Path(p).resolve() for p in args.view_jar)
        result = apply_backfill(repo, rows, classes_dirs, view_jars)

    out = Path(args.out) if args.out else repo / "build/interface-signature-debt.tsv"
    header = ["family", "class", "category", "name", "descriptor", "declared_in", "java_decl", "source_jar", "source_sha256", "is_shim_gen_file", "status", "reason"]
    export_rows = []
    applied_keys = {(a["class"], a["name"], a["descriptor"]): a["file"] for a in result.get("applied", [])}
    skip_map = {(s["class"], s["name"], s["descriptor"]): s["skip_reason"] for s in result.get("skipped", [])}
    for r in rows:
        r.setdefault("is_shim_gen_file", "false")
        k = (r["class"], r["name"], r["descriptor"])
        status = "reported-only"
        if r["category"] == "interface-class-absent":
            reason = "我方整个接口缺失（或外层 shim-gen 文件未包含该嵌套接口），需先补类型/改生成器输入，不能只补方法签名"
        else:
            reason = "default/static 签名须真实实现或单独设计，不自动补 abstract 签名" if r["category"] != "abstract-missing" else "未开启 --write，仅报告"
        if r["category"] == "abstract-missing" and args.write:
            if k in applied_keys:
                status = "written-abstract-signature"
                reason = f"已写入非冻结顶层接口 {applied_keys[k]}"
            elif k in skip_map:
                status = "skipped"
                reason = skip_map[k]
        export_rows.append({**r, "status": status, "reason": reason})

    write_tsv(out, header, export_rows)
    print(f"INTERFACE_SIGNATURE_DEBT total={len(rows)} by_category={dict(counter)} out={out}")
    for (fam, cat), cnt in sorted(fam_counter.items()):
        print(f"  {fam} {cat}: {cnt}")
    if result.get("stats"):
        print(f"  write_stats={result['stats']}")
    if notes:
        print(f"  upstream_notes({len(notes)}): {notes[:5]}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
