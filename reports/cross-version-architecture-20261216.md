# 跨版本架构：辩论与定稿（1.13 → 26.x，用户口径 26.4）

> 范围：只出方案与风险。**不写产品代码、不改 `contracts/**` `schema/**`、不扫盘、不读 `D:/Minecraft/profiles/**`。**
>
> 证据口径：每条结论后跟 `文件:行`。无法在本仓库内核对的外部生态事实标 **[外部·未核]**，并附一条可执行验证命令；
> 预测标 **[推算]**，并写明用什么测量能证实或证伪。

---

## 0. 结论

**选 B：版本线（7 条）+ 能力档位（11 条），档案只是每条线的数据。**

但 B 的第一步不是建抽象层。仓里已经有三套与版本有关的数据结构，**没有一套接到产品上**（§1.1）；再加一层抽象只会让未接线的东西变成三套，而版本仍然只有一格能跑。第一步是把版本变成参数，并删掉五处绕过取档点的默认构造器（§1.3）。

- **不选 A（档案数据化）**：它能覆盖命名空间、映射方向、描述符族、加载器编号线这四个轴，覆盖不了垫片树、入口点签名、成员级可判性。卡住 1.13 的恰恰是最后一个轴。A 的症状是「能装载、不能玩」——闸门放行、运行期崩，而报表里只有 PASS/REFUSED 两栏，看不见这一档。
- **不选 C（相邻版本容错）作为定稿**：它最多覆盖 1.20 近邻，到 1.20.2 就断，永远到不了 1.13。但 **C 的第一步等于 B 的前两步**，所以 B 从 C 开始。

**各案最先坏的一格**：A → 1.13；B → 1.20.2；C → 1.20.2（且此后不可达 1.21）。理由见 §2。

---

## 1. 已核事实（只列会改变结论的）

### 1.1 三套版本数据结构，一套都没接到产品上

| 结构 | 数据量 | 产品消费点 | 证据 |
| --- | --- | --- | --- |
| `MappingProfile`（档案，硬编码） | 1 条（1.20.1） | **有**：`LoaderPipeline` 是唯一取档点 | `preflight/host/MappingProfile.java:471`、`host/LoaderPipeline.java:348` |
| `MappingProfile.load(Path)`（档案 JSON） | 0 份文件 | **无**，只有测试在调 | `MappingProfile.java:759`；`src/test/java/dev/unimute/preflight/host/MappingProfileTest.java:348` |
| `dev.unimute.symtab`（随仓符号表） | 3 版：1.20.1 / 1.21.1 / 26.3-snapshot-2，gzip 合计 2.65 MB | **无**：包外零引用 | `src/main/resources/symtab/lineage.json`；`grep -rn "symtab\." src/main/java` 除自身包外零命中 |
| `dev.unimute.preflight.version`（53 张表 manifest） | manifest 53 条，磁盘 **1 个** `.tsv.gz` | **无**：包外零引用 | `libs/version-tables/manifest.json`；`git ls-files libs/version-tables` |

推论：**「缺抽象层」是假命题。** 这三套东西各自都写得不差，缺的是「谁在什么时候读它」。跨版本的第一笔工作量在接线，不在抽象。

### 1.2 版本是常量，且有两处入口

- `convert/TargetVersion.java:36`：`String TARGET_MINECRAFT = "1.20.1";` —— 制品目标版本闸门读它（`:154`、`:217`、`:235`）。
- `host/LoaderPipeline.java:348-349`：装配期唯一取档点，读同一个常量；缺档抛 `MAPPING_PROFILE_ABSENT`（`failure/Refusals.java:229`、`MappingProfile.java:522`）。
- 已经参数化的只有引导层：`boot/BootMain.java:166` 的 `--version` 从版本 json 读库与参数；`boot/BootLayerClasses.java:13-20` 已手工区分两种引导形态（1.20.1 及更早 = 模块路径；1.21 起 = classpath）。

### 1.3 五处旁路：即使装配点传了别的档案，它们仍答 1.20.1

`convert/FabricConverter.java:164`、`convert/forge/ForgeConverter.java:322`、`convert/NeoForgeConverter.java:223`、`convert/NestedModules.java:239`、`convert/RefMap.java:111` 全部写死 `MappingProfile.minecraft1201()`。

这是三案共同的第一步障碍，也是最容易被漏的一半：装配点换档之后，`RefMap.parse(json, srg)` 与嵌套 jar 收集仍按 1.20.1 作答，症状是「一半按 1.21 投影、一半按 1.20.1」，且日志里看不出来。

### 1.4 表层是「全有或全无」

`preflight/version/VersionTables.java:244`：manifest 里任何一张表文件不在磁盘，`load` 立即抛 `TABLE_REJECTED` 并中止整份装载。53 条声明 vs 1 个文件 ⇒ **今天这份表根本装载不起来**，不存在「部分可用」语义。

`libs/version-tables/README.md` 自己写着 53 张表压缩后约 53.9 MB（解压约 768 MB）——「全部提交进仓库」这个前提从未成立过。这一格必须在方案里正面回答，不能靠「以后再说」。

### 1.5 命名空间能力：只认 TSRG2 一种 SRG 拼写

`convert/MemberNamespace.java:41` 的 `SRG_NAME = [mfp]_\d+_`、`:58` 的 `SRG_TYPED_NAME = [mfp]_\d+_[BCDFIJSZV]`，都是 TSRG2（1.17+）拼写。**legacy SRG（`func_1234_a` / `field_1234_a`）不在任何一格**；MCP 类名（`net/minecraft/item/Item`）也没有命名空间常量可填——`HostMemberProjection` 只有 `INTERMEDIARY` / `MOJMAP`。

**[外部·未核]**：1.13–1.16.5 的 Forge 制品编译目标是 MCP 类名 + legacy SRG。一件 1.16.5 制品即可定论：

```bash
unzip -p <1.16.5.jar> '*.class' | strings | grep -Eo 'func_[0-9]+_[a-zA-Z]+' | sort -u | head
```

输出非空 ⇒ 该线需要第三套命名权威（MCP/SRG），A 案在这一线不成立。

### 1.6 垫片树是单版本的

`src/main/java/net/minecraftforge` **445** 类、`net/fabricmc` **87** 类、`net/neoforged` **6 类（桩）**、`org/spongepowered` **71** 类、`org/apache/logging` **10** 类。

`net/neoforged` 那 6 类（`bus/api/Event`、`EventPriority`、`IEventBus`、`SubscribeEvent`、`fml/ModContainer`、`fml/common/Mod`）说明 1.20.2+ 的包根只被**登记**、没有被执行——桩比没有更危险：`ForgeConverter` 会把 NeoForge 制品按 Forge 路线接走，然后运行期 `NoClassDefFoundError`，报错指向模组。

### 1.7 语料：只有 1.20.1 是通过语料

| 版本 | 语料 | 性质 | 证据 |
| --- | --- | --- | --- |
| 1.20.1 | 45 件真实制品 | **通过语料**（当前 `PLAN_OK=1 / PLAN_PARTIAL=25 / REFUSED_OURS=19`） | `docs/known-gaps.md`、`handoffs/acceptance-runbook.md` |
| 1.21.1 | 45 件（15 NeoForge + 15 Fabric + 15 Forge） | **拒绝语料**，8 件已进 `convert/RealArtifactTest` | `docs/real-mod-corpus.md` |
| 其余 | 0 | — | — |

拒绝语料在 1.20.1 目标下得到 `TARGET_VERSION_MISMATCH` 是**正确拒绝**（`docs/real-mod-corpus.md` 抬头原话）。

---

## 2. 辩论

### 方案 A：每版本档案数据化

**机制已存在**：`MappingProfile.load(Path)`（`:759`）+ `deobfuscatedPlaceholder`（`:624`）+ `BY_VERSION` 由目录填充。1.20.1 的 JSON 形态已被用例钉死——`MappingProfileTest.java:348` 断言 `MappingProfile.load(json).equals(MappingProfile.minecraft1201())`。所以这条路零风险可验。

**能覆盖哪几条线**：档案的 10 个键只表达四件事——制品侧命名空间、运行期命名空间、映射方向与来源、描述符族与加载器编号线。

| 线 | A 够不够 | 为什么 |
| --- | --- | --- |
| 1.13–1.16.5 | 不够 | 差异在命名权威（MCP + legacy SRG），四格里没有一格能填（§1.5） |
| 1.18–1.20.4 | 够（但仍要重建垫片） | 差异主要落在命名空间与描述符族 |
| 1.20.5–1.21.x | 不够 | 注册 API 语义变了（组件化），不是名字变了 |
| 26.x | 够 | identity（`symtab/lineage.json` 的 26.3-snapshot-2 note） |

**要多少生成器**：1 个（manifest + 版本 json → 档案 JSON）。外加把 53 张表落盘（今天 1/53）——这不是生成器，是一个未回答的存储问题（§1.4）。

**哪里变成 N×M**：落在「档案说能装」与「运行期真能跑」之间那条缝上。N = 每版本一条档案，M = 每条版本线一套垫片/语义。A 只治 N。N=1 时看不出差别；N=7 时报表会出现「7 条档案全 LOADED、6 条运行期崩」，而崩溃点在垫片，报表里没有这一栏。

**最先坏的一格：1.13。** 两件事叠在一起：obf 表 `member.judgeable=false`（`libs/version-tables/README.md` 第三档），成员级注入目标无从判定；货侧 MCP 名 + legacy SRG 没有命名空间可填（§1.5）。结局不是拒绝，是 `gaps>0` → `PARTIALLY_EFFECTIVE`，永远到不了 PASS。

这正是用户那句话的机制形态：**「绿了过了」在这里表现为「装载成功、缺口一堆、判决栏写着部分生效」**，而不是任何一处红。

### 方案 B：版本线 + 能力档位，档案只是数据

**定义**：`VersionLine`（线 = manifest `lineage` 的一个**区段**，判据是「行为在同一处代码上真的变了」）+ `Capability`（有限枚举，每条一个产出点 + 一条反向用例）+ `Tier`（每条线对每条能力给 `ON / OFF / UNMEASURED`，OFF 也要有拒绝路径）。

**七条线**（每条都指到「这条线上哪一处代码必须不同」）：

| 线 | 区段 | 为什么必须断开 | 证据 |
| --- | --- | --- | --- |
| L1 | 1.13–1.14.3 | 无官方映射（obf），成员级不可判 | `libs/version-tables/README.md` 第三档 |
| L2 | 1.14.4–1.16.5 | 有 mojmap，但制品侧是 MCP 名 + legacy SRG | §1.5 **[外部·未核]** |
| L3 | 1.17–1.17.1 | 引导形态起点 + 一版独有的包根 | `BootLayerClasses.java:13-20`（形态）；包根 **[外部·未核]** |
| L4 | 1.18–1.20.1 | 现状线：`net/minecraftforge` + mojmap + `javafml` | `ModsTomlScan.java:39`、`ForgeConverter.java:140` |
| L5 | 1.20.2–1.20.6 | 包根分叉 `net/neoforged`、描述符 `neoforge.mods.toml`；1.20.5 起注册语义变 | `MappingProfile.java:575`、`net/neoforged` 6 类桩 |
| L6 | 1.21–1.21.11 | 同上 + 连续的渲染/物品模型改写 | **[外部·未核]** |
| L7 | 26.1–26.3（26.4 未登记） | jar 不混淆，命名空间 identity | `src/main/resources/symtab/lineage.json` |

26.4 不在 `libs/version-tables/manifest.json` 的 `lineage` 里（到 `26.3` + `26.3-snapshot-2`）。用户口径写 26.4，**我们手上的数据到 26.3**——这一格要先补一行 + 一张表，不是先写代码。

**十一条能力**：

| 能力 | 现状 | 产出点 |
| --- | --- | --- |
| `NAMING_MOJMAP_RUNTIME` | 有 | `HostMemberProjection.MOJMAP` |
| `NAMING_INTERMEDIARY_RUNTIME` | 有 | `HostMemberProjection.INTERMEDIARY` |
| `NAMING_MCP_ARTIFACT` | **无** | — |
| `SRG_LEGACY` | **无** | — |
| `SRG_TSRG2` | 有 | `MemberNamespace.java:41` |
| `FML_PACKAGE_FORGE` | 有 | `net/minecraftforge/**` 445 类 |
| `FML_PACKAGE_NEOFORGED` | **桩** | `net/neoforged/**` 6 类 |
| `FML_PACKAGE_FMLLEGACY` | **无** | — |
| `BOOT_MODULE_PATH` | 有 | `BootLayerClasses.java:13-20` |
| `BOOT_CLASSPATH` | 有 | 同一处 |
| `REG_COMPONENTS_V2`（1.20.5+ 注册语义） | **无** | — |

`BOOT_MODULE_PATH` / `BOOT_CLASSPATH` 不是新概念：`BootLayerClasses` 已经在实现它们，B 做的第一件事是**给它俩起名**——这正是「已有但没名字」的典型形态，也是为什么 B 比 A 便宜：B 把已有事实命名，A 另写一份数据描述同一件事。

**能覆盖哪几条线**：7 条全部。OFF 也是覆盖——它保证玩家看到「不支持的版本 + 一行理由」，而不是运行期崩。

**要多少生成器**：3 个，其中 2 个已存在。

1. 版本表层：已有（`libs/version-tables` 的 `inventory.py` / `build-all.py` / `verify-symbols.py`）。
2. 档案生成器：机制已有（`MappingProfile.load`），缺的是「按线生成一份 JSON」的脚本。
3. **能力需求测量器**：不必新写——`host/ShimDemandReport.java` 已在做同一件事（扫制品对垫片包的引用），只需按线喂语料。

**哪里变成 N×M**：落在 7 × 11 = 77 格。但 77 格不是 77 份代码：每格是「一条声明 + 一条用例」，多数格是 OFF，且能力跨线共用（`REG_COMPONENTS_V2` 写一次，L5/L6 共用）。真正的实现成本只在能力本身。

与 A 的关键差别：**A 的缝在报表外，B 的缝在报表里**——`UNMEASURED` 是一栏，不是空白。

**最先坏的一格：1.20.2。** 三条轴同时变：描述符族（`neoforge.mods.toml`）、包根（`net/neoforged`）、加载器身份。若档位按「版本号接近」切而不是按能力切，这一格会把同族判错：

- 1.20.1 与 1.20.2 = **不同线**（包根 + 描述符族都变）；
- 1.20.2 与 1.20.4 = 同线；
- 1.20.4 与 1.20.5 = **又断一次**（注册语义）。

这一格判错，1.20.5 之后全线误分类，而误分类的症状是「NeoForge 制品被当作 Forge 装载成功」，比拒绝更贵。

### 方案 C：只做相邻版本容错

**能覆盖**：1.20 / 1.20.1（同族），也许加 1.20.2–1.20.4 的「带码拒绝」。1.13 永远不可达。
**要多少生成器**：0。
**N×M**：没有 N（单点）。代价是永远无法回答 1.13——而用户原话是 1.13 到 26.4。
**最先坏**：1.20.2。容错能容「同一套 API 面的小改」，容不了「包根换了、类不在」；症状是 NeoForge 制品被 `ForgeConverter` 接走，`net/neoforged/**` 运行期 `NoClassDefFoundError`，而报错指向模组。
**判决**：不作定稿。但它的第一步（版本参数化 + 用 1.20 做第二格）**等于 B 的前两步**。

### 三案对比

| | A 档案数据化 | B 线 + 档位 | C 相邻容错 |
| --- | --- | --- | --- |
| 覆盖线数 | 3–4 条 | 7 条（含 OFF） | 1–2 条 |
| 生成器 | 1（+ 53 张表落盘未解） | 3（其中 2 个已存在） | 0 |
| N×M 落在 | 档案 × 垫片（报表看不见） | 线 × 能力（`UNMEASURED` 可见） | 无 |
| 最先坏 | 1.13 | 1.20.2 | 1.20.2 |
| 第一步 | 生成 1.20.1 档案 JSON | 版本参数化 + 给已有两套表接消费点 | 同 B 第一、二步 |

---

## 3. 定稿建议

### 3.1 第一步（一个逻辑单元：可编译 + 两条用例）

**目标**：装配期不再有第二个答案。

| 改动 | 文件:行 | 内容 |
| --- | --- | --- |
| 取档变成参数 | `host/LoaderPipeline.java:348-349` | 档案由构造参数给；留 `forTargetVersion(String)` 工厂作为唯一「按版本取档」入口 |
| 删掉五处旁路 | `FabricConverter.java:164`、`ForgeConverter.java:322`、`NeoForgeConverter.java:223`、`NestedModules.java:239`、`RefMap.java:111` | 默认构造器删除，编译期逼所有调用方显式传档案 |
| 目标版本收敛到一处 | `convert/TargetVersion.java:36`、`host/cli/CliSurface.java:398` | `TARGET_MINECRAFT` → `TargetVersion.target()`，取值来自 `boot` 已解析的 `--version`（`BootMain.java:166`） |

**证明用例**：`src/test/java/dev/unimute/host/PipelineProfileSeamTest.java`

1. `profileComesFromTheParameterNotFromTheConstant`：用 `MappingProfile.deobfuscatedPlaceholder("26.3-snapshot-2","26.3-snapshot-2")` 建管线，断言 `pipeline.profile().id()` 是该 id；再断言一件 1.20.1 制品在该管线上**不**得到 `MAPPING_PROFILE_ABSENT`（即常量没被读）。
2. `missingProfileRefusalNamesTheVersion`：`MappingProfile.requireForVersion("1.19.2")` 抛 `MissingProfile`，detail 同时含 `1.19.2` 与现有档案清单（现状已满足，这条防回归）。

**验收命令**：`./gradlew compileJava compileTestJava`（crew 规则：只编译，不跑 check/test）。

### 3.2 第二步：第二格选 26.x，不选 1.21

**为什么是 26.x**：`src/main/resources/symtab/lineage.json` 的 note 写明 26.x 客户端不再混淆、不需要任何映射表（identity）。映射轴成本为零，`deobfuscatedPlaceholder` 正好表达 identity + 官方名。1.21 则需要 mojmap 表落盘 + `net/neoforged` 垫片，是第二贵的线（仅次于 1.13–1.16.5 的 MCP 权威问题）。

**加的数据**：

- `libs/version-profiles/1.20.1.json`：由 `minecraft1201()` 序列化；用例 `MappingProfileTest.java:348` 已能证明两者相等，零风险。
- `libs/version-profiles/26.3-snapshot-2.json`：identity + 官方名 + 三族 formats + 编号线取 `libs/version-tables/loader-versions.json`。
- `libs/version-profiles/manifest.json`：版本 → 档案文件 + sha256，消费方读时核对指纹，不符带码拒（与 `VersionTables.java:244` 同口径）。

**加的数据闸**：`src/test/java/dev/unimute/contract/VersionProfileManifestTest.java` —— 每个 profile 文件的 sha256 必须与 manifest 一致；每条档案 `minecraftVersion` 必须在 `libs/version-tables/manifest.json` 的 `lineage` 里；`emptySlots()` 非空的档案（占位档案）不许进 manifest。

**为什么值得做**：这是第一次让第二个版本真的走到 `LoaderPipeline`。即使 26.x 在垫片层必然失败，失败点会**在报表里可归因**（S7 垫片），而不是 `MAPPING_PROFILE_ABSENT`。

### 3.3 第三步：能力档位（数据 + 闸）

**数据**：`libs/version-lines/<line>.json`，每条线对 11 条能力给 `ON|OFF|UNMEASURED`，每格带一行理由 + 一条证据引用（manifest 里的 version 或语料 ledger 行）。

**闸**：`src/test/java/dev/unimute/contract/VersionLineDeclarationTest.java`

1. 每条线对每条能力都必须是**显式取值**，缺格失败；
2. 每条 `ON` 能力必须至少有一个产出点（扫 `src/main/java`，与 `staticCheck` 同口径）；
3. 每条 `OFF` 能力必须有至少一条拒绝路径用例（码 → 用例名映射表）；
4. 每条线必须至少有一个证据引用。

第 2 条和第 3 条是这套东西的全部价值：没有它们的档位表就是一张注释。

### 3.4 第四步：能力需求测量（脚本产出，不交给模型判断）

按 crew 第 4 节「能脚本化的判定不交给模型判断」：每条线「真实要求哪些能力」由 `host/ShimDemandReport` 跑该线语料得出，输出 `records/<line>/demand.tsv`。没有语料的线，该栏写 `NOT_MEASURED`（`docs/known-gaps.md` 已在用这个口径），**不许**用「预计」填。

判据：一条线进入「可支持」档之前，必须先有 `demand.tsv`；没有它就是 `UNMEASURED`，不进任何通过率分母。

### 3.5 「承认这条版本线做不了」的判据

三档，全部可脚本判定：

| 档 | 判据（全部满足才成立） | 落点 |
| --- | --- | --- |
| **可支持** | ①该线至少 1 件真实制品 `gaps=0`（PASS 口径）；②该线所有 `ON` 能力都有产出点与反向用例 | `contracts/version-identity.json` 该线 `supported=true` + `docs/known-gaps.md` 一行 |
| **只拒绝** | ①有档案；②该线每件真实制品的首个拒绝码**全部**指向该线的 `OFF` 能力（不是 `UNMAPPED_DECLARATIONS` / `MERGE_*` 这类结构码） | 拒绝码表登记 + Mods 屏显示「不支持的版本：X（能力 Y 未实现）」 |
| **做不了（放弃）** | 满足下列任一条并留下证据：①该线可再分发的映射权威缺失（`member.judgeable=false`，或 legacy SRG 无解析器）；②该线在官方版本 json 上无法把原版拉到主菜单（atlas 12 条 + spawn 进度）；③连续两轮，该线全部真实制品的**首个非能力-OFF 拒绝码不变**，且该码产出点指向结构缺件 | `contracts/version-identity.json` 增 `unsupportedVersions` + `unsupportedBasis`；`docs/known-gaps.md` 写明该码与该线；UI 按「不支持的版本」显示 |

判据 ③ 是最关键的一条，它把「做不了」从情绪变成测量：**如果卡住我们的东西每轮都在变（在补的能力里），那是进度；如果两轮不变且不是能力，那是墙。**

三条都要写成可执行脚本：③ 的输入是两轮的 `records/` 拒绝码直方图，输出是 `unchanged=yes|no`，不接受人工判断。

### 3.6 明确否掉的

1. **给 45 个版本各建一条档案**（A 的极端形态）：档案之外的三轴不变，得到 45 条「能装载」和 1 条「能玩」。
2. **按版本号比较归族**：`symtab/VersionLineage.java` 的 javadoc 已写明 `"26.3".compareTo("1.20.1")` 会把 26.3 判成更早；归族只能读 `lineage` 区段。
3. **把 obf 表当 mojmap 用**：会把「命名空间差异」说成「模组引用了不存在的东西」（`libs/version-tables/README.md` 原话）。
4. **让 `VersionTables.load` 变成「部分可用」**：那会让「这版没表」与「这版没这个符号」混成一个答案。正确做法是**每条线一份 manifest**，不是放宽一份 manifest。
5. **把 `net/neoforged` 6 类桩当支撑**：桩会让 NeoForge 制品被 Forge 路线接走、装载成功、运行期崩，比直接拒绝贵。

---

## 4. 未验证清单（每条带一行验证命令）

| 事实 | 影响 | 验证 |
| --- | --- | --- |
| 1.13–1.16.5 制品是 MCP 名 + legacy SRG | 决定 L2 是否需要第三套命名权威 | `unzip -p <1.16.5.jar> '*.class' \| strings \| grep -Eo 'func_[0-9]+_[a-zA-Z]+' \| sort -u \| head` |
| 1.17 独有 `fmllegacy` 包根 | 决定 L3 是否单独成线 | `unzip -l <1.17.1-forge.jar> \| grep fmllegacy` |
| 1.19.3 创造模式标签重写 | 决定 L4 内部是否需要再断 | 比对 1.19.2 / 1.19.3 的 `CreativeModeTab` 注册调用面 |
| 1.20.5+ DataComponents | 决定 L5 内部是否断成两条 | 一件 1.20.5 NeoForge 制品里 `DataComponentType` 的引用 |
| 26.4 是否存在 | 用户口径到 26.4；我们数据到 26.3 | `libs/version-tables/manifest.json` 的 `lineage` 未含 26.4 |

---

## 5. 复核命令（每条都在本仓跑过，附实际输出）

按 crew 第 4 节「能脚本化的判定不交给模型判断」，本文三条承重判断各自给一条可复算的命令。

**判断一：三套版本数据结构都没有产品消费点。**

```bash
grep -rn "symtab" --include=*.java src/main/java | grep -v "^src/main/java/dev/unimute/symtab/"      # 期望：无输出
grep -rn "preflight.version" --include=*.java src/main/java | grep -v "^src/main/java/dev/unimute/preflight/version/"  # 期望：无输出
grep -rn "MappingProfile.load(" --include=*.java src | grep -v "src/test"                              # 期望：只有定义那一行
```

实际输出：前两条**无输出**，第三条只有 `MappingProfile.java:759` 的定义行。

**判断二：53 张表只落盘 1 张，且 `VersionTables.load` 是全有或全无。**

```bash
ls libs/version-tables/*.tsv.gz | wc -l        # 期望 1
python -c "import json,io;print(len(json.load(io.open('libs/version-tables/manifest.json',encoding='utf-8'))['tables']))"  # 期望 53
```

实际输出：`1` / `53`。配合 `VersionTables.java:244`（表文件不存在即 `TABLE_REJECTED`）可推出「今天这份表装载不起来」。

**判断三：26.4 未登记。**

```bash
python -c "import json,io;m=json.load(io.open('libs/version-tables/manifest.json',encoding='utf-8'));print([v for v in m['lineage'] if v.startswith('26')])"
```

实际输出：`['26.3-snapshot-2', '26.1', '26.1.1', '26.1.2', '26.2', '26.3']`——没有 `26.4`。

**附加自检（本文所有 `文件:行` 引用）**：33 条引用逐条比对过原文，0 条落空、0 条指到空行。复核者可用同一脚本模式重跑：
抽取 `\.(java|json|md):\d+` 的引用，逐条读该行首 120 字，与文中括注的语义对照。

**需要第二人复核的判断**（本文件里不可脚本化的部分）：

1. §2 里「七条版本线」的断点位置——特别是 L2/L3 的分界（1.16.5 → 1.17）与 L5 内部（1.20.4 → 1.20.5）是否需要再断。
2. §3.5 的「做不了」判据③（两轮首个非能力拒绝码不变）——阈值是否该是「两轮」而不是「三轮」。
3. §2 方案 A 里「A 覆盖 3–4 条线」这个区间——它依赖 §4 未验证清单里的前两条外部事实，事实翻转时区间要改。

## 6. 本轮没做什么

- 没写产品代码，没改 `contracts/**` / `schema/**`，没扫盘，没读 `D:/Minecraft/profiles/**`。
- 没有样板数据：本文所有数字都是**读出来的**（文件行、`git ls-files`、`wc -l`、manifest 解析），没有一处估算。
- 矩阵单独一份：`reports/cross-version-matrix-20261216.md`。
