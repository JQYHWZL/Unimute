#!/usr/bin/env python3
"""跨加载器垫片引用与类加载归属一致性检查（非冻结源码工具，纯标准库）。

回答三件编译器与 `compile_view_gaps.py` 都不会回答的事：

1. **XR001 跨加载器垫片互引**：某个加载器的垫片树（如 `net/neoforged/**`）里，是否在**代码**里
   引用了**另一个加载器的包名**（如 `net.minecraftforge.*`）。javac 只看类在不在 classpath 上，
   混编时两类都在就能编过；运行期却会强转错接口、调错扩展表、或调到静默返回默认值的 `of()`。
   本检查剥离注释后匹配，javadoc 里的 `{@code net.minecraftforge...}` 不算代码引用。
2. **XR002 路由与归因标签不一致**：`HostClassLoader.loadClass` 实际把某个包路由给谁
   （宿主独占 / 应用加载器 / 模组优先 / 桥接仅父层 / 父层优先模组兜底），与
   `ModClassLoader.SHIM_PACKAGES` 里标注「由我们作答的上游包」是否一致。不一致时，
   链接错误的归因标签会把人引去改一份运行期根本不会给模组加载的源码。
3. **provider（运行期提供者判定，供 XR003 / family_sweep_triage.py 复用）**：
   对一个上游有、我们源码没有的 public 成员，按运行期类加载路由 + **父层真实 jar 里有没有这个类**
   + 发行 classes 目录里有没有我们自写的这个类，判定模组运行期实际拿到的是哪份类：
   - `self-shim`：走垫片通道且由我们的垫片字节作答 → 缺方法模组真会 `NoSuchMethodError`；
   - `mod-first`：模组优先包（模组自带则由模组 jar 作答，模组不带才由垫片兜底）；
   - `parent-real-jar`：父层真 jar（如 night-config core/toml）里已有该类 → 模组用的是完整上游 jar，
     源码里的同名类不服务模组，「源码缺成员」不是运行期缺口；
   - `self-hosted-in-dist`：桥接/父层路线但父层没有真 jar，只有发行包里的自写类 → 模组实际用的仍是
     我们那份自写类，缺成员照样是真缺口（log4j 就是这一类）；
   - `absent-everywhere`：桥接/父层路线，父层真 jar 与发行包自写类都没有 → 直接缺类。

## 用法

    python3 tools/check/shim_line_cross_ref_check.py --root . \
        --line 1.20.1 \
        --out-xr001 build/xr001-cross-loader.tsv \
        --out-xr002 build/xr002-route-label.tsv

    # 当棘轮闸用：只在「不在基线 TSV 里」的新增 XR001 上失败
    python3 tools/check/shim_line_cross_ref_check.py --root . --line 1.20.1 \
        --baseline-xr001 libs/check/xr001-baseline.tsv --fail-on-new

    # 自检判据（不碰仓库文件，造临时夹具验证路由、注释剥离与 provider 分类）
    python3 tools/check/shim_line_cross_ref_check.py --self-test
"""

from __future__ import annotations

import argparse
import os
import re
import sys
import tempfile
import zipfile
from pathlib import Path

# 默认互斥的垫片树：(被扫目录相对 src/main/java 的前缀, 禁止在代码里引用的点分包前缀元组)
DEFAULT_CROSS_RULES: list[tuple[str, tuple[str, ...]]] = [
    ("net/neoforged/", ("net.minecraftforge.", "net.fabricmc.")),
    ("net/minecraftforge/", ("net.neoforged.", "net.fabricmc.")),
    ("net/fabricmc/", ("net.minecraftforge.", "net.neoforged.")),
]


def strip_java_noncode(text: str) -> str:
    """把注释和字符串/字符字面量内容替换为空格（保留换行与长度位置），避免注释里的包名误报。

    字符/字符串字面量里的点分名（如 `"net.minecraftforge.Foo"`）不属代码级类型引用，
    单独想用反射检查时应在调用点显式分析，这里先剥离，防止把普通日志文案当成类引用。
    """
    out: list[str] = []
    i = 0
    n = len(text)
    while i < n:
        ch = text[i]
        nxt = text[i + 1] if i + 1 < n else ""
        if ch == "/" and nxt == "*":
            out.append("  ")
            i += 2
            while i < n and not (text[i] == "*" and i + 1 < n and text[i + 1] == "/"):
                out.append("\n" if text[i] == "\n" else " ")
                i += 1
            if i < n:
                out.append("  ")
                i += 2
            continue
        if ch == "/" and nxt == "/":
            while i < n and text[i] != "\n":
                out.append(" ")
                i += 1
            continue
        if ch == '"':
            # Java text block """..."""
            if text[i : i + 3] == '"""':
                out.append("   ")
                i += 3
                while i < n and text[i : i + 3] != '"""':
                    out.append("\n" if text[i] == "\n" else " ")
                    i += 1
                if i < n:
                    out.append("   ")
                    i += 3
                continue
            out.append(" ")
            i += 1
            while i < n and text[i] != '"':
                if text[i] == "\\" and i + 1 < n:
                    out.append("  ")
                    i += 2
                    continue
                out.append("\n" if text[i] == "\n" else " ")
                i += 1
            if i < n:
                out.append(" ")
                i += 1
            continue
        if ch == "'":
            out.append(" ")
            i += 1
            while i < n and text[i] != "'":
                if text[i] == "\\" and i + 1 < n:
                    out.append("  ")
                    i += 2
                    continue
                out.append("\n" if text[i] == "\n" else " ")
                i += 1
            if i < n:
                out.append(" ")
                i += 1
            continue
        out.append(ch)
        i += 1
    return "".join(out)


def _extract_balanced(s: str, open_idx: int, open_ch: str = "(", close_ch: str = ")") -> tuple[str, int]:
    """从 s[open_idx] == open_ch 开始找匹配的 close_ch，返回 (内部文本, close 后下标)。"""
    depth = 0
    i = open_idx
    while i < len(s):
        if s[i] == open_ch:
            depth += 1
        elif s[i] == close_ch:
            depth -= 1
            if depth == 0:
                return s[open_idx + 1 : i], i + 1
        i += 1
    raise ValueError(f"括号不闭合: {s[open_idx:open_idx+40]!r}")


def parse_java_string_list(source: str, const_name: str, _depth: int = 0) -> list[str]:
    """解析 Java 里的 `List.of(...)` / `concat(A, B)` 常量列表（仅静态字符串常量与列表拼接）。"""
    if _depth > 10:
        raise ValueError(f"{const_name} 常量嵌套过深")
    m = re.search(r"\b" + re.escape(const_name) + r"\s*=\s*", source)
    if not m:
        raise ValueError(f"找不到常量定义: {const_name}")
    rest = source[m.end() :]
    end = rest.find(";")
    expr = rest[:end]
    return _eval_list_expr(expr, source, _depth + 1)


def _eval_list_expr(expr: str, full_source: str, depth: int) -> list[str]:
    expr = expr.strip()
    if expr.startswith("List.of") or expr.startswith("java.util.List.of"):
        open_idx = expr.index("(")
        inner, _ = _extract_balanced(expr, open_idx)
        return [x for x in re.findall(r'"([^"]+)"', inner)]
    if expr.startswith("concat"):
        open_idx = expr.index("(")
        inner, _ = _extract_balanced(expr, open_idx)
        parts: list[str] = []
        start = 0
        level = 0
        for idx, ch in enumerate(inner):
            if ch == "(":
                level += 1
            elif ch == ")":
                level -= 1
            elif ch == "," and level == 0:
                parts.append(inner[start:idx])
                start = idx + 1
        parts.append(inner[start:])
        out: list[str] = []
        for part in parts:
            out.extend(_eval_list_expr(part, full_source, depth + 1))
        return out
    name_m = re.match(r"^[A-Z_][A-Z0-9_]*$", expr)
    if name_m:
        return parse_java_string_list(full_source, expr, depth + 1)
    raise ValueError(f"无法识别的列表常量表达式: {expr!r}")


def parse_java_string_value(source: str, const_name: str) -> str:
    m = re.search(r"\b" + re.escape(const_name) + r'\s*=\s*"([^"]+)"', source)
    if not m:
        raise ValueError(f"找不到字符串常量 {const_name}")
    return m.group(1)


def load_shim_lines(path: Path, line: str) -> tuple[dict[str, str], list[str]]:
    props: dict[str, str] = {}
    for raw in path.read_text(encoding="utf-8").splitlines():
        s = raw.strip()
        if not s or s.startswith("#") or "=" not in s:
            continue
        k, v = s.split("=", 1)
        props[k.strip()] = v.strip()

    def expand(raw: str) -> list[str]:
        base = [t.strip() for t in props.get("base", "").split(",") if t.strip()]
        out: list[str] = []
        for tok in raw.split(","):
            t = tok.strip()
            if not t:
                continue
            out.extend(base if t == "@base" else [t])
        return out

    key = f"line.{line}"
    if key in props:
        return props, expand(props[key])
    if "fallback" in props:
        return props, expand(props["fallback"])
    raise ValueError(f"shim-lines.properties 既没有 {key} 也没有 fallback")


class RouteModel:
    """复刻 `HostClassLoader.loadClass` 的前缀分流顺序（常量从源码解析，不在本工具里抄一份硬编码表）。"""

    def __init__(self, repo_root: Path, line: str = "1.20.1") -> None:
        hcl_src = (repo_root / "src/main/java/dev/unimute/host/HostClassLoader.java").read_text(encoding="utf-8")
        self.app_defined = parse_java_string_list(hcl_src, "APP_DEFINED_SHIM_PREFIXES")
        self.mod_first = parse_java_string_list(hcl_src, "MOD_FIRST_PREFIXES")
        self.identity = parse_java_string_list(hcl_src, "IDENTITY_PREFIXES")
        self.exclusive = parse_java_string_list(hcl_src, "EXCLUSIVE_PREFIXES")
        self.our_package = parse_java_string_value(hcl_src, "OUR_PACKAGE")
        self.platform = parse_java_string_list(hcl_src, "PLATFORM_PREFIXES")
        self.bridge = parse_java_string_list(hcl_src, "BRIDGE_PREFIXES")
        self.shim_lines_props, self.shim_prefixes = load_shim_lines(
            repo_root / "src/main/resources/dev/unimute/host/shim-lines.properties", line
        )
        mcl_src = (repo_root / "src/main/java/dev/unimute/host/ModClassLoader.java").read_text(encoding="utf-8")
        self.mod_shim_packages = [p.replace(".", "/") for p in parse_java_string_list(mcl_src, "SHIM_PACKAGES")]
        self.line = line

    @staticmethod
    def _starts(internal: str, prefixes: list[str]) -> bool:
        return any(internal.startswith(p) for p in prefixes)

    def route(self, internal: str) -> str:
        if self._starts(internal, self.app_defined):
            return "app-loader-shim(APP_DEFINED)"
        if self._starts(internal, self.mod_first):
            return "mod-first(模组优先,垫片兜底)"
        if self._starts(internal, self.exclusive):
            return "host-exclusive(本加载器独占)"
        if internal.startswith(self.our_package):
            return "app-loader(dev.unimute)"
        if self._starts(internal, self.platform):
            return "platform-parent"
        if self._starts(internal, self.bridge):
            return "bridge-parent-only(仅父层)"
        return "parent-then-mod(父层优先,模组兜底)"

    def in_shim_lines(self, internal: str) -> bool:
        return self._starts(internal, self.shim_prefixes)

    def in_mod_shim_label(self, internal: str) -> bool:
        return self._starts(internal, self.mod_shim_packages)

    def provider_kind(self, internal_class: str, parent_jar_entries: set[str], dist_classes_dir: Path | None) -> str:
        """判定模组运行期调用 `internal_class` 时真正拿到哪份类的字节。"""
        route = self.route(internal_class)
        entry = internal_class + ".class"
        if route.startswith("mod-first"):
            return "mod-first"
        if route.startswith("host-exclusive") or route.startswith("app-loader-shim"):
            # 垫片通道：缺类时带码拒绝，不会去问父层 jar。模组拿到的就是我们这份垫片（缺成员即真缺）。
            return "self-shim"
        # bridge-parent-only 或 parent-then-mod：父层先答；父层若没真 jar，桥接路线下若父层加载的是发行 jar
        # （unimute-loader.jar 在 classpath 上），则发行 jar 里我们自写的同名类会被 app loader 定义出来给模组用。
        # 注意 collect_jar_class_entries 存的是不带 `.class` 的 internal name；查磁盘文件才拼 `.class`。
        if internal_class in parent_jar_entries:
            return "parent-real-jar"
        if dist_classes_dir is not None and (dist_classes_dir / entry).is_file():
            return "self-hosted-in-dist"
        return "absent-everywhere"


def collect_jar_class_entries(jars: list[Path]) -> set[str]:
    entries: set[str] = set()
    for jar in jars:
        with zipfile.ZipFile(jar) as zf:
            for name in zf.namelist():
                if name.endswith(".class") and not name.startswith("META-INF/versions/"):
                    entries.add(name[: -len(".class")])
    return entries


def scan_xr001(src_root: Path, rules: list[tuple[str, tuple[str, ...]]] | None = None) -> list[dict[str, str]]:
    rules = rules or DEFAULT_CROSS_RULES
    findings: list[dict[str, str]] = []
    for tree_prefix, banned_pkgs in rules:
        base = src_root / tree_prefix
        if not base.is_dir():
            continue
        for dirpath, _dirs, files in os.walk(base):
            for fn in sorted(files):
                if not fn.endswith(".java"):
                    continue
                full = Path(dirpath) / fn
                raw_lines = full.read_text(encoding="utf-8").splitlines()
                clean = strip_java_noncode(full.read_text(encoding="utf-8"))
                clean_lines = clean.splitlines()
                for lineno, cline in enumerate(clean_lines, start=1):
                    for pkg in banned_pkgs:
                        for m in re.finditer(re.escape(pkg) + r"([A-Za-z0-9_$.]+)", cline):
                            target_class = m.group(0)
                            tail = cline[m.end() : m.end() + 80]
                            before = cline[: m.start()]
                            stripped_before = before.rstrip()
                            if stripped_before.endswith("import") or stripped_before.startswith("import "):
                                form = "import"
                            elif re.search(r"\(\s*$", before) and re.search(r"\)\s*(?=[A-Za-z_(\"'])", tail):
                                form = "cast"
                            elif tail.startswith(".") and re.search(r"\.[A-Za-z_]\w*\s*\(", tail):
                                form = "qualified-call"
                            elif "instanceof" in before[-20:]:
                                form = "instanceof"
                            else:
                                form = "type-ref"
                            raw_line = raw_lines[lineno - 1].strip() if lineno - 1 < len(raw_lines) else ""
                            findings.append({
                                "tree": tree_prefix,
                                "banned_pkg": pkg,
                                "file": full.as_posix(),
                                "line": str(lineno),
                                "form": form,
                                "target": target_class,
                                "raw": raw_line,
                            })
    return findings


def scan_xr002(model: RouteModel, src_root: Path) -> list[dict[str, str]]:
    """比对顶层包根：ModClassLoader 归因标签称「我们垫片债」 vs HostClassLoader 真实路由。"""
    roots = ["net/fabricmc/", "net/minecraftforge/", "net/neoforged/", "org/spongepowered/", "cpw/mods/", "org/apache/logging/"]
    for extra in model.mod_shim_packages:
        if extra not in roots:
            roots.append(extra)
    rows: list[dict[str, str]] = []
    for r in sorted(set(roots)):
        in_label = model.in_mod_shim_label(r + "Probe")
        in_shim_lines = model.in_shim_lines(r + "Probe")
        route = model.route(r + "Probe")
        has_sources = (src_root / r).is_dir()
        consistent = True
        reason = "路由与归因标签一致"
        if in_label and not (route.startswith("host-exclusive") or route.startswith("mod-first")):
            consistent = False
            reason = (
                f"ModClassLoader.SHIM_PACKAGES 把 {r} 标为「由我们作答的上游包」，但 HostClassLoader 实际路由为 {route}；"
                "链接错误会被归因成垫片成员债，引导去改垫片源码，而运行期模组并不从这条垫片通道拿类"
            )
        elif (route.startswith("host-exclusive") or route.startswith("mod-first")) and not in_shim_lines and r.startswith("net/neoforged"):
            reason = f"host-exclusive 但不在本线({model.line}) shim-lines 表内 → builtinBytes 不供字节，带码 HOST_CLASS_ABSENT（版本线门控预期行为）"
        rows.append({
            "package_root": r,
            "has_sources_in_tree": str(has_sources),
            "host_route": route,
            "in_shim_lines_for_line": str(in_shim_lines),
            "in_mod_shim_label": str(in_label),
            "consistent": str(consistent),
            "reason": reason,
        })
    return rows


def write_tsv(path: Path, header: list[str], rows: list[dict[str, str]], keys: list[str]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as f:
        f.write("\t".join(header) + "\n")
        for row in rows:
            vals = [str(row.get(k, "")).replace("\t", " ").replace("\n", " ") for k in keys]
            f.write("\t".join(vals) + "\n")


def self_test() -> int:
    with tempfile.TemporaryDirectory(prefix="xr-selftest-") as td:
        root = Path(td)
        # 1. 注释剥离：注释里的 net.minecraftforge 不报，代码里的报
        sample = (
            "package net.neoforged.demo;\n"
            "/** {@code net.minecraftforge.fake.CommentOnly} */\n"
            "class X {\n"
            "  Object a = ((net.minecraftforge.common.extensions.IForgeItem) obj).x();\n"
            "  String s = \"net.minecraftforge.StringOnly\";\n"
            "}\n"
        )
        clean = strip_java_noncode(sample)
        assert "CommentOnly" not in clean and "StringOnly" not in clean
        p = root / "src/main/java/net/neoforged/demo/X.java"
        p.parent.mkdir(parents=True)
        p.write_text(sample, encoding="utf-8")
        hits = scan_xr001(root / "src/main/java")
        assert len(hits) == 1 and hits[0]["form"] == "cast", f"XR001 自检失败: {hits}"

        # 2. 常量解析：List.of 与 concat 嵌套
        java_src = 'class T { static final String OUR_PACKAGE = "dev/unimute/";\n' + (
            'static final List<String> A = List.of("a/"); List<String> B = List.of("b/");'
            ' List<String> C = concat(A, B); List<String> D = concat(C, List.of("c/")); };'
        )
        assert parse_java_string_list(java_src, "D") == ["a/", "b/", "c/"]

        # 3. 用仓库真实 RouteModel（只读）校验三条 provider 分支判据互斥
        repo_root = Path(__file__).resolve().parents[2]
        model = RouteModel(repo_root, "1.20.1")
        # night-config 前缀不在独占表 → 父层 jar 有则判 parent-real-jar
        # 端到端：必须走真实 collect_jar_class_entries 产物（不带 .class 后缀），防集合 key 约定漂移
        import zipfile
        nc = "com/electronwill/nightconfig/core/UnmodifiableConfig"
        zpath = root / "fake-core.jar"
        with zipfile.ZipFile(zpath, "w") as zf:
            zf.writestr(nc + ".class", b"\xca\xfe\xba\xbe")
        real_entries = collect_jar_class_entries([zpath])
        assert model.provider_kind(nc, real_entries, None) == "parent-real-jar", "parent_jar_entries 与 collect_jar_class_entries 契约不一致"
        assert model.provider_kind(nc, {nc + ".class"}, None) == "absent-everywhere"  # 只认真实收集器格式
        assert model.provider_kind(nc, set(), None) == "absent-everywhere"
        # log4j 在 bridge 前缀里，不在独占表
        lg = "org/apache/logging/log4j/Logger"
        assert model.route(lg).startswith("bridge-parent-only")
        assert model.provider_kind(lg, set(), Path("src/main/java") / ".." / "main" / "java") in ("self-hosted-in-dist", "absent-everywhere")
        # net/minecraftforge 在独占表
        assert model.provider_kind("net/minecraftforge/eventbus/api/Event", set(), None) == "self-shim"
    print("SELF_TEST_OK: strip_java_noncode / XR001 cast / concat-list / RouteModel provider 判据全部通过")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--root", default=".", help="仓库根目录")
    ap.add_argument("--line", default="1.20.1", help="按哪条目标版本线读 shim-lines.properties（默认 1.20.1）")
    ap.add_argument("--out-xr001", default="", help="XR001 TSV 输出路径（默认 stdout 摘要）")
    ap.add_argument("--out-xr002", default="", help="XR002 TSV 输出路径")
    ap.add_argument("--baseline-xr001", default="", help="XR001 基线 TSV（file\\tline\\ttarget\\tform）")
    ap.add_argument("--fail-on-new", action="store_true", help="出现 baseline 之外的 XR001 时退出 1")
    ap.add_argument("--self-test", action="store_true", help="只跑工具自检，然后退出")
    args = ap.parse_args()

    if args.self_test:
        return self_test()

    root = Path(args.root).resolve()
    src_root = root / "src/main/java"
    model = RouteModel(root, args.line)
    xr001 = scan_xr001(src_root)
    xr002 = scan_xr002(model, src_root)

    keys1 = ["tree", "banned_pkg", "file", "line", "form", "target", "raw"]
    if args.out_xr001:
        write_tsv(Path(args.out_xr001), keys1, xr001, keys1)
    keys2 = ["package_root", "has_sources_in_tree", "host_route", "in_shim_lines_for_line", "in_mod_shim_label", "consistent", "reason"]
    if args.out_xr002:
        write_tsv(Path(args.out_xr002), keys2, xr002, keys2)

    by_form: dict[str, int] = {}
    by_pair: dict[str, int] = {}
    for r in xr001:
        by_form[r["form"]] = by_form.get(r["form"], 0) + 1
        key = f"{r['tree']} -> {r['banned_pkg']}"
        by_pair[key] = by_pair.get(key, 0) + 1
    print(f"XR001 cross-loader code refs (comments stripped): total={len(xr001)} by_form={by_form}")
    for k, v in sorted(by_pair.items()):
        print(f"  {k}: {v}")
    print(f"XR002 package route vs ModClassLoader label: total={len(xr002)} inconsistent={sum(1 for r in xr002 if r['consistent'] == 'False')}")
    for r in xr002:
        if r["consistent"] == "False":
            print(f"  INCONSISTENT {r['package_root']}: route={r['host_route']} label={r['in_mod_shim_label']}")

    new_count = len(xr001)
    if args.baseline_xr001:
        base_keys: set[tuple[str, str, str, str]] = set()
        bp = Path(args.baseline_xr001)
        if bp.exists():
            lines = bp.read_text(encoding="utf-8").splitlines()[1:]
            for ln in lines:
                parts = ln.split("\t")
                if len(parts) >= 6:
                    # baseline 列与 keys1 一致：file=idx2, line=idx3, form=idx4, target=idx5
                    base_keys.add((parts[2], parts[3], parts[5], parts[4]))
        new_hits = [r for r in xr001 if (r["file"], r["line"], r["target"], r["form"]) not in base_keys]
        new_count = len(new_hits)
        print(f"XR001 ratchet: baseline={len(base_keys)} current={len(xr001)} new={new_count}")
        if args.fail_on_new and new_hits:
            for r in new_hits:
                print(f"NEW_XR001 {r['file']}:{r['line']} {r['target']} ({r['form']})", file=sys.stderr)
            return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
