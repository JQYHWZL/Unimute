# 1.14.4 的映射表

与 1.19.2 / 1.16.5 / 1.21.1 同一套落点：按版本分目录，`manifest.json` 随版本走，文件名按内容 sha256 前 8 位。

## 六张表

| 表 | 方向 | 输入 | 行数 |
| --- | --- | --- | --- |
| `official-mojmap-intermediary-1064c89d.tiny` | official → mojmap → intermediary | Mojang `client-mappings.txt` + `mojmap-intermediary-60bf9398.tiny` | 4976 类 / 39018 成员 |
| `mojmap-intermediary-60bf9398.tiny` | mojmap → intermediary | Mojang `client-mappings.txt` + Fabric `mappings.tiny` | 4976 类 / 40155 成员 |
| `mojmap-srg-145dfc87.tiny` | mojmap → srg（legacy SRG，MCP 类名） | `client-mappings.txt` + MCP `joined.tsrg`（1.14.4-20201018.162339，tsrg1） | 4976 类 / 50765 成员 |
| `srg-intermediary-81778db5.tiny` | srg（MCP 类名 + legacy SRG 成员）→ intermediary | `joined.tsrg` + Fabric `mappings.tiny` | 4976 类 / 29680 成员 |
| `official-srg-2e05e755.tiny` | official → srg | `client-mappings.txt` + `mojmap-srg-145dfc87.tiny` | 5254 类 / 50765 成员 |
| `mcp-srg-84172bfd.tiny` | mcp 类名 → srg（给 `at-surface.py` 第一跳） | 派生自 `srg-intermediary-81778db5.tiny` | 4976 类 / 29680 成员 |

## 这一版的特殊点

- 1.14.4 的 MCPConfig `joined.tsrg` 是 **tsrg1**（无头行、无 id 列）；`compose-version-maps.py` 两代都读。
- 与 1.16.5 同：Forge 制品用 MCP 类名 + legacy SRG 成员，`mcp-srg` 供 AT 第一跳。
- `mojmap-srg-145dfc87` 的 `members.without.srg.name=7638`（legacy MCP 表覆盖更小）。

## AT 承载面

输入 `../at/forge-28.2.26-0a3689fe.cfg`（181 条：12 类 + 168 成员 + 1 malformed）。
`at-surface.py`：144 条翻到 intermediary、36 条 `our-table-missing`、1 条 malformed；`AT_SRG_NAMED=138`、`resolved=104`。
