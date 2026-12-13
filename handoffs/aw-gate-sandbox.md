# AW 游戏内闸门：沙箱配方与判据（可重跑的一步）

> 发布闸门：「Access Widener 生效、游戏内不出现 `IllegalAccessError`」必须真起 MC 验，不许用字节证据替代。
> 本页是**可重跑的一步**：命令、语料 sha256、日志路径、绿/红各长什么样。

## 0. 结论状态

- 沙箱已能跑到 `atlas=12`（我们自己的加载器行：`load-order`、`host-index coverage=`、`access-transformers`、`injection applied` 都在）。
  出处：**本机沙箱，无 CI run**，逐条见 §6 表的「读数来源」栏。
- **本页的 AW 证据仍需在「含 AW 的加载器」上跑一次**：旧 CI `loader-dist`（12-12 19:20，`a8fbdaca`）里没有
  `AccessWidenerEngine.class`（只有 `LoadOrder.class`），它那一跑的 `IllegalAccessError=0` **不构成证据**。
  同一判据的实物：`out/run-20261213-034253.log` 整份没有 `access-widener` 行（见 §6 末段的对照）。

## 1. 沙箱布局（一次性准备，全部在 `~/.capy/work/mc-sandbox/aw-gate/` 下）

```
aw-gate/
  meta/                       真目录（不是 junction！boot 找 meta/versions/<v>/<v>.json）
    libraries      -> D:/Minecraft/meta/libraries      （junction，只读）
    assets         -> D:/Minecraft/meta/assets         （junction，只读）
    java_versions  -> D:/Minecraft/meta/java_versions  （junction，只读）
    versions/1.20.1/1.20.1.json   构造的 vanilla 形 profile（见 §2）
    versions/1.20.1/1.20.1.jar    客户端 jar 副本（23 MB，来自 D:/Minecraft/meta/versions/1.20.1-47.4.28/）
    natives/1.20.1/*.dll          100 个，从 D:/Minecraft/meta/libraries/**/*natives-windows*.jar 抽出
  run/                          gameDir（预先存在；mods/ 放参评制品）
  tools/*.jar                   子 JVM classpath：jackson ×3、asm ×4、tiny-remapper、mapping-io、mixin
  out/                          每次启动的日志
```

`D:/Minecraft/profiles/**` 一次都没读；`D:/Minecraft/meta/**` 只读。

## 2. 构造的 vanilla 形 profile（**明确标构造**）

本机没有原版 1.20.1 profile（`meta/versions/` 只有 Forge/NeoForge 系）。做法：取
`D:/Minecraft/meta/versions/1.20.1-47.4.28/1.20.1-47.4.28.json` 副本，改三处：

1. `id = "1.20.1"`，去掉 `inheritsFrom`；
2. `mainClass = "net.minecraft.client.main.Main"`（原版入口；否则 boot 以 `BOOT_LOADER_PROFILE_REFUSED` 拒绝，
   这是**正确行为**——Forge 的 `BootstrapLauncher` 只能当 libraries 数据源）；
3. 剔除 `cpw.mods:` / `net.minecraftforge:` / `net.neoforged:` / `de.oceanlabs.mcp:` / `net.minecraft:forge`
   共 27 条库，留 141 条（168 → 141）。

## 3. 一条命令

```bash
UNIMUTE_MAPPINGS="$PWD/libs/maps/official-mojmap-intermediary-d725f882.tiny" \
bash scripts/sandbox-run.sh \
  --sandbox ~/.capy/work/mc-sandbox/aw-gate \
  --entry-jar <CI 在主头上产的 loader-dist/unimute-loader.jar> \
  --mod-mappings "$PWD/libs/maps/mojmap-intermediary-a577a487.tiny" \
  --timeout 240
```

前提：`run/mods/` 里放参评制品（本闸门用 `krypton-0.2.3.jar`，
sha256 `c23b2b4a37bdf8ff3aee8e1a8967f4ee…`，7 条 AW 条目）。

## 4. 绿 / 红各长什么样

| 项 | 绿 | 红 |
| --- | --- | --- |
| AW 生效 | 日志里 `access-widener declared=N applied=M …`（**N>0 且 M>0**） | 没有这一行（= AW 根本没装，例如入口 jar 太旧）或 `applied=0` |
| 运行期错误 | `grep -c "IllegalAccessError\|AccessWidenerError"` = **0** | **>0**，且栈指向该模组 |
| 游戏推进 | `Created: <w>x<h>x4 minecraft:textures/atlas/*-atlas` ≥ 1（本机实测 12 条） | 一条都没有 |
| 崩溃 | `main exceptions: 0` | `Exception in thread "main"` |

**对照（证明闸门会红）**：把该制品的 AW 换成「目标不存在的条目」（或直接去掉 `accessWidener` 键），
再用同一命令跑一次 —— 期望出现 `IllegalAccessError`/`NoSuchMethodError`（或该模组因拿不到放宽成员而报错）。
对照那次必须**非 0**，否则说明这条闸门在这件制品上验不出东西，要换件（lithium / supplementaries / Botanium）。

## 5. 不许把 `UNKNOWN_STOP` 写成通过

`SANDBOX_VERDICT verdict=UNKNOWN_STOP` = 「有进度行但结局对不上档」（本机那次：`atlas=12 progress_steps=11
spawn=0`，原文在 `out/run-20261213-040113.log`，本机沙箱、无 CI run）。它证明「游戏起来了、资源加载走到了图集」，**不证明**「跑完主循环」。
本闸门的结论措辞只写三件：游戏起来了 / AW 生效了 / 没出现 `IllegalAccessError`。

## 6. 实测记录（2026-12-13，本机沙箱；**这些数没有 CI run**）

**读数来源口径（与 `handoffs/reading-provenance-requirements.md` R3 一致）**：下表每个数都必须能回答「哪来的」，
且二者必居其一——**①来自 CI run（带 run id）** 或 **②来自本机沙箱（带日志路径 + 时刻，无 run）**。
本表除「入口 jar」一栏外**全部是 ②**：`declared/applied/missed`、`IllegalAccessError`、`atlas`、`SANDBOX_VERDICT`
都产在本机沙箱的那一次启动里。**「入口 jar」栏里的 run id 只锚定输入**——那份 jar 是哪次 CI 产的、
sha256 对不对——**不代表 CI 跑过这个闸门，也不代表 CI 能产出这些数**。抽查任一行：按「读数来源」栏的路径打开
`~/.capy/work/mc-sandbox/aw-gate/out/<文件名>`，`grep -a "access-widener"` / `grep -a -c IllegalAccessError` /
`grep -a "SANDBOX_VERDICT"` 三条就能复算。

| 跑 | 入口 jar（只锚定**输入**） | 制品（sha256 前 32） | `access-widener` 原文 | IllegalAccessError | atlas | 读数来源（本机沙箱，无 run） |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | CI `loader-dist` @ `67c179a9307f5f1408b1bc63c77d91412fdb414d`（run 49018333028，jar.sha256 `59ff3da1…`） | `krypton-0.2.3.jar`（`c23b2b4a37bdf8ff3aee8e1a8967f4ee…`） | `declared=7 applied=0 missed=7` | **0** | 12 | `out/run-20261213-040113.log`（2026-12-13 04:01，`UNKNOWN_STOP`，`progress_steps=11`、`exit=4`） |
| 2 | 同上 | `BadOptimizations-3.0.1-1.20.1.jar`（`3cbbe101d88ef4c26226e111233df799…`） | `declared=0 applied=0 missed=0` | **0** | 12 | `out/run-20261213-040544.log`（04:05，`UNKNOWN_STOP`，`progress_steps=14`、`exit=4`） |

两次 `SANDBOX_VERDICT` 都是 `UNKNOWN_STOP`（`progress_steps=11/14`、`spawn=0`、`main_exceptions=0`、`exit=4`）
——**不是通过**，只证明「游戏起来了、走到图集加载」。

**同一制品、更早入口 jar 的对照**：`out/run-20261213-034253.log`（03:42）用 `dist-two-face/a8fbdaca/unimute-loader.jar`
（`a8fbdaca`，旧 CI 产物）跑 krypton，`atlas=12` 但**整份日志没有 `access-widener` 行**——这就是 §4 里
「没有这一行 = AW 根本没装（入口 jar 太旧）」那一档的实物，来源同上（本机沙箱，无 run）。

- 跑 1 的 `applied=0` **已解释**：krypton 的 7 条 AW 全打服务端类（`class_3898`/`class_2550`/`class_5582`/`class_5579`
  与嵌套 `class_3208/3216`），客户端启动不定义这些类，「声明了、没命中」是正确行为。
- 跑 2 的 `declared=0` **是待查项**：BadOptimizations 的 `fabric.mod.json` 确实有 `accessWidener`
  （`badoptimizations.accesswidener`，目标 `class_757#field_4002`、`class_746#field_3917`，都是客户端类），
  但我们的引擎一条都没收到——要么转换层没把它带进 `Identity#accessWideners()`，要么它被记成未承载声明。
  这条要在 `convert/FabricConverter#convertAccessWidener` 侧查（**下一轮第一件事**）。

### 追加两次尝试（同一入口 jar）

| 跑 | 制品 | 结局 | `access-widener` | 阻断原因 | 读数来源（本机沙箱，无 run） |
| --- | --- | --- | --- | --- | --- |
| 3 | `supplementaries-1.20-3.1.45-fabric.jar`（`7cf079b7…`，82 条 AW，9 条客户端类） | `REFUSED` | 未到引擎 | `DEPENDENCY_MISSING`（缺 moonlight） | `out/run-20261213-041054.log`（04:10，`REFUSED`、`refusal=DEPENDENCY_MISSING`、整份日志无 `access-widener` 行） |
| 4 | `geckolib-fabric-1.20.1-4.8.6.jar` + `fabric-api-0.92.12+1.20.1.jar` | `REFUSED / GAME_MAIN_THREW` | `declared=724 applied=0 missed=724`（fabric-api 700 + geckolib 24） | `NoClassDefFoundError: net/fabricmc/fabric/impl/content/registry/FlammableBlockRegistryImpl` @ `class_2358.afterConstruct`，`atlas=0`：游戏在定义宿主类之前就崩了，所以 `applied=0` 是**没轮到**，不是没装 | `out/run-20261213-041548.log`（04:15，`REFUSED`/`GAME_MAIN_THREW`、`atlas=0`、`IAE=0`）；同输入重跑 `out/run-20261213-042839.log`（04:28，`IAE=1`） |

### 顺带查实的另一个缺口（多描述符制品的 AW 丢失）

`BadOptimizations-3.0.1-1.20.1.jar` 同时带 `fabric.mod.json` 与 Forge 描述符，`LoaderClaims` 选了 **forge**：

```
abandoned badoptimizations（FORGE）：能力缺口 Level=E3 format=forge decisive=SUBSTANTIATED losers=fabric@fabric.mod.json(E3) …
abandoned badoptimizations（FORGE）：能力缺口 format=forge id=badoptimizations notLoaded=[fabric] …
```

它的 `accessWidener: badoptimizations.accesswidener`（目标 `class_757#field_4002`、`class_746#field_3917`，都是客户端类）
就在**被判为 notLoaded 的那份 fabric 描述符**里，所以引擎 `declared=0`。
**这条不是 AW 代码的问题，是「多描述符制品选型后，未选中的那份描述符里的 accessWidener 不生效」** —— 归 L2/UNIM-160 的选型路径。

### 第 5 跑（独占前缀修复 + 新阻断）

- 修复生效证据：日志 `exclusive-prefix-from-mod` **1 条** —— `net/fabricmc/fabric/impl/content/registry/FlammableBlockRegistryImpl`
  现在由**模组加载器**定义并返回（身份不复制），不再是 `HOST_CLASS_ABSENT`。
- 新的阻断（**另一个缺口，不在嵌套类解析**）：`GAME_MAIN_THREW: java.lang.ExceptionInInitializerError @ class_2358.method_10199`，
  首帧 `java.lang.RuntimeException: Not a hookable fire block: Block{minecraft:air}` —— 来自 fabric-api 自己的
  `FlammableBlockRegistryImpl.get(Block)`：它要求方块在 fabric 的「可燃烧注册表」里登记过，而我们的宿主没有跑
  fabric-api 的注册钩子。**这是 fabric API 行为面缺口（L5 垫片/mixin 语义），不是 AW、也不是嵌套类。**
- 因此 AW 闸门仍被这条挡住（`atlas=0`，宿主类还没定义到需要放宽的那个）。

**本节的读数来源（逐条给，免得被当成「自打 jar 上的结果」）**：
`exclusive-prefix-from-mod` 与 `GAME_MAIN_THREW … FlammableBlockRegistryImpl` 两行原文都在
`out/run-20261213-042839.log`（2026-12-13 04:28，`REFUSED`/`GAME_MAIN_THREW`、`atlas=0`、`IAE=1`）。
**该跑的入口 jar 是 CI `dist-aw-gate/67c179a9/unimute-loader.jar`（`67c179a9`，同一份 CI 产物），不是自打 jar**——
本节旧标题写的「自打入口 jar」与日志不符，已按日志改正；**本机沙箱，无 CI run**。

**另一批跑别并进来**：沙箱根下还有自打的入口 jar（`unimute-boot-160138/163166/237802/238448/238797.jar`），
对应日志 `out/run-20261213-050123 / 051014 / 070111 / 070643 / 071128.log`，制品是探针 `probeaw.jar`
（以及对照 `probeaw-control.jar`），读数是 `access-widener stage=current declared=1 reached=0 applied=0 missed=1`、
`IllegalAccessError` 1–2 条、`atlas=12`。它们**不是**本节那次跑（那次 `atlas=0`），两批数不许并排、不许相减。
