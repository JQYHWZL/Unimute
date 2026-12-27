# 全族 API 面扫（1.21.1）：上游 1.21.1 public 面 vs 我们的垫片面（2026-12-28 05:2x 重扫）

逐行数据：`libs/shim-surface/family-sweep-1.21.1.tsv`（53,471 行，其中 `#` 头 21 行）。
**余量逐条理由**：`libs/shim-surface/family-sweep-1.21.1-remaining/*-remaining.tsv`
（`forge` 361 行、`fabricmc` 202 行、`logging` 143 行、`spongepowered` 4 行、`neoforged` 35 行）。
口径与 1.20.1 的 `docs/family-sweep-api.md` 一致：上游 = 1.21.1 对应上游 jar 的
`ACC_PUBLIC` 且非 synthetic/bridge 成员（`<init>` 算，`<clinit>` 不算）；我们 = 当前 `src/main/java`
（除 `net/neoforged/**`）在 1.20.1 加宽视图下的 javac 直编 class（6,479 个源文件 / 10,853 个 class，含
`~/.capy/work/optlibs` 的可选依赖后**全量无排除**编出）；`net/neoforged/**` 走类级源码对照（源集另按 1.21.1 视图 `compileNeoforge1211Java` 编译）。

**本次重扫的时点**：UNIM-458 收口之后（`net/minecraftforge` / `net/fabricmc` / `net/neoforged` /
`org/spongepowered` / `org/apache/logging` 五族逐族清完，`libs/shim-surface/family-sweep-1.21.1-remaining/`
登记逐条理由）。旧版 TSV（`b7ca62b2`）里的 forge 1,369 是 03:56 旧快照的读数（含已补的 233 条 deferred）。

**一句话读数**：`net/fabricmc`（202）、`net/minecraftforge`（286 + 75 类）、`org/spongepowered`（3 + 1 类）、
`org/apache/logging`（0 + 143 类）剩下的**全部**是「不可声明」——1.21.1 独有的 MC 类型、匿名/合成类、
`package-info`、同名同参返回类型冲突、字段名冲突、缺整个外部依赖类型；逐条理由在上表。
`net/neoforged` 类级 0 缺类（1,309 / 1,309 对上，`package-info` 不再当类），1.21.1 注入钩子账本
`libs/neoforge-1211-hook-backlog.tsv` **42 → 35** 条（另 6 条换真实现，1 条是表头数目的订正：实际数据行一直是 41）。
其余族（`cpw/mods`、`com/llamalad7`、`org/apache/maven`、`org/apache/tools`、`net/minecraft/launchwrapper`、
`com/lmax/disruptor`、`javax/jms`、`javax/mail`、`org/apache/commons/csv`）仍是 **0 缺成员**；
`com/electronwill/` 已由 12-28 的 night-config 整族落盘（1,036 成员 0 缺，6 个缺类是匿名/package-info）。

## 每族一行

| 族 | 上游类数 | 上游 public 成员数 | 我们同名类数 | 我们同名类 public 成员数 | 缺成员数 | 多出成员数 | 缺类数 | 我们独有类数 | 上游 jar 缺件 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `net/fabricmc/` | 2147 | 8620 | 2147 | 9326 | **202** | 1476 | 0 | 166 | 0 |
| `net/minecraftforge/` | 1771 | 9740 | 1696 | 10566 | **286** | 2571 | **75** | 260 | 0 |
| `net/neoforged/` | 1309 | —（源码类级） | 1309 | — | 0 类 | — | 0 | 17 | 0（无 jar，源码对照） |
| `org/spongepowered/` | 634 | 3804 | 633 | 3802 | **3** | 80 | 1 | 13 | 0 |
| `cpw/mods/` | 128 | 595 | 128 | 602 | **0** | 62 | 0 | 13 | 0 |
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

与上一版（`b7ca62b2`）的差：forge 1369+187 → 286+75；fabricmc 206 → 202；logging 297+211 → 0+143
（可选依赖补进本地编译后按 2.22.1 口径的真实读数）；`net/neoforged` 类级 1419 → 1309（`package-info` 不再算类）。


## 剩余缺口逐族说明（全是「不可声明」）

逐条见 `libs/shim-surface/family-sweep-1.21.1-remaining/`。理由的判据只有五类：

| 理由 | 判据 | 为什么写不出声明 |
| --- | --- | --- |
| `new-mc-type` | 描述符里有 1.20.1 编译视图不存在的 1.21.1 MC 类型（如 `class_9139` StreamCodec、`class_8779` AdvancementHolder、`class_9129`、`class_8710$class_9154`、`class_8605$class_8606`、`class_9080$class_9081`） | 本仓编译视图是 1.20.1；在 `net/minecraft/` 下自造 MC 类型不是垫片该做的事 |
| `class blocked` | 该类的 super / interface 是 1.21.1 独有 MC 类型（如 `ForgeLayeredDraw extends class_9080`、`ForgePayload implements class_8710`） | 父类型不存在，类本身无法声明 |
| `anonymous/synthetic` | 上游类名是 `$1`/`$1LazyInit` 这类匿名/合成名 | Java 源里写不出第二个同名同形声明 |
| `return-type-conflict` / `field name conflict` | 同名同参（或同名字段）在 1.20.1 面里已有、返回类型/字段类型与 1.21.1 漂移，且无协变关系 | Java 源不允许同签名两条并存；改旧签名会砸 1.20.1 面 |
| `dangling-ref` / `unresolvable type` | 签名引用的外部类型不在编译视图里（`org.jetbrains.java.decompiler.**` Fernflower、`org.apache.commons.lang3.function.TriConsumer`） | 同上，缺类型就声明不出来 |
| `package-info (not a class)` | 上游 `package-info` 被扫表算成一行 | 不是类型（`neoforged-shells.py` / `family-sweep-1211.py` 已不把它当类） |

### 逐族

- **`net/minecraftforge/`：缺成员 286 / 缺类 75（`forge-remaining.tsv` 361 行）**
  140 条 class blocked、103 条 `new-mc-type`、65 条 anonymous/synthetic（成员）+ 53 条匿名类、
  28+1 条 return-type-conflict、7 条 field name conflict、13 条 package-info、0 条外部类型不可解析（TriConsumer 随 commons-lang3 3.14 落定）、
  2 条 enum ctor、2 条 enum-final-method、1 条 outer 被阻断。
  本轮清掉 1140−286 = **854** 条成员、187−75 = **110** 个缺类（重扫后 185→75，其中 110 个真缺类新建、
  另有 109 个既有类补成员；含 deferred 子族的 DataGen/fart/securemodules/unsafe/installertools/binarypatcher 等）。
- **`net/fabricmc/`：缺 202 成员，0 缺类（`fabricmc-remaining.tsv` 202 行）**
  180 条 `new-mc-type`、20 条 `return-type-overload-conflict`、2 条 `dangling-ref`
  （mixin 0.8.7 的 `IAdviceProvider`/`IFeatureValidator`，1.20.1 视图里没有）。
  本轮清掉 4 条：`FakePlayer#method_5781` 返回类型协变到 `class_268`、`RegistrySyncManager.DIRECT_PACKET_HANDLER`
  换成子类型、`SystemProperties()` 构造器 public、`MaterialViewImpl.TOTAL_BIT_LENGTH` public。
- **`org/apache/logging/`：缺成员 0 / 缺类 143（`logging-remaining.tsv` 143 行）**
  86 条匿名 `$N`（上游 ACC_SYNTHETIC，0 个 public 成员）+ 57 条 `package-info`，逐条核过。可选依赖
  （`jackson-dataformat-xml` / `jackson-dataformat-yaml` / `kafka-clients` / `jeromq` / `org.osgi.core`，传递
  `snakeyaml` / `stax2-api`）已在 `build.gradle` 的 compileOnly 上，本地把 `~/.capy/work/optlibs/*.jar` 接进编译后
  读数与 2.22.1 口径一致（见 `docs/log4j-shim-surface.md` §7）。
- **`org/spongepowered/`：缺 3 成员 / 1 缺类（`spongepowered-remaining.tsv` 4 行）**
  `RuntimeDecompiler` 的两个 `writeMessage` + `RuntimeDecompiler$1#getBytecode`：签名引用 Fernflower
  （`org.jetbrains.java.decompiler.main.extern.IFernflowerLogger`、`IBytecodeProvider`），已核 1.20.1 编译视图
  与 62 个 jar 里 0 命中；另 1 条是匿名 `$1` 本身。
- **`net/neoforged/`：类级 0 / 0；hook backlog 35（`neoforged-remaining.tsv` 35 行）**
  上游取 `~/.capy/work/neoforge-src/NeoForge-1.21.1/src/main/java`；1.21.1 的 110 个 `package-info.java`
  被 `neoforged-shells.py` 误生成为 `public class package-info`（CI 红因）已删且生成器已跳过 package-info。
  本轮 6 条 hook 换真实现（`DataMapHooks` 三条按原版 `HoneycombItem`/`WeatheringCopper` 回退、
  `CommonHooks.resolveLookup` + `ClientHooks.resolveLookup`、`ClientHooks.isBlockEntityRendererVisible`
  经 `IBlockEntityRendererExtension` 取渲染包围盒、`MonsterRoomHooks.getRandomMonsterRoomMob` 走原版
  `WeightedRandom`），剩 35 条保持 `SHIM_MEMBER_UNIMPLEMENTED`（subsystem-state 30 / event-dispatch 4 / event-types 1），
  逐条 blocker 见 `neoforge-remaining.tsv`。
- **`com/electronwill/`**：12-28 另一线程按上游 night-config core/toml 3.6.4 源码整族落盘（146 个同名类 / 1,036 成员），
  本表重扫后缺成员 0、缺类 6（匿名/package-info）；parent-jar 那条旧说明作废。

- 其余「缺类 1~27」均为 `package-info` / javac 合成匿名类（`$N`）或无公开成员的 package-private 内部类，不可声明。


## 1.20.1 ↔ 1.21.1 签名漂移（保留 1.20.1 侧，1.21.1 侧留待办）

同一棵源码树（`main` / 1.20.1 视图）里，同一个 Java 类的同名同参只能有一个返回类型/字段类型。
下面这些是 **1.20.1 面与 1.21.1 上游的真漂移**，本轮按主导者裁定**保留 1.20.1 侧**，1.21.1 侧进待办
（要补就得让 1.21.1 线拥有自己的类版本，见下）。

**forge 返回类型冲突 25 条**（`forge-remaining.tsv` 里 `return-type-conflict / existing same-params member`）：

| 类.成员 | 1.20.1 侧（保留） | 1.21.1 侧（待办） |
| --- | --- | --- |
| `common/loot/IGlobalLootModifier.codec()` 等 12 个 | `Codec<? extends …>` | `MapCodec` |
| `client/event/RenderLevelStageEvent.getPoseStack()` | `class_4587` | `org.joml.Matrix4f` |
| `common/extensions/IForgeBlock.getBeaconColorMultiplier(...)` / `IForgeBlockState` 同名 | `float[]` | `int` |
| `event/AnvilUpdateEvent.getCost()` | `int` | `long` |
| `fml/loading/targets/*LaunchHandler.getMinecraftPaths()`（5 个类） | `CommonLaunchHandler.LocatedPaths` | `List` |
| `network/ServerStatusPing$ChannelData.version()` | `int` | `int`（描述符漂移在 `version()` 的上游签名） |
| `registries/DeferredRegister.makeRegistry(Supplier)` | `Supplier<IForgeRegistry<T>>` | `DeferredRegistry.RegistryHolder` |
| `registries/holdersets/*.codec(...)`（5 个类） | `Codec<? extends ICustomHolderSet<T>>` | `MapCodec` |

**forge 字段名冲突 7 条**：`registries/ForgeRegistries` 的 `BIOME_MODIFIER_SERIALIZERS`、`DISPLAY_CONTEXTS`、
`ENTITY_DATA_SERIALIZERS`、`FLUID_TYPES`、`GLOBAL_LOOT_MODIFIER_SERIALIZERS`、`HOLDER_SET_TYPES`、
`STRUCTURE_MODIFIER_SERIALIZERS`：1.20.1 侧 `Supplier<IForgeRegistry<Object>>`，1.21.1 侧
`DeferredRegister.RegistryHolder`。

**fabric 返回类型冲突 20 条**：`ClientPlayNetworking`/`ServerPlayNetworking` 的
`unregisterGlobalReceiver`/`unregisterReceiver`（1.20.1 `boolean` vs 1.21.1 handler，4 条）、
`LootPoolAccessor`/`LootTableAccessor` 的 `fabric_get*`（6 条）、`FabricParticleTypes$2/$3.method_29138`（2 条）、
其余 `rewriteAsId`、`consumeConditions`、`DynamicRegistriesImpl.register`、`ColumnFileReader.mark/reset`、
`FabricLoaderImpl.getModCandidate`、`AbstractBlockSettingsAccessor.getOffsetter`、
`CommonInjectionAnnotationVisitor$InjectMethodMappable.result` 各 1 条。

**待办（1.21.1 侧）**：1.21.1 线要拿到这些成员，需要让 1.21.1 线拥有独立于 1.20.1 的类版本
（源集分线 + 每类一行一份的 overlay，或按线拆 `src/shim-1211/java`）。
本轮试过把 `@base` 前缀直接拿 1.21.1 视图编：1,320 个文件里 110+ 个因 1.20.1 独有 MC 类型/嵌套类差异编不过
（`class_1319`、`class_2395`、`class_5337`、`class_1124$class_1125`、`class_846.class_851.class_4578.class_7435` 等），
不是「加个源集」就能成立——需要先决定 overlay 策略。

## 上游来源 jar（sha256 前 12 位；全量 sha 见 TSV）

| 族 | 上游 jar（1.21.1 对应版本） |
| --- | --- |
| `net/fabricmc/` | `net.fabricmc:fabric-loader:0.20.1` (d0c5a082e074)、`net.fabricmc:fabric-api:0.102.0+1.21.1` (fd021e3ea8d0) |
| `net/minecraftforge/` | 26 只 1.21.1-52.1.20 族 jar（forge universal/shim、fmlcore、fmlloader、fmlearlydisplay、javafmllanguage、lowcodelanguage、mclanguage、accesstransformers 8.2.2、eventbus 6.2.33、forgespi 7.1.5、coremods 5.2.6、coremods-api 5.3.1、securemodules 2.2.24、unsafe 0.9.2、bootstrap / bootstrap-api 2.1.8、mergetool-api 1.0、JarJar* 0.3.26、ForgeAutoRenamingTool 1.0.6、binarypatcher 1.2.0、installertools 1.4.3、srgutils 0.5.10） |
| `net/neoforged/` | 无 1.21.1 jar（`maven.neoforged.net` 连不上）；按上游源码树 `NeoForge-1.21.1/src/main/java` 做类级对照 |
| `org/spongepowered/` | `org.spongepowered:mixin:0.8.7` (87aaa7ee0804) |
| `cpw/mods/` | `net.minecraftforge:modlauncher:10.2.4` (fd5b1bec9c17)、bootstrap 2.1.8、bootstrap-api 2.1.8、securemodules 2.2.24 |
| `org/apache/logging/` | `log4j-api:2.22.1` (5d7beae7ff15)、`log4j-core:2.22.1` (46dccecac556)、`log4j-slf4j2-impl:2.22.1` (1920cd69d868) |
| `com/llamalad7/` | `io.github.llamalad7:mixinextras-forge:0.5.4`、`mixinextras-common:0.4.1` (6a2c6f39f285) |
| 其余 7 族 | 与 1.20.1 扫面同一组版本无关 pin（maven-artifact 3.8.5、ant 1.10.13、night-config 3.6.4、launchwrapper 1.12、disruptor 3.4.4、geronimo-jms 1.1.1、javax.mail-api 1.6.2、commons-csv 1.10.0） |

## 口径细节

1. **1.21.1 的命名空间投影**：Forge 52.1.20 的 jar 成员名已是 mojmap（非 SRG），只做类名 + 描述符类型投影：
   `libs/version-tables/1.21.1/maps/official-mojmap-intermediary-33d365d0.tiny` 的 mojmap→intermediary；
   fabric-api / fabric-loader 的上游 jar 本身即 intermediary 名（fabric-api 会展开嵌套 jar）。
2. **我方侧编译**：`~/.capy/work/family-sweep-1211/ours-final`（1.20.1 加宽视图首位的 classpath + `~/.capy/work/optlibs`
   的 7 个可选依赖 jar，6,479 个源文件一次编过、0 排除）。`net/neoforged/**` 用 `scripts/build-1211-view.sh` 生成的
   1.21.1 视图另编（885 文件 rc=0）。
3. **`extra` 不代表缺陷**：`com/llamalad7/` 的 3369 条 extra 是因为我们的 mixinextras 垫片带入了完整 sugar 实现面。
4. **`package-info` 不算类**：`family-sweep-1211.py` 的源码类集与 `neoforged-shells.py` 都跳过 `package-info.java`。

## 复算命令

```bash
cd <repo>
bash scripts/build-1211-view.sh                                  # 生成 build/mc-views/minecraft-1.21.1-intermediary.jar
# 我方侧：对 src/main/java（排除 net/neoforged/** 与 NeoForgeEventBus.java）在 1.20.1 加宽视图下 javac 直编
#   视图：~/.capy/work/family-sweep-1211/compile-view-widened.jar
#   classpath：~/.capy/work/family-sweep-1211/cp1201d.txt + ~/.capy/work/optlibs/*.jar
python tools/shim-surface/family-sweep-1211.py --repo . \
  --classes-from ~/.capy/work/family-sweep-1211/ours-final \
  --out libs/shim-surface/family-sweep-1.21.1.tsv
```

只重算一族：

```bash
python tools/shim-surface/family-sweep-1211.py --repo . \
  --classes-from ~/.capy/work/family-sweep-1211/ours-final \
  --family net/fabricmc/
```
