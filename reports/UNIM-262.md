# UNIM-262 整树十红收口

基线 `2b068eac2`，中途并入 `9d43ef480`（第十条只在这一棵上出现）。十条红在本机用 javac 编译 +
JUnit 5 手搭 runner 复现，逐条判法如下。
所有改动都在一条分支上，**只动本九条需要的文件**（未碰 `inject/**`）。

## 逐条：旧期望 → 新期望 → 证据

| # | 用例 | 判法 | 旧期望 | 新期望 | 证据 |
| --- | --- | --- | --- | --- | --- |
| 1 | `TestSurfacePartitionTest#ratchetNeverShrinks` | 基线该降 | `net/minecraft` 包登记 6 个文件 | 5 个（用 `tools/gen-test-ratchet.sh` 重算，全仓只降这一处） | `e5970666a` 删掉影子桩 `src/test/java/net/minecraft/class_2350.java`（它 Shadow 掉原版真类 → `NoSuchMethodError: class_2350.values()`），并新增 `TestStubsMustNotShadowTheVanillaJarTest` 禁止同类桩 |
| 2 | `HostIndexSourceTest#libraryClassesJoinTheHostIndex` | 期望过期 | `index.size()==2`（只有宿主 + 库） | 查 `a.A`/`b.B` 各自在场 + `shim.source … state=present`；来源侧计数仍钉在日志行 `indexed=2` | `8f153a3d0` 让 `LoaderMain.intermediaryIndex` 末尾调 `withOwnShimFace()`，垫片面（本机 1022 个类）并入同一份索引，`size()` 不再是「宿主 + 库」 |
| 3 | `StartupSummaryLinesTest#startupSummaryPrintsShimDemandAsPendingInsteadOfAZeroCoverage` | 期望过期 | 启动路径必须印 `shim.demand.pending … reason=index.has-no-shim-source` 且全输出不许出现 `cov=` | 该方法改为**直接对报告侧**断言 pending 档（`ShimDemandReport.coverageLines(Optional.empty(), demand)`：只有 pending 一行、带 reason、无 `cov=`）；启动路径那一侧由新增用例 `startupSummaryPrintsTheShimDemandWithItsCoverageOnceTheSourceIsCollected` 断言 `shim.face.classes … state=present` + `shim.demand classes=` + `cov=` | `8f153a3d0` 把垫片源接进启动路径后，缺席分支在正常装配下走不到（实测输出 `shim.face.classes=1022 state=present` / `shim.demand classes=3 … cov=0.0000`），原断言只剩「永远没被执行过」 |
| 4 | `ViewTargetMirrorTest#absentClassGivesTheSameCodeAndAttributionOnBothSides` | 期望过期 | 两侧都是 `MIXIN_TARGET_CLASS_UNRESOLVED`（镜像侧传 `COMPLETE`） | 两侧同输入：镜像侧改传 `UNKNOWN`，同码 `MIXIN_TARGET_COVERAGE_UNPROVEN`、同归因、同条款，且产品侧 detail 留 `degraded-from=` 与被查类名 | `8f153a3d0`：`viewForIndexContents()` 由硬编码 `COMPLETE` 改成按 `coverageFor(targetClass)` 取证据；一只裸宿主 jar 没有库清单/provenance，产品侧就是「未证」，给镜像传 `COMPLETE` 等于拿我们并不具备的凭据要求产品判「模组有罪」 |
| 5 | `SlotClaimDeclaredByTest#twoMixinsOfTheSameModDeclaringOneMemberCarryDifferentDeclaredBy` | 夹具过期 | 两条 Mixin 都用 `OVERWRITE` | 两条都用 `INJECT`，`declaredBy` 断言一字不改 | `8315a296e`「同一制品里两条 `@Overwrite` 撞同一个插槽，预检当场拒」——夹具落进了新禁形态；appleskin 的形态本来就是两条 Mixin 各注入一次 |
| 6 | `ClassAbsenceNamespaceTest#intermediaryTargetAgainstAnOfficialKeyedIndexIsReportedAsWiringNotAbsence` | 期望过期 | `MIXIN_TARGET_CLASS_UNRESOLVED` | `MIXIN_TARGET_COVERAGE_UNPROVEN` + 归因 `LoaderInternal` + detail 留 `degraded-from=MIXIN_TARGET_CLASS_UNRESOLVED`；`official = epq` / `接线问题` / 不许说「映射表里也没有」三条原断言保留 | 同 #4 的 `8f153a3d0`。旧码 `CLASS_UNRESOLVED` 在 `AttributionTable` 里是「视野完整 → 模组缺陷」，而这份夹具没有任何覆盖凭据 |
| 7 | `IndexSourceDimensionTest#classWithNoSourceIsAbsentAndItsCoverageIsNotComplete` | 期望过期（+ 补正例） | `MIXIN_TARGET_CLASS_UNRESOLVED` | `MIXIN_TARGET_COVERAGE_UNPROVEN` + `degraded-from=`；**新增** `aClassAbsentFromAFullyAttestedIndexStaysAClassUnresolved`：同一夹具补上「产物自报并进 1 条库 + 制品类表」，缺席回到 `CLASS_UNRESOLVED` / `MOD_DEFECT` 且无降级留痕 | 同上。新判据不是「一律降级」：唯一变量是 `coverageFor` 的输入，两档都钉住 |
| 8 | `JarInjectionTargetProjectionTest#registryWithoutProjectionRefusesTheIntermediaryTarget` | 期望过期 | `MIXIN_TARGET_CLASS_UNRESOLVED` | `MIXIN_TARGET_COVERAGE_UNPROVEN` + `degraded-from=`；「没有投影时同一目标照旧被拒」这一半不变 | 同上（`new JarInjectionTargetRegistry(index)` 的覆盖度是 UNKNOWN） |
| 9 | `PlayerFacingCopyVoiceTest#everyProductLiteralSpeaksInThirdPerson` | 产品错 | 9 处产品字面量带第一人称 | 主语改「加载器」：`DashboardBucket`/`DashboardCensus`/`ReloadListeners`(2)/`TableVerify`(2)/`RegistrationUniqueness`/`JarInjectionTargetRegistry`(5)/`MixinPreflight`(2) | 闸门自身（`358cc81e4` 起的机器闸门）点名；新文案来自 `4cd179938`、`8f153a3d0`、`8e2ca614c` 之后新增的日志/报表字符串 |
| 10 | `ProfileSpecsLoaderLinesTest#aBrokenKnownLineIsRefusedInsteadOfBecomingAnEmptyDefault` | 期望过期 | `assertThrows(IllegalArgumentException.class, …)` | 钉具体拒绝类型 `ProfileSpecs.ProfileRejected`，并核信息点名档案版本、`getCause()` 仍是底层 `IllegalArgumentException` | `02715ac82`「档案信封的 formatVersion 真的读一次」把「档案读不成」包成 `ProfileRejected extends IllegalStateException`（带版本/文件/原因/信封格式建议）。**结局没变：仍然是拒，不是空默认**；变的是拒绝类型更具体，用 `IllegalArgumentException` 去断言反而放过了新类型 |

## 三桶取值 `我方债 → 加载器债`

`DashboardBucket.OUR_DEBT` 的产物取值是**报表字段值**，`tools/batchload/{batchload,buckets,test_buckets}.py` 与
`tools/batchload/README.md` 按字面量读它；本笔同步改两边（python 用例 5/5 通过），不留「产物新值、脚本旧值」。

## 验证

- 九条用例所在 9 个类：**34 条全绿**（`HostIndexSource` 3 / `StartupSummary` 3 / `ViewTargetMirror` 2 /
  `SlotClaimDeclaredBy` 2 / `ClassAbsenceNamespace` 2 / `IndexSourceDimension` 5 / `JarInjectionTargetProjection` 4 /
  `TestSurfacePartition` 6 / `PlayerFacingCopyVoice` 7）。
- 相邻回归：`ShimSourceCoverageTest`、`ShimSourcePresenceTest`、`ShimCoverageDemandTest`、`ShimCoverageUpgradeTest`、
  `CoverageUnprovenTest`、`CoverageRequiresArtifactTableTest`、`HostIndex*CoverageTest`(4)、`ExclusiveSlotSelfConflictTest`、
  `ExclusiveSlotWitnessTest`、`MixinPreflightTest`、`ViewTargetAttributionTest`、`ViewTargetCoverageUnprovenTest`、
  `LibrarySetAttributionTest`、`ReloadListenerMergeTest`、`RefusalsCoverageAttributionTest`、`AttributionTableTest`、
  `CodeLabelCoverageTest`、`CodeTableReconciliationTest`、`DashboardBucketThreeWayTest`、
  `MixinRequiredTargetAttributionTest`：**111 条全绿**。
- 本机不跑 gradle；编译校验用 `javac`（1219 个主源文件 + 900 个测试文件，0 error），测试用 JUnit 5 Launcher 直接跑。
- 全量：**3639 条 / 3564 通过 / 56 失败 / 1 跳过**。56 条里没有一条落在这十条的邻域，逐类核对过：
  真实语料未落盘（`CORPUS_ABSENT`）、`build/mojang-inputs/**` 未取（`fetch-mojang-inputs.sh` 的产物）、
  `ContractShippingTest` 三条要 classpath 上有 `contracts/clauses.json`（手搭 runner 的 classpath 没挂
  `src/main/resources`）、`build/version-stamp`（gradle 才产）等——都是本机环境的缺席，不是代码回归。
  同一棵树上改前 58 红、改后 56 红，差额正是这十条里的两条记账红。

## PR 上暴露出来的下一条红（不属于这十条，需另派）

`#1186` 的 CI 第一次跑到 `Smoke: the bundled loader judges a real artifact set` 这一步（此前各分支都死在
测试步骤，走不到这里），它红在：

```
ERROR 加载器自身崩溃: [INTERNAL_DEFECT] …
崩在=dev.unimute.host.patch.ForgePatchMembers.validateProvenance(ForgePatchMembers.java:515)
原因=PATCH_PROVENANCE_MISMATCH: donor provenance 与本版判据不符：
     generator.class.sha256 expected=c195f3e9… actual=a2145c8b…
```

同一份源码、三套工具链三个指纹（本机 21 上 `33a02db5…`、CI 上 `c195f3e9…`、资产里记的 `a2145c8b…`），
说明 `ForgePatchDonorMain#generatorFingerprint()` 取的「生成器身份」**随编译器变**——它只剥了
SourceFile 与行号表。后果不是指纹过期，是这条判据在任何第二套工具链上都不可能满足。
处置超出本线（`host/patch/**` + `libs/patch-donors/**` + `scripts/mojang-inputs.tsv`），已单独报给主导者。

## 冻结

`contracts/test-ratchet.json` 用仓里生成器重算（`tools/gen-test-ratchet.sh`，全仓只降 `net/minecraft` 一处），
冻结清单/锚/链的哈希由 `ContractFreezerMain` 重算（见紧随其后的 `freeze:` 提交）。
