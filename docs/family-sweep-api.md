# 全族 API 面扫：上游 public 面 vs 我们的垫片面（2026-12-26）

逐行数据：`libs/shim-surface/family-sweep-20261226.tsv`（35539 行 + 表头注释）。
口径：上游 = `D:/Minecraft/meta/libraries` 与 `~/.capy/work` 下 pin 住的上游 jar（sha256 见 TSV 每行
`source_sha256`，缺件见 `# jar_missing` 行）；我们 = 当前 `src/main/java` 的 javac 编译产物
（不跑 gradle、不起 daemon；编译步骤见下方「复算命令」）。

**结论：上游有、我们没有的 public 成员一共 13,535 条（含缺类的整类成员）。** 逐族读数见下表；
「缺成员数」= 上游 public 成员在我们同名类里没有同名同描述符的 public 声明 + 我们根本没有的那个类里的全部
public 成员。「多出成员数」= 我们的 public 成员，上游该类的 public 面上没有（同名类里被记成 extra 的
以及我们独有类的全部 public 成员）。

## 每族一行

| 族 | 上游类数 | 上游 public 成员数 | 我们同名类数 | 我们同名类 public 成员数 | 缺成员数 | 多出成员数 | 缺类数 | 我们独有类数 | 上游 jar 缺件 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| `net/fabricmc/` | 1976 | 7520 | 59 | 271 | **7255** | 56 | 1917 | 5 | 0 |
| `net/minecraftforge/` | 1744 | 9554 | 1346 | 7608 | **2383** | 606 | 398 | 48 | 0 |
| `net/neoforged/` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 无 jar（本机未取到） |
| `org/spongepowered/` | 612 | 3587 | 605 | 3573 | **15** | 97 | 7 | 15 | 0 |
| `cpw/mods/` | 131 | 607 | 131 | 606 | **1** | 0 | 0 | 0 | 0 |
| `org/apache/logging/` | 1407 | 7874 | 1068 | 6321 | **2028** | 531 | 339 | 11 | 0 |
| `com/llamalad7/` | 127 | 498 | 0 | 0 | **498** | 0 | 127 | 0 | 0 |
| `org/apache/maven/` | 34 | 352 | 5 | 33 | **319** | 0 | 29 | 0 | 0 |
| `org/apache/tools/` | 0 | 0 | 0 | 0 | 0 | 116 | 0 | 9 | ant 1.10.13 缺件 |
| `com/electronwill/` | 152 | 1036 | 0 | 0 | **1036** | 0 | 152 | 0 | 0 |
| `net/minecraft/launchwrapper/` | 0 | 0 | 0 | 0 | 0 | 24 | 0 | 5 | 本机无上游 jar |
| `com/lmax/disruptor/` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 2 | 本机无上游 jar |
| `javax/jms/` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 5 | 本机无上游 jar |
| `javax/mail/` | 0 | 0 | 0 | 0 | 0 | 4 | 0 | 4 | 本机无上游 jar |
| `org/apache/commons/csv/` | 0 | 0 | 0 | 0 | 0 | 2 | 0 | 2 | 本机无上游 jar |

上游类数与 public 成员数「0」且 jar 缺件 / 本机无上游 jar 的行，**不代表上游没有**：那只是这一轮
扫描源里没有对应 jar（`# jar_missing` 行与上面最后一列都写了原因）。

## 上游来源 jar（sha256 前 12 位；全量 sha 见 TSV）

| 族 | 上游 jar |
| --- | --- |
| `net/fabricmc/` | `net.fabricmc:fabric-api:0.92.2+1.20.1` (4500f844c455)、`net.fabricmc:fabric-loader:0.15.11` (f58fca271b5b) |
| `net/minecraftforge/` | 20 只 forge 47.4.28 族 jar：forge universal 9a6e4341cb5f、eventbus 6.2.33 c9c9aab0979e、fmlcore/fmlloader/fmlearlydisplay/javafmllanguage/lowcodelanguage/mclanguage 47.4.28、accesstransformers 8.0.4、forgespi 7.0.1、coremods 5.2.4、unsafe 0.2.0、mergetool 1.1.5:api、JarJar{Selector,Metadata,FileSystems} 0.3.19、binarypatcher 1.1.1、installertools 1.4.1、jarsplitter 1.1.4、ForgeAutoRenamingTool 0.1.22:all |
| `org/spongepowered/` | `org.spongepowered:mixin:0.8.5` (ca15a907e4d1) |
| `cpw/mods/` | modlauncher 10.0.9 (a9b3dcde1434)、securejarhandler 2.1.10 (7ec9207f47bc)、bootstraplauncher 1.1.2 (853b61fd165c) |
| `org/apache/logging/` | log4j-api 2.19.0 (5ccb24ad9f92)、log4j-core 2.19.0 (b4a1796fab7b)、log4j-slf4j2-impl 2.19.0 (825605eacb2d) |
| `com/llamalad7/` | `io.github.llamalad7:mixinextras-forge:0.5.4` (7922899a121a)、`mixinextras-common:0.4.1` (6a2c6f39f285) |
| `org/apache/maven/` | maven-artifact 3.8.5 (91172bc294d6) |
| `com/electronwill/` | night-config core 3.6.4 (1bc71c67b54b)、toml 3.6.4 (3cb3d0ef3352) |

## 口径细节

1. **上游 public 成员**：只算 `ACC_PUBLIC` 且非 `synthetic`/`bridge` 的字段与方法；`<init>` 算成员，
   `<clinit>` 不算；嵌套类单独算一个类。
2. **同名类比 member 更严**：上游类不在我们 `src/main/java` 里时，该类的全部 public 成员都记 `missing`，
   并另记一行 `absent-class`。
3. **命名空间**：forge 族上游 jar 的 SRG 成员名与 mojmap 类名按 `libs/maps/` 的
   `mojmap-intermediary-a577a487.tiny` / `srg-intermediary-a11f5271.tiny` 投影到 intermediary，
   与我们的编译产物（intermediary）可比；fabric 族上游本来就在 intermediary；其余族原样比。
   7 条 forge 成员因 SRG 名不在映射快照里未能投影（不计入上游成员数，清单见附录）。
4. **「缺」不等于「模组坏」**：它只是上游有这个 public 面、我们没有，是待还的债（能力缺口）。

## TSV 列

```
family  class  kind  member  descriptor  status  source_jar  source_sha256
```

`status`：`present` / `missing` / `extra` / `absent-class` / `own-class`。
`source_jar` / `source_sha256` 是该类来自哪只上游 jar；`extra`、`own-class` 行没有上游来源，记 `-`。
TSV 头部（`#` 开头）另有 `# jar_missing` 与每族一行汇总（`#` 首选列与上表同数的机器可读形式）。

例如只看 fabric 缺的成员：

```bash
awk -F'\t' '$1=="net/fabricmc/" && $6=="missing"' libs/shim-surface/family-sweep-20261226.tsv
```

## 复算命令

**一条命令（逐族）**：

```bash
cd <repo> && bash tools/shim-surface/family-sweep.sh --family net/fabricmc/
```

**全族重生**（会覆写 `libs/shim-surface/family-sweep-$(date +%Y%m%d).tsv`）：

```bash
cd <repo> && bash tools/shim-surface/family-sweep.sh
```

脚本只做三件可复算的事：`CompileView` 生成加宽编译视图 → `javac` 直编 `src/main/java` →
`family-sweep.py` 扫。**不跑 gradle、不起 daemon**；上游根默认 `D:/Minecraft/meta/libraries`，
可 `UNIMUTE_MC_LIBRARIES=<树根>` 覆盖；`WORK` 默认 `~/.capy/work`（fabric-api/loader jar 与 aw-verify
依赖库从那里找）。

**只重算数（已编译好 classes 时）**：

```bash
python tools/shim-surface/family-sweep.py --repo . --classes-from <compiled main classes> \
  --libraries D:/Minecraft/meta/libraries --family net/fabricmc/
```

这条会打印该族一行汇总（与本表同一组列），且与 `--out` 写出的 TSV 行数一致。

## 已知边界

- **ant 缺件**：`org.apache.ant:ant:1.10.13` 在两处根都取不到，`org/apache/tools/` 上游数记 0；
  我们 9 个类、116 条 public 成员全部只能记 `extra`。
- **net/neoforged**：两处根都没有任何 neoforge jar（`D:/Minecraft/meta/libraries` 下没有
  `net/neoforged` 目录），该族数字全 0 是「未取到上游」，不是「上游没有」。
- **com/llamalad7**：上游包实际是 `com.llamalad7.mixinextras`（maven 坐标 `io.github.llamalad7`），
  127 个类 / 498 条 public 成员，我们一个类都没有（`absent-class` 127 条）。
- **launchwrapper / disruptor / javax.jms / javax.mail / commons-csv**：两处根都没有对应上游 jar，
  只记我们自己的类与 public 成员（`own-class` / `extra`）。
- **7 条未完投影**：forge 族有 7 条 SRG 名不在 `libs/maps` 快照里（附录），它们既不计上游成员也不记缺；
  这不改变「我们缺」的结论，只是上游面少算 7 条。
- 「多出成员」不是缺陷判定（可能上游是 protected 或我们自造的前置 API），只是差异计数。

## 附录：forge 7 条未投影的 SRG 成员

```
net/minecraftforge/client/model/DynamicFluidContainerModel$Colors  m_92671_  (Lnet/minecraft/world/item/ItemStack;I)I
net/minecraftforge/common/crafting/ConditionalRecipe$Serializer    m_6729_   (Lnet/minecraft/resources/ResourceLocation;Lcom/google/gson/JsonObject;)Lnet/minecraft/world/item/crafting/Recipe;
net/minecraftforge/common/crafting/ConditionalRecipe$Serializer    m_8005_   (Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/network/FriendlyByteBuf;)Lnet/minecraft/world/item/crafting/Recipe;
net/minecraftforge/common/crafting/ConditionalRecipe$Serializer    m_6178_   (Lnet/minecraft/network/FriendlyByteBuf;Lnet/minecraft/world/item/crafting/Recipe;)V
net/minecraftforge/common/loot/LootTableIdCondition$Builder        m_6409_   ()Lnet/minecraft/world/level/storage/loot/predicates/LootItemCondition;
net/minecraftforge/network/IContainerFactory                      m_39994_  (ILnet/minecraft/world/entity/player/Inventory;)Lnet/minecraft/world/inventory/AbstractContainerMenu;
net/minecraftforge/registries/NamespacedWrapper                   m_203704_ (ILnet/minecraft/resources/ResourceKey;Ljava/lang/Object;Lcom/mojang/serialization/Lifecycle;)Lnet/minecraft/core/Holder$Reference;
```
