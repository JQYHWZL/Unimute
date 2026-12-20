# Unimute

> English: [README.en.md](README.en.md)（同一批数字，同一份事实；不是逐句翻译）

Unimute 是一款独立实现的 Minecraft 模组加载器。它不去启动 Fabric、Forge 或 NeoForge，而是把这三家的**模组文件当成输入格式**读进来，翻译成统一的中间表示 UMIR，再由自己的宿主类加载器执行。

由此有三条定义，不是实现细节：

- **三种上游加载器都只是输入格式。** Unimute 读的是它们的描述符（`fabric.mod.json`、`META-INF/mods.toml`、`META-INF/neoforge.mods.toml`）；它们的 jar 只当参考数据用（描述符、API 签名、映射表）。**运行期 classpath 上没有任何上游加载器的 jar**，启动入口也不是它们的（选中 Forge `BootstrapLauncher` 或 Fabric `KnotClient` 一律拒绝，给码 `BOOT_LOADER_PROFILE_REFUSED`）。
- **对外界面由 Unimute 作答。** 启动画面、窗口标题、模组列表、日志品牌都是 Unimute 的。看到 Forge 的加载动画、Forge 的模组屏或 Fabric 的 knot 启动器，按缺陷处理。
- **加载器身份查询由 Unimute 回答。** `Platform.isForge()`、`FabricLoader.getModContainer()`、`Loader.isModLoaded()` 这类调用，按模组的**来源格式**作答（Forge 模组文件答 Forge、Fabric 模组文件答 Fabric），因为模组会照自己的代码路径分支。这是 Unimute 提供的兼容垫片，不是把判断权交回上游。

上游加载器定义的类型（`net.fabricmc.api.ModInitializer`、`net.minecraftforge.eventbus.api.Event`、`org.spongepowered.asm.mixin.injection.callback.CallbackInfo` 等）由 Unimute 在 `src/main/java/net/fabricmc/**`、`net/minecraftforge/**`、`org/spongepowered/**`、`org/apache/logging/**` 下自己实现，因为模组字节码的描述符里带着它们。垫片按上游语义实现，不按「能加载就行」。

本文只讲**今天是什么样**。凡是还没有证据的地方，写「未验证」而不写「应该可以」。每个数字的取法都在 [`docs/current-state-sources.md`](docs/current-state-sources.md)：写不出命令的数不进本文。

## 本文的几个说法

本文面向玩家与模组作者，下面这几个说法第一次出现就按这张表理解。

| 本文用的词 | 人话 |
| --- | --- |
| 模组文件 | 一个模组 jar——玩家放进 `mods/` 的那种文件 |
| 测试模组 | 我们用来做测试的那 45 个真实模组 jar |
| 还没实现的功能 | 某个注解、某个声明、某个配置键我们还没做 |
| 未实现项清单 | 这些还没实现的功能的清单；目标是归零，不是「可以接受」 |
| 转换阶段（计划阶段） | 只读 jar、翻译并算计划，**不**把它装进游戏 |
| 装载阶段 | 真的装进我们的宿主（不启动游戏），看有没有东西没生效 |
| 注入阶段 | 改写模组与原版字节码那一步（Mixin 那一类） |

## 两种读数：转换阶段与装载阶段分开摆

同一批 45 个模组有两件事必须分开放，**缺任何一边都会被读成「可用率」**：

| 阶段 | 无条件分母 | 口径 | 读数（日期） | 数据来源 |
| --- | --- | --- | --- | --- |
| 转换阶段（计划阶段：转换 + 预检，不装载；`gaps` 里含注入阶段与补丁阶段未完成项） | 45 | `gaps==0` 的件记 `PLAN_OK` | 干净 4 件 / 带缺口 25 件 / 我方整件拒绝 1 件 / 整件拒绝 15 件（CI 切成「依赖缺失 8 + 模组缺陷 7」，后者那 7 件的类别标签已知是错的，逐件解码都是依赖缺失，见下一节）（2026-12-20） | CI run `50597380559` / head `19c9b230`，`batch acceptance (plan face)` 作业打印的分类行（数字原样，标签见 run）；取法见 [`docs/current-state-sources.md`](docs/current-state-sources.md) §三 |
| 装载阶段（真装配，不启动游戏） | 45 | `PASS(load)` 且零缺口 / 进入运行期但仍有未生效明细 / 装配阶段被拒 | 全生效 **0** 件 / 进入运行期但带未生效明细 **30** 件 / 装配阶段被拒 **15** 件（2026-12-20） | CI run `50597380559` / head `19c9b230`，同一发 `load-side acceptance` 作业打印的分类行（`loader-dist` sha256 `f965f885…`，测试模组清单 `65a19912…`）；口径与复算见 [`docs/current-state-sources.md`](docs/current-state-sources.md) §三之二 |

三句必须一起读：

1. **两种判定不合成一个通过率。** 转换阶段干净 4/45 说的是「算得干净」，装载阶段全生效 0/45 说的是「装上了且零缺口」。任何一边单独出现，读者都会把它读成「这一批大多数能用」——所以本文不单独引用任一边。
2. **两种判定各自成对，跨树不许相减。** 转换阶段与装载阶段是同一发 CI 里的两个作业（run `50597380559`），但上一次装载阶段读数（run `49551657526` / head `e4fe5c49`，2026-12-15）是 1 / 28 / 16——它用的是另一份测试模组清单（`67d2c544…`）与另一只 `loader-dist`（`a8b091…`）。**两个数不能相减当趋势**，只能说「另一棵树上是那个形状」。
3. **带缺口的不算通过。** 无论哪一边，只要还有没实现的部分，就算加载器自己没做到，不进任何通过率的分子。

**`mods=none` 的启动证据只证明启动链路，一个模组都没装。** 沙箱那一发（run `49551685264` / head `e4fe5c49`，2026-12-15）的报表是 `artifacts:[]`、`clientDeclarations.mods:[]`；它证明的是「1.20.1 在隔离目录里起得来、走到主循环（`verdict=RAN_HANDOVER`、`main_exceptions=0`、`atlas=12`、`spawn=35`），而这一发是由该次 CI 用 `entry-jar.sh` 打出的入口 jar 启动的（作业日志 `UNIMUTE_BUILD … source=entry-jar`、`--entry-jar dist-entry.jar`）」。**它不能用于任何「模组能跑」的判断**，也不能替代上面 45 件的装载阶段读数——启动链路能拉起来，和「这个仓库有没有可玩版本」是两件事。

## 支持的三种输入格式

一个模组文件按哪种格式装载，由它带哪份描述符决定；一个 jar 可以同时带多份（这 45 个测试模组里 4 个如此），判完主描述符，其余只读作佐证。

| 输入格式 | 描述符 | Unimute 答的加载器身份 |
| --- | --- | --- |
| Fabric | `fabric.mod.json` | `fabricloader` 0.15.11（0.15.x 线）；Fabric API 0.92.2+1.20.1（0.92.x 线） |
| Forge | `META-INF/mods.toml` | `forge` 47.4.28（47.x 线） |
| NeoForge | `META-INF/neoforge.mods.toml` | `neoforge` 47.1.0（47.1.x 线） |

**这些数字只有一个来源：[`contracts/version-identity.json`](contracts/version-identity.json)。** 版本区间求值取它，`Platform#getVersion()` / `Loader#getVersion()` 这类垫片也取它——两处各写一份号，迟早会出现「身份答 47.4.28、区间按另一个号比」的错配。本文只引用，不复制判据和取值依据。

两点照实说：`neoforge` 的 47.1.0 表示 1.20.1 一代的 NeoForge（那时它仍以 `net.neoforged:forge` 发布、沿用 Forge 编号），**没有用真实的 1.20.1 NeoForge 客户端 jar 验证过**；表里的号是**身份回答**，不是 API 承诺，`fabric` 那一行尤其如此——模组真去调 Fabric API 的类时，缺的是垫片，不是版本号。

## 版本线：只有一条线在跑，其余是表和号

**产品能服务的版本只有 1.20.1。** 这不是判断，是索引里只有一行：`src/main/resources/dev/unimute/version/profiles/index.json` 只登记 `1.20.1`，`MappingProfile.forVersion` 查不到就带码拒绝，不兜底成 1.20.1。

| 版本 | 符号表 | 映射表 | 宿主索引 | 真实产物 | 档 |
| --- | --- | --- | --- | --- | --- |
| 1.20.1 | 有（mojmap，32979 行类、96612 行成员） | `libs/maps/` 五张 | 不落地，装配时从真实客户端 jar 现建 | 45 个测试模组的目标版本；沙箱启动（`mods=none`，不装模组）也只验这一版的启动链路 | **已实现** |
| 1.21.1 | 有（mojmap，34633 / 111338） | `libs/version-tables/1.21.1/maps/` 三张 | 清单里两条，`index.kind=SKELETON`（只有签名与成员表，没有方法体） | 一件都没跑过 | **只有表和号** |
| 26.1、26.4 | 无 | 无 | 无 | 无 | **计划** |
| 26.3-snapshot-2 | 有（唯一随仓的那张，41999 / 145697） | 无 | 无 | 无 | **只有表** |

跨版本的设计是「版本是数据，不是分支」：一份**版本档案**用固定的一组键描述一个 MC 版本（模组文件侧命名空间、运行期命名空间、重映射是 `required` 还是 `identity`、客户端映射表该有还是没有、加载器编号到 MC 版本的对照），新增一个版本是加一份档案，不是 fork 分支。`libs/version-tables/profiles/` 下已有 `1.21.1.json` 与 `26.4.json` 两份**写好但还不能服务**的档案，它们不在 classpath 上、产品侧零读者——那个目录自己会说明「加一版」的三步。

版本表的记录：`libs/version-tables/manifest.json` 登记 54 条，磁盘上只有 3 张（`1.20.1`、`1.21.1`、`26.3-snapshot-2`，都是 mojmap），其余 51 条带 `absent` 键写明「未随仓」。7 个早期版本（1.13–1.14.3）只有混淆名，`member.judgeable=false`，成员级不可判——Mojang 官方映射从 1.14.4 才开始提供，所以这不是缺活，是那一代根本没有可比的名字。

三个数今天是对齐的：`knownVersions` 记 `1.20.1`、`1.21.1`、`26.1`、`26.3-snapshot-2` 四个号，`minecraftVersions` 也是这四行，`versionLines` 两行（1.21.1 与 26.3-snapshot-2），磁盘上的表正是 1.20.1 / 1.21.1 / 26.3-snapshot-2 三张。**26.1 是唯一一个「登记了、但没有表」的版本**，它那一行按 `clientMappings=absent`、`remap=identity` 写成占位，依据栏写的是「依据为空」而不是编一个来源——「知道它长什么样」和「有它的字节」在数据里是两个值。

## 判定只按宿主形状与证据，不按模组身份

这是本项目的一条红线，落地成独立契约条款（`contracts/clauses.json` 的 `CLS-033`），由构建期规则 **SC011** 强制：

- 产品匹配路径里出现测试模组集合中的模组 id 或模组名、并据此改变判定，**构建期直接失败**。匹配位置包括 `==`/`!=`、`equals`/`contains`/`get` 一族、`Set`/`Map` 形态的名单、`switch` 的 `case` 标签。消息文案、日志、javadoc 里写某个模组叫什么不算缺陷——说得出名字不等于据此改变判定。
- 理由写在那条条款里：判据一旦变成「我认得这个名字」，就会从「字节呈现出什么」滑到「作者记得哪些模组」，而记得的与没记得的之间没有可审计的边界。没记得的难啃模组文件会被静默当成正常件，或者反过来被当成缺陷——后一种会把加载器的未实现项洗成模组的问题。
- **确需按身份分支的事实只有一种合法形态**：写进带来源指纹的数据表 `dev/unimute/plan/ModIdentityBranch`。每个条目必须同时给发布模组文件的 `sha256` 与一条可独立复核的字节证据（哪个描述符的哪个键、或哪个类的哪条注解落在宿主哪个类上），缺一项 SC011 与构造器都拒。今天这张表有 5 条（sodium、iris、embeddium、rubidium、oculus），都是「替换了渲染管线」这类没有宿主形状可判的事实。
- **这条规则不开第二条豁免通道**：`@ExplicitAbstain` 对 SC011 无效。身份分支要么有证据、要么没有，弃权标注本身不是证据。

代价照实说：这张表是 `coverage=known-only`，摘要里固定带这一行——名单之外的渲染管线替换者不会被认出来，它们的注入按普通宿主形状去解，解不动就如实记缺口。

## 能力：三档分开写

三档的定义：

- **已实现**——代码在，且有至少一条能指到真实输入的用例或读数；
- **如实降级**——做不到的那一档不假装过了，摘要或清单里有一行说明「这次没判过」，且不因此改变判决；
- **未验证 / 计划**——代码没有，或者代码在但没有任何真实输入跑过。

### 静默错误五条 P0

这一批指的是「编译过、加载不报错、但结论是假的」那一类：判据恒真、恒假、拿到空输入、有实现没入口、有产出没人读。逐条的码与读数在 [`docs/known-gaps.md`](docs/known-gaps.md)。

| P0 | 今天的样子 | 档 |
| --- | --- | --- |
| 重复注册检测 | 拆成两段：**计划期**解不出 `registryKey#id`（注册项标识符在类文件里是运行期值），这一行照实写 `uniqueness.facts=0 state=not-collected units=… sites=…` 并注明「判决读数在启动摘要里」；**判决**挪到入口点之后，由 `host/RegistrationUniqueness` 把「落地前声称的注册项」与「运行期读回的实际差集」合起来判一次，重名走 `REGISTRY_DUPLICATE` 并点名两侧完整 id | 已实现（判决路径）；真启动时的 `state=collected` 读数未取到 |
| 装载顺序第 1 档 | `host/LoadOrderFacts` 回答「是否注册进原版注册表 / 是否覆盖原版数据」，摘要出 `load-order tier1 artifacts=… yes=… no=… unknown=…`；`unknown` 能被数出来 | 已实现 |
| 注入返回值强转 | `inject/injectAt/ReturnConversion` 是唯一判据，参数改写与 `@Redirect` 两处共用：同型不写指令，宽化补转换，引用型补 `CHECKCAST` | 已实现 |
| 映射表随发行包 | `build.gradle`：写指纹清单 `META-INF/unimute-maps.properties`、把表放进 `META-INF/unimute/maps/`，再由 `verifyShippedMaps` 这一份判据核条数与逐份 sha256——`jar` 收尾核一次，`verifyShippedArtifacts` 对真正出货的三只产物（`build/libs`、`build/loader-dist`、`dist/unimute-boot-*.jar`）再核一次，不一致直接 fail；读数打在 `JAR_MAPS_COUNTS` 一行里 | 已实现（`build/libs/*.jar` 上复算未取到） |
| Forge 系身份 | `LoaderClaims.select` 调 `ForgeLineIdentity`，摘要出 `identity family=forge-line …`；三条判据都不中时记 `LOADER_FAMILY_AMBIGUOUS` 并归缺口，不默认成 Forge | 已实现 |

### 其余已实现的能力范围

**事件投递。** `ForgeEventFactory` 里有 101 个投递方法（`public static` 且方法体里真的 `post`），其中 24 个在别的文件里有调用方；被投递的事件类型 92 个，其中 19 个至少有一条可达的投递路径。`host/PostedForgeEvents` 维护两张表：15 条「我们真的投过」（每行带投递点的 `文件:行`），1 条「我们不代投递」（原因写在行里）。「投递点存在」与「投递点可达」是两个判据，两表由用例双向钉住。

**访问放宽（AW）判定档真的出数。** `JarInjectionTargetRegistry#accessOf` 用 `AccessWidenerView.of` 判「这个成员是否被这个模组放宽过」，`WIDENED` 不再是算得出来但没人读的一档。按 `docs/known-gaps.md` G-19 记录的 sha：lithium 30 条声明得 12 个 `WIDENED`、architectury 366 条得 128 个，与「不交出声明」的对照组 0 形成对照。

**资源包监听器（客户端那半）。** 模组登记的监听器由 `ReloadListeners` 收着，`ReloadListenerFanout`（原版 `class_3302` 的实现，一个实例、每次重载都并）**并入原版重载列表**，登记事件在第一次重载的 HEAD 投一次，派发行是 `resource-reload kind=client …`。服务端那条是另一条重载管线，`ForgeEventFactory#onResourceReload` 全仓 0 调用，**仍然登记不上任何服务端监听器**。

### 未验证

- **端到端游戏内验证没有成立。** [`KNOWN-ISSUES.md`](KNOWN-ISSUES.md) 第 1、2 条：有一次端到端启动走到了世界生成、存档与玩家进档，随后在渲染初始化崩（`AbstractMethodError`，接口名没有传播到实现类）；那一次的日志没有入库，「当时是谁把游戏拉起来的」也没记录，所以它不是「我们的宿主跑到了世界」的证据；整合树头上还有一条更早的方块注册期 `NoSuchMethodError`。所以本仓库现在**没有可玩版本**，也不声称稳定。
- **模组入口点执行未证明。** 发行件日志里只有 `entrypoints deferred pending=1`，没有 `entrypoint reached`。
- **注入生效性没有运行证据。** 五类原版注解（`@Inject` / `@Redirect` / `@ModifyArg` / `@ModifyVariable` / `@Overwrite`）的解析与落点生成在 `inject/**`，「字节码真的被改写并在游戏里生效」还没有实测结论。`@ModifyArgs` 与 MixinExtras 注入族仍按还没实现的功能登记，码见 `docs/known-gaps.md`。
- **渲染组（Sodium / Iris / Embeddium / Oculus）、机械动力（Create）、车万女仆都没有在游戏里单独跑过。** 它们只有转换阶段与装载阶段的判决结果（见开头那张表与下一节），**没有**游戏内运行结论——「算得出来」与「装进去了」都不等于「跑起来崩不崩」。
- **注入阶段三处接线缺口（已定位，修复项，未完成）。** 跨模组落点（A 模组文件的注入落在 B 模组文件声明的宿主类上）、Mixin plugin 的否定判定（config 里的 `plugin` 读得进来，plugin 说「这份配置别用」没有接到装载决定）、优先级的三种写法（`@Mixin(priority=)`、config 的 `priority`、config 的 `mixinPriority` 都进得了排序键，排序没有用于装配顺序）。这三处此前的结局是同一个坏形状：**清单记了「已应用」，字节却没有装上**——记录上写着生效、运行期没有，是最坏的一种假绿。修完之前，注入相关的「已应用」读数都不能单独当生效证据。
- **垫片覆盖范围远没有补齐。** 逐类核过上游 API 范围 4615 个类，我们有 1098 个，缺 3517；成员级缺口 1480 条（其中 930 条待补），另有 246 条「上游没有、我们多给」的公开成员（其中 89 条未处置）。运行期摘要能报 `shim.face.classes=… state=present` 与 `shim.coverage covered=P/T`（点名缺哪个成员），但覆盖面本身是这个小头。
- **资源包监听器（服务端）没有派发点。** 见上。

### 计划

- 按运行期检测到的客户端版本选档案（今天产品路径上只有 1.20.1 一份档案）；1.21.1 要先补 Fabric 那一路的 intermediary 表、自己的 AT/补丁阶段，再谈产物。
- 26.x 只登记了「知道它长什么样」（26.1 起客户端不再混淆，用 `remap=identity` 表达成普通档案），没有垫片、没有索引、没有任何模组文件。答一个还没实现的版本，比答「不支持」更糟，所以这一档不进任何求值。
- 在真实启动里取到 `uniqueness.facts=<n> state=collected` 那一行。判决路径已经在（见上面 P0 表），缺的是一次有真实模组文件的启动读数。

**不给日期承诺。** 上面每一条的消解条件都写在 `docs/known-gaps.md` 的对应 G 条目里。

## 拦截能力：45 个真实模组的判决（转换阶段细节）

**这一节是上面「两种读数」表第一行的展开**：口径是转换阶段（计划阶段），不装载。装载阶段那一栏（全生效 0 / 带未生效明细 30 / 装配阶段被拒 15）在开头那张表里，两栏不许合并成一个数。

判据只有一个数：**该模组文件 `artifact … gaps=0`**。转换阶段、注入阶段、补丁阶段里没做的部分都按每个模组文件并进这一个数，脚本只读它，不再从日志行重算。

最近一次出这一栏读数的运行（run `50597380559` / head `19c9b230`，2026-12-20）上，`batch acceptance (plan face)` 作业的原样输出是：

```
PLAN_OK=4 PLAN_PARTIAL=25 REFUSED_OURS=1 REFUSED_MOD=15 DID_NOT_RUN=0 NOT_MEASURED=0 other=0
```

同一组五个数在更早一次全绿的 `main`（提交 `ecfa81fdf0`，CI 运行 `50488326870`，2026-12-19）上也一样，那次的原样行是 `ACCEPTANCE_BATCH group=all total=45 PLAN_OK=4 PLAN_PARTIAL=25 REFUSED_OURS=1 REFUSED_MOD=15 DID_NOT_RUN=0 NOT_MEASURED=0`。

读法：

| 判决 | 件数 | 含义 |
| --- | --- | --- |
| 干净（`PLAN_OK`） | 4 | `gaps=0`，进通过率分子；这一步没有装载，所以不叫「跑通」 |
| 带缺口（`PLAN_PARTIAL`） | 25 | 计划算得出来，但 `gaps>0`（转换、注入、补丁三个阶段都有没做完的部分）。这一步**没有装载**，所以不写「进了运行期」；按本项目口径记 **REFUSED（加载器自己没做到的部分）**，**不进分子** |
| 整件拒绝（CI 类别：模组依赖缺失 `REFUSED_MOD_DEPENDENCY`） | 8 | 逐件解码的码是 `DEPENDENCY_MISSING`：模组声明的必需依赖（create、fabric-api、balm 等）不在同一个加载集合里 |
| 整件拒绝（CI 类别：模组缺陷 `REFUSED_MOD_DEFECT`） | 7 | **这个类别标签是错的**：这 7 件逐件解码的码同样是 `DEPENDENCY_MISSING`（`first-code` 与 `structural` 两列都是它），是判分脚本在无码时按「模组缺陷」兜底记的。修判分脚本之前，这 7 件的类别不能引用 |
| 整件拒绝（加载器侧） | 1 | oculus 的注入目标成员「解析不到，且我们证明不了它不存在」，归我方没实现的部分 |

**这一栏只列 CI 打印的五个类别，不给折算比率。** 理由有两层：一层是这 15 件在 CI 里被切成两个类别（8 件依赖缺失、7 件「模组缺陷」），把它们当成同一性质相加就已经不对；另一层是那 7 件的类别标签本身错了——逐件解码的码都是 `DEPENDENCY_MISSING`，标签是判分脚本的空码兜底，要修脚本才谈得上归位。

要做比率，得先把这 7 件重新归位，并写明分母（全部 45 件）、分子（哪些件、为什么算「非我方问题」）与被排除的件；在那之前本文给不出一个诚实的分母与分子，所以不给。`plan_ok_rate=0.0889` 是 CI 自己打的，指计划阶段下 `PLAN_OK` 占比，与本节的换算无关，也不描述能不能用。

另有 1 件（c2me）在那一发里记了冲突（`MIXIN_SLOT_EXCLUSIVE_CONFLICT`：同一件模组文件的两条 `@Overwrite` 撞同一个槽）却仍判「带缺口（`PLAN_PARTIAL`）」。这条已经改了：预检对「同一文件内两条整段替换抢同一个插槽」当场拒绝，理由写清「后一条会把前一条的实现整段丢掉，同一件里无法按顺序叠加」，并且要求该模组文件单独存在时预检能过（证明冲突只在两条同时在场时成立）。上面那组数是改之前的读数；改之后本次运行仍是 25 件 `PLAN_PARTIAL`，逐件名单以 `judge-summary-latest` 产物为准，本文不代它宣称哪一件变了。

**本文只有一种说法：** 还没实现的功能（注解、声明、配置键）是加载器自己的问题，不是免责。`gaps>0` 的模组文件在报表里单列一栏，那一栏的目标是**归零**，不是「可接受」；只有四类算非加载器问题——模组冲突、模组重名、重复模组、不正常依赖，而且每一条都要写出「哪个模组文件、和谁冲突、冲突的 id 或依赖是什么」。冲突类问题一律显式拒绝并停止，不做「先到者胜」或软化降级。

## 归因：三桶、主仪表与三条反虚低判据

跑批产物逐件带一个归因值，`LoaderMain` 逐件印 `attrib=` 后面跟三个取值之一（加载器自己没做到 / 模组缺陷 / 冲突），末尾一行 `attrib-summary … our_debt_ratio=`。折法只写一处（`failure/DashboardBucket`）：

| 归类桶 | 仪表三桶 |
| --- | --- |
| 还没实现的功能 / 加载器自缺陷（做错了） / 加载器缺陷（不变量被破坏） / 环境 | **加载器自己没做到** |
| 模组缺陷 | 模组缺陷 |
| 模组冲突 | 冲突 |

**主仪表是「加载器自己没做到的拒绝率」，看的是它随测试模组集合变难怎么走，不是它越小越好。** 换掉旧仪表的原因是它能被刷：项目的策略是「不支持就带码拒绝」，任何一件难啃的模组只要被拒掉就不再出现在通过率里；如果它的拒绝还能被记成「模组缺陷」，仪表就会随着测试模组集合变难而**变好**。三条判据把这条路堵死：

1. **证据不足一律算我们的**：残余归因的默认档是加载器自己没做到，所以「说不清是谁的问题」不会变成「模组的问题」；
2. **缺口优先**：一件模组文件只要带缺口（`gaps>0`）就是加载器自己没做到，哪怕它同时被一条模组缺陷拒绝——两条记录都在，仪表只数「这一件里有没有加载器的问题」；
3. **两张表打架也算我们的**：同一个码，产出点算出的归属与码表统计桶折成三桶后不一致时，一律算加载器自己没做到并记 `disagreements`（不许挑对我们有利的那一行）。

统计口径：按**件**计数（不是拒绝条数，一件背五条拒绝也不能顶五件）；分母是**全部已判决件**（含干净通过）；没有判决行的件不进分母——「没跑起来」既不是通过、也不是任何一桶。分母为 0 时写「未取到」，不写 0.0。

一条命令从产物算三桶件数与占比：

```bash
python tools/batchload/buckets.py <产物文件>          # 人读
python tools/batchload/buckets.py --json <产物文件>   # 机器读
```

这个脚本只计件、不重判归属：产物缺 `attrib=` 字段记「未取到」（退出码 3）、被拒或带缺口却写着 `attrib=none`（4）、产物自述与实算不一致（5）——三种都是拒绝出数，不猜 0。

**身份特例条数降为副仪表。** 「产品里有多少条按模组身份分支的条目」只数 `ModIdentityBranch` 那张表的行数，它是可见性指标，不是主仪表：它可被「把难件全拒掉」刷低——拒掉的件根本走不到身份判定，特例条数自然不涨，而主仪表会同时恶化。所以两条并读，任一条单独下降都不算好转。

## 覆盖率：无条件分母、门槛，与今天的读数

任何比例都按同一个形状给：**分子是命中条数，分母是这一批全部引用条数（无条件），并写明门槛**；解析失败**计入未解析那一侧**，既不算命中，也不当成「目标不存在」。

映射命中（成员引用能不能落到宿主成员上，口径是**注入阶段的成员投影**，不装载、不启动）今天的读数：

| 项 | 值 |
| --- | --- |
| 命中的成员引用 | 6696 条 |
| 有宿主映射可比的引用 | 6842 条（命中率 **97.87%**） |
| 逐件满命中的模组文件 | 42 件有 refmap 引用的模组文件里 23 件 |
| refmap 引用总数 | 7604 条 |
| 没有 refmap 的模组文件 | 4 件（其余的在嵌套包里） |

这张表里的两个「件数」口径不同：一个按「有 refmap 引用的模组文件」，一个按「模组文件里有没有 refmap 文件」，所以不加总、也不互相校验。

门槛写在同一张表旁边，不做「看起来不错」的隐式判断：命中率的分母只收**有宿主映射可比**的引用，不含拿不到表的那些；拿不到表的引用单列在「未解析」一栏，不与命中混算。这一栏的数是本条线的读数，**读数日期未记录**（本机没有能重算它的命令，要跑一次带注入阶段的装载），取法记在 [`docs/current-state-sources.md`](docs/current-state-sources.md) §八；按本文规矩，这个 97.87% 只描述注入阶段的成员投影命中，不是装载阶段也不是可用率。

**关于「能不能全部解析」这类上限判断，本文只写一句：当前样本内未发现不可解项。** 不写「全部可解」——检测器今天还没覆盖三处：`invokedynamic` 的引导参数、`lambda`/匿名类的合成方法、泛型桥接方法。这三处的引用即使指向真实成员，也不会被当命中计数，所以「样本内没发现不可解」不等于「没有不可解的」。

## 健壮性：45 个玩家意外场景

口径只有一句：**不能崩、必须有判决行、必须说得清**。路径里有中文和 emoji、下到一半断网、jar 被改名、堆只有 16 MB、系统时间是 1970、跑到一半被强杀——都被当成一等场景（`docs/robustness-scenarios.md`，复现用 `scripts/robustness/run-all.sh`）。

最近一次完整读数的结局分布（提交 `da843491c`，2026-12-19；读数文件 `~/.capy/artifacts/captain-p1knad/logs/robustness-final-merged/results.tsv`，取法见 [`docs/current-state-sources.md`](docs/current-state-sources.md) §四）：

| 结局 | 件数 |
| --- | --- |
| 带码拒绝 | 18 |
| 通过（`PASS`；这 15 件全部是「通过但有缺口」，没有一件 `gaps=0`） | 15 |
| 参数错（退出码 2，有一行明文） | 6 |
| 被打断（`KILLED`，不参与拒绝/崩溃统计） | 2 |
| 本机构造不出（记「未取到」，不拿别的场景顶替） | 3 |
| 没跑起来（装载中删掉 jar，退出码 3 且无判决行——按口径不记成「被拒绝」） | 1 |
| **崩溃** | **0** |

一句话：45 个意外场景里没有一次「加载器自己崩了」，每一个跑起来的场景要么有判决行、要么有一行参数错说明；没跑起来的那 1 个照实记「没跑起来」。

## 构建与验证

**CI 是唯一的构建。** [`.github/workflows/ci.yml`](.github/workflows/ci.yml) 跑在 GitHub 的 runner 上（`ubuntu-latest`，Temurin JDK 21）。本机不构建：16 GB 物理内存、约 4.3 GB 分页文件的机器上多开 gradle 会以 `Native memory allocation (malloc) failed … Chunk::new`、`daemon disappeared unexpectedly` 或 `os::commit_memory … DOS error 1455` 收场——那是提交额与句柄耗尽，不是代码红，重试只会更糟。所以**编译、静态检查、测试、判定环节全部只看 CI**，判绿要 run id + sha + 作业结论，谁嘴上的绿都不算。

`build` 作业跑的就是下面两条，逐字：

```bash
./gradlew --no-daemon --max-workers=2 \
  -Dorg.gradle.jvmargs="-Xmx1500m -XX:MaxMetaspaceSize=512m" \
  compileJava compileTestJava staticCheck
```

```bash
./gradlew --no-daemon --max-workers=2 \
  -Dorg.gradle.jvmargs="-Xmx1500m -XX:MaxMetaspaceSize=512m" \
  test --continue
```

第二条带 `if: always()`：静态检查红了测试照样跑，否则得到的信号是「没跑」而不是「跑红了」。判定环节另有三个作业：`batch acceptance (plan face)` 一次算完 45 个、`judge-shards` 分四片、`load-side acceptance`（慢作业约 20 分钟，只在 `main` 与手动 dispatch 上跑）。

**两面分工（2026-12-20 定）：PR 上只跑轻量面，全量面在 `main` 上跑。** 轻量作业 `pr-light` = `compileJava compileTestJava staticCheck` + 改动包对应的测试子集（`dev.unimute.<改动包>.*`；只动 `contracts|schema` 时跑 `dev.unimute.contract.*`；都不命中就明写 `filter=none` 并跳过用例），实测一发 2.48 分钟。它会在日志与 step summary 里各打一行 `PR_LIGHT scope=… full=NO`，写清**未跑**的是全量测试 / 45 件判分 / 装载面 / 主机索引——**PR 上的绿只说明「编得过、静态检查没撞规则」，合并判据只认 `main` 上的全量**。批次面走 `workflow_dispatch --ref batch/next`。

**冻结核算只在 CI 里做。** `contracts/frozen-*.json` 的重算归 `freeze` 作业（`workflow_dispatch` 带 reason 才触发），本机没有任何产出一份冻结清单的路径——手工改清单等于伪造那条专门用来抓篡改的链。

**推送走 SSH 前缀。** 这台机器的 https 会卡在凭据弹窗上，卡住时看起来像「推不上去」：

```bash
git -c url."ssh://git@github.com/".insteadOf="https://github.com/" push
```

**怎么读今天的 CI。** 只认 `main` 最近一次运行，不看历史。红的读法：`compileJava compileTestJava staticCheck` 失败即挡路；静态检查的豁免只有两类——带条款与理由的 `@ExplicitAbstain`，以及 [`src/main/java/dev/unimute/check/RuleScanner.java`](src/main/java/dev/unimute/check/RuleScanner.java) 对上游包名前缀垫片（`org/spongepowered/`、`net/fabricmc/`、`net/minecraftforge/`、`org/apache/logging/`、`cpw/mods/`）的 SC002–SC004 范围豁免，且这个豁免还要求该文件带一行 `upstream:` javadoc。其余 finding 一律算红。`test` 里依赖真实测试模组的用例逐条走 JUnit assumption，`UNIMUTE_REAL_MODS_STRICT=1` 下两套实现不同构（`convert/RealArtifactTest` 缺失即真失败，`host/RealArtifactTraceTest` 只记 skipped），所以 **skipped 不等于 passed**。

**今天的实际状态：`main` 头上 `build` 作业红，红在 `:test` 而不是编译或静态检查。** 最近一次完成的 `ci` 运行（run `50597380559` / head `19c9b230`，2026-12-20）里 `compileJava compileTestJava staticCheck` 都过，`test` 是 **3853 tests / 5 failed / 20 skipped**：`ShimSurfaceCompletenessTest` 三条（`everySurfaceDifferenceIsRegistered`、`gapTableHasNoStaleRows`、`surfaceCountsDoNotExceedTheRatchetBaseline`）与 `PatchProvenanceTest` 两条（`aTableWhoseBytesDoNotMatchTheManifestIsRefusedWithTheProvenanceCode`、`aContainerThatIsNotEvenAGzipStreamIsRefusedWithTheProvenanceCode`）。这是垫片覆盖范围棘轮与补丁出处自己的问题，不是编译不过；按本仓库规矩，`skipped` 也不算 `passed`。

所以本文里的三张表都是按 sha 记录的读数：「45 个真实模组 · 转换阶段」与「45 个真实模组 · 装载阶段」都取自 run `50597380559` / head `19c9b230`（2026-12-20），「45 个意外场景」取自 `da843491c`（2026-12-19）。要看今天，去 Actions 读 `main` 最近一次运行，别读历史。

打包侧三条容易踩的：`./gradlew jar` 出的是薄 jar，直接启动会缺依赖；发行用的入口 jar 由 `bash scripts/entry-jar.sh` 打（`dist/unimute-boot-0.1.0.jar`），它在打包前自己调 `scripts/build-gate.sh` 检查本机是否有一次成功的构建，检查不过以退出码 5 拒绝。

随包的三样：**jackson、asm、night-config**。night-config 之所以要随包而不是指望运行期已有：Forge config 垫片一族引用了 13 个 night-config 类型（`IConfigSpec` 甚至 `extends` 真库的 `UnmodifiableConfig`），而 vanilla 1.20.1 的库清单里 `*night*` 命中 0 条——只有装了 Forge 的客户端才有。`scripts/runtime-libs.sh` 因此把它翻成正判据：`core` 与 `toml` 两个坐标缺一即失败，理由写在那条检查旁边。

## 架构

一条链，按阶段分开：

| 阶段 | 路径 | 做什么 |
| --- | --- | --- |
| 中间表示 | [`src/main/java/dev/unimute/ir/UmIr.java`](src/main/java/dev/unimute/ir/UmIr.java) | 三类模组文件翻译成的统一形状：模组元数据、依赖、入口点、注入声明、还没实现的功能。 |
| convert | [`src/main/java/dev/unimute/convert/**`](src/main/java/dev/unimute/convert) | Fabric / Forge / NeoForge 模组文件 → UMIR。`FabricConverter`、`ForgeConverter`、`NeoForgeConverter` 各自读自己的描述符，成员命名空间与 refmap 在此归位。 |
| depend / plan | [`src/main/java/dev/unimute/depend/**`](src/main/java/dev/unimute/depend)、[`src/main/java/dev/unimute/plan/**`](src/main/java/dev/unimute/plan) | 依赖求值（含 Maven 区间与加载器版本线）、计划期唯一性与装载顺序。 |
| preflight | [`src/main/java/dev/unimute/preflight/**`](src/main/java/dev/unimute/preflight) | 宿主索引与注入目标解析：`host/` 建类与成员的索引、`selector/` 解析选择器，`MixinPreflight` 与 `InjectionTargetRegistry` 把目标落到具体类与成员。 |
| inject | [`src/main/java/dev/unimute/inject/**`](src/main/java/dev/unimute/inject) | Mixin 等价的字节码变换：注解解析、注入点定位、改写并校验（`InjectionEngine`）。 |
| host | [`src/main/java/dev/unimute/host/**`](src/main/java/dev/unimute/host) | 类加载（`HostClassLoader`）、注册表（`HostRegistry`）、事件（`HostEvents`）、入口点执行、以及 `InjectionWiring` 这条装配入口。 |
| boot | [`src/main/java/dev/unimute/boot/**`](src/main/java/dev/unimute/boot) | 启动链：`UnimuteEntry`、`LaunchPlan`、`launcher/`、启动界面 `ui/`、卡死现场 `watchdog/`。 |

## 运行

```bash
java -Dunimute.mappings=<官方→intermediary 的 Tiny v2 映射文件> \
     -Dunimute.srgMapping=<TSRG2 表，或 mojmap→srg 的 Tiny v2 表> \
     -jar dist/unimute-boot-0.1.0.jar [原版启动参数]
```

- `-Dunimute.mappings` 必填，缺省以 `MAPPINGS_ABSENT` 拒绝：没有映射表就无法把 intermediary 名解析成官方名。
- `-Dunimute.srgMapping` 是模组字节的命名空间投影表（Forge 文件字节里是 mojmap 类名 + SRG 成员名，宿主只认 intermediary）。**它取一个路径**，认两种形态：`tsrg2` 表头的 TSRG2 表；或一份 mojmap→srg 的 Tiny v2 表，同目录下必须同时有配套的 `srg-intermediary-*.tiny`。不设这个属性时按序取第一个存在的：环境变量 `UNIMUTE_SRG_MAPPING` → 仓库 `libs/srg_to_official_1.20.1.tsrg`；都没有就退到**随仓的两表合成链**（`libs/maps/` 下的 `mojmap-srg-*` + `srg-intermediary-*`，按内容寻址、从工作目录向上找）。**用户目录的 gradle 缓存不是候选**——那会让结论随机器变。全都取不到时，引用官方名的模组文件逐条记 `MOD_MAPPINGS_ABSENT` 缺口、默认继续加载（`--strict` 下中止），不是整件拒绝；表在但读不出来是另一回事，归 `LOADER_DEFECT`，不降级成「表不存在」。
- 客户端 jar 与库清单由**外部启动器**按原版启动参数提供（它们不在入口 jar 里），模组放在游戏目录的 `mods/` 下；游戏本身始终由 Unimute 的入口类起，不由任何上游加载器起。
- 契约文件（`contracts/clauses.json`、`contracts/version-identity.json`）随 jar 发布，读法是类路径优先；日志里的 `loader-identity source=classpath:…` 是它生效的证据，出现 `source=repo:` 说明还在靠开发机兜底。

退出码：`0` 计划、`1` 拒绝、`2` 参数错、`3` 加载器崩溃、`5` 打包闸门拒绝、`90` 看门狗主动停机。判决行在 **stdout**（`PASS` / `REFUSED` 及其下的逐条 `refusal`）；**「没有判决行」是没跑起来，不是被拒绝**。`exit=1` 同时是「拒绝」与「JVM 未捕获崩溃」的默认码，判读必须三项同看：退出码、判决行、有没有 `Exception in thread "main"`。

启动期有一只看门狗（[`src/main/java/dev/unimute/boot/watchdog/`](src/main/java/dev/unimute/boot/watchdog)），把「卡住了」变成一份能读的现场：`<gameDir>/unimute-watchdog.log` 记阶段心跳，超时或堆占用连续 10s 超 85% 时写 `unimute-watchdog-dump-<epoch>.txt`（线程栈 + 阶段 + 日志尾）并退出 90。

## 已知边界

威胁模型只覆盖两类：恶意/畸形模组输入必须显式拒绝 + 有码 + 不崩溃；正常模组不许误判。需要修改加载器本地 jar、伪造构建环境才能触发的形态不在范围内，只登记边界。

判「拒绝还是崩溃」必须三项同看，理由在「运行」一节；报表必须同时给**条数**与**性质**（还没实现的功能 / 模组缺陷 / 加载器缺陷 / 冲突 / 误杀）——条数下降但性质变坏，一律记回归。

## 文档

- [`KNOWN-ISSUES.md`](KNOWN-ISSUES.md) —— 发行件当前真实的边界，每条写了挡在哪、影响谁、证据在哪。读状态先读这份。
- [`docs/current-state-sources.md`](docs/current-state-sources.md) —— 本文每个数字的取法：哪条命令、读哪个文件、哪棵树的 sha。
- [`docs/known-gaps.md`](docs/known-gaps.md) —— 还没实现的功能按码分类的清单与消解条件。
- [`docs/ir-spec-v1.md`](docs/ir-spec-v1.md) —— UMIR 的形状。
- [`docs/host-index.md`](docs/host-index.md)、[`docs/preflight-resolution.md`](docs/preflight-resolution.md) —— 宿主索引与注入目标解析的判据。
- [`docs/real-mod-corpus.md`](docs/real-mod-corpus.md)、[`docs/robustness-scenarios.md`](docs/robustness-scenarios.md) —— 45 个测试模组与 45 个意外场景各自的口径。
- [`docs/refusal-tally-rules.md`](docs/refusal-tally-rules.md) —— 拒绝与统计口径（判决、归因、两栏分开统计）。
- [`docs/static-check-rules.md`](docs/static-check-rules.md) —— 静态检查规则各自在防什么，含 SC011 这条身份红线。
- [`tools/batchload/README.md`](tools/batchload/README.md) —— 不启动游戏的整组装载与三桶归因产物格式；占比用 `python tools/batchload/buckets.py <产物>`。
- [`docs/neo-forge-capabilities.md`](docs/neo-forge-capabilities.md) —— 三族 API 范围的能力对照。
- [`docs/launcher-pcl2.md`](docs/launcher-pcl2.md) —— 启动器接入。
- [`AGENTS.md`](AGENTS.md) —— 工程纪律：写权限边界、判据优先、什么算回归。

## 许可证

Apache-2.0，见 [`LICENSE`](LICENSE)。
