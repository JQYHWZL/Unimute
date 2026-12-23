# 合层面的接线：四类声称从哪儿来、谁在哪一步投

> 给接线的人用。合层面本体在 `dev.unimute.merge`（判据见 [`merge-layer.md`](merge-layer.md)）。
> 本页只回答「输入从哪儿取、在哪个阶段取、取不到时怎么办」。**本层不读 jar、不做命名投影**，
> 所以下面每一项都写成「由哪一层以什么形状交上来」。

## 0　一次调用的形状

```java
MergeAudit.Report report = MergeAudit.run(new MergeAudit.Inputs(
        atRules,          // List<AtMerge.Rule>                  §1
        injectionClaims,  // List<InjectionMerge.Claim>          §2
        resources,        // List<ResourceMerge.Claim>           §3
        dependencies,     // List<DependencyClosure.Requirement>  §4
        candidates));     // Map<String, List<String>>            §4
report.refusals();        // 必须停下的：冲突 + 读不懂的区间
report.resourceOverrides();// 必须写出来的覆盖（不拒）
report.stacked();         // 同一落点多方可叠加（放行 + 留痕）
report.census();          // 启动摘要那一行
```

调用点是 `host/LoaderPipeline` 的装配期（`convert` 之后、`preflight` 判定之前）：
四类声称都在那个时刻已经是内存里的结构，**不需要回到 jar 再读一遍**。

## 1　AT 规则 → `AtMerge.Rule`

| 项 | 来源 |
| --- | --- |
| 解析 | `inject/at/AccessTransformerParser#parse(String text, String source)` → `AccessTransformerRule`（已带 `kind`/`access`/`finalMode`/`source`/`line`/`raw`） |
| 遍历 | 每件制品（**含 JiJ 嵌套 jar**，各自一份 `META-INF/accesstransformer.cfg`） |
| 映射 | `artifact` = 制品名；`origin` = `source + ":" + line`；`targetClass/member/descriptor/kind` 直取；`access`→`Visibility`、`finalMode`→`Final` 一一对应 |
| 绑定时机 | `convert` 结束时；**在名字投影到 intermediary 之前** |

**为什么必须在投影之前**：两件 Forge 制品的 cfg 用的是同一套拼写（官方类名 + SRG 成员名），
本来就同形、可以直接比；先投影再比等于把「投影表能不能翻这个成员」这个失败模式引进判据里——
翻不过去的一边会被静默排除在比较之外，冲突就从报表上消失了。投影后的名字留给 `inject/at` 的落地阶段。

**取不到时**：cfg 行不成形由 `AccessTransformerParser` 出 `MOD_DEFECT`（那一条不进本层）；
`ACCESS_TRANSFORMER_SOURCE_MISSING`（随加载器发布的 Forge widening 集没读到）**不进**本层——
那不是模组之间的合并，是数据资产缺失。

## 2　Mixin 注入 → `InjectionMerge.Claim`

| 字段 | 来源 |
| --- | --- |
| `artifact` / `mixinClass` | `UmIr.MixinClass#className` 与所属 `UmIr.Mod#id`/制品名 |
| `targetClass` / `targetMember` / `descriptor` | `UmIr.InjectionTarget#targetClass`、`#member`（`member` 已按 `name+descriptor` 归一）；缺描述符时**留空，由本层记 unresolved，不要在这里补猜** |
| `kind` | `UmIr.InjectionStrategy` → `InjectionMerge.Kind`（下表） |
| `atKind` / `atTarget` / `ordinal` / `extra` | `@At` 的原始元素：`inject/AtReader` 产出的 `value`/`target`/`ordinal`（词表见 `inject/AtElements#COMMON`）；`extra` 由 `MODIFY_ARG(index)`、`MODIFY_VARIABLE(index/name/ordinal)` 拼 |
| `priority` | `UmIr.MixinClass#effectivePriority(UmIr.MixinConfig, String member)`（类级 > 配置级 > 缺省 1000；`@Final` 成员走 `FINAL_PRIORITY`） |

`UmIr.InjectionStrategy` → `InjectionMerge.Kind`：

| IR | Kind | 同一落点两家时 |
| --- | --- | --- |
| `OVERWRITE` | `OVERWRITE` | 顶格优先级并列 → 冲突；优先级不同 → 让位记录 |
| `INJECT` | `INJECT` | 叠加（放行 + 记录） |
| `REDIRECT` | `REDIRECT` | 冲突（第二家静默落空） |
| `MODIFY_CONSTANT` | `MODIFY_CONSTANT` | 冲突 |
| `MODIFY_ARG` | `MODIFY_ARG` | 冲突 |
| `MODIFY_VARIABLE` | `MODIFY_VARIABLE` | 冲突 |
| `MODIFY_RETURN_VALUE` | `MODIFY_RETURN_VALUE` | 叠加 |
| `MODIFY_EXPRESSION_VALUE` | `MODIFY_EXPRESSION_VALUE` | 叠加（MixinExtras 逐个包一层） |
| `ACCESSOR` / `INVOKER` | — | 不构成注入点，**不进本层**（生成式成员由 `inject/gen` 与 `CrossModPatch` 管） |

要点：**`priority` 不许在这一步折算成「谁赢」**。本层只用它回答「并列吗」；
谁生效仍由 `inject/InjectionEngine` 的全序键决定，两处结论必须能对上（这里的 `displaced`
记录与那边的排序键是同一份数据）。

## 3　资源路径 → `ResourceMerge.Claim`

| 项 | 来源 |
| --- | --- |
| 路径 | 每件制品（含嵌套）的条目名，取 `assets/**`、`data/**`、根 `pack.mcmeta`；目录条目跳过 |
| `artifact` | 制品名（嵌套写 `outer.jar!/inner.jar`） |
| `modId` | 描述符里的身份（`fabric.mod.json#id` / `mods.toml` 的 `[[mods]] modId`）——**这一列不能省**：同 modId 的两件制品（同一个模组的 Forge/Fabric 版）要归「重复模组」，不算合并冲突 |

`pack.mcmeta` 也作为 `Claim` 传进来（本层只用它数份数并写一行 note），**不要**在外面先过滤掉：
过滤掉之后「为什么没有 pack.mcmeta 的条目」就没法解释了。

## 4　依赖要求与候选版本

**要求** → `DependencyClosure.Requirement(artifact, modId, dependency, range)`：

| 来源字段 | 说明 |
| --- | --- |
| `UmIr.Mod#dependencies()` 的 `REQUIRED` 项 | `breaks`/`conflicts`/`recommends` 不进本层（它们由 `depend/DependencyGraph` 各自的路径判） |
| `range` 原文 | `UmIr.Dependency#versionRange`；**不许先归一成「满足/不满足」**——本层要原文才能判「两个区间有没有公共版本」，也才能在读不懂时贴原文 |

**候选版本** `Map<String, List<String>>`：

| 依赖 id | 候选从哪来 |
| --- | --- |
| 本次装载集合里的同一 modId | 该制品描述符里的版本（`UmIr.Mod#version`） |
| `minecraft` / `forge` / `neoforge` / `fabricloader` / `fabric` | `host/LoaderIdentity#versionOf(id)`（契约 `contracts/version-identity.json`） |
| 其他 | 不给候选。**不给不等于「满足」**：本层会把该组记进 `Resolution#violated` 说「本批没有可用版本」 |

`LoaderIdentity#versionOf` 在表里没有该 id 时抛 `VERSION_IDENTITY_ABSENT`——**这个异常不许被吞成「没有候选」**：
「我们答不出自己是什么版本」与「本批没有这个依赖的可用版本」是两件事，前者是加载器缺陷，后者是安装事实。

## 5　接线后必须仍然成立的五条

1. **归因只有一个入口**：四条冲突都走 `MergeFinding#toRefusal()`；接线层不许自己拼 `LoadRefusal`，
   也不许把 `refusals()` 里的拒绝再包一层换码。
2. **拒绝必须停**：`refusals()` 非空时按 `EXIT_REFUSED` 收场，判决行走 stdout（`REFUSED` + 逐条
   `refusal 类别/码 clause=… subject=… detail=…`）。
3. **放行也必须留痕**：`stacked()` / `resourceOverrides()` / `census()` 要进启动摘要与 `unimute-report.json`，
   与「本次放弃了什么」同一节。
4. **顺序固定**：本层所有列表按制品名/键排序，同一输入两次运行逐字相同；接线层不许再排一遍。
5. **`--strict` 只影响缺口**：冲突与本层的拒绝在 `--strict` 之外也是拒绝；
   `--strict` 多管的是「能力缺口」那一档，与本层无关。

## 6　接线时最先会撞上的两处

- **家族混装**（Fabric 与 Forge 制品同时在场）：`@Mixin(targets=)` 与 AT 成员名分别是 intermediary 与
  SRG/官方拼写，本层只做相等比较，所以这一批**不会**互相判出冲突。要么先做名称投影再投
  （投影归 L3 `preflight/host`），要么在摘要里明说「本批次跨家族比较未生效」。**不许**把「没判出冲突」
  说成「没有冲突」。
- **`@At` 元素缺失**：`MODIFY_VARIABLE` 没有 `index`/`name` 时，两条不同变量的注入会被算作同一落点。
  这种形态下请把 `extra` 填成能区分它们的最小信息；填不出来就在本层留 `unresolved`，
  **不许**替它猜一个。
