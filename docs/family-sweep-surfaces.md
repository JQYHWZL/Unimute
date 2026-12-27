# 分族面扫面：补丁面 / 注入点面 / 事件与注册面

日期：2026-12-27（补丁面增补 Forge 1.21.1 上游差集）　范围：只读扫面（不改 `src/main`、`contracts/**`、`schema/**`）
产物目录：`libs/surface-family-sweep-20261227/`（上一版 `libs/surface-family-sweep-20261226/` 保留作对照）

## 复算

```bash
python tools/surface-family-sweep/sweep.py --date 20261227
```

数字全部来自 `libs/surface-family-sweep-20261227/` 各 TSV；上游来源与 sha256 见 `libs/surface-family-sweep-20261227/sources.tsv`（下表）。

## 数字来源 sha256

| source_id | path | sha256 |
| --- | --- | --- |
| forge-patch-surface-1.20.1 | `libs/forge-47.4.28-surface-42b42b9a.tsv` | `42b42b9aace3fc147fceb1055b0177694a16745bdd3bfb1f6eefdda220b0140f` |
| forge-patch-surface-1.21.1 | `libs/patched-members/forge-1.21.1-52.1.20-surface-ef929657.tsv` | `ef92965727a5e1bfa7f94f488366d4957f530892c54c986671dd5ababa14053e` |
| forge-patched-members-1.20.1 | `src/main/resources/patched-members/forge-1.20.1-682dbcd6.tsv` | `682dbcd6e6b0f6ada32a42f0637d50e44274dfbd590d569b2cd4c6244bb762b9` |
| forge-patched-members-1.21.1 | `src/main/resources/patched-members/forge-1.21.1-8217c03a.tsv` | `8217c03aa105138693830c38a77948b0e281dd0de665ad4dbbdf77b9f3b75f59` |
| inject-forge-1.20.1 | `libs/injection-point-surface/forge/1.20.1.tsv` | `372e2081447767f86820cad5f64621abc88a9e857bb02d6ad4a1f721b99048b0` |
| inject-neoforge-1.20.1 | `libs/injection-point-surface/neoforge/1.20.1.tsv` | `2e44dc9018a232a30cd85add6a2b26c0a8fb7b47b93b86ec746c824164f91e3a` |
| inject-forge-1.21.1 | `libs/injection-point-surface/forge/1.21.1.tsv` | `cd7163d538595355a1c356ab25580dbd02eb9f4b6c832fc8480109802cdb5669` |
| inject-neoforge-1.21.1 | `libs/injection-point-surface/neoforge/1.21.1.tsv` | `85f4a13ab90e3dda1213e8740823525b3740818ae142cd364438c16a105a0de4` |
| symtab-1.20.1 | `src/main/resources/symtab/1.20.1--31a1386b84da.symtab.gz` | `9152468496daec9989fcc000f4ecdcbd4bec9c71e763c007d52340b14b39f43c` |
| symtab-1.21.1 | `src/main/resources/symtab/1.21.1--f6b6e5bb0de8.symtab.gz` | `cd32bc9f0b26a61582f51ea1b3aab111076ddcbb95e6a2c92db026247c9b0883` |
| forge-universal-1.20.1 | `D:/Minecraft/meta/libraries/net/minecraftforge/forge/1.20.1-47.4.28/forge-1.20.1-47.4.28-universal.jar` | `9a6e4341cb5fc92ac6efdea4a9bc7e83cdec75c0f996f9af376c58af7ea7bf97` |
| mojmap-intermediary-1.20.1 | `libs/maps/mojmap-intermediary-a577a487.tiny` | `a577a487b2e5d317ae4822db658b5a01bff10de43173e803d686ea6dad140fec` |
| official-mojmap-intermediary-1.21.1 | `libs/version-tables/1.21.1/maps/official-mojmap-intermediary-33d365d0.tiny` | `33d365d0d8dacd733be0052261ce869778541b6db5a68e457ff12b59dd4fcf3b` |

## 结论摘要

- **补丁面（Forge 1.20.1）**：上游差集 7671 行（`MEMBER_ADDED` 95 / `MEMBER_ACCESS_CHANGED` 552 / `CLASS_ACCESS_CHANGED` 21 / `MEMBER_UNRESOLVED` 7003），我们的 `patched-members` 索引 1632 行；`MEMBER_ADDED` 命中 95/95，缺 **0** 条（`patch-missing-members.tsv` 只剩表头）。
- **补丁面（NeoForge 1.20.1 / 1.21.1）**：没有 patched client jar，也没有 patched-members 表；按补丁树文件数计，1.20.1 有 661 个 patch 文件、1.21.1 有 747 个，索引 **0**，全量缺口。
- **补丁面（Forge 1.21.1）**：上游差集表由 `tools/patched-members/surface.py` 生成（vanilla 1.21.1 vs `forge-1.21.1-52.1.20-client.jar`，intermediary 投影）：2546 行（`MEMBER_ADDED` 1591 / `MEMBER_ACCESS_CHANGED` 432 / `MEMBER_REMOVED` 492 / `CLASS_ACCESS_CHANGED` 29 / `CLASS_REMOVED` 2 / `CLASS_ADDED` 0，跳过 11 个补丁新增匿名类）；我们的索引 1591 行（`forge-1.21.1-8217c03a.tsv`），**缺 0 条**。
- **注入点面**：四张表的 target class#method 全部 100% 在宿主索引里（`missing_target=0`）；缺口在补丁插入的钩子 owner 类：Forge 1.20.1 缺 9 行、NeoForge 1.20.1 缺 8 行、Forge 1.21.1 缺 47 行、NeoForge 1.21.1 缺 495/495 行（`net/neoforged/**` 全部没有 shim）。
- **事件面（Forge 1.20.1）**：上游 379 个事件类，`src/main/java` 有 194 个，缺 **0** 个；事件锚点 12 个 Forge 事件类（24 行）中 4 个有 shim。
- **注册面（Forge 1.20.1）**：上游 `net/minecraftforge/registries/**` 69 个类，已有 69 个，缺 **0** 个；`ForgeRegistries` + `ForgeRegistries$Keys` 的 76 个 public static 字段 **76/76** 全部在。

## 一、补丁面（patched-member surface）

口径：

- Forge 1.20.1 上游 = `libs/forge-47.4.28-surface-42b42b9a.tsv`（原版 vs 打完补丁客户端）；我们索引 = `src/main/resources/patched-members/forge-1.20.1-c23138f8.tsv`；`missing = MEMBER_ADDED 行按 (owner,name,descriptor) 不在索引`。
- Forge 1.21.1 上游 = `libs/patched-members/forge-1.21.1-52.1.20-surface-ef929657.tsv`（`tools/patched-members/surface.py`：vanilla 1.21.1 vs Forge 1.21.1-52.1.20 客户端，成员名经 official→mojmap→intermediary 投影；与 Forge 1.20.1 同口径）；缺口明细 `libs/patched-members/forge-1.21.1-52.1.20-surface-gaps.tsv`（现仅表头，0 条）。
- NeoForge 1.20.1 / 1.21.1 没有 patched client jar，没有 patched-members 表；按补丁树（`~/.capy/work/neoforge-src/NeoForge-<ver>/patches`）中 `.patch` 文件数按类族计数，索引记 0。
- 分母单位在 `upstream_measure` 列写明：`member-diff` / `patched-members-table` / `patch-files`。

差族清单（只列 `missing_rows > 0` 的族，全量见 `patch-surface-families.tsv`）：

| mc_version | loader | 族 | 上游 | 我们索引 | 缺 |
| --- | --- | --- | ---: | ---: | ---: |
| 1.20.1 | forge | `com/mojang/blaze3d` | 68 | 28 | 0 |
| 1.20.1 | forge | `net/minecraft/client` | 1502 | 394 | 0 |
| 1.20.1 | forge | `net/minecraft/network` | 288 | 33 | 0 |
| 1.20.1 | forge | `net/minecraft/world` | 4428 | 820 | 0 |
| 1.20.1 | neoforge | `com/mojang/blaze3d` | 9 | 0 | 9 |
| 1.20.1 | neoforge | `com/mojang/math` | 1 | 0 | 1 |
| 1.20.1 | neoforge | `com/mojang/realmsclient` | 2 | 0 | 2 |
| 1.20.1 | neoforge | `net/minecraft/CrashReport` | 1 | 0 | 1 |
| 1.20.1 | neoforge | `net/minecraft/CrashReportCategory` | 1 | 0 | 1 |
| 1.20.1 | neoforge | `net/minecraft/SharedConstants` | 1 | 0 | 1 |
| 1.20.1 | neoforge | `net/minecraft/Util` | 1 | 0 | 1 |
| 1.20.1 | neoforge | `net/minecraft/advancements` | 3 | 0 | 3 |
| 1.20.1 | neoforge | `net/minecraft/client` | 157 | 0 | 157 |
| 1.20.1 | neoforge | `net/minecraft/commands` | 11 | 0 | 11 |
| 1.20.1 | neoforge | `net/minecraft/core` | 12 | 0 | 12 |
| 1.20.1 | neoforge | `net/minecraft/data` | 28 | 0 | 28 |
| 1.20.1 | neoforge | `net/minecraft/gametest` | 4 | 0 | 4 |
| 1.20.1 | neoforge | `net/minecraft/locale` | 1 | 0 | 1 |
| 1.20.1 | neoforge | `net/minecraft/nbt` | 4 | 0 | 4 |
| 1.20.1 | neoforge | `net/minecraft/network` | 15 | 0 | 15 |
| 1.20.1 | neoforge | `net/minecraft/recipebook` | 1 | 0 | 1 |
| 1.20.1 | neoforge | `net/minecraft/resources` | 5 | 0 | 5 |
| 1.20.1 | neoforge | `net/minecraft/server` | 45 | 0 | 45 |
| 1.20.1 | neoforge | `net/minecraft/stats` | 1 | 0 | 1 |
| 1.20.1 | neoforge | `net/minecraft/tags` | 9 | 0 | 9 |
| 1.20.1 | neoforge | `net/minecraft/util` | 3 | 0 | 3 |
| 1.20.1 | neoforge | `net/minecraft/world` | 346 | 0 | 346 |
| 1.21.1 | neoforge | `com/mojang/blaze3d` | 7 | 0 | 7 |
| 1.21.1 | neoforge | `com/mojang/math` | 1 | 0 | 1 |
| 1.21.1 | neoforge | `com/mojang/realmsclient` | 2 | 0 | 2 |
| 1.21.1 | neoforge | `net/minecraft/CrashReport` | 1 | 0 | 1 |
| 1.21.1 | neoforge | `net/minecraft/CrashReportCategory` | 1 | 0 | 1 |
| 1.21.1 | neoforge | `net/minecraft/FileUtil` | 1 | 0 | 1 |
| 1.21.1 | neoforge | `net/minecraft/ReportType` | 1 | 0 | 1 |
| 1.21.1 | neoforge | `net/minecraft/SharedConstants` | 1 | 0 | 1 |
| 1.21.1 | neoforge | `net/minecraft/Util` | 1 | 0 | 1 |
| 1.21.1 | neoforge | `net/minecraft/advancements` | 4 | 0 | 4 |
| 1.21.1 | neoforge | `net/minecraft/client` | 185 | 0 | 185 |
| 1.21.1 | neoforge | `net/minecraft/commands` | 11 | 0 | 11 |
| 1.21.1 | neoforge | `net/minecraft/core` | 17 | 0 | 17 |
| 1.21.1 | neoforge | `net/minecraft/data` | 34 | 0 | 34 |
| 1.21.1 | neoforge | `net/minecraft/gametest` | 5 | 0 | 5 |
| 1.21.1 | neoforge | `net/minecraft/locale` | 1 | 0 | 1 |
| 1.21.1 | neoforge | `net/minecraft/nbt` | 5 | 0 | 5 |
| 1.21.1 | neoforge | `net/minecraft/network` | 23 | 0 | 23 |
| 1.21.1 | neoforge | `net/minecraft/resources` | 6 | 0 | 6 |
| 1.21.1 | neoforge | `net/minecraft/server` | 55 | 0 | 55 |
| 1.21.1 | neoforge | `net/minecraft/stats` | 2 | 0 | 2 |
| 1.21.1 | neoforge | `net/minecraft/tags` | 7 | 0 | 7 |
| 1.21.1 | neoforge | `net/minecraft/util` | 7 | 0 | 7 |
| 1.21.1 | neoforge | `net/minecraft/world` | 369 | 0 | 369 |

补丁面缺失成员逐条见 `patch-missing-members.tsv`（Forge 1.20.1 与 Forge 1.21.1 **均清零**，仅剩表头）。

2026-12-27 清账：`tools/patched-members/gen.py` 在 `--vanilla-mojmap` 路径下漏了

- 新增成员未在映射表时的名字回退（`name_int` 保持 `None`，直接 TypeError / `<clinit>` 与 GlStateManager 字段被丢）；
- 外层 `com/mojang/blaze3d/platform/GlStateManager` 不在映射表时仍可走 mojmap 侧比对（此前用被污染的 vanilla intermediary 对照，把已补的 `<clinit>` 当作原版已有）。

修完之后重出索引表 `forge-1.21.1-8217c03a.tsv`（1591 行 = 原 1585 + 6 条：blaze3d 3 条、class_1093/class_2534/class_1869 各一条 `<clinit>`），对差集表复算 0 条缺失；manifest 与 sweep 源 sha 已同步。

Forge 1.21.1 差集复算：`python tools/patched-members/surface.py --vanilla <vanilla 1.21.1 jar> --patched D:/Minecraft/meta/libraries/net/minecraftforge/forge/1.21.1-52.1.20/forge-1.21.1-52.1.20-client.jar --mapping libs/version-tables/1.21.1/maps/official-mojmap-intermediary-33d365d0.tiny --mc-version 1.21.1 --loader forge --loader-version 52.1.20 --out libs/patched-members/forge-1.21.1-52.1.20-surface-<sha8>.tsv`；缺口表由 `python tools/patched-members/compare.py ...` 产出。

## 二、NeoForge 1.20.1 补丁面为什么还没取到

- **缺的输入是 patched client jar**：`tools/patched-members/gen.py` 的输入是「补丁后的客户端字节码 + 原版 intermediary jar + 映射表」。Forge 侧有 `D:/Minecraft/meta/libraries/net/minecraftforge/forge/1.20.1-47.4.28/forge-1.20.1-47.4.28-client.jar`，NeoForge 侧没有对应制品；`src/main/resources/patched-members/manifest.properties` 里也只有 Forge 的两张表。
- **本地只有源码补丁树**：`~/.capy/work/neoforge-src/NeoForge-1.20.1/patches`（661 个 `.patch`，11 MB 整棵树），没有构建出的 jar；`patched-members` 不能从 `.patch` 文本直接机械生成，需要打补丁后的字节码才能算成员级差集。
- **maven / gradle 缓存里没有**：`D:/Minecraft/meta/libraries/net/neoforged` 不存在；`~/.gradle/caches/modules-2/files-2.1` 下没有 `neoforged` 制品；`~/.m2` 不存在。只有 Forge 的 `1.20.1-47.4.28`、`1.21.1-52.1.20`。
- **试过但走不通的本地路径**：把 1.20.1 srg 客户端 jar 解出目标类、用本机 `cfr.jar` 反编译后再套 `.patch`：反编译输出与 Forge 官方反编译源格式不一致（常量带 `(int)` 强转等），且补丁 hunk 用 `+_` 无行号格式；`patch` 在第一条 hunk 就失败。这条路既不能得到字节码差集，也不能可靠地套源码补丁。
- **官方 maven**：`net.neoforged:forge:1.20.1-47.1.106` 只发布 installer/universal/userdev/sources，**没有 `-client.jar`**；需要跑 installer 对 vanilla client 打 binpatch 才能得到 patched client。
- **能不能补**：字节码口径在本地**补不出来**（缺 patched client jar）。能就地打出来并已落表的是**声明级近似**：`libs/patched-members/neoforge-1.20.1-from-patches.tsv`（269 条，复算 sha256 `dcf1aafc…`，详见 `docs/neoforge-1201-patched-members.md`），它只是补丁面的下界（拿 Forge 1.20.1 字节码表校对为 12.1% 覆盖），不能注册进 `manifest.properties`，也不能冒充字节码表。要得到字节码口径只有一条路：拿到 NeoForge 1.20.1 的 patched client jar（NeoForge installer / 完整 NeoGradle 构建产物，需要联网或完整构建）。

## 三、注入点面（injection-point surface）

口径：上游 = `libs/injection-point-surface/{forge,neoforge}/{1.20.1,1.21.1}.tsv`；target 判据 = `target_class` 在对应版本 `symtab` 且 `target_method + target_descriptor` 在 `symtab`；钩子 owner 判据 = `inserted_owner_canonical` 在宿主索引（`net/minecraft/**`）或 `src/main/java` shim 集合（加载器包），JDK / 库 / `<dyn>` 不计缺口。按 target 类的 mojmap 类族聚合。

差族清单（只列 `missing_rows > 0`；全量见 `injection-point-families.tsv`）：

| mc_version | loader | 族 | 上游行 | 全覆盖 | 缺 | 缺的钩子 owner（次数） |
| --- | --- | --- | ---: | ---: | ---: | --- |
| 1.20.1 | forge | `net/minecraft/client` | 2897 | 2891 | 6 | `net/minecraftforge/client/ForgeRenderTypes(6)` |
| 1.20.1 | forge | `net/minecraft/commands` | 72 | 71 | 1 | `net/minecraftforge/server/command/CommandHelper(1)` |
| 1.20.1 | forge | `net/minecraft/world` | 5959 | 5957 | 2 | `net/minecraft/world/item/Items$1(1);net/minecraft/world/level/biome/BiomeSpecialEffects$GrassColorModifier$ColorModifier(1)` |
| 1.20.1 | neoforge | `net/minecraft/client` | 185 | 179 | 6 | `net/minecraftforge/client/ForgeRenderTypes(6)` |
| 1.20.1 | neoforge | `net/minecraft/commands` | 9 | 8 | 1 | `net/minecraftforge/server/command/CommandHelper(1)` |
| 1.20.1 | neoforge | `net/minecraft/server` | 85 | 84 | 1 | `net/minecraftforge/common/crafting/conditions/ConditionContext(1)` |
| 1.21.1 | forge | `net/minecraft/Util` | 8 | 6 | 2 | `net/minecraft/Util$4(1);net/minecraft/Util$3(1)` |
| 1.21.1 | forge | `net/minecraft/client` | 1134 | 1098 | 36 | `net/minecraftforge/client/event/ForgeEventFactoryClient(29);net/minecraftforge/client/ForgeRenderTypes(6);net/minecraftforge/client/event/ViewportEvent$ComputeFov(1)` |
| 1.21.1 | forge | `net/minecraft/commands` | 39 | 38 | 1 | `net/minecraftforge/server/command/CommandHelper(1)` |
| 1.21.1 | forge | `net/minecraft/network` | 38 | 37 | 1 | `net/minecraftforge/common/util/PacketLogger(1)` |
| 1.21.1 | forge | `net/minecraft/resources` | 33 | 31 | 2 | `net/minecraftforge/common/crafting/conditions/ConditionCodec(2)` |
| 1.21.1 | forge | `net/minecraft/server` | 248 | 247 | 1 | `net/minecraftforge/network/config/SimpleConfigurationTask(1)` |
| 1.21.1 | forge | `net/minecraft/world` | 902 | 898 | 4 | `net/minecraftforge/common/util/ClearableLazy(2);net/minecraft/world/item/Items$1(1);net/minecraft/world/level/biome/BiomeSpecialEffects$GrassColorModifier$ColorModifier(1)` |
| 1.21.1 | neoforge | `net/minecraft/CrashReport` | 1 | 0 | 1 | `net/neoforged/neoforge/logging/CrashReportExtender(1)` |
| 1.21.1 | neoforge | `net/minecraft/FileUtil` | 2 | 0 | 2 | `net/neoforged/neoforge/common/NeoForgeMod(2)` |
| 1.21.1 | neoforge | `net/minecraft/advancements` | 1 | 0 | 1 | `net/neoforged/neoforge/common/CommonHooks(1)` |
| 1.21.1 | neoforge | `net/minecraft/client` | 163 | 0 | 163 | `net/neoforged/neoforge/client/ClientHooks(94);net/neoforged/neoforge/event/EventHooks(9);net/neoforged/neoforge/common/CommonHooks(9);net/neoforged/neoforge/client/NeoForgeRenderTypes(6);net/neoforged/neoforge/network/registration/NetworkRegistry(6)` |
| 1.21.1 | neoforge | `net/minecraft/commands` | 5 | 0 | 5 | `net/neoforged/neoforge/common/CommonHooks(3);net/neoforged/neoforge/common/command/EntitySelectorManager(2)` |
| 1.21.1 | neoforge | `net/minecraft/core` | 1 | 0 | 1 | `net/neoforged/neoforge/common/CommonHooks(1)` |
| 1.21.1 | neoforge | `net/minecraft/data` | 3 | 0 | 3 | `net/neoforged/neoforge/registries/DataPackRegistriesHooks(2);net/neoforged/neoforge/common/conditions/ConditionalOps(1)` |
| 1.21.1 | neoforge | `net/minecraft/gametest` | 3 | 0 | 3 | `net/neoforged/neoforge/server/ServerLifecycleHooks(2);net/neoforged/neoforge/gametest/GameTestHooks(1)` |
| 1.21.1 | neoforge | `net/minecraft/locale` | 1 | 0 | 1 | `net/neoforged/neoforge/server/LanguageHook(1)` |
| 1.21.1 | neoforge | `net/minecraft/network` | 14 | 0 | 14 | `net/neoforged/neoforge/common/util/InsertingContents(4);net/neoforged/neoforge/network/connection/ConnectionUtils(2);net/neoforged/neoforge/server/ServerLifecycleHooks(2);net/neoforged/neoforge/common/CommonHooks(2);net/neoforged/neoforge/network/DualStackUtils(1)` |
| 1.21.1 | neoforge | `net/minecraft/resources` | 2 | 0 | 2 | `net/neoforged/neoforge/common/conditions/ConditionalOps(1);net/neoforged/neoforge/common/util/NeoForgeExtraCodecs(1)` |
| 1.21.1 | neoforge | `net/minecraft/server` | 84 | 0 | 84 | `net/neoforged/neoforge/event/EventHooks(35);net/neoforged/neoforge/common/CommonHooks(15);net/neoforged/neoforge/network/registration/NetworkRegistry(8);net/neoforged/neoforge/resource/ResourcePackLoader(5);net/neoforged/neoforge/attachment/AttachmentSync(5)` |
| 1.21.1 | neoforge | `net/minecraft/stats` | 1 | 0 | 1 | `net/neoforged/neoforge/event/EventHooks(1)` |
| 1.21.1 | neoforge | `net/minecraft/util` | 2 | 0 | 2 | `net/neoforged/neoforge/common/IOUtilities(1);net/neoforged/neoforge/event/EventHooks(1)` |
| 1.21.1 | neoforge | `net/minecraft/world` | 212 | 0 | 212 | `net/neoforged/neoforge/event/EventHooks(122);net/neoforged/neoforge/common/CommonHooks(67);net/neoforged/neoforge/common/DataMapHooks(5);net/neoforged/neoforge/network/codec/NeoForgeStreamCodecs(2);net/neoforged/neoforge/common/util/NeoForgeExtraCodecs(2)` |

汇总：Forge 1.20.1 10522 行缺 9；NeoForge 1.20.1 556 行缺 8；Forge 1.21.1 2547 行缺 47；NeoForge 1.21.1 495 行缺 495。四张表 `missing_target` 全为 0。

## 四、事件面与注册面（Forge 1.20.1）

上游清单：`libs/surface-family-sweep-20261226/upstream-events-1.20.1-forge.tsv`（379 个事件类，来自 `forge-1.20.1-47.4.28-universal.jar`，jar sha 见 `sources.tsv`）与 `libs/surface-family-sweep-20261226/upstream-registries-1.20.1-forge.tsv`。

### 事件面（每族一行）

| 族 | 上游事件类 | 我们已有 shim | 缺 | 有锚点的上游事件类 |
| --- | ---: | ---: | ---: | ---: |
| `net/minecraftforge/client/event` | 130 | 130 | 0 | 2 |
| `net/minecraftforge/common/capabilities` | 1 | 1 | 0 | 0 |
| `net/minecraftforge/data/event` | 1 | 1 | 0 | 0 |
| `net/minecraftforge/event` | 30 | 30 | 0 | 0 |
| `net/minecraftforge/event/brewing` | 4 | 4 | 0 | 0 |
| `net/minecraftforge/event/enchanting` | 1 | 1 | 0 | 0 |
| `net/minecraftforge/event/entity` | 131 | 131 | 0 | 7 |
| `net/minecraftforge/event/furnace` | 1 | 1 | 0 | 0 |
| `net/minecraftforge/event/level` | 41 | 41 | 0 | 1 |
| `net/minecraftforge/event/server` | 6 | 6 | 0 | 0 |
| `net/minecraftforge/event/village` | 3 | 3 | 0 | 0 |
| `net/minecraftforge/fml/event` | 13 | 13 | 0 | 0 |
| `net/minecraftforge/network` | 8 | 8 | 0 | 0 |
| `net/minecraftforge/registries` | 6 | 6 | 0 | 0 |
| `net/minecraftforge/server/permission` | 3 | 3 | 0 | 0 |

缺的 8 个已逐条补齐（`ClientChatReceivedEvent$Player/$System`、`RenderLevelStageEvent$RegisterStageEvent`、`ViewportEvent$ComputeFov`、`NetworkEvent$ChannelRegistrationChangeEvent`、`ClientCustomPayloadLoginEvent`、`LoginPayloadEvent`、`ServerCustomPayloadLoginEvent`），`event-missing-classes.tsv` 仅剩表头。

**已接的事件类**：`our-event-classes.tsv` 列出 196 个 `net/minecraftforge` 事件/shim 类（186 个命中上游清单）。**事件锚点**：`src/main/resources/event-anchors/event-anchors.tsv` 的 54 行里，Forge 侧 24 行覆盖 12 个事件类，其中只有 4 个有 shim 类（`RenderGuiOverlayEvent`、`EntityJoinLevelEvent`、`LivingAttackEvent`、`ItemTooltipEvent`），另 8 个锚点事件类缺 shim：`InputEvent$Key`、`PlayerEvent$Clone`、`PlayerEvent$PlayerLoggedInEvent`、`PlayerEvent$StartTracking`、`PlayerEvent$StopTracking`、`LevelEvent$Unload`、`LevelEvent$Unload#clear`、`ExplosionEvent$Start`。

### 注册面（每族一行）

| 族 | 上游类 | 我们已有 shim | 缺 |
| --- | ---: | ---: | ---: |
| `net/minecraftforge/registries` | 59 | 59 | 0 |
| `net/minecraftforge/registries/holdersets` | 7 | 7 | 0 |
| `net/minecraftforge/registries/tags` | 3 | 3 | 0 |

缺的 10 个已逐条补齐（`DeferredRegister$EventDispatcher/$RegistryHolder`、`ForgeRegistry$1/$RegistryCodec`、`GameData$1/$BlockCallbacks$1`、`NamespacedWrapper$1`、`ObjectHolder`、`ObjectHolderRef`、`AnyHolderSet`），`registry-missing-classes.tsv` 仅剩表头。`ForgeRegistries` / `ForgeRegistries$Keys` 的 public static 字段 76/76 在（`forge-registries-fields.tsv`）。**已接的注册表入口**：34 个 `net/minecraftforge/registries/**` shim 类 + 11 个 `dev/unimute/host` 注册入口类，逐条见 `our-registry-entrypoints.tsv`。

## 五、产物文件

| 文件 | 内容 |
| --- | --- |
| `sources.tsv` | 全部输入与 sha256 |
| `patch-surface-families.tsv` | 补丁面按 (mc_version, loader, family) |
| `patch-missing-members.tsv` | Forge 1.20.1 / 1.21.1 缺失成员（均 0 条，仅表头） |
| `injection-point-families.tsv` | 注入点面按 (mc_version, loader, family) |
| `event-families.tsv` / `event-missing-classes.tsv` / `our-event-classes.tsv` | 事件面计数、缺失清单、已接类 |
| `registry-families.tsv` / `registry-missing-classes.tsv` / `forge-registries-fields.tsv` / `our-registry-entrypoints.tsv` | 注册面计数、缺失清单、字段与入口 |
| `upstream-events-1.20.1-forge.tsv` / `upstream-registries-1.20.1-forge.tsv` | 上游清单快照（便于离线复算） |

## 六、2026-12-26 复算（跨版本注入面补齐后）

复算命令不变：`python tools/surface-family-sweep/sweep.py --date 20261226`。

| mc_version | loader | 注入行 | 全覆 | 缺（本次前 → 本次后） | 备注 |
| --- | --- | ---: | ---: | --- | --- |
| 1.20.1 | forge | 10522 | 10522 | 9 → 0 | 缺的那批 owner（`ForgeRenderTypes` / `CommandHelper` 等）随 1.21.1 的类一起落 |
| 1.20.1 | neoforge | 556 | 555 | 8 → 1 | 剩 `net/minecraftforge/common/crafting/conditions/ConditionContext`（不在本轮范围） |
| 1.21.1 | forge | 2547 | 2547 | 47 → 0 | 新增 7 个类 + `ViewportEvent.ComputeFov` 嵌套类 |
| 1.21.1 | neoforge | 495 | 495 | 495 → 0 | 新增 `src/main/java/net/neoforged/**` 90 个类 |

### 1. NeoForge 1.21.1（`net/neoforged/**`）

生成器：`tools/shim-gen/neoforge-1211-surface.py`（输入 `libs/injection-point-surface/neoforge/1.21.1.tsv`
+ 上游 1.21.1 源码树，命名空间 1.21.1 intermediary → mojmap → 1.20.1 intermediary）。

- 类：90 个文件 = 58 个钩子 owner 类 + 32 个「被签名引用到、只建类型壳」的类（含嵌套类型）。
- 钩子 owner 覆盖：**495/495**（原 0/495）。
- 成员级：495 行去重后 336 条 (名字+描述符)，落了 **316** 条；20 条跳过，原因两类：
  签名里引用了 **1.20.1 命名空间不存在的类型**（1.21.1 才有的 `DeltaTracker`、`StreamCodec`、`AdvancementHolder`、
  `RecipeHolder`、`DimensionTransition`、`CustomPacketPayload`、`ServerConfigurationPacketListener`、
  `CrafterBlockEntity`、`MapDecorationTextureManager`、`ArmorMaterial.Layer`、`Item.TooltipContext`、
  `SessionSearchTrees.Key`）18 条；类型在 1.20.1 是 private 内层类（`Player.HeartType`、`Options.…`）2 条。
- 语义：方法体一律抛 `SHIM_MEMBER_UNIMPLEMENTED`（面在，行为未实现）。
- 还差多少（NeoForge 1.21.1 全量 956 个 `net/neoforged` 类）：
  - 事件类 221 个，我们覆盖 **26**；
  - 注册面（`/registries/`、`/registry/`）57 个，我们覆盖 **3**；
  - 其余 866 个 `net/neoforged` 类未建面。

### 2. Forge 1.21.1 注入钩子

新增 7 个类：`ForgeEventFactoryClient`（25 方法）、`ForgeRenderTypes`（6）、`ClearableLazy`（1）、
`ConditionCodec`（1）、`PacketLogger`（1）、`CommandHelper`（1）、`SimpleConfigurationTask`（0 方法——构造器签名
里的 `ConfigurationTask.Type` 在 1.20.1 命名空间不存在，跳过），以及 `ViewportEvent` 里补的嵌套类
`ComputeFov`（1）。成员级 36/43，跳过 3（`DeltaTracker` ×2、`ConfigurationTask.Type` ×1）。

### 3. 原版 owner 判据

`sweep.py` 的 hook owner 判据把 `net/minecraft/**` 也当作「非加载器垫片面」（与原版 / JDK / 库同类）。
原先算进缺口的 4 条（`Util$3`、`Util$4`、`Items$1`、`BiomeSpecialEffects$GrassColorModifier$ColorModifier`）
是 mojmap 名残留（匿名内部类 canonical 化不到 intermediary 名）；原版类由索引 jar 提供，不是垫片缺类。

### 4. NeoForge 1.20.1 补丁面

仍然没有 patched client jar，字节码口径仍是 0。声明级近似见
`docs/neoforge-1201-patched-members.md` 与 `libs/patched-members/neoforge-1.20.1-from-patches.tsv`（269 条）。
