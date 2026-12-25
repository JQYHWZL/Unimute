# 设计总览：这个东西是怎么搭起来的

写给第一次进仓库的人。看完这份，再看 `docs/architecture-map.md`（图）和 `docs/glossary.md`（词）。

## 1. 一句话

**把 Fabric / Forge / NeoForge 三家的模组，翻译成我们自己的中间表示 **UMIR**，再由我们自己的宿主加载器执行。**
三家加载器在我们这里只是**输入格式**——它们的 jar 只当数据读（描述符、API 签名、映射表），
**不进运行期 classpath、不当启动入口、不承担加载职责**（这条叫「唯一主导原则」，见 `AGENTS.md`）。

## 2. 流水线七步

```
   jar ──①读──▶ 源声明 ──②转──▶ UMIR ──③查──▶ 静态计划 ──④改──▶ 字节码 ──⑤装──▶ 类 ──⑥跑──▶ 入口点/注册/事件 ──⑦判──▶ PASS / REFUSED
```

| 步 | 做什么 | 代码在哪 |
| --- | --- | --- |
| ① 读 | 打开 jar：读 `fabric.mod.json` / `mods.toml` / `neoforge.mods.toml`、读类清单、读 refmap、读 access widener | `convert/fabric`、`convert/forge`、`convert/neoforge`、`paths` |
| ② 转 | 把源声明翻成 UMIR；翻不了的**显式**记进 `unmappedDeclarations`（不静默丢） | `convert`、`depend`、`ir`、`schema/umir-v1.schema.json` |
| ③ 查 | 预检：目标在不在（宿主索引）、版本对不对（版本区间求值）、依赖齐不齐、注入点有没有 | `preflight`、`preflight/host`、`preflight/version`、`preflight/selector` |
| ④ 改 | 按计划改字节码：Mixin 五类注解、AccessTransformer、访问放宽、静态计划里的注入 | `inject`（`injectAt`/`redirect`/`overwrite`/`widen`/`patch`/`gen`/`verify`…） |
| ⑤ 装 | 用我们自己的类加载器把 Minecraft 客户端 jar + 模组类装起来；宿主索引提供上游补丁成员 | `host`、`host/shims`、`host/patch`、`host/arbitration` |
| ⑥ 跑 | 调入口点，登记物品/方块/实体，派发事件，客户端钩子 | `host`、`adapt`、`boot`、`boot/launcher`、`boot/ui` |
| ⑦ 判 | 给结论：`PASS` / `REFUSED` / `PARTIALLY_EFFECTIVE`，逐条给出码与证据 | `failure`、`report`、`host/cli` |

判定有两个轴，不要混：**落地程度**（`LoadReport.verdict`：进没进运行期）与**通过率判决**（`PASS` 只给零缺口的件）。

## 3. 三张面：上游知识存在哪里

模组的字节码看得见，它引用的**上游**东西得我们自己有表。缺一张表，症状都是「找不到类/找不到成员」，
但缺的是三样不同的东西：

| 面 | 回答的问题 | 表 | 谁实现 |
| --- | --- | --- | --- |
| **垫片面**（API 面） | 上游加载器 API 有哪些类与成员？ | `libs/shim-surface/**` | 我们写的垫片，`src/main/java/{net,minecraftforge,org}/…` |
| **补丁面** | Forge / NeoForge 给 Minecraft 加了哪些成员、改了哪些成员？ | `libs/patched-members/forge-1.20.1-*.tsv` | 宿主索引（`preflight/host`），宿主类加载时可见 |
| **注入点面** | 哪些类/方法/调用点是上游允许注入的？ | `libs/injection-point-surface/{forge,neoforge}/1.20.1.tsv` | `inject`、`preflight/selector` |

补丁面与注入点面都按 `(mc_version, loader_version)` 分份：Forge 1.20.1 有 1,643 条补丁成员，
NeoForge 从 1.21.1 起才与 Forge 分家（1.20.1 的 Neoforge 制品用的是 `net.minecraftforge` 包名，已用制品自证）。

**规范补丁**（`rules/canonical-patches.tsv`，25 个功能 / 29 行）是第四份小表：同一个功能，Forge 与 NeoForge
各写一份、参数还不一样，合成一份按功能命名的补丁，**同一位置只注入一次**。冲突带码 `CANONICAL_PATCH_CONFLICT`。

为什么要表，而不是运行时反射现查：**「查不到」必须能区分「目标真的没有」与「我们没取到」**。
只有表在手上，才敢说后者；说不清的时候，结论只能记「未验证」，不许归给模组。

## 4. 契约：规则必须可执行

这个仓库的硬规则是「**每条规则都要挂一个执行器**」，不是写一段自然语言就算数。

| 机制 | 文件 | 由谁执行 |
| --- | --- | --- |
| 条款登记表 | `contracts/clauses.json` | `ClauseCoverageTest`（引用不到执行器的条款直接判红） |
| 静态检查 | `check/`（SC001–SC0xx） | `./gradlew staticCheck`：禁空 catch、禁只记日志的 catch、禁 `if (x==null) return` 式静默降级 |
| 冻结清单 | `contracts/frozen-files.json` | `ContractIntegrityTest`：被登记文件一改就红，逼你盖章 |
| 冻结链 | `contracts/frozen-chain.json` | 每次盖章追加一条哈希指针，**只许追加、不许重算旧条目** |
| 测试棘轮 | `contracts/test-ratchet.json` | 测试数与用例数「只许涨不许跌」；`bash tools/gen-test-ratchet.sh . contracts/test-ratchet.json` 重出 |
| 拒绝码表 | `docs/refusal-codes.json` | 登记了要有产出点，产出了要登记；裸字符串会被当成未登记码 |
| 验收定义 | `docs/acceptance-definition.md` | 「真通过」的机检口径 |

**盖章**：确实要改被冻结的东西时，`./gradlew freezeContract -PcontractChangeReason="新增 N 项、变更 N 项、移除 N 项：<真实路径>；依据 CLS-0NN"`。
子线程不许改契约来让自己的产出通过。

## 5. 目录地图

| 包 | 干什么 |
| --- | --- |
| `dev.unimute.boot`（+ `launchchoice` `launcher` `ui` `watchdog`） | 启动入口、命令行、启动器面板 |
| `dev.unimute.host`（+ `shims` `patch` `arbitration` `packs` `timings` `cli` `report` `logging`） | 宿主类加载、垫片、补丁应用、冲突仲裁、分阶段计时 |
| `dev.unimute.inject`（+ `injectAt` `redirect` `overwrite` `widen` `patch` `gen` `verify` `constant` `arg` `extras` `surface`） | 字节码改写：五类注解、AT、注入点解析 |
| `dev.unimute.preflight`（+ `host` `selector` `version`） | 宿主索引、注入目标解析、版本区间求值 |
| `dev.unimute.convert`（+ `fabric` `forge` `neoforge` `adapter` `member` `classification` `nativepackage`） | 三家格式 → UMIR |
| `dev.unimute.depend` | 依赖声明映射（Fabric / NeoForge → 加载器无关） |
| `dev.unimute.failure` | 三类失败原因、拒绝码、最小见证 |
| `dev.unimute.contract` `check` `decision` `schema` | 契约与闸门本身的代码 |
| `dev.unimute.cache` | 按内容指纹缓存中间结果（`UNIMUTE_STAGE_CACHE=0` 可关） |
| `dev.unimute.merge` `coexist` `alias` `symtab` `versions` `install` `report` `plan` `paths` | 合并层、共存、符号表、版本、安装 |
| `src/main/java/{net,minecraftforge,org,cpw}/**` | **垫片**：我们自己写的上游 API 实现（由模组字节码消费，仓内不许直接调） |
| `contracts/` `schema/` `records/` | 契约、中间表示规范、决策记录（只增不改） |
| `libs/` | 三张面与补丁映射的数据表 |
| `docs/` `handoffs/` `reports/` | 文档、交接数据、报告 |

## 6. 加一个能力的标准路径

1. **先看是哪一层的活**（读 / 转 / 查 / 改 / 装 / 跑 / 判），只改那一层的包。
2. **表先落**：涉及上游知识就先把表补上（垫片面 / 补丁面 / 注入点面），别在代码里写死名单。
3. **条款 + 执行器一起**：行为变了就补一条用例（修前红、修后绿），并在 `contracts/clauses.json` 挂上。
4. **改契约要盖章**：`freezeContract`，理由写形状。
5. **跑 `./gradlew check`**：`staticCheck` 0 findings、条款全挂、棘轮相符。
6. **交付 = 提交 + 推送 + 报 sha**，读数写原文。

## 7. 读的顺序

1. 这份（`docs/design-overview.md`）
2. `docs/glossary.md`（词）
3. `docs/architecture-map.md`（图）
4. `docs/acceptance-definition.md`（怎么算通过）
5. `docs/refusal-codes.json`（都有哪些拒绝码）
6. `contracts/clauses.json`（都有哪些硬规则）
