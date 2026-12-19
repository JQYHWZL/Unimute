# S1b 定案：42 条 `@ModifyVariable` 逐条比对局部变量表

> 本文件回答研究线（UNIM-255）留下的唯一未收口项：45 件里 0 条证实、42 条疑似的「按槽定位」注入族。
> 判据用的是任务书原文——**只有「原版该方法没有这个槽位、补丁后才有」才算证实**；槽位一致或原版已有则排除。
> 全部 42 条：**证实 0 / 排除 42 / 未取到 0**。

## 1. 结论

**「注入位置落在没有名字的指令上」这一档，在 45 件语料里一条都没有取到实例。** 42 条疑似全部落在
「原版方法体里本来就有这个槽位」上，逐条依据见 §4 的表。因此那句话最终要落在：

> Forge 线的天花板不是「注入目标在补丁体里」（15 条实证全是可命名的调用点），也不是「注入位置落在局部变量槽上」
> ——45 件里 42 条按槽定位的注入，槽位在原版方法体里全都存在，0 条只有补丁后才有。
> 天花板只剩**符号面**（S1a：补丁面 75 条 + Forge 自有面 54 条，都是可枚举的成员名），
> 而符号面是可以接成宿主形状输入的。

为什么这句话能成立、而不只是「我们的比对没看出差异」：§3 有一条**正对照**——同一套机器对
`Player#hurt` 里补丁后新增的 `CriticalHitEvent` 槽（索引 9）判「证实」，说明判据能打出差异，只是这 42 条里没有。

## 2. 做法（同一套脚本 + 约三十行）

研究线已有 `S1Scan` 的 `bodies` 模式（按方法导出指令引用与 `max_locals`），但它导出的 `locals` 只有
LocalVariableTable 里的行，**没有「这个方法从哪个槽取过值/往哪个槽写过值」**，而 `@ModifyVariable` 要的正是后者。
所以在同一套脚本里加了一档 `methods`：ASM `Analyzer<BasicValue>` 逐指令取栈/帧，把每个 `xLOAD`/`xSTORE` 的
**槽号 + 帧类型**也导出来，两侧（原版 intermediary jar / 补丁后 Forge client jar）各导一份，再按槽号并集比。

- 工具：`handoffs/s1b-slot-tools/SlotScan.java`（`methods` 与 `ann` 两档）、`handoffs/s1b-slot-tools/s1b_slots.py`（比对与判定）
- 注解侧：`handoffs/s1b-slot-tools/ann.tsv`（200 行 `@ModifyVariable`，含**注入器方法描述符**与 `index`/`ordinal` 属性；
  研究线的 `mixins.tsv` 没有 `index` 这一列，判「按槽定位」时缺的正是它）
- 输入：`libs/minecraft-1.20.1-intermediary.jar`（sha `34d604be…`）、
  `~/.capy/work/client-libs-flat/forge-1.20.1-47.4.28-client.jar`（sha `fcf268af…`，与研究线差集 props 里的
  `source.patched.sha256` 逐字节一致）
- 判据：一侧的槽位集合 = 参数槽 ∪ LocalVariableTable ∪ 帧类型化的读 ∪ 帧类型化的写；
  **注入器参数类型**取自注入器方法描述符的第一个参数（例如 `reduceDistToNearestPlayer(D)D` → `D`），
  在两侧的非参数槽位里找同类型；原版有 → 排除，只有补丁后有 → 证实。

复现（本机，不需要 gradle）：

```bash
cd handoffs/s1b-slot-tools
javac -cp "$(cat cp.txt)" -d . SlotScan.java          # cp.txt = asm / asm-tree / asm-analysis
java -cp "$(cat cp.txt);." SlotScan ann ~/.capy/work/corpus1201 ann.tsv
python s1b_slots.py                                    # 需要 ~/.capy/work/research-s1-ab/{sided.tsv,vanilla-index.tsv,patched-index.tsv}
```

## 3. 正对照（判据能打出「证实」）

同一套机器、同一个判据，换一个**已知有新增槽位**的方法：

```
$ javap -p -l -cp $V net.minecraft.class_1657 | grep -c CriticalHitEvent     # 原版：0
$ javap -p -l -cp $P net.minecraft.world.entity.player.Player | grep -c CriticalHitEvent  # 补丁：1（索引 9）
```

判据在 `Player#hurt` + 注入器参数类型 `Lnet/minecraftforge/event/entity/player/CriticalHitEvent;` 上给出
**「证实」**（原版 max_locals=21，补丁后 25，索引 9 是补丁新增的事件局部量，原版该槽上是别的类型）。
语料里没有任何一件制品往这个槽注入——所以 42 条全排除不是「盲目」，是「这批语料确实没碰这一档」。

## 4. 逐条表（42 / 42）

`$V` = `libs/minecraft-1.20.1-intermediary.jar`，`$P` = `forge-1.20.1-47.4.28-client.jar`；
「槽号」列给的是**原版方法体里确实存在的槽位索引**（注入器参数类型所在处），`index` 属性存在时给的是注解写死的那个。

| # | 制品 | 类#方法（原版名） | @At | 注入器参数类型 | 槽号 | 结论 | 依据 | 证据命令 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | Botania-1.20.1-456-FABRIC.jar | `class_1657#method_7324` | LOAD | `F` | 2/3/4/12/17/19 | **排除** | 原版方法体里已有 F 槽位（索引 2/3/4/12/17/19） | `javap -p -l -cp $V net.minecraft.class_1657` |
| 2 | Botania-1.20.1-456-FABRIC.jar | `class_52#method_328` | HEAD | `Lj/util/function/Consumer;` | 4 | **排除** | 原版方法体里已有 Ljava/util/function/Consumer; 槽位（索引 4） | `javap -p -l -cp $V net.minecraft.class_52` |
| 3 | Botania-1.20.1-456-FABRIC.jar | `class_761#method_3257` | CONSTANT | `Lorg/joml/Matrix4f;` | 16/19 | **排除** | 原版方法体里已有 Lorg/joml/Matrix4f; 槽位（索引 16/19） | `javap -p -l -cp $V net.minecraft.class_761` |
| 4 | Botania-1.20.1-456-FABRIC.jar | `class_761#method_3257` | CONSTANT | `Lorg/joml/Matrix4f;` | 16/19 | **排除** | 原版方法体里已有 Lorg/joml/Matrix4f; 槽位（索引 16/19） | `javap -p -l -cp $V net.minecraft.class_761` |
| 5 | architectury-9.2.14-fabric.jar | `class_332#method_51435` | HEAD | `I` | 6/7/8/9/10/11/12/13/14/15 | **排除** | 原版方法体里已有 I 槽位（索引 6/7/8/9/10/11/12/13/14/15） | `javap -p -l -cp $V net.minecraft.class_332` |
| 6 | architectury-9.2.14-fabric.jar | `class_332#method_51435` | HEAD | `I` | 6/7/8/9/10/11/12/13/14/15 | **排除** | 原版方法体里已有 I 槽位（索引 6/7/8/9/10/11/12/13/14/15） | `javap -p -l -cp $V net.minecraft.class_332` |
| 7 | architectury-9.2.14-fabric.jar | `class_309#method_1458` | HEAD | `L…/gui/components/events/GuiEventListener;` | — | **排除** | 原版已有 Lnet/minecraft/client/gui/components/events/GuiEventListener;（槽 0）；补丁 jar 没有该名字的成员＝名字缺口，不是槽位缺口 | `javap -p -l -cp $V net.minecraft.class_309` |
| 8 | architectury-9.2.14-fabric.jar | `class_309#method_1473` | HEAD | `L…/gui/components/events/GuiEventListener;` | — | **排除** | 原版已有 Lnet/minecraft/client/gui/components/events/GuiEventListener;（槽 0）；补丁 jar 没有该名字的成员＝名字缺口，不是槽位缺口 | `javap -p -l -cp $V net.minecraft.class_309` |
| 9 | architectury-9.2.14-fabric.jar | `#lambda$charTyped$6` | HEAD | `L…/gui/components/events/GuiEventListener;` | — | **排除** | 合成 lambda 名：同一注解的兄弟选择器在原版解析得到，槽位在原版存在＝名字缺口 | `javap -p -l -cp $V ` |
| 10 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_761#method_22710` | STORE | `Lj/util/Iterator;` | — | **排除** | 局部变量表两侧都没有 Ljava/util/Iterator;，但两侧方法体里都有该类型（javap -c 计数 原版=7 补丁=7） | `javap -p -l -cp $V net.minecraft.class_761` |
| 11 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1309#method_5747` | HEAD | `F` | — | **排除** | F 两侧都是方法参数（槽 1, 2） | `javap -p -l -cp $V net.minecraft.class_1309` |
| 12 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1309#method_5747` | HEAD | `F` | — | **排除** | F 两侧都是方法参数（槽 1, 2） | `javap -p -l -cp $V net.minecraft.class_1309` |
| 13 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1309#method_6005` | STORE | `D` | 5 | **排除** | 索引 5 上原版已有 D | `javap -p -l -cp $V net.minecraft.class_1309` |
| 14 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1308#method_5980` | HEAD | `L…/LivingEntity;` | — | **排除** | Lnet/minecraft/world/entity/LivingEntity; 两侧都是方法参数（槽 1） | `javap -p -l -cp $V net.minecraft.class_1308` |
| 15 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1657#method_7255` | HEAD | `F` | 2 | **排除** | 原版方法体里已有 F 槽位（索引 2） | `javap -p -l -cp $V net.minecraft.class_1657` |
| 16 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1657#method_7324` | STORE | `Z` | 8 | **排除** | 索引 8 上原版已有 Z | `javap -p -l -cp $V net.minecraft.class_1657` |
| 17 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1309#method_6091` | STORE | `D` | 2/6/9/10/11/13/15/17/19 | **排除** | 原版方法体里已有 D 槽位（索引 2/6/9/10/11/13/15/17/19） | `javap -p -l -cp $V net.minecraft.class_1309` |
| 18 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_761#method_22710` | STORE | `Lj/util/Iterator;` | — | **排除** | 局部变量表两侧都没有 Ljava/util/Iterator;，但两侧方法体里都有该类型（javap -c 计数 原版=7 补丁=7） | `javap -p -l -cp $V net.minecraft.class_761` |
| 19 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1309#method_5747` | HEAD | `F` | — | **排除** | F 两侧都是方法参数（槽 1, 2） | `javap -p -l -cp $V net.minecraft.class_1309` |
| 20 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1309#method_5747` | HEAD | `F` | — | **排除** | F 两侧都是方法参数（槽 1, 2） | `javap -p -l -cp $V net.minecraft.class_1309` |
| 21 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1309#method_6005` | STORE | `D` | 5 | **排除** | 索引 5 上原版已有 D | `javap -p -l -cp $V net.minecraft.class_1309` |
| 22 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1308#method_5980` | HEAD | `L…/LivingEntity;` | — | **排除** | Lnet/minecraft/world/entity/LivingEntity; 两侧都是方法参数（槽 1） | `javap -p -l -cp $V net.minecraft.class_1308` |
| 23 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1657#method_7255` | HEAD | `F` | 2 | **排除** | 原版方法体里已有 F 槽位（索引 2） | `javap -p -l -cp $V net.minecraft.class_1657` |
| 24 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1657#method_7324` | STORE | `Z` | 8 | **排除** | 索引 8 上原版已有 Z | `javap -p -l -cp $V net.minecraft.class_1657` |
| 25 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1309#method_6091` | STORE | `D` | 2/6/9/10/11/13/15/17/19 | **排除** | 原版方法体里已有 D 槽位（索引 2/6/9/10/11/13/15/17/19） | `javap -p -l -cp $V net.minecraft.class_1309` |
| 26 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1140#method_4854` | HEAD | `L…/resources/sounds/SoundInstance;` | 1 | **排除** | 索引 1 上原版已有 Lnet/minecraft/client/resources/sounds/SoundInstance; | `javap -p -l -cp $V net.minecraft.class_1140` |
| 27 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1309#method_5747` | HEAD | `F` | — | **排除** | F 两侧都是方法参数（槽 1, 2） | `javap -p -l -cp $V net.minecraft.class_1309` |
| 28 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1309#method_5747` | HEAD | `F` | — | **排除** | F 两侧都是方法参数（槽 1, 2） | `javap -p -l -cp $V net.minecraft.class_1309` |
| 29 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1309#method_6005` | STORE | `D` | 5 | **排除** | 索引 5 上原版已有 D | `javap -p -l -cp $V net.minecraft.class_1309` |
| 30 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1308#method_5980` | HEAD | `L…/LivingEntity;` | — | **排除** | Lnet/minecraft/world/entity/LivingEntity; 两侧都是方法参数（槽 1） | `javap -p -l -cp $V net.minecraft.class_1308` |
| 31 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1657#method_7255` | HEAD | `F` | 2 | **排除** | 原版方法体里已有 F 槽位（索引 2） | `javap -p -l -cp $V net.minecraft.class_1657` |
| 32 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1657#method_7324` | STORE | `Z` | 8 | **排除** | 索引 8 上原版已有 Z | `javap -p -l -cp $V net.minecraft.class_1657` |
| 33 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1309#method_6091` | STORE | `D` | 2/6/9/10/11/13/15/17/19 | **排除** | 原版方法体里已有 D 槽位（索引 2/6/9/10/11/13/15/17/19） | `javap -p -l -cp $V net.minecraft.class_1309` |
| 34 | create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | `class_1297#method_5692` | STORE | `L…/world/level/material/FluidState;` | 21 | **排除** | 原版方法体里已有 Lnet/minecraft/world/level/material/FluidState; 槽位（索引 21） | `javap -p -l -cp $V net.minecraft.class_1297` |
| 35 | fabric-api-0.92.12+1.20.1.jar | `class_775#method_3347` | CONSTANT | `I` | 6/8/24/25/26/27/28/29/48/52/60/61 | **排除** | 原版方法体里已有 I 槽位（索引 6/8/24/25/26/27/28/29/48/52/60/61） | `javap -p -l -cp $V net.minecraft.class_775` |
| 36 | fabric-api-0.92.12+1.20.1.jar | `class_5944#method_34579` | STORE | `Lj/lang/String;` | 5/8 | **排除** | 原版方法体里已有 Ljava/lang/String; 槽位（索引 5/8） | `javap -p -l -cp $V net.minecraft.class_5944` |
| 37 | iris-1.7.6+mc1.20.1.jar | `#method_3257` | HEAD | `Z` | 5 | **排除** | 索引 5 上原版已有 Z | `javap -p -l -cp $V ` |
| 38 | jei-1.20.1-fabric-15.75.0.243.jar | `#method_2477` | STORE | `Z` | 7 | **排除** | 索引 7 上原版已有 Z | `javap -p -l -cp $V ` |
| 39 | modernfix-forge-5.28.9+mc1.20.1.jar | `ChunkRenderDispatcher#<init>` | HEAD | `Lj/util/concurrent/Executor;` | — | **排除** | Ljava/util/concurrent/Executor; 两侧都是方法参数（槽 3） | `javap -p -l -cp $V net.minecraft.client.renderer.chunk.ChunkRenderDispatcher` |
| 40 | oculus-mc1.20.1-1.8.0.jar | `LevelRenderer#m_202423_` | HEAD | `Z` | 5 | **排除** | 索引 5 上原版已有 Z | `javap -p -l -cp $V net.minecraft.client.renderer.LevelRenderer` |
| 41 | sodium-fabric-0.5.13+mc1.20.1.jar | `class_775#method_3347` | CONSTANT | `I` | 6/8/24/25/26/27/28/29/48/52/60/61 | **排除** | 原版方法体里已有 I 槽位（索引 6/8/24/25/26/27/28/29/48/52/60/61） | `javap -p -l -cp $V net.minecraft.class_775` |
| 42 | supplementaries-1.20-3.1.45-fabric.jar | `class_3934#method_2389` | STORE | `L…/world/item/ItemStack;` | — | **排除** | 该类不在补丁覆盖层里 ⇒ 补丁后字节就是原版字节 | `javap -p -l -cp $V net.minecraft.class_3934` |

## 5. 三条需要单独说明的行

1. **`architectury` × 3（`class_309#method_1458` / `method_1473` / `lambda$charTyped$6`）**：补丁 jar 里
   没有这三条同名成员——Forge 从源码重编译时把这两个 lambda 体写成了 `lambda$charTyped$6(Screen,int,int)`
   / `lambda$charTyped$7(Screen,char,int)`，参数类型也从 `GuiEventListener` 变成了 `Screen`。原版那一侧
   `method_1458/1473` 是 `(GuiEventListener,int,int)`，**注入器要的槽位（0/1）原版就有**，所以是
   「名字/描述符在两侧不同」的缺口，不是槽位缺口。
2. **`create-fabric` × 2（`class_761#method_22710`，`@At("STORE")` + `Iterator`）**：局部变量表两侧都没有
   `Ljava/util/Iterator;`（增强 for 的迭代器是合成槽，通常没有 LVT 行），改按指令级比：
   `javap -c` 里 `Iterator` 出现次数原版 15 / 补丁 15、`List.iterator` 2 / 2、`hasNext` 5 / 5——
   循环体两侧同形，槽位在原版存在。
3. **`supplementaries` × 1**：目标是 `class_3934#method_2389`，该类**不在补丁覆盖层里**（覆盖层 1442 类），
   所以补丁后字节就是原版字节，槽位逐字节相同。

## 6. 对「天花板」那句话的最终写法

建议替换研究线的临时表述（原文：「天花板收窄到『注入位置落在一个没有名字的指令上』：45 件里 42 条疑似、0 条证实」）：

> **Forge 线的天花板是符号面，不是指令位置。** 45 件语料里，15 条 S1b 实证全部是「Forge 在方法体里插了一个
> **可命名的调用**」；42 条按局部变量槽定位的注入，逐条比对局部变量表与帧类型后，**槽位在原版方法体里全部存在**
> （42/42 排除，正对照证明判据能打出「证实」）。也就是说：补丁面带来的是**更多可枚举的符号**，
> 不是**无法枚举的位置**；把它接成宿主形状输入（符号面 + 具名锚点）能覆盖现有语料里的全部 S1b 形态。
