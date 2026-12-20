# Unimute {{from-manifest:version}} 发布说明

本说明由 `scripts/release-notes.sh` 从发布骨架 + `build-manifest.json` + `docs/known-gaps.md` 拼装，生成件与本文件一一对应。

本说明里的读数全部带 `run id + head sha`；取不到的项在正文里以「**未取到**」标出，并在文末「来源与复算」一节说明原因。产品属性（版本、`headSha`、`jarDate`、产物 sha256、随包 libraries 计数）取自 `build-manifest.json`。

## 1. 这版是什么

- 产品：`{{from-manifest:product}}`，版本 `{{from-manifest:version}}`。
- 源码：`headSha = {{from-manifest:headSha}}`，`jarDate = {{from-manifest:jarDate}}`。
- 产物：`unimute-loader.jar` sha256 `{{from-manifest:loader-sha256}}`；`unimute-libs` sha256 `{{from-manifest:libs-sha256}}`；随包 libraries 计数 `{{from-manifest:libraries-count}}`。
- 用途：Minecraft 1.20.1 上装载 Fabric / Forge / NeoForge 三类模组文件。三种加载器只作为**输入格式**，运行期主导是我们自己的宿主。

### 1.1 本版不含安装程序

**本版不含安装程序**（安装器尚在验收，beta2 提供）。随包只有 `unimute-loader.jar` 与 `unimute-libs-…jar`，**没有可执行安装器**。

**手动安装路径尚未在真实启动器上验证**——依据：`docs/installer-codes.md` 的「未验证」一节写着「安装程序未在真实启动器（官方启动器 / PCL2 / HMCL）上做过端到端验证」，`docs/launcher-pcl2.md` 写着「这台机器上没有装 PCL2，所以本文没有『在 PCL2 里点启动成功』的实测」。**因此本说明不提供手装步骤**；急用可参考 `handoffs/install-manual-unverified.md`（每步都标了证据状态），失败请把 `UNIMUTE_VERSION` 相关行与启动日志一并反馈。

## 2. 装载阶段读数（真实模组文件；只判不装载、不启动游戏）

证据前缀 **E1**：run `49551657526` / head `e4fe5c493c68a8413a63b65ea0730cbdf8768991` / artifact `load-side-acceptance-e4fe5c49…` / `load-side/summary-load.tsv` 输入指纹（前 8 位）`ece0efc4`（**非发布件，仅指认输入**；完整 sha256 见 `handoffs/two-face-reading-e4fe5c49.md` 的「同源凭据」节，不属于 `SHA256SUMS`）（出处：`handoffs/two-face-reading-e4fe5c49.md` 的「同源凭据」节）。

1. 本批真实模组文件的装载阶段读数：**{{run:49551657526|e4fe5c493c68a8413a63b65ea0730cbdf8768991|1 件}}全生效**（`PASS(load)`）、**{{run:49551657526|e4fe5c493c68a8413a63b65ea0730cbdf8768991|28 件}}进入了运行期但仍有未生效明细**（`PARTIAL_LOAD`）、**{{run:49551657526|e4fe5c493c68a8413a63b65ea0730cbdf8768991|16 件}}在装配阶段被拒绝**（`REFUSED`）；分母固定为 **{{run:49551657526|e4fe5c493c68a8413a63b65ea0730cbdf8768991|45 件}}**。以上四个数同 `run 49551657526` / head `e4fe5c49…`（来源：`handoffs/two-face-reading-e4fe5c49.md` 表 A）。
2. 进入运行期的那批里，**{{run:49551657526|e4fe5c493c68a8413a63b65ea0730cbdf8768991|23 件}}的未生效明细出现在 GAP 明细中**（`gap-lines>0`），**另有 {{run:49551657526|e4fe5c493c68a8413a63b65ea0730cbdf8768991|5 件}}的未实现项不在 GAP 明细里**（`gap-lines=0` 而 `not-effective-lines>0`，只能从 `LoadReport` 的其它明细看到）。两数同发同引用。
3. 被拒绝的那 **{{run:49551657526|e4fe5c493c68a8413a63b65ea0730cbdf8768991|16 件}}**在装载阶段无缺口读数——表 A 里它们的 `partial-report-artifacts` / `gap-detail-lines` 记 `-`（不是 0）。`NOT_MEASURED` 与本表自洽校验见 `handoffs/two-face-reading-e4fe5c49.md`：`gap-lines=1098 == kind=GAP 行数=1098`。
4. 本组读数的前提是测试模组集合里放了 `fabric-api`：表 A 内有 `fabric-api-0.92.12+1.20.1.jar` 一件。**`fabric-api-staged` 栏本表未给，记「未取到」**——按四态口径，只有 `no` 或 `UNKNOWN` 会让该组读数不进发布数字，所以这一栏缺了就要在下一次读数里补。
5. 上列数字的口径是**装载阶段**（`HostLauncher.assemble` 真装配、不启动游戏）。它与**计划阶段**（转换 + 预检，不装载）**两栏并列**给出，**不合并成一个通过率**；同一批的计划阶段读数另见「计划阶段」一栏。

**不写进本说明的三种写法**：任何单一「通过率 / 可用率」（全生效件数极少，折成百分比会被读成「几乎跑不动」）；把「未实现项在 GAP 明细里」与「未实现项不在 GAP 明细里」两批合并成一句「部分可用」；把被拒绝的模组文件写成「没生效」（被拒是没进运行期，与「进了但带未实现项」不同屏比较）。

### 2.1 客户端声明（两栏并列，**不并进通过率**）

| 栏 | 数 | 出处 |
| --- | --- | --- |
| 声明数（`client-mods`） | `{{run:49551657526|e4fe5c493c68a8413a63b65ea0730cbdf8768991|166 条}}` | 表 B「客户端声明两列」，直接从 `clientDeclarations.mods[]` 取，与逐件 stdout 的 `client declarations mod=…` 行逐字对上 |
| 核对（`checked` / `mismatched`） | `{{run:49551657526|e4fe5c493c68a8413a63b65ea0730cbdf8768991|166 条 / 0 条}}` | 同上；`client-jars=45`、`absent-jars=0`、`unchecked=0` |

**两栏各带 `run + head`，不合成一个数**，也不进 §2 的件数与比率。

> **未取到**：原先设想的 `model-unreferenced` / `closure` 两列**本表没有**（表 B 只有上面两栏），记「未取到」；等逐件 tsv 补出这两列再填，不从日志里摘。

## 3. 运行期证据（`gameTest` 首次真跑）

这一节是**运行期证据，不是纸面**：它来自 CI 上 `gameTest` 作业的一次真实执行，不是计划阶段推演，也不是本机单测。

- 首次真跑：run `49141326615` / head `9f6dbb5e2e45b872bc009a8206d50f96072b90d2`，**{{run:49141326615|9f6dbb5e2e45b872bc009a8206d50f96072b90d2|20 条}}用例、{{run:49141326615|9f6dbb5e2e45b872bc009a8206d50f96072b90d2|4 条}}红**。
- **同一发里的红写在同一段**，不藏：4 条红全是 `java.lang.NoClassDefFoundError`（根因 `ClassNotFoundException`），是 **classpath 缺件**，不是断言失败——按该发的判读，缺的是 `com.mojang:logging`（vendored `libs/logging-1.1.1.jar`），批 53 修；**这条修法不影响上面任何一条绿**。
- 派发链的两套正面证据（同一 run）：
  - `HudOverlayDispatchTest` **{{run:49141326615|9f6dbb5e2e45b872bc009a8206d50f96072b90d2|5/5}}**：前后置派发、取消跳过后置、无 overlay 时不建事件对象、注册 id 不是锚点、重名拒绝；
  - `ForgeEventFactoryNoListenerTest` **{{run:49141326615|9f6dbb5e2e45b872bc009a8206d50f96072b90d2|9/9}}**：无监听时各方法回退值、两处带码拒绝、事件携带 chance。
- **取证边界**：该发 CI 输出只打印失败用例，上面两套的逐条通过数来自同 run 的 `gameTest` 报告；本机从作业日志只能复核到「20 条用例、4 条红、全为 `NoClassDefFoundError`」，**逐套的 5/5 与 9/9 未从日志复核**。绿的部分不能掩盖同一发里有红——这也是这一节把红放在前面的原因。

## 4. 计划阶段读数

同发（`run 49551657526` / head `e4fe5c49…`）的计划阶段：**{{run:49551657526|e4fe5c493c68a8413a63b65ea0730cbdf8768991|4 件}}`PLAN_OK`**、**{{run:49551657526|e4fe5c493c68a8413a63b65ea0730cbdf8768991|25 件}}`PLAN_PARTIAL`**、**{{run:49551657526|e4fe5c493c68a8413a63b65ea0730cbdf8768991|1 件}}`REFUSED_OURS`**、**{{run:49551657526|e4fe5c493c68a8413a63b65ea0730cbdf8768991|7 件}}`REFUSED_MOD_DEFECT`**、**{{run:49551657526|e4fe5c493c68a8413a63b65ea0730cbdf8768991|8 件}}`REFUSED_MOD_DEPENDENCY`**（合计 45）。

**计划阶段与装载阶段两栏并列，不合并成一个通过率**：同一件在两种判定的判决可以不同（例：`Patchouli-1.20.1-85-FORGE.jar` 计划阶段 `PLAN_OK`、装载阶段 `PARTIAL_LOAD`），逐件对照见 `handoffs/two-face-reading-e4fe5c49.md` 表 A。

## 5. 不覆盖什么

- **第二阶段四项**：IDE 原生包读取（`META-INF/unimute/declare.json`、`content.json`、`lock.json`）、自有 API 平台、自有模组构建、**Mods 屏多加载器归属**。四项的现状与原因写在 `docs/known-gaps.md` 的「第二阶段（移出 v1 范围）」一节；它们**不覆盖**，本说明也不对其做任何交付承诺。
  - Mods 屏多加载器归属：界面代码在，但没有验收口径——不截图、不做界面走查，就没有一条证据能说明它「对」；本版验收只看代码 / 日志 / 报错，所以**不覆盖**。
- **「每一件都完整支持」这类承诺**：本版对已知缺口逐条登记，不承诺任何一件模组文件零缺口。

## 6. MixinExtras 与「一族」条目

一个总数说明不了问题：读者无法判断是「少支持了一样东西」还是「这一族我们全没做」。所以凡出现「一族 / N 件」，都应能下钻到逐件：模组文件、缺的形态（带码）、证据行原文。

### 6.1 逐件表实际给了哪些列（先对照，再抄）

来源：`handoffs/two-face-reading-e4fe5c49-per-artifact.tsv`（45 数据行，文件头注明 `run=49551657526` / `head=e4fe5c49…`，全表同一发）。

| 我们要的列 | 本表是否有 | 说明 |
| --- | --- | --- |
| `artifact` | **有** | 第 1 列 `artifact` |
| `shape`（缺失形态或码） | **无** | 只有 `first-gap`（**每件一条首条码**），不是全量形态清单 |
| `evidence`（证据行原文） | **无** | 无任何日志原文列 |
| `run` | **有（表头）** | 不在数据列里，在文件头注释 `run=49551657526` |
| `head` | **有（表头）** | 同上，`head=e4fe5c49…` |

**所以下面三张清单只能给「首条缺口码 = 该族」的件**，不是全量命中清单；`shape` 与 `evidence` 两列记「**未取到：本表无该列**」。

### 6.2 MixinExtras

`first-gap` 列里 **`MIXIN_INJECTOR_UNSUPPORTED` 0 行**。这**不等于**「没有被 MixinExtras 命中」——`first-gap` 只取每件的第一条码，MixinExtras 若排在某件缺口的第二条就不会出现在这一列。

- **未取到：本表无 `shape` / `evidence` 列**，也没有按码聚合的逐件明细，因此本版**给不出** MixinExtras 的逐件清单。
- 下一次要补：`shape`（每件的注入族码）与 `evidence`（该件的 `refusal`/`DEBT` 原文），来源应为 `load-side` 的逐件 stdout（`load-side/logs/<artifact>.stdout`，与表 A 同一发 `run 49551657526`）。

### 6.3 家族歧义与继承余量

本表 `first-gap=LOADER_FAMILY_AMBIGUOUS` 的件：

| 模组文件 | 首条缺口码 | run | head |
| --- | --- | --- | --- |
| `BadOptimizations-3.0.1-1.20.1.jar` | `LOADER_FAMILY_AMBIGUOUS` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |

**行数与正文口径不同，以表为准并说明分母**：表内 **1 行**（只数首条码）、`docs/known-gaps.md` G-18 行写「家族歧义 2 件」——两者分母不同（前者=首条码件数，后者=该族命中件数），**不是**同一口径的偏差。`shape` / `evidence` 记「未取到」。

### 6.4 装载阶段三族余量（`CLIENT_UNMAPPED` / `EVENT_UNMAPPED` / `CLIENT_GUI_CUSTOMIZE`）

本表 `first-gap` 命中这三族的件：

| 模组文件 | 首条缺口码 | run | head |
| --- | --- | --- | --- |
| `sodium-fabric-0.5.13+mc1.20.1.jar` | `CLIENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `FarmersDelight-1.20.1-1.3.4.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `Patchouli-1.20.1-85-FABRIC.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `Patchouli-1.20.1-85-FORGE.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `Placebo-1.20.1-8.6.3.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `PuzzlesLib-v8.1.36-1.20.1-Forge.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `architectury-9.2.14-forge.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `balm-forge-1.20.1-7.3.44.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `create-1.20.1-6.0.8.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `curios-forge-5.14.1+1.20.1.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `embeddium-0.3.31+mc1.20.1.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `fabric-api-0.92.12+1.20.1.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `geckolib-forge-1.20.1-4.8.6.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `journeymap-forge-1.20.1-6.0.8.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `modernfix-forge-5.28.9+mc1.20.1.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `modmenu-7.2.2.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `touhoulittlemaid-1.5.3-forge+mc1.20.1.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `trinkets-3.7.2.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |
| `xaerominimap-forge-1.20.1-26.6.0.jar` | `EVENT_UNMAPPED` | `49551657526` | `e4fe5c493c68a8413a63b65ea0730cbdf8768991` |

**行数与口径**：表内 **19 行**（`CLIENT_UNMAPPED` 1 + `EVENT_UNMAPPED` 18，只数首条码）。本版正文另有「`CLIENT_UNMAPPED 2277 行`」「`EVENT_UNMAPPED 542 行`」——那是**行数**，与本表的**首条码件数**不同分母，两处不可相加或互推。`shape` / `evidence` 记「未取到」。

### 6.5 下一次要补什么

| 缺的列 | 来源应为 |
| --- | --- |
| `shape`（每件的注入族码 / 缺口形态） | `load-side/logs/<artifact>.stdout` 的 `refusal` / `DEBT` 行按件聚合（同一发 `run 49551657526`） |
| `evidence`（证据行原文） | 同上，取该行原文，不改写 |

## 7. 数字口径

- 所有数字按 `handoffs/load-side-reading-protocol.md` v2 核：**四行环境证据**（`evidence.corpus` / `evidence.dist` / `evidence.namespace` / `evidence.fabric-api`）、**两栏并列**（件数栏 / 能力栏）、**四态**（`PASS` / `PARTIAL_LOAD` / `REFUSED` / `DID_NOT_RUN`，`NOT_MEASURED` 单列、不进任何比率）；`DID_NOT_RUN>0` 时不出通过率。
- 每条读数带 `run id + head sha`；取不到写「未取到」。跨树的两个数并排时，必须同时写明两棵树的 head。
- 已知缺口与未验证项：以 `docs/known-gaps.md` 的缺口索引（`open` / `fixed(<sha> + 证据)` / `无入口`）与其中标「未取证」的段落为准，本说明不重述其读数。

## 8. 来源与复算

- 本说明由 `scripts/release-notes.sh` 从发布骨架 + `build-manifest.json` + `docs/known-gaps.md` 拼装；「已知缺口」一节原样摘自 `docs/known-gaps.md`，不改一字，行数由脚本核对。
- 需要防篡改时，请从源码重建，并与 `build-manifest.json` 的 `git.headSha` 核对。
