# 全族 API 面扫：上游 public 面 vs 我们的垫片面（2026-12-28 快照）

逐行数据：`libs/shim-surface/family-sweep-20261228.tsv`（54,719 行，含表头注释；上一版
`family-sweep-20261226.tsv` 留档不再引用）。口径：上游 = `D:/Minecraft/meta/libraries` 与
`~/.capy/work` 下 pin 住的上游 jar（sha256 见 TSV 每行 `source_sha256`，缺件见 `# jar_missing` 行）；
我们 = 当前 `src/main/java` 的 javac 编译产物（不跑 gradle、不起 daemon；编译步骤见下方「复算命令」）。

**结论（2026-12-28 全量复算）**：上游有、我们缺的 public 成员共 **4** 条：
- `net/fabricmc/` **1**：`EnumRuleType#<init>`（不可声明，见下）
- `org/spongepowered/` **2**：`InjectionNodes.remove/replace` 的 `void` 返回类型（1.20.1 钉的 mixin 0.8.5 形状）
- `cpw/mods/` **1**：`ModuleLayerHandler$LayerInfo.cl()` 返回 `cpw.mods.cl.ModuleClassLoader`（1.20.1 钉的 modlauncher 10.0.9 形状）

`net/minecraftforge/` **0**、`org/apache/logging/` **0**、`com/llamalad7/` **0**、`org/apache/maven/` **0**、
`org/apache/tools/` **0**、`com/lmax/disruptor/` **0**、`javax/jms/` **0**、`javax/mail/` **0**、
`org/apache/commons/csv/` **0**、`net/minecraft/launchwrapper/` **0**、`com/electronwill/` **0**。

上面 3 条 mixin/cpw 是**版本线冲突**（同一二进制名在 mixin 0.8.5 / 0.8.7、modlauncher 10.0.9 / 10.2.4
里描述符不同，Java 源码对一个类只能声明一个返回类型）：`5dce70e5e` 为把 1.21.1 的族表清零，把
`InjectionNodes.remove/replace` 改成 0.8.7 形状（返回 `InjectionNode`）、把 `LayerInfo.cl` 改回 `ClassLoader`；
这会让 1.20.1 扫描钉的 0.8.5 / 10.0.9 形状反过来记 missing。**要 1.20.1 也归零需把这三条改回 0.8.5 形状，
代价是 1.21.1 表多 3 条**（两个目标不能同时满足，需主导者裁定哪条线优先）。

「缺成员数」= 上游 public 成员在我们同名类里没有同名同描述符的 public 声明；我们根本没有的那个类，其全部
public 成员也记 `missing` 并另记一行 `absent-class`。「多出成员数」= 我们的 public 成员，上游该类的 public
面上没有（同名类里被记成 extra 的，以及我们独有类的全部 public 成员）。

> **2026-12-28 更新要点（forge 收尾 + night-config 补齐）**
>
> 1. **之前记的「forge 缺 67」是复算编译不完整造成的假缺口。** `family-sweep.sh` 的 classpath 缺了
>    compileOnly 依赖（`lzma-java:1.3`、`commons-io:2.11.0`、`nashorn-core:15.4`、`lwjgl:3.3.1`、
>    `optlibs/` 的 jackson-dataformat/kafka/jeromq/osgi），binarypatcher / earlydisplay / coremod 这些
>    已实现的 deferred 子族编不出 class，于是整族成员被记成 missing。补上依赖后全树编出 11,861 个
>    class（含 2,313 个 fabric class），`net/minecraftforge/` 缺成员从 67 → 1 → **0**。
> 2. **forge 最后 1 条 `MappingFile$Cls#getMethod` 已修**：按上游 srgutils 0.5.6 源码改成协变返回
>    `MappingFile$Cls$Method`（javac 自动生成 bridge `IMappingFile$IMethod`）；`family-sweep.py` 同步把
>    「我们这边的 public bridge」计为 present（上游侧口径不变，仍只算非 bridge 的声明），该条 1 → 0。
> 3. **fabric 读数从 210 → 40 → 1**（同一口径）。2026-12-28 补清 41 条：
>    - 38 个匿名 `$N` 类的 public 方法面：按上游 1.20.1 字节补了 22 个 `Outer$N.java`（顶层类占同名，
>      与 1.21.1 线那批 `$N` 同做法），并给已有 1.21.1 形状的 `ModPrioSorter$1` 加上 1.20.1 的
>      `compare(ModCandidate,ModCandidate)` 重载；
>    - `RegistrySyncManager.DIRECT_PACKET_HANDLER` 字段声明类型从 `DirectRegistryPacketHandler`
>      改成上游 1.20.1 的 `RegistryPacketHandler`（更宽的父类型，1.21.1 的 Direct 子类是它的子类）；
>    - 余下 1 条 `EnumRuleType#<init>` 的参数类型 `class_1928$class_5199` 为 package-private，
>      跨包 Java 源码无法引用，登记为 `blocked-constructor / not-a-gap`，不可声明。
> 4. **forge 2 条（`ModInfo$ModVersion`、`ArgumentList$EntryValue` 构造器缺 synthetic outer 参数）已清**：
>    去掉 `static` 改成非静态内部类，javac 自动生成带外层 `ModInfo` / `ArgumentList` 参数的构造器描述符，
>    与上游 1.20.1 字节一致（2 → **0**）。
> 5. **logging 维持 0**（2.22.1 对照面）；日志源与对照面均为 2.22.1。
> 6. **`com/electronwill/` 1,036 → 0**：night-config core/toml 3.6.4 按上游 sources jar 整族真实现
>    （113 个源文件落 `src/main/java/com/electronwill/nightconfig/**`，含 `upstream:` 凭据行），
>    146 个同名类 / 1,036 个 public 成员全对上、0 多余；余下 6 条 `absent-class` 是旧版 javac
>    为 enum switch 生成的合成 `$N` 内部类（无公开成员，源码不可声明）。
> 7. **`org/spongepowered/` 46 + `cpw/mods/` 1 → 0**：按 1.20.1 扫描钉的 mixin 0.8.5 /
>    modlauncher 10.0.9 真实签名与语义补齐 47 条缺成员；`ModuleLayerHandler$LayerInfo#cl()` 用
>    record 组件 `ModuleClassLoader` + 接口协变 bridge 同时保留 10.2.4 的 `ClassLoader` 描述符。
>    **版本线冲突**：`InjectionNodes.replace/remove` 在 0.8.5 返回 `void`、在 0.8.7 返回
>    `InjectionNodes$InjectionNode`（JVM 描述符只差返回类型，Java 源码不能同时声明两条），按目标
>    1.20.1 取 0.8.5 的 `void`；1.21.1 对齐线若需同一类同时具备两条描述符，只能构建后 ASM 后处理或分版本垫片 jar。
> 8. **复算脚本修正**（`tools/shim-surface/family-sweep.sh`）：`--classes-from` / `--work` / `--libraries`
>    全走 Windows 路径（MSYS 路径在 Windows Python 下会让 `classes=` 读空、`missing_jars` 误报），
>    并带 compileOnly 依赖与 `SWEEP_EXCLUDE`。

## 每族一行

| 族 | 上游类数 | 上游 public 成员数 | 我们同名类数 | 我们同名类 public 成员数 | 缺成员数 | 多出成员数 | 缺类数 | 我们独有类数 | 上游 jar 缺件 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `net/fabricmc/` | 1976 | 7520 | 1959 | 8357 | **1** | 2415 | 17 | 376 | 0 |
| `net/minecraftforge/` | 1744 | 9554 | 1702 | 10799 | **0** | 2472 | 42 | 254 | 0 |
| `net/neoforged/` | 0 | 0 | 0 | 0 | 0 | 1769 | 0 | 1119 | 无 jar（本机未取到；1.21.1 线另表） |
| `org/spongepowered/` | 612 | 3587 | 611 | 3708 | **2** | 359 | 1 | 43 | 0 |
| `cpw/mods/` | 131 | 607 | 131 | 643 | **1** | 52 | 0 | 11 | 0 |
| `org/apache/logging/` | 1416 | 7964 | 1273 | 7972 | **0** | 28 | 143 | 18 | 0 |
| `com/llamalad7/` | 127 | 498 | 125 | 1192 | **0** | 3369 | 2 | 328 | 0 |
| `org/apache/maven/` | 34 | 352 | 33 | 352 | **0** | 0 | 1 | 0 | 0 |
| `org/apache/tools/` | 1173 | 8815 | 1146 | 8815 | **0** | 22 | 27 | 4 | 0 |
| `com/electronwill/` | 152 | 1036 | 146 | 1036 | **0** | 0 | 6 | 0 | 0 |
| `net/minecraft/launchwrapper/` | 15 | 69 | 15 | 77 | **0** | 8 | 0 | 0 | 0 |
| `com/lmax/disruptor/` | 82 | 383 | 81 | 383 | **0** | 0 | 1 | 0 | 0 |
| `javax/jms/` | 58 | 316 | 58 | 316 | **0** | 0 | 0 | 0 | 0 |
| `javax/mail/` | 140 | 891 | 139 | 891 | **0** | 0 | 1 | 0 | 0 |
| `org/apache/commons/csv/` | 19 | 220 | 18 | 220 | **0** | 0 | 1 | 0 | 0 |

上游类数与 public 成员数「0」且本机无上游 jar 的行（`net/neoforged/`），**不代表上游没有**：那只是这一轮
扫描源里没有对应 jar（1.21.1 线见 `docs/family-sweep-api-1.21.1.md`）。

### 剩余 4 条的归因

- **`net/fabricmc/` 仅剩 1 条**：`EnumRuleType#<init>`
  `(Ljava/util/function/Function;Ljava/util/function/BiConsumer;[Ljava/lang/Enum;Lnet/minecraft/class_1928$class_5199;)V`
  —— 第 4 个参数类型在 1.20.1 intermediary 中是 package-private 接口（`0x600`，`GameRules$VisitorCaller`），
  跨包 Java 源码不能引用该类型，因此无法声明这个构造器；该条已登记在
  `libs/shim-surface/fabricmc-in-registry-classes.tsv` 的 `blocked-constructor / not-a-gap(private-type)`。
  其余 38 个匿名 `$N` 类已按上游 1.20.1 字节用顶层 `Outer$N.java` 补面（22 个新文件，方法体抛
  `SHIM_MEMBER_UNIMPLEMENTED`），`ModPrioSorter$1` 补了 1.20.1 形状的 `compare(ModCandidate,ModCandidate)` 重载，
  `RegistrySyncManager.DIRECT_PACKET_HANDLER` 的声明类型已改回上游 1.20.1 的 `RegistryPacketHandler`。
- **`net/minecraftforge/` 0**：2 条嵌套类构造器（`ModInfo$ModVersion`、`ArgumentList$EntryValue`）去掉 `static`
  成为非静态内部类，javac 自动带出 synthetic outer 参数，描述符与上游一致。
- **`org/spongepowered/` 2、`cpw/mods/` 1**：`5dce70e5e` 把 `InjectionNodes.remove/replace` 改成 0.8.7 形状
  （返回 `InjectionNode`）、`LayerInfo.cl` 改回 `ClassLoader`（为 1.21.1 表清零）；1.20.1 扫描钉的是
  mixin 0.8.5 / modlauncher 10.0.9，于是这三条反向记 missing。`ModuleClassLoader` 是 `ClassLoader` 的子类，
  `LayerInfo.cl` 若改回 `ModuleClassLoader` 可由 javac 生成 `ClassLoader` bridge 同时满足两条描述符
  （但 1.21.1 的 `family-sweep-1211.py` 不计 bridge，所以 1.21.1 表会把它记 missing）；
  `InjectionNodes.remove/replace` 的 `void` vs `InjectionNode` 无法用 bridge 兼顾，只能二选一。
- **`com/electronwill/` 0**：night-config `core` + `toml` 3.6.4 已按上游 sources jar 真实现；6 条
  `absent-class` 是旧版 javac 合成类（`ConfigSpec$1`、`ObjectBinder$1`、`FileWatcher$1`、
  `WriteAsyncFileConfig$1`、`FakeCommentedConfig$1`、`FakeUnmodifiableCommentedConfig$1`），无公开成员。
- **缺类数（absent-class）**：fabric 17、forge 42（27 匿名 `$N` + 13 `package-info` + 2 个无 public 成员的
  package-private 内部类 `ForgeRenderTypes$CustomizableTextureState`、
  `NetworkEvent$PacketDispatcher$NetworkManagerDispatcher`）、logging 143（86 匿名 + 57 `package-info`）、
  com/llamalad7 2、maven 1、tools 27 等，全部是无公开成员的匿名 `$N` / `package-info`。

## deferred：非运行期 API（2026-12-27 主导者裁定，2026-12-28 已清零）

下列 `net/minecraftforge/` 子族曾在 2026-12-26 快照里记为 `deferred`（当时合计 1,231 条缺成员），
2026-12-28 已按上游 sources jar 逐类真实现并全部入「已补」：

| deferred 子族 | 2026-12-26 缺成员数 | 现状 | 实现依据 |
| --- | ---: | --- | --- |
| `net/minecraftforge/client/model/generators/` | 233 | 已实现 | `forge-1.20.1-47.4.28-universal` 投影后反编译（13 个源文件） |
| `net/minecraftforge/fart/` | 228 | 已实现 | `ForgeAutoRenamingTool:0.1.22` sources jar |
| `net/minecraftforge/jarjar/` | 204 | 已实现 | `JarJar{Metadata,Selector,FileSystems}:0.3.19` sources jar |
| `net/minecraftforge/installertools/` | 182 | 已实现 | `installertools:1.4.1` sources jar |
| `net/minecraftforge/srgutils/` | 179 | 已实现 | `srgutils:0.5.6` sources jar（`getMethod` 协变返回已对齐） |
| `net/minecraftforge/fml/earlydisplay/` | 131 | 已实现 | `fmlearlydisplay-1.20.1-47.4.28` sources jar |
| `net/minecraftforge/binarypatcher/` | 37 | 已实现 | `binarypatcher:1.1.1` + 自带 `DeltaSupport` 差分编解码 |
| `net/minecraftforge/coremod/`（不含 `coremod/api/`） | 28 | 已实现 | `coremods:5.2.4` 反编译源移植（Nashorn 走 compileOnly） |
| `net/minecraftforge/client/loading/ForgeLoadingOverlay` | 3 | 已实现 | 依赖 DisplayWindow |
| **合计** | **1,231** | **deferred 剩余 = 0** | |

复算（2026-12-28 全量）：`net/minecraftforge/` missing **0**（datagen / srgutils / earlydisplay /
binarypatcher / coremod / loading 均为 0，其它子族也为 0）。

## 上游来源 jar（sha256 前 12 位；全量 sha 见 TSV）

| 族 | 上游 jar |
| --- | --- |
| `net/fabricmc/` | `net.fabricmc:fabric-api:0.92.2+1.20.1` (4500f844c455)、`net.fabricmc:fabric-loader:0.15.11` (f58fca271b5b) |
| `net/minecraftforge/` | 21 只 forge 47.4.28 族 jar：forge universal 9a6e4341cb5f、eventbus 6.2.33 c9c9aab0979e、fmlcore/fmlloader/fmlearlydisplay/javafmllanguage/lowcodelanguage/mclanguage 47.4.28、accesstransformers 8.0.4、forgespi 7.0.1、coremods 5.2.4、unsafe 0.2.0、mergetool 1.1.5:api、JarJar{Selector,Metadata,FileSystems} 0.3.19、binarypatcher 1.1.1、installertools 1.4.1、jarsplitter 1.1.4、ForgeAutoRenamingTool 0.1.22:all |
| `org/spongepowered/` | `org.spongepowered:mixin:0.8.5` (ca15a907e4d1) |
| `cpw/mods/` | modlauncher 10.0.9 (a9b3dcde1434)、securejarhandler 2.1.10 (7ec9207f47bc)、bootstraplauncher 1.1.2 (853b61fd165c) |
| `org/apache/logging/` | log4j-api 2.22.1 (5d7beae7ff15)、log4j-core 2.22.1 (46dccecac556)、log4j-slf4j2-impl 2.22.1 (1920cd69d868) |
| `com/llamalad7/` | `io.github.llamalad7:mixinextras-forge:0.5.4` (7922899a121a)、`mixinextras-common:0.4.1` (6a2c6f39f285) |
| `org/apache/maven/` | maven-artifact 3.8.5 (91172bc294d6) |
| `com/electronwill/` | night-config core 3.6.4 (1bc71c67b54b)、toml 3.6.4 (3cb3d0ef3352) |
| `org/apache/tools/` | `org.apache.ant:ant:1.10.13` (befbfc79e744，Maven Central，原共享清单已钉坐标) |
| `net/minecraft/launchwrapper/` | `net.minecraft:launchwrapper:1.12` (57f402b626d1，Mojang 官方 CDN `https://libraries.minecraft.net`；Forge maven 该路径 404) |
| `com/lmax/disruptor/` | `com.lmax:disruptor:3.4.4` (1524ed31f13b，版本取自本仓 log4j POM `<disruptorVersion>3.4.4</disruptorVersion>`) |
| `javax/jms/` | `org.apache.geronimo.specs:geronimo-jms_1.1_spec:1.1.1` (18d9ff7b9066，纯 `javax.jms` 接口的 JMS 1.1 规范包，58 类全在 `javax/jms/` 前缀下) |
| `javax/mail/` | `javax.mail:javax.mail-api:1.6.2` (17489addfc8d，纯 API 包，`javax/mail/` 下 140 类与实现包 `com.sun.mail:javax.mail:1.6.2` 成员差集为 0) |
| `org/apache/commons/csv/` | `org.apache.commons:commons-csv:1.10.0` (2d06e6a07a63，Java 8 兼容线稳定版，19 类无多版本字节码) |

## 口径细节

1. **上游 public 成员**：只算 `ACC_PUBLIC` 且非 `synthetic`/`bridge` 的字段与方法；`<init>` 算成员，
   `<clinit>` 不算；嵌套类单独算一个类。
2. **我们这边的 bridge**：`family-sweep.py` 把「我们的 public bridge 方法」（javac 为协变返回自动生成的
   那条）计为 `present`，因为它在字节码里是可调用的真实方法；`extra` 仍只数非 bridge 的声明。
3. **同名类比 member 更严**：上游类不在我们 `src/main/java` 里时，该类的全部 public 成员都记 `missing`，
   并另记一行 `absent-class`。
4. **命名空间**：forge 族上游 jar 的 SRG 成员名与 mojmap 类名按 `libs/maps/` 的
   `mojmap-intermediary-a577a487.tiny` / `srg-intermediary-a11f5271.tiny` 投影到 intermediary，
   与我们的编译产物（intermediary）可比；fabric 族上游本来就在 intermediary；其余族原样比。
   7 条 forge 成员因 SRG 名不在映射快照里未能投影（不计入上游成员数，清单见附录）。
5. **「缺」不等于「模组坏」**：它只是上游有这个 public 面、我们没有，是待还的债（能力缺口）。

## TSV 列

```
family  class  kind  member  descriptor  status  source_jar  source_sha256
```

`status`：`present` / `missing` / `extra` / `absent-class` / `own-class`。
`source_jar` / `source_sha256` 是该类来自哪只上游 jar；`extra`、`own-class` 行没有上游来源，记 `-`。
TSV 头部（`#` 开头）另有 `# jar_missing` 与每族一行汇总（`#` 首选列与上表同数的机器可读形式）。

例如只看 fabric 缺的成员：

```bash
awk -F'\t' '$1=="net/fabricmc/" && $6=="missing"' libs/shim-surface/family-sweep-20261228.tsv
```

## 复算命令

**一条命令（逐族）**：

```bash
cd <repo> && bash tools/shim-surface/family-sweep.sh --family net/fabricmc/
```

**全族重生**（会覆写 `libs/shim-surface/family-sweep-$(date +%Y%m%d).tsv`）：

```bash
cd <repo> && SWEEP_OUTDIR=~/.capy/work/<私有目录> bash tools/shim-surface/family-sweep.sh
```

脚本只做三件可复算的事：`CompileView` 生成加宽编译视图 → `javac` 直编 `src/main/java` →
`family-sweep.py` 扫。**不跑 gradle、不起 daemon**；上游根默认 `D:/Minecraft/meta/libraries`，
可 `UNIMUTE_MC_LIBRARIES=<树根>` 覆盖；`WORK` 默认 `~/.capy/work`（fabric-api/loader jar 与 aw-verify
依赖库从那里找）。复算细节：

- classpath 除热构建 pin 的 jar 外，还带 build.gradle 的 compileOnly 依赖
  （`lzma-java:1.3`、`commons-io:2.11.0`、`nashorn-core:15.4`、`lwjgl*:3.3.1`、`~/.capy/work/optlibs/*.jar`）；
- 1.21.1 线的 `net/neoforged/neoforge/`、`net/neoforged/fml/` 引用 1.21.1 的 MC intermediary 类，
  不在 1.20.1 视图的扫描面里（默认排除，`SWEEP_EXCLUDE` 可覆盖）；其它编译不过的文件会被逐轮移出并打印。
- 编译产物 12,153 个 class（fabric 2,335）；用 `SWEEP_OUTDIR` 指定私有输出目录，避免与别的线程共用 `classes/`。

**先把上游 jar 拉齐到默认查找目录**：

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

- **`com/electronwill/` 已清零**：night-config core+toml 3.6.4 已按上游 sources jar 真实现，
  缺成员 0 / 缺类 6（全是旧版 javac 合成、无公开成员的 `$N`）。
- **`org/spongepowered/` 2 与 `cpw/mods/` 1（版本线冲突）**：`5dce70e5e` 为 1.21.1 表清零把
  `InjectionNodes.remove/replace` 改成 0.8.7 形状、`LayerInfo.cl` 改回 `ClassLoader`；1.20.1 钉的
  0.8.5 / 10.0.9 形状因此记 3 条 missing（见上方「剩余归因」）。
- **`net/fabricmc/` 只剩 1 条不可声明的构造器**：`EnumRuleType#<init>`，参数类型 `class_1928$class_5199`
  为 package-private，Java 源码跨包无法引用；若要连这条也进表为 0，只能改上游/改编译视图，不作为缺口。
- **`net/neoforged/`**：`D:/Minecraft/meta/libraries` 下没有 `net/neoforged` jar，该族数字全 0 是「未取到上游」，
  不是「上游没有」；我们树里的 1.21.1 `net/neoforged/**` 壳不计入 1.20.1 表（`own_classes` 列只统计编进 1.20.1
  扫描面的类）。
- **上游 jar 补齐的 6 族（ant / launchwrapper / disruptor / javax.jms / javax.mail / commons-csv）**：
  上游坐标已写入 `tools/shim-surface/family-sweep.py` 的 `FAMILY_JARS` 与 `EXTRA_JARS`，并追加进
  `tools/shim-gen/upstream-extras.manifest`；6 族 `jars_missing=0`，缺成员已全为 0，
  残余 `absent-class` 全是匿名 `$N` / `package-info`（无公开成员）。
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
