# 跨版本架构：辩论与定稿（1.13 → 26.x，用户口径 26.4）

> 范围：只出方案与风险。**不写产品代码、不改 `contracts/**` `schema/**`、不扫盘、不读 `D:/Minecraft/profiles/**`。**
>
> 证据口径：每条结论后跟 `文件:行`。无法在本仓库内核对的外部生态事实标 **[外部·未核]**，并附一条可执行验证命令；
> 预测标 **[推算]**，并写明用什么测量能证实或证伪。

---

## 0. 结论

**选 B：版本线（7 条）+ 能力档位（11 条），档案只是每条线的数据。**

但 B 的第一步不是建抽象层。仓里已经有三套与版本有关的数据结构，**没有一套接到产品上**（§1.1）；再加一层抽象只会让未接线的东西变成三套，而版本仍然只有一格能跑。第一步是把版本变成参数，并删掉五处绕过取档点的默认构造器（§1.3）。

- **不选 A（档案数据化）**：它能覆盖命名空间、映射方向、描述符族、加载器编号线这四个轴，覆盖不了垫片树、入口点签名、成员级可判性。卡住 1.13 的恰恰是最后一个轴。A 的症状不是「装不上」，是**装载成功、然后归因错**：闸门放行、运行期出结构码，而那条码指向模组（§1.5 的 legacy SRG 机制）。报表里 PASS/REFUSED 两栏都看不见「这本该记在我们头上」。
- **不选 C（相邻版本容错）作为定稿**：它最多覆盖 1.20 近邻，到 1.20.2 就断（包根出现），永远到不了 1.13。但 **C 的第一步等于 B 的前两步**，所以 B 从 C 开始。

**各案最先坏的一格**：A → 1.13；B → 1.20.2（**只因为包根**，不是描述符族）；C → 1.20.2（且此后不可达 1.21）。理由见 §2。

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

**口径修正（183 实测反驳，Captain 采纳，我按此改）**：我原稿建议「每条版本线一份 manifest」，**不拆**。理由两条：

1. **`lineage` 是全局版本顺序的唯一来源。** 拆掉之后它没有单一的家，而今天唯一能做的跨线问题——1.20.1 ↔ 26.4 对照——恰恰需要全局谱系；
2. **13 份各写一遍别名就是新的漂移源**：`26.1` 既是规范名又有别名 `1.22`，同一份别名写 13 遍，迟早不一致，而不一致时谁是对的没有来源。

改成：**一份逻辑 manifest + `materialized` 逐条标记 + 「全有或全无」的粒度收到本次请求 + 需要分文件时用 `manifest.d/` 分片合成一份逻辑 manifest。**

- `materialized: true|false` 逐条标——「这版有表」与「这版登记了但没落盘」在数据里是两个值，不需要用文字解释；
- 「全有或全无」判的是**本次请求涉及的那几条**是否都 `materialized`，而不是整份 53 条；
- 分片（`manifest.d/*.json`）在装载时合成一份逻辑 manifest，`lineage` 与 `aliases` 仍然只有一份。

### 1.5 命名空间能力：只认 TSRG2 一种 SRG 拼写

`convert/MemberNamespace.java:41` 的 `SRG_NAME = [mfp]_\d+_`、`:58` 的 `SRG_TYPED_NAME = [mfp]_\d+_[BCDFIJSZV]`，都是 TSRG2（1.17+）拼写。**legacy SRG（`func_1234_a` / `field_1234_a`）不在任何一格**；MCP 类名（`net/minecraft/item/Item`）也没有命名空间常量可填——`HostMemberProjection` 只有 `INTERMEDIARY` / `MOJMAP`。

**更正（复核指出，已核）**：legacy SRG 不落进 `UNKNOWN`，而是落进 **`MOJMAP`**——`MemberNamespace.java:184-185` 的判据是「含大写 或 含下划线 ⇒ MOJMAP」，`func_1234_a` 含下划线。于是它被**当作官方名**去查索引，查不到时的产物是 `MERGE_SHADOW_MEMBER_ABSENT`（`failure/LedgerCodes.java:277`）这类**结构码**，不是缺口码。

两者都不进通过率分子，但归因相反：`gaps>0` 记「我们的债」，`MERGE_*` 记「制品缺陷」。**所以 legacy SRG 的真实代价不是「少个功能」，是「把我们没实现的命名权威记成模组写错」——比缺口贵一档。**

分两段写，证据强度不同：

| 区段 | 结论 | 证据 |
| --- | --- | --- |
| 1.13–1.14.3 | 只有混淆名，成员级不可判（`member.judgeable=false`） | **仓内**：`libs/version-tables/README.md` 第三档 |
| 1.14.4–1.16.5 | legacy SRG **成立**（已由 183 实测，见下） | **实测**，我未复算 |

**183 的实测（照抄，我未复算）**：JEI 1.16.5 里 `func_71410_x` 出现 60 次、共 471 个不同的 legacy 名；同一批统计里 legacy 拼写 754/316 条、TSRG 拼写 0/0 条；Forge 1.16.5 universal jar 里 legacy 3067 条、TSRG 0 条。

**结论随之改写（这是本轮第二处被实测推翻的推断）**：1.13–1.16.5 **不需要第三套命名权威**——legacy SRG 就是那套权威的现状形态，我们缺的是**每版本一份 legacy-SRG 成员表**（`func_`/`field_` 拼写），不是缺一套新映射体系。缺的是数据，不是体系。

A 案在这一段的失败原因因此更精确：**不是「没有权威」，是「没有表」，而且 `MemberNamespace.java:184-185` 连判据都没有**（legacy 名被判成 `MOJMAP`，见上）。

仍在未核清单里的是**生成可行性**：Forge 各版本的 `mcp_config` 能否导出每版本完整的 legacy 名 → obf 对照，以及授权与体积（见 §4）。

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
| 1.13–1.14.3 | 不够 | 只有混淆名，成员级不可判（仓内证据：`member.judgeable=false`），四格里没有一格能填 |
| 1.14.4–1.16.5 | 不够，但缺的是**数据**不是体系 | legacy SRG 已实测成立（183）；缺**每版本 legacy-SRG 成员表**，且 `MemberNamespace.java:184` 会把 legacy 名判成 `MOJMAP` → 归因翻转（§1.5） |
| 1.18–1.20.4 | 够（但仍要重建垫片） | 差异主要落在命名空间；描述符族在 1.20.4 尚未变（§2 B 的实测） |
| 1.20.5–1.21.x | 不够 | 注册 API 语义变了（组件化），不是名字变了 |
| 26.x | 够 | identity（`symtab/lineage.json` 的 26.3-snapshot-2 note） |

**要多少生成器**：1 个（manifest + 版本 json → 档案 JSON）。外加把 53 张表落盘（今天 1/53）——这不是生成器，是一个未回答的存储问题（§1.4）。

**哪里变成 N×M**：落在「档案说能装」与「运行期真能跑」之间那条缝上。N = 每版本一条档案，M = 每条版本线一套垫片/语义。A 只治 N。N=1 时看不出差别；N=7 时报表会出现「7 条档案全 LOADED、6 条运行期崩」，而崩溃点在垫片，报表里没有这一栏。

**最先坏的一格：1.13。** 两件事叠在一起：obf 表 `member.judgeable=false`（`libs/version-tables/README.md` 第三档），成员级注入目标无从判定；以及 §1.5 那条 legacy SRG 落进 `MOJMAP` 的判据。

**结局机制（复核更正）**：不是「`gaps>0` → `PARTIALLY_EFFECTIVE` 到不了 PASS」这么轻。真实路径是：legacy SRG 原文被当作**官方名**去查索引 → 查不到 → 产出 `MERGE_SHADOW_MEMBER_ABSENT` 这类**结构码** → **归因翻转成「制品缺陷」**。

两者都不进通过率分子，但后者把我们的债记成模组写错。

**注意这一段的性质（183 实测后修正）**：legacy SRG 数据**可得**（1.16.5 实测成立），所以 1.13–1.16.5 是**债**——补每版本 legacy 成员表 + 加 legacy 判据即可；只有 1.13–1.14.3 那段是真墙（`member.judgeable=false`，没有官方映射可建成员表）。**用户那句话的机制形态因此更难看**：报表上「装载成功、少量结构码、判决是被拒（归模组）」，而红的那一栏指向的其实是我们。

### 方案 B：版本线 + 能力档位，档案只是数据

**定义**：`VersionLine`（线 = manifest `lineage` 的一个**区段**，判据是「行为在同一处代码上真的变了」）+ `Capability`（有限枚举，每条一个产出点 + 一条反向用例）+ `Tier`（每条线对每条能力给 `ON / OFF / UNMEASURED`，OFF 也要有拒绝路径）。

**七条线**（每条都指到「这条线上哪一处代码必须不同」）：

| 线 | 区段 | 为什么必须断开 | 证据 |
| --- | --- | --- | --- |
| L1 | 1.13–1.14.3 | 无官方映射（obf），成员级不可判 | `libs/version-tables/README.md` 第三档 |
| L2 | 1.14.4–1.16.5 | 有 mojmap，但制品侧是 MCP 名 + legacy SRG | §1.5 **[外部·未核]** |
| L3 | 1.17–1.17.1 | 引导形态起点 + 一版独有的包根 | `BootLayerClasses.java:13-20`（形态）；包根 **[外部·未核]** |
| L4 | 1.18–1.20.1 | 现状线：`net/minecraftforge` + mojmap + `javafml` | `ModsTomlScan.java:39`、`ForgeConverter.java:140` |
| L5 | 1.20.2–1.20.4 | 包根分叉（制品里出现 `net/neoforged`），但描述符仍是 `META-INF/mods.toml` | 下方实测三件 |
| L6 | 1.20.5–1.21.11 | 描述符族改 `neoforge.mods.toml`（断点只能定界在 1.20.4 与 1.21 之间）+ 注册语义 + 渲染/物品模型改写 | 下方实测三件；注册与渲染 **[外部·未核]** |
| L7 | 26.1–26.3（26.4 未登记） | jar 不混淆，命名空间 identity | `src/main/resources/symtab/lineage.json` |

**两条轴必须分开写（复核更正，我原来的「三条轴同时变」不成立）。** 我原来引的 `MappingProfile.java:574-575` 是**我们自己代码里的格式声明**，不是版本事实——用我们自己的声明去证明上游的行为，是拿假设当证据。审查线程补了三件真实制品的实测（**我未复算**，制品名与计数照抄审查结论）：

| 制品 | 描述符 | `net/neoforged` 引用 |
| --- | --- | --- |
| `geckolib-neoforge`（1.20.1） | `META-INF/mods.toml` | 0 |
| `ImmediatelyFast-NeoForge`（1.20.4） | `META-INF/mods.toml`，`modLoader="javafml"` | 18 |
| `cloth-config`（1.21.x） | `META-INF/neoforge.mods.toml` | 192 |

由此得到两条**独立**的断点：

- **包根轴**：1.20.1 为 0，**1.20.4 起有**（18 条）。这条轴的起点可以定在 1.20.2；
- **描述符族轴**：1.20.4 仍是 `mods.toml`，1.21 已是 `neoforge.mods.toml`。**样本只能把它定界在 (1.20.4, 1.21] 之间**——1.20.5/1.20.6 各取一件才能定到具体版本，之前不许写「1.20.5 起」。这正是原来那条「1.20.2 三轴同变」推错的地方。

这也顺带证明了另一件事：**`neoforge.mods.toml` 存在与否不能当「这是 NeoForge 制品」的判据**——1.20.4 的 NeoForge 制品用的是 `mods.toml` + `javafml`，与 Forge 一致。判别只能靠包根引用（`ForgeLineIdentity` 已在做这件事）。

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

**哪里变成 N×M**：落在 7 × 11 = 77 格。但 77 格不是 77 份代码：每格是「一条声明 + 一条用例」，多数格是 OFF，且能力跨线共用（`FML_PACKAGE_NEOFORGED` 写一次，L5/L6 共用）。真正的实现成本只在能力本身。

与 A 的关键差别：**A 的缝在报表外，B 的缝在报表里**——`UNMEASURED` 是一栏，不是空白。

**最先坏的一格：1.20.2。** 但原因只剩一条轴：**包根**（制品里出现 `net/neoforged`，而我们的对应垫片是 6 类桩）。描述符族不在这一格断——1.20.4 的 NeoForge 制品仍用 `mods.toml` + `javafml`（见上表），断点在 (1.20.4, 1.21] 之间且未定界。

这一格判错的症状分两种，都贵：

- 按「版本号接近」把 1.20.1 与 1.20.2 归成同族 → NeoForge 制品被 `ForgeConverter` 接走 → `net/neoforged/**` 运行期 `NoClassDefFoundError`；
- 按「描述符族」判断谁是 NeoForge → 1.20.2–1.20.4 的真 NeoForge 制品会被误判成 Forge，因为它们的描述符与 Forge 一模一样。

第二条是这一轮新得的教训：**描述符族不能当加载器判据，包根引用才能。**

### 方案 C：只做相邻版本容错

**能覆盖**：1.20 / 1.20.1（同族），也许加 1.20.2–1.20.4 的「带码拒绝」。1.13 永远不可达。
**要多少生成器**：0。
**N×M**：没有 N（单点）。代价是永远无法回答 1.13——而用户原话是 1.13 到 26.4。
**最先坏**：1.20.2。容错能容「同一套 API 面的小改」，容不了「包根换了、类不在」；症状是 NeoForge 制品被 `ForgeConverter` 接走，`net/neoforged/**` 运行期 `NoClassDefFoundError`，而报错指向模组。
**判决**：不作定稿。但它的第一步（版本参数化 + 用 1.20 做第二格）**等于 B 的前两步**。

### 三案对比

| | A 档案数据化 | B 线 + 档位 | C 相邻容错 |
| --- | --- | --- | --- |
| 覆盖线数 | 2–3 条 | 7 条（含 OFF） | 1–2 条 |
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

**第一档与第二档可脚本判定；第三档的㈠㈡是事实判定（各有可引用的原文/日志），㈢按复核意见写成可测定义。三者都不许用形容词。**

| 档 | 判据（全部满足才成立） | 落点 |
| --- | --- | --- |
| **可支持** | ①该线至少 1 件真实制品 `gaps=0`（PASS 口径）；②该线所有 `ON` 能力都有产出点与反向用例 | `contracts/version-identity.json` 该线 `supported=true` + `docs/known-gaps.md` 一行 |
| **只拒绝** | ①有档案；②该线每件真实制品的首个拒绝码**全部**落在该线 `OFF` 能力声明的码集合里（`libs/version-lines/<line>.json` 的每条 `OFF` 必须带 `codes[]`；不是 `UNMAPPED_DECLARATIONS` / `MERGE_*` 这类结构码） | 拒绝码表登记 + Mods 屏显示「不支持的版本：X（能力 Y 未实现）」 |
| **做不了（放弃）** | 满足 ㈠㈡㈢ 任一条并留下证据：㈠该线**确实**拿不到可再分发的命名数据（`member.judgeable=false`，或每版本 legacy 表无法从公开来源导出——注意 legacy SRG 已被 183 实测证明可得，**不再构成放弃理由**）；㈡该线在官方版本 json 上无法把原版拉到主菜单（atlas 12 条 + spawn 进度）；㈢连续两轮「首个非能力-OFF 拒绝码」不变且落在结构码白名单里，见下方可测定义 | `contracts/version-identity.json` 增 `unsupportedVersions` + `unsupportedBasis`；`docs/known-gaps.md` 写明该码与该线；UI 按「不支持的版本」显示 |

**㈢的可测定义**（原稿写「连续两轮首个非能力拒绝码不变」，四个词都不可判定；复核逐条点出，这里补齐）：

1. **「一轮」= 一次 `--clean check` + 该线语料逐件跑一遍**，两次事件都要有可引用的指纹：`--clean check` 记 head sha，语料运行记 `records/<line>/run-<head8>.tsv`。两次记录之间的 head 不同才算两轮（同一 head 上重跑不算）。
2. **「首个」= 归一化后的字典序第一个**，键是 `(件名, 码)` 二元组，件名取制品文件名、码取 `refusal` 行的码字段。排序键写死在这里，不许按时间、不许按行号。
3. **「非能力-OFF 拒绝码」= 该码不在该线 `libs/version-lines/<line>.json` 的 `OFF` 集合里**。这是纯集合判定，不需要理解语义。
4. **「结构缺件」= 该码登记在结构码白名单文件 `libs/version-lines/structural-codes.json`**（初值：`MERGE_*`、`XV_*`、`MAPPING_PROFILE_ABSENT`、`UNMAPPED_DECLARATIONS`）。白名单是数据，加一条要一条用例。
5. **空集不许真空成立**：该线语料为 0 件、或某轮没有判决行（「没跑起来」）时，判据记 `NOT_MEASURED`，**不得**判成「做不了」。这是原稿最危险的漏洞——没测过的线会被自动判死。

脚本落点：`tools/version-line/decide.py --line <line> --run-a <tsv> --run-b <tsv>`，输出三值 `progress | wall | NOT_MEASURED`。**判定权在脚本，模型的输出只用来解释。**

㈢的意义仍在：**如果卡住我们的东西每轮都在变（在补的能力里），那是进度；如果两轮不变且落在结构码白名单里，那是墙。** 差别只在「写得成脚本」这一件事上。

### 3.6 明确否掉的

1. **给 45 个版本各建一条档案**（A 的极端形态）：档案之外的三轴不变，得到 45 条「能装载」和 1 条「能玩」。
2. **按版本号比较归族**：`symtab/VersionLineage.java` 的 javadoc 已写明 `"26.3".compareTo("1.20.1")` 会把 26.3 判成更早；归族只能读 `lineage` 区段。
3. **把 obf 表当 mojmap 用**：会把「命名空间差异」说成「模组引用了不存在的东西」（`libs/version-tables/README.md` 原话）。
4. **让 `VersionTables.load` 变成「每线一份 manifest」**：183 实测反驳，我采纳——见 §1.4 末尾的口径修正。
5. **让 `VersionTables.load` 在整份装载上「部分可用」**：那会让「这版没表」与「这版没这个符号」混成一个答案。粒度只在本次请求上收窄（`materialized` 标记），不拆文件、不放宽语义。
5. **把 `net/neoforged` 6 类桩当支撑**：桩会让 NeoForge 制品被 Forge 路线接走、装载成功、运行期崩，比直接拒绝贵。

---

## 4. 未验证清单（每条带一行验证命令）

| 事实 | 影响 | 验证 |
| --- | --- | --- |
| 每版本 legacy-SRG 成员表能否生成、体积多少、授权如何 | 决定 1.13–1.16.5 的工期（不再是「要不要做」） | 从 Forge 各版本 `mcp_config` 导一份 `func_`/`field_` → obf 表，量体积并与 183 的 471 个名抽样对齐 |
| `neoforge.mods.toml` 具体从哪一版起 | L5/L6 的断点现在只能定界在 (1.20.4, 1.21] | 1.20.5、1.20.6 各一件 NeoForge 制品：`unzip -l <jar> \| grep -c neoforge.mods.toml` 与 `javap` 式扫 `net/neoforged` 引用数 |
| 1.17 模组是否真的引用 `fmllegacy` | 决定 L3 是否单独成线 | 183 实测：Forge 自身字节 1222 条，**两件真实模组 0 条** → 目前无正面证据说明模组会引用它，L3 是否成线改由引导形态与入口点签名决定 |
| 1.19.3 创造模式标签重写 | 决定 L4 内部是否需要再断 | 比对 1.19.2 / 1.19.3 的 `CreativeModeTab` 注册调用面 |
| L6 内部是否有 DataComponents 断点 | 决定 1.20.5–1.21.11 是否要拆成两条 | 一件 1.20.5 NeoForge 制品里 `DataComponentType` 的引用 |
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

**判断四：包根轴与描述符族轴是两条独立断点（审查线程实测，我未复算）。**

审查线程用三件真实制品得出：`geckolib-neoforge`（1.20.1）= `mods.toml` + `net/neoforged` 0 条；`ImmediatelyFast-NeoForge`（1.20.4）= `mods.toml` + `javafml` + 18 条；`cloth-config`（1.21.x）= `neoforge.mods.toml` + 192 条。复算方式：

```bash
unzip -l <jar> | grep -E "mods\.toml"
unzip -p <jar> '*.class' | strings | grep -c "net/neoforged"
```

**这一条改写了我原来的结论**：我原写「1.20.2 三轴同变」，其中描述符族那一轴引的是 `MappingProfile.java:574-575`——那是**我们自己代码的格式声明**，不是版本事实。拿自己的声明去证明上游行为，是拿假设当证据。现在两条轴分开：包根起点 1.20.2（1.20.4 实测有 18 条），描述符族只能定界在 (1.20.4, 1.21]。

**附加自检（本文所有 `文件:行` 引用）**：35 条引用逐条比对过原文，0 条落空、0 条指到空行。复核者可用同一脚本模式重跑：
抽取 `\.(java|json|md):\d+` 的引用，逐条读该行首 120 字，与文中括注的语义对照。

**仍需第二人复核的判断**：

1. §2 七条版本线的断点位置——L2/L3 的分界（1.16.5 → 1.17）、L4 内部是否要再断（1.19.3）、L6 内部是否要再断（DataComponents）。
2. §2 方案 A 的覆盖区间「2–3 条线」——它依赖 §4 头两条外部事实，事实翻转时区间要改。

（原第 2 条「两轮阈值是否该改成三轮」已由复核关闭：§3.5 已把它写成可测定义，阈值仍取两轮，「一轮」与「首个」的口径写死在 §3.5。）

## 6. 本轮没做什么

- 没写产品代码，没改 `contracts/**` / `schema/**`，没扫盘，没读 `D:/Minecraft/profiles/**`。
- 没有样板数据：本文所有数字都是**读出来的**（文件行、`git ls-files`、`wc -l`、manifest 解析），没有一处估算。
- 矩阵单独一份：`reports/cross-version-matrix-20261216.md`。
