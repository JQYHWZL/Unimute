#!/usr/bin/env python3
"""把 `family-sweep` 的缺成员读数按「运行期谁提供类 × 用途分层 × 生成方式」分拣，导出可派工批次与特殊 API 单列清单。

为什么需要它（2026-12-26 实测口径）：
`libs/shim-surface/family-sweep-20261226.tsv` 里 `status == missing` 恰好 **13,535** 行（与
`docs/family-sweep-api.md` 的 13,535 完全一致；另有 2,969 行 `status == absent-class` 是缺类标记行，不重复计入成员数）。
但「上游有、源码没有」**不等于**「模组运行期会缺」。必须同时看两件事：

1. **运行期模组拿到的这个类到底是谁定义的（provider）**——复用 `tools/check/shim_line_cross_ref_check.py`
   的 `RouteModel` 解析 `HostClassLoader.loadClass` 路由，再用父层真 jar 与发行 classes/源码做证据：
   - `self-shim`：独占垫片通道，模组拿到的就是我们源码编的垫片 → 缺成员是真债；
   - `self-hosted-in-dist`：桥接/父层路线，但父层真 jar 里没有该类，只有发行包里的自写类 → 模组实际用的仍是自写类，
     缺成员照样是真债（`org/apache/logging/` 因运行期无真 log4j jar，属于这一类）；
   - `mod-first`：模组优先前缀（`MOD_FIRST_PREFIXES`）→ 模组自带时以模组 jar 为准，垫片只兜底；
   - `parent-real-jar`：父层真 jar（如随包发布的 `night-config:core/toml:3.6.4`）里已有该类 → **模组用上游完整 jar**，
     源码里 0 同名类是刻意设计（`build.gradle` 第 130–131 行 `implementation`，`runtime-libs.sh` 强制随包），
     若再手写同名类进源码树反而遮蔽真 jar。**此桶一律 `no-action-parent-jar`，禁止派低级模型去补源码！**
   - `absent-everywhere`：父层真 jar 和自写类都没有 → 模组直接缺类。

2. **用途分层（usage_tier）与生成方式（generation_mode）**：
   - `fabric-internal-impl`（`fabric/impl`、`.impl.`、`fabric/mixin`）与构建/安装工具链（`forge-devtooling`：
     DataGen `model/generators`、`srgutils`、`fart`、`installertools`、`earlydisplay`、`jarjar` 等）：
     占了 13,535 里很大一块，普通模组运行时并不调它们；不应当成第一梯队去批量造桩。
   - **特殊 API（`special-manual`）**：网络协议 `StreamCodec`/`CustomPacketPayload`、注册表 `HolderLookup`/`RegistryLookup`、
     `Tags` 的 `TagKey` 常量字段（id 字符串必须取自上游真实值，不能按字段名猜）、CoreMod/ASM 变换接口、`FakePlayer` 网络句柄、
     框架内部有状态构造器等——**用工具单独列进 `special-manual-required.tsv`**，不混进模板任务交给低级模型。
   - 其余真垫片债标 `template-candidate`（**候选**，仅允许生成委托到已有真实现的转发或上游真逻辑，禁止空壳默认值）。

## 用法

    python3 tools/shim-surface/family_sweep_triage.py --root . --line 1.20.1 \
        --parent-jar-dir build/loader-dist/lib \
        --out-dir build/family-triage

    # 本机未跑 loader-dist 时，可显式传入会进运行期父层 classpath 的真库 jar：
    python3 tools/shim-surface/family_sweep_triage.py --root . --line 1.20.1 \
        --parent-jar /path/to/core-3.6.4.jar --parent-jar /path/to/toml-3.6.4.jar \
        --out-dir build/family-triage
"""

from __future__ import annotations

import argparse
import re
import collections
import importlib.util
import sys
from pathlib import Path

REPO_ROOT_DEFAULT = Path(__file__).resolve().parents[2]
_spec = importlib.util.spec_from_file_location(
    "shim_line_cross_ref_check",
    REPO_ROOT_DEFAULT / "tools/check/shim_line_cross_ref_check.py",
)
assert _spec and _spec.loader
_xr = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_xr)
RouteModel = _xr.RouteModel
collect_jar_class_entries = _xr.collect_jar_class_entries


def usage_tier(cls: str, family: str) -> str:
    if family == "net/fabricmc/":
        if cls.startswith("net/fabricmc/fabric/api/") or cls.startswith("net/fabricmc/loader/api/"):
            return "fabric-public-api"
        if ".impl." in cls or "/impl/" in cls or cls.startswith("net/fabricmc/fabric/mixin/"):
            return "fabric-internal-impl"
        return "fabric-other"
    if family == "net/minecraftforge/":
        dev_prefixes = (
            "net/minecraftforge/client/model/generators",
            "net/minecraftforge/srgutils",
            "net/minecraftforge/fart/",
            "net/minecraftforge/installertools",
            "net/minecraftforge/fml/earlydisplay",
            "net/minecraftforge/jarjar/",
            "net/minecraftforge/mergetool",
            "net/minecraftforge/accesstransformer",
        )
        if cls.startswith(dev_prefixes):
            return "forge-devtooling"
        if cls.startswith("net/minecraftforge/coremod/"):
            return "forge-coremod"
        if cls.startswith("net/minecraftforge/fml/loading"):
            return "forge-fml-internal"
        return "forge-runtime-api"
    if family == "org/apache/logging/":
        if "/core/" in cls:
            return "log4j-core-internals"
        return "log4j-api-and-spi"
    if family in ("com/electronwill/", "org/apache/maven/", "com/llamalad7/"):
        return "thirdparty-lib"
    if family == "cpw/mods/":
        return "modlauncher-internal"
    return "other"


# 1.20.1 intermediary 类名 token（描述符中 TagKey 写作 class_6862、HolderLookup 写作 class_7225）
TAGKEY_DESC_TOKENS = ("Lnet/minecraft/class_6862;", "TagKey;")
HOLDER_DESC_TOKENS = ("class_7225", "HolderLookup", "RegistryLookup", "RegistryOps", "HolderGetter")


def special_reason_key(cls: str, kind: str, desc: str) -> str:
    """返回特殊 API 子类短 key（用于拆分独立派工子清单，空串表示非上述特殊类）。"""
    if any(k in desc for k in HOLDER_DESC_TOKENS):
        return "registry-lookup"
    if any(k in (cls + " " + desc) for k in ("StreamCodec", "CustomPacketPayload", "RegistryFriendlyByteBuf", "ConnectionProtocol")):
        return "network-codec"
    if kind == "F" and any(tok in desc for tok in TAGKEY_DESC_TOKENS):
        return "tag-constant"
    if kind == "M" and desc.endswith(("Lnet/minecraft/class_6862;", "TagKey;")):
        return "tag-factory"
    if "coremod" in cls or "org/objectweb/asm/" in desc or "/asm/" in desc:
        return "coremod-asm"
    if "FakePlayer" in cls:
        return "fakeplayer"
    return ""


def classify_generation(kind: str, cls: str, member: str, desc: str, tier: str, provider: str) -> tuple[str, str]:
    """返回 (generation_mode, reason)。"""
    if provider == "parent-real-jar":
        return "no-action-parent-jar", "父层真库 jar 已提供该类，模组运行期用上游完整 jar；手写同名源码会遮蔽真 jar，禁止补源码"
    if tier in ("fabric-internal-impl", "forge-fml-internal", "modlauncher-internal"):
        return "defer-internal", "加载器/API 内部实现包（非公开模组 API），模组正常不直接链接；零引用期保持 deferred，出现模组引用再按具体类补"
    if tier == "forge-devtooling":
        return "defer-devtooling", "Forge 构建/数据生成/安装工具链（DataGen/SRGUtils/fart/installertools 等），属于开发期或安装期而非普通模组运行期 API；不排入运行期批次，出现运行期模组引用再单评"
    # 特殊 API：不能靠固定模板安全生成（描述符里是 intermediary 名 class_XXXX，必须同时匹配描述符 token）
    s = cls + " " + member + " " + desc
    sp_key = special_reason_key(cls, kind, desc)
    if sp_key == "network-codec":
        return "special-manual", "1.20.2+ 网络协议载荷/编解码模型（StreamCodec / CustomPacketPayload），1.20.1 宿主无对应类型，与 A2 同源阻塞，需协议层专项设计"
    if sp_key == "registry-lookup":
        return "special-manual", "注册表查找/反序列化上下文，依赖真实 Registry 图与 Tag 绑定；返回空集合等于假装成功，须绑定宿主注册表真实现"
    if sp_key == "tag-constant":
        return "special-tag-constant", "TagKey 静态常量字段：字段名与 tag id 路径不一定相同，namespace:path 必须取自上游 jar 字节码参数（禁按字段名猜），可用字节码参数提取后批量生成但须逐字段核对"
    if sp_key == "tag-factory":
        return "special-manual", "返回 TagKey 的工厂方法：须核对注册表 RegistryKey 与 tag id 的来源参数，不能套普通工厂模板或返回 null 常量"
    if sp_key == "coremod-asm":
        return "special-manual", "CoreMod/ASM 字节码变换接口：返回默认值不会报错但变换静默失效，必须按真实 ASM visitor 语义实现"
    if sp_key == "fakeplayer":
        return "special-manual", "FakePlayer 假玩家/网络句柄：涉及服务端 Connection 与玩家模拟状态，空壳会导致方块破坏/掉落/权限静默绕过"
    if kind == "M" and member == "<init>" and tier in ("log4j-core-internals", "thirdparty-lib"):
        return "special-manual", "框架内部类构造器：绑定上游框架生命周期/上下文状态，不能套无参或空字段模板"
    if tier == "log4j-core-internals" and any(k in cls for k in ("StrSubstitutor", "ConfigurationBuilder", "Configurator")):
        return "special-manual", "log4j 配置解析/替换/构建器语义：与 log4j2 配置文件解析行为强耦合，需决定是桥接真 log4j 还是实现完整替换规则，不能桩返回"
    if tier in ("fabric-public-api", "forge-runtime-api", "log4j-api-and-spi", "fabric-other", "other"):
        return "template-candidate", "候选模板类：仅限接口纯转发到已有真实现、或与上游语义一致的简单真实现；禁止生成 return 0/null/false 空壳，生成后须过 compileJava + staticCheck + 上游签名比对"
    return "special-manual", f"低优先或非运行期公开面分层（{tier}），先人工确认是否需要运行期支持再决定是否实现"


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--root", default=str(REPO_ROOT_DEFAULT))
    ap.add_argument("--sweep", default="", help="family-sweep TSV 路径，默认 libs/shim-surface/family-sweep-20261226.tsv")
    ap.add_argument("--line", default="1.20.1")
    ap.add_argument("--dist-classes", default="", help="发行 classes 目录，默认 <root>/build/classes/java/main")
    ap.add_argument("--parent-jar", action="append", default=[], help="会进入运行期父层 classpath 的真实库 jar（可多次）")
    ap.add_argument("--parent-jar-dir", action="append", default=[], help="目录下所有 *.jar 视为父层真 jar（如 build/loader-dist/lib）")
    ap.add_argument("--out-dir", default="")
    ap.add_argument("--self-test", action="store_true")
    args = ap.parse_args()
    if args.self_test:
        # 自检：TagKey 描述符是 intermediary class_6862 时也必须归入 special-tag-constant，绝不落入模板桶
        m, _ = classify_generation("F", "net/fabricmc/fabric/api/tag/convention/v1/ConventionalItemTags", "AXES", "Lnet/minecraft/class_6862;", "fabric-public-api", "mod-first")
        assert m == "special-tag-constant", m
        m2, _ = classify_generation("M", "net/minecraftforge/registries/ForgeRegistry", "getEntries", "()Ljava/util/Set<Lnet/minecraft/class_7225;>;", "forge-runtime-api", "self-shim")
        assert m2 == "special-manual", m2
        m3, _ = classify_generation("M", "a/b/C", "size", "()I", "fabric-public-api", "self-shim")
        assert m3 == "template-candidate", m3
        m4, _ = classify_generation("F", "net/fabricmc/fabric/api/tag/convention/v1/ConventionalItemTags", "AXES", "Lnet/minecraft/class_6862;", "fabric-public-api", "parent-real-jar")
        assert m4 == "no-action-parent-jar", m4
        print("SELF-TEST OK")
        return 0
    if not args.out_dir:
        print("--out-dir is required (unless --self-test)", file=sys.stderr)
        return 2

    root = Path(args.root).resolve()
    sweep = Path(args.sweep) if args.sweep else root / "libs/shim-surface/family-sweep-20261226.tsv"
    dist_classes = Path(args.dist_classes) if args.dist_classes else root / "build/classes/java/main"
    src_java = root / "src/main/java"

    parent_jars = [Path(p).resolve() for p in args.parent_jar]
    for d in args.parent_jar_dir:
        dp = Path(d).resolve()
        if dp.is_dir():
            parent_jars.extend(sorted(dp.glob("*.jar")))
    parent_entries = collect_jar_class_entries(parent_jars) if parent_jars else set()

    model = RouteModel(root, args.line)

    # 读取上游汇总行的 missing_members 做自证
    fam_expected_missing: dict[str, int] = {}
    missing_rows: list[list[str]] = []
    absent_class_rows = 0
    hdr: list[str] | None = None
    for raw in sweep.read_text(encoding="utf-8").splitlines():
        if not raw.strip():
            continue
        if raw.startswith("# "):
            # 生成器把注释头写成了「字面反斜杠 + tab」（'\\\t'），先归一化为纯 tab 再解析汇总注释行
            cells = raw[2:].replace("\\\t", "\t").split("\t")
            if cells[0] == "family" and "missing_members" in cells:
                hdr = cells
                continue
            if hdr and cells[0].endswith("/") and len(cells) == len(hdr) and cells[1].isdigit():
                miss_idx = hdr.index("missing_members")
                fam_expected_missing[cells[0]] = int(cells[miss_idx])
                continue
            continue
        if raw.startswith("#"):
            continue
        p = raw.split("\t")
        if len(p) < 6:
            continue
        status = p[5]
        if status == "missing":
            missing_rows.append(p)
        elif status == "absent-class":
            absent_class_rows += 1

    total_missing = len(missing_rows)
    expected_total = sum(fam_expected_missing.values())
    if not fam_expected_missing or total_missing != expected_total:
        print(
            f"FAMILY_TRIAGE_FAILED kind=count-mismatch actual_missing={total_missing} "
            f"expected_from_header={expected_total} families_parsed={len(fam_expected_missing)}",
            file=sys.stderr,
        )
        return 2

    out_dir = Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)

    detail_rows: list[dict[str, str]] = []
    provider_counter = collections.Counter()
    cross_counter = collections.Counter()
    gen_counter = collections.Counter()
    family_missing_counter = collections.Counter()

    for p in missing_rows:
        fam, cls, kind, member, desc, status = p[:6]
        source_jar = p[6] if len(p) > 6 else ""
        source_sha = p[7] if len(p) > 7 else ""
        prov = model.provider_kind(cls, parent_entries, None)
        # 发行 classes 未编译时，若源码树有同名 .java，则打包后同样会进发行 jar，由自写类作答
        if prov == "absent-everywhere" and (src_java / (cls + ".java")).is_file():
            prov = "self-hosted-in-dist"
        tier = usage_tier(cls, fam)
        mode, reason = classify_generation(kind, cls, member, desc, tier, prov)
        sp_key = special_reason_key(cls, kind, desc)
        provider_counter[prov] += 1
        cross_counter[(prov, tier)] += 1
        gen_counter[mode] += 1
        family_missing_counter[fam] += 1
        detail_rows.append({
            "family": fam,
            "class": cls,
            "kind": kind,
            "member": member,
            "descriptor": desc,
            "provider": prov,
            "usage_tier": tier,
            "generation_mode": mode,
            "source_jar": source_jar,
            "source_sha256": source_sha,
            "reason": reason,
            "special_reason": (sp_key or ("tag-constant" if mode == "special-tag-constant" else ("other-special" if mode.startswith("special-") else ""))),
        })

    header = ["family", "class", "kind", "member", "descriptor", "provider", "usage_tier", "generation_mode", "special_reason", "source_jar", "source_sha256", "reason"]

    def write_subset(name: str, rows: list[dict[str, str]]) -> None:
        lines = ["\t".join(header)]
        for r in rows:
            lines.append("\t".join(str(r[k]).replace("\t", " ").replace("\n", " ") for k in header))
        (out_dir / name).write_text("\n".join(lines) + "\n", encoding="utf-8")

    # 真垫片债（模组运行期确实会用到我方类或模组兜底）
    real_debt = [r for r in detail_rows if r["provider"] in ("self-shim", "self-hosted-in-dist", "mod-first")]
    parent_ok = [r for r in detail_rows if r["provider"] == "parent-real-jar"]
    no_debt = [r for r in detail_rows if r["provider"] not in ("self-shim", "self-hosted-in-dist", "mod-first", "parent-real-jar")]

    write_subset("all-missing-triaged.tsv", detail_rows)
    write_subset("batch-template-candidates.tsv", [r for r in real_debt if r["generation_mode"] == "template-candidate"])
    sp_real = [r for r in real_debt if r["generation_mode"].startswith("special-")]
    write_subset("special-manual-required.tsv", sp_real)
    sp_groups: dict[str, list[dict[str, str]]] = collections.defaultdict(list)
    for r in sp_real:
        sp_groups[r["special_reason"] or "other-special"].append(r)
    for sp_key_name, sp_list in sorted(sp_groups.items()):
        safe_name = re.sub(r"[^A-Za-z0-9_.-]+", "_", sp_key_name)
        write_subset(f"special-by-reason-{safe_name}.tsv", sp_list)
    write_subset("deferred.tsv", [r for r in real_debt if r["generation_mode"].startswith("defer-")])
    write_subset("no-action-parent-jar.tsv", parent_ok)
    write_subset("other-absent.tsv", no_debt)

    # 模板候选按 (family, 包前缀) 聚合，直接作为低级模型分批派工单（避免一次给几万行明细）
    pkg_groups: dict[tuple[str, str], list[dict[str, str]]] = collections.defaultdict(list)
    for r in real_debt:
        if r["generation_mode"] == "template-candidate":
            pkg = r["class"].rsplit("/", 1)[0]
            pkg_groups[(r["family"], pkg)].append(r)
    pkg_lines = ["family\tpackage\tmissing_members\tclasses_count\tassign_rule"]
    for (fam, pkg), rows in sorted(pkg_groups.items(), key=lambda kv: (-len(kv[1]), kv[0])):
        cls_set = {r["class"] for r in rows}
        rule = "仅补转发/上游真逻辑，禁空壳；补完跑 compileJava staticCheck 与上游签名比对"
        pkg_lines.append(f"{fam}\t{pkg}\t{len(rows)}\t{len(cls_set)}\t{rule}")
    (out_dir / "batch-template-by-package.tsv").write_text("\n".join(pkg_lines) + "\n", encoding="utf-8")

    # 汇总 Markdown
    md: list[str] = []
    md.append(f"# family-sweep 缺成员分层分拣（line={args.line}）\n")
    md.append(f"- 输入：`{sweep.relative_to(root) if sweep.is_relative_to(root) else sweep}`")
    md.append(f"- 自证：`status=missing` 行数 = **{total_missing}**（与表头各 family 汇总和 **{expected_total}** 相等）；`absent-class` 标记行 = {absent_class_rows}（不重复计入成员数）。")
    md.append(f"- 父层真 jar 证据来源：显式传入 {len(parent_jars)} 个 jar（含目录展开），覆盖 {len(parent_entries)} 个 `.class` 条目。")
    md.append(f"- 发行自写类证据来源：`{dist_classes}`（不存在时回退检查源码树同名 `.java`）。\n")

    md.append("## 1. 按运行期提供者（provider）分：这些缺项模组到底会不会真缺\n")
    md.append("| provider | 缺成员行数 | 含义与动作 |")
    md.append("| --- | ---: | --- |")
    prov_doc = {
        "self-shim": "模组走垫片独占通道拿到我们源码编的类 → **真债**，按用途分层决定先后",
        "self-hosted-in-dist": "父层无真 jar，模组经桥接/父层拿到发行包里的自写类 → **也是真债**（如自写 log4j）",
        "mod-first": "模组优先前缀 → 模组自带该类时以模组 jar 为准，垫片只兜底",
        "parent-real-jar": "**父层真 jar 已提供完整上游类** → **零动作，禁止手写补源码遮蔽真 jar**",
        "absent-everywhere": "父层真 jar 与自写类都没有 → 直接缺类，需先补类或确认由模组/库自带",
    }
    for prov, cnt in provider_counter.most_common():
        md.append(f"| `{prov}` | {cnt} | {prov_doc.get(prov, '')} |")

    md.append("\n## 2. 生成方式分桶（可直接决定派工方式）\n")
    md.append("| generation_mode | 行数 | 派工方式 |")
    md.append("| --- | ---: | --- |")
    mode_doc = {
        "template-candidate": "可批量派工（见 `batch-template-by-package.tsv`），但只准真委托/真实现，禁空壳",
        "special-tag-constant": "**特殊**：`TagKey` 常量字段，须按上游字节码真实 namespace:path 生成并核对，单列",
        "special-manual": "**特殊**：协议/HolderLookup/CoreMod/FakePlayer/框架有状态构造器等，必须单独设计实现，不交模板批次",
        "defer-internal": "内部实现包，暂缓（模组引用出现后再补）",
        "defer-devtooling": "开发期/安装期工具链（DataGen、SRGUtils、fart 等），普通模组运行期不调，暂缓",
        "no-action-parent-jar": "父层真 jar 已提供，**不需要写代码**",
    }
    for mode, cnt in gen_counter.most_common():
        md.append(f"| `{mode}` | {cnt} | {mode_doc.get(mode, '')} |")

    md.append("\n## 3. 真垫片债中 usage_tier × generation_mode 分布\n")
    md.append("| usage_tier | template-candidate | special-*（单独做） | defer-*（暂缓） |")
    md.append("| --- | ---: | ---: | ---: |")
    tiers = sorted({r["usage_tier"] for r in real_debt})
    for t in tiers:
        tc = sum(1 for r in real_debt if r["usage_tier"] == t and r["generation_mode"] == "template-candidate")
        sp = sum(1 for r in real_debt if r["usage_tier"] == t and r["generation_mode"].startswith("special-"))
        df = sum(1 for r in real_debt if r["usage_tier"] == t and r["generation_mode"].startswith("defer-"))
        md.append(f"| `{t}` | {tc} | {sp} | {df} |")

    md.append("\n## 4. 文件清单\n")
    md.append("- `batch-template-by-package.tsv`：可直接拆成低级模型批次任务的包级派工单（只含真垫片债 + 模板候选）。")
    md.append("- `batch-template-candidates.tsv`：上述任务的成员级明细（带描述符与上游 jar sha256）。")
    md.append("- `special-manual-required.tsv`：**不能固定格式生成、需单独设计**的特殊 API 明细（含 TagKey 常量、协议、HolderLookup 等，每条附原因）。")
    md.append("- `deferred.tsv`：内部实现包与开发/安装工具链缺口（`defer-internal` / `defer-devtooling`），建议暂缓。")
    md.append("- `no-action-parent-jar.tsv`：父层真 jar 已提供的成员，**不要**派去补源码。")
    md.append("- `all-missing-triaged.tsv`：全部 13,535 行的完整三维度标签，便于审查。")

    (out_dir / "00-summary.md").write_text("\n".join(md) + "\n", encoding="utf-8")

    print(f"FAMILY_TRIAGE_OK missing={total_missing} (header_sum={expected_total})")
    print(f"  by provider: {dict(provider_counter.most_common())}")
    print(f"  by generation_mode: {dict(gen_counter.most_common())}")
    print(f"  outputs in {out_dir}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
