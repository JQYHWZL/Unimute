# Unimute

Unimute 是一款独立实现的 Minecraft 模组加载器。它不去启动 Fabric、Forge 或 NeoForge，而是把这三家的**制品当成输入格式**读进来，翻译成统一的中间表示 UMIR，再由自己的宿主类加载器执行。

由此有三条定义，不是实现细节：

- **三种上游加载器都只是输入格式。** Unimute 读的是它们的描述符（`fabric.mod.json`、`META-INF/mods.toml`、`META-INF/neoforge.mods.toml`）；它们的 jar 只当参考数据用（描述符、API 签名、映射表）。**运行期 classpath 上没有任何上游加载器的 jar**，启动入口也不是它们的（选中 Forge `BootstrapLauncher` 或 Fabric `KnotClient` 一律拒绝，给码 `BOOT_LOADER_PROFILE_REFUSED`）。
- **门面由 Unimute 作答。** 启动画面、窗口标题、模组列表、日志品牌都是 Unimute 的。看到 Forge 的加载动画、Forge 的模组屏或 Fabric 的 knot 启动器，按缺陷处理。
- **加载器身份查询由 Unimute 回答。** `Platform.isForge()`、`FabricLoader.getModContainer()`、`Loader.isModLoaded()` 这类调用，按模组的**来源格式**作答（Forge 制品答 Forge、Fabric 制品答 Fabric），因为模组会照自己的代码路径分支。这是 Unimute 提供的兼容垫片，不是把判断权交回上游。

上游加载器定义的类型（`net.fabricmc.api.ModInitializer`、`net.minecraftforge.eventbus.api.Event`、`org.spongepowered.asm.mixin.injection.callback.CallbackInfo` 等）由 Unimute 在 `src/main/java/net/fabricmc/**`、`net/minecraftforge/**`、`org/spongepowered/**`、`org/apache/logging/**` 下自己实现，因为模组字节码的描述符里带着它们。垫片按上游语义实现，不按「能加载就行」。

本文只讲**今天是什么样**。凡是还没有证据的地方，写「未验证」而不写「应该可以」。每个数字的取法都在 [`docs/current-state-sources.md`](docs/current-state-sources.md)：写不出命令的数不进本文。

## 支持的三种输入格式

一个制品按哪种格式装载，由它带哪份描述符决定；一个 jar 可以同时带多份（真实语料 45 件里 4 件如此），判完主描述符，其余只读作佐证。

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
| 1.20.1 | 有（mojmap，32979 行类、96612 行成员） | `libs/maps/` 五张 | 不落地，装配时从真实客户端 jar 现建 | 45 件语料 + 沙箱启动都对这一版 | **已实现** |
| 1.21.1 | 有（mojmap，34633 / 111338） | `libs/version-tables/1.21.1/maps/` 三张 | 清单里两条，`index.kind=SKELETON`（只有签名与成员表，没有方法体） | 一件都没跑过 | **只有表和号** |
| 26.1、26.4 | 无 | 无 | 无 | 无 | **计划** |
| 26.3-snapshot-2 | 有（唯一随仓的那张，41999 / 145697） | 无 | 无 | 无 | **只有表** |

跨版本的设计是「版本是数据，不是分支」：一份**版本档案**用固定的一组键描述一个 MC 版本（制品侧命名空间、运行期命名空间、重映射是 `required` 还是 `identity`、客户端映射表该有还是没有、加载器编号到 MC 版本的对照），新增一个版本是加一份档案，不是 fork 分支。`libs/version-tables/profiles/` 下已有 `1.21.1.json` 与 `26.4.json` 两份**写好但还不能服务**的档案，它们不在 classpath 上、产品侧零读者——那个目录自己会说明「加一版」的三步。

版本表的账：`libs/version-tables/manifest.json` 登记 54 条，磁盘上只有 3 张（`1.20.1`、`1.21.1`、`26.3-snapshot-2`，都是 mojmap），其余 51 条带 `absent` 键写明「未随仓」。7 个早期版本（1.13–1.14.3）只有混淆名，`member.judgeable=false`，成员级不可判——Mojang 官方映射从 1.14.4 才开始提供，所以这不是缺活，是那一代根本没有可比的名字。

三个数今天是对齐的：`knownVersions` 记 `1.20.1`、`1.21.1`、`26.1`、`26.3-snapshot-2` 四个号，`minecraftVersions` 也是这四行，`versionLines` 两行（1.21.1 与 26.3-snapshot-2），磁盘上的表正是 1.20.1 / 1.21.1 / 26.3-snapshot-2 三张。**26.1 是唯一一个「登记了、但没有表」的版本**，它那一行按 `clientMappings=absent`、`remap=identity` 写成占位，依据栏写的是「依据为空」而不是编一个来源——「知道它长什么样」和「有它的字节」在数据里是两个值。

## 判定只按宿主形状与证据，不按模组身份

这是本项目的一条红线，落地成独立契约条款（`contracts/clauses.json` 的 `CLS-033`），由构建期规则 **SC011** 强制：

- 产品匹配路径里出现语料中的模组 id 或模组名、并据此改变判定，**构建期直接失败**。匹配位置包括 `==`/`!=`、`equals`/`contains`/`get` 一族、`Set`/`Map` 形态的名单、`switch` 的 `case` 标签。消息文案、日志、javadoc 里写某个模组叫什么不算缺陷——说得出名字不等于据此改变判定。
- 理由写在那条条款里：判据一旦变成「我认得这个名字」，就会从「字节呈现出什么」滑到「作者记得哪些模组」，而记得的与没记得的之间没有可审计的边界。没记得的难啃制品会被静默当成正常件，或者反过来被当成缺陷——后一种会把加载器的债洗成模组的问题。
- **确需按身份分支的事实只有一种合法形态**：写进带来源指纹的数据表 `dev/unimute/plan/ModIdentityBranch`。每个条目必须同时给发布制品的 `sha256` 与一条可独立复核的字节证据（哪个描述符的哪个键、或哪个类的哪条注解落在宿主哪个类上），缺一项 SC011 与构造器都拒。今天这张表有 5 条（sodium、iris、embeddium、rubidium、oculus），都是「替换了渲染管线」这类没有宿主形状可判的事实。
- **这条规则不开第二条豁免通道**：`@ExplicitAbstain` 对 SC011 无效。身份分支要么有证据、要么没有，弃权标注本身不是证据。

代价照实说：这张表是 `coverage=known-only`，摘要里固定带这一行——名单之外的渲染管线替换者不会被认出来，它们的注入按普通宿主形状去解，解不动就如实记缺口。

## 能力：三档分开写

三档的定义：

- **已实现**——代码在，且有至少一条能指到真实输入的用例或读数；
- **如实降级**——做不到的那一档不假装过了，摘要或台账里有一行说明「这次没判过」，且不因此改变判决；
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

### 其余已实现的能力面

**事件投递。** `ForgeEventFactory` 里有 101 个投递方法（`public static` 且方法体里真的 `post`），其中 24 个在别的文件里有调用方；被投递的事件类型 92 个，其中 19 个至少有一条可达的投递路径。`host/PostedForgeEvents` 维护两张表：15 条「我们真的投过」（每行带投递点的 `文件:行`），1 条「我们不代投递」（原因写在行里）。「投递点存在」与「投递点可达」是两个判据，两表由用例双向钉住。

**访问放宽（AW）判定档真的出数。** `JarInjectionTargetRegistry#accessOf` 用 `AccessWidenerView.of` 判「这个成员是否被这个模组放宽过」，`WIDENED` 不再是算得出来但没人读的一档。按 `docs/known-gaps.md` G-19 记录的 sha：lithium 30 条声明得 12 个 `WIDENED`、architectury 366 条得 128 个，与「不交出声明」的对照组 0 形成对照。

**资源包监听器（客户端那半）。** 模组登记的监听器由 `ReloadListeners` 收着，`ReloadListenerFanout`（原版 `class_3302` 的实现，一个实例、每次重载都并）**并入原版重载列表**，登记事件在第一次重载的 HEAD 投一次，派发行是 `resource-reload kind=client …`。服务端那条是另一条重载管线，`ForgeEventFactory#onResourceReload` 全仓 0 调用，**仍然登记不上任何服务端监听器**。

### 未验证

- **端到端游戏内验证没有成立。** [`KNOWN-ISSUES.md`](KNOWN-ISSUES.md) 第 1、2 条：用自己的类加载器启动 1.20.1 能走到世界生成、存档与玩家进档，随后在渲染初始化崩（`AbstractMethodError`，接口名没有传播到实现类）；整合树头上还有一条更早的方块注册期 `NoSuchMethodError`。所以本仓库现在**没有可玩版本**，也不声称稳定。
- **模组入口点执行未证明。** 发行件日志里只有 `entrypoints deferred pending=1`，没有 `entrypoint reached`。
- **注入生效性没有运行证据。** 五类原版注解（`@Inject` / `@Redirect` / `@ModifyArg` / `@ModifyVariable` / `@Overwrite`）的解析与落点生成在 `inject/**`，「字节码真的被改写并在游戏里生效」还没有实测结论。`@ModifyArgs` 与 MixinExtras 注入族仍按能力缺口记账，码见 `docs/known-gaps.md`。
- **渲染组（Sodium / Iris / Embeddium / Oculus）、机械动力（Create）、车万女仆都没有在游戏里单独跑过。** 它们在判决面上各有结果（见下一节），那是「能不能装载」，不是「跑起来崩不崩」。
- **注入面三处接线缺口（已定位，修复项，未完成）。** 跨模组落点（A 制品的注入落在 B 制品声明的宿主类上）、Mixin plugin 的否定判定（config 里的 `plugin` 读得进来，plugin 说「这份配置别用」没有接到装载决定）、优先级的三种写法（`@Mixin(priority=)`、config 的 `priority`、config 的 `mixinPriority` 都进得了排序键，排序没有用于装配顺序）。这三处此前的结局是同一个坏形状：**台账记了「已应用」，字节却没有装上**——账上说生效、运行期没有，是最坏的一种假绿。修完之前，注入相关的「已应用」读数都不能单独当生效证据。
- **垫片面远没有补齐。** 逐类核过上游 API 面 4615 个类，我们有 1098 个，缺 3517；成员级缺口 1480 条（其中 930 条待补），另有 246 条「上游没有、我们多给」的公开成员（其中 89 条未处置）。运行期摘要能报 `shim.face.classes=… state=present` 与 `shim.coverage covered=P/T`（点名缺哪个成员），但覆盖面本身是这个小头。
- **资源包监听器（服务端）没有派发点。** 见上。

### 计划

- 按运行期检测到的客户端版本选档案（今天产品路径上只有 1.20.1 一份档案）；1.21.1 要先补 Fabric 那一路的 intermediary 表、自己的 AT/补丁面，再谈产物。
- 26.x 只登记了「知道它长什么样」（26.1 起客户端不再混淆，用 `remap=identity` 表达成普通档案），没有垫片、没有索引、没有任何制品。答一个还没实现的版本，比答「不支持」更糟，所以这一档不进任何求值。
- 在真实启动里取到 `uniqueness.facts=<n> state=collected` 那一行。判决路径已经在（见上面 P0 表），缺的是一次有真实制品的启动读数。

**不给日期承诺。** 上面每一条的消解条件都写在 `docs/known-gaps.md` 的对应 G 条目里。

## 拦截能力：45 件真实语料的判决

判据只有一个数：**该制品 `artifact … gaps=0`**。转换期缺口、注入面欠账、补丁面欠账都按制品并进这一个数，脚本只读它，不再从日志行重算。

最近一次全绿的 `main`（提交 `ecfa81fdf0`，CI 运行 `50488326870`）上，`batch acceptance (plan face)` 的原样输出是：

```
ACCEPTANCE_BATCH group=all total=45 PLAN_OK=4 PLAN_PARTIAL=25 REFUSED_OURS=1 REFUSED_MOD=15 DID_NOT_RUN=0 NOT_MEASURED=0
```

读法：

| 判决 | 件数 | 含义 |
| --- | --- | --- |
| 干净通过 | 4 | `gaps=0`，进通过率分子 |
| 带缺口装载 | 25 | 进了运行期但欠着账。按本项目口径记 **REFUSED（加载器自身的债）**，**不进分子** |
| 整件拒绝（模组侧） | 15 | 全部是 `DEPENDENCY_MISSING`：模组声明的必需依赖（create、fabric-api、balm、moonlight 等）不在同一个加载集合里。这属于「不正常依赖」，是四类非我方问题之一 |
| 整件拒绝（加载器侧） | 1 | oculus 的注入目标成员「解析不到，且我们证明不了它不存在」，归我方债 |

那 15 件依赖缺失不是缺陷，是这批语料的选择：它们声明的配套件（create、fabric-api、balm……）不在同一个加载集合里，按口径属「不正常依赖」，算**非我方问题**。所以按本项目的通过率定义折算是 `(4 + 15) / 45 ≈ 42%`——**这个折算数 CI 不打印，是本文按口径算的**；CI 只给上面那五个类别。折算数与 `plan_ok_rate=0.0889` 不是一回事，后者只描述计划阶段。

另有 1 件（c2me）在那一发里记了冲突（`MIXIN_SLOT_EXCLUSIVE_CONFLICT`：同一件制品的两条 `@Overwrite` 撞同一个槽）却仍判「带缺口装载」。这条已经改了：预检对「同一制品内两条整段替换抢同一个插槽」当场拒绝，理由写清「后一条会把前一条的实现整段丢掉，同一件里无法按顺序叠加」，并且要求该制品单独存在时预检能过（证明冲突只在两条同时在场时成立）。上面那张表是改之前的读数，下一发 CI 会反映。

**「缺口是债」在本文里的表述只有一种：** 能力缺口（我们还没实现的注解、声明、配置键）是加载器的债，不是免责。`gaps>0` 的制品在报表里单列一栏，那一栏的目标是**归零**，不是「可接受」；只有四类算非加载器问题——模组冲突、模组重名、重复模组、不正常依赖，而且每一条都要写出「哪个制品、和谁冲突、冲突的 id 或依赖是什么」。冲突类问题一律显式拒绝并停止，不做「先到者胜」或软化降级。

## 归因：三桶、主仪表与三条反虚低判据

跑批产物逐件带一个归因桶，`LoaderMain` 逐件印 `attrib=<我方债|模组缺陷|冲突|none>`，末尾一行 `attrib-summary … our_debt_ratio=`。折法只写一处（`failure/DashboardBucket`）：

| 记账桶 | 仪表三桶 |
| --- | --- |
| 能力缺口 / 加载器自缺陷（做错了） / 加载器缺陷（不变量被破坏） / 环境 | **我方债** |
| 模组缺陷 | 模组缺陷 |
| 模组冲突 | 冲突 |

**主仪表是「我方债拒绝率」，看的是它随语料变难怎么走，不是它越小越好。** 换掉旧仪表的原因是它能被刷：项目的策略是「不支持就带码拒绝」，任何一件难啃的模组只要被拒掉就不再出现在通过率里；如果它的拒绝还能被记成「模组缺陷」，仪表就会随着语料变难而**变好**。三条判据把这条路堵死：

1. **证据不足一律算我们的**：残余归因的默认档是我方债，所以「说不清是谁的问题」不会变成「模组的问题」；
2. **缺口优先**：一件制品只要带缺口（`gaps>0`）就是我方债，哪怕它同时被一条模组缺陷拒绝——两笔账都在，仪表只数「这一件里有没有我们的债」；
3. **两张表打架也算我们的**：同一个码，产出点算出的归属与码表统计桶折成三桶后不一致时，一律落我方债并记 `disagreements`（不许挑对我们有利的那一行）。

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

映射命中（成员引用能不能落到宿主成员上）今天的读数：

| 项 | 值 |
| --- | --- |
| 命中的成员引用 | 6696 条 |
| 有宿主映射可比的引用 | 6842 条（命中率 **97.87%**） |
| 逐件满命中的制品 | 42 件有 refmap 引用的制品里 23 件 |
| refmap 引用总数 | 7604 条 |
| 没有 refmap 的制品 | 4 件（其余的在嵌套包里） |

这张表里的两个「件数」口径不同：一个按「有 refmap 引用的制品」，一个按「制品里有没有 refmap 文件」，所以不加总、也不互相校验。

门槛写在同一张表旁边，不做「看起来不错」的隐式判断：命中率的分母只收**有宿主映射可比**的引用，不含拿不到表的那些；拿不到表的引用单列在「未解析」一栏，不与命中混算。这一栏的数是本条线的读数，本机没有能重算它的命令（要跑一次带注入面的装载），取法记在 [`docs/current-state-sources.md`](docs/current-state-sources.md)。

**关于「能不能全部解析」这类上限判断，本文只写一句：当前样本内未发现不可解项。** 不写「全部可解」——检测器今天还没覆盖三处：`invokedynamic` 的引导参数、`lambda`/匿名类的合成方法、泛型桥接方法。这三处的引用即使指向真实成员，也不会被当命中计数，所以「样本内没发现不可解」不等于「没有不可解的」。

## 健壮性：45 个玩家意外场景

口径只有一句：**不能崩、必须有判决行、必须说得清**。路径里有中文和 emoji、下到一半断网、jar 被改名、堆只有 16 MB、系统时间是 1970、跑到一半被强杀——都被当成一等场景（`docs/robustness-scenarios.md`，复现用 `scripts/robustness/run-all.sh`）。

最近一次完整读数的结局分布：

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

**CI 是唯一的构建。** [`.github/workflows/ci.yml`](.github/workflows/ci.yml) 跑在 GitHub 的 runner 上（`ubuntu-latest`，Temurin JDK 21）。本机不构建：16 GB 物理内存、约 4.3 GB 分页文件的机器上多开 gradle 会以 `Native memory allocation (malloc) failed … Chunk::new`、`daemon disappeared unexpectedly` 或 `os::commit_memory … DOS error 1455` 收场——那是提交额与句柄耗尽，不是代码红，重试只会更糟。所以**编译、静态检查、测试、判决面全部只看 CI**，判绿要 run id + sha + 作业结论，谁嘴上的绿都不算。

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

第二条带 `if: always()`：静态检查红了测试照样跑，否则得到的信号是「没跑」而不是「跑红了」。判决面另有三个作业：`batch acceptance (plan face)` 一次装 45 件、`judge-shards` 分四片、`load-side acceptance`（慢作业约 20 分钟，只在 `main` 与手动 dispatch 上跑）。

**冻结核算只在 CI 里做。** `contracts/frozen-*.json` 的重算归 `freeze` 作业（`workflow_dispatch` 带 reason 才触发），本机没有任何产出一份冻结清单的路径——手工改清单等于伪造那条专门用来抓篡改的链。

**推送走 SSH 前缀。** 这台机器的 https 会卡在凭据弹窗上，卡住时看起来像「推不上去」：

```bash
git -c url."ssh://git@github.com/".insteadOf="https://github.com/" push
```

**怎么读今天的 CI。** 只认 `main` 最近一次运行，不看历史。红的读法：`compileJava compileTestJava staticCheck` 失败即挡路；静态检查的豁免只有两类——带条款与理由的 `@ExplicitAbstain`，以及 [`src/main/java/dev/unimute/check/RuleScanner.java`](src/main/java/dev/unimute/check/RuleScanner.java) 对上游包名前缀垫片（`org/spongepowered/`、`net/fabricmc/`、`net/minecraftforge/`、`org/apache/logging/`、`cpw/mods/`）的 SC002–SC004 范围豁免，且这个豁免还要求该文件带一行 `upstream:` javadoc。其余 finding 一律算红。`test` 里依赖真实制品语料的用例逐条走 JUnit assumption，`UNIMUTE_REAL_MODS_STRICT=1` 下两套实现不同构（`convert/RealArtifactTest` 缺失即真失败，`host/RealArtifactTraceTest` 只记 skipped），所以 **skipped 不等于 passed**。

**今天的实际状态：`main` 头上 `build` 作业红。** 最近一次完成的运行（`f55b67af0d`）红在 `staticCheck`：`failure/AttributionTable.java:265` 与 `host/cli/TableVerify.java:182/254` 三处 SC002/SC003；随后 `StaticCheckRulesTest`、`CompatContractTest`、`ContractIntegrityTest` 一并红。这不是编译不过（那一处 `net.minecraft` 引用已经修掉），是闸门与冻结链自己的账。

所以本文里的两张判决表都是按 sha 记录的读数：「45 件真实语料」取自 `ecfa81fdf0`（CI 运行 `50488326870`），「45 个意外场景」取自 `da843491c`。要看今天，去 Actions 读 `main` 最近一次运行，别读历史。

打包侧三条容易踩的：`./gradlew jar` 出的是薄 jar，直接启动会缺依赖；发行用的入口 jar 由 `bash scripts/entry-jar.sh` 打（`dist/unimute-boot-0.1.0.jar`），它在打包前自己调 `scripts/build-gate.sh` 检查本机是否有一次成功的构建，检查不过以退出码 5 拒绝。

随包的三样：**jackson、asm、night-config**。night-config 之所以要随包而不是指望运行期已有：Forge config 垫片一族引用了 13 个 night-config 类型（`IConfigSpec` 甚至 `extends` 真库的 `UnmodifiableConfig`），而 vanilla 1.20.1 的库清单里 `*night*` 命中 0 条——只有装了 Forge 的客户端才有。`scripts/runtime-libs.sh` 因此把它翻成正判据：`core` 与 `toml` 两个坐标缺一即失败，理由写在那条检查旁边。

## 架构

一条链，按阶段分开：

| 阶段 | 路径 | 做什么 |
| --- | --- | --- |
| 中间表示 | [`src/main/java/dev/unimute/ir/UmIr.java`](src/main/java/dev/unimute/ir/UmIr.java) | 三类制品翻译成的统一形状：模组元数据、依赖、入口点、注入声明、能力缺口。 |
| convert | [`src/main/java/dev/unimute/convert/**`](src/main/java/dev/unimute/convert) | Fabric / Forge / NeoForge 制品 → UMIR。`FabricConverter`、`ForgeConverter`、`NeoForgeConverter` 各自读自己的描述符，成员命名空间与 refmap 在此归位。 |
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
- `-Dunimute.srgMapping` 是模组字节的命名空间投影表（Forge 制品字节里是 mojmap 类名 + SRG 成员名，宿主只认 intermediary）。**它取一个路径**，认两种形态：`tsrg2` 表头的 TSRG2 表；或一份 mojmap→srg 的 Tiny v2 表，同目录下必须同时有配套的 `srg-intermediary-*.tiny`。不设这个属性时按序取第一个存在的：环境变量 `UNIMUTE_SRG_MAPPING` → 仓库 `libs/srg_to_official_1.20.1.tsrg`；都没有就退到**随仓的两表合成链**（`libs/maps/` 下的 `mojmap-srg-*` + `srg-intermediary-*`，按内容寻址、从工作目录向上找）。**用户目录的 gradle 缓存不是候选**——那会让结论随机器变。全都取不到时，引用官方名的制品逐条记 `MOD_MAPPINGS_ABSENT` 缺口、默认继续加载（`--strict` 下中止），不是整件拒绝；表在但读不出来是另一回事，归 `LOADER_DEFECT`，不降级成「表不存在」。
- 客户端 jar 与库清单由**外部启动器**按原版启动参数提供（它们不在入口 jar 里），模组放在游戏目录的 `mods/` 下；游戏本身始终由 Unimute 的入口类起，不由任何上游加载器起。
- 契约文件（`contracts/clauses.json`、`contracts/version-identity.json`）随 jar 发布，读法是类路径优先；日志里的 `loader-identity source=classpath:…` 是它生效的证据，出现 `source=repo:` 说明还在靠开发机兜底。

退出码：`0` 计划、`1` 拒绝、`2` 参数错、`3` 加载器崩溃、`5` 打包闸门拒绝、`90` 看门狗主动停机。判决行在 **stdout**（`PASS` / `REFUSED` 及其下的逐条 `refusal`）；**「没有判决行」是没跑起来，不是被拒绝**。`exit=1` 同时是「拒绝」与「JVM 未捕获崩溃」的默认码，判读必须三项同看：退出码、判决行、有没有 `Exception in thread "main"`。

启动期有一只看门狗（[`src/main/java/dev/unimute/boot/watchdog/`](src/main/java/dev/unimute/boot/watchdog)），把「卡住了」变成一份能读的现场：`<gameDir>/unimute-watchdog.log` 记阶段心跳，超时或堆占用连续 10s 超 85% 时写 `unimute-watchdog-dump-<epoch>.txt`（线程栈 + 阶段 + 日志尾）并退出 90。

## 已知边界

威胁模型只覆盖两类：恶意/畸形模组输入必须显式拒绝 + 有码 + 不崩溃；正常模组不许误判。需要修改加载器本地 jar、伪造构建环境才能触发的形态不在范围内，只登记边界。

判「拒绝还是崩溃」必须三项同看，理由在「运行」一节；报表必须同时给**条数**与**性质**（能力缺口 / 模组缺陷 / 加载器缺陷 / 冲突 / 误杀）——条数下降但性质变坏，一律记回归。

## 文档

- [`KNOWN-ISSUES.md`](KNOWN-ISSUES.md) —— 发行件当前真实的边界，每条写了挡在哪、影响谁、证据在哪。读状态先读这份。
- [`docs/current-state-sources.md`](docs/current-state-sources.md) —— 本文每个数字的取法：哪条命令、读哪个文件、哪棵树的 sha。
- [`docs/known-gaps.md`](docs/known-gaps.md) —— 能力缺口按码分类的台账与消解条件。
- [`docs/ir-spec-v1.md`](docs/ir-spec-v1.md) —— UMIR 的形状。
- [`docs/host-index.md`](docs/host-index.md)、[`docs/preflight-resolution.md`](docs/preflight-resolution.md) —— 宿主索引与注入目标解析的判据。
- [`docs/real-mod-corpus.md`](docs/real-mod-corpus.md)、[`docs/robustness-scenarios.md`](docs/robustness-scenarios.md) —— 45 件语料与 45 个意外场景各自的口径。
- [`docs/refusal-tally-rules.md`](docs/refusal-tally-rules.md) —— 拒绝与统计口径（判决、归因、两栏分账）。
- [`docs/static-check-rules.md`](docs/static-check-rules.md) —— 静态检查规则各自在防什么，含 SC011 这条身份红线。
- [`tools/batchload/README.md`](tools/batchload/README.md) —— 不启动游戏的整组装载与三桶归因产物格式；占比用 `python tools/batchload/buckets.py <产物>`。
- [`docs/neo-forge-capabilities.md`](docs/neo-forge-capabilities.md) —— 三族 API 面的能力对照。
- [`docs/launcher-pcl2.md`](docs/launcher-pcl2.md) —— 启动器接入。
- [`AGENTS.md`](AGENTS.md) —— 工程纪律：写权限边界、判据优先、什么算回归。

## 许可证

Apache-2.0，见 [`LICENSE`](LICENSE)。
