> **更正（2026-12-21）：这条结论是错的——它不是模组缺陷，是我们的归因缺陷。**
>
> Forge 1.20.1 的补丁**确实**给 `FenceGateBlock` 加了 `openSound`/`closeSound`（`forge-1.20.1-47.4.28-client.jar`
> 里 `javap -p` 可见 `private final SoundEvent openSound/closeSound`），我们那张
> `libs/forge-47.4.28-surface-42b42b9a.tsv` 的对应行本来就写着「这一档只能是补丁自己加的名字」
> （`MEMBER_UNRESOLVED … name-not-in-srg`）。下面四份证据里第 4 份**扫错了字节**：它扫的是
> `versions/1.20.1-47.4.28/1.20.1-47.4.28.jar`（未打补丁的原版），拿它证明「不存在」是不成立的。
>
> 根因两处，都已修（`aecc6587f` 之后的批次）：
> ① `PatchProvenance.factOf` 把「补丁面见过、说不出它从哪来」这一档折成了 `Absent`，现在归 `Unknown`；
> ② `MixinPreflight` 的宿主形状判定只认 `ForgeVanillaPatchTable` 里逐行核过的那一组，现在也吃三来源表的
> `MEMBER_UNRESOLVED` 行（`MIXIN_TARGET_HOST_SHAPE_ABSENT`，我方债）。修完复跑
> `touhou_little_maid-1.5.3-forge+mc1.20.1.jar`：`assemble-only` 的
> `tally CAPABILITY_GAP=0 LOADER_SELF_DEFECT=0 LOADER_DEFECT=0 MOD_DEFECT=0 MOD_CONFLICT=0 total=0`。
>
> 下面保留原文，**不改历史**：它的价值正是「四份证据也可能一起指向错的结论」——
> 第 4 份用错了字节，前三份（映射表里没有这个名字）恰好是**补丁加成员**的正常形态。

# `@Accessor` 指向 1.20.1 不存在的成员 → 证据完整地判 `MOD_DEFECT`

**结论**：`touhoulittlemaid-1.5.3-forge+mc1.20.1.jar` 的
`com.github.tartaricacid.touhoulittlemaid.mixin.accessor.FenceGateBlockAccessor` 声明了
`@Accessor("openSound")` / `@Accessor("closeSound")`（都带 `@Final`，目标 `FenceGateBlock`），
而 1.20.1 的 `FenceGateBlock`（`net.minecraft.class_2349`）里**没有这两个字段**。
加载器判 `MOD_DEFECT / MIXIN_REQUIRED_TARGET_UNRESOLVED`（`CLS-005`）是**证据完整**的那一侧，不是误杀。

这篇文档留着它的原因：**「归因给模组」的门槛是「我们有正面证据说明自己的视野是完整的」**，而这一条把四份
互相独立、任何一份都能单独推翻结论的证据摆齐了。以后遇到「模组声明在我们眼里不存在」，先照这四份比一遍。

## 四份独立证据

1. **类成员表**：映射表里 `FenceGateBlock`（`class_2349`）的字段只有
   `IN_WALL`/`OPEN`/`POWERED`/`type`(=`WoodType`)/`X_*`/`Z_*` 这些，**没有 `SoundEvent` 类型的
   `openSound`/`closeSound`**。`type` 是 `WoodType`，类型都对不上。
2. **四张映射表**：`libs/maps/{mojmap-intermediary, official-mojmap-intermediary, mojmap-srg,
   official-srg, srg-intermediary}.tiny` 全部 `grep -c 'openSound\|closeSound'` = **0**。不是「某一张表缺」，
   是四张都没有。
3. **制品自己的 refmap**：`touhou_little_maid.refmap.json` 里其它 accessor（`ArrowAccessor`、
   `CropBlockAccessor`、`LivingEntityAccessor`、`EntityAccessor`）都有 `mappings` 条目，
   **`FenceGateBlockAccessor` 一条都没有**——也就是说制品自己也没给这两个名字备任何重映射。
4. **宿主 jar 全扫**：`D:/Minecraft/meta/versions/1.20.1-47.4.28/1.20.1-47.4.28.jar`（Forge 打过补丁的那份，
   也是加载器建索引的那份）逐 class 扫字节，含 `openSound`/`closeSound` 字样的类 **0 个**。
   「Forge 补丁另加了字段」这一支也被排除了。

## 拒绝行原文（加载器输出，节选）

```
refusal MOD_DEFECT/MIXIN_REQUIRED_TARGET_UNRESOLVED clause=CLS-005 subject=touhou_little_maid
  detail=…目标类存在…注入目标 openSound 无法解析…（intermediary = net.minecraft.class_2349，
  mojmap = net.minecraft.world.level.block.FenceGateBlock）…映射表里没有这个方法…
  attribution kind=GAP … coverage=COMPLETE libs=98 source=client-jar+libraries provenance=present
  …（MIXIN_REQUIRED_TARGET_UNRESOLVED，Attribution.SingleModArtifact）…未取到上游对照
  （UPSTREAM_CONTROL_ABSENT）… 制品 sha256=8c341567e57aa3c006f9fa85c7a5e3bc36a53b1cca4e3538c3db705eeeea1bbc
```

## 这条为什么不能靠放宽判据变绿

- 判据若对「声明指向不存在的成员」放行，模组在真机上会以 Mixin `InvalidMixinException` 直接崩——
  而我们会先报「加载成功」。**放行一个会炸的声明，比拒绝它贵得多。**
- 唯一能终结争议的是**上游对照**（真机用 Forge 拉起同一件制品看它是否同样失败）。本机没有可用的上游对照，
  拒绝行里 `UPSTREAM_CONTROL_ABSENT` 写的正是这句——所以在拿到对照之前，结论按现有证据走，并标出这个缺口。

## 与冒烟那格的关系

冒烟判据要求这一组判决为 `PASS`。这一件按证据本就不该 PASS，所以它从冒烟语料里换下
（`cloth-config-11.1.136-forge.jar` 顶上，单件自带依赖），**判据一个字没改**；
`solmaid` 因为依赖 `touhou_little_maid`（单独留下会 `DEPENDENCY_MISSING`）一并换下。
