# 1.19.2 的映射表（数据，不进 `libs/maps`）

与 1.21.1 的 `libs/version-tables/1.21.1/maps/` 同一套落点：按版本分目录，清单随版本走
（`manifest.json`），文件名按内容 sha256 前 8 位寻址。`libs/maps` 那条「顶层只允许一张
official-mojmap-intermediary」的冻结不变量不许动。

## 五张表

| 表 | 方向 | 输入（sha256 见同名 `.properties`） | 行数 |
| --- | --- | --- | --- |
| `official-mojmap-intermediary-87380da7.tiny` | official → mojmap → intermediary | Mojang `client-mappings.txt` + `mojmap-intermediary-1add090c.tiny` | 6851 类 / 60988 成员 |
| `mojmap-intermediary-1add090c.tiny` | mojmap → intermediary | Mojang `client-mappings.txt` + Fabric `mappings.tiny` | 6851 类 / 62597 成员 |
| `mojmap-srg-4ded6c83.tiny` | mojmap → srg | Mojang `client-mappings.txt` + MCP `joined.tsrg` | 6859 类 / 88604 成员 |
| `srg-intermediary-c4ee4e86.tiny` | srg → intermediary | MCP `joined.tsrg` + Fabric `mappings.tiny` | 6851 类 / 47241 成员 |
| `official-srg-7f9fc5a9.tiny` | official → srg（类名 mojmap、成员 srg） | Mojang `client-mappings.txt` + `mojmap-srg-4ded6c83.tiny` | 6859 类 / 74552 成员 |

前三张主表用 `tools/version-table/compose-version-maps.py`（纯 Python，与 Java 的
`MojmapIntermediaryTableMain` / `MojmapSrgTableMain` / `SrgIntermediaryTableMain` 同口径），
`official-mojmap-intermediary` 用 `compose-official-intermediary.py`，`official-srg` 用
`compose-mapping.py`。

## 上游输入（可复核；都不是本仓产物）

| 输入 | 来源 | sha256 |
| --- | --- | --- |
| `client.jar`（1.19.2） | `https://piston-data.mojang.com/v1/objects/055b30d860ead928cba3849ba920c88b6950b654/client.jar`（官方 sha1 `055b30d8…`） | `e1ac65de9b471b6916cc457fdcff00c1bafac17027aa79100c4df893b3d956db` |
| `client-mappings.txt` | `https://piston-data.mojang.com/v1/objects/8e8c9be5dc27802caba47053d4fdea328f7f89bd/client.txt`（官方 sha1 `8e8c9be5…`） | `c5db94c44c1ce6c5d3bfce64152831090310c202f4abe4375adbb3454afcec76` |
| Fabric intermediary | `https://maven.fabricmc.net/net/fabricmc/intermediary/1.19.2/intermediary-1.19.2-v2.jar` 的 `mappings/mappings.tiny` | jar `0f5dc71d…`；`mappings.tiny` `159792e0…` |
| MCP config 1.19.2 | `https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_config/1.19.2-20220805.130853/mcp_config-1.19.2-20220805.130853.zip` 的 `config/joined.tsrg` | zip `fd4cf084…`；`joined.tsrg` `b476a816…` |

## 版本表（`libs/version-tables/1.19.2-*.tsv.gz`）

| 表 | 命名空间 | 映射输入 | 行数（类 / 成员） | 内容 sha256 |
| --- | --- | --- | --- | --- |
| `1.19.2-mojmap-35a2c13d` | mojmap | Mojang `client-mappings.txt` | 32080 / 88604 | `35a2c13d…`（与 manifest 原登记一致，可逐字节复算） |
| `1.19.2-intermediary-4565a8a6` | intermediary | Fabric `mappings.tiny` | 32080 / 88604 | `4565a8a6…` |
| `1.19.2-srg-8416bbe0` | srg | `official-srg-7f9fc5a9.tiny`（类 mojmap / 成员 srg） | 32080 / 88604 | `8416bbe0…` |

三张表都含 25221 条库类名字行（`libraries.absent=0`）；`libraries` 来自 1.19.2 版本 json 的 88 个库。

## AT 承载面（`tools/version-table/at-surface.py`）

输入：`libs/version-tables/1.19.2/at/forge-43.5.2-832250d9.cfg`（Forge 43.5.2 universal jar 的
`META-INF/accesstransformer.cfg`，511 条规则：39 条类、471 条成员、1 条 malformed）。

| 口径 | 结果 |
| --- | --- |
| 总共 511 条 | 397 条翻到 intermediary（`AT_RESOLVED`） |
| SRG 名成员 | 335 条中 222 条翻到 |
| `upstream-table-missing` | 113 条（名字在 mojmap 侧存在，Fabric intermediary 没给这些成员起名——多为 Forge 补丁加到原版类上的成员） |
| `malformed` | 1 条（AT 行格式不认识，原样计数不猜） |

复算命令：

```bash
python tools/version-table/at-surface.py --at libs/version-tables/1.19.2/at/forge-43.5.2-832250d9.cfg \
  --mojmap-srg libs/version-tables/1.19.2/maps/mojmap-srg-4ded6c83.tiny \
  --srg-intermediary libs/version-tables/1.19.2/maps/srg-intermediary-c4ee4e86.tiny \
  --mojmap-intermediary libs/version-tables/1.19.2/maps/mojmap-intermediary-1add090c.tiny
```

## 没有拿到 / 拿不到的

- **Forge 1.19.2 patched client jar**：Forge Maven 只有 `-universal.jar` / `-installer.jar`，没有
  `-client.jar`（1.20.1/1.21.1 那两份是从 `client-libs-flat` 拿的）；要字节差集的补丁面/注入点面
  需要在有 JDK 的机器上用 Forge installer 的 binpatch 打出 patched client。本轮补丁面走的是**源码补丁树**
  的声明级下界（`tools/patched-members/from_patches.py`）、注入点面走的是**源码补丁归因**
  （`tools/injection-point-surface/extract-from-patches.py`，`byte_offset` 为空）。
- **Forge 1.19.2 FML 拆开的 jar**（`fmlcore` / `fmlloader`）：未下载，所以事件/注册面只覆盖
  `forge-universal.jar` 的 1133 个类；`net/minecraftforge/fml/**` 的事件/注册类不在基线里。
