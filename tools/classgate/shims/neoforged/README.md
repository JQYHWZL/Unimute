# net/neoforged 命名空间 × MC 版本线：判定表

**结论一句话**：`net.neoforged` 命名空间**不属于 1.20.1 线**。1.20.1 的 NeoForge 是 Forge 的软分叉，
包名仍是 `net.minecraftforge`；`net.neoforged` 从 1.21.1 线才成为真实命名空间。所以这 6 个垫片
**不在 1.20.1 线上真建**，登记为「1.20.1 线不存在，属于 1.21.1 线」。

## 我拿到的原文（今天复算，不是转述）

四处互相独立的证据，全部可复算：

| # | 证据 | 原文 / 命令输出 |
| --- | --- | --- |
| 1 | NeoForge 本体 1.20.1 源码树 | `GET https://api.github.com/repos/neoforged/NeoForge/git/trees/1.20.1?recursive=1` → `total java 826`、`net/neoforged 0`、`net/minecraftforge 826` |
| 2 | FancyModLoader 1.20.1 源码树 | 同法 `repos/neoforged/FancyModLoader/git/trees/1.20.1` → `total java 173`、`net/neoforged 0`、`net/minecraftforge 173` |
| 3 | FancyModLoader 1.21.1 源码树（对照） | `repos/neoforged/FancyModLoader/git/trees/1.21.1` → `total java 234`、`net/neoforged 221`、`net/minecraftforge 0` |
| 4 | NeoForge 本体 1.21.1（对照） | `repos/neoforged/NeoForge/git/trees/1.21.1` → `total java 1311`、`net/neoforged 1311`、`net/minecraftforge 0` |

仓内已有的两条同向证据：

- `tools/classgate/upstream/manifest.tsv:19`：`"NeoForge 1.20.1 的 FML：**包名仍是 net.minecraftforge/fml**（源码全树 173 个 java 无一在 net/neoforged 下）"`
- `tools/classgate/upstream/manifest.tsv:20`：`"NeoForge 1.20.1 本体：653 个 java 全在 net/minecraftforge 下；build.gradle:249 依赖 net.minecraftforge:forgespi"`
- `libs/shim-upstream-surface-fe28d5b9.tsv.gz`（25 只真实上游 jar、3932 个类）里 `^net/neoforged` 命中 **0**。
- `contracts/version-identity.json` 的 `neoforge` 身份：`"1.20.1 一代的 NeoForge 仍以 net.neoforged:forge 发布……从 1.20.2 起才换包名"`。

## 排除了哪些「假缺口」解释

1. **不是「我们查不到」**：6 个类在仓里存在（`src/main/java/net/neoforged/**` 6 个文件），
   所以「缺席」不是索引/扫描没取到，而是**这条版本线上游本来就没有这个命名空间**。
2. **不是「判据错」**：判据是「真实上游源码树里有没有这个包」，不是我们的映射表或投影。
3. **语料不允许反推**：`src/test/java/dev/unimute/convert/ForgeLineGapTest.java:13` 记着
   「45 件里真引用 `net/neoforged` 的只有 2 件（BadOptimizations、ModernFix）」——那两件是**探针式**引用
   （反射字符串形态），恰是 `convert/ForgeLineGap` 设计的对象；它们不构成「1.20.1 需要这 6 个类」。
4. **一条没能取到的证据**：`maven.neoforged.net` 在本机连不上
   （`curl: (28) Failed to connect to maven.neoforged.net port 443 after 21989 ms`），
   所以「拿真实 1.20.1 NeoForge jar 数一遍类」这一格**未取到**，不作为依据。

## 逐类判定

见 `DECISIONS.tsv`。6 行全部是 `absent-in-1.20.1` / `belongs-to=1.21.1`。

## 处置（Captain 2026-12-16 裁定：B 移除）

- **1.20.1 线：已移除**。`src/main/java/net/neoforged/**` 6 个文件删除；`HostClassLoader.SHIM_PREFIXES`
  去掉 `net/neoforged/`；`HostShimSourceTest` 的 `REPRESENTATIVE` 去掉该前缀项（该表逐项断言「读得到字节」，
  类删了还留着这一项就是一条必红的残留）。理由：桩留在 1.20.1 产物里会让 NeoForge 制品被当成 Forge 料接走、
  装载成功、运行期 `NoClassDefFoundError`，而报错指向模组——**把我们的债记成制品缺陷**，比直接拒绝贵一档。
- **同一处的前缀表还有第二份**，属 L3 路径，本线程未动：`preflight/host/HostIndexJarBuilder.java:113` 的
  `SHIM_PREFIXES` 仍含 `net/neoforged/`。两份表口径不一致要在 L3 侧跟进（只影响「需不需要垫片」的分类，
  不影响字节来源）。
- **1.21.1 线**：真建，按 1.21.1 上游面（`tools/classgate/upstream/manifest.tsv:21`：`net/neoforged/fml(194)`、
  `net/neoforged/neoforgespi(27)`；本体 `net/neoforged/neoforge(956)`）。这条线要求真实的
  1.21.1 上游字节，本轮**未取到 jar**（maven 不可达），所以只登记面，不落代码。
