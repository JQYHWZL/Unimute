# 老版本线 · 1.16.5

日期：2026-12-27　范围：与 1.19.2（`docs/version-line-1.19.2.md`）同一套口径、同一套工具。

## 1. 代表版本：1.16.5（Forge 36.2.42 / MC 1.16.5）

选它的理由：1.16.5 是 1.16 线的最后一个正式版，上游映射齐全（Mojang 官方映射 + Fabric intermediary +
MCP `joined.tsrg`），Forge-only 线也能用来校验 1.13–1.16 的「MCP 类名 + legacy SRG 成员名」形态。

**这一版的关键差异（必须先知道）**：1.16.5 是 **1.17 之前**，Forge 制品的类名是 **MCP 名**
（`net/minecraft/block/Block`，见源码补丁与 AT 配置），成员名是 **legacy SRG**（`func_86050_a` / `field_...`）。
Mojang 官方（mojmap）的类名是另一套（`net/minecraft/world/level/block/Block`）。
所以本版比 1.19.2 多出一张 `mcp-srg` 表专门给 AT 面用（见 §1.3），且 `srg` 版本表给的是
official 类名 + legacy SRG 成员名（与 1.19.2 同口径）。

## 2. 已落的面

| 面 | 产物 | 状态 | 依据 |
| --- | --- | --- | --- |
| 版本表 mojmap | `libs/version-tables/1.16.5-mojmap-1f4ba9f7.tsv.gz` | 已落；sha 与 manifest 原登记一致 | `recompute.py`：`match=same`，26910 类 / 67111 成员 / 库 21465 / absent 0 |
| 版本表 intermediary | `libs/version-tables/1.16.5-intermediary-646d6606.tsv.gz` | 已落 | Fabric `mappings.tiny`，mapped 5430 / identity 15 |
| 版本表 srg | `libs/version-tables/1.16.5-srg-f20755f5.tsv.gz` | 已落 | `official-srg-49159666.tiny`（official 类名 + legacy SRG 成员），mapped 55367 |
| 映射表 | `libs/version-tables/1.16.5/maps/` 5 张 + `mcp-srg-d9efd124.tiny` | 已落 | official-mojmap-intermediary / mojmap-intermediary / mojmap-srg / srg-intermediary / official-srg + mcp-srg |
| AT 面 | `libs/version-tables/1.16.5/at/forge-36.2.42-b36d4a51.cfg` | 已落 | 331 条规则（9 类 + 321 成员 + 1 malformed）；`at-surface`：285 条翻到 intermediary、45 `our-table-missing`、1 malformed（见 §1.3） |
| 补丁面 | `libs/version-tables/1.16.5/patch/patched-members-forge-1.16.5-from-patches.tsv` | 源码声明级下界 | 577 个 `.java.patch` → 声明 blurb 241 条（owner 解析 16/241）、unresolved 126、nested/body 59、type_decls 86 |
| 注入点面 | `libs/injection-point-surface/forge/1.16.5.tsv` + `.properties` + `.unresolved.tsv` | 源码补丁归因（`byte_offset` 空） | 453 行、228 未归因（missing 185 / arity-mismatch 42 / unknown-enclosing 1）；189 个目标类、69 个钩子 owner |
| 垫片面基线 | `libs/version-tables/1.16.5/shim/upstream-api-classes.tsv` | 上游类级基线 1213 类 | Forge universal jar 全部类（含 `net/minecraftforge/fml/**` 222 类） |
| 事件面 | `libs/version-tables/1.16.5/shim/upstream-events-1.16.5-forge.tsv` + `event-families.tsv` + `event-missing-classes.tsv` | 上游 349 类；src 里有 99，缺 250 | 判据同 1.19.2 |
| 注册面 | `libs/version-tables/1.16.5/shim/upstream-registries-1.16.5-forge.tsv` + `registry-families.tsv` + `registry-missing-classes.tsv` | 上游 48 类；src 里有 18，缺 30 | 同 1.19.2 |

### 2.1 关于 1.16.5 的「legacy SRG」与 mcp 类名

- MCPConfig 有多个快照：`1.16.5-20210303.130956` 的 `joined.tsrg` 用新 SRG（`m_/f_`），
  `1.16.5-20210115.110354` 用 legacy SRG（`func_/field_`）。Forge 36.2.42 的 AT 与 1.16.5 模组用的
  是 legacy，所以本版 maps 以 **旧快照**为准（`joined.tsrg` 的 sha256 记在 `mojmap-srg-2b224aa7.properties`）。
- `mojmap-srg-2b224aa7.tiny` 的 `members.without.srg.name=8569`（legacy 表的覆盖比新表小，这是上游的形态），
  `srg-intermediary-d67eea4b` 的 class 列是 **MCP 类名**（tsrg1 的目标列就是 MCP 名）。
- 因为 AT 写的是 MCP 类名 + legacy SRG 成员，`at-surface.py` 的「mojmap→srg」第一跳要喂 `mcp-srg-d9efd124.tiny`
  （由 `srg-intermediary` 派生的 MCP 类名 → SRG 对照），读数为 285/331 翻到 intermediary；
  剩下的 45 条 `our-table-missing` 是 legacy SRG 表没收录的成员（上游 MCP 的覆盖缺口，不是我们的表缺行）。
- 同时修了 `at-surface.py` 的 SRG 名判据：原先只认新 SRG（`[fm]_\d+_`），legacy 的 `func_\d+_x` 被当成普通名字，
  于是 `AT_SRG_NAMED` 永远是 0；现在两类都认（1.16.5 读数：`AT_SRG_NAMED=172`、`AT_SRG_NAMED_RESOLVED=131`）。

### 2.2 拿不到的 / 没做的

1. **Forge 1.16.5 patched client jar**：Maven 只有 `-universal.jar` / `-installer.jar`（`-client.jar` 404）；
   字节级补丁面/注入点面做不了（需 JDK + installer binpatch）。
2. **没跑 1.16.5 模组**；没有 1.16.5 profile / `host-jars.json` 条目 / `version-identity` 行（后两者要改
   `contracts/**`，留 `主`）。
3. **FML 拆包 jar**：1.16.5 的 universal jar 已含 `net/minecraftforge/fml/**`（222 类），但 `cpw/mods/**`
   （modlauncher、securejarhandler 等）仍在独立坐标，未下载。
4. **AT 面未接进产品**（`src/main/resources/dev/unimute/host/at/index.txt` 仍只有 1.20.1/1.21.1 两组）。

## 3. 复算

```bash
python tools/version-table/compose-version-maps.py --version 1.16.5 \
  --proguard <client-mappings.txt> --intermediary-tiny <mappings.tiny> \
  --srg-tsrg <joined.tsrg> --out-dir libs/version-tables/1.16.5/maps
python tools/version-table/compose-official-intermediary.py --proguard <client-mappings.txt> \
  --mojmap-intermediary libs/version-tables/1.16.5/maps/mojmap-intermediary-e80f71d8.tiny \
  --version 1.16.5 --out-dir libs/version-tables/1.16.5/maps
python tools/version-table/compose-mapping.py --proguard <client-mappings.txt> \
  --member-names libs/version-tables/1.16.5/maps/mojmap-srg-2b224aa7.tiny \
  --version 1.16.5 --out-dir libs/version-tables/1.16.5/maps
python tools/version-table/remap-jar.py --jar <client.jar> --mapping <mappings.tiny> --out client-intermediary.jar
bash docs/at-assets/extract-forge-at.sh extract <forge-1.16.5-36.2.42-universal.jar> 1.16.5 36.2.42 libs/version-tables/1.16.5/at
python tools/patched-members/from_patches.py --patches <MinecraftForge-1.16.x/patches> \
  --mapping libs/version-tables/1.16.5/maps/mojmap-intermediary-e80f71d8.tiny \
  --mc-version 1.16.5 --loader forge --loader-version 36.2.42 \
  --out libs/version-tables/1.16.5/patch/patched-members-forge-1.16.5-from-patches.tsv
python tools/surface-family-sweep/legacy.py --version 1.16.5 --loader forge \
  --universal-jar <forge-1.16.5-36.2.42-universal.jar> --out-dir libs/version-tables/1.16.5/shim
```

上游输入与 sha256：

| 输入 | 来源 | sha256 |
| --- | --- | --- |
| 1.16.5 client.jar | `https://piston-data.mojang.com/v1/objects/37fd3c90…/client.jar` | 见 manifest 1.16.5 条目 |
| 1.16.5 client-mappings.txt | `https://piston-data.mojang.com/v1/objects/374c6b78…/client.txt` | 见 manifest |
| Fabric intermediary 1.16.5 | `https://maven.fabricmc.net/net/fabricmc/intermediary/1.16.5/intermediary-1.16.5-v2.jar` | mappings.tiny `7b96416b…` |
| MCP config 1.16.5（legacy） | `https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_config/1.16.5-20210115.110354/mcp_config-1.16.5-20210115.110354.zip` | joined.tsrg `ecf20778…` |
| Forge 36.2.42 universal | `https://maven.minecraftforge.net/net/minecraftforge/forge/1.16.5-36.2.42/forge-1.16.5-36.2.42-universal.jar` | `e30870c4…` |
| Forge 1.16.x 源码树 | `MinecraftForge/MinecraftForge` 分支 `1.16.x` | 全树 tar 见下载记录 |
