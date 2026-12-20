# 适配线：单一注册点、耦合清单与可摘除证明

本文是「Fabric / NeoForge 两条主适配线 + Forge 保留但可整体摘除」这件事的落地记录。
判据分三层，从弱到强：

1. **能说清**：哪些 Forge 相关的东西在公共路径上、为什么在那儿、挪走的代价是多少（第 2 节，逐条 `文件:行`）；
2. **能摘掉**：删掉一个单元之后整棵树仍然编译、`staticCheck` 零发现、整套用例跑完且**新增失败为零**（第 3 节，CI 作业）；
3. **能说清摘掉了什么**：缺席时那一格式的模组文件拿到的是**带码的拒绝**，不是「不是模组」「元数据缺失」「静默跳过」（第 1.2 节）。

---

## 1. 唯一注册点

### 1.1 三件套

| 文件 | 作用 |
| --- | --- |
| `src/main/java/dev/unimute/convert/adapter/ModFormatAdapter.java` | 单元契约：`convert` / `convertWithNested` / `entrypointArguments()` / `declaredCodes()` / `descriptorEntry()` |
| `src/main/java/dev/unimute/convert/adapter/AdapterOutcome.java` | 归一结果：`Converted`（每模组一条）/ `Refused`。装配层只认这一对 |
| `src/main/java/dev/unimute/convert/adapter/AdapterRegistry.java` | **全仓唯一一处**把格式绑定到实现类 |

登记表本身（`AdapterRegistry.DECLARED`，三行，此外没有第二处）：

```java
new Declaration(LoaderClaims.Format.FABRIC,   "dev.unimute.convert.fabric.FabricAdapter"),
new Declaration(LoaderClaims.Format.FORGE,    "dev.unimute.convert.forge.ForgeAdapter"),
new Declaration(LoaderClaims.Format.NEOFORGE, "dev.unimute.convert.neoforge.NeoForgeAdapter")
```

右侧是**类名字符串**，注册表按 `(MappingProfile, TargetProjection)` 构造器反射实例化。

### 1.2 缺席是一条带码的拒绝，不是一次静默跳过

- `ClassNotFoundException` → `Presence.Absent` + 立刻产出一条 `FORMAT_ADAPTER_ABSENT`（经 `Refusals.refuse`）；
- 之后每一件该格式的模组文件都走 `AdapterRegistry#convert`，拿到**同一条码、同一句人话**的拒绝，
  `subject` 是那件模组文件，理由里点名缺的适配器类；
- 它同时进启动摘要（`absenceNotes()`），所以玩家看得到「这一版不带这种格式」。

归因写成 `LoaderInternal(..., reproducibleWithoutAnyMod = true)`。**这一条是踩出来的**：写 `false` 时分类器把它降级成
`ATTRIBUTION_UNPROVEN`，码当场消失（本笔实测过一次，用例 `AdapterRegistryPresenceTest#absentAdapterRefusesWithItsOwnCodeInsteadOfAnEmptyList` 抓到的）。

反方向也钉死了：**类在、却构造不出来**（缺构造器、不是实现类型、自报格式与登记不符）一律抛 `IllegalStateException`，
不退化成缺席。缺席只表示「这次构建里没有这个单元」，不表示「这个单元写坏了」。

### 1.3 单元边界（摘除作业按这份清单删）

| 单元 | 主源文件 |
| --- | --- |
| fabric | `convert/fabric/FabricAdapter.java`、`convert/FabricConverter.java` |
| neoforge | `convert/neoforge/NeoForgeAdapter.java`、`convert/NeoForgeConverter.java` |
| forge | `convert/forge/ForgeAdapter.java`、`ForgeConverter.java`、`ForgeModClass.java`、`ForgeRefusalSignal.java` |

**`convert/forge/ModsTomlScan.java`（630 行）与 `ModsTomlSections.java`（74 行）不在 Forge 单元里**，
尽管它们住在 `convert/forge/` 目录下。它们被 `LoadUnits`（公共路径，见第 2.2 节第 2 条）与
`ModsTomlSections` 的调用方共用，是「住在 forge 目录里的共享件」。这是本目录形态最误导的一处，
但改目录要动 `src/test` 下已冻结的 import（`AccessTransformerBlockTest`、`ForgeTopLevelScalarTest`、
`ForgeTomlFixtures` 都 import `dev.unimute.convert.forge.ModsTomlScan`），按纪律由 `主` 在同一批里做。

---

## 2. 耦合清单

### 2.1 已消除：装配层对具体格式的直连（取证于 `079d01497`，本 PR 之前）

| 位置（旧） | 是什么 | 为什么在那儿 | 挪走的代价 |
| --- | --- | --- | --- |
| `host/LoaderPipeline.java:3,10,14` | import 三个转换器 | 装配层直接 `new` 转换器、按 `switch (format)` 分派 | 已消除：装配层不再 import 任何格式实现类 |
| `host/LoaderPipeline.java:551,553,555`（`571-573` 同） | 三个转换器字段与 `useTargetProjection` 的重建 | 同上 | 已消除：换成一个 `AdapterRegistry`，投影变了整体重建 |
| `host/LoaderPipeline.java:1515,1536,1551` | 三段 `case FORMAT -> { instanceof 链 }` | 每个格式的 `Outcome` 类型不同，只能逐个 `instanceof` | 已消除：归一成 `AdapterOutcome`，`switch` 由密封类型保证穷尽 |
| `host/LoaderPipeline.java:593-596` | `ENTRYPOINT_ARGUMENTS_BY_LINE`：`"neoforge" ? NeoForge… : Forge…` | 入口点实参能力按线选表 | 已消除：能力声明进单元（`entrypointArguments()`），装配层只按 `sourceLoader` 标签问注册表 |
| `host/LoaderPipeline.java:58-61`（旧） | `FABRIC_METADATA` / `NEOFORGE_METADATA` / `FORGE_METADATA` 三个字面量 | 报「没有可判定元数据」时逐条点名核过哪三份 | 已消除：改由 `AdapterRegistry#descriptorEntries()` 给出——摘掉一腿之后，报错里不会再写「核过那一份」这种那次构建做不到的话 |
| `convert/NestedModules.java:6,637-639` | import + `switch (chosen.format())` 三路 | 内嵌层也要按格式转换 | 已消除：走注册表 |
| `convert/NestedModules.java:682-699` | `converted(Object)` 里 6 段 `instanceof` | 同上 | 已消除：`AdapterOutcome` 两个变体 |
| `convert/NestedModules.java:633`（旧） | `ForgeLineGap.lineFor(...)` 直接写在公共路径 | Forge 线身份分不清的未实现项只有这一处产出 | 已消除：改成 `adapter.evidenceNotes(...)`，产出点跟着单元走 |

### 2.2 仍存在：格式词汇与格式判据留在公共路径

这些**不是漏改**，是当前架构里有意保留的交界。逐条写清「为什么」与「挪走的代价」。

| 位置 | 内容 | 为什么在那儿 | 挪走的代价 |
| --- | --- | --- | --- |
| `convert/LoaderClaims.java:74,77,80` | 三份描述符条目名常量 | 格式判定要在**装哪个适配器之前**回答：这是「这份模组文件像哪种格式」的词汇 | 让每种格式自带描述符名 → 判定改成遍历注册表；代价是判定结果会随「这一版带了哪些适配器」变化，而 `LoaderClaims` 的判据（证据级、平票序）是按固定三种格式写的。**建议保留**，只在 `LoadUnits` 侧改成按注册表枚举 |
| `convert/LoaderClaims.java:135` | `TIE_ORDER = List.of(FORGE, NEOFORGE, FABRIC)` | 平票时的固定次序，决定「两份描述符都自洽时按谁装」 | 挪进单元就没有全局序了（每格只知道自己）。**必须留在公共路径**，但要写进契约 |
| `convert/LoaderClaims.java:276-278` | `Chosen#forgeLine()`：`format == Format.FORGE` | 「1.20.1 的 Forge 与 NeoForge 共用 mods.toml」这件事的唯一判据 | 挪走的代价：`ForgeLineGap` 与 `CapabilityGapCodes` 的缺口判据都要跟着改。**保留** |
| `convert/LoaderClaims.java:383-410` | `declaredClasses(jar, format)`：按格式取「这份声明点名的类」 | 计划期唯一性（A3）要按单元取类摘要，而它发生在转换之前 | 挪走要求适配器在「还没转换」时就能回答类清单 → 得把这一步也做成单元能力。**代价大、收益小**，保留 |
| `convert/LoaderClaims.java:655,688,745` | TOML 声明解析与 `Format.FORGE` 的兜底判定 | 判定层要能读 toml 才能比证据级 | 同上，保留 |
| `convert/LoadUnits.java:5,215-217` | `import dev.unimute.convert.forge.ModsTomlSections` | 多模组展开要按 `[[mods]]` 分段读——这是**格式共有的 TOML 结构**，不是 Forge 私有 | 这是**唯一一处「非 forge 单元 import 了 forge 目录里的类」**。正确归宿是 `convert/toml/`；代价是三个冻结测试文件的 import（见 1.3）。**本笔不动，交给 `主`** |
| `convert/FormatScope.java:36,76,85,124-132` | `FORGE_LOWCODE` 与 `isLowcode()` | `modLoader="lowcodefml"` 的模组文件没有代码入口是正常形态 | 全仓只有 `ForgeConverter:946` 一个消费者，且 `FormatScope.decide` 在产品里**没有调用点**。挪走/删掉都可以，但先要有人确认它是不是给 IDE 或测试用的分诊工具——**本笔只记录，不动** |
| `convert/ForgeLineGap.java:32`、`convert/NeoForgeIdentityReferences.java` | 「1.20.1 的 Forge 线与 NeoForge 分不清」的未实现项 | 两条 Forge 线共用这个判据，放在任一单元里都会让另一条依赖它 | **必须留在公共路径**。产出点已按线分到各单元（`evidenceNotes`） |
| `failure/Refusals.java:90,511-618` | 11 条 `FORGE_*`、8 条 `NEOFORGE_*`、`NOT_A_FORGE_MOD_ARTIFACT`、`NOT_A_NEOFORGE_MOD_ARTIFACT` | 码表是公共资产：报表按码聚合，一张表才能核对 | 挪进单元 → 每格式一张表、报表要合并多表，且「登记一个码就要有产出点」的守卫得改成按单元跑。**保留**；代价已经量化：摘掉一单元，它的 9 条码失去产出点（第 3.3 节） |
| `failure/CapabilityGapCodes.java:453,455` | `FORGE_ENTRYPOINT_ABSENT` / `NEOFORGE_ENTRYPOINT_ABSENT` | 同上（未实现功能清单族） | 同上 |
| `failure/CodeLabels.java:746,753` | 两条缺口码的人话 | 玩家读的那句话必须与码同表 | 同上 |
| `failure/AttributionTable.java:76` | `NOT_A_FORGE_MOD_ARTIFACT → MOD_DEFECT` | 归因表是公共资产 | 同上 |
| `host/LoaderPipeline.java:85-94` | `HOST_PROVIDED` 里的 `"forge"` / `"neoforge"` / `"fabric"` / `"fabricloader"` | 这是**依赖 id**（模组声明 `depend: forge`），不是适配器 | 与适配器无关。**保留** |
| `preflight/host/PreflightTableBundleMain` | 预检包按 `1.20.1-47.4.28` 造，包里几张表的组成随「有没有 Forge 适配器」而变 | 这条**不是读代码读出来的**，是摘除作业的基线差分挖出来的：摘掉 Forge 之后，`PatchProvenanceTest` 写坏的那张 `three-source` 表不再被 `fromDirectory` 认，于是「坏表必须被拒」什么都不抛（2 条新增失败）。**这是本次作业最有价值的产出之一**：它说明「去掉 Forge」不只是编译通过，包内容也会变。 | 要让它与适配器无关，得先把预检包的输入（哪些表、由谁产出）从「版本线」上解耦——那是另一个单元的事。本笔只记录，并把该用例按「单元专属用例」处理（`UNIT_EXTRA_TEST`，理由写在脚本里） |

### 2.3 不在适配层范围内（摘除适配器不影响，也不要混进这条清单）

`host/**`、`adapt/**`、`src/main/java/net/minecraftforge/**`、`net/fabricmc/**`、`org/spongepowered/**`
是**运行期**垫片与宿主 API：它们由模组字节码经反射/注入消费，与「输入格式怎么翻译」是两件事。
摘掉 Forge 适配器之后这些类仍在（本笔的摘除作业只删 `convert/` 下的单元），因为一个 Fabric 模组文件也可能引用
`net.minecraftforge.eventbus.api.Event`（跨平台模组文件的正常形态）。

一个更细的事实：**Fabric 的入口点实参能力今天借的是 Forge 垫片那张表**
（`convert/fabric/FabricAdapter#entrypointArguments` 返回 `ForgeEntrypointArguments.declared()`）。
这是改动前装配层的原样行为，本笔按原状保留并在类上写明；要换成 Fabric 自己的表，先得给出「Fabric 侧提供哪些类型」的真实依据。

---

## 3. 可摘除的证明

### 3.1 判据

`scripts/adapter-removal.sh --unit <forge|neoforge|fabric> --apply` + `.github/workflows/adapters-removable.yml`：

| # | 判据 | 落点 |
| --- | --- | --- |
| ① | 真的删掉了列出的文件 | `EXCLUDE main=… / EXCLUDE test=… / DEP_CLOSURE …` 逐条打印 |
| ② | 删完仍 `compileJava compileTestJava staticCheck` | 作业步骤 `Compile and static check without the unit` |
| ③ | 单元产物类确实不在 | `ADAPTER_ABSENT_ON_CLASSPATH unit=… path=… verified=yes` |
| ④ | 整套用例仍跑完 | `test --continue` |
| ⑤ | **与基线逐条比对：新增失败为空** | `comm -13 baseline after`，非空即红；`resolved` 也打印 |

第 ⑤ 条为什么不是「全绿」：主线上本来就有已知红（例：`MappingManifestTest#everyTinyTableInTheDirectoryIsRegistered`，
本机全量树上同样红）。拿全绿当判据只有两种后果——这一腿永远红没人看，或者有人去改那条红用例。
逐条集合比对照同时证明两件更强的事：**摘除没带进任何新红**，且**摘除没把哪条红藏起来**（`resolved` 会列出来给人核）。

### 3.2 本机先行验证（同一套操作，非 CI）

| 检查 | 结果 |
| --- | --- |
| 全量 `javac src/main/java`（1244 文件） | 0 error |
| 排除 Forge 单元（4 文件）后 `javac` | 0 error |
| 排除 NeoForge 单元（2 文件）后 `javac` | 0 error（两条主适配线互不依赖） |
| 摘 Forge 后 `javac src/test/java`（909 文件） | 0 error |
| 摘 NeoForge 后 `javac src/main` + `src/test` | 0 error / 0 error |
| 摘 Forge 后 `staticCheck` | `OK: 0 findings — 规则 SC001…SC011 全部通过` |
| 摘 Forge 后 `dev.unimute.failure` 包 | 179/179 通过 |
| 摘 Forge 后 `AdapterRegistryPresenceTest` | 6/6 通过，打印 `ADAPTER_REMOVAL_GATE format=forge class-present=false state=absent` |

### 3.3 摘除的代价是可数的

```
ADAPTER_ORPHANED_CODE unit=forge    code=FORGE_MOD_METADATA_INVALID          （共 9 条）
ADAPTER_ORPHANED_CODE unit=neoforge code=NEOFORGE_MOD_METADATA_INVALID       （共 9 条）
```

「有码登记、没产出点」这件事在完整树上由 `RefusalTableAlignmentGuardTest` 守着；摘除后它必然报这几条，
所以作业把这一族守卫**显式排除并打印**（`ADAPTER_TABLE_GUARD_EXCLUDED`），同时保留一条仍然在跑的带码拒绝
（`FORMAT_ADAPTER_ABSENT`）——摘掉单元之后，玩家读到的仍然是「这一版不带这种格式」，不是「模组坏了」。

### 3.4 CI（真跑过一次，绿）

run [50592099330](https://github.com/JQYHWZL/Unimute/actions/runs/50592099330)，HEAD `199819cd3`，三腿全绿：

```
baseline        completed/success
remove-forge    completed/success
remove-neoforge completed/success
```

原样读数（来自 `build/removal.log` 与差分步骤）：

```
ADAPTER_UNIT unit=forge    main=4 tests=60 orphaned-codes=9 apply=1
ADAPTER_UNIT unit=neoforge main=2 tests=47 orphaned-codes=9 apply=1
ADAPTER_ABSENT_ON_CLASSPATH unit=forge    path=build/classes/java/main/dev/unimute/convert/forge/ForgeAdapter.class verified=yes
ADAPTER_ABSENT_ON_CLASSPATH unit=neoforge path=build/classes/java/main/dev/unimute/convert/neoforge/NeoForgeAdapter.class verified=yes
ADAPTER_REMOVABLE unit=forge    baseline=18 after=9 new=0 resolved=9
ADAPTER_REMOVABLE unit=neoforge baseline=18 after=9 new=0 resolved=9
```

读法：两腿各自删掉 4 / 2 个主源文件与 60 / 47 个测试文件；`baseline=18` 是未删改树上的失败集合（已知红 +
加新测试文件的清单登记红），摘除后剩 9 条，**新增 0 条**；`resolved=9` 是在这一腿里不再出现的基线红——
必须逐条核对它们是不是「因为用例被摘掉了」，这个数不是越小越好。

`orphaned-codes=9` 是摘除的代价：该单元独占的 9 条拒绝码失去产出点。这一栏由作业显式打印，不静默。

「排除了哪些路径」的原文在 `removal.log` 里（`EXCLUDE main=… / EXCLUDE test=… / UNIT_EXTRA_TEST / KEEP / DEP_CLOSURE /
ADAPTER_TABLE_GUARD_EXCLUDED` 逐条），并作为 artifact `removed-<unit>-failures` 留档。

---

## 4. 主次对照表

用户口径：Fabric 与 NeoForge 是**主适配线**，Forge 保留但非主。

| 维度 | Fabric（主） | NeoForge（主） | Forge（保留，非主） | 依据 |
| --- | --- | --- | --- | --- |
| 真实模组集合（45 件，按文件名） | 15 件 | **0 件** | 16 件 | `scripts/corpus-1201.tsv` 的文件名；14 件文件名不带格式标记（其中数件是多描述符模组文件）。**这是文件名口径，不是内容口径**，见第 5 节 |
| 转换器规模 | `FabricConverter` 1927 行 | `NeoForgeConverter` 2038 行 | `ForgeConverter` 1931 行 | `wc -l` |
| 专用拒绝码 | 6（+ 共享码） | 9 | 9 | `AdapterRegistry` 单元的 `declaredCodes()` |
| 引用它的测试文件 | 40 | 16 | 35（含 7 个 `convert/forge/` 专属） | `grep -rl` 引用范围 |
| 入口点能力声明 | 借 Forge 垫片表（如实记录） | `NeoForgeEntrypointArguments.declared()` | `ForgeEntrypointArguments.declared()` | 各适配器 |
| 摘除作业 | 脚本支持（未进 CI matrix） | **CI 一腿** | **CI 一腿** | `adapters-removable.yml` |
| 文档 | 本文 | 本文 + 第 5 节 | 本文 | — |
| 已知缺口 | 无独立缺口清单 | **见第 5 节（4 条）** | 无（非主，不再投入） | — |

**缺什么，逐栏写清（本笔不硬补）**

- Fabric：缺一份「Fabric 侧入口点实参能力」的真实依据（今天借 Forge 那张表）；缺一腿自己的摘除作业
  （`--unit fabric` 已支持，但 CI matrix 只排了两腿——按判据只需要证明 Forge 可摘、两主线互不依赖）。
- NeoForge：见第 5 节。
- Forge：不缺东西，缺的是**投入理由**。它的价值是「45 个测试模组里 16 件按文件名是 Forge 系」，删了就有玩家少装一片。

---

## 5. NeoForge 缺口报告

### 5.1 与 Forge 共用多少

| 项 | 度量 |
| --- | --- |
| 代码行（去空行/注释后，行集合交集，**上界**） | `NeoForgeConverter` 1577 行里有 **531 行（47.8%）**与 `ForgeConverter` 逐字相同；反向 51.8% |
| 共享件 | `convert/forge/ModsTomlScan`（630 行，TOML 扫描）、`convert/forge/ModsTomlSections`（74 行，`[[mods]]` 分段）、`depend/NeoForgeModsToml`（1084 行）与 `depend/ForgeModsToml`（543 行）互为同构 |
| 共享判据 | `convert/ForgeLineGap` + `convert/NeoForgeIdentityReferences`（「1.20.1 两条线分不清」的未实现项） |
| 差异点 | ① 元数据条目名（`META-INF/neoforge.mods.toml` vs `META-INF/mods.toml`）；② `@Mod` 注解（`net/neoforged/fml/common/Mod` vs `net/minecraftforge/fml/common/Mod`）与 `dist` 元素；③ 依赖强弱（`type` 枚举 vs `mandatory` 布尔）；④ 侧别（注解 vs 顶层 `clientSideOnly`）；⑤ 占位符与 MANIFEST 键名；⑥ 入口点实参类型表 |

### 5.2 要它成为主适配线，还缺什么（清单，不实现）

1. **【最大】1.20.1 的 NeoForge 模组文件根本走不到这个单元。** `NeoForgeModsToml.PATH` 是
   `META-INF/neoforge.mods.toml`（1.20.2 起的形态），而 1.20.1 的 NeoForge 模组文件沿用
   `META-INF/mods.toml`（`LoaderClaims.java:77` 的注释写明这一点）。于是目标版本上，NeoForge 模组文件
   被当成 Forge 模组文件转，`ForgeLineGap` 记的那笔未实现项（`LOADER_FAMILY_AMBIGUOUS`）**正是这件事**。
   要补的是「1.20.1 NeoForge 线的判定与装载」，不是再造一个转换器。
2. **测试模组为零。** 45 件里按文件名 0 件 NeoForge；也就没有任何真实模组文件跑过 `NeoForgeConverter` 的主路径。
   缺的是**测试模组集合与用例覆盖**：`grep -l NeoForgeConverter src/test` 的 16 个文件里，绝大部分是夹具构造，
   真实模组文件那一档是空的。
3. **判定层没有 NeoForge 专属证据级。** `LoaderClaims` 的 `Claim`/`EvidenceLevel` 只区分 descriptor 与代码实质化，
   没有「`neoforge.mods.toml` 优先于 `mods.toml`」这种族内序（今天靠 `TIE_ORDER`）。
4. **能力声明的测试缺失。** `NeoForgeEntrypointArguments.declared()` 有一份表，但没有一条用例断言它与
   `ForgeEntrypointArguments` 的差集是**该有的那几条**——两条线的类型名在 1.20.1 上恰好相同，
   今天「按线选表」的正确性只由一条归因用例间接守着。

以上四条都**不在本笔实现**：本笔只保证「去掉它，树照样转」（第 3 节），并把缺口写成可派活的清单。
