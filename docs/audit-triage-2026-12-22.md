# 审计 109 未裁定 + 36 回归：逐条分类（2026-12-22）

**只做分类，不改产品代码。** 输入是交付包 `01-问题表/数据/缺口-审计未裁定.tsv`（109 行）与
`审计-回归36条.tsv`（36 行），去重后 **122 个不同键**；基线树 `review/arch-audit` = `4deb19383`。

## 证据是怎么来的

| 步骤 | 命令 | 结果 |
| --- | --- | --- |
| 重跑隐藏错误审计 | `bash tools/audit/run.sh . build/audit`（`SKIP_SELFCHECK=1 NO_BASELINE=1`） | `meta.sha=4deb19383`，findings 5132；HIGH 124 |
| 逐键对齐 | 按 `(file, member)` 把 145 行映射到新报告 | 145 行 → 122 键；3 键在当前树上已消失 |
| 逐条查消费方 | 全仓标识符索引（`src/main`、`src/test`、`scripts`、`tools`、`.github`、`build.gradle`）+ 逐文件读方法体与 javadoc | 每条的依据写在下面表里 |
| 去向落账 | 写回 `tools/audit/triage.json`（分诊账） | 新增 108 条，`load_triage` 0 problems |

> 为什么必须重跑：打包的 145 行取自 `118b80c7`，而 P3/P4 要求的起点是 `4deb19383`（含交付包 6 组修复）。
> 不重跑就会把「已经修掉的」当未修，把「旧树的形态」当今天的形态。

## 结论（三档，一条只能是其中一档）

| 档 | 条数 | 判法 |
| --- | --- | --- |
| **真缺陷** | **84** | 判据/数据算得出来，产品里 0 消费点；或码登记了从没有产出点；或同一事实两处实现且没有等价断言 |
| **审计误报** | **38** | 消费方在扫描器的视野外（表驱动、垫片由模组字节码消费、Gradle/脚本路径、测试辅助、已消失），或扫描器的「无留痕」词表没认这里的记账函数 |
| **环境红** | **0** | 本批全部来自源码静态审计，不依赖语料/`client.jar`/编译产物；**没有一条是因为缺输入才红** |

**两个计数脚注**：84 条真缺陷里，1 条在本树**已修**（`CrossModPatch#refusedClaims`，`InjectionEngine.java:2988` 有调用点），
待办实为 83 条；122 行里 1 条是**幽灵**（`PhaseTimings#FLAG`，当前树 fresh audit 无此键，按误报记），
所以本树仍成立的共 121 条。

「环境红」为 0 不是漏判，是这批的性质：145 行里没有一条的判定要用到语料或真客户端。环境红集中在
另外那批基线失败（`P12` 临时 git 夹具缺身份 8 条、`P13` 链断链 2 条、`P15` 缺语料/client.jar 28 条），
不在这一批。

### 真缺陷的六种形态（84 条）

| 形态 | 例子 |
| --- | --- |
| **码/规则登记了、从没有产出点** | `RegistryRule#REGISTRY_KEY`（RC001）、`RegistryRule#VALUE`（RC003）、`RegistryRule#IDENTIFIER`（RC002）、`EventRule#CALLBACK_METHOD`（EV004）、`JarInjectionTargetRegistry#unresolvedProjectionRefusal` |
| **报表/摘要算得出、没人读** | `GapLedger#reportDetails`、`LoadReport#assembled`、`ShimCoverage#missingMemberLines`、`CapabilityGapCodes#codesOf`、`CompatibilityJudge#producedCodes` |
| **UI / 玩家可见的文案与几何没接线** | `LoadOutcomeModel#buttonLabel`/`displayLines`、`ModsButton#geometryFor`、`DependencyClosure#levelLines`、`EventDispatch#listenerFailures` |
| **判据算了没人查（守卫/归因/明细）** | `DispatchSites#isDispatched`、`JarInjectionTargetRegistry#targetOrigin`、`HostClassIndex#declaredFields`、`MappingProfile#assertProjectionAllowed`、`RefMap#hasClassRenames` |
| **同一事实两处实现 / 测试走的路不是产品走的路** | `LoaderPipeline#loadAgainstHostJar`、`JarInjectionTargetRegistry#fromClientJar*`、`HostClassIndex#ofLoadedClasses`、`ContractFreezer#chainProblems` |
| **governance / 工具路径的判据只有测试在调** | `ContractFreezer#readTestMethods`、`DecisionRecordValidator#validateDirectory`、`UmIrSchemas`、`TestFreezeSurface#declaresTestMethod` |

派活归属见每行的 `owner` 栏（按 AGENTS 的文件归属表）。**最容易先做的**是「码没产出点」那 6 条与
`GapLedger#reportDetails`——它们直接决定报表敢不敢说「通过了」。

### 审计误报的六种原因（38 条）

| 原因 | 例子 | 判据缺口 |
| --- | --- | --- |
| 记账函数不在扫描器词表里 | `LoadCache#read`（8 处 `failWith`）、`DualApiScanMain#scan`（`skippedEntries` 计数并打印） | 扫描器只认 `throw/reportDefect/LOG./println` 一类；`failWith(...)`、具名计数 + `System.out.println` 合成一行时不算 |
| 表驱动消费，不按名引用 | `EventKind#PLAYER_LEAVE`（`HostRunner:125` 的映射表）、`RegistryKind#CREATIVE_MODE_TAB`（`whitelist()`）、`Kind#FORGE_*`（规则表 + `executable()`） | `registered-only` 只查「码表 → 产出点」，不查「枚举 → 表 → 产出点」 |
| 垫片公开面由模组字节码消费 | `ForgeConfig` 10 个配置字段、`ModelBuilder#customLoader`、`InjectorData#coerceReturnType` | 已按 AGENTS 立了垫片豁免；这批是它在 write-only 栏的投影 |
| 接口 default / 模板默认值 | `LaunchServices.Service#transformers` | `stub-empty-collection` 不看「接口 default + 实现覆写」 |
| 书面裁定的恒值答案 | `ForgeLineIdentity#isNeoForge`（类注释：只答 Forge 线） | 恒值本身不是缺陷；要有办法登记「这是裁定值」 |
| 方法引用/反射消费 | `HealthMonitor#isBlocked`/`#blockedReason`（`WatchdogHooks.java:82/84` 作为 `BooleanSupplier`/`Supplier` 交给看门狗） | 扫描器看不见 `::isBlocked` 与方法引用传参；仓内确实有人读，只是不以调用点的形式 |
| 测试辅助 / 已消失 | `SrgMapping#resetForTest`、`MappingTables#resetForTest`、`PhaseTimings#FLAG`（新树上已无此条） | 前者名字即用途；后者是拿旧树数据比新树 |

**这些都不改判据、不降阈值**：本批只写去向。要收紧 `registered-only`/`silent-skip` 的词表，
那是扫描器的事，得单独提、单独验（否则就是「为了变绿改规则」）。

## 逐条（122）

| 档 | 位置 | 成员 | 审计类别 | 依据 | 去向 | owner |
| --- | --- | --- | --- | --- | --- | --- |
| 真缺陷 | `EventRule.java:15` | EventRule#CALLBACK_METHOD | registered-only | EV004「认到方法就报」没有产出点：全仓只在 javadoc 里出现，实际报的是 EV003 CALLBACK（FabricEventScanner:181、HostRunner:1392） | needs-wiring | 主 |
| 真缺陷 | `ForgeLineIdentity.java:236` | ForgeLineIdentity#observationLine | test-only | 制品级观测行（两个可复算的数 + 逐件名）没有任何打印点 | needs-wiring | 主 |
| 真缺陷 | `RegistryRule.java:11` | RegistryRule#IDENTIFIER | test-only | RC002 没有产出点：identifier 不是可静态求值的字面量时不会带码拒绝 | needs-wiring | 主 |
| 真缺陷 | `RegistryRule.java:9` | RegistryRule#REGISTRY_KEY | registered-only | RC001 没有产出点：UnmappedRegistryCall 的三个构造点（HostRunner:1612/1620/1696）只用 KIND/CALL_SHAPE/SOURCE_UNPARSABLE | needs-wiring | 主 |
| 真缺陷 | `RegistryRule.java:13` | RegistryRule#VALUE | registered-only | RC003 没有产出点：UnmappedRegistryCall 只在 HostRunner:1612/1620/1696 构造，用的是 KIND/CALL_SHAPE/SOURCE_UNPARSABLE；白名单外的注册值类不会带码拒绝 | needs-wiring | 主 |
| 真缺陷 | `ContractFreezer.java:428` | ContractFreezer#chainGitProblems | test-only | 链校验的第三份实现：冻结流程不调它，只有测试调；链的事实判据在 ContractIntegrityTest | duplicate-delete | 主 |
| 真缺陷 | `ContractFreezer.java:791` | ContractFreezer#chainProblems | test-only | 链完整性的事实判据已在 ContractIntegrityTest/ChainRewriteBoundaryTest，冻结流程里这份 0 调用 | duplicate-delete | 主 |
| 真缺陷 | `ContractFreezer.java:849` | ContractFreezer#readTestMethods | test-only | 冻结时不读测试方法名 → 清单里的 testMethods 段没有产出点，「文件变了」细化不到方法 | needs-wiring | 主 |
| 真缺陷 | `TestFreezeSurface.java:166` | TestFreezeSurface#declaresTestMethod | test-only | 与 tools/gen-test-ratchet.py 同一判据的第二份实现（javadoc 自认「改这里必须同步改那里」） | duplicate-delete | 主 |
| 真缺陷 | `GapLedger.java:360` | GapLedger#reportDetails | test-only | 缺口→LoadReport.Detail 的桥没人调：gaps 不进报表明细（与「缺口不算通过」直接冲突） | needs-wiring | 主 |
| 真缺陷 | `AdapterRegistry.java:292` | AdapterRegistry#absenceNotes | test-only | 已裁定 needs-wiring：启动摘要缺这一行 | needs-wiring | 主 |
| 真缺陷 | `NativePackage.java:51` | NativePackage | class-test-only | src/main 里只有 Refusals.java:950-954 的 javadoc 提到它（产出点注释），没有调用；真实读取只在 NativePackageTest/TruncatedDescriptorRefusalTest：原生包自证链没上产品路径 | needs-wiring | 主 |
| 真缺陷 | `DecisionRecordValidator.java:41` | DecisionRecordValidator | class-test-only | ContractFreezer.java:54 是冻结清单里的路径字符串，不是调用；validateIn/validateDirectory 本身 0 调用（与成员级一致） | needs-wiring | 主 |
| 真缺陷 | `DecisionRecordValidator.java:118` | DecisionRecordValidator#validateDirectory | test-only | 目录级校验只在测试里跑：records/ 的记录没有产品侧/冻结侧的校验入口 | needs-wiring | 主 |
| 真缺陷 | `DecisionRecordValidator.java:95` | DecisionRecordValidator#validateIn | test-only | 记录校验器只在测试里跑：产品/冻结流程没有调用点 | needs-wiring | 主 |
| 真缺陷 | `EffectiveRecords.java:24` | EffectiveRecords | class-test-only | ContractFreezer.java:38/52 是 javadoc 与清单路径字符串，不是调用；读取侧（有效值叠加）只在测试里跑 | needs-wiring | 主 |
| 真缺陷 | `EffectiveRecords.java:109` | EffectiveRecords#amendmentTargets | test-only | 勘误落点汇总没人核（「每条勘误都落在已冻结记录上」这条检查没有执行者） | needs-wiring | 主 |
| 真缺陷 | `EffectiveRecords.java:30` | Entry#effectiveField | test-only | 「原文 + 勘误」的有效值没人算；勘误对判定字段的影响不进任何报表 | needs-wiring | 主 |
| 真缺陷 | `BoldShapes.java:238` | BoldShapes#admissibleCodes | test-only | 已裁定 duplicate-delete | duplicate-delete | 主 |
| 真缺陷 | `BoldShapes.java:228` | BoldShapes#familyCount | test-only | 已裁定 duplicate-delete | duplicate-delete | 主 |
| 真缺陷 | `BoldShapes.java:233` | BoldShapes#refusalCount | test-only | 已裁定 duplicate-delete | duplicate-delete | 主 |
| 真缺陷 | `BoldShapes.java:160` | Family#DYNAMIC_MEMBER | test-only | 已裁定 needs-wiring（族只由规格表读） | needs-wiring | 主 |
| 真缺陷 | `BoldShapes.java:144` | Family#SELECTOR_NON_OBFUSCATED | test-only | 已裁定 needs-wiring | needs-wiring | 主 |
| 真缺陷 | `BoldShapes.java:158` | Family#UNIQUE_WITH_SHADOW | test-only | 已裁定 needs-wiring | needs-wiring | 主 |
| 真缺陷 | `BoldShapes.java:200` | Refusal#SAME_ID_ACROSS_ARTIFACTS | test-only | 已裁定 needs-wiring | needs-wiring | 主 |
| 真缺陷 | `CapabilityGapCodes.java:1232` | CapabilityGapCodes#codesOf | test-only | 按家族列全部码没人用 → 报表按家族聚合缺这一栏 | needs-wiring | 主 |
| 真缺陷 | `CodeTableReconciliation.java:335` | dev.unimute.failure.CodeTableReconciliation#readRegistration | silent-skip | 单行不匹配就 continue，只在「一条都没解析到」时报违规：一条坏登记行被静默丢掉（:335 vs :345） | needs-wiring | 主 |
| 真缺陷 | `LoadReport.java:150` | LoadReport#assembled | test-only | 报表消费者不区分「一件都没装配」这个结局（字段有意义、没人读） | needs-wiring | 主 |
| 真缺陷 | `UpstreamGate.java:80` | UpstreamGate#evidenceKindOf | test-only | 已裁定 needs-wiring（两档证据分开计数） | needs-wiring | 主 |
| 真缺陷 | `UpstreamOracle.java:101` | UpstreamOracle#provenanceComplete | test-only | 已裁定 duplicate-delete | duplicate-delete | 主 |
| 真缺陷 | `NamedSelectorAttribution.java:101` | Result#countsAsGap | test-only | 已裁定 duplicate-delete | duplicate-delete | 主 |
| 真缺陷 | `CompatibilityJudge.java:387` | CompatibilityJudge#producedCodes | test-only | 按码聚合清单没人用 → 「登记了就有产出点」核对不了 | needs-wiring | 主 |
| 真缺陷 | `UmIrSchemas.java:26` | UmIrSchemas | class-test-only | 0 引用：schema 校验只在测试跑；build.gradle 的 JavaExec 任务里也没有它（要么接进产品，要么登记为测试专用） | needs-wiring | 主 |
| 真缺陷 | `InputKind.java:236` | InputKind#isArchive | unconsumed | 全仓 0 引用；归档判定另有路径，这份便捷谓词是死代码 | duplicate-delete | L2 |
| 真缺陷 | `InputKind.java:230` | InputKind#isPack | unconsumed | 全仓 0 引用（含声明文件自身）；包/归档判定另有路径，这份便捷谓词是死代码 | duplicate-delete | L2 |
| 真缺陷 | `RefMap.java:461` | RefMap#hasClassRenames | test-only | 报表要区分「refmap 只有成员映射」与「带类映射」，这个问答没人读 | needs-wiring | L2 |
| 真缺陷 | `ClassificationCache.java:176` | ClassificationCache#grantUpload | test-only | denyUpload 有调用点、grantUpload 没有：同意上传这条路不存在 | needs-wiring | L2 |
| 真缺陷 | `ClassificationExport.java:25` | ClassificationExport | class-test-only | src/main 里只有 ClassificationCache.java:32 的 {@link}，不是调用；真实调用只在 ClassificationSourcesTest | needs-wiring | L2 |
| 真缺陷 | `MemberAnnotations.java:83` | Kind#isShadowing | unconsumed | @Shadow 的成员判定产品里走 MemberAnnotations 的 kind 字段，这个便捷谓词 0 引用 | duplicate-delete | L2 |
| 真缺陷 | `MemberAnnotations.java:109` | MemberAnnotation#onMethod | test-only | 用描述符首字符判「落在方法上」的便捷谓词；产品按 kind 字段判，0 引用 | duplicate-delete | L2 |
| 真缺陷 | `DependencyGraph.java:47` | DependencyGraph#CODE_DEPENDENCY_UNRESOLVABLE | test-only | 与 Refusals.DEPENDENCY_UNRESOLVABLE 同值别名，0 引用；码本身有产出点 | duplicate-delete | L2 |
| 真缺陷 | `MissingDependencyPlan.java:137` | Need#fixText | test-only | 拒绝行的「指路」段（装哪个、放哪里、来源 sha）没接进 RefusalLine | needs-wiring | L2 |
| 真缺陷 | `UmIr.java:479` | MixinClass#asOptional | test-only | 便捷转换口；产品走构造器直传布尔，两种写法同一事实 | duplicate-delete | L2 |
| 真缺陷 | `IntermediaryClassRewriter.java:18` | IntermediaryClassRewriter | class-test-only | src/main 0 引用（连构造器都只有测试调）：类改写这条能力没上产品路径 | needs-wiring | L3 |
| 真缺陷 | `IntermediaryClassRewriter.java:22` | IntermediaryClassRewriter#IntermediaryClassRewriter | test-only | src/main 0 引用（连构造器都只有测试调）：类改写这条能力没上产品路径 | needs-wiring | L3 |
| 真缺陷 | `IntermediaryNames.java:156` | IntermediaryNames#mapMethod | test-only | 成员级映射没上产品路径（类级有），refmap 裸成员名的坑正缺这一条 | needs-wiring | L3 |
| 真缺陷 | `HostClassBridge.java:46` | HostClassBridge | class-test-only | src/main 里只有 HostClassUnloadable.java:56 的 {@link}，不是调用；真实调用只在 HostClassBridgeTest | needs-wiring | L3 |
| 真缺陷 | `HostClassIndex.java:928` | HostClassIndex#declaredFields | test-only | 字段表算出来没人查：@Shadow 字段判定正缺这个入口 | needs-wiring | L3 |
| 真缺陷 | `HostClassIndex.java:717` | HostClassIndex#ofLoadedClasses | test-only | 建索引的镜像入口（产品走另一条构造），无等价断言 | duplicate-delete | L3 |
| 真缺陷 | `HostNameMappings.java:291` | NamespaceViews#descriptorRewriteLine | test-only | 「描述符回退几次」的自述行没进任何输出（0 也要印，否则读成没查） | needs-wiring | L3 |
| 真缺陷 | `JarInjectionTargetRegistry.java:1340` | JarInjectionTargetRegistry#fromClassesDirectory | test-only | 测试用建表入口（class 目录），产品 0 引用；两条路无等价断言 | duplicate-delete | L3 |
| 真缺陷 | `JarInjectionTargetRegistry.java:1183` | JarInjectionTargetRegistry#fromClientJar | test-only | 测试用的建表入口；产品走 fromHostJar/fromIndex，两条路没有等价断言 | duplicate-delete | L3 |
| 真缺陷 | `JarInjectionTargetRegistry.java:1211` | JarInjectionTargetRegistry#fromClientJarWithLibraries | test-only | 测试用建表入口（带库清单），产品走 fromHostJar/fromIndex；两条路无等价断言 | duplicate-delete | L3 |
| 真缺陷 | `JarInjectionTargetRegistry.java:665` | JarInjectionTargetRegistry#targetOrigin | test-only | 归因要的那一格（宿主/制品/平台/没有）没人读 | needs-wiring | L3 |
| 真缺陷 | `MappingProfile.java:685` | MappingProfile#assertProjectionAllowed | test-only | 守卫没人调；javadoc 自认「到期未接就不是债，是藏记录」 | needs-wiring | L3 |
| 真缺陷 | `MappingProfile.java:635` | MappingProfile#contractKey | test-only | 单键查询没人用（档案要用哪几条契约没人问） | needs-wiring | L3 |
| 真缺陷 | `MappingProfile.java:666` | MappingProfile#contractKeys | test-only | 档案「要用哪几条契约版本」的集合没人读，版本线因此无法与契约表对账 | needs-wiring | L3 |
| 真缺陷 | `MappingProfile.java:588` | MappingProfile#deobfuscatedPlaceholder | test-only | 去混淆档案没人建：runtimeRemap=identity 的制品走不到这条档案 | needs-wiring | L3 |
| 真缺陷 | `ShimCoverage.java:45` | ShimCoverage#coversEverythingDemanded | test-only | 覆盖结论没人读 | needs-wiring | L3 |
| 真缺陷 | `ShimCoverage.java:66` | ShimCoverage#inventoryLine | test-only | 库存行不打印 | needs-wiring | L3 |
| 真缺陷 | `ShimCoverage.java:81` | ShimCoverage#missingMemberLines | test-only | 缺成员清单不打印 | needs-wiring | L3 |
| 真缺陷 | `YarnMemberTable.java:377` | YarnMemberTable#exportRows | test-only | 已裁定 needs-wiring（L3 readout 落表） | needs-wiring | L3 |
| 真缺陷 | `ArtifactScan.java:128` | dev.unimute.preflight.version.ArtifactScan#collect | silent-skip | 命中的是目录跳过（无害），但同方法里 MAX_NESTED_DEPTH=3 之外的嵌套 jar 既不加 nestedJars 也不报：静默少算 | needs-wiring | L3 |
| 真缺陷 | `ArtifactScan.java:149` | dev.unimute.preflight.version.ArtifactScan#expandNested | silent-skip | 嵌套展开的第二处深度上限同样不计数：depth≥3 的嵌套 jar 内容静默丢掉 | needs-wiring | L3 |
| 真缺陷 | `CrossModPatch.java:` | Report#refusedClaims | test-only | 已裁定 needs-wiring；本树已修：InjectionEngine.java:2988 有调用点 | needs-wiring | L4 |
| 真缺陷 | `InjectionEngine.java:413` | Outcome#partiallyInjected | test-only | 部分落地的类不呈现：装配方注释说要显式说出来，实际没有调用点 | needs-wiring | L4 |
| 真缺陷 | `InjectionEngine.java:568` | Targets#hostLoaderOption | test-only | 「空 loader 必须显式拒绝、不许拿系统 loader 顶替」这条判据没有调用点 | needs-wiring | L4 |
| 真缺陷 | `InjectionEngine.java:563` | Targets#withHostLoader | test-only | 换宿主 loader 的入口没人用（接缝未落地） | needs-wiring | L4 |
| 真缺陷 | `InjectionSurfaceWriter.java:32` | InjectionSurfaceWriter | class-test-only | 0 引用：注入面写出只在测试里跑，产品不产这份文件 | needs-wiring | L4 |
| 真缺陷 | `InjectionMerge.java:69` | Outcome#dropped | test-only | 合并掉几条没人报：注入等价合并的规模不进日志/台账 | needs-wiring | L4 |
| 真缺陷 | `JarInjectionTargetRegistry.java:2010` | JarInjectionTargetRegistry#hitsIn | test-only | 两参重载是三参的便捷委托（同文件 :2011），0 外部引用 | duplicate-delete | L4 |
| 真缺陷 | `JarInjectionTargetRegistry.java:1385` | JarInjectionTargetRegistry#unresolvedProjectionRefusal | test-only | 「索引与我们的成员名不是一套拼写」这条拒绝没有产出点 | needs-wiring | L4 |
| 真缺陷 | `DispatchSites.java:70` | DispatchSites#isDispatched | unconsumed | 「这个事件有没有派发点」正是要写进报告给玩家的结论，判据算了但没人查 | needs-wiring | L5 |
| 真缺陷 | `EventDispatch.java:550` | EventDispatch#listenerFailures | test-only | 失败监听器明细没人读（summary 行有，逐族明细没有去处） | needs-wiring | L5 |
| 真缺陷 | `InputSorting.java:378` | InputSorting#candidatesIn | test-only | 目录枚举便捷口；产品侧自己 walk 目录，0 引用 | duplicate-delete | L5 |
| 真缺陷 | `LoaderPipeline.java:835` | LoaderPipeline#loadAgainstHostJar | test-only | 测试便捷入口；产品走 load(modJars, index)，两条入口无等价断言（AGENTS 明令） | duplicate-delete | L5 |
| 真缺陷 | `TraceDiffer.java:33` | TraceDiffer#identical | test-only | 与 firstDivergence() 是同一事实的两份判据（identical ⇔ 分歧为空） | duplicate-delete | L5 |
| 真缺陷 | `DependencyClosure.java:196` | DependencyClosure#levelLines | test-only | 层级扁平表（「日志与界面共用一个来源」）没人打印 | needs-wiring | L5 |
| 真缺陷 | `LoadOutcomeModel.java:154` | LoadOutcomeModel#buttonLabel | test-only | 入口按钮文案没人用 → 数字进不了按钮（UI 缺这一格） | needs-wiring | L5 |
| 真缺陷 | `LoadOutcomeModel.java:196` | LoadOutcomeModel#countsLineUnavailable | test-only | 同一条 UI 路径 | needs-wiring | L5 |
| 真缺陷 | `LoadOutcomeModel.java:221` | LoadOutcomeModel#displayLines | test-only | 报告的折行文本没人渲染：玩家看不到「缺了什么」那一段 | needs-wiring | L5 |
| 真缺陷 | `ModsButton.java:523` | ModsButton#geometryFor | test-only | 按钮几何判据没人用；实机「Mods 与 Multiplayer 同格」那次事故靠的就是这条判据 | needs-wiring | L5 |
| 真缺陷 | `UpstreamPatchDemand.java:122` | Plan#demands | test-only | 「这一批要不要某个上游补丁」的判据没人查 | needs-wiring | L5 |
| 真缺陷 | `Pcl2Setup.java:93` | Pcl2Setup#gameFolder | test-only | PCL2 的 LaunchFolderSelect 目录解析没接到启动参数（解析了没人用） | needs-wiring | L6 |
| 审计误报 | `EventKind.java:35` | EventKind#PLAYER_LEAVE | registered-only | 生产点在 HostRunner.java:125（FORGE_EVENT_KINDS 把 PlayerLoggedOutEvent 映到它）；审计的 registered-only 只查事件注册表的产出点 | wired | 主 |
| 审计误报 | `ForgeLineIdentity.java:70` | ForgeLineIdentity#isNeoForge | stub-return | 恒 false 是书面裁定（类注释 + 方法 javadoc：只提供 Forge 线 API 面）；逐件判定走 Verdict#isNeoForge | exemption | 主 |
| 审计误报 | `RegistryKind.java:51` | RegistryKind#CREATIVE_MODE_TAB | registered-only | 白名单表项：RegistryBinder.java:110/141 与 RegistryCall.java:23 经 RegistryKind.byKey() 查表消费，不是按名引用 | wired | 主 |
| 审计误报 | `RegistrySiteScanner.java:46` | Kind#FORGE_DEFERRED_CREATE | registered-only | RegistrySiteScanner 的规则表在 :166-193 用 Kind.X 构造 Rule，executable()/gapReason() 由 HostRunner:1612 消费 | wired | 主 |
| 审计误报 | `RegistrySiteScanner.java:48` | Kind#FORGE_DEFERRED_TO_BUS | registered-only | RegistrySiteScanner 的规则表在 :166-193 用 Kind.X 构造 Rule，executable()/gapReason() 由 HostRunner:1612 消费 | wired | 主 |
| 审计误报 | `RegistrySiteScanner.java:52` | Kind#FORGE_REGISTER_EVENT_CONSUMER | registered-only | RegistrySiteScanner 的规则表在 :166-193 用 Kind.X 构造 Rule，executable()/gapReason() 由 HostRunner:1612 消费 | wired | 主 |
| 审计误报 | `RegistrySiteScanner.java:54` | Kind#FORGE_REGISTER_EVENT_SUPPLIER | registered-only | RegistrySiteScanner 的规则表在 :166-193 用 Kind.X 构造 Rule，executable()/gapReason() 由 HostRunner:1612 消费 | wired | 主 |
| 审计误报 | `RegistrySiteScanner.java:56` | Kind#FORGE_REGISTER_HELPER | registered-only | RegistrySiteScanner 的规则表在 :166-193 用 Kind.X 构造 Rule，executable()/gapReason() 由 HostRunner:1612 消费 | wired | 主 |
| 审计误报 | `RegistrySiteScanner.java:64` | Kind#FORGE_REGISTRY_REGISTER | registered-only | RegistrySiteScanner 的规则表在 :166-193 用 Kind.X 构造 Rule，executable()/gapReason() 由 HostRunner:1612 消费 | wired | 主 |
| 审计误报 | `LocalsCapture.java:31` | LocalsCapture#PRINT | registered-only | InjectTransform 按 prints() 分支产出 INJECT_LOCALS_PRINT_ONLY（:684 注释、:717 拒绝点） | wired | 主 |
| 审计误报 | `LoadCache.java:445` | dev.unimute.cache.LoadCache#read | silent-skip | 方法里 8 处失败都走 failWith(CACHE_ENTRY_CORRUPT) 记账；扫描器的「无留痕」词表没认 failWith | judgment-fix | L1 |
| 审计误报 | `DependencySupplyIndex.java:173` | Source#MODRINTH | test-only | 由数据驱动：:116 用 Source.valueOf(站点文本) 解析，不是按名引用 | wired | L2 |
| 审计误报 | `Copy.java:90` | Copy#verbosity | write-only-field | 已裁定（triage.json 既有条目） | exemption | L2 |
| 审计误报 | `SrgMapping.java:119` | SrgMapping#resetForTest | test-only | 测试辅助（名字即用途），不是产品路径 | exemption | L3 |
| 审计误报 | `DualApiScanMain.java:325` | dev.unimute.preflight.host.DualApiScanMain#scan | silent-skip | skippedEntries 计数并打印 scan … entries.skipped= | judgment-fix | L3 |
| 审计误报 | `ForgePatchDonorMain.java:628` | dev.unimute.preflight.host.ForgePatchDonorMain#readEntries | silent-skip | skipped 计数并打印 source … entries.skipped= | judgment-fix | L3 |
| 审计误报 | `ForgePatchSurfaceMain.java:165` | dev.unimute.preflight.host.ForgePatchSurfaceMain#main | silent-skip | 跳过的类进 skipped / forgeOwn 两个具名桶，summary 行打印 surface.skipped（:347） | judgment-fix | L3 |
| 审计误报 | `ForgePatchSurfaceMain.java:409` | dev.unimute.preflight.host.ForgePatchSurfaceMain#read | silent-skip | skippedEntries / skippedFacts 计数并打印（:428） | judgment-fix | L3 |
| 审计误报 | `MappingTables.java:181` | MappingTables#resetForTest | test-only | 测试辅助，不是产品路径 | exemption | L3 |
| 审计误报 | `MojmapSrgTableMain.java:65` | dev.unimute.preflight.host.MojmapSrgTableMain#build | silent-skip | 三个 skipped 计数都进 summary 行（classes.without.mojmap.name / members.without.srg.name / members.owner.not.in.table） | judgment-fix | L3 |
| 审计误报 | `Injector.java:89` | InjectorData#coerceReturnType | write-only-field | 上游公开字段（ABI 面），强转行为已由 injectAt/ReturnConversion 在三个调用点落地 | exemption | L4 |
| 审计误报 | `HealthMonitor.java:149` | HealthMonitor#blockedReason | test-only | WatchdogHooks.java:84 把 HealthMonitor::blockedReason 交给看门狗，Watchdog.java:541-543 打进 watchdog kill 依据行 | wired | L5 |
| 审计误报 | `HealthMonitor.java:139` | HealthMonitor#isBlocked | test-only | 产品里有消费点：WatchdogHooks.java:82 把 HealthMonitor::isBlocked 作为 BooleanSupplier 反射交给看门狗，Watchdog.java:536 读取判定 | wired | L5 |
| 审计误报 | `DisabledMods.java:247` | dev.unimute.host.arbitration.DisabledMods#restore | silent-skip | 每次跳过前打印 restore-skip + reason + detail，并有 skipped 计数 | judgment-fix | L5 |
| 审计误报 | `LaunchServices.java:57` | Service#transformers | stub-empty-collection | 接口 default 方法，上游同样是 default 实现（模板默认值形态），实现类各自覆写 | exemption | L5 |
| 审计误报 | `PhaseTimings.java:` | PhaseTimings#FLAG | write-only-field | 当前树（4deb19383）上该条已不存在：fresh audit 无此键，打包数据取自旧树 | judgment-fix | L5 |
| 审计误报 | `ModelBuilder.java:72` | ModelBuilder#customLoader | write-only-field | 垫片公开字段（上游 customLoader 字段），读它的是模组字节码；我们只赋值。缺的是字段背后的行为，那另记能力缺口——按 write-only 判死是误报 | exemption | L5 |
| 审计误报 | `ForgeConfig.java:107` | Client#alwaysSetupTerrainOffThread | write-only-field | ForgeConfig 垫片公开配置字段（exemptions.json 的 shim-upstream-reader 类别）：语料里 create 6.0.8 / embeddium 0.3.31 直接读 experimentalForgeLightPipelineEnabled，其余字段同属这一栏；真正缺的是字段背后的行为（另记能力缺口），按 write-only 判死是误报 | exemption | L5 |
| 审计误报 | `ForgeConfig.java:109` | Client#experimentalForgeLightPipelineEnabled | write-only-field | ForgeConfig 垫片公开配置字段（exemptions.json 的 shim-upstream-reader 类别）：语料里 create 6.0.8 / embeddium 0.3.31 直接读 experimentalForgeLightPipelineEnabled，其余字段同属这一栏；真正缺的是字段背后的行为（另记能力缺口），按 write-only 判死是误报 | exemption | L5 |
| 审计误报 | `ForgeConfig.java:117` | Client#stabilizeDirectionGetNearest | write-only-field | ForgeConfig 垫片公开配置字段（exemptions.json 的 shim-upstream-reader 类别）：语料里 create 6.0.8 / embeddium 0.3.31 直接读 experimentalForgeLightPipelineEnabled，其余字段同属这一栏；真正缺的是字段背后的行为（另记能力缺口），按 write-only 判死是误报 | exemption | L5 |
| 审计误报 | `ForgeConfig.java:113` | Client#useCombinedDepthStencilAttachment | write-only-field | ForgeConfig 垫片公开配置字段（exemptions.json 的 shim-upstream-reader 类别）：语料里 create 6.0.8 / embeddium 0.3.31 直接读 experimentalForgeLightPipelineEnabled，其余字段同属这一栏；真正缺的是字段背后的行为（另记能力缺口），按 write-only 判死是误报 | exemption | L5 |
| 审计误报 | `ForgeConfig.java:93` | Common#channelListLimit | write-only-field | ForgeConfig 垫片公开配置字段（exemptions.json 的 shim-upstream-reader 类别）：语料里 create 6.0.8 / embeddium 0.3.31 直接读 experimentalForgeLightPipelineEnabled，其余字段同属这一栏；真正缺的是字段背后的行为（另记能力缺口），按 write-only 判死是误报 | exemption | L5 |
| 审计误报 | `ForgeConfig.java:58` | Server#advertiseDedicatedServerToLan | write-only-field | ForgeConfig 垫片公开配置字段（exemptions.json 的 shim-upstream-reader 类别）：语料里 create 6.0.8 / embeddium 0.3.31 直接读 experimentalForgeLightPipelineEnabled，其余字段同属这一栏；真正缺的是字段背后的行为（另记能力缺口），按 write-only 判死是误报 | exemption | L5 |
| 审计误报 | `ForgeConfig.java:54` | Server#fullBoundingBoxLadders | write-only-field | ForgeConfig 垫片公开配置字段（exemptions.json 的 shim-upstream-reader 类别）：语料里 create 6.0.8 / embeddium 0.3.31 直接读 experimentalForgeLightPipelineEnabled，其余字段同属这一栏；真正缺的是字段背后的行为（另记能力缺口），按 write-only 判死是误报 | exemption | L5 |
| 审计误报 | `ForgeConfig.java:56` | Server#permissionHandler | write-only-field | ForgeConfig 垫片公开配置字段（exemptions.json 的 shim-upstream-reader 类别）：语料里 create 6.0.8 / embeddium 0.3.31 直接读 experimentalForgeLightPipelineEnabled，其余字段同属这一栏；真正缺的是字段背后的行为（另记能力缺口），按 write-only 判死是误报 | exemption | L5 |
| 审计误报 | `ForgeConfig.java:50` | Server#removeErroringBlockEntities | write-only-field | ForgeConfig 垫片公开配置字段（exemptions.json 的 shim-upstream-reader 类别）：语料里 create 6.0.8 / embeddium 0.3.31 直接读 experimentalForgeLightPipelineEnabled，其余字段同属这一栏；真正缺的是字段背后的行为（另记能力缺口），按 write-only 判死是误报 | exemption | L5 |
| 审计误报 | `ForgeConfig.java:52` | Server#removeErroringEntities | write-only-field | ForgeConfig 垫片公开配置字段（exemptions.json 的 shim-upstream-reader 类别）：语料里 create 6.0.8 / embeddium 0.3.31 直接读 experimentalForgeLightPipelineEnabled，其余字段同属这一栏；真正缺的是字段背后的行为（另记能力缺口），按 write-only 判死是误报 | exemption | L5 |
| 审计误报 | `ArbitrationArtifact.java:161` | ArbitrationArtifact#ofFile | test-only | javadoc 明写「镜像入口 + 同一输入同结论」并点名 ArbitrationArtifactMirrorTest 守着 | exemption | L6 |

## 复查修正（本轮自查，6 条改判）

第一版有三处把「javadoc 里的 `{@link}`/`{@code}`」当成了消费点（标识符索引没剥注释），另两处把
「冻结清单里的**路径字符串**」当成调用。复查后用真实调用点逐个复核，全部改判：

| 条目 | 第一版 | 改判 | 依据 |
| --- | --- | --- | --- |
| `NativePackage` | 误报·wired | 真缺陷·needs-wiring | `Refusals.java:950-954` 是 javadoc；真实读取只在 `NativePackageTest`/`TruncatedDescriptorRefusalTest` |
| `ClassificationExport` | 误报·wired | 真缺陷·needs-wiring | `ClassificationCache.java:32` 是 `{@link}`；真实调用只在 `ClassificationSourcesTest` |
| `HostClassBridge` | 误报·wired | 真缺陷·needs-wiring | `HostClassUnloadable.java:56` 是 `{@link}`；真实调用只在 `HostClassBridgeTest` |
| `DecisionRecordValidator`（类级） | 误报·wired | 真缺陷·needs-wiring | `ContractFreezer.java:54` 是清单里的路径字符串；`validateIn/validateDirectory` 0 调用（原先类级与成员级自相矛盾） |
| `EffectiveRecords`（类级） | 误报·wired | 真缺陷·needs-wiring | `ContractFreezer.java:38/52` 是 javadoc 与路径字符串 |
| `HealthMonitor#isBlocked` / `#blockedReason` | 真缺陷·needs-wiring | 误报·wired | `WatchdogHooks.java:82/84` 用方法引用把两个读口交给看门狗，`Watchdog.java:536/541-543` 消费：看门狗是真的接上了 |

另修一处依据写错：`RegistryKind#CREATIVE_MODE_TAB` 第一版说经 `whitelist()` 消费（该方法 0 调用），
实际是 `RegistryBinder.java:110/141` 与 `RegistryCall.java:23` 走 `RegistryKind.byKey()` 查表。

## 与既有裁定的关系

- `triage.json` 原有 24 条；本批 122 键里有 **14 条已在册**，去向与既有裁定一致（`needs-wiring` / `duplicate-delete`
  / `exemption`），没有一条被改判。
- `CrossModPatch.Report#refusedClaims` 这条在**本树上已修**（`InjectionEngine.java:2988` 有调用点，FIX-3 的产物），
  记为「真缺陷·已修」，不是待办。
- `PhaseTimings#FLAG` 与另一条不在新报告的键，记「打包数据取自旧树，本条不再成立」。

## 边界（读这份表前必须知道）

1. **只看消费点存不存在，不看语义对不对。** 「有人调」不等于调用方读懂了值。
2. 反射 / 按名字装载 / 生成代码里的消费，静态索引看不见；本批 38 条误报里有一部分就是这类，
   依据都写到具体行（表驱动、`valueOf`、字符串装载），没有一条仅凭「应该有人用」。
3. 122 条里没有一条需要真语料或真客户端，所以「环境红」为 0；**这不代表真制品矩阵已经跑过**。
4. 本批**未跑构建**（用户口径：不起 Java，统一由主导者派 CI）。改动只有 `tools/audit/triage.json` 与本文档。

