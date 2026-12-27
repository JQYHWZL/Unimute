# 全族 API 面扫（1.21.1）：上游 1.21.1 public 面 vs 我们的垫片面（2026-12-28 重扫）

逐行数据：`libs/shim-surface/family-sweep-1.21.1.tsv`（2,988 行，其中 `#` 头 22 行）。
口径与 1.20.1 的 `docs/family-sweep-api.md` 一致：上游 = 1.21.1 对应上游 jar 的
`ACC_PUBLIC` 且非 synthetic/bridge 成员（`<init>` 算，`<clinit>` 不算）；我们 = 当前 `src/main/java`
（除 `net/neoforged/**`）在 1.20.1 加宽视图下的 javac 直编 class（10,671 个 class），
`net/neoforged/**` 走类级源码对照（见下）。

**本次重扫的时点**：`main@95e6a6845` 之后（六族 1.21.1 补齐已合入），我方侧不再是 15:05 的
`classes-check` 旧快照；旧版把已在仓里的 FabricKeyBinding 等记成 absent-class，已修正。

**一句话读数**：`com/llamalad7/`、`org/apache/maven/`、`cpw/mods/`、`net/minecraft/launchwrapper/`、
`com/lmax/disruptor/`、`javax/jms/`、`javax/mail/`、`org/apache/commons/csv/`、`org/apache/tools/` 为 **0 缺成员**；
`net/neoforged/` 类级缺类 **0**（1,419/1,419 对上）；其余缺口集中在
`net/fabricmc/`（206）、`org/apache/logging/`（297，其中多数因本地缺 optional compileOnly 依赖未编入）、
`net/minecraftforge/`（1369 + deferred 子族）。

## 每族一行

| 族 | 上游类数 | 上游 public 成员数 | 我们同名类数 | 我们同名类 public 成员数 | 缺成员数 | 多出成员数 | 缺类数 | 我们独有类数 | 上游 jar 缺件 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `net/fabricmc/` | 2147 | 8620 | 2147 | 9324 | **206** | 1478 | 0 | 166 | 0 |
| `net/minecraftforge/` | 1771 | 9740 | 1584 | 9444 | **1369** | 2523 | 187 | 258 | 0 |
| `net/neoforged/` | 1419 | —（源码类级） | 1419 | — | 0 类 | — | 0 | 17 | 0（无 jar，源码对照） |
| `org/spongepowered/` | 634 | 3804 | 633 | 3802 | **3** | 80 | 1 | 13 | 0 |
| `cpw/mods/` | 128 | 595 | 128 | 602 | **0** | 62 | 0 | 13 | 0 |
| `org/apache/logging/` | 1416 | 7964 | 1205 | 7675 | **297** | 28 | 211 | 18 | 0 |
| `com/llamalad7/` | 127 | 498 | 125 | 1192 | **0** | 3369 | 2 | 328 | 0 |
| `org/apache/maven/` | 34 | 352 | 33 | 352 | **0** | 0 | 1 | 0 | 0 |
| `org/apache/tools/` | 1173 | 8815 | 1146 | 8815 | **0** | 22 | 27 | 4 | 0 |
| `com/electronwill/` | 152 | 1036 | 0 | 0 | **1036** | 0 | 152 | 0 | 0 |
| `net/minecraft/launchwrapper/` | 15 | 69 | 15 | 77 | **0** | 8 | 0 | 0 | 0 |
| `com/lmax/disruptor/` | 82 | 383 | 81 | 383 | **0** | 0 | 1 | 0 | 0 |
| `javax/jms/` | 58 | 316 | 58 | 316 | **0** | 0 | 0 | 0 | 0 |
| `javax/mail/` | 140 | 891 | 139 | 891 | **0** | 0 | 1 | 0 | 0 |
| `org/apache/commons/csv/` | 19 | 220 | 18 | 220 | **0** | 0 | 1 | 0 | 0 |

### 剩余缺口逐族说明

- **`net/fabricmc/`（缺 206 成员，0 缺类）**：180 条 `new-mc-type`（1.21.1 新增/改名 MC 类型，1.20.1 视图不存在）、
  20 条 `return-type-overload-conflict`、2 条 `return-type-override-conflict`、2 条 `field-name-conflict`、
  2 条 `dangling-ref`（依赖 mixin 0.8.7 类型）。逐条在 `~/.capy/work/family-sweep-1211/fabricmc/remaining.tsv`。
- **`net/minecraftforge/`（缺 1369 成员 / 187 缺类）**：含 1.20.1 文档已 deferred 的 DataGen / srgutils / fart /
  installertools / earlydisplay / jarjar / binarypatcher / coremod 非 api 等子族；非 deferred 剩余原因分类见
  `tools/shim-gen/1211/forge_1211_gen.py` 的 plan 报告（1.21.1 新 MC 类型 80、匿名/合成类 80、签名漂移 324、
  级联不可声明 144、父类不可解析 16 等）。
- **`org/apache/logging/`（缺 297 成员 / 211 缺类，本地复算值）**：该族 19 个文件依赖本地没有的 optional
  compileOnly 依赖（OSGi / Kafka / ZeroMQ / Jackson XML/YAML），本次直编把它们及其依赖方排除（共 40 个文件未进本地
  class 集）；子线程用其自备 classpath 复算的真实读数是 **缺成员 18 / 缺类 151**（18 条全是缺 optional 依赖、
  另有 86 匿名 `$N` + 57 `package-info`）。CI 具备完整依赖后会回到该值。
- **`org/spongepowered/`（缺 3 成员 / 1 缺类）**：`RuntimeDecompiler` 的 2 个 `writeMessage` + 匿名 `$1`，
  依赖 1.20.1 视图里没有的 Fernflower 类型。
- **`net/neoforged/`**：无可用 1.21.1 NeoForge jar（`maven.neoforged.net` 不可达），上游取
  `~/.capy/work/neoforge-src/NeoForge-1.21.1/src/main/java` 源码类集；类级 1,419 全对上，成员级不进本表。
  1.21.1 注入钩子账本：`libs/neoforge-1211-hook-backlog.tsv` 现存 **42** 条（`SHIM_MEMBER_UNIMPLEMENTED`）。
- **`com/electronwill/`**：本表（12-28 重扫快照）时 night-config 仍由真 jar 随包提供。12-28 稍后已按上游
  core/toml 3.6.4 源码整族落 `src/main/java/com/electronwill/nightconfig/**`（146 类 / 1,036 成员），
  1.20.1 口径缺成员已归零（见 `docs/family-sweep-api.md`）；本 1.21.1 表未重扫。
- 其余「缺类 1~27」均为 `package-info` / javac 合成匿名类（`$N`）或无公开成员的 package-private 内部类，不可声明。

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
2. **我方侧编译**：`~/.capy/work/family-sweep-1211/ours`（1.20.1 加宽视图首位的 classpath + 本地可用 compileOnly 依赖；
   直编迭代排除 40 个依赖本地缺失 optional 依赖的文件）。
3. **`extra` 不代表缺陷**：`com/llamalad7/` 的 3369 条 extra 是因为我们的 mixinextras 垫片带入了完整 sugar 实现面。

## 复算命令

```bash
cd <repo>
bash scripts/build-1211-view.sh                                  # 生成 build/mc-views/minecraft-1.21.1-intermediary.jar
# 我方侧：对 src/main/java（排除 net/neoforged/** 与 NeoForgeEventBus.java）在 1.20.1 加宽视图下 javac 直编
python tools/shim-surface/family-sweep-1211.py --repo . \
  --classes-from ~/.capy/work/family-sweep-1211/ours \
  --out libs/shim-surface/family-sweep-1.21.1.tsv
```

只重算一族：

```bash
python tools/shim-surface/family-sweep-1211.py --repo . \
  --classes-from ~/.capy/work/family-sweep-1211/ours \
  --family net/fabricmc/
```
