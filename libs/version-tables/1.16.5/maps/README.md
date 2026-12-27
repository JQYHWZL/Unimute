# 1.16.5 的映射表

与 1.19.2 / 1.21.1 同一套落点：按版本分目录，`manifest.json` 随版本走，文件名按内容 sha256 前 8 位。

## 六张表

| 表 | 方向 | 输入 | 行数 |
| --- | --- | --- | --- |
| `official-mojmap-intermediary-07fe3bb5.tiny` | official → mojmap → intermediary | Mojang `client-mappings.txt` + `mojmap-intermediary-e80f71d8.tiny` | 5445 类 / 47235 成员 |
| `mojmap-intermediary-e80f71d8.tiny` | mojmap → intermediary | Mojang `client-mappings.txt` + Fabric `mappings.tiny` | 5445 类 / 48547 成员 |
| `mojmap-srg-2b224aa7.tiny` | mojmap → srg（legacy SRG，MCP 类名） | `client-mappings.txt` + MCP `joined.tsrg`（1.16.5-20210115.110354） | 5447 类 / 59840 成员 |
| `srg-intermediary-d67eea4b.tiny` | srg（MCP 类名 + legacy SRG 成员）→ intermediary | `joined.tsrg` + Fabric `mappings.tiny` | 5445 类 / 35572 成员 |
| `official-srg-49159666.tiny` | official → srg | `client-mappings.txt` + `mojmap-srg-2b224aa7.tiny` | 5747 类 / 59840 成员 |
| `mcp-srg-d9efd124.tiny` | mcp 类名 → srg（给 `at-surface.py` 第一跳） | 派生自 `srg-intermediary-d67eea4b.tiny` | 5445 类 / 35572 成员 |

## 这一版的特殊点

- **1.16.5 是 1.17 之前**：Forge 制品与 AT 配置用的是 **MCP 类名**（`net/minecraft/block/Block`）+
  **legacy SRG 成员名**（`func_` / `field_`）；Mojang 官方名是 `net/minecraft/world/level/block/Block`。
  所以 srg 相关表都用 legacy 名（`joined.tsrg` 取旧快照 `1.16.5-20210115.110354`，新快照 `m_` 版不适用），
  并多一张 `mcp-srg`（`srg-intermediary` 的 class 列本来就是 MCP 名，派生后用作 at-surface 的第一跳）。
- `mojmap-srg-2b224aa7` 的 `members.without.srg.name=8569`：legacy MCP 表只覆盖了一部分 mojmap 方法。

## AT 承载面

输入 `../at/forge-36.2.42-b36d4a51.cfg`（331 条：9 类 + 321 成员 + 1 malformed）。
`at-surface.py --mojmap-srg <mcp-srg> --srg-intermediary <srg-intermediary> --mojmap-intermediary <mojmap-intermediary>`：
285 条翻到 intermediary，45 条 `our-table-missing`，1 条 malformed；`AT_SRG_NAMED=172`、`resolved=131`。
