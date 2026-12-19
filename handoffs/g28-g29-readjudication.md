# G-28 / G-29 逐条改判（含依据）

> 线索：研究线顺手撞到「两处归类错误」。本文件把两处都改到**逐条、带命令**，并把改判结果同步进
> `docs/known-gaps.md`（G-28 / G-29 两行的状态列）。
> 数据：`~/.capy/work/research-s1-ab/mixins.tsv`（45 件、5554 行注解引用）、
> `vanilla-index.tsv` / `patched-index.tsv`、`libs/minecraft-1.20.1-intermediary.jar`（sha `34d604be…`）。

## 一、G-28「Forge 追加成员」：8 条里只有 1 条真是补丁面

G-28 的原文把 modernfix 那 8 条一律写成「只在 Forge 打补丁的客户端里存在、映射表也不覆盖的成员」。
把 8 条逐条按「目标成员在原版继承链上的状态」重算（`walk(vanilla_index, 类, 成员, 描述符)`），结论分成四类：

| # | 目标 | 原版索引状态 | `javap` 复核 | 改判 |
| --- | --- | --- | --- | --- |
| 1 | `net/minecraft/server/packs/FilePackResources#getNamespaces` | `inherited: net/minecraft/server/packs/PackResources` | 接口 `class_3261` 声明 `m_5698_` | **不是补丁面**：原版继承链就有 → 归 G-27 那一族（我们的继承归位/投影缺口） |
| 2 | `…/FilePackResources#listResources` | `inherited: …/PackResources` | 同上 | **不是补丁面**：同上 |
| 3 | `…/FilePackResources#close` | `declared` | `class_3258` 自己声明 `close()` | **不是补丁面**：原版类自己声明 |
| 4 | `net/minecraftforge/registries/NamespacedWrapper#freeze` | `class-missing` | 原版 jar 里没有这个类 | **不是补丁面差集**：Forge 自有类 → L5 垫片缺类 |
| 5 | `…/NamespacedWrapper#onAdded` | `class-missing` | 同上 | 同上 |
| 6 | `net/minecraftforge/resource/PathPackResources#getNamespaces` | `class-missing` | 同上 | 同上 |
| 7 | `…/PathPackResources#getRootResource` / `#listResources` / `<init>` / `resolve` | `class-missing` | 同上 | 同上 |
| 8 | `net/minecraft/world/entity/LivingEntity#getCapability` | `absent` | 原版 `class_1309` 全类搜 `getCapability` 命中 0 | **真补丁面**（G-28 原文成立） |
| 附 | `com/mojang/blaze3d/vertex/BufferBuilder#flywheel$injectForRender` | `absent` | 原版 `class_287` 没有这个名字 | **不是 Forge 补丁面**：成员是另一个模组（Flywheel）运行期注入的 → 归「模组间协作」，不属于 G-28 |

**复现命令**

```bash
V=libs/minecraft-1.20.1-intermediary.jar
javap -p -cp $V net.minecraft.server.packs.FilePackResources      # 只有 close()，没有 getNamespaces/listResources
javap -p -cp $V net.minecraft.server.packs.AbstractPackResources   # 也没有；两者都在接口 PackResources 上
grep -c getCapability $(javap -p -cp $V net.minecraft.class_1309)   # 0
```

（`class_3258` = `FilePackResources`、`class_3255` = `AbstractPackResources`、`class_3261` = `PackResources`，
映射取 `libs/maps/mojmap-intermediary-a577a487.tiny`。）

**改判口径**：G-28 只收「**原版类上确实没有、补丁把它加在同一个原版类上**」这一种（本例第 8 条）。
Forge **自有类**（`net/minecraftforge/**`、`net/neoforged/**`）缺类归 L5 垫片面；原版继承链本来就有成员的
归 G-27（映射与继承归位）；别家模组运行期注入的成员两者都不是。

## 二、G-29「MixinExtras 注入族」：541 行里 375 行打原版类，缺的是注入器不是补丁面

把 `mixins.tsv` 里全部 MixinExtras 注解（`@WrapOperation` / `@WrapWithCondition` / `@ModifyExpressionValue` /
`@ModifyReceiver` / `@ModifyReturnValue` / `@WrapMethod`）按**目标类**与**锚点**两侧分档：

| 维度 | 分档 | 行数 | 说明 |
| --- | --- | --- | --- |
| 注解 | WrapOperation 202 / ModifyExpressionValue 163 / WrapWithCondition 89 / ModifyReturnValue 58 / WrapMethod 17 / ModifyReceiver 12 | **541** | 15 件制品 |
| 目标类 | `net/minecraft/**` 或 `com/mojang/**`（原版类） | **375**（69%） | 只有 6 行打 `net/minecraftforge/**`，160 行打模组自己的类 |
| 锚点 | 原版成员（intermediary / mojmap 两种写法） | **359** | Forge 成员 4 行；只给方法名不给锚点 92 行；其它 86 行 |

**改判**：这一族的失败形态是 `MIXIN_INJECTOR_UNSUPPORTED`（`docs/known-gaps.md` §12 的逐件表：13 件命中、
带码拒绝 11 + 依赖先拒 2、静默放过 0）。码本身就写着「注入器不支持这个注解」——
**缺口在 `inject/**` 的注解实现面上，不在补丁面**：93% 的目标类和 100% 的锚点都在原版一侧，
即便我们把补丁面完全接成宿主形状输入，这 541 行一行也不会因此变绿。

**复现命令**

```bash
awk -F'\t' '$5 ~ /mixinextras/' ~/.capy/work/research-s1-ab/mixins.tsv | wc -l     # 541
awk -F'\t' '$5 ~ /mixinextras/{print $4}' ~/.capy/work/research-s1-ab/mixins.tsv \
  | sort | uniq -c | sort -rn | head                                              # 目标类分布
```

## 三、连带结论

1. 「补丁面造成 S1b」这条线在 45 件里只剩 **1 条**（`LivingEntity#getCapability`，且它是**符号面**不是体面）。
2. G-28 的 8 条里 3 条其实是 G-27 的形态（原版继承链就有），4 条是 L5 垫片缺类，1 条是别家模组注入——
   **8 条里没有一条需要「补丁面差集」参与**，只有第 8 条是补丁面，而它也不需要局部变量表。
3. G-29 与补丁面无交集，改判为纯注入器缺口后，「还剩多少缺口是注入器」这一栏的分母才不会被补丁面冒充。
