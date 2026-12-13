# Unimute v1 发布说明（骨架，未定稿）

> 这是**骨架**：只写「覆盖什么 / 不覆盖什么 / 缺口去哪查 / 数字怎么核」。**本稿一行读数都不写**；定稿时每一条读数都必须带 `run id + head sha`，取不到就写「**未取到**」，不许留空、不许用「基本」「大致」替代。

## 1. v1 覆盖什么

- **Minecraft 1.20.1 上的模组装载**：Fabric / Forge / NeoForge 三类制品先翻译成统一中间表示（UMIR），再由我们自己的宿主完成转换、预检与注入。三种加载器只作为**输入格式**，不作为运行时主导。
- **装载面三族余量**：`CLIENT_UNMAPPED`、`EVENT_UNMAPPED`、`CLIENT_GUI_CUSTOMIZE`——这些是**我们没做到**的部分，按缺口记账、默认继续加载并在摘要里逐条说明，`--strict` 下才中止。
- **`not-effective` 口径**：一件制品的缺口成因不只在 `Kind.GAP` 明细里（事件未派发、入口点被跳过、注入点已定位未落地、任一 `UNKNOWN` 都算），报告按「件数 + 能力」两栏同时给。
- **fabric-api 撤垫片批**：`net/fabricmc/fabric/**` 由模组自带，我们不再提供同名垫片。
- **家族歧义与继承余量**：同一制品的多个装载单元、继承链上的成员归属，按已登记口径处理。
- **MixinExtras 的收口范围**：见 §3——写多少，就逐件列多少。
- **安装程序端到端**：安装程序在真实启动器上完成一次「装 → 版本列表出现 → 启动」，证据口径见 `docs/installer-codes.md`。
- **发行件打包**与 **Mods 屏多加载器归属**：Mods 屏是我们加载器自己的界面，不属于「自有模组」。

## 2. v1 不覆盖什么

- **第二阶段三项**：IDE 原生包读取（`META-INF/unimute/declare.json`、`content.json`、`lock.json`）、自有 API 平台、自有模组构建。三项的现状与原因写在 `docs/known-gaps.md` 的「第二阶段（移出 v1 范围）」一节；它们**不在本说明的覆盖范围内**。
- **「每一件都完整支持」这类承诺**：本版对已知缺口逐条记账，不承诺任何一件制品零缺口。

## 3. MixinExtras 与「一族」条目的写法（硬要求）

一个总数说明不了问题：读者无法判断是「少支持了一样东西」还是「这一族我们全没做」。所以：

- MixinExtras 若收口成 G-29，**必须逐条列出**：制品名、缺的注解或形态（带码）、证据行（`run id + head sha`，或 `文件:行`）。**总数只能当小计，不能当内容。**
- 同样的要求适用于其它「一族」条目（家族歧义、继承余量、装载面三族余量）：写「N 件」时必须能下钻到逐件；**钻不到就写「暂未逐件」，不许写成像是清单的样子。**

## 4. 数字口径

- 所有数字按 `handoffs/load-side-reading-protocol.md` v2 核：
  - **四行环境证据**：`evidence.corpus` / `evidence.dist` / `evidence.namespace` / `evidence.fabric-api`；
  - **两栏并列**：件数栏（`partial-report-artifacts`）与能力栏（`PASS(load)` / `PARTIAL_LOAD` / `REFUSED` / `DID_NOT_RUN` / `NOT_MEASURED`），`NOT_MEASURED` 单列、不进任何比率；
  - **四态**：`PASS` / `PARTIAL_LOAD` / `REFUSED` / `DID_NOT_RUN`；`DID_NOT_RUN>0` 时不出通过率。
- 每条读数带 `run id + head sha`；取不到写「未取到」。跨树的两个数并排时，必须同时写明两棵树的 head。

## 5. 已知缺口与未验证项

- **缺口索引**：`docs/known-gaps.md` 顶部的缺口索引（三档状态：`open` / `fixed(<sha> + 证据)` / `无入口`）。发布时只引它的条目编号，不在这里重述读数。
- **未验证项**：以 `docs/known-gaps.md` 里标「未取证」「未验证」的段落为准；安装程序的「未在真实启动器上验过」一句必须与本说明一起出现，不许只留在内部文档里。

---

## 6. 本版产物自证（机器拼装，`scripts/release-notes.sh` 生成）

> 本节的值全部来自 `build-manifest.json`，不是手写的。**本节之外的任何数字都必须写成三段式读数占位
> （双花括号 + `run:` + `<run-id>|<40 位 head>|<值>`）**，否则生成脚本会判失败（`kind=notes-evidence-incomplete`）。
> 这里不写占位原样，是因为骨架本身也会被解析——写出来它就成了一条真的、填不满的读数。

| 项 | 值 |
| --- | --- |
| 版本 | `{{from-manifest:version}}` |
| 源码 | `{{from-manifest:headSha}}`（分支 `{{from-manifest:branch}}`，脏树 `false`） |
| 构建时刻（UTC，= 提交时间） | `{{from-manifest:sourceEpochUtc}}` |
| `unimute-loader.jar` | `sha256={{from-manifest:loader-sha256}}`，{{from-manifest:loader-bytes}} 字节 |
| `unimute-libs-<version>.zip` | `sha256={{from-manifest:libs-sha256}}`，{{from-manifest:libs-bytes}} 字节 |
| 依赖 jar 数 | {{from-manifest:libraries-count}} |

可复现性：同一棵树、同一 `SOURCE_DATE_EPOCH` 打两次，发布件与清单**逐字节相同**（该结论由 CI 的
`dist-release` 作业实测后写入 `build-manifest.json` 的 `determinism.rebuiltTwiceIdentical`）。
