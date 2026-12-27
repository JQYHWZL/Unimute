# 已知缺口（当前轮）

> **判据（2026-12-12 起只有一个数）：`PASS` 当且仅当该模组文件的 `artifact … gaps=` 为 0。**
> 这一个数由产品按**模组文件**从同一份未完成项记录求并（`LoaderPipeline.recordDebt` → `artifactOutcomes()`），
> 转换期缺口、注入阶段那几轮的未完成项都算在内；脚本只读它，不再数 `DEBT` 行、也不再从 `DEBT … 模组=` 重算。
> 观测另走独立一行 `debts total=/attributed=/unattributed=`（两数不等就是有未完成项没归到件上，也不许让脚本去猜）。
> 逐件行还带 `surface=evaluated|skipped`：整批在依赖/转换阶段就被拒时预检一次都没跑，那一行的 `gaps=0`
> 说的是「我们没评过」而不是「它没有未实现项」，这种行记 **`NOT_MEASURED`**（不进分子，也不并进 `NOT_RUN`）。
>
> - **已修（原「待修」那条判据缺陷）**：改之前 `balm-forge-1.20.1-7.3.44.jar` 逐件行写 `gaps=0`、日志里却有 32 条
>   `DEBT 放弃：…`，于是 **batch 判它 PASS、single 判它 PARTIAL——同一件两个判定结果**。根因：逐件行只数转换期缺口；
>   batch 侧按 `DEBT … 模组=<id>` 归件重算，而注入阶段那几轮的未完成项记录行字段是 `clause=/subject=/detail=`，没有 `模组=`。
>   修法：未完成项只有一处产生，逐件行按模组文件求并；两处重算全部删掉。
> - **本机产线自检（`single` 模式，`f31409d88` + 本笔，加载器 jar sha256 `ba564898e09be269f27779d4e0a1a7fc1e90735dd5d298b897df79ab98cf75fa`）**——
>   **这一组只算产线验证，不进发布说明、不当趋势；发布数字只认 CI 的 batch 结果（按分组，`NOT_MEASURED` 单列、不进分母也不进分子）**：
>   ```
>   ACCEPTANCE_BATCH group=all total=45 PLAN_OK=1 PLAN_PARTIAL=25 REFUSED_OURS=19 REFUSED_MOD=0 DID_NOT_RUN=0 NOT_MEASURED=0 plan_ok_rate=0.0222   (mode=single；该次运行早于本笔改名，原文打的是 PASS=1/PARTIAL=25，本笔只改类别名、不改判定结果)
>   ```
>   唯一 PASS 是 `cloth-config-11.1.136-forge.jar`；`balm-forge-1.20.1-7.3.44.jar` 由 PASS → `gaps=27`（等于它自己 27 条 `DEBT`）。
> - **本机整批（`batch` 模式，45 件一次装载）`batch exit=1`**（4 组 `MOD_ID_DUPLICATE` 在依赖阶段整组拒绝）：
>   `NOT_MEASURED=4 PARTIAL=33 REFUSED_OURS=8`，`debts total=2747 attributed=2747 unattributed=0 surface=skipped`——
>   **这一版整批不产生通过率**：注入阶段没评估，PASS 不成立（这正是本次要堵的形态）。
>   CI 的正式读数见本笔 PR 的 head 树（run id / sha 由交付报告给出）。
> - 缺口码分布（single 逐件日志诊断，**不进对外数字**）集中在 `UNIQUE_MEMBER_UNSUPPORTED` / `METADATA_KEY_UNSUPPORTED` /
>   `MIXIN_INJECTOR_UNSUPPORTED`，逐码表见 `docs/acceptance-runbook.md` §7。
>
**先读这一页，再看通过率。** 缺口是还没实现的部分，不是通过：`gaps>0` 的模组文件判定结果记 `REFUSED`（加载器自己没做到的部分），
不进通过率分子。只有四类算非加载器问题——模组冲突、模组重名、重复模组、不正常依赖。

每条都带码：码是唯一入口，报表按码聚合；码表在 `failure/CapabilityGapCodes`、
`failure/LedgerCodes`（注入清单，第三族）、`failure/Refusals`（整件拒绝）。

## 第一人称禁令的覆盖范围（2026-12-19 主导者定，别再问一遍）

**禁令只覆盖会出现在玩家或开发者能看到的地方的字符串**：启动摘要、错误信息、崩溃页、Mods 屏、码表产物
（`docs/refusal-codes.json`）、安装码。这些句子的主语只能是「加载器 / 模组 / 游戏」，因为它们会被当成
**系统诊断**读，出现「我们」会让人以为有个说话的人在解释自己。

**不在此列**：本页这类内部未实现项清单、本地存档里的读数、代码注释与 javadoc、commit message。
它们的读者是排活的人，不是玩家也不是模组作者；把禁令铺到这里只会逼人改证据。

判据的落点是 `src/test/java/dev/unimute/ui/PlayerFacingCopyVoiceTest`：清单层 + 全仓网（`dev/unimute/**`
每一条字符串字面量，标识符形态的除外）+ 码表产物层，三层各配反例。

## 明示例外：「还没实现的功能登记为未实现继续」在这一档不适用（2026-12-16 主导者与项目经理同时批）

**这一条不按「登记为未实现 + 继续加载」办，而是带码拒绝。** 下一笔看到它的人不要再按默认口径把它推一遍。

- **码**：`LedgerCodes.MERGE_STATIC_INIT_UNIMPLEMENTED`（注入清单第三族，产出点唯一：`inject/injectAt/MixinMerge`）。
- **输入形态**：混入类的 `<clinit>` 体用了局部变量槽（`max_locals > 0`，或体里出现任何 `*LOAD`/`*STORE`/`IINC` 的槽号）。
- **处置**：整条合入拒绝，理由写清「这条混入的静态初始化我们搬不了（用了局部槽）」。归因 `LOADER_DEFECT`
  （我们合入范围没覆盖），不是模组的错。
- **为什么这里不做「登记为未实现继续」**：混入的静态初始化被跳过后，它赋值的静态字段恒为 `null`。玩家那边看到的不是
  「少了一个功能」，而是**加载器在游戏初始化里抛 `NullPointerException`**（`Registries.<clinit>` 里那一次就是这样），
  没人能从那条栈追到「我们少搬了一段初始化」。**推迟成运行期莫名 null 比当场拒绝更糟**，所以这一档的结局只能是拒绝。
- **为什么不能「猜着拼」**：内联进宿主 `<clinit>` 意味着两段体共用同一个局部变量数组，宿主那一段的槽号已经写死，
  我们的体再用同一批槽就是互相踩；仓里没有第二套槽编号，猜出来的字节是「看起来对、跑起来错」。
- **证伪（这一档真的会分类一次）**：`src/test/java/dev/unimute/inject/injectAt/MixinClinitMergeTest.java#aStaticInitialiserThatUsesLocalSlotsIsRefusedWithItsOwnCode`
  ——同一份夹具，唯一变量是混入 `<clinit>` 体里多一条 `ASTORE 0`，判定结果从「合入成功」变成这个码。

## 已知边界：无 donor 的 Forge 装载下不装能力成员

**无 donor 的 Forge 装载下，`BlockEntity`/`Entity` 的 `getCapability` 四成员不安装**——该装载本身已在 patch 处带码拒绝。

## 第二阶段（移出 v1 范围）

2026-12-13 用户定了第一版发布范围，下面四项**移出 v1**：不阻塞发布，也不再排活。它们**不进**下面的缺口索引（索引只收「v1 要补的项」），也**不改任何既有 G 条目的状态**——G 条目讲的仍然是我们自己的缺口，与本节的发布范围划分是两回事。

**总口径（一句可 grep 的话）：本版验收只看代码 / 日志 / 报错；任何需要截图或界面走查才能验的项目，一律不属于 v1 交付范围。** 下表每一项的「为什么不在 v1」，几乎都能落回这一句。

| 移出的项 | 现状（照实） | 为什么不在 v1 |
| --- | --- | --- |
| IDE 原生包读取（`META-INF/unimute/declare.json`、`content.json`、`lock.json`） | 半完成：清单格式与读取链都没有闭合，也没有一条用例证明「读出来的清单能驱动一次装载」 | IDE 侧仍处于半完成阶段；v1 以 jar 模组文件的装载为准 |
| 自有 API 平台 | 未建。v1 提供的是为兼容模组而垫的三类兼容层（fabric-loader、Forge/NeoForge、MixinExtras），不是自有 API | v1 不做自有 API 生态 |
| 自有模组构建 | 未建 | 我们目前没有自有模组，构建链没有消费者 |
| Mods 屏多加载器归属（界面上的模组来源/归属展示） | 界面代码在，但没有验收口径：不截图、不做界面走查，就没有一条证据能说明它「对」 | 我们不做 UI 验收、不看界面；验收只看代码 / 日志 / 报错三样，所以这块在 v1 里既不能验，也不该承诺 |

引用口径：谈这四项时一律写「**不在 v1 范围**」或「第二阶段」；**不许把它们写成 v1 交付范围的一部分**——那会让读者以为 v1 包含它们。

## 缺口索引（29 条）

**这一节是下一轮派活的来源**：每条缺口都写成「怎么算修好 / 谁去修 / 怎么验证修好了」。
§一–§九 是原有叙述（成因、教训、修前读数），一字未删，只在每条前面加了 `<a id="g-NN"></a>` 锚点供本表跳转。

**状态只有三档**：

- `open` —— 缺口仍在，且下面有能判它的入口：跑入口就能看出修没修；
- `fixed(<sha> + 证据)` —— 已修，sha 与读数写在这一格的括注里，正文只留锚点；
- `无入口` —— 今天没有任何命令能证明它修好了。**这一档本身是还没实现的部分**，清单见下一节。

**证伪形态只写「跑哪条命令、看哪一行出现/不出现」**，不写「应能正常加载」。写不出这个形态的缺口，状态必然落到 `无入口`。

| 编号 | 一句话缺口 | 归属线程/层 | 证伪形态 | 验证入口 | 状态 |
| --- | --- | --- | --- | --- | --- |
| G-01 | 注入请求的字节码改写**只剩两块没落地**：`@ModifyArgs` 一族（缺 `org/spongepowered/…/invoke/arg/Args` 垫片，`InjectionEngine#hasRewrite` 对它返回 false）与 MixinExtras 注入族（`WrapOperation` / `ModifyExpressionValue` / `ModifyReturnValue` / `WrapMethod`）。`@ModifyArg` / `@ModifyConstant` 的改写已落地并有字节级正例（2026-12-13 核，原叙述「参数与常量变换一律未实现」是旧的） | L4 `inject/**` | 跑 `UNIMUTE_TASKS="test" bash ~/.capy/work/unimute-build.sh . --tests '*ModifyArgAppliedShapeTest*'`（3 条全绿 = 参数改写落地，已核）；跑 `--tests '*InjectorMetaAnnotationsAreObservationsTest*'`：仍把 `WrapOperation` 记成 `MIXIN_INJECTOR_UNSUPPORTED` = MixinExtras 半未修。整行转 `fixed` 要等这两块都有落地用例 | `src/test/java/dev/unimute/inject/arg/ModifyArgAppliedShapeTest.java` | open |
| G-02 | 上游启动插件阶段（`META-INF/services/…`）看见了但没有阶段可落 | L1 码 + L6 `boot/**` | 造一件带 `META-INF/services/cpw.mods.modlauncher.api.ITransformationService` 的探针启动一次：日志出现 `LAUNCH_PLUGIN_UNSUPPORTED` = 仍未修，出现插件执行行 = 修好。今天 `grep -rl LaunchPlugin src/test scripts` 为 0 | 无入口 | 无入口 |
| G-03 | 入口点描述符里的某类参数宿主提供不了实参 | L5 `host/**` | `--tests '*EntrypointArgumentProviderTest*'` 绿，且 `bash scripts/judge-corpus.sh` 逐件 `refusal` 行里 `ENTRYPOINT_ARGUMENT_UNSUPPORTED` 计数为 0 | `src/test/java/dev/unimute/host/EntrypointArgumentProviderTest.java` | open |
| G-04 | 成员级「加载器视野没覆盖到这个拼写」 | L3 `preflight/host/**` | 今天 `--tests '*ViewTargetCoverageUnprovenTest*'` 绿的是「未覆盖 → 产出该码」；修好后同一输入必须改判成 `MIXIN_TARGET_*_UNRESOLVED`（模组缺陷），该用例随之改断言 | 无入口 | 无入口 |
| G-05 | 类级「加载器说不了它在不在」 | L3 `preflight/host/**` | `--tests '*RealHostIndexTest*'` 的 `realHostIndexClearsClassUnresolvedForRealArtifacts` 绿，且 lithium 那 11 条 `class_` 目标在 `refusal` 行里归零 | `src/test/java/dev/unimute/preflight/host/RealHostIndexTest.java` | open |
| G-06 | 打包启动里没有仓库根，条款表取不到 | L1 `contract/**` | `bash scripts/entry-jar.sh dist/unimute-boot-0.1.0.jar` 之后在仓库外 `java -jar`：结果行仍带 `clause=` 且日志无 `CLAUSE_REGISTRY_UNAVAILABLE` = 修好，出现该码 = 仍缺 | 无入口 | 无入口 |
| G-07 | Forge 模组文件的 SRG 成员命名空间没投影到选择器与 `@Shadow` 成员 | L2 `convert/RefMap` + L3 | `bash scripts/judge-corpus.sh` 单跑 `touhoulittlemaid-1.5.3-forge`：`refusal` 行里 `MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN` 计数 0，且该件逐件 `gaps=0` | `scripts/judge-corpus.sh` | open |
| G-08 | 25 个真实客户端类没被 mojmap 覆盖（7436 → 7411） | L3 `preflight/host/**` | `--tests '*RealHostIndexTest*'` 的 `unmappedClassesAreWhyOneIndexServesOneNamespace`：25 个类各自贴齐「类事实 + 成员表 + 索引键」后该数归零；归零前任何「这个类不存在」的结论都要打折扣 | `src/test/java/dev/unimute/preflight/host/RealHostIndexTest.java` | open |
| G-09 | P5 命名空间：同单元重复事实、已带前缀的名字、存盘整份清理、裁定重复调用共同导致误改名 | L2 `plan/**` + `convert/member/**` | 判定结果对 lithium / krypton / sodium 各跑一次：逐件行出现 `member-namespace … renamed=0`，且 `MEMBER_RENAMED` 与引用陈旧拒绝各 0 行；`--tests '*MemberNamespace*Test*'` 绿 | `src/test/java/dev/unimute/plan/MemberNamespaceIdempotenceTest.java` | fixed(ea9e61d2b + 三件 renamed=0) |
| G-10 | 方法体 `Code` 字节的直接比较需要自写 class 读取器（ASM 9.11.1 没有 `readBytecode`），今天只有类文件级 sha 快路径 | L4 `inject/**` | `grep -rn "readBytecode" src/main/java` 命中我们的读取器且被 A4 落点比较调用，同时一次双加载器注入的启动摘要出现快路径命中计数（今天这类输入必走归一化慢路径） | 无入口 | 无入口 |
| G-11 | 同一落点上两条不同注入的指令级合成（相同前缀 + 不同后缀合并成一段新代码） | L4 `inject/**` | 造一件两条 `@Inject` 打同一 `@At` 的探针模组（`scripts/probe-mod`）：日志里两条处理器的探针 token 都出现、且出现「合成」行；今天的结局只有「一份代码两个名字」或「玩家选择」 | 无入口 | 无入口 |
| G-12 | `LoadReport.abandonedLines()` / `CapabilityGap#carryReport` 曾只由测试调用 | L1 `failure/**` + L5 消费 | 已核（2026-12-13）：`HostLauncher#reportAbandoned` 印 `abandoned-section artifacts=… lines=…` 与逐条 `abandoned …`，数据取自 `report.abandonedLines()`；Mods 屏模型 `LoadOutcomeModel.from(Optional<LoadReport>)` 读同一个对象。读数：`--tests '*FacadeGapReachesAbandonedSummaryTest*'` → `tests=3 skipped=0 failures=0 errors=0`；真实沙箱启动日志 `36-A-boot.log:4971` 有 `abandoned-section artifacts=3 lines=676`（该日志 2026-12-06，非本轮重跑） | `src/test/java/dev/unimute/host/FacadeGapReachesAbandonedSummaryTest.java` | fixed(b68d53a38 + d31ab40c6 + 用例 3 绿 + 36-A-boot.log:4971) |
| G-13 | `convert/GapLedger#reconcile` 把声明总数写成 `carried + gaps.size()`，差值恒 0，核对从上线起没生效过 | L2 `convert/**` | 造一件「声明数 ≠ 携带数」的模组文件走 `LoaderPipeline`，reconcile 必须抛；今天同一输入不抛（恒等） | 无入口 | 无入口 |
| G-14 | `scripts/sandbox-run.sh` 曾把 `exit=1` 直接记 `refused`、不看结果行 → 崩溃与拒绝同形 | L6 `scripts/**` | 已核（2026-12-13）：`sandbox-run.sh` 里 `refused` 这个词 0 次出现（`grep -n refused scripts/sandbox-run.sh` 无输出），归因统一走它第 95 行 source 的 `scripts/lib/verdict.sh`；三份同退出码（都是 1）的日志实跑该函数得 `REFUSED` / `CRASHED` / `DID_NOT_RUN` 三种结论——退出码不再决定归因 | `scripts/sandbox-run.sh` | fixed(cd725b1c6 + 三档实跑 REFUSED/CRASHED/DID_NOT_RUN) |
| G-15 | 五档装载顺序第 1 档在生产路径恒为假阴性（`registersIntoVanillaRegistry` / `overridesVanillaData` 恒 `Signal.UNKNOWN`） | L5 `host/**` | `LoadOrderTierOneFactsTest`（4 条）绿；读数：含一条 `Registry.register` 的探针件 `load-order tier=1 …` + `load-order tier1 artifacts=1 yes=1 no=0 unknown=0 registry-sites=1`，对照件 `tier=3 … yes=0 no=1` | `src/test/java/dev/unimute/host/LoadOrderTierOneFactsTest.java` | fixed(d8debdc55 + 上述读数) |
| G-16 | 模组字节残留门的结局③（表里有映射、输出仍是原名 → `WRITTEN_BYTECODE_INVALID`）没在真实输入上分过类 | L5 `host/**` | 两代映射表拼接、绕过 `ModByteProjection.project` 的写字节路径、表退化三类中任一类真实或构造输入被它拒一次，附模组文件 + sha + 清单原文 | 无入口 | 无入口 |
| G-17 | `PLAN_REGISTRATION_ID_TWICE` 在 `LoaderPipeline#planUniqueness` 上**生产默认仍不可达**，但已不再是静默通过：清单第一行固定写 `uniqueness.facts=0 state=not-collected units=… sites=… reason=…`（`fbe988081`） | L1 `plan/**` + L5 接线 | 已核（2026-12-19）：事实源接上时同一探针产出 `LOADER_DEFECT/PLAN_REGISTRATION_ID_TWICE clause=CLS-004` 且清单 `facts=2 state=collected`（`RegistrationFactsOnProductPathTest` 3 条绿）；生产默认是 `facts=0 state=not-collected` | `src/test/java/dev/unimute/host/RegistrationUniquenessReadbackTest.java`（+ `RegistrationFactsOnProductPathTest`） | fixed(671c08010 + 事实源换成运行期读回：`RegistryBridge#claims` 在落地卡口先记声称，`host/RegistrationUniqueness` 把声称与读回差集合成一张事实表，`HostRunner#landNow` 在入口点之后判一次并印 `uniqueness.facts`；重名走 `REGISTRY_DUPLICATE`/`MOD_CONFLICT` 并点名两侧完整 id；本机 javac + JUnit 新用例 6/6、`ShimSourceCoverageTest` 5/5；计划期那一行的理由已改为指明判定读数在启动摘要里。**未取证**：真启动时的 `state=collected` 读数——本机没有可跑的 loader 发行件，运行期事实源只到产品路径用例级) |
| G-18 | 1.20.1 的 Forge 系身份分不清 Forge 与 NeoForge（三条候选判据全部落空） | L2 `convert/LoaderClaims` + L5 `adapt/identity` | `--tests '*ForgeLineIdentityTest*'` 绿，且同一模组文件的 `LoaderClaims.select` 结果与身份答复一致（`isForge()=true` / `isNeoForge()=false`，启动摘要带「身份推定 family=forge-line」行） | `src/test/java/dev/unimute/adapt/identity/ForgeLineIdentityTest.java` | fixed(0b7844e94 + `ForgeLineIdentityTests` 11/11、`ForgeLineIdentityTest` 4/4、`LoaderClaimsTest` 8/8 三绿；启动日志行原文 `identity family=forge-line artifact=… verdict=forge decisive=minecraftforge_api isForge=true isNeoForge=false candidates=neoforge-descriptor:absent,neoforge-mod-annotations:0,net-neoforged-classes:0,net-minecraftforge-classes:1`；纯声明件（只有 mods.toml、零 API 引用）判 `verdict=ambiguous` 并产出 `LOADER_FAMILY_AMBIGUOUS` 行) |
| G-19 | Access Widener：判定档 `AccessVerdict.WIDENED` 曾从未产出。两条根因：①`AccessWidenerView#of` 生产零调用（注册表十个构造点全传 `empty()`）；②视图按名字匹配、而 IR 目标写作 `owner#name+descriptor`，记整串/查裸名**永远不相等**（判据从上线起没命中过） | L5 `host/**` + L4 `preflight/**` | 判定档在真实件上 `accessOf(…, 该模组声明)` 的 `WIDENED` 计数非 0；字节侧 `--tests '*AccessWidenerApplicationTest*'` 绿。**读数**：`lithium.accesswidener` 30 条声明→对照组 widened=0（NOT_ACCESSIBLE 12）/ 交出声明 widened=**12**；`architectury.accessWidener` 366 条→对照组 0（NOT_ACCESSIBLE 128）/ 交出声明 **128**；本机 javac+JUnit 跑判定侧新用例 + 上述字节侧用例共 **18 tests / 0 failed**。**仍未做**：计数还没进启动摘要（打印点归 L5 `host/**`） | `src/test/java/dev/unimute/preflight/host/AccessWidenerVerdictTierTest.java` | fixed(e635c1630 + 真实件 widened=12/128、对照组 0；18 tests 0 failed) |
| G-20 | `net.neoforged` 身份查询垫片暂不实现 | L5 `adapt/**` | 测试模组集合扫 `INVOKESTATIC net/neoforged/fml/Platform.isNeoForge()Z` 是否出现在被调用方法体里：计数 > 0 = 触发条件成立（届时必须建），今天为 0；点号反射串不算 | 无入口 | 无入口 |
| G-21 | `LOADER_FAMILY_AMBIGUOUS` 的归档口径（加载器侧缺口，不是 `MOD_CONFLICT` / `MOD_DEFECT`） | L1 码 + L2 `convert/ForgeLineGap` | `--tests '*ForgeLineGapTest*'` 绿，且报表里该码进缺口计数、命中件判 `PARTIALLY_EFFECTIVE` 而不是 `REFUSED` | `src/test/java/dev/unimute/convert/ForgeLineGapTest.java` | open |
| G-22 | 安装程序没在真实启动器上端到端验证过（全部判据都在 `@TempDir` 假实例上） | L6 `install/**` | 真实启动器：装一次 → 版本列表出现 `1.20.1-unimute` → 启动 → 日志出现 `UNIMUTE_ENTRY passThroughArguments=` 与 `mod-mappings tables=` 两行 | 无入口 | 无入口 |
| G-23 | `dev.unimute.semantic` 包与随包 `semantic/shape/*.json` 已删（#470），发行件不得带回来 | L1 / 主 | `bash scripts/check-dist-has-no-shape-assets.sh <dist.jar>` 退出 0；退出 2 = 没跑起来（不算过），退出 1 = 条目被带回来了 | `scripts/check-dist-has-no-shape-assets.sh` | open |
| G-24 | `coerceReturnType` / `captureTargetArgs` 无读者，`@Redirect` / `@ModifyArg` 处理器返回值不按签名强转 | L4 `inject/**` | 引擎调用点已生成 `I2L` / `L2I` / `CHECKCAST` / 装箱拆箱，判据只有一份（`ReturnConversion#between`），`RedirectTransform` / `ArgTransform` / `ConstantTransform` 三处都走它 | `src/test/java/dev/unimute/inject/injectAt/ReturnCoercionTest.java` | fixed(861f42e0d + ReturnCoercionTest 12/12；探针 `javap -c` 见 §九 的 `i2l`) |
| G-25 | 形状档案删除后的反向检查（发行件里 `semantic/shape` 条目数必须为 0） | L6 `scripts/**` | `bash scripts/check-dist-has-no-shape-assets.sh <dist.jar>` 退出 0；有条目时退出 1 并逐条打印；缺产物退出 2 = 没跑起来 | `scripts/check-dist-has-no-shape-assets.sh` | open |
| G-26 | `ENTRYPOINT_INACCESSIBLE` 在当前运行形态不可达（`Constructor#trySetAccessible()` 对未命名模块里的类返回 true） | L5 `host/**` | `--tests '*PrivateConstructorEntrypointTest*'` 绿 = 仍不可达（断言 `Outcome.Ran`）；它变红 = 第一次真实触发，届时改为断言该码 | `src/test/java/dev/unimute/host/PrivateConstructorEntrypointTest.java` | open |
| G-27 | 成员名写 mojmap、索引是 intermediary 时，裸名与带描述符的引用仍然对不上（本笔修好「类名拼写」后暴露，modernfix 121 条假缺口） | L3 `preflight/host/**` | `bash scripts/judge-corpus.sh` 单跑 `modernfix-forge-5.28.9+mc1.20.1.jar`：`refusal` 行里 `MIXIN_TARGET_MEMBER_UNRESOLVED` 计数降为 0，且 32 件前后表无任何一件上涨；今天是 121 条，样本 `net.minecraft.class_4599#put`（映射表里是 `method_23798`，宿主里有） | `scripts/judge-corpus.sh` | open |
| G-28 | **Forge 追加成员**：只在 Forge 打补丁的客户端里存在、映射表也不覆盖的成员，今天会被报成 `MIXIN_TARGET_MEMBER_UNRESOLVED`（形如「模组写错成员」） | L5 垫片覆盖范围 + L3 `preflight/host/**` | `bash scripts/judge-corpus.sh` 单跑 `modernfix-forge-5.28.9+mc1.20.1.jar`：这类目标的 `refusal` 行必须换成一枚**我方没实现的部分**码（宿主能力范围缺口），不再是 `MIXIN_TARGET_MEMBER_UNRESOLVED`；修前 8 条，样本见下方第十一节 | `scripts/judge-corpus.sh` | fixed(09b2bd1d3 + modernfix 成员级 8→0、32 件 `MEMBER_UNRESOLVED` 13→0 / `MEMBER_NOT_PROVEN` 0→13、合计 gaps 542→542)；**2026-12-20 改判**：那 8 条里只有 1 条是真补丁阶段（`LivingEntity#getCapability`），3 条指向原版 `FilePackResources` 自己声明/继承的成员（归 G-27 的映射与继承归位），4 条指向 Forge 自有类（`PathPackResources` / `NamespacedWrapper`）＝L5 垫片缺类，逐条依据见存档里的 `g28-g29-readjudication.md` |
| G-29 | **MixinExtras 注入族**（`@WrapOperation`/`@WrapWithCondition`/`@ModifyExpressionValue`/`@ModifyReceiver`/`@ModifyReturnValue`/`@Local`/`@Share`）：13 件真实模组文件命中、全部只到带码拒绝，一条都没落地；注入阶段此前对这些注解静默 `continue` | L4 `inject/**` | load-side 那一发的 artifact 里 `supplementaries-1.20-3.1.45-fabric.jar` 的 stdout 必须出现带码行、且理由含 `@com.llamalad7.mixinextras.sugar.Local`（全限定名）；今天未取到（`--run` 路径 `classes=0`，注入阶段不可观测），逐件表见 §G-29 | `scripts/load-side/HostAssembleProbe.java` | open；**2026-12-20 改判**：这一族是**注入器缺口**不是补丁阶段缺口——541 条 MixinExtras 注解行里 375 条打 `net/minecraft/**`／`com/mojang/**` 的原版类、只有 6 条打 Forge 类，锚点 359 条是原版成员；它们现在全部停在 `MIXIN_INJECTOR_UNSUPPORTED`，缺口在 `inject/**` 的注解实现上 |
| G-30 | **SRG refmap 的表输入**：`mixinConfig.refmap-srg` 这一族（18 件 / 210 行）的翻译层**已在**（`SrgMapping.projectMember` / `RefMap.unprojectedSrg`），缺的是 SRG→official 表没被 `SrgMapping` 认的路径接上——验收日志今天打的是 `srg-mapping maps-source=classpath` | L2 `convert/**` + L6 取数 | 判据：验收日志的 `srg-mapping maps-source` 从 `classpath` 变 `tsrg`，且 `mixinConfig.refmap-srg` 行数下降（18 件里仅 `Jade` 可能因此变干净，其余 17 件仍带别的缺口——**收益是减行、不翻转判定结果**）；修法见 §G-30 | `scripts/mojang-inputs.tsv` | open |
| G-31 | **`RESOURCE_RELOAD` / `CLIENT_RESOURCES` 绑了但没有派发出口**：`ClientHook.RESOURCE_RELOAD` 被扫描器认出来并绑进 `ClientHooks`，但全仓没有一个派发点——订阅登记了、运行期永远不会被调用，**连缺口行都不产生** | L5 `host/**` + `adapt/client/**` | 判据是「派发行存在」，不是「重载能用」：今天 `grep -rn "fireResourceReload" src/main/java` 为 0，`ClientHooks` 只有 `fireTick`；修好后启动摘要应出现 `resource-reload` 派发行、清单有对应 `APPLIED`，且该行能从 `scripts/load-side-acceptance.sh` 的产物里 grep 到。今天 0 行 = **不可观测**，不是「已生效」 | `scripts/load-side-acceptance.sh` | fixed(f3344ac0b + 真跑 `--run` 出现 `builtin-site target=net.minecraft.class_3304#method_18232(…) state=applied mixin=…ResourceReloadHook`；派发探针 `resource-reload point=CLIENT_RESOURCES dispatched=1 hooks=2 unresolved=1 failures=0 n=1`；摘要 `client-hook resource-reload anchor=net.minecraft.class_3304#method_18232 dispatch=wired dispatches=0`；`grep -rn fireResourceReload src/main/java` = 4) |
| G-32 | **模型渲染部分未承载（三档，2026-12-14 改判）**：模组自带的模型只作为声明被记录、**没有读者**；真正没承载的是三族 **Forge 扩展键**：`render_type` 121 / `minecraft:geometry`（基岩格式）115 / `loader`（obj 等外部几何）106。原列的 `elements`(1235)、`ambientocclusion`(112)、`display`(17)、`overrides`(13) **是分类错**——原版反序列器本来就读它们（见正文），已划掉 | L5 `host/**`；v1.1 含 L4 `inject/**` | 判据是「三族的键被承载」：今天 `CLIENT_UNMAPPED` 分档里这三族命中、且原版 `BlockModel$Deserializer` 的常量池里 `render_type`/`minecraft:geometry`/`format_version` **各 0 命中**（整 jar 7388 个 class）。**掉的是登记项、不是能力**：划掉四档后 `CLIENT_UNMAPPED` 由 2277 降到约 875（按分档相减是 900，差 25 说明分档有重叠，精确值未取到）。**不许靠「解析即抹除计数」让 CR005 归零** | `scripts/load-side-acceptance.sh` | open |
| G-33 | **1.20.1 没有自己的版本表**：`manifest.json` 里 1.20.1/mojmap 只有条目 + `absent`，磁盘上 0 字节 ⇒ 「1.20.1 ↔ 任意版本」的判定中止在「本机没有这份字节」，而症状看起来像「这一版没有表」 | L3 `libs/version-tables/**` + 生成脚本 |  `mapped>0` **且** `class_` 出现次数 `=0`（两条必须同时：方向给反时生成器不报错、静默产出全 identity）。**读数**：`1.20.1-mojmap-fc1c18e0.tsv.gz` sha256 `fc1c18e0…`，`classes=32979 / members=96612 / mapped=7411 / identity=25`，`class_`/`method_`/`field_` 各 0 行；`verify-symbols.py --sample 100 --mutation-check` 对真实客户端 jar 100/100 present、0 absent；另有一条独立路径（翻转 intermediary 表 + 1.20.1 宿主索引 jar）与上表**逐字节相同** | `src/test/java/dev/unimute/preflight/version/FetchedTablesStayOutOfTheShippedDirectoryTest.java`（`VersionTables.load` 按清单校 sha256 与 `classes>0`，缺件或指纹不符即 `TableRejected`） | fixed(ffe5417b1 + 上列读数) |
| G-34 | **gradle 发行件里一份映射表都没有**：读侧 `preflight/host/MappingTables` 从 classpath 的 `META-INF/unimute/maps/` 取表并按同源 `META-INF/unimute-maps.properties` 逐份核 sha256，而写侧此前只存在于 `scripts/loader-dist.sh`（产出 `build/loader-dist/`，不是 `build/libs/*.jar`）。玩家机器上没有 `libs/maps/`，于是那一档恒为 `MappingTables.Absent`，所有投影退化成「没有表」而判定结果照样出表 | `build.gradle`（`generateMapsManifest` + `processResources` + `jar` 检查规则） | `unzip -l build/libs/*.jar` 里 `META-INF/unimute/maps/` 下的 `*.tiny` 条数必须等于清单 `count=`；`unzip -p build/libs/*.jar META-INF/unimute-maps.properties` 每行 sha256 必须等于把同名条目解出来算的 sha256；不一致时 `jar` 的 doLast 直接 fail | `src/test/java/dev/unimute/convert/ShippedMapsManifestAgreementTest.java` | fixed(0b7844e94 + 按同一规则打的 jar：`META-INF/unimute/maps` 下 4 条（3 表 + manifest.json）、清单 `count=3`、三份 sha256 全部 OK，读者侧 `maps-verified=3/3 pinned=present source=classpath`、`MappingLibrary.open ok version=1.20.1`；篡改一份表字节 → 读者抛 `MAPPING_TABLE_SHA_MISMATCH`，清单删一行 → `MAPPING_TABLE_UNPINNED`；`build/libs/*.jar` 本机未取到（本批不跑 gradle），取法见 §十七) |
| G-35 | **垫片「是否覆盖全部需求」的判据生产不用**：`ShimCoverage` 能算出「需求 N 条、覆盖 M 条」，但摘要只印一句 `shim.demand.pending`，缺成员时报表与全绿长得一样 | L5 `host/**` | 判据是**成员级**读数：`shim.coverage covered=P/T` 与逐条 `shim.coverage.missing 类#成员`。故意从 jar 里删一个垫片成员（`Event#getPhase`）后当天必须从 `covered=12/12 state=complete` 变成 `covered=11/12 state=incomplete` 并点名那一行；一个成员都没被点名时必须写 `state=not-collected`，不许当满分 | `src/main/java/dev/unimute/host/ShimDemandReport.java`（`coverageLines`） | fixed(fed7b15bb + 删成员前 `covered=12/12 state=complete`、删后 `covered=11/12 state=incomplete` + `shim.coverage.missing net.minecraftforge.eventbus.api.Event#getPhase()Lnet/minecraftforge/eventbus/api/EventPriority;`) |
| G-36 | **`shim.face` 永远是 `absent`**：`intermediaryIndex` 只并 host / library / artifact，没有垫片源，于是「垫片里确实没有」永远只能说成「我们没看垫片」 | L5 `host/**` | 判据是摘要里的 `shim.face.classes` 非 0 且 `state` 不再是 `absent`；真实件 `touhoulittlemaid-1.5.3-forge` 上改前只有 `shim.demand.pending classes=208 reason=index.has-no-shim-source`，改后 `shim.face.classes=1146 state=present`、`shim.demand classes=204 absent=8 skipped.notShim=4`（absent 208→8）。**不许**把整只 loader jar 当 `IndexSource.shim`：`org/apache/logging/log4j/Level` 与 log4j 库事实不一致会抛 `ConflictingClassException`（已实跑复现） | `src/main/java/dev/unimute/host/ShimDemandReport.java`（`shimIndex`）+ `src/main/java/dev/unimute/preflight/host/ShimFace.java` | fixed(fed7b15bb + 读数同上：`shim.face.classes=1146 state=present`，absent 208→8；**main 上复核（2026-12-20，8f153a3d0…27d49fa99）**：`balm-forge-1.20.1-7.3.44.jar` + `client-intermediary-4c74a547.jar` 印 `shim.source classes=1018 state=present` / `shim.face.classes=1018 state=present` / `shim.demand classes=182 complete=0 partial=171 absent=11`；注入目标注册表也按同一份判据收源：同一件上 `net.minecraftforge.eventbus.api.NoSuchEvent` 的覆盖度改前 `INCOMPLETE`、改后 `COMPLETE`) |
| G-37 | **服务端数据重载监听器仍无派发点**：`ForgeEventFactory#onResourceReload` 是 `AddReloadListenerEvent` 的唯一构造点，全仓 **0 调用**，于是 Forge 模组写给数据包（配方 / 标签 / 语言）的 `PreparableReloadListener` 永远登记不上。客户端那半 2026-12-19 已接上（`host/builtin/ReloadListeners` + `ReloadListenerFanout` + 第一次重载投 `RegisterClientReloadListenersEvent`），服务端走的是另一条重载管线，本期没动 | L5 `host/**` + `net/minecraftforge/**` 垫片 | `grep -rn "onResourceReload" src/main/java src/test/java` 只有定义那一处、产品 0 调用 ⇒ 今天服务端监听器 0 条被登记。补上之后判据与客户端同形：注册一个服务端监听器 → 数据重载后它被调用且管理器查得到模组数据包条目，派发行带 `kind=server`（客户端那行带 `kind=client`，两行不许混成一个数） | `src/main/java/net/minecraftforge/event/ForgeEventFactory.java`（`onResourceReload`） | open |

**读表须知三条**：

1. **G-01 是同一项的两个出口**（`ARG_TRANSFORM_UNIMPLEMENTED` 与 `MIXIN_INJECTOR_UNSUPPORTED`），派活时当一项，不要让这两行各被派一次。
2. **§四「明确不在范围内」不入表**：那是威胁模型声明，不是我们欠着的功能；硬塞进来会把「不在威胁模型内」读成「我们欠着」。
3. **`open` 不等于「没核过」**：2026-12-13 复核了三条疑似过期的叙述，两条按证据转 `fixed`、一条按半笔写实（见文末「复核结果」）。其余 `open` 行本轮没重跑。

## 无入口：11 条没有验证入口的缺口（下一轮派活的来源）

这 11 条今天**没有任何命令能证明它修好了**——它们要么只能由测试构造、要么需要一次真实运行而脚本还没有这一档。**这本身就是还没实现的部分**：一条没有入口的缺口，下一轮既不能判它修没修，也不能判它有没有回归。

| 编号 | 一句话缺口 | 缺什么入口 | 谁去建 |
| --- | --- | --- | --- |
| G-02 | 启动插件阶段看见了但没有阶段可落 | 带 `META-INF/services/…` 的探针 + 启动日志里找 `LAUNCH_PLUGIN_UNSUPPORTED` 的判据 | L6（`scripts/**` 起探针）+ L1（码） |
| G-04 | 成员级视野没覆盖到这个拼写 | 输入必须改判成 `MIXIN_TARGET_*_UNRESOLVED` 的对照用例（今天只有「未覆盖 → 产出该码」那一向） | L3 |
| G-06 | 打包启动里条款表取不到 | 仓库外跑 entry jar 的 harness（今天的用例只证明仓库内取得到表） | L6 + L1 |
| G-10 | `Code` 字节比较缺自写读取器 | 快路径命中计数要能从一次双加载器注入里读出来 | L4 |
| G-11 | 两条注入落在同一 `@At` 的指令级合成 | 一条「前缀 + 后缀不同」的探针模组与合成后行为断言 | L4 |
| G-13 | GapLedger 核对恒等 | 一件「声明数 ≠ 携带数」的模组文件，让 reconcile 真的抛一次 | L2 |
| G-16 | 残留门结局③没分过类 | 一类可达输入（两代表拼接 / 绕过投影 / 表退化）与它被拒的清单 | L5 |
| G-17 | `PLAN_REGISTRATION_ID_TWICE` 生产默认仍不可达（已显式 `not-collected`） | 事实源二选一：运行期读回（`RegistryReadback` 差集）或索引期「注册表字段 → 键」对照表；接上后 `uniqueness.facts=<n> state=collected` 应成为生产常态 | L1 + L5（读回）/ L3（对照表） |
| G-20 | `net.neoforged` 垫片暂不实现 | 测试模组集合扫「被调用方法体里的 `INVOKESTATIC net/neoforged/…`」的作业 | L2（扫）+ L5（建垫片） |
| G-22 | 安装程序没在真实启动器上跑过 | 一台装了官方 / PCL2 / HMCL 的机器与一次真实安装 + 启动 | L6（需要人配合） |

## 复核结果（2026-12-13：把「文档里说的」与「代码里做的」对上）

索引时看到三处叙述与代码可能不符。第二天逐条取证，**能贴原文与读数的才改状态**：

### G-14 → `fixed(cd725b1c6 …)`：`exit=1` 不再被当成拒绝

- 原文：`scripts/sandbox-run.sh` 里 **`refused` 一次都不出现**（`grep -n refused scripts/sandbox-run.sh` 无输出），第 95 行 `. "$HERE/lib/verdict.sh"` 是唯一归因入口；`scripts/lib/verdict.sh` 的 `unimute_verdict()` 按「结果行 > 崩溃 > 退出码」排优先级，`USAGE`（退出码 2）、`DID_NOT_RUN`（无结果行且无崩溃证据）各占一档。引入提交 `cd725b1c6`（2026-12-12，`sandbox: 判决行优先，退出码不再当拒绝`）。
- 读数：三份**退出码都写 1** 的日志喂同一个函数，得到三种结论：

```
refused  exit=1  verdict=REFUSED judgement=refused refusal=MOD_DEFECT/MOD_METADATA_MISSING crash=none run_evidence=0
crashed  exit=1  verdict=CRASHED judgement=none refusal=none crash=main run_evidence=0
notrun   exit=1  verdict=DID_NOT_RUN judgement=none refusal=none crash=none run_evidence=0
```

- 未取证的：整机 `sandbox-run.sh` 一次崩溃启动（本轮没起 MC），所以这一格只到函数级。

### G-12 → `fixed(b68d53a38 + d31ab40c6 …)`：摘要与 Mods 屏读同一份 `LoadReport`

- 原文：`host/HostLauncher.java:1073` `List<String> lines = report.abandonedLines();`，随后 `out.accept("abandoned-section artifacts=" + report.artifacts().size() + " lines=" + lines.size());` 与逐条 `out.accept("abandoned " + line)`；Mods 屏一侧 `host/builtin/LoadOutcomeModel.from(Optional<LoadReport>)` 读的是同一个对象。引入提交 `b68d53a38`（2026-11-30，启动摘要）与 `d31ab40c6`（2026-12-01，模组屏与模组文件详情读同一份报告）。
- 读数：`--tests '*FacadeGapReachesAbandonedSummaryTest*'` → `tests="3" skipped="0" failures="0" errors="0"`（`recordedFacadeGapIsPrintedWithItsCodeSubjectAndAttribution`、`noGapStillPrintsAnExplicitNone`、`unattributedGapSaysUnattributedInsteadOfGuessing`）；另有一份真实沙箱启动日志的摘要行 `abandoned-section artifacts=3 lines=676`（`~/.capy/work/m1/sandbox/out/36-A-boot.log:4971`，2026-12-06 那次启动，**不是本轮重跑**）。
- 未取证的：本轮没有重新起 MC，所以「这一版字节也印」靠的是调用点未变（`b68d53a38` 至今）+ 用例 + 旧日志三样，而不是一次新启动。

### G-01 → 仍是 `open`，但叙述按实情收窄

- 原文：`inject/InjectionEngine.java` 的 `hasRewrite(ArgKind kind)` = `kind != ArgKind.MODIFY_ARGS`——**只有 `@ModifyArgs` 没有改写实现**（缺 `Args` 一族垫片），`@ModifyArg` / `@ModifyConstant` 已经真的写字节。
- 读数：`--tests '*ModifyArgAppliedShapeTest*'` 三条全绿（`rewritingTheFirstOfTwoArgumentsLeavesVerifiableBytes` / `rewritingTheLastOfTwoArgumentsLeavesVerifiableBytes` / `rewritingArgumentsOfAnInstanceTargetLeavesVerifiableBytes`），`BUILD SUCCESSFUL in 2m 29s`。
- 为什么**不**整体转 `fixed`：这一行同时挂着 `MIXIN_INJECTOR_UNSUPPORTED`（MixinExtras 族仍只记缺口），`@ModifyArgs` 也仍在产 `ARG_TRANSFORM_UNIMPLEMENTED`。「改写未实现」这句对这两块仍然成立，只有「参数与常量变换一律未实现」是旧的。

## 一、还没实现的功能（加载器自己没做到的部分）

<a id="g-01"></a>
- **`ARG_TRANSFORM_UNIMPLEMENTED` + `MIXIN_INJECTOR_UNSUPPORTED`（同一项的两个出口，派活当一项）**
  - 缺什么：`@ModifyArg` / `@ModifyArgs` / `@ModifyConstant` 一类的参数与常量变换；MixinExtras 注入族（`WrapOperation` / `ModifyExpressionValue` / `ModifyReturnValue` / `WrapMethod`）。
  - 现状：落点能解析、改写未实现，逐条记清单；MixinExtras 族 v1 只做五版原版注解，遇到即记缺口。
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
  - 现状：归加载器自身未实现项、继续加载。消解条件：索引在该命名空间上完整，转为 `…UNRESOLVED`（模组缺陷）。

<a id="g-06"></a>
- **`CLAUSE_REGISTRY_UNAVAILABLE`**（打包启动里没有仓库根，条款表取不到）
  - 现状：只影响「引用哪条条款」，拒绝记录照旧构造。消解条件：入口 jar 随包带 `contracts/clauses.json`。

<a id="g-29"></a>
- **领域清单缺「权威必须由模组文件提供」这一维**（`contracts/domain-ledgers.json` 的判据缺口，2026-12-19 立）
  - 缺什么：现在的「权威在用」只看**模组文件 modId / 必需依赖**（`DomainLedger#inUse`）。于是「由加载器自己提供」的领域**收不进来**：
    Forge 能量 API（`net/minecraftforge/energy/IEnergyStorage`）是真实在用的第二套能量登记（`Jade`、`balm-forge` 的字节都在引用它），
    但它的 modId 是 `forge`——每一件 Forge 模组文件都 `require` 它，收进清单等于把「装了任意 Forge 模组文件」算成「能量权威在用」，
    正常组合会被拒。**假缺口比真缺口贵**，所以这版先不收。
  - 现状：`contracts/domain-ledgers.json` 里只有 3 个**由模组文件提供**的权威（`team_reborn_energy`、`fabric-api` 的物品/流体 API）。
    今天在 45 个测试模组上**一件都拦不到**（每个领域只有 1 个提供方，`inUse.size() < 2`）——它现在的价值是把「谁是权威」钉成事实表。
  - 消解条件：清单加一维「权威必须由模组文件提供」——`classes` 非空**且能在该模组文件（含嵌套 jar）的字节里查到**才算在用。
    那一维落地之后，再把 Forge 能量 API与其它「加载器自带」的领域收进清单。
  - 怎么验：`DomainLedgerContractTest` 的三条（缺省 `bridgeable=false` / 声明的每个类都在文件字节里 / 两个权威在用出
    `CRITICAL_DEPENDENCY_CONFLICT`）；新增那一维之后补一条「模组文件里查不到的权威不算在用」。

## 二、真实模组集合上的已知缺口

<a id="g-balm-config"></a>
- **经 Balm 自己的配置 API 注册的配置：我们走不到它的继承层**（`solmaid` 实测）｜**未实现**｜码 `MEMBER_PROJECTION_UNAVAILABLE`
  - 归因：**我方没实现的部分**（成员投影的覆盖缺口），不是模组写错。
  - 原文（两条 walk-miss，逐字）：
    ```
    mod-mappings.walk-miss owner=net/blay09/mods/balm/api/module/BalmModule member=registerConfig(Lnet/blay09/mods/balm/api/config/BalmConfig;)V
    mod-mappings.walk-miss owner=net/blay09/mods/balm/api/config/BalmConfig  member=registerConfig(Ljava/lang/Class;)Lnet/blay09/mods/balm/api/config/schema/BalmConfigSchema;
    ```
  - 玩家侧影响一句话：**这个模组的配置不会生效，也不会出现在配置屏**；游戏其余部分正常。
  - 后果链：成员投影解析不到这两条 → `ModConfigLoading` 的 tracker 里没有任何 spec 被登记 → 清单里 `mod-config none` 是**真话**（不是「没有配置」，是「我们没看见」）。
  - 证据行（原文，来自 `~/.capy/work/mc-sandbox/199-gaveup/out/solmaid4.log`）：
    ```
    mod-config none dir=C:\Users\Administrator\.capy\work\mc-sandbox\199-gaveup\run\config detail=这一轮没有模组登记配置文件
    ```
    entry jar sha256 **未取到**（199 的报告里贴过 `8cffff85…`，完整值向它取；取不到就保持「未取到」，不编）。
  - **触发条件（按形态检索）**：模组**不直接实现 Forge/NeoForge 的 `IConfigSpec`，而是经第三方库（Balm 一族）自己的配置 API 注册**。以后见到 `balm`、`registerConfig(BalmConfig)` 这类形态，先按本条判断，别重新派活。
  - 消解条件：成员投影要能顺着第三方库的继承层走到 `BalmModule#registerConfig` 的两个重载；落地后本条从「未实现」改为 `fixed(<sha>)` 并附一条正例（`solmaid` 的配置进 tracker）。


<a id="g-07"></a>
- **Forge 模组文件的 SRG 成员命名空间**：`touhoulittlemaid-1.5.3-forge` 一件 10 条缺口，其中 9 条是
  SRG 名称没投影到选择器上（`MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN` 一族）。其余 44 件在**转换阶段**没有记录到缺口——这条只覆盖转换，不含注入与装载：同一批 45 件的装载阶段（run `50597380559` / head `19c9b230`，2026-12-20）是全生效 0 件、进入运行期但带未生效明细 30 件、装配阶段被拒 15 件；更早一版（run `49143079832` / head `31c846af9`，2026-12-14）是 1 / 28 / 16，两版测试模组清单与 `loader-dist` 都不同，不许相减。两种判定、两个数都不许当成一个。
  消解条件：把 SRG→intermediary 的成员级映射套到选择器与 `@Shadow` 成员上。
<a id="g-08"></a>
- **mojmap 类覆盖 7436 → 7411**：真实客户端 jar 上有 25 个类没被 mojmap 覆盖（`RealHostIndexTest` 正面判据）。
  在这 25 个类名被贴出并查明之前，任何「这个类不存在」的结论都要打折扣。消解条件：这 25 个类各自
  有类事实 + 成员表 + 索引键三样证据。

<a id="g-09"></a>
### P5 命名空间：已修（2026-12-12）

**P5 命名空间：已修（合入 head `ea9e61d2b`，PR #480；判定结果对 lithium / krypton / sodium 三件各跑一次，`renamed=0` 三件全中，`MEMBER_RENAMED` 与引用陈旧拒绝均 0 行）。** 修法：`@Shadow`/`@Overwrite`/`@Accessor`/`@Invoker` 记为宿主已有成员的重述、不计新增；事实按 `unit|owner#name+desc` 去重；裁定粒度改为单元且名字已带 `$` 不再套前缀；`preflight` 只裁定一次；存盘只增不删。

补充事实（测量口径）：`@Shadow` 被计入「新增成员」的原因是 `LoaderPipeline#collectMemberAdditions` 只跳过
`<init>` 与 `lambda$`；同一 `(unit, owner, member, kind)` 会按 `config × mixin × member × target` 重复登记；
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

这些不影响判定结果，但会让「听起来有据」变成「其实没人看」：

<a id="g-12"></a>
- `LoadReport.abandonedLines()` / `CapabilityGap#carryReport` 模型建好，只有测试在调；
  启动摘要与 Mods 屏要读同一份对象。
<a id="g-13"></a>
- `convert/GapLedger:343` 的 `reconcile` 把声明总数写成 `carried + gaps.size()`，
  那条「差值 ≠ 0 就抛」的不变量因此恒等于 0——**核对从上线起没生效过**，
  在此之前报表里的缺口数只当「代码算出来的值」，不当核对过的数。
<a id="g-14"></a>
- `scripts/sandbox-run.sh:160` 把 `exit=1` 直接记 `refused`、不看结果行 → 崩溃与拒绝同形。
  在这条修好之前，批量跑出来的「全部被拒」都要先怀疑脚本。
<a id="g-15"></a>
- **五档装载顺序的第 1 档（机制修改）在生产路径上曾恒为假阴性**（`host/LoadOrder`，PR #424 落地），
  **`d8debdc55` 起已接上真证据**：`registersIntoVanillaRegistry` / `overridesVanillaData` 不再恒答
  `Signal.UNKNOWN`，而是由 `host/LoadOrderFacts` 用**转换时读到的那份模组文件**回答——
  ① 注册点：`RegistrySiteScanner` 那张唯一规则表逐容器扫类字节，`matched>0` → `PRESENT`；
  `matched==0 且 unmatched>0` → `UNKNOWN`（认不出形态是我们判据不够）；没有类字节可扫 → `UNKNOWN`；
  只有「扫过且一条都没中」才是 `ABSENT`。② `data/minecraft/**`：按条目名前缀判，有容器读不开时答 `UNKNOWN`。
  计划期事实在 `LoaderPipeline#planFactsOf` 取一次（文件字节就在手上），排序期由
  `loadOrderEvidence` 消费，不重读模组文件。
- **读数（`d8debdc55`，本机 `javac` + 探针真跑）**：
  `load-order tier=1 机制修改 artifact=probe-registers.jar mod=b1bprobe —— 注册进原版注册表`
  与 `load-order tier1 artifacts=1 yes=1 no=0 unknown=0 registry-sites=1 unmatched=0 not-scanned=0 unreadable=0`；
  同目录的对照件（无注册站点、无 data 覆盖）是 `tier=3` + `yes=0 no=1`。
  逐件用例 `LoadOrderTierOneFactsTest` 4 条绿。
- **仍然留着的边界**：`data/minecraft/**` 之外的资源撞名（`assets/<ns>/…` 与别的模组的同名资源）
  不在这一档判，它要跨模组文件比对，属于另一条线；这一档只回答「自己带没带原版数据覆盖」。
  摘要里的 `unknown=<n>` 是这条缺口的唯一告警：**`unknown` 恒等于件数就说明证据源又断了**。

<a id="g-16"></a>
### 模组字节残留门的结局③（A1 / UNIM-154）：判定路径今天还没分过类

`host/ModByteResidueGate` 的「表里明明有映射、输出里却仍是原名 → `WRITTEN_BYTECODE_INVALID` 拒绝」这一档，
**目前在真实输入上一次都没分过类**。按「每加一条判定路径必须回答它在哪一次真实输入上分过类」这条口径，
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
4. **消解条件**：上面第 2 条里任一类真实输入被它拒过一次（附那次输入的模组文件与 sha），这一条即从「纸上的分支」
   变成真实防线，届时从本页删除。

<a id="g-17"></a>
### 计划期唯一性：注册 id 那一档生产默认仍未判过，但已不再是静默通过（A3 / UNIM-162）

`PLAN_REGISTRATION_ID_TWICE`（`plan/PlanUniqueness`，归 `LOADER_DEFECT`）**在生产默认路径上仍不产出**，
因为它的输入（`registryKey` + `namespace:path`）在计划期解不出来。`fbe988081` 起这一档**不再假装判过**：
清单第一行固定是 `uniqueness.facts=<n> state=collected|not-collected units=… sites=… reason=…`，
空事实表只能落 `not-collected`，而且「空表 + 没理由」在构造期就被拒掉。

1. **为什么还是解不出来**：注册表实例在类文件里只是一个字段引用（`class_7923#field_…`），
   「字段名 → 注册表键」的对照不在计划期（运行期由 `RegistryBridge` 反射取 `getKey()`）；
   `namespace:path` 又多由模组在运行期拼接。缺其中任何一半都不许猜——猜出来的 `slot()` 会把两个
   不同注册表的同名 id 判成冲突，那是**误杀正常模组文件**，比漏判贵得多。
2. **已经能证明的两件事（`fbe988081`，探针真跑）**：
   ① 事实源接上时，同一模组文件两个单元声称 `minecraft:block#b1bprobe:ruby` →
   `LOADER_DEFECT/PLAN_REGISTRATION_ID_TWICE clause=CLS-004`，同一次清单 `uniqueness.facts=2 state=collected`；
   ② 同一探针在事实源未接（生产默认）时不拒，清单 `uniqueness.facts=0 state=not-collected units=2 sites=1`——
   「没判过」是可读的读数，不再是零行。
   `SAME_BYTES` 那一档不受影响，它一直用的是这次读到的类条目字节。
   用例：`RegistrationFactsOnProductPathTest`（3 条）、`PlanUniquenessFactStateTest`（4 条）全绿。
3. **已选定并落地的路（2026-12-20）**：走「运行期读回」，不走「索引期对照表」——后者只能补注册表那一半，
   `namespace:path` 仍缺，半个键拼出的 `slot()` 会把两张表里的同名 id 判成冲突（误杀）。落地形态：
   `RegistryBridge#claims()` 在 `landOne` 这个卡口先记声称（谁、哪张表、哪个 id、来处），
   `host/RegistrationUniqueness` 把声称与 `RegistryReadback` 差集合成一张事实表（绕过桥的注册按命名空间
   推定归属，逐条标出来），`HostRunner#landNow` 在入口点之后判一次，`uniqueness.facts=<n> state=collected`
   与逐格清单、重名一起印进启动摘要。重名的码用 `REGISTRY_DUPLICATE`（`MOD_CONFLICT`，带两个来源与完整 id），
   不用 `PLAN_REGISTRATION_ID_TWICE`——那一枚的含义是「计划期没把两份声明合成一份」，归 `LOADER_DEFECT`，
   写上去等于替模组背锅。下面这段是当时写的候选说明，保留作为决策记录。
4. **当时的候选说明**：把真正的注册事实源接进 `LoaderPipeline#useRegistrationFactSource`（包私有，
   与生产装配同包），二选一——
   ① **运行期读回**：入口点执行前后各拍一张注册表快照取差集（`RegistryReadback`），把
   `(unitId, registryKey, identifier)` 交回来；代价是这一档从计划期挪到「入口点执行之后」；
   ② **索引期对照表**：「注册表字段 → 注册表键」（`class_7923#field_…` → `minecraft:item` 这类）落进宿主索引，
   让静态扫描能把 `slot()` 拼全。
   接上之后，`uniqueness.facts=<n> state=collected` 会成为生产常态，`PLAN_REGISTRATION_ID_TWICE` 才第一次
   在真实模组文件上是防线；在那之前，这一页的这条不许被读成「已覆盖」。

<a id="g-18"></a>
### 1.20.1 的 Forge 系身份分不清 Forge 与 NeoForge（UNIM-160 调查，2026-12-12）

1. **事实（逐字段原文见 `docs/real-mod-corpus.md` 同名小节）**：1.20.1 的 NeoForge（47.x）是 Forge 47.x 的分叉，
   两者共用 `META-INF/mods.toml`、共用 `net.minecraftforge` 包名、依赖里写的都是 `modId="forge"`。
   三条候选判据全部落空：
   - 依赖 modId 是 `neoforge`：**45 个测试模组 + 候选件 0 命中**（连 geckolib 的 neoforge 构建也写 `forge`）；
   - `loaderVersion` 区间：geckolib 的 neoforge 与 forge 构建都是 `"[47,)"`，其余件取 `*`/`[28,)`/`[32,)`/`[41,)`/`[46,)`/`[47,)`，与格式无关；
   - `net/neoforged/**`：**条目 0 个、常量池引用 0 个类**（45 个测试模组 + 候选件 46 个模组文件全扫）。
   唯一区分物是分发渠道标签（Modrinth/CurseForge、文件名里的 `neoforge`），属站外元数据，不能当字节证据。
2. **后果（为什么算我们没做到）**：唯一主导原则要求「加载器身份查询由我们按模组来源格式作答」。今天一件真实 NeoForge 1.20.1
   模组文件会被判成 `forge`（`LoaderClaims.select` → `format=forge by=evidence(E3)`），而**模组文件里确实没有任何字节能推翻这个判定**。
   危险不在于这个判定错，而在于它是**静默的**：如果将来某件真 NeoForge 件在运行期问 `isNeoForge()`，
   我们会答 false 而日志里没有任何痕迹说明「这条身份是推定的」。
3. **身份答复取法（本次结论，待实现）**：
   - `isForge()` → **true**；`isNeoForge()` → **false**，并在启动摘要里留一行
     「身份推定 family=forge-line（依据：描述符 mods.toml + 依赖 modId=forge；1.20.1 无 net.neoforged 判据）」。
   - **不答「两位都 true」**：1.20.1 的 NeoForge 件里没有一个类引用 `net.neoforged`（46 个模组文件实测），
     答 true 只会把模组推进一条我们没实现的 API 范围，而且那正是模组会按它分支的地方。
   - 判据留给将来：若某件 1.20.1 模组文件**真的**引用了 `net/neoforged/**` 或声明 `modId="neoforge"`，那它超出本行；
     按还没实现的功能登记为未实现（我们的垫片没有 `net.neoforged` 这一族类），不靠猜身份掩盖。
4. **消解条件**：`主` 在 `failure/CapabilityGapCodes` 登记一个「Forge 系身份不可分辨」的码（本包只做调查，
   不新增码、不改 `convert/**`/`adapt/**`）；随后 `LoaderClaims` 的判定结果带上「推定」标记，身份垫片按第 3 条作答，
   并由一条用例钉住「同一模组文件的 `select` 结果与身份答复一致」。

<a id="g-19"></a>
### Access Widener 完全没有应用路径（2026-12-12 立项为 P0）

1. **事实（三处静态证据）**：`preflight/host/AccessWidenerView#of(...)` 在 `src/main/java` **一次都没被调用**——
   `JarInjectionTargetRegistry` 的十个构造点全部传 `AccessWidenerView.empty()`（`:282/292/760/853/874/907/980/997/1014`）；
   `UmIr.Identity#accessWideners()` 在**产品侧零读者**（只有 `UmIrFieldSlotsTest`、`RegistryAccessVerdictTest` 读）；
   于是 `JarInjectionTargetRegistry#accessOf`（`:660-664`）→ `HostMemberAccess#decide`（`:91`）里 `widenedMember(...)`
   恒为 false，`AccessVerdict.WIDENED` 这一档**从未产出过**。另外 `convert/AccessWidenerFile#modifierOf`（`:172-179`）
   只认 `accessible|extendable|mutable`，测试模组集合里 828 条 `transitive-*`（`transitive-accessible` 811 /
   `transitive-extendable` 15 / `transitive-mutable` 2）走 `:94-99` 被记成 `ACCESS_WIDENER_UNSUPPORTED`。
2. **后果**：模组的 access widener **今天全被忽略**——普通 `accessible` 与 `transitive-*` 一样不生效，区别只是后者
   被记成「未实现」。真实后果是**后置崩溃**：模组靠 AW 才拿得到的私有/包私有成员，会在第一次链接时以
   `IllegalAccessError` / `NoSuchMethodError` 炸在运行期，栈指向模组，而我们交付的观感是「装上了、一碰就崩」。
   **教训（必须留档）：还没实现的功能挂在清单上会掩盖后置崩溃。** 828 条缺口让报表看起来只是「transitive 解析没做」，
   而事实是整条通路没有应用点——清单按码聚合只能回答「我们没做到哪一步」，回答不了「这个能力有没有接线」。
   以后凡是「解析成功但没人消费」的码，一律按后置崩溃候选处理。
3. **消解条件**：建「AW 应用路径」工作包（设计见存档里的 `wp7-access-widener-design.md`）：
   ① 跟 Forge AT 一样在**定义期**（`HostClassLoader:895`）与编译视图（`CompileView:329-330`）应用放宽，
   让普通三类修饰符真正生效；② `transitive-*` 解析成基础修饰符 + 传递维（IR 维度随应用路径一起提 amendment，
   **没有消费者之前不进 `schema/`**）；③ 两类都生效后再谈按依赖方传递。落地判据 = 一件真实依赖 AW 的模组文件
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
   真实件读数（1.20.1 宿主索引 jar + 测试模组集合里的真 AW 文件，同一批目标两组对照）：`lithium` 对照组 widened=0 /
   交出声明 12；`architectury` 0 / 128。**仍未做的一半**：这一档的计数还没并进启动摘要的
   `access-widener declared/applied/missed` 那一行——打印点在 L5 `host/**`；本笔一度加了 `accessAudit()`，被隐藏错误审计
   判成新 HIGH `[test-only]`（产品里没人读它），已按检查规则口径收掉，等 L5 接线时一起打印。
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
   45 个测试模组里对 `net/neoforged` 的引用只有 2 件，且都是**点号反射串**
   （`BadOptimizations` 的 `net.neoforged.fml.ModList` + `Class.forName`、`ModernFix`），
   没有一处是对上游身份 API 的**真实可达调用**；建一个没人调用的垫片只会扩大垫片覆盖范围与审计。
2. **触发条件（建它的唯一理由）**：测试模组集合里出现对 `net.neoforged` 身份查询的**真实可达调用**
   （例如 `INVOKESTATIC net/neoforged/fml/Platform.isNeoForge()Z` 出现在被调用的方法体里，
   而不是只在常量池/反射字符串里）。届时：先由 L5 补垫片、再由本笔的
   `adapt/identity/ForgeLineIdentity` 作答（`isForge()=true` / `isNeoForge()=false`）。
3. **判据怎么量**：`convert/NeoForgeIdentityReferences` 按引用计（含点号反射串），
   `ForgeLineGap` 只在「Forge 线装载 且 有引用」时给那一件记 `LOADER_FAMILY_AMBIGUOUS`。
   本条的「可达」与「按引用」是两个刻度，报数时不许混：引用数 ≥ 可达数。

<a id="g-21"></a>
## 六、`LOADER_FAMILY_AMBIGUOUS` 的归档口径（2026-12-12 记）

它是**能力未实现项（我方）**：`CapabilityGapCodes.Code` 里的缺口码，落「我方没实现的部分」那一栏——
**不是** `MOD_CONFLICT`、**不是** `MOD_DEFECT`。报表与核对时它进缺口计数，不进通过率分子；
命中它的模组文件判 `PARTIALLY_EFFECTIVE`（进了运行期、带缺口继续加载），不是 `REFUSED`。

<a id="g-22"></a>
## 七、安装程序未在真实启动器上端到端验证（2026-12-12 记）

**事实**：`dev/unimute/install/**` 的全部判据都在 `@TempDir` 里造的假实例上（官方 / PCL2 / HMCL 三套目录形态），
**没有**任何一次「在真实启动器里装一次、在它里面选到 `1.20.1-unimute` 并启动成功」的实测。
另外「目录只读」那条拒绝的反向用例在类 Unix 用权限位、在 Windows 用 ACL 拒绝写（`AclFileAttributeView`）各跑一次，
判据本身（真写临时文件再删）与上游 Fabric / Forge / NeoForge 安装器同类。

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
所以这一笔由 `主` 的 `freezeContract` 登记：链条目 seq 267 记 **移除 1 / 新增 0 / 变更 0**，
删除声明见 `records/round19/removal-1905.json`（原始 sha256 `a08cbf749d77fcbdd5fa4f48a8fe88219efe63dd97665188b76c95e3567b9122`）。
**触发条件（重新造形状知识的唯一理由）**：出现一条**运行期**消费者需求——
例如宿主注册链路要在不执行字节码的前提下判定「这条注册语句产出的 intent 是什么」，
且该判定要有产品侧的调用点与用例；届时补齐 `intent` 记录 + 识别器 + 档案，并在同一次交付里给出消费点。
<a id="g-24"></a>
## 九、返回值强转（`coerceReturnType`）——已消解（2026-12-12 记，2026-12-19 修）

<a id="g-24"></a>
**当初的事实**：`org/spongepowered/asm/mixin/injection/code/Injector.InjectorData` 里 `coerceReturnType` /
`captureTargetArgs` 两个字段**没有任何读者**。上游的读者是注入器的字节码生成（处理器返回值按
`coerceReturnType` 强转、按 `captureTargetArgs` 截取实参），那部分在我们仓里归注入引擎 `inject/**`，
于是「声明了宽/窄返回的处理器」在引擎里要么被整条拒掉（模组丢功能），要么在某个入口漏过判据后留下缺
`I2L` 的坏字节码——注入期不报、加载期不报，跑到那一段才炸。

**修法（`861f42e0d`）**：判据收敛成一份 `dev.unimute.inject.injectAt.ReturnConversion#between`，
按 JVM 规则给指令，四个调用点都走它（`RedirectTransform` 的 INVOKE 与 FIELD 两条、`ArgTransform` 的
`@ModifyArg`/`@ModifyVariable`、`ConstantTransform` 的 `@ModifyConstant`）：

| 两端 | 写出去的指令 |
| --- | --- |
| 同型 | 不写（连 `CHECKCAST` 都不写） |
| `Z`/`B`/`C`/`S`/`I` 之间 | 不写（栈上都是 `int`） |
| 数值宽度差 | `I2L` / `L2I` / `I2F` / `F2D` / `D2I` 等按两端排序查表 |
| 引用窄化（落点是声明类型的子类型） | `CHECKCAST` 到落点类型，宽度由 `TypeAssignability` 回答；`NO` 归模组、`UNKNOWN` 归我方 |
| 引用宽化（处理器声明子类型） | 不写（JVM 直接接受） |
| 基本类型 → 包装类 | `Integer.valueOf` 一类 |
| 包装类 → 基本类型 | `Integer.intValue` 一类（`Object` 起拆箱要先 `CHECKCAST`） |

引用方向的宽松转换**仍以 `@Coerce` 为前提**（上游语义不放开）；`void` 任一侧、没有转换方向的两端，
照旧带码拒绝，且 `HANDLER_COERCION_UNSUPPORTED`（我方没实现的部分）与各变换器的模组缺陷码分开。

**读数（2026-12-19，`861f42e0d`）**：

1. `--tests '*ReturnCoercionTest*'` **12/12 绿**（本机 javac 编译 + JUnit launcher 直跑，不跑 gradle）：
   同型不动、宽化 `I2J`、窄化 `L2I`、引用 `CHECKCAST`、子类型不强转、装箱、拆箱、不可转归模组缺陷、
   `@ModifyArg` 宽化，另加一条**真实装载执行**（`int` 处理器返回 7，宿主 `read()J` 读回 `7L`）。
2. 反编译证伪（探针：`@Redirect` 处理器 `()I` 替 `()J` 调用）：

   ```
   $ javap -c -p probe-out/fixed/bench/Host.class
   public class bench.Host {
     public static long read();
       Code:
          0: invokestatic  #12                 // Method bench/Handler.current:()I
          3: i2l
          4: lreturn
   }
   ```

   同一探针在基线 `fbe317f1e` 上是 `REJECTED 1 / REDIRECT_HANDLER_DESCRIPTOR_MISMATCH`——连字节码都不产出。
3. `dev.unimute.inject` 相关用例（redirect / arg / injectAt / 引擎 / @ModifyConstant 共 19 类）**108/108 绿**。
4. `bash tools/audit/run.sh` 退出码 **0**（相对基线无新增 HIGH），HIGH 122。

**仍留着的边界（不是本轮修的）**：`captureTargetArgs` 这一位仍没有读者——实参捕获走的是
`RedirectTransform#resolveCaptures` 按「被替换指令那几位 + 目标方法形参按顺序」重算的那份，
不走上游那个字段；两者语义一致，但字段本身仍是声明数据，不冒充行为。


<a id="g-25"></a>
## 九、形状档案删除后的反向检查（#470，L-9）

§八 删掉了包与三份 `semantic/shape/*.json`。删掉之后需要一个**反向检查**，否则它们将来可能被重新打进发行件而没人发现：

**判据**：发行件里 `semantic/shape` 条目数必须为 0。
**输入**：打包后的 dist 路径（`<dist.jar>`），不是源码树——单测看不见打包结果。
**命令**：`bash scripts/check-dist-has-no-shape-assets.sh <dist.jar>`；缺产物时退出码 2（「没跑起来」不算通过），有条目时逐条打印并退出 1。
**这条不等于「已覆盖」**：它只证明「这次打出来的包没带形状档案」，不证明任何运行期能力存在。

<a id="g-26"></a>
## 九、当前运行形态下不可达的判定结果分支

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

- `gaps` 73→211 与判定结果 `REFUSED_OURS`→`PLAN_PARTIAL` 是两件事：前者是**暴露**，后者是**从「整件不可用」变成「可用但有未实现项」**；
- 这 121 条是本笔暴露的既有假缺口，不是本笔引入。

**样本（贴齐三样）**：目标 `net.minecraft.class_4599#put`；映射表 `mojmap-intermediary-a577a487.tiny` 里
`m (Lit/unimi/dsi/fastutil/objects/Object2ObjectLinkedOpenHashMap;Lnet/minecraft/client/renderer/RenderType;)V put method_23798`；
宿主类事实里 `method_23798(...)` 就声明在 `class_4599` 上——**成员存在，是我们没把 mojmap 名字翻过去**，归我方没实现的部分。

**试过但不够**：名称表「两个方向都查」（`nameOnlyToMojmap` ∪ `nameOnlyToIntermediary`）只消掉 5 条（211→206）。

**设计前提**：需要一张 **owner 级「名字 ↔ 描述符」双向表**（同一 owner 下 mojmap 名与 intermediary 名按
「名字 + 描述符」配对，而不是只按名字），才能在不放宽判据的前提下把裸名与带描述符两种写法都翻过去；
只按名字配对会在同一 owner 有多条同名重载时选错落点。

**证伪形态**：`modernfix` 单跑 `MIXIN_TARGET_MEMBER_UNRESOLVED` 归零，且 32 件前后表没有任何一件上涨。

<a id="g-28"></a>
## 十一、Forge 追加成员：宿主能力范围缺口，不许记成「模组写错成员」

G-27 那一族修完之后（modernfix 的成员级 121 → 8），剩下这 8 条**不是查表问题**，是**宿主能力范围**问题：

- 调试打印给出的 owner 全是 Forge 补丁类：`net.minecraftforge.registries.NamespacedWrapper#freeze`、
  `net.minecraftforge.resource.PathPackResources#getNamespaces` / `#getRootResource` / `#listResources`、
  `getCapability`（`net.minecraft.class_1309` 上的 Forge 能力方法）、`flywheel$injectForRender`；
- 这些成员**只存在于 Forge 打补丁的 1.20.1 客户端**里，我们的宿主是原版客户端 + 垫片，
  `mojmap-intermediary-*.tiny` 也不覆盖 Forge 追加成员——所以「翻不过去」与「宿主里没有」是同一件事；
- 它们的形态与「模组写错成员」在报表上**一模一样**（都是 `MIXIN_TARGET_MEMBER_UNRESOLVED`），
  而这是本项目反复踩的那条线：**把我们的未实现项记到模组头上**。

**归因要求**：这一族必须记为「宿主能力范围缺口（我方没实现的部分）」，计入缺口桶、计入 `PARTIAL`，
**不许**以 `MIXIN_TARGET_MEMBER_UNRESOLVED` 的形态出现在模组文件的记录里。

**裁决口径（暂定）**：owner 是 `net/minecraftforge/**`、`net/neoforged/**`、`net/fabricmc/**` 这类
**上游加载器/API 包前缀**，或成员名在映射表里查不到任何对照且 owner 属于 Forge 补丁阶段时，归我方没实现的部分。
**新增拒绝码或新分桶要先报主导者**——本文件此条只登记缺口形态与归因口径，不改码表。

**证伪形态**：`modernfix` 单跑，这 8 条不再以 `MIXIN_TARGET_MEMBER_UNRESOLVED` 出现（换成我方没实现的部分码或改判），
其余件的缺口数与判定结果不变。

**跑法条件**：本条的 `542`（32 件合计 gaps）是**未传 `--version-json`** 的跑法所得，与补参后的读数不可直接比较；
补参会改变 `coverage` 那一格，进而改变「类没解析到」这一档的降级路径。

<a id="g-29"></a>
## 十二、MixinExtras 注入族：13 件命中、带码拒绝 11 + 依赖先拒 2、静默放过 0

**口径限制（先读这段，否则数字会被读错）**

- 只扫测试模组集合 jar 的**顶层 `.class`**、按描述符计数：**顶层 86 次**；嵌套 `META-INF/jars/*.jar` 内另有约 **38 次**
  （整包扫描 124 次），那部分记 **未取到**，不是不存在；
- **「目标方法」列取不到**：描述符扫描不给注解元素的 `method=` 原文；要那一列得走 `MixinClassReader` 的解析，属另一件事。

| 模组文件 | 命中注解（顶层次数） | 处置 | 证据 |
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
`Lcom/llamalad7/mixinextras/`）——声明只要进到转换阶段就一定有码。

**注入阶段那半**：此前 `inject/InjectionPlanParser#isInjectionDeclaration` 只放行
`org/spongepowered/asm/mixin/injection/**` 与 `gen/`，MixinExtras 注解在分派循环里被**静默 `continue`**
（既无计划也无拒绝）。`#628` 已修：`injector/` 与 `sugar/` 两个命名空间都纳入、落到既有带码分支，
拒绝理由对 MixinExtras 用全限定名。**正向证据仍未取到**——`LoaderMain --run` 路径 `classes=0`，注入阶段不可观测；
并入发布检查那次启动（见存档里的 `release-gate-launch-checklist.md` 第 2 项）。**本条状态是 `open`，正向待并入启动。**

<a id="g-30"></a>
## 十三、SRG refmap 的表输入：翻译层已在，缺的是表

`mixinConfig.refmap-srg` 这一族在 45 件上命中 **18 件 / 210 行**，主因不是「我们没写翻译」，而是**表没接到**：

- 翻译层已实现：`convert/FabricConverter.java:1585-1601`（Forge / NeoForge 同形）里 `SrgMapping.shared()` →
  `RefMap.parse(..., srgMapping, profile)` → `activeRefMap.unprojectedSrg()`，**逐条**投影，投不出来的才登记；
- `SrgMapping.shared()` 的表来源按序：`-Dunimute.srgMapping` → 环境变量 `UNIMUTE_SRG_MAPPING` →
  仓库 `libs/srg_to_official_1.20.1.tsrg` → Forge gradle 缓存（`convert/SrgMapping.java:167-169`）；
- 验收实测：**三条都没命中**——`scripts/**` 里没有任何地方设 `-D` 或该环境变量（`grep -rn "srgMapping\|SRG_MAPPING" scripts/` 零命中），
  仓库里也没有 `libs/*.tsrg`；日志打的是 `srg-mapping maps-source=classpath`，即退到了两表合成链。
- CI **已经在下载** MCP 配置：`scripts/mojang-inputs.tsv:55` 按 sha256 pin 了
  `mcp_config-1.20.1.zip`（`a5bca7ed…`）并派生出 `libs/version-tables/1.20.1-srg-c9dfed11.tsv.gz`——
  但那张派生表的路径/形态都不是 `SrgMapping` 认的那一个，**「已在下载」不等于「已接上」**。

**以后怎么做（可执行短句，不用重新追一遍）**

1. 在 CI 里从**已 pin 的** `mcp_config-1.20.1.zip` 解出 `config/joined.tsrg`（pin 与 sha 现成，别新增外部下载）；
2. 用 `-Dunimute.srgMapping=<解出的 joined.tsrg 路径>` 启动验收（不必进仓，8.7 MiB）；
3. **生效判据**：日志里 `srg-mapping maps-source` 从 `classpath` 变 `tsrg`。

**收益口径**：减行、不翻转判定结果——18 件里只有 `Jade-1.20.1-Forge-11.13.3` 的码集只有这一枚（可能变干净），
其余 17 件同时带 `MIXIN_INJECTOR_UNSUPPORTED` / `MIXIN_PLUGIN_UNSUPPORTED` / `MIXIN_REQUIRE_COUNT_UNSUPPORTED` /
`MIXIN_TARGET_WILDCARD_UNSUPPORTED` / `EVENT_UNMAPPED` / `METADATA_KEY_UNSUPPORTED` 等，喂对表只会降行数。

**未验证**：派生表 `1.20.1-srg-c9dfed11.tsv.gz` 会不会被 `SrgMapping.parseOrFail` 接受——本机没有该文件，不凭格式猜。

<a id="g-31"></a>
## 十四、`RESOURCE_RELOAD` / `CLIENT_RESOURCES`：绑上了，但没有任何派发出口（2026-12-14 登记）

**事实（只读核，三处静态证据）**：

1. 枚举里有一条：`adapt/client/ClientHook.java:18` `RESOURCE_RELOAD(...)`，别名 `CLIENT_RESOURCES`（`:21`）。
2. 扫描器会把它绑进去：`host/ClientHookScanner.java:168` `emit(ClientHook.RESOURCE_RELOAD, "CLIENT_RESOURCES", …)`；绑定路径是 `adapt/client/ClientBinder.java:49 bind(...)` → `:79 hooks.bind(modId, hook, point, listener)`。
3. **没有派发出口**：`host/ClientHooks.java` 只有 `fireTick`（`:147`），全仓 grep 不到 `fireResourceReload` 一类方法，`HostBridge` 也没有资源钩子。`net/fabricmc/fabric/api/resource/ResourceManagerHelper.java:42` 的 javadoc 自己写着「扫描与运行期调用是两件事」——这句话正是本条要登记的形态。

**形态**：与 Fabric 事件那次同族——**注册了、永远不调用、连缺口行都不产生**。玩家看到的是「订阅了资源重载，重载发生时什么也没发生」，日志里一个字都没有。

**不是「未实现资源重载」**：重载本身是原版行为，缺的是**我们这边把绑定交出去的那一步**（派发点）。写成「未实现资源重载」会让下一个人去重写原版逻辑。

**消解条件**：在原版资源重载路径上接一个派发点（与 `ClientTickDispatch` 同形态：宿主侧 fire、启动摘要打一行、清单记 `APPLIED`），并配一条正例：一条真实或构造的注册在重载后确实被调用。落地判据 = 一次带 `run id + head` 的 `resource-reload` 派发行。

<a id="g-32"></a>
## 十五、模型渲染部分未承载（2026-12-14 改判：七档 → 三档）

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

1. **这不是能力变化**：划掉的四档是**我们的分类错**（原版会解析它们、模组 jar 已作为资源包挂上），不是我们新获得了能力。`CLIENT_UNMAPPED` 会从 **2277 降到约 875**（按分档相减为 900，两者差 25 说明分档有重叠，精确值未取到）——**掉的是分类错，不是修好了渲染部分**。
2. **表现口径**：原版反序列器**遇未知键不报错、只当普通模型画**（用它能读到的 `parent` / `textures`）。所以我们缺的那三族表现是**几何缺失或画错，不是加载失败**。
3. **v1.1 的范围是「给 Forge 扩展键补承载」**（三档），不再是「写转换器」。

**真正没承载的三档（`CLIENT_UNMAPPED` 2277 行里；不许合并成一个「渲染部分」总数）**：

| 分档 | 行数 | 含义 |
| --- | --- | --- |
| `render_type` | 121 | Forge 的渲染层/类型键 |
| `minecraft:geometry` | 115 | 基岩版几何格式（另一种模型格式） |
| `loader` | 106 | obj 等外部几何加载器 |

出处：2277 行见存档里的 `load-face-distribution.md` §8（artifact `16690841738` / run `49143079832` / head `31c846af9`）；逐档明细未随产物落盘，记「未取到逐档原文」。

**划掉的四档（分类错，别再统计）**：`elements` 1235 / `ambientocclusion` 112 / `display` 17 / `overrides` 13。

**2026-12-14 更正（登记纠正，不是放宽）**：上面那张分档表里 **`elements` 1235 / `display` 17 / `overrides` 13 / `ambientocclusion` 112** 四档是**我们记错了**，不是还没实现的功能——原版 `BlockModel$Deserializer` 自己读这四个键（客户端 jar 里只有 1 个类命中 `ambientocclusion`，同处还读 `elements`/`textures`/`parent`/`overrides`/`gui_light`），模组 jar 也由 `PackRepositoryHook` 挂成资源包；把它们记成「我们承载不了」等于替原版重造已存在的功能。判据据此改成「**原版能反序列化的键集**」，真正的缺口只剩三族：

- `render_type`（渲染分层，原版客户端 jar 里 **0 命中**，实现它的是 Forge/NeoForge 模型加载器）；
- `minecraft:geometry`（基岩几何）；
- `loader`（obj 等外部几何）。

**`render_type` 不许顺手收下**：真实模组集合里有 **337** 个模型只带 `parent`+`textures`+`render_type`，收下就把它们从「未承载」报成「已承载」而客户端仍按默认 RenderType 画——那是假绿。分档表里 `render_type` 121 行与 `loader` 106 行仍是还没实现的部分。

**扫描的判据边界（不是缺口）**：我们只把 **`blockstates` 引用 ∪ `models/item` 入口的引用闭包**（再顺 `parent` 链）算作「被引用」，闭包外的模型**不进缺口、也不进已承载**，只按 `model-unreferenced=N` 计数（该数已进启动摘要）。因此**运行期按名取模的模型**（代码里 `new ModelResourceLocation(...)` 之类）会被计为未引用——这是判据边界，不是还没实现的功能，也不许拿它去解释玩家侧现象。原版 `ModelBakery` 同样只烘焙被请求的模型，闭包外的东西它也不会读。

**仍然有效的两条禁令**：`CLIENT_UNMAPPED` 不许为了数字好看去抹计数；**不许靠「解析即抹除计数」让 CR005 归零**——掉计数只能来自「原版本来就读这个键」这类登记纠正，且必须在这一节写明掉的是登记项。

### v1.1 分族排期（逐族给「现状 / 承载点 / 工期 / 证伪」；**工期是估算**）

**三族验收输入完全不同，不合并成一个「模型渲染部分」进度数。**

| 族 | 现状 | 承载点 | 工期（估算） | 证伪形态 |
| --- | --- | --- | --- | --- |
| `minecraft:geometry` 115 | 155 实测：maid 的 **17 个** `blockstates/*.json` 里 **0 个**引用 `bedrock/`，原版 `ModelBakery` 从不问这些文件 → 这一族大概率也要**改判为分类错** | 等 168 的「只报被 blockstates / item 引用闭包覆盖的模型」那一笔合入后再写结论；合入后本族应从计数里消失 | **0.5 天**（估算） | 两向：①闭包内被引用的模型仍被报 = 漏；②闭包外不再计数、但闭包内其它键不许被误删 = 过 |
| `render_type` 121 | **真还没实现的功能**；观感是**画错**（渲染层不对），不是「模型没有」 | 原版 `ItemBlockRenderTypes.setRenderLayer`（1.20.1 有该 API——按上游 API 口径；本机原版 jar 是混淆名，**未按名复核**）；**本仓调用点 = 0**，只有 3 处 javadoc 提及。需 `adapt/client` 声明 + `host/**` 注册点调用 | **1.5–2 天**（估算） | 造一件声明 `render_type` 的模型：注册后该层被真正采用（渲染层在日志/清单可见）；**扰动**：去掉声明后回到原层，且不误改其它族 |
| `loader` 106 | **真还没实现的功能**。Forge `ModelLoaderRegistry` 本仓 **0 命中**；`ObjModel.parse` **0 命中**（仓内 25 处 `ObjModel` 全是 generator 的 `ObjModelBuilder` 桩） | 需自实现 OBJ 解析 + 注册 loader 分派 | **2.5–3 天**（估算） | **顶点数 == `.obj` 的 `v` 行数，且面数 == `f` 行数**——只看顶点会被「读了 `mtllib` 却没读 `f`」骗过；扰动：删掉 `v` 行一处，两个数必须同时变 |

**v1.1 验收（第一条仍是两件前置，见 §3 的 `RESOURCE_RELOAD` 与模型装载钩子）**：阶段①只证明钩子被调用（`#673`），之后才是三族键的承载；落地判据 = 一次带 `run id + head` 的读数里这三族命中为 0 且无新异常。

### `ItemStack#getCapability`：`copy()` 不携带能力状态（2026-12-17 记，不占码名）

`class_1799` 上的 `getCapability(Capability)` / `getCapability(Capability, Direction)` 已由补丁长上去，状态挂在
**按实例的弱键侧表**（`CapabilityMemberState.forItemStack`）。后果：`ItemStack#copy()` 造的是另一份实例，
**副本上看不到原件的能力状态**。

- 为什么不是 NBT：上游把分派器存进每份栈的 `capNBT` 字段，而本通道**不加字段**（设计稿 §4a 的风险表：
  加字段会撞名、要与 `copy()`/序列化对齐）；不落字段就没有「跟着副本走」的存储点。
- 消除它的一笔：在同一条通道上给 `copy()` 补一条配方，把状态抄到副本；`IForgeItem#initCapabilities` 垫片已在树里。
- 今天触发不了：引用 `ItemStack.getCapability` 的 4 件真实模组文件里，同时调 `copy()` 的是 **0 件**（178 实测）。
- 不占码名：它在运行期没有产出点，登记即 `registered-only`。

## 十二、Forge 配置读取器：已落地，两处与上游的明确偏离（2026-12-17 记）

配置这一族（`ForgeConfigSpec` / `ConfigTracker` / `ConfigFileTypeHandler` / `ModConfig`）**不再是「只登记、不读盘」**：
入口点全部跑完之后，`ModConfigLoading` 按 `<游戏目录>/config` 把每份 TOML 读进来挂到各自的 spec 上，
`ForgeConfigSpec#isLoaded()` 从此答真值，`ConfigValue#get()` 答的是文件里的值。

三处偏离写在这里，后来者不要当成缺陷重新「修」回去：

1. **配置未加载时 `ConfigValue#get`/`set` 走声明侧的值**：上游此时 `get`（开发环境）抛 `IllegalStateException`、
   `set` 抛 `NullPointerException`。原因：既有冻结用例
   `ForgeConfigSpecBuilderFaceTest#enumSetRefusesAValueOutsideTheDeclaredWhitelist` 钉的就是「未加载时 `set` 可用」，
   改成上游形态要连它一起改、并重算校验用的历史哈希链。**配置加载之后 `get`/`set`/`getDefault` 与上游逐字节一致。**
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
2. **`ctor=<宿主>#<描述符> appended=<字段…>` 逐构造器一行**进注入清单，读的人能看出「这个类追加了几次」。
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
差异来自库清单是否并表与 `official-mojmap-intermediary` 这份合成表的版本（当时生成器的 `generator.sha256` 记的是
`266a05de…`，现值 `9e7ab5df…`），**不是方向给反**（方向反了 `mapped` 会是 0）。库里那份
`provenance/1.20.1-mojmap.libraries.tsv` 重算后与仓内原文件逐字节相同（`dc925a23…`），说明库清单是同一份输入。


<a id="g-34"></a>
## 十七、发行件里的映射表（P0-4，2026-12-19）

**这一格此前是什么形态**：读侧写完了、拒绝码也登记了（`MAPPING_TABLE_ABSENT` / `_SHA_MISMATCH` / `_UNPINNED`），
`libs/maps/` 里五张表都在，`scripts/loader-dist.sh` 也把表打进了 `build/loader-dist/unimute-loader.jar`——
**唯独 `build/libs/*.jar` 这一条产物没有表**。开发机靠 `-Dunimute.repoRoot` 读 `libs/maps/`，
玩家机器上没有那个目录，于是这一档恒为 `Absent`：不崩、不报错，只是所有投影退化成「没有表」，判定结果照样出表。

**现在的形态**（`build.gradle`）：

1. `generateMapsManifest` 扫 `libs/maps` 的 `*.tiny` / `*.tsrg`，按 `map.<文件名>=<sha256> <字节>` 写
   `META-INF/unimute-maps.properties`（另带 `dir=` / `count=` / `total.bytes=`）。空表与缺 `manifest.json`
   一律 fail——空清单在读者那边与「一张表都没发」同形。
2. `processResources` 把表、语义清单与指纹清单一起放进 `META-INF/unimute/maps/`。
3. `jar` 的 doLast 与 `verifyShippedMapsTask` 共用一份核对：清单 `count` == jar 里的表数，且每份 sha256 相符。

**跳过口径与 `scripts/loader-dist.sh` 一致**：`official-srg-*`（1.20.1 产品路径里没有 obf 命名空间）与
`mojmap-intermediary-*`（运行期成员投影走 `mojmap-srg` + `srg-intermediary` 两表合成链）两份零运行期读者的表
不进发行件，跳过要出声（`MAPS_MANIFEST skipped=… reason=…`）。两处口径由
`ShippedMapsManifestAgreementTest` 钉住——不一致时同一个版本的两个产物在「有没有表」上就会不同。

**读数（2026-12-19，按同一规则打出来的 jar）**：

```
bundled mojmap-srg-780bea7c.tiny                   sha256=780bea7c… bytes=7885187
bundled official-mojmap-intermediary-d725f882.tiny sha256=d725f882… bytes=3919815
bundled srg-intermediary-a11f5271.tiny             sha256=a11f5271… bytes=4555146
count=3 total.bytes=16360148
unzip -l … | grep -c 'META-INF/unimute/maps'      → 4（3 张表 + manifest.json）
unzip -p … META-INF/unimute-maps.properties | grep -c '^map\.' → 3
三份表逐份 unzip -p | sha256sum 与清单一致          → OK / OK / OK
读者侧（-Dunimute.mapsJar=<该 jar>）：maps-verified=3/3 pinned=present source=classpath
篡改一份表字节 → MAPPING_TABLE_SHA_MISMATCH；清单删一行 → MAPPING_TABLE_UNPINNED
```

**未取到的部分**：`build/libs/*.jar` 本身。本批纪律是「本机不跑 gradle」，所以上面这份读数取自**按同样规则
（同样的跳过口径、同样的清单格式）在磁盘上打出来的 jar**；`build/libs/*.jar` 上复算用：

```bash
unzip -l build/libs/*.jar | grep -c 'META-INF/unimute/maps/.*\.tiny'     # 必须等于清单 count=
unzip -p build/libs/*.jar META-INF/unimute-maps.properties               # 每行 map.<名>=<sha256> <字节>
unzip -p build/libs/*.jar META-INF/unimute/maps/<名> | sha256sum         # 与上一行逐份比
./gradlew verifyShippedMapsTask                                          # 同一判据的构建侧入口
```
<a id="g-35"></a>
## 十八、垫片覆盖判据进摘要（P1-3，2026-12-19）

**这一格此前是什么形态**：`ShimCoverage` 算得出「需求 N 条、覆盖 M 条」，但启动摘要只印一句
`shim.demand.pending classes=…`——**缺一个垫片成员与一条都不缺，报表上长得一样**。判据算了、没人读，
于是垫片覆盖范围瘦下去的时候没有任何一行会变。

**现在的形态**（`ShimDemandReport#coverageLines`）：成员级三档
`shim.coverage covered=P/T state=complete|incomplete|not-collected`，`incomplete` 时逐条点名
`shim.coverage.missing 类#成员`（带描述符，与注入清单同一拼写）。

**读数（2026-12-19，真实件 `touhoulittlemaid-1.5.3-forge` + `1.20.1-47.4.28`）**：

```
需求量钉成 12 条：covered=12/12 state=complete
从 jar 里删掉 Event#getPhase：covered=11/12 state=incomplete
shim.coverage.missing net.minecraftforge.eventbus.api.Event#getPhase()Lnet/minecraftforge/eventbus/api/EventPriority;
```

**两条边界**：① 一个成员都没被点名时写 `state=not-collected`，不写 `complete`——「没有需求」与「全部覆盖」
是两件事；② 分母是本次被点名过的成员数，不是垫片成员总数（后者涨了不该把这一行判成退步）。

<a id="g-36"></a>
## 十九、`shim.face` 从 `absent` 变 `present`（P1-5，2026-12-19）

**这一格此前是什么形态**：`intermediaryIndex` 只并 host / library / artifact，**没有垫片源**，于是
`PENDING_REASON` 恒成立——「垫片里确实没有」永远只能说成「加载器没看垫片」，两种事实在日志上同形。

**现在的形态**（`ShimDemandReport#shimIndex`）：取本类自己的码源（发行件里是 `unimute-loader.jar`，
开发时是 `build/classes/java/main`），把**垫片包里、且宿主/库没有提供**的类标成 `SHIM`；
摘要印 `shim.face.classes=… state=present source=…`。源缺席（`java -cp` 起、从内存加载）是合法形态，
那一档沿 `Optional` 传成 `pending`，**不是一个「查了又空就提前返回」的分支**（2026-12-19 收口：
`shimSource().map(location -> shimFaceOf(location, hostIndex))`，判据不变、分支不存在）。

**为什么不照清单字面写 `IndexSource.shim(整只 jar)`**：我们 jar 里的 `org/apache/logging/log4j/**` 是桩，
真字节由 log4j 库给；`HostClassIndex.ofSources([host, library, shim(loader)])` 实跑抛
`ConflictingClassException`（`org.apache.logging.log4j.Level` 两处事实不一致），照字面写会让每次启动
被我方判死。改成逐类标垫片覆盖范围后判据没有放宽，只是不再「整只 jar 一律当 SHIM」。

**读数（同一件真实模组文件，同一条产品路径）**：

```
改前：shim.demand.pending classes=208 reason=index.has-no-shim-source
改后：shim.face.classes=1146 state=present source=…jar
      shim.demand classes=204 complete=0 partial=196 absent=8 skipped.notShim=4   （absent 208 → 8）
```

<a id="g-37"></a>
## 二十、客户端重载监听器接上了，服务端那条管线还没有（G-37，2026-12-19）

**客户端这半已经是什么形态**：`host/builtin/ReloadListeners` 记登记、`ReloadListenerFanout`（运行期按名字解析 `class_3302`
造一个代理，本身不引用客户端类型）在 `createReload` 的 HEAD 被并进原版重载列表，原版管线随后按上游签名逐个准备/落地；登记入口是
`RegisterClientReloadListenersEvent#registerReloadListener`（垫片）——它此前只把对象收进自己字段、打一行
`reload-listeners collected=N`，那张表没人读，等于「注册返回成功、运行期永不调用」。事件本身也一直没有生产者，
今天由 `ClientReloadListenersEvent` 在**第一次重载的 HEAD** 投一次（只投一次），于是登记与首次生效落在同一次重载里，
与上游「setup 阶段登记、首次重载生效」等价。

**判据（就是那条用例）**：`ReloadListenerMergeTest` —— 登记一个监听器 → 并入原版那张列表 → 用重载上下文调用它 →
它拿到的资源管理器查得到模组 jar 里的条目（`probemod:probe.txt` → `assets/probemod/probe.txt`）；
另有一条用例钉住接缝本身（重载入口必须把列表交下去、必须投一次登记事件、垫片必须真的交给登记表）。

**格式变更一处**：派发行现在是 `resource-reload kind=client point=… listeners=… merged=…`。
G-31 状态格里引的 `resource-reload point=CLIENT_RESOURCES …` 是改格式之前的形态——按那个整串 grep 会 0 命中，
不是「派发行没了」。

**还没做的**：服务端数据重载（`AddReloadListenerEvent`）。`ForgeEventFactory#onResourceReload` 是它唯一的构造点，
全仓 0 调用，所以 Forge 模组写给数据包的监听器仍然登记不上。这条走的是另一条重载管线（`ReloadableServerResources`），
本期不在范围内，按 G-37 挂 open。

**为什么这条缺口暂时没有拒绝码**：码表（`src/main/java/dev/unimute/failure/HostCodes.java`）归 L1，本期不动别人的路径；
这里不做两件事——不新造一个字面量码（会变成「未登记码」，报表里落进「其它」），也不复用 `CLIENT_HOOK_FAILED`
（那是客户端钩子的码，挪用会把服务端缺口算进客户端那一栏）。补上派发点时一并请 L1 给一个服务端侧的码。

## 二十一、补丁阶段的生成器指纹：目前只能印，不能拒（2026-12-19 登记，UNIM-251）

**现状**：donor 产物（`META-INF/unimute-patch-donors.properties`）记了 `format`、`generator.class.sha256`、
`source.forge.jar.sha256`、`source.srg-intermediary.sha256` 四项。运行期判据
（`host/patch/ForgePatchMembers#validateProvenance`）**只对 `format` 硬拒**（`PATCH_PROVENANCE_MISMATCH`）；
生成器指纹不符时印一行 `patch-donor provenance generator-proof=stale expected=… actual=…` 然后继续。

**为什么不能拒（实测，别改成硬判据）**：CI run `50530142804` 上，dist 里的 donor 就是本版判据产出的，
指纹却是 `actual=a2145c8b…` 而当前编译出的类算出 `expected=c195f3e9…`——**生成器指纹这一格随编译工具链变**
（同一个源、不同的 javac 或常量池顺序就会换）。本仓在 `HostIndexJarBuilder` 里已经记过同一句话
（「不是索引陈旧，是比较的那把尺子随编译器变」）。拿一把随编译器变的尺子判产物陈旧，会把刚重建的**合法**
产物判死，而且判死的表现是整条启动链停在我们自己身上（`EXIT=3`、`ERROR 加载器自身崩溃`）——
这比漏报严重得多。

**前置条件（补齐的唯一路径）**：donor 产物与 dist 必须**同一次构建、同一 javac、同一批次**产出。
在那之前，这一维度一律「只印不拒」。

**不许往回改**：这条不是「先宽松、以后顺手收紧」的临时口径。**在没有满足上面那条前置条件之前，
任何把 `generator.class.sha256` 改成硬判据的改动都要先推翻本节**（它会让每一次 dist 启动都取决于
两个不同构建批次的字节是否恰好相同）。要收紧，就先做到同批产出，再连同本节一起删。

**真正的硬判据是来源维度**：`source.forge.jar.sha256` / `source.srg-intermediary.sha256` 按内容寻址、
与编译器无关，已在 `--verify-tables --forge-jar <path>` 一侧生效（给期望就核，不给则该表记 `unproven`）。
索引同一天落的是三条轴（`format` / `generator.class.sha256` / `source.minecraft.version`），
其中那次 4→24 的真因就是来源版本这一格——两条线的硬判据都落在来源上，不是生成器上。

## 未实现项清单（2026-12-19 建，UNIM-230）：五列 × 四档

> **清单不是免责清单，是未实现项清单。** 一条一行，五列：`缺口 | 影响（玩家看到什么） | 归属（哪个包/哪条线） | 补齐方式（一句话可执行） | 状态`。
>
> **排序不按报告顺序**，按玩家能感知的顺序排四档：
> ① 玩家能感知的功能缺口（事件派发 / 注册与能力桥 / 注入落点）→ ② 判定结果与登记缺口（码未登记、记录未接入、缺口被记成别人的事）
> → ③ 可复算与确定性（索引命名、指纹、夹具、两份实现）→ ④ 风格与可见性。
>
> **数据来源**（全部已落盘，逐条可复核）：
> - `~/.capy/artifacts/captain-p1knad/reports/UNIM-227.md` —— 严厉审计 91 条（阻断 3 / 高 23 / 中 36 / 低 29），审计树 `02c89cdc`
> - `~/.capy/artifacts/captain-p1knad/reports/UNIM-222.md` —— `notPostedByUs()` 那三个「有 post 调用、零调用方」的投递点
> - `~/.capy/artifacts/captain-p1knad/handoffs/UNIM-211/` —— `class-gaps.tsv` 3517 行（fabric-api 1157 / forge 1055 / fabric-loader 625 / mixin 529 / night-config 151）、`member-gaps.tsv` 1574 行（fill 1023 / deferred 524 / declared-gap 26）、`not-obtained.tsv` 7 行
> - `~/.capy/artifacts/captain-p1knad/reports/UNIM-224.md` —— `patched-member` 检查规则那条已知红
>
> **状态口径**：`已补 <sha>` = 在 `85e727d20` 之后的树上复核过；`待补` = 在 `85e727d20` 上用 grep 复核**仍然成立**；
> `待补·未复核` = 报表里有、本轮没在树上复核（**不许当成已修**）。条目号沿用审计编号（`227/H10` = UNIM-227 高第 10 条）。
>
> **判据不变**：`gaps>0` 的模组文件记 `REFUSED（我方没实现的部分）`，不进通过率分子；清单上的每一条在补上之前都是「我们没做到」，不是「模组写错了」。

### 档① 玩家能感知的功能缺口

| 缺口 | 影响（玩家看到什么） | 归属（包 / 线） | 补齐方式（一句话可执行） | 状态 |
| --- | --- | --- | --- | --- |
| `227/B3` + `222` 三条 Forge 事件「有 post 调用、零调用方」：**全部已接**（`LivingEvent$LivingTickEvent` / `PlayerEvent$Clone` / `PlayerEvent$StartTracking`） | 订阅生物每 tick、玩家重生复制、实体进入视野的模组现在都真的收得到回调；LivingTick 可取消（取消即整个 tick 不跑，与上游一致） | `host/PostedForgeEvents`（L5）+ 注入线（L4） | 后续新增投递点照这套体型做；表的两栏由 `PostedForgeEventsCallerTest` 两头钉 | 已补 `b4a66b7b9`（LivingTick）+ `125f3b087`（Clone / StartTracking） |
| `227/B2` `@Mod.EventBusSubscriber` 从未被注册进总线 | Forge 最主流的订阅写法一个事件也收不到，日志却逐条打印 `EVENT_DISPATCHED_BY_SHIM` | `host/EventBusSubscribers`（L5） | 扫描 → `EventDispatch.registerStatic` → 按 `Dist` 过滤；已在 `55c0c4702` 落地，**真游戏启动验证仍缺** | 已补 `55c0c4702` |
| `227/H12` `ForgeEventFactory` 46 个投递点里 44 个零调用方 | PlayerTick / LevelTick / ServerTick / RenderTick / PlayerLoggedIn 五族**已接**；Explosion / Advancement / ChunkWatch / Piston / Brewing / Mount 等仍永不 post | `net/minecraftforge/event/ForgeEventFactory`（L5）+ 注入线 | 已接：`host/builtin/{PlayerTick,ClientLevelTick,ServerLevelTick,ServerTick,RenderTick,PlayerLoggedIn}Hook` 六条注入点（锚点用 javap 核过 name+descriptor）。剩余 31 条逐条判定见存档里的 `h12-dispatch-table.md`。**其中这四条不是 HEAD/RETURN 能接的，已单列**（字节证据见括号，接之前先读）：`ChunkWatchEvent$Watch` / `$UnWatch`（`ChunkMap` 两个大方法中段，偏移 85 / 328，且要 `LevelChunk` 而不是 `ChunkPos`）、`PlayerEvent$PlayerRespawnEvent`（`PlayerList#respawn` 偏移 733，夹在 `setHealth` 之后、发包之前）、`ExplosionEvent$Start`（`Level#explode` 偏移 138，且要的是该方法**局部变量**里的 `Explosion` 实例，不是形参）。这四条需要 `@At("INVOKE", target=…[:ordinal])` 定位（必要时加局部捕获），**另立线**，别当「能接」派给照 HEAD/RETURN 抄的人 | 部分已补 `fa53a28ae`（228 的 5/34）+ `b4a66b7b9`/`125f3b087`/`bc8902e2d`（生物每 tick、重生复制、开始/停止追踪四条）。46 个投递点里现有 **15 个**有调用方（本地按「投递方法在别的文件里有无调用方」逐条核过），其余 31 个待补；断线那条是 `033d91bb7` |
| `227/H10` `IForgeBlock#canHarvestBlock` 恒抛 UOE | 任何模组问「这把工具能不能采这个方块」在真实输入下必崩；`IForgeBlockState#canHarvestBlock` 那条一道连坐 | `net/minecraftforge/common/extensions/IForgeBlock`（L5） | 照 `event/level/BlockEvent` 已有的 `isCorrectToolForDrops` 两行本体改写，删掉这条 UOE | 已补 `e25fc1bdb` |
| `211/member` `ForgeHooks#isCorrectToolForDrops(class_2680, class_1657)` 未实现（`declared-gap`，测试模组集合引用 1 处） | 模组直接调这个 Forge API 时 `NoSuchMethodError` | `net/minecraftforge/common/ForgeHooks`（L5） | 按上游原文补 `public static`，成为**唯一判据**，`IForgeBlock` / `BlockEvent` 两处转调它 | 已补 `e25fc1bdb` |
| `211/class` 缺上游类 `org/spongepowered/asm/mixin/injection/callback/LocalCapture`（测试模组集合 201 处引用） | 加载器的垫片覆盖范围缺这个类。**它是否在运行期真的缺，取决于 mixin jar 是否在模组可见的 classpath 上**——这一点 UNIM-212 #2 还没定，未验证；补上它之后这一条从「取决于委派」变成「一定在」，模组字节码里那 201 处引用不再有链接期断点 | `org/spongepowered/asm/mixin/injection/callback`（L5） | 按 0.8.5 字节码补 5 常量同序枚举（`NO_CAPTURE`/`PRINT`/`CAPTURE_FAILSOFT`/`CAPTURE_FAILHARD`/`CAPTURE_FAILEXCEPTION`）+ 包可见 `isCaptureLocals`/`isPrintLocals` | 已补 `e25fc1bdb` |
| `227/H22` 垫片 89 处 `throw new UnsupportedOperationException` 绕开 `HostFailure.SHIM_MEMBER_UNIMPLEMENTED`（只有 16 处带码） | 真实 Forge 模组一调就崩，栈里没有码，归因指向模组而不是「加载器没实现」 | `net/minecraftforge/**`（L5） | 统一走 `HostFailure.SHIM_MEMBER_UNIMPLEMENTED` 前缀（`org/apache` 那 15 个已是这形状，照抄） | 已补 `f77e7ca30`（全树 187 处全带码） |
| `227/M27` 垫片 118 处未实现抛出只有 23 处带码（sponge 63/0、cpw 13/0、fabric 25/7） | 同上：崩了但没法归因 | 垫片覆盖范围（L5） | 与 H22 同批做：每处 UOE 换带码抛 | 已补 `f77e7ca30`（sponge/fabric/apache/forge/host 同一批） |
| `227/H19` `FabricLoader.isModLoaded` 在模组表未装配时静默答 `false` | 模组在装配前问「装没装 X」会走错分支，且零日志（「查不到」被折成「不存在」） | `net/fabricmc/loader/api/FabricLoader`（L5） | 走 `FabricModIndex.containers()`，未装配抛 `IllegalStateException`（与 `getAllMods` 同一政策）；`getModContainer` 同改 | 已补 `e25fc1bdb` |
| `211/class` fabric-api 1157 个类缺、其中 **216 个模组文件引用过**（`event/*` 212 个里的大头：`Event`、`EventFactory`、`lifecycle`、`transfer`、`command`、`rendering`） | 依赖 Fabric API 的模组链接期 `NoClassDefFoundError`；`fabric-api` 作为独立模组装载后同样缺功能 | **UNIM-219 专线（不是垫片覆盖范围）** | **不许写垫片**：2026-12-13 裁决定了 fabric-api 由那个独立模组自己提供，撤掉的 36 个类有 `RetiredFabricApiEventShimsTest` 钉着不许回来。补齐方式 = 让 `fabric-api` 作为模组被我们装载、依赖件能链到它的类；缺件现在应当是 `DEPENDENCY_MISSING`（`MOD_DEFECT`）而不是运行期 `NoClassDefFoundError` | 待补（走 219） |
| `211/class` mixin 529 个类缺、34 个模组文件引用过（`MethodNodeEx`、`ExtensionCheckClass`、`InjectionInfo$HandlerPrefix`、`BeforeConstant`、`LocalVariableDiscriminator`…） | 用到注入器扩展的模组类加载失败 | `org/spongepowered/**`（L5） | 按测试模组集合引用次数排补顺序；公开成员按上游保留、不按测试模组集合引用范围裁剪 | 待补 |
| `211/class` forge 1055 个类缺、90 个模组文件引用过；`member-gaps` 里 forge 975 行、其中 179 行测试模组集合引用过 | Forge 侧模组链接期失败，或调方法 `NoSuchMethodError` | `net/minecraftforge/**`（L5） | 按 `refs_45_corpus` 降序补；`declared-gap` 26 条逐条判「填 or 带码拒」 | 待补 |
| `211/class` night-config 151 个类缺、16 个模组文件引用过（**口径问题，非缺口**） | 无——`build.gradle` 已把 `com.electronwill.night-config:{core,toml}:3.6.4` 声明为 `implementation`，`scripts/runtime-libs.sh:116` 把它当打包硬要求核对，运行期由宿主暴露给模组。`classgate` 比的是**垫片目录**，库依赖本来就不在那儿，于是被数成「缺类」 | 依赖库（L2 依赖图 + L5 链接） | 不改代码：把 `classgate` 的比较基准补上「随入口 jar 发的库集合」，否则这条会一直以假缺口出现（**假缺口比真缺口更贵**） | 已核：判据误报 |
| `227/M28` `MixinEnvironment` 缺 22 个成员，`getActiveTransformer()` 返回 `null`（假值） | `setSide`/混淆上下文/`addTransformerExclusion` 已能答；`getPhase`/`getOption*`/`getMixinConfigs` 这一族仍缺席 → 模组一问就 `NoSuchMethodError`。`getActiveTransformer()` 仍答 `null`，这与上游「没有注册 transformer」同一态（我们确实没把引擎注册进那套环境） | `org/spongepowered/asm/mixin/.../MixinEnvironment`（L5） | 已做：5 个只依赖既有类型的成员（字节依据在类注释）。**未做的那族需要先决定**：要不要新建 `Phase`/`Option` 两个嵌套枚举——`getMixinConfigs` 一旦实现就会答出与本宿主事实相反的「没有配置」，得先有契约口径说清它该答什么。`addTransformerExclusion` 目前只记录不生效（排除名单没有消费者），这条边界已写进类注释 | 部分已补 `327e02554`（5 个成员）；其余 **待补·需契约决定** |
| `227/M29` `@Inject` 垫片 3 个元素 vs 上游 12 个，`at()` 上游是 `At[]` | 反射读注解的程序看到的元素不全；**但 `at` 那一格不能改**——我们的解析器读的是嵌套注解（`AtReader`/`SelectorParser` 的 `annotation.nested("at")`），改成上游的 `At[]` 会让**所有既有钩子**的注解一个都读不出来 | `org/spongepowered/.../injection/Inject`（L5） | 其余 8 个元素只是声明、价值低；`at` **保持单体形态**并在类注释里写清这是**形态差异**（不是遗漏）。要动它必须先改解析器读数组，那是另一笔 | 待补·需契约决定（形态差异，改 `at` 会让全部既有钩子失效） |
| `227/M30` `VersionPredicate.parse` 直接 UOE | 模组自判版本范围时崩（诚实抛，但玩家看到的是崩溃） | `net/fabricmc/loader/api/.../VersionPredicate`（L5） | 转调 `depend/VersionRange`（唯一求值器），解析不了带码拒 | 待补 |
| `227/M31` 两份 log4j：父层真 2.19.0 胜出，仓里 15 个垫片是死码且语义不同（`Strings` 16 方法全 UOE、`LINE_SEPARATOR=""`） | 父层缺 log4j 时模组撞 UOE；两份语义不同 = 同一次调用两种行为 | `org/apache/logging/**`（L5） | 先查清「谁在什么条件下走父层」，再把垫片语义对齐上游或整族删掉 | 待补 |
| `227/M14` `FabricModIndex.Metadata.getType()` 恒答 `"fabric"`，不读 `sourceLoader` | 模组问「加载器是不是 Forge 料」时拿到错答案，按错的分支走 | `host/FabricModIndex`（L5） | 读 `sourceLoader`（`ir/UmIr:792`），读不出按缺口带码而不是默认值 | 已补 `52324082d` |
| `227/M13` `@At.target` 翻译失败折成「原样使用」 | 注入打在错的地方且不报错（查不到与不存在被压成一个值） | `inject/**`（L4） | 分三种结局：译出 / 译不出带码拒 / 本来就没有 target | 待补 |
| `227/M12` `--strict` 下实参族计划仍被改写、缺口不升格 | 玩家选严格模式仍拿到降级行为 | `inject/**`（L4） | `--strict` 下缺口一律升格为拒绝 | 待补 |
| `227/L17` `cpw Environment.find*` 恒 `Optional.empty()` 未留痕 | 模组查到「没有这个环境」而不是「加载器没查」 | `cpw/mods/**`（L5） | 走带码缺口行 + 按上游实现 | 待补 |
| `227/L20` `ForgeGui` 等 HUD 覆盖 API 缺口只打印 | 模组 HUD 不显示，日志有行但无码 | `net/minecraftforge/client/**`（L5） | 缺口进清单带码 | 待补 |

### 档② 判定结果与登记缺口

| 缺口 | 影响（玩家看到什么） | 归属（包 / 线） | 补齐方式（一句话可执行） | 状态 |
| --- | --- | --- | --- | --- |
| `227/H9` 运行期注册重名被记成**我方**还没实现的功能；`REGISTRY_DUPLICATE` 产出点输入恒空（`new RegistryCall` 全仓 0） | 两件模组抢同一 `ns:path` 时同一事实两个相反归属（一处「加载器没接上」/ 一处 `MOD_DEFECT`），且都不给两个来源 | `host/RegistryBridge`（L5）+ `failure`（L1） | 落地前查 `Landed` 表，已存在即 `REGISTRY_DUPLICATE` + 两个来源；`RegistryBinder` 那条永空的路给真输入或删 | 待补 |
| `227/H8` 依赖层还没实现的功能被造成硬拒绝（`DEPENDENCY_RANGE_UNPARSEABLE` 走 `Refusals.capabilityGap`），且这段在「缺口不许中止」那条继续加载的循环之前 | 「加载器没实现这类区间」直接翻成「模组不加载」，trace `inputs` 变空、比不了分歧 | `depend/DependencyGraph`（L2）+ `host/LoaderPipeline`（L5） | 依赖缺口走缺口通道（继续加载 + 台记录行），只有语法坏才硬拒 | 待补 |
| `227/H1` `INJECT_LOCALS_FAIL_EXCEPTION` 未登记 → 整份 `unimute-report.json` 退化成「每件 INTERNAL_DEFECT」 | 一条签名不符赔上同一轮**所有**模组文件的判定结果，读起来像加载器整体崩了 | `inject/injectAt`（L4）+ `failure/LedgerCodes`（L1） | 已登记进 `LedgerCodes`；`InjectionDetails` 对未登记码带原码降级，不许抛 | 已补 `e89978cd9` |
| `227/H11` 本片 42 个诊断码里 41 个不在任何码表（含注释自称已登记的 `LISTENER_FAILED`） | 拒绝/降级行按码聚合全落「其它」，没有玩家文案 | L5 产出 + L1 登记 | 41 个码逐个判「真拒绝 / 缺口 / 观测」并登记；`SC009` 补反向判据（登记了没产出也算） | 待补 |
| `227/H18` `MANIFEST_*` 全族 15 个事件码零产出、零测试、无 pending 清单 | 一整族「manifest 判定结果」在码表里看着存在，产品从没产出过 | `failure/EventCodes`（L1） | 接进判定结果，或进 `PROVISIONAL` 并写 `reason` + `reachableWhen` | 待补 |
| `227/H2` 引导链自己的拒绝只写 stderr，stdout 零结果行（契约 §2 要求 exit=1 时首行 `REFUSED`） | 27 个 `BootCode` 在按契约写的脚本里一律记成「没跑起来」——真实拒绝消失在统计里 | `boot/BootMain`（L6）+ 契约口径（主） | 二选一：BootMain 也按 §2 在 stdout 打 `REFUSED`，或把 §2 拆成「loader 入口 stdout / boot 入口 stderr」两栏并同步改脚本 | 待补 |
| `227/H3` 判读只看 stdout 尾部 400 行窗口 | 拒绝条目一多结果行被挤出窗口 → 真实拒绝被判「没有判定结果」 | `boot/BootMain`（L6） | 判读改流式（读到最后一行为止），或把结果行单独收进固定文件 | 待补 |
| `227/H7` `SourceJar.has` 认嵌套条目、`requireEntry` 只查本层 → 「先 has 再 require」的检查规则抛**未捕获** `NoSuchElementException` | 外层无描述符、`META-INF/jars/*` 里有一份的 JiJ 模组文件转换期崩，且退出码与拒绝同数、无结果行 | `convert/SourceJar`（L2） | 拆 `hasLocal`/`hasNested`，检查规则只用 `hasLocal`；`requireEntry` 与 `has` 走同一查找 + 一条 JiJ 正例 | 待补 |
| `227/H13` 启动仲裁四份输入两份在仓库里不存在（`preflight/injection-surface`、`contracts/domain-ledgers.json`），另两份按相对 CWD 取；缺件时返回空规则只留一条 note，仲裁照报 `findings=0` | 「无冲突」与「根本没查」在日志里同一个读数；冲突类本该显式拒绝 | `host/HostLauncher`（L5）+ 数据资产（主） | 四份数据随入口 jar 打包按 jar 内资源读，或登记「本版不启用仲裁」并在启动摘要明说；空规则必须有码 | 待补 |
| `227/H14` 注入阶段文件的唯一产出方产品零调用，消费方路径写死成相对 CWD（`Arbitrator` 每轮打 `unchecked`） | `GLOBAL_IMPACT` 这条判据自上线起从未生效（不是「没有全局影响」，是「没人算」） | `inject/InjectionSurfaceWriter`（L4）+ `host`（L5） | writer 接进转换/预检收尾，路径改配置项；未产出就带码拒绝而不是 `unchecked` | 待补（本树未见该类源码，需先确认是否已删） |
| `227/H15` `accessOf` / `HostMemberAccess.decide` 产品零消费：private 目标照做，运行期 `IllegalAccessError` 归模组 | 注入到 private 成员时该加载器判的判据丢给运行期，归因指错方向 | `preflight/host`（L3）+ `inject`（L4） | L4 在定落点前调 `decide`；判不出按「还没实现的功能」而不是「模组缺陷」 | 待补 |
| `227/H17` `GapLedger.injectionCapability` + `InjectionCapability` 全仓零读者 | 声明了 Mixin plugin 的模组文件「注入能力 UNKNOWN → 不许按通过算」这条判定结果从没被算过 | `convert/GapLedger`（L2）+ `LoadReport` 写入方（L5） | 写入方读它；判不出就删并写明由谁替代 | 待补 |
| `227/H20` access-transform 缺口只进 stdout 不进报告（`install()` 返回值两处丢弃） | AT 缺口在报表侧完全不可见 | `preflight/host`（L3）+ `inject`（L4） | 缺口进 `GapLedger` 而不是只打印 | 待补 |
| `227/H21` UMIR 版本检查两处实现：产品走无码 `IllegalArgumentException`，带码的 `schema/UmIrSchemas` 只有测试在调 | 版本不匹配时玩家看到崩溃而不是带码拒绝 | `ir/UmIr`（L3）+ 主 | 产品走带码那一路，`UmIrSchemas` 成为唯一判据 | 待补 |
| `227/H23` `BuildStamp.missingReason*` 零消费者，javadoc 承诺「同一处日志多打一行」 | 「戳读不出来」的原因永远不出现在日志，版本投诉无法归因 | `boot`（L6） | 接进启动摘要那一行，或删掉承诺 | 待补 |
| `227/M4` `gaps → LoadReport.Detail` 两份映射，产品那份丢证据 | 报告里只剩通用句，读不到是哪条声明没承载 | `convert/GapLedger` vs `host/LoadReportWriter` | 只留产品那份并带上证据 | 待补 |
| `227/M16` 读回差集 `replaced/removed` 只打印不参与判定 | 注册项没进注册表时日志有行、判定照过 | `host/HostRunner`（L5） | 差集非空即带码（我方没实现的部分） | 待补 |
| `227/M17` 注册窗口两枚码 `REGISTRY_WINDOW_*` 在 `host/**` 里没有任何判据 | 码表里像有这条检查规则，实际不存在 | `failure/HostCodes`（L1）+ `host`（L5） | 建判据或进 `PROVISIONAL` | 待补 |
| `227/M5` 三个码产出点齐全但全仓零测试引用（`ACCESS_WIDENER_INVALID`、`MIXIN_CONFIG_ROOT_NOT_OBJECT`、`MOD_METADATA_AMBIGUOUS`） | 三条判定路径从没分过一次类 | `convert/depend`（L2） | 每条补一条正向用例（该拒的形态真的拒） | 待补 |
| `227/M20` `tools/audit/run.sh`、`reconcile-code-tables.sh` 在 6 个 workflow 里零引用 | AGENTS 说「与 staticCheck 并列的检查规则」不在 CI 里，红不红都不影响合并 | 主 / CI | 接进 `ci.yml`，结果与 `staticCheck` 并列贴原文输出 | 待补 |
| `227/M21` 真实启动（`sandbox.yml`）、垫片覆盖范围（`shim-surface.yml`）、20×50 矩阵（`mod-matrix.yml`）全是 `workflow_dispatch` | 三条最重要的验收靠人记得点，不会自动发现回归 | 主 / CI | 至少给 `sandbox.yml` 加夜间 schedule | 待补 |
| `227/M18` `BootMain.main` 没有顶层 catch，未捕获异常落成退出码 1（与拒绝同数） | 「加载器崩了」与「带码拒绝」在脚本里同一个数 | `boot/BootMain`（L6） | 加顶层 catch → 退出码 3 + `[INTERNAL_DEFECT]` 首帧 | 待补 |
| `227/M32` `readMember` 把「调用抛异常」和「成员不存在」折成同一个 `null` | 真实异常被记成「没有这个成员」，归因指错 | `event/ForgeEventFactory`（L5） | 两种结局分开：异常原样上抛或带码 | 待补 |
| `227/M33` `MinecraftForge`/`ForgeBusBridge` 类注释写「派发未实现」，与代码相反 | 后来者按注释判断，会把能用的东西当没做 | `common/MinecraftForge`（L5） | 改注释到与代码一致 | 待补 |
| `227/M34` 同一次「模组订阅」两套派发实现（`EventDispatch` vs `HostEvents`/EventBinder），各接一半 | 一半订阅走这条、一半走那条，漏谁都不响 | `host`（L5） | 收成一条派发链，另一个入口删或转调 | 待补 |
| `224` `patched-member` 检查规则已知红（ci.yml 那一步：旧表路径 + Linux classpath 分隔符 + 第一条结构性缺陷） | CI 上 `patched-member claim count` 红，挡住 main 绿；按路径过滤所以平时潜伏 | `ci.yml`（主） | 表路径取 `host-jars.json` 的 `mapping.table.path`；classpath 用 `printRuntimeClasspath`；第三条按 UNIM-224 的裁定做 | 待补 |
| `211/not-obtained` 7 行未取到：1.21.1 三份索引 jar 缺、neoforge 1.20.1 客户端 jar 网络超时、26.1 / 26.3-snapshot-2 无宿主 jar、fabric-loader 的上游类清单不在基准里 | 1.21.1 / NeoForge 两条线的类级判定**没有输入**，读数只能记「未取到」——不等于「没有缺口」 | 数据资产（主） | 1.21.1 索引由 `HostIndexJarBuilder` 产出一次入库；NeoForge jar 换镜像取；fabric-loader 加进 `upstream-src.manifest` | 待补 |

### 档③ 可复算 / 确定性 / 两份实现

| 缺口 | 影响（玩家看到什么） | 归属（包 / 线） | 补齐方式（一句话可执行） | 状态 |
| --- | --- | --- | --- | --- |
| `227/H4` 索引产物不是内容寻址：按 sha 命名后又原地改写两次，名字里的 sha 指向改写前字节，日志打**两行不同** `sha256=` | 消费方按名字/按打印值核对必然打架——「加载器验的是哪一份」说不清，假缺口的老家 | `preflight/host/HostIndexJarMain`（L3） | 先写完所有改写，再算一次 sha，再改名；全流程只打一行 sha | 待补 |
| `227/H5` 并库路径把临时文件名当 stem 写进产物名（`host-index-sources-<随机>`） | 同一输入两次生成不同名字，产物天然不可复算 | `preflight/host/HostIndexJarBuilder`（L3） | stem 用真 client jar 的名字，临时名只在内部出现 | 待补 |
| `227/H6` 生成器指纹只哈希 builder **自己一个 class** | 改映射/投影判据后旧索引仍判 `provenance=present` → 拿过期索引当基准，集体误判指向模组 | `preflight/host/HostIndexJarBuilder`（L3） | 指纹覆盖 `preflight/host/**` 全部参与生成的类 | 待补 |
| `227/M7` `source.jar.sha256` 是 CI 硬条件但不在 `verifyProvenance` 必填清单 | 缺这一项的索引也能被判「可信」 | `preflight/host`（L3） | 加进必填项，缺即带码拒 | 待补 |
| `227/M2` 版本比较**四份**独立实现，边界语义不同 | 同一输入可给出不同大小关系 → 同一模组文件两个判定结果 | `depend/VersionRange` / `convert/TargetVersion` / `convert/MixinVersion` / `depend/LoaderVersionLine`（L2） | 收到 `depend/VersionRange` 一份，其余三处转调 | 待补 |
| `227/M3` 符号表两份实现、语义相反；`symtab/**` 6 类 1041 行 + 2.65MB 表包外零引用 | 两份都绿，绿灯不指向产品路径 | `symtab` + `preflight/version`（L2/L3） | 删 `symtab/**` 或让它转调产品那份 | 待补 |
| `227/M1` mixin 配置管线三份实现且已分叉（Fabric 的 `RequiredCount` 带「谁写的」标记，Forge/Neo 缺） | 缺口行把加载器的缺省印成模组文件声明 | `convert/FabricConverter` / `forge/ForgeConverter` / `NeoForgeConverter`（L2） | 抽一份共用管线，三处转调 | 待补 |
| `227/M6` 三方同槽改名时 `renames` 以 MemberKey 为键只留一条、清单写两条；`MemberNamespacePlanTest:114` 把错误钉成规格 | 索引改名记录与实际不符，复核对不上 | `preflight`（L3） | 键改成「成员 + 槽」；那条用例的期望改回正确（**需主 freezeContract 同批**） | 待补 |
| `227/M15` 类引用可解析性两份实现并发写同一 stdout（daemon + 主线程） | 日志行序不确定，复核时对不上 | `host/HostLauncher`（L5） | 合成一处输出 | 待补 |
| `227/M19` 退出码常量三处手写，无单点表 | 改一处漏两处，脚本判读分叉 | `boot`（L6） | 建单点常量表，三处引用它 | 待补 |
| `227/L5`（审计低）15 个 cache 码 / `ModByteProjection` 层级缓存键不含宿主 jar sha | 换索引不换缓存 → 拿过期索引当基准 | `preflight`（L3） | 缓存键加宿主 jar sha | 待补 |
| `227/M22` `schema/umir-v2` 与 `ir/` 模型对不上（v2 缺 `uniqueMembers`、要求 `order`），`UmIrSchemas` 产品零调用 | schema 与实现各说一套，版本检查无判据 | 主 + `ir` | schema 与模型对齐，产品走带码校验 | 待补 |
| `227/M23` `schema/native-package-v1` 全仓零引用，判定由 `NativePackage` 手写 | 必填口径已分叉 | `convert/nativepackage`（L2）+ 主 | 判定从 schema 读，或删掉 schema | 待补 |
| `227/M8` `Versions.minecraft()` 用 `getOrDefault("")`，与同类 `loader()` 的抛政策相反 | 目标版本读成空串 → 区间求值按空串比，静默全不满足 | `versions`（L1） | 改成与 `loader()` 同政策：缺即抛 | 待补 |
| `227/M11` 两条解析路：产品 6+3 委托 vs 默认 8 解析器；测试用默认路钉「index 未实现」，而产品已实现 | 测试验的那条路不是运行走的那条 | `inject/**`（L4） | 测试走产品那条；镜像入口标「测试专用镜像」并加同结论断言 | 待补 |
| `227/L3`（审计低）`DescriptorVersion` 是第二个描述符读取器（行扫描，引号内也切 `#`） | 同一份描述符两个读数 | `convert`（L2） | 收成一份读取器 | 待补 |

### 档④ 风格 / 可见性 / 文档

| 缺口 | 影响（玩家看到什么） | 归属（包 / 线） | 补齐方式（一句话可执行） | 状态 |
| --- | --- | --- | --- | --- |
| `227/H16` `RELEASE.md` 承诺的 `unimute-installer.jar` 仓内没有任何产出方（`install/**` 8 个文件只被 3 条测试引用） | 对玩家承诺的安装器不存在，「安装」这条验收是纸上的 | `install/**`（L6）+ 主 | 建产出方并进 dist 契约，或从 `RELEASE.md` 删掉这条承诺 | 待补 |
| `227/M10` 9 个 `*Main` 工具零引用（离线工具，但没写清「不进运行期」） | 读者以为它们是产品入口 | `preflight`（L3） | 每个类 javadoc 顶部写「离线工具，不进运行期」 | 待补 |
| `227/M9` 15 个 cache 码无聚合读者、未登记 | 码表与产出两头空 | `cache`（L2/L5） | 登记 + 接聚合读者，或删 | 待补 |
| `227/M36` 4 个脚本无 `pipefail`（`entry-jar-libs-check.sh` 等） | 管道前半段失败被吞，脚本报绿 | `scripts/`（主） | 加 `set -euo pipefail` | 待补 |
| `227/M35` `PlayerSurfaceReport` 在 `catch` 里 `System.exit` 之后还有不可达 `throw` | 死码，读者误判控制流 | `install/report`（L6） | 删不可达 `throw` | 待补 |
| `227/M25` `ClauseCoverageTest` 只验执行器存在，不验语义 | 条款「挂上了」但可能什么都没验 | 主 | 给 2~3 条高频条款加语义断言 | 待补 |
| `227/M24` + `227/L27` 冻结覆盖判据只单向、`FreezeCodegenMain.java` 未进冻结清单 | 新的生成器产物可静默逃出冻结 | 主 | 补进清单 + 加 `ROOTS − COVERAGE_ROOTS` 方向 | 待补 |
| `227/L9` 一批 public 成员零引用（`onRenderThread`、`refuseWithinArtifact`、`startedAtNanos` 等） | 可见性噪声，审计要反复判同一条 | `host`（L5） | 降可见性或删 | 待补 |
| `227/L11` 诊断消息带绝对路径（`ExistingFileHelper:145`） | 玩家日志里出现本机绝对路径 | `host`（L5） | 改相对路径 | 待补 |
| `227/L8` `ClassDefiner` 抽象零消费者，两个 `define` 语义相反 | 抽象没落地，两个同名方法两种行为 | `host`（L5） | 收成一处 | 待补 |
| `227/L18` + `227/L19` `org/apache/log4j/Logger` 缺 7 个方法、`@Mixin` 垫片缺 `priority()`/`remap()` | 测试模组集合零调用，但真玩家会撞 `NoSuchMethodError` | 垫片（L5） | 按上游补齐公开成员（垫片公开成员按上游保留，不按测试模组集合裁剪） | 待补 |
| `227/L21` `MixinConfigs`/`Mod` 等注解默认值与上游逐项一致（已核，无缺陷，留档） | — | `net/minecraftforge`（L5） | 不再排活；改动该文件时仍按上游逐项核 | 已核不留未实现项 |
| `227/L23` `RegistrySiteScanner` 6 个 `FORGE_*` Kind 零消费 | 扫描结果没人读 | `net/minecraftforge/registries`（L5） | 接读者或删 | 待补 |
| `227/L25` `EventKind#PLAYER_LEAVE`、`RegistryKind#CREATIVE_MODE_TAB` 等 7 个枚举常量零引用 | 枚举像支持了，其实没接 | `adapt`（L2/L5） | 接或删 | 待补 |
| `227/L1` 上传同意三态里「拒绝即终态」无写入点（`denyUpload` 零调用） | 玩家拒绝上传后状态没人写 | `convert`（L2） | 接通或删 | 待补 |
| `227/L6` + `227/L7` `inject/LedgerCodes` 别名表不被核对；`LocalsCapture#PRINT`/`CAPTURE_FAILHARD` 零引用 | 别名与主表悄悄分叉；[test-only] 形态 | `inject`（L4） | 别名表进核对脚本；零引用成员判到「产品里谁消费」或删 | 待补 |
| `227/L12` ~ `227/L15` `BootProgress.disposed()` 零消费、`UmIrSchemas.knownVersions()` 只被 javadoc 引用、`LoaderBootstraps` 是拒绝名单而非默认拒绝、`Checklist` javadoc 停在 v3 + 三处 `CONFIG_*` 标签未登记 | 观测纸面存在；判据方向反了 | `boot` / `failure`（L6/L1） | 接或删；`LoaderBootstraps` 改默认拒绝 + 白名单；标签补登记 | 待补 |
| `227/L28` `records/` 只有 39 个 json 覆盖 20 轮，与 AGENTS「每轮 monitoring-NNNN.json」不匹配（未验证是否另有归档） | 轮次记录不全，复盘缺证据 | 主 | 补归档或改 AGENTS 口径 | 待补·未复核 |

### 审计 HIGH 新增（相对 v9 基线）：逐条归因（2026-12-19，UNIM-235）

`bash tools/audit/run.sh` 在 `e32e61254` 上报 **`baseline: 141 → 121 条 HIGH；新增 28 / 消失 48`，exit=6**。
基线是 `tools/audit/baseline/hidden-audit-baseline-v9.json`，量于 **`c0afa16d2`（2026-12-16）**——所以「新增」的
主线是**基线之后才落地的代码**，不是有人拆掉了消费者。逐条用 `git log -1 -S<符号> -- <文件>` 落到引入提交，
并用 `git cat-file -e c0afa16d2:<文件>` 判「基线里有没有这个文件」。

**先记一条进展**：上一轮（`302bd82e`）的 19 条里有 4 条**已被别的批修掉**——`net/fabricmc/fabric/impl/client/indigo/`
的 `Indigo#ALWAYS_TESSELATE_INDIGO`、`ENSURE_VERTEX_FORMAT_COMPATIBILITY`、`FIX_LUMINOUS_AO_SHADE` 与
`EncodingFormat#QUAD_STRIDE_BYTES`，文件已被 `091260875`（退役 `net/fabricmc/fabric/**`）删除，本轮清单里已不再出现。

#### 判据误报（8 条，不进待修）

| 条目 | 文件 | 引入提交 | 为什么是误报 |
| --- | --- | --- | --- |
| `CapabilityMemberState`（类） | `host/patch/CapabilityMemberState.java:27` | `8ff495a04` | 消费者是**字符串类名**：`ProgrammaticDonors:162` 用 `"dev/unimute/host/patch/CapabilityMemberState"` 生成调用字节 |
| `CapabilityMemberState#forEntity` | 同上 `:62` | `8ff495a04` | 入口名以字符串传入 `ProgrammaticDonors:246`（`capabilityDonor(..., "forEntity")`），字节在运行期生成 |
| `CapabilityMemberState#forBlockEntity` | 同上 `:57` | `8ff495a04` | 同上，`:249` |
| `CapabilityMemberState#forItemStack` | 同上 `:67` | `61514fd30` | 同上，`:252`（清单 §5 的误报名单里已点过这两个名字） |
| `ExplosionStartHook` 构造器 | `host/builtin/ExplosionStartHook.java:76` | `78d3cc719` | 由 `InjectionWiring:234` 以**字符串类名**反射装载——审计自己写明的固定盲区（字符串/ServiceLoader 装载） |
| `PlayerRespawnHook` 构造器 | `host/builtin/PlayerRespawnHook.java:89` | `1b780fe40` | 同上，`InjectionWiring:233` |
| `WrittenCallFamilyAtDefineTest#theSameSelfCallWithInterfaceMethodrefPasses` | `src/test/java/dev/unimute/host/WrittenCallFamilyAtDefineTest.java:44` | `3898eb8dd` | 断言形式是「抛即失败」：体内调 `WrittenBytecodeVerification.requireValid(...)`，no-assertion 判据看不见 |
| `HostIndexMemberCoverageTest#anExtraMemberIsAnAdditionNotAFailure` | `src/test/java/dev/unimute/preflight/host/HostIndexMemberCoverageTest.java:128` | `65a807354` | 同上：体内调 `HostIndexJarBuilder.verifyCoverage(...)`，不一致即抛 |

#### 待修（20 条，按「谁引入、归哪条线、怎么补」逐条登记）

| 条目 | 文件 | 引入提交 | 现状 | 归属 / 补齐方式 | 状态 |
| --- | --- | --- | --- | --- | --- |
| `FormatScope` | `convert/FormatScope.java:29` | `29459e566` | 生产零引用；`ForgeConverter:945` 只有一句注释提到它（注释不算消费） | L2 `convert/**`：接进转换或删 | 已补 `216235828` |
| `VersionBucket` | `preflight/host/VersionBucket.java:31` | `5b8539677` | 只有测试在建桶 | L3 `preflight/**`：选择路径改用同一实现，或降级成测试夹具 | 已补 `6d2ddc153` |
| `VersionTableLayers` | `preflight/host/VersionTableLayers.java:25` | `2dd299727` | 同上 | L3：同上一格 | 已补 `2a57af71f` |
| `BucketSelection` | `versions/BucketSelection.java:24` | `a0e560f15` | 选桶判断写好了，版本选择仍走老路 | L3 `versions/**`：接进 `hasLoader` 那条选择 | 已补 `6d2ddc153` |
| `BucketSelection#refusalMessage` | 同上 `:85` | `a0e560f15` | 拒绝话术无产出点 | L3：接拒绝路径 | 已补 `6d2ddc153` |
| `BootMain#EXIT_USAGE` | `boot/BootMain.java:65` | `a1b65590a` | 退出码常量只有测试读 | L6 `boot/**`：用法错误路径用它 | 已补 `69ff86dc2` |
| `TestFreezeSurface#Ratchet#withoutPackage` | `contract/TestFreezeSurface.java:71` | `d15544430` | 冻结清单棘轮只由测试用 | 主 `contract/**`：接进棘轮或删 | 已补 `bb094939c` |
| `CodeLabels#emptyOwnerCodes` | `failure/CodeLabels.java:1584` | `76aee0271` | 空 owner 话术无产出点 | L1 `failure/**`：接产出点 | 已补 `9f2370da8` |
| `ClassReferenceSweep#kindsOf` | `host/ClassReferenceSweep.java:486` | `98bf44ad2` | 三档判据没被判定结果读 | L5 `host/**`：接判定结果 | 已补 `70fac5d8a` |
| `LoaderIdentity#reload` | `host/LoaderIdentity.java:106` | `7b49609eb` | 身份垫片的 `reload` 无产品调用 | L5：接入产品路径或删除 | 已补 `dbd17620d` |
| `ArbitrationRefusals#criticalDependencyConflicts` | `host/arbitration/ArbitrationRefusals.java:57` | `40bbf5268` | `CRITICAL_DEPENDENCY_CONFLICT` 目前只在 javadoc 与 OPEN 清单里 | L5 `host/arbitration`：接拒绝路径 | 已补 `70fac5d8a` |
| `CapabilityMemberState#registerForEntity` | `host/patch/CapabilityMemberState.java:82` | `7785e8202` | **连按名的调用也没有**（另外三个 `forX` 有字符串消费，这条没有） | L5：接上或删 | 已补 `9cb438cc2` |
| `MethodFacts#invoked` | `inject/injectAt/HostScan.java:170` | `352357d82` | 基线树里也是零消费（`git grep -n '\.invoked(' c0afa16d2 -- src/main/java` = 0 命中），本轮因定位变化进「新增」；未实现项本身成立 | L4 `inject/**`：接判据或删 | 已补 `70fac5d8a` |
| `MappingLibrary#openDeclared` | `preflight/host/MappingLibrary.java:230` | `ce586c860` | 不给版本的打开入口没人用 | L3：接或删 | 已补 `70fac5d8a` |
| `MappingLibrary#resetNoticesForTest` | 同上 `:600` | `7169a4652` | 名字即测试复位钩子（有意为之），但按规则 test-only 要答「产品里谁消费」= 无 | L3：保留并在此登记，或收成包内可见 | 已补 `70fac5d8a` |
| `MemberLookup#fromTable` | `preflight/host/MemberLookup.java:147` | `578ba51ad` | 成员入口只有测试走 | L3：接产品或删 | 已补 `70fac5d8a` |
| `ProfileSpecs#hasLoader` | `preflight/version/ProfileSpecs.java:188` | `1cee84eba` | 版本线档案的加载器判断无产品读 | L3：接进选择 | 已补 `6d2ddc153` |
| `VersionTables#materialization` | `preflight/version/VersionTables.java:115` | `3b5d3c251` | 清单方法补回来了，生产没读它 | L3：接清单 | 已补 `6d2ddc153` |
| `AccessTransformerSurfaceMain#readJar`（silent-skip） | `preflight/host/AccessTransformerSurfaceMain.java:554` | `874533f1a` | 读 jar 后认不出的行静默跳过，无失败路径 | L3：认不出即失败或记缺口 | 已补 `81017d6ff` |
| `ModProjectionTables#companion`（silent-skip） | `preflight/host/ModProjectionTables.java:143` | `962065f79` | 伴表查找失败静默返回 | L3：同上 | 待补 |

#### 合并遗留（1 条，2026-12-19 主导者定：本批不做，登记为未实现）

| 缺口 | 影响 | 归属 | 补齐方式 | 状态 |
| --- | --- | --- | --- | --- |
| `FormatScope` 与 `LoaderClaims` 两处格式判断并存（只合并了 lowcode 子判据） | 同一件模组文件「按哪种格式装载」有两套判据：存在性（`FormatScope`）与证据级+平票固定序（`LoaderClaims`）。今天结论一致，但改一处不会提醒另一处 | L2 `convert/**` / `主` | **冻结批次内**删除 `FormatScope` 并重写 `LoaderClaimsTest#bothSubstantiatedUnderOneIdIsHybridAndPrefersForge` 那条断言，让证据级判据成为唯一一处 | 待补 |

**这批一条都不是本批（UNIM-235）引入的**：本批只动过 `build.gradle`、`adapt/identity/ForgeLineIdentity.java`、
`convert/LoaderClaims.java` 与两个 `src/test` 文件，在上述 28 条里 0 命中；反向地，本批让
`ForgeLineIdentity#isForge` / `#isNeoForge` 从 `[test-only]` 变成被生产消费（审计记为 FIXED 3 条）。

### 清单维护约定

1. **补完就改这一行**：状态写 `已补 <sha>`，并在同一行保留原缺口编号（编号是追溯用的，不许重排）。
2. **改归属要写明理由**：一行从 L5 挪到 L2，必须写「为什么不是原来那条线的未实现项」，否则下次还会被挪回来。
3. **清单不许装能力红以外的赌**：「这个功能没做」可以进清单；「等某层改了我这条断言就绿」不进清单，那是已知红清单（本文上半部分）。
4. **每轮收尾核对一次总数**：清单条目数 + 已知红清单条目数 必须等于「审计给出的总数 − 已补数」，对不上说明有缺口在传话里丢了。

---

## 垫片：Mixin 注入对象模型 20 条不予实现 + 6 条只差接线（2026-12-22 主导者裁定）

主导者裁定：本轮**维持「声明面 + 带码抛 + 登记为不支持」**，不实现 Mixin 的注入对象模型。理由与「唯一主导原则」一致：我们的注入在 `dev.unimute.inject/**` 的 IR 层做，复刻 `Injector`/`InjectionInfo` 那条状态机会算出**第二份写入点**，两份必然分叉。下面是裁定要求的三件事（逐条坐标 / 语料引用 / 若要做第一步是什么）。

### 一、清单：20 条不予实现 + 6 条只差接线（逐条坐标）

`Injector`（3）+ `InjectionInfo`（17）= **20 条裁定不做**；`UnimuteMixinTransformer` 那 6 条**不属于「不做」**——类本身已实现，缺的是 `setClassTransform` 的装配（见第三节第 1 步）。另有 `IForgeBlock#canSustainPlant` 1 条，见第四节。


**`org.spongepowered.asm.mixin.injection.code.Injector`**（注入器基类，3 条）

| 成员 | 坐标 | 签名（上游原文） |
| --- | --- | --- |
| `Injector` | `src/main/java/org/spongepowered/asm/mixin/injection/code/Injector.java:39` | `public Injector(InjectionInfo info, String methodName)` |
| `inject` | `src/main/java/org/spongepowered/asm/mixin/injection/code/Injector.java:50` | `public void inject(Target target, List<AbstractInsnNode> nodes)` |
| `invokeHandler` | `src/main/java/org/spongepowered/asm/mixin/injection/code/Injector.java:55` | `protected AbstractInsnNode invokeHandler(InsnList insns)` |

**`org.spongepowered.asm.mixin.injection.struct.InjectionInfo`**（注入器登记与写入点，17 条）

| 成员 | 坐标 | 签名（上游原文） |
| --- | --- | --- |
| `InjectionInfo` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:43` | `protected InjectionInfo(MixinTargetContext context, MethodNode method, AnnotationNode annotation)` |
| `InjectionInfo` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:49` | `protected InjectionInfo( MixinTargetContext context, MethodNode method, AnnotationNode annotation, String injectorType)` |
| `parse` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:60` | `public static InjectionInfo parse(MixinTargetContext mixin, MethodNode method)` |
| `register` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:94` | `public static void register(Class<? extends InjectionInfo> infoClass)` |
| `inject` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:99` | `public void inject()` |
| `prepare` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:104` | `public void prepare()` |
| `preInject` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:109` | `public void preInject()` |
| `postInject` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:114` | `public void postInject()` |
| `getInjectorAnnotation` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:119` | `public static AnnotationNode getInjectorAnnotation(IMixinInfo mixin, MethodNode method)` |
| `addCallbackInvocation` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:124` | `public void addCallbackInvocation(MethodNode handler)` |
| `getOrder` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:134` | `public int getOrder()` |
| `getRegisteredAnnotations` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:139` | `public static Set<Class<? extends Annotation>> getRegisteredAnnotations()` |
| `getTargets` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:144` | `public Collection<Target> getTargets()` |
| `isValid` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:149` | `public boolean isValid()` |
| `getClassRef` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:154` | `public String getClassRef()` |
| `getTargetClassRef` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:159` | `public String getTargetClassRef()` |
| `getTarget` | `src/main/java/org/spongepowered/asm/mixin/injection/struct/InjectionInfo.java:164` | `public TargetClassContext getTarget()` |

**`org.spongepowered.asm.mixin.transformer.UnimuteMixinTransformer`**（Mixin 变换器（我们自己的实现），6 条）

| 成员 | 坐标 | 签名（上游原文） |
| --- | --- | --- |
| `transformClassBytes` | `src/main/java/org/spongepowered/asm/mixin/transformer/UnimuteMixinTransformer.java:90` | `public byte[] transformClassBytes(String name, String transformedName, byte[] bytes)` |
| `transformClass` | `src/main/java/org/spongepowered/asm/mixin/transformer/UnimuteMixinTransformer.java:106` | `public boolean transformClass(MixinEnvironment environment, String name, ClassNode classNode)` |
| `reload` | `src/main/java/org/spongepowered/asm/mixin/transformer/UnimuteMixinTransformer.java:127` | `public List<String> reload(String mixinClass, ClassNode classNode)` |
| `computeFramesForClass` | `src/main/java/org/spongepowered/asm/mixin/transformer/UnimuteMixinTransformer.java:132` | `public boolean computeFramesForClass(MixinEnvironment environment, String name, ClassNode classNode)` |
| `generateClass` | `src/main/java/org/spongepowered/asm/mixin/transformer/UnimuteMixinTransformer.java:137` | `public byte[] generateClass(MixinEnvironment environment, String name)` |
| `generateClass` | `src/main/java/org/spongepowered/asm/mixin/transformer/UnimuteMixinTransformer.java:142` | `public boolean generateClass(MixinEnvironment environment, String name, ClassNode classNode)` |

每条的行为：调用即抛 `UnsupportedOperationException`，消息带码与成员名（`InjectionInfo#…` / `Injector#…`），不返回空集合或 null——空集合会让「一次都没匹配到」与「我们根本没算」看起来一样。

### 二、它们在语料里被谁引用（45 件真实制品的字节码扫描，2026-12-22）

扫法：逐个 jar 读 `.class`，在常量池里搜内部名（脚本 `~/.capy/work/corpus_refs.py`，只读、不起 JVM）。

| 类型 | 引用它的制品 | 处数 |
| --- | --- | --- |
| `org/spongepowered/asm/mixin/injection/struct/InjectionInfo` | **0** | 0 |
| `org/spongepowered/asm/mixin/injection/code/Injector` | **0** | 0 |
| `org/spongepowered/asm/mixin/transformer/UnimuteMixinTransformer` | **0** | 0 |
| `InjectionInfo$AnnotationType` | **0** | 0 |
| `org/spongepowered/asm/mixin/transformer/IMixinTransformer` | 1（embeddium-0.3.31+mc1.20.1.jar） | 2 |
| `org/spongepowered/asm/mixin/extensibility/IMixinConfigPlugin` | 15（architectury、create、iris、sodium、oculus、lithium、krypton、modernfix、embeddium、BadOptimizations、PuzzlesLib、Steam_Rails、车万女仆 …） | 26 |

结论两条，都影响后续排期：
1. **这 21 个成员在 45 件里一处引用都没有**——它们不是当前通过率的障碍。真正被引用的是 `IMixinConfigPlugin`（15 件）与 `IMixinTransformer`（1 件），那两个类型的成员是另一批，不在本小节里。
2. 因此「先做注入对象模型」的收益为 0；而「接上 `setClassTransform`」的收益不为 0（见第三节第 1 步），但它属于 `IMixinTransformer` 那条链，与本小节的 21 条不是同一件事。

### 三、如果要做，第一步是什么

1. **先把变换钩子接上，而不是先写对象模型**：`UnimuteMixinTransformer#setClassTransform` 在产品代码里**零调用点**（`grep` 全仓只有声明），于是 `transformClassBytes` 等 6 个成员今天恒抛——实现是好的，缺的是装配侧注册。接线归 L4/L5（装配器在建立注入管线之后调用一次）。
2. **再定「自定义注入器」的登记面**：`InjectionInfo.register(Class)` + `@AnnotationType` 是一张「注解类型 → 注入器类」的表。要做就得让**我们的**注入引擎在解析 `@Inject` 家族时按 annotationClass 查这张表，而不是让垫片自己算写入点。没有消费者之前不建表——建了没人读，就是「看起来对的换绿」。
3. **最后才是那 17 个读取器**（`getTargets`/`isValid`/`getClassRef`…）：它们只有在第 2 步的引擎真的持有「这次注入的写入点」之后才有正确答案，早做等于编。

### 四、同一批里另一条要裁定的（不是 Mixin）

`net.minecraftforge.common.extensions.IForgeBlock#canSustainPlant`：上游是 **abstract**，真正的实现在 Forge 对 `Block` 的补丁里（我们没有成员补丁面），所以「按上游语义实现」要先裁定「vanilla `Block#canSustainPlant` 该返回什么」。在此之前保持带码抛，不返回 `false` 冒充「这个方块不养植物」。

状态：**待补**（本批按裁定不做；引用数 0 的那 21 条不是通过率的障碍，排在 `IMixinConfigPlugin` 之后）。

## CoreMod 引擎整块 deferred（2026-12-27 主导者裁定）

- 结论：Forge 1.20.1 的 coremod 引擎（`CoreModEngine` / `CoreModTracker` 这一整块）**不做实现**，只保留壳与签名，调用按既有带码拒绝路径返回（`SHIM_MEMBER_UNIMPLEMENTED`），不返回假值。
- 原因：Forge 1.20.1 的 coremod 默认依赖 Nashorn 执行 JavaScript（JDK 15 起已移除，本机与 CI 均为 JDK 21），而 1.20.1 生态实际走的是 Mixin；单独引入 JS 引擎的收益低于维护成本。
