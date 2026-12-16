#!/usr/bin/env python3
"""membernames —— forge/neoforge 上游**成员名**的 SRG → intermediary 两跳。

**状态：保留、不参与生成。** 项目经理裁定：成员名查询的唯一实现归 `preflight/host` 的
`MappingLibrary`（只读 CLI `MappingLookupMain`，176 在加），生成器届时用 subprocess 调它。
在此之前本文件**不许扩功能**，也不许被 `make_shims` 引用——两套映射判据一定会分叉。
下面这份实现只是把两跳的语义写清楚，供 CLI 落地后对照。

为什么需要它（实测出来的，不是推的）：forge universal jar 是「mojmap 类名 + SRG 成员名」的混血
——`QuadBakingVertexConsumer.class` 里类型是 `net/minecraft/core/Direction`，成员却是 `m_137469_`。
只按 `mojmap→intermediary` 映类名，成员名原样留下，后果有两层：

1. **编译层**：垫片 `implements class_4588` 却声明 `m_xxxxx_()`，MC 接口要的是 `method_35666()`，
   javac 报「不是抽象的, 并且未覆盖 … 中的抽象方法」（实测这一族占剩余错误的大头）；
2. **运行期**：垫片字节不经投影（走 `HostClassLoader.shimBytes`），SRG 名在宿主里就是死引用 → `NoSuchMethodError`。

跳法（三张表都在 `libs/maps/`，不需要新数据）：
   成员 (owner_mojmap, name_srg, desc_mojmap)
   → `mojmap-srg` 反查 → name_mojmap
   → `mojmap-intermediary` 成员列 → name_intermediary

为什么要反查而不是直接读 `srg-intermediary`：那张表的 owner 键在 **srg 类名**空间
（`net/minecraft/src/C_3083_`），要拿它得再跳一次类名；而 `mojmap-srg` + `mojmap-intermediary`
的键都落在 mojmap 空间，与上游 jar 里的类名一致，少一次换算就少一处错配。

**待替换**：176 的 `MappingLibrary`（分支 `maps/library-phase1`）落地后，这个类应整体换成它的视图；
本文件只保留「两跳语义」，不承担表格式解析的长期维护。它只有 `make_shims` 一个消费方。
"""

from __future__ import annotations

SRG_NAME = ("m_", "f_")


def looks_srg(name: str) -> bool:
    """`m_12345_` / `f_6789_`：上游 jar 里未映射的 SRG 成员名。"""
    return (name.startswith(SRG_NAME[0]) or name.startswith(SRG_NAME[1])) and name.endswith("_")


class _Tiny:
    """tiny v2 的最小读取器：只要「类行」与「成员行的名字列」。"""

    def __init__(self, path: str, source: str, target: str) -> None:
        self.class_to_target: dict[str, str] = {}
        self.members: dict[tuple[str, str, str], str] = {}
        source_index = target_index = -1
        owner = ""
        with open(path, encoding="utf-8") as handle:
            header = handle.readline().rstrip("\n").split("\t")
            namespaces = header[3:]
            if source not in namespaces or target not in namespaces:
                raise SystemExit("%s: 命名空间 %r/%r 不在表头 %r 里" % (path, source, target, namespaces))
            source_index = namespaces.index(source)
            target_index = namespaces.index(target)
            for line in handle:
                cells = line.rstrip("\n").split("\t")
                if cells[0] == "c":
                    owner = cells[1 + source_index]
                    target_name = cells[1 + target_index]
                    self.class_to_target[owner] = target_name
                elif not cells[0] and len(cells) > 3 and cells[1] in ("m", "f") and owner:
                    # 成员行以制表符开头：['', 'm'|'f', 描述符, 各命名空间的名字...]
                    desc = cells[2]
                    name = cells[3 + source_index]
                    mapped = cells[3 + target_index]
                    self.members[(owner, name, desc)] = mapped


class MemberNames:
    def __init__(self, mojmap_srg: str, mojmap_intermediary: str) -> None:
        self.to_srg = _Tiny(mojmap_srg, "mojmap", "srg")
        self.to_intermediary = _Tiny(mojmap_intermediary, "mojmap", "intermediary")
        # 键**不带 owner**：SRG 名是 Forge 构建期给「被重命名的 MC 成员」起的，Forge 自己的类
        # （`net/minecraftforge/**`）在两张表里都没有类行。实测：以 (srg 名, 描述符) 为键共 72760 键、
        # 零歧义；以 (mojmap 名, 描述符) 为键有 4489 组歧义——那些记成 ambiguous，整类跳过并进 worklist。
        self.srg_to_mojmap: dict[tuple[str, str], str] = {}
        self.mojmap_to_inter: dict[tuple[str, str], str | None] = {}
        collisions: set[tuple[str, str]] = set()
        for (_owner, name, desc), srg_name in self.to_srg.members.items():
            key = (srg_name, desc)
            seen = self.srg_to_mojmap.get(key)
            if seen is not None and seen != name:
                collisions.add(key)
                continue
            self.srg_to_mojmap[key] = name
        for key in collisions:
            self.srg_to_mojmap.pop(key, None)
        ambiguous: set[tuple[str, str]] = set()
        for (_owner, name, desc), mapped in self.to_intermediary.members.items():
            key = (name, desc)
            seen = self.mojmap_to_inter.get(key)
            if seen is not None and seen != mapped:
                ambiguous.add(key)
                continue
            self.mojmap_to_inter[key] = mapped
        for key in ambiguous:
            self.mojmap_to_inter[key] = None
        self.ambiguous_keys = len(ambiguous)
        self.hits = 0
        self.misses: set[str] = set()

    def member(self, owner: str, name: str, desc: str) -> str | None:
        """(owner, 成员名, mojmap 描述符) → intermediary 成员名；非 SRG 名原样返回。"""
        if not looks_srg(name):
            return name
        mojmap_name = self.srg_to_mojmap.get((name, desc))
        if mojmap_name is not None:
            scoped = self.to_intermediary.members.get((owner, mojmap_name, desc))
            if scoped is not None:
                self.hits += 1
                return scoped
            unscoped = self.mojmap_to_inter.get((mojmap_name, desc))
            if unscoped is not None:
                self.hits += 1
                return unscoped
        self.misses.add("%s#%s%s" % (owner, name, desc))
        return None

