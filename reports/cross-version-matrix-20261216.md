# 版本线矩阵（1.13 → 26.4）

配套文档：`reports/cross-version-architecture-20261216.md`（辩论与定稿）。本文件只给矩阵与判据来源。

## 口径

**阶段编号**（"卡在哪一步"用这套编号，全仓统一）：

| 编号 | 阶段 | 实现位置 |
| --- | --- | --- |
| S1 | 引导（版本 json → 库清单 → 命令行 → 原版类加载器） | `boot/**`，已 `--version` 参数化（`BootMain.java:166`） |
| S2 | 宿主索引（客户端 jar + 库 + 映射 → 索引 jar） | `preflight/host/HostIndexJarBuilder` |
| S3 | 制品目标版本闸门 | `convert/TargetVersion.java:36`（常量 1.20.1） |
| S4 | 版本档案（命名空间 / 映射方向 / 描述符族 / 编号线） | `MappingProfile.java:471`（只有 1 条） |
| S5 | 转换（描述符解析 + 入口点签名 + 成员命名空间归位） | `convert/**`（含 `SrgMapping`、`MemberNamespace`） |
| S6 | 预检与注入落点解析（需要成员级可判的表） | `preflight/MixinPreflight`、`InjectionTargetRegistry` |
| S7 | 垫片（上游 API 类型 + 语义） | `net/minecraftforge` 445 / `net/fabricmc` 87 / `net/neoforged` 6 / `org/spongepowered` 71 |
| S8 | 注册 / 事件 / 客户端钩子的运行期语义 | `host/**`、`adapt/**` |
| S9 | 该版本的真实制品语料 | `docs/real-mod-corpus.md`、`handoffs/acceptance-runbook.md` |

**「现在能不能跑」的两种前置拒绝**（顺序不同，别混）：

- 用非 1.20.1 版本启动 → 装配构造期就抛 `MAPPING_PROFILE_ABSENT`（`LoaderPipeline.java:348-349` → `MappingProfile.java:522`），**一件制品都还没读**；
- 在 1.20.1 启动里放一件别的版本的制品 → `TARGET_VERSION_MISMATCH`（`TargetVersion.java:154`），这是**正确拒绝**。

**「卡在哪一步」的含义**：假设 S3/S4 这些机械闸门已经放开（加档案、加数据就能解的），该线上**第一件真实制品从装载到进世界**会最先停在哪一步。**这一栏只写结构性障碍，不写我们能补的债。**

---

## 矩阵

| 版本线 | 档案 | 表 | 垫片树 | 语料 | 现在能不能跑 | 缺什么 | 卡在哪一步（结构性） |
| --- | --- | --- | --- | --- | --- | --- | --- |
| **1.13**（1.13 / 1.13.1 / 1.13.2） | 无。可表达的只有 identity + obf 运行期 | manifest 有 3 张 obf 表（1.13 / 1.13.1 / 1.13.2），**磁盘 0 张**；`member.judgeable=false` | 无。垫片全写 mojmap 名（`net/minecraft/world/level/...`），obf 线上没有名字可对 | 0 | **不能**：`MAPPING_PROFILE_ABSENT` | 命名权威（成员级不可判）；MCP 类名无命名空间可填；垫片树；语料 | **S6 之前先卡在 S5，而且结局是归因翻转**：legacy SRG（`func_1234_a`）含下划线 → `MemberNamespace.java:184-185` 判成 `MOJMAP` → 被当官方名查索引 → 查不到即产 `MERGE_SHADOW_MEMBER_ABSENT`（`failure/LedgerCodes.java:277`）这类**结构码**，记为**制品缺陷**。不是「少个功能」，是「把我们的债记成模组写错」。**这条线用「多写几份档案」过不去。** |
| **1.14**（1.14–1.14.3） | 无 | manifest 有 4 张 obf 表，磁盘 0 张 | 无 | 0 | **不能**：`MAPPING_PROFILE_ABSENT` | 同 1.13（obf 段）；1.14.4 起才有 mojmap | 同 1.13：**S5**，同一套归因翻转机制。**这一段的仓内证据到 1.14.3 为止**（obf 表 + `member.judgeable=false`）；1.14.4 起有 mojmap，但制品侧疑为 MCP 名 + legacy SRG，**[外部·未核]**。Fabric 侧官方支持从 1.14 起，intermediary/yarn 是另一套命名权威，要先决定「认不认 yarn」。 |
| **1.15**（1.15 / 1.15.1 / 1.15.2） | 无 | manifest 有 3 张 mojmap 表，磁盘 0 张 | 无 | 0 | **不能**：`MAPPING_PROFILE_ABSENT` | **每版本 legacy-SRG 成员表**（1.16.5 已实测成立，183）+ `MemberNamespace` 的 legacy 判据 + 垫片 | **S5**：元素名是 legacy SRG（`func_`/`field_`），我们现在把它判成 `MOJMAP`（`MemberNamespace.java:184`）→ 查不到 → `MERGE_*` 结构码 → **归因翻转**。缺的是表，不是体系。 |
| **1.16**（1.16–1.16.5） | 无 | manifest 有 5 张 mojmap 表，磁盘 0 张 | 无。Forge 1.16 API 面与我们 445 类有交集但不是同一套（`RegistryEvent` / `DeferredRegister` 时序差） | 183 已用 `JEI 1.16.5` 做过命名实测（471 个不同 legacy 名） | **不能**：`MAPPING_PROFILE_ABSENT` | 每版本 legacy-SRG 成员表 + 垫片重建 + 通过语料 | **S5**（缺表 + 缺 legacy 判据）→ 过了之后 **S7**（垫片）。这一线制品最多，命名数据已证可得，工期问题不是可行性问题。 |
| **1.17**（1.17 / 1.17.1） | 无 | manifest 有 2 张 mojmap 表，磁盘 0 张 | 无 | 0 | **不能**：`MAPPING_PROFILE_ABSENT` | 引导形态 + 入口点签名；`fmllegacy` 是否要进垫片**无正面证据**（183：Forge 自身 1222 条，两件真实模组 0 条） | **S7**（或 **S1/S5**，取决于入口点签名是否变）。原来写「一版独有的包根」这条依据被实测推翻——**模组没有引用它**，所以它不该单独成为一条线的理由。 |
| **1.18**（1.18 / 1.18.1 / 1.18.2） | 无 | manifest 有 3 张 mojmap 表，磁盘 0 张 | 无 | 0 | **不能**：`MAPPING_PROFILE_ABSENT` | 档案（机械）+ 垫片 | **S7**：包根回到 `net/minecraftforge`，命名轴与 1.20.1 同族，S5/S6 都不再是墙；墙是 API 面（世界生成、注册冻结时序）。 |
| **1.19**（1.19–1.19.4） | 无 | manifest 有 4 张 mojmap 表，磁盘 0 张 | 无 | 0 | **不能**：`MAPPING_PROFILE_ABSENT` | 档案；1.19.3 起的创造模式标签重写（**[外部·未核]**） | **S7**，且线内有断点：1.19.2 与 1.19.3 的注册面不同。这一格是「一条线里还得再分档」的证据。 |
| **1.20**（1.20 / 1.20.1） | **有 1.20.1**；1.20 无 | manifest 有 2 张 mojmap 表，磁盘 0 张；运行期用随仓 intermediary 联结表（`libs/maps/`） | **有**（1.20.1 面，445 + 87 + 71 类） | **45 件（通过语料）** | **1.20.1 能跑**（`PLAN_OK=1 / PARTIAL=25 / REFUSED_OURS=19`）；**1.20 不能**（`MAPPING_PROFILE_ABSENT`） | 1.20 的档案一份（机械）；其余缺口是已知能力债（`docs/known-gaps.md`） | 不是结构性墙，是**债**：缺口码集中在 `UNIQUE_MEMBER_UNSUPPORTED` / `METADATA_KEY_UNSUPPORTED` / `MIXIN_INJECTOR_UNSUPPORTED`。**这条线是要护住的那一格**，任何跨版本改动不许让它变红。 |
| **1.20.2–1.20.4** | 无 | manifest 有 3 张 mojmap 表，磁盘 0 张 | **6 类桩**（`net/neoforged/bus/api` 4 + `fml/ModContainer` + `fml/common/Mod`） | 0（审查线程用 `ImmediatelyFast-NeoForge` 1.20.4 单件实测：`mods.toml` + `javafml` + `net/neoforged` 18 条） | **不能**：`MAPPING_PROFILE_ABSENT` | 包根要真实现（描述符仍是 `mods.toml`，`NeoForgeConverter` 那条路本来就读得动） | **S7 是墙，桩是最坏的形态**：`ForgeConverter` 会把 NeoForge 制品按 Forge 路线接走、装载成功、运行期 `NoClassDefFoundError`，报错指向模组。**这一格是 B 案最先坏的一格，而且只因为包根一条轴。** |
| **1.20.5–1.20.6** | 无 | manifest 有 2 张 mojmap 表（1.20.5 / 1.20.6 各一张），磁盘 0 张 | 6 类桩（同上） | 0 | **不能**：`MAPPING_PROFILE_ABSENT` | 描述符族是否已换成 `neoforge.mods.toml` **未定界**（样本只把它夹在 1.20.4 与 1.21 之间）；组件化注册 **[外部·未核]** | **S7 → S8**。这一格与上一格的分界完全靠「1.20.5 / 1.20.6 各一件制品」才能定，**现在不许把断点写在这一版上**。 |
| **1.21**（1.21–1.21.11） | 无 | manifest 有 11 张 mojmap 表，磁盘 0 张；随仓 symtab 有 1.21.1 | 无（`net/neoforged` 只有 6 类桩） | **45 件拒绝语料**（15 NeoForge + 15 Fabric + 15 Forge，8 件已进 `RealArtifactTest`） | **不能**：`MAPPING_PROFILE_ABSENT`；1.21.1 制品在 1.20.1 启动里得到 `TARGET_VERSION_MISMATCH`（**正确拒绝**） | 包根实现 + 引导形态已是 classpath（`BootLayerClasses` 已支持）+ 语料从「拒绝语料」转成「通过语料」 | **S7**（包根 + 渲染/物品模型连续改写）→ **S8**。这一线的语料是现成的，但**全部是拒绝语料**：它们的价值是测拒绝是否正确，不是测能不能跑。 |
| **26.1–26.4**（26.1 / 26.1.1 / 26.1.2 / 26.2 / 26.3；**26.4 未登记**） | 无（`deobfuscatedPlaceholder` 可表达 identity，但 `emptySlots()` 会点名 5 个空槽） | 随仓 symtab 有 **26.3-snapshot-2**（official，1.35 MB gz）；manifest 有 26.1–26.3 的 mojmap 表，磁盘 0 张；**26.4 一行都没有** | 无 | 0 | **不能**：`MAPPING_PROFILE_ABSENT` | 档案（可从 symtab + identity 直接生成）；垫片；语料；**26.4 的谱系与表** | **S7**。但映射轴是全线最省的：jar 自带官方名 → S2 索引不需要映射表（若运行期就取 official）、S6 可判。**这是第二便宜的线，仅次于 1.20.x**，也是「第二步」选它的理由。 |

---

## 三条从矩阵里读出来的结论

1. **最便宜的第二条线是 26.x，不是 1.21。** 映射轴零成本（不混淆），档案可直接由 symtab 生成；1.21 要落盘 11 张 mojmap 表 + 实现 6 类桩以上的包根。
2. **最贵的线是 1.13–1.16.5，贵在每版本成员表与垫片，不在「缺一套映射体系」。** legacy SRG 已由 183 实测成立且数据可得（JEI 1.16.5 里 471 个不同 legacy 名），所以这条线是**债**不是墙；真正的墙只有 1.13–1.14.3 那段的 `member.judgeable=false`。
3. **两条轴分开，别合并成一个「1.20.2 分水岭」。** 包根轴在 1.20.2 断（1.20.4 实测 18 条 `net/neoforged` 引用）；描述符族轴断得更晚，样本只能定界在 (1.20.4, 1.21] 之间。
   合并写会引出两个错误：把 1.20.2 当成「描述符也换了」，以及**拿描述符族当加载器判据**——1.20.2–1.20.4 的真 NeoForge 制品用的是 `mods.toml` + `javafml`，与 Forge 一模一样，判别只能靠包根引用（`adapt/identity/ForgeLineIdentity` 已在做）。

## 用户口径与仓库事实的差异

- 用户说「1.13 到 26.4」。仓库谱系（`libs/version-tables/manifest.json` 的 `lineage`）到 **26.3** + `26.3-snapshot-2`，**没有 26.4**。
- 也就是最后一格现在不是「没做」，是**没登记**：先补 `lineage` 一行 + 一张表（`tools/version-table/` 的生成链），再谈代码。
