# Unimute 0.1.0-beta1 发布说明

本说明由 `scripts/release-notes.sh` 从发布骨架 + `build-manifest.json` + `docs/known-gaps.md` 拼装，生成件与本文件一一对应。

本说明里的读数全部带 `run id + head sha`；取不到的项在正文里以「**未取到**」标出，并在文末「来源与复算」一节说明原因。产品属性（版本、`headSha`、`jarDate`、产物 sha256、随包 libraries 计数）取自 `build-manifest.json`。

## 1. 这版是什么

- 产品：`unimute`，版本 `0.1.0-beta1`。
- 源码：`headSha = e765a43c07f524aafbcdb37e5da8a128901caf8f`，`jarDate = 2026-12-13T17:20:26Z`。
- 产物：`unimute-loader.jar`、`unimute-libs`；随包 libraries 计数 `9`。来源：run `49139840103` / head `e765a43c07f524aafbcdb37e5da8a128901caf8f` / artifact `dist-release-e765a43c…`（artifact 名以 head 前 8 位开头；id 未取到）。
- **本发产物的 sha256 见随包的 `SHA256SUMS`**：本文件是入库的历史快照，换 head 重打包后这两个值必然变，所以这里不写死。
- 用途：Minecraft 1.20.1 上装载 Fabric / Forge / NeoForge 三类模组制品。三种加载器只作为**输入格式**，运行期主导是我们自己的宿主。

### 1.1 本次构建的核对（三行，均取自生成那一次）

- **版本三同源**：`build.gradle`、`build-manifest.json`、产物名里的版本都是 **`0.1.0-beta1`**（run `49139840103` / head `e765a43c07f524aafbcdb37e5da8a128901caf8f`）。
- **`sha256sum -c SHA256SUMS`**：三行全 **OK**（同一 run / head）。
- **`known-gaps` 行数**：生成件与 `docs/known-gaps.md` 同为 **41 行**（生成器口径 = 所有 `| G-…` 行，两边逐行一致，同一 run / head）。

## 2. 装载面读数（真实制品；只判不装载、不启动游戏）

证据前缀 **E1**：run `49114973489` / head `118075d49ecb0385eb09edb049195954dcfa66cb` / artifact `16678422025` / `load-side/summary-load.tsv` 输入指纹（前 8 位）`c093773c`（**非发布件，仅指认输入**；完整 sha256 不在 `SHA256SUMS` 里，见那次 run 的读数交接）。

1. 本批真实制品的装载面读数：**1 件全生效**（`PASS(load)`）、**26 件进入了运行期但仍有未生效明细**（`PARTIAL_LOAD`）、**18 件在装配阶段被拒绝**（`REFUSED`）；分母固定为 **45 件**。以上四个数同 E1（run `49114973489` / head `118075d49ecb0385eb09edb049195954dcfa66cb`）。
2. 进入运行期的那批里，**21 件**的未生效明细出现在 GAP 明细中（`gap-lines>0`），**另有 5 件**的债不在 GAP 明细里（`gap-lines=0` 而 `not-effective-lines>0`，只能从 `LoadReport` 的其它明细看到）。两数同 E1。
3. 本批制品的 **`NOT_MEASURED` 为 0**；`not-effective-lines` 列上的 **18 处 "-"** 全部落在被拒绝的制品上——它表示「装配阶段就被拒、没有进入运行期」，**不是**「判决 PASS 但注入面没评估」。（两数同 E1）
4. 本组读数的前提是语料里放了 `fabric-api`：**`fabric-api-staged=yes`**（同 E1）。按四态口径，只有 `no` 或 `UNKNOWN` 会让该组读数不进发布数字。
5. 上列数字的口径是**装载面**（`HostLauncher.assemble` 真装配、不启动游戏）。它与**计划面**（转换 + 预检，不装载）**两栏并列**给出，**不合并成一个通过率**；同一批的计划面读数另见「计划面」一栏。

> 脚注：相对 `51d154cb`（`run 49350873969`），`entityculling-forge-1.12.2-mc1.20.1.jar` 由 `REFUSED (ENTRYPOINT_ARGUMENT_UNSUPPORTED)` 转为 `PARTIAL_LOAD`（该入口点本次不调用，其余三件装载并装配成功）；发布头合计 `1 / 29 / 15`（`run 49620147881` / head `fdb1f082218f38239cedfca7cea43efd0d2c4a48`）。

> 引用说明：本节 §2 的读数来自 `run 49114973489` / head `118075d49ecb0385eb09edb049195954dcfa66cb`（入库快照那一发），**不是**本发 head 的读数。

**不写进本说明的三种写法**：任何单一「通过率 / 可用率」（全生效件数极少，折成百分比会被读成「几乎跑不动」）；把「债在 GAP 明细里」与「债不在 GAP 明细里」两批合并成一句「部分可用」；把被拒绝的制品写成「没生效」（被拒是没进运行期，与「进了但带债」不同屏比较）。

## 3. 运行期证据（`gameTest` 首次真跑）

这一节是**运行期证据，不是纸面**：它来自 CI 上 `gameTest` 作业的一次真实执行，不是计划面推演，也不是本机单测。

- 首次真跑：**20 条用例、4 条红**（run `49141326615` / head `9f6dbb5e2e45b872bc009a8206d50f96072b90d2`）。
- **同一发里的红写在同一段**，不藏：4 条红全是 `java.lang.NoClassDefFoundError`（根因 `ClassNotFoundException`），是 **classpath 缺件**，不是断言失败——按该发的判读，缺的是 `com.mojang:logging`（vendored `libs/logging-1.1.1.jar`），批 53 修；**这条修法不影响上面任何一条绿**。
- 派发链的两套正面证据（同一 run）：
  - `HudOverlayDispatchTest` **5/5**（同上一行的 run `49141326615` / head `9f6dbb5e2e45b872bc009a8206d50f96072b90d2`）：前后置派发、取消跳过后置、无 overlay 时不建事件对象、注册 id 不是锚点、重名拒绝；
  - `ForgeEventFactoryNoListenerTest` **9/9**（同上一行的 run `49141326615` / head `9f6dbb5e2e45b872bc009a8206d50f96072b90d2`）：无监听时各方法回退值、两处带码拒绝、事件携带 chance。
- **取证边界**：该发 CI 输出只打印失败用例，上面两套的逐条通过数来自同 run 的 `gameTest` 报告；本机从作业日志只能复核到「20 条用例、4 条红、全为 `NoClassDefFoundError`」，**逐套的 5/5 与 9/9 未从日志复核**。绿的部分不能掩盖同一发里有红——这也是这一节把红放在前面的原因。

## 4. 计划面读数

**未取到**（本版发布说明没有携带同批计划面的独立 run 读数（本稿只绑定了装载面 E1）；需要时按 handoffs/load-side-reading-protocol.md v2 补 `ACCEPTANCE_BATCH group=all` 的 run id + head）

## 5. 不覆盖什么

- **第二阶段四项**：IDE 原生包读取（`META-INF/unimute/declare.json`、`content.json`、`lock.json`）、自有 API 平台、自有模组构建、**Mods 屏多加载器归属**。四项的现状与原因写在 `docs/known-gaps.md` 的「第二阶段（移出 v1 范围）」一节；它们**不覆盖**，本说明也不对其做任何交付承诺。
  - Mods 屏多加载器归属：界面代码在，但没有验收口径——不截图、不做界面走查，就没有一条证据能说明它「对」；本版验收只看代码 / 日志 / 报错，所以**不覆盖**。
- **模型渲染面未承载（三档 Forge 扩展键：`render_type` / `minecraft:geometry` / `loader`）**：原版反序列器**遇未知键不报错、只当普通模型画**（用它读得到的 `parent` / `textures`），所以缺这三族的表现是**几何缺失或画错，不是加载失败**。早先把 `elements` / `ambientocclusion` / `display` / `overrides` 也记成缺口是**我们的记账错**（原版本来就读这些键），划掉后 `CLIENT_UNMAPPED` 由 **2277** 降到约 **875**（`run 49143079832` / head `31c846af9`）——**掉的是账，不是能力**；不许为了数字好看去抹计数（详见 `docs/known-gaps.md` G-32）。
- **「每一件都完整支持」这类承诺**：本版对已知缺口逐条记账，不承诺任何一件制品零缺口。

## 6. MixinExtras 与「一族」条目

一个总数说明不了问题：读者无法判断是「少支持了一样东西」还是「这一族我们全没做」。所以本说明里凡出现「一族 / N 件」，都必须能下钻到逐件：制品名、缺的注解或形态（带码）、证据行（`run id + head` 或 `文件:行`）。

- **MixinExtras**：**未取到**（G-29 尚未立项，逐件清单（制品名 / 缺的注解或形态带码 / 证据行）未生成）
- **家族歧义与继承余量**：**未取到**（逐件清单未生成；只按 docs/known-gaps.md 的条目编号引用）
- **装载面三族余量**（`CLIENT_UNMAPPED` / `EVENT_UNMAPPED` / `CLIENT_GUI_CUSTOMIZE`）：**未取到**（逐件清单未生成；口径见 docs/known-gaps.md）

## 7. v1.1 的验收起点（第一条：两件前置）

v1 不做渲染（见 §5「模型渲染面未承载」）。v1.1 的验收清单**第一条**是下面两件前置，**各自都要带「真机跑通一次」的证据**：

1. **`RESOURCE_RELOAD` 派发出口**——今天只有绑定、没有派发点（G-31：枚举、扫描器、`ClientBinder` 都在，`ClientHooks` 只有 `fireTick`）。
2. **原版模型装载注入点**——需要自实现 `BakedModel` / `BakedQuad` 这一层，才能接进原版烘焙路径。

**v1.1 的范围是「给 Forge 扩展键补承载」**（上面那三族），**不是写转换器**：原版自己会解析基础模型，我们缺的只是这三族键的承载。

为什么强调「真机跑通一次」：**我们现有的注入全是模组 mixin 目标**，自造注入（落到原版类上）**从没在真机跑通过**；`inject/patch/ForgeVanillaPatchTable` 只做成员补丁，不构成注入点落地的证据。

两条各自估 >1 天（取证时估算，不是承诺）。

## 8. 数字口径

- 所有数字按 `handoffs/load-side-reading-protocol.md` v2 核：**四行环境证据**（`evidence.corpus` / `evidence.dist` / `evidence.namespace` / `evidence.fabric-api`）、**两栏并列**（件数栏 / 能力栏）、**四态**（`PASS` / `PARTIAL_LOAD` / `REFUSED` / `DID_NOT_RUN`，`NOT_MEASURED` 单列、不进任何比率）；`DID_NOT_RUN>0` 时不出通过率。
- 每条读数带 `run id + head sha`；取不到写「未取到」。跨树的两个数并排时，必须同时写明两棵树的 head。
- 已知缺口与未验证项：以 `docs/known-gaps.md` 的缺口索引（`open` / `fixed(<sha> + 证据)` / `无入口`）与其中标「未取证」的段落为准，本说明不重述其读数。

## 9. 来源与复算

- 本说明由 `scripts/release-notes.sh` 从发布骨架 + `build-manifest.json` + `docs/known-gaps.md` 拼装；「已知缺口」一节原样摘自 `docs/known-gaps.md`，不改一字，行数由脚本核对。
- 需要防篡改时，请从源码重建，并与 `build-manifest.json` 的 `git.headSha` 对账。

## 已知缺口（原样摘自 `known-gaps.md`，未改一字）

| 编号 | 一句话缺口 | 归属线程/层 | 证伪形态 | 验证入口 | 状态 |
| --- | --- | --- | --- | --- | --- |
| G-01 | 注入请求的字节码改写**只剩两块没落地**：`@ModifyArgs` 一族（缺 `org/spongepowered/…/invoke/arg/Args` 垫片，`InjectionEngine#hasRewrite` 对它返回 false）与 MixinExtras 注入族（`WrapOperation` / `ModifyExpressionValue` / `ModifyReturnValue` / `WrapMethod`）。`@ModifyArg` / `@ModifyConstant` 的改写已落地并有字节级正例（2026-12-13 核，原叙述「参数与常量变换一律未实现」是旧的） | L4 `inject/**` | 跑 `UNIMUTE_TASKS="test" bash ~/.capy/work/unimute-build.sh . --tests '*ModifyArgAppliedShapeTest*'`（3 条全绿 = 参数改写落地，已核）；跑 `--tests '*InjectorMetaAnnotationsAreObservationsTest*'`：仍把 `WrapOperation` 记成 `MIXIN_INJECTOR_UNSUPPORTED` = MixinExtras 半未修。整行转 `fixed` 要等这两块都有落地用例 | `src/test/java/dev/unimute/inject/arg/ModifyArgAppliedShapeTest.java` | open |
| G-02 | 上游启动插件阶段（`META-INF/services/…`）看见了但没有阶段可落 | L1 码 + L6 `boot/**` | 造一件带 `META-INF/services/cpw.mods.modlauncher.api.ITransformationService` 的探针启动一次：日志出现 `LAUNCH_PLUGIN_UNSUPPORTED` = 仍未修，出现插件执行行 = 修好。今天 `grep -rl LaunchPlugin src/test scripts` 为 0 | 无入口 | 无入口 |
| G-03 | 入口点描述符里的某类参数宿主提供不了实参 | L5 `host/**` | `--tests '*EntrypointArgumentProviderTest*'` 绿，且 `bash scripts/judge-corpus.sh` 逐件 `refusal` 行里 `ENTRYPOINT_ARGUMENT_UNSUPPORTED` 计数为 0 | `src/test/java/dev/unimute/host/EntrypointArgumentProviderTest.java` | open |
| G-04 | 成员级「加载器视野没覆盖到这个拼写」 | L3 `preflight/host/**` | 今天 `--tests '*ViewTargetCoverageUnprovenTest*'` 绿的是「未覆盖 → 产出该码」；修好后同一输入必须改判成 `MIXIN_TARGET_*_UNRESOLVED`（模组缺陷），该用例随之改断言 | 无入口 | 无入口 |
| G-05 | 类级「加载器说不了它在不在」 | L3 `preflight/host/**` | `--tests '*RealHostIndexTest*'` 的 `realHostIndexClearsClassUnresolvedForRealArtifacts` 绿，且 lithium 那 11 条 `class_` 目标在 `refusal` 行里归零 | `src/test/java/dev/unimute/preflight/host/RealHostIndexTest.java` | open |
| G-06 | 打包启动里没有仓库根，条款表取不到 | L1 `contract/**` | `bash scripts/entry-jar.sh dist/unimute-boot-0.1.0.jar` 之后在仓库外 `java -jar`：判决行仍带 `clause=` 且日志无 `CLAUSE_REGISTRY_UNAVAILABLE` = 修好，出现该码 = 仍缺 | 无入口 | 无入口 |
| G-07 | Forge 制品的 SRG 成员命名空间没投影到选择器与 `@Shadow` 成员 | L2 `convert/RefMap` + L3 | `bash scripts/judge-corpus.sh` 单跑 `touhoulittlemaid-1.5.3-forge`：`refusal` 行里 `MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN` 计数 0，且该件逐件 `gaps=0` | `scripts/judge-corpus.sh` | open |
| G-08 | 25 个真实客户端类没被 mojmap 覆盖（7436 → 7411） | L3 `preflight/host/**` | `--tests '*RealHostIndexTest*'` 的 `unmappedClassesAreWhyOneIndexServesOneNamespace`：25 个类各自贴齐「类事实 + 成员表 + 索引键」后该数归零；归零前任何「这个类不存在」的结论都要打折扣 | `src/test/java/dev/unimute/preflight/host/RealHostIndexTest.java` | open |
| G-09 | P5 命名空间：同单元重复事实、已带前缀的名字、存盘整份清理、裁定重复调用共同导致误改名 | L2 `plan/**` + `convert/member/**` | 判定面对 lithium / krypton / sodium 各跑一次：逐件行出现 `member-namespace … renamed=0`，且 `MEMBER_RENAMED` 与引用陈旧拒绝各 0 行；`--tests '*MemberNamespace*Test*'` 绿 | `src/test/java/dev/unimute/plan/MemberNamespaceIdempotenceTest.java` | fixed(ea9e61d2b + 三件 renamed=0) |
| G-10 | 方法体 `Code` 字节的直接比较需要自写 class 读取器（ASM 9.11.1 没有 `readBytecode`），今天只有类文件级 sha 快路径 | L4 `inject/**` | `grep -rn "readBytecode" src/main/java` 命中我们的读取器且被 A4 落点比较调用，同时一次双加载器注入的启动摘要出现快路径命中计数（今天这类输入必走归一化慢路径） | 无入口 | 无入口 |
| G-11 | 同一落点上两条不同注入的指令级合成（相同前缀 + 不同后缀合并成一段新代码） | L4 `inject/**` | 造一件两条 `@Inject` 打同一 `@At` 的探针模组（`scripts/probe-mod`）：日志里两条处理器的探针 token 都出现、且出现「合成」行；今天的结局只有「一份代码两个名字」或「玩家选择」 | 无入口 | 无入口 |
| G-12 | `LoadReport.abandonedLines()` / `CapabilityGap#carryReport` 曾只由测试调用 | L1 `failure/**` + L5 消费 | 已核（2026-12-13）：`HostLauncher#reportAbandoned` 印 `abandoned-section artifacts=… lines=…` 与逐条 `abandoned …`，数据取自 `report.abandonedLines()`；Mods 屏模型 `LoadOutcomeModel.from(Optional<LoadReport>)` 读同一个对象。读数：`--tests '*FacadeGapReachesAbandonedSummaryTest*'` → `tests=3 skipped=0 failures=0 errors=0`；真实沙箱启动日志 `36-A-boot.log:4971` 有 `abandoned-section artifacts=3 lines=676`（该日志 2026-12-06，非本轮重跑） | `src/test/java/dev/unimute/host/FacadeGapReachesAbandonedSummaryTest.java` | fixed(b68d53a38 + d31ab40c6 + 用例 3 绿 + 36-A-boot.log:4971) |
| G-13 | `convert/GapLedger#reconcile` 把声明总数写成 `carried + gaps.size()`，差值恒 0，对账从上线起没生效过 | L2 `convert/**` | 造一件「声明数 ≠ 携带数」的制品走 `LoaderPipeline`，reconcile 必须抛；今天同一输入不抛（恒等） | 无入口 | 无入口 |
| G-14 | `scripts/sandbox-run.sh` 曾把 `exit=1` 直接记 `refused`、不看判决行 → 崩溃与拒绝同形 | L6 `scripts/**` | 已核（2026-12-13）：`sandbox-run.sh` 里 `refused` 这个词 0 次出现（`grep -n refused scripts/sandbox-run.sh` 无输出），归因统一走它第 95 行 source 的 `scripts/lib/verdict.sh`；三份同退出码（都是 1）的日志实跑该函数得 `REFUSED` / `CRASHED` / `DID_NOT_RUN` 三种结论——退出码不再决定归因 | `scripts/sandbox-run.sh` | fixed(cd725b1c6 + 三档实跑 REFUSED/CRASHED/DID_NOT_RUN) |
| G-15 | 五档装载顺序第 1 档在生产路径恒为假阴性（`registersIntoVanillaRegistry` / `overridesVanillaData` 恒 `Signal.UNKNOWN`） | L5 `host/**` | 一次真实整批启动的摘要里第 1 档件数 > 0；今天 `--tests '*LoadOrderTest*'` 绿的正是「证据不足退第 3 档」，修好后该用例改判 | 无入口 | 无入口 |
| G-16 | 模组字节残留门的结局③（表里有映射、输出仍是原名 → `WRITTEN_BYTECODE_INVALID`）没在真实输入上分过类 | L5 `host/**` | 两代映射表拼接、绕过 `ModByteProjection.project` 的写字节路径、表退化三类中任一类真实或构造输入被它拒一次，附制品名 + sha + 台账原文 | 无入口 | 无入口 |
| G-17 | `PLAN_REGISTRATION_ID_TWICE` 在 `LoaderPipeline#planUniqueness` 上拿到的是空事实表，生产路径不可达 | L1 `plan/**` + L5 接线 | 造一件同一制品两个单元声称同一 `registryKey#namespace:path` 的制品走 `LoaderPipeline.convert → planUniqueness`，台账出现该码；今天传进去的是空表 | 无入口 | 无入口 |
| G-18 | 1.20.1 的 Forge 系身份分不清 Forge 与 NeoForge（三条候选判据全部落空） | L2 `convert/LoaderClaims` + L5 `adapt/identity` | `--tests '*ForgeLineIdentityTest*'` 绿，且同一制品的 `LoaderClaims.select` 结果与身份答复一致（`isForge()=true` / `isNeoForge()=false`，启动摘要带「身份推定 family=forge-line」行） | `src/test/java/dev/unimute/adapt/identity/ForgeLineIdentityTest.java` | open |
| G-19 | Access Widener：字节已放宽，判定档 `AccessVerdict.WIDENED` 从未产出（`AccessWidenerView#of` 无生产调用点） | L5 `host/**` + L4 `preflight/**` | 字节侧 `--tests '*AccessWidenerApplicationTest*'` 绿且摘要 `access-widener declared/applied/missed` 有读数；判定档在真实件上与 `JarInjectionTargetRegistry#accessOf` 输出里 `WIDENED` 计数非 0 | `src/test/java/dev/unimute/host/AccessWidenerApplicationTest.java` | open |
| G-20 | `net.neoforged` 身份查询垫片暂不实现 | L5 `adapt/**` | 语料扫 `INVOKESTATIC net/neoforged/fml/Platform.isNeoForge()Z` 是否出现在被调用方法体里：计数 > 0 = 触发条件成立（届时必须建），今天为 0；点号反射串不算 | 无入口 | 无入口 |
| G-21 | `LOADER_FAMILY_AMBIGUOUS` 的归档口径（我方债，不是 `MOD_CONFLICT` / `MOD_DEFECT`） | L1 码 + L2 `convert/ForgeLineGap` | `--tests '*ForgeLineGapTest*'` 绿，且报表里该码进缺口计数、命中件判 `PARTIALLY_EFFECTIVE` 而不是 `REFUSED` | `src/test/java/dev/unimute/convert/ForgeLineGapTest.java` | open |
| G-22 | 安装程序没在真实启动器上端到端验证过（全部判据都在 `@TempDir` 假实例上） | L6 `install/**` | 真实启动器：装一次 → 版本列表出现 `1.20.1-unimute` → 启动 → 日志出现 `UNIMUTE_ENTRY passThroughArguments=` 与 `mod-mappings tables=` 两行 | 无入口 | 无入口 |
| G-23 | `dev.unimute.semantic` 包与随包 `semantic/shape/*.json` 已删（#470），发行件不得带回来 | L1 / 主 | `bash scripts/check-dist-has-no-shape-assets.sh <dist.jar>` 退出 0；退出 2 = 没跑起来（不算过），退出 1 = 条目被带回来了 | `scripts/check-dist-has-no-shape-assets.sh` | open |
| G-24 | `coerceReturnType` / `captureTargetArgs` 无读者，`@Redirect` / `@ModifyArg` 处理器返回值不按签名强转 | L4 `inject/**` | 扫参评制品每条 `@Redirect` / `@ModifyArg` 处理器：`Type.getReturnType(handler.descriptor()) != Type.getReturnType(calledDescriptor)` 的条数 > 0 即触发，命中后引擎调用点必须生成 `CHECKCAST` / `I2J` 并有用例 | 无入口 | 无入口 |
| G-25 | 形状档案删除后的反向闸门（发行件里 `semantic/shape` 条目数必须为 0） | L6 `scripts/**` | `bash scripts/check-dist-has-no-shape-assets.sh <dist.jar>` 退出 0；有条目时退出 1 并逐条打印；缺产物退出 2 = 没跑起来 | `scripts/check-dist-has-no-shape-assets.sh` | open |
| G-26 | `ENTRYPOINT_INACCESSIBLE` 在当前运行形态不可达（`Constructor#trySetAccessible()` 对未命名模块里的类返回 true） | L5 `host/**` | `--tests '*PrivateConstructorEntrypointTest*'` 绿 = 仍不可达（断言 `Outcome.Ran`）；它变红 = 第一次真实触发，届时改为断言该码 | `src/test/java/dev/unimute/host/PrivateConstructorEntrypointTest.java` | open |
| G-27 | 成员名写 mojmap、索引是 intermediary 时，裸名与带描述符的引用仍然对不上（本笔修好「类名拼写」后暴露，modernfix 121 条假缺口） | L3 `preflight/host/**` | `bash scripts/judge-corpus.sh` 单跑 `modernfix-forge-5.28.9+mc1.20.1.jar`：`refusal` 行里 `MIXIN_TARGET_MEMBER_UNRESOLVED` 计数降为 0，且 32 件前后表无任何一件上涨；今天是 121 条，样本 `net.minecraft.class_4599#put`（映射表里是 `method_23798`，宿主里有） | `scripts/judge-corpus.sh` | open |
| G-28 | **Forge 追加成员**：只在 Forge 打补丁的客户端里存在、映射表也不覆盖的成员，今天会被报成 `MIXIN_TARGET_MEMBER_UNRESOLVED`（形如「模组写错成员」） | L5 垫片面 + L3 `preflight/host/**` | `bash scripts/judge-corpus.sh` 单跑 `modernfix-forge-5.28.9+mc1.20.1.jar`：这类目标的 `refusal` 行必须换成一枚**我方债**码（宿主能力面缺口），不再是 `MIXIN_TARGET_MEMBER_UNRESOLVED`；修前 8 条，样本见下方第十一节 | `scripts/judge-corpus.sh` | fixed(09b2bd1d3 + modernfix 成员级 8→0、32 件 `MEMBER_UNRESOLVED` 13→0 / `MEMBER_NOT_PROVEN` 0→13、合计 gaps 542→542) |
| G-29 | **MixinExtras 注入族**（`@WrapOperation`/`@WrapWithCondition`/`@ModifyExpressionValue`/`@ModifyReceiver`/`@ModifyReturnValue`/`@Local`/`@Share`）：13 件真实制品命中、全部只到带码拒绝，一条都没落地；注入面此前对这些注解静默 `continue` | L4 `inject/**` | load-side 那一发的 artifact 里 `supplementaries-1.20-3.1.45-fabric.jar` 的 stdout 必须出现带码行、且理由含 `@com.llamalad7.mixinextras.sugar.Local`（全限定名）；今天未取到（`--run` 路径 `classes=0`，注入面不可观测），逐件表见 §G-29 | `scripts/load-side/HostAssembleProbe.java` | open |
| G-30 | **SRG refmap 的表输入**：`mixinConfig.refmap-srg` 这一族（18 件 / 210 行）的翻译层**已在**（`SrgMapping.projectMember` / `RefMap.unprojectedSrg`），缺的是 SRG→official 表没被 `SrgMapping` 认的路径接上——接受面日志今天打的是 `srg-mapping maps-source=classpath` | L2 `convert/**` + L6 取数 | 判据：接受面日志的 `srg-mapping maps-source` 从 `classpath` 变 `tsrg`，且 `mixinConfig.refmap-srg` 行数下降（18 件里仅 `Jade` 可能因此变干净，其余 17 件仍带别的缺口——**收益是减行、不翻转判决**）；修法见 §G-30 | `scripts/mojang-inputs.tsv` | open |
| G-02 | 启动插件阶段看见了但没有阶段可落 | 带 `META-INF/services/…` 的探针 + 启动日志里找 `LAUNCH_PLUGIN_UNSUPPORTED` 的判据 | L6（`scripts/**` 起探针）+ L1（码） |
| G-04 | 成员级视野没覆盖到这个拼写 | 输入必须改判成 `MIXIN_TARGET_*_UNRESOLVED` 的对照用例（今天只有「未覆盖 → 产出该码」那一向） | L3 |
| G-06 | 打包启动里条款表取不到 | 仓库外跑 entry jar 的 harness（今天的用例只证明仓库内取得到表） | L6 + L1 |
| G-10 | `Code` 字节比较缺自写读取器 | 快路径命中计数要能从一次双加载器注入里读出来 | L4 |
| G-11 | 两条注入落在同一 `@At` 的指令级合成 | 一条「前缀 + 后缀不同」的探针模组与合成后行为断言 | L4 |
| G-13 | GapLedger 对账恒等 | 一件「声明数 ≠ 携带数」的制品，让 reconcile 真的抛一次 | L2 |
| G-15 | 装载顺序第 1 档恒为假阴性 | 生产侧两个证据源接上后，一次真实整批上的档位分布 | L5 |
| G-16 | 残留门结局③没分过类 | 一类可达输入（两代表拼接 / 绕过投影 / 表退化）与它被拒的台账 | L5 |
| G-17 | `PLAN_REGISTRATION_ID_TWICE` 生产不可达 | 「注册事实 → 单元」归属判据接上后的一件制品 | L1 + L5 |
| G-20 | `net.neoforged` 垫片暂不实现 | 语料扫「被调用方法体里的 `INVOKESTATIC net/neoforged/…`」的作业 | L2（扫）+ L5（建垫片） |
| G-22 | 安装程序没在真实启动器上跑过 | 一台装了官方 / PCL2 / HMCL 的机器与一次真实安装 + 启动 | L6（需要人配合） |
| G-24 | `coerceReturnType` 无读者 | 全语料扫「处理器返回类型 ≠ 被替换调用返回类型」的作业 | L4 |

来源：`known-gaps.md@e765a43c07f524aafbcdb37e5da8a128901caf8f`

## 校验与签名

本版不签名。`SHA256SUMS` 只防传输损坏，不防篡改；需要防篡改请自行从源码重建，
并与 `build-manifest.json` 的 `git.headSha` 对账。
