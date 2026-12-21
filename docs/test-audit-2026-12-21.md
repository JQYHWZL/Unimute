# 测试审计（2026-12-21）：哪些测试真有用、哪些是摆设

**范围**：`src/test/java/**` 全量。只读 + 只写这一份文档；没有删任何测试、没有改任何断言、没有动 `src/**`、`contracts/**`、`tools/**`、脚本。

**结论先行**

1. **4 118 条用例，按「它能不能失败」这一条筛，没用的极少**：`@Disabled` 0 条，硬自证恒真（`assertTrue(true)`、`assertEquals(x,x)`、`assertNotNull(new …)`）**0 条**，`@Nested`/`@RepeatedTest` 0 条。真正「永远不会失败」的只有 9 个登记在册的条件跳过点 + 2 条名字与断言相反的用例。
2. **必须保留 155 个文件 / 891 条**，每一条都能指出它守的是哪条条款、哪道闸门、哪片垫片公开面或哪件真实制品。
3. **可合并 34 条**（3 组），其中 28 条是同一套夹具复制了 7 份，共 2 995 行。
4. **可删（提案）3 条**，全部有坐标、可逐条复核；不删，只提。
5. 真正的问题不在「断言太少」，而在两件事：**跳过了还在报表里占一行绿色**，以及**用例名字说的和断言做的不一致**（第 5、7 节）。

---

## 1. 口径

| 项 | 数 | 怎么数的 |
| --- | --- | --- |
| 包 | 90 | `src/test/java` 下的目录（不含根） |
| 文件 | 1 005 | `*.java`，其中**带用例的 948 个**，支撑件（夹具/桩/替身）57 个 |
| 用例方法 | **4 118** | `@Test` 4 106 + `@ParameterizedTest` 11 + `@TestFactory` 1 |
| `@Disabled` | **0** | 全树 0 处 |
| 运行时跳过点 | **9 条登记** | 真实调用点 **10 处 `assume*`（落 9 个文件）+ 1 处 `Assumptions.abort`**；登记在 `corpus/SkipLedgerTest.REGISTERED` 里：机制 1 + 说明性缺席 3 + **迁移债 5**。按关键词裸 grep 会把 `import` 与 javadoc 里的 `{@code assumeTrue}` 一起数进去（数成 33 或 17），所以口径以闸门自己的扫描为准 |
| 测试面双轨 | 147 冻结 / 858 棘轮 | `contracts/frozen-files.json` 里 `src/test/` 条目 147 个（逐字节冻结）；其余 858 个由 `contracts/test-ratchet.json` 守（登记 996 文件 / 4 059 个方法名，**下限语义**：只许涨，登记的用例名消失即红） |
| 冻结的用例名 | 5 242 | `frozen-files.json` 的 `testMethods` 段 |
| 契约条款 | 33 条 / 31 个文件被点名 | `contracts/clauses.json` 的 `enforcedBy`（TEST 类引用 244 条用例） |

复现命令（在仓根执行，只读）：

```bash
find src/test/java -name '*.java' | wc -l                                  # 1005
grep -rho '@Test\b' src/test/java | wc -l                                  # 4106
grep -rho '@ParameterizedTest\|@TestFactory' src/test/java | wc -l          # 12
grep -rn '@Disabled' src/test/java | wc -l                                 # 0
grep -rn 'assumeTrue(\|assumeFalse(' src/test/java | grep -v '@code' | grep -v 'assumeTrue(false)：' | wc -l   # 10 处（9 个文件）
grep -c 'new Site(' src/test/java/dev/unimute/corpus/SkipLedgerTest.java    # 9
```

**一条结构性事实**，它决定了「可删」这一栏为什么这么短：整棵树是**一起编译**的。用例引用的产品类一旦消失，编译期就红——所以这里不可能存在「被测对象早就没了、用例还在」的僵尸测试。能被称为「没用」的只剩两种：**①它不可能失败；②它的断言已经被另一条完全包含。**

---

## 2. 桶一：必须保留（155 个文件 / 891 条）

按**可指认的绑定关系**分层，四层可以重叠（取并集）：

| 层 | 判据 | 文件 | 用例 |
| --- | --- | --- | --- |
| A1 条款绑定 | `clauses.json` 的 `enforcedBy` 直接点名 | 31 | 244 |
| A2 闸门自证 | 以 `staticCheck` 规则 / 重算链 / 棘轮划分 / 拒绝码表 / schema 判据为**被测对象** | 76 | 482 |
| A3 垫片公开面 | `net/minecraftforge/**`、`org/apache/**`、`dev/unimute/compat/**`（上游成员面逐条对齐） | 44 | 216 |
| A4 真实制品证据 | 拿真实 jar / 真实客户端字节 / 真实语料当判据输入 | 28 | 120 |
| **并集** | | **155** | **891** |

其中「闸门自证」拆开是：`staticCheck` 13 文件 / 82 条、重算链与冻结 9 文件 / 50 条、棘轮与测试面划分 5 文件 / 42 条、拒绝码表 29 文件 / 140 条、schema 26 文件 / 235 条。

代表性绑定（每条一句话，原文取自被引用的那条）：

- `failure.FailureTrichotomyTest#kindIsBoundToOneEvidenceForm` → **CLS-001**：四档归因与证据形态一一对应，`assertEquals(4, FailureKind.values().length)` 同时挡住「随手加第五档」。
- `check.StaticCheckRulesTest` → **CLS-002/003/014** + 规则 SC001–SC007：违规样本精确命中、合规样本零命中、加载器自身零命中，三个方向都在。
- `convert.SourceJarLimitsTest` → 压缩炸弹与路径穿越在展开时带码拒绝（6 条条款引用它）。
- `contract.ContractIntegrityTest` → 冻结清单/锚/重算链三件互相锚定；`manifestCoversEveryProtectedFile` 挡「新增文件绕过门禁」。
- `host.ShimSurfaceCompletenessTest` + `compat/**` → 垫片成员面与上游字节码逐条对齐；这条是「模组按上游编译」的前提，少一个成员就是运行期 `NoSuchMethodError`。
- `host.HostBlameTest`（3 条）→ 全仓**唯一**覆盖 `HostBlame#ourEvidence` 的用例，而该方法是产品里「认领成我方债」的唯一判据（调用点：`EntrypointInvoker.java:677`、`:704`、`ModClassLoader.java:343`）。**这一条不绑条款，是发现，见 §6.1。**

**其余 850 个文件 / 3 227 条**：默认保留。理由不是「测了总比没测好」，而是每一条都能指认一个被保护的行为（附录 A 是 948 个类各自的类注释首句，逐条可查）。审计没有逐条复核到这一层，见 §8。

---

## 3. 桶二：可合并（3 组 / 34 条；断言一条不丢）

### B-1 `host/builtin/*HookAnchorTest`：7 个文件、28 条、2 995 行，是同一套夹具复制了 7 份

| 文件 | 用例 | 行数 |
| --- | --- | --- |
| `ChunkTicketLevelHookAnchorTest` | 4 | 380 |
| `ChunkUnWatchHookAnchorTest` | 4 | 455 |
| `ChunkWatchHookAnchorTest` | 3 | 442 |
| `ExplosionStartHookAnchorTest` | 5 | 463 |
| `PlayerChangedDimensionHookAnchorTest` | 4 | 473 |
| `PlayerRespawnHookAnchorTest` | 4 | 461 |
| `PlayerWakeUpHookAnchorTest` | 4 | 321 |

**重复的判据原文**（去注释后逐字节相同）：

- `theHookIsRegisteredAndItsInjectionPointExistsInTheCompileView`（`ChunkTicketLevel…:57`、`ChunkUnWatch…:56`、`PlayerChangedDimension…:63` 三份完全相同）：
  ```java
  assertTrue(wiring.contains("\"" + HOOK + "\""), "钩子没有登记进 BUILTIN_HOOK_CLASSES：引擎不会读它，注入点一次都不会被应用");
  assertTrue(outcome.of(InjectionEngine.Status.REFUSED).isEmpty(), outcome.ledger().toString());
  assertEquals(1, outcome.of(InjectionEngine.Status.APPLIED).size(), "登记与锚点在编译视图里都成立时，必须正好应用一处：" + outcome.ledger());
  ```
- `withoutTheTargetMethodNothingIsDispatched`（`ChunkWatch…:94` 与 `PlayerWakeUp…:86` 相同）。

**提案**：抽一个 `HookAnchorHarness`（合成宿主字节 + `InjectionEngine.apply` + 记录断言）与一张钩子表（`HOOK`、`HOST`、`TARGET_METHOD`、`TARGET_DESCRIPTOR`、锚点形态、参数装配），改成 `@ParameterizedTest` 逐钩子跑。每个钩子特有的语义断言（「区块包已发的标记必须已置位」「方法体是否已跑过」）留在各自的断言块里——**这些差异正是这 7 份文件值钱的部分，合并时不许压平。**

### B-2 `preflight/host/MojmapIntermediaryTableMainTest`(3) + `SrgObfTableMainTest`(3)

两个兄弟 CLI，两个行为一模一样：`nestedJarIsRefusedInsteadOfBeingSkipped`（`Mojmap…:43`）与 `theRefusalPrintsItsCodeBeforeExiting`（`Mojmap…:63`）。断言原文同形：`assertTrue(refused.getMessage().contains("META-INF/jars/inner.jar"), …)`、`assertEquals("MOJMAP_TABLE_SCAN_NESTED_JAR", MojmapIntermediaryTableMain.NESTED_JAR_CODE, …)`。**低优先**：合并后只省一处重复，收益有限；建议把「判决行先打码」抽成公共夹具即可。

### B-3 名字像兄弟、判据不是兄弟：`adapt/identity/ForgeLineIdentityTest`(4) vs `ForgeLineIdentityTests`(11)

单数那个判的是门面本身（`isForge()` 必须真、`isNeoForge()` 必须假、`observationLine` 的三个计数与点名），
复数那个判的是分类流水线（三种线索 → 判决、平票 → `AMBIGUOUS`、读数为负 → 拒绝而不是记 0）。
用例名零重叠、被测对象不同，**不可合并**——但两个文件名只差一个 `s`，读报表的人会以为是同一个类的重复。建议改名（`ForgeLineIdentityFacadeTest` / `ForgeLineIdentityClassificationTest`），改名要走冻结笔。

### B-4 已核实**不**可合并的一对（记录在此，防止下一个人重复提议）

`convert/NeoForgeConverterTest`(29) 与 `convert/forge/ForgeConverterTest`(34) 共享两个用例名（`outputIsIdenticalAcrossRuns`、`refusesWhenModsTableIsAbsent`），但两者判的是**两份不同的描述符体系**（`neoforge.mods.toml` vs `mods.toml`）与两套拒绝码。同名只是「同一类行为的两个格式」，不是重复。

---

## 4. 桶三：可删（提案 3 条；一条都还没删）

### C-1 整文件重复：`dev/unimute/client/VariantBlockStateBuilderFinalTest.java`

- **证据**：与 `dev/unimute/compat/VariantBlockStateBuilderFinalTest.java` 逐字节相同，`diff` 只有两处差异——第 1 行 package，第 63 行内部对照类的全名（`…$FinalControl`）。两边的 `OWNER` 常量指向同一个产品类 `net/minecraftforge/client/model/generators/VariantBlockStateBuilder`（该类全仓只有一份）。
- **断言原文**（两边一致）：`assertFalse(overloads.isEmpty(), "一个 forAllStatesExcept 都没找到：判据输入错了（不是「都合格」）")`；`assertEquals(List.of(), offenders, "forAllStatesExcept 被我们加了 final；上游是 public 非 final，模组覆写它会在运行期踩 VerifyError（语料引用 10 次）")`。
- **归类**：判据②「与另一条测试断言完全包含」。
- **提案**：留一份（建议留 `compat/`，该类是上游垫片面），删另一份 2 条。删前注意：这些方法名登记在冻结清单里，改名/删除要走 `freezeContract` 并在理由里写清「删了哪条、为什么」。

### C-2 永不执行：`dev/unimute/host/builtin/CommandRegisterHookTest.java:78`

- **证据**：`theSameDispatcherIsDispatchedOnlyOnceAndLeavesATrace` 的第一条语句就是
  ```java
  org.junit.jupiter.api.Assumptions.assumeTrue(
          false,
          "需要 bootstrap 原版注册表：本套件是 src/test（规矩见 build.gradle 的 test 源集说明），"
                  + "迁移到 src/gameTest 后由 BootstrappedGameTest 提供环境再启用");
  ```
  `assumeTrue(false)` 是常量假：它后面的约 40 行断言（分发器只投一次、`class_2350` 解析到原版 jar 而非测试桩）**从上线起一次都没执行过**。这条已经在 `SkipLedgerTest` 里登记成 `Kind.MIGRATION`，登记理由写着「迁不动就该删」。
- **归类**：判据①「只断言实现细节」不适用；它是更彻底的一种——**断言根本没跑**。
- **提案**：二选一，别留着：(a) 迁进 `src/gameTest` 由 `BootstrappedGameTest` 提供注册表环境；(b) 直接删。留在 `src/test` 里跳过，等于在测试计数里放一条永远绿色的空壳。

### C-3 互相包含且名字与断言相反：`dev/unimute/host/patch/PatchProvenanceRefusalTest.java:74`

- **证据**：同文件两条用例现在的判据是同一个量，区别变量已被删除：
  - `:34` `provenanceFromAnotherGeneratorIsRefusedWithItsCode` —— 把 `generator.class.sha256` 改成 64 个 `0`，断言 **`assertDoesNotThrow`**。
  - `:74` `currentProvenancePasses` —— 用未改动的 provenance，断言 **`assertDoesNotThrow`**。
  生成器指纹从判据退成观测（类注释写明理由：它随编译工具链变，硬拒会判死刚重建的合法产物）之后，`.setProperty("0"…)` 这个改动**不再影响任何结局**，两条用例的断言集合完全重合。
- **归类**：判据②（断言完全包含）+ §7.3 的名字/行为相反。
- **提案**：删 `currentProvenancePasses`，把「本版 provenance 收下」这层意思并进 `:34`（改名要等冻结笔），或两条一起改成「缺项仍拒、值不符不再拒」的两条对照。

### 为什么不更多

判据②③的候选被逐条看完后**都不成立**：

- 819 条单断言用例，`assertEquals` 424 / `assertTrue` 240，是「一条行为一条断言」的正常形态，不是包含关系。
- 282 条「字面量既构造又断言」的形态（如 `assertTrue(msg.contains("X"))` 且 `X` 也是本用例传入的 subject）都是**回显点名的输入**——判的是「管道没有吞掉 subject」，不是恒真。
- 全树**没有任何** Mockito（`build.gradle` 只引 JUnit 6.1.3），所以不存在「验证私有方法被调用几次」这类判据①用例。

---

## 5. 断言宽松到永远不会失败的测试（坐标 + 理由）

### 5.1 硬自证恒真：**0 条**

按这五种形态扫全树 4 118 条用例，命中 0：`assertTrue(true)` / `assertFalse(false)` / `assertNotNull(new …)` / `assertEquals(x, x)` / `assertTrue(<字面量比较>)`。

### 5.2 只断言「不抛异常」：7 条，其中 5 条有明确反例，**不是摆设**

| 用例 | 同一文件里的反例（唯一变量） |
| --- | --- |
| `host/TraceSelfConsistencyTest#aSelfConsistentTracePassesThrough:21` | `#aSelfContradictingTraceCrashesAsAnInternalDefect` |
| `host/WrittenBytecodeVerificationTest#validMultiDimensionalArrayLoadIsAccepted:83` | `#arrayElementOpcodeMismatchIsRejectedWithCodeAndLocation` |
| `host/WrittenMemberNameAtDefineTest#anOrdinaryClassPassesTheSameBoundary:39` | `#aMemberNamedWithItsDescriptorIsRefusedBeforeDefineClass` |
| `host/PlanSurvivorsTest#nestedModuleInsideAnInputArtifactPassesTheGuard:139` | `#duplicateModIdAmongSurvivorsIsRefusedByTheGuard`、`#survivorFromAnArtifactThatWasNotAnInputIsRefusedByTheGuard` |
| `host/patch/CapabilityPatchByteShapeTest#thePatchedClassIsAcceptedByTheJvm:64` | `#everyRecipeDeclaresEnoughLocalsForThisPlusItsArguments` |

这五条是「该放的必须放」那一侧。**只有正例的判据等于没有判据**，反过来只有反例也是——它们成对出现，属于必须保留。

### 5.3 条件跳过：9 个登记点，其中 5 个是债

`corpus/SkipLedgerTest` 自带闸门：任何 `assume*` 调用点必须登记、登记的痕迹行必须原样存在、`MIGRATION` 条数只许降（`MIGRATION_MAX = 5`）。逐条列出，并按它自己的「why」列标出**今天就能改成硬红**的：

| 文件:行 | 类别 | 现在为什么跳过 | 可否立刻改成硬红 |
| --- | --- | --- | --- |
| `host/builtin/CommandRegisterHookTest:78` | 债 | `assumeTrue(false)` | 不能（要迁 `src/gameTest`）；**应删或迁，见 C-2** |
| `convert/TinyNamespaceGuardTest:79` | 债 | 本机没有 srg→intermediary 产物 | **能**：`libs/maps/srg-intermediary-a11f5271.tiny` 就在仓里（已核） |
| `host/HostNamespaceOwnershipTest:272` | 债 | 缺 1.20.1 库 jar | **能**：`UNIMUTE_MC_LIBRARIES` 在 CI 由 mc-inputs 提供；本机 `/d/Minecraft/meta/libraries` 也在 |
| `convert/NestedModulesRecursiveTest:245` | 债 | 读死路径 `~/.capy/work/corpus1201/` | **能**：改 `RealCorpus.requireArtifact`（缺件即红）；该目录本机存在 |
| `preflight/version/FetchedTablesStayOutOfTheShippedDirectoryTest:75` | 债 | 本机没跑 `scripts/fetch-mojang-inputs.sh` | **能**：CI 的 build 作业第一步就跑它 |
| `convert/Corpus1201ProductionPathTest:92` | 说明性缺席 | 测试模组记录表缺席 | 保持（痕迹行 `CORPUS_ABSENT` 可数） |
| `convert/DependenciesReconcileRealArtifactTest:73` | 说明性缺席 | 真实制品一处都没到 | 保持（痕迹行列出两个查找位置） |
| `host/SignatureMappingTest:53`、`:72` | 说明性缺席 | 真实 jar 里没有带签名样本 | 保持（是「料里没有」，不是「环境没配」） |
| `corpus/RealCorpus:129` | 机制 | 1.21.1 族唯一缺席出口 | 保持 |

**这一栏的判据**：跳过在报表里与「验过了」长得不一样（`skipped` 带原因），但**在测试计数里它仍然占一条**。5 条债里有 4 条的输入今天就在仓里或本机，一直跳着说明的是「这条判据没有在跑」，不是「环境不适用」。

### 5.4 名字与断言相反：2 条（最容易被读反的一类）

- `host/patch/PatchProvenanceRefusalTest:34` `provenanceFromAnotherGeneratorIsRefusedWithItsCode` —— 名字说「被拒绝并带码」，断言是 `assertDoesNotThrow`。类注释解释了原因（冻结清单不许改名），但**下一个人 grep `Refused` 会找到一条永不拒绝的用例**。
- 同文件 `:74` `currentProvenancePasses` —— 见 C-3。

---

## 6. 互相覆盖的同一个面：三处点名核查

### 6.1 `HostBlameTest` vs 归因族 —— 不是重复，但**它没绑条款**

- `HostBlameTest`（3 条）独占 `HostBlame#ourEvidence`：抬头说得很清楚，两条夹具的异常链结构完全相同，唯一变量是**最深那一帧落在我们的垫片包里还是模组包里**。`assertTrue(evidence.isPresent(), "抛出点在我们垫片里，必须认出是我方")`。
- `FailureTrichotomyTest`（9 条）管的是 `kind ↔ 证据形态`的绑定（CLS-001），判据输入是 `Attribution` 的三个实现，不碰栈帧。
- `AttributionTableTest` / `CodeLabelRequireTest` 管的是「码 → 债主」映射与单一来源。
- 三者是三个不同的量：**栈帧 → 我方/模组**、**证据形态 → 标签**、**码 → 债主**。没有一条被另一条包含。

**发现（建议派活）**：`HostBlame#ourEvidence` 是「把模组缺陷误认成我方债」与「把我们的缺陷推给模组」之间的唯一闸门，产品有 3 个调用点，却**不在任何条款的 `enforcedBy` 里**。CLS-001 的四档归因口径依赖它，建议把 `HostBlameTest#aThrowSiteInsideOurShimIsOurDebt` 挂进 CLS-001（契约改动只有主能做，这里只提需求）。

### 6.2 `ContractIntegrityTest` vs 冻结链用例 —— 两条判的不是同一个量

| 用例 | 断言 | 判的是 |
| --- | --- | --- |
| `GateSelfProofTest#forgedChainEntryIsRejectedBecauseItsCommitIsNotInHistory:31` | `problems.stream().anyMatch(p -> p.contains("祖先链"))` | 链条目的 `commit` 是否在 git 祖先链里（**锚定**） |
| `ContractIntegrityTest#anchorChainReportsABrokenLinkWhenBothFilesAreHandEdited:374` | `problems.stream().anyMatch(p -> p.contains("重算链断裂"))` | 清单与锚被手改后 `previousEntrySha256` 是否连续（**链接**） |
| `ContractIntegrityTest#chainIsAnchoredToGitHistory:432` | `assertEquals(List.of(), ContractFreezer.chainGitProblems(REPOSITORY_ROOT))` | 上面那条判据在**真实树**上的读数 |
| `ContractIntegrityTest#repositoryRecomputeChainIsLinked:439` | `assertEquals(List.of(), ContractFreezer.chainProblems(REPOSITORY_ROOT))` | 链接判据在真实树上的读数 |

结构是「2 条判据 × {夹具, 真实树}」，四条互补。**保留全部。**

### 6.3 `ContractIntegrityTest` vs `TestSurfacePartitionTest` —— 测试面已经分了两侧，各守一侧

- 测试面是双轨的：**147 个文件逐字节冻结**（`frozen-files.json`，含 `testMethods` 5 242 个方法名），**858 个文件由棘轮守**（`test-ratchet.json`，996 文件 / 4 059 个方法名，只许涨）。
- `ContractIntegrityTest#deletedTestMethodsAreNamedInTheFailure:341` 读的是**冻结侧**的方法名册：`assertEquals(List.of(), deletedTestMethods(REPOSITORY_ROOT), "冻结清单里登记过的测试方法不得消失")`。
- `TestSurfacePartitionTest#ratchetNeverShrinks:115` 读的是**棘轮侧**：`problems.add(entry.getKey() + "：登记 " + … + " 个文件，实测 " + actual)`。
- 两者不重复，而且**缺一条就会有一半测试面无人看管**。附带一条：`everyTestFileFallsOnExactlyOneSide` 断的是「没有第三种状态」——这条才是两侧判据能成立的前提。

---

## 7. 钉在规格里的错误（点名钉的是什么 bug）

### 7.1 `host/LoaderPipelineZeroModsTest.java:72` —— 钉住一个**不在码表里的码**

```java
// 码取自这条路径当前产出的原文（尚未收进 Refusals 常量表），不在这里发明新名字；
assertEquals("MOD_METADATA_MISSING_FIELD", only.code(), () -> "记录必须点名具体的码: " + only);
```

注释自己承认这个码没进 `Refusals` 常量表。按项目规矩「码表是唯一入口：登记一个码就要有产出点，新增产出点就要登记」，这里钉的是**「登记与产出分处两地」这个 bug**：用例是绿的，报表按码聚合时这条码会被算成「未登记码」。
**建议**：把码收进 `Refusals` 常量表（主），用例改引用常量——改断言，所以不在本次审计的权限内。

### 7.2 `failure/FailureTrichotomyTest.java:144` —— 钉了**半条**契约

```java
assertEquals("MIXIN_TARGET_MEMBER_UNRESOLVED", refusal.code(), "视野完整时这条否定有证据，必须原样带出内层码，不许降级成 NOT_PROVEN");
// 这一条只钉码：视野完整时两档必须走出不同的码。kind 另记一笔已知不一致（见本批交付说明），
// 那一条属 failure/** 的产出点，不在本层的写权限内，不许在这条用例里把错的形态钉成规格。
```

钉的是**「`coverage == COMPLETE` 这一档的归因标签没人看着」**：据 AGENTS 记录，`LoaderInternal(..., reproducibleWithoutAnyMod=false)` 会被分类器降级成 `ATTRIBUTION_UNPROVEN`，于是这条码在真实输入上从未产出。**这条用例让报表看起来分类在工作，实际只验了一半。**

### 7.3 `host/patch/PatchProvenanceRefusalTest.java:34` —— 名字说的与断言做的相反

见 §5.4 与 C-3。钉的是「用例名是冻结项，判据已经变了」——名字成了一条反向指标。

### 7.4 `preflight/version/ProfileSpecsLoaderLinesTest.java:129` —— 白名单会成为洞

```java
List<String> allowed = List.of("MappingProfile.java: return dev.unimute.preflight.version.ProfileSpecs.require(\"1.20.1\");");
```

176 落地、`MappingProfile.minecraft1201()` 被删之后，这一行**不再存在**，而 `allowed` 还在：任何一行**文本恰好等于它**的新违规都会被放行。不改判据也不会红，但它守的是一处不存在的代码。
**建议**：与 176 同批把 `allowed` 清空（`List.of()`），让这条用例退化成「该文件零字面量」。

### 7.5 `failure/ModConfigCodesFamilyTest.java:31` —— 钉了一个**自认过渡**的归因

```java
assertEquals(Optional.of(CodeLabels.Owner.MOD_DEFECT), CodeLabels.require(PARSE_BROKEN).owner(),
        "归因是过渡处置：Owner 目前没有「玩家/整合包手改坏」这一档，暂记 MOD_DEFECT");
```

按项目口径「判模组缺陷必须能指向上游同一制品同一失败」，玩家手改坏的配置文件指不到上游。这条用例把**归因口径的空档**钉成了规格；它不是 bug 的回归，但它会让「补上第五档归因」这件事变红。记录在案。

---

## 8. 方法与盲区

**做到了**：全树机械扫描（用例数、断言形态、重复指纹、等价体、跳过点、闸门引用、类注释首句）；对**所有**拟删/拟合并/所有被点名的问题用例逐行读过原文；对 §6 的三处重叠逐个读过双方断言。

**没做到，不许当成结论**：

1. **850 个文件 / 3 227 条用例没有逐条复核判据强度**。它们的「守什么」来自类注释（948 个类里只有 2 个没有类注释：`failure/LoadReportTest`、`host/ClientModelDeclarationNoParentTest`）。「类注释说它守 X」与「它真的能拦住 X 被改坏」是两件事，第二件需要逐条做变异（改一处产品代码看它红不红），本次没做。
2. **「断言是否真的能失败」只做了静态判据**（形态扫描 + 同文件反例核查），没做变异测试（mutation testing）。这是本次审计最大的方法论缺口：本仓库历史上最贵的一次事故（`docs/tlm-accessor-mod-defect.md` 记的那类，把误杀当「判据正确」的正例、而那条证据扫的是未打补丁的字节）就是**静态看起来齐备、动态站不住**的形态。
3. **参数化用例的展开条数没数**：11 条 `@ParameterizedTest` 的实际执行条数取决于 `@ValueSource/@CsvSource`，报表里的总数会比 4 118 大。
4. 用例数与 `test-ratchet.json` 登记（4 059 名）的差 59 条是**正常的**：棘轮是下限，新增用例不必登记；只有「登记的用例名消失」才红。

**下一轮建议的判据（比再数一遍更有价值）**：对 A2/A4 这两层（闸门自证 + 真实制品证据，共 482 + 120 条）做一次定点变异——每次改一处判据源（阈值、码名、表项），要求对应用例变红。这一层红不了，说明闸门是装饰；这一层红了，其余 3 000 条的强度才可以先放着。

---

## 附录 A：948 个测试类，每个「它守什么」（取各类自己的类注释首句，原文；`@用例数` 为该类用例方法数）

```text
dev.unimute.adapt.identity.ForgeLineIdentityTest                                  4  1.20.1 Forge 线的身份作答：答 Forge、不答 NeoForge。
dev.unimute.adapt.identity.ForgeLineIdentityTests                                11  逐件身份判定：family=forge-line 之内的 Forge / NeoForge / 分不清，三档都得判过并数得出来。
dev.unimute.alias.AliasEvidenceTest                                               3  每一行别名的依据都回到仓里的那一格常量上，由用例打开文件逐条核。
dev.unimute.alias.AliasMissTest                                                   9  「认不出来」的三档必须分得开，而且每一档都要留一行。
dev.unimute.alias.AliasTableTest                                                 11  别名表的「正例」与它自己的完整性闸门。
dev.unimute.boot.BootEncodingAndBrandTest                                         6  「上屏/上日志的字节」判据：品牌串必须是 ASCII，子进程输出两种编码都要读得出来， 退回用的字符集来自 native.encoding。
dev.unimute.boot.BootExtraArgumentsTest                                           4  引导链多出来的两条入口：追加 game 参数（--game-arg，可重复）与只打印 classpath。
dev.unimute.boot.BootLoaderProfileTest                                            5  启动入口的硬闸：第三方加载器的 profile 不许当启动入口。
dev.unimute.boot.BootMainJudgementFaceTest                                       11  引导链拒绝时的判决面：exit=1 时 stdout 首行必须是 REFUSED，其下一行是 refusal BOOT/ clause=… subject=… detail=…。
dev.unimute.boot.BootRefusalTest                                                  1  「找不到 java / 缺 jar 时给明确拒绝而不是空指针」的锁。
dev.unimute.boot.BootVersionStringTest                                            1  主菜单左下角那行版本串：必须是我们的名字，不许出现 Forge / Fabric / 原版串。
dev.unimute.boot.BuildStampVersionSourceTest                                      2  「版本」与「版本来源」必须是同一件事的两个说法。
dev.unimute.boot.CommandPlannerTest                                               1  「版本 json → 命令行」这条纯函数行为的锁：同一份 json、同一个布局、同一个目标平台，得到的实参列表逐项相等。
dev.unimute.boot.EarlyVersionTextAsciiTest                                        3  早期路径只许 ASCII：版本串会被烤进启动屏的 PNG（BrandPack → SplashText#requireAscii）， 混进一个非 ASCII 字符就是拒绝启动。
dev.unimute.boot.FatalCodesAreConstantsTest                                       2  「加载器崩了」那一档的码表全部引用常量，且只收「加载器层面不可继续」这一类。
dev.unimute.boot.JvmMemoryTest                                                    3  子 JVM 内存上限：默认值固定、显式值原样保留、写错就拒绝。
dev.unimute.boot.LaunchRequestHostJarPropertyTest                                 5  客户端 jar 退出启动 classpath 之后，接缝仍要认得它——但只能从 -Dunimute.hostJar 这条路上认。
dev.unimute.boot.LaunchRequestTest                                                4  接缝的四样东西必须从「启动器实际给了什么」里认出来，而不是让用户配属性。
dev.unimute.boot.PlayerVisibleVersionTest                                         3  玩家能看见的版本串：只允许出现能解释自己的标识。
dev.unimute.boot.UnversionedTitleSourceTest                                       5  标题上的版本串：没有包内清单时，来源要看得出。
dev.unimute.boot.launcher.Pcl2VersionJsonTest                                     6  锁住别名 json 的往返：生成 → 落盘 → 用我们自己的 VersionManifest 读回，字段逐项相等。
dev.unimute.boot.launcher.VersionMergeDocumentTest                                8  文档级合并（VersionMerge#merge）的判据，以及与既有 VersionMerge#resolve 的边界：
dev.unimute.boot.launcher.VersionMergeTest                                        8  合并语义的四件事：父在前子在后、rules 真过滤、缺库要报出来、入口与 bootstrap-main 缺一不可。
dev.unimute.boot.ui.ArbitrationRereadOrderTest                                    1  「读在写之前」是顺序问题，只能靠顺序解决：界面先读过一次（那时文件还没有）， 宿主写完之后必须再读一次，界面显示的是第二次读到的内容。
dev.unimute.boot.ui.BootFailureCauseChainTest                                     5  首帧必须走到原因链最深处——这条判据的存在理由是一条裁定：模组的类初始化失败不许穿到 Main.main， 只能作为能力缺口记进记录表。
dev.unimute.boot.ui.BootFailureTest                                               8  启动前失败：证据先落盘，人再看见（XKX-18）。
dev.unimute.boot.ui.BootFailureVersionTableTest                                   2  失败页上的游戏版本取自版本声明表，不是写死的字面量。
dev.unimute.boot.ui.BootFailureWindowTest                                         2  失败页「复制」按钮带走的四样：码、首帧、崩溃文件、报告。
dev.unimute.boot.ui.BootProgressLogWatchTest                                      4  进度窗口只在「本次启动真的写了那一行」时才收，否则它会把上一次的日志当成这一次的证据。
dev.unimute.boot.ui.BootProgressTest                                              3  启动界面的三件事实：阶段顺序与中文文案固定、文案表缺键就炸而不是兜底、无图形环境逐阶段一行日志。
dev.unimute.boot.ui.BrandPackTest                                                 2  换皮包的两件事实：纹理真写出来了、options.txt 里真启用了它。
dev.unimute.boot.ui.PhaseEvidenceTest                                             4  「推进」与「卡死」必须在输出上不同形。
dev.unimute.boot.ui.PhaseTrajectoryTimestampTest                                  1  粗粒度轨迹行必须带时间：「慢」与「卡死」不许同形。
dev.unimute.boot.ui.SplashAbsentShapeTest                                         4  启动屏「本次启动说明」那一格：ABSENT 要分两态说。
dev.unimute.boot.ui.SplashArbitrationFormatTest                                   4  写方（host/arbitration 的 ArbitrationSummary.playerLines）与读方 （启动屏的 SplashArbitration）之间的格式契约。
dev.unimute.boot.ui.SplashGapListMatchesCountTest                                 2  启动卡片上的「缺 N」与它后面那一串「缺 X」必须是同一个集合。
dev.unimute.boot.ui.SplashLayoutTest                                              2  启动界面的版面：每一行各占一行，谁也不许压着谁。
dev.unimute.boot.ui.SplashModReportFreshnessTest                                  4  UNIMUTE_PROGRESS mod= 必须说「本次跑的是谁」。
dev.unimute.boot.ui.SplashModsTest                                                8  模组那一格读的是 unimute-report.json，报告写什么就显示什么。
dev.unimute.boot.ui.SplashReportStateTest                                         3  report= 必须是三态：this-run / stale / none。
dev.unimute.boot.ui.SplashSpinnerAndTitleFitTest                                  4  启动屏的两件版面判据（D-1）：转圈不许与任何一行文字相交，标题超宽要省略而不是被硬裁。
dev.unimute.boot.ui.SplashStatusBlockBoundsTest                                   4  状态块必须贴左下角：左边界 ≤ 16、下边界 ≥ 高度-16、与进度条不相交。
dev.unimute.boot.ui.SplashStatusBlockGeometryTest                                 7  状态块与「最近发生了什么」那一列的两条版面判据：不许压进度条、不许与品牌行叠字、整块在窗口内。
dev.unimute.boot.ui.SplashTerminalTest                                            6  窗口的终局：任何终局都要关窗，失败的两种要让人读到码与理由。
dev.unimute.boot.ui.SplashTextGateTest                                            5  加载屏文字一律 ASCII，两向都验。
dev.unimute.boot.ui.WindowTitleBrandOnceTest                                      2  窗口标题只由一处产出。
dev.unimute.boot.ui.WindowTitleLoaderTest                                         7  窗口标题取类的顺序：游戏线程的上下文加载器排第一。
dev.unimute.boot.ui.WindowTitleLogPolicyTest                                      3  窗口标题的日志策略：首次带因、之后只在状态变化时打、收尾一行汇总。
dev.unimute.boot.ui.WindowTitleMainLoopGateTest                                   3  标题线程的总闸：游戏主循环开始之前一次都不许碰 MC 的类。
dev.unimute.boot.ui.WindowTitleUnknownOnceTest                                    5  标题栏不许把 unknown 说两遍。
dev.unimute.boot.watchdog.WatchdogStageConstantsTest                              2  Watchdog 上所有 public static final String STAGE_* 常量都必须是阶段 id。
dev.unimute.boot.watchdog.WatchdogStageMonotonicTest                              3  阶段只许单调前进。判据是纯函数 Watchdog#step(int, int)：倒退时「记录」与「下标不动」必须同时成立—— 只断言「打了 BACKWARDS 一行」不够，因为…
dev.unimute.cache.CacheKeyTest                                                    4  内容寻址键的判据：三个分量缺一不可、只认一种拼写、任意分量变了就是另一个目录。
dev.unimute.cache.LoadCacheFollowupTest                                           2  加载缓存跟进的判据（新增文件，不动已冻结的 LoadCacheTest）：
dev.unimute.cache.LoadCacheTest                                                  14  加载缓存的判据（正反各一条）：
dev.unimute.check.CrossPackageBareNameTest                                        3  SC010 的可执行证据：本包存在同名类型且本文件确实 import 了另一个包的同名类型才判红；其余一律不红。
dev.unimute.check.GapRulesTest                                                    7  SC005 / SC006 的可执行证据（CLS-003）：命中样本逐行精确命中、合规样本零命中、既有违规样本不新增发现。
dev.unimute.check.HostCodeDuplicateConstantTest                                   5  SC009：已登记诊断码只许有一份字面量定义，而且必须就在 HostCodes 里。
dev.unimute.check.ModIdentityLiteralTest                                          5  SC011 的可执行证据：产品匹配路径里的模组身份字面量红、带来源指纹的数据表绿。
dev.unimute.check.RecordGapSinkTest                                               2  SC002 认「记了缺口记录表」的两向证据：以 .recordGap 结尾的被调用表达式算已记录（全限定与裸名同形）， 只有真没记录才红。
dev.unimute.check.SealedFailureBranchTest                                        14  SC007 的可执行证据：sealed 结果类型的失败分支不得被丢弃（命中样本精确命中、合规样本零命中、范围边界零命中、 既有样本不新增发现）。
dev.unimute.check.SealedQualifiedLabelTest                                        2  SC007 的判据必须认「限定嵌套标签」（Inner.Item）这种写法。
dev.unimute.check.StaticCheckRulesTest                                           10  静态检查规则的可执行证据：违规样本精确命中、合规样本零命中、加载器自身零命中（CLS-002/003/014）。
dev.unimute.check.StaticCheckSecondSinkNameTest                                   3  SC008：同一个「记码 + 印一行」的失败汇只许有一个名字。
dev.unimute.check.StaticCheckShimExemptionTest                                    3  钉住 SC003 的垫片范围豁免判据（此前仓库里没有任何用例覆盖它，只有实现）。
dev.unimute.client.ConfiguredModelBuilderVisibilityTest                           2  垫片的成员可见性必须与上游一致——比上游宽松同样是缺陷。
dev.unimute.client.ProviderConstructorVisibilityTest                              3  数据生成 provider 的构造器必须像上游一样是 public——模组要 new 它。
dev.unimute.client.VariantBlockStateBuilderFinalTest                              2  垫片成员不许被我们自己加 final——上游没有 final 的方法被我们封住， 模组覆写它就在运行期踩 VerifyError（模组是按上游编译的，编译期看不见）。
dev.unimute.common.ForgeConfigSpecDefineEnumFinalTest                             2  垫片成员不许被我们自己加 final——上游没有 final 的方法被我们封住， 配置模组就覆写不了，运行期是 VerifyError（不是编译期：模组是按上游编译的）。
dev.unimute.compat.AntTaskShimSurfaceTest                                        11  org/apache/tools/ant/ 垫片面（批次 1）：类能加载、签名与上游一致、做不到的成员抛我们自己的异常。
dev.unimute.compat.CompatContractTest                                             4  版本契约的判据：
dev.unimute.compat.FluidRegistrySurfaceTest                                       2  流体登记面（批次 5c 补强）：FluidTypeRegistry 与 FluidInteractionRegistry 的拒绝路径。
dev.unimute.compat.ForgeAccessTransformerSurfaceTest                              7  forge 垫片面批次 5a（`accesstransformer` 5 + `eventbus` 2 + `gametest` 2 + `logging` 2）。
dev.unimute.compat.ForgeClientNetworkSurfaceTest                                  2  forge 批次 5b：客户端事件的两枚嵌套类型、ServerStatusPing、PathPackResources、 IGeneratedBlockState、Render…
dev.unimute.compat.Log4jCoreContextSurfaceTest                                    6  log4j 垫片面批次 3b：spi/* 两条 + core 的上下文/配置/关停登记处（12 类）。
dev.unimute.compat.Log4jCoreDebtRegisterTest                                      3  `log4j-core` 待偿登记里已实现的那三条：它们必须真的能用，不是「声明了但空转」。
dev.unimute.compat.Log4jCoreMessageSurfaceTest                                    4  log4j 垫片面批次 3a：message/* 三条 + core 的四个类型契约。
dev.unimute.compat.Log4jCorePatternSurfaceTest                                    5  log4j 垫片面批次 3c（收尾）：lookup/StrSubstitutor、pattern/RegexReplacement、 pattern/PatternFormat…
dev.unimute.compat.Log4jLoggerSignatureParityTest                                 8  log4j Logger 垫片面：定长重载与可变参重载必须并存，而且都真的写出。
dev.unimute.compat.Log4jMarkerSurfaceTest                                         6  log4j 垫片的 Marker 家族：公开面按上游 2.19.0 保留，语义按上游实现。
dev.unimute.compat.MixinInternalMemberParityTest                                  3  成员级对齐：模组按上游 javap 写下的调用，在我们这里必须逐条能链接。
dev.unimute.compat.MixinInternalSurfaceTest                                      13  内部私有 API 面：模组的真实调用形态 → 我们的行为，一条一条对上。
dev.unimute.compat.ModLauncherLaunchPluginSurfaceTest                             5  cpw/mods/modlauncher/ 垫片面（批次 2：LaunchPluginHandler 一个缺口类 + 两个签名必需的支撑类型）。
dev.unimute.compat.StringsSurfaceTest                                             3  log4j 的 Strings 是纯字符串运算，必须按上游 2.19 语义真实现，不能留桩。
dev.unimute.compat.VariantBlockStateBuilderFinalTest                              2  垫片成员不许被我们自己加 final——上游没有 final 的方法被我们封住， 模组覆写它就在运行期踩 VerifyError（模组是按上游编译的，编译期看不见）。
dev.unimute.contract.AnchorDeclarationSchemaTest                                  8  CLS-031 的执行器：schema/anchor-declaration.schema.json 必须写清「哪套命名 + 描述符 + 相位证据」， 三族判据码必须已在 Ho…
dev.unimute.contract.ChainGateTopologyTest                                        1  门禁的「这一段改了什么」必须与拓扑无关：从旧基点切出去、后来才把 main 合进来的分支， 它自己的提交不是 from 的后代。
dev.unimute.contract.ChainRewriteBoundaryTest                                     2  历史改写边界自身的护栏。
dev.unimute.contract.ChainSegmentScopeTest                                        2  链条目的「改动集合」只对自己这条线负责。
dev.unimute.contract.Clause006CompletenessTest                                    3  CLS-006「转换要么完整要么拒绝」的执行器。
dev.unimute.contract.ClauseCoverageTest                                           5  CLS-013 的执行证据：每一条契约条款的 enforcedBy 都必须解析到真实存在的 测试方法 / 静态检查规则 / schema 指针。条款一旦脱离执行器，这里立刻失败。
dev.unimute.contract.ClauseRegistryAvailabilityTest                               2  条款表「取不到」这一档必须是可选的，不能把一条真实的制品级拒绝换成加载器错。
dev.unimute.contract.ContractIntegrityTest                                       22  契约冻结门禁：子 AI 不得靠修改契约测试、静态检查规则、决策 schema 或既有样本让自己的产出通过。
dev.unimute.contract.ContractShippingTest                                         3  运行期要读的契约文件必须随产物发布，而且读的时候类路径排在仓库路径之前。
dev.unimute.contract.DecisionValidatorIsFrozenTest                                3  记录类型的判据本体（decision/DecisionRecordValidator）必须被冻结根看住。
dev.unimute.contract.DeliveryDocLabelTest                                         4  AGENTS.md 第 10 条的执行器（CLS-017）：统计表不得伪装成实测。
dev.unimute.contract.FixtureBinaryIsFrozenTest                                    4  测试夹具里的二进制（探针 jar 与它们的 .sha256）必须在冻结清单里，且改一个字节就要被看见。
dev.unimute.contract.FreezerRootsCoverageTest                                     2  「冻结工具的根」与「覆盖测试的根」必须同一口径。
dev.unimute.contract.GateSelfProofTest                                            7  第九轮：门禁对自己的自证。每条用例都在临时仓库里跑真实的 ContractFreezer#freeze， 不经过任何替身；伪造链条目、删文件、用勘误豁免解析这三种攻击各自被拒。
dev.unimute.contract.MinecraftVersionTableTest                                    6  多版本档案（minecraftVersions）的护栏。
dev.unimute.contract.RecordImmutabilityTest                                       3  第六轮致命项（人工复核在 61567b9 上复现）的端到端回归： 「改历史记录的判定字段 + 追加一条带 AMEND_RECORD 的拒绝记录 → freezeContract…
dev.unimute.contract.RefusalCodesExportKindsTest                                  5  码表导出面的人口普查：四族都得在，一条都不许丢，四族之外的名字仍然炸。
dev.unimute.contract.RefusalCodesExportTest                                       6  docs/refusal-codes.json 的守门用例：机器可读码表不许成为第二套词表。
dev.unimute.contract.TestSurfacePartitionTest                                     7  测试面划分的守门用例：src/test 下每个文件要么逐字节冻在清单里，要么落进包级棘轮， 没有第三种状态——两侧都不落的文件在门禁眼里等于不存在，而它偏偏能改判据。
dev.unimute.contract.VersionIdentityAbsentCodeTest                                1  「身份表里没有这一行」是真会发生的事，所以 Refusals.VERSION_IDENTITY_ABSENT 必须能真的产出—— 这条用例把 mcp 行从一份临时契约里删掉，问…
dev.unimute.contract.VersionIdentityMcpPinnedToFmlloaderTest                      2  contracts/version-identity.json 里 mcp 那一行必须同时满足两件事： 经产品入口问得到、且与它真正的家 FMLLoader.MCP_VERSI…
dev.unimute.contract.VersionIdentityTableTest                                     9  版本声明表的护栏（2026-11-29 主导者定）。
dev.unimute.contractscan.RatchetScannerShapeTest                                 17  棘轮扫描器的形态用例：参数化用例与非 public 用例必须被数到，注释里提到的方法名必须不被数到。
dev.unimute.convert.AccessWidenerTransitiveParseTest                              3  transitive-*（AW v2）解析：前缀决定「给谁」，修饰符决定「放宽什么」。
dev.unimute.convert.ClassNamespaceProjectionTest                                  2  官方名 → intermediary 的类级投影：libs/maps/official-mojmap-intermediary-*.tiny 里的 mojmap 列终于被读到了…
dev.unimute.convert.ClassificationSourcesTest                                     9  分类来源的三级判据：实例元数据只筛不造、字节证据只用有无、平票才问人。
dev.unimute.convert.ConverterContractTest                                         8  转换器的输入输出契约：输入最小模组 jar，输出符合 schema/umir-v1.schema.json 的中间表示。 断言既有“必填字段齐全、类型正确”，也有“不可完整转换…
dev.unimute.convert.Corpus1201ProductionPathTest                                  1  45 件 1.20.1 真实语料在转换层的逐件基线：每件的缺口条数不许变多，被拒绝的件必须还是同一个码。
dev.unimute.convert.DependenciesReconcileRealArtifactTest                         1  依赖段核对的正面证据：三种描述符各一件真实制品，把「原文块数 / 承载 / 缺口 / 差」原样打出来。
dev.unimute.convert.DescriptorVersionTest                                         5  目标版本闸门读的是描述符原文，所以要能单独证明「读得对、读不到时说读不到」。
dev.unimute.convert.EntrypointAdapterFormTest                                     4  fabric.mod.json#/entrypoints 的对象形式：{"value": "类名", "adapter": "default"}。
dev.unimute.convert.EntrypointMethodReferenceTest                                 4  Fabric 的「类::静态方法」入口点：规范里的合法形态，architectury 与 fabric-api 的 fabric-containers-v0 都在用。判据是「读…
dev.unimute.convert.FabricDeclarationParsingTest                                 14  M1 · Fabric 声明解析的表驱动测试：把 fabric.mod.json 各字段的合法形态与必须拒绝的非法形态钉死。
dev.unimute.convert.ForgeLineGapTest                                              3  「Forge 线身份分不清」这条债的产出点：只在真的探 NeoForge 面时产出。
dev.unimute.convert.FormatScopeTest                                               5  双描述符制品的格式作用域：只有一套进扫描，另一套的 mixin 与 refmap 0 命中，且判定必须能说出「因为 Y」。
dev.unimute.convert.GapLedgerBucketBalanceTest                                    4  未承载声明分流的桶合计必须等于输入条数，而「声明总数」不是核对。
dev.unimute.convert.GapLedgerDependenciesReconcileTest                            4  依赖段从「不可核对」变成「可核对」：分母来自制品的原始声明，分子是承载 + 缺口（+ 留痕）。
dev.unimute.convert.GapLedgerKindTest                                             6  未承载声明的三种身份必须由 GapLedger.Kind 判定，不靠字段名或字符串前缀暗示。
dev.unimute.convert.GapLedgerSegmentReconcileTest                                 8  逐段核对的正反两面：分母来自原件清单，分子来自 IR 与记录表，差一条就抛。
dev.unimute.convert.GeneratedAccessorNameCaseTest                                 2  @Accessor / @Invoker 没有显式 value 时，成员名由方法名去前缀推定。
dev.unimute.convert.InjectionSelectorAbsentTest                                   2  注入注解没写 method 选择器时必须留痕。
dev.unimute.convert.InjectorMetaAnnotationsAreObservationsTest                    2  三个不是注入器的 Mixin 家族注解落观测桶，两个真缺口留在缺口桶。
dev.unimute.convert.InputKindTest                                                12  输入形态判定：七种形态各一条，判据只看内容（条目名与条目位置），不看文件扩展名。
dev.unimute.convert.InstanceEvidencePassThroughTest                               4  实例级证据（第一级）沿 NestedModules.collect → LoaderClaims.select 传到底并真的参与判定。
dev.unimute.convert.LoadUnitExpansionTest                                         7  装载单元层：一个制品展开成 N 个可独立装载的单元，每份描述符声明各成一个。
dev.unimute.convert.LoaderClaimsCorruptClassTest                                  6  制品里一条 .class 字节坏了：带码拒绝，不许让我们自己崩。
dev.unimute.convert.LoaderClaimsEvidenceLineTest                                  2  「凭什么算实质化」必须到得了摘要：等级是字段，不是散文。
dev.unimute.convert.LoaderClaimsNestedSubstantiationTest                          2  实质化判据必须查「顶层 + 嵌套 jar」，不能只查顶层条目。
dev.unimute.convert.LoaderClaimsNotAModTest                                       6  「不是模组」只在有正面证据时成立：MANIFEST 的 FMLModType 说是库，或外层无描述符但装着内嵌 jar。
dev.unimute.convert.LoaderClaimsPlaceholderTest                                   2  占位描述符的两条判据：它不进编号判定，而且「我们不取它」这件事必须留下一条能被读到的行。
dev.unimute.convert.LoaderClaimsPlaceholderUnreadableTest                         5  占位描述符的读不完那一侧：读不懂就带码拒绝，不许把「认不出的形态」当成「没有这个键」。
dev.unimute.convert.LoaderClaimsTest                                              8  多加载器描述符的归属判定：按「实质化」判，不按描述符份数判。
dev.unimute.convert.ManifestMixinConfigsTest                                      6  META-INF/MANIFEST.MF 的 MixinConfigs: 声明路径。
dev.unimute.convert.MemberNamespaceClassifyTest                                   3  classify 的最后一行曾经恒真，于是 UNKNOWN 这一档在命名空间上从来没有产出过。
dev.unimute.convert.MetadataKeyClassificationTest                                 4  「这个键是什么」决定它进哪一桶：`custom` 是规范允许我们忽略的观测，未知入口点插槽是我们自己的债。
dev.unimute.convert.MinecraftRangeGateFor1211ArtifactsTest                        1  真实 1.21.1 制品的目标版本闸门：它们声明的是 Maven 并列多区间语法，不是单区间。
dev.unimute.convert.MixinConfigKeysTest                                           4  Mixin 配置键表的口径：每个进白名单的键要么有读取点，要么有缺口产出点。
dev.unimute.convert.MixinParentInheritanceTest                                    3  Mixin 配置的 parent：同制品真继承，跨制品记缺口。
dev.unimute.convert.MixinPluginOnlyConfigTest                                     2  "package": "" 的 plugin-only Mixin 配置：合法形态，不许按「缺必填字段」判死。
dev.unimute.convert.MixinPriorityCarriedTest                                      5  配置级排序权重必须真的落进 IR，而不是「校验过 → 记缺口 → 按缺省 1000 处理」。
dev.unimute.convert.MixinRequireOverrideEvidenceTest                              3  mixinRequire.override 的证据行必须说清那个计数要求是谁给的：制品写了 injectors.defaultRequire，就引它的原文；制品没写，就必须明说…
dev.unimute.convert.MixinRequiredDefaultTest                                      5  required 的缺省与 injectors.defaultRequire 的落点。
dev.unimute.convert.MixinSideDeclarationTest                                     11  Mixin 侧别的两条声明通道：fabric.mod.json#/mixins 的对象形式（Fabric Loader 0.15+）与 Mixin 配置里的 client / …
dev.unimute.convert.MixinSliceFamilyTest                                          4  @Slice 的携带与拒绝必须按注解族统一，不许只覆盖被真实语料碰巧用到的那几种。
dev.unimute.convert.MixinVersionGatesTest                                         5  三条「上游会因此跳过或改写、我们照旧应用」的声明：minVersion、plugin、 compatibilityLevel。
dev.unimute.convert.ModAuthorsTest                                                7  作者名要进 IR，而且两种描述符的形态都要按制品原文取。
dev.unimute.convert.NeoForgeConverterTest                                        29  NeoForge 转换器的输入输出契约：META-INF/neoforge.mods.toml 的身份、@Mod 入口点、 [[mixins]] 配置与 M3 依赖映射，以及每…
dev.unimute.convert.NeoForgeIdentityReferencesTest                                4  身份查询符号的扫描器：按引用计，能证伪。
dev.unimute.convert.NeoForgeLineRoutingTest                                       6  1.20.1 的 NeoForge 制品要走 NeoForge 路径，而 1.20.1 的 Forge 制品不许被误判成 NeoForge。
dev.unimute.convert.NeoForgeVersionLineGateTest                                   1  NeoForge 版本线闸的守卫：声明 21.1 线（= MC 1.21.1）的制品必须被拒。
dev.unimute.convert.NestedBundledDuplicateFactTest                                1  同一外层制品夹带同一个 mod id 的多份载荷时，留下哪一份必须写出来。
dev.unimute.convert.NestedJarDeclarationTest                                      3  jars 声明的结局必须按容器在制品里的实际形态给，而不是一律记「内容不可用」。
dev.unimute.convert.NestedJarTest                                                 7  嵌套 jar 展开（Fabric 的 META-INF/jars/、Forge 的 META-INF/jarjar/）。
dev.unimute.convert.NestedModIdCollisionTest                                      2  同一制品里两处声明同一个 mod id：不许静默丢一份。
dev.unimute.convert.NestedModIdDeclaredTwiceTest                                  3  同一个制品的同一个 mod id 声明了两遍：来源不同就是判决，同一来源只留观测。
dev.unimute.convert.NestedModIdSamePayloadDedupeTest                              2  同一父制品里同一个 mod id 出现两处：payload 逐字节相同就去重、不同才拒。
dev.unimute.convert.NestedModuleSameOuterCollisionTest                            3  「同一件外层里同一个 mod id 出现两次」仍按既有判据处理——这次改动没有放宽它。
dev.unimute.convert.NestedModulesBundledTest                                      2  夹带清单必须有产品入口把它交出去，而且形状要与依赖求值那一侧对齐。
dev.unimute.convert.NestedModulesRecursiveTest                                    8  多层嵌套：递归展开、环检测、深度上限、同 id 留痕。
dev.unimute.convert.NestedModulesTest                                             3  内嵌 jar 的数据面：内嵌模组要作为独立模组出现在清单里（自带 id / 版本 / 依赖 / 来源标记）， 只展开一层，超出一层带码拒绝。
dev.unimute.convert.ProvidesDeclarationTest                                       4  fabric.mod.json 的 provides：别名供货声明是生效字段，不是缺口记录表。
dev.unimute.convert.QualifiedSelectorTargetMappingTest                            4  注入目标的类名只有一条归位路：refmap 类级条目 → 索引侧的命名空间投影 → 原样。
dev.unimute.convert.ReaderAnnotationFamilyTest                                    7  注解家族分类：Mixin 家族里 v1 没实现的仍要拒绝，包外注解只留痕不拒绝。
dev.unimute.convert.RealArtifactQuotaTest                                         2  真实大制品必须能进得来：配额是按真实语料的画像定的，不是按想象定的。
dev.unimute.convert.RealArtifactTest                                             12  真实 NeoForge 制品端到端：真正的 Modrinth 下载件走 LoaderPipeline#loadAgainstHostJar（生产入口）。
dev.unimute.convert.RefMapBareNameKeyTest                                         4  refmap 的裸名键：字段条目常只写名字（"x": "f_40220_:I"、"wrapped": …）， 而调用方手里的是 name+descriptor（x:I、wrap…
dev.unimute.convert.RefMapBareNameProjectionTest                                  4  裸名选择器按制品自己的 refmap 投影：三态各归各的，不许折成一个「成员不存在」。
dev.unimute.convert.RefMapClassFromMemberEntriesTest                              2  refmap 的类改名表必须能从成员条目里推出来：类名与成员要来自同一侧。
dev.unimute.convert.RefMapClassRenameTest                                         5  refmap 的类级重命名：键是裸类名、值是裸类名，与成员映射长得很像但不是一回事。
dev.unimute.convert.RefMapFieldEntryTest                                          4  refmap 的字段条目必须能进表、能解析。
dev.unimute.convert.RefMapKeyFormsTest                                            6  refmap 的键形态：裸名、名字带描述符、冒号分隔三种都要认。
dev.unimute.convert.RefMapMemberNameTest                                          4  refmap 的成员名映射：模组源码里写的成员名要换成运行命名空间的名字。
dev.unimute.convert.RefMapMemberValueFormsTest                                    4  refmap 的值形态：这一类此前被当成「读不懂」，于是整条映射静默丢掉。
dev.unimute.convert.RefMapSrgProjectionTest                                       3  refmap 里的 SRG 条目要逐条走投影：投出来的变成官方名，投不出来的逐条点名。
dev.unimute.convert.RefMapTargetApplicationTest                                   2  refmap 的裸类名映射必须真的落到注入目标上：@Mixin(targets=) 与配置里写的 yarn 名 要换成 intermediary 名，否则宿主索引按 inter…
dev.unimute.convert.RefMapTranslateMemberTest                                     9  @Accessor/@Invoker 的目标与 @At(target = …) 的落点：同一个入口 RefMap#translateMember 的三态结局。
dev.unimute.convert.ReflectiveSymbolsTest                                         4  反射样字符串扫描：认得出符号、不把容器路径当类名、读不出来的类记「未解析」。
dev.unimute.convert.SelectorShapeJudgementTest                                    6  转换期必须能把「成员解析不到」拆成两件事，而不是一律记成「成员不存在」。
dev.unimute.convert.ShippedMapsManifestAgreementTest                              3  打包那一步与读表那一步必须说同一件事：同一个资源路径、同一份指纹清单文件名、同一套跳过口径。
dev.unimute.convert.SideDeclarationTest                                           7  侧别声明的转换：fabric.mod.json#environment 与 NeoForge @Mod.dist 都必须落成 UmIr.Side，而不是被当成“v1 没有的表达…
dev.unimute.convert.SliceEndpointDispositionTest                                  6  三个转换器在「不解释的 @Slice 端点」上必须给出同一种处置：这个事实不许因为制品写成 Fabric / Forge / NeoForge 三族而分成三种结论。
dev.unimute.convert.SourceJarCodeIdentityTest                                     7  SourceJar 的配额码身份：每条拒绝印出来的码必须是码表里那一条、有玩家文案、归因为加载器自身。
dev.unimute.convert.SourceJarLimitsTest                                          12  制品加固：畸形 jar（压缩炸弹、路径穿越）必须在展开时被拒绝码拦下，而不是让 OOM 或写到制品外的路径逃逸。
dev.unimute.convert.SourceJarNestedEntryLookupTest                                2  has() 与 requireEntry() 必须是同一份查找。
dev.unimute.convert.SourceJarNestedHasTest                                        1  SourceJar#has 必须能看见嵌套 jar 里的条目。
dev.unimute.convert.SrgMappingTableVisibilityTest                                 1  取表的两个入口必须给同一答案：MappingTables.find(...) 找得到 ⟺ SrgMapping.shared() 非空。
dev.unimute.convert.SrgMappingTest                                                4  SRG→官方名投影的两条方向：表里有的必须投出来，表里没有的必须给出空而不是猜一个名字。
dev.unimute.convert.SrgMappingTinyChainTest                                       4  两表合成链：mojmap-srg-*.tiny + srg-intermediary-*.tiny。
dev.unimute.convert.SrgTablePresenceTest                                          2  随仓的 SRG 表必须能被加载器找到。
dev.unimute.convert.TargetVersionGateTest                                         3  目标版本闸门的三态，一条用例钉一态。
dev.unimute.convert.TargetVersionLoaderLineTest                                   7  目标版本闸门的第二道：加载器版本线。
dev.unimute.convert.TargetVersionUnknownLineTest                                  7  编号表之外的「更新一代」加载器编号必须被拒，且与「合法但更老的下限」截然分开。
dev.unimute.convert.TinyNamespaceGuardTest                                        2  Guard against tiny-table namespace drift: a member row's descriptor must spell its class…
dev.unimute.convert.TruncatedDescriptorRefusalTest                                3  截断的描述符必须带码拒绝，理由要指得出「截断在哪」。
dev.unimute.convert.UnknownMetadataKeyGapTest                                     3  「键我们不认识」与「声明我们没承载」必须走两条不同的路。
dev.unimute.convert.UnselectedDescriptorAccessWidenerTest                         3  多描述符制品里，没被选中的那份描述符声明的 `accessWidener` 不许只留一句 `notLoaded` 就消失。
dev.unimute.convert.adapter.AdapterRegistryPresenceTest                           6  注册点的三件事：登记的就一定有一条结果、缺席是一条带码的拒绝、坏掉的登记一律抛。
dev.unimute.convert.forge.AccessTransformerBlockTest                              4  [[accessTransformers]] 块：1.21 把 AT 拆成「文件 + 命名空间 + 类型」三元组。
dev.unimute.convert.forge.ForgeConverterTest                                     34  Forge 转换器的输入输出契约：META-INF/mods.toml 的身份、@Mod 入口点、[[mixins]] 与依赖映射、clientSideOnly 侧别，以及每一…
dev.unimute.convert.forge.ForgeManifestMixinTest                                 14  MANIFEST 的 MixinConfigs 与 mods.toml 的 [[mixins]] 是同一件事的两种写法。
dev.unimute.convert.forge.ForgeMixinPriorityTest                                  1  Forge 侧同样按值承载 priority / mixinPriority。
dev.unimute.convert.forge.ForgeRealArtifactTest                                   3  真实 Forge 1.20.1 制品端到端：语料里每一件带 META-INF/mods.toml 的制品都必须进入转换层。
dev.unimute.convert.forge.ForgeTopLevelScalarTest                                 1  Forge 侧顶层标量必须收 quoted 字符串。
dev.unimute.convert.member.MemberAnnotationCarriedFactTest                        2  成员级注解按「承载」分流：事实已进 IR 并被消费的不再记未承载声明，没有载体的才算缺口。
dev.unimute.convert.member.MemberAnnotationsTest                                  5  成员级注解的记载与留痕边界：六个注解读成四要素记载（注解 / 成员 / 描述符 / 溯源）， 但记载不放行——UMIR v1 没有成员声明槽位，@Shadow/@Final/@…
dev.unimute.convert.member.MemberHostClaimTest                                    1  「影子成员」这一栏只装宿主里已经有这个成员的声明，而且写法必须是消费方能解析的成员键。
dev.unimute.convert.member.UniqueMembersCarriedIntoIrTest                         3  成员级 @Unique 有了载体之后的契约：写了就进 IR，且不再算缺口；没写不等于「已承载」。
dev.unimute.convert.nativepackage.NativePackageTest                               5  原生包校验的四条判据（用 IDE 给的真实 golden fixture，不是手写包）：
dev.unimute.corpus.SkipLedgerTest                                                 3  「输入没到就跳过」必须在册：src/test 里每一个 assumeTrue/assumeFalse 调用点， 要么登记在这里，要么这条闸门红。
dev.unimute.decision.AmendmentRecordTest                                          4  勘误记录（AMENDMENT）的四条契约：合法形状能通过；哈希不符、指向判定字段、试图把 FAIL 改成通过都拒绝； 读取侧「原文 + 勘误说明」可拼出，而判定字段永远取原文。
dev.unimute.decision.ChecklistVersionTest                                         6  监测清单版本化的行为契约（v1 记录 / v2 记录交叉校验）。
dev.unimute.decision.CommandCatalogTest                                           2  verification-commands.json 自述说「每个 id 的 run 必须指向本仓库真实存在的 Gradle 任务，测试会做交叉校验」—— 这条自述以前没有执行…
dev.unimute.decision.CorrectionTargetAmendmentTest                                2  修正指令的 target 上必须认勘误（AMENDMENT），与 evidence 同一条规矩。两个方向各一条用例：    没有勘误：target 指名的用例已改名 ⇒ 必须报…
dev.unimute.decision.DecisionAmendmentReadPathTest                                7  决策记录也能被结构化勘误，而且勘误只活在读侧：原文件一个字节都不动。
dev.unimute.decision.DecisionRecordSchemaTest                                    11  决策记录格式的可解析证据：正向样本全部通过，负向样本逐条命中预期问题。 只断言“能解析”是不够的——必须证明它能拒绝该拒绝的记录（CLS-009/010/011/012）。
dev.unimute.decision.DecisionRecordTest                                           4  recordType=DECISION 这一类记录的判据：它必须能在仓库里解析。
dev.unimute.decision.RealRecordsTest                                              5  门禁：records/ 下的真实决策记录（不是测试样本）必须全部通过校验器。
dev.unimute.decision.RecordSemanticChecksTest                                    12  第二代语义校验的可解析证据：每一项检查都既要证明“该通过时通过”，也要证明“该拒绝时拒绝”。
dev.unimute.depend.ConflictVersusMismatchTest                                     2  「冲突」与「不匹配」是两件事，判据只差一条：声明种类 + 范围是否真的命中。
dev.unimute.depend.DependencyAttributionConsistencyTest                           2  「归类与自述相反」的机器判据：一条拒绝的自述里写着「我方债」，它就不许被归到模组头上。
dev.unimute.depend.DependencyConflictWitnessTest                                  2  冲突的「最小见证」必须能重算，而不是一句恒真的断言。
dev.unimute.depend.DependencyGraphTest                                           12  跨格式依赖图与版本范围求值：满足就通过、缺失就拒、解析不了就说「我们不支持」并拒、冲突给最小冲突集。
dev.unimute.depend.DependencyGuardTest                                            5  依赖判定的硬规矩：依赖环留痕不拒、provides 冒充拒绝、以及「读不懂范围就说读不懂」。
dev.unimute.depend.DependencyMappingTest                                         19  M3 依赖声明转换契约：Fabric 五段与 NeoForge [[dependencies.]] 子集的无损映射， 以及“无法无损搬运即拒绝”的两类归因（MOD_DEFECT…
dev.unimute.depend.DependencyMaterialCompletenessTest                             3  同一份制品、同一个「必需依赖真的没装」，素材完整度只改归因，不改结不结局。
dev.unimute.depend.DependencyMissingIsEnvironmentTest                             3  「缺依赖」是环境事实，不是模组缺陷（CLS-001，2026-12-20 主导者裁定）。
dev.unimute.depend.DependencyProviderVersionTest                                  5  依赖的「提供方版本」取自集合里那件制品自己声明的版本，我方身份表只在「提供方由我们垫」时生效。
dev.unimute.depend.DependencyProvidesOrderingTest                                 3  判据次序：先问有没有真实提供方，再问平台身份表。
dev.unimute.depend.DependencyRangeAbsentTest                                      5  「没写版本范围」与「范围语法坏了」是两个事实，出口必须不同。
dev.unimute.depend.DependencySideParityTest                                       4  侧别语义在两种描述符格式里必须给出同一个结论：side 是「这条依赖在哪一侧才检查」， 不是一个可以按方言各判一次的字段。
dev.unimute.depend.DependencyTierVisibilityTest                                   3  「我们没看那两档」与「制品真的没带」是两个事实，出口必须不同。
dev.unimute.depend.DependencyUnresolvableInventoryTest                            3  「我们没看全」必须在那条拒绝的理由行里一眼可见。
dev.unimute.depend.ForgeModsTomlTest                                             18  Forge 1.20.1 mods.toml 的依赖子集：mandatory 布尔到 UMIR 依赖强弱的映射、 值特定白名单（ordering="NONE" / side="…
dev.unimute.depend.ForgeVersionSemanticsTest                                     10  Forge/NeoForge 版本字符串的限定符语义：构建标记不参与排序、预发布排在发行版之前、判不了就说不确定。
dev.unimute.depend.InventoryCompletenessChangesOnlyTheAttributionTest             2  素材完整度只改归因，不改结局：两种情形都拒绝启动，但码、归因与证据行不同。
dev.unimute.depend.InventoryIncompleteDoesNotRefuseTest                           1  素材不全（inventory=incomplete）这一档不许记在模组头上。
dev.unimute.depend.MissingDependencyPlanTest                                     10  缺依赖报告必须精确到能照着装（设计见 docs/dependency-supply.md 第一部分）。
dev.unimute.depend.NeoForgeArrayLiteralTest                                       9  TOML 内联数组的读取：provides = ["indium"]、accessTransformers = [...] 这类声明。
dev.unimute.depend.NestedProviderIsAProviderTest                                  3  嵌套模块（JiJ）的 mod id 也是提供者，来源标识必须能区分 self 与 !/。
dev.unimute.depend.OrderingGraphTest                                              6  顺序图：显式 ordering 边成环才致命；依赖环没有顺序边时不致命。
dev.unimute.depend.PlatformIdentityDependencyTest                                 3  平台身份不是依赖：minecraft / fabricloader 这类由加载器替上游作答的 id 永远不参与依赖判定，它们不在「本次加载的模组集合」里是正常形态。
dev.unimute.depend.VersionQualifierPlatformTagTest                                2  版本限定符的归一：「编给哪个 MC 版本」与「自家语义的后缀」必须分开。
dev.unimute.depend.VersionRangePredicateSyntaxTest                                7  真实制品写过的范围形态，一条用例钉一个。
dev.unimute.depend.VersionRangePrereleaseSuffixTest                               2  预发布端点带分段时能求值，而核心版本的元组一个都不许被截断。
dev.unimute.depend.VersionRangePrereleaseTest                                     6  纯数字限定符（Maven 语义）：3.0.0-0 是「含所有预发布」的下界写法，不是「读不懂」。
dev.unimute.failure.ArgRefusalCodeAlignmentGuardTest                              2  实参族拒绝码表（inject/arg/ArgRefusalCode）与它的产出点必须两向对齐：
dev.unimute.failure.AttributionTableTest                                          6  归因表的两条不变式与那一档「取决于覆盖」。
dev.unimute.failure.CapabilityGapCodesTest                                        5  能力缺口码登记表的自检：登记集合与 CapabilityGapCodes.Code 枚举必须一一对应。
dev.unimute.failure.CapabilityGapOwnershipTest                                    2  缺口码表的两个读法必须指同一个桶。
dev.unimute.failure.CapabilityGapTest                                             5  缺口记录表条目的自检：码必须登记、文本不得空、聚合不许吞条目。
dev.unimute.failure.CodeLabelCoverageTest                                         7  文案表的两向自检：有产出点的码必须有文案，有文案的码必须能从码串入口算出一次落地。
dev.unimute.failure.CodeLabelRequireTest                                         11  归属只有一个来源：产出点算出的 Attribution；文案表里那一栏只做交叉校验。
dev.unimute.failure.CodeTableProvisionalSectionTest                               4  provisional 表态：码按设计今天不可达，但必须写明为什么与什么条件下会变可达。
dev.unimute.failure.CodeTableReconciliationTest                                   4  核对判据本身的两条方向都要有用例：该拒的形态真的拒了，该放的形态真的放了。
dev.unimute.failure.DashboardBucketThreeWayTest                                   5  主仪表三桶的可执行证据：造三件分别落在三桶的制品，断言逐件归因与整批统计都对。
dev.unimute.failure.EventCodesTest                                                3  记录事件码不许被当成拒绝码——这条不变式保护的是通过率的分母。
dev.unimute.failure.FailureTrichotomyTest                                         9  三分法：每个标签各由一条真实流水线路径产出，且标签与证据形态一一对应（CLS-001、CLS-004）。
dev.unimute.failure.HostCodesTest                                                 3  宿主诊断码的登记必须与产出点逐字对得上。
dev.unimute.failure.ItemStackCapabilityGapRegistrationTest                        2  ITEMSTACK_CAPABILITY_UNSUPPORTED_ITEM 的登记与产出点必须同时在场。
dev.unimute.failure.LabelCoverageTest                                             2  「登记一个码就要有产出点」的反向一半：每个码都要有一句人话。
dev.unimute.failure.LedgerCodesDescriptionTest                                    3  记录码表（LedgerCodes）的自检：每个码都要有一句人话。
dev.unimute.failure.LoadReportIdentityTest                                        3  模组屏要显示 id / 版本 / 作者，所以这三样必须在报告里，且只有一个产出方。
dev.unimute.failure.LoadReportSkippedVerdictTest                                  2  SKIPPED 属于「没生效」：缺口件不许被算成 PASS。
dev.unimute.failure.LoadReportSummaryTest                                         2  LoadReport#summary() 的三数与各栏计数一致。
dev.unimute.failure.LoadReportSupersededTest                                      2  SUPERSEDED 是独立的一档：本来做了、后来被覆盖，既不能记 APPLIED 也不能记拒绝。
dev.unimute.failure.LoadReportTest                                                6  (无类注释) 用例：artifactsAndDetailsAreSortedRegardlessOfInputOrder, noObservationIsUnknownNeve…
dev.unimute.failure.ModConfigCodesFamilyTest                                      4  配置加载那四个码的归族与产出必须同时成立。
dev.unimute.failure.PlayerFacingCopyVoiceTest                                     8  玩家可见文案的口吻闸门（XKX-91）：主语只能是「加载器」「模组」「游戏」，不许出现第一人称。
dev.unimute.failure.RefusalCycleAndImpersonationBucketTest                        3  两个新码必须落进正确的桶，否则真实拒绝会消失在「其它」里。
dev.unimute.failure.RefusalDetailsTest                                            3  多重拒绝理由的排版自检：聚合计数、逐条点名、超预算时交代剩余条数。
dev.unimute.failure.RefusalHeaderConsistencyTest                                  3  行头的桶名必须等于 tally 里那一栏——这条是「归因在传递中丢失」那类形态的总闸。
dev.unimute.failure.RefusalTableAlignmentGuardTest                                6  整张拒绝码表的两向守卫：登记的每个码都有产出点，产出的每个码都已登记。
dev.unimute.failure.RefusalTallyEventCodeInvariantTest                            2  事件码与拒绝码是两张表，RefusalTally 只收后者。
dev.unimute.failure.RefusalTallyMatchesVerdictTest                                4  判决行与 tally 必须同源：同一条拒绝，两处说法不许不一致。
dev.unimute.failure.RefusalTallySkipSplitTest                                     4  两个跳过计数必须分开：计划级是「可选目标不在」，注入点级是「目标在但注入点没找到」。
dev.unimute.failure.RefusalTallyTest                                             11  统计口径（监测项 M6）：能力缺口与真实加载器缺陷分开计数，且每条拒绝只进一个桶。
dev.unimute.failure.RefusalTemplateFillTest                                       6  模板占位符的两向判据：填得满就把具体名字说出来；填不满就退到通用句，绝不把 {…} 漏给玩家。
dev.unimute.failure.RefusalViewsTest                                              6  一份拒绝、两种渲染：同源、三段顺序固定、用户视图里没有码与类名。
dev.unimute.failure.RefusalViewsThreeKindsTest                                    4  三种真实拒绝走同一份渲染：依赖缺失 / 缺类 / 版本不匹配。
dev.unimute.failure.RefusalsCoverageAttributionTest                               2  「视野完整」是唯一能让「宿主里没有某物」这句否定成立的凭据——这条用例验它真的进了归因。
dev.unimute.failure.ReportAttributionFieldTest                                    3  报表里的归因字段：它必须与产出点判的那一份是同一个答案，进程内与写盘产物都一样。
dev.unimute.failure.ResidualReasonTest                                           11  残余分支的原因枚举：每种"证据不足"都必须被判定到唯一的原因上， 且残余结论仍是 LOADER_DEFECT / ATTRIBUTION_UNPROVEN / CLS-004（…
dev.unimute.failure.TargetVersionMismatchLabelTest                                2  TARGET_VERSION_MISMATCH 的三件事必须同时成立：有标签、渲染得出四段、真实制品走到的就是它。
dev.unimute.failure.UiGapCodesRegisteredTest                                      3  两个 UI 缺口码必须在码表里，而不是只活在 ModsButton 的裸字符串常量里。
dev.unimute.failure.UpstreamGateTest                                              8  上游对照闸：MOD_DEFECT 只有在能指向上游同一制品的同一失败时才成立。
dev.unimute.failure.UpstreamLedgerTest                                            6  上游对照记录的读法与索引口径：按制品内容哈希索引、同制品取最新、读不动就抛。
dev.unimute.host.AbandonedInjectionSummaryTest                                    3  启动摘要里「本次加载放弃的注入」这一节：一行一条（目标 / 能力 / 结局码），没有放弃时只印「无」。
dev.unimute.host.AccessTransformerNarrowingEvidenceTest                           3  收窄型 AT 规则按名字匹配到同名重载时，必须当场产出一行可读的证据。
dev.unimute.host.AccessWidenerApplicationTest                                     4  Access Widener 的应用点：声明要真的落到宿主类字节上（定义期），不是只记在记录表里。
dev.unimute.host.AccessWidenerHostViewEvidenceTest                                4  「类不在我们的视图里」与「类到了、成员没对上」必须是两种原因，且都逐条留痕。
dev.unimute.host.AccessWidenerNotAppliedFactsTest                                 2  一条 AW 声明没落到字节上时必须留一行事实，不许静默原样返回。
dev.unimute.host.AccessWidenerReachAccountingTest                                 1  AW 记录里的 reached：把「这条路径没走到」与「走到了但没有可改的位」分开。
dev.unimute.host.AdaptGapNotRefusalTest                                           6  适配层认不出的形态是缺口，不是拒绝。
dev.unimute.host.ArbitrationFileOnProductPathTest                                 1  产品路径要落 /unimute-arbitration.txt：界面「本次启动说明」那一格读的就是它。
dev.unimute.host.BindingFailureStaysDeliveredTest                                 2  绑定阶段的失败（同模组重复注册 / 重复订阅 / 重复客户端钩子）不许走「没进运行期」那条通道。
dev.unimute.host.BoldWritingMatrixTest                                            9  「豪放写法」政策矩阵的正矩阵：每一族单独加载都必须能跑起来。
dev.unimute.host.BuiltinHookCancellableDeclaredTest                               4  内置注入处理器只要会 cancel() 或 setReturnValue(...)，它的 @Inject 就必须写 cancellable = true。
dev.unimute.host.CallbackInfoBehaviourTest                                        3  垫片 CallbackInfo 的行为证据：这些断言不检查「类在不在、成员在不在」，而是让模组形态的 字节码在注入点真的调用 ci.cancel()，再看目标方法是否提前返回、…
dev.unimute.host.ClassLinkSweepTest                                               2  离线定义 + 链接扫描：把整份游戏（客户端 jar 全部类 + 库 jar 类）按当前的字节来源摆成一张表， 逐个类查常量池里的引用能不能在这一格里解析到。
dev.unimute.host.ClassReferenceSweepTest                                          8  「不许缺类」（CREW 23）的判据：三档 verdict 分开、九列固定、六类引用形态全收、快照可复算。
dev.unimute.host.ClassSpaceAssemblyTest                                           3  装载侧装配：七来源各带坐标与指纹，垫片按前缀切开，嵌套层单列。
dev.unimute.host.ClassTransformsTest                                              6  access 位白名单的两向判据：白名单内真摘掉、白名单外同形类保持原样。
dev.unimute.host.CliProductAbandonedParityTest                                    2  A1 阻断的钉子：CLI 入口与产品入口读同一份放弃清单，且逐字相同。
dev.unimute.host.ClientDeclarationsReportTest                                     4  客户端读数必须同一份值出现在两处：stdout 摘要行（HostRunner#clientSummary）与 unimute-report.json 的 clientDecla…
dev.unimute.host.ClientHookWorldTickGapTest                                       3  世界 tick 两族（START_WORLD_TICK / END_WORLD_TICK）必须落成可见缺口，理由写 no-dispatch-point。
dev.unimute.host.ClientModelAmbientOcclusionTest                                  4  ambientocclusion 是几何中性键：原版自己的模型反序列化器就读它（客户端 jar 里只有一个类 命中该字符串，同处还读 elements/textures/par…
dev.unimute.host.ClientModelDeclarationNoParentTest                               4  (无类注释) 用例：aModelWithoutParentIsAcceptedAsADeclaration, aPresentParentIsStillValidated
dev.unimute.host.ClientModelIdentifierTest                                        2  资源路径 → 模型标识符：`assets//models/.json` 必须变成 `:`。
dev.unimute.host.ClientModelMetadataKeysTest                                      7  模型判据 = 原版能反序列化的键集（依据见 ClientModelScanner 的类注释：原版 BlockModel$Deserializer 读 parent/textur…
dev.unimute.host.ClientModelReferenceClosureTest                                  4  扫描面 = 被引用闭包覆盖的模型：原版 ModelBakery 只烘焙被 blockstates 与 models/item 入口引用到的模型（再顺着 parent 往上走），…
dev.unimute.host.ClientModelValueShapeTest                                        9  「原版读得出来的键」不只要求键存在，还要求取值/形态与原版一致——判据可以比原版严，不许比原版宽。
dev.unimute.host.CompileViewAccessWidenerTest                                     3  编译视图的 access widener 通道：上游靠自带 AW 放宽的私有成员，编译期也必须是放宽的。
dev.unimute.host.CompileViewNestedWideningTest                                    1  放宽嵌套类必须同时改外层那份字节的 InnerClasses 条目。
dev.unimute.host.CompileViewSupersetTest                                          3  「加宽视图必须是源 jar 的超集」这条判据的两向用例。
dev.unimute.host.ConfigRegistrationReachesTrackerTest                             3  「写进容器的那一份必须同时进读盘记录」——一条只会走产品路径的判据。
dev.unimute.host.ConstructorAbsenceAttributionTest                                1  构造器入口点「缺构造器」时的归因：必须是构造器那一档，不许落成「方法不存在」。
dev.unimute.host.ConstructorEntrypointTest                                        1  构造器作为入口点：Forge 的 @Mod 就是这种形态（类本身是入口，实例由构造器造出来）。
dev.unimute.host.ContainerChoicesTest                                             6  同一个 mod id 有多份不同字节的副本时，用哪一份是玩家的事：有界面就问、选了就落盘； 没界面/关窗/`--strict` 就带码拒绝并点名全部来源；同字节则去重、不打扰玩家。
dev.unimute.host.CrossArtifactDependencyOrderTest                                 1  跨制品依赖必须按整个集合判，不能按单件判：A 依赖 B、B 就在同一集合里只是排在后面。
dev.unimute.host.CrossModPatchWiringTest                                          3  三组夹具，走的是产品装配入口 InjectionWiring#apply（LoaderMain --execute 调的就是它）：
dev.unimute.host.DeferredRegisterSurfaceTest                                      5  垫片 net.minecraftforge.registries.DeferredRegister 的公开面与上游 47.4.28 的描述符逐条对齐。
dev.unimute.host.DeferredToBusIdempotencyTest                                     2  DeferredRegister#register(IEventBus) 落地时刻的幂等判据。
dev.unimute.host.DeferredToBusRecognitionTest                                     2  注册扫描面对 DeferredRegister#register(IEventBus) 的两种结局：认得下、认不下就带码记。
dev.unimute.host.DependencyGapDoesNotRefuseTest                                   1  依赖层的能力缺口不是拒绝：默认继续加载、逐条记进「本次放弃了什么」，--strict 才中止。
dev.unimute.host.DispatchSitesEvidenceTest                                        7  DispatchSites 的执行器：表里每一行都必须指到一处真实的、可达的投递点。
dev.unimute.host.DuplicateModIdTest                                               2  跨制品重名：两个制品声明同一个模组 id 时，必须显式拒绝 + 停止，并把「哪个制品和谁撞了」写在一行里。
dev.unimute.host.EnchantmentCategoryCreateSemanticsTest                           2  EnchantmentCategory.create(String, Predicate) 的语义：造出来的实例必须按传入的 predicate 判。
dev.unimute.host.EntrypointArgumentProviderTest                                   6  运行时提供方契约的形状：声明源唯一、实参按描述符顺序、清单外的类型与缺失的来源都必须是响亮的失败。
dev.unimute.host.EntrypointArgumentShapeMismatchTest                              6  ENTRYPOINT_ARGUMENT_SHAPE_MISMATCH：入口点实参与形参对不上时，归因是本方、detail 必须带下标。
dev.unimute.host.EntrypointArrayParameterShapeTest                                6  入口点参数的数组形态：维度必须一位不少地保留。
dev.unimute.host.EntrypointAttributionOrderTest                                   2  归责顺序的回归用例：两处「说错了是谁的错」的形态，都曾经真的错过。
dev.unimute.host.EntrypointContextLoaderTest                                      1  入口点执行期间，Thread.currentThread().getContextClassLoader() 必须是这个模组自己的加载器。
dev.unimute.host.EntrypointInaccessibleAttributionTest                            3  入口点的两个「拿不到构造器」场景必须分属两个债主，且互不兜底。
dev.unimute.host.EntrypointLedgerConsistencyTest                                  1  同一份日志里两处不许相反：派发成功之后，「本次加载我们放弃了什么」里不许再写 「没派发 [ENTRYPOINT_NOT_REACHED]」。
dev.unimute.host.EntrypointLedgerExitTest                                         1  入口点记录表必须走到调用方给的那个出口，不许在装配点写死 System.out。
dev.unimute.host.EntrypointOnlyProbeModTest                                       2  第十三轮 S5 探针的制品形态：1.20.1 纯 Fabric、只有一个 main 入口点、没有 Mixin 的模组。
dev.unimute.host.EntrypointOrderingTest                                           4  入口点执行顺序的四条夹具：登记 → 触发（只一次）→ 兜底 → 已引导时跳过。
dev.unimute.host.EventBusIdentityTest                                             5  总线身份：MinecraftForge.EVENT_BUS（一条游戏总线）与 getModEventBus()（每模组一条） 是互不投递的两张表。
dev.unimute.host.EventBusSubscriberRegistrationTest                               2  @Mod.EventBusSubscriber 必须真的被登记进派发机 —— 这是 Forge 最常见的订阅写法。
dev.unimute.host.EventDispatchCoverageTest                                        3  「记下了」与「派发过」必须是两件事：六个事件身份里只有四个在本路径上有派发点， 剩下两种（玩家进出）凡是有人订阅，都要在报告里落一行写明缺协作对象的缺口。
dev.unimute.host.EventDispatchFailureIsolationTest                                3  异常传播：逐监听器隔离、归族记录、--strict 才中止——这是我们有意识不抄上游的一条。
dev.unimute.host.EventDispatchListenerTypeTest                                    7  派发机只按类型放行，绝不把事件 checkcast 成监听器声明的类去「试一试」。
dev.unimute.host.EventGapCodeTest                                                 2  派发记录表里的缺口行必须带码，而且那个码与缺口记录表是同一个常量。
dev.unimute.host.EventThreadSemanticsTest                                         3  派发线程语义：监听器在投递方那条线程上被调用，加载器从不搬运线程。
dev.unimute.host.EventWiringTest                                                  6  事件订阅从「扫到的声明」到「真的被派发」这一条线的判据。
dev.unimute.host.FabricApiShimsRetiredGateTest                                    2  产物里 net/fabricmc/fabric/ 的类数必须是 0。
dev.unimute.host.FabricEventDispatchTest                                          4  派发面的核心：反射读模组类上的事件字段 → 调那个事件对象的 invoker()。 我们只负责「点着那一个事件对象」，listener 数组与派发语义都在 fabric-api…
dev.unimute.host.FabricEventEndToEndTest                                          3  端到端（不经人手交 listener）：扫描生成的模组类 → 得到的 Registration → 派发 → 回调体真的被执行。
dev.unimute.host.FabricEventScannerTest                                           5  Fabric 事件扫描器：只认「GETSTATIC . + register(...)」这一形态， 且回调只有 lambda 的方法引用（LambdaMetafactory 的…
dev.unimute.host.FabricLoaderEntrypointsTest                                      5  FabricLoader#getEntrypoints 一族必须返回真实数据，不是空表、也不是抛异常。
dev.unimute.host.FabricLoaderShimTest                                             3  net.fabricmc.loader.api 这一族垫片：模组第一次调用加载器身份查询时不能再 NoClassDefFoundError。
dev.unimute.host.FacadeGapReachesAbandonedSummaryTest                             6  HostBridge.recordGap(...) 记下的门面缺口必须出现在启动摘要里，0 条时也必须打一句 `none`。
dev.unimute.host.ForgeAttributionTest                                             3  合法 Forge 制品的归因：有转换器之后，它不得再被判成「加载器没有转换器」，也不得把我们的缺口记到模组头上。
dev.unimute.host.ForgeCancelableClassSurfaceTest                                  4  类级 @Cancelable 面：该带的一格真的带上了，该抛的还在抛。
dev.unimute.host.ForgeInjectionInterfacePresentTest                               3  注入表点名要补的每个 IForge* 接口，垫片包里必须真的有这个类。
dev.unimute.host.ForgeLifecycleStageDispatchTest                                  5  模组生命周期阶段的派发：FMLConstructModEvent / InterModEnqueueEvent / InterModProcessEvent / FMLClie…
dev.unimute.host.ForgeRegistriesKeysTest                                          3  ForgeRegistries$Keys 的形状与取值来源。
dev.unimute.host.ForgeSpiLocatingShimTest                                         4  forgespi 的 IModFile 这一族在宿主里的形状：成员签名必须与上游逐字一致， 而且模组能在一个真实的加载器里解析到它。
dev.unimute.host.GameClassRemapTableTest                                          3  整份重写只认一种表：tiny 2 0 official mojmap intermediary（第一列是混淆名）。
dev.unimute.host.GameClassRewritingTest                                           4  原版 jar 里的每一个类都必须过改写器，不是「对照表里改得动名字的类」才过。
dev.unimute.host.GameCrashReportTest                                              3  游戏起来之后再崩，必须崩在玩家认得的那一页上；窗口不在时不许走这条路。
dev.unimute.host.GameDirRequiredTest                                              4  游戏目录只认 --gameDir：缺了就带码拒绝，不回退进程当前目录。
dev.unimute.host.GameEventAnchorLedgerTest                                        2  锚点记录表的可执行判据：GameEventAnchors 里每一条「可注入」的原版落点， 都必须在真实的 1.20.1 intermediary 客户端 jar 上点得出那个成员…
dev.unimute.host.GameEventDispatchTest                                            6  游戏内事件派发的真派发判据（输入 / 实体入世界 / 物品提示 / 按键登记）。
dev.unimute.host.GameLandingTest                                                  4  游戏内路径的加载期绑定与落地：此前它在游戏里只 defer 入口点，扫描与绑定一件都没做， 于是 registered 恒 0、事件与客户端钩子从来没装上过——那不是口径问题，…
dev.unimute.host.GapAttributionNeverVanishesTest                                  4  B3：归不到制品的未完成项不许让那一件判「完全生效」，而且不许从三处出口里整个消失。
dev.unimute.host.GaveUpThroughModelTest                                           2  三节的唯一数据入口是 LoadOutcomeModel#gaveUp，渲染只有 StartupGaveUp#lines() 一处。
dev.unimute.host.GroupModePerArtifactJudgementTest                                1  组模式下一件制品的拒绝不许停整组：每件都要有判决行，被拒的只记它自己。
dev.unimute.host.HandoffOutputStaysOutOfRepoTest                                  4  生成器不许把仓库当缺省输出目录。
dev.unimute.host.HealthMonitorAtGoalTest                                          2  到达 boot:main-loop 之后，健康采样不许再报 BUSY：那一段的正确表述是「已到目标、等证据点」。
dev.unimute.host.HealthMonitorCpuSampleTest                                       2  本进程 CPU 占用采样必须在有 API 的 JVM 上给出真读数。
dev.unimute.host.HealthMonitorTest                                                4  健康判据：「慢」与「死」必须分得开。
dev.unimute.host.HostAdapterBindingTest                                          10  适配层把扫描结果接到宿主执行面的判据：注册真的落表、事件真的挂上、客户端钩子登记得住。
dev.unimute.host.HostAtTargetRefMapLiteralTest                                    2  @At 落点必须按 refmap 的三段（owner + 名字 + 描述符）翻，而且 owner 要用 refmap 声明的那个。
dev.unimute.host.HostBlameTest                                                    3  归因判据的唯一变量是抛出位置在谁那边。
dev.unimute.host.HostClassAbsenceTest                                             2  「我们找不到某个类」这一档必须带码离开加载器，不许以 NoClassDefFoundError 或诊断工具自己的异常形态逃出去。
dev.unimute.host.HostClassAliasTest                                               3  宿主类的别名：同一个类以另一套命名空间的写法被问到，必须交回同一个 Class。
dev.unimute.host.HostClassLoaderModVisibilityTest                                 3  宿主加载器解析模组类：拿回来必须是模组加载器定义的那个实例（同一个类型身份）。
dev.unimute.host.HostClassLoaderShimVsModPriorityTest                             7  垫片与模组同名时的按族优先级：模组优先族先问模组装载器，身份族仍由我们作答。
dev.unimute.host.HostEntrypointTest                                               8  入口点执行的可运行判据：入口点必须被真的调用，而不是在日志里写一行字符串。
dev.unimute.host.HostIndexSourceTest                                              3  接缝的索引建源：客户端 jar + 版本 json 声明的库，库里的父类必须真的进索引。
dev.unimute.host.HostInjectionWiringTest                                          3  注入接线的两条判据：变换后的宿主字节真的被类加载器用上；记录表真的进得了加载报告。
dev.unimute.host.HostLoaderSignatureIsolationTest                                 6  宿主包 child-first 与「我们定义的字节永远不带 signer」两条判据，外加持缝的注入摘要。
dev.unimute.host.HostMemberProjectionThreeTableMissTest                           2  成员名三跳全空时的结局：不编名字，并且那一行自证要能把三种「没翻到」分开。
dev.unimute.host.HostNamespaceOwnershipTest                                       4  「这四个 com.mojang 前缀归宿主加载器命名空间」的两条判据：启动摘要里那一行，以及解析出来的是同一个类。
dev.unimute.host.HostPipelineTest                                                 1  端到端判据：一个「有物品注册 + 一个事件 + 一个 tick 钩子」的模组真的在这个宿主里跑起来。
dev.unimute.host.HostProvidedDependenciesTest                                     2  HOST_PROVIDED 那张表的防回归用例：依赖「我们提供的身份」不算缺依赖。
dev.unimute.host.HostRunnerContainerPlanTest                                      5  一个 mod id 只对应一个容器：同 id 多件单元在装配入口按 payload 分档，整批不许因此崩。
dev.unimute.host.HostShimSourceTest                                               5  垫片字节源：宣布由我们提供的每个上游前缀，必须真的取得到字节，并且只由宿主加载器 define。
dev.unimute.host.IModInfoSurfaceTest                                              7  IModInfo 的垫片面：签名按上游全声明，能答真值的答真值，答不了的抛带码的 UnsupportedOperationException。
dev.unimute.host.IndexCoverageTruthTest                                           4  视野自述那一行（host-index coverage=…）必须由实际读到的清单算出来，不许是一个字面常量。
dev.unimute.host.IndexHitReportTest                                               1  索引自证里的命中行必须印出来：记了没人读，和没记一样。
dev.unimute.host.InheritedInterfaceMemberProjectionTest                           3  继承来的接口成员必须沿父链投影出运行期名。
dev.unimute.host.InjectMethodElementTypeTest                                      2  垫片 @Inject#method 的元素类型必须是 String[]。
dev.unimute.host.InjectionWiringBuiltinSectionTest                                3  内置垫片站点与模组自己的注解分两栏（XKX-56）。
dev.unimute.host.InputSortingTest                                                 9  mods/ 的防呆分拣：认得出不是模组的，搬到它该去的目录；认不出的，原样留着并记一行事实； 恶意/畸形输入带码拒绝。
dev.unimute.host.InterfaceInjectionIdempotenceTest                                6  接口注入的三件事：真的长上去了、重复注入是幂等的、目标不存在要留痕而不是崩。
dev.unimute.host.InterfaceInjectionStartupInstallTest                             2  接口注入表必须在产品路径上装：装与不装是两条完全不同的加载链。
dev.unimute.host.InterfaceShimAbsentTest                                          5  垫片缺席时的两条路：接口不写进 interfaces 表、引用也不许生成，只留一行带码事实。
dev.unimute.host.IntermediaryNamesColumnParityTest                                1  同一张 tiny 表，两条路径必须看见同一个名字：GameClassRemap（整份重写）与 IntermediaryNames#mapClass（运行时查名字）。
dev.unimute.host.InventoryDoesNotEnterTheDenominatorTest                          1  提供方清单（inventory）只当提供方：不进逐件判决、不进分母。
dev.unimute.host.JarInJarDependencyTest                                           2  jar-in-jar 里带的模组必须进装载集，否则「声明了对它的依赖」会被判成缺依赖——那是误杀。
dev.unimute.host.JarVersionPlaceholderTest                                        2  ${file.jarVersion} 必须在转换期就代入成真值，依赖求值才拿得到可比较的版本。
dev.unimute.host.KeepGoingFlagTest                                                1  --keep-going 的契约：只在装配面有意义。
dev.unimute.host.LambdaSamMappingTest                                             2  lambda 的调用点名字必须按它实现的接口映射：invokedynamic 里的 name 就是 SAM 方法名，改接口方法名却不动这个名字，lambda 类就一个 SAM …
dev.unimute.host.LandingChoiceGateTest                                           11  注入落点冲突的「问玩家」这一步：问一次并落盘 / 复用旧键并留痕 / 无界面拒绝 / strict 不问 / 比不出来直接拒。
dev.unimute.host.LibraryInventoryWiringTest                                       2  归因行里那一格库条数（libs=）与由它算出的 coverage=：三态都必须能指着说清。
dev.unimute.host.LibrarySetAttributionTest                                        2  缺类时「是不是我们这一栏钉住的库少了」这条归因，两个方向都要钉住。
dev.unimute.host.LoadClassSetNestedDepthTest                                      3  类集合必须下钻到第 2 层嵌套容器：那一层的类在制品里，就不许答 Absent。
dev.unimute.host.LoadClassSetTest                                                 3  「本次加载有哪些类」是一等公民：一个对象、与转换同源、并且分得清「查不到」与「不存在」。
dev.unimute.host.LoadOrderDuplicateIdTest                                         5  同一个 mod id 落在多件单元上时装载顺序仍然给得出：排序不吃「id 唯一」这条不成立的假设。
dev.unimute.host.LoadOrderTest                                                    8  五档装载顺序：每一档的落位、判不出时的退档留痕、同输入同顺序、以及「依赖结论只吃 DependencyGraph」。
dev.unimute.host.LoadOrderTierOneFactsTest                                        4  第 1 档（机制修改）的两条证据必须由真字节与真条目名回答，且「没取到」必须能被数出来。
dev.unimute.host.LoadReportHandleTest                                             1  报告句柄：「界面先读、落盘后读」必须拿到同一个对象，而不是同一套算法算两遍。
dev.unimute.host.LoadReportPartialRefusalMergeTest                                2  组模式里「已经放行的制品」与「逐条被拒的声明」必须落在同一行上。
dev.unimute.host.LoadReportSessionTest                                            3  报告句柄的会话边界：新的一次启动不许看见上一次的报告。
dev.unimute.host.LoadReportWriterUniqueNameTest                                   2  报表里「一个 mod id 一行」的唯一性：两件不同的 jar 各夹带同一份嵌套库时，必须出两行，而不是整批看不到判决。
dev.unimute.host.LoadUnitPipelineTest                                             3  装载单元走的是产品那条路：LoaderPipeline#convert 交出的 LoaderPipeline.Stage.Converted 与逐件判决 LoaderPipel…
dev.unimute.host.LoaderIdentitySelfEvidenceTest                                   2  身份作答的自证行必须同时说出「表从哪来」与「我们答哪些 id」。
dev.unimute.host.LoaderLibraryRulesTest                                           2  版本 json 的库规则求值：平台不适用的库不计入 coverage 的「声明」分母。
dev.unimute.host.LoaderMainAssembleOnlyTest                                       4  LoaderMain --assemble-only：只装配、不启动，让注入面在不起游戏的情况下被量到。
dev.unimute.host.LoaderMainMappingSourceTest                                      4  --mappings 那张表的来历必须写在判决行里：三档各自一句话，一个布尔都不够。
dev.unimute.host.LoaderMainTest                                                   7  生产入口 LoaderMain 的可运行契约：退出码三档、stdout 的内容、stderr 的用法。
dev.unimute.host.LoaderNestedNotesTest                                            3  嵌套载荷缺口必须出现在 CLI 判决路径上：convert/NestedModules 产出到 nestedNotes()， 而此前只有游戏内那条路（HostLauncher）…
dev.unimute.host.LoaderPipelineTest                                              12  装配层的端到端契约：宿主 jar 的类结构决定注入目标是否可解析，多模组共享一个静态计划， 任一环节拒绝即整体拒绝。
dev.unimute.host.LoaderPipelineZeroModsTest                                       2  零制品的那次运行必须计划零模组并继续，不是拒绝自己；全部制品被拒时必须带着记录拒绝。
dev.unimute.host.LoggerSurfaceTest                                                3  log4j Logger 垫片的定长重载面与占位符替换。
dev.unimute.host.MappingNamespacesTest                                            4  命名空间词汇的解析：产品说「官方名（official）」，表头里那一列可能叫 mojmap。
dev.unimute.host.MappingRoleHeaderTest                                            3  角色判据按表头列数取，不按格位钉死：源 = 命名空间列表的第一个、目标 = 最后一个。
dev.unimute.host.MappingTablePinningTest                                          4  映射表指纹核对：命中之后必须按发行物自带的清单核实际字节，四种结局各自一条用例。
dev.unimute.host.MappingsAbsentRefusalTest                                        3  缺映射表要「带码拒绝」，不许裸 NPE。
dev.unimute.host.MemberNamespaceFactsTest                                         3  P5 的事实收集：@Shadow / @Overwrite / @Accessor / @Invoker 的声明是 宿主已有成员的重述或替换，不是新增。
dev.unimute.host.MemberNamespacePlanGateTest                                      8  P5 改名的事实门：只有「这条 mixin 对这一宿主类」本次有被接受的注入计划，它声明的成员才进改名表。
dev.unimute.host.MemberNamespaceRewriteTest                                       7  成员命名空间的字节层：改名要改到位，漏改要拒。
dev.unimute.host.MemberOwnerRelocationTest                                        8  归位判据的三条边界：owner 自己声明 → 不动；父链恰好一处 → owner 与名字一起挪；零处/多处 → 不猜并留痕。
dev.unimute.host.MemberOwnerRelocationWiringTest                                  2  归位接在整份重写之后：这条引用的形状必须一路穿过 tiny-remapper 后仍然对得上。
dev.unimute.host.MemberProjectionEntryParityTest                                  1  「成员名解析」两个入口今天必须给同一个答案——`ModByteProjection.mapMethodName`（模组字节改写那条路） 与 `HostMemberProject…
dev.unimute.host.MissingDependencySectionTest                                     4  缺依赖的照装清单必须进 unimute-report.json，且一栏不缺。
dev.unimute.host.MixinClassBytesAbsentTest                                        2  两个读取方对同一件制品的视野：转换期先判「混合类不在制品里」，宿主期再判「条目读不出来」。
dev.unimute.host.ModByteResidueGateTest                                           7  模组字节残留门的三分判决，走产品实际走的那条路（ModByteProjection#project）：
dev.unimute.host.ModClassLoaderAbsenceReasonTest                                  1  父层与本层都说「没有」时，两个理由都要留在证据里。
dev.unimute.host.ModClassLoaderExposureTest                                       2  ModClassLoader 的暴露面：这个加载器服务的类是一个整集，不是只给「按名字猜得到的那几个」。
dev.unimute.host.ModClassLoaderIdentityOwnershipTest                              4  模组自带「身份族」同名类时，不许 child-first 自己 define 一份。
dev.unimute.host.ModConfigEventBusDispatchTest                                    3  配置生命周期事件走模组生命周期总线：这是上游语义，也是我们曾经写反的那一条。
dev.unimute.host.ModConfigLoadingDispatchTest                                     2  配置生命周期事件的产品路径：读盘那一步真的把 ModConfigEvent.Loading 投给了订阅者。
dev.unimute.host.ModConfigLoadingTest                                             1  配置文件不存在时的结局：不加载、不假装已加载、留一行点名文件与人话理由。
dev.unimute.host.ModIdDuplicateVersusBundledLibraryTest                           2  「同一个 mod id 出现两次」要分三种形态，两两不许互相折：
dev.unimute.host.ModJarFileSystemsTest                                            2  模组写 Paths.get() 必须两次都成功——这要求我们把该 URI 的 zipfs 打开并留着。
dev.unimute.host.ModMappingProjectionTest                                         3  模组类投影的两向判据：有表时真的换名，没有表时说得出「没有表」。
dev.unimute.host.ModVersionViewTest                                               5  ModVersionView：依赖声明的三个真值与三个「我们还没读」的键。
dev.unimute.host.ModifyConstantThroughWiringTest                                  1  转换期把 @ModifyConstant 记成 MIXIN_INJECTOR_UNSUPPORTED 缺口，而注入层其实会把它落地 —— 本用例把这条「记录与实做分离」钉在产品…
dev.unimute.host.ModsButtonForgeGeometryTest                                      4  主菜单「Mods」按钮的几何：与 Forge 47.4.28 同源同值，并且永远不是一根竖条。
dev.unimute.host.NeoForgeEntrypointTypeNamesTest                                  2  1.20.1 的 NeoForge 入口点参数类型不许出现 net/neoforged：那是 1.21 线的包名。
dev.unimute.host.NestedGapCodeShapeTest                                           2  GAP 明细里的 code 必须是已登记码，不许是中文句子或观测标签。
dev.unimute.host.NestedJarProfileSeamTest                                         2  内嵌 jar 取的是外层那一个档：档案与投影表由装配点递下去，内嵌层不许自己再取一份。
dev.unimute.host.NestedModuleDependencyTest                                       2  一个 jar 装多个模组时，嵌套模块必须进 UMIR 与依赖校验的模组集合。
dev.unimute.host.NestedModuleReportFoldTest                                       3  两件外层各夹带同一份嵌套模块：整批仍出报表，且「这两件都夹带了同一份」这条信息可查。
dev.unimute.host.NoFabricModelApiShimTest                                         1  Fabric 的模型 API 那一族由 `fabric-api` 模组自己提供，我们一个类都不垫。
dev.unimute.host.NothingAssembledReportTest                                       4  「一件都没装配出来」不许写成「每一件都被拒」。
dev.unimute.host.PlanPhaseEventGapVisibilityTest                                  2  事件面的能力缺口必须在计划面就看得见，而不是只在装载期露一次。
dev.unimute.host.PlanSurvivorsTest                                                6  计划期唯一性的出口守卫：存活集合与本次输入的制品清单一一对应。
dev.unimute.host.PostedForgeEventSubscriptionTest                                 2  「我们真的 post 过这个事件」必须让缺口消失；「真的没人 post」必须仍然记缺口。
dev.unimute.host.PostedForgeEventsCallerTest                                      2  「已投递表」的第二个判据：投递点必须可达。
dev.unimute.host.PostedForgeEventsDriftTest                                       2  「已投递表」（PostedForgeEvents）不许漂：表里每一行都必须指到一个真实的投递点。
dev.unimute.host.PreLaunchBeforeMainTest                                          2  对照用例：上游 preLaunch 在游戏主类之前跑（fabric-loader Knot.java:156， PreLaunchEntrypoint.java:20-28），…
dev.unimute.host.PrivateConstructorEntrypointTest                                 1  构造器入口点的另一半判据：构造器存在但 private 时必须落 ENTRYPOINT_INACCESSIBLE（我方债）， 不许兜到 ENTRYPOINT_CONSTRUCT…
dev.unimute.host.ProcessExitWithinSecondsTest                                     1  加载器进程必须能自己走到终点：进程里有非守护线程时也一样。
dev.unimute.host.ProjectedTargetCoverageTest                                      7  投影后的字节引用了索引确认不了的宿主类 ⇒ 产出 HOST_INDEX_TARGET_ABSENT，并进启动摘要的缺口记录表。
dev.unimute.host.ProjectionCacheGapParityTest                                     2  A2：缓存开 / 关两跑，`gap` 集合必须逐项相等（键与原因都要相等，不只是条数）。
dev.unimute.host.ProjectionCacheWarmColdTest                                      2  投影持久化缓存的冷热一致性：
dev.unimute.host.ProjectionSemanticVersionTest                                    3  「转换器版本」的覆盖面判据：它按包扫描参与投影语义的类，所以
dev.unimute.host.ProtectionDomainLocationTest                                     3  我们定义出来的类必须带位置、不带证书：模组读自己（或原版类）的 jar 位置是生态常见写法， 位置为 null 时那一行会在模组的入口点里直接 NPE，而报错指向模组。
dev.unimute.host.RealArtifactTraceTest                                            5  第八轮：第七轮的判据必须在真实制品上成立，而不只是合成 fixture。
dev.unimute.host.RefmapDeclaredNameTest                                           4  refmap 的查找次序：配置声明的 "refmap" 排第一，约定猜的候选在后。
dev.unimute.host.RefusalCodesComeFromTheRegistryTest                              4  产出点必须引用登记表里的常量，而不是自己写一份同值的字面量。
dev.unimute.host.RefusalTallyEvidenceTest                                         7  第三轮交付清单里那张「缺口独立计数」表的可复跑证据。
dev.unimute.host.RefusedReportVerdictDerivationTest                               2  整批拒绝那条路的结论必须由明细推出，不许是填出来的字面量。
dev.unimute.host.RegisterNowLandingTest                                           4  RegisterEvent#register 落到 RegistryBridge#registerNow 的那条线的判据。
dev.unimute.host.RegistrationFactsOnProductPathTest                               3  注册事实那一档：没接上时必须说「没判过」，接上了必须真的拒。
dev.unimute.host.RegistrationUniquenessReadbackTest                               6  唯一性那一档的事实源：入口点跑完之后，注册声称与读回差集一起决定「这一档判没判过」。
dev.unimute.host.RegistryAccountingTest                                           4  注册这一栏的记录口径：命中的站点必须要么可执行、要么在缺口里被点名。
dev.unimute.host.RegistryBridgeFailedInitTest                                     1  「第一次就失败的类，第二次再取用」必须是带码拒绝，不许是 NoClassDefFoundError。
dev.unimute.host.RegistryBridgeWiringTest                                         5  注册桥接线的可运行判据：桥被调用。
dev.unimute.host.RegistryCallRedirectTest                                         5  注册调用的包装式拦截：只改三者全匹配的那一条，栈形不变，其余原样透传。
dev.unimute.host.RegistryDuplicateIsAConflictTest                                 3  运行期注册重名是模组间冲突，不是我们的能力缺口。
dev.unimute.host.RegistryGapRootCauseTest                                         3  缺口行必须写出首因：r31 真机的 209 条注册缺口里，绝大多数只写着 java.lang.ExceptionInInitializerError: null——按规范那一层…
dev.unimute.host.RegistryNotBootstrappedJudgementTest                             6  「入口点执行的前提条件不满足时归加载器缺陷」这条判据的产出点。
dev.unimute.host.RegistryReadbackReconciliationTest                               5  记录表与读回的核对：三档必须分得开，而且两个总数都要在那一行里。
dev.unimute.host.RegistryReadbackTest                                             4  注册读回的差集逻辑：新增、换类、消失三种结局必须分得开。
dev.unimute.host.RegistryScanAbsenceTest                                          8  「没扫过」必须在类型上看得见。
dev.unimute.host.RegistrySiteScannerTest                                          5  注册点扫描：规则表命中、读路径不算注册、认不出的形态必须单独计数。
dev.unimute.host.RegistrySnapshotterTest                                          4  拍快照：同一槽位不许两个来源，读不出来的表必须响。
dev.unimute.host.RemapToLoaderKeepsEveryClassTest                                 1  「重写产出 → 宿主加载器」这一段不许丢类：RemappedGameClasses#allBytes() 里有的每一个名字， HostClassLoader#openRemap…
dev.unimute.host.ReportTimelineTest                                               5  报告与摘要行的时机：玩家关窗口、强杀、崩在中途，报告也必须在。
dev.unimute.host.ReportWriteFailureTest                                           4  「报告写不出来不许让启动失败」这条语义，以及它必须留痕。
dev.unimute.host.ReportWriteInvariantTest                                         3  报表写出的两条硬判据：
dev.unimute.host.RequireCountProductionPathTest                                   1  配置级 injectors.defaultRequire 必须真的起作用：defaultRequire: 2、实际只匹配到 1 处， 结局是带码拒绝 MIXIN_REQUIRE…
dev.unimute.host.RetiredFabricApiEventShimsTest                                   5  撤掉 Fabric API 垫片之后的两条纪律（本批撤的是 net/fabricmc/fabric/api/ 下整族 36 个类： api/event/Event、api/ev…
dev.unimute.host.RuntimeConflictReachesTheReportTest                              1  运行期重名必须进报表，而且按 MOD_CONFLICT 记，不是只打印一行。
dev.unimute.host.RuntimeKernelTest                                                6  运行层判据的端到端执行：阶段顺序、trace 确定性、比对器定位、失败三分法。 全部跑在合成 fixture（真实 jar，零 Minecraft 依赖）上。
dev.unimute.host.ScreenViewBytesTest                                              2  Mods 屏的屏幕类：编译期就定型的字节，覆盖的正是游戏会调的那四个成员。
dev.unimute.host.SeamEntrypointRegistrationTest                                   4  接缝自己按顺序做完：登记 → 调 Main → 点火 → 核对 pending==ran。四条夹具都不起游戏。
dev.unimute.host.ServerLifecycleHooksShapeTest                                    4  net.minecraftforge.server.ServerLifecycleHooks 的链接面。
dev.unimute.host.ShimClassShapeAlignedTest                                        6  「类形状」这一维的回归用例：P0 的三族形态（多余 final、异常父类错位、上游接口没声明） 各钉一条断言，并且把我们修掉的每一条钉在形状表上。
dev.unimute.host.ShimDefinedByOneLoaderTest                                       7  「同一个接口两个定义者」：垫片族里那几个会被模组侧强转的类型，只允许有一个 Class。
dev.unimute.host.ShimDemandReportReferencesTest                                   2  需求面收全 + 缺失点名（问题 5 / 问题 1）：
dev.unimute.host.ShimFabricSurfaceBatch2Test                                      1  这一批由本线程新增的垫片的控制表：成员名与描述符逐个对齐上游字节。
dev.unimute.host.ShimSurfaceCompletenessTest                                     11  垫片面完整性的机器闸门：我们对外提供的每一个上游类型，成员面必须与上游字节码逐条对齐。
dev.unimute.host.ShimSurfaceParityTest                                            3  夹具看到的 @Mixin/@Inject/@Overwrite 必须是产品那一份垫片。
dev.unimute.host.SignatureMappingTest                                             4  泛型签名必须活过改写：真实客户端 jar 的字节，不是自造夹具。
dev.unimute.host.SrgMemberNameProjectionTest                                      3  SRG 成员名这一半的投影：正例必须真的换成 intermediary，反例必须原样保留并记缺口。
dev.unimute.host.SrgMemberNamesShapeTest                                          3  SRG 反射查表：形状判据只认 f_/m_ 前缀，且 普通字符串常量不许被改写。
dev.unimute.host.StartupGaveUpSectionsTest                                        8  启动摘要的三节：修饰符差异、按条件适用跳过的注入、注册表默认键。
dev.unimute.host.StartupSummaryLinesTest                                          3  启动摘要里两条「算得出、必须印出来」的行。它们放在一个文件里，是因为判据同形： 缺省形态也要印——否则「本次没有」与「没人打印」在日志里是同一个形态。
dev.unimute.host.StaticMemberPatchTargetsEvidenceTest                             2  静态成员补丁的装配自证行必须列出哪几个类、由哪份补丁负责，不能只给个数。
dev.unimute.host.StaticMemberPatchUnavailableEvidenceTest                         1  「往原版类里补静态成员」这条没接的路，必须出现在启动摘要里，带码、带后果、带归因。
dev.unimute.host.StrictFlagReachesTheEngineTest                                   3  玩家 --strict 的最后一跳必须被证到：命令行的 --strict → runHost → InjectionWiring → 注入引擎自证行里的那个布尔，以及它带来的结…
dev.unimute.host.StrictFlagTypoTest                                               3  近似拼错的开关必须响一声，而且不许因此改道。
dev.unimute.host.StrictGapRefusalLinesTest                                        2  `--strict` 中止时的逐条拒绝行：一个缺口一行，码取自缺口记录本身。
dev.unimute.host.StrictModeGapTest                                                2  缺口在两条判决口径下的结局：默认带着它继续跑，--strict 下中止。
dev.unimute.host.StrictModeProductionPathTest                                     4  玩家的 --strict 必须原样传到注入引擎，并且它只改结局、不改码；同时defaultRequire=1 不许代替玩家打开严格模式。
dev.unimute.host.SummaryRouteLandingTest                                          5  摘要行的 path= 与 landing= 两栏：说明这一行是谁算的、以及落地到底做没做。
dev.unimute.host.T1TailsProductionTest                                           14  第十二轮审查提的六条尾巴，每一条都在生产入口上验证：断言 stdout 的 refusal 行与拒绝码、 退出码、理由里不含异常类名且不超过 LoadRefusal#MAX_D…
dev.unimute.host.TallyByCodeProductionPathTest                                    2  判决行旁边那一行 tally-by-code …：桶说「归谁」，码说「什么事」，两栏都要能读。
dev.unimute.host.TargetNamespaceFlagTest                                          5  --target-namespace 这一族的判据：目标空间从表头读得出来就放行，读不出来就带码拒绝， 默认值不改动既有的那条路。
dev.unimute.host.TestStubsMustNotShadowTheVanillaJarTest                          3  测试源里的 net/minecraft/ 占位类不许影子掉测试运行期真有的那个类。
dev.unimute.host.TraceInvalidMarkerTest                                           3  TRACE_INVALID 是装配期崩溃标记，不是拒绝码——两个方向各钉一条，少一条这个判据就可能是常量。
dev.unimute.host.TraceSelfConsistencyTest                                         2  放行前的 trace 自检不过时，结局必须是「加载器崩了」，不是「制品被拒绝」。
dev.unimute.host.TraceValidatorTest                                               9  单份 trace 的语义校验：审查员用 JsonSchemaLite 对十几种篡改全部放行，因为约束只写在 description 里。 这里逐条证明 TraceValidat…
dev.unimute.host.TruncatedMetadataRefusalTest                                     1  截断的 fabric.mod.json 必须走拒绝，不许冒到顶层崩成「加载器自身崩溃」。
dev.unimute.host.UnmeasuredCountsTest                                             5  没量过的计数必须印 UNKNOWN，不许印 0。
dev.unimute.host.UnsupportedShimBoundaryTest                                      2  明确不支持的垫片子树不许被端上桌：org/spongepowered/asm/launch/ 来自第三方 mixin 包， 引用的是 1.12 时代的 net/minecraf…
dev.unimute.host.UpstreamDemandWiringTest                                         3  ③ 静态成员补丁与 ④ 接口注入都只在有人需要时才动字节。
dev.unimute.host.UpstreamGatePublicationTest                                      3  判决出门前的上游对照闸：同一件真实形态的制品，唯一变量是「有没有上游对照记录」。
dev.unimute.host.VersionRangeShimTest                                             8  我们提供的 org.apache.maven.artifact.versioning.VersionRange 的语义。
dev.unimute.host.ViewPatchesParityTest                                            5  编译视图与运行期视图必须由同一套规则、同一次计算驱动。
dev.unimute.host.ViewTargetAttributionTest                                        5  宿主类视图产出的两条否定码（MIXIN_TARGET_CLASS_UNRESOLVED / MIXIN_TARGET_MEMBER_UNRESOLVED） 记谁的债，必须由 V…
dev.unimute.host.ViewTargetCoverageUnprovenTest                                   3  「我们视野没覆盖到」这一档必须自报三样，不许写成「目标不存在」。
dev.unimute.host.ViewTargetMirrorTest                                             2  测试镜像与产品注册表记的是同一件事：同一份输入同码同归因，做不到同输入的那一档就断言「没有第二张表」。
dev.unimute.host.WalkMissGapRecordsTest                                           3  模组成员投影走不到时，必须在宿主门面缺口记录表里留一条带码的事实——玩家摘要里才有一句人话。
dev.unimute.host.WrittenBytecodeVerificationTest                                  3  写回校验的两个方向：该放的必须放、该拒的必须拒，且拒绝码与证据都在。
dev.unimute.host.WrittenCallFamilyAtDefineTest                                    2  defineClass 之前那道边界要拦「引用指令族与目标成员归属不一致」——对类自身的引用这一档。
dev.unimute.host.WrittenMemberNameAtDefineTest                                    2  defineClass 之前那道边界也要拦「名字(描述符)」：写出的成员名不是合法 JVM 名时带码拒绝。
dev.unimute.host.arbitration.ArbitrationArtifactMirrorTest                        2  两个入口对同一件制品必须给出同一结论：产品只走 ArbitrationArtifact#fromIr， 其余用例走 ArbitrationArtifact#ofFile（测试专…
dev.unimute.host.arbitration.ArbitrationChoicesTest                               7  选择的持久化：指纹绑什么、坏文件怎么处理、下次能不能自动应用。
dev.unimute.host.arbitration.ArbitrationRefusalsTest                              2  CRITICAL_DEPENDENCY_CONFLICT 必须有产出点，而且拒绝行要点名两边。
dev.unimute.host.arbitration.ArbitratorBreakVersionRangeTest                      6  breaks 声明里的版本条件必须真求值：判得了就按判据走，判不了就写明判不了。
dev.unimute.host.arbitration.ArbitratorTest                                      12  仲裁引擎：四种判据各自的三种结局（出选择 / 只提示 / 一个结论都不出）。
dev.unimute.host.arbitration.CompatFamiliesTest                                   5  规则表：schema 按普查线程那份（family/kind/exclusive/severity/members[{mod_id]}）。
dev.unimute.host.arbitration.DependencyClosureTest                                5  反向闭包：套娃层级、环路、深度上限、节点上限。
dev.unimute.host.arbitration.DisabledModsTest                                     8  移出目录：只移不删、清单可恢复、嵌套件只做本次禁用、越界拒绝、字节不符拒绝。
dev.unimute.host.arbitration.DomainLedgerContractTest                             3  契约文件 contracts/domain-ledgers.json 的三条可执行判据。
dev.unimute.host.arbitration.LaunchArbitrationTest                                3  一次完整的启动前流程：第一次问、选完移文件、下次自动应用。
dev.unimute.host.builtin.BuiltinHookTargetExistsTest                              1  内置注入源的 @Mixin(targets = …) 必须指向编译视图里真的存在的类。
dev.unimute.host.builtin.ChunkTicketLevelHookAnchorTest                           4  ChunkTicketLevelHook 的判据：正例证明四个实参各就各位（级别顺序、holder 身份、level 正是 ChunkMap 的那一格）；两条缺口例证明「锚点不…
dev.unimute.host.builtin.ChunkUnWatchHookAnchorTest                               4  ChunkUnWatchHook 的锚点判据：正例证明只在「真的停止追踪」那条路上派发、带的是那次调用的 ChunkPos 与玩家所在 ServerLevel；反例证明「维度不…
dev.unimute.host.builtin.ChunkWatchHookAnchorTest                                 3  ChunkWatchHook 的锚点判据：正例证明「区块包与实体追踪都发完之后」派发、携带的是那个 LevelChunk 与它所属的 ServerLevel；反例证明锚点不在时…
dev.unimute.host.builtin.ClientTickDispatchTest                                   2  产品路径上真的派发客户端 tick，并且每次派发都留一行可核对的自证。
dev.unimute.host.builtin.CommandRegisterHookTest                                  3  命令注册钩子的两条判据：在真实原版字节上真的装上了、目标类不在时带码缺席。
dev.unimute.host.builtin.ExplosionStartHookAnchorTest                             5  ExplosionStartHook 的锚点判据：正例证明「Explosion 已构造、尚未 explode()」那一刻派发且携带正确实例； 取消正例证明「取消 = 返回这个 …
dev.unimute.host.builtin.ForgeTickHookWiringTest                                  6  六条 Forge 派发钩子的接线证明：注册了、注入点存在、处理器真的调了那个投递方法、派发计数真的涨。
dev.unimute.host.builtin.LoadOutcomeModelTest                                     6  「本次加载放弃了什么」这一屏的数字与行：必须与报告对象（也就是 unimute-report.json）逐项一致。
dev.unimute.host.builtin.ModsButtonFallbackGeometryTest                           5  「Realms 劈不开」那条兜底分支的两种形态——此前它在 `src/test` 里 0 命中，只在纸上。
dev.unimute.host.builtin.ModsButtonInstallPhaseTest                               4  `install()` 的三档结局——它们是这一整族缺陷的判据，所以做成纯函数单测。
dev.unimute.host.builtin.ModsButtonSelftestTriggerTest                            5  自测开关的触发判定：两个方向都要钉住。
dev.unimute.host.builtin.ModsCountsLineTest                                       4  模组屏左列第一行：Mods: / (gaps: N mods)。
dev.unimute.host.builtin.ModsScreenChromeTest                                     6  模组屏的「框」：遮罩层序、每枚控件落在视口里、落在某一块面板里、Tab 顺序与视觉顺序一致。
dev.unimute.host.builtin.ModsScreenLayoutTest                                     4  Mods 屏的矩形：各块互不重叠，且搜索框的右边界一定在排序按钮左边。
dev.unimute.host.builtin.ModsScreenPagingTest                                     7  翻页算术：首行下标的去向，纯函数，钉死。
dev.unimute.host.builtin.ModsScreenRowGeometryTest                                2  列表行的几何只有一个出处：给定行号返回它的 y，给定鼠标 y 返回行号，两者严格互逆。
dev.unimute.host.builtin.ModsScreenSearchModelTest                                6  搜索的判据与文案：按 id 与显示名匹配、命中数写成 n/N、自证行可被脚本按字段读。
dev.unimute.host.builtin.ModsScreenSectionTest                                    5  详情分节的归桶与段序：纯函数，喂得动、算得清，所以必须有用例钉住。
dev.unimute.host.builtin.ModsScreenShotTest                                       1  模组屏的两张布局图：落进 build/ui-shots，CI 上传成 artifact screenshot。
dev.unimute.host.builtin.PlayerChangedDimensionHookAnchorTest                     4  PlayerChangedDimensionHook 的锚点判据：正例证明事件在「玩家列表已更新」之后派发、两个维度键 一新一旧且取对了；反例证明第二条 return 不被误伤…
dev.unimute.host.builtin.PlayerRespawnHookAnchorTest                              4  PlayerRespawnHook 的锚点判据：正例证明「在 setHealth 之后、那一刻」真的派发且携带的是新玩家； 反例证明「锚点指令不在时」一条都不派发；第三例证明「…
dev.unimute.host.builtin.PlayerWakeUpHookAnchorTest                               4  PlayerWakeUpHook 的锚点判据：正例证明事件在方法体执行之前派发、两个布尔原样带出； 反例证明目标方法不在时不派发（带码拒绝，不静默）。
dev.unimute.host.builtin.ReloadListenerMergeTest                                  9  模组登记的资源重载监听器真的并进原版重载列表、真的被调用、拿到的资源管理器里查得到模组提供的条目。
dev.unimute.host.builtin.TitleFooterTextTest                                      3  主菜单左下角那行身份的字：Unimute  /  mods。
dev.unimute.host.builtin.packs.PackMergeTest                                      4  合并资源包：返回新表、不改入参、顺序钉死、结果不可写。
dev.unimute.host.cli.CliSurfaceTest                                               5  四个 IDE 开关的输出面：断言的是输出内容，不是「命令不报错」。
dev.unimute.host.cli.VerifyTablesEntryTest                                        3  --verify-tables：一次列出哪张表、哪一维不符、期望是什么。
dev.unimute.host.early.EarlyInterventionChainTest                                 7  对照用例：上游「声明的变压器按顺序改字节，改不好就是失败」→ 我们「同一位置、同一顺序， 失败按模组级停用并留码」。
dev.unimute.host.early.LaunchStageOrderTest                                       5  对照用例：两个「早期阶段」形态的次序与缺席语义。
dev.unimute.host.early.MixinPluginHostTest                                        4  对照用例：上游 IMixinConfigPlugin 的四个行为，我们逐个对上。
dev.unimute.host.logging.LogBuilderKindTest                                       9  垫片的 class / interface 形态必须与上游一致。
dev.unimute.host.packs.ModResourceLedgerTest                                      4  资源层记录表的三条判据：同名覆盖、合并语义、同族重复。
dev.unimute.host.packs.PackLedgerTagAliasTest                                     6  标签写法跨加载器这件事，在资源层记录表上的三档结局。
dev.unimute.host.patch.CapabilityMemberStateTest                                  4  能力状态挂在实例上：同一实例两次拿到同一份，同 id 的不同实体不共享。
dev.unimute.host.patch.CapabilityPatchByteShapeTest                               3  补出来的字节能不能被 JVM 接受——不是「成员在不在」。
dev.unimute.host.patch.CapabilityRecipesSourceTest                                1  测试镜像 CapabilityRecipes 必须与产品表同源：两边各自从 ForgeVanillaPatchTable 挑一遍， 结果逐条相等。
dev.unimute.host.patch.DonorMapCoverageTest                                       7  donor 的名字只认产物自己的名表（META-INF/unimute-patch-donors.map），provenance 四项要齐； 缺一行、缺一项、格式坏掉，都必须带…
dev.unimute.host.patch.DonorMemberShapeTest                                       8  「donor 里没有这个成员」与「donor 里有同名成员、描述符对不上」必须分成两件事报。
dev.unimute.host.patch.DonorResourceResolutionTest                                2  donor 资源按根相对名字找（META-INF/…、dev/unimute/…），不是包相对。
dev.unimute.host.patch.ForgePatchMembersTest                                      4  「往原版类里补成员」的胶水：表里的一行 → donor 的成员真的长到目标类上；donor 缺失时带码拒绝，不静默。
dev.unimute.host.patch.HostPatchDumpInjectionTest                                 3  注入输出的取证通道：-Dunimute.dumpHostPatches 要能看见注入改写之后的宿主字节。
dev.unimute.host.patch.HostPatchDumpTest                                          5  宿主补丁的取证开关：`-Dunimute.dumpHostPatches=`。
dev.unimute.host.patch.HostRebuildTest                                            7  宿主重建的三条硬判据，各配一条正例或反例。
dev.unimute.host.patch.ItemStackCapabilityMemberTest                              4  ItemStack#getCapability：模组字节里是 `invokevirtual class_1799.getCapability(...)`， owner 是原版类…
dev.unimute.host.patch.PatchProvenanceRefusalTest                                 4  补丁面的自证：同一版生成器产出的、来源不同的 donor，形态与正确的那份一模一样。
dev.unimute.host.patch.PatchedHostSurfaceTest                                     3  「启动路径真的消费重建产物」这件事，用仓里的真实字节钉住：宿主类是 libs/minecraft-1.20.1-intermediary.jar 里那几行补丁表点名的类，don…
dev.unimute.host.patch.PatchedMemberClaimLedgerTest                               4  装配通道的认领记录表：只认 183 那一侧标成 NOT_CARRIED 且 nature 是两类补丁目标的行， 其余一行都不许多认；每行必须写清通道、走不到时的码与原因。
dev.unimute.host.patch.ProgrammaticDonorLookupTest                                6  程序化 donor 必须走既有那条解析路径按名字查到，而不是「字节里有这段」。
dev.unimute.host.patch.TickTimeMemberPatchTest                                    4  两条「语料 0 引用但要补」的成员：MinecraftServer#getTickTime 与 HopperBlockEntity#getLastUpdateTime。
dev.unimute.host.patch.UpstreamPatchBytesVerifyTest                               1  补丁层写出的字节必须能被 JVM 校验——这一条以前没有闸门，代价是真机事故。
dev.unimute.host.patch.UpstreamPatchLayerTest                                     6  「按需应用」的三条读数：没需求 ⇒ 字节不动；有需求 ⇒ 改到点子上并留证据；两条需求相反 ⇒ 带码拒绝。
dev.unimute.inject.AccessorInvokerEngineTest                                      8  @Accessor / @Invoker 的字节码落地：生成的桥方法必须真的写进目标类、真的能读/写/转发， 目标缺失与描述符不符必须硬失败并带码。
dev.unimute.inject.AccessorInvokerPlanTest                                        6  @Accessor / @Invoker 的解析：目标名怎么来、描述符从哪儿取、哪种形状按上游算非法。
dev.unimute.inject.ArgConfigCountRequirementTest                                  2  实参族的配置级计数要求：injectors.defaultRequire = N 对 @ModifyArg 一族也该核。
dev.unimute.inject.AtDescGapTest                                                  4  @At(desc = @Desc(...)) 是上游 0.8.5 的正式元素（真实 mixin-0.8.5.jar 里 org.spongepowered.asm.mixin.…
dev.unimute.inject.AtElementVocabularyTest                                        2  注入点族这一侧的 @At 元素词表：共同部分读 AtElements#COMMON，扩展写在本族。
dev.unimute.inject.AtTargetMalformedNameDoesNotThrowTest                          2  落点解析只许「换一个落点」或「原样交回」，不许抛异常。
dev.unimute.inject.AtTargetProjectionTest                                         2  @At(target = "L…;name(desc)") 必须翻进宿主命名空间，否则「注入点一处都没匹配」。
dev.unimute.inject.AtZeroMatchSkippedTest                                         2  「目标在、注入点零匹配」这一档必须记成跳过并带码，不许记成已落地。
dev.unimute.inject.BareNameExpansionTest                                          5  裸名展开的三态：按名字取全集（含 private 与 synthetic lambda 体）／类在但没有这个名字／类读不了。
dev.unimute.inject.BareNameSrgProjectionTest                                      5  SRG 形态裸名（m_XXXXXX_）必须先过 SRG→intermediary 表，再进宿主成员表。
dev.unimute.inject.BrokenInputAttributionTest                                     2  「字节码验不过」这件事有两个方向，归因不许混：输入的类字节本来就装不上，是我们的改写写坏了，还是 我们根本判不了？
dev.unimute.inject.CancellableElementReadTest                                     3  @Inject(cancellable = …) 与缺省 at 的读取必须走生产入口就到计划，而不是停在解析层的默认值。
dev.unimute.inject.CodeTableUniquenessTest                                        1  同一个码不许在两张表里各定义一次：两份字面量改名一次就静默分叉，报表按码聚合时看不出来。
dev.unimute.inject.ConstantDiscriminatorSplitTest                                 2  「判别式写在哪」是唯一的变量：同一份宿主、同一个目标方法、同一个被改的常量 41，只换注解。
dev.unimute.inject.CountMinusOneMeansUnsetTest                                    3  require = -1 / expect = -1 是注解自己的缺省值，写成它等于没写。
dev.unimute.inject.CrossModPatchEngineTest                                        4  三组夹具在注入引擎这一层跑一遍：解析 → 归位 → 跨模组判据 → 改写。
dev.unimute.inject.CrossModPatchRulesTest                                         9  「A 改 B」（B 是另一个模组）的五条处置：R1 扩展、R2 单方改写、R3 同落点两家改 → 拒绝、R4 不同落点 → 通知、 R5 不硬崩也不静默。
dev.unimute.inject.ExpectUnsetLabelledAsConfigTest                                2  「下界从哪儿来」这一行必须与真正用来判的那个数一致：expect < 0 是「没写」。
dev.unimute.inject.ExpectZeroCountTest                                            2  expect = 0 的含义：恰好 0 处，不是「没写」，也不是「随便」。
dev.unimute.inject.HostLoaderDeliveryTest                                         3  宿主 ClassLoader 的交付：注入期拿到的是引擎收到的那一个，不是包装过的、也不是上下文 loader。
dev.unimute.inject.HostMembersCoverageTest                                        4  「没有这个成员」的两态必须分开：看全了确实没有（HostMembers.Lookup.Absent）与 核对所需的字节不在本次输入里（HostMembers.Lookup.No…
dev.unimute.inject.InitSelectorExpansionTest                                      2  method = "" 的展开：只认目标类自己声明的构造器（构造器不继承，JVMS §2.9/§8.2）。
dev.unimute.inject.InjectConstantPointEngineTest                                  8  @At("CONSTANT") 作为通用注入点：整条链（注解 → 计划 → 字节码）与三种拒绝。
dev.unimute.inject.InjectCountElementsTest                                        5  注入点族的计数元素：require/expect 的 -1 是「按配置来」，allow 上 小于 1 的值是「忽略」。
dev.unimute.inject.InjectionDetailsTest                                           7  InjectionDetails 的三条判据：不聚合、零条不算生效、拒绝必带码。
dev.unimute.inject.InjectionEngineEntryEquivalenceTest                            2  同一份输入，便捷入口与带 strict 的入口必须给出同一结论。
dev.unimute.inject.InjectionEngineHostKeyTest                                     3  类名规范键只有一处：InjectionEngine#hostKey(String)。
dev.unimute.inject.InjectionEngineTest                                            6  生产入口的用例：注入层对外的唯一调用点必须把"写进去了"与"只是定位到了"分开记录， 并且遵守整类要么全成、要么一条字节码都不返回的纪律。
dev.unimute.inject.InjectionGroupEngineTest                                       6  @Group 的计数核对：一组注入合起来至少要落成几处、至多几处。
dev.unimute.inject.InjectionPlanParserTest                                       34  注入计划骨架的单元用例：每类注解各一条正例与一条反例，外加目标缺失、注入点不支持、未映射注解 与"整类要么全成要么拒绝"四条跨类型行为。用例只断言计划字段与拒绝码，不涉及字节码…
dev.unimute.inject.InjectionSurfaceWriterTest                                     3  InjectionSurfaceWriter：写出来的东西必须被真正的读者读得懂。
dev.unimute.inject.InterfaceMixinAdoptionCoverageTest                             3  采纳前的覆盖检查：接口的抽象方法没人提供时不许挂上去。
dev.unimute.inject.InterfaceMixinAdoptionTest                                     5  接口 Mixin：@Mixin 类自己声明的父接口要挂到宿主上——这条与「有没有处理器」无关。
dev.unimute.inject.InterfacePrivateSelfCallTest                                   2  合入到接口宿主时，指向宿主自己成员的引用必须是 InterfaceMethodref——包括 invokespecial 调 private 方法这一档（Java 9 起接口可…
dev.unimute.inject.InvokerFactoryShapeTest                                        4  @Invoker 指向构造器（对象工厂）时，处理器形状不对必须带码拒绝——并钉住产出的那个名字。
dev.unimute.inject.LandingTristateTest                                            5  同一落点两条 @Redirect 的三种结局：代码相同 → 双持；代码不同 → 交玩家；比不出来 → 缺陷拒绝。
dev.unimute.inject.LedgerCodesFacadeCompletenessTest                              3  inject/LedgerCodes 是 failure/LedgerCodes 的门面，而它有遮蔽效应： inject 包内写裸名 LedgerCodes.X 时，javac…
dev.unimute.inject.LedgerDetailFormatTest                                         3  记录 detail 的拼装格式：带标签与不带标签两种结局都不许多出空白。
dev.unimute.inject.LocalsCaptureTristateTest                                      4  @Inject(locals = LocalCapture.CAPTURE_*) 的三档结局。
dev.unimute.inject.MixinAnnotationRetentionTest                                   3  注入注解的保留期必须是 RetentionPolicy#RUNTIME。
dev.unimute.inject.MixinExtrasAnnotationsAreRefusedNotSkippedTest                 3  MixinExtras 的两族注解不许被静默跳过：不支持就带码说清，且理由要点出注解全名。
dev.unimute.inject.ModDeclarationAttributionTest                                  1  归因轴：模组自己的声明有缺陷（CLS-032）与我方目标解析不到（CLS-005）不许折叠成一个标签。
dev.unimute.inject.ModifyConstantEngineTest                                      11  @ModifyConstant 整条链的用例：注解 → 计划 → 字节码 → 真的算对。
dev.unimute.inject.MultiTargetGapTest                                             3  多目标 @Mixin(value = {A, B)} 上的缺口行：targetClass 是记录表里唯一的归属槽 （owner 由它算出来），所以一条缺口只能属于一个目标类。
dev.unimute.inject.OptionalTargetSkipTest                                         4  目标类不在时三种去向必须分开记，并且模组自有类真的能注入。
dev.unimute.inject.OverridingDeclarerAccessTest                                   3  归位次序的两条判据：「名字挂在哪条上就落哪条」优先于一切 access 判断。
dev.unimute.inject.PerSourceApplicationTest                                       3  逐源依次应用（CREW 23 装配侧）：同一个方法被两家改是常态，按确定顺序一家一家落，每落一家就校验字节。
dev.unimute.inject.RequireCountRefusalTest                                        4  注入点的计数下界：「注解上的 require」与「配置级的 defaultRequire」都要被强制。
dev.unimute.inject.RequireCountReportLineTest                                     1  验收要看的那一行：计数不足的拒绝在报告明细里必须同时带着「要求几处」与「匹配到几处」。
dev.unimute.inject.RequireSourceInLedgerTest                                      3  记录行必须同时写出「下界是多少、从哪来」：require=N 加 source=…。
dev.unimute.inject.ReturnValueCallbackTest                                        6  @At("RETURN") 落点必须按被注入方法的真实返回类型造回调，并把原返回值压进去。
dev.unimute.inject.SelectorHandlerTailTest                                        6  选择器描述符的尾部 handler 形参必须在查成员前剥掉，但只剥尾部连续的。
dev.unimute.inject.SliceDispositionSplitTest                                      2  @Slice 两档的处置分界：唯一变量是「端点能不能解析到一条确定的指令」。
dev.unimute.inject.SliceEndpointRefusalTest                                       2  @Slice 的安全边界：端点种类我们还没解释时，整条计划必须拒绝。
dev.unimute.inject.SrgInheritedSelectorProjectionTest                             2  SRG 选择器声明在父类时，描述符不许被接两遍。
dev.unimute.inject.SrgMemberNameDescriptorGlueTest                                3  translateMemberName 交回的是名字，不是「名字 + 描述符」——SRG 名这一支曾经把描述符粘在名字上。
dev.unimute.inject.SrgMemberProjectionMojmapTest                                  8  成员级投影的 mojmap 那一半：制品写官方名、宿主索引是 intermediary 名时，成员必须按「名字 + 描述符」一起翻。
dev.unimute.inject.StrictGapEscalationTest                                        3  --strict 下「形态合法而没承载」的声明必须升级成拒绝并停止，与 InjectionRejection 那一路同等对待。
dev.unimute.inject.TargetLiteralColonSplitTest                                    7  @At(target = "Lowner;name:desc") 的切分点：冒号属于分隔符，不属于描述符。
dev.unimute.inject.ZeroMatchCountRefusalTest                                      3  「目标在、注入点一处都没匹配」的结局由计数下界决定，不由「零匹配」这件事本身决定。
dev.unimute.inject.ZeroMatchSkipReachesAbandonedSummaryTest                       2  零匹配的那条 SKIPPED 记录表要一路走到玩家能看见的地方。
dev.unimute.inject.arg.ArgAtElementVocabularyTest                                 1  实参族这一侧的 @At 元素词表：共同部分读 AtElements#COMMON，不另写一份。
dev.unimute.inject.arg.ArgAtSelectorCodesTest                                     3  @At(target=…) 上的选择器装不下时，产品路必须把它记下来（缺口或拒绝 + 已登记的码），不许静默。
dev.unimute.inject.arg.ArgAtTargetCarriedTest                                     1  @At.target 带 owner 与描述符时，它必须是注入点，不能顶掉承载方法。
dev.unimute.inject.arg.ArgLedgerColumnsTest                                       5  ArgLedgerCodes 是实参族缺口事实与记录码之间唯一的翻译点。这张表要钉的是分栏口径， 不是某一条码的取值：报表按码聚合，一条事实若落进两栏，读的人无法判断「覆盖面小…
dev.unimute.inject.arg.ArgSelectorGapTest                                         5  选择器形态的合法性与处置都来自 dev.unimute.preflight.selector.SelectorShapes， 本类钉住"合法而没承载 → 缺口（其余声明照常加载…
dev.unimute.inject.arg.ArgTargetTranslationTest                                   4  @Mixin(targets=...) 的类名进字节查找前要换到宿主命名空间，而两种失败不许落同一个码：
dev.unimute.inject.arg.ModifyArgAppliedShapeTest                                  3  @ModifyArg 的落地：解析出计划只是一半，字节要真的写得出来、还得过校验器。
dev.unimute.inject.arg.ModifyArgTest                                              8  @ModifyArg 的落地用例：显式实参序号、Mixin 的 index=-1 自动模式、越界/类型不符/不唯一， 以及"at 必须是 INVOKE"这条规则。宿主 call…
dev.unimute.inject.arg.ModifyArgsIndexTest                                        2  @ModifyArgs 没有「第几个实参」这一维。
dev.unimute.inject.arg.ModifyArgsLedgerRowTest                                    1  @ModifyArgs 的「定位到了、本层没实现」必须真的落成一条记录行。
dev.unimute.inject.arg.ModifyArgsTest                                             2  @ModifyArgs 的落地用例：标准 void(Args) 处理器落成"整次调用的全部实参"计划； 别的处理器形状必须拒绝——把 ([Ljava/lang/Object;)…
dev.unimute.inject.arg.ModifyVariableConstantTest                                 7  @ModifyVariable at = @At("CONSTANT", args = {...)}：语料里真实存在的那种写法 （Botania LevelRendererMi…
dev.unimute.inject.arg.ModifyVariableLocalReceiverTest                            3  @ModifyVariable 落在 @At("STORE")（值在局部变量槽里）且处理器是实例方法时，字节也要写得出来。
dev.unimute.inject.arg.ModifyVariableSlotLocatorTest                             13  @ModifyVariable 的按槽定位：槽号语义、注入点处的局部变量视图、以及 ASM 帧的交叉校验。
dev.unimute.inject.arg.ModifyVariableStoreLoadDispatchTest                        4  @ModifyVariable 的 @At("STORE") / @At("LOAD") 分派：同一处槽位既能被存也能被取， 注解里的 kind 是唯一变量。
dev.unimute.inject.arg.ModifyVariableTest                                         8  @ModifyVariable 的落地用例：判别器优先级（ordinal &gt; index &gt; name &gt; 隐式）、 没有 LocalVariableTabl…
dev.unimute.inject.arg.SliceInjectionTest                                         6  @Slice 的承载用例：同一个 @At(INVOKE push, ordinal=0) 在有 slice 与无 slice 时必须落到 不同指令上——这正是"忽略 slice…
dev.unimute.inject.at.AccessTransformerAppliedCountTest                           2  摘要里的 applied 必须逐条等于日志里 access-transform target= 的行数。
dev.unimute.inject.at.AccessTransformerBundledSelectionTest                       4  随加载器发布的 AT 清单按版本选组：只加载当前版本那一组，选不到时带码、不静默少加载。
dev.unimute.inject.at.AccessTransformerEngineTest                                 6  Access Transformer 的四条验收面：放宽、坏行拒绝、目标缺席记缺口、白名单外逐字节不变。
dev.unimute.inject.at.AccessTransformerFinalConflictTest                          3  同一目标上 final 方向相反（+f 与 -f）必须加载期硬失败，带专属码。
dev.unimute.inject.extras.ExtrasModifyArgsTest                                    1  @ModifyArgs 的整条链：处理器收一个 Args 载体，改完整组实参按原顺序压回去。
dev.unimute.inject.extras.ExtrasModifyReceiverTest                                1  @ModifyReceiver：把一次调用的接收者换成处理器的返回值，剩下的实参照原样传给原调用。
dev.unimute.inject.extras.ExtrasRefusalsTest                                      7  反例：每条做不到的形态都必须带码 + 人话落到记录表上，不许静默跳过。
dev.unimute.inject.extras.ExtrasValueInjectorsTest                                4  @ModifyExpressionValue / @ModifyReturnValue 的整条链：注解 → 计划 → 落点 → 字节码 → 真的算对。
dev.unimute.inject.extras.ExtrasWrapMethodTest                                    2  @WrapMethod：整个方法体被包成 Operation，处理器决定调不调、调几次。
dev.unimute.inject.extras.ExtrasWrapOperationTest                                 2  @WrapOperation 的整条链。
dev.unimute.inject.extras.ExtrasWrapWithConditionTest                             2  @WrapWithCondition v1/v2 的整条链：处理器返回 false 时那条指令整条跳过。
dev.unimute.inject.injectAt.AtTargetSpecialNameTest                               8  @At(target = …) 里的构造器名：裸 / 是合法的，不需要描述符。
dev.unimute.inject.injectAt.CoerceReceiverTest                                    3  静态处理器把接收者写在第一个形参上时的三分法（上游 CallbackInjector#checkDescriptor 的 @Coerce 那条分支）。
dev.unimute.inject.injectAt.CoerceUnprovenHierarchyTest                           3  @Coerce 形参的协变判定必须分三态：是 / 不是 / 我们读不出层级。
dev.unimute.inject.injectAt.InjectCancelStackBalanceTest                          8  取消短路那一刻的出口栈平衡：@Inject 的落点上可能还压着这一条指令的操作数 （@At("INVOKE") 的接收者与实参、PUT_FIELD 的接收者与值…），取消路径要…
dev.unimute.inject.injectAt.InjectTransformTest                                  21  @Inject 变换的往返用例：变换后重新读回字节码，逐条断言处理器调用写在计划要求的位置上。
dev.unimute.inject.injectAt.MergeArgHandlerTest                                   2  实参族实例处理器的合入：@ModifyArg 一族写在 Mixin 里的实例方法，必须先进宿主类。
dev.unimute.inject.injectAt.MergedReceiverTypeTest                                3  合入之后「谁是接收者」这件事的判据：住宿主的是宿主类，不是混响类。
dev.unimute.inject.injectAt.MixinClinitMergeTest                                  5  混入类的静态初始化跟着合入： 的体要么整段接进宿主，要么带码拒绝，不许半搬。
dev.unimute.inject.injectAt.MixinFamilyTypeNotConformedTest                       2  族内类型（混入类自己与它的父类型）不是外来类型：它们的成员跟着合入、引用被改指宿主，不该被复制一份。
dev.unimute.inject.injectAt.MixinFinalFieldWriteTest                              3  处理器要写宿主的 static final 字段 ⇒ 带码拒绝，不许硬写。
dev.unimute.inject.injectAt.MixinFinalInstanceFieldWriteTest                      2  写实例 final 字段与写 static final 是同一条规则的两个实例（JVMS §6.5）：只允许在该字段声明类的 初始化方法里跑（static final → ，实…
dev.unimute.inject.injectAt.MixinForeignTypeConformingTest                        6  合入字节引用了「模组加载器里的包私有类型」时的落地：复制到宿主包（上游 InnerClassGenerator 同一手法）， 而不是让它在宿主加载器里撞 IllegalAcce…
dev.unimute.inject.injectAt.MixinInheritedMemberTest                              4  处理器调用从模组侧接口继承来的方法：解析面要查得到它，但一个成员都不搬、owner 也不许改指宿主。
dev.unimute.inject.injectAt.MixinInstanceInitLambdaTest                           2  实例初始化段里的 invokedynamic：它的引导句柄指向混入类的合成方法，那个方法必须跟着搬。
dev.unimute.inject.injectAt.MixinInstanceInitScaffoldTest                         3  javac 给「构造器不该被调用」的混入类生成的 throw new AssertionError() 尾部：是脚手架，不是初始化。
dev.unimute.inject.injectAt.MixinInstanceInitTest                                 4  混入类构造器里的实例初始化段要接进宿主构造器。
dev.unimute.inject.injectAt.MixinInterfaceHostCallFamilyTest                      2  合入到接口宿主时，处理器登记的 ownerIsInterface 必须照实说 true。
dev.unimute.inject.injectAt.MixinInterfaceMergeTest                               2  混入类自己 implements 的接口要跟着落到宿主类头上，实现它的方法要一起搬过去。
dev.unimute.inject.injectAt.MixinMemberNameSyntaxTest                             3  写进宿主的成员名必须是名字，不是「名字(描述符)」：后者一进 defineClass 就是 ClassFormatError: Illegal method name。
dev.unimute.inject.injectAt.MixinPlatformMemberTest                               3  继承自平台类型（JDK）的成员：问 JVM 要那一格，不按「我们没它的字节」拒。
dev.unimute.inject.injectAt.MixinSelfTypeReferenceTest                            3  「混入成员把混入类自己当类型用」只放行静态用法（类字面量），实例用法维持拒绝。
dev.unimute.inject.injectAt.MixinSyntheticSwitchMapTest                           3  「只在  里自算一次的静态表」可以复制；「运行期会写静态字段」的类不行。
dev.unimute.inject.injectAt.OrdinalAllMatchesInjectionTest                        2  「同一方法里三处完全相同的调用」：@At 不写 ordinal 时必须三处全插， 写了 ordinal=1 时只插一处。
dev.unimute.inject.injectAt.OutputClassNameSyntaxTest                             2  产物里的类名位也要过闸门：点分写法一进 defineClass 就是 ClassFormatError: Illegal class name "bench.Handler" …
dev.unimute.inject.injectAt.ReturnCoercionTest                                   12  处理器返回值与落点类型不一致时，字节码里到底写了什么指令。
dev.unimute.inject.injectAt.SliceEndpointFirstMatchTest                           2  @Slice 端点有多条候选、而模组没有用 ordinal/ONE 收敛时，上游取第一条。
dev.unimute.inject.injectAt.SliceEndpointUniquenessTest                           3  @Slice 端点的三态：唯一命中（落地）、多候选（拒绝且列全）、零候选（拒绝）。
dev.unimute.inject.injectAt.SliceTransformTest                                    4  @Slice 在 @Inject 上的落地用例：区间必须真的收窄搜索范围，并且落点按绝对指令序号写入。
dev.unimute.inject.injectAt.TransformRuntimeTest                                  1  变换后的类真的能加载并执行：合成宿主与处理器，依次跑 @Inject 与 @Redirect 变换， 再用独立类加载器装载、调用宿主方法，断言处理器按计划顺序真的被执行到。
dev.unimute.inject.patch.ArgumentTypeInfosRegisterByClassTest                     3  ArgumentTypeInfos#registerByClass(Class, ArgumentTypeInfo) 这条补丁的形态用例。
dev.unimute.inject.patch.ClassPatchAppenderTest                                   8  ClassPatchAppender：追加、改实现、幂等、带码拒绝。
dev.unimute.inject.patch.ForgeVanillaPatchTableTest                               9  ForgeVanillaPatchTable：每一行的「原版字节里确实没有这个成员」必须在真实原版字节上重核一遍。
dev.unimute.inject.patch.ItemPropertiesNoRepairTest                               3  Item$Properties#setNoRepair() 这条补丁的形态用例。
dev.unimute.inject.patch.LootContextQueriedLootTableIdTest                        4  LootContext#getQueriedLootTableId 这条补丁的形态用例。
dev.unimute.inject.patch.PatchedFieldReplaceTest                                  4  字段层的 REPLACE：换的是声明，不是往类里再加一个槽。
dev.unimute.inject.patch.PatchedFieldTierBTest                                   10  字段层 tier B：表里标成 ForgeVanillaPatchTable.Kind#PATCHED_FIELD 的字段，能真的长到原版类上。
dev.unimute.inject.patch.PatchedMemberReaderSideTest                              3  「补上去了」必须由读者一侧证明：把补过的原版字节交给 JVM 定义，再从反射里看见那个成员。
dev.unimute.inject.redirect.RedirectCoercedReturnTest                             5  处理器返回值这一位：@Coerce 让处理器可以声明一个比目标更宽的返回类型，代价是我们必须在调用后补 CHECKCAST。
dev.unimute.inject.redirect.RedirectExpectZeroTest                                2  @Redirect(expect = 0) 的含义与实参族、注入点族一致：恰好 0 处匹配。
dev.unimute.inject.redirect.RedirectFieldPointTest                                2  @Redirect 打在字段读写上（@At("FIELD")）的正例。
dev.unimute.inject.redirect.RedirectNonZeroMatchDumpTest                          2  非零匹配序号的落点，按落点处的指令逐条钉住。
dev.unimute.inject.redirect.RedirectNonZeroMatchIndexTest                         2  验收级回归：@Redirect 的落点不是第 0 个匹配时，字节码里必须真的有对处理器的调用。
dev.unimute.inject.redirect.RedirectTransformTest                                10  @Redirect 变换的往返用例。
dev.unimute.inject.upstream.UpstreamMixinPresenceTest                             2  上游注入引擎（Mixin 0.8.5）是库依赖，不是加载器依赖——这条用例把它钉在「真的在 classpath 上、 能被我们拿到句柄」这一层，避免「build.gradle …
dev.unimute.inject.verify.ByteVerifierTest                                       16  四类检查的正反例：正例证明正常变换后的类一项都不过警，反例证明「第几步坏、坏在哪一项」说得准。
dev.unimute.inject.widen.WideningPlanMergeTakesWidestTest                         6  一条目标被两个格式同时要求放宽时，结果取最宽的那一个，且这件事在字节上可验。
dev.unimute.install.InstallerEndToEndTest                                         7  「同一套产物，两条路行为一致」那一格：安装程序落盘的字节，手抄一遍必须一模一样； 且不许出现「拒了但已经写了一半」这种形态。
dev.unimute.install.InstallerRoundTripTest                                        5  安装 → 自证 → 回滚的往返判据（只在 @TempDir 的假实例上跑）：
dev.unimute.install.InstallerShapeTest                                            5  形态判定、三条拒绝、以及「手动路径与安装程序产生同样形态」。
dev.unimute.install.InstallerWritabilityTest                                      2  「目录可写」判据的用例：判据是真写一个临时文件再删，不是 Files.isWritable。
dev.unimute.ir.CarriedDeclarationsRoundTripTest                                   4  requiredCount 与 carriedDeclarations 必须能写出再读回、逐字相同。
dev.unimute.ir.InjectionStrategySchemaTest                                        2  「IR 说得出口」的机械证明：UmIr.InjectionStrategy 的每个值都必须出现在 schema 的策略枚举里。
dev.unimute.ir.InjectionTargetRequireSlotTest                                     2  UmIr.InjectionTarget#requiredCount() 这个槽位存在的唯一理由：把「写了 require=0」与「没写 require」当成两个事实留着，让读…
dev.unimute.ir.MixinClassPriorityTest                                             7  @Mixin(priority = N) 的类级优先级：进 IR、可查、三段回落后能判。
dev.unimute.ir.MixinConfigLegacyRequiredCountTest                                 2  便捷构造的计数要求必须等于上游缺省 0。
dev.unimute.ir.MixinConfigPriorityTest                                            3  两个优先级字段必须原样留在中间表示里，两个都写了也不例外。
dev.unimute.ir.NullComponentOmittedTest                                           4  两个可空分量（MixinClass#priority、InjectionTarget#requiredCount）的缺席必须写成键不存在， 有值时照常写出来；而同一份记录里别的…
dev.unimute.ir.ProvidedFieldsTest                                                 4  别名供货声明（identity.provides）：排序固定、空时是空数组、JSON 形状与 schema 一致。
dev.unimute.ir.UmIrFieldSlotsTest                                                 7  UMIR 的五个「承载声明」字段：MixinClass.optional、MixinClass.shadowMembers、 Entrypoint.methodReferenc…
dev.unimute.plan.InjectionMergeTest                                               4  计划期合并：代码相同 → 一条；代码不同 → 原样留着；算不出 → 带码停下。
dev.unimute.plan.MemberNamespaceIdempotenceTest                                   5  P5 的三处误改名/失效回归：同单元重复事实、已带前缀的名字、存盘整份清理、裁定重复调用。
dev.unimute.plan.MemberNamespacePlanRenderTest                                    4  渲染档是分档标记，不是判决依据：同一份争用，唯一变量是 owner 在不在渲染包里。
dev.unimute.plan.MemberNamespacePlanTest                                          8  P5 的裁定：默认不改名；只有两个单元往同一个 owner 的同一个新成员上撞时才改一方。
dev.unimute.plan.PlanUniquenessFactStateTest                                      4  注册事实这一档的采集状态：空表只能是 not-collected，不许被读成「判过了、结果干净」。
dev.unimute.plan.PlanUniquenessTest                                               8  计划期唯一性：字节相同只留一份、同注册 id 两份声明按计划期缺陷拒绝。
dev.unimute.plan.RenderTierBranchReachabilityTest                                 3  三查的每个分支都必须至少分过一次类：唯一变量是那一个事实，其余输入不动。
dev.unimute.plan.RenderTierDocSourceTest                                          4  渲染档名单只有一份实现（RenderTier#RENDER_PREFIXES），且它必须与仓内实测名单一致。
dev.unimute.plan.RenderTierPipelineReplacingTest                                  4  「谁是替换渲染管线的单元」的判据必须两个方向都验：
dev.unimute.plan.RenderTierTest                                                   8  渲染档：判据在 mojmap 侧、三查各一条码、非渲染单元不出声。
dev.unimute.plan.RenderTierVerdictFlagTest                                        3  「谁是替换渲染管线的模组」这个判据只在 RenderTier#classify 里算一次，结论随 Verdict 出去。
dev.unimute.preflight.CoverageEvidenceAbsentTest                                  2  归因行里「库条数取不到」的唯一写法是 libs=absent。
dev.unimute.preflight.EntrypointArgumentPreflightTest                            10  入口点参数契约的验收：预检对每个入口点给「明确通过」/「明确通过但记一条我方债」/「明确拒绝」三态之一， 且码、归因与统计桶都定死。
dev.unimute.preflight.ExclusiveSlotSelfConflictTest                               2  同一件制品里的两条 @Overwrite 打同一个宿主插槽，必须当场拒。
dev.unimute.preflight.ExclusiveSlotWitnessTest                                    1  排他冲突的判据收窄之后，见证必须能自己说话：谁、在哪个 Mixin 类、声明位置是哪一格。
dev.unimute.preflight.HostInjectionTargetTest                                    10  M2 · 宿主类结构索引与注入目标解析。
dev.unimute.preflight.HostShapeGapTest                                            2  「成员只存在于补丁后的宿主」必须记我方的债，不许落回「目标成员未解析」。
dev.unimute.preflight.MixinClassSideTest                                          5  类级侧别：模组本身在宿主上兼容，也不等于它每一份注入都生效。Mixin 配置里 client / server 清单带来的单侧可见性（UmIr.MixinClass#side(…
dev.unimute.preflight.MixinPreflightTest                                          8  预检的可判定规则：required=true 的目标缺失按模组缺陷拒绝；required=false 的目标缺失放行并记入静态计划； 冲突必须有可重算的见证（CLS-001）。
dev.unimute.preflight.MixinRefusalCodesTest                                       9  端到端：Mixin 预检产出的拒绝记录必须携带注册表给出的具体失败码。
dev.unimute.preflight.MixinRequiredTargetAttributionTest                          3  「模组缺陷」与「加载器缺陷」的分界必须在被解析目标的缺失上真的分一次类。
dev.unimute.preflight.OptionalMixinSkipLedgerTest                                 2  可选 Mixin 被跳过时必须在记录表上留一行：带码、带理由、带覆盖度证据。
dev.unimute.preflight.PluginGateAlignmentTest                                     5  「计划里有的 = 注入里做的」：同一份输入下，静态计划的 mixin 集合与真的进了注入的 mixin 集合逐条相等。
dev.unimute.preflight.PluginGatedMixinSkipTest                                    4  带 plugin 的配置是条件适用，不是无条件必需：目标类缺席时上游跳过这条 mixin，不报错。
dev.unimute.preflight.PluginGatedMixinUnknownTest                                 3  带 MixinConfigPlugin 的配置：里面的 mixin 应不应用由插件的 shouldApplyMixin / shouldApplyEnvironment 在 o…
dev.unimute.preflight.ProductionPathCodesTest                                     6  两个插槽解析码在生产入口 LoaderPipeline#loadAgainstHostJar 上的可达性。
dev.unimute.preflight.SideCompatibilityTest                                       5  侧别判定：预检只按「模组声明的侧别与宿主侧别是否兼容」来判，不按类名或别的证据猜。
dev.unimute.preflight.SlotClaimDeclaredByTest                                     2  判重键必须带上「哪条 Mixin 声明的」这一列。
dev.unimute.preflight.host.AccessTransformerSurfaceSpellingTest                   3  承载面的拼写判据：AT 里的成员名是 SRG（f_90817_ / m_12345_），而字节事实是按 mojmap 名建的。
dev.unimute.preflight.host.AccessTransformerSurfaceTest                           6  承载面的判据：每一条 AT 行落在哪一格、拒绝时带哪个码。
dev.unimute.preflight.host.AccessTransformerTableEntryPointsTest                  2  两条选表入口必须选出同一套表：`--table ` 与 `--version `（走映射库清单）。
dev.unimute.preflight.host.AccessWidenerVerdictTierTest                           5  判定档 WIDENED 必须在真实声明的写法上产得出来。
dev.unimute.preflight.host.AliasHitTraceTest                                      2  别名命中的通道留痕：yarn 别名救回来的命中写 via=yarn-alias，真名与生成式名字表不写。
dev.unimute.preflight.host.AtSurfaceMojmapProjectionTest                          2  「喂给 AT 承载面的是哪一份字节」这一格：混淆 jar 带码拒、mojmap 投影放行，两个方向各一条。
dev.unimute.preflight.host.BareDescriptorIsNotConstructorTest                     2  只有描述符、没有名字的选择器（"(I)V"）是「缺少方法名」，不是构造器。
dev.unimute.preflight.host.ClassAbsenceNamespaceTest                              2  「索引里没有这个类」与「这个类不存在」是两件事。
dev.unimute.preflight.host.ClassCoverageProducerTest                              2  覆盖度三档由建源决定；那一行证据只有一个产出方。
dev.unimute.preflight.host.ClassCoverageTest                                      7  覆盖度三档必须各自有产出条件，且 ClassCoverage#COMPLETE 的每一条前提都能指着说清。
dev.unimute.preflight.host.ClientSourcesInventoryTest                             5  「库清单」这一格的三态：没拿到清单 / 拿到了一份空清单 / 拿到了 N 条。
dev.unimute.preflight.host.CoverageRequiresArtifactTableTest                      2  覆盖度是结论，不是标签：COMPLETE 要能说清「我们问过哪三处」。
dev.unimute.preflight.host.CoverageUnprovenTest                                   5  成员查不到时的两种结局必须分开：确实不存在（MIXIN_TARGET_MEMBER_UNRESOLVED）与 我们没索引到它（MIXIN_TARGET_COVERAGE_UNP…
dev.unimute.preflight.host.CrossArtifactTargetTest                                3  目标落在另一个制品的类上（oculus 打 fabric-api 的 indigo 渲染类）。
dev.unimute.preflight.host.DescriptorUntranslatedCodeTest                         3  「描述符对不上」必须分两档：我们换不过去（我方债）与换过去确实没有（模组写错了）。
dev.unimute.preflight.host.DualApiScanRefusalTest                                 4  双 API 扫描真的按 CROSS_PLATFORM_API_CONFLICT 拒绝，而不是只把计数加一。
dev.unimute.preflight.host.FieldSelectorResolutionTest                            4  显式字段选择器（name:desc）必须真的查字段，不能直接下否定结论。
dev.unimute.preflight.host.ForgeAddedMemberAttributionTest                        3  G-28：Forge 补丁追加的成员不许记成「模组写错成员」。
dev.unimute.preflight.host.ForgePatchDonorMemberProjectionTest                    8  donor 的成员按「源类 + 名字 + 完整描述符」取（同名重载是常态）；跨形态只允许两条窄合成规则， 而且合成出来的字节必须在校验器面前站得住——第十二轮的 VerifyE…
dev.unimute.preflight.host.ForgeShapeChangeAttributionTest                        1  G-28 的第二档：名字翻得过去、但形态与请求不同（原版是数组、模组按 List 取；原版不是 Map、模组按 Map 取）。
dev.unimute.preflight.host.HostArtifactIndexTest                                  4  把参评集里的制品并进索引：来源要能分清、同名冲突要拒绝、内嵌 jar 要能进去。
dev.unimute.preflight.host.HostClassBoundaryTest                                  2  链节点的三档判定，两个方向各一条。
dev.unimute.preflight.host.HostClassBridgeTest                                    6  运行期按官方名取类：四档结局各自可由一条真实输入触发，且「我们没取到」与「宿主里没有」不共用一个出口。
dev.unimute.preflight.host.HostIndexAccessFidelityTest                            2  索引产物必须带上真实访问位：产物里成员一律 ACC_PUBLIC 时，下游访问裁决 （HostMemberAccess）拿到的永远是 public，那道闸恒 ACCESSIBL…
dev.unimute.preflight.host.HostIndexArtifactCoverageTest                          5  索引 jar 这一路的 coverage：由产物自报的库清单推，不由入口硬编码。
dev.unimute.preflight.host.HostIndexJarBuilderTest                                7  不需要真实 Minecraft 的固定样本：映射文档解析 + 索引投影。
dev.unimute.preflight.host.HostIndexJarFidelityTest                               5  索引 jar 与源 jar 的类结构事实必须逐项一致：父类不能丢、字段不能丢、接口不能被写成普通类。
dev.unimute.preflight.host.HostIndexJarMainLibraryInventoryTest                   6  版本 json 展开成库清单时，每一条库都要说得出它去哪了；缺件默认拒绝产出。
dev.unimute.preflight.host.HostIndexJarMainUsageTest                              2  生成入口的退出码分工：参数错 2、做完 0。
dev.unimute.preflight.host.HostIndexLibraryManifestCoverageTest                   3  库清单记录 → coverage 三档：`declared = included + missing`、`resolved = included`、`COMPLETE iff …
dev.unimute.preflight.host.HostIndexLibrarySourcesTest                            4  库源合并：客户端 jar 与版本清单里的库 同一个命名空间，合成一个源后走同一条投影路径。
dev.unimute.preflight.host.HostIndexMemberCoverageTest                            5  成员侧覆盖：产物 ⊇ 源，逐类逐条（按 name+descriptor）比，少一条才红。
dev.unimute.preflight.host.HostIndexNamespaceAliasTest                            2  条目键是 intermediary 时，mojmap 名也必须查得到。
dev.unimute.preflight.host.HostIndexPackageCoverageTest                           5  索引产物对源 jar 的逐包覆盖：少一个类就失败，并列出差额清单（哪个包、少哪几个类名）。
dev.unimute.preflight.host.HostIndexProvenanceRefusalTest                         3  索引 jar 的自证：自称是我们的产物、指纹却对不上当前生成器，就带码拒绝。
dev.unimute.preflight.host.HostIndexReproducibleNamingTest                        6  索引产物可复算：同一输入连续生成两次，文件名与 sha256 都必须相同，且日志里的 sha 就是盘上字节的 sha。
dev.unimute.preflight.host.HostIndexSourceVersionRefusalTest                      3  索引的来源维度：同一版生成器产出的、给另一版 Minecraft 建的索引，不许当基准。
dev.unimute.preflight.host.HostIndexSyntheticMembersTest                          4  索引产物必须保住由编译器生成的成员：枚举的 values() / valueOf(String) 与 $VALUES、 桥接方法、$SwitchMap 持有类里的方法。
dev.unimute.preflight.host.HostInitializerTargetTest                              5  构造器与静态初始化器目标是合法落点，按目标类真实成员表解析。
dev.unimute.preflight.host.HostJarManifestTest                                    5  宿主索引的清单（`libs/version-tables/host-jars.json`）必须能自证，否则「我验的是哪一份」永远说不清。
dev.unimute.preflight.host.HostMemberAccessTest                                   4  访问裁决的三态：ACCESSIBLE / WIDENED / NOT_ACCESSIBLE。
dev.unimute.preflight.host.HostMemberNameNamespaceTest                            3  裸名引用的两个方向：名字表各用自己的键命名空间。
dev.unimute.preflight.host.HostMemberNamesTest                                    8  成员改名的覆盖链解析，用 1.20.1 上真实崩过的那三个类做判据。
dev.unimute.preflight.host.HostMemberOverloadProjectionTest                       5  同名重载 + 映射只覆盖其中一条时，投影必须按描述符精确匹配，不许按名字折。
dev.unimute.preflight.host.HostMemberProjectionCandidateWalkTest                  3  成员候选要各走一遍继承链：一条候选没找到，不许把「已经探过哪些类」带给下一条。
dev.unimute.preflight.host.HostMemberProjectionDescriptorTest                     2  成员文本的描述符也必须过一遍投影。
dev.unimute.preflight.host.HostMemberProjectionForwardMojmapTest                  2  正向投影（mojmap → intermediary）在成员名写成 mojmap 时必须产出 MAPPED 候选。
dev.unimute.preflight.host.HostMemberProjectionIndexSpellingTest                  3  解析用的类名拼写必须跟着索引走。
dev.unimute.preflight.host.HostMemberProjectionTest                               8  成员级双向投影的固定样本：不联网、不需要真实客户端 jar。
dev.unimute.preflight.host.HostNameMappingsNamespacePairsTest                     3  一张表有几列就建几对：3 列表 `official mojmap intermediary` 必须能按 mojmap 名查，也能按 official 名查， 而 2 列表被要求…
dev.unimute.preflight.host.HostNamespaceDescriptorComparisonTest                  5  描述符的比较必须发生在换算之后：Item$Properties 与 class_1792$class_1793 是同一个类型。
dev.unimute.preflight.host.HostStructureIndexTest                                 3  宿主索引的三类新事实：字段、接口、来源，以及多份宿主源合并时的冲突判据。
dev.unimute.preflight.host.IdentityClassNameStillNeedsRowTest                     4  「同名类」必须进表。
dev.unimute.preflight.host.IndexShadowingTest                                     3  库清单里同名类：真启动时 JVM 只用第一个能加载到的那份，我们照做但必须留痕；宿主重名照旧拒绝。
dev.unimute.preflight.host.IndexSourceDimensionTest                               5  索引的来源维度：一个类的成员表全不全，由它从哪儿来决定。
dev.unimute.preflight.host.JarInjectionTargetBareNameTest                         8  只写成员名的注入目标（Mixin 允许这么写）必须落在三态之一，没有第四态。
dev.unimute.preflight.host.JarInjectionTargetFieldSelectorTest                    6  字段选择器 name:descriptor 是 Mixin 的合法写法（真实 refmap 的字段条目就是它）。
dev.unimute.preflight.host.JarInjectionTargetMultiHitTest                         6  「同名成员」那一档（hitsIn）的四件事，逐条钉住：
dev.unimute.preflight.host.JarInjectionTargetProjectionTest                       4  投影必须落在生产链里，而不是只作为一个类存在。
dev.unimute.preflight.host.LibraryMergeableArtifactTest                           4  `declared` 的分母只算我们要并的那一件 artifact：平台适用且不是分类器变体。
dev.unimute.preflight.host.LoadedClassSetTest                                     2  「本次加载的全部类」这个集合的两条判据，缺一条就会长出假缺口：
dev.unimute.preflight.host.MappingLibraryJarResolutionTest                        3  从 jar 内读到表并答对：发行物的真实形态是 `unimute-loader.jar` 里带 META-INF/unimute/maps/， 而开发树里表在 libs/map…
dev.unimute.preflight.host.MappingLibraryTest                                    10  MappingLibrary 的第一阶段行为：入口怎么选表、四个查询各答什么、选不到/对不上时带码拒绝。
dev.unimute.preflight.host.MappingLookupMainTest                                  3  MappingLookupMain：只读成员名查询入口的契约。
dev.unimute.preflight.host.MappingManifestTest                                    4  随仓语义清单（libs/maps/manifest.json）与真实表字节的一致性断言。
dev.unimute.preflight.host.MappingProfileAbsentTest                               4  装配点取档的正反两面：缺档必须带码拒绝，现有档案必须照旧放行。
dev.unimute.preflight.host.MappingProfileClientMappingsTest                       6  clientMappings 的两档：present 与 absent。
dev.unimute.preflight.host.MappingProfileForVersionTest                           3  按版本取档案：查得到就给，查不到就空——绝不兜底成 1.20.1。
dev.unimute.preflight.host.MappingProfileTest                                    13  版本档案：格式 → 命名空间、版本线的契约键与「编号 → MC 版本」表、加载器注解内部名、哪些槽位空着。
dev.unimute.preflight.host.MappingProfileUnmappedTest                             5  去混淆档案（runtimeRemap=disabled）的两条判据，两个方向各一条。
dev.unimute.preflight.host.MemberPairProjectionTest                               3  成员名在两套命名空间之间双向投影。
dev.unimute.preflight.host.MemberPairRoundTripTest                                2  投影的往返不变量：x→y 再 y→x 必须回到原值。
dev.unimute.preflight.host.MemberTranslationContractTest                          3  宿主装配方要用的最小形态：两份映射文档进，一个能把成员坐标翻译过去的投影出。
dev.unimute.preflight.host.MixinTargetCoverageTiersTest                           3  「不许缺席的注入目标缺失」这一档两条归因路都要产出一次，唯一变量是 classCoverage。
dev.unimute.preflight.host.ModProjectionTablesDirectoryScopeTest                  5  成套投影表只从给定表所在目录里找：全局前缀搜索在「同时存在两个版本的表」时必然混版。
dev.unimute.preflight.host.MojmapClientJarProvenanceTest                          2  mojmap 命名的客户端投影：它就是一份能被消费方核对出处的产物，而不是一个恰好叫这个名字的文件。
dev.unimute.preflight.host.MojmapIntermediaryTableMainTest                        3  扫一张制品时，嵌套 jar 必须让它停下来，而不是被当成「这个 jar 里没有类」。
dev.unimute.preflight.host.NameQueryContractTest                                  3  NameQuery 的三态契约：Resolved / NotDeclared / Unavailable 必须互不同形， 因为「表在、名字不在」是给模组的正面否定，而「没有可用…
dev.unimute.preflight.host.OfficialMojmapIntermediaryTableTest                    1  libs/maps/official-mojmap-intermediary-*.tiny：原版 jar 的 official 名要能一步走到 intermediary， 类与…
dev.unimute.preflight.host.OfficialNameTargetProjectionTest                       2  官方名目标（Forge 线混入类的写法）在有 mojmap↔intermediary 表时必须被投影到索引的拼写里去查， 没那张表时必须仍判「名字没投过去」——两个方向都要钉住。
dev.unimute.preflight.host.PatchProvenanceTest                                    5  发行件里那两张预检表的读端：表在就按三来源作答，表缺就带码留痕，表对不上就带码拒。
dev.unimute.preflight.host.PatchSurfaceTableTest                                  5  旧差集表（补丁面）读端的判据：表要能自证，读不懂的形态一条都不许跳过。
dev.unimute.preflight.host.ProguardMappingsTest                                   5  ProGuard 后端与 tiny 后端是两种格式、两种实现、同一个查询接口；这里钉两件事：
dev.unimute.preflight.host.ReadoutArtifactTest                                    4  读数产物的两条不变式：同一份语义行 → 同一串字节与同一个 sha256，以及扰动输入 → 数与 sha256 都变。
dev.unimute.preflight.host.RealHostIndexTest                                      4  真宿主索引端到端：Minecraft 1.20.1 客户端 jar 按两套真实映射投影成索引，再让真实模组制品走完整生产入口。
dev.unimute.preflight.host.RegistryAccessVerdictTest                              3  解析命中之上的第二问：这条目标能不能碰。
dev.unimute.preflight.host.RegistryMemberNamespaceTest                            3  同名成员在方法命名空间与字段命名空间里各算各的。
dev.unimute.preflight.host.RuntimeIndexAliasInstallTest                           1  运行期那条索引（fromClientSources）装的别名表由成员投影派生，与 `fromHostJar` 走同一处装表实现。
dev.unimute.preflight.host.ShimCoverageDemandTest                                 6  垫片面覆盖的刻度取需求面：分母是「本次加载里被点名过的 distinct 垫片类」，不是库存。
dev.unimute.preflight.host.ShimCoverageUpgradeTest                                2  垫片类的成员覆盖会升级：同一个类、同一份字节，只换产出方的那一句声明，PARTIAL 就变 COMPLETE。
dev.unimute.preflight.host.ShimSourceCoverageTest                                 5  垫片包里的类：「垫片确实没有它」只有在垫片源收过之后才是可判结论。
dev.unimute.preflight.host.ShimSourcePresenceTest                                 4  垫片面在索引里存在过：要么真的有垫片源并进来了，要么报表把缺席的原因写出来。
dev.unimute.preflight.host.SrgMultiCandidateResolutionTest                        2  SRG 名多候选的两档结局：全部命中就全部交出去（Multiple），只有一条命中仍是 Resolved。
dev.unimute.preflight.host.SrgObfTableMainTest                                    3  读成员表的入口（readMembers）对嵌套 jar 必须停下来。
dev.unimute.preflight.host.SyntheticMemberIndexTest                               2  合成成员（lambda 体 / bridge）必须进索引，而且要带着 ACC_SYNTHETIC 标记。
dev.unimute.preflight.host.ThirdPartyParentIsNotOurDebtTest                       2  继承链走断时，结局分三档：第三方缺席不是我的债。
dev.unimute.preflight.host.ThreeSourceDiffTest                                    8  三来源差集的判据：同一成员在三种来源下分别得到正确标注，以及来源标不出来时必须带码拒绝/留痕， 不许默认成原版。
dev.unimute.preflight.host.VersionBucketSelectionTest                             4  选桶唯一判断的四条规则：按声明键精确取、默认桶只在「它就是目标版本」时兜底、缺桶点名现有桶、 文件里的顺序不影响答案。
dev.unimute.preflight.host.VersionBucketTest                                      4  版本桶的判据：一个版本键只解释一次，缺桶带码拒绝、绝不跨版本放行。
dev.unimute.preflight.host.VersionTableLayersTest                                 4  叠层读取的判据：顺序固定（`shared → 分区`）、自证行同时说出「用了哪几层」与「缺哪几层」、 分层不许静默、未知分区与未知分类线都要拒。
dev.unimute.preflight.host.WildcardSelectorGapTest                                4  通配量词（* / +）在消费点的处置：合法形态、我们不解释 → 缺口，不是畸形。
dev.unimute.preflight.selector.DottedOwnerSelectorTest                            5  点号 owner 的成员选择器：owner.member:desc 是上游 MemberInfo.parse 认的写法 （先按最后一个 . 拆 owner，再按 : 拆描述符）…
dev.unimute.preflight.selector.NamedSelectorAttributionTest                       9  「选择器写了非混淆名」的三归属判定：三个方向各一条，缺一条这个判据就只有一个方向被验过。
dev.unimute.preflight.selector.SelectorDescriptorOriginTest                       4  形态表的三档处置必须各归各家：裸名在 @Mixin 属性上是「对着宿主表解析」（SelectorShapes.Disposition#CARRY）， 显式选择器不需要任何缺口，…
dev.unimute.preflight.selector.SelectorResolverTest                               5  无描述符选择器两步处理的最小用例：宿主里唯一命中即放行并给出真实描述符， 同名多候选给 SELECTOR_AMBIGUOUS 并列出候选，无候选给 SELECTOR_UNRES…
dev.unimute.preflight.selector.SelectorShapesTest                                 4  选择器形态表逐行对拍：表里每一行都要同时对上形态与处置。
dev.unimute.preflight.selector.SelectorWildcardTest                               2  前缀通配选择器（name*）的分类。
dev.unimute.preflight.version.ConflictScanTest                                    4  冲突：一件制品的类级引用有没有任何一个候选版本能同时满足。
dev.unimute.preflight.version.FetchedTablesStayOutOfTheShippedDirectoryTest       3  现场生成的表与随仓的表不许住同一个目录。
dev.unimute.preflight.version.LoaderVersionLineMatchesProfileTest                 5  `depend/LoaderVersionLine` 与 `profiles/*.json` 的版本线不许各持一份。
dev.unimute.preflight.version.ProfileFormatSkewTest                               4  档案信封版本 + 档案被另一代解析器写出时的拒绝形态。
dev.unimute.preflight.version.ProfileSpecsLoaderLinesTest                         7  版本线的唯一数据来源是 `profiles/*.json`：代码里不许有第二份数字。
dev.unimute.preflight.version.ProfileSpecsTest                                    3  版本档案是数据：加一版是加一份 JSON + 索引一行，不改 Java；删掉 spec 就是缺档而不是兜底。
dev.unimute.preflight.version.RenamesTest                                         6  改名候选：两档证据、一对一、方向固定、候选不唯一就不判。
dev.unimute.preflight.version.SecondVersionLineProfileTest                        5  第二条版本线（1.21.1）作为数据先落地，但不进索引。
dev.unimute.preflight.version.VersionDetectTest                                   7  版本自动检测：候选版本从制品自己的声明来，命名空间从字节码的名字形态来，每一条都留证据。
dev.unimute.preflight.version.VersionTablesAbsentTest                             5  清单里「声明了但没随仓」的表：必须让 VersionTables#load 读完，并且缺席是一个显式状态。
dev.unimute.preflight.version.VersionTablesAliasTest                              3  aliases 是 manifest 里唯一一个不含判定数据的根键：它只回答「旧名字问你哪一张表」。
dev.unimute.preflight.version.VersionTablesMaterializationTest                    4  「清单声明没随仓」与「清单说随仓但磁盘上没有」是两件事，结局必须不同。
dev.unimute.preflight.version.VersionsLoaderLineParityTest                        3  `Versions.loaderLines(loader)` 与 `ProfileSpecs.loaderLines(loader)` 逐行相同（不一致即红）。
dev.unimute.preflight.version.XVersionCodesCoverageTest                           1  「登记一个码就要有产出点」的可执行版本：把 XVersionCodes 里的每一个码都在一条真实路径上跑出来。
dev.unimute.preflight.version.XVersionJudgeTest                                  22  判定流水线的用例：三个结局各一条正向用例，外加「唯一变量是制品」那一对与「版本是数据」那一条。
dev.unimute.report.CodesContractTest                                              5  对外码表契约的守门用例。仓库不保留任何内容派生的契约快照（全文是 CI 产物），所以断言只落在 「生成器本身」与「生成器产出的文件彼此一致」这两件事上：
dev.unimute.report.CrashPageTest                                                  4  崩溃归因页的用例一律是「给这份数据，渲染出这段文本」：整页逐字比对。
dev.unimute.report.DependencyHintsTest                                            5  依赖提示的用例只判一句话：缺哪个、要求什么、我们提供什么三样必须同时出现， 且「我们读不了这个范围」不许写成「版本不满足」。
dev.unimute.report.GapNoticeTest                                                  3  缺口行的用例判两件事：这一行怎么读、算不出来不许写成没有。
dev.unimute.report.ModListPageTest                                                5  模组列表的用例判三件事：一行一件、被谁禁的说得出来、 「禁用了但它还是进了运行期」必须被当成我们的缺陷报出来。
dev.unimute.report.PlayerSurfaceReportTest                                        2  入口的用例只判两件事：同一份输入写出同一份产物、缺字段时点名拒绝。
dev.unimute.report.ResourceOverlayTest                                            6  叠放报告的用例判三件事：每处同名都列出来、合并与替换分开、 玩家包参与时给选择而不是替他改文件。另外判一条：报告从不拦加载—— 它没有「拒绝」这个出口。
dev.unimute.schema.UmIrSchemaDispatchTest                                         4  「v1 文档必须继续被读」这条保证的执行器，兼 umirVersion 分派的正反两面。
dev.unimute.server.TimeTrackerTrackEndBranchTest                                  1  TimeTracker#trackEnd(T,long) 的「没 start 过就 end」必须走清空并返回，不许记一条记录。
dev.unimute.spec.IrSpecDocTest                                                    2  规范文档与 schema 的双向一致性：少写一个字段、多写一个字段、把必填写成可选，都会在这里失败。 这样“字段定义、类型、必填/可选标注”就不会只停留在文档里。
dev.unimute.symtab.SymtabLookupTest                                               8  符号表的查询面：四种结局各一条，外加指纹闸门与谱系顺序。
dev.unimute.ui.PlayerFacingCopyVoiceTest                                          7  玩家读得到的文案只许用第三方口吻：主语只能是「加载器」「模组」「游戏」。
dev.unimute.versions.VersionTableSourcesTest                                      7  版本表的两处来源：仓库那份（开发形态）与类路径那份（随 jar 发布）。四类结局逐条钉住。
net.minecraftforge.client.model.generators.MultiPartBlockStateBuilderContractTest    7  MultiPartBlockStateBuilder 的调用面与拒绝面：part() 交得出建造器、addModel() 交回的是这一段本身（模组下一句就是 checkcast…
net.minecraftforge.client.model.generators.MultiPartBlockStateJsonTest            4  MultiPartBlockStateBuilder#toJson() 的两种输出形态：useOr 决定同一批条件是 AND 还是 OR，以及值与模型名的来源。
net.minecraftforge.common.ForgeCommonBasicsTest                                   4  工具动作与植物类型的最小行为用例（这两类不碰 MC 类型，可以脱离游戏加载）。
net.minecraftforge.common.ForgeConfigSpecBuilderContextTest                      12  translation / worldRestart / pop(int) / push(List) 四条的落点。
net.minecraftforge.common.ForgeConfigSpecBuilderFaceTest                         15  ForgeConfigSpec$Builder 的成员面全表 + 每条重载的可用性。
net.minecraftforge.common.ForgeConfigSpecDefineEnumTest                           5  真机 r25 的卡点：女仆的 INIT 构造器调 ForgeConfigSpec$Builder#defineEnum(String, Enum, EnumGetMethod)…
net.minecraftforge.common.ForgeConfigSpecGetRawTest                               4  getRaw 是继承来的，不是我们自己写的——这条用例钉的就是继承这一步真的接上了。
net.minecraftforge.common.ForgeConfigSpecLoadedValuesTest                         7  配置读进来之后，取值必须来自那份配置而不是声明里的默认值。
net.minecraftforge.common.ForgeModAttributesTest                                  7  ForgeMod 六个 attribute 的取值用例：描述键、默认值、区间、syncable 四样都比。
net.minecraftforge.common.capabilities.CapabilityAttachBridgeTest                 2  模组把能力提供者注册到实体上之后，实体那条查询必须真的能查到。
net.minecraftforge.common.capabilities.CapabilityStateDispatchTest                2  注册了提供者之后，getCapability 必须真的返回非空，且两次是同一个对象。
net.minecraftforge.common.capabilities.CapabilitySurfaceTest                      4  能力族容器（CapabilityProvider / ICapabilityProviderImpl）的垫片面判据。
net.minecraftforge.common.data.SoundDefinitionTest                                6  SoundDefinition 的构造链与序列化（对标 Forge 47.4.28）。
net.minecraftforge.common.loot.LootContextPatchFaceTest                           2  LootContextPatchFace 的两条判据：成员在 → 取到句柄且真能调通；类在、成员不在 → 带码响亮失败。
net.minecraftforge.common.loot.RefusingCodecTest                                  3  RefusingCodec 的两个方向都要有证据：拿到常量不抛（模组链接期不会因为取常量就崩）， 真去编解码则抛且消息里带码与缺的能力名（玩家与开发者都读得出来）。
net.minecraftforge.common.util.MavenVersionStringHelperTest                       3  两个方向：实现了的那个成员给出上游那一句（`toString()`），没实现的那四个给出带码的拒绝而不是空串或英文硬编码。
net.minecraftforge.common.util.RecipeMatcherTest                                  4  RecipeMatcher#findMatches 的四个方向：数量不等、无候选、唯一候选直取、有歧义但可解。
net.minecraftforge.fml.ForgeFmlLifecycleShimsTest                                 3  生命周期与延迟工作队列的最小行为用例：验的是「模组会按它分支」的那几条语义。
net.minecraftforge.fml.config.ConfigFileTypeHandlerTomlTest                       3  真 TOML 文件上的三条结局：读到文件里的值 / 文件缺席 / 语法坏掉带行号拒绝。
net.minecraftforge.fml.loading.ForgeFmlLoadingShimsTest                           6  Forge 加载期垫片的最小行为用例（每一条都在验「模组会按它分支」的那一半语义，不是验「能加载」）。
net.minecraftforge.registries.ForgeRegistriesSurfaceTest                          4  垫片公开面的机器判据：ForgeRegistries 声明的字段集必须恰好是上游字段集减白名单、加额外名单。
net.minecraftforge.registries.ForgeRegistryEventsSurfaceTest                      5  第二批垫片的字节判据：MissingMappingsEvent（含 Mapping）、RegistryBuilder、 NewRegistryEvent、NetworkCons…
net.minecraftforge.registries.ForgeRegistryFifthBatchSurfaceTest                  2  第五批垫片的字节判据：NetworkRegistry#newEventChannel 与 net.minecraftforge.network.event.EventNetwo…
net.minecraftforge.registries.ForgeRegistryFourthBatchSurfaceTest                 4  第四批垫片的字节判据：IForgeRegistryInternal、IForgeRegistry$AddCallback、 NetworkRegistry$LoginPaylo…
net.minecraftforge.registries.ForgeRegistryNetworkSurfaceTest                     6  垫片公开面的字节判据：IForgeRegistry 的编解码/Holder 面、ForgeRegistries 的七张 Forge 自建表、RegistryObject#get…
net.minecraftforge.registries.ForgeRegistryThirdBatchSurfaceTest                  5  第三批垫片的字节判据：GameData、ForgeRegistry#addAlias、ObjectHolderRegistry、 DataPackRegistryEvent（含…
org.apache.logging.log4j.LoggerFixedArityTest                              3  定长形参族 log(Level, String, Object p0 … p9)：模组字节码真正链接的那十条。
```
