# 45 件真实制品 · 逐件阻断档案（第一轮）

> **口径**：`docs/acceptance-definition.md` 的「真通过」判据；机检器 `docs/acceptance/check-true-pass.sh`。
> **一份制品只有同时满足**：`--run` 到装载完成点、`PASS`、`artifact … gaps=0`、逐模组 `gaps=0`、退出码 0、无崩溃、本件有自己的证据行，才算真通过。

## 读数抬头（少了这六项就不算证据）

| 项 | 值 |
| --- | --- |
| `git rev-parse HEAD` | `428f3397b5b97beec8801efca6e8fac371072fb4` |
| loader jar sha256 | `4d81aede32a666e982acb6ca751bc3cb34927f475a1955a6930e1b676a43d595` |
| host jar sha256 | `32ff17da07ee71e348ddec538de03bc8273ccef2b3372083d3dc648895624a45`（`vanilla-1.20.1-client.jar`） |
| mappings sha256 | `d725f882fa627d7353354fe208ba577b11edb6dd306a3f5c1f9c22b96f010176`（official→mojmap→intermediary） |
| 版本 json sha256 | `38b9d056dcfde60030f4cfebf168b76e1ad873366fdb03b715bb94ae0bb2fb1d`（1.20.1，64 条可解析库） |
| 库根 | `~/.capy/work/mcver/libraries`（按版本 json 的 maven 相对路径重建，64 件；**扁平的库目录会解析成 0 条**，实测过一次） |
| 语料清单 sha256 | `65a19912a94d58bd17b089c64de73798020649dcd5eacdf153c6f26ae0244009`（`scripts/corpus-1201.tsv`，45 件） |

## 结论

**真通过 0 / 45。** 一次都没有到过「零缺口 + 有证据行」。这个零不是数出来的，是
`check-true-pass.py` 逐件对 45 份日志跑出来的（`total 45 true_pass 0`）。

| 判决 | 件数 |
| --- | --- |
| 真通过 | **0** |
| 不算通过：有缺口（PARTIAL） | 35 |
| 不算通过：被拒（REFUSED） | 6 |
| 不算通过：无证据行（NO_EVIDENCE） | 4 |
| 没跑起来 | 0 |

**0 不是坏消息，是唯一的坏消息被量出来了**：在此之前的报表里，`PLAN_OK` 有 4 件、`PASS(load)` 有若干，
而装载面一件都没有——两个词之间差的正是「跑了没有、有没有证据」。

## 逐件档案（45 行）

| 件名 | 量它的组 | 判决 | 停在哪一步 | 阻断码 / 缺口 | 归属 | 要谁改 |
| --- | --- | --- | --- | --- | --- | --- |
| solmaid-1.1.1-1.20.1.jar | maid | 不算通过（无证据行） | 预检（注入面未评估） | -；gaps=0 | 待量（注入面未评估） | 本线程（下一轮补量） |
| touhoulittlemaid-1.5.3-forge+mc1.20.1.jar | maid | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=3；码：touhou_little_maid:MIXIN_TARGET_MEMBER_UNRESOLVED,touhou_little_maid:MIXIN_PLUGIN_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| True_POWER_of_Maid-1.20.1-1.2.3.jar | maid | 不算通过（有缺口） | 预检（注入面未评估） | ENVIRONMENT/DEPENDENCY_MISSING；gaps=3 | 非我方（缺件/不正常依赖） | 语料/安装侧 |
| create-1.20.1-6.0.8.jar | create-forge | 不算通过（有缺口） | 注入装配 | LOADER_DEFECT/MIXIN_REQUIRED_TARGET_UNRESOLVED；gaps=17 | 我方债（归因错） | UNIM-331 |
| Steam_Rails-1.7.3+forge-mc1.20.1.jar | create-forge | 不算通过（有缺口） | 注入装配 | LOADER_DEFECT/MIXIN_REQUIRED_TARGET_UNRESOLVED；gaps=113 | 我方债（归因错） | UNIM-331 |
| create-fabric-6.0.8.1+build.1744-mc1.20.1.jar | create-fabric | 不算通过（有缺口） | 预检（注入面未评估） | ENVIRONMENT/DEPENDENCY_MISSING（缺 fabric-api）；gaps=189 | 量法缺陷（本线程） | 本线程：并入闭包重跑 |
| createaddition-fabric+1.20.1-1.3.4.jar | create-fabric | 不算通过（有缺口） | 预检（注入面未评估） | ENVIRONMENT/DEPENDENCY_MISSING（缺 fabric-api）；gaps=3 | 量法缺陷（本线程） | 本线程：并入闭包重跑 |
| embeddium-0.3.31+mc1.20.1.jar | render | 不算通过（有缺口） | 注入装配 | -；gaps=6；码：embeddium:METADATA_KEY_UNSUPPORTED,embeddium:MIXIN_PLUGIN_UNSUPPORTED,rubidium:METADATA_KEY_UNSUPPORTED,rubidium:MIXIN_PLUGIN_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| iris-1.7.6+mc1.20.1.jar | render | 不算通过（有缺口） | 注入装配 | -；gaps=30；码：iris:MIXIN_INJECTOR_UNSUPPORTED,iris:MIXIN_REQUIRE_COUNT_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| oculus-mc1.20.1-1.8.0.jar | render | 不算通过（有缺口） | 注入装配 | -；gaps=59；码：oculus:MIXIN_TARGET_MEMBER_UNRESOLVED,oculus:MIXIN_REQUIRE_COUNT_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| sodium-fabric-0.5.13+mc1.20.1.jar | render | 不算通过（有缺口） | 注入装配 | -；gaps=6；码：sodium:METADATA_KEY_UNSUPPORTED,sodium:MIXIN_PLUGIN_UNSUPPORTED,fabric-rendering-fluids-v1:METADATA_KEY_UNSUPPORTED,fabric-resource-loader-v0:METADATA_KEY_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| appleskin-fabric-mc1.20.1-2.5.2.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=4；码：appleskin:ENTRYPOINT_SLOT_UNKNOWN,appleskin:METADATA_KEY_UNSUPPORTED,cloth-config:ENTRYPOINT_SLOT_UNKNOWN | 我方债（能力缺口） | UNIM-331 |
| architectury-9.2.14-forge.jar | overall | 不算通过（拒绝） | 预检（重名） | MOD_ID_DUPLICATE（同 modId 两条加载器线同组）；gaps=2 | 量法缺陷（本线程） | 本线程：按 --ns 拆线重跑 |
| architectury-9.2.14-fabric.jar | overall | 不算通过（拒绝） | 预检（重名） | MOD_ID_DUPLICATE（同 modId 两条加载器线同组）；gaps=15 | 量法缺陷（本线程） | 本线程：按 --ns 拆线重跑 |
| BadOptimizations-3.0.1-1.20.1.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=6；码：badoptimizations:MIXIN_INJECTOR_UNSUPPORTED,badoptimizations:MOD_METADATA_DESCRIPTOR_SUPERSEDED | 我方债（能力缺口） | UNIM-331 |
| balm-forge-1.20.1-7.3.44.jar | overall | 不算通过（无证据行） | 预检（注入面未评估） | -；gaps=0 | 待量（注入面未评估） | 本线程（下一轮补量） |
| Botania-1.20.1-456-FABRIC.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=26；码：botania:ENTRYPOINT_SLOT_UNKNOWN,botania:MIXIN_REQUIRE_COUNT_UNSUPPORTED,reach-entity-attributes:MIXIN_REQUIRE_COUNT_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| c2me-fabric-mc1.20.1-0.2.0+alpha.11.18.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=84；码：c2me-base:MIXIN_TARGET_MEMBER_UNRESOLVED,c2me-base:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-client-uncapvd:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-client-uncapvd:MIXIN_PLUGIN_UNSUPPORTED,c2me-fixes-chunkio-threading-issues:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-fixes-chunkio-threading-issues:MIXIN_PLUGIN_UNSUPPORTED,c2me-fixes-general-threading-issues:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-fixes-general-threading-issues:MIXIN_PLUGIN_UNSUPPORTED,c2me-fixes-worldgen-threading-issues:MIXIN_REQUIRE_COUNT_UNSUPPORTED,c2me-fixes-worldgen-threading-issues:MIXIN_TARGET_WILDCARD_UNSUPPORTED,c2me-fixes-worldgen-vanilla-bugs:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-fixes-worldgen-vanilla-bugs:MIXIN_PLUGIN_UNSUPPORTED,c2me-notickvd:MIXIN_REQUIRE_COUNT_UNSUPPORTED,c2me-notickvd:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-opts-allocs:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-opts-allocs:MIXIN_PLUGIN_UNSUPPORTED,c2me-opts-chunk-access:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-opts-chunk-access:MIXIN_PLUGIN_UNSUPPORTED,c2me-opts-chunkio:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-opts-chunkio:MIXIN_PLUGIN_UNSUPPORTED,c2me-opts-math:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-opts-math:MIXIN_PLUGIN_UNSUPPORTED,c2me-opts-scheduling:MIXIN_REQUIRE_COUNT_UNSUPPORTED,c2me-opts-scheduling:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-opts-worldgen-general:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-opts-worldgen-general:MIXIN_PLUGIN_UNSUPPORTED,c2me-opts-worldgen-vanilla:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-opts-worldgen-vanilla:MIXIN_PLUGIN_UNSUPPORTED,c2me-rewrites-chunk-serializer:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-rewrites-chunk-serializer:MIXIN_PLUGIN_UNSUPPORTED,c2me-rewrites-chunkio:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-rewrites-chunkio:MIXIN_PLUGIN_UNSUPPORTED,c2me-server-utils:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-server-utils:MIXIN_PLUGIN_UNSUPPORTED,c2me-threading-chunkio:MIXIN_INJECTOR_UNSUPPORTED,c2me-threading-chunkio:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-threading-lighting:MIXIN_CONFIG_PARENT_UNSUPPORTED,c2me-threading-lighting:MIXIN_PLUGIN_UNSUPPORTED,c2me-threading-worldgen:MIXIN_TARGET_SELECTOR_NAMESPACE_UNKNOWN,c2me-threading-worldgen:MIXIN_CONFIG_PARENT_UNSUPPORTED,mixinextras:MIXIN_PLUGIN_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| cloth-config-11.1.136-forge.jar | overall | 不算通过（无证据行） | 预检（注入面未评估） | -；gaps=0 | 待量（注入面未评估） | 本线程（下一轮补量） |
| continuity-3.0.0+1.20.1.forge.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=3；码：continuity:MOD_METADATA_DESCRIPTOR_SUPERSEDED,continuity:ENTRYPOINT_SLOT_UNKNOWN | 我方债（能力缺口） | UNIM-331 |
| curios-forge-5.14.1+1.20.1.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=3；码：curios:MIXIN_TARGET_MEMBER_UNRESOLVED | 我方债（能力缺口） | UNIM-331 |
| entityculling-forge-1.12.2-mc1.20.1.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=4；码：entityculling:MIXIN_REQUIRE_COUNT_UNSUPPORTED,entityculling:MIXIN_TARGET_MEMBER_UNRESOLVED | 我方债（能力缺口） | UNIM-331 |
| fabric-api-0.92.12+1.20.1.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=27；码：fabric-blockrenderlayer-v1:MIXIN_TARGET_WILDCARD_UNSUPPORTED,fabric-data-attachment-api-v1:MIXIN_INJECTOR_UNSUPPORTED,fabric-entity-events-v1:METADATA_KEY_UNSUPPORTED,fabric-entity-events-v1:MIXIN_INJECTOR_UNSUPPORTED,fabric-game-rule-api-v1:MIXIN_TARGET_MEMBER_UNRESOLVED,fabric-lifecycle-events-v1:METADATA_KEY_UNSUPPORTED,fabric-networking-api-v1:MIXIN_REQUIRE_COUNT_UNSUPPORTED,fabric-object-builder-api-v1:MIXIN_INJECTOR_UNSUPPORTED,fabric-object-builder-api-v1:MIXIN_TARGET_WILDCARD_UNSUPPORTED,fabric-renderer-indigo:MIXIN_PLUGIN_UNSUPPORTED,fabric-renderer-indigo:MIXIN_TARGET_WILDCARD_UNSUPPORTED,fabric-rendering-fluids-v1:METADATA_KEY_UNSUPPORTED,fabric-rendering-v1:MIXIN_TARGET_WILDCARD_UNSUPPORTED,fabric-resource-loader-v0:METADATA_KEY_UNSUPPORTED,fabric-tag-api-v1:MIXIN_INJECTOR_UNSUPPORTED,fabric-tag-api-v1:METADATA_KEY_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| fabric-language-kotlin-1.14.2+kotlin.2.4.21.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=1；码：fabric-language-kotlin:LANGUAGE_ADAPTER_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| FarmersDelight-1.20.1-1.3.4.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=2；码：farmersdelight:MIXIN_INJECTOR_UNSUPPORTED,farmersdelight:MIXIN_TARGET_MEMBER_UNRESOLVED | 我方债（能力缺口） | UNIM-331 |
| geckolib-forge-1.20.1-4.8.6.jar | overall | 不算通过（拒绝） | 预检（重名） | MOD_ID_DUPLICATE（同 modId 两条加载器线同组）；gaps=0 | 量法缺陷（本线程） | 本线程：按 --ns 拆线重跑 |
| geckolib-fabric-1.20.1-4.8.6.jar | overall | 不算通过（拒绝） | 预检（重名） | MOD_ID_DUPLICATE（同 modId 两条加载器线同组）；gaps=10 | 量法缺陷（本线程） | 本线程：按 --ns 拆线重跑 |
| indium-1.0.36+mc1.20.1.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=1；码：indium:MIXIN_TARGET_WILDCARD_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| Jade-1.20.1-Forge-11.13.3.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=2；码：jade:MIXIN_TARGET_MEMBER_UNRESOLVED | 我方债（能力缺口） | UNIM-331 |
| jei-1.20.1-fabric-15.75.0.243.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=4；码：jei:ENTRYPOINT_SLOT_UNKNOWN,jei:MIXIN_INJECTOR_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| journeymap-forge-1.20.1-6.0.8.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=2；码：journeymap:MIXIN_REQUIRE_COUNT_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| krypton-0.2.3.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=2；码：krypton:MIXIN_INJECTOR_UNSUPPORTED,krypton:MIXIN_PLUGIN_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| lithium-fabric-mc1.20.1-0.11.4.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=15；码：lithium:MIXIN_INJECTOR_UNSUPPORTED,lithium:MIXIN_REQUIRE_COUNT_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| modernfix-forge-5.28.9+mc1.20.1.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=75；码：modernfix:MIXIN_INJECTOR_UNSUPPORTED,modernfix:MIXIN_REQUIRE_COUNT_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| modmenu-7.2.2.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=4；码：modmenu:ENTRYPOINT_SLOT_UNKNOWN,fabric-lifecycle-events-v1:METADATA_KEY_UNSUPPORTED,fabric-resource-loader-v0:METADATA_KEY_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| Patchouli-1.20.1-85-FORGE.jar | overall | 不算通过（拒绝） | 预检（重名） | MOD_ID_DUPLICATE（同 modId 两条加载器线同组）；gaps=0 | 量法缺陷（本线程） | 本线程：按 --ns 拆线重跑 |
| Patchouli-1.20.1-85-FABRIC.jar | overall | 不算通过（拒绝） | 预检（重名） | MOD_ID_DUPLICATE（同 modId 两条加载器线同组）；gaps=1 | 量法缺陷（本线程） | 本线程：按 --ns 拆线重跑 |
| Placebo-1.20.1-8.6.3.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=3；码：placebo:MIXIN_REQUIRE_COUNT_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| PuzzlesLib-v8.1.36-1.20.1-Forge.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=2；码：puzzleslib:MIXIN_PLUGIN_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| sodium-extra-0.5.9+mc1.20.1.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=1；码：sodium-extra:MIXIN_PLUGIN_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| supplementaries-1.20-3.1.45-fabric.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=47；码：supplementaries:MIXIN_INJECTOR_UNSUPPORTED,supplementaries:ENTRYPOINT_SLOT_UNKNOWN,mixinextras:MIXIN_PLUGIN_UNSUPPORTED,mixinsquared:MIXIN_PLUGIN_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| trinkets-3.7.2.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=4；码：trinkets:ENTRYPOINT_SLOT_UNKNOWN,cardinal-components-entity:MIXIN_TARGET_WILDCARD_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| waystones-forge-1.20.1-14.1.21.jar | overall | 不算通过（无证据行） | 预检（注入面未评估） | -；gaps=0 | 待量（注入面未评估） | 本线程（下一轮补量） |
| xaerominimap-forge-1.20.1-26.6.0.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=4；码：xaerominimap:MIXIN_PLUGIN_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |
| yet_another_config_lib_v3-3.6.6+1.20.1-fabric.jar | overall | 不算通过（有缺口） | 预检（注入面未评估） | -；gaps=3；码：yet_another_config_lib_v3:MOD_METADATA_DESCRIPTOR_SUPERSEDED,mixinextras:MIXIN_PLUGIN_UNSUPPORTED | 我方债（能力缺口） | UNIM-331 |

## 分组小结（一组一结论，不许合成一个总数）

| 组 | 件数 | 结论 | 卡在哪 |
| --- | --- | --- | --- |
| `create-forge` | 2 | 两件都 `PASS` 但 gaps=17 / 113；整组因 `LOADER_DEFECT/MIXIN_REQUIRED_TARGET_UNRESOLVED` 判 `REFUSED` | 归因错（W6）+ MixinExtras（W2） |
| `create-fabric` | 2 | 两件 `PASS`，gaps=189 / 3；整组 `REFUSED`（30 条结构性缺件） | 量法缺 fabric-api（本线程修，见下） |
| `maid` | 3 | TLM gaps=3；真Power 缺 3 个必需依赖（语料里没有）；solmaid 无证据行 | W1 / W3；一条非我方 |
| `render` | 4 | 四件 `PASS` 但 gaps=6 / 30 / 59 / 6；整组 `REFUSED code=UI_LAUNCH_CHOICE_UNAVAILABLE` | W1 / W2 / W4 / W11 |
| `overall` | 34 | 整组 `REFUSED`：`patchouli`、`architectury`、`geckolib` 三对 Forge/Fabric 同 modId（`MOD_ID_DUPLICATE`） | 量法缺陷（同组不许放两条加载器线） |

**没有一组走到「执行」这一步。** 产品当前的语义是：集合里只要有一件被拒，注入面整组不评估（`surface=skipped`）、
入口点一条都不执行。所以「真通过」在今天不只是「有缺口」，而是**根本到不了装载完成点**——这条本身就是 W10。

## 量法缺陷（本线程自己造成的，不算产品结论）

1. **扁平库目录 → `libs=0`**：`--libraries` 必须是 maven 布局（`<group>/<artifact>/<version>/<file>.jar`）。
   第一次探针用扁平目录，`host-index coverage=INCOMPLETE libs=0 declared=64 resolved=0`，会把它读成「类不存在」。
2. **`create` 两条加载器线同组**：Forge 与 Fabric 两件都声明 `modId=create`，同装必 `MOD_ID_DUPLICATE`。已拆组。
3. **`create-fabric` 子组缺 `fabric-api`**：`team_reborn_energy` 要 `fabric-transfer-api-v1`，30 条结构性 `DEPENDENCY_MISSING`。
   重跑时必须把闭包（`docs/acceptance/closure.py` 产出）并进去。
4. **`overall` 组三对同 modId**：`patchouli`、`architectury`、`geckolib` 各有 Forge/Fabric 两件。下一轮按 `--ns mojmap|intermediary` 拆成两条加载器线量。

## 本轮未做完的部分（下一轮补）

1. **`overall` 34 件与 `create-fabric` 2 件需要按加载器线（`--ns mojmap|intermediary`）重跑**：
   本轮这两组各自被「同一 modId 的两条加载器线」与「缺 fabric-api」污染，它们的 `gaps` 只能作下界。
2. **执行面一次都没走到**：产品语义是「集合里有一件被拒就整组不评估注入面、不执行入口点」，
   所以本轮没有任何一件产生 `executed` 行。它既是 W10，也是「真通过 = 0」的直接原因。
3. 2026-12-21 15:44 主导者令：本机不再起任何 Java（一次性统一构建前）。此后所有需要编译/运行才能确认的
   结论一律标「待统一构建验证」，不再自起进程。

## 与工单的关系

逐件行里的「阻断码」按根因聚类成 11 条工单，见 [`docs/acceptance/work-orders-round1.md`](acceptance/work-orders-round1.md)。
其中 **W1 / W2 / W3 / W4 / W5 / W6 / W7 / W8 / W9 / W10 / W11** 给 UNIM-331；
「量法缺陷」四条留在本线程，下一轮先修量法再出数。
