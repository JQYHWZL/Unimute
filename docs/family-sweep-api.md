# 全族 API 面扫：上游 public 面 vs 我们的垫片面（2026-12-26）

逐行数据：`libs/shim-surface/family-sweep-20261226.tsv`（35539 行 + 表头注释）。
口径：上游 = `D:/Minecraft/meta/libraries` 与 `~/.capy/work` 下 pin 住的上游 jar（sha256 见 TSV 每行
`source_sha256`，缺件见 `# jar_missing` 行）；我们 = 当前 `src/main/java` 的 javac 编译产物
（不跑 gradle、不起 daemon；编译步骤见下方「复算命令」）。

**结论（原始 2026-12-26 快照）：上游有、我们没有的 public 成员一共 13,535 条（含缺类的整类成员）。** 逐族读数见下表；
「缺成员数」= 上游 public 成员在我们同名类里没有同名同描述符的 public 声明 + 我们根本没有的那个类里的全部
public 成员。「多出成员数」= 我们的 public 成员，上游该类的 public 面上没有（同名类里被记成 extra 的
以及我们独有类的全部 public 成员）。

> **2026-12-27 批 D 补齐读数（同一轮、同一份上游 jar 的复算）**：6 族缺成员全部清零（10,557 → **0**）；残余 absent-class 32 个（ant 27 个匿名 `$1`/package-info + disruptor 1 + mail 1 + csv 1，均无公开成员，`package-info` 源文件在而 javac 不产 class）。复算方式：javac 编 6 族子集叠加到 2026-12-27 基线 classes 后跑 `family-sweep.py --family`。
>
> **2026-12-27 增量更新（仅 6 个缺上游 jar 的族）**：下表中 `org/apache/tools/`、`net/minecraft/launchwrapper/`、
> `com/lmax/disruptor/`、`javax/jms/`、`javax/mail/`、`org/apache/commons/csv/` 共 6 行已补齐上游 jar（6 族
> `jars_missing` 均为 `0`、sha256 全部匹配）并重算为真实对照读数，新增量化上游缺口 **10,557** 条（垫片成员本身尚未补写，
> 本项只把「上游对照面缺失」补齐并量化）。其余 9 行保留 2026-12-26 快照值不动（其中 fabric / mixinextras 等线正在其他
> 认领任务推进，且本机缺 `fabric-api:0.92.2+1.20.1` 与 `mixinextras-forge:0.5.4` 两只上游 jar，故未覆写这些行与
> tracked `libs/shim-surface/family-sweep-20261226.tsv`）。因此**按当前表内 15 行显示值直接相加**为
> `13,535 - 0 + 10,557 = 24,092` 条（跨快照参考合计；发布前的一致快照以 CI 全量重跑为准）。

## 每族一行

| 族 | 上游类数 | 上游 public 成员数 | 我们同名类数 | 我们同名类 public 成员数 | 缺成员数 | 多出成员数 | 缺类数 | 我们独有类数 | 上游 jar 缺件 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| `net/fabricmc/` | 1976 | 7520 | 59 | 271 | **7255** | 56 | 1917 | 5 | 0 |
| `net/minecraftforge/` | 1744 | 9554 | 1346 | 7608 | **2383** | 606 | 398 | 48 | 0 |
| `net/neoforged/` | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 无 jar（本机未取到） |
| `org/spongepowered/` | 612 | 3587 | 605 | 3573 | **15** | 97 | 7 | 15 | 0 |
| `cpw/mods/` | 131 | 607 | 131 | 606 | **1** | 0 | 0 | 0 | 0 |
| `org/apache/logging/` | 1416 | 7964 | 1273 | 7972 | **0** | 28 | 143 | 18 | 0 |
| `com/llamalad7/` | 127 | 498 | 0 | 0 | **498** | 0 | 127 | 0 | 0 |
| `org/apache/maven/` | 34 | 352 | 5 | 33 | **319** | 0 | 29 | 0 | 0 |
| `org/apache/tools/` | 1173 | 8815 | 1146 | 8815 | **0** | 22 | 27 | 4 | 0 |
| `com/electronwill/` | 152 | 1036 | 0 | 0 | **1036** | 0 | 152 | 0 | 0 |
| `net/minecraft/launchwrapper/` | 15 | 69 | 15 | 77 | **0** | 8 | 0 | 0 | 0 |
| `com/lmax/disruptor/` | 82 | 383 | 81 | 383 | **0** | 0 | 1 | 0 | 0 |
| `javax/jms/` | 58 | 316 | 58 | 316 | **0** | 0 | 0 | 0 | 0 |
| `javax/mail/` | 140 | 891 | 139 | 891 | **0** | 0 | 1 | 0 | 0 |
| `org/apache/commons/csv/` | 19 | 220 | 18 | 220 | **0** | 0 | 1 | 0 | 0 |

上游类数与 public 成员数「0」且 jar 缺件 / 本机无上游 jar 的行，**不代表上游没有**：那只是这一轮
扫描源里没有对应 jar（`# jar_missing` 行与上面最后一列都写了原因）。

> **2026-12-28 更新（`org/apache/logging/` 对照面切到 2.22.1）**：日志源在 12-28 已按上游 2.22.1 同步，
> 2.19.0 的对照面会把 2.22.1 新增的 9 条成员误报为缺件（`DefaultLogBuilder` 两个构造 + `reset(Level)`、
> `Log4jEventBuilder` 构造、`Log4jLogger atDebug/atError/atInfo/atTrace/atWarn`）。本轮把
> `tools/shim-surface/family-sweep.py` 的 logging 族（`FAMILY_JARS` / `EXTRA_JARS`）与
> `tools/shim-surface/upstream-src.manifest` 一并切到 2.22.1（`log4j-api-2.22.1` 207 类、
> `log4j-core-2.22.1` 1211 类、`log4j-slf4j2-impl-2.22.1` 12 类），并按 2.22.1 口径复算：
> 缺成员 **0**、多出 28、缺类 143（全部是 `package-info` 与匿名 `$N`，无公开成员）、我们独有 18。
> 该行的上述数值为 2.22.1 复算值；其它族仍为 2026-12-26 快照。

## deferred：非运行期 API（2026-12-27 主导者裁定）

下列 `net/minecraftforge/` 子族属于**开发期/安装期/启动窗口工具链**，宿主运行期不跑（不跑 DataGen、
不做安装期重命名/合 jar、不画启动早期窗口），本轮**不做实现**，记 `deferred`，**不计入「已补」读数**。
原始 TSV 里它们仍是 `missing`（2026-12-26 快照未改），下表给出各自条数，读「剩余」时要先扣掉下表的 **1,231** 条（原 1,163 + 追加 65 + ForgeLoadingOverlay 3）：

| deferred 子族 | 缺成员数（2026-12-26 快照） | 为什么 deferred |
| --- | ---: | --- |
| `net/minecraftforge/client/model/generators/` | 233 | DataGen（`BlockStateProvider`/`ModelProvider` 等）：由 `DataGenerator --datagen` + `PackOutput` 驱动，宿主不跑 DataGen |
| `net/minecraftforge/srgutils/` | 179 | SRG/mapping 读写工具（安装期/构建期） |
| `net/minecraftforge/fart/` | 228 | FML Auto-Renaming Tool（安装期重命名器） |
| `net/minecraftforge/installertools/` | 182 | Forge 安装期工具（下载/合并/版本 json） |
| `net/minecraftforge/jarjar/` | 204 | Jar-in-Jar 安装期/打包期工具 |
| `net/minecraftforge/fml/earlydisplay/` | 131 | 启动早期窗口（OpenGL 显示层），宿主不使用 |
| `net/minecraftforge/binarypatcher/` | 37 | Forge 安装期的二进制补丁工具（Patch/Generator/Patcher/ConsoleTool），宿主运行期不跑 |
| `net/minecraftforge/coremod/`（不含 `coremod/api/`，ASMAPI 106 条已实现） | 28 | CoreMod JS 引擎：需要 Nashorn/GraalJS 沙箱 + CoreModEngine，JDK 21 无 Nashorn；1.20.1 模组注入走 Mixin（L4），不做 |
| `net/minecraftforge/client/loading/ForgeLoadingOverlay` | 3 | 签名里带 `net.minecraftforge.fml.earlydisplay.DisplayWindow`（已 deferred，仓里没有该类），连签名都无法声明 |
| **合计** | **1,231** | |

> 2026-12-27 追加裁定：`binarypatcher` 与 `coremod` 余下 28 条同样单列 deferred，不计入「已补」；`coremod/api/`（ASMAPI 及 4 个嵌套枚举）已实现，仍算已补。「剩余」要先扣掉这 **1,228** 条。
>
> **2026-12-27 实现进度（deferred 清账）**：本轮把 4 个子族按上游 sources jar 逐类真实现（不是空壳；上游源码移植后在本仓编译视图下编译通过），并从 deferred 里划掉：
>
> | 子族 | 原缺成员数 | 现状 | 实现依据 |
> | --- | ---: | --- | --- |
> | `net/minecraftforge/srgutils/` | 179 | **已实现**（记入已补，复算余 1 条 `MappingFile$Cls#getMethod` 返回类型已修，下一次复算归零） | `srgutils:0.5.6` sources jar，`MappingFile`/`NamedMappingFile`/`InternalUtils`/`MinecraftVersion` 全部移植 |
> | `net/minecraftforge/jarjar/` | 204 | **已实现**（记入已补） | `JarJar{Metadata,Selector,FileSystems}:0.3.19` sources jar（`Metadata` 编解码、`JarSelector` 版本选择、NIO pathfs/layzip 全部移植） |
> | `net/minecraftforge/fart/` | 228 | **已实现**（记入已补） | `ForgeAutoRenamingTool:0.1.22` sources jar（`Renamer`/`Inheritance`/`SourceFixer`/`IdentifierFixer`/`SignatureStripper` 等全部移植） |
> | `net/minecraftforge/installertools/` | 182 | **已实现**（记入已补） | `installertools:1.4.1` sources jar（`SrgMcpRenamer` 的 fastcsv 依赖改为本仓自带 RFC4180 解析，其余逐类移植） |
> | **已清合计** | **793** | **已入已补** | |
>
> **剩余 deferred = 432 条**（4 组已实现 → 1,231 − 793 − 6：earlydisplay 的 `ColourScheme` 枚举/record 已按上游补成完整枚举，137 → 131）：
>
> | 剩余 deferred 子族 | 条数 | 卡在哪 |
> | --- | ---: | --- |
> | `net/minecraftforge/client/model/generators/` | 233 | 上游 `forge-1.20.1-47.4.28-sources.jar` 是 mojmap 名，本仓编译视图是 intermediary，需整批把 MC 类型/成员投影到 intermediary 才能落盘（尚未投影）；DataGen 宿主运行期不跑 |
> | `net/minecraftforge/fml/earlydisplay/` | 131 | 需要 LWJGL 3.3.1（glfw/opengl/stb/tinyfd）在编译期 classpath；`build.gradle` 是冻结文件（`contracts/frozen-files.json` 登记），本线程不得改；需由主加 `compileOnly` lwjgl 坐标后落盘（上游 `fmlearlydisplay-1.20.1-47.4.28-sources.jar` 已取到，逐类移植已就绪） |
> | `net/minecraftforge/binarypatcher/` | 37 | 需要 `lzma-java`、`com.nothome:delta`、`commons-io`、jopt-simple 5（含 `joptsimple.internal.Strings`）进编译期 classpath；同属冻结的 `build.gradle` |
> | `net/minecraftforge/coremod/`（不含 `coremod/api/`） | 28 | `CoreModEngine` 依赖 `org.openjdk.nashorn.api.scripting.*`；同属冻结的 `build.gradle`，且 JDK 21 无内置 Nashorn |
> | `net/minecraftforge/client/loading/ForgeLoadingOverlay` | 3 | 签名里带 `DisplayWindow`（earlydisplay 未落地） |
> | **剩余合计** | **432** | |

## 上游来源 jar（sha256 前 12 位；全量 sha 见 TSV）

| 族 | 上游 jar |
| --- | --- |
| `net/fabricmc/` | `net.fabricmc:fabric-api:0.92.2+1.20.1` (4500f844c455)、`net.fabricmc:fabric-loader:0.15.11` (f58fca271b5b) |
| `net/minecraftforge/` | 20 只 forge 47.4.28 族 jar：forge universal 9a6e4341cb5f、eventbus 6.2.33 c9c9aab0979e、fmlcore/fmlloader/fmlearlydisplay/javafmllanguage/lowcodelanguage/mclanguage 47.4.28、accesstransformers 8.0.4、forgespi 7.0.1、coremods 5.2.4、unsafe 0.2.0、mergetool 1.1.5:api、JarJar{Selector,Metadata,FileSystems} 0.3.19、binarypatcher 1.1.1、installertools 1.4.1、jarsplitter 1.1.4、ForgeAutoRenamingTool 0.1.22:all |
| `org/spongepowered/` | `org.spongepowered:mixin:0.8.5` (ca15a907e4d1) |
| `cpw/mods/` | modlauncher 10.0.9 (a9b3dcde1434)、securejarhandler 2.1.10 (7ec9207f47bc)、bootstraplauncher 1.1.2 (853b61fd165c) |
| `org/apache/logging/` | log4j-api 2.22.1 (5d7beae7ff15)、log4j-core 2.22.1 (46dccecac556)、log4j-slf4j2-impl 2.22.1 (1920cd69d868) |
| `com/llamalad7/` | `io.github.llamalad7:mixinextras-forge:0.5.4` (7922899a121a)、`mixinextras-common:0.4.1` (6a2c6f39f285) |
| `org/apache/maven/` | maven-artifact 3.8.5 (91172bc294d6) |
| `com/electronwill/` | night-config core 3.6.4 (1bc71c67b54b)、toml 3.6.4 (3cb3d0ef3352) |
| `org/apache/tools/` | `org.apache.ant:ant:1.10.13` (befbfc79e744，Maven Central，原共享清单已钉坐标) |
| `net/minecraft/launchwrapper/` | `net.minecraft:launchwrapper:1.12` (57f402b626d1，Mojang 官方 CDN `https://libraries.minecraft.net`；Forge maven 该路径 404) |
| `com/lmax/disruptor/` | `com.lmax:disruptor:3.4.4` (1524ed31f13b，版本取自本仓 log4j 2.19.0 POM `<disruptorVersion>3.4.4</disruptorVersion>`) |
| `javax/jms/` | `org.apache.geronimo.specs:geronimo-jms_1.1_spec:1.1.1` (18d9ff7b9066，纯 `javax.jms` 接口的 JMS 1.1 规范包，58 类全在 `javax/jms/` 前缀下) |
| `javax/mail/` | `javax.mail:javax.mail-api:1.6.2` (17489addfc8d，纯 API 包，`javax/mail/` 下 140 类与实现包 `com.sun.mail:javax.mail:1.6.2` 成员差集为 0) |
| `org/apache/commons/csv/` | `org.apache.commons:commons-csv:1.10.0` (2d06e6a07a63，Java 8 兼容线稳定版，19 类无多版本字节码) |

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

**先把上游 jar 拉齐到默认查找目录（含上方 6 个补齐族）**：

```bash
python3 tools/shim-gen/fetch_upstreams.py
```

该命令读取共享清单与 `tools/shim-gen/upstream-extras.manifest`（第 4 列为 `cdn` 时按第 5 列直链 URL 下载），
默认落盘到 `~/.capy/work/shim-libs` 并逐个校验 sha256；`family-sweep.py` 的 `resolve_jar` 已把
`~/.capy/work/shim-libs` 与仓库内 `upstream-src` 纳入兜底候选（放在原有候选之后，不抢占已存在的 libraries / aw-verify jar）。
注：同目录下的 `fetch-upstream.py`（连字符版）不拼含 `:classifier` 坐标的分类器文件名，批量拉全量请优先用 `fetch_upstreams.py`（下划线版）；
单拉 launchwrapper 等特定坐标可用 `fetch-upstream.py --root ~/.capy/work/shim-libs --only net.minecraft:launchwrapper:1.12`。

**只重算数（已编译好 classes 时）**：

```bash
python tools/shim-surface/family-sweep.py --repo . --classes-from <compiled main classes> \
  --libraries D:/Minecraft/meta/libraries --family net/fabricmc/
```

这条会打印该族一行汇总（与本表同一组列），且与 `--out` 写出的 TSV 行数一致。

## 已知边界

- **上游 jar 已补齐的 6 族（ant / launchwrapper / disruptor / javax.jms / javax.mail / commons-csv）**：
  上游坐标已写入 `tools/shim-surface/family-sweep.py` 的 `FAMILY_JARS` 与 `EXTRA_JARS`，并追加进
  `tools/shim-gen/upstream-extras.manifest` 供 `shim_gen` 直接读取上游类字节。6 族 `jars_missing=0`，上游面已真实量化。
  注意：补齐上游 jar 后暴露出的垫片成员缺口（合计 10,557 条，含 javac 给空壳类自动补的 `public <init>` 在上游无 public 无参构造器时
  计为 `extra` 的 4 条：`mail` 2 条、`csv` 2 条）是**真实未补的成员债**，不在本轮代写垫片实现。
  另注：`src/main/java/org/apache/tools/ant/Project.java` 的类注释写对标 `ant 1.10.15`，但共享清单与本轮任务钉的是 `ant:1.10.13`；
  本项按钉版清单用 1.10.13 对照（1.10.15 比 1.10.13 略有增量，后续若要追 1.10.15 属独立坐标升版决定）。
- **net/neoforged**：两处根都没有任何 neoforge jar（`D:/Minecraft/meta/libraries` 下没有
  `net/neoforged` 目录），该族数字全 0 是「未取到上游」，不是「上游没有」。
- **com/llamalad7**：上游包实际是 `com.llamalad7.mixinextras`（maven 坐标 `io.github.llamalad7`），
  2026-12-26 快照里 127 个类 / 498 条 public 成员，我们一个类都没有（`absent-class` 127 条）。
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
