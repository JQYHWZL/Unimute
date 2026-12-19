# 已知缺口（当前轮）

> **判据（2026-12-12 起只有一个数）：`PASS ⇔ 该制品 `artifact … gaps=` 为 0`。**
> 这一个数由产品按**制品**从同一份欠账记录求并（`LoaderPipeline.recordDebt` → `artifactOutcomes()`），
> 转换期缺口、注入面那几轮的欠账都算在内；脚本只读它，不再数 `DEBT` 行、也不再从 `DEBT … 模组=` 重算。
> 观测另走独立一行 `debts total=/attributed=/unattributed=`（两数不等就是有欠账没归到件上，也不许让脚本去猜）。
> 逐件行还带 `surface=evaluated|skipped`：整批在依赖/转换阶段就被拒时预检一次都没跑，那一行的 `gaps=0`
> 说的是「我们没评过」而不是「它没有债」，这种行记 **`NOT_MEASURED`**（不进分子，也不并进 `NOT_RUN`）。
>
> - **已修（原「待修」那条判据缺陷）**：改之前 `balm-forge-1.20.1-7.3.44.jar` 逐件行写 `gaps=0`、日志里却有 32 条
>   `DEBT 放弃：…`，于是 **batch 判它 PASS、single 判它 PARTIAL——同一件两个判决**。根因：逐件行只数转换期缺口；
>   batch 侧按 `DEBT … 模组=<id>` 归件重算，而注入面那几轮的欠账行字段是 `clause=/subject=/detail=`，没有 `模组=`。
>   修法：欠账只有一处产生，逐件行按制品求并；两处重算全部删掉。
> - **本机产线自检（`single` 模式，`f31409d88` + 本笔，加载器 jar sha256 `ba564898e09be269f27779d4e0a1a7fc1e90735dd5d298b897df79ab98cf75fa`）**——
>   **这一组只算产线验证，不进发布说明、不当趋势；发布数字只认 CI 的 batch 结果（按分组，`NOT_MEASURED` 单列、不进分母也不进分子）**：
>   ```
>   ACCEPTANCE_BATCH group=all total=45 PLAN_OK=1 PLAN_PARTIAL=25 REFUSED_OURS=19 REFUSED_MOD=0 DID_NOT_RUN=0 NOT_MEASURED=0 plan_ok_rate=0.0222   (mode=single；该次运行早于本笔改名，原文打的是 PASS=1/PARTIAL=25，本笔只改类别名、不改判决)
>   ```
>   唯一 PASS 是 `cloth-config-11.1.136-forge.jar`；`balm-forge-1.20.1-7.3.44.jar` 由 PASS → `gaps=27`（等于它自己 27 条 `DEBT`）。
> - **本机整批（`batch` 模式，45 件一次装载）`batch exit=1`**（4 组 `MOD_ID_DUPLICATE` 在依赖阶段整组拒绝）：
>   `NOT_MEASURED=4 PARTIAL=33 REFUSED_OURS=8`，`debts total=2747 attributed=2747 unattributed=0 surface=skipped`——
>   **这一版整批不产生通过率**：注入面没评估，PASS 不成立（这正是本次要堵的形态）。
>   CI 的正式读数见本笔 PR 的 head 树（run id / sha 由交付报告给出）。
> - 缺口码分布（single 逐件日志诊断，**不进对外数字**）集中在 `UNIQUE_MEMBER_UNSUPPORTED` / `METADATA_KEY_UNSUPPORTED` /
>   `MIXIN_INJECTOR_UNSUPPORTED`，逐码表见 `handoffs/acceptance-runbook.md` §7。
>
**先读这一页，再看通过率。** 缺口是债，不是通过：`gaps>0` 的制品判决记 `REFUSED`（加载器自身的债），
不进通过率分子。只有四类算非加载器问题——模组冲突、模组重名、重复模组、不正常依赖。

每条都带码：码是唯一入口，报表按码聚合；码表在 `failure/CapabilityGapCodes`、
`failure/LedgerCodes`（注入台账，第三族）、`failure/Refusals`（制品级拒绝）。

## 明示例外：「能力缺口记债继续」在这一档不适用（2026-12-16 主导者与项目经理同时批）

**这一条不按「记债 + 继续加载」办，而是带码拒绝。** 下一笔看到它的人不要再按默认口径把它推一遍。

- **码**：`LedgerCodes.MERGE_STATIC_INIT_UNIMPLEMENTED`（注入台账第三族，产出点唯一：`inject/injectAt/MixinMerge`）。
- **输入形态**：混入类的 `<clinit>` 体用了局部变量槽（`max_locals > 0`，或体里出现任何 `*LOAD`/`*STORE`/`IINC` 的槽号）。
- **处置**：整条合入拒绝，理由写清「这条混入的静态初始化我们搬不了（用了局部槽）」。归因 `LOADER_DEFECT`
  （我们合入范围没覆盖），不是模组的错。
- **为什么这里不做「记债继续」**：混入的静态初始化被跳过后，它赋值的静态字段恒为 `null`。玩家那边看到的不是
  「少了一个功能」，而是**加载器在游戏初始化里抛 `NullPointerException`**（`Registries.<clinit>` 里那一次就是这样），
  没人能从那条栈追到「我们少搬了一段初始化」。**推迟成运行期莫名 null 比当场拒绝更糟**，所以这一档的结局只能是拒绝。
- **为什么不能「猜着拼」**：内联进宿主 `<clinit>` 意味着两段体共用同一个局部变量数组，宿主那一段的槽号已经写死，
  我们的体再用同一批槽就是互相踩；仓里没有第二套槽编号，猜出来的字节是「看起来对、跑起来错」。
- **证伪（这一档真的会分类一次）**：`src/test/java/dev/unimute/inject/injectAt/MixinClinitMergeTest.java#aStaticInitialiserThatUsesLocalSlotsIsRefusedWithItsOwnCode`
  ——同一份夹具，唯一变量是混入 `<clinit>` 体里多一条 `ASTORE 0`，判决从「合入成功」变成这个码。

## 已知边界：无 donor 的 Forge 装载下不装能力成员

**无 donor 的 Forge 装载下，`BlockEntity`/`Entity` 的 `getCapability` 四成员不安装**——该装载本身已在 patch 处带码拒绝。

## 第二阶段（移出 v1 范围）

2026-12-13 用户定了第一版发布范围，下面四项**移出 v1**：不阻塞发布，也不再排活。它们**不进**下面的缺口索引（索引只收「v1 要还的债」），也**不改任何既有 G 条目的状态**——G 条目讲的仍然是我们自己的缺口，与本节的发布范围划分是两回事。

**总口径（一句可 grep 的话）：本版验收只看代码 / 日志 / 报错；任何需要截图或界面走查才能验的项目，一律不属于 v1 交付面。** 下表每一项的「为什么不在 v1」，几乎都能落回这一句。

| 移出的项 | 现状（照实） | 为什么不在 v1 |
| --- | --- | --- |
| IDE 原生包读取（`META-INF/unimute/declare.json`、`content.json`、`lock.json`） | 半完成：清单格式与读取链都没有闭合，也没有一条用例证明「读出来的清单能驱动一次装载」 | IDE 侧仍处于半完成阶段；v1 以 jar 制品的装载为准 |
| 自有 API 平台 | 未建。v1 提供的是为兼容模组而垫的三类面（fabric-loader 面、Forge/NeoForge 面、MixinExtras 面），不是自有 API | v1 不做自有 API 生态 |
| 自有模组构建 | 未建 | 我们目前没有自有模组，构建链没有消费者 |
| Mods 屏多加载器归属（界面上的模组来源/归属展示） | 界面代码在，但没有验收口径：不截图、不做界面走查，就没有一条证据能说明它「对」 | 我们不做 UI 验收、不看界面；验收只看代码 / 日志 / 报错三样，所以这块在 v1 里既不能验，也不该承诺 |

引用口径：谈这四项时一律写「**不在 v1 范围**」或「第二阶段」；**不许把它们写成 v1 交付面的一部分**——那会让读者以为 v1 包含它们。

## 缺口索引（28 条）

**这一节是下一轮派活的来源**：每条缺口都写成「怎么算修好 / 谁去修 / 怎么验证修好了」。
§一–§九 是原有叙述（成因、教训、修前读数），一字未删，只在每条前面加了 `<a id="g-NN"></a>` 锚点供本表跳转。

**状态只有三档**：

- `open` —— 缺口仍在，且下面有能判它的入口：跑入口就能看出修没修；
- `fixed(<sha> + 证据)` —— 已修，sha 与读数写在这一格的括注里，正文只留锚点；
- `无入口` —— 今天没有任何命令能证明它修好了。**这一档本身是债**，清单见下一节。

**证伪形态只写「跑哪条命令、看哪一行出现/不出现」**，不写「应能正常加载」。写不出这个形态的缺口，状态必然落到 `无入口`。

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
| G-19 | Access Widener：判定档 `AccessVerdict.WIDENED` 曾从未产出。两条根因：①`AccessWidenerView#of` 生产零调用（注册表十个构造点全传 `empty()`）；②视图按名字匹配、而 IR 目标写作 `owner#name+descriptor`，记整串/查裸名**永远不相等**（判据从上线起没命中过） | L5 `host/**` + L4 `preflight/**` | 判定档在真实件上 `accessOf(…, 该模组声明)` 的 `WIDENED` 计数非 0；字节侧 `--tests '*AccessWidenerApplicationTest*'` 绿。**读数**：`lithium.accesswidener` 30 条声明→对照组 widened=0（NOT_ACCESSIBLE 12）/ 交出声明 widened=**12**；`architectury.accessWidener` 366 条→对照组 0（NOT_ACCESSIBLE 128）/ 交出声明 **128**；本机 javac+JUnit 跑判定侧新用例 + 上述字节侧用例共 **18 tests / 0 failed** | `src/test/java/dev/unimute/preflight/host/AccessWidenerVerdictTierTest.java` | fixed(e635c1630 + 真实件 widened=12/128、对照组 0；18 tests 0 failed)。**仍未做**：计数还没进启动摘要（打印点归 L5 `host/**`） |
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
| G-31 | **`RESOURCE_RELOAD` / `CLIENT_RESOURCES` 绑了但没有派发出口**：`ClientHook.RESOURCE_RELOAD` 被扫描器认出来并绑进 `ClientHooks`，但全仓没有一个派发点——订阅登记了、运行期永远不会被调用，**连缺口行都不产生** | L5 `host/**` + `adapt/client/**` | 判据是「派发行存在」，不是「重载能用」：今天 `grep -rn "fireResourceReload" src/main/java` 为 0，`ClientHooks` 只有 `fireTick`；修好后启动摘要应出现 `resource-reload` 派发行、台账有对应 `APPLIED`，且该行能从 `scripts/load-side-acceptance.sh` 的产物里 grep 到。今天 0 行 = **不可观测**，不是「已生效」 | `scripts/load-side-acceptance.sh` | open |
| G-32 | **模型渲染面未承载（三档，2026-12-14 改判）**：模组自带的模型只作为声明被记录、**没有读者**；真正没承载的是三族 **Forge 扩展键**：`render_type` 121 / `minecraft:geometry`（基岩格式）115 / `loader`（obj 等外部几何）106。原列的 `elements`(1235)、`ambientocclusion`(112)、`display`(17)、`overrides`(13) **是记账错**——原版反序列器本来就读它们（见正文），已划掉 | L5 `host/**`；v1.1 含 L4 `inject/**` | 判据是「三族的键被承载」：今天 `CLIENT_UNMAPPED` 分档里这三族命中、且原版 `BlockModel$Deserializer` 的常量池里 `render_type`/`minecraft:geometry`/`format_version` **各 0 命中**（整 jar 7388 个 class）。**掉的是账、不是能力**：划掉四档后 `CLIENT_UNMAPPED` 由 2277 降到约 875（按分档相减是 900，差 25 说明分档有重叠，精确值未取到）。**不许靠「解析即抹除计数」让 CR005 归零** | `scripts/load-side-acceptance.sh` | open |
| G-33 | **1.20.1 没有自己的版本表**：`manifest.json` 里 1.20.1/mojmap 只有条目 + `absent`，磁盘上 0 字节 ⇒ 「1.20.1 ↔ 任意版本」的判定中止在「本机没有这份字节」，而症状看起来像「这一版没有表」 | L3 `libs/version-tables/**` + 生成脚本 |  `mapped>0` **且** `class_` 出现次数 `=0`（两条必须同时：方向给反时生成器不报错、静默产出全 identity）。**读数**：`1.20.1-mojmap-fc1c18e0.tsv.gz` sha256 `fc1c18e0…`，`classes=32979 / members=96612 / mapped=7411 / identity=25`，`class_`/`method_`/`field_` 各 0 行；`verify-symbols.py --sample 100 --mutation-check` 对真实客户端 jar 100/100 present、0 absent；另有一条独立路径（翻转 intermediary 表 + 1.20.1 宿主索引 jar）与上表**逐字节相同** | `libs/version-tables/1.20.1-mojmap-fc1c18e0.tsv.gz` | fixed(ffe5417b1 + 上列读数) |

**读表须知三条**：

1. **G-01 是同一笔债的两个出口**（`ARG_TRANSFORM_UNIMPLEMENTED` 与 `MIXIN_INJECTOR_UNSUPPORTED`），派活时当一项，不要让这两行各被派一次。
2. **§四「明确不在范围内」不入表**：那是威胁模型声明，不是我们欠着的功能；硬塞进来会把「不在威胁模型内」读成「我们欠着」。
3. **`open` 不等于「没核过」**：2026-12-13 复核了三条疑似过期的叙述，两条按证据转 `fixed`、一条按半笔写实（见文末「复核结果」）。其余 `open` 行本轮没重跑。

## 无入口：12 条没有验证入口的缺口（下一轮派活的来源）

这 12 条今天**没有任何命令能证明它修好了**——它们要么只能由测试构造、要么需要一次真实运行而脚本还没有这一档。**这本身就是债**：一条没有入口的缺口，下一轮既不能判它修没修，也不能判它有没有回归。

| 编号 | 一句话缺口 | 缺什么入口 | 谁去建 |
| --- | --- | --- | --- |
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

## 复核结果（2026-12-13：把「文档里说的」与「代码里做的」对上）

索引时看到三处叙述与代码可能不符。第二天逐条取证，**能贴原文与读数的才改状态**：

### G-14 → `fixed(cd725b1c6 …)`：`exit=1` 不再被当成拒绝

- 原文：`scripts/sandbox-run.sh` 里 **`refused` 一次都不出现**（`grep -n refused scripts/sandbox-run.sh` 无输出），第 95 行 `. "$HERE/lib/verdict.sh"` 是唯一归因入口；`scripts/lib/verdict.sh` 的 `unimute_verdict()` 按「判决行 > 崩溃 > 退出码」排优先级，`USAGE`（退出码 2）、`DID_NOT_RUN`（无判决行且无崩溃证据）各占一档。引入提交 `cd725b1c6`（2026-12-12，`sandbox: 判决行优先，退出码不再当拒绝`）。
- 读数：三份**退出码都写 1** 的日志喂同一个函数，得到三种结论：

```
refused  exit=1  verdict=REFUSED judgement=refused refusal=MOD_DEFECT/MOD_METADATA_MISSING crash=none run_evidence=0
crashed  exit=1  verdict=CRASHED judgement=none refusal=none crash=main run_evidence=0
notrun   exit=1  verdict=DID_NOT_RUN judgement=none refusal=none crash=none run_evidence=0
```

- 未取证的：整机 `sandbox-run.sh` 一次崩溃启动（本轮没起 MC），所以这一格只到函数级。

### G-12 → `fixed(b68d53a38 + d31ab40c6 …)`：摘要与 Mods 屏读同一份 `LoadReport`

- 原文：`host/HostLauncher.java:1073` `List<String> lines = report.abandonedLines();`，随后 `out.accept("abandoned-section artifacts=" + report.artifacts().size() + " lines=" + lines.size());` 与逐条 `out.accept("abandoned " + line)`；Mods 屏一侧 `host/builtin/LoadOutcomeModel.from(Optional<LoadReport>)` 读的是同一个对象。引入提交 `b68d53a38`（2026-11-30，启动摘要）与 `d31ab40c6`（2026-12-01，模组屏与制品详情读同一份报告）。
- 读数：`--tests '*FacadeGapReachesAbandonedSummaryTest*'` → `tests="3" skipped="0" failures="0" errors="0"`（`recordedFacadeGapIsPrintedWithItsCodeSubjectAndAttribution`、`noGapStillPrintsAnExplicitNone`、`unattributedGapSaysUnattributedInsteadOfGuessing`）；另有一份真实沙箱启动日志的摘要行 `abandoned-section artifacts=3 lines=676`（`~/.capy/work/m1/sandbox/out/36-A-boot.log:4971`，2026-12-06 那次启动，**不是本轮重跑**）。
- 未取证的：本轮没有重新起 MC，所以「这一版字节也印」靠的是调用点未变（`b68d53a38` 至今）+ 用例 + 旧日志三样，而不是一次新启动。

### G-01 → 仍是 `open`，但叙述按实情收窄

- 原文：`inject/InjectionEngine.java` 的 `hasRewrite(ArgKind kind)` = `kind != ArgKind.MODIFY_ARGS`——**只有 `@ModifyArgs` 没有改写实现**（缺 `Args` 一族垫片），`@ModifyArg` / `@ModifyConstant` 已经真的写字节。
- 读数：`--tests '*ModifyArgAppliedShapeTest*'` 三条全绿（`rewritingTheFirstOfTwoArgumentsLeavesVerifiableBytes` / `rewritingTheLastOfTwoArgumentsLeavesVerifiableBytes` / `rewritingArgumentsOfAnInstanceTargetLeavesVerifiableBytes`），`BUILD SUCCESSFUL in 2m 29s`。
- 为什么**不**整体转 `fixed`：这一行同时挂着 `MIXIN_INJECTOR_UNSUPPORTED`（MixinExtras 族仍只记缺口），`@ModifyArgs` 也仍在产 `ARG_TRANSFORM_UNIMPLEMENTED`。「改写未实现」这句对这两块仍然成立，只有「参数与常量变换一律未实现」是旧的。

## 一、能力缺口（加载器自身的债）

<a id="g-01"></a>
- **`ARG_TRANSFORM_UNIMPLEMENTED` + `MIXIN_INJECTOR_UNSUPPORTED`（同一笔债的两个出口，派活当一项）**
  - 缺什么：`@ModifyArg` / `@ModifyArgs` / `@ModifyConstant` 一类的参数与常量变换；MixinExtras 注入族（`WrapOperation` / `ModifyExpressionValue` / `ModifyReturnValue` / `WrapMethod`）。
  - 现状：落点能解析、改写未实现，逐条记台账；MixinExtras 族 v1 只做五版原版注解，遇到即记缺口。
  - 消解条件：实现参数/常量改写并有字节码级正例；支持上述注解并落地字节码。

<a id="g-02"></a>
- **`LAUNCH_PLUGIN_UNSUPPORTED`**（上游启动插件，`META-INF/services/…`）
  - 现状：看见了但没有那个阶段，记缺口。消解条件：实现启动插件阶段。

<a id="g-03"></a>
- **`ENTRYPOINT_ARGUMENT_UNSUPPORTED`**（入口点描述符里的某类参数，宿主提供不了实参）
  - 现状：记缺口并继续。消解条件：宿主为该参数类型提供实参来源。

<a id="g-04"></a>
- **`MIXIN_TARGET_COVERAGE_UNPROVEN`**（成员级「加载器视野没覆盖到这个拼写」）
  - 现状：与类级那档分开，不合并。消解条件：成员投影覆盖该名字，转为可复查的否定。

<a id="g-05"></a>
- **`MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT`**（类级「加载器说不了它在不在」）
  - 现状：归加载器自身债务、继续加载。消解条件：索引在该命名空间上完整，转为 `…UNRESOLVED`（模组缺陷）。

<a id="g-06"></a>
- **`CLAUSE_REGISTRY_UNAVAILABLE`**（打包启动里没有仓库根，条款表取不到）
  - 现状：只影响「引用哪条条款」，拒绝记录照旧构造。消解条件：入口 jar 随包带 `contracts/clauses.json`。

## 二、真实语料上的已知缺口

<a id="g-07"></a>
- **Forge 制品的 SRG 成员命名空间**：`touhoulittlemaid-1.5.3-forge` 一件 10 条缺口，其中 9 条是
  SRG 名称没投影到选择器上（`MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN` 一族）。其余 44/45 件转换零缺口。
  消解条件：把 SRG→intermediary 的成员级映射套到选择器与 `@Shadow` 成员上。
<a id="g-08"></a>
- **mojmap 类覆盖 7436 → 7411**：真实客户端 jar 上有 25 个类没被 mojmap 覆盖（`RealHostIndexTest` 正面判据）。
  在这 25 个类名被贴出并查明之前，任何「这个类不存在」的结论都要打折扣。消解条件：这 25 个类各自
  有类事实 + 成员表 + 索引键三样证据。

<a id="g-09"></a>
### P5 命名空间：已修（2026-12-12）

**P5 命名空间：已修（合入 head `ea9e61d2b`，PR #480；判定面对 lithium / krypton / sodium 三件各跑一次，`renamed=0` 三件全中，`MEMBER_RENAMED` 与引用陈旧拒绝均 0 行）。** 修法：`@Shadow`/`@Overwrite`/`@Accessor`/`@Invoker` 记为宿主已有成员的重述、不计新增；事实按 `unit|owner#name+desc` 去重；裁定粒度改为单元且名字已带 `$` 不再套前缀；`preflight` 只裁定一次；存盘只增不删。

补充事实（测量口径）：`@Shadow` 被计入「新增成员」的原因是 `LoaderPipeline#collectMemberAdditions` 只跳过
`<init>` 与 `lambda$`；同一 `(unit, owner, member, kind)` 会按 `config × mixin × member × target` 重复入账；
`decide()` 在缺口轮次里会被重复调用，已安装的 `unimute$…` 名再套一层前缀。
上面那组 `renamed>0` 是**修前读数**（PR #460 合入的代码）；修法与三件 `renamed=0` 的读数见本节首段（PR #480，head `ea9e61d2b`）。
合入 ≠ 验收通过：本条就是把「合入」与「验收」分开记的那一格。

## 二·五、A4 注入落点：两笔待做（2026-12-12）

<a id="g-10"></a>
- **方法体 `Code` 字节的直接比较需要一个自写的 class 读取器**：用户口径的主判据是「先比方法体字节的 sha256」，
  而本仓 ASM 9.11.1 的 `ClassReader` 没有 `readBytecode(MethodNode)`（`javap` 只列
  `readBytecodeInstructionOffset`），取不到 `Code` 属性原文。今天的形态是
  **类文件级 sha 快路径 + 归一化慢路径**：类字节与成员键都相同（即同一个方法）才短路，
  否则逐条比归一化后的指令与操作数。
  为什么够用：判据仍是「代码是否一样」，语义上与 `Code` 字节比较等价（唯一的差别是类字节相同但成员不同时不短路——
  那是必须的，同一个类里两个不同处理器的类文件当然相同而方法体可以完全不同）。
  代价：双加载器上两份混入是**不同的类**，类字节必然不同，常见形态仍走慢路径，**不是 O(1)**。
  要拿到 O(1) 就得实现那个读取器（独立一笔）。
<a id="g-11"></a>
- **同一落点上两条不同注入的「指令级合成」**：一条指令只能被替换一次，第二条注入找不到可改目标，
  所以本层只做「代码相同 → 一份代码两个名字」与「代码不同 → 玩家选择」。
  「相同前缀 + 不同后缀合成一段新代码」需要指令级重写与语义等价校验，不是本层的重构。

## 三、加载器自己的不变量还没接进运行路径

这些不影响判决，但会让「听起来有据」变成「其实没人看」：

<a id="g-12"></a>
- `LoadReport.abandonedLines()` / `CapabilityGap#carryReport` 模型建好，只有测试在调；
  启动摘要与 Mods 屏要读同一份对象。
<a id="g-13"></a>
- `convert/GapLedger:343` 的 `reconcile` 把声明总数写成 `carried + gaps.size()`，
  那条「差值 ≠ 0 就抛」的不变量因此恒等于 0——**对账从上线起没生效过**，
  在此之前报表里的缺口数只当「代码算出来的值」，不当对过账的数。
<a id="g-14"></a>
- `scripts/sandbox-run.sh:160` 把 `exit=1` 直接记 `refused`、不看判决行 → 崩溃与拒绝同形。
  在这条修好之前，批量跑出来的「全部被拒」都要先怀疑脚本。
<a id="g-15"></a>
- **五档装载顺序的第 1 档（机制修改）在生产路径上恒为假阴性**（`host/LoadOrder`，PR #424 落地）。
  ① 第 1 档靠三条间接证据判：mixin 目标类属于原版 / 注册进原版注册表 / 制品带 `data/minecraft/**` 覆盖。
  后两条由 `LoadOrder.Evidence#registersIntoVanillaRegistry` / `#overridesVanillaData` 回答，
  **生产路径上恒为 `Signal.UNKNOWN`**：原版类索引要到预检阶段才建立（装配层手上只有本次加载的模组类集合
  `LoadClassSet`），注册点扫描要读模组字节（`RegistrySiteScanner` 在运行期扫描，不在排序期）。
  ② 后果：机制修改类模组退到第 3 档（普通），只留一行「证据不足，按普通档」。
  这一档错位的加载期影响**有限但不为零**：同目标上的织入先后由 mixin 优先级（`MixinClass#effectivePriority`）
  决定，不由档位决定，所以不会因此新造注入顺序错误；影响是「机制类模组失去了相对普通档的提前权」，
  以及第 1 档在整个报表里恒为 0 件——一个永远不产出的档位看起来像「这批模组都不是机制修改类」，那是假绿。
  第 5 档不受影响：它的判据是「目标类属于本次加载的另一件制品」，`LoadClassSet` 就能回答，生产上是真判据。
  ③ 消解条件：把两个证据源接成 `LoaderPipeline` 的入参——原版类集合取预检阶段已有的宿主类索引
  （`preflight/InjectionTargetRegistry` 一侧的类集合，或装配层传入的 `HostClassIndex`），
  注册扫描取 `host/RegistrySiteScanner` 在转换后对模组字节的静态预计。接口与落点见
  `handoffs/a5-evidence-sources.md`。

<a id="g-16"></a>
### 模组字节残留门的结局③（A1 / UNIM-154）：判决路径今天还没分过类

`host/ModByteResidueGate` 的「表里明明有映射、输出里却仍是原名 → `WRITTEN_BYTECODE_INVALID` 拒绝」这一档，
**目前在真实输入上一次都没分过类**。按「每加一条判决路径必须回答它在哪一次真实输入上分过类」这条口径，
它今天还只是纸上的分支，不许当成防线计入。

1. **为什么今天不可达**：投影走 `ClassRemapper`，它在每一个类型位置都会被调用（父类、接口、字段与方法描述符及签名、
   指令里的 owner/描述符、`LDC` 类常量、`invokedynamic` 的引导方法与参数），而门扫描的正是同一批位置。
   单跳表（`X→Y`）下「该换却没换」不会出现：投影成功时门必然沉默。
2. **什么条件下变可达**：① **两代映射表拼接**（`X→Y` 与 `Y→Z` 同时在一张表里，投影只做一跳，输出停在 `Y`）；
   ② **绕过投影器的写字节路径**（任何不经 `ModByteProjection.project` 直接 `defineClass` 的模组字节）；
   ③ **表退化**（`resolveClass` 说有映射而投影那一次查找没命中）。三类都不需要改门，门会直接拒。
3. **今天用什么证明证据格式**：`ModByteResidueGateTest#aMappedResidueIsRefusedWithClassMemberAndByteOffset`
   用两跳表（`ResourceKey→class_5321`、`class_5321→class_9999`）走产品路径 `ModByteProjection.project`
   构造出结局③，断言码、类名、成员位置、残留名、表里目标名与字节位置都在证据里；
   `#theGateRefusesAnUnprojectedMappedNameWithEvidence` 另用未投影字节直接对门验同一格式。
   反例是 `#aResidueTheTableDoesNotCoverIsNeverRefused`：同一处位置把「表里有没有」换成「没有」，结局必须变成缺口而不是拒绝。
4. **消解条件**：上面第 2 条里任一类真实输入被它拒过一次（附那次输入的制品名与 sha），这一条即从「纸上的分支」
   变成真实防线，届时从本页删除。

<a id="g-17"></a>
### 计划期唯一性：注册 id 那一档今天在生产路径上不可达（A3 / UNIM-162）

`PLAN_REGISTRATION_ID_TWICE`（`plan/PlanUniqueness`，归 `LOADER_DEFECT`）**今天只有用例能触发，生产路径不可达**。
按「每加一条判决路径必须回答它在哪一次真实输入上分过类」这条口径，它现在等于**这一档没有检查**，不许当成防线计入。

1. **现状**：识别器（`semantic/RegistrationRecognizer`）是按**类字节**认出「这个类要注册一项」，而它不知道
   那个类属于哪个装载单元——单元是按描述符声明切出来的（`convert/LoadUnits`），两者之间没有归属判据。
   于是 `host/LoaderPipeline#planUniqueness` 传给 `PlanUniqueness.apply` 的注册事实是**空表**。空表的意思是
   「没有注册事实要合并」，**不是**「合并过了、结果干净」；这句话同时写在调用点的注释里。
2. **后果**：同一个 `registryKey#namespace:path` 被同一制品的两个单元同时声称时，**不会**被拒（也不会被合并）——
   这一档在真实制品上今天等于没检查。**`SAME_BYTES` 那一档不受影响**：字节归一用的是这次读到的类条目字节，
   在 `planUniqueness` 里是真判据，`PlanUniquenessTest#threeDeclarationsOfOneJarCollapseToOneCodeCopy` 与
   `#byteIdenticalCodeKeepsOneOwnerAndSaysWhoSharesIt` 走的就是产品那条路。
   **同一个空事实表也让注入等价那一档（`PLAN_INJECTION_INCOMPARABLE`）保持「纸上的分支」**：它的产出点在 A4 的
   注入一致性判定那一笔，本笔只登记、不产出，也不进任何「已覆盖」统计。
3. **消解条件**：把「注册事实 → 单元」的归属判据接上（谁认领哪个注册项：按承载注册的那个类属于哪个单元的载荷清单，
   或按声明指针指向哪份描述符），然后以**一条真实或构造制品**让 `PLAN_REGISTRATION_ID_TWICE` 在生产路径
   （`LoaderPipeline.convert` → `planUniqueness`）真的产出一次，附上制品名与台账原文——这是「纸上的分支」
   变成真实防线的唯一凭据，届时从本页删除。

<a id="g-18"></a>
### 1.20.1 的 Forge 系身份分不清 Forge 与 NeoForge（UNIM-160 调查，2026-12-12）

1. **事实（逐字段原文见 `docs/real-mod-corpus.md` 同名小节）**：1.20.1 的 NeoForge（47.x）是 Forge 47.x 的分叉，
   两者共用 `META-INF/mods.toml`、共用 `net.minecraftforge` 包名、依赖里写的都是 `modId="forge"`。
   三条候选判据全部落空：
   - 依赖 modId 是 `neoforge`：**45 件语料 + 候选件 0 命中**（连 geckolib 的 neoforge 构建也写 `forge`）；
   - `loaderVersion` 区间：geckolib 的 neoforge 与 forge 构建都是 `"[47,)"`，其余件取 `*`/`[28,)`/`[32,)`/`[41,)`/`[46,)`/`[47,)`，与格式无关；
   - `net/neoforged/**`：**条目 0 个、常量池引用 0 个类**（45 件语料 + 候选件 46 个制品全扫）。
   唯一区分物是分发渠道标签（Modrinth/CurseForge、文件名里的 `neoforge`），属站外元数据，不能当字节证据。
2. **后果（为什么算债）**：唯一主导原则要求「加载器身份查询由我们按模组来源格式作答」。今天一件真实 NeoForge 1.20.1
   制品会被判成 `forge`（`LoaderClaims.select` → `format=forge by=evidence(E3)`），而**制品里确实没有任何字节能推翻这个判定**。
   危险不在于这个判定错，而在于它是**静默的**：如果将来某件真 NeoForge 件在运行期问 `isNeoForge()`，
   我们会答 false 而日志里没有任何痕迹说明「这条身份是推定的」。
3. **身份答复取法（本次结论，待实现）**：
   - `isForge()` → **true**；`isNeoForge()` → **false**，并在启动摘要里留一行
     「身份推定 family=forge-line（依据：描述符 mods.toml + 依赖 modId=forge；1.20.1 无 net.neoforged 判据）」。
   - **不答「两位都 true」**：1.20.1 的 NeoForge 件里没有一个类引用 `net.neoforged`（46 个制品实测），
     答 true 只会把模组推进一条我们没实现的 API 面，而且那正是模组会按它分支的地方。
   - 判据留给将来：若某件 1.20.1 制品**真的**引用了 `net/neoforged/**` 或声明 `modId="neoforge"`，那它超出本行；
     按能力缺口记债（我们的垫片没有 `net.neoforged` 面），不靠猜身份掩盖。
4. **消解条件**：`主` 在 `failure/CapabilityGapCodes` 登记一个「Forge 系身份不可分辨」的码（本包只做调查，
   不新增码、不改 `convert/**`/`adapt/**`）；随后 `LoaderClaims` 的判定结果带上「推定」标记，身份垫片按第 3 条作答，
   并由一条用例钉住「同一制品的 `select` 结果与身份答复一致」。

<a id="g-19"></a>
### Access Widener 完全没有应用路径（2026-12-12 立项为 P0）

1. **事实（三处静态证据）**：`preflight/host/AccessWidenerView#of(...)` 在 `src/main/java` **一次都没被调用**——
   `JarInjectionTargetRegistry` 的十个构造点全部传 `AccessWidenerView.empty()`（`:282/292/760/853/874/907/980/997/1014`）；
   `UmIr.Identity#accessWideners()` 在**产品侧零读者**（只有 `UmIrFieldSlotsTest`、`RegistryAccessVerdictTest` 读）；
   于是 `JarInjectionTargetRegistry#accessOf`（`:660-664`）→ `HostMemberAccess#decide`（`:91`）里 `widenedMember(...)`
   恒为 false，`AccessVerdict.WIDENED` 这一档**从未产出过**。另外 `convert/AccessWidenerFile#modifierOf`（`:172-179`）
   只认 `accessible|extendable|mutable`，语料里 828 条 `transitive-*`（`transitive-accessible` 811 /
   `transitive-extendable` 15 / `transitive-mutable` 2）走 `:94-99` 被记成 `ACCESS_WIDENER_UNSUPPORTED`。
2. **后果**：模组的 access widener **今天全被忽略**——普通 `accessible` 与 `transitive-*` 一样不生效，区别只是后者
   被记成「未实现」。真实后果是**后置崩溃**：模组靠 AW 才拿得到的私有/包私有成员，会在第一次链接时以
   `IllegalAccessError` / `NoSuchMethodError` 炸在运行期，栈指向模组，而我们交付的观感是「装上了、一碰就崩」。
   **教训（必须留档）：能力缺口挂在台账上会掩盖后置崩溃。** 828 条缺口让报表看起来只是「transitive 解析没做」，
   而事实是整条通路没有应用点——台账按码聚合只能回答「我们没做到哪一步」，回答不了「这个能力有没有接线」。
   以后凡是「解析成功但没人消费」的码，一律按后置崩溃候选处理。
3. **消解条件**：建「AW 应用路径」工作包（设计见 `handoffs/wp7-access-widener-design.md`）：
   ① 跟 Forge AT 一样在**定义期**（`HostClassLoader:895`）与编译视图（`CompileView:329-330`）应用放宽，
   让普通三类修饰符真正生效；② `transitive-*` 解析成基础修饰符 + 传递维（IR 维度随应用路径一起提 amendment，
   **没有消费者之前不进 `schema/`**）；③ 两类都生效后再谈按依赖方传递。落地判据 = 一件真实依赖 AW 的制品
   在接上前后有可对照的状态变化（`docs/known-gaps.md` 与 `records/` 各留一份证据）。
4. **已落地的那一半（2026-12-12，AW 应用路径第一批）**：`host/AccessWidenerEngine` 在
   `HostClassLoader`（定义原版类之前）与 `CompileView`（编译视图）两处按声明改写 access 位，
   `convert/AccessWidenerFile#modifierOf` 认 `transitive-` 前缀，IR `AccessWidenerDeclaration` 带 `transitive` 维
   （`schema/umir-v1.schema.json` 同步加 optional 字段）。**仍未接线的一半**：判定档
   （`JarInjectionTargetRegistry#accessOf` → `AccessVerdict.WIDENED`）没有变，仍然从未产出过——
   **字节已放宽、判定档未接线，这两句必须一起看**，否则会误以为 `WIDENED` 生效了。
5. **字节级对照已完成、游戏内未验（发布前必验项）**：AW 应用路径已落地并完成字节级对照——
   `libs/maps/official-mojmap-intermediary-d725f882.tiny`（sha256 `d725f882…`）把 38 个类级目标 remap 成
   intermediary 后，接上后 `changed=36/38`、`declared=700 applied=39 transitive-applied=22`，同一输入两次逐字节相等
   （`net/minecraft/class_1959$class_5482` access `0x30 → 0x31`）。**「游戏内 `IllegalAccessError` / `NoSuchMethodError`
   消失」这一层未验证，属发布前必验项**——它不能被「单测 + 字节证据」替代。
6. **判定档已接线（2026-12-19，`e635c1630`），但计数还没进摘要**：`JarInjectionTargetRegistry#accessOf` 现在有两个
   入口——两参版沿用注册表自带的视图，三参版 `accessOf(targetClass, member, List<UmIr.AccessWidener>)` 让调用方把手上的
   声明直接交进来并当场建视图。**做这件事之前先查了「为什么它恒为 0」，找到第二条根因**：视图按名字匹配，而 IR 目标写作
   `owner#name+descriptor`（`class_265#field_1401Lnet/minecraft/class_251;`），记录整串、查询裸名，两边永远不相等——
   这条判据**从上线起就没命中过**，而它看起来完全正常（有视图、有判定、有用例，只是那些用例喂的是不带描述符的写法）。
   `AccessWidenerView#record` 现在先切描述符（括号 / 冒号 / 标识符+描述符文法；多个切点并存时不猜，保留整串＝不放宽）。
   真实件读数（1.20.1 宿主索引 jar + 语料里的真 AW 文件，同一批目标两组对照）：`lithium` 对照组 widened=0 /
   交出声明 12；`architectury` 0 / 128。**仍未做的一半**：这一档的计数还没并进启动摘要的
   `access-widener declared/applied/missed` 那一行——打印点在 L5 `host/**`；本笔一度加了 `accessAudit()`，被隐藏错误审计
   判成新 HIGH `[test-only]`（产品里没人读它），已按闸门口径收掉，等 L5 接线时一起打印。
7. **代价（全局放宽，必须明说）**：我们只有一个宿主类空间，所以 `transitive-*` 与普通声明在字节层面同效。
   全局放宽意味着「**不依赖它的模组也可能拿到放宽**」，方向是**更宽松而不是更严**，**不会误杀**正常模组，
   但可能让某些模组走到上游不会走的路径。启动摘要里有一行 `access-widener: N 条 transitive 已全局放宽
   （上游只对依赖方生效）`，`docs/known-gaps.md` 这一节与 PR 正文同时留档。

## 四、明确不在范围内

威胁模型只覆盖①恶意/畸形模组输入（必须显式拒绝 + 有码 + 不崩溃）②正常模组不许误判。
**不在范围内**：需要改本地 `.jar`、伪造构建环境才能触发的形态（删校验器、替换重算链、篡改记录）——
不修，只写已知边界。这类「绕过」不算靶。

<a id="g-20"></a>
## 五、暂不实现：`net.minecraftforge/**` 的 NeoForge 身份查询垫片（2026-12-12 记）

1. **今天不建**：`Platform.isNeoForge()` / `net.neoforged.*` 这一层身份查询垫片**暂不新建**。理由是「没有消费者」：
   语料 45 件里对 `net/neoforged` 的引用只有 2 件，且都是**点号反射串**
   （`BadOptimizations` 的 `net.neoforged.fml.ModList` + `Class.forName`、`ModernFix`），
   没有一处是对上游身份 API 的**真实可达调用**；建一个没人调用的垫片只会扩大垫片面与审计面。
2. **触发条件（建它的唯一理由）**：语料里出现对 `net.neoforged` 身份查询的**真实可达调用**
   （例如 `INVOKESTATIC net/neoforged/fml/Platform.isNeoForge()Z` 出现在被调用的方法体里，
   而不是只在常量池/反射字符串里）。届时：先由 L5 补垫片、再由本笔的
   `adapt/identity/ForgeLineIdentity` 作答（`isForge()=true` / `isNeoForge()=false`）。
3. **判据怎么量**：`convert/NeoForgeIdentityReferences` 按引用计（含点号反射串），
   `ForgeLineGap` 只在「Forge 线装载 且 有引用」时给那一件记 `LOADER_FAMILY_AMBIGUOUS`。
   本条的「可达」与「按引用」是两个刻度，报数时不许混：引用数 ≥ 可达数。

<a id="g-21"></a>
## 六、`LOADER_FAMILY_AMBIGUOUS` 的归档口径（2026-12-12 记）

它是**能力债（我方）**：`CapabilityGapCodes.Code` 里的缺口码，落「我方债」那一栏——
**不是** `MOD_CONFLICT`、**不是** `MOD_DEFECT`。报表与对账时它进缺口计数，不进通过率分子；
命中它的制品判 `PARTIALLY_EFFECTIVE`（进了运行期、带缺口继续加载），不是 `REFUSED`。

<a id="g-22"></a>
## 七、安装程序未在真实启动器上端到端验证（2026-12-12 记）

**事实**：`dev/unimute/install/**` 的全部判据都在 `@TempDir` 里造的假实例上（官方 / PCL2 / HMCL 三套目录形态），
**没有**任何一次「在真实启动器里装一次、在它里面选到 `1.20.1-unimute` 并启动成功」的实测。
另外「目录只读」那条拒绝的反向用例只在类 Unix 上跑（Windows 上只读目录行为不可靠），**未在 Windows 上验过**。

**为什么现在不做**：真实启动器验证需要一台装有官方 / PCL2 / HMCL 的机器与一次真实启动；
它不影响「安装器的写入判据」（那些都有假实例用例），只影响「启动器端到端」这一格。

**触发条件（做它的唯一理由）**：第一次在真实启动器上分发安装程序之前，
在至少一个真实启动器上执行「装一次 → 版本列表出现 `1.20.1-unimute` → 启动 → 日志出现
`UNIMUTE_ENTRY passThroughArguments=…` 与 `mod-mappings tables=…` 两行」，把那次输出贴进本轮交付清单。

**对外口径**：`docs/installer-codes.md` 的「未验证」小节与 `RELEASE.md` 的安装程序一节写的是同一句话，
玩家第一次接触我们的东西时必须看得到它，不许只留在内部文档里。

<a id="g-23"></a>
## 八、`dev.unimute.semantic` 包与随包 shape JSON 已删（2026-12-12 记，UNIM-148）

**事实**：`src/main/java/dev/unimute/semantic/**`（`GapKind`、`Recognition`、`RegistrationAdapter`、
`RegistrationRecognizer`、`ShapeCatalog`、`ShapeProfile`）、`src/main/java/dev/unimute/ir/semantic/RegistrationIntent.java`
与 `src/main/resources/semantic/shape/{1.20.1/fabric,1.20.1/forge,1.21.1/neoforge}.json` **曾随包发运**，
但运行期与预检里**没有任何消费者**：

- `grep -rn "import dev.unimute.semantic" src/main/java` → 0 条；
- 运行期的注册链路是 `HostRunner → RegistrySiteScanner.scan(classBytes) → RegistryBridge.deferred/registerNow`，
  `RegistrationRecognizer` / `ShapeCatalog` / `RegistrationAdapter` 一个都不在链上；
- 全仓唯一读 `semantic/shape/*.json` 的是 `ShapeCatalog.load`（`getResourceAsStream`），
  而它唯一的调用方是测试 `BlockRegistrationAcrossLoadersTest`；
- `ir.semantic.RegistrationIntent` 同样零生产消费者，唯一提及是 `plan/RegistrationFact.java:9` 的一句 javadoc 类比。

**为什么删**：无消费者的残留会持续被审计器计成 `[unconsumed]`，也让人误以为形状知识已在链上生效——
报表里「我们认得注册形状」与实际能力不符。删的是**无消费者的残留，不是放弃形状知识**：
形状知识若将来要用，按需求重造，并带一条「谁在读」的用例（先有消费者，再有档案与识别器）。

**清掉的是什么，没清的是什么**：本次只删 `src/main` 的 7 个类与 3 份 JSON。
该测试也在本 PR 中一并删除：`src/test/java/dev/unimute/semantic/BlockRegistrationAcrossLoadersTest.java`，
它的 12 条冻结方法随之消失。它登记在 `contracts/frozen-files.json` 的 `testMethods` 与 `changes[204].added` 里，
所以这一笔由 `主` 的 `freezeContract` 记账：链条目 seq 267 记 **移除 1 / 新增 0 / 变更 0**，
删除声明见 `records/round19/removal-1905.json`（原始 sha256 `a08cbf749d77fcbdd5fa4f48a8fe88219efe63dd97665188b76c95e3567b9122`）。
**触发条件（重新造形状知识的唯一理由）**：出现一条**运行期**消费者需求——
例如宿主注册链路要在不执行字节码的前提下判定「这条注册语句产出的 intent 是什么」，
且该判定要有产品侧的调用点与用例；届时补齐 `intent` 记录 + 识别器 + 档案，并在同一次交付里给出消费点。
<a id="g-24"></a>
## 九、返回值强转（`coerceReturnType`）不生效（2026-12-12 记，审计 HIGH L-6）

**事实**：`org/spongepowered/asm/mixin/injection/code/Injector.InjectorData` 里 `coerceReturnType` /
`captureTargetArgs` 两个字段**没有任何读者**（`grep` 全仓只有声明与赋值）。上游的读者是注入器的字节码生成：
`@Redirect` / `@ModifyArg` 的处理器返回值按 `coerceReturnType` 强转、按 `captureTargetArgs` 截取实参。
所以声明了 `coerceReturnType=true` 的处理器，我们**不会**把返回值按它的签名强转。

**后果（这是最恶劣的一档失败形态）**：不报错、不缺功能、静默按错的类型走——校验器可能在改写后才炸，
也可能一路跑到调用方拿到一个类型不对的值。

**为什么不现在做**：接上它要在注入引擎的调用点生成 `CHECKCAST`/`I2J` 一类转换，并配「处理器返回类型 ≠ 被替换
指令返回类型」的真实制品用例；本批只有审计报告，没有一件真实制品被确认踩到这一条。
**此前这里挂过一个拟码 `INJECT_RETURN_UNCOERCED`，码表里并不存在——已删，不许再留这种承诺。**

**触发条件（可机械判定，只此一条即成立）**：存在一件参评真实制品，其中有一条 `@Redirect` / `@ModifyArg`
处理器满足

```
Type.getReturnType(handler.descriptor()) != Type.getReturnType(calledDescriptor)
```

——即「处理器声明的返回类型」与「被它替换的那条调用的返回类型」不同。这一条本身就是「我们静默按错类型走」的
充分条件，**不需要**再等一次崩溃或功能失效的观测；观测到失败只是把它从「债」提级为「优先债」。

判法（对每件制品、每个含上述注解的 Mixin 类各跑一次，输出即证据）：

```bash
# 列出所有 @Redirect/@ModifyArg 处理器及其返回类型；与目标调用返回类型的人工比对表放本轮报告里
bash ~/.capy/work/runlog.sh gap8 -- javap -p -c <artifact.jar>  # 处理器返回类型 = 描述符里 ) 之后那一段
```

命中之后在引擎的 `@Redirect`/`@ModifyArg` 调用点接 `coerce`，同批登记码，并在本文件这一节写「已消解 + 制品名 + sha」。

**对外口径**：属于「垫片语义边界」，进 `docs/known-gaps.md` 而不是进拒绝码表——它不是「我们判不了」，
是「我们没实现这一档转换」，而声明了它的模组在别的注入点上仍然正常工作。

<a id="g-25"></a>
## 九、形状档案删除后的反向闸门（#470，L-9）

§八 删掉了包与三份 `semantic/shape/*.json`。删掉之后需要一个**反向闸门**，否则它们将来可能被重新打进发行件而没人发现：

**判据**：发行件里 `semantic/shape` 条目数必须为 0。
**输入**：打包后的 dist 路径（`<dist.jar>`），不是源码树——单测看不见打包结果。
**命令**：`bash scripts/check-dist-has-no-shape-assets.sh <dist.jar>`；缺产物时退出码 2（「没跑起来」不算通过），有条目时逐条打印并退出 1。
**这条不等于「已覆盖」**：它只证明「这次打出来的包没带形状档案」，不证明任何运行期能力存在。

<a id="g-26"></a>
## 九、当前运行形态下不可达的判决分支

- **`ENTRYPOINT_INACCESSIBLE`（LOADER_DEFECT）**：入口构造器/方法存在但不可访问时使用。实测：`Constructor#trySetAccessible()` 对**未命名模块**里的类**返回 true**，所以 private 构造器的普通模组类照常实例化，该分支触发不了。
  - 证据用例：`src/test/java/dev/unimute/host/PrivateConstructorEntrypointTest.java`（断言 `Outcome.Ran`；它变红即说明运行形态变了、该分支第一次被真实触发，届时改为断言该码）。
  - **机械触发条件**：`Constructor#trySetAccessible()`（或 `Method#trySetAccessible()`）对入口类返回 `false`；等价形态是入口类落在**具名模块**或**隐藏类**里。
  - 按项目口径：本笔的产出点在当前形态下**未分过类**，不算验过。

<a id="g-27"></a>
## 十、成员名命名空间：mojmap 成员名对不上 intermediary 索引（#本笔暴露）

`HostMemberProjection` 的类名拼写问题已在 2026-12-13 修掉（`indexedSpelling()`：先按 mojmap 查类，查不到才回落到
请求方原样给的拼写，且**只有据此真的找到成员才采信**）。修好之后 Forge 线一批件从 `PLAN_PARTIAL` 走到 `PLAN_OK`
（architectury 9→0、journeymap 30→0、balm 11→0、BadOptimizations 28→0），32 件 gaps 合计 735→666。

**暴露出来的下一族**：`modernfix-forge-5.28.9` 修前在**更早一层**就整件被拒（`MIXIN_TARGET_SIGNATURE_MISMATCH`），
所以修前它的成员级一条都没产生；那一层被修好后它继续往下走，产生 **121 条 `MIXIN_TARGET_MEMBER_UNRESOLVED`**，
形态是「成员名写 mojmap、索引是 intermediary」。报告里必须两栏并列读：

- `gaps` 73→211 与判决 `REFUSED_OURS`→`PLAN_PARTIAL` 是两件事：前者是**暴露**，后者是**从「整件不可用」变成「可用但有债」**；
- 这 121 条是本笔暴露的既有假缺口，不是本笔引入。

**样本（贴齐三样）**：目标 `net.minecraft.class_4599#put`；映射表 `mojmap-intermediary-a577a487.tiny` 里
`m (Lit/unimi/dsi/fastutil/objects/Object2ObjectLinkedOpenHashMap;Lnet/minecraft/client/renderer/RenderType;)V put method_23798`；
宿主类事实里 `method_23798(...)` 就声明在 `class_4599` 上——**成员存在，是我们没把 mojmap 名字翻过去**，归我方债。

**试过但不够**：名称表「两个方向都查」（`nameOnlyToMojmap` ∪ `nameOnlyToIntermediary`）只消掉 5 条（211→206）。

**设计前提**：需要一张 **owner 级「名字 ↔ 描述符」双向表**（同一 owner 下 mojmap 名与 intermediary 名按
「名字 + 描述符」配对，而不是只按名字），才能在不放宽判据的前提下把裸名与带描述符两种写法都翻过去；
只按名字配对会在同一 owner 有多条同名重载时选错落点。

**证伪形态**：`modernfix` 单跑 `MIXIN_TARGET_MEMBER_UNRESOLVED` 归零，且 32 件前后表没有任何一件上涨。

<a id="g-28"></a>
## 十一、Forge 追加成员：宿主能力面缺口，不许记成「模组写错成员」

G-27 那一族修完之后（modernfix 的成员级 121 → 8），剩下这 8 条**不是查表问题**，是**宿主能力面**问题：

- 调试打印给出的 owner 全是 Forge 补丁类：`net.minecraftforge.registries.NamespacedWrapper#freeze`、
  `net.minecraftforge.resource.PathPackResources#getNamespaces` / `#getRootResource` / `#listResources`、
  `getCapability`（`net.minecraft.class_1309` 上的 Forge 能力方法）、`flywheel$injectForRender`；
- 这些成员**只存在于 Forge 打补丁的 1.20.1 客户端**里，我们的宿主是原版客户端 + 垫片，
  `mojmap-intermediary-*.tiny` 也不覆盖 Forge 追加成员——所以「翻不过去」与「宿主里没有」是同一件事；
- 它们的形态与「模组写错成员」在报表上**一模一样**（都是 `MIXIN_TARGET_MEMBER_UNRESOLVED`），
  而这是本项目反复踩的那条线：**把我们的债记到模组头上**。

**归因要求**：这一族必须记为「宿主能力面缺口（我方债）」，计入缺口桶、计入 `PARTIAL`，
**不许**以 `MIXIN_TARGET_MEMBER_UNRESOLVED` 的形态出现在制品账上。

**裁决口径（暂定）**：owner 是 `net/minecraftforge/**`、`net/neoforged/**`、`net/fabricmc/**` 这类
**上游加载器/API 包前缀**，或成员名在映射表里查不到任何对照且 owner 属于 Forge 补丁面时，归我方债。
**新增拒绝码或新分桶要先报主导者**——本文件此条只登记缺口形态与归因口径，不改码表。

**证伪形态**：`modernfix` 单跑，这 8 条不再以 `MIXIN_TARGET_MEMBER_UNRESOLVED` 出现（换成我方债码或改判），
其余件的缺口数与判决不变。

**跑法条件**：本条的 `542`（32 件合计 gaps）是**未传 `--version-json`** 的跑法所得，与补参后的读数不可直接比较；
补参会改变 `coverage` 那一格，进而改变「类没解析到」这一档的降级路径。

<a id="g-29"></a>
## 十二、MixinExtras 注入族：13 件命中、带码拒绝 11 + 依赖先拒 2、静默放过 0

**口径限制（先读这段，否则数字会被读错）**

- 只扫语料 jar 的**顶层 `.class`**、按描述符计数：**顶层 86 次**；嵌套 `META-INF/jars/*.jar` 内另有约 **38 次**
  （整包扫描 124 次），那部分记 **未取到**，不是不存在；
- **「目标方法」列取不到**：描述符扫描不给注解元素的 `method=` 原文；要那一列得走 `MixinClassReader` 的解析面，属另一件事。

| 制品 | 命中注解（顶层次数） | 处置 | 证据 |
| --- | --- | --- | --- |
| Steam_Rails-1.7.3+forge | WrapOperation 39 / Local 25 / ModifyExpressionValue 9 / ModifyReceiver 1 / ModifyReturnValue 1 / Share 1 | 带码 `MIXIN_INJECTOR_UNSUPPORTED`（76 行） | run 49133524829 的 `judge-reports`，逐件 stdout |
| modernfix-5.28.9 | WrapOperation 17 / Local 16 / ModifyExpressionValue 10 / Share 7 / ModifyReturnValue 4 | 带码（48 行） | 同上 |
| supplementaries-3.1.45 | WrapOperation 11 / Local 11 / ModifyReturnValue 8 / ModifyExpressionValue 5 / Share 2 | 带码（35 行） | 同上 |
| create-fabric-6.0.8.1 | ModifyExpressionValue 11 / Local 6 / WrapOperation 4 / ModifyReceiver 1 / ModifyReturnValue 1 | 带码（148 行） | 同上 |
| create-1.20.1-6.0.8 | ModifyExpressionValue 5 / Local 3 / WrapOperation 2 / ModifyReturnValue 1 | 带码（9 行） | 同上 |
| geckolib-fabric-4.8.6 | WrapOperation 5 | 带码（10 行） | 同上 |
| embeddium-0.3.31 | ModifyExpressionValue 1 / ModifyReturnValue 2 / Local 1 | **0 行**（与合入前一致） | 同上 |
| FarmersDelight-1.3.4 | WrapOperation 1 / Local 1 | 带码（1 行） | 同上 |
| True_POWER_of_Maid-1.2.3 | WrapOperation 1 | 带码（1 行） | 同上 |
| continuity-3.0.0.forge | ModifyReturnValue 1 | 带码（1 行） | 同上 |
| iris-1.7.6 | WrapOperation 2 / WrapWithCondition 1 / Local 1 | 带码（7 行；该件本身在依赖阶段先被拒） | 同上 |
| jei-15.75.0.243 | WrapOperation 2 | 带码（2 行；同上） | 同上 |
| BadOptimizations-3.0.1 | WrapOperation 2 / ModifyExpressionValue 2 / ModifyReturnValue 2 / Share 2 | 带码（3 行） | 同上 |

**小计（脚注）**：13 件命中 / 顶层 86 次 / 带码拒绝 11 件、依赖先拒 2 件 / **静默放过 0 件**。

**「静默放过 0」的依据**：`convert/GapLedger.java:211-213`（`INJECTOR_ANNOTATIONS.contains(declaration)` →
`MIXIN_INJECTOR_UNSUPPORTED`），族名表在 `convert/MixinClassReader` 的 `MIXIN_FAMILY_PREFIXES`（含
`Lcom/llamalad7/mixinextras/`）——声明只要进到转换面就一定有码。

**注入面那半**：此前 `inject/InjectionPlanParser#isInjectionDeclaration` 只放行
`org/spongepowered/asm/mixin/injection/**` 与 `gen/`，MixinExtras 注解在分派循环里被**静默 `continue`**
（既无计划也无拒绝）。`#628` 已修：`injector/` 与 `sugar/` 两个命名空间都纳入、落到既有带码分支，
拒绝理由对 MixinExtras 用全限定名。**正向证据仍未取到**——`LoaderMain --run` 路径 `classes=0`，注入面不可观测；
并入发布闸门那次启动（见 `handoffs/release-gate-launch-checklist.md` 第 2 项）。**本条状态是 `open`，正向待并入启动面。**

<a id="g-30"></a>
## 十三、SRG refmap 的表输入：翻译层已在，缺的是表

`mixinConfig.refmap-srg` 这一族在 45 件上命中 **18 件 / 210 行**，主因不是「我们没写翻译」，而是**表没接到**：

- 翻译层已实现：`convert/FabricConverter.java:1585-1601`（Forge / NeoForge 同形）里 `SrgMapping.shared()` →
  `RefMap.parse(..., srgMapping, profile)` → `activeRefMap.unprojectedSrg()`，**逐条**投影，投不出来的才记账；
- `SrgMapping.shared()` 的表来源按序：`-Dunimute.srgMapping` → 环境变量 `UNIMUTE_SRG_MAPPING` →
  仓库 `libs/srg_to_official_1.20.1.tsrg` → Forge gradle 缓存（`convert/SrgMapping.java:167-169`）；
- 接受面实测：**三条都没命中**——`scripts/**` 里没有任何地方设 `-D` 或该环境变量（`grep -rn "srgMapping\|SRG_MAPPING" scripts/` 零命中），
  仓库里也没有 `libs/*.tsrg`；日志打的是 `srg-mapping maps-source=classpath`，即退到了两表合成链。
- CI **已经在下载** MCP 配置：`scripts/mojang-inputs.tsv:55` 按 sha256 pin 了
  `mcp_config-1.20.1.zip`（`a5bca7ed…`）并派生出 `libs/version-tables/1.20.1-srg-c9dfed11.tsv.gz`——
  但那张派生表的路径/形态都不是 `SrgMapping` 认的那一个，**「已在下载」不等于「已接上」**。

**以后怎么做（可执行短句，不用重新追一遍）**

1. 在 CI 里从**已 pin 的** `mcp_config-1.20.1.zip` 解出 `config/joined.tsrg`（pin 与 sha 现成，别新增外部下载）；
2. 用 `-Dunimute.srgMapping=<解出的 joined.tsrg 路径>` 启动接受面（不必进仓，8.7 MiB）；
3. **生效判据**：日志里 `srg-mapping maps-source` 从 `classpath` 变 `tsrg`。

**收益口径**：减行、不翻转判决——18 件里只有 `Jade-1.20.1-Forge-11.13.3` 的码集只有这一枚（可能变干净），
其余 17 件同时带 `MIXIN_INJECTOR_UNSUPPORTED` / `MIXIN_PLUGIN_UNSUPPORTED` / `MIXIN_REQUIRE_COUNT_UNSUPPORTED` /
`MIXIN_TARGET_WILDCARD_UNSUPPORTED` / `EVENT_UNMAPPED` / `METADATA_KEY_UNSUPPORTED` 等，喂对表只会降行数。

**未验证**：派生表 `1.20.1-srg-c9dfed11.tsv.gz` 会不会被 `SrgMapping.parseOrFail` 接受——本机没有该文件，不凭格式猜。

<a id="g-31"></a>
## 十四、`RESOURCE_RELOAD` / `CLIENT_RESOURCES`：绑上了，但没有任何派发出口（2026-12-14 登记）

**事实（只读核，三处静态证据）**：

1. 枚举里有一条：`adapt/client/ClientHook.java:18` `RESOURCE_RELOAD(...)`，别名 `CLIENT_RESOURCES`（`:21`）。
2. 扫描器会把它绑进去：`host/ClientHookScanner.java:168` `emit(ClientHook.RESOURCE_RELOAD, "CLIENT_RESOURCES", …)`；绑定路径是 `adapt/client/ClientBinder.java:49 bind(...)` → `:79 hooks.bind(modId, hook, point, listener)`。
3. **没有派发出口**：`host/ClientHooks.java` 只有 `fireTick`（`:147`），全仓 grep 不到 `fireResourceReload` 一类方法，`HostBridge` 也没有资源面钩子。`net/fabricmc/fabric/api/resource/ResourceManagerHelper.java:42` 的 javadoc 自己写着「扫描与运行期调用是两件事」——这句话正是本条要登记的形态。

**形态**：与 Fabric 事件那次同族——**注册了、永远不调用、连缺口行都不产生**。玩家看到的是「订阅了资源重载，重载发生时什么也没发生」，日志里一个字都没有。

**不是「未实现资源重载」**：重载本身是原版行为，缺的是**我们这边把绑定交出去的那一步**（派发点）。写成「未实现资源重载」会让下一个人去重写原版逻辑。

**消解条件**：在原版资源重载路径上接一个派发点（与 `ClientTickDispatch` 同形态：宿主侧 fire、启动摘要打一行、台账记 `APPLIED`），并配一条正例：一条真实或构造的注册在重载后确实被调用。落地判据 = 一次带 `run id + head` 的 `resource-reload` 派发行。

<a id="g-32"></a>
## 十五、模型渲染面未承载（2026-12-14 改判：七档 → 三档）

**改判依据（155 对原版客户端 jar 的常量池扫描）**：原版自己就读这些键——

| 原版反序列器 | 它读的键 |
| --- | --- |
| `BlockModel$Deserializer` | `parent` / `textures` / `elements` / `display` / `overrides` / `gui_light` / `ambientocclusion` |
| `BlockElement$Deserializer` | `from` / `to` / `faces` / `rotation`（错误串原文 `only -45/-22.5/0/22.5/45 allowed`） |
| `BlockElementFace$Deserializer` | `cullface` / `texture` / `tintindex` |
| `BlockFaceUV$Deserializer` | `uv` / `rotation` |

整 jar **7388 个 class** 里，`render_type` / `minecraft:geometry` / `format_version` **各 0 命中**。

**本机实测（2026-12-14，原版 `1.20.1-47.4.28.jar` 解出 7436 个 class 后按常量池 grep）**：

| 混淆类（内容即…） | 它读的键（`javap -p -c` 列出的 `// String`） |
| --- | --- |
| `fkw$a`（BlockModel 反序列器） | `parent` / `textures` / `elements` / `display` / `overrides` / `gui_light` / `ambientocclusion` |
| `fks$a`（BlockElement 反序列器） | `from` / `to` / `faces` / `rotation` / `angle` / `axis` / `origin` / `rescale` / `shade`；类字节里另有错误串 `Expected between 1 and 6 unique faces, got 0`、`Expected shade to be a Boolean`，以及 `grep -a` 命中的 `only -45/-22.5/0/22.5/45 allowed` |
| `fkt$a`（BlockElementFace 反序列器） | `cullface` / `texture` / `tintindex` |
| `fkv$a`（BlockFaceUV 反序列器） | `uv` / `rotation` |

全 7436 个 class 里 `render_type` / `minecraft:geometry` / `format_version` 命中 **0 / 0 / 0**（`grep -ral --include=*.class`）。

复算命令（只读）：

```bash
unzip -q 1.20.1-47.4.28.jar -d cj && cd cj
grep -ral "only -45/-22.5/0/22.5/45 allowed" --include=*.class .   # -> ./fks$a.class
javap -p -c 'fkw$a.class' | grep -oE '// String .*' | sort -u       # -> 上面那一列键
for k in render_type minecraft:geometry format_version; do echo "$k $(grep -ral "$k" --include=*.class . | wc -l)"; done
```

**映射名的边界**：本机没有 official mapping 文件，`fkw$a` 等混淆类与 `BlockModel$Deserializer` 这类名字的对应按 155 的引用；**键集合与 0 命中是本机实测**，不是转述。

**三条必须一起读的口径**：

1. **这不是能力变化**：划掉的四档是**我们的记账错**（原版会解析它们、模组 jar 已作为资源包挂上），不是我们新获得了能力。`CLIENT_UNMAPPED` 会从 **2277 降到约 875**（按分档相减为 900，两者差 25 说明分档有重叠，精确值未取到）——**掉的是记账错，不是修好了渲染面**。
2. **表现口径**：原版反序列器**遇未知键不报错、只当普通模型画**（用它能读到的 `parent` / `textures`）。所以我们缺的那三族表现是**几何缺失或画错，不是加载失败**。
3. **v1.1 的范围是「给 Forge 扩展键补承载」**（三档），不再是「写转换器」。

**真正没承载的三档（`CLIENT_UNMAPPED` 2277 行里；不许合并成一个「渲染面」总数）**：

| 分档 | 行数 | 含义 |
| --- | --- | --- |
| `render_type` | 121 | Forge 的渲染层/类型键 |
| `minecraft:geometry` | 115 | 基岩版几何格式（另一种模型格式） |
| `loader` | 106 | obj 等外部几何加载器 |

出处：2277 行见 `handoffs/load-face-distribution.md` §8（artifact `16690841738` / run `49143079832` / head `31c846af9`）；逐档明细未随产物落盘，记「未取到逐档原文」。

**划掉的四档（记账错，别再统计）**：`elements` 1235 / `ambientocclusion` 112 / `display` 17 / `overrides` 13。

**2026-12-14 更正（记账纠正，不是放宽）**：上面那张分档表里 **`elements` 1235 / `display` 17 / `overrides` 13 / `ambientocclusion` 112** 四档是**我们记错了账**，不是能力缺口——原版 `BlockModel$Deserializer` 自己读这四个键（客户端 jar 里只有 1 个类命中 `ambientocclusion`，同处还读 `elements`/`textures`/`parent`/`overrides`/`gui_light`），模组 jar 也由 `PackRepositoryHook` 挂成资源包；把它们记成「我们承载不了」等于替原版重造已存在的功能。判据据此改成「**原版能反序列化的键集**」，真正的缺口只剩三族：

- `render_type`（渲染分层，原版客户端 jar 里 **0 命中**，实现它的是 Forge/NeoForge 模型加载器）；
- `minecraft:geometry`（基岩几何）；
- `loader`（obj 等外部几何）。

**`render_type` 不许顺手收下**：真实语料里有 **337** 个模型只带 `parent`+`textures`+`render_type`，收下就把它们从「未承载」报成「已承载」而客户端仍按默认 RenderType 画——那是假绿。分档表里 `render_type` 121 行与 `loader` 106 行仍是债。

**扫描面的判据边界（不是缺口）**：我们只把 **`blockstates` 引用 ∪ `models/item` 入口的引用闭包**（再顺 `parent` 链）算作「被引用」，闭包外的模型**不进缺口、也不进已承载**，只按 `model-unreferenced=N` 计数（该数已进启动摘要）。因此**运行期按名取模的模型**（代码里 `new ModelResourceLocation(...)` 之类）会被计为未引用——这是判据边界，不是能力缺口，也不许拿它去解释玩家侧现象。原版 `ModelBakery` 同样只烘焙被请求的模型，闭包外的东西它也不会读。

**仍然有效的两条禁令**：`CLIENT_UNMAPPED` 不许为了数字好看去抹计数；**不许靠「解析即抹除计数」让 CR005 归零**——掉计数只能来自「原版本来就读这个键」这类记账纠正，且必须在这一节写明掉的是账。

### v1.1 分族排期（逐族给「现状 / 承载点 / 工期 / 证伪」；**工期是估算**）

**三族验收输入完全不同，不合并成一个「模型渲染面」进度数。**

| 族 | 现状 | 承载点 | 工期（估算） | 证伪形态 |
| --- | --- | --- | --- | --- |
| `minecraft:geometry` 115 | 155 实测：maid 的 **17 个** `blockstates/*.json` 里 **0 个**引用 `bedrock/`，原版 `ModelBakery` 从不问这些文件 → 这一族大概率也要**改判为记账错** | 等 168 的「只报被 blockstates / item 引用闭包覆盖的模型」那一笔合入后再写结论；合入后本族应从计数里消失 | **0.5 天**（估算） | 两向：①闭包内被引用的模型仍被报 = 漏；②闭包外不再计数、但闭包内其它键不许被误删 = 过 |
| `render_type` 121 | **真能力缺口**；观感是**画错**（渲染层不对），不是「模型没有」 | 原版 `ItemBlockRenderTypes.setRenderLayer`（1.20.1 有该 API——按上游 API 口径；本机原版 jar 是混淆名，**未按名复核**）；**本仓调用点 = 0**，只有 3 处 javadoc 提及。需 `adapt/client` 声明 + `host/**` 注册点调用 | **1.5–2 天**（估算） | 造一件声明 `render_type` 的模型：注册后该层被真正采用（渲染层在日志/台账可见）；**扰动**：去掉声明后回到原层，且不误改其它族 |
| `loader` 106 | **真能力缺口**。Forge `ModelLoaderRegistry` 本仓 **0 命中**；`ObjModel.parse` **0 命中**（仓内 25 处 `ObjModel` 全是 generator 的 `ObjModelBuilder` 桩） | 需自实现 OBJ 解析 + 注册 loader 分派 | **2.5–3 天**（估算） | **顶点数 == `.obj` 的 `v` 行数，且面数 == `f` 行数**——只看顶点会被「读了 `mtllib` 却没读 `f`」骗过；扰动：删掉 `v` 行一处，两个数必须同时变 |

**v1.1 验收（第一条仍是两件前置，见 §3 的 `RESOURCE_RELOAD` 与模型装载钩子）**：阶段①只证明钩子被调用（`#673`），之后才是三族键的承载；落地判据 = 一次带 `run id + head` 的读数里这三族命中为 0 且无新异常。

### `ItemStack#getCapability`：`copy()` 不携带能力状态（2026-12-17 记，不占码名）

`class_1799` 上的 `getCapability(Capability)` / `getCapability(Capability, Direction)` 已由补丁长上去，状态挂在
**按实例的弱键侧表**（`CapabilityMemberState.forItemStack`）。后果：`ItemStack#copy()` 造的是另一份实例，
**副本上看不到原件的能力状态**。

- 为什么不是 NBT：上游把分派器存进每份栈的 `capNBT` 字段，而本通道**不加字段**（设计稿 §4a 的风险表：
  加字段会撞名、要与 `copy()`/序列化对齐）；不落字段就没有「跟着副本走」的存储点。
- 消除它的一笔：在同一条通道上给 `copy()` 补一条配方，把状态抄到副本；`IForgeItem#initCapabilities` 垫片已在树里。
- 今天触发不了：引用 `ItemStack.getCapability` 的 4 件真实制品里，同时调 `copy()` 的是 **0 件**（178 实测）。
- 不占码名：它在运行期没有产出点，登记即 `registered-only`。

## 十二、Forge 配置读取器：已落地，两处与上游的明确偏离（2026-12-17 记）

配置这一族（`ForgeConfigSpec` / `ConfigTracker` / `ConfigFileTypeHandler` / `ModConfig`）**不再是「只记账、不读盘」**：
入口点全部跑完之后，`ModConfigLoading` 按 `<游戏目录>/config` 把每份 TOML 读进来挂到各自的 spec 上，
`ForgeConfigSpec#isLoaded()` 从此答真值，`ConfigValue#get()` 答的是文件里的值。

三处偏离写在这里，后来者不要当成缺陷重新「修」回去：

1. **配置未加载时 `ConfigValue#get`/`set` 走声明侧的值**：上游此时 `get`（开发环境）抛 `IllegalStateException`、
   `set` 抛 `NullPointerException`。原因：既有冻结用例
   `ForgeConfigSpecBuilderFaceTest#enumSetRefusesAValueOutsideTheDeclaredWhitelist` 钉的就是「未加载时 `set` 可用」，
   改成上游形态要连它一起改、并重算冻结链。**配置加载之后 `get`/`set`/`getDefault` 与上游逐字节一致。**
2. **配置文件不存在时我们不替玩家建文件**：上游 `setupConfigFile` 会建目录 + 建空 TOML 再 `initEmptyFile`，
   于是 `isLoaded()` 变成 `true`（值全默认）。我们的口径是：文件不存在就不加载，
   打一行 `CONFIG_FILE_ABSENT`（点名文件与目录），`isLoaded()` 保持 `false`，模组读到的仍是声明里的默认值。
   玩家看到的值与上游一致，差别只在「有没有凭空造一个文件」与「加载状态说不说实话」。
3. **文件监听在「纠正 + 回写」之后才挂**（偏离理由：**消除自触发竞态**，不是「实现方便」）。
   上游在 `reader` 里就挂上 `FileWatcher`，而我们读进来之后紧接着要按声明纠正并回写，于是监听器会
   **被我们自己这次写触发**一次重读；重读与回写并发时可能读到写了一半的文件（空配置），`afterReload` 再清缓存，
   下一次 `get()` 就答默认值——玩家看到的是「我明明写了 9，游戏读到 4」。
   CI 上 `ConfigFileTypeHandlerTomlTest` 撞到过一次（expected 9, was 4），本机同一份代码连跑 5 次都是 9：
   **并发窗口的签名就是「本机跑不出来、CI 偶尔跑出来」**。改由 `ConfigFileTypeHandler#watch` 在回写之后挂，
   语义不变（文件变了仍重读并派发 `Reloading`），只是不再监听我们自己那一次回写。

另记三条实现事实（不是缺口，但换人接手时容易踩）：

- nightconfig **3.6.4 的 `ParsingException` 没有 `getLine()`**（`javap` 实证），行号是「逐行前缀重解析」算出来的；
  算不出来时明写 `line=unknown`。
- 一行坏配置**只停它自己那份**（`ConfigTracker` 逐份兜住），且被拒绝的 spec 进入拒绝态：
  模组下一次 `get()` 带码抛（`MOD_CONFIG_PARSE_BROKEN` + 行号 + 那一行原文），**不回落默认值继续跑**。
- 这一族会把 `ForgeConfigSpec` 拖进「编译视图生成器」（`atgen`）的闭包，而那条 classpath 没有
  commons-lang3/nightconfig：所以 `PendingEntrypoints` 与 `HostRunner` **不许**直接引用 `ModConfigLoading`
  （改用 `PendingEntrypoints#onEntrypointsFinished` 钩子，由 `HostLauncher` 安装）。实测症状：
  `compileAtgenJava` 报 `程序包org.apache.commons.lang3.tuple不存在`。

## 注入层：混入类实例初始化段的重复执行（2026-12-18）

上游语义：混入类自己构造器里的**实例初始化段**要接进目标类的构造器（Mixin 的 `attachFields` 就是这件事）。
我们此前**只搬字段、不搬这段**，于是字段恒为 `null`（真机首帧
`NullPointerException: Cannot invoke "Event.invoker()" because "this.fabric_addObjectEvent" is null`）。

现在接上了，位置与上游一致：**宿主构造器自己那次 `invokespecial <init>`（super/this 调用）之后**，
因此**早于** `@Inject(at = TAIL)` 写在 `RETURN` 前的调用点（处理器看到的字段已初始化）。

**已知代价，明写在这里：**

1. **宿主有多个构造器时，每一个都会追加一次**，于是这段初始化里的**副作用会执行多次**。
   对「给字段赋值」无害（后写覆盖），但对 `EventFactory.createArrayBacked(...)`、`new HashMap()` 这类
   **每次都会新建对象**的语句，实际效果是「按构造器个数各建一个，最后留下的那个生效」。
   真机例：`SimpleRegistryMixin`（三个 `Event` + `aliases`）、`AttachmentTargetsMixin`（`IdentityHashMap`）、
   `BlockModelRendererMixin` / `ItemRendererMixin`（`ThreadLocal`）。上游 Mixin 同形，不是我们独有。
2. **`ctor=<宿主>#<描述符> appended=<字段…>` 逐构造器一行**进注入台账，读的人能看出「这个类追加了几次」。
3. **搬不了就拒**（不是跳过）：段内有中途 `RETURN`/`athrow`/异常表、写局部变量槽、
   `putfield` 写本次没合入的字段、读没合入的字段 —— 一律 `MERGE_MEMBER_ABSENT` + 理由，整条合入不落。

<a id="g-33"></a>
## 十六、1.20.1 没有自己的版本表（2026-12-19 修，原 P1-6）

**事实**：1.20.1 是唯一装配完成、能真跑 Fabric/Forge/NeoForge 三家的版本，而 `libs/version-tables/manifest.json`
里它只有 `"absent": "not-shipped: …"` 一条，磁盘上 0 字节。任何 `1.20.1 ↔ 其它版本` 的符号判定都在
「本机没有这份字节」处中止（`XVersionCodes.VERSION_UNSUPPORTED`），而这句话读起来像「这一版没有表」。

**做法**（输入全部随仓或已钉 sha，**不联网、不读 `D:/Minecraft/profiles/**`**）：

```bash
python tools/version-table/gen.py --version 1.20.1 --namespace mojmap \
  --jar ~/.capy/work/vt/artifacts/1.20.1/client.jar \
  --tiny libs/maps/official-mojmap-intermediary-d725f882.tiny \
  --version-json ~/.capy/work/vt/artifacts/1.20.1/1.20.1.json \
  --libraries-root ~/.capy/work/vt/libs \
  --client-name 1.20.1-client.jar --client-sha1 0c3ec587af28e5a785c0b4a7b8a30f9a8f78f838 \
  --coverage net/minecraft/ --out-dir <out>
```

**读数与证伪**（两条同时成立，缺一条都不算）：`mapped=7411 > 0`；产物里 `class_` 出现 **0** 次
（`method_` / `field_` 也各 0 行 —— 整张表只在 mojmap 命名空间里）。抽样对真实客户端 jar：
`python tools/version-table/verify-symbols.py --table <表> --jar client.jar --mapping official-mojmap-intermediary-d725f882.tiny --sample 100 --mutation-check`
→ `present=100 absent=0 descriptor.type.refs checked=57 missing=0 mutation detected=true`。

**为什么这条要两条判据一起看**：方向给反时 `gen.py` **不报错**，只是查表一条也命中不了、每一行都按原名进表，
产出一个全是 identity 的「表」——「文件生成了」「mapped 字段还在」都是绿的。所以另跑了一条**独立路径**做交叉验证：

```bash
# ① 把关表翻成 intermediary→mojmap（方向、命名空间、名字形态三处自检）
python tools/version-table/flip-intermediary-mapping.py \
  --tiny libs/maps/mojmap-intermediary-a577a487.tiny --out <flipped.tiny>
# ② 用真实 1.20.1 客户端 jar 建宿主索引（intermediary 命名空间），再扫它
java -cp <classes> dev.unimute.preflight.host.HostIndexJarMain client.jar intermediary \
  libs/maps/official-mojmap-intermediary-d725f882.tiny <out-dir>
python tools/version-table/gen.py --version 1.20.1 --namespace mojmap --jar <index.jar> \
  --tiny <flipped.tiny> --coverage net/minecraft/ --out-dir <out2>
```

两条路径产出的表**逐字节相同**（同为 `fc1c18e0…`），而中间计数不同（翻转路径 `mapped=7413 / identity=23`，
直连路径 `7411 / 25`）：差的 2 个类是 `GlStateManager$DestFactor` / `$SourceFactor`——ProGuard 表把它们
留作原名（identity），intermediary 表给了官方名。**这说明「mapped 数是扫描过程的计数，不是表的属性」**，
拿它当判据时必须同时看 `class_`。

**翻转器踩到的坑（留档）**：tiny v2 的成员行属于**它前面那条类行**（没有 owner 列）。第一版翻转器先写完类行
再统一写成员，于是成员整批挂到最后一条类名下 —— `gen.py` 照常产出、`class_` 计数照常为 0、`mapped` 照常非零，
只有 `members.mapped` 从 68666 掉到 **0**。判据因此补一条：`members.mapped>0`，不然「成员名整批退回原名」看不见。

**方向复核（与主导者给的指纹）**：`classes=7436 members=96612 mapped=7413 identity=23` 四数与清单完全一致；
`sha256=806f43e2…` 未能复现 —— 本机两条独立路径给的是 `fc1c18e0…`（含 25543 条库类行）/ `7b00689d…`（仅客户端）。
差异来自库面是否并表与 `official-mojmap-intermediary` 这份合成表的版本（当时生成器的 `generator.sha256` 记的是
`266a05de…`，现值 `9e7ab5df…`），**不是方向给反**（方向反了 `mapped` 会是 0）。库里那份
`provenance/1.20.1-mojmap.libraries.tsv` 重算后与仓内原文件逐字节相同（`dc925a23…`），说明库清单是同一份输入。
