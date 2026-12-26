# Unimute

> English: [README.en.md](README.en.md)（旧版，数字尚未随之更新；以本文为准）

Unimute 是一款独立实现的 Minecraft 模组加载器。它不去启动 Fabric、Forge 或 NeoForge，而是把这三家的**模组文件当成输入格式**读进来，翻译成统一的中间表示 UMIR，再由自己的宿主类加载器执行。

**今天的定位，先说清楚：尚未稳定，没有可玩版本。** 全文任何读数只说明「哪一步算得出来、哪一步装进去了、哪一步还没做」，不构成对可用性的判断。装一件真实模组进游戏并跑到主循环，至今没有一次成立（见「未验证」一节）。

由此有三条定义，不是实现细节：

- **三种上游加载器都只是输入格式。** Unimute 读的是它们的描述符（`fabric.mod.json`、`META-INF/mods.toml`、`META-INF/neoforge.mods.toml`）；它们的 jar 只当参考数据用（描述符、API 签名、映射表）。**运行期 classpath 上没有任何上游加载器的 jar**，启动入口也不是它们的（选中 Forge `BootstrapLauncher` 或 Fabric `KnotClient` 一律拒绝，给码 `BOOT_LOADER_PROFILE_REFUSED`）。
- **对外界面由 Unimute 作答。** 启动画面、窗口标题、模组列表、日志品牌都是 Unimute 的。看到 Forge 的加载动画、Forge 的模组屏或 Fabric 的 knot 启动器，按缺陷处理。
- **加载器身份查询由 Unimute 回答。** `Platform.isForge()`、`FabricLoader.getModContainer()`、`Loader.isModLoaded()` 这类调用，按模组的**来源格式**作答（Forge 模组文件答 Forge、Fabric 模组文件答 Fabric），因为模组会照自己的代码路径分支。这是 Unimute 提供的兼容垫片，不是把判断权交回上游。

上游加载器定义的类型（`net.fabricmc.api.ModInitializer`、`net.minecraftforge.eventbus.api.Event`、`org.spongepowered.asm.mixin.injection.callback.CallbackInfo` 等）由 Unimute 在 `src/main/java/net/fabricmc/**`、`net/minecraftforge/**`、`org/spongepowered/**`、`org/apache/logging/**` 下自己实现，因为模组字节码的描述符里带着它们。垫片按上游语义实现，不按「能加载就行」。

本文只讲**今天是什么样**。凡是还没有证据的地方，写「未验证」而不写「应该可以」。每个数字的取法都在 [`docs/current-state-sources.md`](docs/current-state-sources.md)：写不出命令的数不进本文。多数读数要一次 CI 才能取到，所以每条都带 run id、head sha 与日期；没有新读数的地方写「今天没取到」，不拿旧 sha 的读数当今天。

## 术语表

本文与 [`docs/glossary.md`](docs/glossary.md) 共用这一张表。本文面向玩家与模组作者，下面这些词第一次出现就按这张表理解；**代码里的类型名与字段名不改**（`UmIr.Artifact`、`Debt`、`Gap`、`gaps=N` 都还是原名），表里只说它们在人话里叫什么。

| 本文用的词 | 人话 |
| --- | --- |
| 模组文件（jar） | 一个模组 jar——玩家放进 `mods/` 的那种文件。第一次出现写全，后文直接写「这个 jar」 |
| 测试模组 | 测试用的一组模组：用来做读数的 45 个真实模组 jar（清单 `scripts/corpus-1201.tsv`），不是构造出来的样例 |
| 输入形态 | 一份放进 `mods/` 的文件到底是什么：模组、资源包、数据包、光影包、复合包，或认不出 |
| 复合包 | 一个 jar/zip 里装着别的包的包；里面每一份包各自判型、各自搬去对应目录 |
| 未实现的功能 | 加载器自己还没做到的功能：某个注解、某个声明、某个配置键还没做。不是模组写错 |
| 缺口 | 「未实现的功能」的简称，也是 `DEBT` 行与 `artifact … gaps=N` 里那个数的名字（字段名不改） |
| 未完成项 | 一条「没做到、但选择带着它继续加载」的记录；成清单时叫未完成项清单，目标是归零，不是「可以接受」 |
| 加载器自己的问题 | 归因给加载器自己的失败：换一个加载器，同一份输入可能就通过了 |
| 记录表 | 逐条记录同一件事的清单（例如注入记录表、缺口记录表）；代码里的类型名仍是 `Debt` / `Gap` / `Applied` |
| 检查规则 | CI 里跑的那条检查（`staticCheck`、`Modifier parity`、`tools/lint/*` 脚本）：它红了就挡路 |
| 结果行 | 一次加载打在 stdout 的 `PASS` / `REFUSED` 与逐条 `refusal` 行；**没有结果行 = 没跑起来** |
| 判定结果 | 一件模组文件最后归到哪一类：干净、带缺口、被拒、没测到 |
| 三类失败原因 | `LOADER_DEFECT` / `MOD_DEFECT` / `MOD_CONFLICT`，由证据形态判定 |
| 装载完成点 | 某个只能发生一次的装配时机（例如「任何原版类被 `define` 之前」） |
| 校验用的哈希链 | `contracts/frozen-chain.json` 里一条条串起来的记录，用来发现契约清单被改过：一次改动追加一条，旧条目一条不重算 |
| 跑完全部、不中途停止 | 单个模组出问题时记一行、继续处理其余件；`--strict` 才当场中止 |
| 转换阶段（计划阶段） | 只读 jar、翻译并算计划，**不**把它装进游戏 |
| 装载阶段 | 真的装进宿主类加载器（不启动游戏），看有没有东西没生效 |
| 注入阶段 | 改写模组与原版字节码那一步（Mixin 那一类） |
| 垫片 | Unimute 自己写的、与上游同名同签名的类；模组字节码调它们，而不是调上游 jar |
| 垫片定长签名 | 上游 API 里形参个数固定的重载，如 `log(Level, String, Object, Object)`。模组字节码调的是这些，不是 `Object...` 那一条 |
| 可选加速文件 | 在模组自己的 jar 里多放几个预计算文件，让加载器读它时更快。可选、可删、缺了照常跑；不是新标准，对他方必须无害，默认关闭、由作者自己放进去。见下文「可选加速文件」 |

**据此能做什么**：读到不认识的词就回这张表，不必先读代码。

## `mods/` 里放错东西会怎样

玩家与整合包作者往 `mods/` 里丢东西时不会先问加载器。此前的结局是把「这不是模组」判成「这个模组有缺陷」，那句话会把玩家引去找模组作者。现在的做法是**先判形态，再决定怎么办**（`src/main/java/dev/unimute/convert/InputKind.java`、`src/main/java/dev/unimute/host/InputSorting.java`，产出点 `UnimuteEntry.java:147`）。

判型只看条目名与条目内容，**不看文件名、不看下载站点怎么标的**：

| 输入形态 | 判据 |
| --- | --- |
| 模组 | 根上有 `fabric.mod.json` / `META-INF/mods.toml` / `META-INF/neoforge.mods.toml` |
| 资源包 | 有 `pack.mcmeta`，且有 `assets/` 下的条目 |
| 数据包 | 有 `pack.mcmeta`，且有 `data/` 下的条目 |
| 资源包兼数据包 | 有 `pack.mcmeta`，`assets/` 与 `data/` 都有——这是合法形态，不是冲突 |
| 光影包 | 有 `shaders/`，里面有 `.vsh/.fsh/.glsl/.frag/.comp` 任一 |
| 复合包 | 里面还装着别的包（嵌套的 `.zip`/`.jar`，或 `packs/` 下的包），且嵌套物自身判成上面任一种包 |
| 认不出 | 以上都不成立 |

顺序上写死两条，免得后来改走样：**模组优先**（一个 jar 既有描述符又有 `assets/`，它是模组，模组自带资源是常态）；**光影先于资源包**（光影包常带 `pack.mcmeta`，判成资源包会让它被搬进 `resourcepacks/` 然后什么都不发生）。

判完之后：

- **只扫 `mods/`。** 不去翻 `resourcepacks/`、`shaderpacks/`、存档里的 `datapacks/`——那些由原版自己管，插手就是替玩家做决定。
- **不是模组的搬到它该去的目录**：资源包 → `resourcepacks/`，数据包 → `datapacks/`，光影包 → `shaderpacks/`，复合包逐个导出。搬完记一行「已搬到 X，本加载器不加载它」，然后继续；**不报错、不当模组缺陷、不声称加载了**。
- **光影包只搬运、不加载。** 它落到 `shaderpacks/`，摘要里明说需要 Iris/OptiFine 这类光影加载器读取。
- **玩家管理型的包只登记、不应用。** 不替玩家改优先级、不替玩家打开开关：资源侧去原版「资源包」界面选，数据侧放进存档的 `datapacks/` 并启用才生效。
- **认不出的原样留在原地**，带 `INPUT_KIND_NOT_A_MOD` 记一行：这是「没认出来」，不是「它坏了」。
- **恶意/畸形输入显式拒绝并给码**：路径穿越、解压炸弹（声明解压总量、压缩比、导出字节数、递归深度四条限额任一超限）、嵌套过深，都不进任何目录。
- **搬运不覆盖。** 目标目录已有同名文件时，新来的加 `-2`、`-3` 后缀：玩家的资源包与被搬来的重名是两件事。

这一节只有「搬到哪」的结论，没有「这个包好不好用」的结论；资源包格式版本不兼容是另一条码的事。

**今天的缺口（如实记）**：这些分拣行只出现在**启动摘要的标准输出**里，`unimute-report.json` 还没有这一栏——模组列表界面因此读不到「刚才搬走了什么」。对照：`grep -rn "InputSorting" src/main/java` 只有 `boot/UnimuteEntry.java` 一处消费者，`failure/LoadReport.java` 里没有分拣行。

**据此能做什么**：放错目录时不必自己找原因，摘要会写搬去了哪；光影包不要指望本加载器读取；数据包要自己在存档里启用。

## 两种读数：转换阶段与装载阶段分开摆

同一批 45 个模组有两件事必须分开放，**缺任何一边都会被读成「可用率」**：

| 阶段 | 无条件分母 | 口径 | 读数（日期） | 数据来源 |
| --- | --- | --- | --- | --- |
| 转换阶段（计划阶段：转换 + 预检，不装载；`gaps` 里含注入阶段与补丁阶段未完成项） | 45 | `gaps==0` 的件记 `PLAN_OK` | 45 件里 **43 件测到：干净 4 / 带缺口 39**；**2 件没测到**（`solmaid-1.1.1-1.20.1.jar`、`waystones-forge-1.20.1-14.1.21.jar`，判定 PASS 但注入面没评估）；加载器侧整件拒绝 0、整件拒绝 0。另有 7 件带「必需依赖不在本批」一行（0 权重，不改比率）。**这一发报表自己的核对判据没过（清单 45 件 vs measured 43），所以它不是一份可引用的完整分布**（2026-12-21） | CI run `50679421664` / head `2851425e2`（同日更早一发 `50675480654` / `e238db745` 的数完全相同），作业 `batch acceptance (plan face, not a required check)` 的原样行 `ACCEPTANCE_BATCH group=all fabric-api-staged=yes total=45 PLAN_OK=4 PLAN_PARTIAL=39 REFUSED_OURS=0 REFUSED_MOD=0 DID_NOT_RUN=0 NOT_MEASURED=2 plan_ok_rate=0.0889(仅计划阶段，不是装载通过率)`，随后 `REPORT_FAILED kind=reconcile`；取法见 [`docs/current-state-sources.md`](docs/current-state-sources.md) §三 |
| 装载阶段（真装配，不启动游戏） | 45 | `LoadReport.summary().gaps==0` 才算干净 | **进入运行期且零缺口 0 件 / 进入运行期但带未生效明细 27 件 / 装配阶段被拒 18 件**（0+27+18=45，这一栏 45 件全测到）（2026-12-21） | CI run `50669174444` / head `bb8b6813c`，作业 `load-side acceptance (assemble only, dispatch only, not a required check)` 的原样行 `装载面分码分布：total=45 \| LOAD_OK=0 PARTIAL_LOAD=27 REFUSED=18 DID_NOT_RUN=0 NOT_MEASURED=0`，同源凭据 `COMPARABILITY corpus=45 manifest_sha256=65a19912…`；口径与复算见 §三之二 |

四句必须一起读：

1. **两种判定不合成一个通过率。** 转换阶段干净 4/43 说的是「算得干净」，装载阶段零缺口 0/45 说的是「装上了且零缺口」。任何一边单独出现，读者都会把它读成「这一批大多数能用」——所以本文不单独引用任一边，也不给加权总分。
2. **装载面这一栏不是今天主干上的读数。** 那一发于 2026-12-21 04:12（北京时间）取到，head 是 `bb8b6813c`，比今日主干 `e238db745` 早 3 个提交；`ci.yml` 已把它改成**只在手动 dispatch 上跑**（整条流水线最长的一件，实测 32.8 / 32.9 / 47.0 分钟），今日主干没有派发过，所以今天没有更新的装载面读数。按仓库自己的规矩，引用装载面读数之前要重派一发；本文引用的是最后一发的原样行，并写明它所在的 sha。
3. **数字变了多数是口径变了，不是好转。** 上一次核对通过的分布是干净 4 / 带缺口 25 / 加载器侧整件拒绝 1 / 整件拒绝 15（run `50597380559` / head `19c9b230`，2026-12-20）。当时「必需依赖缺失」记成整件拒绝；今天它记成缺口继续加载，另在 0 权重的「结构性依赖」一栏点名 7 件——于是 `REFUSED_*` 归零、`PLAN_PARTIAL` 从 25 涨到 39。**这两组数不许相减当趋势**：它们测的还是同一批件，判定规则不一样。
4. **带缺口的不算通过。** 无论哪一边，只要还有没实现的部分，就是加载器自己没做到，不进任何通过率的分子。

**`mods=none` 的启动证据只证明启动链路，一个模组都没装。** 沙箱那一发（run `49551685264` / head `e4fe5c49`，2026-12-15）的报表是 `artifacts:[]`、`clientDeclarations.mods:[]`；它证明的是「1.20.1 在隔离目录里起得来、走到主循环（`verdict=RAN_HANDOVER`、`main_exceptions=0`、`atlas=12`、`spawn=35`），而这一发是由该次 CI 用 `entry-jar.sh` 打出的入口 jar 启动的（作业日志 `UNIMUTE_BUILD … source=entry-jar`、`--entry-jar dist-entry.jar`）」。**它不能用于任何「模组能跑」的判断**，也不能替代上面 45 件的装载阶段读数——启动链路能拉起来，和「这个仓库有没有可玩版本」是两件事。

**据此能做什么**：判断一件模组今天卡在哪一步——算不出来、装不进去、还是装进去了但有明细没生效；三件事去看三行不同的数。

## 三种输入格式

一个模组文件按哪种格式装载，由它带哪份描述符决定；一个 jar 可以同时带多份（45 个测试模组里 4 个如此，见 [`AGENTS.md`](AGENTS.md)「目标版本判定」一节），判完主描述符，其余只读作佐证。

| 输入格式 | 描述符 | Unimute 答的加载器身份 |
| --- | --- | --- |
| Fabric | `fabric.mod.json` | `fabricloader` 0.15.11（0.15.x 线）；Fabric API 0.92.2+1.20.1（0.92.x 线） |
| Forge | `META-INF/mods.toml` | `forge` 47.4.28（47.x 线） |
| NeoForge | `META-INF/neoforge.mods.toml` | `neoforge` 47.1.0（47.1.x 线） |

**这些数字只有一个来源：[`contracts/version-identity.json`](contracts/version-identity.json)。** 版本区间求值取它，`Platform#getVersion()` / `Loader#getVersion()` 这类垫片也取它——两处各写一份号，迟早会出现「身份答 47.4.28、区间按另一个号比」的错配。本文只引用，不复制判据和取值依据。

两点照实说：`neoforge` 的 47.1.0 表示 1.20.1 一代的 NeoForge（那时它仍以 `net.neoforged:forge` 发布、沿用 Forge 编号），**没有用真实的 1.20.1 NeoForge 客户端 jar 验证过**；表里的号是**身份回答**，不是 API 承诺，`fabric` 那一行尤其如此——模组真去调 Fabric API 的类时，缺的是垫片，不是版本号。

**三份描述符都有读取路径，但真实件只有两路。** 45 个测试模组按 [`scripts/corpus-1201.tsv`](scripts/corpus-1201.tsv) 的文件名全是 Fabric 与 Forge 两路，没有一件 NeoForge 产物（`grep -ci neoforge scripts/corpus-1201.tsv` → `0`）。所以「三份都会被读」今天只对 Fabric 与 Forge 有读数；NeoForge 一路是代码在、没有真实件跑过。

**据此能做什么**：模组作者按自己的描述符对照本表，就能知道本加载器会对 `Platform.isForge()` 这类调用答什么；玩家能知道三份描述符各自的判据，以及哪两路已经有真实件跑过。

## 可选加速文件

**这件事本身是允许存在的**：往模组自己的 jar 里多放几个文件，让加载器读这份模组时少算一些东西（例如已经算好的索引、缓存），于是把它读进来更快。对外只说「可选加速文件」——可选、可删、缺了照常跑。

四条边界，一条都不能省：

1. **不许当新格式、新标准或新 API。** 正常模组不需要它；没有它照常加载，只是慢一点。不要求作者改一行代码，也没有需要作者实现的东西。
2. **对他方必须惰性无害。** 放进 Fabric / Forge / NeoForge / 原版或其它工具里，最坏的结果只是被忽略：不许导致任何加载失败或行为变化，不许覆盖别人占用的路径，也不许改描述符。
3. **默认关闭，作者知情并由作者开启。** 任何静默加入都算事故。今天加载器不往模组 jar 里写任何东西（加载缓存落在用户目录的 `~/.unimute/cache` 下，见 `src/main/java/dev/unimute/cache/LoadCache.java`）；这几个文件只能由作者本人放进去。
4. **对外只叫「可选加速文件」**——可选、可删、缺了照常跑。

按这四条，它不是「第几种标准」：没有作者同意，它不该出现在任何一个 jar 里；作者同意了，它也只是几个别的加载器与工具有权忽略的文件。

本文的读数都取自上游原样的模组文件（45 个测试模组是下载下来未经改动的 jar），也就是**没有加速文件**的那条路径——慢的那条。

**据此能做什么**：不必为这个词去找一份规范——它不要求作者改任何东西；判断一份 jar 是不是带了加速文件，只看它里面有没有那几个文件，以及是不是作者自己放的。

## 版本线：只有一条线在跑，其余是表和号

**产品能服务的版本只有 1.20.1。** 这不是判断，是索引里只有一行：`src/main/resources/dev/unimute/version/profiles/index.json` 只登记 `1.20.1`，`MappingProfile.forVersion` 查不到就带码拒绝，不会退回 1.20.1。

| 版本 | 符号表 | 映射表 | 宿主索引 | 真实产物 | 档 |
| --- | --- | --- | --- | --- | --- |
| 1.20.1 | 有（扫过 7436 个类、96612 个成员） | `libs/maps/` 六张 | 不落地，装配时从真实客户端 jar 现建 | 45 个测试模组的目标版本；沙箱启动（`mods=none`，不装模组）也只验这一版的启动链路 | **已实现** |
| 1.21.1 | 有（扫过 8269 / 111338） | `libs/version-tables/1.21.1/maps/` 三张 | 清单里两条，`index.kind=SKELETON`（只有签名与成员表，没有方法体） | 一件都没跑过 | **只有表和号** |
| 26.1、26.4 | 无 | 无 | 无 | 无 | **计划** |
| 26.3-snapshot-2 | 有（扫过 11028 / 145697） | 无 | 无 | 无 | **只有表** |

`libs/maps/` 今天有六张：`official-mojmap-intermediary`、`official-srg`、`mojmap-intermediary`、`mojmap-srg`、`srg-intermediary`、`yarn-intermediary`（`ls libs/maps/*.tiny | wc -l` → 6）。

跨版本的设计是「版本是数据，不是分支」：一份**版本档案**用固定的一组键描述一个 MC 版本（模组文件侧命名空间、运行期命名空间、重映射是 `required` 还是 `identity`、客户端映射表该有还是没有、加载器编号到 MC 版本的对照），新增一个版本是加一份档案，不是 fork 分支。`libs/version-tables/profiles/` 下已有 `1.21.1.json` 与 `26.4.json` 两份**写好但还不能服务**的档案，它们不在 classpath 上、产品侧零读者——那个目录自己会说明「加一版」的三步。

版本表的记录：`libs/version-tables/manifest.json` 登记 54 条，磁盘上只有 3 张（`1.20.1`、`1.21.1`、`26.3-snapshot-2`，都是 mojmap），其余 51 条带 `absent` 键写明「未随仓」。7 个早期版本（1.13–1.14.3）只有混淆名，`member.judgeable=false`，成员级不可判——Mojang 官方映射从 1.14.4 才开始提供，所以这不是缺活，是那一代根本没有可比的名字。

三个数今天是对齐的：`knownVersions` 记 `1.20.1`、`1.21.1`、`26.1`、`26.3-snapshot-2` 四个号，`minecraftVersions` 也是这四行，`versionLines` 两行（1.21.1 与 26.3-snapshot-2），磁盘上的表正是 1.20.1 / 1.21.1 / 26.3-snapshot-2 三张。**26.1 是唯一一个「登记了、但没有表」的版本**，它那一行按 `clientMappings=absent`、`remap=identity` 写成占位，依据栏写的是「依据为空」而不是编一个来源——「知道它长什么样」和「有它的字节」在数据里是两个值。

**据此能做什么**：装 1.20.1 之外版本的模组，会被带码拒绝而不是被硬塞进来；想看某个版本有没有可比的名字，去查上面那三处登记，不必猜。

## 判定只按宿主形状与证据，不按模组身份

这是本项目的一条红线，落地成独立契约条款（`contracts/clauses.json` 的 `CLS-033`），由构建期规则 **SC011** 强制：

- 产品匹配路径里出现测试模组集合中的模组 id 或模组名、并据此改变判定，**构建期直接失败**。匹配位置包括 `==`/`!=`、`equals`/`contains`/`get` 一族、`Set`/`Map` 形态的名单、`switch` 的 `case` 标签。消息文案、日志、javadoc 里写某个模组叫什么不算缺陷——说得出名字不等于据此改变判定。
- 理由写在那条条款里：判据一旦变成「我认得这个名字」，就会从「字节呈现出什么」滑到「作者记得哪些模组」，而记得的与没记得的之间没有可审计的边界。没记得的难啃模组文件会被静默当成正常件，或者反过来被当成缺陷——后一种会把加载器的未实现项洗成模组的问题。
- **确需按身份分支的事实只有一种合法形态**：写进带来源指纹的数据表 `dev/unimute/plan/ModIdentityBranch`。每个条目必须同时给发布模组文件的 `sha256` 与一条可独立复核的字节证据（哪个描述符的哪个键、或哪个类的哪条注解落在宿主哪个类上），缺一项 SC011 与构造器都拒。今天这张表有 5 条（sodium、iris、embeddium、rubidium、oculus；`grep -c 'new Entry(' src/main/java/dev/unimute/plan/ModIdentityBranch.java` → 5），都是「替换了渲染管线」这类没有宿主形状可判的事实。
- **这条规则不开第二条豁免通道**：`@ExplicitAbstain` 对 SC011 无效。身份分支要么有证据、要么没有，弃权标注本身不是证据。

代价照实说：这张表是 `coverage=known-only`，摘要里固定带这一行——名单之外的渲染管线替换者不会被认出来，它们的注入按普通宿主形状去解，解不动就如实记缺口。

**据此能做什么**：换了渲染管线的模组作者会看到自己的注入按普通形状去解，解不动时拿到的是缺口码而不是一条「按名字认得你」的旁路；也说明为什么同一件模组换台机器不会拿到不同判定结果。

## 能力：三档分开写

三档的定义：

- **已实现**——代码在，且有至少一条能指到真实输入的用例或读数；
- **如实降级**——做不到的那一档不假装过了，摘要或清单里有一行说明「这次没判过」，且不因此改变判定结果；
- **未验证 / 计划**——代码没有，或者代码在但没有任何真实输入跑过。

### 静默错误五条 P0

这一批指的是「编译过、加载不报错、但结论是假的」那一类：判据恒真、恒假、拿到空输入、有实现没入口、有产出没人读。逐条的码与读数在 [`docs/known-gaps.md`](docs/known-gaps.md)。

| P0 | 今天的样子 | 档 |
| --- | --- | --- |
| 重复注册检测 | 拆成两段：**计划期**解不出 `registryKey#id`（注册项标识符在类文件里是运行期值），这一行照实写 `uniqueness.facts=0 state=not-collected units=… sites=…` 并注明「判定读数在启动摘要里」；**判定结果**挪到入口点之后，由 `host/RegistrationUniqueness` 把「落地前声称的注册项」与「运行期读回的实际差集」合起来判一次，重名走 `REGISTRY_DUPLICATE` 并点名两侧完整 id | 已实现（判定路径）；真启动时的 `state=collected` 读数未取到 |
| 装载顺序第 1 档 | `host/LoadOrderFacts` 回答「是否注册进原版注册表 / 是否覆盖原版数据」，摘要出 `load-order tier1 artifacts=… yes=… no=… unknown=…`；`unknown` 能被数出来 | 已实现（`known-gaps.md` G-15：`LoadOrderTierOneFactsTest` 4 条绿 + 探针件 `load-order tier1 artifacts=1 yes=1 no=0 unknown=0 registry-sites=1`，对照件 `tier=3 … yes=0 no=1`；真实模组集合上的一行未取到） |
| 注入返回值强转 | `inject/injectAt/ReturnConversion` 是唯一判据，参数改写与 `@Redirect` 两处共用：同型不写指令，宽化补转换，引用型补 `CHECKCAST` | 已实现（`known-gaps.md` G-24：`ReturnCoercionTest` 12/12，探针件 `javap -c` 可见 `i2l`） |
| 映射表随发行包 | `build.gradle`：写指纹清单 `META-INF/unimute-maps.properties`、把表放进 `META-INF/unimute/maps/`，再由 `verifyShippedMaps` 这一份判据核条数与逐份 sha256——`jar` 收尾核一次，`verifyShippedArtifacts` 对真正出货的三只产物（`build/libs`、`build/loader-dist`、`dist/unimute-boot-*.jar`）再核一次，不一致直接 fail；读数打在 `JAR_MAPS_COUNTS` 一行里 | 已实现（`build/libs/*.jar` 上复算未取到） |
| Forge 系身份 | `LoaderClaims.select` 调 `ForgeLineIdentity`，摘要出 `identity family=forge-line …`；三条判据都不中时记 `LOADER_FAMILY_AMBIGUOUS` 并归缺口，不默认成 Forge | 已实现（`known-gaps.md` G-18：`ForgeLineIdentityTests` 11/11、`ForgeLineIdentityTest` 4/4、`LoaderClaimsTest` 8/8；启动日志原样行 `identity family=forge-line … verdict=forge decisive=minecraftforge_api isForge=true isNeoForge=false`，纯声明件判 `verdict=ambiguous`） |

### 垫片：按上游签名逐条实现，不按「测试模组会不会调」裁剪

垫片的公开面按上游保留。判据是 `Modifier parity` 这条检查规则（`tools/classgate/shims/fabric/check_modifiers.py`，跑在 CI 的 `build` 作业里）：把垫片类与上游 baseline 逐成员比可见性、`final`、`static`、`abstract`。今天这一行的原文（run `50675480654` / head `e238db745`，2026-12-21）：

```
OK: compared=5550 mismatches=0 missing=0 excess=0 excepted=11 excess-registered=36 stale-exceptions=0 stale-entries=0 upstream_source=baseline+jar
```

`excepted=11` 是产品会印给玩家的例外（如 `FORGE_PATCH_MEMBER_ABSENT`），`excess-registered=36` 是既有的可见性/`final` 具名通道。**52 条修饰符差异今天一条都不在两张例外表里**：52 = 本批 28 条 + 前几批 27 条（旧清单里有 3 个坐标重复登记，所以「凑够 52」这种数法永远对不上，**一律以检查规则为准**），逐条改法记在 [`docs/shim-modifier-excess.md`](docs/shim-modifier-excess.md)。

**定长签名不能拿 `varargs` 顶，这一件事有检查规则。** 模组字节码里 `logger.log(Level.WARN, "…", a, b)` 编译出来是 `invokeinterface log(Level,String,Object,Object)`——**定长那条**，不是 `Object...` 那条。少一条就是运行期的 `NoSuchMethodError`，而那句报错读起来像模组写错了。所以 `org/apache/logging/log4j/Logger` 按上游 2.19.0 补了 `p0`…`p9` 十个定长重载（`src/main/java/org/apache/logging/log4j/Logger.java`），语义与 varargs 族落到同一个写出点。同一文件里也写明**明确不声明**的那一族（`log(Level,String,Object…)` 的定长重载）：声明了会静默改掉本接口里所有定长族的绑定，那比缺一条更糟；它按缺口登记，不假装有。

检查规则是 `tools/lint/varargs-signature-debt.py`：拿上游基线（`libs/shim-upstream-surface-*.tsv.gz`，带 sha256 provenance）、**编译后的** `build/classes/java/main`（描述符是字节真值，不从源码猜）与源码三方比，两个方向都查——上游定长而我们只有可变参、上游可变参而我们只有定长，都会让预编译的 jar 在链接期撞 `NoSuchMethodError`。`--prove` 会注入一条合成缺口并要求脚本恰好报出那一条：「检查规则能失败」是这条检查规则自己的用例。这条检查规则今天只在本机跑（`ci.yml` 里还没有它这一步），按 2026-12-21 记录的原文：

```
varargs-signature-debt: baseline=shim-upstream-surface-fe28d5b9.tsv.gz
  classes=3471 members=19973 debt=0 corpus-referenced=0
PROVE ok: the checker reports exactly the injected row
```

**这一族的未完成项是 0，不等于垫片面补齐了**：同一份清单里还有「成员整个没声明」的那一族，见下面「垫片覆盖范围」与「今天的未完成项」。`org/apache/logging/log4j/**` 的逐条现状与剩余缺口写在 [`docs/log4j-shim-surface.md`](docs/log4j-shim-surface.md)。

为什么测试模组里的引用次数不用来裁剪公开面：手上只有这几组测试模组，真玩家会装没见过的模组，少一个成员就是别人机器上的 `NoSuchMethodError`；多一个没人调的方法不收费。

### 其余已实现的能力范围

**事件投递。** `ForgeEventFactory` 里有 101 个投递方法（`public static` 且方法体里真的 `post`），其中 24 个在别的文件里有调用方；被投递的事件类型 92 个，其中 19 个至少有一条可达的投递路径。`host/PostedForgeEvents` 维护两张表：15 条「真的投过」（每行带投递点的 `文件:行`），1 条「不代投递」（原因写在行里）。「投递点存在」与「投递点可达」是两个判据，两表由用例双向钉住。

这一段的 101 / 24 / 92 / 19 四个数是一次统计得来的，**统计日期与命令没有入库**——按本文的规矩，它们只能当描述，不能当读数；`host/PostedForgeEvents` 两张表的行数可以当场数，那两行才是读数。

**访问放宽（AW）判定档真的出数。** `JarInjectionTargetRegistry#accessOf` 用 `AccessWidenerView.of` 判「这个成员是否被这个模组放宽过」，`WIDENED` 不再是算得出来但没人读的一档。按 `docs/known-gaps.md` G-19 记录的 sha：lithium 30 条声明得 12 个 `WIDENED`、architectury 366 条得 128 个，与「不交出声明」的对照组 0 形成对照。

这一档说的是**判定**（「这个成员被这个模组放宽过」答得出来），不是**字节落没落地**。整批装配时改到字节上的处数仍是 0——那是另一件事，单列在「今天的未完成项」第一行；两个数不能互相替代。

**资源包监听器（客户端那半）。** 模组登记的监听器由 `ReloadListeners` 收着，`ReloadListenerFanout`（原版 `class_3302` 的实现，一个实例、每次重载都并）**并入原版重载列表**，登记事件在第一次重载的 HEAD 投一次，派发行是 `resource-reload kind=client …`。读数（`known-gaps.md` G-31）：真跑 `--run` 出现 `builtin-site target=net.minecraft.class_3304#method_18232(…) state=applied`，派发探针 `resource-reload point=CLIENT_RESOURCES dispatched=1 hooks=2 unresolved=1 failures=0 n=1`，`grep -rn fireResourceReload src/main/java` → 4。服务端那条是另一条重载管线，`ForgeEventFactory#onResourceReload` 全仓 0 调用，**仍然登记不上任何服务端监听器**。

### 今天的未完成项：四处硬缺口，逐条带读数

这几条不进任何通过率的分子，也不写成「基本可用」。它们的存在就是这个仓库「尚未稳定」的具体含义。

| 缺口 | 读数 | 出处 |
| --- | --- | --- |
| **访问放宽一条都没落到字节上** | `access-widener stage=… declared=1858 applied=0`——1858 条声明装进来了，改到字节上的 0 条 | 按 sha 记录：run `50606189131` / head `e39b6aa1a`，2026-12-20 整批装配的汇总行（取法见 [`docs/current-state-sources.md`](docs/current-state-sources.md) §十二）。**今日主干上没有新读数**：这一行只在整批装配时打印，本机跑不了，装载面作业今天没派发 |
| **零缺口的模组文件 0 件** | 装载面 `LOAD_OK=0`（45 件里 0 件零缺口） | run `50669174444` / head `bb8b6813c`，作业 `load-side acceptance` 原样行，2026-12-21 |
| **log4j 垫片面还剩一块** | `Logger` 已 383/383 一条不缺；**双方都声明了的 31 个类里仍缺 62 条成员**（`LogManager` 17、`ParameterizedMessage` 14、`LoggerContext` 13、`SimpleMessage` 6 …）；测试模组里 93 条 distinct 引用满足 82，**剩 11 条全在 `log4j-core`**——那 11 条不是签名缺失，是 appender/配置子系统还没实现 | [`docs/log4j-shim-surface.md`](docs/log4j-shim-surface.md) §1、§5（2026-12-21，基线 `log4j-api-2.19.0.jar`，上游 189 类 / 383 成员） |
| **`mods/` 分拣行还没进 `unimute-report.json`** | 分拣行只到标准输出，报表与模组列表界面读不到 | `grep -rn "InputSorting" src/main/java` 只有 `boot/UnimuteEntry.java` 一处消费者 |

**据此能做什么**：作者判断「我这件模组掉的东西该找谁」——上面四条都是加载器自己的未完成项，不是模组写错；尤其当一件真实模组掉东西时，默认归加载器（访问放宽或客户端渲染组），不归模组。

### 垫片覆盖范围

三个数是三次不同的量法，不许相加：

| 量法 | 读数 | 出处 |
| --- | --- | --- |
| 成员级棘轮（垫片公开面 vs 上游公开面） | `missing.total=1503` / `missing.open=917` / `extra.total=290` / `extra.open=75` | `libs/shim-surface/shim-surface-fill-baseline.txt`，随提交 `61861fb5b`（2026-12-21）按实测下调 |
| 类级（按上游 API 范围逐类核） | 上游 4615 个类，有 1098 个，缺 3517 | **这一行的读数今天不在仓里**：来源是一份未入库的交接表，取法也没有写进 `docs/current-state-sources.md`。按本文规矩，这三个数只当描述、不当读数；要引用先重做一次并写清命令 |
| log4j 一族单独看 | `Logger` 383/383；共有类里缺 62 条成员；测试模组里剩 11 条引用在 `log4j-core` | [`docs/log4j-shim-surface.md`](docs/log4j-shim-surface.md) |

运行期摘要能报 `shim.face.classes=… state=present` 与 `shim.coverage covered=P/T`（点名缺哪个成员）。两行都有读数（`known-gaps.md` G-35 / G-36）：从 jar 里删掉一个垫片成员（`Event#getPhase`）后 `covered` 从 `12/12 state=complete` 变成 `11/12 state=incomplete` 并点名那一行；真实件 `touhoulittlemaid-1.5.3-forge` 上 `shim.face.classes` 由 `absent`（`shim.demand.pending classes=208 reason=index.has-no-shim-source`）变成 `1146 state=present`，缺成员 208→8。覆盖面本身是这个小头。

### 未验证

- **端到端游戏内验证没有成立。** [`KNOWN-ISSUES.md`](KNOWN-ISSUES.md) 第 1、2 条：有一次端到端启动走到了世界生成、存档与玩家进档，随后在渲染初始化崩（`AbstractMethodError`，接口名没有传播到实现类）；那一次的日志没有入库，「当时是谁把游戏拉起来的」也没记录，所以它不是「宿主跑到了世界」的证据；整合树头上还有一条更早的方块注册期 `NoSuchMethodError`。所以本仓库现在**没有可玩版本**，也不声称稳定。
- **模组入口点执行未证明。** 发行件日志里只有 `entrypoints deferred pending=1`，没有 `entrypoint reached`。
- **注入生效性没有运行证据。** 五类原版注解（`@Inject` / `@Redirect` / `@ModifyArg` / `@ModifyVariable` / `@Overwrite`）的解析与落点生成在 `inject/**`，「字节码真的被改写并在游戏里生效」还没有实测结论。MixinExtras 注入族本轮已落地（`@WrapOperation` 同落点链式、单数 `@Slice` 闭区间、`@At.desc`，2026-12-27 采纳记录见 [`docs/architecture-final-review-adoption.md`](docs/architecture-final-review-adoption.md)），`@ModifyArgs` 与普通骨架 `AtReader` 的 `@At.desc` 仍按未承载登记。
- **接口注入还有 84 条抽象方法绑定没有兜底（R1）。** 模组一调用那些方法就可能抛 `AbstractMethodError`；这是冲发布底线前必须正面处理的头号风险，清单见 [`docs/architecture-final-review-adoption.md`](docs/architecture-final-review-adoption.md)。
- **20×50 模组校验（发布底线）没有跑过（R5）。** 本文任何读数都只到转换阶段、装载阶段与单元测试，不构成发布依据。
- **渲染组（Sodium / Iris / Embeddium / Oculus）、机械动力（Create）、车万女仆都没有在游戏里单独跑过。** 它们只有转换阶段与装载阶段的判定结果（见开头那张表与下一节），**没有**游戏内运行结论——「算得出来」与「装进去了」都不等于「跑起来崩不崩」。
- **注入阶段三处接线缺口（已定位，修复项，未完成）。** 跨模组落点（A 模组文件的注入落在 B 模组文件声明的宿主类上）、Mixin plugin 的否定判定（config 里的 `plugin` 读得进来，plugin 说「这份配置别用」没有接到装载决定）、优先级的三种写法（`@Mixin(priority=)`、config 的 `priority`、config 的 `mixinPriority` 都进得了排序键，排序没有用于装配顺序）。这三处此前的结局是同一个坏形状：**清单记了「已应用」，字节却没有装上**——记录上写着生效、运行期没有，是最坏的一种假绿。修完之前，注入相关的「已应用」读数都不能单独当生效证据。
- **资源包监听器（服务端）没有派发点。** 见上。

### 计划

- 按运行期检测到的客户端版本选档案（今天产品路径上只有 1.20.1 一份档案）；1.21.1 要先补 Fabric 那一路的 intermediary 表、自己的 AT/补丁阶段，再谈产物。
- 26.x 只登记了「知道它长什么样」（26.1 起客户端不再混淆，用 `remap=identity` 表达成普通档案），没有垫片、没有索引、没有任何模组文件。答一个还没实现的版本，比答「不支持」更糟，所以这一档不进任何求值。
- 在真实启动里取到 `uniqueness.facts=<n> state=collected` 那一行。判定路径已经在（见上面 P0 表），缺的是一次有真实模组文件的启动读数。

**不给日期承诺。** 上面每一条的消解条件都写在 `docs/known-gaps.md` 的对应 G 条目里。

## 拦截能力：45 个真实模组的判定结果（转换阶段细节）

**这一节是开头「两种读数」表第一行的展开**：口径是转换阶段（计划阶段），不装载。装载阶段那一栏（零缺口 0 / 带未生效明细 27 / 装配阶段被拒 18）在开头那张表里，两栏不许合并成一个数。

读法：

| 判定结果 | 件数 | 含义 |
| --- | --- | --- |
| 干净（`PLAN_OK`） | 4 | `gaps=0`，进通过率分子；这一步没有装载，所以不叫「跑通」 |
| 带缺口（`PLAN_PARTIAL`） | 39 | 计划算得出来，但 `gaps>0`（转换、注入、补丁三个阶段都有没做完的部分）。这一步**没有装载**，所以不写「进了运行期」；按本项目口径记 **REFUSED（加载器自己没做到的部分）**，**不进分子** |
| 加载器侧整件拒绝 | 0 | 这一发里没有一件因加载器自身缺陷被整件拒 |
| 整件拒绝 | 0 | 依赖缺失今天不再算整件拒绝（见下一段） |
| 没测到（`NOT_MEASURED`） | 2 | `solmaid-1.1.1-1.20.1.jar`、`waystones-forge-1.20.1-14.1.21.jar`：判定 PASS 但注入面没评估。未完成项没算过，既不进分子也不进任何一桶 |

**为什么「整件拒绝」是 0，而上一版是 15。** 必需依赖不在本次加载集合里，现在记缺口继续加载（`DEPENDENCY_MISSING`），不再整件拒；同一批发里另有 7 件单列在「结构性依赖」一栏（0 权重、不动比率）：`Steam_Rails-1.7.3+forge-mc1.20.1.jar`、`True_POWER_of_Maid-1.20.1-1.2.3.jar`、`createaddition-fabric+1.20.1-1.3.4.jar`、`iris-1.7.6+mc1.20.1.jar`、`solmaid-1.1.1-1.20.1.jar`、`supplementaries-1.20-3.1.45-fabric.jar`、`waystones-forge-1.20.1-14.1.21.jar`。那一栏是给提供测试模组的一方补件的名单，不是判定结果。**两组数不许相减当趋势**：判定规则变了。

**这一发不构成一份可引用的分布。** 报表自己的核对判据没过（`清单件数=45` 与 `measured=43` 对不上，输出 `RECONCILE_FAILED`），CI 因此在这一步红。所以本文只列原样行里的分项数，不给 `plan_ok_rate` 之外的任何比率，也不把它当「今天大多数模组能算」。上一次核对通过的分布是干净 4 / 带缺口 25 / 加载器侧整件拒绝 1 / 整件拒绝 15（run `50597380559` / head `19c9b230`，2026-12-20）。

**本文只有一种说法：** 还没实现的功能（注解、声明、配置键）是加载器自己的问题，不是免责。`gaps>0` 的模组文件在报表里单列一栏，那一栏的目标是**归零**，不是「可接受」；只有四类算非加载器问题——模组冲突、模组重名、重复模组、不正常依赖，而且每一条都要写出「哪个模组文件、和谁冲突、冲突的 id 或依赖是什么」。冲突类问题一律显式拒绝并停止，不做「先到者胜」或软化降级。

**据此能做什么**：提供测试模组的一方据此补件（上面点名 7 件的依赖），模组作者据此判断自己的件是「算不出来」还是「算得出来但有缺口」，而不会把带缺口读成通过。

## 归因：三桶、主仪表与三条反虚低判据

跑批产物逐件带一个归因值，`LoaderMain` 逐件印 `attrib=` 后面跟三个取值之一（加载器自己没做到 / 模组缺陷 / 冲突），末尾一行 `attrib-summary … our_debt_ratio=`。折法只写一处（`failure/DashboardBucket`）：

| 归类桶 | 仪表三桶 |
| --- | --- |
| 还没实现的功能 / 加载器自缺陷（做错了） / 加载器缺陷（不变量被破坏） / 环境 | **加载器自己没做到** |
| 模组缺陷 | 模组缺陷 |
| 模组冲突 | 冲突 |

判「落地程度」与判「判定结果」是两条轴，混起来会把未完成项算成通过：

| `LoadReport` 的落地程度 | 落地含义 | 通过率里的位置 |
| --- | --- | --- |
| `FULLY_EFFECTIVE` | 进了运行期、零缺口 | 进分子。今天 0 件 |
| `PARTIALLY_EFFECTIVE` | 进了运行期、有缺口 | 记 REFUSED（加载器自己没做到），**不进分子** |
| `REFUSED` | 没进运行期 | 按码归因，只有四类非加载器问题进分子 |
| `UNKNOWN` | 算不清 | 既不进分子，也不当通过 |

**主仪表是「加载器自己没做到的拒绝率」，看的是它随测试模组集合变难怎么走，不是它越小越好。** 换掉旧仪表的原因是它能被刷：项目的策略是「不支持就带码拒绝」，任何一件难啃的模组只要被拒掉就不再出现在通过率里；如果它的拒绝还能被记成「模组缺陷」，仪表就会随着测试模组集合变难而**变好**。三条判据把这条路堵死：

1. **证据不足一律算加载器的**：残余归因的默认档是加载器自己没做到，所以「说不清是谁的问题」不会变成「模组的问题」；
2. **缺口优先**：一件模组文件只要带缺口（`gaps>0`）就是加载器自己没做到，哪怕它同时被一条模组缺陷拒绝——两条记录都在，仪表只数「这一件里有没有加载器的问题」；
3. **两张表打架也算加载器的**：同一个码，产出点算出的归属与码表统计桶折成三桶后不一致时，一律算加载器自己没做到并记 `disagreements`（不许挑对加载器有利的那一行）。

统计口径：按**件**计数（不是拒绝条数，一件背五条拒绝也不能顶五件）；分母是**全部已判定件**（含干净通过）；没有结果行的件不进分母——「没跑起来」既不是通过、也不是任何一桶。分母为 0 时写「未取到」，不写 0.0。

一条命令从产物算三桶件数与占比：

```bash
python tools/batchload/buckets.py <产物文件>          # 人读
python tools/batchload/buckets.py --json <产物文件>   # 机器读
```

这个脚本只计件、不重判归属：产物缺 `attrib=` 字段记「未取到」（退出码 3）、被拒或带缺口却写着 `attrib=none`（4）、产物自述与实算不一致（5）——三种都是拒绝出数，不猜 0。

**身份特例条数降为副仪表。** 「产品里有多少条按模组身份分支的条目」只数 `ModIdentityBranch` 那张表的行数，它是可见性指标，不是主仪表：它可被「把难件全拒掉」刷低——拒掉的件根本走不到身份判定，特例条数自然不涨，而主仪表会同时恶化。所以两条并读，任一条单独下降都不算好转。

**据此能做什么**：读任何一份跑批产物，都能自己折出「这一批里有多少件是加载器自己的问题」，并且知道某条数字变好时该去查哪条反虚低判据。

## 覆盖率：无条件分母、门槛，与今天的读数

任何比例都按同一个形状给：**分子是命中条数，分母是这一批全部引用条数（无条件），并写明门槛**；解析失败**计入未解析那一侧**，既不算命中，也不当成「目标不存在」。

映射命中（成员引用能不能落到宿主成员上，口径是**注入阶段的成员投影**，不装载、不启动）的读数：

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

**据此能做什么**：判断一件模组掉的东西是「名字翻不出来」还是「加载器没实现那块」；两者要修的地方不同，前者看这张表，后者看上一节的未完成项表。

## 健壮性：45 个玩家意外场景

口径只有一句：**不能崩、必须有结果行、必须说得清**。路径里有中文和 emoji、下到一半断网、jar 被改名、堆只有 16 MB、系统时间是 1970、跑到一半被强杀——都被当成一等场景（`docs/robustness-scenarios.md`，复现用 `scripts/robustness/run-all.sh`）。

最近一次完整读数的结局分布（提交 `da843491c`，2026-12-19；读数文件 `~/.capy/artifacts/captain-p1knad/logs/robustness-final-merged/results.tsv`，取法见 [`docs/current-state-sources.md`](docs/current-state-sources.md) §四）：

| 结局 | 件数 |
| --- | --- |
| 带码拒绝 | 18 |
| 通过（`PASS`；这 15 件全部是「通过但有缺口」，没有一件 `gaps=0`） | 15 |
| 参数错（退出码 2，有一行明文） | 6 |
| 被打断（`KILLED`，不参与拒绝/崩溃统计） | 2 |
| 本机构造不出（记「未取到」，不拿别的场景顶替） | 3 |
| 没跑起来（装载中删掉 jar，退出码 3 且无结果行——按口径不记成「被拒绝」） | 1 |
| **崩溃** | **0** |

一句话：45 个意外场景里没有一次「加载器自己崩了」，每一个跑起来的场景要么有结果行、要么有一行参数错说明；没跑起来的那 1 个照实记「没跑起来」。

**据此能做什么**：把一件畸形或半坏的文件丢进来时，知道会得到一行说明而不是一个崩溃；也知道「1 件没跑起来」不等于「1 件被拒绝」。

## 构建与验证

**CI 是唯一的构建。** [`.github/workflows/ci.yml`](.github/workflows/ci.yml) 跑在 GitHub 的 runner 上（`ubuntu-latest`，Temurin JDK 21）。本机不构建：16 GB 物理内存、约 4.3 GB 分页文件的机器上多开 gradle 会以 `Native memory allocation (malloc) failed … Chunk::new`、`daemon disappeared unexpectedly` 或 `os::commit_memory … DOS error 1455` 收场——那是提交额与句柄耗尽，不是代码红，重试只会更糟。所以**编译、静态检查、测试、判定环节全部只看 CI**，判绿要 run id + sha + 作业结论，谁嘴上的绿都不算。

**唯一合并判据：`main` 上 `ci` 工作流的 `build` 作业全量绿（`compileJava compileTestJava staticCheck` + `test --continue`）。**
其它 workflow（`at-surface`、`slim-classpath`、`player-surface`、`mod-matrix`、`adapters-removable` 等）只提供附加读数，
**它们在同一个 sha 上成功不代表可合**；同一个 sha 上两边结论相反时，以 `ci` 为准，不以「反正有一条是绿的」为准。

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

第二条带 `if: always()`：静态检查红了测试照样跑，否则得到的信号是「没跑」而不是「跑红了」。判定环节另有作业：`batch acceptance (plan face)` 一次算完 45 个（不是必需检查）、`judge-shards` 分四片、`load-side acceptance`（只在手动 dispatch 上跑，实测 32.8 / 32.9 / 47.0 分钟，不是必需检查）。**这两组「实测」时长都没有随文留下 run id**——它们是描述，不是可复核的读数；要引用时长请附那次的 run id。

**两面分工（2026-12-20 定）：PR 上只跑轻量面，全量面在 `main` 上跑。** 轻量作业 `pr-light` = `compileJava compileTestJava staticCheck` + 改动包对应的测试子集（`dev.unimute.<改动包>.*`；只动 `contracts|schema` 时跑 `dev.unimute.contract.*`；都不命中就明写 `filter=none` 并跳过用例），实测一发 2.48 分钟（同样没有随文留下 run id，只当描述）。它会在日志与 step summary 里各打一行 `PR_LIGHT scope=… full=NO`，写清**未跑**的是全量测试 / 45 件判分 / 装载面 / 主机索引——**PR 上的绿只说明「编得过、静态检查没撞规则」，合并判据只认 `main` 上的全量**。批次面走 `workflow_dispatch --ref batch/next`。

**校验用的哈希链：只在 CI 里重算，只许追加，不许重算。** `contracts/frozen-*.json` 的重算归 `freeze` 作业（`workflow_dispatch` 带 reason 才触发），本机没有任何产出一份冻结清单的路径——手工改清单等于伪造那条专门用来抓篡改的链。

`contracts/frozen-chain.json` 今天的状态（`python -c` 读 `entries` 与末条，见 [`docs/current-state-sources.md`](docs/current-state-sources.md) §十一）：**424 条**，末条 `seq 424` / 版本 `1.2.451` / 锚定提交 `bb8b6813c`；每条的 `previousEntrySha256` 指向上一条，所以改动或删掉其中一条就要重算它后面每一条——那等于亲手改写专门用来抓篡改的那条链。历史真被改过时，唯一合法修法是**追加一条边界条目**：自带提交锚在真实历史里、点名具体事实（哪个 sha 已不在祖先链）、旧条目一条不删。今天链上有一处这样的边界，落在 `seq 180`；门禁读最新那条边界，之后每一条必须链接连续。

**推送走 SSH 前缀。** 这台机器的 https 会卡在凭据弹窗上，卡住时看起来像「推不上去」：

```bash
git -c url."ssh://git@github.com/".insteadOf="https://github.com/" push
```

**怎么读今天的 CI。** 只认 `main` 最近一次运行，不看历史。红的读法：`compileJava compileTestJava staticCheck` 失败即挡路；静态检查的豁免只有两类——带条款与理由的 `@ExplicitAbstain`，以及 [`src/main/java/dev/unimute/check/RuleScanner.java`](src/main/java/dev/unimute/check/RuleScanner.java) 对上游包名前缀垫片（`org/spongepowered/`、`net/fabricmc/`、`net/minecraftforge/`、`org/apache/logging/`、`cpw/mods/`）的 SC002–SC004 范围豁免，且这个豁免还要求该文件带一行 `upstream:` javadoc。其余 finding 一律算红。`test` 里依赖真实测试模组的用例逐条走 JUnit assumption，`UNIMUTE_REAL_MODS_STRICT=1` 下两套实现不同构（`convert/RealArtifactTest` 缺失即真失败，`host/RealArtifactTraceTest` 只记 skipped），所以 **skipped 不等于 passed**。

**今天的实际状态要分两层说：一发是「跑起来但红在冒烟」，另一发是「整发没起来」。**

**最新一发**（run `50679421664` / head `2851425e2`，2026-12-21）：`Compile and static check`、`Modifier parity`、`Test`、`Host index` 都是 success；红的是同一个冒烟步骤，原样行：

```
assembly-line=static-member-patch skipped reason=no-demanded-members table-rows=16
run-verdict=PASS balm-forge-1.20.1-7.3.44.jar mods=balm,kuma_api units=1
LOADER_DIST_FAILED kind=skip-without-pass run-exit=1 verdict=PASS balm-forge-1.20.1-7.3.44.jar
```

**上一发跑起来的那次**（run `50675480654` / head `e238db745`）红在同一个步骤的另一种拒绝上：`LOADER_DIST_FAILED kind=no-assembly-line run-exit=0`。

两发红的成因不一样，但都出在**检查规则只认一种结局**这一类上：产品在「本次加载集合里没有任何模组文件引用补丁表里的成员」时打的是 `static-member-patch skipped reason=no-demanded-members`（`src/main/java/dev/unimute/host/patch/HostPatches.java:158`）——装载完成点走到了、判定 PASS，但这条事实行早先不在判据的白名单里（`no-assembly-line`）；判据改宽到认 `skipped` 之后，同一件 `balm-forge` 又落在「判定 PASS 而退出码 1」这个组合上（`skip-without-pass`）。**`skipped` 是一个合法结论，不是通过率，也不是失败**；而「判定 PASS、退出码 1」这个组合本身是另一件事，今天两边还没有对齐——在那一行变成 `LOADER_DIST_SMOKE ok` 之前，冒烟这一步不产生任何可引用的读数。

**中间还有一发整发没起来。** run `50678803920`（head `fb19c06d8`）一个作业都没有启动，GitHub 的结论原文是「This run likely failed because of a workflow file issue」：`.github/workflows/ci.yml:780` 里一个 `0x01` 控制字符（`sed` 的反向引用 `\1` 被写成了控制符）让整份工作流读不进去。已由 `2851425e2` 改回 `\1`，并加了一道本机可跑的 `WORKFLOW-YAML-INVALID` 检查规则。

**「整发没起来」和「跑起来红了」在报表上是两件事**——和结果行那条纪律同源：没起来的运行既不是通过、也不是失败，它连一条读数都没产生。看 `main` 的绿红之前，先确认那一发的作业清单不是空的。

同一天的 `batch acceptance (plan face)` 作业红在**报表核对**那一步（`REPORT_FAILED kind=reconcile`，见「拦截能力」一节），不是件本身跑不出来。

所以本文里的读数都是按 sha 记录的：「45 个真实模组 · 转换阶段」取自 run `50679421664` / head `2851425e2`（2026-12-21），「45 个真实模组 · 装载阶段」取自 run `50669174444` / head `bb8b6813c`（2026-12-21 04:12），「45 个意外场景」取自 `da843491c`（2026-12-19）。要看今天，去 Actions 读 `main` 最近一次运行，别读历史。

打包侧三条容易踩的：`./gradlew jar` 出的是薄 jar，直接启动会缺依赖；发行用的入口 jar 由 `bash scripts/entry-jar.sh` 打（`dist/unimute-boot-0.1.0.jar`），它在打包前自己调 `scripts/build-gate.sh` 检查本机是否有一次成功的构建，检查不过以退出码 5 拒绝。

随包的三样：**jackson、asm、night-config**。night-config 之所以要随包而不是指望运行期已有：Forge config 垫片一族引用了 13 个 night-config 类型（`IConfigSpec` 甚至 `extends` 真库的 `UnmodifiableConfig`），而 vanilla 1.20.1 的库清单里 `*night*` 命中 0 条——只有装了 Forge 的客户端才有。`scripts/runtime-libs.sh` 因此把它翻成正判据：`core` 与 `toml` 两个坐标缺一即失败，理由写在那条检查旁边。

**据此能做什么**：自己核任何一条读数（run id + head sha + 作业名 + 原样行都在）；也知道今天的红是「判据还没跟上换件」和「报表核对」，不是编译不过。

## 架构

一条链，按阶段分开：

| 阶段 | 路径 | 做什么 |
| --- | --- | --- |
| 输入分拣 | [`src/main/java/dev/unimute/convert/InputKind.java`](src/main/java/dev/unimute/convert/InputKind.java)、[`src/main/java/dev/unimute/host/InputSorting.java`](src/main/java/dev/unimute/host/InputSorting.java) | 先判 `mods/` 里每份文件是什么形态，再把不是模组的搬到对应目录 |
| 中间表示 | [`src/main/java/dev/unimute/ir/UmIr.java`](src/main/java/dev/unimute/ir/UmIr.java) | 三类模组文件翻译成的统一形状：模组元数据、依赖、入口点、注入声明、还没实现的功能。 |
| convert | [`src/main/java/dev/unimute/convert/**`](src/main/java/dev/unimute/convert) | Fabric / Forge / NeoForge 模组文件 → UMIR。`FabricConverter`、`ForgeConverter`、`NeoForgeConverter` 各自读自己的描述符，成员命名空间与 refmap 在此归位。 |
| depend / plan | [`src/main/java/dev/unimute/depend/**`](src/main/java/dev/unimute/depend)、[`src/main/java/dev/unimute/plan/**`](src/main/java/dev/unimute/plan) | 依赖求值（含 Maven 区间与加载器版本线）、计划期唯一性与装载顺序。 |
| preflight | [`src/main/java/dev/unimute/preflight/**`](src/main/java/dev/unimute/preflight) | 宿主索引与注入目标解析：`host/` 建类与成员的索引、`selector/` 解析选择器，`MixinPreflight` 与 `InjectionTargetRegistry` 把目标落到具体类与成员。 |
| inject | [`src/main/java/dev/unimute/inject/**`](src/main/java/dev/unimute/inject) | Mixin 等价的字节码变换：注解解析、注入点定位、改写并校验（`InjectionEngine`）。 |
| host | [`src/main/java/dev/unimute/host/**`](src/main/java/dev/unimute/host) | 类加载（`HostClassLoader`）、注册表（`HostRegistry`）、事件（`HostEvents`）、入口点执行、补丁装配（`patch/`）、以及 `InjectionWiring` 这条装配入口。 |
| boot | [`src/main/java/dev/unimute/boot/**`](src/main/java/dev/unimute/boot) | 启动链：`UnimuteEntry`、`LaunchPlan`、`launcher/`、启动界面 `ui/`、卡死现场 `watchdog/`。 |

**据此能做什么**：模组作者按「这件事该谁管」去找代码——形态判定在 `convert/InputKind`，搬运在 `host/InputSorting`，字节改写在 `inject/**`，垫片在 `src/main/java/<上游包名>/**`。

## 运行

```bash
java -Dunimute.mappings=<官方→intermediary 的 Tiny v2 映射文件> \
     -Dunimute.srgMapping=<TSRG2 表，或 mojmap→srg 的 Tiny v2 表> \
     -jar dist/unimute-boot-0.1.0.jar [原版启动参数]
```

- `-Dunimute.mappings` 必填，缺省以 `MAPPINGS_ABSENT` 拒绝：没有映射表就无法把 intermediary 名解析成官方名。
- `-Dunimute.srgMapping` 是模组字节的命名空间投影表（Forge 文件字节里是 mojmap 类名 + SRG 成员名，宿主只认 intermediary）。**它取一个路径**，认两种形态：`tsrg2` 表头的 TSRG2 表；或一份 mojmap→srg 的 Tiny v2 表，同目录下必须同时有配套的 `srg-intermediary-*.tiny`。不设这个属性时按序取第一个存在的：环境变量 `UNIMUTE_SRG_MAPPING` → 仓库 `libs/srg_to_official_1.20.1.tsrg`；都没有就退到**随仓的两表合成链**（`libs/maps/` 下的 `mojmap-srg-*` + `srg-intermediary-*`，按内容寻址、从工作目录向上找）。**用户目录的 gradle 缓存不是候选**——那会让结论随机器变。全都取不到时，引用官方名的模组文件逐条记 `MOD_MAPPINGS_ABSENT` 缺口、默认继续加载（`--strict` 下中止），不是整件拒绝；表在但读不出来是另一回事，归 `LOADER_DEFECT`，不降级成「表不存在」。
- 客户端 jar 与库清单由**外部启动器**按原版启动参数提供（它们不在入口 jar 里），模组放在游戏目录的 `mods/` 下；游戏本身始终由 Unimute 的入口类起，不由任何上游加载器起。
- 契约文件（`contracts/clauses.json`、`contracts/version-identity.json`）随 jar 发布，读法是类路径优先；日志里的 `loader-identity source=classpath:…` 是它生效的证据，出现 `source=repo:` 说明还在靠开发机上的副本。

退出码：`0` 计划、`1` 拒绝、`2` 参数错、`3` 加载器崩溃、`5` 打包检查拒绝、`90` 看门狗主动停机。结果行在 **stdout**（`PASS` / `REFUSED` 及其下的逐条 `refusal`）；**「没有结果行」是没跑起来，不是被拒绝**。`exit=1` 同时是「拒绝」与「JVM 未捕获崩溃」的默认码，判读必须三项同看：退出码、结果行、有没有 `Exception in thread "main"`。

启动期有一只看门狗（[`src/main/java/dev/unimute/boot/watchdog/`](src/main/java/dev/unimute/boot/watchdog)），把「卡住了」变成一份能读的现场：`<gameDir>/unimute-watchdog.log` 记阶段心跳，超时或堆占用连续 10s 超 85% 时写 `unimute-watchdog-dump-<epoch>.txt`（线程栈 + 阶段 + 日志尾）并退出 90。

**据此能做什么**：起一次加载、拿到一行判定结果，并按三项同看分清「拒绝」「崩溃」「没跑起来」；跑不动时先看退出码与结果行，不必猜。

## 已知边界

威胁模型只覆盖两类：恶意/畸形模组输入必须显式拒绝 + 有码 + 不崩溃；正常模组不许误判。需要修改加载器本地 jar、伪造构建环境才能触发的形态不在范围内，只登记边界。

判「拒绝还是崩溃」必须三项同看，理由在「运行」一节；报表必须同时给**条数**与**性质**（还没实现的功能 / 模组缺陷 / 加载器缺陷 / 冲突 / 误杀）——条数下降但性质变坏，一律记回归。

**据此能做什么**：报告一个问题时能判断它在不在范围内；也能分辨「件数变少」是不是把问题从「加载器的未完成项」挪成了「模组的错」。

## 文档

- [`KNOWN-ISSUES.md`](KNOWN-ISSUES.md) —— 当前真实的未解边界（已修条目已清出），每条写了挡在哪、影响谁。读状态先读这份。
- [`docs/architecture-final-review-adoption.md`](docs/architecture-final-review-adoption.md) —— 2026-12-27 架构终审包（F1–F7）采纳记录、审查改动、未验证项与 R1/R5 两条红线。
- [`docs/corrections.md`](docs/corrections.md) —— 更正清单：判断错的与说得不准的，逐条写当时的说法、实际是什么、改在哪、哪个提交。
- [`docs/current-state-sources.md`](docs/current-state-sources.md) —— 本文每个数字的取法：哪条命令、读哪个文件、哪棵树的 sha。
- [`docs/known-gaps.md`](docs/known-gaps.md) —— 还没实现的功能按码分类的清单与消解条件。
- [`docs/terminology.md`](docs/terminology.md) —— 本文用的词怎么来的：每个原词换成了什么、为什么换、哪几处故意没换。
- [`docs/shim-modifier-excess.md`](docs/shim-modifier-excess.md) —— 52 条修饰符差异每一条怎么改成上游形态，以及检查规则原文。
- [`docs/log4j-shim-surface.md`](docs/log4j-shim-surface.md) —— log4j 垫片面逐族现状、`varargs` 冒充定长的检查规则与读数、剩余 62 条成员与 11 条 `log4j-core` 引用的归属。
- [`docs/ir-spec-v1.md`](docs/ir-spec-v1.md) —— UMIR 的形状。
- [`docs/host-index.md`](docs/host-index.md)、[`docs/preflight-resolution.md`](docs/preflight-resolution.md) —— 宿主索引与注入目标解析的判据。
- [`docs/real-mod-corpus.md`](docs/real-mod-corpus.md)、[`docs/robustness-scenarios.md`](docs/robustness-scenarios.md) —— 45 个测试模组与 45 个意外场景各自的口径。
- [`docs/refusal-tally-rules.md`](docs/refusal-tally-rules.md) —— 拒绝与统计口径（判定结果、归因、两栏分开统计）。
- [`docs/static-check-rules.md`](docs/static-check-rules.md) —— 静态检查规则各自在防什么，含 SC011 这条身份红线。
- [`tools/batchload/README.md`](tools/batchload/README.md) —— 不启动游戏的整组装载与三桶归因产物格式；占比用 `python tools/batchload/buckets.py <产物>`。
- [`docs/neo-forge-capabilities.md`](docs/neo-forge-capabilities.md) —— 三族 API 范围的能力对照。
- [`docs/launcher-pcl2.md`](docs/launcher-pcl2.md) —— 启动器接入。
- [`AGENTS.md`](AGENTS.md) —— 工程纪律：写权限边界、判据优先、什么算回归。

## 许可证

Apache-2.0，见 [`LICENSE`](LICENSE)。
