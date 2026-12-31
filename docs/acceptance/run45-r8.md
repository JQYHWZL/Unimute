# 45 件真实制品重跑读数（run45-r8，2027-01-01）

- **基线**：`main` @ `50a3a2070`（loader 源码与 `d33eb6b8d` 相同；CI run 53009100572 / 53010222271 /
  53011732027 全绿）。**本读数全部出自 CI（ubuntu-latest，Temurin JDK 21）**，与本机（Mojang runtime
  JDK 25）读数不一致时以 CI 为准——本机同一加载器会多出一批 `REGISTRY_NOT_BOOTSTRAPPED`，属
  运行环境差异，不在本报告口径内。
- **运行方式**：新增工作流 `acceptance-r45`（workflow_dispatch）：一个构建 job 出 `loader-dist`，
  其余件 matrix 并行（每件 `run-45.sh --only`，单件超时 240s），汇总 job 合并 `runs.tsv`。
  45 件三批派发约 25 分钟跑完，全程未占用本机。
- **发行件**：CI 构建（`unimute-loader.jar` sha256 `373de2f3adb98289e0610f718490742487058b5de6bc60588d5875ba09517d0b`，
  deps=10，`official-mojmap-intermediary-d725f882.tiny` sha256 `d725f882fa627d7353354fe208ba577b11edb6dd306a3f5c1f9c22b96f010176`）。
- **输入**：语料 `mc-inputs` action（内容指纹缓存，Modrinth 下载，逐件核 sha）；Mojang 库按版本
  json 的 `libraries[].downloads.artifact` 全量拉取（52/52 resolved，sha1 逐件核）；
  client.jar 经 `fetch-mojang-inputs.sh --require 1.20.1/mojmap`。
- **实证口径**：逐件一个 JVM，件间并行；每件 stdout/stderr/runs.tsv 随 run artifact 存档
  （`acceptance-r45-merged`）。未改 `contracts/**`、`schema/**`。

## 一、总览（真实下载模组，45 件）

| 判决 | r7 | r8 | 说明 |
| --- | --- | --- | --- |
| `pass`（verdict=PASS） | 3 | **10** | 其中真通过（check-true-pass 机检）= 1：cloth-config-11.1.136-forge（与 r7 持平）；其余 9 件带 DEBT / 注入拒绝，机检不认 |
| 有缺口（gaps） | 7 | **18** | iris、sodium 两族、lithium、krypton、journeymap、fabric-api、Jade、indium、trinkets、yacl 等——从「被拒」变成「能加载、有缺口」 |
| 被拒（refused） | 34 | **17** | 见首码聚类 |
| 崩溃（crashed） | 1 | **0** | r7 的 create-fabric 崩溃（OOM/TRACE_INVALID）已消除，转为带证据的拒绝 |

## 二、被拒件按首码聚类（17 件）

| 首码 | 件数 | 备注 |
| --- | --- | --- |
| `MOD_CLASS_UNRESOLVED` | 4 | BadOptimizations、iris、Patchouli-FABRIC、xaerominimap |
| `MOD_CLASS_INIT_FAILED` | 4 | Botania、create、curios 之外的两件与 modernfix（其一是 geckolib 族初始化时序） |
| `ENTRYPOINT_INVOCATION_FAILED` | 3 | geckolib-forge（「GeckoLib was initialized too early!」）、entityculling 族等 |
| `DEPENDENCY_MISSING` | 3 | jei、supplementaries、Patchouli-FABRIC 的伴随闭包缺口（环境档） |
| `SHIM_MEMBER_UNIMPLEMENTED` | 2 | 垫片缺成员 |
| `REGISTRY_NOT_BOOTSTRAPPED` | 1 | createaddition（动态注册面 + 引导期跨层解析） |

## 三、逐件与 `run45-r7` 对比

45 件中 **22 件有变化：变好 21、变差 1**。

| 件 | r7 | r8 | 判定 |
| --- | --- | --- | --- |
| Placebo-1.20.1-8.6.3 | gaps | pass | 变好 |
| PuzzlesLib-v8.1.36-1.20.1-Forge | refused | pass | 变好 |
| appleskin-fabric-mc1.20.1-2.5.2 | refused | gaps | 变好 |
| architectury-9.2.14-fabric | refused | gaps | 变好 |
| balm-forge-1.20.1-7.3.44 | refused | pass | 变好 |
| continuity-3.0.0+1.20.1.forge | refused | gaps | 变好 |
| create-fabric-6.0.8.1+build.1744-mc1.20.1 | crashed | refused | 变好 |
| curios-forge-5.14.1+1.20.1 | refused | pass | 变好 |
| entityculling-forge-1.12.2-mc1.20.1 | refused | pass | 变好 |
| fabric-api-0.92.12+1.20.1 | refused | gaps | 变好 |
| geckolib-fabric-1.20.1-4.8.6 | refused | gaps | 变好 |
| geckolib-forge-1.20.1-4.8.6 | pass | refused | 变差 |
| indium-1.0.36+mc1.20.1 | refused | gaps | 变好 |
| iris-1.7.6+mc1.20.1 | refused | gaps | 变好 |
| journeymap-forge-1.20.1-6.0.8 | refused | gaps | 变好 |
| lithium-fabric-mc1.20.1-0.11.4 | refused | gaps | 变好 |
| sodium-extra-0.5.9+mc1.20.1 | refused | gaps | 变好 |
| solmaid-1.1.1-1.20.1 | refused | pass | 变好 |
| touhoulittlemaid-1.5.3-forge+mc1.20.1 | refused | pass | 变好 |
| trinkets-3.7.2 | refused | gaps | 变好 |
| waystones-forge-1.20.1-14.1.21 | refused | pass | 变好 |
| yet_another_config_lib_v3-3.6.6+1.20.1-fabric | refused | gaps | 变好 |

变化件数 22：变好 21、变差 1、码变 0

变差件（1）：`geckolib-forge-1.20.1-4.8.6`：r7 pass → r8 refused（`ENTRYPOINT_INVOCATION_FAILED`，
入口点 `software.bernie.example.GeckoLibMod#<init>()V` 抛「GeckoLib was initialized too early!」——
模组自己的初始化时序守卫在无头路径上被触发）。这是下一步要修的回归。

## 四、本次修复带来的改善（对照 r7）

- create-fabric + createaddition 的嵌套类集合只枚举第一层（`LoaderPipeline.Collector`）→ 递归下钻
  （`d33eb6b8d`），第 2 层嵌套的 18 个模组恢复加载器；
- 动态注册表 `DeferredRegister.makeRegistry` / `NewRegistryEvent` 派发接线（`5394328d5`、`d33eb6b8d`）；
- SRG 全局名投影、恒等类投影误报、@At 字段/NEW 落点翻译（`2c962cf56`、`f60286182`）；
- create-fabric 的 OOM 崩溃消除（嵌套资源按需建、制品读取内存优化）。
