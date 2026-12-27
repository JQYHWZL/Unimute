# 老版本线 · 1.14.4

日期：2026-12-27　范围：与 1.19.2 / 1.16.5 同一套口径、同一套工具。

## 1. 代表版本：1.14.4（Forge 28.2.26 / MC 1.14.4）

选它：1.14.4 是 Mojang **第一次**发布官方 mappings 的版本（`client_mappings` 自 1.14.4 起才有），
也是 Fabric loader/API 起步的版本（1.14+），Forge 侧仍是 **MCP 类名 + legacy SRG 成员名**（1.17 之前）。

## 2. 已落的面

| 面 | 产物 | 状态 | 依据 |
| --- | --- | --- | --- |
| 版本表 mojmap | `libs/version-tables/1.14.4-mojmap-09699e04.tsv.gz` | 已落；sha 与 manifest 原登记一致 | `recompute.py`：`match=same`，25660 类 / 57358 成员 / 库 20684 / absent 0 |
| 版本表 intermediary | `libs/version-tables/1.14.4-intermediary-9a37c6ce.tsv.gz` | 已落 | Fabric `mappings.tiny`，mapped 4893 / identity 83 |
| 版本表 srg | `libs/version-tables/1.14.4-srg-dc9ce40f.tsv.gz` | 已落 | `official-srg-2e05e755.tiny`（official 类名 + legacy SRG 成员），mapped 44884 |
| 映射表 | `libs/version-tables/1.14.4/maps/` 5 张 + `mcp-srg-84172bfd.tiny` | 已落 | 与 1.16.5 同形（前五张照搬 1.19.2 口径，`mcp-srg` 给 AT 第一跳） |
| AT 面 | `libs/version-tables/1.14.4/at/forge-28.2.26-0a3689fe.cfg` | 已落 | 181 条规则（12 类 + 168 成员 + 1 malformed）；`at-surface`：144 条翻到 intermediary、36 `our-table-missing`、1 malformed；`AT_SRG_NAMED=138`、`resolved=104` |
| 补丁面 | `libs/version-tables/1.14.4/patch/patched-members-forge-1.14.4-from-patches.tsv` | 源码声明级下界 | 526 个 `.java.patch` → 声明 184 条（owner 解析 17/184）、unresolved 102、nested/body 55、type_decls 78 |
| 注入点面 | `libs/injection-point-surface/forge/1.14.4.tsv` + `.properties` + `.unresolved.tsv` | 源码补丁归因（`byte_offset` 空） | 395 行、201 未归因（missing 177 / arity-mismatch 23 / unknown-enclosing 1）；158 个目标类、63 个钩子 owner |
| 垫片面基线 | `libs/version-tables/1.14.4/shim/upstream-api-classes.tsv` | 上游类级基线 1202 类 | Forge universal jar 全部类（含 `net/minecraftforge/fml/**` 240 类） |
| 事件面 | `libs/version-tables/1.14.4/shim/upstream-events-1.14.4-forge.tsv` + `event-families.tsv` + `event-missing-classes.tsv` | 上游 338 类；src 里有 89，缺 249 | 判据同 1.19.2 |
| 注册面 | `libs/version-tables/1.14.4/shim/upstream-registries-1.14.4-forge.tsv` + `registry-families.tsv` + `registry-missing-classes.tsv` | 上游 43 类；src 里有 18，缺 25 | 同 1.19.2 |

### 2.1 1.14.4 的特有形态

- MCPConfig 只有 `1.14.4-20201018.162339`（且 `joined.tsrg` 是 **tsrg1**：无头行、行尾没有 id 列）。
  `compose-version-maps.py` 的 `read_tsrg2` 现在两代 tsrg 都能读（判据是第二列是否以 `(` 开头）。
- 1.14.4 的 mojmap 类名与 MCP 类名差得很远（`net/minecraft/client/renderer/Quaternion` 等），
  所以和 1.16.5 一样：AT / 源码补丁 / 注入点面走 **MCP 名 + legacy SRG**，`mcp-srg` 表是第一跳。
- `mojmap-srg-145dfc87.tiny` 的 `members.without.srg.name=7638`（legacy MCP 表覆盖比 1.16.5 更小）。
- `AT` 里出现一条通配规则 `protected net.minecraft.client.gui.IngameGui *`，`at-surface.py` 记为 malformed
  （原样计数、不猜），这是 AT 语法里的 wildcard，不是解析失败。

### 2.2 拿不到的 / 没做的

1. **Forge 1.14.4 patched client jar**：Maven 只有 `-universal.jar` / `-installer.jar`（`-client.jar` 404）；
   字节级补丁面/注入点面做不了。
2. **没跑 1.14.4 模组**；没有 profile / `host-jars.json` 条目 / `version-identity` 行（要改 `contracts/**`）。
3. **FML 拆包 jar**：universal 里有 `net/minecraftforge/fml/**`（240 类），`cpw/mods/**` 与
   1.14.4 的库（Fabric loader 等）未下载。
4. **AT 面未接进产品**（`index.txt` 仍只有 1.20.1/1.21.1）。

## 3. 复算

```bash
python tools/version-table/compose-version-maps.py --version 1.14.4 \
  --proguard <client-mappings.txt> --intermediary-tiny <mappings.tiny> \
  --srg-tsrg <joined.tsrg> --out-dir libs/version-tables/1.14.4/maps
python tools/version-table/compose-official-intermediary.py --proguard <client-mappings.txt> \
  --mojmap-intermediary libs/version-tables/1.14.4/maps/mojmap-intermediary-60bf9398.tiny \
  --version 1.14.4 --out-dir libs/version-tables/1.14.4/maps
python tools/version-table/compose-mapping.py --proguard <client-mappings.txt> \
  --member-names libs/version-tables/1.14.4/maps/mojmap-srg-145dfc87.tiny \
  --version 1.14.4 --out-dir libs/version-tables/1.14.4/maps
python tools/version-table/remap-jar.py --jar <client.jar> --mapping <mappings.tiny> --out client-intermediary.jar
bash docs/at-assets/extract-forge-at.sh extract <forge-1.14.4-28.2.26-universal.jar> 1.14.4 28.2.26 libs/version-tables/1.14.4/at
python tools/patched-members/from_patches.py --patches <MinecraftForge-1.14.x/patches> \
  --mapping libs/version-tables/1.14.4/maps/mojmap-intermediary-60bf9398.tiny \
  --mc-version 1.14.4 --loader forge --loader-version 28.2.26 \
  --out libs/version-tables/1.14.4/patch/patched-members-forge-1.14.4-from-patches.tsv
python tools/surface-family-sweep/legacy.py --version 1.14.4 --loader forge \
  --universal-jar <forge-1.14.4-28.2.26-universal.jar> --out-dir libs/version-tables/1.14.4/shim
```

上游输入与 sha256：

| 输入 | 来源 | sha256 |
| --- | --- | --- |
| 1.14.4 client.jar | `https://piston-data.mojang.com/v1/objects/8c325a0c…/client.jar` | 见 manifest 1.14.4 条目 |
| 1.14.4 client-mappings.txt | `https://piston-data.mojang.com/v1/objects/6073e4ba…/client.txt` | 见 manifest |
| Fabric intermediary 1.14.4 | `https://maven.fabricmc.net/net/fabricmc/intermediary/1.14.4/intermediary-1.14.4-v2.jar` | mappings.tiny 见 `maps/*.properties` |
| MCP config 1.14.4 | `https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_config/1.14.4-20201018.162339/mcp_config-1.14.4-20201018.162339.zip` | joined.tsrg 见 `maps/*.properties` |
| Forge 28.2.26 universal | `https://maven.minecraftforge.net/net/minecraftforge/forge/1.14.4-28.2.26/forge-1.14.4-28.2.26-universal.jar` | `3552443b…` |
| Forge 1.14.x 源码树 | `MinecraftForge/MinecraftForge` 分支 `1.14.x` | 见下载记录 |
