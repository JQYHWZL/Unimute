# 全族 API 面扫（1.21.1）：上游 1.21.1 public 面 vs 我们的垫片面（2026-12-27）

逐行数据：`libs/shim-surface/family-sweep-1.21.1.tsv`（51,286 行，其中 `#` 头 20 余行）。
口径与 1.20.1 的 `docs/family-sweep-api.md` 完全一致：
上游 = 1.21.1 对应的上游 jar 的 `ACC_PUBLIC` 且非 synthetic/bridge 成员（`<init>` 算，`<clinit>` 不算）；
我们 = `src/main/java` 的 javac 编译产物（本机不跑 gradle；1.20.1 共享垫片用 1.20.1 加宽视图直编得 7292 个 class，
以及 1.21.1 专属的 `net/neoforged/**`）。

**一句话读数**：1.21.1 上游面里，`org/apache/tools/`、`net/minecraft/launchwrapper/`、`com/lmax/disruptor/`、
`javax/jms/`、`javax/mail/`、`org/apache/commons/csv/` 这 6 个非 MC 族是 **0 缺**；真缺口集中在
`net/fabricmc/`（8,353）、`net/minecraftforge/`（3,966）、`org/apache/logging/`（2,150）三个大族；
`net/neoforged/` 没有可用的 1.21.1 上游 jar（`maven.neoforged.net` 不可达），按上游源码树做**类级**对表：
1,419 个上游类我们提供 517 个、缺 902 个类，成员级缺口不在本表（见文末「已知边界」）。

## 每族一行

| 族 | 上游类数 | 上游 public 成员数 | 我们同名类数 | 我们同名类 public 成员数 | 缺成员数 | 多出成员数 | 缺类数 | 我们独有类数 | 上游 jar 缺件 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| `net/fabricmc/` | 2147 | 8620 | 59 | 271 | **8353** | 54 | 2088 | 5 | 0 |
| `net/minecraftforge/` | 1771 | 9740 | 1185 | 6660 | **3966** | 2003 | 586 | 209 | 0 |
| `net/neoforged/` | 1419 | —（源码类级） | 517 | — | **902 类** | — | 902 | 17 | 0（无 jar，源码对照） |
| `org/spongepowered/` | 634 | 3804 | 603 | 3580 | **264** | 129 | 31 | 17 | 0 |
| `cpw/mods/` | 128 | 595 | 118 | 551 | **52** | 63 | 10 | 13 | 0 |
| `org/apache/logging/` | 1416 | 7964 | 1055 | 6294 | **2150** | 563 | 361 | 24 | 0 |
| `com/llamalad7/` | 127 | 498 | 0 | 0 | **498** | 0 | 127 | 0 | 0 |
| `org/apache/maven/` | 34 | 352 | 5 | 33 | **319** | 0 | 29 | 0 | 0 |
| `org/apache/tools/` | 1173 | 8815 | 1146 | 8815 | **0** | 22 | 27 | 4 | 0 |
| `com/electronwill/` | 152 | 1036 | 0 | 0 | **1036** | 0 | 152 | 0 | 0 |
| `net/minecraft/launchwrapper/` | 15 | 69 | 15 | 77 | **0** | 8 | 0 | 0 | 0 |
| `com/lmax/disruptor/` | 82 | 383 | 81 | 383 | **0** | 0 | 1 | 0 | 0 |
| `javax/jms/` | 58 | 316 | 58 | 316 | **0** | 0 | 0 | 0 | 0 |
| `javax/mail/` | 140 | 891 | 139 | 891 | **0** | 0 | 1 | 0 | 0 |
| `org/apache/commons/csv/` | 19 | 220 | 18 | 220 | **0** | 0 | 1 | 0 | 0 |

`net/neoforged/` 那一行与其他族不同：没有 1.21.1 的 NeoForge jar 可下，上游取
`~/.capy/work/neoforge-src/NeoForge-1.21.1/src/main/java` 的源码类集（956 个源文件、含嵌套类 1,419 个），
我们取 `src/main/java/net/neoforged/**` 的源码类集（534 个类）。它回答的问题是「类级覆盖」，不是成员数；
成员级的 1.21.1 面另由注入点面与 hook 账本衡量：`libs/injection-point-surface/neoforge/1.21.1.tsv` 495 条钩子，
`libs/neoforge-1211-hook-backlog.tsv` 57 条仍为 `SHIM_MEMBER_UNIMPLEMENTED`。

## 上游来源 jar（sha256 前 12 位；全量 sha 见 TSV）

| 族 | 上游 jar（1.21.1 对应版本） |
| --- | --- |
| `net/fabricmc/` | `net.fabricmc:fabric-loader:0.20.1` (d0c5a082e074)、`net.fabricmc:fabric-api:0.102.0+1.21.1` (fd021e3ea8d0) |
| `net/minecraftforge/` | 26 只 1.21.1-52.1.20 族 jar：forge universal (aab896386448) / shim (6a910737e45b)、fmlcore (5d66ad04e28a)、fmlloader (b0dd692fa04c)、fmlearlydisplay (2f7904eda0f1)、javafmllanguage (06b3aaa52701)、lowcodelanguage (495125dffeb1)、mclanguage (c14449cdde13)、accesstransformers 8.2.2 (98fb8323a249)、eventbus 6.2.33 (c9c9aab0979e)、forgespi 7.1.5 (6dc1df5e1847)、coremods 5.2.6 (2fd763b690e7)、coremods-api 5.3.1、securemodules 2.2.24 (40cb1fa55f48)、unsafe 0.9.2 (f5035ab2dd1c)、bootstrap 2.1.8 (6b0641339bc8)、bootstrap-api 2.1.8 (b9b5b5b3b441)、mergetool-api 1.0 (100f0c4d658b)、JarJar{Selector,Metadata,FileSystems} 0.3.26、ForgeAutoRenamingTool 1.0.6 (072368476225)、binarypatcher 1.2.0 (f52c278c1e8e)、installertools 1.4.3 (aa8f649a671c)、srgutils 0.5.10 (46e73138a271) |
| `net/neoforged/` | 无 1.21.1 jar（`maven.neoforged.net` 连不上）；按上游源码树 `NeoForge-1.21.1/src/main/java` 做类级对照 |
| `org/spongepowered/` | `org.spongepowered:mixin:0.8.7` (87aaa7ee0804) |
| `cpw/mods/` | `net.minecraftforge:modlauncher:10.2.4` (fd5b1bec9c17)、bootstrap 2.1.8、bootstrap-api 2.1.8、securemodules 2.2.24（`cpw/mods/**` 类都在这几只里） |
| `org/apache/logging/` | `log4j-api:2.22.1` (5d7beae7ff15)、`log4j-core:2.22.1` (46dccecac556)、`log4j-slf4j2-impl:2.22.1` (1920cd69d868) |
| `com/llamalad7/` | `io.github.llamalad7:mixinextras-forge:0.5.4`、`mixinextras-common:0.4.1` (6a2c6f39f285) |
| 其余 7 族 | 与 1.20.1 扫面同一组版本无关 pin（maven-artifact 3.8.5、ant 1.10.13、night-config 3.6.4、launchwrapper 1.12、disruptor 3.4.4、geronimo-jms 1.1.1、javax.mail-api 1.6.2、commons-csv 1.10.0） |

## 口径细节

1. **1.21.1 的命名空间投影**：Forge 52.1.20 的 jar 成员名已不是 SRG（是 mojmap 成员名），因此只做**类名投影**：
   用 `libs/version-tables/1.21.1/maps/official-mojmap-intermediary-33d365d0.tiny` 把 mojmap 类名（及描述符里的类型）
   投到 1.21.1 intermediary 名，再和我们的类比。1.20.1 那份 `srg-intermediary` 投影在 1.21.1 这里用不上。
2. **`net/minecraftforge/` 的「多出成员」涨到 2003**（1.20.1 是 606）主要是 1.21.1 上游 jar 的 `forge:client` / `forge:shim`
   里 `net/neoforged` 之外还带着被重命名的补丁类；它们只在 forge 前缀里被计为 extra，不代表缺陷。
3. **「缺」不等于「模组坏」**：它列出的是上游 1.21.1 有、我们 1.20.1 线垫片没有的 public 面，是待还的债。
   其中 `net/minecraftforge/` 与 `net/fabricmc/` 的缺口里还混有一部分「1.20.1 intermediary 类名 vs 1.21.1 映射」的版本漂移，
   以及 1.21.1 新增 API（如 `eventbus` 新类型、Fabric API 新模块）——这两类修法不同，后续按族拆。
4. **`net/neoforged/` 的类级读数**：517 个同名类对上，902 个上游类我们缺，17 个我们独有（事件/桥接辅助）。
   我们这一族**成员的实现状态**以 hook 账本为准，不以类级覆盖为准。
5. 1.20.1 文档里的 `deferred` 子族（DataGen、srgutils、fart、installertools、earlydisplay、jarjar 等）在 1.21.1 同样 deferred，
   `net/minecraftforge/` 的缺口数包含它们，读「可补还」时要继续扣。
6. **我们这一侧的编译产出来源**：`~/.capy/work/family-sweep/classes-check`（1.20.1 加宽视图下 `src/main/java` 除
   `net/neoforged/**` 外的 7292 个 class，2026-12-27 15:05 的直编结果）。`net/neoforged/**` 在 1.21.1 视图下直编
   还有 1.21.1 独有的编译问题（本地无 gradle），本轮按源码类集计，成员级不进本表。

## 复算命令

```bash
cd <repo>
bash scripts/build-1211-view.sh                                  # 生成 build/mc-views/minecraft-1.21.1-intermediary.jar
python tools/shim-surface/family-sweep-1211.py --repo . \
  --classes-from ~/.capy/work/family-sweep/classes-check \
  --out libs/shim-surface/family-sweep-1.21.1.tsv
```

只重算一族：

```bash
python tools/shim-surface/family-sweep-1211.py --repo . \
  --classes-from ~/.capy/work/family-sweep/classes-check \
  --family net/minecraftforge/
```

`tools/shim-surface/family-sweep-1211.py` 不做编译，只读 class 与 jar；上游 jar 路径、坐标与 sha256 在 TSV 头部逐条自述。
