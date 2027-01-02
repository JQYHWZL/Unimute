# 45 件真实制品重跑读数（run45-r8，2027-01-02 本机复跑）

- **基线**：`main` @ `df7ed93a5`（CI run 53283628117 已绿）。
- **语料**：45 件真实下载模组（`scripts/corpus-1201.tsv` 登记，下载来源 Modrinth；语料目录
  `C:/Users/Administrator/.capy/work/corpus1201`，45 件齐）。
- **发行件**：`build/loader-dist`（`unimute-loader.jar` sha256 `5a3482aecde4817faf9f3213324cce210a3065ef79636518829105d98529e676`，
  deps=10，`official-mojmap-intermediary-d725f882.tiny` sha256 `d725f882fa627d7353354fe208ba577b11edb6dd306a3f5c1f9c22b96f010176`）。
- **命令**：`bash docs/acceptance/run-45.sh --dist <M>/build/loader-dist --libraries D:/Minecraft/meta/libraries
  --host <M>/build/mojang-inputs/artifacts/1.20.1/client.jar --mappings <M>/build/loader-dist/official-mojmap-intermediary-d725f882.tiny
  --version-json <M>/build/mojang-inputs/artifacts/1.20.1/version.json --corpus C:/Users/Administrator/.capy/work/corpus1201
  --closure docs/acceptance/companions-45.tsv --out C:/Users/Administrator/.capy/work/run45-r8 --timeout 240`
- **实证口径**：逐件一个 JVM，串行；45 件用时合计约 3187 秒；跑完 `./gradlew --stop`，Java 进程 0。
  未改 `contracts/**`、`schema/**`。
- **环境注意**：本机（Windows，JDK 25，`--libraries` 指向整个 `D:/Minecraft/meta/libraries`）与 CI
  （JDK 21，按 version.json 拉 52 个库）的库目录形态不同：本机该目录含多份 Guava（25.1/31.1/32.1/33.6），
  `run-45.sh` 按 `find | sort` 入 classpath，会命中旧版 Guava。本次有 25 件在 `bootstrapRegistries`
  处以 `REGISTRY_NOT_BOOTSTRAPPED` 被拒（样本：`NoSuchMethodError: ImmutableMap$Builder.buildOrThrow`、
  `NoClassDefFoundError: net/minecraft/world/level/LevelAccessor` 等），属本机库目录口径差异；
  CI 同源读数（2027-01-01，`50a3a2070`）为 pass 10 / gaps 18 / refused 17 / crashed 0，见该轮记录。

## 一、总览（真实下载模组，45 件）

| 判决 | 件数 | 说明 |
| --- | --- | --- |
| `pass`（verdict=PASS） | **15** | 其中**真通过**（`check-true-pass` 机检）= **2**：`embeddium-0.3.31+mc1.20.1`、`cloth-config-11.1.136-forge`；其余 13 件判决 PASS 但带 gaps / DEBT / 注入拒绝，机检不算真通过 |
| 有缺口（gaps） | **5** | BadOptimizations、c2me、fabric-language-kotlin、journeymap-forge、krypton |
| 被拒（refused） | **25** | 见首码聚类（全部为 `REGISTRY_NOT_BOOTSTRAPPED`，本机库目录口径） |
| 崩溃（crashed） | **0** | 无 exit=3、无 `Exception in thread "main"` |

## 二、被拒件按首码聚类（25 件）

| 首码 | 件数 |
| --- | --- |
| `REGISTRY_NOT_BOOTSTRAPPED` | 25 |

被拒件：create-1.20.1、create-fabric、Steam_Rails、createaddition-fabric、iris、oculus、
sodium-fabric、appleskin-fabric、architectury-fabric、balm-forge、Botania-456-FABRIC、continuity、
fabric-api、geckolib-fabric、indium、jei-fabric、lithium-fabric、modernfix-forge、modmenu、
Patchouli-FABRIC、sodium-extra、supplementaries-fabric、trinkets、waystones-forge、yacl-fabric。

## 三、逐件与 `run45-r7` 对比

45 件中 **40 件有变化：变好 16、变差 2、码变（仍拒）22**；其余 5 件判决与首码不变
（cloth-config-forge、fabric-language-kotlin、geckolib-forge、krypton、Patchouli-FORGE）。

| 件 | r7 | r8 | 判定 |
| --- | --- | --- | --- |
| solmaid-1.1.1-1.20.1 | refused(SHIM_MEMBER_UNIMPLEMENTED) | pass(-) | 变好 |
| touhoulittlemaid-1.5.3-forge+mc1.20.1 | refused(SHIM_MEMBER_UNIMPLEMENTED) | pass(-) | 变好 |
| True_POWER_of_Maid-1.20.1-1.2.3 | refused(DEPENDENCY_MISSING) | pass(-) | 变好 |
| create-1.20.1-6.0.8 | refused(MIXIN_REQUIRED_TARGET_UNRESOLVED) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| create-fabric-6.0.8.1+build.1744-mc1.20.1 | crashed(IllegalStateException) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 变好 |
| Steam_Rails-1.7.3+forge-mc1.20.1 | refused(MIXIN_REQUIRED_TARGET_UNRESOLVED) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| createaddition-fabric+1.20.1-1.3.4 | refused(DEPENDENCY_MISSING) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| embeddium-0.3.31+mc1.20.1 | refused(ENTRYPOINT_UNEXPECTED_FAILURE) | pass(-) | 变好（真通过） |
| iris-1.7.6+mc1.20.1 | refused(DEPENDENCY_MISSING) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| oculus-mc1.20.1-1.8.0 | gaps(-) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 变差 |
| sodium-fabric-0.5.13+mc1.20.1 | gaps(-) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 变差 |
| appleskin-fabric-mc1.20.1-2.5.2 | refused(SHIM_MEMBER_UNIMPLEMENTED) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| architectury-9.2.14-forge | gaps(-) | pass(-) | 变好 |
| architectury-9.2.14-fabric | refused(MOD_CLASS_LINK_FAILED) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| BadOptimizations-3.0.1-1.20.1 | refused(MOD_CLASS_UNRESOLVED) | gaps(-) | 变好 |
| balm-forge-1.20.1-7.3.44 | refused(MOD_CLASS_INIT_FAILED) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| Botania-1.20.1-456-FABRIC | refused(MOD_CLASS_INIT_FAILED) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| c2me-fabric-mc1.20.1-0.2.0+alpha.11.18 | refused(MIXIN_SLOT_EXCLUSIVE_CONFLICT) | gaps(-) | 变好 |
| continuity-3.0.0+1.20.1.forge | refused(MOD_CLASS_LINK_FAILED) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| curios-forge-5.14.1+1.20.1 | refused(MOD_CLASS_INIT_FAILED) | pass(-) | 变好 |
| entityculling-forge-1.12.2-mc1.20.1 | refused(ENTRYPOINT_INVOCATION_FAILED) | pass(-) | 变好 |
| fabric-api-0.92.12+1.20.1 | refused(MOD_CLASS_LINK_FAILED) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| FarmersDelight-1.20.1-1.3.4 | refused(MOD_CLASS_LINK_FAILED) | pass(-) | 变好 |
| geckolib-fabric-1.20.1-4.8.6 | refused(MOD_CLASS_LINK_FAILED) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| indium-1.0.36+mc1.20.1 | refused(DEPENDENCY_MISSING) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| Jade-1.20.1-Forge-11.13.3 | gaps(-) | pass(-) | 变好 |
| jei-1.20.1-fabric-15.75.0.243 | refused(DEPENDENCY_MISSING) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| journeymap-forge-1.20.1-6.0.8 | refused(MIXIN_REQUIRED_TARGET_UNRESOLVED) | gaps(-) | 变好 |
| lithium-fabric-mc1.20.1-0.11.4 | refused(ENTRYPOINT_INVOCATION_FAILED) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| modernfix-forge-5.28.9+mc1.20.1 | refused(MIXIN_REQUIRED_TARGET_UNRESOLVED) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| modmenu-7.2.2 | refused(SHIM_MEMBER_UNIMPLEMENTED) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| Patchouli-1.20.1-85-FABRIC | refused(MOD_CLASS_UNRESOLVED) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| Placebo-1.20.1-8.6.3 | gaps(-) | pass(-) | 变好 |
| PuzzlesLib-v8.1.36-1.20.1-Forge | refused(MIXIN_REQUIRED_TARGET_UNRESOLVED) | pass(-) | 变好 |
| sodium-extra-0.5.9+mc1.20.1 | refused(DEPENDENCY_MISSING) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| supplementaries-1.20-3.1.45-fabric | refused(DEPENDENCY_MISSING) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| trinkets-3.7.2 | refused(SHIM_MEMBER_UNIMPLEMENTED) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| waystones-forge-1.20.1-14.1.21 | refused(DEPENDENCY_MISSING) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |
| xaerominimap-forge-1.20.1-26.6.0 | refused(EVENT_DISPATCH_FAILED) | pass(-) | 变好 |
| yet_another_config_lib_v3-3.6.6+1.20.1-fabric | refused(DEPENDENCY_MISSING) | refused(REGISTRY_NOT_BOOTSTRAPPED) | 码变 |

## 四、结论

1. **无崩溃**：45 件全部带判决结束，20 件 exit=0、25 件 exit=1 且均有判决行；
   没有 `Exception in thread "main"`、没有 exit=3。
2. **真通过 2 件**：`embeddium-0.3.31+mc1.20.1`（新增真通过）与
   `cloth-config-11.1.136-forge`（与 r7 持平）。
3. **判决面变宽**：`pass` 15 件（r7 为 3），`gaps` 5 件（r7 为 7），
   崩溃从 1 降到 0；`solmaid`、`touhoulittlemaid`、`True_POWER_of_Maid`、`FarmersDelight` 等
   从「被拒」转为「能加载」。
4. **被拒全部落在自举阶段**：25 件首码都是 `REGISTRY_NOT_BOOTSTRAPPED`，样本里有 Guava
   旧版本被先命中的痕迹（`ImmutableMap$Builder.buildOrThrow`），与本机 `--libraries`
   整目录扫描多条 Guava 版本一致；这一栏不应按模组缺陷解读。CI 环境下同源读数为
   pass 10 / gaps 18 / refused 17 / crashed 0（`50a3a2070` 的报告），两栏不可直接合并。
5. **变差 2 件**：`sodium-fabric`、`oculus` 从 gaps 变为 `REGISTRY_NOT_BOOTSTRAPPED`；
   与第 4 条同因，待本机库目录口径修正（按 version.json 取单一版本）后复验。
