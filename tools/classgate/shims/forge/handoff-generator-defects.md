# 交接给 145：`make_shims.py` 两个真缺陷（最小复现）

**产出方**：B 泳道（垫片补全 B：`net/minecraftforge`）。**不许由我改 `make_shims.py`**（Captain 2026-12-16 裁定）。

**怎么复现（一条命令）**：

```bash
python tools/classgate/make_shims.py \
  --surface <forge-1.20.1 的 upstream_surface TSV> \
  --manifest tools/classgate/upstream/manifest.tsv \
  --cache ~/.capy/work/libs1201 \
  --mappings libs/maps/mojmap-intermediary-a577a487.tiny \
  --host libs/minecraft-1.20.1-intermediary.jar \
  --shims src/main/java \
  --gaps libs/shim-surface/shim-surface-gaps.tsv \
  --out /tmp/gen
# 把 /tmp/gen/net/minecraftforge 并进 src/main/java，跑 ./gradlew compileJava
# 实测：files=320 nested=179 skipped=157 placeholders=93 → compileJava 报 100 errors / BUILD FAILED in 2m 10s
```

100 个错误去重后 **93 条**。其中只有 **20 条是真缺陷**（下面两族），其余 73 条是级联：
被 `skipped=157` 跳过的类（`enum-needs-constants` / `super-without-unique-ctor` / `record` …）还不存在，
于是引用它们的文件报 `找不到符号`(61) 与 `程序包…不存在`(12)。**级联不是生成器的错，不要当缺陷修。**

---

## 缺陷 1｜抽象方法生成为「无方法体、也无 `abstract` 修饰符」的声明（9 条）

**位置**：`tools/classgate/make_shims.py:403-422`。`mods` 只可能是 `"static "` 或 `""`：

```python
mods = "static " if sg.is_static(method["access"]) else ""
...
elif sg.is_abstract(method["access"]):
    body = ";"                       # 丢了 abstract 修饰符
...
lines.append("%spublic %s%s %s(%s)%s" % (inner_indent, mods, ret, method["name"], params, body))
```

**生成物原文 ↔ javac 原文**：

| 类:行 | 生成的原样 | javac |
| --- | --- | --- |
| `accesstransformer/Target.java:37` | `public java.lang.String targetName();` | `缺少方法主体, 或声明抽象` |
| `accesstransformer/Target.java:38` | `public void apply(java.lang.Object a0, …AccessTransformer.Modifier a1, …FinalState a2, java.util.Set a3);` | 同上 |
| `client/gui/widget/ScrollPanel.java:53` | `public int getContentHeight();` | 同上 |
| `client/gui/widget/ScrollPanel.java:58` | `public void drawPanel(net.minecraft.class_332 a0, int a1, int a2, net.minecraft.class_289 a3, int a4, int a5);` | 同上 |
| `client/model/geometry/SimpleUnbakedGeometry.java:17` | `public void addQuads(…IGeometryBakingContext a0, …IModelBuilder a1, net.minecraft.class_7775 a2, java.util.function.Function a3, net.minecraft.class_3665 a4, net.minecraft.class_2960 a5);` | 同上 |
| `common/data/GlobalLootModifierProvider.java:17` | `public void start();` | 同上 |
| `common/data/ParticleDescriptionProvider.java:16` | `public void addDescriptions();` | 同上 |
| `common/data/SoundDefinitionsProvider.java:13` | `public void registerSounds();` | 同上 |
| `common/ticket/SimpleTicket.java:35` | `public boolean matches(java.lang.Object a0);` | 同上 |

**修法（二选一，我倾向 a）**：
- **a**：`body == ";"` 时把 `mods` 前置 `abstract `。这些类本身已经是 `public abstract class`（`Target` / `SimpleTicket` / `ScrollPanel` 都是），所以加修饰符就够。
- **b**：一律给方法体 `throw new UnsupportedOperationException(...)`。这与仓库口径「宁可抛也不返回假值」同向，但会让**抽象类不再抽象**，子类必须实现的方法变成可被调用的抛异常——语义上不如 a 忠实。

---

## 缺陷 2｜成员名的命名空间取错：forge universal jar 是「mojmap 类名 + SRG 成员名」，`--mappings mojmap-intermediary` 只能映射类名（10+1 条）

**证据（原始，可复算）**：

```
$ python -c "…读 forge-1.20.1-47.4.28-universal.jar 里 QuadBakingVertexConsumer.class…"
类/类型名: net/minecraft/Util, net/minecraft/client/renderer/block/model/BakedQuad,
           net/minecraft/client/renderer/texture/TextureAtlasSprite, net/minecraft/core/Direction
成员名(SRG): m_137469_ m_141991_ m_5483_ m_5601_ m_5752_ m_6122_ m_7120_ m_7122_ m_7404_ m_7421_ m_86023_
```

```
$ grep -c 'm_5483_' libs/maps/{mojmap-intermediary,srg-intermediary,mojmap-srg}
mojmap-intermediary-a577a487.tiny     0      ← 映射不到，名字原样留在产物里
srg-intermediary-a11f5271.tiny        1      ← 这一对才认
mojmap-srg-780bea7c.tiny              7
```

**后果 A（编译失败，10+1 条）**：类实现的是 **intermediary 名**的 MC 接口（`net.minecraft.class_4588`），
而接口的抽象方法在宿主 jar 里叫 `method_35666`；生成器把同名方法写成了 `m_5483_`，于是 javac 判定未覆盖。

| 类:行 | javac 原文 |
| --- | --- |
| `client/model/pipeline/QuadBakingVertexConsumer.java:6` | `QuadBakingVertexConsumer不是抽象的, 并且未覆盖class_4588中的抽象方法method_35666()` |
| `client/model/pipeline/RemappingVertexPipeline.java:6` | 同上 |
| `common/ForgeTier.java:6` | `…未覆盖class_1832中的抽象方法method_8023()` |
| `common/BasicItemListing.java:6` | `…未覆盖class_1652中的抽象方法method_7246(class_1297,class_5819)` |
| `common/crafting/MultiItemValue.java:6` | `…未覆盖class_1859中的抽象方法method_8109()` |
| `common/data/JsonCodecProvider.java:6` | `…未覆盖class_2405中的抽象方法method_10321()` |
| `common/loot/CanToolPerformAction.java:6` | `…未覆盖class_5341中的抽象方法method_29325()` |
| `client/model/obj/ObjLoader.java:6` | `…未覆盖IGeometryLoader中的抽象方法read(JsonObject,JsonDeserializationContext)` |
| `client/model/renderable/CompositeRenderable.java:6` | `…未覆盖IRenderable中的抽象方法render(class_4587,class_4597,ITextureRenderTypeLookup,int,int,float,Object)` |
| `common/LenientUnboundedMapCodec.java:6` | `…未覆盖Encoder中的抽象方法encode(Object,DynamicOps,Object)` |

**后果 B（更贵，且编译不报）**：产物里留下 **276 处 `m_xxxxx_`**（279 个文件中）。这些名字在我们
**intermediary 命名空间**的宿主里永远调不到。若真进了树，症状不是编译红，而是模组跑到那一行时
`NoSuchMethodError`——**比编译错更难查**。

**修法**：这族制品的映射要两跳——类名 `mojmap→intermediary`，成员名 `srg→intermediary`。
现有 `tinyv2.load(path, "mojmap", "intermediary")` 只给一对命名空间，不够。
可以：① 允许 `--mappings` 传两张表（类表 + 成员表）；② 或先 `mojmap→srg` 再 `srg→intermediary` 串起来。
`libs/maps/` 里三张表都在（`mojmap-intermediary`、`srg-intermediary`、`mojmap-srg`），不用新取数据。

---

## 级联那 73 条：为什么不算缺陷（请照这个口径复核）

`skipped=157` 的类是不存在的（`enum-needs-constants` 20 / `super-without-unique-ctor` 43 / `record` 33 /
`nested-depth2` 23 / `synthetic-name` 23 / `types-unresolved` 9 / `super-unresolved` 6，含 cpw 部分）。
引用它们的文件当然编不过。**判定方法是一条脚本，不靠看**：

```bash
# 每条「找不到符号 / 程序包不存在」的报错，去问「它说的那个符号，是不是在 skipped 名单里」
python tools/classgate/shims/forge/surface_matrix.py --offline      # 先确认面是对的
grep -h "skip\|manual" <make_shims 的 stdout>                        # 取 skipped/manual 名单
```

原文示例（两条都是级联，因为被引用的类型正是被跳过的）：

```
Target.java:13  错误: 找不到符号
    public net.minecraftforge.accesstransformer.TargetType getType() {
  符号:   类 TargetType
      ↑ TargetType 是 enum，被 `enum-needs-constants` 跳过

AccessTransformVisitor.java:6  错误: 程序包net.minecraftforge.accesstransformer.generated不存在
    public class AccessTransformVisitor extends ...generated.AtParserBaseVisitor {
      ↑ AtParserBaseVisitor 被 `types-unresolved` / `super-unresolved` 跳过
```

**所以 93 条去重错误的划分是：20 条缺陷（缺陷 1 的 9 条 + 缺陷 2 的 11 条）+ 73 条级联。**
把级联当缺陷修，会让生成器去猜「这个符号该长什么样」——越改越偏，而且改完全绿，因为级联会随被跳过的类一起消失。

---

## 缺陷 2 的独立结论：forge universal jar 是「mojmap 类名 + SRG 成员名」的混血

**这一条比缺陷 2 的 11 条编译错值钱得多**，因为它决定了**我们补类时读哪张表**。

同一次 `zipfile` 读同一个 class，两种名字同时出现：

```
net/minecraftforge/client/model/pipeline/QuadBakingVertexConsumer.class
  类型名:   net/minecraft/Util, net/minecraft/core/Direction,
            net/minecraft/client/renderer/block/model/BakedQuad,
            net/minecraft/client/renderer/texture/TextureAtlasSprite      ← mojmap
  成员名:   m_137469_ m_141991_ m_5483_ m_5601_ m_5752_ m_6122_ m_7120_  ← SRG
```

三张表对同一个 SRG 名的可见性（`grep -c 'm_5483_' libs/maps/*.tiny`）：

```
mojmap-intermediary-a577a487.tiny   0     ← make_shims 现在喂的是这张，成员名原样漏过去
srg-intermediary-a11f5271.tiny      1
mojmap-srg-780bea7c.tiny            7
```

**正确做法是两跳**：类名 `mojmap → intermediary`，成员名 `srg → intermediary`。
`tinyv2.load(path, "mojmap", "intermediary")` 只给一对命名空间，不可能同时满足两边。

后果有两层，第二层更贵：
1. 编译层 11 条（`未覆盖 class_4588 的抽象方法 method_35666()` 这类）；
2. **产物里 276 处 `m_xxxxx_` 不报错**，进了树就是运行期 `NoSuchMethodError`。

---

## 垫片该用哪个命名空间（已确认，可直接照做）

**垫片必须用 intermediary 成员名写**（`method_22912`），不能用 SRG 名（`m_5483_`）。

判据原文：

- `host/GameClassRemap.java:108-136`：`remapper.readInputs(vanillaJar)` —— **唯一输入是原版 jar**，不喂模组、不喂垫片。
- `host/ModByteProjection.java:584/594` 的签名都带 `String modId`；全仓**唯一**调用点是
  `host/ModClassLoader.java:589  ModByteProjection.project(original, name, modId, jar)` —— 只在模组类装载时走。
  该类 javadoc 边界第 2 条原话：`模组自己的类原样：投影表里只有原版类，模组的类查不到对照就保持原名`。
- 垫片走 `host/HostClassLoader.java:1109 shimBytes(String internal)`（调用点 `:1100`），**不经过** `ModByteProjection`。

推论：模组字节里的 `m_5483_` 会被投成 `method_22912`；垫片不被投，所以垫片若声明 `m_5483_`，
就是模组永远调不到的成员。

## 更正：先前「既有 445 个里 103 处 `m_xxxxx_`」是我数错了

把注释剥掉重数：**树里既有 445 个手写垫片命中 0 处**，那 103 处全在 javadoc 里
（如 `client/ClientCommandSourceStack.java:80  /** 上游 {@code m_5983_}：… */`），是记录上游名字的注释。
**所以「既有垫片有死引用」这条不存在。** 记在这里是为了让后来的人知道：数这类东西必须先剥注释。
