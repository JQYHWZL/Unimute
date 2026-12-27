# 老版本线 · 1.13.1–1.18 剩余版本（同 1.19.2 口径补完）

日期：2026-12-27　代表版本的单版文档见 `version-line-1.19.2.md`、`version-line-1.16.5.md`、`version-line-1.14.4.md`。
本文件是**全量清单与每版读数**：哪些版本有哪种上游、每版落了什么表、面读数是多少。

## 0. 上游可用性（先说清「为什么某些面是空的」）

| 事实 | 影响的版本 | 依据 |
| --- | --- | --- |
| **Forge 没有发行**（Maven `maven-metadata.xml` 里没有该版本前缀） | 1.13.1、1.14、1.14.1、1.16、1.17 | `forge-meta.xml`（Forge Maven 元数据，2026-12-27 取）里这 5 个版本 0 条；所以这些版本**没有 AT / 补丁面 / 注入点面 / 事件注册面**（那些都来自 Forge universal jar 与源码树） |
| **Fabric intermediary 不存在**（maven.fabricmc.net 404） | 1.13.1、1.13.2 | `intermediary-<ver>-v2.jar` 404；所以这两版**没有 intermediary 表**、没有 `srg-intermediary` / `mcp-srg`，注入点面无法做（它要 intermediary 命名的客户端 jar） |
| **MCPConfig `joined.tsrg` 旧命名（legacy SRG `func_`/`field_`）** | 1.13.1 – 1.16.5 | 1.17 起 MCPConfig 改 `m_`/`f_`。每版挑「和 AT 对得上」的快照（见每版 maps/*.properties 的 `source.srg.sha256`） |
| **Mojang 官方 mappings 起始** | 1.13.1 – 1.14.3 无；1.14.4+ 有 | `sources.json` 的 `mappings.url` 为空正是这一档；这些版本按 manifest 原登记只有 `obf` 表 |
| Forge universal 与源码树 | 有 Forge 的各版都有 | 取 latest Forge（每版见下表）；源码树按分支取（1.13.x / 1.14.x / 1.15.x / 1.16.x / 1.17.x / 1.18.x 的 HEAD，**不是该小版本自己的 tag**——补丁面/注入点面是分支头补丁树的近似，记录时写清） |

## 1. 每版读数表

「表」列 = 本次随仓的三类表（mojmap / intermediary / srg）；`—` 表示该版无此上游。
「AT」= `at-surface` 的 `AT_RESOLVED / AT_TOTAL`；「注入」= `rows / unresolved`；「事件/注册」= 上游类数（缺多少）。

| 版本 | Forge | 表 | AT 解析 | 注入点面 | 事件（缺） | 注册（缺） |
| --- | --- | --- | --- | --- | --- | --- |
| 1.13.1 | 无 | srg | — | —（无 Fabric） | — | — |
| 1.13.2 | 25.0.223 | srg | 有 cfg，未量（无 Fabric） | —（无 Fabric） | 330（缺 247） | 41（缺 24） |
| 1.14 | 无 | intermediary / srg | — | — | — | — |
| 1.14.1 | 无 | intermediary / srg | — | — | — | — |
| 1.14.2 | 26.0.63 | intermediary / srg | 94 / 261 | 350 / 246 | 322（缺 239） | 41（缺 24） |
| 1.14.3 | 27.0.60 | intermediary / srg | 97 / 128 | 353 / 243 | 322（缺 239） | 41（缺 24） |
| 1.14.4 | 28.2.26 | mojmap / intermediary / srg | 144 / 181 | 395 / 201 | 338（缺 249） | 43（缺 25） |
| 1.15 | 29.0.4 | intermediary / srg | 135 / 171 | 388 / 223 | 337（缺 248） | 43（缺 25） |
| 1.15.1 | 30.0.51 | intermediary / srg | 137 / 173 | 398 / 213 | 326（缺 237） | 43（缺 25） |
| 1.15.2 | 31.2.62 | intermediary / srg | 146 / 183 | 399 / 212 | 326（缺 237） | 43（缺 25） |
| 1.16 | 无 | intermediary / srg | — | — | — | — |
| 1.16.1 | 32.0.108 | intermediary / srg | 263 / 305 | 405 / 276 | 324（缺 233） | 44（缺 26） |
| 1.16.2 | 33.0.61 | intermediary / srg | 263 / 301 | 405 / 276 | 328（缺 235） | 45（缺 27） |
| 1.16.3 | 34.1.42 | intermediary / srg | 273 / 317 | 417 / 264 | 332（缺 239） | 46（缺 28） |
| 1.16.4 | 35.1.37 | intermediary / srg | 278 / 322 | 435 / 246 | 336（缺 241） | 47（缺 29） |
| 1.16.5 | 36.2.42 | mojmap / intermediary / srg | 285 / 331 | 453 / 228 | 349（缺 250） | 48（缺 30） |
| 1.17 | 无 | intermediary / srg | — | — | — | — |
| 1.17.1 | 37.1.1 | intermediary / srg | 423 / 482 | 463 / 246 | 345（缺 239） | 47（缺 29） |
| 1.18 | 38.0.17 | intermediary / srg | 379 / 432 | 455 / 302 | 343（缺 225） | 49（缺 30） |
| 1.18.1 | 39.1.2 | intermediary / srg | 380 / 436 | 470 / 287 | 351（缺 227） | 50（缺 31） |
| 1.18.2 | 40.3.12 | intermediary / srg | 392 / 499 | 511 / 246 | 375（缺 242） | 65（缺 38） |
| 1.19.2 | 43.5.2 | mojmap / intermediary / srg | 397 / 511 | 560 / 280 | 402（缺 223） | 70（缺 33） |

> 1.19.2 / 1.16.5 / 1.14.4 的读数与该版单文档一致；本表把它们一起列出便于横向看。
> 「AT 解析」的输入按版本形态选表：<1.17 走 `mcp-srg`（AT 用 MCP 类名 + legacy SRG），≥1.17 走 `mojmap-srg`。

## 2. 已做 / 未做（按面）

| 面 | 1.13.1 | 1.13.2 | 1.14 / 1.14.1 | 1.14.2–1.16.4（无 mojmap） | 1.14.4–1.16.5 | 1.17 / 1.18.x |
| --- | --- | --- | --- | --- | --- | --- |
| 版本表 | srg | srg | intermediary + srg | intermediary + srg | mojmap + intermediary + srg | intermediary + srg（+1.14.4/1.16.5 mojmap） |
| 映射表（maps/） | `mcp-srg`（无 fabric） | `mcp-srg` | 有 fabric 版（srg-intermediary、mcp-srg） | 同左 | 5~6 张 | 5~6 张 |
| AT（cfg 抽取） | — | 有 | — | 有 | 有 | 有 |
| AT 承载面 | — | 未量（无 intermediary） | — | 有 | 有 | 有 |
| 补丁面（源码声明级） | — | **未做**（无 intermediary 映射可喂） | — | 有 | 有 | 有 |
| 注入点面 | — | **未做**（无 Fabric） | — | 有 | 有 | 有 |
| 垫片面类级基线 / 事件 / 注册 | — | 有 | — | 有 | 有 | 有 |

### 未做 / 拿不到的（汇总）

1. **Forge 无发行的 5 版**（1.13.1、1.14、1.14.1、1.16、1.17）：没有 Forge 面可做；版本表能按官方映射/Fabric 做多少做多少。
2. **1.13.2 的补丁面/注入点面**：无 Fabric intermediary → 注入点面要的 intermediary 客户端 jar 造不出来；补丁面要一张 class→intermediary 的映射，缺。
3. **1.13.1** 只有 MCP srg 表：无官方映射、无 Fabric、无 Forge。
4. **字节级补丁面/注入点面**：全版本都没有 Forge patched client jar（Maven 只发 universal / installer）。
5. **mojmap/AT 等某些上游不一致**：1.14.2 的 AT 里只有 97/208 个 SRG 名在 1.14.2 的 MCP 快照里（Forge 的 AT 文件有跨版本继承的旧名），所以 `AT_RESOLVED` 只有 94/261、`our-table-missing=162`——是上游形态，不是我们的表缺行。
6. **源码树按分支头取**：1.16.4 用的是 `1.16.x` 分支头（对应 1.16.5 的补丁树），1.18.1 用 `1.18.x` 分支头（对应 1.18.2）——补丁面/注入点面是「同分支最新小版本的补丁树」的近似读数，跨小版本有漂移。
7. **没有 profile / host-jars 条目 / version-identity 行**：见 `docs/change-request-legacy-version-identity.md`。
8. **没有跑过任何老版本制品**；所有读数是静态面读数，不是运行证据。

## 3. 工具改动（本轮）

- `tools/version-table/compose-version-maps.py`：`read_tsrg2` 支持 **tsrg1**（1.16.5 及更早的 joined.tsrg）。
- `tools/version-table/at-surface.py`：SRG 名判据补 legacy 形态（`func_\d+_x` / `field_\d+_x`）。
- `tools/patched-members/from_patches.py`：映射表头不是 `mojmap/intermediary` 时按「第一列→最后一列」取（老版本线传的是 mcp/srg 命名的表）。
- 新增：`tools/version-table/remap-jar.py`、`tools/injection-point-surface/extract-from-patches.py`、`tools/surface-family-sweep/legacy.py`（1.19.2 那轮已入库）。

## 4. 复算

单版本步骤与 `docs/version-line-1.19.2.md` §4 相同；差别只在：
- <1.17：`--srg-tsrg` 用 legacy 快照；`at-surface.py --mojmap-srg` 传 `mcp-srg-*.tiny`；
  `extract-from-patches.py` 的 `--mojmap-srg` 传 `mojmap-srg-*.tiny`（有官方映射则存在）、`--mojmap-intermediary` 传 `srg-intermediary-*.tiny`；
  `from_patches.py --mapping` 传 `srg-intermediary-*.tiny`。
- 无官方映射（1.13.1–1.14.3）：没有 mojmap 表；srg 表由 tsrg1 直接生成（`obf-mcp-srg-*.tiny`）。
