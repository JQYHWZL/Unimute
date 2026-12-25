# 术语表（大白话版）

这份文件写给**第一次进这个仓库的人**。左边是仓库、提交信息、报告里出现的行话，右边是它在说什么、
以及**到哪里能看到它**。看不懂某句话，先在这里查词；查不到就说明这里缺一条，请补上。

## 一、系统是什么

| 行话 | 人话 | 在哪里 |
| --- | --- | --- |
| **UMIR**（Unimute Intermediate Representation） | 我们自己定义的一份「模组说明书」。Fabric / Forge / NeoForge 三家的模组描述被翻译成同一种形状，后面的步骤只认这一种形状 | `schema/umir-v1.schema.json`、`dev.unimute.ir` |
| **宿主（host）** | 我们自己的加载器：读说明书、准备类、装模组、进游戏。不借用上游加载器运行 | `dev.unimute.host`、`dev.unimute.boot` |
| **模组文件（jar）** | 玩家放进 `mods/` 的那个 jar。文档里旧称「制品」 | —— |
| **测试用的一组模组** | 手上这批真实的模组 jar（当前 45 件，清单 `scripts/corpus-1201.tsv`）。文档里旧称「语料」 | `docs/artifacts-45.md` |
| **插槽（slot）** | 说明书里预先留好的一个位置（「这里要一个物品注册」「这里要一句注入」），宿主按位置办事 | `dev.unimute.plan`、`dev.unimute.host` |

## 二、三张面（上游知识存哪儿）

这三张表回答的是「**模组的代码说的那些名字，到底对应什么东西**」。模组的字节码看得见，
它引用的上游 API、上游给 Minecraft 打的补丁、上游允许注入的位置，得我们自己有表。

| 行话 | 人话 | 在哪里 |
| --- | --- | --- |
| **垫片面**（又叫 API 面、shim surface） | 上游加载器 API 的**类与成员清单**：模组会调用 `net.fabricmc…`、`net.minecraftforge…`、`org.spongepowered…` 这些包里的东西，这些包由我们自己写一份实现。这张表就是「要写哪些类、哪些成员」 | 生成表 `libs/shim-surface/**`；实现 `src/main/java/{net,minecraftforge,org}/…` |
| **垫片（shim）** | 上面那份我们自己写的上游 API 实现。模组的字节码往它上面调，所以**名字、参数、返回类型必须和上游一模一样**，行为也要按上游语义来 | 同上 |
| **空壳（旧壳 / 壳）** | 垫片里**只有签名、还没有行为**的成员：调它就抛「未实现」。这是脚手架阶段的东西，不是交付物——它把「模组找不到类」变成「模组调到这里报未实现」，暴露问题，但功能仍然不可用 | 历史提交；统计见 `libs/shim-surface/*.tsv` 的 `implemented` 列 |
| **补丁面**（patched member surface） | Forge / NeoForge 会给 Minecraft 自己的类**加成员、改成员**（比如给 `Item` 加一个方法）。模组的字节码会调这些成员，所以我们的宿主索引里**必须有这些成员**，否则就是「找不到方法」 | `libs/patched-members/forge-1.20.1-*.tsv`、生成器 `dev.unimute.upstream` |
| **注入点面**（injection point surface） | 模组的 Mixin 会往 Minecraft 的某些类/方法里塞代码。这张表记录「哪些类、哪些方法、哪些调用点是上游允许注入的」，用来预先判断一条注入能不能落地 | `libs/injection-point-surface/{forge,neoforge}/1.20.1.tsv` |
| **规范补丁**（canonical patch） | 同一个功能，Forge 和 NeoForge 各写了一份、参数还不一样。我们合成**一份**按功能命名的补丁，两家的调用都映射到它，同一位置只注入一次 | `rules/canonical-patches.tsv`、`docs/canonical-patches.md` |

## 三、判定的词

| 行话 | 人话 | 在哪里 |
| --- | --- | --- |
| **结果行 / 判决行** | 一次加载结束后打在 stdout 的那几行：`PASS`、`REFUSED`、逐条的 `refusal … clause=… subject=…`。**没有结果行 = 没跑起来**，不是被拒绝 | `dev.unimute.host` 的输出，见 `docs/acceptance-definition.md` |
| **真通过** | 有结果行 `PASS`、`gaps=0`、退出码 0、并且有一条属于这件模组自己的证据（入口点执行 / 注入落地 / 注册项）。缺一条都不算 | `docs/acceptance-definition.md` |
| **未实现的功能**（旧称「能力缺口」） | 我们还没做到的部分：某个注解、某个声明、某个配置键。记一条记录、默认继续加载、报表里**不算通过**，`--strict` 才中止 | `dev.unimute.failure` |
| **归因三兄弟** | `LOADER_DEFECT`（我们的错）/ `MOD_DEFECT`（模组的错，只剩三种合法情形）/ `MOD_CONFLICT`（模组之间冲突） | `dev.unimute.failure.FailureClassifier` |
| **最小见证** | 判「这是模组之间冲突」时必须给出的一段可重算证据：谁和谁、冲突的 id 是什么。给不出就降级成「我们的错」 | 同上 |
| **拒绝码** | 每个拒绝都有唯一一个码（如 `MIXIN_REQUIRED_TARGET_UNRESOLVED`），码表是唯一入口：登记了就要有产出点，产出了就要登记 | `docs/refusal-codes.json`、`dev.unimute.failure` |
| **探针** | 专门为了取一个读数而写的最小测试/脚本（「贴一下这个类的字节」）。读数要贴原文，不许转述 | 各 `handoffs/`、`records/` |

## 四、规则是怎么变成代码的（闸门一族）

| 行话 | 人话 | 在哪里 |
| --- | --- | --- |
| **条款**（clause） | 一条规则，编号 `CLS-00N`。**每条条款必须挂一个执行器**：一条测试、一条静态检查、或者一个 schema 指针，否则 `ClauseCoverageTest` 直接判红 | `contracts/clauses.json` |
| **闸门** | 跑在 `check` 里的检查：`staticCheck`（禁掉空 catch、只记日志的 catch、静默降级）、`ClauseCoverageTest`、`ContractIntegrityTest` …… | `./gradlew check`、`docs/static-check-rules.md` |
| **冻结清单**（frozen files） | 一张「这些文件的内容哈希 = 这个值」的表。被登记的文件一改，构建就报「指纹不对」，逼你说明理由 | `contracts/frozen-files.json`、`ContractIntegrityTest` |
| **盖章 / 重算**（`freezeContract`） | 确实要改被冻结的东西时，跑一次重算，并在 `-PcontractChangeReason=` 里写「新增几项、变更几项、移除几项 + 真实路径 + 依据哪条 CLS」。不盖章 = 改不动 | `./gradlew freezeContract -PcontractChangeReason="…"` |
| **冻结链** | 更硬的一层：每次盖章再追加一条带哈希指针的记录，串成链。链只能往尾部追加，**不许重算旧条目**（重算等于亲手改写用来抓篡改的那条链） | `contracts/frozen-chain.json` |
| **测试棘轮**（ratchet） | 测试文件数与用例数的「只许涨不许跌」记录。新增测试要重出这张表，否则测试报「棘轮与现状不符」 | `contracts/test-ratchet.json`、`tools/gen-test-ratchet.sh` |
| **期望**（expectation） | 测试里的「标准答案」。被测行为改了，期望就得跟着改；**期望过时**与**真没做对**是两回事，要分开判 | 各 `src/test/java/**` |
| **对齐 / 一致性**（parity） | 「我们这边与上游同形」的检查：签名逐个比、形状逐个比。用在垫片面与上游 API 面上 | `ShimSurfaceParityTest`、`MixinInternalMemberParityTest` 等 |

## 五、一句一句话的读法

- 看到「冻结清单对不上」→ 有人改了被登记的文件，需要盖章（`freezeContract`）并写清理由。
- 看到「棘轮不符」→ 测试数量变了，重出 `contracts/test-ratchet.json`。
- 看到「垫片面缺成员」→ 上游 API 少写了一块；按上游源码补，不是改表让它过。
- 看到「未实现的功能」→ 我们的活，记记录、继续加载、报表不算通过。
- 看到「没有结果行」→ 根本没跑起来，先查命令行，别当成被拒绝。
