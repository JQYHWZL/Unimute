# 交接给 176：`@At(target=…)` 的 yarn → intermediary（逐条数据 + 两类候选）

写的人：L3（本线程）· 2026-12-18 +08 · 承接 191 的 `handoffs/at-target-refmap-value-lookup.md` 与
Captain 2026-12-18T10:11Z「不要跑 KPI 读数，接一件能解锁主线的」。

## 这是什么

191 把问题定死了：`@At(target="L…;name(desc)")` 里的名字是**制品那套命名空间**（Fabric 制品多为 yarn），
而匹配发生在**宿主字节**（intermediary），于是 `MIXIN_REQUIRE_COUNT_UNMET 落点 0/1`。
本文件是那份「逐条数据」：**每条注入一行**，带 `target` 原文 + 两类候选 + 命中的是哪一类。

## 文件

| 文件 | 行数 | 内容 |
| --- | --- | --- |
| `at-target-translation-input.tsv` | **77 行**（+表头） | `fabric-api-0.92.12+1.20.1.jar` 里 owner 不是宿主命名空间的 `at` 注入。191 在 `t-fabric` 那一发量到的是 **82**，两者不等的原因是**口径不同**：他数的是「那一发里真的落到 0/1 的」，我数的是「制品里所有 owner 非宿主命名空间的 `at`」——见下面的已知差。 |
| `at-target-translation-input.corpus.tsv` | 464 行（+表头） | 45 件语料里全部同类行（含 Forge 制品的 mojmap 名），供以后扩口径用。 |

## 列

```
jar  mixin.class  mixin.method  annotation  at.type  target.literal
owner.literal  member.literal  descriptor
cand1.refmap.owner.intermediary  cand1.note
cand2.yarn.owner.intermediary  resolved-by
```

- `target.literal` 是**原文**（一字未改）；
- `cand1`（refmap **值侧**）：同一混合类的 refmap 值 `Lowner;name(desc)` 给出该类的宿主 owner。
  我用 yarn 表把它反查成 yarn 名并与 `at.target` 的 owner 比对：**相等**才给值（`cand1.note=yarn-name-confirmed`），
  不等只记 `owner-differs`（混合类打了多个目标时不能靠它）；没有 refmap 条目记 `no-refmap-entry`。
- `cand2`（**yarn 表**）：`yarn 1.20.1` 的 `mappings/mappings.tiny` 首行是 `tiny 2 0 intermediary named`，
  类行 `c net/minecraft/class_X net/minecraft/…/Name` **直接成对**，按 named 查 intermediary。
- `resolved-by`：`refmap-value-side` / `yarn-table` / `none`。

## fabric-api 77 行的分布

| `resolved-by` | 行数 |
| --- | --- |
| `refmap-value-side` | 34 |
| `yarn-table` | 29 |
| `none` | 14 |

`none` 的 14 条里，owner 是 `java/util/function/Supplier` 这类**平台类型**或 `com/mojang/brigadier/**`——
它们不需要映射（平台类型由运行时镜像提供，brigadier 是库面），建议在 176 那一侧按「owner 不在 MC 命名空间」
直接放行，而不是当成翻译失败。

## 已知差（必须写在报告里，不许抹平）

1. **77 vs 82**：口径不同（见上）。若 176 需要与 191 那一发逐条对齐，请取 191 的 `t-fabric` trace 里的
   `MIXIN_REQUIRE_COUNT_UNMET` 行做交集；本文件是全量、不看那一发跑成什么样。
2. **`cand1` 的成立条件**：值侧给的是**混合类的目标类**，不是 `at.target` 的 owner。
   只有当「混合类只打一个目标」且「那个目标就是 at.target 的 owner」时它才成立——所以我用 yarn 名比对过才给值，
   没比对上的留空并记 `owner-differs`，不猜。
3. **Forge 制品的 `at.target` 是 mojmap**（例如 `architectury-9.2.14-forge.jar`），不在本族里；
   要翻它们得用 `official-mojmap-intermediary` 那张表，不是 yarn 表。`corpus.tsv` 里两类混在一起，用 `jar` 列区分。

## 复现

扫描器在 `~/.capy/work/at-scan/AtTargetScan.java`（不进仓：它只产出数据）。核心三步：
①读每个 jar 与嵌套 jar 的 `*.mixins.json` 取 `package` + `mixins`/`client`/`server` 列表；
②ASM 读那些混合类的方法注解里 `@At(target=…)` 的 `value`/`target`；
③按上面的两种候选翻译并标注命中的是哪一类。
