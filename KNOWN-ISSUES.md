# 已知缺口（当前）

这份清单只留**今天还没关的边界**；已修条目已清出（历史在 `docs/corrections.md` 与 git 记录里）。每条写清挡在哪、影响谁、证据或出处。读数取法统一见 `docs/current-state-sources.md`。

## 一、发布底线相关（最高优先）

### 1. 接口注入的 84 条抽象方法绑定没有兜底（R1）

接口注入只在常量池 `interfaces` 里补接口名，不合成方法体；宿主/超类/默认方法/`ForgeVanillaPatchTable` 都覆盖不到的那 **84 个去重 `(接口, 宿主类, 方法签名)`** 绑定，模组一调用即可能抛 `AbstractMethodError`。重灾区：`IForgeKeyMapping` 的按键方法、`ICapabilityProviderImpl` 的 5 个能力方法、`IForgeAbstractMinecart` 13 个轨道方法、`IForgeEntity.getPersistentData` 等。

- 依据与完整 84 行：`docs/architecture-final-review-adoption.md`（R1）、证据文件 `injection-asm-bytecode-uncovered-report.txt`。
- 不许用 `return null/false/new CompoundTag()` 之类的假实现压数；补真实实现或按自研契约带码抛 `UnsupportedOperationException`。

### 2. 20×50 模组校验（发布底线）没有跑过（R5）

本仓库所有「通过 / 全绿」只指单元测试、编译与单件装载，**不等于通过 20×50，也不可据此发布**。先消 R1 的高频项，再在真实环境跑满 20×50。

### 3. 访问放宽（AW）声明未落到字节

`access-widener declared=1858 applied=0`（按 sha 记录的整批装配读数，见 `README.md`「今天的未完成项」）。判定档能出数，字节层没有落地。

### 4. 零缺口模组文件 0 件

装载面 `LOAD_OK=0`（45 件），见 `README.md` 开头「两种读数」表。

## 二、能力缺口（已知未承载）

- **普通 Mixin 骨架 `AtReader` 的 `@At.desc` 仍未承载（R2）**：MixinExtras 侧已落地，普通骨架仍带码拒绝；改前先查冻结测试。
- **`IModStateTransition.build` 六参（R3）**：已按上游签名补声明，但实现依赖的 `ModList.gather` 与 FML 状态机归并未落地，调用时抛带码 `UnsupportedOperationException`（`SHIM_MEMBER_UNIMPLEMENTED`）。
- **log4j 垫片面仍缺成员**：`Logger` 已 383/383，但双方都声明的 31 个类里仍缺 62 条成员；测试模组剩 11 条引用在 `log4j-core`，属 appender/配置子系统未实现。详见 `docs/log4j-shim-surface.md`。
- **`mods/` 分拣行未进 `unimute-report.json`**：只到标准输出，报表与模组列表读不到。
- **接口签名债剩余 581 条 `interface-class-absent`**：绝大多数是安装构建期工具包（`srgutils`/`fart`/`installertools`/`jarjar`）与 fabric 对照面条目，`abstract-missing=0`、`default-missing=0`。

## 三、CI 已知红（不是本树新引入，需由主按归属处理）

- **冻结契约与当前树不一致**：`build.gradle` 内容哈希（`2698de9b…`）与 `contracts/frozen-files.json`（`ea31c52b…`）及 `contracts/compat.json` 不符，触发 `ContractIntegrityTest` / `CompatContractTest` / `ChainRewriteBoundaryTest` 红。修法需走冻结流程（`freezeContract` 或追加边界条目），不在普通提交里手改。
- **`CommandRegisterHookTest` 迁入 `src/gameTest` 后遗留的红**：`TestSurfacePartitionTest#ratchetNeverShrinks`、`SkipLedgerTest`、`ContractIntegrityTest` 仍按旧位置登记。
- **隐藏错误审计 `tools/audit/run.sh` 退出码 4**：扫描器把生成的 `AtLexer.java` 行定位错（`HE1-0822…`），是审计器自身缺陷，不是产品代码回归。
- **`ExternalInputLocatorsTest`**：`src/test/java/dev/unimute/corpus/RealCorpus.java` 里出现 `user.home`/`~/.capy/work/corpus1201` 本机路径特征。
- **`CodeTableUniquenessTest`**：`NEOFORGE` 在 `EventDispatch.java` 与 `NeoForgeModsToml.java` 各定义一次。
- **`ForgeRegistryNetworkSurfaceTest`**：`ForgeRegistry` 未把判据交给 `ForgeRegistryCodec`。
- **`ShimSurfaceCompletenessTest` 两条基线红**：`everySurfaceDifferenceIsRegistered`、`surfaceCountsDoNotExceedTheRatchetBaseline` 为纯基线历史欠账。

## 四、不在范围内（写清边界，不修）

需要修改加载器本地 `.jar`、伪造内部构建环境、或删除校验器调用才能触发的形态，一律不在威胁模型内，只在此处登记边界。
