# 补丁面差集：退役 `13da5fdc` 口径，只留 `42b42b9a`

> 线索：研究线指出两代差集不一致——`13da5fdc` ADDED 91 / UNRESOLVED 7182 / rows 7846，
> `42b42b9a` ADDED 95 / UNRESOLVED 7003 / rows 7671，且**前者那 179 条 UNRESOLVED 的成员原版本来就有**。
> 本文件把那 179 条逐条核完、给出退役依据，并把「`MEMBER_UNRESOLVED` 会被读成『补丁新增』」这条误读风险写进代码注释。

## 1. 数字对齐（两份数据都来自同一对输入）

| | `13da5fdc`（退役） | `42b42b9a`（在用） |
| --- | --- | --- |
| 生成器类 sha256 | `461b7ef7…` | `a7dd29e0…` |
| `surface.members.added` | 91 | **95** |
| `surface.members.unresolved.name` | 7182 | **7003** |
| `surface.rows` | 7846 | **7671** |
| `surface.members.compared` | 24433 | 24608 |

两份 props 的 `source.vanilla.sha256` 都是 `34d604be…`、`source.patched.sha256` 都是 `fcf268af…`——
**输入完全相同，差别只在生成器**。所以这不是「哪份语料更全」，是同一个问题被两代生成器算出两个答案。

## 2. 那 179 条是什么（逐条核过）

```bash
awk -F'\t' '$1=="MEMBER_UNRESOLVED"{print $2"\t"$3}' libs/forge-47.4.28-surface-13da5fdc.tsv | sort > u13.txt
awk -F'\t' '$1=="MEMBER_UNRESOLVED"{print $2"\t"$3}' libs/forge-47.4.28-surface-42b42b9a.tsv | sort > u42.txt
comm -23 u13.txt u42.txt | wc -l        # 179
```

按类分布：`com/mojang/blaze3d/platform/GlStateManager` **130**、`…$class_4535` 20、`…$class_4534` 19、
其余 10 个类各 1。拿这 179 条逐个到 `libs/minecraft-1.20.1-intermediary.jar` 里按名字核（`javap -p` 读字段/方法表）：

| 结局 | 条数 | 例 |
| --- | --- | --- |
| **原版该类自己声明着** | **175** | `GlStateManager.BLEND` / `COLOR_LOGIC` / `CULL` / `DEPTH` …（该类字段表一共 130 个，正好全在这一档） |
| 名字在、描述符带 Forge 类型（新生成器也记 `UNRESOLVED`，理由写 `descriptor-type-not-in-mojmap-srg`） | 3 | `Entity#changeDimension(ServerLevel, ITeleporter)`、`ItemStack#canPerformAction(ItemStack, ToolAction)` 一族 |
| 真补丁新增，新生成器已按 `MEMBER_ADDED` 记 | 1 | `GlStateManager.lastBrightnessX`（`42b42b9a` 里 `MEMBER_ADDED … F … access=public static`） |

**这解释了一个读数为什么危险**：旧口径把 175 条「原版本来就有」的成员放进了 `MEMBER_UNRESOLVED`。
一个读表的人看到「UNRESOLVED 7182 条」，会以为补丁面比实际大 179 条（2.5%），而其中 130 条是
`GlStateManager` 的字段——那正是「原版有」被读成「补丁加的」的现场。

## 3. 处置

1. **退役旧口径**：删掉 `libs/forge-47.4.28-surface-13da5fdc.{tsv,properties}`，只留 `42b42b9a`。
   仓库里最后一处引用它的注释（`ForgeVanillaPatchTable` 的 `field_6159` 那条证据）改成只引 `42b42b9a`，
   并写明**为什么**只认一份：旧代的 UNRESOLVED 里有 179 条原版自己声明着的成员。
2. **写清误读风险**：`ForgePatchSurfaceMain.Kind` 的枚举注释里写明 `MEMBER_UNRESOLVED` 读作
   「**这一行我们没有资格下结论**」，既不是 `MEMBER_ADDED`（补丁新增），也不是「原版没有、我们没接上」；
   并记下 179 条那次的成因。改名留到下一次动码表时做，现在先把它读对。
3. **不动阈值、不改判据**：这一笔只退役数据与补注释，`Kind` 的语义与生成逻辑一个字没改。

## 4. 复现命令

```bash
V=libs/minecraft-1.20.1-intermediary.jar
javap -p -cp $V com.mojang.blaze3d.platform.GlStateManager | grep -c ';$'   # 130（与那 130 条同名）
javap -p -cp $V com.mojang.blaze3d.platform.GlStateManager | grep -c lastBrightness   # 0（这条才是真补丁新增）
grep -P '\tlastBrightnessX\t' libs/forge-47.4.28-surface-42b42b9a.tsv       # MEMBER_ADDED …
```
