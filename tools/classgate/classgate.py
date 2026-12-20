#!/usr/bin/env python3
"""classgate —— 把「缺类垫片」与「缺跨版本对应类」从运行期链接错误变成构建期清单。

## 它判什么（两个问题，四条判据）

问题一「缺类垫片」：模组字节里点了一个**垫片包**里的类型，而我们没实现它。
  * `SHIM_CLASS_ABSENT`：包前缀属于垫片面（`net/fabricmc/`、`net/minecraftforge/`、
    `org/spongepowered/`、`org/apache/`、`cpw/mods/`、`net/neoforged/`），但垫片树里没有这个类。
  * `SHIM_SELF_ABSENT`：垫片自己 import 了同族一个不存在的类（垫片之间的断链）。

问题二「缺跨版本对应类」：模组按 A 版名字写，目标档案里那个名字没有对应的类。
  * `XVER_CLASS_ABSENT`：制品命名空间里的 MC 类名，映射表里没有行、目标 jar 里也没有——
    这个类在目标版本里不存在（模组是对着别的版本编的）。
  * `XVER_TARGET_ABSENT`：映射表里有行，但目标名在目标 jar 里找不到（表与 jar 不是同一版，
    或那一类只存在于专用服务端）。

其余四档是「答得上」：`OK_SELF` / `OK_JDK` / `OK_SHIM` / `OK_HOST` / `OK_LIB`；以及三档
「我们没看过」：`XVER_UNCOVERED` / `LIB_ABSENT` / `UNKNOWN`。**「没看过」不许并进「通过」**，
也不许并进「缺席」——三种结局在报表上是三个数。

## 它不判什么（写清楚，免得读的人以为判过）

* **成员级**：类在、成员不在，是另一层判据（`tools/shim-surface` 的成员面 + `ModByteResidueGate`
  的残留名）。本工具只在 `linkage` 子命令里判**抽象方法有没有被实现**——那是类级别的链接事实。
* **运行期行为**：判的是「链接期会不会 NoClassDefFoundError」，不是「功能对不对」。
* **映射表本身的正确性**：表是输入，不是被判对象。表与 jar 的版本不一致会落在 `XVER_TARGET_ABSENT`。

## 用法

    python3 tools/classgate/classgate.py scan \
        --artifact mods/*.jar --host libs/minecraft-1.20.1-intermediary.jar \
        --mappings libs/maps/mojmap-intermediary-*.tiny --from mojmap --to intermediary \
        --namespace auto --shims src/main/java --libs libs/*.jar \
        --out tools/classgate/out

退出码：`0` 没有新增发现；`1` 有新增发现（或 `--strict` 下的未证档）；`2` 参数错；
`3` 输入不可用（表/jar 读不动）——**中止不是判定**，它不产出任何「不存在」的结论。
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import sys
import zipfile

import classfile
import javasource
import tinyv2

# 与本仓库 `HostIndexJarBuilder.SHIM_PREFIXES` 同一份（改动必须两处一起改，否则刻度对不上）
SHIM_PREFIXES = (
    "net/minecraftforge/", "net/fabricmc/", "org/spongepowered/", "org/apache/", "cpw/mods/",
    "net/neoforged/", "com/electronwill/",
)
JDK_PREFIXES = ("java/", "javax/", "jdk/", "sun/", "com/sun/", "org/w3c/", "org/xml/", "org/ietf/")
HERE = os.path.dirname(os.path.abspath(__file__))

MC_PREFIXES = ("net/minecraft/",)
MIXIN_ANNOTATION = "org/spongepowered/asm/mixin/Mixin"

BUCKETS = {
    "OK_SELF": ("ok", "制品自己的类（含内嵌容器）"),
    "OK_JDK": ("ok", "JDK 自带"),
    "OK_SHIM": ("ok", "我们的垫片"),
    "OK_HOST": ("ok", "宿主 jar 里就有这个名字（intermediary 或 identity 命名）"),
    "OK_LIB": ("ok", "随包/启动器提供的库"),
    "OK_SIBLING": ("ok", "同批装载的另一件制品提供了这个类（模组之间的正常依赖）"),
    "OK_EXTERNAL": ("ok", "构建声明或入口 jar 提供的外部依赖（externals.tsv 里点名）"),
    "OK_XVER": ("ok", "映射表的行与目标 jar 里的类对得上"),
    "SHIM_CLASS_ABSENT": ("error", "垫片包里没有这个类——模组一链接就 NoClassDefFoundError"),
    "SHIM_SELF_ABSENT": ("error", "垫片树内部断链：我们的垫片 import 了同族一个不存在的类"),
    "XVER_CLASS_ABSENT": ("error", "这个类在目标版本里不存在（跨版本对应类缺席）"),
    "XVER_TARGET_ABSENT": ("error", "表里有行、目标 jar 里没有这个类（表与 jar 不是同一版）"),
    "LIB_ABSENT": ("warn", "命中库的包根，但这份库不在给定的 classpath 上"),
    "SELF_SCOPE_ABSENT": ("warn", "制品自己的命名空间里少了一个类（模组缺陷，不是加载器的债）"),
    "XVER_UNCOVERED": ("warn", "名字不像 MC 也不像库，映射表结构上不覆盖——我们没看过"),
    "UNKNOWN": ("warn", "不认识的名字空间（另一个模组的 API、可选依赖等）"),
}
ERROR_BUCKETS = {code for code, (level, _why) in BUCKETS.items() if level == "error"}
WARN_BUCKETS = {code for code, (level, _why) in BUCKETS.items() if level == "warn"}


class InputMissing(Exception):
    """输入不可用。调用方回退出码 3，并且**不**产出任何结论。"""


# ---------------------------------------------------------------- 世界模型


class Universe:
    def __init__(self) -> None:
        self.host: set[str] = set()
        self.host_path = ""
        self.host_sha = ""
        self.libs: dict[str, str] = {}
        self.lib_roots: set[str] = set()
        self.library_namespaces: set[str] = set()
        self.shim_names: set[str] = set()
        self.shim_tree: javasource.ShimTree | None = None
        self.table: tinyv2.TinyTable | None = None
        # 简称索引：`ComposterBlock` → 它在映射表里所有全名。用来把「命名空间不同」与「类不存在」分开。
        self.mapping_simple_names: dict[str, tuple[str, ...]] = {}
        self.externals: dict[str, str] = {}      # 前缀 -> 理由
        self.namespace = ""
        self.source_namespace = "mojmap"
        self.target_namespace = "intermediary"

    def describe(self) -> list[str]:
        return [
            "universe host=%s sha256=%s classes=%d"
            % (os.path.basename(self.host_path), self.host_sha[:16], len(self.host)),
            "universe shim.classes=%d" % len(self.shim_names),
            "universe libs=%d lib.classes=%d lib.roots=%d"
            % (len({path for path in self.libs.values()}), len(self.libs), len(self.lib_roots)),
            "universe mapping=%s rows=%d identity=%d"
            % (os.path.basename(self.table.path) if self.table else "-",
               self.table.rows if self.table else 0,
               self.table.identity_rows if self.table else 0),
        ]


def sha256_of(path: str) -> str:
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for block in iter(lambda: handle.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def load_universe(args: argparse.Namespace) -> Universe:
    universe = Universe()
    universe.source_namespace = args.source_namespace
    universe.target_namespace = args.target_namespace
    universe.namespace = args.namespace
    universe.library_namespaces = load_library_namespaces(
        args.library_namespaces or os.path.join(os.path.dirname(os.path.abspath(__file__)),
                                                "library-namespaces.tsv"))
    if not os.path.isfile(args.host):
        raise InputMissing("宿主 jar 不存在：%s" % args.host)
    universe.host_path = args.host
    universe.host_sha = sha256_of(args.host)
    try:
        with zipfile.ZipFile(args.host) as jar:
            universe.host = {_internal(name) for name in jar.namelist() if name.endswith(".class")}
    except (OSError, zipfile.BadZipFile) as failed:
        raise InputMissing("宿主 jar 读不动：%s（%s）" % (args.host, failed))
    if not universe.host:
        raise InputMissing("宿主 jar 里一个 class 都没有：%s" % args.host)

    for path in args.libs:
        if not os.path.isfile(path):
            raise InputMissing("库 jar 不存在：%s" % path)
        if os.path.abspath(path) == os.path.abspath(args.host):
            continue
        try:
            with zipfile.ZipFile(path) as jar:
                names = [_internal(name) for name in jar.namelist() if name.endswith(".class")]
        except (OSError, zipfile.BadZipFile) as failed:
            raise InputMissing("库 jar 读不动：%s（%s）" % (path, failed))
        for name in names:
            universe.libs.setdefault(name, path)
        for name in names:
            parts = name.split("/")
            if len(parts) >= 2:
                universe.lib_roots.add("/".join(parts[:2]) + "/")

    if args.shims:
        if not os.path.isdir(args.shims):
            raise InputMissing("垫片树不是目录：%s" % args.shims)
        tree = javasource.scan(args.shims, tuple(prefix.rstrip("/").replace("/", ".")
                                                 for prefix in SHIM_PREFIXES))
        universe.shim_tree = tree
        universe.shim_names = tree.internal_names()

    externals_path = args.externals or os.path.join(HERE, "externals.tsv")
    if os.path.exists(externals_path):
        for lineno, line in enumerate(open(externals_path, encoding="utf-8"), 1):
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            cells = line.split("\t")
            if len(cells) < 2 or not cells[1].strip():
                raise InputMissing("%s:%d 外部依赖行没有理由（前缀=%r）" % (externals_path, lineno, cells[0]))
            universe.externals[cells[0].strip()] = cells[1].strip()

    if args.mappings:
        if not os.path.isfile(args.mappings):
            raise InputMissing("映射表不存在：%s" % args.mappings)
        try:
            universe.table = tinyv2.load(args.mappings, args.source_namespace, args.target_namespace)
            buckets: dict[str, list[str]] = {}
            for source in universe.table.source_names:
                simple = source.rsplit("/", 1)[-1].split("$")[0]
                buckets.setdefault(simple, []).append(source)
            universe.mapping_simple_names = {key: tuple(sorted(value)[:4])
                                             for key, value in buckets.items()}
        except tinyv2.MappingError as failed:
            raise InputMissing(str(failed))
    return universe


def _internal(entry: str) -> str:
    return entry[:-len(".class")] if entry.endswith(".class") else entry


def load_library_namespaces(path: str) -> set[str]:
    """库命名空间清单：`前缀<TAB>理由`。**理由为空的行直接拒绝加载。**

    这张表存在的理由：`org/apache/` 是上游垫片前缀，但它同时是 commons-lang3 / commons-io 的命名空间，
    而这两族是「上游加载器随包发给模组的库」，不是我们要实现的垫片。把两者分开的唯一办法是把
    「哪些前缀属于库」写成数据——写进代码就会变成第二份判据。
    """
    namespaces: set[str] = set()
    if not os.path.isfile(path):
        raise InputMissing("库命名空间清单不存在：%s" % path)
    with open(path, "r", encoding="utf-8") as handle:
        for number, line in enumerate(handle, 1):
            line = line.rstrip("\n")
            if not line.strip() or line.startswith("#"):
                continue
            cells = line.split("\t")
            if len(cells) < 2 or not cells[1].strip():
                raise InputMissing("%s:%d 必须是 前缀<TAB>理由，且理由非空" % (path, number))
            namespaces.add(cells[0].strip())
    return namespaces


# ---------------------------------------------------------------- 制品扫描


class Artifact:
    def __init__(self, path: str) -> None:
        self.path = path
        self.sha = sha256_of(path)
        self.classes: set[str] = set()
        self.refs: dict[str, dict] = {}
        self.targets: dict[str, str] = {}
        self.nested: list[str] = []
        self.unreadable: list[str] = []
        self.namespace_votes = {"intermediary": 0, "mojmap": 0, "other": 0}


def scan_artifact(path: str) -> Artifact:
    artifact = Artifact(path)
    try:
        with zipfile.ZipFile(path) as jar:
            _scan_zip(jar, artifact, path, nested=0)
    except (OSError, zipfile.BadZipFile) as failed:
        raise InputMissing("制品读不动：%s（%s）" % (path, failed))
    return artifact


def _scan_zip(jar: zipfile.ZipFile, artifact: Artifact, label: str, nested: int) -> None:
    names = jar.namelist()
    classes = [name for name in names if name.endswith(".class")]
    # 先把本件的类集合装满：判「制品自己的类」必须先有全集，否则自引用会被判成外部引用
    for name in classes:
        artifact.classes.add(_internal(name))
    for name in classes:
        try:
            info = classfile.parse(jar.read(name))
        except (classfile.ClassFileError, IndexError, KeyError) as failed:
            artifact.unreadable.append("%s!%s: %s" % (os.path.basename(label), name, failed))
            continue
        for ref, facts in info.refs.items():
            slot = artifact.refs.setdefault(ref, {"where": "%s!%s %s" % (
                os.path.basename(label), info.name, facts["where"]), "count": 0})
            slot["count"] += facts["count"]
        for target, where in info.declared_targets:
            artifact.targets.setdefault(target, "%s!%s %s" % (
                os.path.basename(label), info.name, where))
        _vote(artifact, info)
    for name in names:
        if not name.lower().endswith(".jar"):
            continue
        if nested >= 3:
            artifact.unreadable.append("%s!%s: 内嵌容器超过三层，不再展开" % (os.path.basename(label), name))
            continue
        artifact.nested.append("%s!%s" % (os.path.basename(label), name))
        import io
        try:
            with zipfile.ZipFile(io.BytesIO(jar.read(name))) as inner:
                _scan_zip(inner, artifact, label + "!" + name, nested + 1)
        except (OSError, zipfile.BadZipFile) as failed:
            artifact.unreadable.append("%s!%s: 内嵌容器打不开（%s）" % (os.path.basename(label), name, failed))


def _vote(artifact: Artifact, info: classfile.ClassInfo) -> None:
    """命名空间检测：**只投票、不下结论**。票数写在报表里，人选错时能立刻看出来。"""
    for ref in info.refs:
        if not ref.startswith(MC_PREFIXES):
            continue
        leaf = ref.rsplit("/", 1)[-1]
        if leaf.startswith("class_") or "_" in leaf and leaf.rsplit("_", 1)[-1].isdigit():
            artifact.namespace_votes["intermediary"] += 1
        elif leaf[:1].isupper():
            artifact.namespace_votes["mojmap"] += 1
        else:
            artifact.namespace_votes["other"] += 1


# ---------------------------------------------------------------- 判据


class Brothers:
    """同批装载的制品互相提供的类。**这层是加载器眼里真实的世界**：一件制品引用的类，
    可以由另一件制品提供（Fabric API、Architectury 这些「库模组」就是这么工作的）。"""

    def __init__(self) -> None:
        self.by_name: dict[str, set[str]] = {}

    def add(self, artifact: Artifact) -> None:
        for name in artifact.classes:
            self.by_name.setdefault(name, set()).add(os.path.basename(artifact.path))

    def providers(self, name: str) -> set[str]:
        return self.by_name.get(name, set())


class Verdict:
    __slots__ = ("code", "name", "detail", "artifacts")

    def __init__(self, code: str, name: str, detail: str, artifact: str) -> None:
        self.code = code
        self.name = name
        self.detail = detail
        self.artifacts = {artifact}

    def key(self) -> str:
        return self.code + "\t" + self.name


def classify(name: str, own: set[str], universe: Universe, namespace: str,
             roots: set[str] | None = None, siblings: set[str] | None = None) -> tuple[str, str]:
    """一个内部名在这套「世界」里的地位。**顺序即判据**，改顺序等于改结论。"""
    if name in own:
        return "OK_SELF", ""
    if name.startswith(JDK_PREFIXES):
        return "OK_JDK", ""
    if name in universe.host:
        return "OK_HOST", ""
    if siblings:
        return "OK_SIBLING", "由 " + "、".join(sorted(siblings)[:3]) + " 提供"
    if name in universe.libs:
        return "OK_LIB", ""
    for prefix, reason in universe.externals.items():
        if name.startswith(prefix):
            return "OK_EXTERNAL", reason
    # 库命名空间只在「垫片树没有这个类」之后才生效：先答我们的垫片，再答「这是上游随包库」。
    # `org/apache/` 这个前缀同时盖住 log4j（我们的垫片）与 commons-lang3 / commons-io
    # （上游加载器随包发给模组的库），顺序反了就会把「你没把这份库放进 classpath」
    # 误报成「我们缺垫片」——这两件事的处置人完全不同。
    if name.startswith(SHIM_PREFIXES):
        if name in universe.shim_names:
            return "OK_SHIM", ""
        if any(name.startswith(root) for root in universe.library_namespaces):
            return "LIB_ABSENT", "属于上游随包库的命名空间（不是垫片面），但这份库不在给定的 --libs 上"
        if not universe.shim_tree:
            return "SHIM_CLASS_ABSENT", "没给 --shims，垫片树未参与判定（这一条是缺席，不是零覆盖）"
        detail = "垫片树里没有这个类（%d 个垫片类里查不到）" % len(universe.shim_names)
        if name.startswith("net/fabricmc/fabric/"):
            detail += "；这族类由 Fabric API 制品（fabric-api）提供，不是加载器 API 垫片——装载集里没有 fabric-api 时才算缺陷"
        return "SHIM_CLASS_ABSENT", detail
    if universe.table is not None and namespace == universe.source_namespace:
        mapped = universe.table.map_class(name)
        if mapped is not None:
            if mapped in universe.host:
                return "OK_XVER", ""
            return "XVER_TARGET_ABSENT", "映射表说它叫 %s，但目标 jar 里没有（表与 jar 不是同一版）" % mapped
        if name.startswith(MC_PREFIXES):
            return "XVER_CLASS_ABSENT", "表里没有这一行，目标 jar 里也没有：这个类在目标版本里不存在" + _yarn_hint(name, namespace)
    if name.startswith(MC_PREFIXES):
        return "XVER_CLASS_ABSENT", "目标 jar 里没有这个类，且没有可用的映射行" + _yarn_hint(name, namespace)
    if any(name.startswith(root) for root in universe.library_namespaces):
        return "LIB_ABSENT", "属于上游随包库的命名空间，但这份库不在给定的 --libs 上"
    if any(name.startswith(root) for root in universe.lib_roots):
        return "LIB_ABSENT", "命中库的包根，但这份库不在给定的 classpath 上"
    if any(name.startswith(root) for root in (roots if roots is not None else own_roots(own))):
        return "SELF_SCOPE_ABSENT", "与制品自己的类同根，但这一件里没有它（模组少打了一个类）"
    return "UNKNOWN", ""


def _yarn_hint(name: str, namespace: str) -> str:
    """名字不是 intermediary 形态时点出来：那多半是制品字节还带着 yarn 名（没重映射到 intermediary），
    不是「这个版本没有这个类」。两种结论的处置人不同，报表里不许长成一个样子。"""
    leaf = name.rsplit("/", 1)[-1]
    if namespace == "intermediary" and leaf[:1].isupper():
        return "；名字不是 intermediary 形态（`class_*`）——这段字节可能还带着 yarn 名，没重映射到 intermediary"
    return ""


def own_roots(own: set[str]) -> set[str]:
    """制品自己的命名空间根：自己类的**前三段**，且该根下至少有三个自己的类。

    为什么是三段而不是两段：`com/github/` 只有两段，把所有 GitHub 项目算成一家。
    实测 touhoulittlemaid（`com/github/tartaricacid/…`）引用 `com/github/alexthe668/…`（另一个模组）
    时，两段根把对方的类算成「你自己少打了」，一次就造出几百条假发现——**误杀比漏报贵**，
    所以根的粒度宁可细：细了顶多少报几条（落到 UNKNOWN，warn），粗了会把正常模组判红。
    """
    counts: dict[str, int] = {}
    for name in own:
        parts = name.split("/")
        if len(parts) >= 4:
            root = "/".join(parts[:3]) + "/"
            counts[root] = counts.get(root, 0) + 1
    return {root for root, count in counts.items() if count >= 3}


def _outer_resolves(name: str, universe: "Universe", namespace: str) -> tuple[bool, str]:
    """内部类的外层能不能解析：`a/b/Outer$Inner` 里的 `a/b/Outer`。

    返回值第二个是说明（拿到的外层是什么）。支撑「外层在、内层无行」与「整条链都查不到」这两句话——
    它们都记 `XVER_UNCOVERED`，但一个是表的债、一个是命名空间不对，处置人不同。
    """
    if "$" not in name:
        return False, ""
    outer = name.rsplit("$", 1)[0]
    while "$" in outer and outer.rsplit("$", 1)[0]:
        code, _detail = classify(outer, set(), universe, namespace, None)
        if code.startswith("OK_") or universe.table and universe.table.map_class(outer):
            return True, outer
        if outer in universe.host:
            return True, outer
        break
    code, _detail = classify(outer, set(), universe, namespace, None)
    if code.startswith("OK_"):
        return True, outer
    mapped = universe.table.map_class(outer) if universe.table else None
    if mapped:
        return True, mapped
    return False, outer


def classify_target(name: str, universe: "Universe", namespace: str) -> tuple[str, str]:
    """`@Mixin(targets="…")` 里的字符串：**不许把「命名空间不同」判成「类不存在」**。

    <p>Fabric 系制品的 mixin 目标字符串常是**源命名空间**（yarn）的名，运行期由 refmap 重映射：
    `net/minecraft/block/ComposterBlock` 在 mojmap 里叫 `net.minecraft.world.level.block.ComposterBlock`。
    拿 mojmap 表去判它，会把 lithium / c2me / fabric-api 这些正经模组全判成「跨版本缺类」——
    那不是发现，那是拿错尺子。判据分五步，**只有最后一步才叫缺席**：

    1. 在目标命名空间里解析得动 → 正常分档；
    2. `Outer/Inner` 这种斜杠写法换成 `$` 再试；
    3. 外层能解析、内层没有行 → `XVER_UNCOVERED`（表的债，不是模组的债）；
    4. 简称在映射表里存在（只是包不同）→ `XVER_UNCOVERED`（源命名空间名，没有 refmap 不下判决）；
    5. 连简称都找不到 → `XVER_CLASS_ABSENT`：这条注入在目标版本上不会生效。
    """
    if not name.startswith(MC_PREFIXES):
        code, detail = classify(name, set(), universe, namespace, None)
        return code, detail

    code, detail = classify(name, set(), universe, namespace, None)
    if code.startswith("OK_"):
        return code, detail

    parts = name.split("/")
    for cut in range(len(parts) - 1, 1, -1):
        candidate = "/".join(parts[:cut]) + "$" + "$".join(parts[cut:])
        resolved, why = classify(candidate, set(), universe, namespace, None)
        if resolved.startswith("OK_"):
            return resolved, "targets 里用 `Outer/Inner` 写法，规范化为 " + candidate + "｜" + why

    # **内部类一律不判缺席**。理由是可证的：表示同一个内部类，yarn 与 mojmap 在包层就分叉
    # （`net.minecraft.client.world.ClientWorld$ClientEntityHandler` 在 mojmap 里是
    # `net.minecraft.client.multiplayer.ClientLevel$ClientEntityHandler`），而映射表对每一层嵌套
    # 不保证有行。两条解释（命名空间不对 / 表缺行）都指向「我们没看过」，没有一条指向「类不存在」。
    # 于是这一档只给未覆盖——判红的门槛必须比判黄高，否则闸门会被关掉。
    if "$" in name or any("/".join(parts[:cut]) + "$" + "$".join(parts[cut:])
                          for cut in [1] if len(parts) > 2):
        outer_ok, outer = _outer_resolves(name, universe, namespace)
        return "XVER_UNCOVERED", (
            "内部类（`%s`）：外层 `%s` %s；表内内部类行 2649 条不保证覆盖到每一层，"
            "且 Fabric 系制品这段名字可能是 yarn 名——我们没有 refmap，不下判决"
            % (name, outer, "可解析" if outer_ok else "也查不到"))

    leaf = name.rsplit("/", 1)[-1].split("$")[0]
    same_name = universe.mapping_simple_names.get(leaf, ())
    if same_name:
        return "XVER_UNCOVERED", (
            "targets 字符串在 %s 命名空间里查不到，但同简称的类在映射表里存在（%s）"
            "——多半是源命名空间（yarn）名，运行期靠 refmap 重映射；没有 refmap 不下判决"
            % (namespace, "、".join(sorted(same_name)[:2])))
    return "XVER_CLASS_ABSENT", (
        "mixin targets 在任何命名空间里都找不到这个类（简称 `%s` 也不在映射表里）："
        "这条注入在目标版本上不会生效" % leaf)


def judge_artifact(artifact: Artifact, universe: Universe, namespace: str,
                   include_targets: bool, brothers: Brothers | None = None) -> list[Verdict]:
    verdicts: list[Verdict] = []
    names = set(artifact.refs)
    roots = own_roots(artifact.classes)
    for name in sorted(names):
        providers = brothers.providers(name) if brothers else set()
        providers = {provider for provider in providers if provider != os.path.basename(artifact.path)}
        code, detail = classify(name, artifact.classes, universe, namespace, roots, providers)
        if code == "OK_SELF":
            continue
        if code == "XVER_CLASS_ABSENT" and "$" in name:
            # 内部类：表与 jar 对内部类的覆盖不保证到每一层，且 Fabric 系制品的这段名字可能是 yarn 名。
            # 两种解释都指向「我们没看过」，不指向「这个类不存在」——所以不许判红。
            outer_ok, outer = _outer_resolves(name, universe, namespace)
            code = "XVER_UNCOVERED"
            detail = ("内部类 `%s` 无映射行，外层 `%s` %s——需要 refmap 或第二份表才能下判决"
                      % (name, outer, "可解析" if outer_ok else "也查不到（多半是 yarn 名）"))
        where = artifact.refs.get(name, {}).get("where") or ""
        verdicts.append(Verdict(code, name, detail + ("｜证据：" + where if where else ""),
                                os.path.basename(artifact.path)))

    if include_targets:
        for name in sorted(artifact.targets):
            code, detail = classify_target(name, universe, namespace)
            if code == "OK_SELF":
                continue
            if code.startswith("OK_") and code not in ("OK_SELF",):
                verdicts.append(Verdict(code, name, detail + "｜证据：" + artifact.targets[name],
                                        os.path.basename(artifact.path)))
                continue
            verdicts.append(Verdict(code, name, detail + "｜证据：" + artifact.targets[name],
                                    os.path.basename(artifact.path)))
    return verdicts


def judge_shim_closure(universe: Universe) -> list[Verdict]:
    """垫片树内部断链：只用 `import`，不用正文里的全限定写法。

    <p>正文里的写法有两种天然误报：`A.B.C` 可能指的是嵌套类 `A$B$C`，也可能只是静态字段的 owner
    （`ForgeRegistries.BLOCKS`）。实测这两类占了候选表的 18/19，所以正文不当证据——这不是宽容，
    是因为「看起来像类名」和「链接期真的需要这个类」是两句话。
    """
    if not universe.shim_tree:
        return []
    verdicts: list[Verdict] = []
    for dotted in sorted(universe.shim_tree.references):
        if not any("import" in kinds for kinds in universe.shim_tree.references[dotted].values()):
            continue
        sources = universe.shim_tree.references[dotted]
        internal = dotted.replace(".", "/")
        if _resolve_any(dotted, universe):
            continue
        # 垫片断链与制品引用用**同一把尺子**：垫片 import 的可能是 JDK、随包库、
        # 宿主的类，也可能是同族垫片。只有「同族垫片包里没有」才是垫片自己的债；
        # 一个随包库没上 classpath 是 LIB_ABSENT，不是断链——两笔账分开记，处置人不同。
        code, detail = classify(internal, universe.shim_names, universe, "mojmap", None)
        if code in ("OK_HOST", "OK_JDK", "OK_LIB", "OK_SIBLING", "OK_XVER", "OK_SHIM", "OK_SELF"):
            continue
        if code == "SHIM_CLASS_ABSENT":
            code = "SHIM_SELF_ABSENT"     # 同族垫片包里没有 → 我们自己的断链
        # 其余（LIB_ABSENT / UNKNOWN）原样保留：那是「随包库没上 classpath」或「不认识的名字」，
        # 不是垫片断链，处置人不同
        verdicts.append(Verdict(
            code, internal,
            "垫片 %s import 它（%s）%s"
            % ("、".join(sorted(sources)[:3]), BUCKETS[code][1], "｜" + detail if detail else ""),
            "shim-tree"))
    return verdicts


def _resolve_any(dotted: str, universe: Universe) -> bool:
    """点分写法可能是嵌套类：`A.B.C.D` 的二进制名有 2^(n-1) 种可能（每个点都可能是 `$`）。

    只试「全部换成 `/`」会把 `PlayerInteractEvent.LeftClickBlock.Action` 判成不存在，
    而它其实是 `PlayerInteractEvent$LeftClickBlock$Action`——这类误报会让垫片断链那张表没人看。
    """
    parts = dotted.split(".")
    candidates = set()
    for mask in range(1 << max(0, len(parts) - 1)):
        name = parts[0]
        for index, part in enumerate(parts[1:]):
            name += ("$" if mask >> index & 1 else "/") + part
        candidates.add(name)
    return any(candidate in universe.shim_names or candidate in universe.host
               for candidate in candidates)


# ---------------------------------------------------------------- 链接检查


def linkage_check(jar_path: str) -> list[dict]:
    """抽象方法有没有被实现——类级别的链接事实，不是成员面。

    只判**本 jar 内声明的接口**：外部接口（`java.lang.Comparable` 这些）的抽象方法集要看 JDK，
    拿不到就等于瞎判，而瞎判出来的「缺实现」会把这把尺子直接作废。
    """
    infos: dict[str, classfile.ClassInfo] = {}
    with zipfile.ZipFile(jar_path) as jar:
        for name in jar.namelist():
            if not name.endswith(".class"):
                continue
            try:
                info = classfile.parse(jar.read(name))
            except (classfile.ClassFileError, IndexError, KeyError):
                continue
            infos[info.name] = info

    abstract_of: dict[str, dict[tuple[str, str], str]] = {}

    def abstract_methods(name: str, seen: frozenset[str] = frozenset()) -> dict[tuple[str, str], str]:
        if name in abstract_of:
            return abstract_of[name]
        if name in seen or name not in infos:
            return {}
        info = infos[name]
        found: dict[tuple[str, str], str] = {}
        if info.access & 0x0400:  # ACC_ABSTRACT：接口或抽象类
            for member in info.methods:
                if member.access & 0x0400 and not member.access & 0x0008:
                    found[(member.name, member.descriptor)] = name
        for parent in ([info.super_name] if info.super_name else []) + info.interfaces:
            for key, owner in abstract_methods(parent, seen | {name}).items():
                found.setdefault(key, owner)
        abstract_of[name] = found
        return found

    findings: list[dict] = []
    skipped_external = 0
    for name in sorted(infos):
        info = infos[name]
        if info.access & 0x0400 or info.access & 0x0200:  # 抽象类/接口自己不要求实现
            continue
        required: dict[tuple[str, str], str] = {}
        for parent in ([info.super_name] if info.super_name else []) + info.interfaces:
            if parent not in infos:
                skipped_external += 1
                continue
            for key, owner in abstract_methods(parent).items():
                required.setdefault(key, owner)
        if not required:
            continue
        concrete: set[tuple[str, str]] = set()
        current = name
        chain_seen: set[str] = set()
        while current and current in infos and current not in chain_seen:
            chain_seen.add(current)
            for member in infos[current].methods:
                if not member.access & 0x0400:
                    concrete.add((member.name, member.descriptor))
            current = infos[current].super_name
        for (member_name, descriptor), owner in sorted(required.items()):
            if (member_name, descriptor) in concrete:
                continue
            findings.append({
                "class": name,
                "interface": owner,
                "member": member_name + descriptor,
                "detail": "%s 没有实现 %s 的抽象方法 %s%s" % (name, owner, member_name, descriptor),
            })
    return findings


# ---------------------------------------------------------------- 报表


def build_report(verdicts: list[Verdict], artifacts: list[Artifact], universe: Universe,
                 namespace: str, namespace_note: str) -> dict:
    buckets: dict[str, list[dict]] = {}
    counts_all: dict[str, int] = {}
    for verdict in verdicts:
        counts_all[verdict.code] = counts_all.get(verdict.code, 0) + 1
        # 报表只收「发现」。`OK_*` 是「答得上」，把它们铺进桶里会让「发现总数」这个数失去意义；
        # 要看每一条引用的分档，用 `--emit-verdicts` 出全表。
        if BUCKETS[verdict.code][0] == "ok":
            continue
        buckets.setdefault(verdict.code, []).append({
            "name": verdict.name,
            "detail": verdict.detail,
            "artifacts": sorted(verdict.artifacts),
        })
    for entries in buckets.values():
        entries.sort(key=lambda entry: (entry["name"], entry["artifacts"]))
    counts = {code: len(entries) for code, entries in buckets.items()}
    counts_ok = {code: count for code, count in counts_all.items() if BUCKETS[code][0] == "ok"}
    return {
        "format": "classgate-v1",
        "namespace": namespace,
        "namespace.note": namespace_note,
        "universe": universe.describe(),
        "artifacts": [
            {
                "path": os.path.basename(artifact.path),
                "sha256": artifact.sha,
                "classes": len(artifact.classes),
                "refs": len(artifact.refs),
                "targets": len(artifact.targets),
                "nested": artifact.nested,
                "unreadable": artifact.unreadable,
                "namespace.votes": artifact.namespace_votes,
            }
            for artifact in artifacts
        ],
        "counts": counts,
        "counts.ok": counts_ok,
        "counts.total": counts_all,
        "buckets": buckets,
    }


def summary_lines(report: dict) -> list[str]:
    counts = report["counts"]
    ok = report.get("counts.ok", {})
    total = sum(report.get("counts.total", counts).values())
    lines = [
        "classgate artifacts=%d namespace=%s verdicts=%d"
        % (len(report["artifacts"]), report["namespace"], total),
        "classgate shim.absent=%d shim.self-absent=%d xver.absent=%d xver.target-absent=%d"
        " xver.uncovered=%d lib.absent=%d unknown=%d"
        % (counts.get("SHIM_CLASS_ABSENT", 0), counts.get("SHIM_SELF_ABSENT", 0),
           counts.get("XVER_CLASS_ABSENT", 0), counts.get("XVER_TARGET_ABSENT", 0),
           counts.get("XVER_UNCOVERED", 0), counts.get("LIB_ABSENT", 0), counts.get("UNKNOWN", 0)),
        "classgate ok host=%d xver=%d shim=%d lib=%d sibling=%d external=%d jdk=%d"
        % (ok.get("OK_HOST", 0), ok.get("OK_XVER", 0), ok.get("OK_SHIM", 0),
           ok.get("OK_LIB", 0), ok.get("OK_SIBLING", 0), ok.get("OK_EXTERNAL", 0),
           ok.get("OK_JDK", 0)),
    ]
    binding = report.get("version.identity")
    if binding:
        lines.append(
            "classgate version.identity mc=%s identity.sha256=%s host.sha256=%s bound=%s"
            % (binding["mc"], binding["identitySha256"][:12], binding["hostSha256"][:12], binding["boundBy"]))
    return lines


def render_markdown(report: dict) -> str:
    lines = ["# classgate 报表", ""]
    lines += ["```"] + report["universe"] + ["```", ""]
    if report.get("namespace.note"):
        lines += ["命名空间（`" + report["namespace"] + "`）：", "", "```"]
        lines += report["namespace.note"].splitlines()
        lines += ["```", ""]
    lines.append("| 制品 | 类 | 引用 | 目标 | 命名空间票（intermediary/mojmap/other） |")
    lines.append("| --- | --- | --- | --- | --- |")
    for artifact in report["artifacts"]:
        votes = artifact["namespace.votes"]
        lines.append("| %s | %d | %d | %d | %d/%d/%d |" % (
            artifact["path"], artifact["classes"], artifact["refs"], artifact["targets"],
            votes["intermediary"], votes["mojmap"], votes["other"]))
    lines.append("")
    for code in sorted(report["buckets"], key=lambda key: (BUCKETS.get(key, ("", ""))[0], key)):
        entries = report["buckets"][code]
        level, why = BUCKETS.get(code, ("?", "未登记的分档"))
        lines.append("## %s（%d，%s）" % (code, len(entries), level))
        lines.append("")
        lines.append("%s" % why)
        lines.append("")
        lines.append("| 类 | 证据 | 出现在 |")
        lines.append("| --- | --- | --- |")
        for entry in entries[:400]:
            lines.append("| `%s` | %s | %s |" % (
                entry["name"], entry["detail"].replace("|", "\\|"),
                "、".join(entry["artifacts"])))
        if len(entries) > 400:
            lines.append("| … | 另有 %d 条未列出（完整清单在 JSON 里） | |" % (len(entries) - 400))
        lines.append("")
    return "\n".join(lines)


def apply_allowlist(verdicts: list[Verdict], path: str) -> tuple[list[Verdict], dict[str, int]]:
    """豁免表：`code<TAB>类名<TAB>理由`。**理由为空的行直接拒绝加载**。

    为什么理由必填：本仓库的规矩是「豁免要带条款与理由」（`@ExplicitAbstain` 那一档）。
    一张没有理由的豁免表等价于把所有判据都关掉，而报表上看起来一切正常。
    """
    patterns: dict[str, list[str]] = {}
    with open(path, "r", encoding="utf-8") as handle:
        for number, line in enumerate(handle, 1):
            line = line.rstrip("\n")
            if not line.strip() or line.startswith("#"):
                continue
            cells = line.split("\t")
            if len(cells) < 3 or not cells[2].strip():
                raise InputMissing("%s:%d 豁免行必须是 code<TAB>类名<TAB>理由，且理由非空" % (path, number))
            patterns.setdefault(cells[0], []).append(cells[1].strip())
    kept: list[Verdict] = []
    allowed: dict[str, int] = {}
    for verdict in verdicts:
        hit = any(_matches(verdict.name, pattern) for pattern in patterns.get(verdict.code, ()))
        if hit:
            allowed[verdict.code] = allowed.get(verdict.code, 0) + 1
        else:
            kept.append(verdict)
    return kept, allowed


def _matches(name: str, pattern: str) -> bool:
    if pattern.endswith("*"):
        return name.startswith(pattern[:-1])
    return name == pattern


def finding_keys(report: dict, include_warnings: bool) -> set[str]:
    keys: set[str] = set()
    for code, entries in report["buckets"].items():
        if code in ERROR_BUCKETS or (include_warnings and code in WARN_BUCKETS):
            for entry in entries:
                keys.add(code + "\t" + entry["name"])
    return keys


# ---------------------------------------------------------------- 入口


def bind_version_identity(args: argparse.Namespace) -> dict | None:
    """问题 6：把本次扫描的 host/mappings 绑到 contracts/version-identity.json。

    不做「表是一版、jar 是另一版」的静默通过：
      * 读 version-identity.json，取 identities[id=minecraft].version 作为**该表声称的 MC 版本**；
      * 从 --host 文件名里取 MC 版本（如 minecraft-1.20.1-intermediary.jar → 1.20.1），两者不等即拒（退出码 3）；
      * 任一文件读不出、算不出 sha256 也拒（不是跳过）；
      * 返回 {mc, identitySha256, hostSha256, mappingsSha256?, boundBy: "host-jar-name"} 写进报表，供事后对照。
    """
    if not args.version_identity:
        return None
    path = args.version_identity
    if not os.path.isfile(path):
        raise InputMissing("version-identity 文件不存在：%s" % path)
    try:
        with open(path, "rb") as handle:
            raw = handle.read()
        contract = json.loads(raw.decode("utf-8"))
    except (OSError, ValueError) as failed:
        raise InputMissing("version-identity 读不出：%s（%s）" % (path, failed))
    identities = contract.get("identities")
    if not isinstance(identities, list):
        raise InputMissing("version-identity 没有 identities 数组：%s" % path)
    mc_version = None
    for identity in identities:
        if isinstance(identity, dict) and identity.get("id") == "minecraft":
            mc_version = identity.get("version")
            break
    if not isinstance(mc_version, str) or not mc_version:
        raise InputMissing("version-identity 里没有 id=minecraft 的版本：%s" % path)
    match = re.search(r"(?<![0-9.])1\.\d+(?:\.\d+)?(?![0-9.])", os.path.basename(args.host))
    if not match:
        raise InputMissing("--host 文件名里读不出 MC 版本，无法与 version-identity 对照：%s" % args.host)
    host_version = match.group(0)
    if host_version != mc_version:
        raise InputMissing(
            "host jar 是 MC %s，但 version-identity 声称 %s（minecraft）——表与 jar 不是同一版：%s"
            % (host_version, mc_version, path))
    bound = {
        "mc": mc_version,
        "identity": os.path.basename(path),
        "identitySha256": hashlib.sha256(raw).hexdigest(),
        "host": os.path.basename(args.host),
        "hostSha256": sha256_of(args.host),
        "boundBy": "host-jar-name",
    }
    if args.mappings:
        bound["mappings"] = os.path.basename(args.mappings)
        bound["mappingsSha256"] = sha256_of(args.mappings)
    return bound


def run_scan(args: argparse.Namespace) -> int:
    version_binding = bind_version_identity(args)
    universe = load_universe(args)
    paths = list(args.artifact)
    if args.corpus:
        if not os.path.isdir(args.corpus):
            raise InputMissing("语料目录不存在：%s" % args.corpus)
        for name in sorted(os.listdir(args.corpus)):
            if name.endswith(".jar"):
                paths.append(os.path.join(args.corpus, name))
    if not paths:
        raise InputMissing("没有制品：--artifact 或 --corpus 至少给一个")

    artifacts = [scan_artifact(path) for path in paths]
    brothers = Brothers()
    for artifact in artifacts:
        brothers.add(artifact)

    # 每件制品各自判命名空间：真实语料里 Forge 制品是 mojmap、Fabric 制品是 intermediary，
    # 拿一个全局开关套全部，会把一半制品的每条 MC 引用都判成缺席（那不是发现，那是配置错）。
    verdicts: list[Verdict] = []
    notes: list[str] = []
    for artifact in artifacts:
        namespace, note = decide_namespace([artifact], args.namespace)
        notes.append("%s: %s（%s）" % (os.path.basename(artifact.path), namespace, note))
        verdicts.extend(judge_artifact(artifact, universe, namespace, args.mixin_targets, brothers))
    verdicts.extend(judge_shim_closure(universe))
    allowed: dict[str, int] = {}
    if args.allow:
        verdicts, allowed = apply_allowlist(verdicts, args.allow)
    for code, count in sorted(allowed.items()):
        print("classgate allowed %s=%d" % (code, count))
    if args.linkage:
        for path in [args.host] + ([args.shim_jar] if args.shim_jar else []):
            for finding in linkage_check(path):
                verdicts.append(Verdict(
                    "LINKAGE_ABSTRACT_UNIMPLEMENTED", finding["class"],
                    finding["detail"] + "（jar=%s）" % os.path.basename(path),
                    os.path.basename(path)))

    if args.emit_verdicts:
        parent = os.path.dirname(os.path.abspath(args.emit_verdicts))
        os.makedirs(parent, exist_ok=True)
        with open(args.emit_verdicts, "w", encoding="utf-8") as handle:
            handle.write("code\tclass\tartifact\tdetail\n")
            for verdict in sorted(verdicts, key=lambda item: (item.code, item.name, item.artifacts)):
                handle.write("\t".join([verdict.code, verdict.name, ";".join(sorted(verdict.artifacts)),
                                       verdict.detail.replace("\t", " ")]) + "\n")

    report = build_report(verdicts, artifacts, universe,
                          args.namespace if args.namespace != "auto" else "auto", "\n".join(notes))
    if version_binding is not None:
        report["version.identity"] = version_binding
    for line in universe.describe():
        print(line)
    for line in summary_lines(report):
        print(line)
    if args.out:
        os.makedirs(args.out, exist_ok=True)
        with open(os.path.join(args.out, "classgate-report.json"), "w", encoding="utf-8") as handle:
            json.dump(report, handle, ensure_ascii=False, indent=2)
            handle.write("\n")
        with open(os.path.join(args.out, "classgate-report.md"), "w", encoding="utf-8") as handle:
            handle.write(render_markdown(report) + "\n")
        print("classgate wrote %s" % os.path.join(args.out, "classgate-report.json"))

    keys = finding_keys(report, args.strict)
    accrued = 0
    if args.baseline:
        accrued = ratchet(keys, args.baseline, args.update_baseline,
                          input_digest(universe, artifacts))
        if accrued < 0:
            raise InputMissing(
                "基线绑定的输入与本次不一致（宿主/映射表/垫片树/制品有变动）："
                "先确认差异，再 --update-baseline 重写；不许拿旧基线判涨跌")
    return 0 if not keys and not accrued else 1


def input_digest(universe: "Universe", artifacts: list["Artifact"]) -> dict:
    """基线要绑定的输入身份。**没有身份的基线是一句历史**：
    宿主或表换了一份，"涨了 3 条"到底是新缺陷还是新输入，看基线的人分不出来。
    这一条抄的是仓库自己的规矩（`libs/shim-surface/shim-surface-gaps.tsv` 表头：没有两个 sha 的结论不可重新评估）。
    """
    import hashlib
    tree = hashlib.sha256()
    if universe.shim_tree:
        for name, path in sorted(universe.shim_tree.provided.items()):
            tree.update(("%s\t%s\n" % (name, path)).encode("utf-8"))
    return {
        "host": universe.host.sha if getattr(universe, "host", None) else "",
        "mappings": hashlib.sha256(open(universe.table.path, "rb").read()).hexdigest()
        if universe.table else "",
        "shim.tree": tree.hexdigest(),
        "artifacts": {os.path.basename(item.path): item.sha for item in artifacts},
    }


def ratchet(keys: set[str], baseline_path: str, update: bool, digest: dict) -> int:
    """只拦涨：基线里没有的发现算新增；基线里有、这次没有的，打一行 `ratchet stale` 并删掉。"""
    baseline: dict = {"format": "classgate-baseline-v2", "keys": [], "inputs": digest}
    if os.path.isfile(baseline_path):
        with open(baseline_path, "r", encoding="utf-8") as handle:
            baseline = json.load(handle)
    known = set(baseline.get("keys", []))
    # 输入换了就不许拿旧基线判「涨没涨」：那是两个不同问题的答案，混在一起等于没答案。
    if not update and baseline.get("inputs") and baseline["inputs"] != digest:
        return -1
    if not update and not baseline.get("inputs"):
        return -1
    new = sorted(keys - known)
    gone = sorted(known - keys)
    for key in new:
        print("classgate new " + key.replace("\t", " "))
    if gone:
        print("ratchet stale %d 条本次没再出现（修掉了，或改判了）" % len(gone))
        for key in gone[:20]:
            print("ratchet gone " + key.replace("\t", " "))
    if update or not os.path.isfile(baseline_path):
        with open(baseline_path, "w", encoding="utf-8") as handle:
            json.dump({"format": "classgate-baseline-v2", "keys": sorted(keys), "inputs": digest}, handle,
                      ensure_ascii=False, indent=2)
            handle.write("\n")
        print("classgate baseline written %s keys=%d" % (baseline_path, len(keys)))
    return len(new)


def decide_namespace(artifacts: list[Artifact], requested: str) -> tuple[str, str]:
    if requested != "auto":
        return requested, "由 --namespace 指定"
    votes = {"intermediary": 0, "mojmap": 0}
    for artifact in artifacts:
        votes["intermediary"] += artifact.namespace_votes["intermediary"]
        votes["mojmap"] += artifact.namespace_votes["mojmap"]
    total = votes["intermediary"] + votes["mojmap"]
    if total == 0:
        return "mojmap", "检测不到 MC 引用（票数 0），按 mojmap 判并**记为未证**"
    major = "intermediary" if votes["intermediary"] >= votes["mojmap"] else "mojmap"
    minor = "mojmap" if major == "intermediary" else "intermediary"
    note = "检测：%s=%d / %s=%d" % (major, votes[major], minor, votes[minor])
    if votes[minor] and votes[minor] * 20 > total:
        note += "；少数派超过 5%，命名空间不纯，需人工确认（--namespace）"
    return major, note


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description="缺类垫片 / 缺跨版本对应类的构建期闸门")
    parser.add_argument("--artifact", action="append", default=[], help="制品 jar（可重复）")
    parser.add_argument("--corpus", help="语料目录（目录下所有 .jar）")
    parser.add_argument("--host", required=True, help="目标档案的 MC jar（intermediary 名）")
    parser.add_argument("--libs", nargs="*", default=[], help="随包/启动器提供的库 jar")
    parser.add_argument("--mappings", help="Tiny v2 表（默认 mojmap→intermediary）")
    parser.add_argument("--from", dest="source_namespace", default="mojmap")
    parser.add_argument("--to", dest="target_namespace", default="intermediary")
    parser.add_argument("--namespace", default="auto", choices=["auto", "mojmap", "intermediary", "official"])
    parser.add_argument("--shims", help="垫片源码树（src/main/java）")
    parser.add_argument("--mixin-targets", dest="mixin_targets", action="store_true", default=True,
                        help="把 @Mixin(targets=…) 也当成类引用（默认开，与 xver 的 TARGETS 口径一致）")
    parser.add_argument("--no-mixin-targets", dest="mixin_targets", action="store_false",
                        help="只看常量池里的引用，不看 @Mixin 的字符串目标")
    parser.add_argument("--allow", help="豁免表：code<TAB>类名<TAB>理由（理由必填，空理由拒绝加载）")
    parser.add_argument("--library-namespaces", help="库命名空间清单（默认 tools/classgate/library-namespaces.tsv）")
    parser.add_argument("--linkage", action="store_true", help="顺带跑抽象方法实现检查")
    parser.add_argument("--shim-jar", help="编好的垫片 jar（linkage 用）")
    parser.add_argument("--strict", action="store_true", help="未证档（UNKNOWN/LIB_ABSENT）也算发现")
    parser.add_argument("--baseline", help="棘轮基线 JSON")
    parser.add_argument("--update-baseline", action="store_true", help="把本次结果写成新基线")
    parser.add_argument("--out", help="报表输出目录")
    parser.add_argument("--externals", default="",
                        help="外部依赖前缀表（默认读同目录 externals.tsv）：这些类的缺席是设计，不判红")
    parser.add_argument("--version-identity", dest="version_identity", default="",
                        help="contracts/version-identity.json：绑定 host/mappings 的 MC 版本并记 sha256（问题 6）")
    parser.add_argument("--emit-verdicts", default="",
                        help="把**每条**引用连同分档写成 TSV（默认不写：平时只需要发现，不需要全表）")
    return parser


def main(argv: list[str]) -> int:
    parser = build_parser()
    args = parser.parse_args(argv)
    if args.namespace == "official":
        print("classgate-usage --namespace official 需要 official→intermediary 的表；"
              "请用 --from official 并给对应的 --mappings", file=sys.stderr)
        return 2
    try:
        return run_scan(args)
    except InputMissing as failed:
        print("classgate-abort INPUT_UNAVAILABLE %s" % failed)
        return 3


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
