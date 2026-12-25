# NeoForge 1.21.1 垫片现状（2026-12-26）

## 已接线：`net/neoforged/**` 按目标版本线开

- `HostClassLoader.shimPrefixesFor(targetMcVersion)`：1.20.1 目标只用基准 `SHIM_PREFIXES`（不含 `net/neoforged/`）；
  1.21.1 目标（`NEOFORGED_SHIM_LINES`）在基准表后追加 `net/neoforged/`。
- 三类 `open*` 工厂默认取 `Versions.minecraft()`（1.20.1）；`openWithParent(..., targetMcVersion)` 是夹具入口。
- `HostClassLoader` 里 `builtinBytes` / `shim.bytes=` 诊断行走实例的 `shimPrefixes`，不再读静态表。
- 用例：`src/test/java/dev/unimute/host/NeoForgedShimLineTest.java`
  （1.20.1 目标解析 `net.neoforged.neoforge.common.IOUtilities` 得 `ClassNotFoundException`；1.21.1 目标解析成功且由宿主加载器定义）。

## 仍是空壳的成员（316 条 / 58 个类）

`libs/neoforge-1211-hook-backlog.tsv` 逐条列出（owner / method / upstream 行号 / 阻塞类型）。
按上游 1.21.1 方法体依赖分桶：

| 阻塞类型 | 条数 | 说明 |
| --- | ---: | --- |
| `event-dispatch` | 197 | 方法体是 `NeoForge.EVENT_BUS.post(new XxxEvent(...))` 或 `ModLoader.postEvent(...)`：需要事件类 + 事件总线，上游 221 个事件类目前只建了 26 个 |
| `event-types` | 6 | 方法体引用事件类型（不经 EVENT_BUS） |
| `subsystem-state` | 113 | 需要上游的子系统状态（注册表 / 附件 / 网络载荷 / 渲染类型缓存等），目前只有类型壳 |

口径：这些成员**仍是债**（`SHIM_MEMBER_UNIMPLEMENTED` 的空壳不算交付）。真实现要先补事件面与注册面
（`net/neoforged/neoforge/event/**` 221 类、`/registries/` 57 类）。
