# 合层面：四类对象的合并与冲突判定

> 适用范围：多件制品同时在场时，**访问变换器（AT）规则、Mixin 配置、资源与数据、依赖闭包** 怎么合并、
> 什么算冲突、冲突要拿出什么见证。实现入口 `dev.unimute.merge.MergeAudit`
> （`src/main/java/dev/unimute/merge/`），四类各自的判据在 `AtMerge` / `InjectionMerge` /
> `ResourceMerge` / `DependencyClosure`，区间集合运算在 `RangeSet`。
> 复算脚本 `tools/merge-scan/scan45.py`（45 件真实制品，纯 Python 只读 jar，不起 JVM）。

## 0　总则

### 0.1 三堆，不许互相折

| 堆 | 判据 | 结局 | 谁来消费 |
| --- | --- | --- | --- |
| **拒绝** | 两边不可能同时生效，或我们根本读不懂声明 | 带码停下 | `Report#refusals()` → 装配层 |
| **记录** | 上游本来就有确定语义（后胜 / 并集 / 先到） | 继续加载，但逐条写清「谁盖了谁」 | 启动摘要、记录表 |
| **放行留痕** | 同一落点多家**可叠加**注入 | 继续加载，写出叠了哪几家 | 启动摘要 |

「放行」与「静默」是两件事。本项目口径里不合法的是**静默少做**：
玩家少功能而日志里什么都没有。凡是「我们做了选择」或「我们没做」，都必须能读出来。

### 0.2 见证是什么

每条冲突都要给**可重算的最小见证**：

- **最小冲突集**（`MergeFinding#minimalSet`）：只放其中一件时本层放行，全放才冲突；
- **单元素判定**（`MergeFinding#singletonVerdicts`）：逐件记录「单独存在时是否通过」；
- **人话一句**（`MergeFinding#detail`）：哪个制品、和谁冲突、撞在哪个成员/路径/依赖、原文是什么。

归因**只有一个实现**：`MergeFinding#toRefusal()` 把三者交给 `FailureClassifier`。
分类器判定见证不成形（少于两件、成员重复、有一件单独就不通过）时，把码换成
`ATTRIBUTION_UNPROVEN` 并归我方（`LOADER_DEFECT`）。这就是
「**给不出见证的冲突降级为我方缺陷**」——本层不自己写第二份判据。

### 0.3 与冲突检测层的关系

冲突检测层对外只讲一句「哪一类、谁和谁、撞在哪个 id/成员/路径上」。类别是那句话的第一个词，
所以类别是枚举（`MergeSubject`），四类共用同一个见证形状。四类到拒绝码的映射：

| 类别 | 码 | 条款 | 既有的产出点（不重复造） |
| --- | --- | --- | --- |
| AT 终态相反 | `ACCESS_TRANSFORMER_FINAL_CONFLICT` | CLS-022 | `inject/at/AccessTransformerProgram#refuseFinalConflicts` |
| Mixin 整段/替换型撞车 | `MIXIN_SLOT_EXCLUSIVE_CONFLICT` | CLS-001 | `preflight/MixinPreflight#detectConflicts` |
| 依赖区间无公共版本 | `DEPENDENCY_CONFLICT` | CLS-006 | `depend/DependencyGraph#conflict` |
| 依赖区间读不懂 | `DEPENDENCY_UNRESOLVABLE` | CLS-006 | 本层 `DependencyClosure.Unresolvable` |
| 同名资源路径被覆盖 | **不出拒绝**，出记录 | — | 本层 `ResourceMerge` |

跨制品（多件制品的声称放在一起）这一层的拼装是新东西；单件内部的判定仍由既有产出点负责，
两边判的**不是同一件事**，所以不冲突、也不许互相替代。

---

## 1　访问变换器（AT）规则合并

### 1.1 上游语义（逐条可查）

上游实现是 `net.minecraftforge:accesstransformers`（1.20.1 随 Forge 发布，本次对照版本 8.x；
源码仓库 `MinecraftForge/AccessTransformers`）。

| 事实 | 原文位置 | 原文 |
| --- | --- | --- |
| 同一目标的多条规则**合并**而不是后者覆盖 | `parser/AccessTransformerList#mergeAccessTransformers` | `accessTransformers.merge(at.getTarget(), at, (at1, at2) -> at1.mergeStates(at2, resourceName))` |
| 可见性**取最宽** | `AccessTransformer#mergeStates` | `Modifier.values()[Math.min(this.targetAccess.ordinal(), at2.targetAccess.ordinal())]`，且 `Modifier` 的声明序是 `PUBLIC, PROTECTED, DEFAULT, PRIVATE` |
| `final` 用位或合并 | 同上 | `FinalState.values()[this.targetFinalState.ordinal() \| at2.targetFinalState.ordinal()]` |
| 相反的两条 = 冲突 | `AccessTransformer.FinalState` | `LEAVE(0), MAKEFINAL(1), REMOVEFINAL(2), CONFLICT(3)`；`1 \| 2 = 3 = CONFLICT` |
| 冲突的处理是**抛** | `parser/AccessTransformerList#load` | `if (!invalidTransformers.isEmpty()) { …LOGGER.error(… origins …); throw new IllegalArgumentException("Invalid AT final conflicts"); }` |
| 身份键 | `AccessTransformerEngine#transform` | 字段 `fieldTransformers.containsKey(fn.name)`；方法 `methodTransformers.containsKey(mn.name + mn.desc)` |
| 没写描述符的行是**字段**规则 | `parser/AccessTransformerList#load` | `else if (name.indexOf('(') == -1) { target = new FieldTarget(...) }` |
| `*` / `*()` 是通配目标 | 同上 | `WildcardTarget` |

据此写死本层三条：

1. **身份键 = 类 + 成员名 +（方法还要描述符）**。字段无描述符、方法必带描述符，与上游同一口径；
   因此「方法规则没写描述符」在上游根本不成立（那种行会被读成字段规则），本层也不为它编一条歧义判据。
2. **可见性取宽，不判冲突**：`public` 与 `protected`、`public` 与 `public-f` 都收敛到同一个更宽终态。
   `public` 与 `public-f` 只差一个 `final` 方向——只有一条在提 `final` 要求，取它即可。
3. **`final` 方向相反 = 冲突**（`+f` 与 `-f`）：`final` 只有两个终态，没有任何取值能同时满足两边。
   上游的选择是抛异常；我们的选择是带码拒绝 + 最小见证，理由是我们的拒绝行能同时给出两家的
   `jar!cfg:行号` 与原文。

### 1.2 合并函数

```
merge(rules):
  按 (targetClass, member, kind) 分组                       # 字段/类级不带描述符
  组内若全是方法且带 ≥2 个不同描述符 → 按描述符分别合并，记一条 note
  组内：access  = max(rank)                                # 取宽
        final   = 唯一方向；若 ADD 与 REMOVE 同时出现 → 冲突
```

通配与具体描述符混在同一组时按「会碰到同一批成员」处理（通配规则落地到该类所有同名重载），
所以它们**可以**冲突——这与上游 `WildcardTarget` 的落地范围一致。

### 1.3 复算

```bash
# 输入：两件制品各一条规则，同一成员上一条 -f 一条 +f
python - <<'PY'   # 见 tools/merge-scan/selftest.py 的 AT 两例
PY
```
- 用例：`AtMergeTest#oppositeFinalDirectionsAreAConflictWithWitness` —
  期望：`conflicts=1`、`witnessed=true`、`code=ACCESS_TRANSFORMER_FINAL_CONFLICT`、`kind=MOD_CONFLICT`。
- 放行用例：`AtMergeTest#publicAndPublicFinalOnTheSameMemberWidenInsteadOfConflicting` —
  期望：`conflicts=0`、`access=PUBLIC`、`finalMode=REMOVE`。
- 降级用例：`AtMergeTest#oneArtifactContradictingItselfIsNotBlamedOnAMod` —
  期望：`witnessed=false`、`code=ATTRIBUTION_UNPROVEN`、`kind=LOADER_DEFECT`。

---

## 2　Mixin 配置合并

### 2.1 上游语义

上游 Mixin 0.8.5（`SpongePowered/Mixin` tag `0.8.5`）：

| 事实 | 原文位置 | 原文 |
| --- | --- | --- |
| 缺省优先级 | `Mixin.java` | `public int priority() default 1000;` |
| 同一方法上两条 `@Overwrite` 不抛，**只 warn 并跳过后来者** | `MixinApplicatorStandard#isAlreadyMerged` | `if (priority >= mixin.getPriority() && !owner.equals(mixin.getClassName())) { this.logger.warn("Method overwrite conflict for {} in {}, previously written by {}. Skipping method.", …); return true; }` |
| 零匹配不报错（fail soft） | `MixinConfig#defaultRequireValue` | `@SerializedName("defaultRequire") int defaultRequireValue = 0;`（本项目 AGENTS 已引过同一行） |

由此得到三条**不同**的结局，混在一起就会把正常整合包判死：

| 注入种类 | 同一落点两家时上游发生什么 | 本层处置 |
| --- | --- | --- |
| `@Inject` / `@ModifyReturnValue` / `@ModifyReceiver` | 依次叠加，**全部生效** | 放行 + 记录（`Result#stacked`） |
| `@Redirect` / `@ModifyConstant` / `@ModifyArg(s)` / `@ModifyVariable` | 第一家把指令换掉，第二家找不到原样指令；`require=0`（缺省）**静默落空** | 冲突 + 见证 |
| `@Overwrite`，**顶格优先级并列** | 先落地那条胜，后来者只 warn 后被跳过（谁先落地取决于应用顺序） | 冲突 + 见证 |
| `@Overwrite`，优先级不同 | 高者生效、低者按设计让位（作者自己声明的先后） | 放行 + 记录（`Result#displaced`） |

「`require=0` 与 `required=false` 不是一回事」这条口径本项目已单独写过，这里不重复；
本层只关心「同一处只能生效一条」的替换型注入——那不是模组写错，是两件制品对这个落点都要独占。

### 2.2 落点身份

```
落点键 = 目标类 # 目标成员+描述符 @AtKind(target) ordinal=N [index=/name=]
```

- 描述符必须进键：只按名字会把重载合成一处（`class_634` 那次事故的形态）。
- `ordinal` 缺省 `-1`，上游含义是**全部匹配**，所以 `-1` 与任何具体 ordinal 都会重叠。
- 描述符解析不出来时**不猜**：那一格进 `Result#unresolved()`（判不了 ≠ 冲突）。

### 2.3 复算

- 冲突：`InjectionMergeTest#twoRedirectsOnTheSameInstructionConflict` —
  `conflicts=1`、`code=MIXIN_SLOT_EXCLUSIVE_CONFLICT`、理由里必须有「静默落空」。
- 放行：`InjectionMergeTest#twoInjectsAtTheSamePointStackInsteadOfConflicting` —
  `conflicts=0`、`stacked=1`（两家都在记录里）。
- 优先级让位：`InjectionMergeTest#overwriteWithDistinctPrioritiesLetsTheHigherOneWin` —
  `conflicts=0`、`displaced=1`。
- 给不出见证：`InjectionMergeTest#overwriteWithoutDescriptorIsUnresolvedNotAConflict` —
  `conflicts=0`、`unresolved=2`。

---

## 3　资源与数据合并

### 3.1 上游语义（读法决定结局）

1.20.1 的 `FallbackResourceManager` 有两种读法：`getResource`（单资源，包序从后往前取第一个命中）
与 `listResources`（多资源，所有包都交上来）。本仓第 6 轮真实崩溃已经把「包序末尾胜」写进
`host/builtin/packs/PackMerge` 的口径里，这里沿用同一句。据此分五档：

| 档 | 判据 | 上游消费方式 | 结局 |
| --- | --- | --- | --- |
| `MERGED_TAGS` | 路径含 `/tags/` | `TagLoader` 用 listResources，多包并集 | 放行 + 记录 |
| `MERGED_LANG` | 路径含 `/lang/` | `ClientLanguage` 合并所有包 | 放行 + 记录 |
| `MERGED_SHARED_NAMESPACE` | ns ∈ `c`/`forge`/`neoforge`/`common` | 跨模组约定并集 | 放行 + 记录 |
| `DUPLICATE_ID` | `data/**` 其余 | 同 id 进同一张表，先到的留、后到的忽略 | **记录**（不拒） |
| `SHADOWED` | `assets/**` 其余 | 单资源查询，后胜 | **记录**（不拒） |

两条**排除**规则，都写进 `notes`：

- `pack.mcmeta`：每件制品是独立的包，各自一份，没有「合并」这件事；
- **同 modId 的两件制品**（同一个模组的 Forge 版与 Fabric 版）提供同名路径：它们本来就互斥，
  归「重复模组」，不算合并冲突。

### 3.2 为什么不拒绝

上游对同名资源本来就有确定语义（后胜 / 并集 / 先到）。把它判成冲突等于让每个整合包都装不起来。
「冲突必须显式拒绝」管的是**两边不可能同时生效**的东西（`final` 两位、一处指令只能替换一次）；
同名资源是上游定义的覆盖，拒绝它会把正常整合包判死。所以这一档的交付物是**记录**：
路径、分档、全部提供者（按制品名升序），一条一行、启动摘要能读出来。

### 3.3 复算

- 覆盖：`ResourceMergeTest#sameAssetPathNamesEveryProviderInsteadOfSilentlyOverriding` —
  `disposition=SHADOWED`、`providers=[a.jar, b.jar]`。
- 放行：`ResourceMergeTest#tagFilesAreMergedNotShadowed` 与
  `ResourceMergeTest#sameModTwoLoaderEditionsAreNotAMergeConflict`（后者要求 `notes` 里有一句
  「重复模组」，不许静默消失）。

---

## 4　依赖闭包合并

### 4.1 上游语义

Forge / Fabric 都没有 SAT 求解器：装载集合里同一 modId 只允许一个版本，然后**逐个制品**校验
「这个版本是否落在它声明的区间里」。所以「合并」在这里是求交，不是求解：

- Forge：Maven 区间 `[1.20,1.21)` / `[1,)` / `[1.0]`（本项目 `depend/VersionRange` 已实现）；
- Fabric：谓词 `>=` / `<=` / `>` / `<` / `=` / `~` / `^` / `x` 通配 / 空格并列合取 / `||` 取或；
- 尾部预发布标记 `-`（`>=1.20.1-`、`~1.20-`）在 Fabric 生态常见，归一化只去掉那个连字符。

### 4.2 三种结局

| 情形 | 结局 | 归因 |
| --- | --- | --- |
| 两个区间**有公共版本**，且本次装的版本落在里面 | 放行（`Resolution#satisfied`） | — |
| 两个区间**没有公共版本** | 冲突，码 `DEPENDENCY_CONFLICT`，见证 = 区间原文 + 两件制品 | `MOD_CONFLICT` |
| 区间**读不懂** | 拒绝，码 `DEPENDENCY_UNRESOLVABLE`，贴原文并写明「本加载器无法解析该范围」 | 我方债 |
| 区间有公共版本，但**本批只提供**区间外的版本 | 不进冲突桶；进 `Resolution#violated`（安装侧事实） | 环境/声明 |

第四行是这次的修正点：pairs 的区间相交、只是本次装的版本不合适，那是安装侧问题；
把它记成「两件模组冲突」会让玩家去找模组作者。判据是
`每组要求是否各自都有可用版本`——有，才在「合起来没有」时判冲突。

### 4.3 见证为什么可重算

`[1.0,1.2)` 与 `[1.5,)`：两个区间集合无公共版本，**换哪个版本都不可能同时满足**。
这一条不依赖「本批装了哪些版本」，所以换一份语料、换一次安装，结论都一样。
反例是「区间相交但没有可用版本」——那种结论随安装变化，不许当冲突。

### 4.4 复算

- 放行：`DependencyClosureTest#overlappingRangesWithAnAvailableVersionPass`
  （`[1.0,)` 与 `[1.2,1.5)`，装 1.3 → `satisfied=[1.3]`）。
- 冲突：`DependencyClosureTest#rangesWithNoCommonAvailableVersionConflictWithPairWitness`。
- 我方债：`DependencyClosureTest#unparsableRangeIsRefusedAsLoaderDebtNotAsSatisfied`
  （`>=banana` → `DEPENDENCY_UNRESOLVABLE` / `LOADER_DEFECT`）。
- 两个入口同结论：`RangeSetTest#containmentAgreesWithTheEvaluatorOnSharedForms`
  （`RangeSet#contains` 与 `VersionRange#matches` 逐格一致）。

---

## 5　45 件真实制品的实测

**命令**

```bash
python tools/merge-scan/scan45.py ~/.capy/work/corpus1201 tools/merge-scan/out
python tools/merge-scan/selftest.py      # 规则自检，不读 jar
```

**输入**：`~/.capy/work/corpus1201`（45 个 jar，sha256 清单见 `scripts/corpus-1201.tsv`）。
展开嵌套 jar 后共 **295 个制品单元 / 197 个不同 modId**（`fabric-api` 一件带 53 个嵌套模块）。

| 类别 | 本批命中 | 放行/记录 | 未判 | 涉及 |
| --- | --- | --- | --- | --- |
| AT | **0** 条真冲突 | 64 个目标跨制品放宽合并（1120 条规则） | 0 | 例：`AbstractMinecart#m_213728_` 由 Botania(`protected`)+Steam_Rails(`public`) 合并为 `public` |
| Mixin | **3** 条（2 条 `@Overwrite` 并列 + 1 条替换型同点） | 426 个同点可叠加、1 条按优先级让位、76 个同 modId 重复模块点（另计） | 0 | `c2me-opts-allocs` ↔ `lithium`（`class_2487#method_10553` 与 `class_2487#<init>()V` 的 `Maps.newHashMap()` 落点）、`krypton` ↔ `lithium`（`class_3898#method_18713`） |
| 资源 | **23** 条同名覆盖（19 `SHADOWED` + 4 `DUPLICATE_ID`） | 237 条按并集（182 标签 / 54 语言 / 1 约定 ns）+ 9283 条同 modId 排除 | 0 | `embeddium` ↔ `sodium`（7 条 sodium 着色器/贴图）、`iris` ↔ `oculus`（2）、`create` ↔ `createaddition`（4 条 `data/create/recipes/**`）、`create-fabric` ↔ 其自带 `milk-lib`（5）等 |
| 依赖闭包 | **0** 条 | 25 组「多件要求同一依赖」全部本批满足（769 条要求） | 0 | `create`（`[6.0.7,)` 与 `>=6.0.7.0`，装 6.0.8）、`fabric-api`（66 件要求，装 0.92.12） |

**读法**

- 本批 **AT 与依赖闭包 0 命中**，不是判据没生效：AT 的 64 次跨制品合并与依赖的 25 组多件要求
  都是「不冲突必须放行」的正例；冲突方向由用例与自检覆盖（换一批语料就能撞上）。
- **Mixin 3 条全部是真实可复现的撞车**：逐条把双方 mixin 类与方法签名打出来核对过
  （`c2me` 与 `lithium` 都 `@Overwrite` 了 `class_2487#method_10553`，且都 `@Redirect` 了
  同一构造器里的 `Maps.newHashMap()`）。
- **资源 23 条**里 7 条是 `embeddium`/`sodium`（同一份代码的 Forge 版与 Fabric 版），
  4 条是 Create 与它的附属 `createaddition` 抢同一个配方 id——都不是我们判错，是真实的覆盖。
- **同 modId 的 9283 条同名路径被单独计数**：它们是同一个模组的两个加载器版本，互斥、
  归「重复模组」，不参与合并判定。不这么分，本批资源冲突会从 23 涨到 9000+ 且全是假的。

---

## 6　已知边界

1. **跨加载器家族的名称不同形**：`@Mixin(targets=)` 与 AT 成员名分别是 intermediary（Fabric）
   与 SRG/官方（Forge）拼写。本层只做**相等比较**，不做命名投影（投影属于 L3）。
   所以「Fabric 制品与 Forge 制品撞同一成员」不会被判出来——这是投影层的缺口，不是本层判错。
   `scan45.py` 的混装语料里，家族间命中数因此为 0；家族内命中正常。
2. **`ordinal=-1`（全部匹配）与具体 ordinal 一律视为重叠**：这是保守方向，宁可多报一条
   也不许把「两家抢同一处」漏掉。
3. **通配区间（`1.20.x`）判不出粒度**：`RangeSet#overlaps` 对它一律回答「可能相交」。
4. **上游引用是版本锁定的**：Forge AT 对照 `MinecraftForge/AccessTransformers` 8.x（1.20.1 随发），
   Mixin 对照 `0.8.5`。换版本重读一遍再改判据，不许沿用旧结论。
5. **资源分档按路径判**：某些自定义加载器（如数据包里的 worldgen 目录）读法可能不同；
   出现新的消费方时，先补一条读法依据再改分档。
