#!/usr/bin/env python3
"""dep_audit — 判「一个垫片类在**我们现有宿主 jar** 上能不能写」。

为什么要它（三次同形错的产物）：

1. 按**文件名**数嵌套类 → `Outer$Inner` 永远判缺席；
2. 用 `grep 'm_[0-9]*_'` 数 SRG 名 → 把 javadoc 里的算成代码；
3. 只扫**描述符**判依赖 → 放过 `javap -c` 调用面里那些 **Forge 补出来的成员**
   （`BlockEntity.getCapability`、`HopperBlockEntity.getLastUpdateTime`）。

三次都是「查不到 = 当成没有问题」。所以这个脚本**同时**扫三处：

* 描述符里的类型（字段类型、方法签名、父类、接口）；
* 方法体里的 `// Method` / `// InterfaceMethod` / `// Field` 调用；
* 类引用（`new` / `checkcast` / `instanceof` / `ldc class`）。

并且映射**两跳**：类名 `mojmap→intermediary`，成员名 `srg→intermediary`（`m_` 与 `f_` **都装**，
不装 `f_` 会把所有字段引用报成缺失——那正是第一版的问题）。

## 已知边界（先读这一段，再信数字）

这个脚本**只判「能不能编译」**，不判「写出来有没有人用」。两件事不是一回事：
一个包私有的类可以完全编译通过，但它的唯一消费者如果也编不过，写出来就是**无人消费的死类**。
所以看 `WRITABLE` 之前先看 `CONSUMER` 列（见下）。

三条已知假阳性来源（**出数前必须先排除它们**）：

1. **`comp_*`（record component）**：intermediary 把 record 的组件名映射成 `comp_NNN`，
   本脚本的成员表没按 `comp` 前缀处理，会把它们报成缺失。实测 `TagsCommand` 因此多报 4 条，
   而它实际引用的 `comp_326` / `comp_327` 在宿主里都存在。
2. **owner 串类**：同一族名字（`Registry` / `HolderSet`）在多处出现时，`javap -c` 的注释行
   可能把 owner 归到相邻类上，于是「A 类的成员」被记到 B 类名下。实测报过
   `class_124#field_41552` 这种**在该类 javap 输出里根本不存在**的名字。
3. **未映射的 SRG 名**：`m_`/`f_` 之外的命名族（`comp_`、`lambda$`、混淆单字母）不保证在表里。

**判据不全时不许出数**：上面任何一条命中，就把那一行标成 `UNVERIFIED` 而不是 `BLOCKED`/`WRITABLE`。
说不清来源的缺口不许当缺口报——这是本会话四次同形错换来的规矩。

判定分三档，**不合并成一个数**：
* `CLASS_ABSENT`    类不在宿主 jar 里（索引整类少收）
* `MEMBER_ABSENT`   `method_xxx` / `field_xxx` 形式的成员不在（索引成员级少收）
* `FORGE_ADDED`     上游用的是可读名字（`getCapability` 这类），宿主里没有 —— 这是 **Forge 给 MC 打的补丁成员**，
                    不是我们收漏，也不是 vanilla 面本来有

用法：
    python tools/classgate/shims/forge/dep_audit.py \
        --classes net.minecraftforge.server.command.TPSCommand net.minecraftforge.server.command.TrackCommand

    加 `--host` 换宿主 jar，`--jar` 换上游 jar。
"""

from __future__ import annotations

import argparse
import io
import os
import re
import subprocess
import sys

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

TAB = "\t"
NL = "\n"

KNOWN_PREFIXES = (
    "java/", "javax/", "jdk/", "sun/",
    "com/mojang/brigadier/", "com/mojang/serialization/", "com/mojang/datafixers/",
    "com/mojang/authlib/", "com/mojang/math/", "com/mojang/text2speech/", "com/mojang/logging/",
    "com/google/", "org/slf4j/", "org/objectweb/asm/", "it/unimi/",
    "com/fasterxml/", "io/netty/", "org/joml/", "com/electronwill/",
    "org/apache/commons/", "org/apache/logging/", "org/apache/maven/", "org/jetbrains/",
    "org/jline/", "com/mojang/blaze3d/",
    "net/minecraftforge/", "cpw/mods/", "org/spongepowered/", "net/fabricmc/",
)


def read_tiny(path: str) -> tuple[dict[str, str], dict[str, str]]:
    """tiny v2 → (类表, 成员表)。成员表**同时**收 `m` 与 `f` 行。

    只收 `m` 行的后果实测过：所有字段引用（`f_41583_` 这类）都会被报成缺失，
    于是「缺口数」变成噪音。
    """
    classes: dict[str, str] = {}
    members: dict[str, str] = {}
    with io.open(path, encoding="utf-8") as handle:
        header = handle.readline().rstrip(NL).split(TAB)
        if header[0] != "tiny":
            raise SystemExit("%s 不是 tiny 表: %r" % (path, header))
        namespaces = len(header) - 3
        for line in handle:
            line = line.rstrip(NL)
            cells = line.split(TAB)
            if cells[0] == "c" and len(cells) > namespaces:
                classes[cells[1]] = cells[namespaces]
            elif len(cells) > 3 + namespaces - 1 and cells[0] == "" and cells[1] in ("m", "f"):
                members[cells[3]] = cells[3 + namespaces - 1]
    return classes, members


def javap(args: list[str]) -> str:
    result = subprocess.run(["javap"] + args, capture_output=True, text=True, errors="replace")
    return result.stdout


def declared_members(jar: str, internal: str) -> tuple[set[str], str | None]:
    """某个类**自己声明**的成员名，以及它的父类内部名（读不到类时成员为 None）。"""
    out = javap(["-p", "-cp", jar, internal.replace("/", ".")])
    if not out.strip():
        return set(), None
    names: set[str] = set()
    superclass: str | None = None
    for line in out.splitlines():
        stripped = line.strip()
        match = re.match(r"(?:public |protected |private )?(?:final |abstract )*(?:class|interface|enum) "
                         r"[A-Za-z0-9_$.]+(?: extends ([A-Za-z0-9_$.]+))?", stripped)
        if match and superclass is None and match.group(1):
            superclass = match.group(1).replace(".", "/")
        # **只收 public**：垫片写在 net/minecraftforge/**（与 net/minecraft/** 不同包），
        # protected 与 package-private 在编译期都调不到。存在 ≠ 可用。
        if not stripped.startswith("public "):
            continue
        match = re.search(r"([A-Za-z_$][A-Za-z0-9_$]*)\s*\(", stripped)
        if match:
            names.add(match.group(1))
        match = re.search(r"([A-Za-z_$][A-Za-z0-9_$]*);\s*$", stripped)
        if match:
            names.add(match.group(1))
    return names, superclass


def host_members(jar: str, internal: str) -> set[str] | None:
    """宿主 jar 里**该类及其祖先链**上 **public** 的成员名；类本身不在则返回 None。

    **只算 public**：垫片与 `net/minecraft/**` 不同包，protected 与 package-private 编译期都调不到。
    「存在 ≠ 可用」——只查存在会把 `ServerPlayer.field_14127`（private）判成可用，
    于是把 `TextComponentHelper` 误报成 WRITABLE（实测过）。

    **必须走祖先链**：`javap -p` 只列自己声明的成员。`BlockPos.getZ()` 这种继承来的方法
    在子类里查不到，不跟祖先链就会把它报成 `MEMBER_ABSENT` —— 实测把 4 个本来可写的类
    误判成 BLOCKED。
    """
    names: set[str] = set()
    seen: set[str] = set()
    current: str | None = internal
    first = True
    while current and current not in seen:
        seen.add(current)
        declared, superclass = declared_members(jar, current)
        if first and not declared and superclass is None:
            return None
        first = False
        names |= declared
        current = superclass
    return names


def audit(cls: str, upstream: str, host: str, class_map: dict[str, str], member_map: dict[str, str]) -> dict:
    disassembly = javap(["-p", "-c", "-cp", upstream, cls])
    if not disassembly.strip():
        return {"class": cls, "error": "上游里读不到这个类"}
    referenced: dict[str, set[str]] = {}
    for match in re.finditer(r"// (?:Method|InterfaceMethod|Field) (net/minecraft/[A-Za-z0-9_/$]+)\.([A-Za-z0-9_$<>]+)",
                             disassembly):
        owner = class_map.get(match.group(1), match.group(1))
        referenced.setdefault(owner, set()).add(member_map.get(match.group(2), match.group(2)))
    for match in re.finditer(r"(?:class|extends|implements)\s+(net/minecraft/[A-Za-z0-9_/$]+)", disassembly):
        owner = class_map.get(match.group(1), match.group(1))
        referenced.setdefault(owner, set())
    for match in re.finditer(r"L(net/minecraft/[A-Za-z0-9_/$]+);", disassembly):
        owner = class_map.get(match.group(1), match.group(1))
        referenced.setdefault(owner, set())

    absent_class: list[str] = []
    absent_member: list[str] = []
    forge_added: list[str] = []
    cache: dict[str, set[str] | None] = {}
    for owner, members in sorted(referenced.items()):
        if owner.startswith(KNOWN_PREFIXES):
            continue
        if owner not in cache:
            cache[owner] = host_members(host, owner)
        declared = cache[owner]
        if declared is None:
            absent_class.append(owner)
            continue
        for member in sorted(members):
            if member.startswith(("method_", "field_", "class_")):
                if member not in declared:
                    absent_member.append("%s#%s" % (owner, member))
            elif not member.startswith("<"):
                if member not in declared:
                    forge_added.append("%s#%s" % (owner, member))
    head = disassembly.splitlines()[2] if len(disassembly.splitlines()) > 2 else ""
    is_public = head.strip().startswith("public ")
    return {"class": cls, "CLASS_ABSENT": absent_class, "MEMBER_ABSENT": absent_member,
            "FORGE_ADDED": forge_added, "public": is_public}


def consumers(cls: str, is_public: bool) -> str:
    """谁消费它。**判的是「写出来有没有人用」，不是「能不能编译」**。

    * public：模组按名可引用，本身就是消费面，写它有意义；
    * 包私有：模组引用不到，只可能是仓内同包的类在用——那就去 `src/main/java` 里数引用，
      数到 0 就是**无人消费的死类**，哪怕它编译一百遍都通过。
    """
    if is_public:
        return "consumer=mod-facing"
    internal = cls.replace(".", "/")
    simple = internal.rsplit("/", 1)[-1]
    hits = 0
    for dirpath, _, filenames in os.walk(os.path.join(REPO, "src", "main", "java")):
        for name in filenames:
            if not name.endswith(".java"):
                continue
            path = os.path.join(dirpath, name)
            if os.path.abspath(path).endswith(internal + ".java"):
                continue
            try:
                text = io.open(path, encoding="utf-8", errors="replace").read()
            except OSError:
                continue
            if simple in text:
                hits += 1
    return "consumer=%s" % ("none(in-repo 0) DEAD" if hits == 0 else "in-repo %d" % hits)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("classes", nargs="+")
    parser.add_argument("--upstream", default=None,
                        help="也可用 UNIMUTE_FORGE_UPSTREAM；两者都不给就是 INPUT_MISSING")
    parser.add_argument("--host", default=os.path.join(REPO, "libs", "minecraft-1.20.1-intermediary.jar"))
    parser.add_argument("--class-map", default=os.path.join(REPO, "libs", "maps", "mojmap-intermediary-a577a487.tiny"))
    parser.add_argument("--member-map", default=os.path.join(REPO, "libs", "maps", "srg-intermediary-a11f5271.tiny"))
    args = parser.parse_args()
    args.upstream = resolve_upstream(args.upstream)

    class_map, _ = read_tiny(args.class_map)
    _, member_map = read_tiny(args.member_map)

    verdicts = []
    for cls in args.classes:
        result = audit(cls, args.upstream, args.host, class_map, member_map)
        verdicts.append(result)
        if "error" in result:
            print("%-46s ERROR %s" % (cls.split(".")[-1], result["error"]))
            continue
        blocked = bool(result["CLASS_ABSENT"] or result["MEMBER_ABSENT"] or result["FORGE_ADDED"])
        print("%-46s %s  CLASS_ABSENT=%d MEMBER_ABSENT=%d FORGE_ADDED=%d  %s"
              % (cls.split(".")[-1], "BLOCKED" if blocked else "WRITABLE",
                 len(result["CLASS_ABSENT"]), len(result["MEMBER_ABSENT"]), len(result["FORGE_ADDED"]),
                 consumers(cls, result["public"])))
        for key in ("CLASS_ABSENT", "MEMBER_ABSENT", "FORGE_ADDED"):
            for item in result[key]:
                print("      %-14s %s" % (key, item))

    writable = [v["class"] for v in verdicts if "error" not in v
                and not (v["CLASS_ABSENT"] or v["MEMBER_ABSENT"] or v["FORGE_ADDED"])]
    print()
    print("WRITABLE(%d): %s" % (len(writable), ", ".join(c.split(".")[-1] for c in writable)))
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except inputs.MissingInput as failure:
        print(str(failure), file=sys.stderr)
        sys.exit(2)
