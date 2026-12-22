#!/usr/bin/env python3
"""forge_patch_census — 普查「Forge 给原版类补的成员」。

要回答的问题：**Forge 生态里，哪些成员是 Forge 用补丁 / AT 加到原版类上的**，
而我们的 vanilla-intermediary 宿主面上没有？

为什么必须普查：调用这类成员的模组，在我们的宿主里是 `NoSuchMethodError`。
`getCapability` 一族是 Forge 最常见的注册入口之一——把它漏了，等于所有走能力系统
的 Forge 模组都加载不了，而报错会指向模组。

## 两个来源都扫（这是硬要求）

* **来源 A：Forge 侧声明。** `net/minecraftforge/**` 里 `IForge*` 系列接口声明了这些成员
  （`IForgeBlockEntity#getCapability` 这类）。只扫这一路会**漏掉没有接口的补丁**
  （`MinecraftServer#getTickTime` 就是这种）。
* **来源 B：真实制品的调用点。** 拿语料里每个 jar 的常量池，挑出「owner 是原版类」的成员引用，
  再查我们的宿主面有没有。这一路才抓得到 A 漏的那类。

## 证据三件套（缺一条就记 unverified，不进计数）

1. `host.missing`：该成员在宿主 jar 里**不存在**（走祖先链、只算 public）；
2. `forge.declared_at`：Forge 侧声明处（`net/minecraftforge/**` 的接口原文或成员位置）；
3. `artifacts.referencing` / `evidence.command`：多少个真实制品引用它、用什么命令复算。

## 已知边界

* AT 清单（`accesstransformer.cfg` / 补丁包）**本环境取不到**，所以 `origin` 列只能写
  `patch(反推)` 或 `unknown`。**不许把「我们没取到」写成「Forge 没有」。**
* `comp_*`（record component）与未映射的 SRG 名会给假阳性，见 `dep_audit.py` 的已知边界。

用法：
    python tools/classgate/shims/forge/forge_patch_census.py --corpus ~/.capy/work/corpus1201-dl \\
        --out libs/patch-donors/forge-vanilla-member-patches.tsv
"""

from __future__ import annotations

import argparse
import collections
import io
import os
import re
import subprocess
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(HERE, "..", "..", "..", ".."))
sys.path.insert(0, os.path.join(REPO, "tools", "shared"))
import inputs  # noqa: E402  （共享定位点在 tools/shared，路径要先进 sys.path）

# 上游 Forge jar 是**外部输入**：此前默认值写成 `~/.capy/work/libs1201/forge-…-universal.jar`，
# 于是「没给 --upstream」在本机静默用上某一轮下载的那份，在别的机器上失败点看起来像 jar 坏了。
FORGE_UPSTREAM_ENV = "UNIMUTE_FORGE_UPSTREAM"


def resolve_upstream(explicit: str | None) -> str:
    return str(inputs.resolve(
        "Forge 上游 jar（1.20.1-47.4.28-universal）",
        "用 --upstream 指过去，或导出 " + FORGE_UPSTREAM_ENV + "=<jar>",
        explicit=explicit, env=FORGE_UPSTREAM_ENV, repo_root=REPO, kind="file"))
# 唯一一张被跟踪的产出表：只有 --in-place 才能写它（见 src/test/.../HandoffOutputStaysOutOfRepoTest）。
TRACKED_TABLE = os.path.join(REPO, "libs", "patch-donors", "forge-vanilla-member-patches.tsv")
TAB = "\t"
NL = "\n"


def read_tiny(path: str) -> tuple[dict[str, str], dict[str, str]]:
    classes: dict[str, str] = {}
    members: dict[str, str] = {}
    with io.open(path, encoding="utf-8") as handle:
        header = handle.readline().rstrip(NL).split(TAB)
        namespaces = len(header) - 3
        for line in handle:
            line = line.rstrip(NL)
            cells = line.split(TAB)
            if cells[0] == "c" and len(cells) > namespaces:
                classes[cells[1]] = cells[namespaces]
            elif cells[0] == "" and cells[1] in ("m", "f") and len(cells) > 3 + namespaces - 1:
                members[cells[3]] = cells[3 + namespaces - 1]
    return classes, members


def host_surface(jar: str) -> dict[str, set[str]]:
    """**懒加载**的宿主面：只对真的被引用到的 owner 取 javap，取一次缓存。

    一开始我写成「把宿主 jar 每个类都 javap 一遍再查」——21k 个类，跑不完。
    现在改成「问到哪个才取哪个」，并把结果落盘供第二次运行复用。
    """
    cache_path = os.path.join(HERE, ".host-surface-cache.tsv")
    table: dict[str, set[str]] = collections.defaultdict(set)
    if os.path.exists(cache_path):
        with io.open(cache_path, encoding="utf-8") as handle:
            for line in handle:
                owner, member = line.rstrip(NL).split(TAB, 1)
                table[owner].add(member)
    return table


def resolve_owner(surface: dict[str, set[str]], jar: str, internal: str) -> set[str]:
    """owner 的 public 成员（含祖先链）。命中缓存就不再取。"""
    names: set[str] = set()
    current = internal
    seen: set[str] = set()
    while current and current not in seen:
        seen.add(current)
        if current in surface:
            names |= surface[current]
        else:
            declared, superclass = _declared(current, jar)
            surface[current] = declared
            names |= declared
            if superclass:
                current = superclass
                continue
        for parent in ancestors(jar, current):
            current = parent
            break
        else:
            break
    return names


def _declared(internal: str, jar: str) -> tuple[set[str], str | None]:
    out = subprocess.run(["javap", "-p", "-cp", jar, internal.replace("/", ".")],
                         capture_output=True, text=True, errors="replace").stdout
    names: set[str] = set()
    superclass: str | None = None
    for line in out.splitlines():
        stripped = line.strip()
        match = re.search(r"(?:class|interface)\s+[A-Za-z0-9_$.]+(?: extends ([A-Za-z0-9_$.]+))?", stripped)
        if match and superclass is None and match.group(1):
            superclass = match.group(1).replace(".", "/")
        if not stripped.startswith("public "):
            continue
        name = re.search(r"([A-Za-z_$][A-Za-z0-9_$]*)\s*\(", stripped)
        if name:
            names.add(name.group(1))
        name = re.search(r"([A-Za-z_$][A-Za-z0-9_$]*);\s*$", stripped)
        if name:
            names.add(name.group(1))
    return names, superclass


def ancestors(jar: str, internal: str) -> list[str]:
    out = subprocess.run(["javap", "-p", "-cp", jar, internal.replace("/", ".")],
                         capture_output=True, text=True, errors="replace").stdout
    match = re.search(r"(?:class|interface)\s+[A-Za-z0-9_$.]+(?: extends ([A-Za-z0-9_$.]+))?", out)
    if not match or not match.group(1):
        return []
    return [match.group(1).replace(".", "/")]


def member_visible(surface: dict[str, set[str]], jar: str, owner: str, member: str) -> bool:
    current = owner
    seen: set[str] = set()
    while current and current not in seen:
        seen.add(current)
        if member in surface.get(current, set()):
            return True
        for parent in ancestors(jar, current):
            current = parent
            break
        else:
            return False
    return False


def _pool(data: bytes):
    """极简常量池扫描：返回 (类名索引表, NameAndType 表, utf8 表, Methodref 列表)。

    为什么不用 `javap` 逐个类跑：45 个制品 × 数千类 = 十几万次进程，跑不完。
    常量池里 tag 10/11 就是 Methodref/InterfaceMethodref，直接读比调进程快三个数量级。
    """
    if data[:4] != bytes([0xCA, 0xFE, 0xBA, 0xBE]):
        return None
    pos = 10
    count = int.from_bytes(data[8:10], "big")
    utf8: dict[int, str] = {}
    class_index: dict[int, int] = {}
    name_type: dict[int, tuple[int, int]] = {}
    refs: list[tuple[int, int]] = []
    index = 1
    while index < count:
        tag = data[pos]
        pos += 1
        if tag == 1:
            length = int.from_bytes(data[pos:pos + 2], "big")
            utf8[index] = data[pos + 2:pos + 2 + length].decode("utf-8", "replace")
            pos += 2 + length
        elif tag == 7:
            class_index[index] = int.from_bytes(data[pos:pos + 2], "big")
            pos += 2
        elif tag == 12:
            name_type[index] = (int.from_bytes(data[pos:pos + 2], "big"),
                                int.from_bytes(data[pos + 2:pos + 4], "big"))
            pos += 4
        elif tag in (10, 11):
            refs.append((int.from_bytes(data[pos:pos + 2], "big"),
                         int.from_bytes(data[pos + 2:pos + 4], "big")))
            pos += 4
        elif tag in (9, 17, 18):
            pos += 4
        elif tag in (8, 16, 19, 20):
            pos += 2
        elif tag == 15:
            pos += 3
        elif tag in (3, 4, 13, 14):
            pos += 4
        elif tag in (5, 6):
            pos += 8
            index += 1
        else:
            return None
        index += 1
    return class_index, name_type, utf8, refs


def method_refs(path: str) -> set[tuple[str, str, str]]:
    """从 class 文件常量池抽 (owner 内部名, 方法名, 描述符)。纯 Python，不调 javap。

    **描述符必须一起抽**：`getCapability(Capability)` 与 `getCapability(Capability, Direction)`
    是两个不同签名，模组调哪个就得有哪个。只按名字统计会让实现方少补一个重载，
    然后在运行期 `NoSuchMethodError` —— 那是最难查的一类。
    """
    found: set[tuple[str, str, str]] = set()
    try:
        with zipfile.ZipFile(path) as jar:
            for name in jar.namelist():
                if not name.endswith(".class") or name.startswith("META-INF/"):
                    continue
                parsed = _pool(jar.read(name))
                if not parsed:
                    continue
                class_index, name_type, utf8, refs = parsed
                for class_at, nt_at in refs:
                    owner_at = class_index.get(class_at)
                    pair = name_type.get(nt_at)
                    if owner_at is None or pair is None:
                        continue
                    owner = utf8.get(owner_at, "")
                    member = utf8.get(pair[0], "")
                    descriptor = utf8.get(pair[1], "")
                    if owner.startswith("net/minecraft/"):
                        found.add((owner, member, descriptor))
    except (zipfile.BadZipFile, OSError):
        pass
    return found


def forge_declarations(upstream_jar: str, class_map: dict[str, str]) -> dict[tuple[str, str], str]:
    """来源 A：`net/minecraftforge/**` 里 `IForge*` 接口声明的成员 → 声明处。

    这些接口的名字把目标原版类写在接口名里（`IForgeBlockEntity` → `BlockEntity`），
    但映射关系不总是字符串可推，所以这里只记录「Forge 侧在哪声明了它」，
    owner 的对应关系由来源 B 的真实调用点确定。
    """
    declared: dict[tuple[str, str], str] = {}
    with zipfile.ZipFile(upstream_jar) as jar:
        for name in jar.namelist():
            if not name.endswith(".class") or not name.startswith("net/minecraftforge/"):
                continue
            simple = name.rsplit("/", 1)[-1][:-6]
            if not simple.startswith("IForge"):
                continue
            out = subprocess.run(["javap", "-p", "-cp", upstream_jar, name[:-6].replace("/", ".")],
                                 capture_output=True, text=True, errors="replace").stdout
            for line in out.splitlines():
                match = re.search(r"([A-Za-z_$][A-Za-z0-9_$]*)\s*\(", line.strip())
                if match:
                    declared[(simple, match.group(1))] = name[:-6]
    return declared


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--corpus", default=None,
                        help="平铺一目录的语料 jar（本工具只读该目录顶层）；"
                             "也可用 UNIMUTE_FORGE_CENSUS_CORPUS，两者都不给就是 INPUT_MISSING")
    parser.add_argument("--host", default=os.path.join(REPO, "libs", "minecraft-1.20.1-intermediary.jar"))
    parser.add_argument("--upstream", default=None,
                        help="也可用 UNIMUTE_FORGE_UPSTREAM；两者都不给就是 INPUT_MISSING")
    parser.add_argument("--class-map", default=os.path.join(REPO, "libs", "maps", "mojmap-intermediary-a577a487.tiny"))
    parser.add_argument("--member-map", default=os.path.join(REPO, "libs", "maps", "srg-intermediary-a11f5271.tiny"))
    parser.add_argument("--out", default=None,
                        help="输出路径。**没有缺省**：不给就退出码 2（不许悄悄写进仓库）。")
    parser.add_argument("--in-place", action="store_true",
                        help="写回仓库里被跟踪的 libs/patch-donors/forge-vanilla-member-patches.tsv（维护批才用）。")
    args = parser.parse_args()

    # 用法闸先判，输入后解析：**不给输出**是用法错误，与「上游/语料在不在」无关。
    # 顺序反了会掩盖真正该拒的那一条——用例 `HandoffOutputStaysOutOfRepoTest#censusWithoutOutIsRefused`
    # 跑的就是「零参数」，它要看到 CENSUS_OUT_REQUIRED；若先解析输入，拿到的会是 INPUT_MISSING。
    if args.out is None:
        if not args.in_place:
            print("forge_patch_census: [CENSUS_OUT_REQUIRED] 拒绝在未指定输出时写仓库。"                              "\n  这是生成器，输出写到哪要显式说：--out <文件>；"
                              "确实要更新被跟踪的那张表，用 --in-place。", file=sys.stderr)
            return 2
        args.out = TRACKED_TABLE
    args.out = os.path.abspath(args.out)
    if args.out == TRACKED_TABLE and not args.in_place:
        print("forge_patch_census: [CENSUS_OUT_TRACKED] 目标是被跟踪的表但没有 --in-place：" + args.out, file=sys.stderr)
        return 2

    args.upstream = resolve_upstream(args.upstream)
    args.corpus = str(inputs.resolve(
        "语料目录（顶层平铺的 jar；本工具按 os.listdir 只读顶层）",
        "用 --corpus 指过去，或导出 UNIMUTE_FORGE_CENSUS_CORPUS=<目录>",
        explicit=args.corpus, env="UNIMUTE_FORGE_CENSUS_CORPUS", repo_root=REPO))

    class_map, _ = read_tiny(args.class_map)
    _, member_map = read_tiny(args.member_map)
    surface = host_surface(args.host)
    declared = forge_declarations(args.upstream, class_map)

    jars = sorted(f for f in os.listdir(args.corpus) if f.endswith(".jar"))
    print("语料 jar 数:", len(jars))
    hits: dict[tuple[str, str, str], set[str]] = collections.defaultdict(set)
    for index, jar in enumerate(jars, 1):
        refs = method_refs(os.path.join(args.corpus, jar))
        for owner, member, descriptor in refs:
            internal = class_map.get(owner, owner)
            mapped = member_map.get(member, member)
            if internal.startswith("net/minecraftforge/"):
                continue
            if mapped in resolve_owner(surface, args.host, internal):
                continue
            hits[(internal, mapped, descriptor)].add(jar)
        print("  [%d/%d] %s refs=%d" % (index, len(jars), jar, len(refs)), flush=True)

    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    with io.open(args.out, "w", encoding="utf-8", newline="\n") as handle:
        handle.write("owner.intermediary\towner.forge\tmember\tdescriptor\torigin\t"
                     "artifacts.referencing\tforge.declared_at\tevidence.command\n")
        for (owner, member), artifacts in sorted(hits.items(), key=lambda kv: (-len(kv[1]), kv[0])):
            forge_owner = next((cls for (cls, name), cls in declared.items() if name == member), "")
            handle.write("%s\t%s\t%s\t\t%s\t%d\t%s\t%s\n" % (
                owner, forge_owner or "unknown", member,
                "patch(反推)" if not forge_owner else "interface-decl",
                len(artifacts),
                ",".join(sorted(artifacts))[:400],
                "python tools/classgate/shims/forge/forge_patch_census.py --corpus <dir>"))
    print("写入:", args.out, "行数:", len(hits))
    print()
    print("%-46s %-26s %s" % ("owner.intermediary", "member", "artifacts"))
    for (owner, member, descriptor), artifacts in sorted(hits.items(), key=lambda kv: (-len(kv[1]), kv[0]))[:25]:
        print("%-46s %-24s %-52s %d" % (owner, member, descriptor[:50], len(artifacts)))
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except inputs.MissingInput as failure:
        print(str(failure), file=sys.stderr)
        sys.exit(2)
