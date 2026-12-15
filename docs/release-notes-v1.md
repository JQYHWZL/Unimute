# Unimute {{from-manifest:version}} 发布说明

本说明由 `scripts/release-notes.sh` 从发布骨架 + `build-manifest.json` + `docs/known-gaps.md` 拼装，生成件与本文件一一对应。

本说明里的读数全部带 `run id + head sha`；取不到的项在正文里以「**未取到**」标出，并在文末「来源与复算」一节说明原因。产品属性（版本、`headSha`、`jarDate`、产物 sha256、随包 libraries 计数）取自 `build-manifest.json`。

## 1. 这版是什么

- 产品：`{{from-manifest:product}}`，版本 `{{from-manifest:version}}`。
- 源码：`headSha = {{from-manifest:headSha}}`，`jarDate = {{from-manifest:jarDate}}`。
- 产物：`unimute-loader.jar` sha256 `{{from-manifest:loader-sha256}}`；`unimute-libs` sha256 `{{from-manifest:libs-sha256}}`；随包 libraries 计数 `{{from-manifest:libraries-count}}`。
- 用途：Minecraft 1.20.1 上装载 Fabric / Forge / NeoForge 三类模组制品。三种加载器只作为**输入格式**，运行期主导是我们自己的宿主。

### 1.1 本版不含安装程序

**本版不含安装程序**（安装器尚在验收，beta2 提供）。随包只有 `unimute-loader.jar` 与 `unimute-libs-…jar`，**没有可执行安装器**。

**手动安装路径尚未在真实启动器上验证**——依据：`docs/installer-codes.md` 的「未验证」一节写着「安装程序未在真实启动器（官方启动器 / PCL2 / HMCL）上做过端到端验证」，`docs/launcher-pcl2.md` 写着「这台机器上没有装 PCL2，所以本文没有『在 PCL2 里点启动成功』的实测」。**因此本说明不提供手装步骤**；急用可参考 `handoffs/install-manual-unverified.md`（每步都标了证据状态），失败请把 `UNIMUTE_VERSION` 相关行与启动日志一并反馈。

## 2. 装载面读数（真实制品；只判不装载、不启动游戏）

证据前缀 **E1**：run `49114973489` / head `118075d49ecb0385eb09edb049195954dcfa66cb` / artifact `16678422025` / `load-side/summary-load.tsv` sha256 `c093773cccfbb9774c1a77273f1b779a933b3f91f7dbd898c84da261633aea0a`。

1. 本批真实制品的装载面读数：**{{run:49114973489|118075d49ecb0385eb09edb049195954dcfa66cb|1 件}}全生效**（`PASS(load)`）、**{{run:49114973489|118075d49ecb0385eb09edb049195954dcfa66cb|26 件}}进入了运行期但仍有未生效明细**（`PARTIAL_LOAD`）、**{{run:49114973489|118075d49ecb0385eb09edb049195954dcfa66cb|18 件}}在装配阶段被拒绝**（`REFUSED`）；分母固定为 **{{run:49114973489|118075d49ecb0385eb09edb049195954dcfa66cb|45 件}}**。
2. 进入运行期的那批里，**{{run:49114973489|118075d49ecb0385eb09edb049195954dcfa66cb|21 件}}的未生效明细出现在 GAP 明细中**（`gap-lines>0`），**另有 {{run:49114973489|118075d49ecb0385eb09edb049195954dcfa66cb|5 件}}的债不在 GAP 明细里**（`gap-lines=0` 而 `not-effective-lines>0`，只能从 `LoadReport` 的其它明细看到）。
3. 本批制品的 **`NOT_MEASURED` 为 {{run:49114973489|118075d49ecb0385eb09edb049195954dcfa66cb|0}}**。`not-effective-lines` 列上的 **{{run:49114973489|118075d49ecb0385eb09edb049195954dcfa66cb|18 处 "-"}} 全部落在被拒绝的制品上**——它表示「装配阶段就被拒、没有进入运行期」，**不是**「判决 PASS 但注入面没评估」。
4. 本组读数的前提是语料里放了 `fabric-api`：`fabric-api-staged=`**{{run:49114973489|118075d49ecb0385eb09edb049195954dcfa66cb|yes}}**。按四态口径，只有 `no` 或 `UNKNOWN` 会让该组读数不进发布数字。
5. 上列数字的口径是**装载面**（`HostLauncher.assemble` 真装配、不启动游戏）。它与**计划面**（转换 + 预检，不装载）**两栏并列**给出，**不合并成一个通过率**；同一批的计划面读数另见「计划面」一栏。

**不写进本说明的三种写法**：任何单一「通过率 / 可用率」（全生效件数极少，折成百分比会被读成「几乎跑不动」）；把「债在 GAP 明细里」与「债不在 GAP 明细里」两批合并成一句「部分可用」；把被拒绝的制品写成「没生效」（被拒是没进运行期，与「进了但带债」不同屏比较）。

### 2.1 客户端声明面（两栏并列，**不并进通过率**）

| 栏 | 数 | 出处 |
| --- | --- | --- |
| `model-unreferenced`（被声明但**没有任何引用闭包覆盖**的模型） | `{{run:<run-id>|<40 位 head>|model-unreferenced 数}}` | 与装载面同发（或按权威表指定） |
| `closure`（进入引用闭包、会被原版装载的模型） | `{{run:<run-id>|<40 位 head>|closure 数}}` | 同上 |

两栏各带 `run + head`，**不合成一个数**，也不进 §2 的件数与比率。

## 3. 运行期证据（`gameTest` 首次真跑）

这一节是**运行期证据，不是纸面**：它来自 CI 上 `gameTest` 作业的一次真实执行，不是计划面推演，也不是本机单测。

- 首次真跑：run `49141326615` / head `9f6dbb5e2e45b872bc009a8206d50f96072b90d2`，**{{run:49141326615|9f6dbb5e2e45b872bc009a8206d50f96072b90d2|20 条}}用例、{{run:49141326615|9f6dbb5e2e45b872bc009a8206d50f96072b90d2|4 条}}红**。
- **同一发里的红写在同一段**，不藏：4 条红全是 `java.lang.NoClassDefFoundError`（根因 `ClassNotFoundException`），是 **classpath 缺件**，不是断言失败——按该发的判读，缺的是 `com.mojang:logging`（vendored `libs/logging-1.1.1.jar`），批 53 修；**这条修法不影响上面任何一条绿**。
- 派发链的两套正面证据（同一 run）：
  - `HudOverlayDispatchTest` **{{run:49141326615|9f6dbb5e2e45b872bc009a8206d50f96072b90d2|5/5}}**：前后置派发、取消跳过后置、无 overlay 时不建事件对象、注册 id 不是锚点、重名拒绝；
  - `ForgeEventFactoryNoListenerTest` **{{run:49141326615|9f6dbb5e2e45b872bc009a8206d50f96072b90d2|9/9}}**：无监听时各方法回退值、两处带码拒绝、事件携带 chance。
- **取证边界**：该发 CI 输出只打印失败用例，上面两套的逐条通过数来自同 run 的 `gameTest` 报告；本机从作业日志只能复核到「20 条用例、4 条红、全为 `NoClassDefFoundError`」，**逐套的 5/5 与 9/9 未从日志复核**。绿的部分不能掩盖同一发里有红——这也是这一节把红放在前面的原因。

## 4. 计划面读数

{{run:<同发 run-id>|<同发 40 位 head>|`ACCEPTANCE_BATCH group=all` 那一行原文}}

## 5. 不覆盖什么

- **第二阶段四项**：IDE 原生包读取（`META-INF/unimute/declare.json`、`content.json`、`lock.json`）、自有 API 平台、自有模组构建、**Mods 屏多加载器归属**。四项的现状与原因写在 `docs/known-gaps.md` 的「第二阶段（移出 v1 范围）」一节；它们**不覆盖**，本说明也不对其做任何交付承诺。
  - Mods 屏多加载器归属：界面代码在，但没有验收口径——不截图、不做界面走查，就没有一条证据能说明它「对」；本版验收只看代码 / 日志 / 报错，所以**不覆盖**。
- **「每一件都完整支持」这类承诺**：本版对已知缺口逐条记账，不承诺任何一件制品零缺口。

## 6. MixinExtras 与「一族」条目

一个总数说明不了问题：读者无法判断是「少支持了一样东西」还是「这一族我们全没做」。所以本说明里凡出现「一族 / N 件」，都必须能下钻到逐件：制品名、缺的注解或形态（带码）、证据行（`run id + head` 或 `文件:行`）。

- **MixinExtras**：{{未取到:G-29 尚未立项，逐件清单（制品名 / 缺的注解或形态带码 / 证据行）未生成}}
- **家族歧义与继承余量**：{{未取到:逐件清单未生成；只按 docs/known-gaps.md 的条目编号引用}}
- **装载面三族余量**（`CLIENT_UNMAPPED` / `EVENT_UNMAPPED` / `CLIENT_GUI_CUSTOMIZE`）：{{未取到:逐件清单未生成；口径见 docs/known-gaps.md}}

## 7. 数字口径

- 所有数字按 `handoffs/load-side-reading-protocol.md` v2 核：**四行环境证据**（`evidence.corpus` / `evidence.dist` / `evidence.namespace` / `evidence.fabric-api`）、**两栏并列**（件数栏 / 能力栏）、**四态**（`PASS` / `PARTIAL_LOAD` / `REFUSED` / `DID_NOT_RUN`，`NOT_MEASURED` 单列、不进任何比率）；`DID_NOT_RUN>0` 时不出通过率。
- 每条读数带 `run id + head sha`；取不到写「未取到」。跨树的两个数并排时，必须同时写明两棵树的 head。
- 已知缺口与未验证项：以 `docs/known-gaps.md` 的缺口索引（`open` / `fixed(<sha> + 证据)` / `无入口`）与其中标「未取证」的段落为准，本说明不重述其读数。

## 8. 来源与复算

- 本说明由 `scripts/release-notes.sh` 从发布骨架 + `build-manifest.json` + `docs/known-gaps.md` 拼装；「已知缺口」一节原样摘自 `docs/known-gaps.md`，不改一字，行数由脚本核对。
- 需要防篡改时，请从源码重建，并与 `build-manifest.json` 的 `git.headSha` 对账。
